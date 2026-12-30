package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AppSettings
import com.example.data.remote.CloudBackupSnapshot
import com.example.data.remote.CloudSyncRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

data class CloudSummaryCounts(
    val tasksCount: Int = 0,
    val templatesCount: Int = 0,
    val offerClicksCount: Int = 0,
    val scriptsCount: Int = 0,
    val emailsCount: Int = 0,
    val hasPreferences: Boolean = false
)

data class CloudSyncActionStatus(
    val isBusy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
    val lastSyncedAtMs: Long = 0L
)

class CloudSyncViewModel(
    private val repository: CloudSyncRepository,
    private val currentUserId: String
) : ViewModel() {

    val cloudSummaryState: StateFlow<CloudUiState<CloudSummaryCounts>> = combine(
        repository.observeTasks(currentUserId),
        repository.observeTemplates(currentUserId),
        repository.observeOfferClicks(currentUserId),
        repository.observeScripts(currentUserId),
        repository.observeEmails(currentUserId),
        repository.observePreferences(currentUserId)
    ) { args ->
        @Suppress("UNCHECKED_CAST")
        val tasks = args[0] as List<*>
        val templates = args[1] as List<*>
        val clicks = args[2] as List<*>
        val scripts = args[3] as List<*>
        val emails = args[4] as List<*>
        val prefs = args[5]
        CloudUiState.Success(
            CloudSummaryCounts(
                tasksCount = tasks.size,
                templatesCount = templates.size,
                offerClicksCount = clicks.size,
                scriptsCount = scripts.size,
                emailsCount = emails.size,
                hasPreferences = prefs != null
            )
        ) as CloudUiState<CloudSummaryCounts>
    }.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing cloud summary", rootError)
        emit(CloudUiState.Error(rootError.message ?: "تعذر قراءة حالة المزامنة السحابية"))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CloudUiState.Loading
    )

    private val _syncAction = MutableStateFlow(CloudSyncActionStatus())
    val syncAction: StateFlow<CloudSyncActionStatus> = _syncAction.asStateFlow()

    private var autoBackupJob: Job? = null
    private var pendingAutoBackupProvider: (suspend () -> CloudBackupSnapshot)? = null

    fun scheduleAutoBackup(
        debounceMs: Long = 12_000L,
        snapshotProvider: suspend () -> CloudBackupSnapshot
    ) {
        pendingAutoBackupProvider = snapshotProvider
        autoBackupJob?.cancel()
        autoBackupJob = viewModelScope.launch {
            delay(debounceMs)
            val provider = pendingAutoBackupProvider ?: return@launch
            if (_syncAction.value.isBusy) {
                scheduleAutoBackup(debounceMs = 6_000L, snapshotProvider = provider)
                return@launch
            }
            pendingAutoBackupProvider = null
            runSilentAutoBackup(provider)
        }
    }

    private suspend fun runSilentAutoBackup(snapshotProvider: suspend () -> CloudBackupSnapshot) {
        if (_syncAction.value.isBusy) return
        _syncAction.value = _syncAction.value.copy(isBusy = true)
        val result = try {
            val snapshot = snapshotProvider()
            repository.uploadBackup(snapshot)
        } catch (e: CancellationException) {
            _syncAction.value = _syncAction.value.copy(isBusy = false)
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
        _syncAction.value = result.fold(
            onSuccess = { uploaded ->
                CloudSyncActionStatus(
                    isBusy = false,
                    message = "مزامنة تلقائية: تم حفظ $uploaded عنصر سحابياً",
                    isError = false,
                    lastSyncedAtMs = System.currentTimeMillis()
                )
            },
            onFailure = { err ->
                Log.w(TAG, "Silent auto-backup failed: ${err.message}", err)
                _syncAction.value.copy(isBusy = false)
            }
        )
    }

    fun backupNow(snapshotProvider: suspend () -> CloudBackupSnapshot) {
        autoBackupJob?.cancel()
        pendingAutoBackupProvider = null
        if (_syncAction.value.isBusy) return
        _syncAction.value = CloudSyncActionStatus(isBusy = true, message = "جارٍ رفع النسخة الاحتياطية...")
        viewModelScope.launch {
            val result = try {
                val snapshot = snapshotProvider()
                repository.uploadBackup(snapshot)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            _syncAction.value = result.fold(
                onSuccess = { uploaded ->
                    CloudSyncActionStatus(
                        isBusy = false,
                        message = "تم رفع $uploaded عنصر إلى Firebase Firestore",
                        isError = false,
                        lastSyncedAtMs = System.currentTimeMillis()
                    )
                },
                onFailure = { err ->
                    CloudSyncActionStatus(
                        isBusy = false,
                        message = "فشل الرفع: ${err.localizedMessage ?: "خطأ غير معروف"}",
                        isError = true
                    )
                }
            )
        }
    }

    fun restoreNow(
        baseSettings: AppSettings,
        onApply: suspend (CloudBackupSnapshot) -> Unit
    ) {
        if (_syncAction.value.isBusy) return
        _syncAction.value = CloudSyncActionStatus(isBusy = true, message = "جارٍ استعادة البيانات من السحابة...")
        viewModelScope.launch {
            val result = repository.downloadBackup(baseSettings)
            result.fold(
                onSuccess = { snapshot ->
                    try {
                        onApply(snapshot)
                        val total = snapshot.tasks.size + snapshot.templates.size +
                            snapshot.offerClicks.size + snapshot.scripts.size +
                            snapshot.emails.size + if (snapshot.settings != null) 1 else 0
                        _syncAction.value = CloudSyncActionStatus(
                            isBusy = false,
                            message = "تمت استعادة $total عنصر من السحابة",
                            isError = false,
                            lastSyncedAtMs = System.currentTimeMillis()
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        _syncAction.value = CloudSyncActionStatus(
                            isBusy = false,
                            message = "فشل تطبيق البيانات: ${e.localizedMessage ?: "خطأ"}",
                            isError = true
                        )
                    }
                },
                onFailure = { err ->
                    _syncAction.value = CloudSyncActionStatus(
                        isBusy = false,
                        message = "فشل الاستعادة: ${err.localizedMessage ?: "خطأ غير معروف"}",
                        isError = true
                    )
                }
            )
        }
    }

    private companion object {
        const val TAG = "CloudSyncVM"
    }
}

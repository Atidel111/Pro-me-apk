package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.model.AppSettings
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "User must be signed in with Google before accessing Firestore." }
        return uid
    }

    private fun <T> observeSubcollection(
        userId: String,
        collectionName: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/$collectionName"
        emitAll(
            db.collection("users").document(uid).collection(collectionName)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeTasks(userId: String): Flow<List<CloudTask>> =
        observeSubcollection(userId, "tasks", CloudTask::class.java)

    fun observeTemplates(userId: String): Flow<List<CloudTemplate>> =
        observeSubcollection(userId, "templates", CloudTemplate::class.java)

    fun observeOfferClicks(userId: String): Flow<List<CloudOfferClick>> =
        observeSubcollection(userId, "offerClicks", CloudOfferClick::class.java)

    fun observeScripts(userId: String): Flow<List<CloudScript>> =
        observeSubcollection(userId, "scripts", CloudScript::class.java)

    fun observeEmails(userId: String): Flow<List<CloudEmail>> =
        observeSubcollection(userId, "emails", CloudEmail::class.java)

    fun observePreferences(userId: String): Flow<CloudPreferences?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/settings/preferences"
        emitAll(
            db.collection("users").document(uid).collection("settings").document("preferences")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(CloudPreferences::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun uploadBackup(snapshot: CloudBackupSnapshot): Result<Int> {
        var currentPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val userDoc = db.collection("users").document(uid)
            var count = 0

            // Write preferences document first
            snapshot.settings?.let { s ->
                val prefRef = userDoc.collection("settings").document("preferences")
                currentPath = prefRef.path
                val existingPref = prefRef.get().await()
                val fullMap = s.toCloudPreferencesMap(uid)
                if (existingPref.exists()) {
                    prefRef.update(fullMap.filterKeys { it != "userId" }).await()
                } else {
                    prefRef.set(fullMap).await()
                }
                count++
            }

            // Upsert tasks preserving immutable createdAt on existing documents
            for (task in snapshot.tasks.take(100)) {
                val docId = sanitizeFirestoreId(task.id, "task")
                val docRef = userDoc.collection("tasks").document(docId)
                currentPath = docRef.path
                val existing = docRef.get().await()
                val map = task.toCloudCreateMap(uid)
                if (existing.exists()) {
                    docRef.update(map.filterKeys { it != "userId" && it != "createdAt" }).await()
                } else {
                    docRef.set(map).await()
                }
                count++
            }

            // Upsert templates
            for (tmpl in snapshot.templates.take(100)) {
                val docId = sanitizeFirestoreId(tmpl.id, "tmpl")
                val docRef = userDoc.collection("templates").document(docId)
                currentPath = docRef.path
                val existing = docRef.get().await()
                val map = tmpl.toCloudCreateMap(uid)
                if (existing.exists()) {
                    docRef.update(map.filterKeys { it != "userId" && it != "createdAt" }).await()
                } else {
                    docRef.set(map).await()
                }
                count++
            }

            // Upsert offer clicks
            for ((index, click) in snapshot.offerClicks.take(150).withIndex()) {
                val slug = sanitizeFirestoreId(click.text.lowercase().take(40), "click")
                val docId = "oc_${index}_${slug}".take(120)
                val docRef = userDoc.collection("offerClicks").document(docId)
                currentPath = docRef.path
                val existing = docRef.get().await()
                val map = click.copy(orderIndex = index).toCloudCreateMap(uid)
                if (existing.exists()) {
                    docRef.update(map.filterKeys { it != "userId" && it != "createdAt" }).await()
                } else {
                    docRef.set(map).await()
                }
                count++
            }

            // Upsert scripts
            for (script in snapshot.scripts.take(100)) {
                val docId = sanitizeFirestoreId(script.id, "scr")
                val docRef = userDoc.collection("scripts").document(docId)
                currentPath = docRef.path
                val existing = docRef.get().await()
                val map = script.toCloudCreateMap(uid)
                if (existing.exists()) {
                    docRef.update(map.filterKeys { it != "userId" && it != "createdAt" }).await()
                } else {
                    docRef.set(map).await()
                }
                count++
            }

            // Upsert valid emails
            for (item in snapshot.emails.filter { isValidEmailAddress(it.email) }.take(200)) {
                val docId = stableEmailDocId(item.email)
                val docRef = userDoc.collection("emails").document(docId)
                currentPath = docRef.path
                val existing = docRef.get().await()
                val map = item.toCloudCreateMap(uid)
                if (existing.exists()) {
                    docRef.update(map.filterKeys { it != "userId" && it != "createdAt" }).await()
                } else {
                    docRef.set(map).await()
                }
                count++
            }

            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, currentPath)
            Result.failure(e)
        }
    }

    suspend fun downloadBackup(baseSettings: AppSettings): Result<CloudBackupSnapshot> {
        var currentPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val userDoc = db.collection("users").document(uid)

            currentPath = "users/$uid/tasks"
            val tasks = userDoc.collection("tasks").get().await()
                .toObjects(CloudTask::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .map { it.toEntity() }

            currentPath = "users/$uid/templates"
            val templates = userDoc.collection("templates").get().await()
                .toObjects(CloudTemplate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .map { it.toEntity() }

            currentPath = "users/$uid/offerClicks"
            val offerClicks = userDoc.collection("offerClicks").get().await()
                .toObjects(CloudOfferClick::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedBy { it.orderIndex }
                .map { it.toEntity() }

            currentPath = "users/$uid/scripts"
            val scripts = userDoc.collection("scripts").get().await()
                .toObjects(CloudScript::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .map { it.toEntity() }

            currentPath = "users/$uid/emails"
            val emails = userDoc.collection("emails").get().await()
                .toObjects(CloudEmail::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .map { it.toEntity() }

            currentPath = "users/$uid/settings/preferences"
            val prefs = userDoc.collection("settings").document("preferences").get().await()
                .toObject(CloudPreferences::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.applyTo(baseSettings)

            Result.success(
                CloudBackupSnapshot(
                    tasks = tasks,
                    templates = templates,
                    offerClicks = offerClicks,
                    scripts = scripts,
                    emails = emails,
                    settings = prefs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, currentPath)
            Result.failure(e)
        }
    }
}

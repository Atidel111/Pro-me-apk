package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Api
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainActivity
import com.example.data.model.AppSettings
import com.example.ui.theme.CpaAccent
import com.example.ui.theme.CpaAccentDim
import com.example.ui.theme.CpaBg
import com.example.ui.theme.CpaBorder
import com.example.ui.theme.CpaCard
import com.example.ui.theme.CpaCardElevated
import com.example.ui.theme.CpaError
import com.example.ui.theme.CpaPrimary
import com.example.ui.theme.CpaPrimaryBorder
import com.example.ui.theme.CpaPrimaryDim
import com.example.ui.theme.CpaSuccess
import com.example.ui.theme.CpaWarning
import com.example.ui.theme.CpaText
import com.example.ui.theme.CpaTextDim
import com.example.ui.theme.CpaTextMuted

@Composable
fun SettingsScreen(
    currentSettings: AppSettings,
    onSaveSettings: (AppSettings) -> Unit,
    onTestCpa: ((Boolean, String) -> Unit) -> Unit,
    cloudUserEmail: String = "",
    cloudUserName: String = "",
    cloudSummaryState: com.example.ui.CloudUiState<com.example.ui.CloudSummaryCounts>? = null,
    cloudSyncAction: com.example.ui.CloudSyncActionStatus? = null,
    onCloudBackup: (() -> Unit)? = null,
    onCloudRestore: (() -> Unit)? = null,
    onSignOut: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var waitBetweenTasksStr by remember(currentSettings.waitBetweenTasks) { mutableStateOf(currentSettings.waitBetweenTasks.toString()) }
    var cycleIntervalMinStr by remember(currentSettings.cycleIntervalMinSec) { mutableStateOf(currentSettings.cycleIntervalMinSec.toString()) }
    var cycleIntervalMaxStr by remember(currentSettings.cycleIntervalMaxSec) { mutableStateOf(currentSettings.cycleIntervalMaxSec.toString()) }
    var cpaUserId by remember(currentSettings.cpaUserId) { mutableStateOf(currentSettings.cpaUserId) }
    var cpaApiKey by remember(currentSettings.cpaApiKey) { mutableStateOf(currentSettings.cpaApiKey) }

    var captchaProvider by remember(currentSettings.captchaProvider) { mutableStateOf(currentSettings.captchaProvider) }
    var captchaApiKey by remember(currentSettings.captchaApiKey) { mutableStateOf(currentSettings.captchaApiKey) }

    var proxyAutoRotate by remember(currentSettings.proxyAutoRotate) { mutableStateOf(currentSettings.proxyAutoRotate) }
    var webrtcMode by remember(currentSettings.webrtcMode, currentSettings.disableWebRtc) {
        mutableStateOf(if (currentSettings.disableWebRtc) "disabled" else currentSettings.webrtcMode)
    }
    var disableWebRtc by remember(currentSettings.disableWebRtc, currentSettings.webrtcMode) {
        mutableStateOf(currentSettings.disableWebRtc || currentSettings.webrtcMode == "disabled")
    }
    var webrtcCustomIp by remember(currentSettings.webrtcCustomIp) { mutableStateOf(currentSettings.webrtcCustomIp) }
    var forceProxyDns by remember(currentSettings.forceProxyDns) { mutableStateOf(currentSettings.forceProxyDns) }

    var cpaLockerAutoTrigger by remember(currentSettings.cpaLockerAutoTrigger) { mutableStateOf(currentSettings.cpaLockerAutoTrigger) }
    var cpaLockerDefaultId by remember(currentSettings.cpaLockerDefaultId) { mutableStateOf(currentSettings.cpaLockerDefaultId) }
    var cpaLockerAutoInjectIfMissing by remember(currentSettings.cpaLockerAutoInjectIfMissing) { mutableStateOf(currentSettings.cpaLockerAutoInjectIfMissing) }

    // Human Simulation Intelligence & Inter-Stage Waiting state
    var humanSimulationEnabled by remember(currentSettings.humanSimulationEnabled) {
        mutableStateOf(currentSettings.humanSimulationEnabled)
    }
    var humanSimulationProfile by remember(currentSettings.humanSimulationProfile) {
        mutableStateOf(currentSettings.humanSimulationProfile)
    }
    var stageWaitMinStr by remember(currentSettings.stageTransitionWaitMinSec) {
        mutableStateOf(currentSettings.stageTransitionWaitMinSec.toString())
    }
    var stageWaitMaxStr by remember(currentSettings.stageTransitionWaitMaxSec) {
        mutableStateOf(currentSettings.stageTransitionWaitMaxSec.toString())
    }
    var humanTypingSimulation by remember(currentSettings.humanTypingSimulation) {
        mutableStateOf(currentSettings.humanTypingSimulation)
    }
    var humanPointerAndTouchPaths by remember(currentSettings.humanPointerAndTouchPaths) {
        mutableStateOf(currentSettings.humanPointerAndTouchPaths)
    }
    var humanReadingPauseBeforeAction by remember(currentSettings.humanReadingPauseBeforeAction) {
        mutableStateOf(currentSettings.humanReadingPauseBeforeAction)
    }
    var humanScrollAndGazeSimulation by remember(currentSettings.humanScrollAndGazeSimulation) {
        mutableStateOf(currentSettings.humanScrollAndGazeSimulation)
    }

    var emailSourceMode by remember(currentSettings.emailSourceMode) {
        mutableStateOf(currentSettings.emailSourceMode)
    }

    var isTestingCpa by remember { mutableStateOf(false) }
    var cpaTestResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CpaBg)
            .testTag("settings_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Firebase Cloud Sync & Google Account Card
        if (onSignOut != null || onCloudBackup != null) {
            item {
                SettingsCard(title = "FIREBASE CLOUD SYNC & ACCOUNT", icon = Icons.Default.CloudDone) {
                    val accountLabel = cloudUserName.ifBlank { cloudUserEmail }.ifBlank { "Google Account" }
                    Text(
                        text = accountLabel,
                        color = CpaText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (cloudUserEmail.isNotBlank() && cloudUserEmail != accountLabel) {
                        Text(
                            text = cloudUserEmail,
                            color = CpaTextMuted,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    when (cloudSummaryState) {
                        is com.example.ui.CloudUiState.Loading -> {
                            Text("جارٍ تحميل حالة السحابة...", color = CpaTextMuted, fontSize = 11.sp)
                        }
                        is com.example.ui.CloudUiState.Error -> {
                            Text(
                                text = "تنبيه المزامنة: ${cloudSummaryState.message}",
                                color = CpaError,
                                fontSize = 11.sp
                            )
                        }
                        is com.example.ui.CloudUiState.Success -> {
                            val c = cloudSummaryState.data
                            Text(
                                text = "السحابة: ${c.tasksCount} مهمة • ${c.templatesCount} قالب • ${c.offerClicksCount} عرض • ${c.scriptsCount} سكربت • ${c.emailsCount} بريد",
                                color = CpaSuccess,
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        null -> {
                            Text("غير متصل بالسحابة حالياً", color = CpaTextDim, fontSize = 11.sp)
                        }
                    }

                    if (!cloudSyncAction?.message.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = cloudSyncAction?.message.orEmpty(),
                            color = if (cloudSyncAction?.isError == true) CpaError else CpaPrimary,
                            fontSize = 11.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onCloudBackup != null) {
                            Button(
                                onClick = onCloudBackup,
                                enabled = cloudSyncAction?.isBusy != true,
                                colors = ButtonDefaults.buttonColors(containerColor = CpaPrimary, contentColor = Color.Black),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f).testTag("cloud_backup_button")
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = "نسخ احتياطي", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("رفع للسحابة", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (onCloudRestore != null) {
                            OutlinedButton(
                                onClick = onCloudRestore,
                                enabled = cloudSyncAction?.isBusy != true,
                                border = androidx.compose.foundation.BorderStroke(1.dp, CpaPrimaryBorder),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f).testTag("cloud_restore_button")
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = "استعادة", tint = CpaPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("استعادة", color = CpaPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (onSignOut != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onSignOut,
                            border = androidx.compose.foundation.BorderStroke(1.dp, CpaError.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "تسجيل الخروج", tint = CpaError, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تسجيل الخروج (Sign Out)", color = CpaError, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Email Source Mode Selector Card
        item {
            SettingsCard(title = "EMAIL SOURCE MODE • مصدر الإيميل", icon = Icons.Default.Email) {
                Text(
                    text = "اختر كيفية توفير البريد الإلكتروني تلقائياً عند تنفيذ المهام أو توليد الهوية الجديدة:",
                    color = CpaTextMuted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
                Spacer(modifier = Modifier.height(10.dp))

                val emailOptions = listOf(
                    Triple("pool", "من القائمة", "Email Pool"),
                    Triple("temp_mail", "إيميل مؤقت", "Temp Mail + OTP"),
                    Triple("random", "عشوائي", "قائمة أو مؤقت")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    emailOptions.forEach { (modeVal, titleAr, subText) ->
                        val isSel = emailSourceMode == modeVal
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSel) CpaPrimaryDim else CpaCardElevated)
                                .border(
                                    width = if (isSel) 1.3.dp else 0.8.dp,
                                    color = if (isSel) CpaPrimary else CpaBorder,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    emailSourceMode = modeVal
                                    onSaveSettings(currentSettings.copy(emailSourceMode = modeVal))
                                }
                                .padding(horizontal = 6.dp, vertical = 10.dp)
                                .testTag("email_source_$modeVal"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = titleAr,
                                color = if (isSel) CpaPrimary else CpaText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = subText,
                                color = if (isSel) CpaPrimary.copy(alpha = 0.85f) else CpaTextDim,
                                fontSize = 9.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                val modeDesc = when (emailSourceMode) {
                    "temp_mail" -> "ينشئ بريداً مؤقتاً احترافياً باسم ولقب الهوية الحالية، مع مراقبة وتفعيل الروابط وملء كود OTP تلقائياً."
                    "random" -> "يختار عشوائياً في كل مهمة بين بريد من قائمة الإيميلات أو إنشاء بريد مؤقت تلقائي مع تفعيل وOTP."
                    else -> "يستخدم الإيميلات المحفوظة في قائمة الإيميلات بالترتيب (مع توليد بريد بديل إن فرغت القائمة)."
                }
                Text(
                    text = modeDesc,
                    color = if (emailSourceMode == "temp_mail") CpaSuccess else CpaTextDim,
                    fontSize = 10.sp,
                    lineHeight = 14.sp
                )
            }
        }

        // Human Simulation Intelligence & Inter-Stage Waiting Card
        item {
            SettingsCard(title = "HUMAN SIMULATION INTELLIGENCE & STAGE WAITING", icon = Icons.Default.Security) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "تفعيل ذكاء المحاكاة البشرية الشامل (Full Human AI)",
                            color = CpaPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "محاكاة متكاملة للتفكير البشري، الانتظار بين المراحل، الكتابة التدريجية، ومسارات الماوس/اللمس الطبيعية.",
                            color = CpaTextMuted,
                            fontSize = 10.sp,
                            lineHeight = 13.sp
                        )
                    }
                    Switch(
                        checked = humanSimulationEnabled,
                        onCheckedChange = { humanSimulationEnabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CpaPrimary,
                            checkedTrackColor = CpaPrimaryBorder
                        ),
                        modifier = Modifier.testTag("human_simulation_master_switch")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("نمط الشخصية والإيقاع البشري (Human Rhythm Profile)", color = CpaTextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))

                val profiles = listOf(
                    Triple("careful", "🐢 حذر وهادئ", "تأني عميق بين المراحل"),
                    Triple("natural", "🧑 بشري طبيعي", "توازن مثالي وواقعي"),
                    Triple("fast_human", "⚡ بشري سريع", "متمرس وحيوي")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    profiles.forEach { (key, titleAr, subAr) ->
                        val selected = humanSimulationProfile == key
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) CpaPrimaryDim else CpaCardElevated)
                                .border(
                                    width = if (selected) 1.2.dp else 0.8.dp,
                                    color = if (selected) CpaPrimary else CpaBorder,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { humanSimulationProfile = key }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = titleAr,
                                color = if (selected) CpaPrimary else CpaText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = subAr,
                                color = CpaTextDim,
                                fontSize = 9.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "⏳ الانتظار الذكي بين كل مرحلة وأخرى (Inter-Stage Waiting)",
                    color = CpaPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "فاصل انتظار بشري متغير تلقائياً بين مراحل التجهيز ⬅ الشبكة ⬅ الهوية ⬅ فتح المتصفح ⬅ اللوكر ⬅ صفحة العرض ⬅ فحص الليد.",
                    color = CpaTextMuted,
                    fontSize = 10.sp,
                    lineHeight = 13.sp
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("أقل انتظار للمرحلة (ثانية)", color = CpaTextMuted, fontSize = 10.5.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = stageWaitMinStr,
                            onValueChange = { stageWaitMinStr = it.filter { c -> c.isDigit() } },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CpaPrimary,
                                unfocusedBorderColor = CpaBorder,
                                focusedTextColor = CpaText,
                                unfocusedTextColor = CpaText
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("stage_wait_min_input")
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text("أقصى انتظار للمرحلة (ثانية)", color = CpaTextMuted, fontSize = 10.5.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = stageWaitMaxStr,
                            onValueChange = { stageWaitMaxStr = it.filter { c -> c.isDigit() } },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CpaPrimary,
                                unfocusedBorderColor = CpaBorder,
                                focusedTextColor = CpaText,
                                unfocusedTextColor = CpaText
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("stage_wait_max_input")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                // Fine-grained human biomechanics toggles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("⌨️ الكتابة البشرية حرفاً بحرف (Keystroke Cadence)", color = CpaText, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        Text("محاكاة ضغطات المفاتيح المتدرجة وسرعة الطباعة الطبيعية داخل الحقول.", color = CpaTextDim, fontSize = 9.5.sp)
                    }
                    Switch(
                        checked = humanTypingSimulation,
                        onCheckedChange = { humanTypingSimulation = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = CpaPrimary, checkedTrackColor = CpaPrimaryBorder)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("🖱️ مسارات الماوس واللمس بمنحنيات Bezier وقانون Fitts", color = CpaText, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        Text("حركة مؤشر منحنية وتوزيع طبيعي لنقطة النقر بدلاً من النقر الآلي في المركز.", color = CpaTextDim, fontSize = 9.5.sp)
                    }
                    Switch(
                        checked = humanPointerAndTouchPaths,
                        onCheckedChange = { humanPointerAndTouchPaths = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = CpaPrimary, checkedTrackColor = CpaPrimaryBorder)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("👁️ وقفات القراءة والتفكير الإدراكي قبل النقر والإرسال", color = CpaText, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        Text("قراءة السؤال أو النموذج والتريث البشري قبل الضغط على أزرار المتابعة.", color = CpaTextDim, fontSize = 9.5.sp)
                    }
                    Switch(
                        checked = humanReadingPauseBeforeAction,
                        onCheckedChange = { humanReadingPauseBeforeAction = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = CpaPrimary, checkedTrackColor = CpaPrimaryBorder)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("📜 التمرير البشري التدريجي وتتبع النظر في الصفحات", color = CpaText, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        Text("تمرير ناعم للأعلى والأسفل مع توقفات قراءة طبيعية أثناء استعراض العروض.", color = CpaTextDim, fontSize = 9.5.sp)
                    }
                    Switch(
                        checked = humanScrollAndGazeSimulation,
                        onCheckedChange = { humanScrollAndGazeSimulation = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = CpaPrimary, checkedTrackColor = CpaPrimaryBorder)
                    )
                }
            }
        }

        // Automation Cooldown & Loop Cycle Timing
        item {
            SettingsCard(title = "AUTOMATION LOOP & CYCLE TIMING", icon = Icons.Default.Timer) {
                Text("Loop Cycle Interval Range (Seconds): 15 - 25s", color = CpaPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("The automation loop pauses naturally between 15 and 25 seconds between actions.", color = CpaTextMuted, fontSize = 10.5.sp)
                Spacer(modifier = Modifier.height(8.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Min Cycle (Sec)", color = CpaTextMuted, fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = cycleIntervalMinStr,
                            onValueChange = { cycleIntervalMinStr = it.filter { c -> c.isDigit() } },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CpaPrimary,
                                unfocusedBorderColor = CpaBorder,
                                focusedTextColor = CpaText,
                                unfocusedTextColor = CpaText
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text("Max Cycle (Sec)", color = CpaTextMuted, fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = cycleIntervalMaxStr,
                            onValueChange = { cycleIntervalMaxStr = it.filter { c -> c.isDigit() } },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CpaPrimary,
                                unfocusedBorderColor = CpaBorder,
                                focusedTextColor = CpaText,
                                unfocusedTextColor = CpaText
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("Wait Time Between Campaign Tasks (seconds)", color = CpaTextMuted, fontSize = 11.sp)
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = waitBetweenTasksStr,
                    onValueChange = { waitBetweenTasksStr = it.filter { c -> c.isDigit() } },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CpaPrimary,
                        unfocusedBorderColor = CpaBorder,
                        focusedTextColor = CpaText,
                        unfocusedTextColor = CpaText
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // CPA Grip Postback & Verification
        item {
            SettingsCard(title = "CPA GRIP API INTEGRATION", icon = Icons.Default.Api) {
                Text("User ID", color = CpaTextMuted, fontSize = 11.sp)
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = cpaUserId,
                    onValueChange = { cpaUserId = it },
                    placeholder = { Text("e.g. 123456", color = CpaTextDim) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CpaPrimary,
                        unfocusedBorderColor = CpaBorder,
                        focusedTextColor = CpaText,
                        unfocusedTextColor = CpaText
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text("API / RSS Key", color = CpaTextMuted, fontSize = 11.sp)
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = cpaApiKey,
                    onValueChange = { cpaApiKey = it },
                    placeholder = { Text("e.g. a1b2c3d4e5f6...", color = CpaTextDim) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CpaPrimary,
                        unfocusedBorderColor = CpaBorder,
                        focusedTextColor = CpaText,
                        unfocusedTextColor = CpaText
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = {
                            isTestingCpa = true
                            onTestCpa { success, msg ->
                                isTestingCpa = false
                                cpaTestResult = Pair(success, msg)
                            }
                        },
                        border = androidx.compose.foundation.BorderStroke(1.dp, CpaPrimaryBorder),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        if (isTestingCpa) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = CpaPrimary)
                        } else {
                            Text("Test CPA Connection", color = CpaPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    cpaTestResult?.let { (ok, msg) ->
                        Text(
                            text = if (ok) "Connected!" else "Check credentials",
                            color = if (ok) CpaSuccess else CpaError,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Captcha Solver
        item {
            SettingsCard(title = "CAPTCHA SOLVER SERVICE", icon = Icons.Default.Security) {
                Text("Provider", color = CpaTextMuted, fontSize = 11.sp)
                Spacer(modifier = Modifier.height(6.dp))

                val providers = listOf("none", "2captcha", "anticaptcha", "capsolver")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    providers.forEach { prov ->
                        val isSel = captchaProvider == prov
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSel) CpaPrimaryDim else CpaCardElevated)
                                .border(1.dp, if (isSel) CpaPrimary else CpaBorder, RoundedCornerShape(6.dp))
                                .clickable { captchaProvider = prov }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (prov == "none") "None" else prov.replaceFirstChar { it.uppercase() },
                                color = if (isSel) CpaPrimary else CpaTextMuted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (captchaProvider != "none") {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("API Key", color = CpaTextMuted, fontSize = 11.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = captchaApiKey,
                        onValueChange = { captchaApiKey = it },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CpaPrimary,
                            unfocusedBorderColor = CpaBorder,
                            focusedTextColor = CpaText,
                            unfocusedTextColor = CpaText
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Proxy & Network Spoofing Configuration
        item {
            SettingsCard(title = "PROXY & NETWORK SPOOFING", icon = Icons.Default.Router) {
                // Active Proxy Display
                val hasProxy = currentSettings.proxyType != "none" && currentSettings.proxyHost.isNotBlank()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (hasProxy) CpaPrimaryDim else CpaCardElevated)
                        .border(1.dp, if (hasProxy) CpaPrimaryBorder else CpaBorder, RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (hasProxy) CpaSuccess else CpaWarning)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (hasProxy) "Active Proxy: ${currentSettings.proxyType.uppercase()} · ${currentSettings.proxyHost}:${currentSettings.proxyPort}" else "No Active Proxy Configured",
                                color = if (hasProxy) CpaPrimary else CpaTextMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Proxies, credentials, and auto-fetching lists are configured and tested in the dedicated 'Proxies' screen.",
                            color = CpaTextDim,
                            fontSize = 11.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Auto-Rotate IP Per Task", color = CpaText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("Rotates to next proxy in pool automatically every run", color = CpaTextDim, fontSize = 11.sp)
                    }
                    Switch(
                        checked = proxyAutoRotate,
                        onCheckedChange = { proxyAutoRotate = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CpaPrimary,
                            checkedTrackColor = CpaPrimaryBorder
                        )
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Force DNS Through Proxy", color = CpaText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(CpaSuccess.copy(alpha = 0.15f))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text("Zero Leak", color = CpaSuccess, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text("Routes all DNS queries through remote proxy, disabling Google Safe Browsing and speculative prefetching", color = CpaTextDim, fontSize = 10.sp, lineHeight = 13.sp)
                    }
                    Switch(
                        checked = forceProxyDns,
                        onCheckedChange = { forceProxyDns = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CpaPrimary,
                            checkedTrackColor = CpaPrimaryBorder
                        )
                    )
                }
            }
        }

        // WebRTC Configuration & Master "Désactiver WebRTC" Switch
        item {
            SettingsCard(title = "WEBRTC IP & LEAK PROTECTION (DÉSACTIVER WEBRTC)", icon = Icons.Default.Security) {
                // Master Open/Close Switch: Désactiver WebRTC
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (disableWebRtc) CpaError.copy(alpha = 0.14f) else CpaCardElevated)
                        .border(1.dp, if (disableWebRtc) CpaError else CpaPrimaryBorder, RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Désactiver WebRTC",
                                    color = if (disableWebRtc) CpaError else CpaPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (disableWebRtc) CpaError else CpaSuccess.copy(alpha = 0.2f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (disableWebRtc) "DÉSACTIVÉ (ON)" else "SPOOF ACTIF (OFF)",
                                        color = if (disableWebRtc) Color.White else CpaSuccess,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "مفتاح فتح وغلق WebRTC: عند التفعيل يتم إيقاف وتعطيل WebRTC بالكامل (RTCPeerConnection / UDP / STUN) في جميع الصفحات والإطارات فوراً.",
                                color = CpaTextDim,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = disableWebRtc,
                            onCheckedChange = { isDisabled ->
                                disableWebRtc = isDisabled
                                webrtcMode = if (isDisabled) "disabled" else "spoof"
                                val immediateSettings = currentSettings.copy(
                                    disableWebRtc = isDisabled,
                                    webrtcMode = webrtcMode
                                )
                                onSaveSettings(immediateSettings)
                                Toast.makeText(
                                    context,
                                    if (isDisabled) "🔇 Désactiver WebRTC: مفعل (تم إيقاف WebRTC بالكامل)" else "🛡️ Désactiver WebRTC: مغلق (وضع محاكاة IP البروكسي)",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier.testTag("disable_webrtc_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = CpaError,
                                uncheckedThumbColor = CpaPrimary,
                                uncheckedTrackColor = CpaCard
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text("WebRTC IP Mode (Advanced Selection)", color = CpaTextMuted, fontSize = 11.sp)
                Spacer(modifier = Modifier.height(6.dp))

                val webrtcOptions = listOf(
                    "spoof" to "Spoof Proxy IP",
                    "disabled" to "Désactiver WebRTC",
                    "real" to "Native WebRTC"
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    webrtcOptions.forEach { (modeVal, label) ->
                        val isSel = webrtcMode == modeVal
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSel) CpaPrimaryDim else CpaCardElevated)
                                .border(1.dp, if (isSel) CpaPrimary else CpaBorder, RoundedCornerShape(6.dp))
                                .clickable {
                                    webrtcMode = modeVal
                                    disableWebRtc = (modeVal == "disabled")
                                    onSaveSettings(
                                        currentSettings.copy(
                                            webrtcMode = webrtcMode,
                                            disableWebRtc = disableWebRtc
                                        )
                                    )
                                }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (isSel) CpaPrimary else CpaTextMuted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (webrtcMode == "spoof") {
                    Text("Custom WebRTC IP (Optional Override)", color = CpaTextMuted, fontSize = 11.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = webrtcCustomIp,
                        onValueChange = { webrtcCustomIp = it },
                        placeholder = { Text("Auto-detect from extracted Proxy IP", color = CpaTextDim) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CpaPrimary,
                            unfocusedBorderColor = CpaBorder,
                            focusedTextColor = CpaText,
                            unfocusedTextColor = CpaText
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "When left empty, WebRTC STUN/ICE candidates automatically reflect the active extracted Proxy IP on BrowserLeaks and Whoer.",
                        color = CpaTextDim,
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    )
                } else if (webrtcMode == "disabled") {
                    Text(
                        text = "WebRTC APIs (RTCPeerConnection) are completely stripped and neutralized. Websites see WebRTC as unsupported.",
                        color = CpaWarning,
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    )
                } else {
                    Text(
                        text = "Native Android WebView WebRTC without modification. May bypass proxy over direct cellular/Wi-Fi UDP.",
                        color = CpaError,
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    )
                }
            }
        }

        // CPA Content Locker & Script Integration
        item {
            SettingsCard(title = "CPA CONTENT LOCKER & SCRIPT ENGINE", icon = Icons.Default.LockOpen) {
                Text("Default Locker ID", color = CpaTextMuted, fontSize = 11.sp)
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = cpaLockerDefaultId,
                    onValueChange = { cpaLockerDefaultId = it.trim() },
                    placeholder = { Text("e.g. 1741238", color = CpaTextDim) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CpaPrimary,
                        unfocusedBorderColor = CpaBorder,
                        focusedTextColor = CpaText,
                        unfocusedTextColor = CpaText
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Controls default ID used for alignmentfiles.com / cpagrip script_include.php. Can be overridden per page.",
                    color = CpaTextDim,
                    fontSize = 10.sp,
                    lineHeight = 14.sp
                )

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Trigger Locker (call_locker)", color = CpaText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("Unblocks document.write, ensures jQuery exists, and triggers call_locker() automatically when detected.", color = CpaTextDim, fontSize = 10.sp, lineHeight = 13.sp)
                    }
                    Switch(
                        checked = cpaLockerAutoTrigger,
                        onCheckedChange = { cpaLockerAutoTrigger = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CpaPrimary,
                            checkedTrackColor = CpaPrimaryBorder
                        )
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Inject Script If Missing", color = CpaText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("If the webpage doesn't already contain the locker script, injects and executes it automatically.", color = CpaTextDim, fontSize = 10.sp, lineHeight = 13.sp)
                    }
                    Switch(
                        checked = cpaLockerAutoInjectIfMissing,
                        onCheckedChange = { cpaLockerAutoInjectIfMissing = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CpaPrimary,
                            checkedTrackColor = CpaPrimaryBorder
                        )
                    )
                }
            }
        }

        // Session Purge & Privacy Reset
        item {
            SettingsCard(title = "SESSION PURGE & PRIVACY RESET", icon = Icons.Default.DeleteSweep) {
                Text(
                    text = "Clear all cached assets, cookies, and HTML5 local storage on demand to ensure previous real-IP sessions never leak tracking tokens or cached scripts across proxy rotations.",
                    color = CpaTextDim,
                    fontSize = 11.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        MainActivity.clearWebViewData(context) {
                            Toast.makeText(context, "WebView cache, cookies & storage successfully purged", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("purge_webview_data_button"),
                    border = androidx.compose.foundation.BorderStroke(1.dp, CpaError.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Purge Session", tint = CpaError)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Purge Cache, Cookies & Storage Now", color = CpaError, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
            }
        }

        // Save Button
        item {
            Button(
                onClick = {
                    val waitSec = (waitBetweenTasksStr.toIntOrNull() ?: 5).coerceIn(0, 3600)
                    val minCycle = (cycleIntervalMinStr.toIntOrNull() ?: 15).coerceIn(1, 3600)
                    val maxCycle = (cycleIntervalMaxStr.toIntOrNull() ?: 25).coerceIn(minCycle, 3600)
                    val minStage = (stageWaitMinStr.toIntOrNull() ?: 3).coerceIn(1, 30)
                    val maxStage = (stageWaitMaxStr.toIntOrNull() ?: 7).coerceIn(minStage, 45)
                    val updated = currentSettings.copy(
                        waitBetweenTasks = waitSec,
                        cycleIntervalMinSec = minCycle,
                        cycleIntervalMaxSec = maxCycle,
                        cpaUserId = cpaUserId.trim(),
                        cpaApiKey = cpaApiKey.trim(),
                        captchaProvider = captchaProvider,
                        captchaApiKey = captchaApiKey.trim(),
                        proxyAutoRotate = proxyAutoRotate,
                        webrtcMode = if (disableWebRtc) "disabled" else webrtcMode,
                        disableWebRtc = disableWebRtc || webrtcMode == "disabled",
                        webrtcCustomIp = webrtcCustomIp.trim(),
                        forceProxyDns = forceProxyDns,
                        cpaLockerAutoTrigger = cpaLockerAutoTrigger,
                        cpaLockerDefaultId = cpaLockerDefaultId.trim().ifBlank { "1741238" },
                        cpaLockerAutoInjectIfMissing = cpaLockerAutoInjectIfMissing,
                        humanSimulationEnabled = humanSimulationEnabled,
                        humanSimulationProfile = humanSimulationProfile,
                        stageTransitionWaitMinSec = minStage,
                        stageTransitionWaitMaxSec = maxStage,
                        humanTypingSimulation = humanTypingSimulation,
                        humanPointerAndTouchPaths = humanPointerAndTouchPaths,
                        humanReadingPauseBeforeAction = humanReadingPauseBeforeAction,
                        humanScrollAndGazeSimulation = humanScrollAndGazeSimulation,
                        emailSourceMode = emailSourceMode
                    )
                    onSaveSettings(updated)
                    Toast.makeText(context, "Settings saved successfully", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = CpaPrimary, contentColor = Color.Black),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().testTag("save_settings_button")
            ) {
                Icon(Icons.Default.Check, contentDescription = "Save")
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save Configuration", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }

        item {
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CpaCard)
            .border(1.dp, CpaBorder, RoundedCornerShape(10.dp))
            .padding(14.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = title, tint = CpaPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    color = CpaPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(CpaBorder))
            Spacer(modifier = Modifier.height(8.dp))

            content()
        }
    }
}

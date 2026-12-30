package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.GeneratedIdentity
import com.example.service.TempMailDomain
import com.example.service.TempMailMessage
import com.example.service.TempMailUiState
import com.example.ui.theme.CpaAccent
import com.example.ui.theme.CpaBg
import com.example.ui.theme.CpaBorder
import com.example.ui.theme.CpaCard
import com.example.ui.theme.CpaCardElevated
import com.example.ui.theme.CpaError
import com.example.ui.theme.CpaPrimary
import com.example.ui.theme.CpaPrimaryDim
import com.example.ui.theme.CpaSuccess
import com.example.ui.theme.CpaText
import com.example.ui.theme.CpaTextDim
import com.example.ui.theme.CpaTextMuted
import com.example.ui.theme.CpaWarning

@Composable
fun TempMailScreen(
    state: TempMailUiState,
    identity: GeneratedIdentity,
    onRefreshDomains: () -> Unit,
    onSelectDomain: (TempMailDomain) -> Unit,
    onCreateInbox: () -> Unit,
    onCheckInbox: () -> Unit,
    onSyncEmailToIdentity: (String) -> Unit,
    onFillOtpInBrowser: (String) -> Unit,
    onActivateLink: (String, Boolean) -> Unit,
    onToggleAutoPoll: (Boolean) -> Unit,
    onToggleAutoFillOtp: (Boolean) -> Unit,
    onToggleAutoActivate: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    fun copyText(label: String, text: String) {
        try {
            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText(label, text))
            Toast.makeText(context, "تم نسخ $label", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {}
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CpaBg)
            .testTag("temp_mail_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Header & Identity Link Banner
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CpaCard)
                    .border(1.dp, CpaBorder, RoundedCornerShape(12.dp))
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(CpaPrimaryDim),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.MarkEmailUnread,
                                contentDescription = "Temp Mail",
                                tint = CpaPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "TEMP MAIL الذكي",
                                color = CpaText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "الهوية الحالية: ${identity.firstName} ${identity.lastName}",
                                color = CpaPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onRefreshDomains,
                        enabled = !state.isLoadingDomains,
                        modifier = Modifier.testTag("temp_mail_refresh_domains")
                    ) {
                        if (state.isLoadingDomains) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = CpaPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = "تحديث الدومينات",
                                tint = CpaPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "يولّد بريداً احترافياً من الاسم واللقب في شاشة المعلومات عبر دومينات مجانية حية (Mail.tm • Mail.gw • 1secmail)، ويستقبل الكود أو رابط التفعيل ويمدّ المتصفح بهما تلقائياً.",
                    color = CpaTextMuted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Free domains horizontal picker
                Text(
                    text = "الدومينات المجانية المتاحة (${state.domains.size}):",
                    color = CpaTextDim,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))

                if (state.domains.isEmpty()) {
                    Text(
                        text = if (state.isLoadingDomains) "جارٍ جلب الدومينات النشطة..." else "اضغط تحديث الدومينات لجلب النطاقات المجانية الحية.",
                        color = CpaTextMuted,
                        fontSize = 11.sp
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        state.domains.forEach { domain ->
                            val isSelected = state.selectedDomain?.domain == domain.domain &&
                                state.selectedDomain.provider == domain.provider
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) CpaPrimaryDim else CpaCardElevated)
                                    .border(
                                        1.dp,
                                        if (isSelected) CpaPrimary else CpaBorder,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onSelectDomain(domain) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Column {
                                    Text(
                                        text = "@${domain.domain}",
                                        color = if (isSelected) CpaPrimary else CpaText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = domain.provider.displayName,
                                        color = CpaTextDim,
                                        fontSize = 9.sp
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = onCreateInbox,
                    enabled = !state.isCreatingInbox,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CpaPrimary,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("temp_mail_create_button")
                ) {
                    if (state.isCreatingInbox) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.Black,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("جارٍ إنشاء الصندوق...", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    } else {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "إنشاء إيميل احترافي من (${identity.firstName} ${identity.lastName})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!state.statusMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = state.statusMessage,
                        color = CpaSuccess,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (!state.errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = state.errorMessage,
                        color = CpaError,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // 2. Active Inbox Card
        state.activeInbox?.let { inbox ->
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CpaCard)
                        .border(1.dp, CpaPrimary.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "الصندوق النشط (${inbox.provider.displayName})",
                            color = CpaPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${state.messages.size} رسائل",
                            color = CpaTextMuted,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(CpaCardElevated)
                            .border(1.dp, CpaBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Email, contentDescription = null, tint = CpaSuccess, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = inbox.address,
                            color = CpaText,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = { copyText("البريد المؤقت", inbox.address) },
                            modifier = Modifier.testTag("temp_mail_copy_address")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "نسخ الإيميل", tint = CpaPrimary, modifier = Modifier.size(18.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCheckInbox,
                            enabled = !state.isCheckingInbox,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("temp_mail_check_inbox")
                        ) {
                            if (state.isCheckingInbox) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = CpaPrimary, strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Sync, contentDescription = null, tint = CpaPrimary, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("فحص البريد", color = CpaPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = { onSyncEmailToIdentity(inbox.address) },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = CpaSuccess, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ربط بالمعلومات", color = CpaSuccess, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Smart automation toggles
                    TempMailToggleRow(
                        title = "فحص تلقائي للوارد (كل 8 ثوانٍ)",
                        checked = state.autoPollEnabled,
                        onCheckedChange = onToggleAutoPoll
                    )
                    TempMailToggleRow(
                        title = "ملء كود التحقق (OTP) في المتصفح تلقائياً",
                        checked = state.autoFillOtpEnabled,
                        onCheckedChange = onToggleAutoFillOtp
                    )
                    TempMailToggleRow(
                        title = "تفعيل روابط التأكيد الواردة تلقائياً",
                        checked = state.autoActivateLinksEnabled,
                        onCheckedChange = onToggleAutoActivate
                    )

                    if (!state.lastFilledCode.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "آخر كود تم ملؤه تلقائياً: ${state.lastFilledCode}",
                            color = CpaSuccess,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    if (!state.lastActivatedUrl.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "آخر رابط تم تفعيله: ${state.lastActivatedUrl}",
                            color = CpaAccent,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 3. Messages Section
        item {
            Text(
                text = "الرسائل المستلمة (${state.messages.size})",
                color = CpaTextDim,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (state.messages.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CpaCard)
                        .border(1.dp, CpaBorder, RoundedCornerShape(12.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.MarkEmailUnread,
                        contentDescription = null,
                        tint = CpaTextMuted,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (state.activeInbox == null) {
                            "أنشئ صندوق بريد مؤقت أعلاه لبدء استقبال الأكواد وروابط التفعيل."
                        } else {
                            "لا توجد رسائل بعد. استخدم البريد في المتصفح وسيظهر الكود أو رابط التفعيل هنا تلقائياً."
                        },
                        color = CpaTextMuted,
                        fontSize = 11.5.sp
                    )
                }
            }
        } else {
            items(state.messages, key = { it.id }) { msg ->
                TempMailMessageCard(
                    message = msg,
                    onCopyCode = { copyText("كود التحقق", it) },
                    onFillOtp = onFillOtpInBrowser,
                    onActivateLink = onActivateLink
                )
            }
        }
    }
}

@Composable
private fun TempMailToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = CpaText,
            fontSize = 11.5.sp,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = CpaPrimary
            )
        )
    }
}

@Composable
private fun TempMailMessageCard(
    message: TempMailMessage,
    onCopyCode: (String) -> Unit,
    onFillOtp: (String) -> Unit,
    onActivateLink: (String, Boolean) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CpaCard)
            .border(1.dp, if (message.otpCodes.isNotEmpty() || message.activationLinks.isNotEmpty()) CpaSuccess.copy(alpha = 0.45f) else CpaBorder, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = message.subject.ifBlank { "(بدون عنوان)" },
                    color = CpaText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = message.from,
                    color = CpaTextMuted,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { expanded = !expanded }) {
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "إخفاء التفاصيل" else "عرض الرسالة",
                    tint = CpaTextMuted
                )
            }
        }

        // Extracted OTP codes
        if (message.otpCodes.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            message.otpCodes.forEach { code ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(CpaSuccess.copy(alpha = 0.14f))
                        .border(1.dp, CpaSuccess.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Pin, contentDescription = null, tint = CpaSuccess, modifier = Modifier.size(16.dp))
                    Text(
                        text = code,
                        color = CpaSuccess,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onCopyCode(code) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "نسخ الكود", tint = CpaText, modifier = Modifier.size(18.dp))
                    }
                    Button(
                        onClick = { onFillOtp(code) },
                        colors = ButtonDefaults.buttonColors(containerColor = CpaSuccess, contentColor = Color.Black),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("ملء في المتصفح", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Extracted Activation Links
        if (message.activationLinks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            message.activationLinks.forEach { url ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(CpaPrimaryDim)
                        .border(1.dp, CpaPrimary.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Link, contentDescription = null, tint = CpaPrimary, modifier = Modifier.size(16.dp))
                    Text(
                        text = url,
                        color = CpaPrimary,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onActivateLink(url, true) }) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "فتح وتفعيل في المتصفح",
                            tint = CpaPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Button(
                        onClick = { onActivateLink(url, false) },
                        colors = ButtonDefaults.buttonColors(containerColor = CpaPrimary, contentColor = Color.Black),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("تفعيل", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                Text(
                    text = message.textBody.ifBlank { message.intro }.ifBlank { "(لا يوجد نص)" },
                    color = CpaTextMuted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

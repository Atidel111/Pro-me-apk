package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.ui.theme.CpaAccent
import com.example.ui.theme.CpaAccentDim
import com.example.ui.theme.CpaBg
import com.example.ui.theme.CpaBorder
import com.example.ui.theme.CpaCard
import com.example.ui.theme.CpaCardElevated
import com.example.ui.theme.CpaError
import com.example.ui.theme.CpaErrorDim
import com.example.ui.theme.CpaPrimary
import com.example.ui.theme.CpaPrimaryDim
import com.example.ui.theme.CpaSuccess
import com.example.ui.theme.CpaSuccessDim
import com.example.ui.theme.CpaText
import com.example.ui.theme.CpaTextDim
import com.example.ui.theme.CpaTextMuted
import com.example.ui.theme.CpaWarning
import com.example.ui.theme.CpaWarningDim
import com.example.util.NetworkPacket
import com.example.util.NetworkTrafficLogger

@Composable
fun NetworkPacketDetailView(
    packet: NetworkPacket,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember(packet.id) { mutableIntStateOf(0) }

    BackHandler(onBack = onClose)

    val methodColor = methodBadgeColor(packet.method)
    val statusColor = statusBadgeColor(packet)
    val queryParams = remember(packet.url) { NetworkTrafficLogger.parseQueryParams(packet.url) }
    val formParams = remember(packet.requestBody) { NetworkTrafficLogger.parseFormUrlEncoded(packet.requestBody) }
    val prettyReqBody = remember(packet.requestBody) { NetworkTrafficLogger.prettyPrintIfJson(packet.requestBody) }
    val prettyRespBody = remember(packet.responseBody) { NetworkTrafficLogger.prettyPrintIfJson(packet.responseBody) }
    val curlText = remember(packet) { NetworkTrafficLogger.buildCurlCommand(packet) }
    val transcript = remember(packet) { NetworkTrafficLogger.formatPacketTranscript(packet) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CpaBg)
            .testTag("network_packet_detail")
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CpaCard)
                .border(1.dp, CpaBorder)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("network_detail_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "العودة",
                    tint = CpaText,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DetailMiniBadge(packet.method, methodColor)
                    DetailMiniBadge(
                        text = packet.statusCode?.let { if (it == 0 && packet.isBlocked) "BLOCKED" else it.toString() } ?: "PENDING",
                        color = statusColor
                    )
                    DetailMiniBadge(packet.source.label, CpaAccent)
                    Text(
                        text = "#${packet.id}",
                        color = CpaTextDim,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = packet.host.ifBlank { packet.url },
                    color = CpaText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = { copyTextToClipboard(context, "Packet Transcript", transcript, "تم نسخ كامل تفاصيل الطلب والرد") },
                modifier = Modifier.testTag("network_detail_copy")
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "نسخ التفاصيل",
                    tint = CpaPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = { sharePlainText(context, "Network #${packet.id} ${packet.method}", transcript) },
                modifier = Modifier.testTag("network_detail_share")
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = "مشاركة",
                    tint = CpaTextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Detail sub-tabs
        val detailTabs = listOf(
            "ملخص",
            "↑ المرسل (${packet.requestHeaders.size})",
            "↓ المستقبل (${packet.responseHeaders.size})",
            "cURL / خام"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CpaCard)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            detailTabs.forEachIndexed { idx, label ->
                val active = selectedTab == idx
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) CpaPrimaryDim else CpaCardElevated)
                        .border(1.dp, if (active) CpaPrimary else CpaBorder, RoundedCornerShape(8.dp))
                        .clickable { selectedTab = idx }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) CpaPrimary else CpaTextMuted,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        HorizontalDivider(color = CpaBorder, thickness = 1.dp)

        // Content
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    DetailSectionCard(title = "الرابط الكامل (URL)", onCopy = {
                        copyTextToClipboard(context, "URL", packet.url, "تم نسخ الرابط")
                    }) {
                        SelectionContainer {
                            Text(
                                text = packet.url,
                                color = CpaPrimary,
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 16.sp
                            )
                        }
                    }

                    DetailSectionCard(title = "معلومات التبادل (Exchange Info)") {
                        KeyValueRow("الاتجاه", "${packet.direction.symbol} ${packet.direction.labelAr}")
                        KeyValueRow("المصدر", packet.source.label)
                        KeyValueRow("نوع المورد", packet.resourceType)
                        KeyValueRow("الطريقة", packet.method)
                        KeyValueRow(
                            "الحالة",
                            "${packet.statusCode ?: "PENDING"} ${packet.statusText}".trim()
                        )
                        KeyValueRow("الوقت", NetworkTrafficLogger.formatTime(packet.timestamp))
                        KeyValueRow("المدة", packet.durationMs?.let { "${it} ms" } ?: "—")
                        KeyValueRow("حجم الإرسال", NetworkTrafficLogger.formatBytes(packet.requestSizeBytes))
                        KeyValueRow("حجم الاستقبال", NetworkTrafficLogger.formatBytes(packet.responseSizeBytes))
                        KeyValueRow("النطاق", if (packet.isFirstParty) "موقع المهمة (1st-Party)" else "طرف ثالث (3rd-Party)")
                        KeyValueRow("الإطار", if (packet.isMainFrame) "الرئيسي (Main Frame)" else "فرعي / Resource")
                        packet.taskName?.let { KeyValueRow("المهمة", it) }
                        packet.tabId?.let { KeyValueRow("التبويب", it) }
                        packet.pageUrl?.takeIf { it.isNotBlank() && it != packet.url }?.let {
                            KeyValueRow("صفحة المصدر", it)
                        }
                    }

                    if (!packet.redirectUrl.isNullOrBlank()) {
                        DetailSectionCard(title = "تحويل إلى (Redirect Target)", accent = CpaWarning, onCopy = {
                            copyTextToClipboard(context, "Redirect URL", packet.redirectUrl, "تم نسخ رابط التحويل")
                        }) {
                            SelectionContainer {
                                Text(
                                    text = packet.redirectUrl,
                                    color = CpaWarning,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    if (!packet.errorMessage.isNullOrBlank()) {
                        DetailSectionCard(title = "تفاصيل الخطأ / الحظر", accent = CpaError) {
                            SelectionContainer {
                                Text(
                                    text = packet.errorMessage,
                                    color = CpaError,
                                    fontSize = 11.5.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }

                1 -> {
                    if (queryParams.isNotEmpty()) {
                        DetailSectionCard(title = "معاملات الرابط (Query Params · ${queryParams.size})") {
                            queryParams.forEach { (k, v) ->
                                KeyValueRow(k, v, keyColor = CpaPrimary)
                            }
                        }
                    }

                    DetailSectionCard(
                        title = "ترويسات الإرسال (Request Headers · ${packet.requestHeaders.size})",
                        onCopy = {
                            val txt = packet.requestHeaders.entries.joinToString("\n") { "${it.key}: ${it.value}" }
                            copyTextToClipboard(context, "Request Headers", txt, "تم نسخ ترويسات الإرسال")
                        }
                    ) {
                        if (packet.requestHeaders.isEmpty()) {
                            Text("لا توجد ترويسات مسجلة لهذا الطلب.", color = CpaTextMuted, fontSize = 11.sp)
                        } else {
                            packet.requestHeaders.forEach { (k, v) ->
                                val highlight = k.equals("Cookie", true) ||
                                    k.equals("Authorization", true) ||
                                    k.equals("Referer", true) ||
                                    k.equals("User-Agent", true)
                                KeyValueRow(k, v, keyColor = if (highlight) CpaWarning else CpaTextMuted)
                            }
                        }
                    }

                    if (formParams.isNotEmpty()) {
                        DetailSectionCard(title = "بيانات النموذج المحللة (Parsed Form Data · ${formParams.size})") {
                            formParams.forEach { (k, v) ->
                                KeyValueRow(k, v, keyColor = CpaSuccess)
                            }
                        }
                    }

                    DetailSectionCard(
                        title = "محتوى الإرسال (Request Body · ${NetworkTrafficLogger.formatBytes(packet.requestBody.toByteArray(Charsets.UTF_8).size.toLong())})",
                        onCopy = if (packet.requestBody.isNotBlank()) {
                            { copyTextToClipboard(context, "Request Body", prettyReqBody, "تم نسخ محتوى الإرسال") }
                        } else null
                    ) {
                        if (packet.requestBody.isBlank()) {
                            Text("لا يوجد محتوى مُرسل (Body فارغ).", color = CpaTextMuted, fontSize = 11.sp)
                        } else {
                            SelectionContainer {
                                Text(
                                    text = prettyReqBody,
                                    color = CpaText,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    }
                }

                2 -> {
                    DetailSectionCard(
                        title = "ترويسات الاستقبال (Response Headers · ${packet.responseHeaders.size})",
                        onCopy = {
                            val txt = packet.responseHeaders.entries.joinToString("\n") { "${it.key}: ${it.value}" }
                            copyTextToClipboard(context, "Response Headers", txt, "تم نسخ ترويسات الرد")
                        }
                    ) {
                        if (packet.responseHeaders.isEmpty()) {
                            Text(
                                text = if (packet.isPending) "في انتظار وصول الرد..." else "لا توجد ترويسات رد متاحة من طبقة WebView لهذا المورد.",
                                color = CpaTextMuted,
                                fontSize = 11.sp
                            )
                        } else {
                            packet.responseHeaders.forEach { (k, v) ->
                                val isSetCookie = k.equals("Set-Cookie", true) || k.equals("Location", true)
                                KeyValueRow(k, v, keyColor = if (isSetCookie) CpaSuccess else CpaTextMuted)
                            }
                        }
                    }

                    DetailSectionCard(
                        title = "محتوى الرد (Response Body · ${packet.responseBody.length} حرف)",
                        onCopy = if (packet.responseBody.isNotBlank()) {
                            { copyTextToClipboard(context, "Response Body", prettyRespBody, "تم نسخ محتوى الرد") }
                        } else null
                    ) {
                        if (packet.responseBody.isBlank()) {
                            Text(
                                text = when {
                                    packet.isBlocked -> "الطلب محظور بواسطة الدرع — لم يتم استقبال رد."
                                    packet.isPending -> "في انتظار استلام الرد..."
                                    packet.source == com.example.util.PacketSource.WEBVIEW ->
                                        "المتصفح استهلك هذا المورد مباشرة داخل Chromium (يظهر المحتوى الكامل لطلبات Fetch / XHR / HTTP / WS / SSE / Form)."
                                    else -> "لا يوجد محتوى نصي في الرد."
                                },
                                color = CpaTextMuted,
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                        } else {
                            SelectionContainer {
                                Text(
                                    text = prettyRespBody,
                                    color = CpaText,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    }
                }

                3 -> {
                    DetailSectionCard(
                        title = "أمر cURL جاهز لإعادة الإرسال",
                        onCopy = { copyTextToClipboard(context, "cURL", curlText, "تم نسخ أمر cURL") }
                    ) {
                        SelectionContainer {
                            Text(
                                text = curlText,
                                color = CpaPrimary,
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 15.sp
                            )
                        }
                    }

                    DetailSectionCard(
                        title = "السجل الخام الكامل (Raw Transcript)",
                        onCopy = { copyTextToClipboard(context, "Raw HTTP", transcript, "تم نسخ السجل الخام") }
                    ) {
                        SelectionContainer {
                            Text(
                                text = transcript,
                                color = CpaText,
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun DetailSectionCard(
    title: String,
    accent: Color = CpaBorder,
    onCopy: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CpaCard)
            .border(1.dp, accent, RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                color = if (accent == CpaBorder) CpaText else accent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (onCopy != null) {
                IconButton(onClick = onCopy) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "نسخ",
                        tint = CpaPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        content()
    }
}

@Composable
private fun KeyValueRow(
    key: String,
    value: String,
    keyColor: Color = CpaTextMuted
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = key,
            color = keyColor,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.width(105.dp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        SelectionContainer(modifier = Modifier.weight(1f)) {
            Text(
                text = value,
                color = CpaText,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 14.sp
            )
        }
    }
}

@Composable
internal fun DetailMiniBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

internal fun methodBadgeColor(method: String): Color = when (method.uppercase()) {
    "GET" -> CpaPrimary
    "POST" -> CpaWarning
    "PUT", "PATCH" -> CpaAccent
    "DELETE" -> CpaError
    "WS", "SSE" -> Color(0xFFC084FC)
    "BEACON" -> Color(0xFF2DD4BF)
    "FORM" -> Color(0xFFFB923C)
    "CONNECT" -> CpaTextMuted
    else -> CpaTextMuted
}

internal fun statusBadgeColor(packet: NetworkPacket): Color {
    if (packet.isBlocked) return CpaError
    val code = packet.statusCode ?: return CpaTextMuted
    return when {
        code in 100..199 -> CpaAccent
        code in 200..299 -> CpaSuccess
        code in 300..399 -> CpaPrimary
        code in 400..499 -> CpaWarning
        code >= 500 || code == 0 -> CpaError
        else -> CpaTextMuted
    }
}

internal fun copyTextToClipboard(context: Context, label: String, text: String, toastMsg: String): Boolean {
    return try {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
        true
    } catch (_: Throwable) {
        Toast.makeText(context, "تعذر النسخ إلى الحافظة (النص كبير جداً)", Toast.LENGTH_LONG).show()
        false
    }
}

private const val MAX_CLIPBOARD_CHARS = 380_000

internal fun copyBatchReportSafely(
    context: Context,
    packets: List<com.example.util.NetworkPacket>,
    label: String = "Network Capture"
): Boolean {
    if (packets.isEmpty()) {
        Toast.makeText(context, "لا توجد طلبات لنسخها", Toast.LENGTH_SHORT).show()
        return false
    }
    val report = com.example.util.NetworkTrafficLogger.formatBatchReport(packets)
    if (report.length <= MAX_CLIPBOARD_CHARS) {
        return copyTextToClipboard(context, label, report, "تم نسخ ${packets.size} طلب ورد بنجاح")
    }
    val saved = com.example.util.NetworkTrafficLogger.exportTextReportFile(context, report)
    val notice = if (saved != null) {
        "\n\n[ملاحظة: التقرير الكامل كبير (${report.length} حرف) فتم حفظه كاملاً في: ${saved.absolutePath}]"
    } else {
        "\n\n[ملاحظة: تم اقتطاع النص لتجاوز حد الحافظة في أندرويد]"
    }
    val trimmed = report.take(MAX_CLIPBOARD_CHARS - notice.length) + notice
    val toastMsg = if (saved != null) {
        "تم نسخ أول ${MAX_CLIPBOARD_CHARS / 1000} ألف حرف وحفظ التقرير الكامل (${packets.size} عنصر)"
    } else {
        "النص كبير جداً — تم نسخ الجزء الأول من ${packets.size} طلب ورد"
    }
    return copyTextToClipboard(context, label, trimmed, toastMsg)
}

internal fun sharePlainText(context: Context, subject: String, text: String) {
    try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة سجل الشبكة"))
    } catch (_: Exception) {
    }
}

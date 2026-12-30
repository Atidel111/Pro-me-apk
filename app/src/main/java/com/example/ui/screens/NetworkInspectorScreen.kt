package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.util.NetworkPacket
import com.example.util.NetworkTrafficLogger
import com.example.util.PacketDirection
import com.example.util.PacketSource

@Composable
fun NetworkInspectorScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val allPackets by NetworkTrafficLogger.packets.collectAsState()
    val stats by NetworkTrafficLogger.stats.collectAsState()
    val config by NetworkTrafficLogger.config.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var directionFilter by remember { mutableStateOf("all") }
    var typeFilter by remember { mutableStateOf("all") }
    var methodFilter by remember { mutableStateOf("all") }
    var newestFirst by remember { mutableStateOf(true) }
    var showExportMenu by remember { mutableStateOf(false) }
    var selectedPacket by remember { mutableStateOf<NetworkPacket?>(null) }
    var copiedAllTick by remember { mutableStateOf(0) }
    var showCopiedAll by remember { mutableStateOf(false) }
    var copiedFilteredTick by remember { mutableStateOf(0) }
    var showCopiedFiltered by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(copiedAllTick) {
        if (copiedAllTick > 0) {
            showCopiedAll = true
            kotlinx.coroutines.delay(1800)
            showCopiedAll = false
        }
    }
    LaunchedEffect(copiedFilteredTick) {
        if (copiedFilteredTick > 0) {
            showCopiedFiltered = true
            kotlinx.coroutines.delay(1800)
            showCopiedFiltered = false
        }
    }

    // Keep selected packet synced if its response arrives while inspecting it!
    val currentSelected = selectedPacket?.let { sel ->
        allPackets.find { it.id == sel.id } ?: sel
    }
    if (currentSelected != null) {
        NetworkPacketDetailView(
            packet = currentSelected,
            onClose = { selectedPacket = null },
            modifier = modifier
        )
        return
    }

    val filteredPackets by remember(allPackets, searchQuery, directionFilter, typeFilter, methodFilter, newestFirst) {
        derivedStateOf {
            val q = searchQuery.trim()
            val list = allPackets.filter { p ->
                val matchDir = when (directionFilter) {
                    "send" -> p.direction == PacketDirection.SEND || p.requestBody.isNotBlank() || p.direction == PacketDirection.BIDIRECTIONAL
                    "receive" -> p.direction == PacketDirection.RECEIVE || p.direction == PacketDirection.BIDIRECTIONAL
                    "error" -> p.isError
                    "blocked" -> p.isBlocked || p.direction == PacketDirection.BLOCKED
                    else -> true
                }
                val matchType = when (typeFilter) {
                    "xhr" -> p.source == PacketSource.FETCH || p.source == PacketSource.XHR || p.resourceType == "FETCH" || p.resourceType == "XHR"
                    "doc" -> p.resourceType == "DOCUMENT" || p.resourceType == "IFRAME"
                    "form" -> p.source == PacketSource.FORM || p.resourceType == "FORM"
                    "ws" -> p.source == PacketSource.WEBSOCKET || p.source == PacketSource.EVENTSOURCE
                    "beacon" -> p.source == PacketSource.BEACON || p.resourceType == "BEACON"
                    "script" -> p.resourceType == "SCRIPT" || p.resourceType == "CSS"
                    "img" -> p.resourceType == "IMAGE" || p.resourceType == "FONT" || p.resourceType == "MEDIA"
                    "bridge" -> p.source == PacketSource.BRIDGE || p.source == PacketSource.HTTP_EXEC
                    else -> true
                }
                val matchMethod = if (methodFilter == "all") true else p.method.equals(methodFilter, ignoreCase = true)
                val matchQuery = if (q.isEmpty()) true else {
                    p.url.contains(q, ignoreCase = true) ||
                        p.method.contains(q, ignoreCase = true) ||
                        p.source.label.contains(q, ignoreCase = true) ||
                        p.resourceType.contains(q, ignoreCase = true) ||
                        (p.statusCode?.toString()?.contains(q) == true) ||
                        p.statusText.contains(q, ignoreCase = true) ||
                        p.requestBody.contains(q, ignoreCase = true) ||
                        p.responseBody.contains(q, ignoreCase = true) ||
                        (p.errorMessage?.contains(q, ignoreCase = true) == true) ||
                        p.requestHeaders.any { (k, v) -> k.contains(q, true) || v.contains(q, true) } ||
                        p.responseHeaders.any { (k, v) -> k.contains(q, true) || v.contains(q, true) }
                }
                matchDir && matchType && matchMethod && matchQuery
            }
            if (newestFirst) list.asReversed() else list
        }
    }

    LaunchedEffect(filteredPackets.size, newestFirst) {
        if (!newestFirst && filteredPackets.isNotEmpty()) {
            try { listState.animateScrollToItem(filteredPackets.lastIndex) } catch (_: Exception) {}
        }
    }

    val pulseAlpha by rememberInfiniteTransition(label = "net_pulse").animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "pulse_alpha"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CpaBg)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("network_screen")
    ) {
        // 1. Live Telemetry Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(CpaCard, Color(0xFF102029), CpaCard)
                    )
                )
                .border(1.dp, if (config.enabled) CpaPrimary.copy(alpha = 0.35f) else CpaBorder, RoundedCornerShape(12.dp))
                .padding(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.FiberManualRecord,
                            contentDescription = if (config.enabled) "تسجيل مباشر" else "متوقف",
                            tint = if (config.enabled) CpaSuccess else CpaWarning,
                            modifier = Modifier
                                .size(11.dp)
                                .alpha(if (config.enabled) pulseAlpha else 1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (config.enabled) "اعتراض الشبكة مباشر (4 طبقات)" else "الاعتراض متوقف مؤقتاً",
                            color = CpaText,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    val activeHost = NetworkTrafficLogger.activeTaskHost
                    if (!activeHost.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(CpaPrimaryDim)
                                .border(1.dp, CpaPrimary.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = activeHost,
                                color = CpaPrimary,
                                fontSize = 9.5.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // KPI counters
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MetricPill("الكل", "${stats.totalCount}", CpaPrimary, Modifier.weight(1f))
                    MetricPill("↑ إرسال", "${stats.sentCount}", CpaWarning, Modifier.weight(1f))
                    MetricPill("↓ استقبال", "${stats.receivedCount}", CpaSuccess, Modifier.weight(1f))
                    MetricPill("⚠/⊘", "${stats.errorCount}/${stats.blockedCount}", if (stats.errorCount + stats.blockedCount > 0) CpaError else CpaTextMuted, Modifier.weight(1f))
                }

                // Throughput strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "↑ ${NetworkTrafficLogger.formatBytes(stats.totalSentBytes)}  •  ↓ ${NetworkTrafficLogger.formatBytes(stats.totalReceivedBytes)}",
                        color = CpaTextMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "WS/SSE: ${stats.wsCount}  •  مهمة: ${stats.firstPartyCount}",
                        color = CpaAccent,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 2. Search + Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("بحث URL، هيدر، محتوى، حالة...", color = CpaTextDim, fontSize = 11.5.sp) },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = "بحث", tint = CpaTextMuted, modifier = Modifier.size(16.dp))
                },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "مسح البحث", tint = CpaTextMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                } else null,
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CpaPrimary,
                    unfocusedBorderColor = CpaBorder,
                    focusedTextColor = CpaText,
                    unfocusedTextColor = CpaText,
                    focusedContainerColor = CpaCard,
                    unfocusedContainerColor = CpaCard
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("network_search_input")
            )

            IconButton(
                onClick = { NetworkTrafficLogger.setCaptureEnabled(!config.enabled) },
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (config.enabled) CpaSuccess.copy(alpha = 0.14f) else CpaWarning.copy(alpha = 0.14f))
                    .border(1.dp, if (config.enabled) CpaSuccess.copy(alpha = 0.5f) else CpaWarning.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .testTag("network_pause_toggle")
            ) {
                Icon(
                    imageVector = if (config.enabled) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (config.enabled) "إيقاف مؤقت" else "استئناف الاعتراض",
                    tint = if (config.enabled) CpaSuccess else CpaWarning,
                    modifier = Modifier.size(20.dp)
                )
            }

            Box {
                IconButton(
                    onClick = { showExportMenu = true },
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(CpaCard)
                        .border(1.dp, CpaBorder, RoundedCornerShape(8.dp))
                        .testTag("network_export_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "تصدير ومشاركة",
                        tint = CpaPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = showExportMenu,
                    onDismissRequest = { showExportMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("نسخ الكل (${allPackets.size})") },
                        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                        onClick = {
                            showExportMenu = false
                            if (copyBatchReportSafely(context, allPackets, "All Network Capture")) {
                                copiedAllTick++
                            }
                        }
                    )
                    if (filteredPackets.size != allPackets.size) {
                        DropdownMenuItem(
                            text = { Text("نسخ المفلتر فقط (${filteredPackets.size})") },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                            onClick = {
                                showExportMenu = false
                                if (copyBatchReportSafely(context, filteredPackets, "Filtered Network Capture")) {
                                    copiedFilteredTick++
                                }
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("حفظ ملف HAR 1.2 (DevTools)") },
                        leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                        onClick = {
                            showExportMenu = false
                            val f = NetworkTrafficLogger.exportHarFile(context, filteredPackets)
                            if (f != null) {
                                copyTextToClipboard(context, "HAR Path", f.absolutePath, "تم حفظ HAR: ${f.name}")
                            } else {
                                Toast.makeText(context, "تعذر حفظ ملف HAR", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("نسخ مسار السجل الدائم (JSONL)") },
                        leadingIcon = { Icon(Icons.Default.WifiTethering, contentDescription = null) },
                        onClick = {
                            showExportMenu = false
                            val path = NetworkTrafficLogger.latestJsonlFile()?.absolutePath ?: "لا يوجد ملف بعد"
                            copyTextToClipboard(context, "JSONL Path", path, path)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("مشاركة التقرير") },
                        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                        onClick = {
                            showExportMenu = false
                            val report = NetworkTrafficLogger.formatBatchReport(filteredPackets.take(60))
                            sharePlainText(context, "CPA Automator Network Capture (${filteredPackets.size})", report)
                        }
                    )
                }
            }

            IconButton(
                onClick = { NetworkTrafficLogger.clear() },
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(CpaCard)
                    .border(1.dp, CpaBorder, RoundedCornerShape(8.dp))
                    .testTag("network_clear_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "مسح السجل",
                    tint = CpaTextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 2b. Dedicated One-Tap Copy All Action Bar
        val hasActiveFilter = filteredPackets.size != allPackets.size
        val copyAllEnabled = allPackets.isNotEmpty()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val allBg = when {
                showCopiedAll -> CpaSuccess.copy(alpha = 0.2f)
                copyAllEnabled -> CpaPrimaryDim
                else -> CpaCard
            }
            val allBorder = when {
                showCopiedAll -> CpaSuccess.copy(alpha = 0.7f)
                copyAllEnabled -> CpaPrimary.copy(alpha = 0.55f)
                else -> CpaBorder
            }
            val allFg = when {
                showCopiedAll -> CpaSuccess
                copyAllEnabled -> CpaPrimary
                else -> CpaTextDim
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(40.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(allBg)
                    .border(1.dp, allBorder, RoundedCornerShape(9.dp))
                    .clickable(enabled = copyAllEnabled) {
                        if (copyBatchReportSafely(context, allPackets, "All Network Capture")) {
                            copiedAllTick++
                        }
                    }
                    .padding(horizontal = 12.dp)
                    .testTag("network_copy_all_button"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (showCopiedAll) Icons.Default.Check else Icons.Default.ContentCopy,
                    contentDescription = "نسخ جميع الطلبات والردود",
                    tint = allFg,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (showCopiedAll) "تم نسخ الكل (${allPackets.size})!" else "نسخ الكل (${allPackets.size})",
                    color = allFg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (hasActiveFilter) {
                val filtEnabled = filteredPackets.isNotEmpty()
                val filtBg = when {
                    showCopiedFiltered -> CpaSuccess.copy(alpha = 0.2f)
                    filtEnabled -> CpaAccent.copy(alpha = 0.14f)
                    else -> CpaCard
                }
                val filtBorder = when {
                    showCopiedFiltered -> CpaSuccess.copy(alpha = 0.7f)
                    filtEnabled -> CpaAccent.copy(alpha = 0.55f)
                    else -> CpaBorder
                }
                val filtFg = when {
                    showCopiedFiltered -> CpaSuccess
                    filtEnabled -> CpaAccent
                    else -> CpaTextDim
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(40.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(filtBg)
                        .border(1.dp, filtBorder, RoundedCornerShape(9.dp))
                        .clickable(enabled = filtEnabled) {
                            if (copyBatchReportSafely(context, filteredPackets, "Filtered Network Capture")) {
                                copiedFilteredTick++
                            }
                        }
                        .padding(horizontal = 12.dp)
                        .testTag("network_copy_filtered_button"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (showCopiedFiltered) Icons.Default.Check else Icons.Default.ContentCopy,
                        contentDescription = "نسخ النتائج المفلترة",
                        tint = filtFg,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (showCopiedFiltered) "تم النسخ!" else "نسخ المفلتر (${filteredPackets.size})",
                        color = filtFg,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 3. Mode Toggles + Direction Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NetToggleChip(
                label = if (config.onlyTaskHost) "موقع المهمة فقط ✓" else "كل المواقع",
                active = config.onlyTaskHost,
                activeColor = CpaAccent,
                onClick = { NetworkTrafficLogger.setOnlyTaskHost(!config.onlyTaskHost) }
            )
            NetToggleChip(
                label = if (config.captureBodies) "الأجسام (Body) ✓" else "بدون Body",
                active = config.captureBodies,
                activeColor = CpaSuccess,
                onClick = { NetworkTrafficLogger.setCaptureBodies(!config.captureBodies) }
            )
            NetToggleChip(
                label = if (newestFirst) "الأحدث أولاً ↓" else "الأقدم أولاً ↑",
                active = newestFirst,
                activeColor = CpaPrimary,
                onClick = { newestFirst = !newestFirst }
            )
            Spacer(modifier = Modifier.width(2.dp))
            listOf(
                "all" to "الكل",
                "send" to "↑ إرسال",
                "receive" to "↓ استقبال",
                "error" to "⚠ أخطاء",
                "blocked" to "⊘ محظور"
            ).forEach { (id, label) ->
                NetFilterChip(
                    label = label,
                    selected = directionFilter == id,
                    onClick = { directionFilter = id }
                )
            }
        }

        // 4. Resource Type & Method Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                "all" to "الكل",
                "xhr" to "XHR/Fetch",
                "doc" to "Doc",
                "form" to "Form",
                "ws" to "WS/SSE",
                "beacon" to "Beacon",
                "script" to "JS/CSS",
                "img" to "Img/Media",
                "bridge" to "HTTP/Bridge"
            ).forEach { (id, label) ->
                NetFilterChip(
                    label = label,
                    selected = typeFilter == id,
                    selectedColor = CpaAccent,
                    onClick = { typeFilter = id }
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            listOf("all" to "ANY", "GET" to "GET", "POST" to "POST", "PUT" to "PUT", "DELETE" to "DEL").forEach { (m, label) ->
                NetFilterChip(
                    label = label,
                    selected = methodFilter == m,
                    selectedColor = CpaWarning,
                    onClick = { methodFilter = m }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 5. Packet List / Empty State
        if (filteredPackets.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CpaCard)
                    .border(1.dp, CpaBorder, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapVert,
                        contentDescription = null,
                        tint = CpaPrimary.copy(alpha = 0.65f),
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = if (allPackets.isEmpty()) "في انتظار حركة الشبكة..." else "لا توجد نتائج مطابقة للفلتر الحالي",
                        color = CpaText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (allPackets.isEmpty()) {
                            "افتح موقع المهمة في المتصفح أو شغّل مهمة — سيتم اعتراض وتسجيل كل طلب وإرسال واستقبال (Fetch / XHR / Forms / WebSocket / SSE / Beacon / WebView / Proxy Bridge) تلقائياً بدقة كاملة."
                        } else {
                            "جرّب مسح البحث أو اختيار «الكل» في الفلاتر أعلاه."
                        },
                        color = CpaTextMuted,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                items(filteredPackets, key = { it.id }) { packet ->
                    NetworkPacketRow(
                        packet = packet,
                        onClick = { selectedPacket = packet }
                    )
                }
            }
        }
    }
}

@Composable
private fun NetworkPacketRow(
    packet: NetworkPacket,
    onClick: () -> Unit
) {
    val methodColor = methodBadgeColor(packet.method)
    val statusColor = statusBadgeColor(packet)
    val borderColor = when {
        packet.isBlocked -> CpaError.copy(alpha = 0.45f)
        packet.isError -> CpaError.copy(alpha = 0.35f)
        packet.isFirstParty -> CpaPrimary.copy(alpha = 0.28f)
        else -> CpaBorder
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(CpaCard)
            .border(1.dp, borderColor, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("network_packet_row")
    ) {
        // Top row: Direction, Method, Status, Source, 1st-Party, Time
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = packet.direction.symbol,
                color = when (packet.direction) {
                    PacketDirection.SEND -> CpaWarning
                    PacketDirection.RECEIVE -> CpaSuccess
                    PacketDirection.BIDIRECTIONAL -> CpaPrimary
                    PacketDirection.BLOCKED, PacketDirection.ERROR -> CpaError
                    PacketDirection.TUNNEL -> CpaAccent
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
            DetailMiniBadge(packet.method, methodColor)
            DetailMiniBadge(
                text = packet.statusCode?.let { if (it == 0 && packet.isBlocked) "BLK" else it.toString() } ?: "…",
                color = statusColor
            )
            DetailMiniBadge(packet.source.label, CpaTextMuted)
            if (packet.isFirstParty) {
                DetailMiniBadge("مهمة", CpaPrimary)
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = NetworkTrafficLogger.formatTime(packet.timestamp),
                color = CpaTextDim,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Host + path
        Text(
            text = "${packet.host}${packet.path}",
            color = CpaText,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 14.sp
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Bottom metrics row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = packet.resourceType,
                color = CpaAccent,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )
            packet.durationMs?.let {
                Text(
                    text = "${it}ms",
                    color = if (it > 1500) CpaWarning else CpaTextMuted,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            Text(
                text = "↑${NetworkTrafficLogger.formatBytes(packet.requestSizeBytes)} ↓${NetworkTrafficLogger.formatBytes(packet.responseSizeBytes)}",
                color = CpaTextMuted,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.weight(1f))
            if (packet.hasBody) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(CpaSuccess)
                )
                Text(
                    text = "BODY",
                    color = CpaSuccess,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Compact payload / error / redirect preview
        val preview = when {
            !packet.errorMessage.isNullOrBlank() -> "⚠ ${packet.errorMessage}"
            !packet.redirectUrl.isNullOrBlank() -> "↪ ${packet.redirectUrl}"
            packet.requestBody.isNotBlank() -> "↑ ${packet.requestBody.replace('\n', ' ').take(90)}"
            packet.responseBody.isNotBlank() -> "↓ ${packet.responseBody.replace('\n', ' ').take(90)}"
            else -> ""
        }
        if (preview.isNotBlank()) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = preview,
                color = when {
                    !packet.errorMessage.isNullOrBlank() -> CpaError
                    !packet.redirectUrl.isNullOrBlank() -> CpaWarning
                    else -> CpaTextDim
                },
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MetricPill(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(CpaCardElevated)
            .border(1.dp, color.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
            .padding(vertical = 5.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            color = color,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = label,
            color = CpaTextMuted,
            fontSize = 9.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun NetFilterChip(
    label: String,
    selected: Boolean,
    selectedColor: Color = CpaPrimary,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) selectedColor.copy(alpha = 0.16f) else CpaCard)
            .border(1.dp, if (selected) selectedColor else CpaBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) selectedColor else CpaTextMuted,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun NetToggleChip(
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) activeColor.copy(alpha = 0.15f) else CpaCardElevated)
            .border(1.dp, if (active) activeColor.copy(alpha = 0.7f) else CpaBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) activeColor else CpaTextMuted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

package com.example.util

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class PacketDirection(val code: String, val labelAr: String, val symbol: String) {
    SEND("send", "إرسال", "↑"),
    RECEIVE("receive", "استقبال", "↓"),
    BIDIRECTIONAL("both", "إرسال/استقبال", "↕"),
    BLOCKED("blocked", "محظور", "⊘"),
    ERROR("error", "خطأ", "✕"),
    TUNNEL("tunnel", "نفق", "⇄")
}

enum class PacketSource(val code: String, val label: String) {
    WEBVIEW("webview", "WEBVIEW"),
    HTTP_EXEC("http_exec", "HTTP"),
    FETCH("fetch", "FETCH"),
    XHR("xhr", "XHR"),
    BEACON("beacon", "BEACON"),
    WEBSOCKET("websocket", "WS"),
    EVENTSOURCE("sse", "SSE"),
    FORM("form", "FORM"),
    BRIDGE("bridge", "BRIDGE")
}

data class NetworkPacket(
    val id: Long,
    val timestamp: Long = System.currentTimeMillis(),
    val taskName: String? = null,
    val tabId: String? = null,
    val direction: PacketDirection = PacketDirection.SEND,
    val source: PacketSource = PacketSource.WEBVIEW,
    val method: String = "GET",
    val url: String = "",
    val host: String = "",
    val path: String = "",
    val resourceType: String = "OTHER",
    val statusCode: Int? = null,
    val statusText: String = "",
    val durationMs: Long? = null,
    val requestSizeBytes: Long = 0L,
    val responseSizeBytes: Long = 0L,
    val requestHeaders: Map<String, String> = emptyMap(),
    val responseHeaders: Map<String, String> = emptyMap(),
    val requestBody: String = "",
    val responseBody: String = "",
    val isMainFrame: Boolean = false,
    val isBlocked: Boolean = false,
    val errorMessage: String? = null,
    val redirectUrl: String? = null,
    val pageUrl: String? = null,
    val correlationId: String? = null,
    val isFirstParty: Boolean = false
) {
    val isError: Boolean
        get() = !errorMessage.isNullOrBlank() || (statusCode != null && statusCode >= 400) || direction == PacketDirection.ERROR

    val isPending: Boolean
        get() = statusCode == null && !isBlocked && errorMessage.isNullOrBlank() &&
            source != PacketSource.BRIDGE && resourceType != "WEBSOCKET" && resourceType != "SSE"

    val hasBody: Boolean
        get() = requestBody.isNotBlank() || responseBody.isNotBlank()
}

data class NetworkCaptureStats(
    val totalCount: Int = 0,
    val sentCount: Int = 0,
    val receivedCount: Int = 0,
    val errorCount: Int = 0,
    val blockedCount: Int = 0,
    val pendingCount: Int = 0,
    val wsCount: Int = 0,
    val totalSentBytes: Long = 0L,
    val totalReceivedBytes: Long = 0L,
    val firstPartyCount: Int = 0
)

data class NetworkCaptureConfig(
    val enabled: Boolean = true,
    val captureBodies: Boolean = true,
    val onlyTaskHost: Boolean = false,
    val persistToFile: Boolean = true
)

/**
 * High-precision, thread-safe multi-layer Network Traffic Interceptor & Logger.
 *
 * Aggregates every HTTP/HTTPS/XHR/Fetch/Beacon/Form/WebSocket/SSE/Bridge request & response
 * from the active task's WebView session into a bounded ring buffer + rotating JSONL file,
 * with smart correlation so JS payloads (POST bodies, JSON responses) and native Chromium
 * headers (Cookie, Accept-Language, Sec-Fetch-*) enrich the same record without losing data.
 */
object NetworkTrafficLogger {

    private const val TAG = "NetworkTrafficLogger"
    private const val MAX_PACKETS = 1500
    private const val MAX_BODY_CHARS = 48_000
    private const val MAX_FILE_BYTES = 4L * 1024L * 1024L
    private const val DIR_NAME = "network_logs"
    private const val FILE_CURRENT = "network-session-0.jsonl"
    private const val FILE_PREV = "network-session-1.jsonl"
    private const val ENRICH_WINDOW_MS = 2_500L

    private val idGen = AtomicLong(1L)
    private val initialized = AtomicBoolean(false)
    private val ioExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "NetworkLogWriter").apply { isDaemon = true }
    }

    private val lock = Any()
    private val packetsList = ArrayList<NetworkPacket>(256)
    private val correlationIndex = HashMap<String, Long>()

    private val _packets = MutableStateFlow<List<NetworkPacket>>(emptyList())
    val packets: StateFlow<List<NetworkPacket>> = _packets.asStateFlow()

    private val _stats = MutableStateFlow(NetworkCaptureStats())
    val stats: StateFlow<NetworkCaptureStats> = _stats.asStateFlow()

    private val _config = MutableStateFlow(NetworkCaptureConfig())
    val config: StateFlow<NetworkCaptureConfig> = _config.asStateFlow()

    @Volatile
    var activeTaskName: String? = null

    @Volatile
    var activeTaskUrl: String? = null

    @Volatile
    var activeTaskHost: String? = null

    @Volatile
    var activeTabId: String? = null

    @Volatile
    private var logDir: File? = null

    private val timeFmtMs = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    // Track cumulative counters beyond the ring buffer window so users always see true totals
    private var lifetimeSent = 0L
    private var lifetimeReceived = 0L
    private var lifetimeSentBytes = 0L
    private var lifetimeReceivedBytes = 0L

    fun init(context: Context) {
        if (initialized.compareAndSet(false, true)) {
            try {
                val dir = File(context.applicationContext.filesDir, DIR_NAME)
                if (!dir.exists()) dir.mkdirs()
                logDir = dir
            } catch (e: Exception) {
                Log.w(TAG, "init failed: ${e.message}")
            }
        }
    }

    fun isCaptureEnabled(): Boolean = _config.value.enabled
    fun isBodyCaptureEnabled(): Boolean = _config.value.captureBodies

    fun setCaptureEnabled(enabled: Boolean) {
        _config.update { it.copy(enabled = enabled) }
    }

    fun setCaptureBodies(enabled: Boolean) {
        _config.update { it.copy(captureBodies = enabled) }
    }

    fun setOnlyTaskHost(enabled: Boolean) {
        _config.update { it.copy(onlyTaskHost = enabled) }
    }

    fun setPersistToFile(enabled: Boolean) {
        _config.update { it.copy(persistToFile = enabled) }
    }

    fun updateActiveTaskContext(taskName: String?, taskUrl: String?) {
        activeTaskName = taskName?.takeIf { it.isNotBlank() }
        val cleanUrl = taskUrl?.trim().orEmpty()
        activeTaskUrl = cleanUrl.ifBlank { null }
        activeTaskHost = if (cleanUrl.isNotBlank()) extractRootHost(cleanUrl) else null
    }

    fun updateActiveHostFromUrl(url: String?) {
        if (activeTaskHost.isNullOrBlank() && !url.isNullOrBlank() && url.startsWith("http", ignoreCase = true)) {
            activeTaskHost = extractRootHost(url)
        }
    }

    fun clear() {
        synchronized(lock) {
            packetsList.clear()
            correlationIndex.clear()
            lifetimeSent = 0L
            lifetimeReceived = 0L
            lifetimeSentBytes = 0L
            lifetimeReceivedBytes = 0L
            publishSnapshotLocked()
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Layer 2: Native WebView / HttpURLConnection recording
    // ──────────────────────────────────────────────────────────────────────────

    fun recordWebViewRequest(
        method: String,
        url: String,
        headers: Map<String, String>,
        isMainFrame: Boolean,
        blockedReason: String? = null,
        tabId: String? = activeTabId,
        pageUrl: String? = activeTaskUrl
    ): Long? {
        if (!_config.value.enabled) return null
        if (!isTrackableUrl(url)) return null
        val host = extractHost(url)
        val firstParty = isHostFirstParty(host)
        if (_config.value.onlyTaskHost && !activeTaskHost.isNullOrBlank() && !firstParty) return null

        val cleanMethod = method.uppercase(Locale.US).ifBlank { "GET" }
        val resType = guessResourceType(url, isMainFrame, headers)
        val isBlocked = !blockedReason.isNullOrBlank()
        val reqBytes = estimateHeadersBytes(cleanMethod, url, headers)
        val now = System.currentTimeMillis()

        // Smart correlation: if JS FETCH/XHR hook already recorded this exact call moments ago,
        // merge native Chromium request headers into it instead of emitting a duplicate row.
        synchronized(lock) {
            if (!isBlocked && (resType == "XHR" || resType == "FETCH" || resType == "OTHER")) {
                val matchIdx = findRecentMatchingIndexLocked(
                    url = url,
                    method = cleanMethod,
                    nowMs = now,
                    matchSources = setOf(PacketSource.FETCH, PacketSource.XHR, PacketSource.BEACON)
                )
                if (matchIdx >= 0) {
                    val existing = packetsList[matchIdx]
                    val mergedHeaders = LinkedHashMap<String, String>()
                    mergedHeaders.putAll(headers)
                    mergedHeaders.putAll(existing.requestHeaders) // JS explicit headers take precedence
                    packetsList[matchIdx] = existing.copy(
                        requestHeaders = mergedHeaders,
                        requestSizeBytes = maxOf(existing.requestSizeBytes, reqBytes),
                        isFirstParty = existing.isFirstParty || firstParty,
                        isMainFrame = existing.isMainFrame || isMainFrame
                    )
                    publishSnapshotLocked()
                    return existing.id
                }
            }

            val packet = NetworkPacket(
                id = idGen.getAndIncrement(),
                timestamp = now,
                taskName = activeTaskName,
                tabId = tabId,
                direction = if (isBlocked) PacketDirection.BLOCKED else PacketDirection.SEND,
                source = PacketSource.WEBVIEW,
                method = cleanMethod,
                url = url,
                host = host,
                path = extractPathAndQuery(url),
                resourceType = resType,
                statusCode = if (isBlocked) 0 else null,
                statusText = if (isBlocked) "Blocked ($blockedReason)" else "",
                requestSizeBytes = reqBytes,
                requestHeaders = LinkedHashMap(headers),
                isMainFrame = isMainFrame,
                isBlocked = isBlocked,
                errorMessage = blockedReason,
                pageUrl = pageUrl,
                isFirstParty = firstParty
            )
            addPacketLocked(packet)
            lifetimeSent++
            lifetimeSentBytes += reqBytes
            publishSnapshotLocked()
            appendToDiskAsync(packet)
            return packet.id
        }
    }

    fun recordHttpExecExchange(
        method: String,
        url: String,
        requestHeaders: Map<String, String>,
        statusCode: Int,
        statusText: String,
        responseHeaders: Map<String, String>,
        responseBody: String,
        durationMs: Long,
        isMainFrame: Boolean,
        redirectUrl: String? = null,
        errorMessage: String? = null,
        requestBody: String = "",
        tabId: String? = activeTabId
    ) {
        if (!_config.value.enabled) return
        if (!isTrackableUrl(url)) return
        val host = extractHost(url)
        val firstParty = isHostFirstParty(host)
        if (_config.value.onlyTaskHost && !activeTaskHost.isNullOrBlank() && !firstParty) return

        val cleanMethod = method.uppercase(Locale.US).ifBlank { "GET" }
        val resType = guessResourceType(url, isMainFrame, requestHeaders)
        val bodyToStore = if (_config.value.captureBodies) truncateBody(responseBody) else ""
        val reqBodyToStore = if (_config.value.captureBodies) truncateBody(requestBody) else ""
        val reqBytes = estimateHeadersBytes(cleanMethod, url, requestHeaders) + requestBody.toByteArray(Charsets.UTF_8).size
        val respBytes = estimateHeadersBytes("HTTP", statusText, responseHeaders) + responseBody.toByteArray(Charsets.UTF_8).size
        val direction = when {
            !errorMessage.isNullOrBlank() || statusCode >= 400 -> PacketDirection.ERROR
            else -> PacketDirection.BIDIRECTIONAL
        }

        val packet = NetworkPacket(
            id = idGen.getAndIncrement(),
            timestamp = System.currentTimeMillis(),
            taskName = activeTaskName,
            tabId = tabId,
            direction = direction,
            source = PacketSource.HTTP_EXEC,
            method = cleanMethod,
            url = url,
            host = host,
            path = extractPathAndQuery(url),
            resourceType = resType,
            statusCode = statusCode,
            statusText = statusText.ifBlank { defaultReasonPhrase(statusCode) },
            durationMs = durationMs.coerceAtLeast(0L),
            requestSizeBytes = reqBytes,
            responseSizeBytes = respBytes,
            requestHeaders = LinkedHashMap(requestHeaders),
            responseHeaders = LinkedHashMap(responseHeaders),
            requestBody = reqBodyToStore,
            responseBody = bodyToStore,
            isMainFrame = isMainFrame,
            errorMessage = errorMessage,
            redirectUrl = redirectUrl,
            pageUrl = activeTaskUrl,
            isFirstParty = firstParty
        )
        synchronized(lock) {
            addPacketLocked(packet)
            lifetimeSent++
            lifetimeReceived++
            lifetimeSentBytes += reqBytes
            lifetimeReceivedBytes += respBytes
            publishSnapshotLocked()
        }
        appendToDiskAsync(packet)
    }

    fun recordWebViewHttpError(
        method: String,
        url: String,
        requestHeaders: Map<String, String>,
        statusCode: Int,
        reasonPhrase: String,
        responseHeaders: Map<String, String>,
        isMainFrame: Boolean
    ) {
        if (!_config.value.enabled) return
        if (!isTrackableUrl(url)) return
        val host = extractHost(url)
        val firstParty = isHostFirstParty(host)
        if (_config.value.onlyTaskHost && !activeTaskHost.isNullOrBlank() && !firstParty) return
        val now = System.currentTimeMillis()
        val cleanMethod = method.uppercase(Locale.US).ifBlank { "GET" }

        synchronized(lock) {
            val matchIdx = findRecentMatchingIndexLocked(
                url = url,
                method = cleanMethod,
                nowMs = now,
                matchSources = setOf(PacketSource.WEBVIEW, PacketSource.FETCH, PacketSource.XHR)
            )
            if (matchIdx >= 0) {
                val existing = packetsList[matchIdx]
                val mergedRespHeaders = LinkedHashMap(existing.responseHeaders)
                mergedRespHeaders.putAll(responseHeaders)
                val updated = existing.copy(
                    statusCode = statusCode,
                    statusText = reasonPhrase.ifBlank { defaultReasonPhrase(statusCode) },
                    responseHeaders = mergedRespHeaders,
                    direction = if (statusCode >= 400) PacketDirection.ERROR else PacketDirection.BIDIRECTIONAL,
                    durationMs = existing.durationMs ?: (now - existing.timestamp).coerceAtLeast(0L),
                    errorMessage = if (statusCode >= 400) "HTTP $statusCode $reasonPhrase" else existing.errorMessage
                )
                packetsList[matchIdx] = updated
                lifetimeReceived++
                publishSnapshotLocked()
                appendToDiskAsync(updated)
                return
            }

            val packet = NetworkPacket(
                id = idGen.getAndIncrement(),
                timestamp = now,
                taskName = activeTaskName,
                tabId = activeTabId,
                direction = PacketDirection.ERROR,
                source = PacketSource.WEBVIEW,
                method = cleanMethod,
                url = url,
                host = host,
                path = extractPathAndQuery(url),
                resourceType = guessResourceType(url, isMainFrame, requestHeaders),
                statusCode = statusCode,
                statusText = reasonPhrase.ifBlank { defaultReasonPhrase(statusCode) },
                requestHeaders = LinkedHashMap(requestHeaders),
                responseHeaders = LinkedHashMap(responseHeaders),
                isMainFrame = isMainFrame,
                errorMessage = "HTTP $statusCode $reasonPhrase",
                pageUrl = activeTaskUrl,
                isFirstParty = firstParty
            )
            addPacketLocked(packet)
            lifetimeReceived++
            publishSnapshotLocked()
            appendToDiskAsync(packet)
        }
    }

    fun recordWebViewNetworkError(
        method: String,
        url: String,
        errorCode: Int,
        description: String,
        isMainFrame: Boolean
    ) {
        if (!_config.value.enabled) return
        if (!isTrackableUrl(url)) return
        val host = extractHost(url)
        val firstParty = isHostFirstParty(host)
        if (_config.value.onlyTaskHost && !activeTaskHost.isNullOrBlank() && !firstParty) return
        val now = System.currentTimeMillis()
        val cleanMethod = method.uppercase(Locale.US).ifBlank { "GET" }

        synchronized(lock) {
            val matchIdx = findRecentMatchingIndexLocked(
                url = url,
                method = cleanMethod,
                nowMs = now,
                matchSources = setOf(PacketSource.WEBVIEW, PacketSource.FETCH, PacketSource.XHR)
            )
            if (matchIdx >= 0) {
                val existing = packetsList[matchIdx]
                val updated = existing.copy(
                    direction = PacketDirection.ERROR,
                    statusCode = existing.statusCode ?: 0,
                    statusText = description.ifBlank { "Network Error $errorCode" },
                    errorMessage = "[$errorCode] $description",
                    durationMs = existing.durationMs ?: (now - existing.timestamp).coerceAtLeast(0L)
                )
                packetsList[matchIdx] = updated
                publishSnapshotLocked()
                appendToDiskAsync(updated)
                return
            }

            val packet = NetworkPacket(
                id = idGen.getAndIncrement(),
                timestamp = now,
                taskName = activeTaskName,
                tabId = activeTabId,
                direction = PacketDirection.ERROR,
                source = PacketSource.WEBVIEW,
                method = cleanMethod,
                url = url,
                host = host,
                path = extractPathAndQuery(url),
                resourceType = if (isMainFrame) "DOCUMENT" else "OTHER",
                statusCode = 0,
                statusText = description.ifBlank { "Error $errorCode" },
                isMainFrame = isMainFrame,
                errorMessage = "[$errorCode] $description",
                pageUrl = activeTaskUrl,
                isFirstParty = firstParty
            )
            addPacketLocked(packet)
            publishSnapshotLocked()
            appendToDiskAsync(packet)
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Layer 3: Local Proxy Bridge tunnel recording
    // ──────────────────────────────────────────────────────────────────────────

    fun recordBridgeEvent(
        method: String,
        target: String,
        statusCode: Int,
        statusText: String,
        bytesHint: Long = 0L
    ) {
        if (!_config.value.enabled) return
        val fullUrl = when {
            target.startsWith("http://", true) || target.startsWith("https://", true) -> target
            method.equals("CONNECT", true) -> "https://$target"
            else -> "http://$target"
        }
        val host = extractHost(fullUrl)
        val firstParty = isHostFirstParty(host)
        if (_config.value.onlyTaskHost && !activeTaskHost.isNullOrBlank() && !firstParty) return

        val dir = when {
            statusCode == 403 -> PacketDirection.BLOCKED
            statusCode >= 400 -> PacketDirection.ERROR
            else -> PacketDirection.TUNNEL
        }
        val packet = NetworkPacket(
            id = idGen.getAndIncrement(),
            timestamp = System.currentTimeMillis(),
            taskName = activeTaskName,
            tabId = activeTabId,
            direction = dir,
            source = PacketSource.BRIDGE,
            method = method.uppercase(Locale.US),
            url = fullUrl,
            host = host,
            path = extractPathAndQuery(fullUrl),
            resourceType = "TUNNEL",
            statusCode = statusCode,
            statusText = statusText,
            requestSizeBytes = bytesHint,
            isBlocked = statusCode == 403,
            errorMessage = if (statusCode >= 400) "$statusCode $statusText" else null,
            pageUrl = activeTaskUrl,
            isFirstParty = firstParty
        )
        synchronized(lock) {
            addPacketLocked(packet)
            lifetimeSent++
            lifetimeSentBytes += bytesHint
            publishSnapshotLocked()
        }
        appendToDiskAsync(packet)
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Layer 1: Document-Start JS Interceptor events (fetch / XHR / Beacon / WS / Form / SSE)
    // ──────────────────────────────────────────────────────────────────────────

    fun recordJsNetworkEvent(rawJson: String) {
        if (!_config.value.enabled || rawJson.isBlank()) return
        try {
            val obj = JSONObject(rawJson)
            val phase = obj.optString("phase", "send").lowercase(Locale.US)
            val sourceStr = obj.optString("source", "fetch").lowercase(Locale.US)
            val source = when (sourceStr) {
                "fetch" -> PacketSource.FETCH
                "xhr" -> PacketSource.XHR
                "beacon" -> PacketSource.BEACON
                "websocket", "ws" -> PacketSource.WEBSOCKET
                "sse", "eventsource" -> PacketSource.EVENTSOURCE
                "form" -> PacketSource.FORM
                else -> PacketSource.FETCH
            }
            val cid = obj.optString("cid", "").ifBlank { null }
            val method = obj.optString("method", "GET").uppercase(Locale.US).ifBlank { "GET" }
            val url = obj.optString("url", "").trim()
            if (!isTrackableUrl(url)) return

            val host = extractHost(url)
            val firstParty = isHostFirstParty(host)
            if (_config.value.onlyTaskHost && !activeTaskHost.isNullOrBlank() && !firstParty) return

            val pageUrl = obj.optString("pageUrl", "").ifBlank { activeTaskUrl }
            val reqHeaders = parseHeaderMap(obj.optJSONObject("reqHeaders"))
            val respHeaders = parseHeaderMap(obj.optJSONObject("respHeaders"))
            val captureBodies = _config.value.captureBodies
            val reqBody = if (captureBodies) truncateBody(obj.optString("reqBody", "")) else ""
            val respBody = if (captureBodies) truncateBody(obj.optString("respBody", "")) else ""
            val status = if (obj.has("status") && !obj.isNull("status")) obj.optInt("status") else null
            val statusText = obj.optString("statusText", "")
            val durationMs = if (obj.has("durationMs") && !obj.isNull("durationMs")) obj.optLong("durationMs") else null
            val reqSize = obj.optLong("reqSize", 0L).takeIf { it > 0L }
                ?: (estimateHeadersBytes(method, url, reqHeaders) + reqBody.toByteArray(Charsets.UTF_8).size)
            val respSize = obj.optLong("respSize", 0L).takeIf { it > 0L }
                ?: if (status != null || respBody.isNotEmpty()) {
                    estimateHeadersBytes("HTTP", statusText, respHeaders) + respBody.toByteArray(Charsets.UTF_8).size
                } else 0L
            val errMsg = obj.optString("error", "").ifBlank { null }
            val resType = obj.optString("resourceType", "").ifBlank {
                when (source) {
                    PacketSource.FETCH -> "FETCH"
                    PacketSource.XHR -> "XHR"
                    PacketSource.BEACON -> "BEACON"
                    PacketSource.WEBSOCKET -> "WEBSOCKET"
                    PacketSource.EVENTSOURCE -> "SSE"
                    PacketSource.FORM -> "FORM"
                    else -> "OTHER"
                }
            }
            val now = System.currentTimeMillis()

            synchronized(lock) {
                // Case 1: Correlation update for an existing FETCH / XHR request
                if (cid != null && (phase == "receive" || phase == "error")) {
                    val existingId = correlationIndex[cid]
                    if (existingId != null) {
                        val idx = packetsList.indexOfLast { it.id == existingId }
                        if (idx >= 0) {
                            val existing = packetsList[idx]
                            val mergedRespHeaders = LinkedHashMap(existing.responseHeaders)
                            mergedRespHeaders.putAll(respHeaders)
                            val finalDir = when {
                                phase == "error" || !errMsg.isNullOrBlank() || (status != null && status >= 400) -> PacketDirection.ERROR
                                else -> PacketDirection.BIDIRECTIONAL
                            }
                            val updated = existing.copy(
                                direction = finalDir,
                                statusCode = status ?: existing.statusCode,
                                statusText = statusText.ifBlank { status?.let { defaultReasonPhrase(it) } ?: existing.statusText },
                                durationMs = durationMs ?: (now - existing.timestamp).coerceAtLeast(0L),
                                responseHeaders = mergedRespHeaders,
                                responseBody = respBody.ifBlank { existing.responseBody },
                                responseSizeBytes = maxOf(existing.responseSizeBytes, respSize),
                                errorMessage = errMsg ?: existing.errorMessage
                            )
                            packetsList[idx] = updated
                            lifetimeReceived++
                            lifetimeReceivedBytes += respSize
                            publishSnapshotLocked()
                            appendToDiskAsync(updated)
                            return
                        }
                    }
                }

                // Case 2: WebSocket / SSE frames are emitted as distinct SEND / RECEIVE rows so every frame is visible!
                val isStreamFrame = source == PacketSource.WEBSOCKET || source == PacketSource.EVENTSOURCE
                if (!isStreamFrame && (phase == "send" || phase == "receive")) {
                    // Merge with a recent native WEBVIEW shouldInterceptRequest row for the same URL/method
                    val webViewIdx = findRecentMatchingIndexLocked(
                        url = url,
                        method = method,
                        nowMs = now,
                        matchSources = setOf(PacketSource.WEBVIEW)
                    )
                    if (webViewIdx >= 0) {
                        val wv = packetsList[webViewIdx]
                        val mergedReqHeaders = LinkedHashMap(wv.requestHeaders)
                        mergedReqHeaders.putAll(reqHeaders)
                        val mergedRespHeaders = LinkedHashMap(wv.responseHeaders)
                        mergedRespHeaders.putAll(respHeaders)
                        val finalDir = when {
                            phase == "error" || !errMsg.isNullOrBlank() || (status != null && status >= 400) -> PacketDirection.ERROR
                            phase == "receive" || status != null -> PacketDirection.BIDIRECTIONAL
                            else -> PacketDirection.SEND
                        }
                        val enriched = wv.copy(
                            source = source,
                            direction = finalDir,
                            resourceType = resType,
                            requestHeaders = mergedReqHeaders,
                            responseHeaders = mergedRespHeaders,
                            requestBody = reqBody.ifBlank { wv.requestBody },
                            responseBody = respBody.ifBlank { wv.responseBody },
                            requestSizeBytes = maxOf(wv.requestSizeBytes, reqSize),
                            responseSizeBytes = maxOf(wv.responseSizeBytes, respSize),
                            statusCode = status ?: wv.statusCode,
                            statusText = statusText.ifBlank { status?.let { defaultReasonPhrase(it) } ?: wv.statusText },
                            durationMs = durationMs ?: wv.durationMs,
                            errorMessage = errMsg ?: wv.errorMessage,
                            correlationId = cid ?: wv.correlationId,
                            pageUrl = pageUrl ?: wv.pageUrl
                        )
                        packetsList[webViewIdx] = enriched
                        if (cid != null) correlationIndex[cid] = enriched.id
                        if (phase == "receive") {
                            lifetimeReceived++
                            lifetimeReceivedBytes += respSize
                        }
                        publishSnapshotLocked()
                        appendToDiskAsync(enriched)
                        return
                    }
                }

                val direction = when {
                    phase == "error" || !errMsg.isNullOrBlank() || (status != null && status >= 400) -> PacketDirection.ERROR
                    phase == "receive" -> if (isStreamFrame) PacketDirection.RECEIVE else PacketDirection.BIDIRECTIONAL
                    else -> PacketDirection.SEND
                }

                val packet = NetworkPacket(
                    id = idGen.getAndIncrement(),
                    timestamp = now,
                    taskName = activeTaskName,
                    tabId = activeTabId,
                    direction = direction,
                    source = source,
                    method = method,
                    url = url,
                    host = host,
                    path = extractPathAndQuery(url),
                    resourceType = resType,
                    statusCode = status,
                    statusText = statusText.ifBlank { status?.let { defaultReasonPhrase(it) } ?: "" },
                    durationMs = durationMs,
                    requestSizeBytes = if (direction == PacketDirection.RECEIVE) 0L else reqSize,
                    responseSizeBytes = if (direction == PacketDirection.SEND && !isStreamFrame) 0L else respSize,
                    requestHeaders = reqHeaders,
                    responseHeaders = respHeaders,
                    requestBody = reqBody,
                    responseBody = respBody,
                    errorMessage = errMsg,
                    pageUrl = pageUrl,
                    correlationId = cid,
                    isFirstParty = firstParty
                )
                addPacketLocked(packet)
                if (cid != null) correlationIndex[cid] = packet.id
                if (direction == PacketDirection.RECEIVE) {
                    lifetimeReceived++
                    lifetimeReceivedBytes += respSize
                } else {
                    lifetimeSent++
                    lifetimeSentBytes += reqSize
                    if (direction == PacketDirection.BIDIRECTIONAL) {
                        lifetimeReceived++
                        lifetimeReceivedBytes += respSize
                    }
                }
                publishSnapshotLocked()
                appendToDiskAsync(packet)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse JS network event: ${e.message}")
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Internals
    // ──────────────────────────────────────────────────────────────────────────

    private fun addPacketLocked(packet: NetworkPacket) {
        packetsList.add(packet)
        while (packetsList.size > MAX_PACKETS) {
            val removed = packetsList.removeAt(0)
            removed.correlationId?.let {
                if (correlationIndex[it] == removed.id) correlationIndex.remove(it)
            }
        }
    }

    private fun findRecentMatchingIndexLocked(
        url: String,
        method: String,
        nowMs: Long,
        matchSources: Set<PacketSource>
    ): Int {
        val normTarget = normalizeUrlForMatch(url)
        for (i in packetsList.size - 1 downTo 0) {
            val p = packetsList[i]
            if (nowMs - p.timestamp > ENRICH_WINDOW_MS) break
            if (p.source !in matchSources) continue
            if (!p.method.equals(method, ignoreCase = true)) continue
            if (normalizeUrlForMatch(p.url) == normTarget) {
                return i
            }
        }
        return -1
    }

    private fun publishSnapshotLocked() {
        val snapshot = packetsList.toList()
        var errors = 0
        var blocked = 0
        var pending = 0
        var ws = 0
        var firstParty = 0
        for (p in snapshot) {
            if (p.isBlocked || p.direction == PacketDirection.BLOCKED) blocked++
            if (p.isError) errors++
            if (p.isPending) pending++
            if (p.source == PacketSource.WEBSOCKET || p.source == PacketSource.EVENTSOURCE) ws++
            if (p.isFirstParty) firstParty++
        }
        _packets.value = snapshot
        _stats.value = NetworkCaptureStats(
            totalCount = snapshot.size,
            sentCount = lifetimeSent.toInt(),
            receivedCount = lifetimeReceived.toInt(),
            errorCount = errors,
            blockedCount = blocked,
            pendingCount = pending,
            wsCount = ws,
            totalSentBytes = lifetimeSentBytes,
            totalReceivedBytes = lifetimeReceivedBytes,
            firstPartyCount = firstParty
        )
    }

    private fun appendToDiskAsync(packet: NetworkPacket) {
        if (!_config.value.persistToFile) return
        val dir = logDir ?: return
        ioExecutor.execute {
            try {
                var file = File(dir, FILE_CURRENT)
                if (file.exists() && file.length() > MAX_FILE_BYTES) {
                    val prev = File(dir, FILE_PREV)
                    if (prev.exists()) prev.delete()
                    file.renameTo(prev)
                    file = File(dir, FILE_CURRENT)
                }
                val json = packetToJsonObject(packet).toString() + "\n"
                file.appendText(json, Charsets.UTF_8)
            } catch (_: Exception) {
            }
        }
    }

    private fun packetToJsonObject(p: NetworkPacket): JSONObject {
        val obj = JSONObject()
        obj.put("id", p.id)
        obj.put("ts", p.timestamp)
        obj.put("time", isoFmt.format(Date(p.timestamp)))
        obj.put("task", p.taskName ?: JSONObject.NULL)
        obj.put("direction", p.direction.code)
        obj.put("source", p.source.code)
        obj.put("method", p.method)
        obj.put("url", p.url)
        obj.put("host", p.host)
        obj.put("resourceType", p.resourceType)
        obj.put("statusCode", p.statusCode ?: JSONObject.NULL)
        obj.put("statusText", p.statusText)
        obj.put("durationMs", p.durationMs ?: JSONObject.NULL)
        obj.put("reqSize", p.requestSizeBytes)
        obj.put("respSize", p.responseSizeBytes)
        obj.put("reqHeaders", JSONObject(p.requestHeaders))
        obj.put("respHeaders", JSONObject(p.responseHeaders))
        if (p.requestBody.isNotEmpty()) obj.put("reqBody", p.requestBody)
        if (p.responseBody.isNotEmpty()) obj.put("respBody", p.responseBody)
        if (!p.errorMessage.isNullOrBlank()) obj.put("error", p.errorMessage)
        if (!p.redirectUrl.isNullOrBlank()) obj.put("redirectUrl", p.redirectUrl)
        if (!p.pageUrl.isNullOrBlank()) obj.put("pageUrl", p.pageUrl)
        obj.put("firstParty", p.isFirstParty)
        return obj
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Export helpers (HAR 1.2, JSONL path, cURL, Full Readable Report)
    // ──────────────────────────────────────────────────────────────────────────

    fun exportHarFile(context: Context, packets: List<NetworkPacket>): File? {
        return try {
            val dir = File(context.applicationContext.filesDir, DIR_NAME)
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "capture-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.har")
            val entries = JSONArray()
            for (p in packets) {
                val reqHeadersArr = JSONArray()
                p.requestHeaders.forEach { (k, v) ->
                    reqHeadersArr.put(JSONObject().put("name", k).put("value", v))
                }
                val respHeadersArr = JSONArray()
                p.responseHeaders.forEach { (k, v) ->
                    respHeadersArr.put(JSONObject().put("name", k).put("value", v))
                }
                val queryArr = JSONArray()
                parseQueryParams(p.url).forEach { (k, v) ->
                    queryArr.put(JSONObject().put("name", k).put("value", v))
                }
                val reqObj = JSONObject()
                    .put("method", p.method)
                    .put("url", p.url)
                    .put("httpVersion", "HTTP/1.1")
                    .put("headers", reqHeadersArr)
                    .put("queryString", queryArr)
                    .put("cookies", JSONArray())
                    .put("headersSize", -1)
                    .put("bodySize", p.requestBody.toByteArray(Charsets.UTF_8).size)
                if (p.requestBody.isNotBlank()) {
                    reqObj.put(
                        "postData",
                        JSONObject()
                            .put("mimeType", p.requestHeaders.entries.firstOrNull { it.key.equals("Content-Type", true) }?.value ?: "text/plain")
                            .put("text", p.requestBody)
                    )
                }
                val mime = p.responseHeaders.entries.firstOrNull { it.key.equals("Content-Type", true) }?.value?.substringBefore(";")?.trim()
                    ?: "text/plain"
                val respObj = JSONObject()
                    .put("status", p.statusCode ?: 0)
                    .put("statusText", p.statusText)
                    .put("httpVersion", "HTTP/1.1")
                    .put("headers", respHeadersArr)
                    .put("cookies", JSONArray())
                    .put("content", JSONObject().put("size", p.responseSizeBytes).put("mimeType", mime).put("text", p.responseBody))
                    .put("redirectURL", p.redirectUrl.orEmpty())
                    .put("headersSize", -1)
                    .put("bodySize", p.responseSizeBytes)

                val entry = JSONObject()
                    .put("startedDateTime", isoFmt.format(Date(p.timestamp)))
                    .put("time", p.durationMs ?: 0L)
                    .put("request", reqObj)
                    .put("response", respObj)
                    .put("cache", JSONObject())
                    .put("timings", JSONObject().put("send", 0).put("wait", p.durationMs ?: 0L).put("receive", 0))
                    .put("comment", "[${p.source.label}] [${p.direction.code}] ${p.taskName.orEmpty()}")
                entries.put(entry)
            }
            val har = JSONObject().put(
                "log",
                JSONObject()
                    .put("version", "1.2")
                    .put("creator", JSONObject().put("name", "CPA Automator Network Inspector").put("version", "1.0"))
                    .put("entries", entries)
            )
            file.writeText(har.toString(2), Charsets.UTF_8)
            file
        } catch (e: Exception) {
            Log.e(TAG, "exportHarFile failed: ${e.message}")
            null
        }
    }

    fun latestJsonlFile(): File? {
        return try {
            val f = File(logDir ?: return null, FILE_CURRENT)
            if (f.exists()) f else null
        } catch (_: Exception) { null }
    }

    fun buildCurlCommand(p: NetworkPacket): String {
        val sb = StringBuilder()
        val safeUrl = p.url.replace("'", "'\\''")
        sb.append("curl -i -X ").append(p.method).append(" '").append(safeUrl).append("'")
        p.requestHeaders.forEach { (k, v) ->
            if (!k.equals("Host", true) && !k.equals("Content-Length", true)) {
                val safeV = v.replace("'", "'\\''")
                sb.append(" \\\n  -H '").append(k).append(": ").append(safeV).append("'")
            }
        }
        if (p.requestBody.isNotBlank()) {
            val safeBody = p.requestBody.replace("'", "'\\''")
            sb.append(" \\\n  --data-raw '").append(safeBody).append("'")
        }
        return sb.toString()
    }

    fun formatPacketTranscript(p: NetworkPacket): String {
        val ts = timeFmtMs.format(Date(p.timestamp))
        val sb = StringBuilder()
        sb.append("════════════════════════════════════════════════\n")
        sb.append("#").append(p.id).append(" [").append(ts).append("] ")
        sb.append(p.direction.symbol).append(" ").append(p.direction.labelAr)
        sb.append(" | ").append(p.source.label).append(" | ").append(p.resourceType)
        p.durationMs?.let { sb.append(" | ").append(it).append("ms") }
        sb.append("\n")
        sb.append(p.method).append(" ").append(p.url).append("\n")
        sb.append("Status: ").append(p.statusCode ?: "PENDING")
        if (p.statusText.isNotBlank()) sb.append(" ").append(p.statusText)
        sb.append(" | ↑").append(formatBytes(p.requestSizeBytes)).append(" ↓").append(formatBytes(p.responseSizeBytes)).append("\n")
        p.taskName?.let { sb.append("Task: ").append(it).append("\n") }
        p.redirectUrl?.let { sb.append("Redirect → ").append(it).append("\n") }
        p.errorMessage?.let { sb.append("Error: ").append(it).append("\n") }
        if (p.requestHeaders.isNotEmpty()) {
            sb.append("\n--- REQUEST HEADERS ---\n")
            p.requestHeaders.forEach { (k, v) -> sb.append(k).append(": ").append(v).append("\n") }
        }
        if (p.requestBody.isNotBlank()) {
            sb.append("\n--- REQUEST BODY ---\n")
            sb.append(prettyPrintIfJson(p.requestBody)).append("\n")
        }
        if (p.responseHeaders.isNotEmpty()) {
            sb.append("\n--- RESPONSE HEADERS ---\n")
            p.responseHeaders.forEach { (k, v) -> sb.append(k).append(": ").append(v).append("\n") }
        }
        if (p.responseBody.isNotBlank()) {
            sb.append("\n--- RESPONSE BODY ---\n")
            sb.append(prettyPrintIfJson(p.responseBody)).append("\n")
        }
        return sb.toString()
    }

    fun formatBatchReport(packets: List<NetworkPacket>): String {
        if (packets.isEmpty()) return "No captured network traffic."
        val sb = StringBuilder()
        sb.append("Network Capture Report — ${packets.size} entries\n")
        packets.forEach { p ->
            sb.append(formatPacketTranscript(p)).append("\n")
        }
        return sb.toString()
    }

    fun exportTextReportFile(context: Context, content: String): File? {
        return try {
            val dir = File(context.applicationContext.filesDir, DIR_NAME)
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "capture-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.txt")
            file.writeText(content, Charsets.UTF_8)
            file
        } catch (_: Exception) {
            null
        }
    }

    fun prettyPrintIfJson(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return raw
        return try {
            when {
                trimmed.startsWith("{") -> JSONObject(trimmed).toString(2)
                trimmed.startsWith("[") -> JSONArray(trimmed).toString(2)
                else -> raw
            }
        } catch (_: Exception) {
            raw
        }
    }

    fun parseQueryParams(url: String): List<Pair<String, String>> {
        return try {
            val uri = Uri.parse(url)
            val names = uri.queryParameterNames ?: return emptyList()
            names.map { key -> key to (uri.getQueryParameter(key) ?: "") }
        } catch (_: Exception) {
            // Fallback for pure JVM unit tests where Uri.parse might not decode fully
            val q = url.substringAfter("?", "").substringBefore("#")
            if (q.isBlank()) emptyList() else q.split("&").mapNotNull { part ->
                if (part.isBlank()) null else {
                    val k = part.substringBefore("=")
                    val v = part.substringAfter("=", "")
                    k to v
                }
            }
        }
    }

    fun parseFormUrlEncoded(body: String): List<Pair<String, String>> {
        if (body.isBlank() || body.startsWith("{") || body.startsWith("[") || body.startsWith("<")) return emptyList()
        if (!body.contains("=")) return emptyList()
        val pairs = body.split("&")
        if (pairs.isEmpty()) return emptyList()
        return pairs.mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null else {
                val k = pair.substring(0, idx)
                val v = pair.substring(idx + 1)
                if (k.contains(" ") || k.contains("\n")) null else k to v
            }
        }
    }

    fun formatBytes(bytes: Long): String {
        return when {
            bytes <= 0L -> "0B"
            bytes < 1024L -> "${bytes}B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1fKB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.2fMB", bytes / (1024.0 * 1024.0))
        }
    }

    fun formatTime(timestampMs: Long): String = synchronized(timeFmtMs) {
        timeFmtMs.format(Date(timestampMs))
    }

    fun isTextLikeContentType(contentType: String?): Boolean {
        if (contentType.isNullOrBlank()) return false
        val low = contentType.lowercase(Locale.US)
        return low.contains("text/") ||
            low.contains("json") ||
            low.contains("xml") ||
            low.contains("javascript") ||
            low.contains("x-www-form-urlencoded") ||
            low.contains("html") ||
            low.contains("csv")
    }

    private fun isTrackableUrl(url: String): Boolean {
        if (url.isBlank()) return false
        val low = url.lowercase(Locale.US)
        return low.startsWith("http://") || low.startsWith("https://") ||
            low.startsWith("ws://") || low.startsWith("wss://")
    }

    private fun truncateBody(body: String): String {
        if (body.length <= MAX_BODY_CHARS) return body
        return body.substring(0, MAX_BODY_CHARS) + "\n… [truncated ${body.length - MAX_BODY_CHARS} chars]"
    }

    private fun parseHeaderMap(obj: JSONObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val map = LinkedHashMap<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            map[k] = obj.optString(k, "")
        }
        return map
    }

    private fun estimateHeadersBytes(first: String, second: String, headers: Map<String, String>): Long {
        var total = first.length + second.length + 12L
        headers.forEach { (k, v) -> total += k.length + v.length + 4L }
        return total
    }

    private fun normalizeUrlForMatch(url: String): String {
        return url.substringBefore("#").trim().lowercase(Locale.US)
    }

    fun extractHost(url: String): String {
        return try {
            val afterScheme = url.substringAfter("://", url)
            afterScheme.substringBefore("/").substringBefore("?").substringBefore("#").substringBefore(":").lowercase(Locale.US)
        } catch (_: Exception) {
            ""
        }
    }

    private fun extractRootHost(url: String): String {
        return extractHost(url).removePrefix("www.")
    }

    private fun isHostFirstParty(host: String): Boolean {
        val target = activeTaskHost?.lowercase(Locale.US)?.removePrefix("www.") ?: return false
        if (target.isBlank() || host.isBlank()) return false
        val h = host.lowercase(Locale.US).removePrefix("www.")
        return h == target || h.endsWith(".$target") || target.endsWith(".$h")
    }

    private fun extractPathAndQuery(url: String): String {
        return try {
            val afterScheme = url.substringAfter("://", "")
            val idx = afterScheme.indexOf('/')
            if (idx < 0) "/" else afterScheme.substring(idx).ifBlank { "/" }
        } catch (_: Exception) {
            url
        }
    }

    private fun guessResourceType(url: String, isMainFrame: Boolean, headers: Map<String, String>): String {
        if (isMainFrame) return "DOCUMENT"
        val dest = (headers["Sec-Fetch-Dest"] ?: headers["sec-fetch-dest"] ?: "").lowercase(Locale.US)
        when (dest) {
            "document" -> return "DOCUMENT"
            "iframe", "frame" -> return "IFRAME"
            "script" -> return "SCRIPT"
            "style" -> return "CSS"
            "image" -> return "IMAGE"
            "font" -> return "FONT"
            "media", "audio", "video" -> return "MEDIA"
            "empty" -> return "FETCH"
        }
        if (headers.containsKey("X-Requested-With") || headers.containsKey("x-requested-with")) {
            val xrw = (headers["X-Requested-With"] ?: headers["x-requested-with"] ?: "").lowercase(Locale.US)
            if (xrw == "xmlhttprequest") return "XHR"
        }
        val clean = url.substringBefore("?").substringBefore("#").lowercase(Locale.US)
        return when {
            clean.endsWith(".js") || clean.endsWith(".mjs") -> "SCRIPT"
            clean.endsWith(".css") -> "CSS"
            clean.endsWith(".png") || clean.endsWith(".jpg") || clean.endsWith(".jpeg") ||
                clean.endsWith(".gif") || clean.endsWith(".webp") || clean.endsWith(".svg") ||
                clean.endsWith(".ico") -> "IMAGE"
            clean.endsWith(".woff") || clean.endsWith(".woff2") || clean.endsWith(".ttf") || clean.endsWith(".otf") -> "FONT"
            clean.endsWith(".mp4") || clean.endsWith(".webm") || clean.endsWith(".mp3") || clean.endsWith(".m3u8") -> "MEDIA"
            clean.endsWith(".json") -> "XHR"
            clean.endsWith(".html") || clean.endsWith(".htm") || clean.endsWith(".php") -> "DOCUMENT"
            else -> "OTHER"
        }
    }

    private fun defaultReasonPhrase(code: Int): String = when (code) {
        0 -> "Failed"
        101 -> "Switching Protocols"
        200 -> "OK"
        201 -> "Created"
        204 -> "No Content"
        206 -> "Partial Content"
        301 -> "Moved Permanently"
        302 -> "Found"
        303 -> "See Other"
        304 -> "Not Modified"
        307 -> "Temporary Redirect"
        308 -> "Permanent Redirect"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        403 -> "Forbidden"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        408 -> "Request Timeout"
        429 -> "Too Many Requests"
        500 -> "Internal Server Error"
        502 -> "Bad Gateway"
        503 -> "Service Unavailable"
        504 -> "Gateway Timeout"
        else -> ""
    }
}

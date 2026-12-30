package com.example.service

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.text.Normalizer
import java.util.concurrent.TimeUnit

enum class TempMailProvider(val displayName: String, val baseUrl: String) {
    MAIL_TM("Mail.tm", "https://api.mail.tm"),
    MAIL_GW("Mail.gw", "https://api.mail.gw"),
    ONE_SEC_MAIL("1secmail", "https://www.1secmail.com/api/v1/")
}

data class TempMailDomain(
    val domain: String,
    val provider: TempMailProvider
)

data class TempMailInbox(
    val address: String,
    val password: String,
    val domain: String,
    val provider: TempMailProvider,
    val token: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class TempMailMessage(
    val id: String,
    val from: String,
    val subject: String,
    val intro: String,
    val textBody: String,
    val htmlBody: String,
    val receivedAt: String,
    val otpCodes: List<String> = emptyList(),
    val activationLinks: List<String> = emptyList()
)

data class TempMailUiState(
    val domains: List<TempMailDomain> = emptyList(),
    val selectedDomain: TempMailDomain? = null,
    val activeInbox: TempMailInbox? = null,
    val messages: List<TempMailMessage> = emptyList(),
    val isLoadingDomains: Boolean = false,
    val isCreatingInbox: Boolean = false,
    val isCheckingInbox: Boolean = false,
    val isActivatingLink: Boolean = false,
    val autoPollEnabled: Boolean = true,
    val autoFillOtpEnabled: Boolean = true,
    val autoActivateLinksEnabled: Boolean = true,
    val lastFilledCode: String? = null,
    val lastActivatedUrl: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

object TempMailService {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val random = SecureRandom()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    // Curated fallback reference list shown only if live domain discovery is temporarily unreachable
    val KNOWN_FREE_DOMAINS_FALLBACK: List<TempMailDomain> = listOf(
        TempMailDomain("1secmail.com", TempMailProvider.ONE_SEC_MAIL),
        TempMailDomain("1secmail.org", TempMailProvider.ONE_SEC_MAIL),
        TempMailDomain("1secmail.net", TempMailProvider.ONE_SEC_MAIL),
        TempMailDomain("esiix.com", TempMailProvider.ONE_SEC_MAIL),
        TempMailDomain("wwjmp.com", TempMailProvider.ONE_SEC_MAIL)
    )

    fun sanitizeNamePart(raw: String, fallback: String): String {
        val normalized = Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "")
            .take(16)
        return normalized.ifBlank { fallback }
    }

    /**
     * Generates a professional, realistic email local-part based strictly on
     * the First Name and Last Name from the Info Screen.
     */
    fun generateProfessionalLocalPart(
        firstName: String,
        lastName: String,
        attempt: Int = 0
    ): String {
        val first = sanitizeNamePart(firstName, "alex")
        val last = sanitizeNamePart(lastName, "morgan")
        val suffix = (10..99).random().toString()
        val extra = if (attempt > 0) (100..999).random().toString() else ""
        return when ((attempt + random.nextInt(5)) % 5) {
            0 -> "$first.$last$suffix$extra"
            1 -> "${first.first()}.$last$suffix$extra"
            2 -> "${first}_${last}$suffix$extra"
            3 -> "$first.$last.pro$extra"
            else -> "$last.$first$suffix$extra"
        }.replace(Regex("[^a-z0-9._-]"), "").take(28)
    }

    private fun generateInboxPassword(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789!@#"
        return buildString(16) {
            repeat(16) { append(chars[random.nextInt(chars.length)]) }
        }
    }

    suspend fun fetchAvailableDomains(): Result<List<TempMailDomain>> = withContext(Dispatchers.IO) {
        try {
            val discovered = coroutineScope {
                listOf(
                    async { fetchHydraDomains(TempMailProvider.MAIL_TM) },
                    async { fetchHydraDomains(TempMailProvider.MAIL_GW) },
                    async { fetchOneSecMailDomains() }
                ).awaitAll().flatten()
            }.distinctBy { "${it.provider.name}:${it.domain.lowercase()}" }

            if (discovered.isEmpty()) {
                Result.failure(Exception("لم يتم العثور على دومينات نشطة حالياً، تحقق من اتصال الإنترنت."))
            } else {
                Result.success(discovered)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun fetchHydraDomains(provider: TempMailProvider): List<TempMailDomain> {
        return try {
            val req = Request.Builder()
                .url("${provider.baseUrl}/domains")
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string().orEmpty()
                val root = JSONObject(body)
                val members = root.optJSONArray("hydra:member") ?: JSONArray()
                buildList {
                    for (i in 0 until members.length()) {
                        val obj = members.optJSONObject(i) ?: continue
                        val domain = obj.optString("domain").trim().lowercase()
                        val isActive = obj.optBoolean("isActive", true)
                        if (domain.isNotBlank() && domain.contains(".") && isActive) {
                            add(TempMailDomain(domain = domain, provider = provider))
                        }
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun fetchOneSecMailDomains(): List<TempMailDomain> {
        return try {
            val req = Request.Builder()
                .url("${TempMailProvider.ONE_SEC_MAIL.baseUrl}?action=getDomainList")
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val arr = JSONArray(resp.body?.string().orEmpty())
                buildList {
                    for (i in 0 until arr.length()) {
                        val d = arr.optString(i).trim().lowercase()
                        if (d.isNotBlank() && d.contains(".")) {
                            add(TempMailDomain(domain = d, provider = TempMailProvider.ONE_SEC_MAIL))
                        }
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun createInbox(
        firstName: String,
        lastName: String,
        domain: TempMailDomain
    ): Result<TempMailInbox> = withContext(Dispatchers.IO) {
        try {
            val password = generateInboxPassword()
            when (domain.provider) {
                TempMailProvider.ONE_SEC_MAIL -> {
                    val localPart = generateProfessionalLocalPart(firstName, lastName, 0)
                    Result.success(
                        TempMailInbox(
                            address = "$localPart@${domain.domain}",
                            password = "",
                            domain = domain.domain,
                            provider = domain.provider,
                            token = ""
                        )
                    )
                }
                TempMailProvider.MAIL_TM, TempMailProvider.MAIL_GW -> {
                    var lastErr: String = "تعذر إنشاء الصندوق"
                    for (attempt in 0 until 4) {
                        val localPart = generateProfessionalLocalPart(firstName, lastName, attempt)
                        val address = "$localPart@${domain.domain}"
                        val payload = JSONObject()
                            .put("address", address)
                            .put("password", password)
                            .toString()
                        val createReq = Request.Builder()
                            .url("${domain.provider.baseUrl}/accounts")
                            .post(payload.toRequestBody(jsonMediaType))
                            .header("Content-Type", "application/json")
                            .header("Accept", "application/json")
                            .build()
                        val createdOk = client.newCall(createReq).execute().use { resp ->
                            if (resp.isSuccessful) {
                                true
                            } else {
                                lastErr = "HTTP ${resp.code}: ${resp.message}"
                                false
                            }
                        }
                        if (!createdOk) continue

                        val tokenReq = Request.Builder()
                            .url("${domain.provider.baseUrl}/token")
                            .post(payload.toRequestBody(jsonMediaType))
                            .header("Content-Type", "application/json")
                            .header("Accept", "application/json")
                            .build()
                        val token = client.newCall(tokenReq).execute().use { resp ->
                            if (!resp.isSuccessful) {
                                lastErr = "Token HTTP ${resp.code}"
                                ""
                            } else {
                                JSONObject(resp.body?.string().orEmpty()).optString("token")
                            }
                        }
                        if (token.isNotBlank()) {
                            return@withContext Result.success(
                                TempMailInbox(
                                    address = address,
                                    password = password,
                                    domain = domain.domain,
                                    provider = domain.provider,
                                    token = token
                                )
                            )
                        }
                    }
                    Result.failure(Exception(lastErr))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchMessages(inbox: TempMailInbox): Result<List<TempMailMessage>> = withContext(Dispatchers.IO) {
        try {
            when (inbox.provider) {
                TempMailProvider.ONE_SEC_MAIL -> fetchOneSecMessages(inbox)
                TempMailProvider.MAIL_TM, TempMailProvider.MAIL_GW -> fetchHydraMessages(inbox)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun fetchHydraMessages(inbox: TempMailInbox): Result<List<TempMailMessage>> {
        val listReq = Request.Builder()
            .url("${inbox.provider.baseUrl}/messages")
            .header("Authorization", "Bearer ${inbox.token}")
            .header("Accept", "application/json")
            .get()
            .build()
        return client.newCall(listReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                return@use Result.failure(Exception("HTTP ${resp.code} عند قراءة الرسائل"))
            }
            val root = JSONObject(resp.body?.string().orEmpty())
            val members = root.optJSONArray("hydra:member") ?: JSONArray()
            val results = mutableListOf<TempMailMessage>()
            for (i in 0 until minOf(members.length(), 20)) {
                val item = members.optJSONObject(i) ?: continue
                val id = item.optString("id")
                val fromObj = item.optJSONObject("from")
                val from = fromObj?.optString("address").orEmpty().ifBlank { fromObj?.optString("name").orEmpty() }
                val subject = item.optString("subject", "(بدون عنوان)")
                val intro = item.optString("intro")
                val createdAt = item.optString("createdAt")
                val detail = fetchHydraMessageDetail(inbox, id)
                val textBody = detail.first.ifBlank { intro }
                val htmlBody = detail.second
                results.add(
                    TempMailMessage(
                        id = id,
                        from = from,
                        subject = subject,
                        intro = intro,
                        textBody = textBody,
                        htmlBody = htmlBody,
                        receivedAt = createdAt,
                        otpCodes = extractOtpCodes(subject, "$textBody\n${stripHtmlTags(htmlBody)}"),
                        activationLinks = extractActivationLinks(textBody, htmlBody)
                    )
                )
            }
            Result.success(results)
        }
    }

    private fun fetchHydraMessageDetail(inbox: TempMailInbox, messageId: String): Pair<String, String> {
        if (messageId.isBlank()) return "" to ""
        return try {
            val req = Request.Builder()
                .url("${inbox.provider.baseUrl}/messages/$messageId")
                .header("Authorization", "Bearer ${inbox.token}")
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return "" to ""
                val obj = JSONObject(resp.body?.string().orEmpty())
                val text = obj.optString("text")
                val htmlArr = obj.optJSONArray("html")
                val html = buildString {
                    if (htmlArr != null) {
                        for (i in 0 until htmlArr.length()) append(htmlArr.optString(i)).append('\n')
                    }
                }.trim()
                text to html
            }
        } catch (_: Exception) {
            "" to ""
        }
    }

    private fun fetchOneSecMessages(inbox: TempMailInbox): Result<List<TempMailMessage>> {
        val parts = inbox.address.split("@")
        if (parts.size != 2) return Result.failure(Exception("صيغة البريد غير صالحة"))
        val login = parts[0]
        val domain = parts[1]
        val url = "${inbox.provider.baseUrl}?action=getMessages&login=$login&domain=$domain"
        val req = Request.Builder().url(url).header("Accept", "application/json").get().build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use Result.failure(Exception("HTTP ${resp.code}"))
            val arr = JSONArray(resp.body?.string().orEmpty())
            val results = mutableListOf<TempMailMessage>()
            for (i in 0 until minOf(arr.length(), 20)) {
                val item = arr.optJSONObject(i) ?: continue
                val id = item.optInt("id").toString()
                val from = item.optString("from")
                val subject = item.optString("subject", "(بدون عنوان)")
                val date = item.optString("date")
                val detail = fetchOneSecMessageDetail(inbox.provider.baseUrl, login, domain, id)
                val textBody = detail.first
                val htmlBody = detail.second
                val cleanText = textBody.ifBlank { stripHtmlTags(htmlBody) }
                results.add(
                    TempMailMessage(
                        id = id,
                        from = from,
                        subject = subject,
                        intro = cleanText.take(140),
                        textBody = cleanText,
                        htmlBody = htmlBody,
                        receivedAt = date,
                        otpCodes = extractOtpCodes(subject, cleanText),
                        activationLinks = extractActivationLinks(cleanText, htmlBody)
                    )
                )
            }
            Result.success(results)
        }
    }

    private fun fetchOneSecMessageDetail(baseUrl: String, login: String, domain: String, id: String): Pair<String, String> {
        return try {
            val url = "${baseUrl}?action=readMessage&login=$login&domain=$domain&id=$id"
            val req = Request.Builder().url(url).header("Accept", "application/json").get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return "" to ""
                val obj = JSONObject(resp.body?.string().orEmpty())
                obj.optString("textBody") to obj.optString("htmlBody")
            }
        } catch (_: Exception) {
            "" to ""
        }
    }

    /**
     * Performs a safe HTTP GET activation request following redirects so verification links
     * activate immediately in the background when possible.
     */
    suspend fun activateVerificationLink(url: String): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code in 200..399) {
                    Result.success(resp.code)
                } else {
                    Result.failure(Exception("HTTP ${resp.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun stripHtmlTags(html: String): String {
        if (html.isBlank()) return ""
        return html
            .replace(Regex("<style[^>]*>[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<script[^>]*>[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Extracts OTP / verification codes (4-8 digits) prioritizing codes close to verification keywords.
     */
    fun extractOtpCodes(subject: String, body: String): List<String> {
        val combined = "$subject\n$body"
        val found = LinkedHashSet<String>()

        // High-confidence: code near explicit verification keyword (EN/AR)
        val keywordRegex = Regex(
            "(?:code|otp|pin|passcode|verification|verify|token|confirm|كود|رمز|تحقق|تفعيل)[^\\dA-Za-z]{0,24}([0-9]{4,8})(?![0-9])",
            RegexOption.IGNORE_CASE
        )
        keywordRegex.findAll(combined).forEach { m ->
            val candidate = m.groupValues[1]
            if (!isLikelyYear(candidate)) found.add(candidate)
        }

        // Secondary: "123456 is your code"
        val reverseRegex = Regex(
            "(?<![0-9])([0-9]{4,8})(?![0-9])[^\\n]{0,24}(?:is your|هو رمز|هو كود|verification|otp|code|pin)",
            RegexOption.IGNORE_CASE
        )
        reverseRegex.findAll(combined).forEach { m ->
            val candidate = m.groupValues[1]
            if (!isLikelyYear(candidate)) found.add(candidate)
        }

        // Fallback: standalone 6-digit numeric code in subject
        if (found.isEmpty()) {
            Regex("(?<![0-9])([0-9]{6})(?![0-9])").findAll(subject).forEach { m ->
                found.add(m.groupValues[1])
            }
        }
        return found.toList()
    }

    private fun isLikelyYear(code: String): Boolean {
        if (code.length != 4) return false
        val n = code.toIntOrNull() ?: return false
        return n in 1995..2035
    }

    /**
     * Extracts activation / confirmation links, prioritizing URLs containing verification tokens.
     */
    fun extractActivationLinks(textBody: String, htmlBody: String): List<String> {
        val urls = LinkedHashSet<String>()
        val urlRegex = Regex("https?://[^\\s\"'<>()\\]]+", RegexOption.IGNORE_CASE)
        urlRegex.findAll(htmlBody).forEach { urls.add(it.value.trimEnd('.', ',', ';')) }
        urlRegex.findAll(textBody).forEach { urls.add(it.value.trimEnd('.', ',', ';')) }

        val skipPattern = Regex(
            "(unsubscribe|privacy|terms|help\\.|support\\.|facebook\\.com|twitter\\.com|instagram\\.com|linkedin\\.com|youtube\\.com|\\.(png|jpg|jpeg|gif|svg|css|js|ico)(\\?|$))",
            RegexOption.IGNORE_CASE
        )
        val priorityPattern = Regex(
            "(verify|confirm|activate|activation|token=|auth|validate|magic|signup|complete|email-confirm|callback|check)",
            RegexOption.IGNORE_CASE
        )

        val clean = urls.filter { u ->
            u.length in 14..500 && !skipPattern.containsMatchIn(u)
        }
        val prioritized = clean.filter { priorityPattern.containsMatchIn(it) }
        return (if (prioritized.isNotEmpty()) prioritized else clean).take(5)
    }
}

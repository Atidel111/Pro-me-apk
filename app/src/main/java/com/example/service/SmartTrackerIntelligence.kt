package com.example.service

import java.net.URI

/**
 * محرك استخبارات التتبع والتحويل الذكي الفائق (Smart Tracker Intelligence Engine)
 * متخصص في الكشف الآلي والتعامل فائق الذكاء مع كافة منصات وروابط التتبع، TDS، والسمارت لينك
 * مثل Voluum, Keitaro, Binom, RedTrack, BeMob, CPAGrip, OGAds, Monetag, LosPollos, Trafee وغيرها.
 */
object SmartTrackerIntelligence {

    enum class TrackerType(val labelAr: String, val labelEn: String) {
        SMARTLINK("سمارت لينك ذكي", "Smartlink Dynamic Router"),
        TDS_ROUTER("نظام توزيع حركة TDS", "Traffic Distribution System (TDS)"),
        AFFILIATE_NETWORK("شبكة CPA معتمدة", "CPA Affiliate Network"),
        CONTENT_LOCKER("قفل محتوى / لوكر", "Content / Offer Locker"),
        REDIRECT_BRIDGE("جسر تحويل وسيط", "Transit Redirect Bridge"),
        STANDARD_OFFER("عرض CPA مباشر", "Direct Offer Lander")
    }

    data class TrackerProfile(
        val isTrackingUrl: Boolean,
        val brandName: String?,
        val trackerType: TrackerType,
        val detectedParameters: Map<String, String>,
        val hasTransitSignals: Boolean,
        val extractedOfferId: String?,
        val recommendedReferer: String,
        val summaryAr: String,
        val summaryEn: String
    )

    private val TRACKER_PATTERNS = listOf(
        // High-end Ad Trackers & TDS
        "voluum" to "Voluum",
        "keitaro" to "Keitaro TDS",
        "binom" to "Binom Tracker",
        "redtrack" to "RedTrack",
        "bemob" to "BeMob",
        "funnelflux" to "FunnelFlux",
        "everflow" to "Everflow",
        "affise" to "Affise",
        "hasoffers" to "Tune (HasOffers)",
        "tune.com" to "Tune",
        "cake" to "Cake Marketing",
        "peerclick" to "PeerClick",
        "thrivetracker" to "ThriveTracker",
        "linktrust" to "LinkTrust",
        "scaleo" to "Scaleo",
        "postaffiliatepro" to "PostAffiliatePro",
        // Smartlinks & CPA Networks
        "monetag" to "Monetag",
        "propellerads" to "PropellerAds",
        "omg10" to "Monetag (omg10)",
        "lospollos" to "LosPollos Smartlink",
        "trafee" to "Trafee Smartlink",
        "mobidea" to "Mobidea Smartlink",
        "adcombo" to "AdCombo",
        "maxbounty" to "MaxBounty",
        "clickdealer" to "ClickDealer",
        "adsempire" to "AdsEmpire",
        "clickbank" to "ClickBank",
        "cpagrip" to "CPAGrip",
        "ogads" to "OGAds",
        "adworkmedia" to "AdWorkMedia",
        "cpalead" to "CPAlead",
        "cpabuild" to "CPABuild",
        "adsterra" to "Adsterra",
        "zeropark" to "Zeropark",
        "popads" to "PopAds",
        "popcash" to "PopCash",
        "clickcease" to "ClickCease"
    )

    private val TRACKING_PARAM_KEYS = setOf(
        "subid", "subid1", "subid2", "subid3", "subid4", "subid5",
        "sub1", "sub2", "sub3", "sub4", "sub5", "s1", "s2", "s3",
        "clickid", "click_id", "aff_id", "aff_sub", "aff_sub1", "aff_sub2",
        "tid", "cmp", "cpid", "offer_id", "oid", "cid", "pid", "sid", "uid",
        "track_id", "token", "source", "bid", "gclid", "fbclid", "ttclid",
        "pixel", "flow_id", "lander_id", "keyword", "kw", "target", "dest",
        "redirect_url", "fallback_url", "browser_fallback_url", "u", "l"
    )

    /**
     * فحص وتحليل عميق لأي رابط للتعرف الفوري على هوية شبكة التتبع ونوع التوجيه
     */
    fun inspect(url: String, currentReferer: String? = null): TrackerProfile {
        val cleanUrl = url.trim()
        val lower = cleanUrl.lowercase()
        val uri = try { URI(cleanUrl) } catch (_: Exception) { null }
        val host = uri?.host?.lowercase().orEmpty()
        val path = uri?.path?.lowercase().orEmpty()
        val query = uri?.query?.lowercase().orEmpty()

        val detectedBrand = TRACKER_PATTERNS.firstOrNull { (key, _) ->
            lower.contains(key)
        }?.second

        val extractedParams = extractTrackingParams(cleanUrl)

        val isTrackerEndpoint = path.endsWith(".php") ||
            path.contains("/click") || path.contains("/track") ||
            path.contains("/jump") || path.contains("/redirect") ||
            path.contains("/smartlink") || path.contains("/router") ||
            path.contains("/flow") || path.contains("/lander") ||
            path.contains("/prelander") || path.contains("/transit") ||
            path.contains("/out/") || path.contains("/go/") ||
            path.contains("/c/") || path.contains("/r/") ||
            Regex("""/\d+/\d+$""").containsMatchIn(path)

        val hasTrackingParams = extractedParams.isNotEmpty() ||
            query.contains("subid") || query.contains("clickid") ||
            query.contains("aff_id") || query.contains("oid=") ||
            query.contains("tid=") || query.contains("cid=") ||
            query.contains("id=") || query.contains("u=") || query.contains("l=")

        val isLocker = lower.contains("locker") || lower.contains("unlock") ||
            lower.contains("cpagrip") || lower.contains("ogads") ||
            lower.contains("cpabuild") || lower.contains("adworkmedia") ||
            lower.contains("verify") || lower.contains("gdfqo")

        val isSmartlink = lower.contains("smartlink") || lower.contains("trafee") ||
            lower.contains("lospollos") || lower.contains("mobidea") ||
            lower.contains("monetag") || lower.contains("omg10")

        val isTds = lower.contains("tds") || lower.contains("keitaro") ||
            lower.contains("binom") || lower.contains("voluum") ||
            lower.contains("redtrack") || lower.contains("bemob")

        val isTracking = detectedBrand != null || isTrackerEndpoint || hasTrackingParams || isLocker

        val type = when {
            isLocker -> TrackerType.CONTENT_LOCKER
            isSmartlink -> TrackerType.SMARTLINK
            isTds -> TrackerType.TDS_ROUTER
            isTrackerEndpoint && !isLocker -> TrackerType.REDIRECT_BRIDGE
            detectedBrand != null -> TrackerType.AFFILIATE_NETWORK
            isTracking -> TrackerType.REDIRECT_BRIDGE
            else -> TrackerType.STANDARD_OFFER
        }

        val offerId = extractedParams["offer_id"]
            ?: extractedParams["oid"]
            ?: extractedParams["cid"]
            ?: extractedParams["id"]
            ?: Regex("""/(\d{4,12})(?:[/?#]|$)""").find(cleanUrl)?.groupValues?.getOrNull(1)

        val brandLabel = detectedBrand ?: if (isTracking) "Smart Tracker Engine" else "Universal Web"

        val summaryAr = when (type) {
            TrackerType.SMARTLINK -> "🚀 سمارت لينك ($brandLabel): توجيه ديناميكي متكيف — المحرك يحفظ الكوكيز والـ Referer ويعبر فوراً نحو العرض النهائي."
            TrackerType.TDS_ROUTER -> "🛡️ نظام TDS متطور ($brandLabel): فحص القفزات الوسيطة ونماذج POST الخفية وتمرير التوكنات بذكاء كامل."
            TrackerType.CONTENT_LOCKER -> "🔒 لوكر محتوى ($brandLabel): كشف اللوكر ومسح العروض المتاحة والمطابقة الدقيقة مع أهداف النقر."
            TrackerType.REDIRECT_BRIDGE -> "🔄 بوابة تتبع وسيطة ($brandLabel): عبور تلقائي لتحويلات Meta Refresh ونماذج العبور وزر المتابعة."
            TrackerType.AFFILIATE_NETWORK -> "💼 شبكة CPA ($brandLabel): ضبط البصمة الإنسانية وتثبيت التتبع لإثبات التحويل بنجاح."
            TrackerType.STANDARD_OFFER -> "🌐 موقع عرض عادي: جاهز للمسح الذكي وتعبئة الحقول والنقر التلقائي."
        }

        val summaryEn = "$brandLabel [${type.labelEn}]: Auto-hop preservation, subid persistence, and zero-stall bridge crossing active."

        val safeReferer = currentReferer?.takeIf { it.isNotBlank() } ?: "https://www.google.com/"

        return TrackerProfile(
            isTrackingUrl = isTracking,
            brandName = detectedBrand,
            trackerType = type,
            detectedParameters = extractedParams,
            hasTransitSignals = isTrackerEndpoint || hasTrackingParams,
            extractedOfferId = offerId,
            recommendedReferer = safeReferer,
            summaryAr = summaryAr,
            summaryEn = summaryEn
        )
    }

    /**
     * استخراج كافة معلمات التتبع (SubIDs, ClickIDs, AffIDs) من رابط العرض
     */
    fun extractTrackingParams(url: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        val uri = try { URI(url.trim()) } catch (_: Exception) { return emptyMap() }
        val query = uri.query ?: return emptyMap()
        for (pair in query.split("&")) {
            val parts = pair.split("=", limit = 2)
            if (parts.size == 2) {
                val key = parts[0].trim().lowercase()
                val value = parts[1].trim()
                if (key in TRACKING_PARAM_KEYS || key.startsWith("sub") || key.startsWith("aff_")) {
                    result[key] = value
                }
            }
        }
        return result
    }

    /**
     * كشف ما إذا كان الرابط يمثل مسار تتبع أو تحويل وسيط
     */
    fun isTrackingBridgeUrl(url: String): Boolean {
        return inspect(url).isTrackingUrl
    }
}

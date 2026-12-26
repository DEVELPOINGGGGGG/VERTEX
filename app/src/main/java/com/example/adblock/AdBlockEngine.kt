package com.example.adblock

import android.content.Context
import android.net.Uri
import com.example.data.BrowserRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class BlockResult { ALLOW, BLOCK_AD, BLOCK_TRACKER }

class AdBlockEngine(
    private val context: Context,
    private val repository: BrowserRepository
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val filterCacheDir = File(context.filesDir, "adblock_lists").apply { mkdirs() }

    @Volatile private var coreAdsEnabled = true
    @Volatile private var youtubeShieldEnabled = true
    @Volatile private var dynamicAdDomains: Set<String> = emptySet()
    @Volatile private var dynamicTrackerDomains: Set<String> = emptySet()
    @Volatile private var customBlockedDomains: Set<String> = emptySet()
    @Volatile private var customBlockedSubstrings: List<String> = emptyList()
    @Volatile private var whitelistDomains: Set<String> = emptySet()

    private val hostCheckCache = ConcurrentHashMap<String, BlockResult>(512)

    suspend fun reloadRules() = withContext(Dispatchers.IO) {
        val lists = repository.getFilterLists()
        val enabledMap = lists.associate { it.id to it.isEnabled }
        coreAdsEnabled = enabledMap["vortex_core_ads"] ?: true
        youtubeShieldEnabled = enabledMap["vortex_youtube_shield"] ?: true

        val adsBuilder = HashSet<String>(DefaultBlockRules.AD_DOMAINS.size + 5000)
        val trackersBuilder = HashSet<String>(DefaultBlockRules.TRACKER_DOMAINS.size + 3000)

        if (coreAdsEnabled) {
            adsBuilder.addAll(DefaultBlockRules.AD_DOMAINS)
        }
        trackersBuilder.addAll(DefaultBlockRules.TRACKER_DOMAINS)

        // Load cached community EasyList / EasyPrivacy / Peter Lowe lists if enabled
        lists.filter { !it.isBuiltIn && it.isEnabled }.forEach { list ->
            val file = File(filterCacheDir, "${list.id}.txt")
            if (file.exists()) {
                val target = if (list.category.equals("Privacy", ignoreCase = true) ||
                    list.category.equals("Trackers", ignoreCase = true)
                ) trackersBuilder else adsBuilder
                parseFilterFileInto(file, target)
            }
        }

        // Load custom user rules
        val customBlockedDom = HashSet<String>()
        val customBlockedSub = mutableListOf<String>()
        val whitelistDom = HashSet<String>()
        repository.getEnabledCustomRules().forEach { rule ->
            val cleaned = rule.rule.trim().lowercase()
                .removePrefix("||")
                .removePrefix("@@||")
                .substringBefore("^")
                .substringBefore("$")
                .trim()
            if (cleaned.isNotEmpty()) {
                if (rule.isWhitelist || rule.rule.trim().startsWith("@@")) {
                    whitelistDom.add(cleaned.removePrefix("www."))
                } else if (cleaned.contains("/") || cleaned.contains("?")) {
                    customBlockedSub.add(cleaned)
                } else {
                    customBlockedDom.add(cleaned.removePrefix("www."))
                }
            }
        }

        dynamicAdDomains = adsBuilder
        dynamicTrackerDomains = trackersBuilder
        customBlockedDomains = customBlockedDom
        customBlockedSubstrings = customBlockedSub
        whitelistDomains = whitelistDom
        hostCheckCache.clear()
    }

    suspend fun updateRemoteList(listId: String, sourceUrl: String): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(sourceUrl)
                    .header("User-Agent", "VortexBrowser/1.0")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("HTTP ${response.code}")
                    val body = response.body?.string() ?: error("Empty response")
                    val outFile = File(filterCacheDir, "$listId.txt")
                    val extracted = extractDomainsFromFilterText(body)
                    outFile.writeText(extracted.joinToString("\n"))
                    repository.updateFilterListStats(listId, extracted.size)
                    reloadRules()
                    extracted.size
                }
            }
        }

    fun shouldBlockRequest(requestUrl: String, pageUrl: String?): BlockResult {
        if (requestUrl.isBlank() || requestUrl.startsWith("data:") || requestUrl.startsWith("blob:")) {
            return BlockResult.ALLOW
        }
        val lowerUrl = requestUrl.lowercase()
        val uri = runCatching { Uri.parse(lowerUrl) }.getOrNull() ?: return BlockResult.ALLOW
        val host = uri.host?.removePrefix("www.") ?: return BlockResult.ALLOW

        val pageHost = pageUrl?.let {
            runCatching { Uri.parse(it.lowercase()).host?.removePrefix("www.") }.getOrNull()
        }

        // Always allow YouTube search suggestions, thumbnails, fonts, and Google Sign-In endpoints
        if (isEssentialYoutubeOrAuthRequest(host, lowerUrl)) {
            return BlockResult.ALLOW
        }

        // Never block main user navigation whitelist domains
        if (pageHost != null && matchesDomainSet(pageHost, whitelistDomains)) {
            return BlockResult.ALLOW
        }
        if (matchesDomainSet(host, whitelistDomains)) return BlockResult.ALLOW

        // Custom user block rules
        if (matchesDomainSet(host, customBlockedDomains)) return BlockResult.BLOCK_AD
        for (pattern in customBlockedSubstrings) {
            if (lowerUrl.contains(pattern)) return BlockResult.BLOCK_AD
        }

        // YouTube ad endpoint filtering
        if (youtubeShieldEnabled &&
            (host.contains("youtube.com") || host.contains("googlevideo.com") ||
                host.contains("ytimg.com") || host.contains("doubleclick.net") ||
                host.contains("google.com"))
        ) {
            for (ytPat in DefaultBlockRules.YOUTUBE_AD_PATH_PATTERNS) {
                if (lowerUrl.contains(ytPat)) return BlockResult.BLOCK_AD
            }
        }

        // Host cache lookup
        hostCheckCache[host]?.let { cached ->
            if (cached != BlockResult.ALLOW) return cached
        }

        if (matchesDomainSet(host, dynamicAdDomains)) {
            hostCheckCache[host] = BlockResult.BLOCK_AD
            return BlockResult.BLOCK_AD
        }
        if (matchesDomainSet(host, dynamicTrackerDomains)) {
            hostCheckCache[host] = BlockResult.BLOCK_TRACKER
            return BlockResult.BLOCK_TRACKER
        }

        // Universal heuristic: block third-party ad/tracker/popup subdomains on ALL websites
        if (coreAdsEnabled) {
            val isThirdParty = pageHost == null || (!host.endsWith(pageHost) && !pageHost.endsWith(host))
            if (isThirdParty) {
                for (prefix in DefaultBlockRules.AD_SUBDOMAIN_PREFIXES) {
                    if (host.startsWith(prefix)) {
                        val result = if (prefix.startsWith("track") || prefix.startsWith("analytic") ||
                            prefix.startsWith("metric") || prefix.startsWith("pixel") || prefix.startsWith("telemetry")
                        ) BlockResult.BLOCK_TRACKER else BlockResult.BLOCK_AD
                        hostCheckCache[host] = result
                        return result
                    }
                }
            }
            for (pat in DefaultBlockRules.GENERIC_AD_URL_PATTERNS) {
                if (lowerUrl.contains(pat)) return BlockResult.BLOCK_AD
            }
        }

        if (hostCheckCache.size > 4000) hostCheckCache.clear()
        hostCheckCache[host] = BlockResult.ALLOW
        return BlockResult.ALLOW
    }

    private fun isEssentialYoutubeOrAuthRequest(host: String, lowerUrl: String): Boolean {
        // Never block YouTube video/audio streams, player JS/CSS, attestation, or playback APIs
        if (host.endsWith("googlevideo.com") ||
            host == "jnn-pa.googleapis.com" ||
            host == "youtubei.googleapis.com" && !lowerUrl.contains("/ad_break") ||
            host.startsWith("suggestqueries") ||
            lowerUrl.contains("/complete/search") ||
            lowerUrl.contains("/youtubei/v1/search") ||
            lowerUrl.contains("/youtubei/v1/browse") ||
            lowerUrl.contains("/youtubei/v1/guide") ||
            lowerUrl.contains("/youtubei/v1/account") ||
            lowerUrl.contains("/youtubei/v1/next") ||
            (lowerUrl.contains("/youtubei/v1/player") && !lowerUrl.contains("/ad_break")) ||
            lowerUrl.contains("/api/stats/playback") ||
            lowerUrl.contains("/api/stats/watchtime") ||
            lowerUrl.contains("/api/stats/atr") ||
            (host.endsWith("youtube.com") && lowerUrl.contains("/s/player/"))
        ) {
            return true
        }
        return host == "i.ytimg.com" ||
            host == "s.ytimg.com" ||
            host.endsWith(".ytimg.com") ||
            host == "yt3.ggpht.com" ||
            host.endsWith(".ggpht.com") ||
            host == "yt3.googleusercontent.com" ||
            host == "fonts.googleapis.com" ||
            host == "fonts.gstatic.com" ||
            host == "www.gstatic.com" ||
            host == "accounts.google.com" ||
            host == "myaccount.google.com" ||
            host == "oauth2.googleapis.com" ||
            host == "consent.youtube.com" ||
            host == "consent.google.com"
    }

    private fun matchesDomainSet(host: String, set: Set<String>): Boolean {
        if (set.isEmpty()) return false
        var current = host
        while (true) {
            if (set.contains(current)) return true
            val dot = current.indexOf('.')
            if (dot < 0 || dot >= current.length - 1) return false
            current = current.substring(dot + 1)
        }
    }

    private fun parseFilterFileInto(file: File, target: MutableSet<String>) {
        runCatching {
            file.useLines { lines ->
                var count = 0
                for (line in lines) {
                    val trimmed = line.trim()
                    if (trimmed.isNotEmpty() && !trimmed.startsWith("#") && !trimmed.startsWith("!")) {
                        target.add(trimmed)
                        count++
                        if (count > 35000) break
                    }
                }
            }
        }
    }

    private fun extractDomainsFromFilterText(text: String): List<String> {
        val result = LinkedHashSet<String>()
        val domainRegex = Regex("""^[a-z0-9][a-z0-9.-]*\.[a-z]{2,}$""")
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim().lowercase()
            if (line.isEmpty() || line.startsWith("!") || line.startsWith("#") || line.startsWith("[")) {
                continue
            }
            if (line.startsWith("@@") || line.contains("##") || line.contains("#@#")) continue
            val extracted = when {
                line.startsWith("0.0.0.0 ") || line.startsWith("127.0.0.1 ") ->
                    line.substringAfter(' ').substringBefore(' ').trim()
                line.startsWith("||") -> {
                    val body = line.removePrefix("||")
                    if (body.contains("/") || body.contains("*")) continue
                    body.substringBefore("^").substringBefore("$").trim()
                }
                else -> continue
            }.removePrefix("www.")
            if (extracted.length in 4..80 && domainRegex.matches(extracted) && extracted != "localhost") {
                result.add(extracted)
                if (result.size >= 30000) break
            }
        }
        return result.toList()
    }
}

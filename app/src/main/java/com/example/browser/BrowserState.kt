package com.example.browser

import android.graphics.Bitmap

enum class ActiveScreen {
    BROWSER,
    TABS,
    EXTENSIONS,
    DOWNLOADS,
    LIBRARY
}

enum class SearchEngine(val label: String, val searchTemplate: String, val homeUrl: String) {
    BRAVE("Brave", "https://search.brave.com/search?q=%s", "https://search.brave.com"),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s", "https://duckduckgo.com"),
    GOOGLE("Google", "https://www.google.com/search?q=%s", "https://www.google.com");

    companion object {
        fun fromLabel(label: String): SearchEngine =
            entries.firstOrNull { it.label.equals(label, ignoreCase = true) } ?: BRAVE
    }
}

data class BrowserTab(
    val id: String,
    val url: String = "vortex://newtab",
    val title: String = "New Tab",
    val isPrivate: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val adsBlocked: Int = 0,
    val trackersBlocked: Int = 0,
    val favicon: Bitmap? = null,
    val detectedVideo: DetectedVideoInfo? = null
) {
    val isHome: Boolean get() = url.isBlank() || url == "vortex://newtab"
    val isSecure: Boolean get() = url.startsWith("https://", ignoreCase = true)
    val isYoutubeVideo: Boolean get() = detectedVideo != null || isYoutubeWatchUrl(url)
}

data class DetectedVideoInfo(
    val url: String,
    val title: String,
    val videoId: String,
    val thumbnailUrl: String = ""
)

data class VideoFormatOption(
    val id: String,
    val label: String,
    val detail: String,
    val formatSelector: String,
    val isAudioOnly: Boolean = false,
    val extension: String = "mp4",
    val estimatedSizeText: String = ""
)

data class DownloadSheetState(
    val videoUrl: String,
    val title: String,
    val thumbnailUrl: String = "",
    val uploader: String = "",
    val durationText: String = "",
    val isLoadingFormats: Boolean = false,
    val error: String? = null,
    val options: List<VideoFormatOption> = DEFAULT_FORMAT_OPTIONS,
    val selectedOptionId: String = "720p",
    val useFastAria2: Boolean = true
)

data class BackgroundMediaState(
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val host: String = "",
    val durationSec: Int = 0,
    val positionSec: Int = 0,
    val pageUrl: String = "",
    val thumbnailUrl: String = ""
)

data class YoutubeExtrasState(
    val playbackSpeed: Float = 1.0f,
    val loopEnabled: Boolean = false,
    val audioOnlyMode: Boolean = false,
    val sleepTimerMinutes: Int = 0,
    val sleepTimerRemainingSec: Int = 0
)

val DEFAULT_FORMAT_OPTIONS: List<VideoFormatOption> = listOf(
    VideoFormatOption(
        id = "1080p",
        label = "1080p Full HD",
        detail = "MP4 • Best H.264 video + audio",
        formatSelector = "bestvideo[height<=1080][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=1080]+bestaudio/best[height<=1080][ext=mp4]/best",
        extension = "mp4"
    ),
    VideoFormatOption(
        id = "720p",
        label = "720p HD",
        detail = "MP4 • Crisp & fast download",
        formatSelector = "bestvideo[height<=720][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=720]+bestaudio/best[height<=720][ext=mp4]/best",
        extension = "mp4"
    ),
    VideoFormatOption(
        id = "480p",
        label = "480p Standard",
        detail = "MP4 • Balanced file size",
        formatSelector = "bestvideo[height<=480][ext=mp4]+bestaudio[ext=m4a]/best[height<=480][ext=mp4]/best[height<=480]/best",
        extension = "mp4"
    ),
    VideoFormatOption(
        id = "360p",
        label = "360p Data Saver",
        detail = "MP4 • Small & quick",
        formatSelector = "best[height<=360][ext=mp4]/best[height<=360]/worst",
        extension = "mp4"
    ),
    VideoFormatOption(
        id = "audio",
        label = "Audio Only",
        detail = "M4A • High quality music / podcast",
        formatSelector = "bestaudio[ext=m4a]/bestaudio/best",
        isAudioOnly = true,
        extension = "m4a"
    )
)

fun isYoutubeHost(url: String): Boolean {
    val lower = url.lowercase()
    return lower.contains("://youtube.com") ||
        lower.contains(".youtube.com") ||
        lower.contains("://youtu.be")
}

fun isYoutubeWatchUrl(url: String): Boolean {
    val lower = url.lowercase()
    if (!isYoutubeHost(lower)) return false
    return lower.contains("/watch") || lower.contains("/shorts/") || lower.contains("/live/") ||
        lower.contains("://youtu.be/")
}

fun extractYoutubeId(url: String): String {
    return runCatching {
        val uri = android.net.Uri.parse(url)
        val v = uri.getQueryParameter("v")
        if (!v.isNullOrBlank()) return v
        val path = uri.path.orEmpty()
        when {
            path.startsWith("/shorts/") -> path.removePrefix("/shorts/").substringBefore("/")
            path.startsWith("/live/") -> path.removePrefix("/live/").substringBefore("/")
            uri.host?.contains("youtu.be") == true -> path.trimStart('/').substringBefore("/")
            else -> ""
        }
    }.getOrDefault("")
}

fun buildDisplayHost(url: String): String {
    if (url.isBlank() || url == "vortex://newtab") return "New Tab"
    return runCatching {
        val host = android.net.Uri.parse(url).host.orEmpty()
        host.removePrefix("www.").removePrefix("m.").ifBlank { url }
    }.getOrDefault(url)
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format("%.2f GB", gb)
        mb >= 1.0 -> String.format("%.1f MB", mb)
        else -> String.format("%.0f KB", kb)
    }
}

fun formatDuration(seconds: Long): String {
    if (seconds <= 0L) return ""
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%d:%02d", m, s)
}

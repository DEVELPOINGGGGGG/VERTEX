package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Direct in-process bus so screen-off handoff starts loading immediately even on Android ROMs
 * (Samsung/Xiaomi/Oppo/Android 14+) that defer background Activity starts behind the lock screen.
 */
object YoutubeHandoffBus {
    @Volatile
    var onHandoff: ((url: String, title: String, artist: String, startSec: Long) -> Unit)? = null
}

/**
 * Accessibility helper strictly scoped to the official YouTube Android app (`com.google.android.youtube`).
 * 1. Automatically clicks "Skip" / "Skip ad" buttons and optionally mutes media volume during ads.
 * 2. Optional Screen-Off Background Handoff: when the user turns off the screen while actively
 *    watching a video in the official YouTube app, resolves that video & timestamp and opens it
 *    automatically in Vortex's built-in ad-free background player.
 *
 * Screen text is kept strictly in memory only during active playback and never stored remotely or logged.
 */
class YoutubeAdSkipAccessibilityService : AccessibilityService() {

    private var didMuteStream = false
    private var lastSkipTimestampMs = 0L

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    @Volatile private var lastInYoutubeMs: Long = 0L
    @Volatile private var lastPlayingMs: Long = 0L
    @Volatile private var lastVideoTitle: String = ""
    @Volatile private var lastChannelName: String = ""
    @Volatile private var lastPositionSec: Long = 0L
    @Volatile private var lastDirectUrl: String = ""
    @Volatile private var lastHandoffTriggeredMs: Long = 0L

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                maybeTriggerScreenOffHandoff()
            }
        }
    }
    private var receiverRegistered = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (!receiverRegistered) {
            runCatching {
                val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    // System broadcasts like ACTION_SCREEN_OFF require RECEIVER_EXPORTED on Android 13+
                    registerReceiver(screenOffReceiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    registerReceiver(screenOffReceiver, filter)
                }
                receiverRegistered = true
            }.onFailure {
                Log.w(TAG, "Failed registering SCREEN_OFF receiver: ${it.message}")
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg != YOUTUBE_PACKAGE) {
            restoreMuteIfNeeded()
            return
        }

        val now = System.currentTimeMillis()
        lastInYoutubeMs = now

        val audio = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audio?.isMusicActive == true) {
            lastPlayingMs = now
        }

        val root = rootInActiveWindow ?: return
        try {
            if (isScreenOffHandoffEnabled(this)) {
                captureActiveYoutubePlayback(root, now)
            }

            val clickedSkip = tryClickSkipButton(root)
            if (clickedSkip) {
                if (now - lastSkipTimestampMs > 600L) {
                    lastSkipTimestampMs = now
                    incrementSkippedCount(this)
                }
                restoreMuteIfNeeded()
                return
            }

            if (isAutoMuteEnabled(this)) {
                val adPlaying = isOfficialYoutubeAdVisible(root)
                if (adPlaying) {
                    muteMediaStream()
                } else {
                    restoreMuteIfNeeded()
                }
            } else {
                restoreMuteIfNeeded()
            }
        } catch (_: Throwable) {
            // Never crash accessibility service on transient recycled nodes
        }
    }

    private fun captureActiveYoutubePlayback(root: AccessibilityNodeInfo, now: Long) {
        var foundTitle = ""

        // 1. Try known YouTube resource IDs first
        for (viewId in TITLE_VIEW_IDS) {
            val nodes = root.findAccessibilityNodeInfosByViewId(viewId)
            for (n in nodes) {
                val t = n.text?.toString()?.trim().orEmpty()
                if (isPlausibleVideoTitle(t)) {
                    foundTitle = t
                    break
                }
            }
            if (foundTitle.isNotEmpty()) break
        }

        // 2. Fallback for modern Litho/Compose YouTube UIs where title nodes have no resource ID
        if (foundTitle.isEmpty()) {
            val bounds = Rect()
            root.getBoundsInScreen(bounds)
            val screenHeight = bounds.height().coerceAtLeast(1200)
            val candidates = mutableListOf<String>()
            collectTitleCandidates(root, screenHeight, candidates, depth = 0)
            foundTitle = candidates.maxByOrNull { it.length }.orEmpty()
        }

        if (foundTitle.isNotEmpty()) {
            lastVideoTitle = foundTitle
            setLastStatus(this, "Ready: ${foundTitle.take(42)}")
        }

        // Channel / Publisher
        for (viewId in CHANNEL_VIEW_IDS) {
            val nodes = root.findAccessibilityNodeInfosByViewId(viewId)
            for (n in nodes) {
                val c = n.text?.toString()?.trim().orEmpty()
                if (c.length in 2..80 && !IGNORED_UI_LABELS.contains(c.lowercase())) {
                    lastChannelName = c
                    break
                }
            }
            if (lastChannelName.isNotEmpty() && nodes.isNotEmpty()) break
        }

        // Timestamp (e.g., "1:42" or "1:02:15")
        for (viewId in TIME_BAR_VIEW_IDS) {
            val nodes = root.findAccessibilityNodeInfosByViewId(viewId)
            for (n in nodes) {
                val raw = n.text?.toString()?.trim().orEmpty()
                val parsed = parseTimestampSeconds(raw)
                if (parsed >= 0L) {
                    lastPositionSec = parsed
                    break
                }
            }
        }

        // Check if Pause button is visible (video is actively playing even if volume is 0)
        val pauseNodes = root.findAccessibilityNodeInfosByText("Pause")
        if (pauseNodes.any {
                it.isVisibleToUser &&
                    (it.contentDescription?.toString()?.contains("pause", ignoreCase = true) == true ||
                        it.text?.toString()?.equals("Pause", ignoreCase = true) == true)
            }
        ) {
            lastPlayingMs = now
        }

        // Capture direct YouTube URL if exposed anywhere in the window
        for (n in root.findAccessibilityNodeInfosByText("youtu")) {
            val txt = (n.text?.toString() ?: "") + " " + (n.contentDescription?.toString() ?: "")
            val found = YOUTUBE_URL_REGEX.find(txt)?.value
            if (!found.isNullOrBlank()) {
                lastDirectUrl = found
                break
            }
        }
    }

    private fun collectTitleCandidates(
        node: AccessibilityNodeInfo?,
        screenHeight: Int,
        out: MutableList<String>,
        depth: Int
    ) {
        if (node == null || depth > 14 || out.size >= 12) return
        if (!node.isClickable && node.isVisibleToUser) {
            val raw = node.text?.toString()?.trim().orEmpty()
            if (isPlausibleVideoTitle(raw)) {
                val r = Rect()
                node.getBoundsInScreen(r)
                // Watch page titles sit below the video player & above comments/bottom nav
                if (r.top >= screenHeight * 0.16 && r.bottom <= screenHeight * 0.80 && r.height() in 20..300) {
                    out.add(raw)
                }
            }
        }
        val childCount = node.childCount.coerceAtMost(24)
        for (i in 0 until childCount) {
            collectTitleCandidates(node.getChild(i), screenHeight, out, depth + 1)
        }
    }

    private fun isPlausibleVideoTitle(raw: String): Boolean {
        if (raw.length !in 6..180) return false
        val lower = raw.lowercase()
        if (IGNORED_UI_LABELS.contains(lower)) return false
        if (TIME_REGEX.matches(raw)) return false
        if (lower.startsWith("http://") || lower.startsWith("https://")) return false
        if (lower.contains("skip ad") || lower.contains("subscribed") || lower.contains("sponsored")) return false
        if (lower.endsWith(" views") || lower.endsWith(" subscribers") || lower.contains(" · ")) return false
        if (lower.startsWith("comments ") || lower.startsWith("tap to ")) return false
        return raw.any { it.isLetter() }
    }

    private fun maybeTriggerScreenOffHandoff() {
        if (!isScreenOffHandoffEnabled(this)) return

        val now = System.currentTimeMillis()
        if (now - lastHandoffTriggeredMs < 4000L) return

        // Don't trigger if the user was actually inside Vortex right before locking the screen
        if (lastVortexResumeMs > lastInYoutubeMs) return

        // Accept null, systemui (lock screen appearing), or YouTube itself as the active package
        val activePkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
        val isAllowedPkg = activePkg == null ||
            activePkg == YOUTUBE_PACKAGE ||
            activePkg == "com.android.systemui" ||
            activePkg == "android"
        val recentlyInYoutube = (now - lastInYoutubeMs) <= 60_000L
        if (!isAllowedPkg || !recentlyInYoutube) return

        val audio = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val isPlayingNow = (audio?.isMusicActive == true) || (now - lastPlayingMs) <= 15_000L
        if (!isPlayingNow) {
            setLastStatus(this, "Skipped: no YouTube audio was playing")
            return
        }

        // One final quick read if YouTube is still the active root
        runCatching {
            rootInActiveWindow?.let { root ->
                if (root.packageName?.toString() == YOUTUBE_PACKAGE) {
                    captureActiveYoutubePlayback(root, now)
                }
            }
        }

        val capturedTitle = lastVideoTitle.trim()
        val capturedChannel = lastChannelName.trim()
        val capturedDirectUrl = lastDirectUrl.trim()
        val capturedPosSec = lastPositionSec

        if (capturedDirectUrl.isBlank() && capturedTitle.isBlank()) {
            setLastStatus(this, "Skipped: title hidden (tap Share → Vortex)")
            return
        }

        lastHandoffTriggeredMs = now
        setLastStatus(this, "Handoff started: ${capturedTitle.take(36)}")
        Log.i(TAG, "Screen-off YouTube handoff triggered (title='${capturedTitle.take(40)}', t=${capturedPosSec}s)")

        val pm = getSystemService(PowerManager::class.java)
        val wl = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Vortex::YtHandoffWakeLock")
            ?.apply { setReferenceCounted(false); acquire(25_000L) }

        MediaPlaybackService.update(
            context = this,
            title = capturedTitle.ifBlank { "Loading YouTube audio..." },
            artist = capturedChannel.ifBlank { "YouTube" },
            host = "m.youtube.com",
            isPlaying = true,
            durationSec = 0L,
            positionSec = capturedPosSec
        )

        serviceScope.launch {
            try {
                val resolvedUrl = resolveHandoffUrl(capturedDirectUrl, capturedTitle, capturedChannel, capturedPosSec)
                if (resolvedUrl.isNullOrBlank()) {
                    setLastStatus(this@YoutubeAdSkipAccessibilityService, "Failed finding video link (try Share → Vortex)")
                    MediaPlaybackService.stop(this@YoutubeAdSkipAccessibilityService)
                    return@launch
                }

                // 1. Prefer instant in-process dispatch (works reliably even behind the lock screen)
                val busCallback = YoutubeHandoffBus.onHandoff
                if (busCallback != null) {
                    busCallback.invoke(resolvedUrl, capturedTitle, capturedChannel, capturedPosSec)
                } else {
                    // 2. Fallback: cold-launch MainActivity if Vortex isn't alive yet
                    val launchIntent = Intent(this@YoutubeAdSkipAccessibilityService, MainActivity::class.java).apply {
                        action = MainActivity.ACTION_PLAY_YOUTUBE_HANDOFF
                        putExtra(MainActivity.EXTRA_HANDOFF_URL, resolvedUrl)
                        putExtra(MainActivity.EXTRA_HANDOFF_TITLE, capturedTitle)
                        putExtra(MainActivity.EXTRA_HANDOFF_ARTIST, capturedChannel)
                        putExtra(MainActivity.EXTRA_HANDOFF_START_SEC, capturedPosSec)
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP
                        )
                    }
                    startActivity(launchIntent)
                }
                setLastStatus(this@YoutubeAdSkipAccessibilityService, "Playing in background: ${capturedTitle.take(32)}")
            } catch (e: Exception) {
                setLastStatus(this@YoutubeAdSkipAccessibilityService, "Handoff error: ${e.message?.take(40)}")
                Log.w(TAG, "Handoff launch failed: ${e.message}")
            } finally {
                runCatching { if (wl?.isHeld == true) wl.release() }
            }
        }
    }

    private fun resolveHandoffUrl(
        directUrl: String,
        title: String,
        channel: String,
        startSec: Long
    ): String? {
        if (directUrl.isNotBlank()) {
            return appendTimestampIfMissing(directUrl, startSec)
        }
        val query = listOf(title, channel).filter { it.isNotBlank() }.joinToString(" ").trim()
        if (query.isBlank()) return null

        val encoded = URLEncoder.encode(query, "UTF-8")
        val searchUrl = "https://m.youtube.com/results?search_query=$encoded"
        val req = Request.Builder()
            .url(searchUrl)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
            )
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                val videoId = VIDEO_ID_JSON_REGEX.find(body)?.groupValues?.getOrNull(1)
                    ?: VIDEO_ID_ESCAPED_REGEX.find(body)?.groupValues?.getOrNull(1)
                    ?: return@use null
                val tParam = if (startSec > 0L) "&t=${startSec}s" else ""
                "https://m.youtube.com/watch?v=$videoId$tParam&autoplay=1"
            }
        }.getOrNull()
    }

    private fun appendTimestampIfMissing(rawUrl: String, startSec: Long): String {
        val base = rawUrl.trim()
        if (startSec <= 0L || base.contains("t=") || base.contains("/shorts/")) return base
        val sep = if (base.contains("?")) "&" else "?"
        return "${base}${sep}t=${startSec}s"
    }

    private fun parseTimestampSeconds(raw: String): Long {
        if (!TIME_REGEX.matches(raw)) return -1L
        val parts = raw.split(':').mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60L + parts[1]
            3 -> parts[0] * 3600L + parts[1] * 60L + parts[2]
            else -> -1L
        }
    }

    private fun tryClickSkipButton(root: AccessibilityNodeInfo): Boolean {
        for (viewId in SKIP_VIEW_IDS) {
            val matches = root.findAccessibilityNodeInfosByViewId(viewId)
            for (node in matches) {
                if (performClickUpwards(node)) return true
            }
        }
        for (label in SKIP_TEXT_LABELS) {
            val matches = root.findAccessibilityNodeInfosByText(label)
            for (node in matches) {
                val text = (node.text?.toString() ?: "").trim()
                val desc = (node.contentDescription?.toString() ?: "").trim()
                val combined = text.ifEmpty { desc }
                if (isExactSkipLabel(combined) && performClickUpwards(node)) {
                    return true
                }
            }
        }
        return false
    }

    private fun isExactSkipLabel(raw: String): Boolean {
        if (raw.isEmpty() || raw.length > 24) return false
        val lower = raw.lowercase()
        return lower == "skip" ||
            lower == "skip ad" ||
            lower == "skip ads" ||
            lower.startsWith("skip ad") ||
            lower == "skip video"
    }

    private fun performClickUpwards(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 4) {
            if (current.isClickable && current.isEnabled && current.isVisibleToUser) {
                return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            current = current.parent
            depth++
        }
        return false
    }

    private fun isOfficialYoutubeAdVisible(root: AccessibilityNodeInfo): Boolean {
        for (viewId in AD_INDICATOR_VIEW_IDS) {
            val nodes = root.findAccessibilityNodeInfosByViewId(viewId)
            if (nodes.any { it.isVisibleToUser }) return true
        }
        return false
    }

    private fun muteMediaStream() {
        val audio = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (!didMuteStream) {
            val isAlreadyMuted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                audio.isStreamMute(AudioManager.STREAM_MUSIC)
            } else {
                audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
            }
            if (!isAlreadyMuted) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
                } else {
                    @Suppress("DEPRECATION")
                    audio.setStreamMute(AudioManager.STREAM_MUSIC, true)
                }
                didMuteStream = true
            }
        }
    }

    private fun restoreMuteIfNeeded() {
        if (!didMuteStream) return
        val audio = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
        } else {
            @Suppress("DEPRECATION")
            audio.setStreamMute(AudioManager.STREAM_MUSIC, false)
        }
        didMuteStream = false
    }

    override fun onInterrupt() {
        restoreMuteIfNeeded()
    }

    override fun onDestroy() {
        restoreMuteIfNeeded()
        if (receiverRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            receiverRegistered = false
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "YtAdSkipService"
        const val YOUTUBE_PACKAGE = "com.google.android.youtube"
        private const val PREFS_NAME = "vortex_yt_app_skipper"
        private const val KEY_AUTO_MUTE = "auto_mute_ads"
        private const val KEY_SCREEN_OFF_HANDOFF = "screen_off_bg_handoff"
        private const val KEY_SKIPPED_COUNT = "skipped_count"
        private const val KEY_LAST_STATUS = "last_handoff_status"

        @Volatile
        private var lastVortexResumeMs: Long = 0L

        private val TIME_REGEX = Regex("""^\d{1,2}:\d{2}(:\d{2})?$""")
        private val YOUTUBE_URL_REGEX = Regex("""https?://(www\.|m\.)?(youtube\.com|youtu\.be)/[^\s"']+""")
        private val VIDEO_ID_JSON_REGEX = Regex(""""videoId"\s*:\s*"([a-zA-Z0-9_-]{11})"""")
        private val VIDEO_ID_ESCAPED_REGEX = Regex("""\\"videoId\\"\s*:\s*\\"([a-zA-Z0-9_-]{11})\\"""")

        private val IGNORED_UI_LABELS = setOf(
            "youtube", "subscribe", "subscribed", "share", "remix", "download", "save",
            "comments", "clip", "thanks", "ask", "promote", "report", "home", "shorts",
            "subscriptions", "you", "library", "autoplay", "captions", "settings", "more",
            "description", "transcript", "live chat", "sort by", "top", "newest"
        )

        private val SKIP_VIEW_IDS = listOf(
            "com.google.android.youtube:id/skip_ad_button",
            "com.google.android.youtube:id/skip_ad_button_text",
            "com.google.android.youtube:id/skip_ad_button_container",
            "com.google.android.youtube:id/modern_skip_ad_text",
            "com.google.android.youtube:id/skip_ad_button_icon"
        )

        private val SKIP_TEXT_LABELS = listOf("Skip ad", "Skip ads", "Skip")

        private val AD_INDICATOR_VIEW_IDS = listOf(
            "com.google.android.youtube:id/ad_countdown",
            "com.google.android.youtube:id/ad_progress_text",
            "com.google.android.youtube:id/ad_badge",
            "com.google.android.youtube:id/ad_overlay",
            "com.google.android.youtube:id/player_learn_more_button",
            "com.google.android.youtube:id/ad_cta_button"
        )

        private val TITLE_VIEW_IDS = listOf(
            "com.google.android.youtube:id/title",
            "com.google.android.youtube:id/player_video_title_view",
            "com.google.android.youtube:id/video_title",
            "com.google.android.youtube:id/slim_video_information_title",
            "com.google.android.youtube:id/reel_player_title"
        )

        private val CHANNEL_VIEW_IDS = listOf(
            "com.google.android.youtube:id/channel_name",
            "com.google.android.youtube:id/owner_name",
            "com.google.android.youtube:id/reel_channel_name"
        )

        private val TIME_BAR_VIEW_IDS = listOf(
            "com.google.android.youtube:id/time_bar_current_time",
            "com.google.android.youtube:id/current_time",
            "com.google.android.youtube:id/player_time_bar_current_time"
        )

        fun markVortexActive() {
            lastVortexResumeMs = System.currentTimeMillis()
        }

        fun isEnabled(context: Context): Boolean {
            val expected = ComponentName(context, YoutubeAdSkipAccessibilityService::class.java).flattenToString()
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
        }

        fun openAccessibilitySettings(context: Context) {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }

        fun isAutoMuteEnabled(context: Context): Boolean {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_AUTO_MUTE, true)
        }

        fun setAutoMuteEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_AUTO_MUTE, enabled)
                .apply()
        }

        fun isScreenOffHandoffEnabled(context: Context): Boolean {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_SCREEN_OFF_HANDOFF, true)
        }

        fun setScreenOffHandoffEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_SCREEN_OFF_HANDOFF, enabled)
                .apply()
        }

        fun getSkippedCount(context: Context): Int {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_SKIPPED_COUNT, 0)
        }

        fun getLastStatus(context: Context): String {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LAST_STATUS, "").orEmpty()
        }

        private fun setLastStatus(context: Context, status: String) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_STATUS, status)
                .apply()
        }

        private fun incrementSkippedCount(context: Context) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putInt(KEY_SKIPPED_COUNT, prefs.getInt(KEY_SKIPPED_COUNT, 0) + 1).apply()
        }
    }
}

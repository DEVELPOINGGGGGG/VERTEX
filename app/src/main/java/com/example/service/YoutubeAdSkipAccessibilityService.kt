package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Accessibility helper strictly scoped to the official YouTube Android app (`com.google.android.youtube`).
 * Automatically clicks "Skip" / "Skip ad" buttons as soon as they appear and optionally mutes
 * media audio while an ad is actively playing, then restores audio when the video resumes.
 *
 * Does NOT log, store, or transmit any screen content.
 */
class YoutubeAdSkipAccessibilityService : AccessibilityService() {

    private var didMuteStream = false
    private var lastSkipTimestampMs = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg != YOUTUBE_PACKAGE) {
            restoreMuteIfNeeded()
            return
        }

        val root = rootInActiveWindow ?: return
        try {
            val clickedSkip = tryClickSkipButton(root)
            if (clickedSkip) {
                val now = System.currentTimeMillis()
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

    private fun tryClickSkipButton(root: AccessibilityNodeInfo): Boolean {
        // 1. Check known YouTube Skip Ad resource IDs first (fastest & most accurate)
        for (viewId in SKIP_VIEW_IDS) {
            val matches = root.findAccessibilityNodeInfosByViewId(viewId)
            for (node in matches) {
                if (performClickUpwards(node)) return true
            }
        }

        // 2. Fallback: match clickable nodes whose text/description starts with "Skip"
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
        super.onDestroy()
    }

    companion object {
        const val YOUTUBE_PACKAGE = "com.google.android.youtube"
        private const val PREFS_NAME = "vortex_yt_app_skipper"
        private const val KEY_AUTO_MUTE = "auto_mute_ads"
        private const val KEY_SKIPPED_COUNT = "skipped_count"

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

        fun getSkippedCount(context: Context): Int {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_SKIPPED_COUNT, 0)
        }

        private fun incrementSkippedCount(context: Context) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putInt(KEY_SKIPPED_COUNT, prefs.getInt(KEY_SKIPPED_COUNT, 0) + 1).apply()
        }
    }
}

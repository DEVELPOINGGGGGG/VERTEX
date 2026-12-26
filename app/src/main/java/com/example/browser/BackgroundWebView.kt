package com.example.browser

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Build
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * Custom WebView that preserves media playback and timers when the window is hidden
 * (e.g., screen off or switched to another app) whenever background playback is enabled.
 * Configured for crisp 1:1 native mobile rendering (especially YouTube) and durable sign-in cookies.
 */
@SuppressLint("SetJavaScriptEnabled")
class BackgroundWebView(context: Context) : WebView(context) {

    @Volatile
    var keepAliveInBackground: Boolean = true

    private val cleanMobileUserAgent: String = buildCleanMobileUserAgent(context)
    private var desktopModeEnabled: Boolean = false
    private var blockThirdPartySetting: Boolean = true

    init {
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
        isFocusable = true
        isFocusableInTouchMode = true

        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            // True mobile viewport at native 1:1 scale so YouTube player & search aren't tiny/zoomed out
            useWideViewPort = true
            loadWithOverviewMode = false
            textZoom = 100
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            saveFormData = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                safeBrowsingEnabled = true
            }
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = cleanMobileUserAgent
        }

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            // Keep YouTube/Google auth cookies functional from initial load; per-site policy refines below
            setAcceptThirdPartyCookies(this@BackgroundWebView, true)
            flush()
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, false)
        }
    }

    fun applyDesktopMode(enabled: Boolean) {
        desktopModeEnabled = enabled
        val targetUa = if (enabled) DESKTOP_USER_AGENT else cleanMobileUserAgent
        if (settings.userAgentString != targetUa) {
            settings.userAgentString = targetUa
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = enabled
            settings.textZoom = 100
        }
    }

    fun applyThirdPartyCookies(blockThirdParty: Boolean, currentUrl: String? = url) {
        blockThirdPartySetting = blockThirdParty
        val allowThirdParty = !blockThirdParty || isAuthEcosystemUrl(currentUrl)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, allowThirdParty)
    }

    /**
     * Re-evaluates cookie policy per navigation so Google/YouTube sign-in sessions and search
     * suggestions never break or log out while third-party trackers stay blocked elsewhere.
     */
    fun syncCookiePolicyForUrl(targetUrl: String?) {
        val allowThirdParty = !blockThirdPartySetting || isAuthEcosystemUrl(targetUrl)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, allowThirdParty)
    }

    fun installDocumentStartScript(script: String) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            runCatching {
                WebViewCompat.addDocumentStartJavaScript(
                    this,
                    script,
                    setOf("*")
                )
            }
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (keepAliveInBackground && visibility != View.VISIBLE) {
            // Keep WebView active so YouTube & web audio continue seamlessly in background
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        if (keepAliveInBackground && !hasWindowFocus) {
            return
        }
        super.onWindowFocusChanged(hasWindowFocus)
    }

    class VortexJsBridge(
        private val onRequestDownloadCb: (url: String, title: String, videoId: String) -> Unit,
        private val onVideoDetectedCb: (url: String, title: String, videoId: String) -> Unit,
        private val onVideoClearedCb: () -> Unit,
        private val onJsAdBlockedCb: (reason: String) -> Unit,
        private val onMediaStateChangedCb: (
            playing: Boolean,
            title: String,
            artist: String,
            host: String,
            durationSec: Int,
            positionSec: Int,
            pageUrl: String,
            thumbnailUrl: String
        ) -> Unit
    ) {
        @JavascriptInterface
        fun onRequestDownload(url: String, title: String, videoId: String) {
            onRequestDownloadCb(url, title, videoId)
        }

        @JavascriptInterface
        fun onVideoDetected(url: String, title: String, videoId: String) {
            onVideoDetectedCb(url, title, videoId)
        }

        @JavascriptInterface
        fun onVideoCleared() {
            onVideoClearedCb()
        }

        @JavascriptInterface
        fun onJsAdBlocked(reason: String) {
            onJsAdBlockedCb(reason)
        }

        @JavascriptInterface
        fun onMediaStateChanged(
            playing: Boolean,
            title: String,
            host: String,
            durationSec: Int,
            positionSec: Int,
            pageUrl: String
        ) {
            onMediaStateChangedCb(playing, title, "", host, durationSec, positionSec, pageUrl, "")
        }

        @JavascriptInterface
        fun onMediaStateChangedRich(
            playing: Boolean,
            title: String,
            artist: String,
            host: String,
            durationSec: Int,
            positionSec: Int,
            pageUrl: String,
            thumbnailUrl: String
        ) {
            onMediaStateChangedCb(playing, title, artist, host, durationSec, positionSec, pageUrl, thumbnailUrl)
        }
    }

    companion object {
        const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.135 Safari/537.36"

        /**
         * Derives a clean Chrome Mobile user agent from the device's real Chromium WebView version,
         * removing only `; wv` and `Version/x.x` so Google Sign-In and native mobile YouTube work seamlessly.
         */
        fun buildCleanMobileUserAgent(context: Context): String {
            return runCatching {
                val raw = WebSettings.getDefaultUserAgent(context)
                val cleaned = raw.replace("; wv)", ")")
                    .replace(Regex("""Version/\d+\.\d+\s+"""), "")
                    .trim()
                val major = Regex("""Chrome/(\d+)""").find(cleaned)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                if (major in 1..119) {
                    cleaned.replace(Regex("""Chrome/\d+\.\d+\.\d+\.\d+"""), "Chrome/134.0.0.0")
                } else if (major == 0) {
                    MODERN_MOBILE_USER_AGENT
                } else {
                    cleaned
                }
            }.getOrElse {
                MODERN_MOBILE_USER_AGENT
            }
        }

        private const val MODERN_MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"

        fun isAuthEcosystemUrl(url: String?): Boolean {
            if (url.isNullOrBlank()) return true
            val host = runCatching { Uri.parse(url).host?.lowercase().orEmpty() }.getOrDefault("")
            return host.endsWith("youtube.com") ||
                host.endsWith("youtu.be") ||
                host.endsWith("google.com") ||
                host.endsWith("googleusercontent.com") ||
                host.endsWith("gstatic.com")
        }
    }
}

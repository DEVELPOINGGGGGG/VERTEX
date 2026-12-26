package com.example.browser

import android.annotation.SuppressLint
import android.content.Context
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
 */
@SuppressLint("SetJavaScriptEnabled")
class BackgroundWebView(context: Context) : WebView(context) {

    @Volatile
    var keepAliveInBackground: Boolean = true

    init {
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
        isFocusable = true
        isFocusableInTouchMode = true

        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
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
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                safeBrowsingEnabled = true
            }
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = MOBILE_USER_AGENT
        }

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(this@BackgroundWebView, false)
            flush()
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, true)
        }
    }

    fun applyDesktopMode(enabled: Boolean) {
        val targetUa = if (enabled) DESKTOP_USER_AGENT else MOBILE_USER_AGENT
        if (settings.userAgentString != targetUa) {
            settings.userAgentString = targetUa
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
        }
    }

    fun applyThirdPartyCookies(blockThirdParty: Boolean) {
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, !blockThirdParty)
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
            host: String,
            durationSec: Int,
            positionSec: Int,
            pageUrl: String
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
            onMediaStateChangedCb(playing, title, host, durationSec, positionSec, pageUrl)
        }
    }

    companion object {
        const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36"
        const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.135 Safari/537.36"
    }
}

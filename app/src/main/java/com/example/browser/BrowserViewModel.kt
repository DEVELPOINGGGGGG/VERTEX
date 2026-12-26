package com.example.browser

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Patterns
import android.view.View
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MainActivity
import com.example.R
import com.example.VortexApplication
import com.example.adblock.BlockResult
import com.example.adblock.DefaultBlockRules
import com.example.data.db.BookmarkEntity
import com.example.data.db.CustomRuleEntity
import com.example.data.db.DownloadEntity
import com.example.data.db.FilterListEntity
import com.example.data.db.HistoryEntity
import com.example.data.db.VortexDatabase
import com.example.data.prefs.BrowserSettings
import com.example.service.MediaControlBus
import com.example.service.MediaPlaybackService
import com.example.service.YoutubeHandoffBus
import com.example.updater.AppUpdateInfo
import com.example.updater.AppUpdateManager
import com.example.updater.UpdateDownloadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as VortexApplication
    private val container = app.container
    private val repo = container.repository
    private val adBlockEngine = container.adBlockEngine
    val ytDlpManager = container.ytDlpManager
    val updateManager: AppUpdateManager = container.appUpdateManager
    private val secureStorage = container.secureStorage

    val availableUpdate: StateFlow<AppUpdateInfo?> = updateManager.availableUpdate
    val updateDownloadState: StateFlow<UpdateDownloadState> = updateManager.downloadState
    val isCheckingUpdates: StateFlow<Boolean> = updateManager.isChecking

    private val webViews = ConcurrentHashMap<String, BackgroundWebView>()
    private val pendingLoadUrls = ConcurrentHashMap<String, String>()
    private val pendingAdsDelta = AtomicLong(0L)
    private val pendingTrackersDelta = AtomicLong(0L)

    val settings: StateFlow<BrowserSettings> = repo.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, BrowserSettings())

    val bookmarks: StateFlow<List<BookmarkEntity>> = repo.bookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val speedDial: StateFlow<List<BookmarkEntity>> = repo.speedDial
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<HistoryEntity>> = repo.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filterLists: StateFlow<List<FilterListEntity>> = repo.filterLists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customRules: StateFlow<List<CustomRuleEntity>> = repo.customRules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<List<DownloadEntity>> = repo.downloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val initialTabId = UUID.randomUUID().toString()
    private val _tabs = MutableStateFlow(listOf(BrowserTab(id = initialTabId)))
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow(initialTabId)
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    private val _activeScreen = MutableStateFlow(ActiveScreen.BROWSER)
    val activeScreen: StateFlow<ActiveScreen> = _activeScreen.asStateFlow()

    private val _showShieldsSheet = MutableStateFlow(false)
    val showShieldsSheet: StateFlow<Boolean> = _showShieldsSheet.asStateFlow()

    private val _downloadSheet = MutableStateFlow<DownloadSheetState?>(null)
    val downloadSheet: StateFlow<DownloadSheetState?> = _downloadSheet.asStateFlow()

    private val _customVideoView = MutableStateFlow<View?>(null)
    val customVideoView: StateFlow<View?> = _customVideoView.asStateFlow()
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private val _mediaState = MutableStateFlow(BackgroundMediaState())
    val mediaState: StateFlow<BackgroundMediaState> = _mediaState.asStateFlow()

    private val _updatingFilterIds = MutableStateFlow<Set<String>>(emptySet())
    val updatingFilterIds: StateFlow<Set<String>> = _updatingFilterIds.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private val _isCurrentBookmarked = MutableStateFlow(false)
    val isCurrentBookmarked: StateFlow<Boolean> = _isCurrentBookmarked.asStateFlow()

    private val _isStandaloneYoutubeMode = MutableStateFlow(false)
    val isStandaloneYoutubeMode: StateFlow<Boolean> = _isStandaloneYoutubeMode.asStateFlow()

    private val _youtubeExtras = MutableStateFlow(YoutubeExtrasState())
    val youtubeExtras: StateFlow<YoutubeExtrasState> = _youtubeExtras.asStateFlow()
    private var sleepTimerJob: Job? = null

    @Volatile
    private var lastMediaTabId: String? = null
    @Volatile
    private var pendingHandoffAutoPlay: Boolean = false
    @Volatile
    private var pendingHandoffStartSec: Long = 0L

    init {
        viewModelScope.launch(Dispatchers.IO) {
            if (repo.getFilterLists().isEmpty()) {
                VortexDatabase.seedDefaults(container.database)
            }
            adBlockEngine.reloadRules()
        }

        // Silent Supabase + GitHub update check on app launch
        viewModelScope.launch {
            updateManager.checkForUpdates(manualCheck = false)
        }

        MediaControlBus.onCommand = { rawAction ->
            val safeAction = rawAction.filter { it.isLetterOrDigit() || it == ':' || it == '.' }
            val target = lastMediaTabId?.let { webViews[it] } ?: activeWebView()
            target?.post {
                target.evaluateJavascript(
                    "if(window.__vortexMediaControl) window.__vortexMediaControl('$safeAction');",
                    null
                )
            }
        }

        YoutubeHandoffBus.onHandoff = { url, title, artist, startSec ->
            viewModelScope.launch(Dispatchers.Main) {
                startYoutubeHandoff(url, title, artist, startSec)
            }
        }
    }

    fun activeTab(): BrowserTab =
        _tabs.value.firstOrNull { it.id == _activeTabId.value } ?: _tabs.value.first()

    fun activeWebView(): BackgroundWebView? = webViews[_activeTabId.value]

    fun isVideoCurrentlyPlaying(): Boolean = _mediaState.value.isPlaying

    fun getOrCreateWebView(context: Context, tabId: String): BackgroundWebView {
        return webViews.getOrPut(tabId) {
            createConfiguredWebView(context, tabId)
        }
    }

    fun consumePendingUrl(tabId: String): String? = pendingLoadUrls.remove(tabId)

    private fun createConfiguredWebView(context: Context, tabId: String): BackgroundWebView {
        val currentSettings = settings.value
        val wv = BackgroundWebView(context).apply {
            keepAliveInBackground = currentSettings.backgroundPlayEnabled
            applyDesktopMode(currentSettings.desktopMode)
            applyThirdPartyCookies(currentSettings.blockThirdPartyCookies)
            installDocumentStartScript(
                DefaultBlockRules.buildShieldScript(
                    allWebsitesAdBlock = currentSettings.shieldsEnabled,
                    youtubeAdBlock = currentSettings.shieldsEnabled && currentSettings.youtubeAdBlockEnabled,
                    cosmeticFiltering = currentSettings.shieldsEnabled && currentSettings.cosmeticFilteringEnabled,
                    backgroundPlay = currentSettings.backgroundPlayEnabled,
                    isYoutubeHost = false
                )
            )
        }

        wv.addJavascriptInterface(
            BackgroundWebView.VortexJsBridge(
                onRequestDownloadCb = { url, title, videoId ->
                    wv.post { openDownloadSheet(url, title, videoId) }
                },
                onVideoDetectedCb = { url, title, videoId ->
                    wv.post {
                        val thumb = if (videoId.isNotBlank()) "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" else ""
                        updateTab(tabId) {
                            it.copy(detectedVideo = DetectedVideoInfo(url, title, videoId, thumb))
                        }
                    }
                },
                onVideoClearedCb = {
                    wv.post {
                        updateTab(tabId) { it.copy(detectedVideo = null) }
                    }
                },
                onJsAdBlockedCb = { _ ->
                    wv.post { recordBlockedOnTab(tabId, isTracker = false) }
                },
                onMediaStateChangedCb = { playing, title, artist, host, durationSec, positionSec, pageUrl, thumbnailUrl ->
                    wv.post {
                        lastMediaTabId = tabId
                        val resolvedTitle = title.ifBlank {
                            _mediaState.value.title.ifBlank { "YouTube Video" }
                        }
                        val resolvedArtist = artist.ifBlank {
                            host.removePrefix("m.").removePrefix("www.")
                        }
                        val resolvedThumb = thumbnailUrl.ifBlank {
                            val vid = extractYoutubeId(pageUrl)
                            if (vid.isNotBlank()) "https://i.ytimg.com/vi/$vid/hqdefault.jpg" else ""
                        }
                        _mediaState.value = BackgroundMediaState(
                            isPlaying = playing,
                            title = resolvedTitle,
                            artist = resolvedArtist,
                            host = host,
                            durationSec = durationSec,
                            positionSec = positionSec,
                            pageUrl = pageUrl,
                            thumbnailUrl = resolvedThumb
                        )
                        if (settings.value.backgroundPlayEnabled && (playing || resolvedTitle.isNotBlank())) {
                            MediaPlaybackService.update(
                                context = app,
                                title = resolvedTitle,
                                artist = resolvedArtist,
                                host = host.removePrefix("m.").removePrefix("www."),
                                isPlaying = playing,
                                durationSec = durationSec.toLong(),
                                positionSec = positionSec.toLong(),
                                thumbnailUrl = resolvedThumb
                            )
                        }
                    }
                }
            ),
            "VortexBridge"
        )

        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val reqUrl = request?.url?.toString() ?: return null
                if (!settings.value.shieldsEnabled || request.isForMainFrame) {
                    return super.shouldInterceptRequest(view, request)
                }
                val pageUrl = _tabs.value.firstOrNull { it.id == tabId }?.url
                return when (adBlockEngine.shouldBlockRequest(reqUrl, pageUrl)) {
                    BlockResult.BLOCK_AD -> {
                        recordBlockedOnTab(tabId, isTracker = false)
                        emptyBlockedResponse()
                    }
                    BlockResult.BLOCK_TRACKER -> {
                        recordBlockedOnTab(tabId, isTracker = true)
                        emptyBlockedResponse()
                    }
                    BlockResult.ALLOW -> super.shouldInterceptRequest(view, request)
                }
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val url = request?.url?.toString() ?: return false
                if (url.startsWith("https://")) {
                    return false
                }
                if (url.startsWith("http://")) {
                    if (settings.value.httpsOnlyMode) {
                        val upgraded = "https://" + url.removePrefix("http://")
                        view?.loadUrl(upgraded)
                        return true
                    }
                    return false
                }
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                val targetUrl = url ?: return
                if (targetUrl == "about:blank" || targetUrl.startsWith("data:")) return
                (view as? BackgroundWebView)?.syncCookiePolicyForUrl(targetUrl)
                updateTab(tabId) {
                    it.copy(
                        url = targetUrl,
                        isLoading = true,
                        progress = 12,
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false,
                        adsBlocked = 0,
                        trackersBlocked = 0,
                        detectedVideo = if (isYoutubeWatchUrl(targetUrl)) {
                            DetectedVideoInfo(
                                url = targetUrl,
                                title = it.title,
                                videoId = extractYoutubeId(targetUrl)
                            )
                        } else null
                    )
                }
                if (tabId == _activeTabId.value) {
                    refreshBookmarkState(targetUrl)
                }
                injectShieldScript(view, targetUrl)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                val targetUrl = url ?: return
                if (targetUrl == "about:blank" || targetUrl.startsWith("data:")) return
                val pageTitle = view?.title?.ifBlank { buildDisplayHost(targetUrl) } ?: buildDisplayHost(targetUrl)
                updateTab(tabId) {
                    it.copy(
                        url = targetUrl,
                        title = pageTitle,
                        isLoading = false,
                        progress = 100,
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false
                    )
                }
                injectShieldScript(view, targetUrl)
                if (isYoutubeHost(targetUrl)) {
                    syncYoutubeExtrasToWebView(view)
                }
                if (pendingHandoffAutoPlay && isYoutubeHost(targetUrl)) {
                    pendingHandoffAutoPlay = false
                    val seekSec = pendingHandoffStartSec
                    pendingHandoffStartSec = 0L
                    view?.evaluateJavascript(
                        """
                        (function() {
                          var targetSec = $seekSec;
                          var tries = 0;
                          var timer = setInterval(function() {
                            tries++;
                            var v = document.querySelector('video');
                            if (v) {
                              try {
                                v.muted = false;
                                if (targetSec > 0 && Math.abs((v.currentTime || 0) - targetSec) > 3 && v.readyState >= 1) {
                                  v.currentTime = targetSec;
                                }
                                var p = v.play();
                                if (p && p.catch) p.catch(function(){});
                                if (!v.paused) {
                                  clearInterval(timer);
                                }
                              } catch (e) {}
                            }
                            if (tries > 40) clearInterval(timer);
                          }, 300);
                        })();
                        """.trimIndent(),
                        null
                    )
                }
                runCatching { CookieManager.getInstance().flush() }
                val isPrivate = _tabs.value.firstOrNull { it.id == tabId }?.isPrivate == true
                if (!isPrivate && targetUrl.startsWith("http")) {
                    viewModelScope.launch {
                        repo.recordHistory(pageTitle, targetUrl)
                    }
                }
                flushBlockedCounters()
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    val failedUrl = request.url?.toString().orEmpty()
                    updateTab(tabId) { it.copy(isLoading = false, progress = 0) }
                    if (failedUrl.isNotBlank()) {
                        val safeDesc = (error?.description?.toString() ?: "Unable to load page")
                            .replace("<", "&lt;").replace(">", "&gt;")
                        val safeUrl = failedUrl.replace("\"", "&quot;")
                        val html = """
                            <html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                            <style>body{background:#0E0F14;color:#F3F5FA;font-family:sans-serif;display:flex;align-items:center;justify-content:center;min-height:85vh;margin:0;padding:24px;text-align:center}
                            h2{margin:0 0 8px;font-size:20px}p{color:#9EA6BA;font-size:14px;margin:0 0 20px}
                            a{display:inline-block;padding:12px 24px;background:#FF5722;color:#fff;text-decoration:none;border-radius:12px;font-weight:700}</style></head>
                            <body><div><h2>Page Didn't Load</h2><p>$safeDesc</p><a href="$safeUrl">Try Again</a></div></body></html>
                        """.trimIndent()
                        view?.loadDataWithBaseURL(failedUrl, html, "text/html", "UTF-8", failedUrl)
                    }
                }
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                webViews.remove(tabId)?.destroy()
                _toastMessage.tryEmit("Reloading tab after renderer reset")
                val url = _tabs.value.firstOrNull { it.id == tabId }?.url
                if (url != null && url.startsWith("http")) {
                    pendingLoadUrls[tabId] = url
                }
                return true
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                updateTab(tabId) {
                    it.copy(progress = newProgress, isLoading = newProgress in 1..99)
                }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    updateTab(tabId) { it.copy(title = title) }
                }
            }

            override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                if (icon != null) {
                    updateTab(tabId) { it.copy(favicon = icon) }
                }
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                customViewCallback?.onCustomViewHidden()
                _customVideoView.value = view
                customViewCallback = callback
            }

            override fun onHideCustomView() {
                _customVideoView.value = null
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
            }
        }

        return wv
    }

    private fun injectShieldScript(view: WebView?, url: String) {
        if (view == null) return
        val s = settings.value
        val script = DefaultBlockRules.buildShieldScript(
            allWebsitesAdBlock = s.shieldsEnabled,
            youtubeAdBlock = s.shieldsEnabled && s.youtubeAdBlockEnabled,
            cosmeticFiltering = s.shieldsEnabled && s.cosmeticFilteringEnabled,
            backgroundPlay = s.backgroundPlayEnabled,
            isYoutubeHost = isYoutubeHost(url)
        )
        view.evaluateJavascript(script, null)
    }

    fun forceBoostYoutubeAdBlock() {
        viewModelScope.launch {
            repo.preferences.setShieldsEnabled(true)
            repo.preferences.setYoutubeAdBlock(true)
            repo.preferences.setCosmeticFiltering(true)
            adBlockEngine.reloadRules()
            withContext(Dispatchers.Main) {
                val wv = activeWebView()
                val url = wv?.url.orEmpty()
                if (wv != null) {
                    injectShieldScript(wv, url)
                    wv.evaluateJavascript("if (window.__vortexForceSweepAds) window.__vortexForceSweepAds();", null)
                }
            }
            _toastMessage.tryEmit("YouTube AdBlocker boosted & active!")
        }
    }

    private fun emptyBlockedResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

    private fun recordBlockedOnTab(tabId: String, isTracker: Boolean) {
        if (isTracker) {
            pendingTrackersDelta.incrementAndGet()
        } else {
            pendingAdsDelta.incrementAndGet()
        }
        updateTab(tabId) {
            if (isTracker) it.copy(trackersBlocked = it.trackersBlocked + 1)
            else it.copy(adsBlocked = it.adsBlocked + 1)
        }
        if ((pendingAdsDelta.get() + pendingTrackersDelta.get()) >= 12L) {
            flushBlockedCounters()
        }
    }

    private fun flushBlockedCounters() {
        val ads = pendingAdsDelta.getAndSet(0L)
        val trackers = pendingTrackersDelta.getAndSet(0L)
        if (ads > 0 || trackers > 0) {
            viewModelScope.launch {
                repo.preferences.incrementBlocked(ads, trackers)
            }
        }
    }

    fun navigateInput(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return
        val resolved = resolveUrlOrSearch(trimmed, SearchEngine.fromLabel(settings.value.searchEngine))
        navigateToUrl(resolved)
    }

    fun navigateToUrl(url: String) {
        val tabId = _activeTabId.value
        val cleanUrl = if (settings.value.httpsOnlyMode && url.startsWith("http://", true)) {
            "https://" + url.substring(7)
        } else url
        _activeScreen.value = ActiveScreen.BROWSER
        updateTab(tabId) {
            it.copy(
                url = cleanUrl,
                title = buildDisplayHost(cleanUrl),
                isLoading = true,
                progress = 10,
                detectedVideo = if (isYoutubeWatchUrl(cleanUrl)) {
                    DetectedVideoInfo(cleanUrl, buildDisplayHost(cleanUrl), extractYoutubeId(cleanUrl))
                } else null
            )
        }
        refreshBookmarkState(cleanUrl)
        val existingWv = webViews[tabId]
        if (existingWv != null && existingWv.parent != null) {
            existingWv.loadUrl(cleanUrl)
        } else {
            // Queue URL so AndroidView loads it immediately when attached!
            pendingLoadUrls[tabId] = cleanUrl
            existingWv?.loadUrl(cleanUrl)
        }
    }

    fun goHome() {
        val tabId = _activeTabId.value
        webViews[tabId]?.stopLoading()
        updateTab(tabId) {
            it.copy(
                url = "vortex://newtab",
                title = "New Tab",
                isLoading = false,
                progress = 0,
                detectedVideo = null
            )
        }
        _isCurrentBookmarked.value = false
        _activeScreen.value = ActiveScreen.BROWSER
    }

    fun goBack(): Boolean {
        val wv = activeWebView()
        if (wv != null && !activeTab().isHome && wv.canGoBack()) {
            wv.goBack()
            return true
        }
        if (!activeTab().isHome) {
            goHome()
            return true
        }
        return false
    }

    fun goForward() {
        activeWebView()?.let { if (it.canGoForward()) it.goForward() }
    }

    fun reloadOrStop() {
        val tab = activeTab()
        val wv = activeWebView() ?: return
        if (tab.isLoading) wv.stopLoading() else wv.reload()
    }

    fun createNewTab(url: String = "vortex://newtab", isPrivate: Boolean = false) {
        val newTab = BrowserTab(id = UUID.randomUUID().toString(), url = url, isPrivate = isPrivate)
        _tabs.update { it + newTab }
        _activeTabId.value = newTab.id
        _activeScreen.value = ActiveScreen.BROWSER
        refreshBookmarkState(url)
    }

    fun selectTab(tabId: String) {
        _activeTabId.value = tabId
        _activeScreen.value = ActiveScreen.BROWSER
        val target = _tabs.value.firstOrNull { it.id == tabId }
        if (target != null) refreshBookmarkState(target.url)
    }

    fun closeTab(tabId: String) {
        val list = _tabs.value
        if (list.size <= 1) {
            goHome()
            return
        }
        webViews.remove(tabId)?.destroy()
        val remaining = list.filterNot { it.id == tabId }
        _tabs.value = remaining
        if (_activeTabId.value == tabId) {
            _activeTabId.value = remaining.last().id
            refreshBookmarkState(remaining.last().url)
        }
    }

    fun closeAllTabs(privateOnly: Boolean) {
        val keep = if (privateOnly) _tabs.value.filterNot { it.isPrivate } else emptyList()
        _tabs.value.filter { !privateOnly || it.isPrivate }.forEach {
            webViews.remove(it.id)?.destroy()
        }
        if (keep.isEmpty()) {
            val fresh = BrowserTab(id = UUID.randomUUID().toString())
            _tabs.value = listOf(fresh)
            _activeTabId.value = fresh.id
        } else {
            _tabs.value = keep
            if (keep.none { it.id == _activeTabId.value }) {
                _activeTabId.value = keep.last().id
            }
        }
    }

    fun setScreen(screen: ActiveScreen) {
        _activeScreen.value = screen
    }

    fun setShieldsSheetVisible(visible: Boolean) {
        _showShieldsSheet.value = visible
    }

    fun toggleBookmarkCurrent() {
        val tab = activeTab()
        if (tab.isHome) return
        viewModelScope.launch {
            val added = repo.toggleBookmark(tab.title, tab.url)
            _isCurrentBookmarked.value = added
            _toastMessage.tryEmit(if (added) "Bookmark saved" else "Bookmark removed")
        }
    }

    private fun refreshBookmarkState(url: String) {
        if (url.isBlank() || url == "vortex://newtab") {
            _isCurrentBookmarked.value = false
            return
        }
        viewModelScope.launch {
            _isCurrentBookmarked.value = repo.isBookmarked(url)
        }
    }

    // Download Sheet & yt-dlp Actions
    fun openDownloadSheetFromActiveTab() {
        val tab = activeTab()
        val detected = tab.detectedVideo
        val url = detected?.url ?: tab.url
        if (!isYoutubeWatchUrl(url) && detected == null) {
            _toastMessage.tryEmit("Open a YouTube video to download HD MP4")
            return
        }
        openDownloadSheet(
            url = url,
            title = detected?.title?.ifBlank { tab.title } ?: tab.title,
            videoId = detected?.videoId ?: extractYoutubeId(url)
        )
    }

    fun openDownloadSheet(url: String, title: String, videoId: String = "") {
        val thumb = if (videoId.isNotBlank()) "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" else ""
        val defaultQual = settings.value.defaultQuality
        _downloadSheet.value = DownloadSheetState(
            videoUrl = url,
            title = title.ifBlank { "YouTube Video" },
            thumbnailUrl = thumb,
            isLoadingFormats = true,
            selectedOptionId = defaultQual,
            useFastAria2 = settings.value.fastAria2Enabled
        )
        viewModelScope.launch {
            val res = ytDlpManager.fetchVideoDetails(url)
            _downloadSheet.update { state ->
                if (state == null || state.videoUrl != url) return@update state
                res.fold(
                    onSuccess = { info ->
                        state.copy(
                            title = info.title,
                            uploader = info.uploader,
                            durationText = info.durationText,
                            thumbnailUrl = info.thumbnailUrl.ifBlank { state.thumbnailUrl },
                            options = info.options,
                            isLoadingFormats = false,
                            error = null
                        )
                    },
                    onFailure = { err ->
                        state.copy(
                            isLoadingFormats = false,
                            error = "Using quick presets (${err.message?.take(60) ?: "info unavailable"})"
                        )
                    }
                )
            }
        }
    }

    fun selectDownloadFormat(optionId: String) {
        _downloadSheet.update { it?.copy(selectedOptionId = optionId) }
    }

    fun toggleFastAria2(enabled: Boolean) {
        _downloadSheet.update { it?.copy(useFastAria2 = enabled) }
        viewModelScope.launch { repo.preferences.setFastAria2(enabled) }
    }

    fun dismissDownloadSheet() {
        _downloadSheet.value = null
    }

    fun confirmStartDownload() {
        val state = _downloadSheet.value ?: return
        val option = state.options.firstOrNull { it.id == state.selectedOptionId }
            ?: state.options.first()
        ytDlpManager.startDownload(
            videoUrl = state.videoUrl,
            title = state.title,
            thumbnailUrl = state.thumbnailUrl,
            option = option,
            useFastAria2 = state.useFastAria2
        )
        _downloadSheet.value = null
        _toastMessage.tryEmit("Downloading ${option.label} to Downloads/Vortex")
        if (!_isStandaloneYoutubeMode.value) {
            _activeScreen.value = ActiveScreen.DOWNLOADS
        }
    }

    // Settings & Shields toggles
    fun toggleShields(enabled: Boolean) {
        viewModelScope.launch {
            repo.preferences.setShieldsEnabled(enabled)
            reloadActiveWebView()
        }
    }

    fun toggleYoutubeAdBlock(enabled: Boolean) {
        viewModelScope.launch {
            repo.preferences.setYoutubeAdBlock(enabled)
            reloadActiveWebView()
        }
    }

    fun toggleCosmeticFiltering(enabled: Boolean) {
        viewModelScope.launch {
            repo.preferences.setCosmeticFiltering(enabled)
            reloadActiveWebView()
        }
    }

    fun toggleThirdPartyCookies(enabled: Boolean) {
        viewModelScope.launch {
            repo.preferences.setBlockThirdPartyCookies(enabled)
            webViews.values.forEach { it.applyThirdPartyCookies(enabled) }
        }
    }

    fun toggleBackgroundPlay(enabled: Boolean) {
        viewModelScope.launch {
            repo.preferences.setBackgroundPlay(enabled)
            webViews.values.forEach { it.keepAliveInBackground = enabled }
            if (!enabled) MediaPlaybackService.stop(app)
        }
    }

    fun toggleAutoPip(enabled: Boolean) {
        viewModelScope.launch { repo.preferences.setAutoPip(enabled) }
    }

    fun toggleDesktopMode(enabled: Boolean) {
        viewModelScope.launch {
            repo.preferences.setDesktopMode(enabled)
            activeWebView()?.apply {
                applyDesktopMode(enabled)
                reload()
            }
        }
    }

    // YouTube Premium-style player extras (client-side inside Vortex)
    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        _youtubeExtras.update { it.copy(playbackSpeed = clamped) }
        sendMediaControlCommand("speed:$clamped")
    }

    fun toggleLoopVideo(enabled: Boolean) {
        _youtubeExtras.update { it.copy(loopEnabled = enabled) }
        sendMediaControlCommand(if (enabled) "loop:on" else "loop:off")
    }

    fun toggleAudioOnlyMode(enabled: Boolean) {
        _youtubeExtras.update { it.copy(audioOnlyMode = enabled) }
        sendMediaControlCommand(if (enabled) "audioonly:on" else "audioonly:off")
    }

    fun setSleepTimerMinutes(minutes: Int) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        if (minutes <= 0) {
            _youtubeExtras.update { it.copy(sleepTimerMinutes = 0, sleepTimerRemainingSec = 0) }
            _toastMessage.tryEmit("Sleep timer turned off")
            return
        }
        val totalSec = minutes * 60
        _youtubeExtras.update {
            it.copy(sleepTimerMinutes = minutes, sleepTimerRemainingSec = totalSec)
        }
        _toastMessage.tryEmit("Sleep timer set for ${minutes} min")
        sleepTimerJob = viewModelScope.launch {
            var remaining = totalSec
            while (remaining > 0) {
                delay(1000L)
                remaining--
                _youtubeExtras.update { it.copy(sleepTimerRemainingSec = remaining) }
            }
            sendMediaControlCommand("pause")
            _youtubeExtras.update { it.copy(sleepTimerMinutes = 0, sleepTimerRemainingSec = 0) }
            _toastMessage.tryEmit("Sleep timer paused playback")
        }
    }

    private fun sendMediaControlCommand(rawAction: String) {
        val safeAction = rawAction.filter { it.isLetterOrDigit() || it == ':' || it == '.' }
        val target = lastMediaTabId?.let { webViews[it] } ?: activeWebView()
        target?.post {
            target.evaluateJavascript(
                "if(window.__vortexMediaControl) window.__vortexMediaControl('$safeAction');",
                null
            )
        }
    }

    private fun syncYoutubeExtrasToWebView(view: WebView?) {
        val extras = _youtubeExtras.value
        val speed = extras.playbackSpeed
        val loopCmd = if (extras.loopEnabled) "loop:on" else "loop:off"
        val audioCmd = if (extras.audioOnlyMode) "audioonly:on" else "audioonly:off"
        view?.post {
            view.evaluateJavascript(
                "if(window.__vortexMediaControl){window.__vortexMediaControl('speed:$speed');window.__vortexMediaControl('$loopCmd');window.__vortexMediaControl('$audioCmd');}",
                null
            )
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch { repo.preferences.setThemeMode(mode) }
    }

    fun toggleHttpsOnlyMode(enabled: Boolean) {
        viewModelScope.launch { repo.preferences.setHttpsOnlyMode(enabled) }
    }

    fun checkForUpdatesManual() {
        viewModelScope.launch {
            val msg = updateManager.checkForUpdates(manualCheck = true)
            if (msg != null) _toastMessage.tryEmit(msg)
        }
    }

    fun startOrRetryUpdate() {
        val info = updateManager.availableUpdate.value ?: return
        when (val state = updateManager.downloadState.value) {
            is UpdateDownloadState.Ready -> {
                updateManager.installOrRequestPermission(
                    installUri = state.installUri,
                    fileName = state.fileName,
                    savedToDownloads = state.savedToDownloads
                )
            }
            is UpdateDownloadState.NeedsInstallPermission -> {
                updateManager.openInstallPermissionSettings()
            }
            is UpdateDownloadState.Downloading -> Unit
            is UpdateDownloadState.Idle,
            is UpdateDownloadState.Error -> {
                viewModelScope.launch {
                    updateManager.downloadAndOpenUpdate(info)
                }
            }
        }
    }

    fun onAppResumed() {
        updateManager.resumePendingInstallIfPermitted()
    }

    fun openUpdateDownloadPage() {
        updateManager.openExternalUpdateLink()
    }

    fun dismissUpdateDialog() {
        updateManager.dismissUpdate()
    }

    fun shredCookiesAndSessions() {
        viewModelScope.launch {
            withContext(Dispatchers.Main) {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().removeSessionCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteAllData()
                webViews.values.forEach {
                    it.clearCache(true)
                    it.clearFormData()
                }
            }
            secureStorage.clearAll()
            _toastMessage.tryEmit("Cookies, sessions & encrypted vault shredded")
        }
    }

    // Standalone YouTube App Install / Launch / Uninstall
    fun installYoutubeApp(context: Context) {
        viewModelScope.launch {
            repo.preferences.setYoutubeAppInstalled(true)
        }
        pinYoutubeShortcut(context)
        openYoutubeAppMode()
    }

    fun openYoutubeAppMode() {
        _isStandaloneYoutubeMode.value = true
        _activeScreen.value = ActiveScreen.BROWSER
        val currentUrl = activeTab().url
        if (!isYoutubeHost(currentUrl)) {
            navigateToUrl("https://m.youtube.com")
        }
    }

    /**
     * Immediately opens a YouTube video (from screen-off handoff or Share → Vortex) inside the
     * ad-free standalone WebView and starts background audio playback even if the screen is off.
     */
    fun startYoutubeHandoff(url: String, title: String, artist: String, startSec: Long) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return
        val tabId = _activeTabId.value
        lastMediaTabId = tabId
        pendingHandoffAutoPlay = true
        pendingHandoffStartSec = startSec.coerceAtLeast(0L)
        _isStandaloneYoutubeMode.value = true
        _activeScreen.value = ActiveScreen.BROWSER

        val resolvedTitle = title.ifBlank { "YouTube Audio" }
        val resolvedArtist = artist.ifBlank { "YouTube" }
        val vid = extractYoutubeId(cleanUrl)
        val thumb = if (vid.isNotBlank()) "https://i.ytimg.com/vi/$vid/hqdefault.jpg" else ""

        _mediaState.value = BackgroundMediaState(
            isPlaying = true,
            title = resolvedTitle,
            artist = resolvedArtist,
            host = "m.youtube.com",
            durationSec = 0,
            positionSec = startSec.toInt().coerceAtLeast(0),
            pageUrl = cleanUrl,
            thumbnailUrl = thumb
        )
        MediaPlaybackService.update(
            context = app,
            title = resolvedTitle,
            artist = resolvedArtist,
            host = "m.youtube.com",
            isPlaying = true,
            durationSec = 0L,
            positionSec = startSec.coerceAtLeast(0L),
            thumbnailUrl = thumb
        )

        updateTab(tabId) {
            it.copy(url = cleanUrl, title = resolvedTitle, isLoading = true, progress = 15)
        }
        val existingWv = webViews[tabId]
        val wv = getOrCreateWebView(app, tabId)
        wv.keepAliveInBackground = true
        wv.syncCookiePolicyForUrl(cleanUrl)
        if (existingWv == null || existingWv.parent == null) {
            pendingLoadUrls[tabId] = cleanUrl
        }
        wv.loadUrl(cleanUrl)
    }

    fun exitStandaloneYoutubeMode() {
        _isStandaloneYoutubeMode.value = false
    }

    fun uninstallYoutubeApp() {
        viewModelScope.launch {
            repo.preferences.setYoutubeAppInstalled(false)
        }
        _isStandaloneYoutubeMode.value = false
        _toastMessage.tryEmit("YouTube standalone app uninstalled")
    }

    private fun pinYoutubeShortcut(context: Context) {
        runCatching {
            if (ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
                val launchIntent = Intent(context, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_OPEN_YT_APP
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val shortcut = ShortcutInfoCompat.Builder(context, "vortex_pinned_youtube")
                    .setShortLabel("YouTube")
                    .setLongLabel("YouTube Ad-Free")
                    .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                    .setIntent(launchIntent)
                    .build()
                ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
            }
        }
    }

    fun setSearchEngine(label: String) {
        viewModelScope.launch { repo.preferences.setSearchEngine(label) }
    }

    fun setDefaultQuality(quality: String) {
        viewModelScope.launch { repo.preferences.setDefaultQuality(quality) }
    }

    fun clearBrowsingData() {
        viewModelScope.launch {
            repo.clearHistory()
            repo.preferences.resetStats()
            secureStorage.clearAll()
            withContext(Dispatchers.Main) {
                webViews.values.forEach {
                    it.clearCache(true)
                    it.clearFormData()
                }
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteAllData()
            }
            _toastMessage.tryEmit("All cookies, cache, history & data wiped")
        }
    }

    // AdBlock Extensions actions
    fun toggleFilterList(id: String, enabled: Boolean) {
        viewModelScope.launch {
            repo.setFilterListEnabled(id, enabled)
            adBlockEngine.reloadRules()
            _toastMessage.tryEmit(if (enabled) "Extension enabled" else "Extension paused")
        }
    }

    fun updateFilterList(filterList: FilterListEntity) {
        if (filterList.sourceUrl.isBlank()) return
        viewModelScope.launch {
            _updatingFilterIds.update { it + filterList.id }
            val result = adBlockEngine.updateRemoteList(filterList.id, filterList.sourceUrl)
            _updatingFilterIds.update { it - filterList.id }
            result.fold(
                onSuccess = { count ->
                    _toastMessage.tryEmit("${filterList.name}: $count rules updated")
                },
                onFailure = { err ->
                    _toastMessage.tryEmit("Update failed: ${err.message?.take(48) ?: "network error"}")
                }
            )
        }
    }

    fun addCustomRule(rule: String, isWhitelist: Boolean) {
        viewModelScope.launch {
            repo.addCustomRule(rule, isWhitelist)
            adBlockEngine.reloadRules()
            _toastMessage.tryEmit(if (isWhitelist) "Site allowed" else "Filter rule added")
        }
    }

    fun toggleCustomRule(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            repo.toggleCustomRule(id, enabled)
            adBlockEngine.reloadRules()
        }
    }

    fun deleteCustomRule(id: Long) {
        viewModelScope.launch {
            repo.deleteCustomRule(id)
            adBlockEngine.reloadRules()
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch { repo.deleteBookmark(id) }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { repo.deleteHistoryItem(id) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repo.clearHistory()
            _toastMessage.tryEmit("History cleared")
        }
    }

    fun deleteDownloadRecord(id: String) {
        viewModelScope.launch { repo.deleteDownload(id) }
    }

    fun clearFinishedDownloads() {
        viewModelScope.launch { repo.clearFinishedDownloads() }
    }

    fun exitFullscreenVideo() {
        _customVideoView.value = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
    }

    private fun reloadActiveWebView() {
        val wv = activeWebView() ?: return
        if (!activeTab().isHome) {
            wv.reload()
        }
    }

    private fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        _tabs.update { list ->
            list.map { if (it.id == tabId) transform(it) else it }
        }
    }

    private fun resolveUrlOrSearch(raw: String, engine: SearchEngine): String {
        if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) return raw
        if (!raw.contains(" ") && (Patterns.WEB_URL.matcher(raw).matches() || raw.contains("."))) {
            return "https://$raw"
        }
        val encoded = URLEncoder.encode(raw, "UTF-8")
        return engine.searchTemplate.format(encoded)
    }

    override fun onCleared() {
        sleepTimerJob?.cancel()
        flushBlockedCounters()
        MediaControlBus.onCommand = null
        webViews.values.forEach { it.destroy() }
        webViews.clear()
        super.onCleared()
    }
}

package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.browser.ActiveScreen
import com.example.browser.BrowserViewModel
import com.example.ui.components.BrowserBottomBar
import com.example.ui.components.BrowserTopBar
import com.example.ui.theme.PrivateViolet
import com.example.ui.theme.VortexEmber
import com.example.ui.theme.VortexTeal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VortexBrowserApp(
    viewModel: BrowserViewModel,
    isInPipMode: Boolean,
    onEnterPipMode: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val activeTabId by viewModel.activeTabId.collectAsStateWithLifecycle()
    val activeScreen by viewModel.activeScreen.collectAsStateWithLifecycle()
    val speedDial by viewModel.speedDial.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val filterLists by viewModel.filterLists.collectAsStateWithLifecycle()
    val customRules by viewModel.customRules.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val updatingFilterIds by viewModel.updatingFilterIds.collectAsStateWithLifecycle()
    val showShieldsSheet by viewModel.showShieldsSheet.collectAsStateWithLifecycle()
    val downloadSheet by viewModel.downloadSheet.collectAsStateWithLifecycle()
    val customVideoView by viewModel.customVideoView.collectAsStateWithLifecycle()
    val isCurrentBookmarked by viewModel.isCurrentBookmarked.collectAsStateWithLifecycle()
    val isStandaloneYoutubeMode by viewModel.isStandaloneYoutubeMode.collectAsStateWithLifecycle()
    val youtubeExtras by viewModel.youtubeExtras.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val updateDownloadState by viewModel.updateDownloadState.collectAsStateWithLifecycle()
    val isCheckingUpdates by viewModel.isCheckingUpdates.collectAsStateWithLifecycle()

    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
    val activeDownloadCount = downloads.count {
        it.status in listOf("QUEUED", "FETCHING", "DOWNLOADING", "MERGING")
    }
    var showMenuSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { /* Graceful fallback: background playback still operates */ }
    )

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Handle fullscreen HTML5 video playback in true immersive LANDSCAPE
    if (customVideoView != null) {
        BackHandler { viewModel.exitFullscreenVideo() }
        DisposableEffect(customVideoView) {
            val activity = context.findActivity()
            val window = activity?.window
            val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
            controller?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())

            onDispose {
                controller?.show(WindowInsetsCompat.Type.systemBars())
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                activity?.requestedOrientation = prevOrientation
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AndroidView(
                factory = {
                    FrameLayout(it).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { container ->
                    container.removeAllViews()
                    customVideoView?.let { v ->
                        (v.parent as? ViewGroup)?.removeView(v)
                        container.addView(
                            v,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    // Compact pure-video view when in Picture-in-Picture mode
    if (isInPipMode) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { ctx ->
                    viewModel.getOrCreateWebView(ctx, activeTab.id).also {
                        (it.parent as? ViewGroup)?.removeView(it)
                    }
                },
                update = { wv ->
                    wv.keepAliveInBackground = settings.backgroundPlayEnabled
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    // Standalone Installed YouTube App Mode: NO URL bar, NO bottom bar, NO browser chrome — only a compact AdBlocker Shield pill
    if (isStandaloneYoutubeMode && activeScreen == ActiveScreen.BROWSER) {
        BackHandler(enabled = activeTab.canGoBack) {
            viewModel.goBack()
        }
        val ytBlockedCount = activeTab.adsBlocked + activeTab.trackersBlocked
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0F0F0F))
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            key(activeTab.id) {
                AndroidView(
                    factory = { ctx ->
                        val wv = viewModel.getOrCreateWebView(ctx, activeTab.id)
                        (wv.parent as? ViewGroup)?.removeView(wv)
                        val pending = viewModel.consumePendingUrl(activeTab.id)
                        when {
                            pending != null -> wv.loadUrl(pending)
                            wv.url.isNullOrBlank() || !wv.url!!.contains("youtube.com", true) ->
                                wv.loadUrl("https://m.youtube.com")
                        }
                        wv
                    },
                    update = { wv ->
                        wv.keepAliveInBackground = settings.backgroundPlayEnabled
                        val pending = viewModel.consumePendingUrl(activeTab.id)
                        if (pending != null) {
                            wv.loadUrl(pending)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Compact translucent AdBlocker Shield button so YouTube's native UI stays unobstructed
            androidx.compose.material3.Surface(
                onClick = { viewModel.setShieldsSheetVisible(true) },
                color = Color.Transparent,
                shape = androidx.compose.foundation.shape.CircleShape,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 4.dp, bottom = 58.dp)
                    .size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    androidx.compose.material3.Surface(
                        color = Color(0x9912151E),
                        shape = androidx.compose.foundation.shape.CircleShape,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (settings.shieldsEnabled && settings.youtubeAdBlockEnabled) {
                                VortexEmber.copy(alpha = 0.65f)
                            } else {
                                Color.White.copy(alpha = 0.25f)
                            }
                        ),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = if (settings.shieldsEnabled && settings.youtubeAdBlockEnabled) {
                                    "YouTube AdBlocker on, $ytBlockedCount blocked"
                                } else {
                                    "YouTube AdBlocker off"
                                },
                                tint = if (settings.shieldsEnabled && settings.youtubeAdBlockEnabled) VortexEmber else Color.Gray,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
        if (showShieldsSheet) {
            ShieldsSheet(
                tab = activeTab,
                settings = settings,
                onDismiss = { viewModel.setShieldsSheetVisible(false) },
                onToggleShields = viewModel::toggleShields,
                onToggleYoutubeAdBlock = viewModel::toggleYoutubeAdBlock,
                onToggleCosmetic = viewModel::toggleCosmeticFiltering,
                onToggleCookies = viewModel::toggleThirdPartyCookies,
                onToggleBackgroundPlay = viewModel::toggleBackgroundPlay,
                onToggleAutoPip = viewModel::toggleAutoPip,
                onToggleDesktop = viewModel::toggleDesktopMode,
                onOpenExtensions = {
                    viewModel.setShieldsSheetVisible(false)
                    viewModel.setScreen(ActiveScreen.EXTENSIONS)
                },
                onBoostAdBlock = viewModel::forceBoostYoutubeAdBlock,
                youtubeExtras = youtubeExtras,
                onSetPlaybackSpeed = viewModel::setPlaybackSpeed,
                onToggleLoopVideo = viewModel::toggleLoopVideo,
                onToggleAudioOnlyMode = viewModel::toggleAudioOnlyMode,
                onSetSleepTimerMinutes = viewModel::setSleepTimerMinutes
            )
        }
        downloadSheet?.let { sheetState ->
            DownloadQualitySheet(
                state = sheetState,
                onSelectFormat = viewModel::selectDownloadFormat,
                onToggleAria2 = viewModel::toggleFastAria2,
                onStartDownload = viewModel::confirmStartDownload,
                onDismiss = viewModel::dismissDownloadSheet
            )
        }
        availableUpdate?.let { update ->
            UpdateDialog(
                update = update,
                downloadState = updateDownloadState,
                onDownloadUpdate = viewModel::startOrRetryUpdate,
                onOpenDownloadPage = viewModel::openUpdateDownloadPage,
                onDismiss = viewModel::dismissUpdateDialog
            )
        }
        return
    }

    when (activeScreen) {
        ActiveScreen.TABS -> {
            TabSwitcherScreen(
                tabs = tabs,
                activeTabId = activeTabId,
                onSelectTab = viewModel::selectTab,
                onCloseTab = viewModel::closeTab,
                onNewTab = { isPrivate -> viewModel.createNewTab(isPrivate = isPrivate) },
                onCloseAll = viewModel::closeAllTabs,
                onBack = { viewModel.setScreen(ActiveScreen.BROWSER) }
            )
        }
        ActiveScreen.EXTENSIONS -> {
            ExtensionsScreen(
                filterLists = filterLists,
                customRules = customRules,
                updatingIds = updatingFilterIds,
                onToggleFilterList = viewModel::toggleFilterList,
                onUpdateFilterList = viewModel::updateFilterList,
                onAddCustomRule = viewModel::addCustomRule,
                onToggleCustomRule = viewModel::toggleCustomRule,
                onDeleteCustomRule = viewModel::deleteCustomRule,
                onBack = { viewModel.setScreen(ActiveScreen.BROWSER) }
            )
        }
        ActiveScreen.DOWNLOADS -> {
            DownloadsScreen(
                downloads = downloads,
                onCancelDownload = viewModel.ytDlpManager::cancelDownload,
                onOpenDownload = { viewModel.ytDlpManager.openDownload(it) },
                onShareDownload = { viewModel.ytDlpManager.shareDownload(it) },
                onDeleteRecord = viewModel::deleteDownloadRecord,
                onClearFinished = viewModel::clearFinishedDownloads,
                onBack = { viewModel.setScreen(ActiveScreen.BROWSER) }
            )
        }
        ActiveScreen.LIBRARY -> {
            LibraryScreen(
                bookmarks = bookmarks,
                history = history,
                settings = settings,
                onOpenUrl = { url -> viewModel.navigateToUrl(url) },
                onDeleteBookmark = viewModel::deleteBookmark,
                onDeleteHistory = viewModel::deleteHistoryItem,
                onClearHistory = viewModel::clearHistory,
                onSetSearchEngine = viewModel::setSearchEngine,
                onSetDefaultQuality = viewModel::setDefaultQuality,
                onSetThemeMode = viewModel::setThemeMode,
                onToggleHttpsOnly = viewModel::toggleHttpsOnlyMode,
                onToggleBackgroundPlay = viewModel::toggleBackgroundPlay,
                onToggleAutoPip = viewModel::toggleAutoPip,
                onInstallYoutube = { viewModel.installYoutubeApp(context) },
                onUninstallYoutube = viewModel::uninstallYoutubeApp,
                onCheckUpdates = viewModel::checkForUpdatesManual,
                isCheckingUpdates = isCheckingUpdates,
                onShredCookies = viewModel::shredCookiesAndSessions,
                onClearAllData = viewModel::clearBrowsingData,
                onBack = { viewModel.setScreen(ActiveScreen.BROWSER) }
            )
        }
        ActiveScreen.BROWSER -> {
            BackHandler(enabled = !activeTab.isHome || activeTab.canGoBack) {
                viewModel.goBack()
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    BrowserTopBar(
                        tab = activeTab,
                        shieldsEnabled = settings.shieldsEnabled,
                        onSubmitUrl = viewModel::navigateInput,
                        onReloadOrStop = viewModel::reloadOrStop,
                        onOpenShields = { viewModel.setShieldsSheetVisible(true) },
                        onOpenDownloadSheet = viewModel::openDownloadSheetFromActiveTab
                    )
                },
                bottomBar = {
                    BrowserBottomBar(
                        canGoBack = activeTab.canGoBack || !activeTab.isHome,
                        canGoForward = activeTab.canGoForward,
                        tabCount = tabs.size,
                        activeDownloadCount = activeDownloadCount,
                        onBack = { viewModel.goBack() },
                        onForward = viewModel::goForward,
                        onHome = viewModel::goHome,
                        onOpenDownloads = { viewModel.setScreen(ActiveScreen.DOWNLOADS) },
                        onOpenTabs = { viewModel.setScreen(ActiveScreen.TABS) },
                        onOpenMenu = { showMenuSheet = true }
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    // Persistent WebView host container keeping background tabs alive cleanly
                    if (!activeTab.isHome) {
                        key(activeTab.id) {
                            AndroidView(
                                factory = { ctx ->
                                    val wv = viewModel.getOrCreateWebView(ctx, activeTab.id)
                                    // Always detach from previous parent before re-attaching!
                                    (wv.parent as? ViewGroup)?.removeView(wv)
                                    val pending = viewModel.consumePendingUrl(activeTab.id)
                                    when {
                                        pending != null -> wv.loadUrl(pending)
                                        (wv.url.isNullOrBlank() || wv.url == "about:blank") && activeTab.url.startsWith("http") ->
                                            wv.loadUrl(activeTab.url)
                                    }
                                    wv
                                },
                                update = { wv ->
                                    wv.keepAliveInBackground = settings.backgroundPlayEnabled
                                    val pending = viewModel.consumePendingUrl(activeTab.id)
                                    if (pending != null) {
                                        wv.loadUrl(pending)
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else {
                        NewTabHomeScreen(
                            isPrivate = activeTab.isPrivate,
                            settings = settings,
                            speedDial = speedDial,
                            enabledExtensionCount = filterLists.count { it.isEnabled },
                            onOpenUrl = viewModel::navigateToUrl,
                            onInstallYoutube = { viewModel.installYoutubeApp(context) },
                            onOpenExtensions = { viewModel.setScreen(ActiveScreen.EXTENSIONS) },
                            onOpenDownloads = { viewModel.setScreen(ActiveScreen.DOWNLOADS) },
                            onOpenShields = { viewModel.setShieldsSheetVisible(true) }
                        )
                    }
                }
            }
        }
    }

    // Shields Modal Sheet
    if (showShieldsSheet) {
        ShieldsSheet(
            tab = activeTab,
            settings = settings,
            onDismiss = { viewModel.setShieldsSheetVisible(false) },
            onToggleShields = viewModel::toggleShields,
            onToggleYoutubeAdBlock = viewModel::toggleYoutubeAdBlock,
            onToggleCosmetic = viewModel::toggleCosmeticFiltering,
            onToggleCookies = viewModel::toggleThirdPartyCookies,
            onToggleBackgroundPlay = viewModel::toggleBackgroundPlay,
            onToggleAutoPip = viewModel::toggleAutoPip,
            onToggleDesktop = viewModel::toggleDesktopMode,
            onOpenExtensions = { viewModel.setScreen(ActiveScreen.EXTENSIONS) },
            onBoostAdBlock = viewModel::forceBoostYoutubeAdBlock,
            youtubeExtras = youtubeExtras,
            onSetPlaybackSpeed = viewModel::setPlaybackSpeed,
            onToggleLoopVideo = viewModel::toggleLoopVideo,
            onToggleAudioOnlyMode = viewModel::toggleAudioOnlyMode,
            onSetSleepTimerMinutes = viewModel::setSleepTimerMinutes
        )
    }

    // YouTube Download Format Picker Sheet
    downloadSheet?.let { sheetState ->
        DownloadQualitySheet(
            state = sheetState,
            onSelectFormat = viewModel::selectDownloadFormat,
            onToggleAria2 = viewModel::toggleFastAria2,
            onStartDownload = viewModel::confirmStartDownload,
            onDismiss = viewModel::dismissDownloadSheet
        )
    }

    // Scrollable Supabase / GitHub Update Dialog
    availableUpdate?.let { update ->
        UpdateDialog(
            update = update,
            downloadState = updateDownloadState,
            onDownloadUpdate = viewModel::startOrRetryUpdate,
            onOpenDownloadPage = viewModel::openUpdateDownloadPage,
            onDismiss = viewModel::dismissUpdateDialog
        )
    }

    // Overflow Browser Menu Sheet
    if (showMenuSheet) {
        val menuSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showMenuSheet = false },
            sheetState = menuSheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                MenuSheetItem(Icons.Rounded.Add, "New Tab") {
                    showMenuSheet = false
                    viewModel.createNewTab(isPrivate = false)
                }
                MenuSheetItem(Icons.Rounded.Shield, "New Private Tab", PrivateViolet) {
                    showMenuSheet = false
                    viewModel.createNewTab(isPrivate = true)
                }
                if (!activeTab.isHome) {
                    MenuSheetItem(
                        icon = if (isCurrentBookmarked) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                        title = if (isCurrentBookmarked) "Remove Bookmark" else "Bookmark This Page",
                        tint = VortexEmber
                    ) {
                        showMenuSheet = false
                        viewModel.toggleBookmarkCurrent()
                    }
                    MenuSheetItem(Icons.Rounded.PictureInPictureAlt, "Picture-in-Picture Mode", VortexTeal) {
                        showMenuSheet = false
                        onEnterPipMode()
                    }
                    MenuSheetItem(
                        icon = Icons.Rounded.DesktopWindows,
                        title = if (settings.desktopMode) "Switch to Mobile Site" else "Request Desktop Site"
                    ) {
                        showMenuSheet = false
                        viewModel.toggleDesktopMode(!settings.desktopMode)
                    }
                }
                if (activeTab.isYoutubeVideo) {
                    MenuSheetItem(Icons.Rounded.Download, "Download Video (MP4 / yt-dlp)", VortexEmber) {
                        showMenuSheet = false
                        viewModel.openDownloadSheetFromActiveTab()
                    }
                }
                MenuSheetItem(
                    icon = Icons.Rounded.InstallMobile,
                    title = if (settings.youtubeAppInstalled) "Open YouTube App (No URL Bar)"
                    else "Install YouTube (No URL Bar)",
                    tint = VortexEmber
                ) {
                    showMenuSheet = false
                    viewModel.installYoutubeApp(context)
                }
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                )
                MenuSheetItem(Icons.Rounded.Extension, "AdBlock Extensions", VortexTeal) {
                    showMenuSheet = false
                    viewModel.setScreen(ActiveScreen.EXTENSIONS)
                }
                MenuSheetItem(Icons.Rounded.Download, "Downloads ($activeDownloadCount active)") {
                    showMenuSheet = false
                    viewModel.setScreen(ActiveScreen.DOWNLOADS)
                }
                MenuSheetItem(Icons.Rounded.History, "Bookmarks & History") {
                    showMenuSheet = false
                    viewModel.setScreen(ActiveScreen.LIBRARY)
                }
                MenuSheetItem(Icons.Rounded.Settings, "Settings") {
                    showMenuSheet = false
                    viewModel.setScreen(ActiveScreen.LIBRARY)
                }
            }
        }
    }
}

@Composable
private fun MenuSheetItem(
    icon: ImageVector,
    title: String,
    tint: Color? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint ?: MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

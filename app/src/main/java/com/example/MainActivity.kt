package com.example

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.browser.ActiveScreen
import com.example.browser.BrowserViewModel
import com.example.service.YoutubeAdSkipAccessibilityService
import com.example.ui.screens.VortexBrowserApp
import com.example.ui.theme.VortexTheme

class MainActivity : ComponentActivity() {

    private val browserViewModel: BrowserViewModel by viewModels()
    private var isInPipMode by mutableStateOf(false)
    private var explicitBrowserLaunch = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val settings by browserViewModel.settings.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (settings.themeMode.uppercase()) {
                "DARK" -> true
                "LIGHT" -> false
                else -> systemDark
            }

            LaunchedEffect(settings.youtubeAppInstalled) {
                if (settings.youtubeAppInstalled && !explicitBrowserLaunch &&
                    intent?.getStringExtra("open_screen") != "downloads"
                ) {
                    browserViewModel.openYoutubeAppMode()
                }
            }

            VortexTheme(darkTheme = useDarkTheme) {
                VortexBrowserApp(
                    viewModel = browserViewModel,
                    isInPipMode = isInPipMode,
                    onEnterPipMode = { enterVideoPipMode() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            ACTION_OPEN_YT_APP -> {
                explicitBrowserLaunch = false
                browserViewModel.openYoutubeAppMode()
                return
            }
            ACTION_PLAY_YOUTUBE_HANDOFF -> {
                explicitBrowserLaunch = false
                val handoffUrl = intent.getStringExtra(EXTRA_HANDOFF_URL).orEmpty()
                val title = intent.getStringExtra(EXTRA_HANDOFF_TITLE).orEmpty()
                val artist = intent.getStringExtra(EXTRA_HANDOFF_ARTIST).orEmpty()
                val startSec = intent.getLongExtra(EXTRA_HANDOFF_START_SEC, 0L)
                if (handoffUrl.isNotBlank()) {
                    browserViewModel.startYoutubeHandoff(handoffUrl, title, artist, startSec)
                }
                return
            }
            ACTION_OPEN_BROWSER -> {
                explicitBrowserLaunch = true
                browserViewModel.exitStandaloneYoutubeMode()
            }
            Intent.ACTION_SEND -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                val extractedUrl = Regex("""https?://\S+""").find(sharedText)?.value
                if (!extractedUrl.isNullOrBlank()) {
                    if (extractedUrl.contains("youtube.com", ignoreCase = true) ||
                        extractedUrl.contains("youtu.be", ignoreCase = true)
                    ) {
                        explicitBrowserLaunch = false
                        browserViewModel.startYoutubeHandoff(extractedUrl, "", "", 0L)
                    } else {
                        explicitBrowserLaunch = true
                        browserViewModel.exitStandaloneYoutubeMode()
                        browserViewModel.navigateToUrl(extractedUrl)
                    }
                    return
                }
            }
        }
        if (intent.getStringExtra("open_screen") == "downloads") {
            explicitBrowserLaunch = true
            browserViewModel.exitStandaloneYoutubeMode()
            browserViewModel.setScreen(ActiveScreen.DOWNLOADS)
            return
        }
        val dataUrl = intent.dataString
        if (intent.action == Intent.ACTION_VIEW && !dataUrl.isNullOrBlank()) {
            explicitBrowserLaunch = true
            browserViewModel.exitStandaloneYoutubeMode()
            browserViewModel.navigateToUrl(dataUrl)
        }
    }

    override fun onResume() {
        super.onResume()
        YoutubeAdSkipAccessibilityService.markVortexActive()
    }

    override fun onPause() {
        runCatching { android.webkit.CookieManager.getInstance().flush() }
        super.onPause()
    }

    override fun onStop() {
        runCatching { android.webkit.CookieManager.getInstance().flush() }
        super.onStop()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val settings = browserViewModel.settings.value
        if (settings.autoPipEnabled && browserViewModel.isVideoCurrentlyPlaying()) {
            enterVideoPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
    }

    private fun enterVideoPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }

    companion object {
        const val ACTION_OPEN_YT_APP = "com.example.action.OPEN_YT_APP"
        const val ACTION_OPEN_BROWSER = "com.example.action.OPEN_BROWSER"
        const val ACTION_PLAY_YOUTUBE_HANDOFF = "com.example.action.PLAY_YOUTUBE_HANDOFF"
        const val EXTRA_HANDOFF_URL = "extra_handoff_url"
        const val EXTRA_HANDOFF_TITLE = "extra_handoff_title"
        const val EXTRA_HANDOFF_ARTIST = "extra_handoff_artist"
        const val EXTRA_HANDOFF_START_SEC = "extra_handoff_start_sec"
    }
}

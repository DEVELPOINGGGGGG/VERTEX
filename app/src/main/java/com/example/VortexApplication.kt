package com.example

import android.app.Application
import com.example.adblock.AdBlockEngine
import com.example.data.BrowserRepository
import com.example.data.db.VortexDatabase
import com.example.data.prefs.BrowserPreferences
import com.example.downloader.YtDlpManager
import com.example.security.SecureStorage
import com.example.service.DownloadForegroundService
import com.example.service.MediaPlaybackService
import com.example.updater.AppUpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    val database: VortexDatabase = VortexDatabase.getInstance(application)
    val preferences: BrowserPreferences = BrowserPreferences(application)
    val secureStorage: SecureStorage = SecureStorage(application)
    val repository: BrowserRepository = BrowserRepository(
        bookmarkDao = database.bookmarkDao(),
        historyDao = database.historyDao(),
        filterListDao = database.filterListDao(),
        customRuleDao = database.customRuleDao(),
        downloadDao = database.downloadDao(),
        preferences = preferences
    )
    val adBlockEngine: AdBlockEngine = AdBlockEngine(application, repository)
    val ytDlpManager: YtDlpManager = YtDlpManager(application, repository)
    val appUpdateManager: AppUpdateManager = AppUpdateManager(application)
}

class VortexApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        MediaPlaybackService.ensureChannel(this)
        DownloadForegroundService.ensureChannel(this)
        container = AppContainer(this)

        appScope.launch {
            container.adBlockEngine.reloadRules()
        }
        container.ytDlpManager.warmUpAsync()
    }
}

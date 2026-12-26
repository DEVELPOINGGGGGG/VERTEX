package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "vortex_prefs")

data class BrowserSettings(
    val shieldsEnabled: Boolean = true,
    val youtubeAdBlockEnabled: Boolean = true,
    val cosmeticFilteringEnabled: Boolean = true,
    val blockThirdPartyCookies: Boolean = true,
    val httpsOnlyMode: Boolean = true,
    val backgroundPlayEnabled: Boolean = true,
    val autoPipEnabled: Boolean = true,
    val desktopMode: Boolean = false,
    val themeMode: String = "SYSTEM", // SYSTEM, DARK, LIGHT
    val searchEngine: String = "Brave",
    val defaultQuality: String = "720p",
    val fastAria2Enabled: Boolean = true,
    val adsBlockedTotal: Long = 0L,
    val trackersBlockedTotal: Long = 0L,
    val youtubeAppInstalled: Boolean = false
)

class BrowserPreferences(private val context: Context) {

    private object Keys {
        val SHIELDS_ENABLED = booleanPreferencesKey("shields_enabled")
        val YOUTUBE_ADBLOCK = booleanPreferencesKey("youtube_adblock")
        val COSMETIC_FILTERING = booleanPreferencesKey("cosmetic_filtering")
        val BLOCK_3P_COOKIES = booleanPreferencesKey("block_3p_cookies")
        val HTTPS_ONLY = booleanPreferencesKey("https_only")
        val BACKGROUND_PLAY = booleanPreferencesKey("background_play")
        val AUTO_PIP = booleanPreferencesKey("auto_pip")
        val DESKTOP_MODE = booleanPreferencesKey("desktop_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val DEFAULT_QUALITY = stringPreferencesKey("default_quality")
        val FAST_ARIA2 = booleanPreferencesKey("fast_aria2")
        val ADS_BLOCKED_TOTAL = longPreferencesKey("ads_blocked_total")
        val TRACKERS_BLOCKED_TOTAL = longPreferencesKey("trackers_blocked_total")
        val YOUTUBE_APP_INSTALLED = booleanPreferencesKey("youtube_app_installed")
    }

    val settingsFlow: Flow<BrowserSettings> = context.dataStore.data.map { prefs ->
        BrowserSettings(
            shieldsEnabled = prefs[Keys.SHIELDS_ENABLED] ?: true,
            youtubeAdBlockEnabled = prefs[Keys.YOUTUBE_ADBLOCK] ?: true,
            cosmeticFilteringEnabled = prefs[Keys.COSMETIC_FILTERING] ?: true,
            blockThirdPartyCookies = prefs[Keys.BLOCK_3P_COOKIES] ?: true,
            httpsOnlyMode = prefs[Keys.HTTPS_ONLY] ?: true,
            backgroundPlayEnabled = prefs[Keys.BACKGROUND_PLAY] ?: true,
            autoPipEnabled = prefs[Keys.AUTO_PIP] ?: true,
            desktopMode = prefs[Keys.DESKTOP_MODE] ?: false,
            themeMode = prefs[Keys.THEME_MODE] ?: "SYSTEM",
            searchEngine = prefs[Keys.SEARCH_ENGINE] ?: "Brave",
            defaultQuality = prefs[Keys.DEFAULT_QUALITY] ?: "720p",
            fastAria2Enabled = prefs[Keys.FAST_ARIA2] ?: true,
            adsBlockedTotal = prefs[Keys.ADS_BLOCKED_TOTAL] ?: 0L,
            trackersBlockedTotal = prefs[Keys.TRACKERS_BLOCKED_TOTAL] ?: 0L,
            youtubeAppInstalled = prefs[Keys.YOUTUBE_APP_INSTALLED] ?: false
        )
    }

    suspend fun setShieldsEnabled(value: Boolean) = update(Keys.SHIELDS_ENABLED, value)
    suspend fun setYoutubeAdBlock(value: Boolean) = update(Keys.YOUTUBE_ADBLOCK, value)
    suspend fun setCosmeticFiltering(value: Boolean) = update(Keys.COSMETIC_FILTERING, value)
    suspend fun setBlockThirdPartyCookies(value: Boolean) = update(Keys.BLOCK_3P_COOKIES, value)
    suspend fun setHttpsOnlyMode(value: Boolean) = update(Keys.HTTPS_ONLY, value)
    suspend fun setBackgroundPlay(value: Boolean) = update(Keys.BACKGROUND_PLAY, value)
    suspend fun setAutoPip(value: Boolean) = update(Keys.AUTO_PIP, value)
    suspend fun setDesktopMode(value: Boolean) = update(Keys.DESKTOP_MODE, value)
    suspend fun setThemeMode(value: String) = update(Keys.THEME_MODE, value)
    suspend fun setFastAria2(value: Boolean) = update(Keys.FAST_ARIA2, value)
    suspend fun setSearchEngine(value: String) = update(Keys.SEARCH_ENGINE, value)
    suspend fun setDefaultQuality(value: String) = update(Keys.DEFAULT_QUALITY, value)
    suspend fun setYoutubeAppInstalled(value: Boolean) = update(Keys.YOUTUBE_APP_INSTALLED, value)

    suspend fun incrementBlocked(adsDelta: Long, trackersDelta: Long) {
        context.dataStore.edit { prefs ->
            if (adsDelta > 0) {
                prefs[Keys.ADS_BLOCKED_TOTAL] = (prefs[Keys.ADS_BLOCKED_TOTAL] ?: 0L) + adsDelta
            }
            if (trackersDelta > 0) {
                prefs[Keys.TRACKERS_BLOCKED_TOTAL] =
                    (prefs[Keys.TRACKERS_BLOCKED_TOTAL] ?: 0L) + trackersDelta
            }
        }
    }

    suspend fun resetStats() {
        context.dataStore.edit { prefs ->
            prefs[Keys.ADS_BLOCKED_TOTAL] = 0L
            prefs[Keys.TRACKERS_BLOCKED_TOTAL] = 0L
        }
    }

    private suspend fun <T> update(key: Preferences.Key<T>, value: T) {
        context.dataStore.edit { it[key] = value }
    }
}

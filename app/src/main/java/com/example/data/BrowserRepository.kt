package com.example.data

import com.example.data.db.BookmarkDao
import com.example.data.db.BookmarkEntity
import com.example.data.db.CustomRuleDao
import com.example.data.db.CustomRuleEntity
import com.example.data.db.DownloadDao
import com.example.data.db.DownloadEntity
import com.example.data.db.FilterListDao
import com.example.data.db.FilterListEntity
import com.example.data.db.HistoryDao
import com.example.data.db.HistoryEntity
import com.example.data.prefs.BrowserPreferences
import com.example.data.prefs.BrowserSettings
import kotlinx.coroutines.flow.Flow

class BrowserRepository(
    private val bookmarkDao: BookmarkDao,
    private val historyDao: HistoryDao,
    private val filterListDao: FilterListDao,
    private val customRuleDao: CustomRuleDao,
    private val downloadDao: DownloadDao,
    val preferences: BrowserPreferences
) {
    val bookmarks: Flow<List<BookmarkEntity>> = bookmarkDao.observeAll()
    val speedDial: Flow<List<BookmarkEntity>> = bookmarkDao.observeSpeedDial()
    val history: Flow<List<HistoryEntity>> = historyDao.observeRecent()
    val filterLists: Flow<List<FilterListEntity>> = filterListDao.observeAll()
    val customRules: Flow<List<CustomRuleEntity>> = customRuleDao.observeAll()
    val downloads: Flow<List<DownloadEntity>> = downloadDao.observeAll()
    val settings: Flow<BrowserSettings> = preferences.settingsFlow

    suspend fun toggleBookmark(title: String, url: String): Boolean {
        val exists = bookmarkDao.countByUrl(url) > 0
        if (exists) {
            bookmarkDao.deleteByUrl(url)
            return false
        }
        val cleanTitle = title.ifBlank { url }
        val shortLabel = cleanTitle.trim().take(2).uppercase()
        bookmarkDao.insert(
            BookmarkEntity(
                title = cleanTitle,
                url = url,
                shortLabel = shortLabel,
                isSpeedDial = true
            )
        )
        return true
    }

    suspend fun isBookmarked(url: String): Boolean = bookmarkDao.countByUrl(url) > 0

    suspend fun deleteBookmark(id: Long) = bookmarkDao.deleteById(id)

    suspend fun recordHistory(title: String, url: String) {
        if (url.isBlank() || url.startsWith("about:") || url.startsWith("vortex://")) return
        historyDao.insert(HistoryEntity(title = title.ifBlank { url }, url = url))
    }

    suspend fun deleteHistoryItem(id: Long) = historyDao.deleteById(id)

    suspend fun clearHistory() = historyDao.clearAll()

    suspend fun getFilterLists(): List<FilterListEntity> = filterListDao.getAll()

    suspend fun setFilterListEnabled(id: String, enabled: Boolean) =
        filterListDao.setEnabled(id, enabled)

    suspend fun updateFilterListStats(id: String, ruleCount: Int) =
        filterListDao.updateStats(id, ruleCount, System.currentTimeMillis())

    suspend fun getEnabledCustomRules(): List<CustomRuleEntity> = customRuleDao.getEnabled()

    suspend fun addCustomRule(rawRule: String, isWhitelist: Boolean) {
        val cleaned = rawRule.trim()
        if (cleaned.isNotEmpty()) {
            customRuleDao.insert(CustomRuleEntity(rule = cleaned, isWhitelist = isWhitelist))
        }
    }

    suspend fun toggleCustomRule(id: Long, enabled: Boolean) =
        customRuleDao.setEnabled(id, enabled)

    suspend fun deleteCustomRule(id: Long) = customRuleDao.deleteById(id)

    suspend fun upsertDownload(entity: DownloadEntity) = downloadDao.upsert(entity)

    suspend fun updateDownloadProgress(
        id: String,
        status: String,
        progress: Int,
        speed: String,
        eta: String,
        error: String = ""
    ) = downloadDao.updateProgress(id, status, progress, speed, eta, error)

    suspend fun getDownloadById(id: String): DownloadEntity? = downloadDao.getById(id)

    suspend fun deleteDownload(id: String) = downloadDao.deleteById(id)

    suspend fun clearFinishedDownloads() = downloadDao.clearFinished()
}

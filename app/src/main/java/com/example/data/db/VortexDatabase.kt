package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        BookmarkEntity::class,
        HistoryEntity::class,
        FilterListEntity::class,
        CustomRuleEntity::class,
        DownloadEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class VortexDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun historyDao(): HistoryDao
    abstract fun filterListDao(): FilterListDao
    abstract fun customRuleDao(): CustomRuleDao
    abstract fun downloadDao(): DownloadDao

    companion object {
        @Volatile
        private var INSTANCE: VortexDatabase? = null

        fun getInstance(context: Context): VortexDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): VortexDatabase {
            lateinit var db: VortexDatabase
            db = Room.databaseBuilder(context, VortexDatabase::class.java, "vortex_browser.db")
                .addCallback(object : Callback() {
                    override fun onCreate(sqliteDb: SupportSQLiteDatabase) {
                        super.onCreate(sqliteDb)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedDefaults(db)
                        }
                    }
                })
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
            return db
        }

        suspend fun seedDefaults(db: VortexDatabase) {
            val defaultBookmarks = listOf(
                BookmarkEntity(
                    title = "YouTube",
                    url = "https://m.youtube.com",
                    shortLabel = "YT",
                    accentHex = 0xFFFF3D3D,
                    isSpeedDial = true
                ),
                BookmarkEntity(
                    title = "Music",
                    url = "https://music.youtube.com",
                    shortLabel = "YM",
                    accentHex = 0xFFFF6D00,
                    isSpeedDial = true
                ),
                BookmarkEntity(
                    title = "Brave Search",
                    url = "https://search.brave.com",
                    shortLabel = "BS",
                    accentHex = 0xFFFF5722,
                    isSpeedDial = true
                ),
                BookmarkEntity(
                    title = "Reddit",
                    url = "https://www.reddit.com",
                    shortLabel = "RD",
                    accentHex = 0xFFFF4500,
                    isSpeedDial = true
                ),
                BookmarkEntity(
                    title = "Wikipedia",
                    url = "https://en.m.wikipedia.org",
                    shortLabel = "WK",
                    accentHex = 0xFF607D8B,
                    isSpeedDial = true
                ),
                BookmarkEntity(
                    title = "GitHub",
                    url = "https://github.com",
                    shortLabel = "GH",
                    accentHex = 0xFF2DD4BF,
                    isSpeedDial = true
                ),
                BookmarkEntity(
                    title = "Hacker News",
                    url = "https://news.ycombinator.com",
                    shortLabel = "HN",
                    accentHex = 0xFFFF9100,
                    isSpeedDial = true
                ),
                BookmarkEntity(
                    title = "DuckDuckGo",
                    url = "https://duckduckgo.com",
                    shortLabel = "DD",
                    accentHex = 0xFFDE5833,
                    isSpeedDial = true
                )
            )
            defaultBookmarks.forEach { db.bookmarkDao().insert(it) }

            val defaultFilters = listOf(
                FilterListEntity(
                    id = "vortex_youtube_shield",
                    name = "Vortex YouTube AdShield",
                    description = "Removes YouTube pre-roll, mid-roll, banner, and Shorts ads with smart skip & background playback.",
                    version = "2.4.0",
                    sourceUrl = "",
                    category = "YouTube",
                    isEnabled = true,
                    isBuiltIn = true,
                    ruleCount = 86
                ),
                FilterListEntity(
                    id = "vortex_core_ads",
                    name = "Vortex Core AdBlocker",
                    description = "Blocks global ad networks, DoubleClick, pop-ups, interstitials, and sponsored feeds.",
                    version = "3.1.0",
                    sourceUrl = "",
                    category = "Ads",
                    isEnabled = true,
                    isBuiltIn = true,
                    ruleCount = 190
                ),
                FilterListEntity(
                    id = "easylist",
                    name = "EasyList",
                    description = "Primary community ad-blocking filter list compatible with uBlock Origin and Brave Shields.",
                    version = "Community",
                    sourceUrl = "https://easylist.to/easylist/easylist.txt",
                    category = "Ads",
                    isEnabled = true,
                    isBuiltIn = false,
                    ruleCount = 0
                ),
                FilterListEntity(
                    id = "easyprivacy",
                    name = "EasyPrivacy",
                    description = "Blocks invisible web trackers, analytics beacons, and cross-site fingerprinting scripts.",
                    version = "Community",
                    sourceUrl = "https://easylist.to/easylist/easyprivacy.txt",
                    category = "Privacy",
                    isEnabled = true,
                    isBuiltIn = false,
                    ruleCount = 0
                ),
                FilterListEntity(
                    id = "peter_lowe",
                    name = "Peter Lowe's Ad & Tracker List",
                    description = "Fast compact host list targeting ad servers, tracking domains, and malicious redirects.",
                    version = "Community",
                    sourceUrl = "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=hosts&showintro=0&mimetype=plaintext",
                    category = "Trackers",
                    isEnabled = true,
                    isBuiltIn = false,
                    ruleCount = 0
                )
            )
            db.filterListDao().insertAll(defaultFilters)
        }
    }
}

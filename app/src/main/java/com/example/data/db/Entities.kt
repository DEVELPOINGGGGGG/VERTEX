package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val shortLabel: String = "",
    val accentHex: Long = 0xFFFF5722,
    val isSpeedDial: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "filter_lists")
data class FilterListEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val version: String,
    val sourceUrl: String,
    val category: String,
    val isEnabled: Boolean = true,
    val isBuiltIn: Boolean = true,
    val ruleCount: Int = 0,
    val lastUpdated: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_rules")
data class CustomRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rule: String,
    val isWhitelist: Boolean = false,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val title: String,
    val sourceUrl: String,
    val qualityLabel: String,
    val fileName: String,
    val contentUri: String = "",
    val filePath: String = "",
    val thumbnailUrl: String = "",
    val status: String, // QUEUED, FETCHING, DOWNLOADING, MERGING, COMPLETED, FAILED, CANCELLED
    val progress: Int = 0,
    val speedText: String = "",
    val etaText: String = "",
    val fileSizeBytes: Long = 0L,
    val errorMessage: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long = 0L
)

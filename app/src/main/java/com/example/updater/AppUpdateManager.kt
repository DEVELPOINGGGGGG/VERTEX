package com.example.updater

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val latestVersion: String,
    val currentVersion: String,
    val title: String,
    val whatsNew: String,
    val apkUrl: String,
    val githubUrl: String,
    val isMandatory: Boolean = false,
    val releasedAt: String = ""
)

sealed class UpdateDownloadState {
    data object Idle : UpdateDownloadState()
    data class Downloading(val progressPercent: Int) : UpdateDownloadState()
    data class Ready(val uri: Uri, val fileName: String) : UpdateDownloadState()
    data class Error(val message: String) : UpdateDownloadState()
}

/**
 * Checks Supabase (`public.app_updates`) and optionally GitHub Releases for newer APK versions.
 * Uses only the public read-only Supabase publishable key — never embeds any secret/service key.
 */
class AppUpdateManager(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _downloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val downloadState: StateFlow<UpdateDownloadState> = _downloadState.asStateFlow()

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    suspend fun checkForUpdates(manualCheck: Boolean = false): String? = withContext(Dispatchers.IO) {
        if (_isChecking.value) return@withContext null
        _isChecking.value = true
        try {
            val baseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
            val anonKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY
            if (baseUrl.isBlank() || anonKey.isBlank()) {
                return@withContext if (manualCheck) "Update server not configured" else null
            }

            val req = Request.Builder()
                .url("$baseUrl/rest/v1/app_updates?select=*&order=created_at.desc&limit=1")
                .header("apikey", anonKey)
                .header("Authorization", "Bearer $anonKey")
                .header("Accept", "application/json")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "Supabase update check HTTP ${resp.code}")
                    return@withContext if (manualCheck) "Could not reach update server (HTTP ${resp.code})" else null
                }
                val body = resp.body?.string().orEmpty()
                val arr = JSONArray(body)
                if (arr.length() == 0) {
                    return@withContext if (manualCheck) "You are on the latest version (v${BuildConfig.VERSION_NAME})" else null
                }

                val row = arr.getJSONObject(0)
                val remoteVersion = row.optString("version")
                    .ifBlank { row.optString("version_name") }
                    .ifBlank { row.optString("latest_version") }
                    .ifBlank { row.optString("app_version") }
                    .trim().removePrefix("v")
                val currentVersion = BuildConfig.VERSION_NAME.trim().removePrefix("v")
                val githubRepo = row.optString("github_repo").trim()
                    .ifBlank { DEFAULT_GITHUB_REPO }
                var apkUrl = row.optString("apk_url")
                    .ifBlank { row.optString("download_url") }
                    .trim()
                var whatsNew = row.optString("whats_new")
                    .ifBlank { row.optString("release_notes") }
                    .ifBlank { row.optString("changelog") }
                    .trim()
                var githubPageUrl = row.optString("github_url").trim()
                    .ifBlank { "https://github.com/$githubRepo/releases/latest" }

                if (compareVersions(remoteVersion, currentVersion) <= 0) {
                    _availableUpdate.value = null
                    return@withContext if (manualCheck) "App is up to date (v$currentVersion)" else null
                }

                // Optionally resolve APK & notes from GitHub Releases if repo is specified
                if (githubRepo.isNotBlank() && apkUrl.isBlank()) {
                    val gh = fetchLatestGithubRelease(githubRepo)
                    if (gh != null) {
                        if (apkUrl.isBlank()) apkUrl = gh.apkUrl
                        if (whatsNew.isBlank()) whatsNew = gh.notes
                        if (githubPageUrl.isBlank()) githubPageUrl = gh.htmlUrl
                    }
                    if (apkUrl.isBlank()) {
                        apkUrl = "https://github.com/$githubRepo/raw/main/app-debug.apk"
                    }
                }

                _availableUpdate.value = AppUpdateInfo(
                    latestVersion = remoteVersion,
                    currentVersion = currentVersion,
                    title = row.optString("title").ifBlank { "Update v$remoteVersion Available" },
                    whatsNew = whatsNew.ifBlank { "Bug fixes, faster downloads, and improved ad blocking." },
                    apkUrl = apkUrl,
                    githubUrl = githubPageUrl,
                    isMandatory = row.optBoolean("is_mandatory", false),
                    releasedAt = row.optString("created_at").take(10)
                )
                return@withContext if (manualCheck) "Update v$remoteVersion available!" else null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Update check error: ${e.message}")
            return@withContext if (manualCheck) "Update check failed: ${e.message?.take(60)}" else null
        } finally {
            _isChecking.value = false
        }
    }

    private data class GithubReleaseInfo(
        val apkUrl: String,
        val notes: String,
        val htmlUrl: String
    )

    private fun fetchLatestGithubRelease(repo: String): GithubReleaseInfo? {
        return runCatching {
            val cleanRepo = repo.removePrefix("https://github.com/").trim('/')
            val req = Request.Builder()
                .url("https://api.github.com/repos/$cleanRepo/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "VortexBrowser/${BuildConfig.VERSION_NAME}")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string().orEmpty())
                val assets = json.optJSONArray("assets") ?: JSONArray()
                var foundApk = ""
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        foundApk = asset.optString("browser_download_url")
                        break
                    }
                }
                GithubReleaseInfo(
                    apkUrl = foundApk,
                    notes = json.optString("body").trim(),
                    htmlUrl = json.optString("html_url").trim()
                )
            }
        }.getOrNull()
    }

    suspend fun downloadAndOpenUpdate(info: AppUpdateInfo) = withContext(Dispatchers.IO) {
        val targetUrl = info.apkUrl.ifBlank { info.githubUrl }
        if (targetUrl.isBlank()) {
            _downloadState.value = UpdateDownloadState.Error("No download link configured for v${info.latestVersion}")
            return@withContext
        }

        // If link is not a direct APK file (e.g. a GitHub release webpage), open in system browser
        if (!targetUrl.contains(".apk", ignoreCase = true)) {
            openExternalUrl(targetUrl)
            _downloadState.value = UpdateDownloadState.Idle
            return@withContext
        }

        _downloadState.value = UpdateDownloadState.Downloading(0)
        val fileName = "Vortex-v${info.latestVersion}.apk"
        val tempFile = File(context.cacheDir, fileName)

        try {
            val req = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", "VortexBrowser/${BuildConfig.VERSION_NAME}")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body ?: error("Empty download")
                val total = body.contentLength()
                var downloaded = 0L
                body.byteStream().use { input ->
                    tempFile.outputStream().use { out ->
                        val buffer = ByteArray(16 * 1024)
                        var read: Int
                        var lastPct = -1
                        while (input.read(buffer).also { read = it } != -1) {
                            out.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0) {
                                val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    _downloadState.value = UpdateDownloadState.Downloading(pct)
                                }
                            }
                        }
                    }
                }
            }

            val savedUri = saveApkToDownloads(tempFile, fileName)
            _downloadState.value = UpdateDownloadState.Ready(savedUri, fileName)
            launchApkInstaller(savedUri)
        } catch (e: Exception) {
            Log.e(TAG, "APK update download failed", e)
            _downloadState.value = UpdateDownloadState.Error("Download failed. Opening link instead…")
            openExternalUrl(targetUrl)
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private fun saveApkToDownloads(source: File, fileName: String): Uri {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Vortex")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Unable to save APK to Downloads")
            resolver.openOutputStream(uri)?.use { out ->
                source.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "Vortex"
            ).apply { mkdirs() }
            val dest = File(dir, fileName)
            source.copyTo(dest, overwrite = true)
            MediaScannerConnection.scanFile(
                context,
                arrayOf(dest.absolutePath),
                arrayOf("application/vnd.android.package-archive"),
                null
            )
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
        }
    }

    fun launchApkInstaller(uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun openExternalUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun dismissUpdate() {
        _availableUpdate.value = null
        _downloadState.value = UpdateDownloadState.Idle
    }

    companion object {
        private const val TAG = "AppUpdateManager"
        private const val DEFAULT_GITHUB_REPO = "DEVELPOINGGGGGG/VERTEX"

        /**
         * Compares two semantic version strings (e.g., "1.0.1" vs "1.0.0").
         * Returns > 0 if [remote] is newer than [local], 0 if equal, < 0 if older.
         */
        fun compareVersions(remote: String, local: String): Int {
            val rParts = remote.trim().removePrefix("v").split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            val lParts = local.trim().removePrefix("v").split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            val maxLen = maxOf(rParts.size, lParts.size)
            for (i in 0 until maxLen) {
                val r = rParts.getOrElse(i) { 0 }
                val l = lParts.getOrElse(i) { 0 }
                if (r != l) return r.compareTo(l)
            }
            return 0
        }
    }
}

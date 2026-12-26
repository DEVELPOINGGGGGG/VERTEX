package com.example.updater

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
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
    data class Downloading(
        val progressPercent: Int?,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = -1L
    ) : UpdateDownloadState()
    data class NeedsInstallPermission(val installUri: Uri, val fileName: String) : UpdateDownloadState()
    data class Ready(val installUri: Uri, val fileName: String, val savedToDownloads: Boolean) : UpdateDownloadState()
    data class Error(val message: String) : UpdateDownloadState()
}

/**
 * Checks Supabase (`public.app_updates`) and optionally GitHub Releases for newer APK versions,
 * downloads the APK locally, validates it, requests "Install unknown apps" permission if needed,
 * and hands it directly to the Android system Package Installer.
 * Uses only the public read-only Supabase publishable key — never embeds any secret/service key.
 */
class AppUpdateManager(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _downloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val downloadState: StateFlow<UpdateDownloadState> = _downloadState.asStateFlow()

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    @Volatile
    private var pendingInstallUri: Uri? = null
    @Volatile
    private var pendingInstallFileName: String? = null
    @Volatile
    private var pendingSavedToDownloads: Boolean = false
    @Volatile
    private var waitingForInstallPermission: Boolean = false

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

                // Resolve direct APK & release notes from GitHub Releases if repo is specified
                // (Also migrate legacy raw/main/app-debug.apk links since GitHub rejects >100 MB git pushes)
                val usesLegacyRawUrl = apkUrl.contains("/raw/main/app-debug.apk", ignoreCase = true)
                if (githubRepo.isNotBlank() && (apkUrl.isBlank() || usesLegacyRawUrl)) {
                    var resolvedApk = if (usesLegacyRawUrl) "" else apkUrl
                    val gh = fetchLatestGithubRelease(githubRepo)
                    if (gh != null) {
                        if (resolvedApk.isBlank() && gh.apkUrl.isNotBlank()) resolvedApk = gh.apkUrl
                        if (whatsNew.isBlank()) whatsNew = gh.notes
                        if (githubPageUrl.isBlank()) githubPageUrl = gh.htmlUrl
                    }
                    apkUrl = resolvedApk.ifBlank {
                        "https://github.com/$githubRepo/releases/latest/download/app-debug.apk"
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
        val cleanRepo = repo.removePrefix("https://github.com/").trim('/')
        // Try /releases/latest first
        fetchReleaseFromEndpoint("https://api.github.com/repos/$cleanRepo/releases/latest")?.let {
            if (it.apkUrl.isNotBlank()) return it
        }
        // Fallback: inspect recent releases (handles pre-releases or tags not marked Latest)
        return runCatching {
            val req = Request.Builder()
                .url("https://api.github.com/repos/$cleanRepo/releases?per_page=5")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "VortexBrowser/${BuildConfig.VERSION_NAME}")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val list = JSONArray(resp.body?.string().orEmpty())
                for (i in 0 until list.length()) {
                    val release = list.optJSONObject(i) ?: continue
                    val info = parseReleaseObject(release)
                    if (info.apkUrl.isNotBlank()) return info
                }
                null
            }
        }.getOrNull()
    }

    private fun fetchReleaseFromEndpoint(url: String): GithubReleaseInfo? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "VortexBrowser/${BuildConfig.VERSION_NAME}")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                parseReleaseObject(JSONObject(resp.body?.string().orEmpty()))
            }
        }.getOrNull()
    }

    private fun parseReleaseObject(json: JSONObject): GithubReleaseInfo {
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
        return GithubReleaseInfo(
            apkUrl = foundApk,
            notes = json.optString("body").trim(),
            htmlUrl = json.optString("html_url").trim()
        )
    }

    suspend fun downloadAndOpenUpdate(info: AppUpdateInfo) = withContext(Dispatchers.IO) {
        val targetUrl = info.apkUrl.ifBlank { info.githubUrl }
        if (targetUrl.isBlank()) {
            _downloadState.value = UpdateDownloadState.Error("No download link configured for v${info.latestVersion}")
            return@withContext
        }

        // If the link is not a direct APK file (e.g. a GitHub releases page), open it in browser
        if (!targetUrl.contains(".apk", ignoreCase = true)) {
            openExternalUrl(targetUrl)
            _downloadState.value = UpdateDownloadState.Idle
            return@withContext
        }

        val safeVersion = info.latestVersion.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val fileName = "Vortex-v$safeVersion.apk"
        val updatesDir = File(context.cacheDir, UPDATES_CACHE_DIR).apply { mkdirs() }
        // Clean up older cached APKs before downloading the new one (never after launching installer)
        updatesDir.listFiles()?.forEach { file ->
            if (file.isFile) runCatching { file.delete() }
        }
        val apkFile = File(updatesDir, fileName)

        _downloadState.value = UpdateDownloadState.Downloading(progressPercent = null, downloadedBytes = 0L, totalBytes = -1L)

        try {
            val candidateUrls = linkedSetOf(targetUrl)
            val ghRepo = extractGithubRepo(info.apkUrl).ifBlank { extractGithubRepo(info.githubUrl) }.ifBlank { DEFAULT_GITHUB_REPO }
            candidateUrls.add("https://github.com/$ghRepo/releases/download/v${info.latestVersion}/app-debug.apk")

            var activeResp: okhttp3.Response? = null
            var lastCode = 0

            // Try primary + tag fallback first
            for (url in candidateUrls) {
                val resp = executeDownloadRequest(url)
                if (resp.isSuccessful) {
                    activeResp = resp
                    break
                }
                lastCode = resp.code
                resp.close()
            }

            // If still 404, query GitHub Releases API to find any published .apk asset
            if (activeResp == null && lastCode == 404) {
                val discovered = fetchLatestGithubRelease(ghRepo)?.apkUrl.orEmpty()
                if (discovered.isNotBlank() && discovered !in candidateUrls) {
                    val resp = executeDownloadRequest(discovered)
                    if (resp.isSuccessful) {
                        activeResp = resp
                    } else {
                        lastCode = resp.code
                        resp.close()
                    }
                }
            }

            if (activeResp == null) {
                if (lastCode == 404) {
                    error(
                        "Release APK not found (HTTP 404). Make sure $ghRepo is Public and the GitHub Actions release for v${info.latestVersion} has finished."
                    )
                }
                error("Server returned HTTP $lastCode")
            }

            activeResp.use { resp ->
                val body = resp.body ?: error("Empty download response")
                val total = body.contentLength()
                var downloaded = 0L
                var lastEmitTime = 0L
                var lastPct = -1

                body.byteStream().use { input ->
                    apkFile.outputStream().use { out ->
                        val buffer = ByteArray(32 * 1024)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            out.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (total > 0) {
                                val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                if (pct != lastPct && (now - lastEmitTime >= 60L || pct == 100)) {
                                    lastPct = pct
                                    lastEmitTime = now
                                    _downloadState.value = UpdateDownloadState.Downloading(pct, downloaded, total)
                                }
                            } else if (now - lastEmitTime >= 150L) {
                                lastEmitTime = now
                                _downloadState.value = UpdateDownloadState.Downloading(null, downloaded, -1L)
                            }
                        }
                    }
                }
            }

            if (!isValidApkFile(apkFile)) {
                runCatching { apkFile.delete() }
                error("Downloaded file is not a valid APK. Check the release link.")
            }

            // Best-effort copy into public Downloads/Vortex so the user can also find it manually
            val savedToDownloads = runCatching {
                saveCopyToDownloads(apkFile, fileName)
                true
            }.onFailure {
                Log.w(TAG, "Optional Downloads copy failed: ${it.message}")
            }.getOrDefault(false)

            // Serve from internal cacheDir/updates via FileProvider for reliable system installation
            val installUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )

            installOrRequestPermission(installUri, fileName, savedToDownloads)
        } catch (e: Exception) {
            Log.e(TAG, "APK update download failed", e)
            val msg = e.message?.takeIf { it.isNotBlank() } ?: "Download failed"
            _downloadState.value = UpdateDownloadState.Error("$msg. Tap Retry or open in browser.")
        }
    }

    private fun executeDownloadRequest(url: String): okhttp3.Response {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "VortexBrowser/${BuildConfig.VERSION_NAME}")
            .header("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
            .build()
        return client.newCall(req).execute()
    }

    private fun extractGithubRepo(url: String): String {
        val regex = Regex("""github\.com/([^/]+/[^/]+)""", RegexOption.IGNORE_CASE)
        return regex.find(url)?.groupValues?.getOrNull(1)?.removeSuffix(".git").orEmpty()
    }

    private fun isValidApkFile(file: File): Boolean {
        if (!file.exists() || file.length() < 1024L) return false
        return runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(4)
                val read = input.read(header)
                read == 4 &&
                    header[0] == 0x50.toByte() && // 'P'
                    header[1] == 0x4B.toByte() && // 'K'
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        }.getOrDefault(false)
    }

    private fun saveCopyToDownloads(source: File, fileName: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, APK_MIME_TYPE)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Vortex")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Unable to create Downloads entry")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    source.inputStream().use { input -> input.copyTo(out) }
                } ?: error("Unable to open Downloads output stream")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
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
                arrayOf(APK_MIME_TYPE),
                null
            )
        }
    }

    fun canInstallPackages(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun installOrRequestPermission(
        installUri: Uri,
        fileName: String,
        savedToDownloads: Boolean = pendingSavedToDownloads
    ) {
        pendingInstallUri = installUri
        pendingInstallFileName = fileName
        pendingSavedToDownloads = savedToDownloads

        if (!canInstallPackages()) {
            waitingForInstallPermission = true
            _downloadState.value = UpdateDownloadState.NeedsInstallPermission(installUri, fileName)
            openInstallPermissionSettings()
            return
        }

        waitingForInstallPermission = false
        _downloadState.value = UpdateDownloadState.Ready(installUri, fileName, savedToDownloads)
        val launched = launchApkInstaller(installUri)
        if (!launched) {
            _downloadState.value = UpdateDownloadState.Error("Could not open the Android installer. You can install manually from Downloads/Vortex/$fileName.")
        }
    }

    /**
     * Called when the app returns to the foreground (ON_RESUME).
     * Automatically launches the APK installer right after the user grants "Install unknown apps".
     */
    fun resumePendingInstallIfPermitted() {
        val uri = pendingInstallUri ?: return
        val fileName = pendingInstallFileName ?: return
        if (!waitingForInstallPermission) return
        if (canInstallPackages()) {
            waitingForInstallPermission = false
            _downloadState.value = UpdateDownloadState.Ready(uri, fileName, pendingSavedToDownloads)
            val launched = launchApkInstaller(uri)
            if (!launched) {
                _downloadState.value = UpdateDownloadState.Error("Could not open the Android installer. Tap Install Update or open Downloads/Vortex/$fileName.")
            }
        }
    }

    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching { context.startActivity(intent) }.isSuccess
            if (!started) {
                _downloadState.value = UpdateDownloadState.Error(
                    "Open Android Settings → Install unknown apps → allow Vortex to install updates."
                )
            }
        }
    }

    fun launchApkInstaller(uri: Uri): Boolean {
        runCatching { android.webkit.CookieManager.getInstance().flush() }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME_TYPE)
            clipData = ClipData.newRawUri("Vortex Update APK", uri)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.onFailure {
            Log.e(TAG, "Failed to launch APK installer", it)
        }.getOrDefault(false)
    }

    fun openExternalUpdateLink() {
        val info = _availableUpdate.value ?: return
        val url = info.apkUrl.ifBlank { info.githubUrl }
        if (url.isNotBlank()) openExternalUrl(url)
    }

    private fun openExternalUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun dismissUpdate() {
        waitingForInstallPermission = false
        _availableUpdate.value = null
        _downloadState.value = UpdateDownloadState.Idle
    }

    companion object {
        private const val TAG = "AppUpdateManager"
        private const val DEFAULT_GITHUB_REPO = "DEVELPOINGGGGGG/VERTEX"
        private const val UPDATES_CACHE_DIR = "updates"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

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

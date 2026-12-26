package com.example.downloader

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
import com.example.browser.DEFAULT_FORMAT_OPTIONS
import com.example.browser.VideoFormatOption
import com.example.browser.formatDuration
import com.example.browser.formatFileSize
import com.example.data.BrowserRepository
import com.example.data.db.DownloadEntity
import com.example.service.DownloadForegroundService
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class ResolvedVideoDetails(
    val title: String,
    val uploader: String,
    val durationText: String,
    val thumbnailUrl: String,
    val options: List<VideoFormatOption>
)

class YtDlpManager(
    private val context: Context,
    private val repository: BrowserRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _isEngineReady = MutableStateFlow(false)
    val isEngineReady: StateFlow<Boolean> = _isEngineReady.asStateFlow()

    @Volatile private var aria2Ready = false
    @Volatile private var ffmpegReady = false
    @Volatile private var initAttempted = false

    private val tempRoot = File(context.cacheDir, "ytdlp_tmp").apply { mkdirs() }
    private val speedRegex = Regex("""at\s+([\d.]+\s*[KMG]?i?B/s)""", RegexOption.IGNORE_CASE)
    private val aria2ProgressRegex = Regex("""\((\d{1,3})%\)""")
    private val aria2SpeedRegex = Regex("""DL:([\d.]+\s*[KMG]?i?B)""", RegexOption.IGNORE_CASE)
    private val aria2EtaRegex = Regex("""ETA:([0-9hms]+)""", RegexOption.IGNORE_CASE)

    fun warmUpAsync() {
        if (initAttempted) return
        scope.launch {
            ensureInitialized()
        }
    }

    @Synchronized
    private fun ensureInitialized(): Boolean {
        if (_isEngineReady.value) return true
        initAttempted = true
        return try {
            YoutubeDL.getInstance().init(context)
            ffmpegReady = runCatching {
                FFmpeg.getInstance().init(context)
                true
            }.onFailure { Log.w(TAG, "FFmpeg init failed: ${it.message}") }.getOrDefault(false)
            aria2Ready = runCatching {
                Aria2c.getInstance().init(context)
                true
            }.onFailure { Log.w(TAG, "Aria2c init failed: ${it.message}") }.getOrDefault(false)
            _isEngineReady.value = true
            true
        } catch (e: Exception) {
            Log.e(TAG, "YoutubeDL init failed", e)
            false
        }
    }

    suspend fun fetchVideoDetails(videoUrl: String): Result<ResolvedVideoDetails> =
        withContext(Dispatchers.IO) {
            runCatching {
                check(ensureInitialized()) { "yt-dlp engine failed to initialize on this device." }
                val info: VideoInfo = YoutubeDL.getInstance().getInfo(videoUrl)
                val formats = info.formats.orEmpty()

                val bestAudioBytes = formats
                    .filter { (it.vcodec == null || it.vcodec == "none") && (it.acodec != null && it.acodec != "none") }
                    .maxOfOrNull { it.fileSize } ?: 0L

                val options = DEFAULT_FORMAT_OPTIONS.map { opt ->
                    if (opt.isAudioOnly) {
                        opt.copy(estimatedSizeText = formatFileSize(bestAudioBytes))
                    } else {
                        val targetHeight = opt.id.removeSuffix("p").toIntOrNull() ?: 720
                        val bestVideo = formats
                            .filter { it.height in 1..targetHeight && it.vcodec != null && it.vcodec != "none" }
                            .maxByOrNull { (it.height * 10000L) + (if (it.ext == "mp4") 5000L else 0L) }
                        val estBytes = if (bestVideo != null) {
                            val total = bestVideo.fileSize
                            if (bestVideo.acodec == null || bestVideo.acodec == "none") {
                                if (total > 0) total + bestAudioBytes else 0L
                            } else {
                                total
                            }
                        } else 0L
                        opt.copy(estimatedSizeText = formatFileSize(estBytes))
                    }
                }

                ResolvedVideoDetails(
                    title = info.title?.ifBlank { "YouTube Video" } ?: "YouTube Video",
                    uploader = info.uploader.orEmpty(),
                    durationText = formatDuration(info.duration.toLong()),
                    thumbnailUrl = info.thumbnail.orEmpty(),
                    options = options
                )
            }
        }

    fun startDownload(
        videoUrl: String,
        title: String,
        thumbnailUrl: String,
        option: VideoFormatOption,
        useFastAria2: Boolean
    ): String {
        val downloadId = UUID.randomUUID().toString()
        val safeTitle = sanitizeFileName(title.ifBlank { "vortex_video" })
        val expectedFileName = "${safeTitle}_${option.id}.${option.extension}"

        val initialEntity = DownloadEntity(
            id = downloadId,
            title = title.ifBlank { "YouTube Video" },
            sourceUrl = videoUrl,
            qualityLabel = option.label,
            fileName = expectedFileName,
            thumbnailUrl = thumbnailUrl,
            status = "QUEUED",
            progress = 0
        )

        val job = scope.launch {
            repository.upsertDownload(initialEntity)
            DownloadForegroundService.startOrUpdate(
                context,
                downloadId,
                initialEntity.title,
                0,
                "Preparing yt-dlp engine...",
                ""
            )

            val jobDir = File(tempRoot, downloadId).apply { mkdirs() }
            try {
                check(ensureInitialized()) { "yt-dlp engine could not be initialized." }
                repository.updateDownloadProgress(downloadId, "FETCHING", 2, "", "Starting...")

                val outputTemplate = "${jobDir.absolutePath}/%(title).80s.%(ext)s"
                val request = YoutubeDLRequest(videoUrl).apply {
                    addOption("-o", outputTemplate)
                    addOption("--no-playlist")
                    addOption("--no-mtime")
                    addOption("--newline")
                    addOption("--force-overwrites")
                    addOption("-f", option.formatSelector)
                    if (!option.isAudioOnly) {
                        if (ffmpegReady) {
                            addOption("--merge-output-format", "mp4")
                        }
                        addOption("-S", "ext:mp4:m4a")
                    }
                    if (useFastAria2 && aria2Ready) {
                        addOption("--downloader", "aria2c")
                        addOption(
                            "--downloader-args",
                            "aria2c:-x 8 -s 8 -k 1M --file-allocation=none --summary-interval=1"
                        )
                    } else {
                        addOption("--concurrent-fragments", "4")
                    }
                }

                var lastEmitTime = 0L
                YoutubeDL.getInstance().execute(request, downloadId) { progress, etaInSeconds, line ->
                    val now = System.currentTimeMillis()
                    if (now - lastEmitTime < 220 && progress < 100f && !line.contains("[Merger]", true)) {
                        return@execute
                    }
                    lastEmitTime = now

                    val isMerging = line.contains("[Merger]", true) ||
                        line.contains("[ExtractAudio]", true) ||
                        line.contains("Merging formats", true)

                    val pct = when {
                        isMerging -> 96
                        progress >= 0f -> progress.toInt().coerceIn(0, 95)
                        else -> aria2ProgressRegex.find(line)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 95) ?: 0
                    }

                    val speed = speedRegex.find(line)?.groupValues?.get(1)
                        ?: aria2SpeedRegex.find(line)?.groupValues?.get(1)?.let { "$it/s" }
                        ?: if (isMerging) "Muxing MP4" else ""

                    val eta = when {
                        isMerging -> "Almost done"
                        etaInSeconds > 0 -> "${formatDuration(etaInSeconds)} left"
                        else -> aria2EtaRegex.find(line)?.groupValues?.get(1)?.let { "$it left" } ?: ""
                    }

                    val status = if (isMerging) "MERGING" else "DOWNLOADING"
                    scope.launch {
                        repository.updateDownloadProgress(downloadId, status, pct, speed, eta)
                        DownloadForegroundService.startOrUpdate(
                            context,
                            downloadId,
                            initialEntity.title,
                            pct,
                            if (isMerging) "Merging HD MP4..." else speed.ifBlank { "Downloading..." },
                            eta
                        )
                    }
                }

                val downloadedFile = jobDir.listFiles()
                    ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
                    ?.maxByOrNull { it.length() }
                    ?: error("Downloaded media file not found.")

                val saved = saveToPublicDownloads(downloadedFile, safeTitle, option)
                val finalEntity = initialEntity.copy(
                    fileName = saved.displayName,
                    contentUri = saved.contentUri.toString(),
                    filePath = saved.absolutePath,
                    fileSizeBytes = downloadedFile.length(),
                    status = "COMPLETED",
                    progress = 100,
                    speedText = formatFileSize(downloadedFile.length()),
                    etaText = "Saved to Downloads/Vortex",
                    completedAt = System.currentTimeMillis()
                )
                repository.upsertDownload(finalEntity)
                DownloadForegroundService.complete(context, downloadId, finalEntity.title, true)
            } catch (_: CancellationException) {
                repository.updateDownloadProgress(downloadId, "CANCELLED", 0, "", "Cancelled")
                DownloadForegroundService.dismiss(context, downloadId)
            } catch (e: Exception) {
                val msg = e.message?.take(220) ?: "Download failed"
                if (msg.contains("cancelled", ignoreCase = true) || msg.contains("interrupted", ignoreCase = true)) {
                    repository.updateDownloadProgress(downloadId, "CANCELLED", 0, "", "Cancelled")
                    DownloadForegroundService.dismiss(context, downloadId)
                } else {
                    Log.e(TAG, "Download error for $videoUrl", e)
                    repository.updateDownloadProgress(downloadId, "FAILED", 0, "", "", msg)
                    DownloadForegroundService.complete(context, downloadId, initialEntity.title, false)
                }
            } finally {
                runCatching { jobDir.deleteRecursively() }
                activeJobs.remove(downloadId)
                if (activeJobs.isEmpty()) {
                    DownloadForegroundService.stopServiceIfIdle(context)
                }
            }
        }

        activeJobs[downloadId] = job
        return downloadId
    }

    fun cancelDownload(downloadId: String) {
        scope.launch {
            runCatching { YoutubeDL.getInstance().destroyProcessById(downloadId) }
            activeJobs[downloadId]?.cancel()
            activeJobs.remove(downloadId)
            repository.updateDownloadProgress(downloadId, "CANCELLED", 0, "", "Cancelled")
            DownloadForegroundService.dismiss(context, downloadId)
            if (activeJobs.isEmpty()) {
                DownloadForegroundService.stopServiceIfIdle(context)
            }
        }
    }

    fun openDownload(item: DownloadEntity): Boolean {
        val uri = resolvePlayableUri(item) ?: return false
        val mime = if (item.fileName.endsWith(".m4a", true) || item.fileName.endsWith(".mp3", true)) {
            "audio/*"
        } else {
            "video/mp4"
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun shareDownload(item: DownloadEntity): Boolean {
        val uri = resolvePlayableUri(item) ?: return false
        val mime = if (item.fileName.endsWith(".m4a", true)) "audio/*" else "video/mp4"
        val share = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(share, "Share video").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    private fun resolvePlayableUri(item: DownloadEntity): Uri? {
        if (item.contentUri.isNotBlank()) {
            return Uri.parse(item.contentUri)
        }
        if (item.filePath.isNotBlank()) {
            val file = File(item.filePath)
            if (file.exists()) {
                return FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
            }
        }
        return null
    }

    private data class SavedFile(
        val displayName: String,
        val contentUri: Uri,
        val absolutePath: String
    )

    private fun saveToPublicDownloads(
        sourceFile: File,
        safeTitle: String,
        option: VideoFormatOption
    ): SavedFile {
        val ext = sourceFile.extension.ifBlank { option.extension }
        val mime = if (ext.equals("m4a", true) || ext.equals("mp3", true) || option.isAudioOnly) {
            "audio/mp4"
        } else {
            "video/mp4"
        }
        val displayName = "${safeTitle}_${option.id}.$ext"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Vortex")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create entry in Downloads folder.")
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out, bufferSize = 64 * 1024) }
            } ?: error("Could not write video to Downloads.")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return SavedFile(
                displayName = displayName,
                contentUri = uri,
                absolutePath = "Downloads/Vortex/$displayName"
            )
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "Vortex"
            ).apply { mkdirs() }
            var dest = File(downloadsDir, displayName)
            var counter = 1
            while (dest.exists()) {
                dest = File(downloadsDir, "${safeTitle}_${option.id}_$counter.$ext")
                counter++
            }
            sourceFile.copyTo(dest, overwrite = true)
            MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(mime), null)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                dest
            )
            return SavedFile(
                displayName = dest.name,
                contentUri = uri,
                absolutePath = dest.absolutePath
            )
        }
    }

    private fun sanitizeFileName(raw: String): String {
        return raw.replace(Regex("""[\\/:*?"<>|]+"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(64)
            .ifBlank { "vortex_video" }
    }

    companion object {
        private const val TAG = "YtDlpManager"
    }
}

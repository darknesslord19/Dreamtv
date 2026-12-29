// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.core.download

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kestrel.core.network.KestrelCookieJar
import com.kestrel.core.network.KestrelHeaderSanitizer
import com.kestrel.core.network.VideoInterceptorRegistry
import com.kestrel.core.preferences.KestrelAtelierStore
import com.kestrel.core.preferences.KestrelNetworkGate
import com.kestrel.core.preferences.KestrelSystemDeckStore
import com.kestrel.domain.model.DownloadStatus
import com.kestrel.domain.model.DownloadTask
import com.kestrel.domain.model.Episode
import com.kestrel.domain.model.MediaDetails
import com.kestrel.domain.model.MediaType
import com.kestrel.domain.model.ResolvedLinks
import com.kestrel.domain.model.StreamFormat
import com.kestrel.domain.model.StreamMetadataParser
import com.kestrel.domain.model.StreamSource
import com.kestrel.domain.playback.PlaybackSession
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.URI
import java.nio.ByteBuffer
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicLongArray
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * High-speed multi-connection download engine wired live to [KestrelSystemDeckStore.current.transferVault]:
 * - Vault Storage Folder (default Internal Vault or SAF export mirror)
 * - Global Parallel Queue Cap (1..8 active jobs, automatic queue promotion)
 * - Configurable HLS Stream Lanes (1..16 concurrent M3U8 segment workers)
 * - Configurable File Split Streams (1..12 concurrent HTTP byte-range chunks)
 * - Rich Completion Alerts with poster artwork via NotificationCompat
 */
@Singleton
class HighSpeedDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    baseOkHttpClient: OkHttpClient,
    private val json: Json
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val turboClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .dispatcher(
            Dispatcher(createTurboExecutor()).apply {
                maxRequests = 128
                maxRequestsPerHost = 32
            }
        )
        .connectionPool(ConnectionPool(32, 5, TimeUnit.MINUTES))
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val downloadsDir: File by lazy {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        File(base, "KestrelDownloads").apply { mkdirs() }
    }

    private val indexFile: File by lazy { File(downloadsDir, "downloads_index.json") }
    private val indexLock = Any()
    private val queueLock = Any()
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _downloads = MutableStateFlow<List<DownloadTask>>(emptyList())
    val downloads: StateFlow<List<DownloadTask>> = _downloads.asStateFlow()
    private val lastProgressNotifyAtMs = ConcurrentHashMap<String, Long>()
    private var networkCallbackRegistered = false

    init {
        activeInstance = this
        KestrelSystemDeckStore.initialize(context)
        registerAutoResumeNetworkCallback()
        scope.launch {
            loadPersistedIndex()
            dispatchQueuedTasks()
        }
    }

    private fun registerAutoResumeNetworkCallback() {
        if (networkCallbackRegistered) return
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    scope.launch {
                        delay(1_200L)
                        autoResumeNetworkInterruptedTasks()
                    }
                }
            })
            networkCallbackRegistered = true
        }
    }

    private fun autoResumeNetworkInterruptedTasks() {
        val wifiOnly = KestrelNetworkGate.isDownloadsWifiOnlyActive(context)
        val unmetered = isWifiOrUnmeteredActive()
        if (wifiOnly && !unmetered) return
        var resumedAny = false
        _downloads.update { list ->
            list.map { task ->
                val waitingForNet = task.autoResumeOnNetwork &&
                    (task.status == DownloadStatus.PAUSED || task.status == DownloadStatus.FAILED)
                val waitingForWifi = task.status == DownloadStatus.PAUSED &&
                    task.errorMessage?.contains("Wi-Fi", ignoreCase = true) == true
                if (waitingForNet || waitingForWifi) {
                    resumedAny = true
                    task.copy(
                        status = DownloadStatus.QUEUED,
                        errorMessage = null,
                        speedBytesPerSec = 0L,
                        autoResumeOnNetwork = false
                    )
                } else {
                    task
                }
            }
        }
        if (resumedAny) {
            persistIndexAsync()
            dispatchQueuedTasks()
        }
    }

    private fun isNetworkError(t: Throwable): Boolean {
        if (t is java.net.UnknownHostException ||
            t is java.net.SocketTimeoutException ||
            t is java.net.ConnectException ||
            t is java.net.SocketException ||
            t is javax.net.ssl.SSLException ||
            t is java.io.InterruptedIOException ||
            t is java.io.EOFException
        ) return true
        val msg = t.message.orEmpty().lowercase(Locale.US)
        return "timeout" in msg || "timed out" in msg || "connection" in msg ||
            "network" in msg || "unreachable" in msg || "reset" in msg ||
            "broken pipe" in msg || "unable to resolve host" in msg ||
            "http 429" in msg || "http 502" in msg || "http 503" in msg || "http 504" in msg
    }

    private fun resolveTargetBaseDir(): File {
        val customUri = KestrelSystemDeckStore.current.transferVault.vaultDirectoryUri.trim()
        if (customUri.isNotBlank() && !customUri.startsWith("content://")) {
            val customDir = File(customUri)
            if ((customDir.exists() || customDir.mkdirs()) && customDir.canWrite()) {
                return customDir
            }
        }
        return downloadsDir
    }

    fun enqueueDownload(
        details: MediaDetails,
        episode: Episode?,
        source: StreamSource,
        qualityLabel: String? = null,
        languageLabel: String? = null
    ): DownloadTask {
        val resolvedQuality = qualityLabel?.takeIf { it.isNotBlank() }
            ?: StreamMetadataParser.parseQuality(source)
        val resolvedLanguage = languageLabel?.takeIf { it.isNotBlank() }
            ?: StreamMetadataParser.parseLanguage(source)

        val epLabel = episode?.let { ep ->
            when {
                ep.season != null && ep.episodeNumber != null ->
                    "S${ep.season}E${ep.episodeNumber} • ${ep.name}"
                ep.episodeNumber != null -> "Episode ${ep.episodeNumber} • ${ep.name}"
                else -> ep.name
            }
        }

        val existing = _downloads.value.firstOrNull {
            it.streamUrl == source.url &&
                it.episodeId == episode?.id &&
                it.status in setOf(DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED, DownloadStatus.COMPLETED)
        }
        if (existing != null) {
            if (existing.status == DownloadStatus.COMPLETED) {
                val f = File(existing.localFilePath)
                if (f.exists() && f.length() >= MIN_VALID_VIDEO_BYTES && existing.verifiedIntegrity) {
                    return existing
                }
            } else {
                if (existing.status == DownloadStatus.QUEUED) dispatchQueuedTasks()
                return existing
            }
        }

        val id = "dl_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val extension = inferFileExtension(source)
        val safeName = buildSafeFileName(
            title = details.title,
            episode = episode,
            quality = resolvedQuality,
            language = resolvedLanguage,
            idSuffix = id.takeLast(5),
            ext = extension
        )
        val targetPath = File(resolveTargetBaseDir(), safeName).absolutePath

        val task = DownloadTask(
            id = id,
            mediaId = details.id,
            providerId = source.providerId.ifBlank { details.providerId },
            providerName = source.providerName.ifBlank { details.providerName },
            title = details.title,
            mediaType = details.type,
            episodeId = episode?.id,
            episodeLabel = epLabel,
            seasonNumber = episode?.season,
            episodeNumber = episode?.episodeNumber,
            posterUrl = episode?.posterUrl ?: details.posterUrl ?: details.backdropUrl,
            streamUrl = source.url,
            serverName = source.extractorName.ifBlank { source.providerName.ifBlank { "Direct Server" } },
            qualityLabel = resolvedQuality,
            languageLabel = resolvedLanguage,
            format = source.format,
            headers = source.headers,
            referer = source.referer,
            localFilePath = targetPath,
            status = DownloadStatus.QUEUED,
            createdAtEpochMs = System.currentTimeMillis()
        )

        _downloads.update { listOf(task) + it }
        persistIndexAsync()
        dispatchQueuedTasks()
        return task
    }

    fun enqueueMusicDownload(
        videoId: String,
        title: String,
        artistName: String,
        artworkUrl: String?,
        streamUrl: String,
        qualityLabel: String = "High Audio",
        headers: Map<String, String> = emptyMap(),
        mimeType: String? = null
    ): DownloadTask {
        val existing = _downloads.value.firstOrNull {
            it.providerId == MUSIC_PROVIDER_ID &&
                it.mediaId == videoId &&
                it.status in setOf(DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED, DownloadStatus.COMPLETED)
        }
        if (existing != null) {
            if (existing.status == DownloadStatus.QUEUED) dispatchQueuedTasks()
            return existing
        }

        val musicDir = File(resolveTargetBaseDir(), "Music").apply { mkdirs() }
        val ext = when {
            mimeType?.contains("webm", ignoreCase = true) == true ||
                streamUrl.contains("mime=audio%2Fwebm", ignoreCase = true) ||
                streamUrl.contains("mime=audio/webm", ignoreCase = true) -> "webm"
            mimeType?.contains("opus", ignoreCase = true) == true -> "opus"
            mimeType?.contains("mpeg", ignoreCase = true) == true -> "mp3"
            streamUrl.contains(".mp3", ignoreCase = true) -> "mp3"
            streamUrl.contains(".m3u8", ignoreCase = true) -> "ts"
            else -> "m4a"
        }
        val id = "mus_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val safeBase = "${title}_${artistName}_${id.takeLast(5)}"
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .take(88)
        val targetPath = File(musicDir, "$safeBase.$ext").absolutePath
        val format = if (streamUrl.contains(".m3u8", ignoreCase = true)) StreamFormat.HLS else StreamFormat.MP4

        val task = DownloadTask(
            id = id,
            mediaId = videoId,
            providerId = MUSIC_PROVIDER_ID,
            providerName = "Kestrel Music",
            title = title,
            mediaType = MediaType.OTHER,
            episodeId = videoId,
            episodeLabel = artistName.ifBlank { "Music Track" },
            posterUrl = artworkUrl,
            streamUrl = streamUrl,
            serverName = "YouTube Music",
            qualityLabel = qualityLabel,
            languageLabel = "Audio",
            format = format,
            headers = headers,
            referer = "https://music.youtube.com/",
            localFilePath = targetPath,
            status = DownloadStatus.QUEUED,
            createdAtEpochMs = System.currentTimeMillis()
        )

        _downloads.update { listOf(task) + it }
        persistIndexAsync()
        dispatchQueuedTasks()
        return task
    }

    fun findCompletedMusicDownload(videoId: String): DownloadTask? =
        _downloads.value.firstOrNull {
            it.providerId == MUSIC_PROVIDER_ID &&
                it.mediaId == videoId &&
                it.status == DownloadStatus.COMPLETED &&
                it.localFilePath.isNotBlank() &&
                File(it.localFilePath).exists()
        }

    fun deleteMusicDownloadByVideoId(videoId: String) {
        val matches = _downloads.value.filter { it.providerId == MUSIC_PROVIDER_ID && it.mediaId == videoId }
        matches.forEach { cancelDownload(it.id) }
    }

    fun pauseDownload(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        updateTask(taskId) {
            if (it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED) {
                it.copy(
                    status = DownloadStatus.PAUSED,
                    speedBytesPerSec = 0L,
                    activeThreads = 0
                )
            } else it
        }
        cancelProgressNotification(taskId)
        syncForegroundServiceState()
        persistIndexAsync()
        dispatchQueuedTasks()
    }

    fun resumeDownload(taskId: String) {
        val current = _downloads.value.firstOrNull { it.id == taskId } ?: return
        if (current.status == DownloadStatus.COMPLETED || current.status == DownloadStatus.DOWNLOADING) return
        updateTask(taskId) {
            it.copy(
                status = DownloadStatus.QUEUED,
                errorMessage = null,
                speedBytesPerSec = 0L
            )
        }
        persistIndexAsync()
        dispatchQueuedTasks()
    }

    fun retryDownload(taskId: String) {
        resumeDownload(taskId)
    }

    fun cancelDownload(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        val task = _downloads.value.firstOrNull { it.id == taskId }
        if (task != null) {
            scope.launch {
                cleanupTempFiles(task)
                File(task.localFilePath).takeIf { it.exists() }?.delete()
            }
        }
        _downloads.update { list -> list.filterNot { it.id == taskId } }
        cancelProgressNotification(taskId)
        syncForegroundServiceState()
        persistIndexAsync()
        dispatchQueuedTasks()
    }

    fun deleteDownload(taskId: String) {
        cancelDownload(taskId)
    }

    /**
     * Removes all COMPLETED and FAILED entries from the live queue index while keeping active/paused jobs untouched.
     */
    fun clearFinishedTasks() {
        _downloads.update { list ->
            list.filterNot { it.status == DownloadStatus.COMPLETED || it.status == DownloadStatus.FAILED }
        }
        persistIndexAsync()
    }

    private fun isWifiOrUnmeteredActive(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    fun buildOfflinePlaybackSession(task: DownloadTask): PlaybackSession? {
        if (task.status != DownloadStatus.COMPLETED) return null
        val file = File(task.localFilePath)
        if (!file.exists() || file.length() <= 0L) return null

        val fileUri = Uri.fromFile(file).toString()
        val offlineFormat = when (file.extension.lowercase(Locale.US)) {
            "m3u8" -> StreamFormat.HLS
            "mp4", "m4v" -> StreamFormat.MP4
            else -> StreamFormat.OTHER
        }

        val sidecarAudioFile = task.sidecarAudioPath?.takeIf { it.isNotBlank() }?.let { File(it) }
        val sidecarAudioUri = sidecarAudioFile
            ?.takeIf { it.exists() && it.length() > 0L }
            ?.let { Uri.fromFile(it).toString() }

        val source = StreamSource(
            id = "offline_${task.id}",
            providerId = task.providerId,
            providerName = "Downloaded • ${task.providerName}",
            extractorName = "${task.serverName} (Offline • ${task.languageLabel})",
            url = fileUri,
            qualityLabel = task.qualityLabel,
            qualityScore = StreamMetadataParser.qualityRank(task.qualityLabel),
            format = offlineFormat,
            companionAudioUrl = sidecarAudioUri
        )
        val episode = task.episodeId?.let { epId ->
            Episode(
                id = epId,
                name = task.episodeLabel ?: task.title,
                season = task.seasonNumber,
                episodeNumber = task.episodeNumber,
                dataUrl = fileUri,
                posterUrl = task.posterUrl
            )
        }
        val details = MediaDetails(
            id = task.mediaId,
            providerId = task.providerId,
            providerName = "Offline Downloads",
            title = task.title,
            url = fileUri,
            type = task.mediaType,
            posterUrl = task.posterUrl,
            backdropUrl = task.posterUrl,
            episodes = listOfNotNull(episode),
            playDataUrl = fileUri
        )
        return PlaybackSession(
            details = details,
            selectedEpisode = episode,
            selectedSource = source,
            links = ResolvedLinks(streams = listOf(source)),
            resumePositionMs = 0L
        )
    }

    @Volatile
    private var runtimeParallelQueueOverride: Int? = null

    fun setRuntimeParallelQueueCap(limit: Int?) {
        runtimeParallelQueueOverride = limit?.coerceIn(1, 8)
        dispatchQueuedTasks()
    }

    /**
     * Promotes waiting QUEUED tasks up to the user-configured queue cap.
     */
    private fun dispatchQueuedTasks() {
        synchronized(queueLock) {
            val maxActive = (
                runtimeParallelQueueOverride
                    ?: KestrelSystemDeckStore.current.transferVault.parallelQueueCap
                ).coerceIn(1, 8)
            val runningCount = activeJobs.values.count { it.isActive }
            val freeSlots = (maxActive - runningCount).coerceAtLeast(0)
            if (freeSlots == 0) return

            val candidates = _downloads.value
                .filter { it.status == DownloadStatus.QUEUED && activeJobs[it.id]?.isActive != true }
                .sortedBy { it.createdAtEpochMs }
                .take(freeSlots)

            candidates.forEach { startTaskJob(it.id) }
        }
    }

    private fun startTaskJob(taskId: String) {
        if (activeJobs[taskId]?.isActive == true) return
        val job = scope.launch {
            try {
                val task = _downloads.value.firstOrNull { it.id == taskId } ?: return@launch
                if (KestrelNetworkGate.isDownloadsWifiOnlyActive(context) && !isWifiOrUnmeteredActive()) {
                    updateTask(taskId) {
                        it.copy(
                            status = DownloadStatus.PAUSED,
                            speedBytesPerSec = 0L,
                            activeThreads = 0,
                            errorMessage = "Paused · Waiting for Wi-Fi connection"
                        )
                    }
                    persistIndex()
                    return@launch
                }
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.DOWNLOADING,
                        errorMessage = null,
                        speedBytesPerSec = 0L
                    )
                }
                val startedTask = _downloads.value.firstOrNull { it.id == taskId }
                if (startedTask != null) {
                    postProgressNotification(startedTask, force = true)
                    syncForegroundServiceState()
                }

                val isHls = task.format == StreamFormat.HLS ||
                    task.streamUrl.contains(".m3u8", ignoreCase = true) ||
                    task.streamUrl.contains("m3u8", ignoreCase = true)

                if (isHls) {
                    downloadHlsTurbo(task)
                } else {
                    downloadDirectTurbo(task)
                }
            } catch (_: CancellationException) {
                // Pause or cancel requested — status already updated by caller
            } catch (t: Throwable) {
                val netLoss = isNetworkError(t)
                val msg = if (netLoss) {
                    "Connection lost · Will auto-resume when online"
                } else {
                    t.message?.take(140)?.ifBlank { null }
                        ?: "Download failed. Tap retry or pick another server."
                }
                updateTask(taskId) {
                    if (it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.CANCELLED) it
                    else it.copy(
                        status = if (netLoss) DownloadStatus.PAUSED else DownloadStatus.FAILED,
                        speedBytesPerSec = 0L,
                        activeThreads = 0,
                        retryCount = it.retryCount + 1,
                        autoResumeOnNetwork = netLoss,
                        errorMessage = msg
                    )
                }
                if (!netLoss) {
                    _downloads.value.firstOrNull { it.id == taskId && it.status == DownloadStatus.FAILED }?.let { failed ->
                        postFailureNotification(failed, msg)
                    }
                }
                persistIndex()
            } finally {
                activeJobs.remove(taskId)
                syncForegroundServiceState()
                dispatchQueuedTasks()
            }
        }
        activeJobs[taskId] = job
    }

    // ==================== 1. TURBO MULTI-CONNECTION DIRECT DOWNLOADER ====================

    private suspend fun downloadDirectTurbo(task: DownloadTask) {
        val probe = probeDirectStream(task)
        if (probe.isHlsPlaylist) {
            downloadHlsTurbo(task)
            return
        }

        val finalFile = File(task.localFilePath)
        val partFile = File("${task.localFilePath}.part")
        val metaFile = File("${task.localFilePath}.chunks.json")

        val configuredChunks = KestrelSystemDeckStore.current.transferVault.fileSplitStreams.coerceIn(1, DIRECT_MAX_CONNECTIONS)
        val canMultiThread = configuredChunks > 1 && probe.supportsRanges && probe.totalBytes >= MIN_MULTITHREAD_BYTES
        if (canMultiThread) {
            downloadMultiConnectionRange(
                task = task,
                totalBytes = probe.totalBytes,
                partFile = partFile,
                metaFile = metaFile,
                finalFile = finalFile,
                configuredChunks = configuredChunks
            )
        } else {
            downloadSingleConnectionResumable(
                task = task,
                knownTotalBytes = probe.totalBytes,
                supportsRanges = probe.supportsRanges,
                partFile = partFile,
                finalFile = finalFile
            )
        }
    }

    @Serializable
    private data class ChunkState(val start: Long, val end: Long, val downloaded: Long)

    @Serializable
    private data class ChunkCheckpoint(val totalBytes: Long, val chunks: List<ChunkState>)

    private suspend fun downloadMultiConnectionRange(
        task: DownloadTask,
        totalBytes: Long,
        partFile: File,
        metaFile: File,
        finalFile: File,
        configuredChunks: Int
    ) = coroutineScope {
        val maxBySize = when {
            totalBytes >= 64L * 1024 * 1024 -> DIRECT_MAX_CONNECTIONS
            totalBytes >= 16L * 1024 * 1024 -> 8
            else -> 4
        }
        val threadCount = configuredChunks.coerceAtMost(maxBySize).coerceAtLeast(1)

        val savedCheckpoint = readChunkCheckpoint(metaFile)
            ?.takeIf { it.totalBytes == totalBytes && it.chunks.size == threadCount && partFile.exists() }

        val chunkStarts = LongArray(threadCount)
        val chunkEnds = LongArray(threadCount)
        val chunkProgress = AtomicLongArray(threadCount)

        if (savedCheckpoint != null) {
            savedCheckpoint.chunks.forEachIndexed { idx, c ->
                chunkStarts[idx] = c.start
                chunkEnds[idx] = c.end
                chunkProgress.set(idx, c.downloaded.coerceIn(0L, (c.end - c.start + 1L)))
            }
        } else {
            val chunkSize = totalBytes / threadCount
            for (i in 0 until threadCount) {
                val start = i * chunkSize
                val end = if (i == threadCount - 1) totalBytes - 1L else (start + chunkSize - 1L)
                chunkStarts[i] = start
                chunkEnds[i] = end
                chunkProgress.set(i, 0L)
            }
            RandomAccessFile(partFile, "rw").use { raf ->
                raf.setLength(totalBytes)
            }
        }

        val initialDownloaded = (0 until threadCount).sumOf { chunkProgress.get(it) }
        val totalDownloaded = AtomicLong(initialDownloaded)
        val activeWorkers = AtomicInteger(0)

        updateTask(task.id) {
            it.copy(
                totalBytes = totalBytes,
                downloadedBytes = initialDownloaded,
                activeThreads = threadCount
            )
        }

        val telemetryJob = launch {
            var lastBytes = totalDownloaded.get()
            var lastTime = System.currentTimeMillis()
            var ticks = 0
            while (isActive) {
                delay(350L)
                val now = System.currentTimeMillis()
                val currentBytes = totalDownloaded.get()
                val elapsedMs = (now - lastTime).coerceAtLeast(1L)
                val deltaBytes = (currentBytes - lastBytes).coerceAtLeast(0L)
                val instantSpeed = (deltaBytes * 1000L) / elapsedMs
                lastBytes = currentBytes
                lastTime = now

                updateTask(task.id) {
                    if (it.status == DownloadStatus.DOWNLOADING) {
                        it.copy(
                            totalBytes = totalBytes,
                            downloadedBytes = currentBytes,
                            speedBytesPerSec = instantSpeed,
                            activeThreads = activeWorkers.get().coerceAtLeast(1)
                        )
                    } else it
                }
                if (++ticks % 6 == 0) {
                    writeChunkCheckpoint(metaFile, totalBytes, chunkStarts, chunkEnds, chunkProgress)
                }
            }
        }

        try {
            val workers = (0 until threadCount).map { idx ->
                async(Dispatchers.IO) {
                    activeWorkers.incrementAndGet()
                    try {
                        val expectedLen = chunkEnds[idx] - chunkStarts[idx] + 1L
                        var attempt = 0
                        while (chunkProgress.get(idx) < expectedLen && isActive) {
                            val currentOffset = chunkStarts[idx] + chunkProgress.get(idx)
                            val rangeHeader = "bytes=$currentOffset-${chunkEnds[idx]}"
                            val req = buildRequest(task, rangeHeader = rangeHeader)
                            try {
                                clientForUrl(task.streamUrl).newCall(req).execute().use { resp ->
                                    if (!resp.isSuccessful && resp.code != 206) {
                                        throw IOException("Chunk $idx HTTP ${resp.code}")
                                    }
                                    val body = resp.body ?: throw IOException("Empty chunk body")
                                    RandomAccessFile(partFile, "rw").use { raf ->
                                        raf.seek(currentOffset)
                                        val buffer = ByteArray(IO_BUFFER_BYTES)
                                        val input = body.byteStream()
                                        while (isActive) {
                                            val read = input.read(buffer)
                                            if (read == -1) break
                                            val remaining = expectedLen - chunkProgress.get(idx)
                                            if (remaining <= 0L) break
                                            val toWrite = minOf(read.toLong(), remaining).toInt()
                                            raf.write(buffer, 0, toWrite)
                                            chunkProgress.addAndGet(idx, toWrite.toLong())
                                            totalDownloaded.addAndGet(toWrite.toLong())
                                        }
                                    }
                                }
                                attempt = 0
                            } catch (e: Throwable) {
                                if (e is CancellationException) throw e
                                val retryLimit = if (KestrelAtelierStore.current.downloadExtras.autoRetryInterrupted) MAX_CHUNK_RETRIES else 0
                                attempt++
                                if (attempt > retryLimit || !isActive) throw e
                                delay(450L * attempt)
                            }
                        }
                    } finally {
                        activeWorkers.decrementAndGet()
                    }
                }
            }
            workers.awaitAll()
        } catch (t: Throwable) {
            writeChunkCheckpoint(metaFile, totalBytes, chunkStarts, chunkEnds, chunkProgress)
            throw t
        } finally {
            telemetryJob.cancel()
        }

        if (finalFile.exists()) finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
            partFile.copyTo(finalFile, overwrite = true)
            partFile.delete()
        }
        metaFile.delete()

        val finalSize = finalFile.length()
        if (totalBytes > 0L && finalSize < (totalBytes * 0.98).toLong()) {
            throw IOException("Incomplete download (${finalSize} / ${totalBytes} bytes)")
        }
        finalizeCompletedDownload(task, finalFile, finalSize, totalSegments = task.totalSegments)
    }

    private suspend fun downloadSingleConnectionResumable(
        task: DownloadTask,
        knownTotalBytes: Long,
        supportsRanges: Boolean,
        partFile: File,
        finalFile: File
    ) = coroutineScope {
        val existingBytes = if (supportsRanges && partFile.exists()) partFile.length() else 0L
        if (!supportsRanges && partFile.exists()) partFile.delete()

        val rangeHeader = if (supportsRanges && existingBytes > 0L) "bytes=$existingBytes-" else null
        val req = buildRequest(task, rangeHeader = rangeHeader)

        val downloadedAtomic = AtomicLong(existingBytes)
        var totalBytes = knownTotalBytes

        val telemetryJob = launch {
            var lastBytes = downloadedAtomic.get()
            var lastTime = System.currentTimeMillis()
            while (isActive) {
                delay(350L)
                val now = System.currentTimeMillis()
                val cur = downloadedAtomic.get()
                val elapsed = (now - lastTime).coerceAtLeast(1L)
                val speed = ((cur - lastBytes).coerceAtLeast(0L) * 1000L) / elapsed
                lastBytes = cur
                lastTime = now
                updateTask(task.id) {
                    if (it.status == DownloadStatus.DOWNLOADING) {
                        it.copy(
                            totalBytes = totalBytes,
                            downloadedBytes = cur,
                            speedBytesPerSec = speed,
                            activeThreads = 1
                        )
                    } else it
                }
            }
        }

        try {
            clientForUrl(task.streamUrl).newCall(req).execute().use { response ->
                if (!response.isSuccessful && response.code != 206) {
                    throw IOException("Server returned HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("Empty response body")
                val cType = response.header("Content-Type").orEmpty().lowercase(Locale.US)
                if (cType.contains("text/html") || cType.contains("application/json")) {
                    throw IOException("Server returned error page ($cType) instead of media")
                }
                val appendMode = response.code == 206 && existingBytes > 0L
                val respLen = body.contentLength()
                if (respLen > 0L) {
                    totalBytes = if (appendMode) existingBytes + respLen else respLen
                }
                if (!appendMode) {
                    downloadedAtomic.set(0L)
                }

                FileOutputStream(partFile, appendMode).use { fos ->
                    BufferedOutputStream(fos, IO_BUFFER_BYTES).use { bos ->
                        val buffer = ByteArray(IO_BUFFER_BYTES)
                        val input = body.byteStream()
                        var checkedHead = appendMode
                        while (isActive) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            if (!checkedHead) {
                                checkedHead = true
                                if (looksLikeErrorPayload(buffer, read)) {
                                    throw IOException("Server returned HTML/JSON error instead of media")
                                }
                            }
                            bos.write(buffer, 0, read)
                            downloadedAtomic.addAndGet(read.toLong())
                        }
                        bos.flush()
                    }
                }
            }
        } finally {
            telemetryJob.cancel()
        }

        if (finalFile.exists()) finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
            partFile.copyTo(finalFile, overwrite = true)
            partFile.delete()
        }

        val finalSize = finalFile.length()
        if (totalBytes > 0L && finalSize < (totalBytes * 0.98).toLong()) {
            throw IOException("Incomplete download (${finalSize} / ${totalBytes} bytes)")
        }
        finalizeCompletedDownload(task, finalFile, finalSize, totalSegments = task.totalSegments)
    }

    // ==================== 2. TURBO PARALLEL HLS / M3U8 DOWNLOADER ====================

    private suspend fun downloadHlsTurbo(task: DownloadTask) = coroutineScope {
        val playlistFetch = fetchPlaylistText(task, task.streamUrl)
        var mediaPlaylistUrl = playlistFetch.finalUrl
        var mediaPlaylistText = playlistFetch.body
        var separateAudioUrl: String? = null
        var expectedSeparateAudio = false

        if (mediaPlaylistText.contains("#EXT-X-STREAM-INF", ignoreCase = true)) {
            val preferred = task.languageLabel.takeUnless { it.equals("Auto", ignoreCase = true) || it.isBlank() }
                ?: KestrelAtelierStore.current.downloadExtras.preferredQuality
            val chosenVariant = pickBestHlsVariant(
                masterUrl = mediaPlaylistUrl,
                masterText = mediaPlaylistText,
                preferredQuality = task.qualityLabel.takeUnless { it.equals("Auto", ignoreCase = true) || it.isBlank() }
                    ?: preferred
            )
            if (chosenVariant != null) {
                val chosenAudioRendition = pickBestHlsAudioRendition(
                    masterUrl = mediaPlaylistUrl,
                    masterText = mediaPlaylistText,
                    audioGroupId = chosenVariant.audioGroupId,
                    preferredLanguage = task.languageLabel
                )
                if (chosenAudioRendition?.uri != null) {
                    separateAudioUrl = chosenAudioRendition.uri
                    expectedSeparateAudio = true
                }
                val subFetch = fetchPlaylistText(task, chosenVariant.url)
                mediaPlaylistUrl = subFetch.finalUrl
                mediaPlaylistText = subFetch.body
            }
        }

        val parsed = parseMediaPlaylist(mediaPlaylistUrl, mediaPlaylistText)
        if (parsed.segments.isEmpty()) {
            throw IOException("HLS playlist contained no playable media segments")
        }

        val hlsLanes = KestrelSystemDeckStore.current.transferVault.hlsStreamLanes.coerceIn(1, HLS_MAX_CONCURRENCY)
        val stagingDir = File(downloadsDir, "${task.id}_hls_tmp").apply { mkdirs() }
        val initSegmentFile = parsed.initMapUrl?.let { File(stagingDir, "init.mp4") }
        val isFmp4 = parsed.initMapUrl != null || parsed.segments.first().url.contains(".m4s", ignoreCase = true)
        val outExt = if (isFmp4) "mp4" else "ts"
        val finalFile = File(task.localFilePath.substringBeforeLast('.') + ".$outExt")

        val keyCache = ConcurrentHashMap<String, ByteArray>()
        parsed.segments.mapNotNull { it.keyUri }.distinct().forEach { keyUri ->
            keyCache[keyUri] = fetchRawBytes(task, keyUri, allowSmall = true)
        }

        if (parsed.initMapUrl != null && initSegmentFile != null && !initSegmentFile.exists()) {
            val initBytes = fetchRawBytes(task, parsed.initMapUrl, allowSmall = true)
            initSegmentFile.writeBytes(initBytes)
        }

        val totalSegments = parsed.segments.size
        val completedSegments = AtomicInteger(0)
        val downloadedBytes = AtomicLong(0L)

        parsed.segments.forEachIndexed { idx, _ ->
            val segFile = File(stagingDir, String.format(Locale.US, "seg_%06d.bin", idx))
            if (segFile.exists() && segFile.length() > 0L) {
                completedSegments.incrementAndGet()
                downloadedBytes.addAndGet(segFile.length())
            }
        }

        updateTask(task.id) {
            it.copy(
                localFilePath = finalFile.absolutePath,
                totalSegments = totalSegments,
                completedSegments = completedSegments.get(),
                downloadedBytes = downloadedBytes.get(),
                activeThreads = hlsLanes
            )
        }

        val telemetryJob = launch {
            var lastBytes = downloadedBytes.get()
            var lastTime = System.currentTimeMillis()
            while (isActive) {
                delay(350L)
                val now = System.currentTimeMillis()
                val curBytes = downloadedBytes.get()
                val elapsed = (now - lastTime).coerceAtLeast(1L)
                val speed = ((curBytes - lastBytes).coerceAtLeast(0L) * 1000L) / elapsed
                lastBytes = curBytes
                lastTime = now
                val doneSegs = completedSegments.get()
                val estimatedTotal = if (doneSegs > 0) (curBytes / doneSegs) * totalSegments else 0L
                updateTask(task.id) {
                    if (it.status == DownloadStatus.DOWNLOADING) {
                        it.copy(
                            downloadedBytes = curBytes,
                            totalBytes = estimatedTotal,
                            completedSegments = doneSegs,
                            totalSegments = totalSegments,
                            speedBytesPerSec = speed,
                            activeThreads = hlsLanes
                        )
                    } else it
                }
            }
        }

        val semaphore = Semaphore(hlsLanes)
        try {
            val jobs = parsed.segments.mapIndexed { idx, seg ->
                async(Dispatchers.IO) {
                    val segFile = File(stagingDir, String.format(Locale.US, "seg_%06d.bin", idx))
                    if (segFile.exists() && segFile.length() > 0L) return@async
                    semaphore.withPermit {
                        var attempt = 0
                        while (isActive) {
                            try {
                                val raw = fetchRawBytes(task, seg.url)
                                val plain = if (seg.keyUri != null) {
                                    val keyBytes = keyCache[seg.keyUri] ?: fetchRawBytes(task, seg.keyUri, allowSmall = true)
                                    decryptAes128Cbc(raw, keyBytes, seg.ivBytes)
                                } else {
                                    raw
                                }
                                if (plain.isEmpty() || looksLikeErrorPayload(plain, plain.size)) {
                                    throw IOException("Invalid HLS segment $idx (error page or empty)")
                                }
                                val tmpSeg = File(stagingDir, String.format(Locale.US, "seg_%06d.tmp", idx))
                                tmpSeg.writeBytes(plain)
                                if (!tmpSeg.renameTo(segFile)) {
                                    tmpSeg.copyTo(segFile, overwrite = true)
                                    tmpSeg.delete()
                                }
                                downloadedBytes.addAndGet(plain.size.toLong())
                                completedSegments.incrementAndGet()
                                break
                            } catch (e: Throwable) {
                                if (e is CancellationException) throw e
                                val retryLimit = if (KestrelAtelierStore.current.downloadExtras.autoRetryInterrupted) MAX_CHUNK_RETRIES else 0
                                attempt++
                                if (attempt > retryLimit || !isActive) throw e
                                delay((500L * attempt).coerceAtMost(4_000L))
                            }
                        }
                    }
                }
            }
            jobs.awaitAll()
        } finally {
            telemetryJob.cancel()
        }

        // Strict integrity check: never mark a broken/partial HLS download as completed.
        val mergedTmp = File(stagingDir, "merged_output.tmp")
        FileOutputStream(mergedTmp).use { fos ->
            BufferedOutputStream(fos, IO_BUFFER_BYTES).use { bos ->
                if (initSegmentFile != null && initSegmentFile.exists()) {
                    initSegmentFile.inputStream().use { it.copyTo(bos, IO_BUFFER_BYTES) }
                }
                for (idx in 0 until totalSegments) {
                    val segFile = File(stagingDir, String.format(Locale.US, "seg_%06d.bin", idx))
                    if (!segFile.exists() || segFile.length() == 0L) {
                        throw IOException("Missing HLS segment $idx/$totalSegments — refusing to save broken file")
                    }
                    segFile.inputStream().use { it.copyTo(bos, IO_BUFFER_BYTES) }
                }
                bos.flush()
            }
        }

        var outputTargetFile = finalFile
        var sidecarAudioFile: File? = null
        if (expectedSeparateAudio && !separateAudioUrl.isNullOrBlank()) {
            val audioStagingDir = File(downloadsDir, "${task.id}_hls_audio_tmp").apply { mkdirs() }
            val audioFetch = fetchPlaylistText(task, separateAudioUrl)
            val parsedAudio = parseMediaPlaylist(audioFetch.finalUrl, audioFetch.body)
            if (parsedAudio.segments.isEmpty()) {
                throw IOException("HLS dubbed audio playlist had no segments")
            }
            val audioKeyCache = ConcurrentHashMap<String, ByteArray>()
            parsedAudio.segments.mapNotNull { it.keyUri }.distinct().forEach { keyUri ->
                audioKeyCache[keyUri] = fetchRawBytes(task, keyUri, allowSmall = true)
            }
            val audioInitFile = parsedAudio.initMapUrl?.let { initUrl ->
                File(audioStagingDir, "init_audio.mp4").also { f ->
                    if (!f.exists()) f.writeBytes(fetchRawBytes(task, initUrl, allowSmall = true))
                }
            }
            val audioIsFmp4 = parsedAudio.initMapUrl != null ||
                parsedAudio.segments.first().url.contains(".m4s", ignoreCase = true) ||
                parsedAudio.segments.first().url.contains(".mp4", ignoreCase = true)
            val audioExt = when {
                audioIsFmp4 -> "m4a"
                parsedAudio.segments.first().url.contains(".aac", ignoreCase = true) -> "aac"
                else -> "ts"
            }

            val audioJobs = parsedAudio.segments.mapIndexed { idx, seg ->
                async(Dispatchers.IO) {
                    val segFile = File(audioStagingDir, String.format(Locale.US, "aseg_%06d.bin", idx))
                    if (segFile.exists() && segFile.length() > 0L) return@async
                    semaphore.withPermit {
                        var attempt = 0
                        while (isActive) {
                            try {
                                val raw = fetchRawBytes(task, seg.url)
                                val plain = if (seg.keyUri != null) {
                                    val keyBytes = audioKeyCache[seg.keyUri] ?: fetchRawBytes(task, seg.keyUri, allowSmall = true)
                                    decryptAes128Cbc(raw, keyBytes, seg.ivBytes)
                                } else {
                                    raw
                                }
                                if (plain.isEmpty() || looksLikeErrorPayload(plain, plain.size)) {
                                    throw IOException("Invalid HLS audio segment $idx")
                                }
                                val tmpSeg = File(audioStagingDir, String.format(Locale.US, "aseg_%06d.tmp", idx))
                                tmpSeg.writeBytes(plain)
                                if (!tmpSeg.renameTo(segFile)) {
                                    tmpSeg.copyTo(segFile, overwrite = true)
                                    tmpSeg.delete()
                                }
                                downloadedBytes.addAndGet(plain.size.toLong())
                                break
                            } catch (e: Throwable) {
                                if (e is CancellationException) throw e
                                val retryLimit = if (KestrelAtelierStore.current.downloadExtras.autoRetryInterrupted) MAX_CHUNK_RETRIES else 0
                                attempt++
                                if (attempt > retryLimit || !isActive) throw e
                                delay((500L * attempt).coerceAtMost(4_000L))
                            }
                        }
                    }
                }
            }
            audioJobs.awaitAll()

            val mergedAudioTmp = File(audioStagingDir, "audio_merged.$audioExt")
            FileOutputStream(mergedAudioTmp).use { fos ->
                BufferedOutputStream(fos, IO_BUFFER_BYTES).use { bos ->
                    if (audioInitFile != null && audioInitFile.exists()) {
                        audioInitFile.inputStream().use { it.copyTo(bos, IO_BUFFER_BYTES) }
                    }
                    for (idx in parsedAudio.segments.indices) {
                        val segFile = File(audioStagingDir, String.format(Locale.US, "aseg_%06d.bin", idx))
                        if (!segFile.exists() || segFile.length() == 0L) {
                            throw IOException("Missing HLS audio segment $idx/${parsedAudio.segments.size}")
                        }
                        segFile.inputStream().use { it.copyTo(bos, IO_BUFFER_BYTES) }
                    }
                    bos.flush()
                }
            }

            // Try lossless mux into a single MP4 so external players & offline vault both have full audio.
            val muxedMp4File = File(task.localFilePath.substringBeforeLast('.') + ".mp4")
            val muxedOk = muxVideoAndAudioToMp4(mergedTmp, mergedAudioTmp, muxedMp4File)
            if (muxedOk && muxedMp4File.exists() && muxedMp4File.length() >= MIN_VALID_VIDEO_BYTES) {
                outputTargetFile = muxedMp4File
                mergedTmp.delete()
                audioStagingDir.deleteRecursively()
            } else {
                // Fallback: keep sidecar audio file and attach via MergingMediaSource in offline playback.
                val persistentSidecar = File(task.localFilePath.substringBeforeLast('.') + ".audio.$audioExt")
                if (persistentSidecar.exists()) persistentSidecar.delete()
                if (!mergedAudioTmp.renameTo(persistentSidecar)) {
                    mergedAudioTmp.copyTo(persistentSidecar, overwrite = true)
                    mergedAudioTmp.delete()
                }
                sidecarAudioFile = persistentSidecar
                audioStagingDir.deleteRecursively()
            }
        }

        if (outputTargetFile != finalFile && finalFile.exists()) finalFile.delete()
        if (mergedTmp.exists()) {
            if (outputTargetFile.exists()) outputTargetFile.delete()
            if (!mergedTmp.renameTo(outputTargetFile)) {
                mergedTmp.copyTo(outputTargetFile, overwrite = true)
                mergedTmp.delete()
            }
        }
        stagingDir.deleteRecursively()

        val finalSize = outputTargetFile.length()
        finalizeCompletedDownload(
            task = task,
            finalFile = outputTargetFile,
            finalSize = finalSize,
            totalSegments = totalSegments,
            sidecarAudioFile = sidecarAudioFile
        )
    }

    // ==================== LIVE PROGRESS NOTIFICATIONS & FOREGROUND SERVICE ====================

    private fun canPostNotifications(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun syncForegroundServiceState() {
        val active = _downloads.value.filter { it.status == DownloadStatus.DOWNLOADING }
        if (active.isEmpty()) {
            KestrelDownloadService.stop(context)
            return
        }
        val first = active.first()
        val pct = computeProgressPercent(first)
        val title = if (active.size == 1) {
            "Downloading ${first.title}"
        } else {
            "Downloading ${active.size} items"
        }
        val speedText = if (first.speedBytesPerSec > 0L) {
            String.format(Locale.US, "%.1f MB/s", first.speedBytesPerSec / (1024.0 * 1024.0))
        } else {
            "Connecting…"
        }
        val text = if (active.size == 1) {
            val pctLabel = if (pct in 0..100) "$pct% · " else ""
            "$pctLabel$speedText"
        } else {
            "${first.title} · $speedText"
        }
        KestrelDownloadService.startOrUpdate(context, title, text, pct)
    }

    private fun computeProgressPercent(task: DownloadTask): Int = when {
        task.totalSegments > 0 && task.completedSegments >= 0 ->
            ((task.completedSegments * 100L) / task.totalSegments).toInt().coerceIn(0, 100)
        task.totalBytes > 0L && task.downloadedBytes >= 0L ->
            ((task.downloadedBytes * 100L) / task.totalBytes).toInt().coerceIn(0, 100)
        else -> -1
    }

    private fun postProgressNotification(task: DownloadTask, force: Boolean = false) {
        if (task.status != DownloadStatus.DOWNLOADING) return
        val now = System.currentTimeMillis()
        val last = lastProgressNotifyAtMs[task.id] ?: 0L
        if (!force && now - last < 900L) return
        lastProgressNotifyAtMs[task.id] = now

        runCatching {
            if (!canPostNotifications()) return
            KestrelDownloadService.ensureProgressChannel(context)
            val pct = computeProgressPercent(task)
            val speedMb = task.speedBytesPerSec / (1024.0 * 1024.0)
            val dlMb = task.downloadedBytes / (1024.0 * 1024.0)
            val totalMb = task.totalBytes / (1024.0 * 1024.0)
            val detailParts = buildList {
                if (pct in 0..100) add("$pct%")
                if (task.totalSegments > 0) {
                    add("${task.completedSegments}/${task.totalSegments} segs")
                } else if (task.totalBytes > 0L) {
                    add(String.format(Locale.US, "%.1f / %.1f MB", dlMb, totalMb))
                } else if (task.downloadedBytes > 0L) {
                    add(String.format(Locale.US, "%.1f MB", dlMb))
                }
                if (speedMb >= 0.01) {
                    add(String.format(Locale.US, "%.1f MB/s", speedMb))
                }
            }
            val title = buildString {
                append(task.title)
                task.episodeLabel?.takeIf { it.isNotBlank() }?.let {
                    append(" • ")
                    append(it.substringBefore(" •"))
                }
            }
            val pauseIntent = Intent(context, KestrelDownloadActionReceiver::class.java).apply {
                action = KestrelDownloadActionReceiver.ACTION_PAUSE
                putExtra(KestrelDownloadActionReceiver.EXTRA_TASK_ID, task.id)
            }
            val cancelIntent = Intent(context, KestrelDownloadActionReceiver::class.java).apply {
                action = KestrelDownloadActionReceiver.ACTION_CANCEL
                putExtra(KestrelDownloadActionReceiver.EXTRA_TASK_ID, task.id)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
            val pausePi = PendingIntent.getBroadcast(context, task.id.hashCode() xor 1, pauseIntent, flags)
            val cancelPi = PendingIntent.getBroadcast(context, task.id.hashCode() xor 2, cancelIntent, flags)

            val builder = NotificationCompat.Builder(context, KestrelDownloadService.PROGRESS_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(detailParts.joinToString(" · ").ifBlank { "Starting download…" })
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .addAction(android.R.drawable.ic_media_pause, "Pause", pausePi)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelPi)
            if (pct in 0..100) {
                builder.setProgress(100, pct, false)
            } else {
                builder.setProgress(100, 0, true)
            }
            NotificationManagerCompat.from(context).notify(progressNotificationId(task.id), builder.build())
        }
    }

    private fun cancelProgressNotification(taskId: String) {
        lastProgressNotifyAtMs.remove(taskId)
        runCatching {
            NotificationManagerCompat.from(context).cancel(progressNotificationId(taskId))
        }
    }

    private fun postFailureNotification(task: DownloadTask, errorMessage: String) {
        cancelProgressNotification(task.id)
        runCatching {
            if (!canPostNotifications()) return
            KestrelDownloadService.ensureProgressChannel(context)
            val builder = NotificationCompat.Builder(context, KestrelDownloadService.PROGRESS_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle("Download failed: ${task.title}")
                .setContentText(errorMessage.take(120))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            NotificationManagerCompat.from(context).notify(task.id.hashCode(), builder.build())
        }
    }

    private fun progressNotificationId(taskId: String): Int =
        (taskId.hashCode() and 0x7FFFFFFF).coerceAtLeast(1000)

    // ==================== COMPLETION: SAF EXPORT + RICH ARTWORK NOTIFICATION ====================

    private fun finalizeCompletedDownload(
        task: DownloadTask,
        finalFile: File,
        finalSize: Long,
        totalSegments: Int,
        sidecarAudioFile: File? = null
    ) {
        val isMusic = task.providerId == MUSIC_PROVIDER_ID
        val minBytes = if (isMusic) MIN_VALID_AUDIO_BYTES else MIN_VALID_VIDEO_BYTES
        if (!finalFile.exists() || finalSize < minBytes) {
            throw IOException("Downloaded file is empty or too small (${finalSize} bytes) — not marked done")
        }
        if (looksLikeErrorFile(finalFile)) {
            finalFile.delete()
            throw IOException("Downloaded file is an error page, not valid media")
        }
        val probe = inspectMediaTracks(finalFile)
        val sidecarHasAudio = sidecarAudioFile != null && sidecarAudioFile.exists() && sidecarAudioFile.length() >= MIN_VALID_AUDIO_BYTES
        val detectedAudio = probe.hasAudio || sidecarHasAudio
        if (probe.extractorOpened && !isMusic && !probe.hasVideo) {
            throw IOException("Downloaded file has no playable video track")
        }
        if (probe.extractorOpened && isMusic && !detectedAudio) {
            throw IOException("Downloaded audio file has no playable audio track")
        }
        if (!isMusic && probe.extractorOpened && !detectedAudio && task.languageLabel !in setOf("Silent", "No Audio")) {
            throw IOException("Downloaded episode has no audio track (video-only stream). Try another server.")
        }

        cancelProgressNotification(task.id)
        updateTask(task.id) {
            it.copy(
                status = DownloadStatus.COMPLETED,
                localFilePath = finalFile.absolutePath,
                sidecarAudioPath = sidecarAudioFile?.absolutePath,
                totalBytes = finalSize,
                downloadedBytes = finalSize,
                totalSegments = totalSegments,
                completedSegments = totalSegments,
                speedBytesPerSec = 0L,
                activeThreads = 0,
                hasAudioTrack = detectedAudio,
                verifiedIntegrity = true,
                autoResumeOnNetwork = false,
                errorMessage = null,
                completedAtEpochMs = System.currentTimeMillis()
            )
        }
        syncForegroundServiceState()
        persistIndex()

        val vaultCfg = KestrelSystemDeckStore.current.transferVault
        if (vaultCfg.vaultDirectoryUri.startsWith("content://")) {
            scope.launch(Dispatchers.IO) {
                mirrorFileToSafTree(finalFile, Uri.parse(vaultCfg.vaultDirectoryUri))
            }
        }
        if (vaultCfg.richCompletionAlerts) {
            scope.launch(Dispatchers.IO) {
                postRichCompletionNotification(task, finalSize)
            }
        }
    }

    private fun mirrorFileToSafTree(sourceFile: File, treeUri: Uri) {
        runCatching {
            val resolver = context.contentResolver
            val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            val mime = when (sourceFile.extension.lowercase(Locale.US)) {
                "mp4", "m4v" -> "video/mp4"
                "mkv" -> "video/x-matroska"
                "webm" -> "video/webm"
                "ts" -> "video/mp2t"
                "mp3" -> "audio/mpeg"
                "m4a" -> "audio/mp4"
                else -> "application/octet-stream"
            }
            val createdUri = DocumentsContract.createDocument(resolver, parentDocUri, mime, sourceFile.name) ?: return
            resolver.openOutputStream(createdUri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out, IO_BUFFER_BYTES) }
            }
        }
    }

    private fun postRichCompletionNotification(task: DownloadTask, sizeBytes: Long) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (mgr != null && mgr.getNotificationChannel(DOWNLOAD_CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        DOWNLOAD_CHANNEL_ID,
                        "Transfer Vault Alerts",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Rich completion alerts for offline media downloads"
                    }
                    mgr.createNotificationChannel(channel)
                }
            }

            val posterBitmap: Bitmap? = task.posterUrl?.takeIf { it.isNotBlank() }?.let { url ->
                runCatching {
                    val req = Request.Builder().url(url).build()
                    turboClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            resp.body?.byteStream()?.use { BitmapFactory.decodeStream(it) }
                        } else null
                    }
                }.getOrNull()
            }

            val sizeMb = String.format(Locale.US, "%.1f MB", sizeBytes / (1024.0 * 1024.0))
            val subtitle = listOfNotNull(
                task.episodeLabel?.takeIf { it.isNotBlank() },
                task.qualityLabel.takeIf { it.isNotBlank() },
                sizeMb
            ).joinToString(" · ")

            val builder = NotificationCompat.Builder(context, DOWNLOAD_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Saved to Vault: ${task.title}")
                .setContentText(subtitle)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            if (posterBitmap != null) {
                builder.setLargeIcon(posterBitmap)
                builder.setStyle(
                    NotificationCompat.BigPictureStyle()
                        .bigPicture(posterBitmap)
                        .bigLargeIcon(null as Bitmap?)
                        .setSummaryText(subtitle)
                )
            }

            NotificationManagerCompat.from(context).notify(task.id.hashCode(), builder.build())
        }
    }

    // ==================== NETWORK & PLAYLIST HELPERS ====================

    private data class DirectProbeResult(
        val totalBytes: Long,
        val supportsRanges: Boolean,
        val isHlsPlaylist: Boolean
    )

    private fun probeDirectStream(task: DownloadTask): DirectProbeResult {
        val probeReq = buildRequest(task, rangeHeader = "bytes=0-0")
        clientForUrl(task.streamUrl).newCall(probeReq).execute().use { resp ->
            val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
            if (contentType.contains("mpegurl") || contentType.contains("vnd.apple.mpegurl")) {
                return DirectProbeResult(totalBytes = -1L, supportsRanges = false, isHlsPlaylist = true)
            }
            val contentRange = resp.header("Content-Range").orEmpty()
            val totalFromRange = Regex("/(\\d+)$").find(contentRange)?.groupValues?.getOrNull(1)?.toLongOrNull()
            val acceptRanges = resp.header("Accept-Ranges").orEmpty().contains("bytes", ignoreCase = true)
            if (resp.code == 206 && totalFromRange != null && totalFromRange > 0L) {
                return DirectProbeResult(totalBytes = totalFromRange, supportsRanges = true, isHlsPlaylist = false)
            }
            val contentLen = resp.header("Content-Length")?.toLongOrNull() ?: -1L
            return DirectProbeResult(
                totalBytes = totalFromRange ?: contentLen,
                supportsRanges = resp.code == 206 || acceptRanges,
                isHlsPlaylist = false
            )
        }
    }

    private data class PlaylistFetchResult(val finalUrl: String, val body: String)

    private fun fetchPlaylistText(task: DownloadTask, url: String): PlaylistFetchResult {
        val req = buildRequest(task, overrideUrl = url)
        clientForUrl(url).newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Playlist HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            return PlaylistFetchResult(resp.request.url.toString(), body)
        }
    }

    private fun fetchRawBytes(task: DownloadTask, url: String, allowSmall: Boolean = false): ByteArray {
        val req = buildRequest(task, overrideUrl = url)
        clientForUrl(url).newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Segment HTTP ${resp.code}")
            val cType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
            if (!allowSmall && (cType.contains("text/html") || cType.contains("application/json"))) {
                throw IOException("Segment returned $cType error instead of media bytes")
            }
            val bytes = resp.body?.bytes() ?: throw IOException("Empty segment response")
            if (!allowSmall && bytes.isEmpty()) throw IOException("Empty segment payload")
            return bytes
        }
    }

    private fun clientForUrl(url: String): OkHttpClient =
        VideoInterceptorRegistry.clientFor(turboClient, null, url)

    private fun buildRequest(
        task: DownloadTask,
        overrideUrl: String = task.streamUrl,
        rangeHeader: String? = null
    ): Request {
        val builder = Request.Builder().url(overrideUrl)
        val isGoogleVideo = KestrelHeaderSanitizer.isGoogleVideoUrl(overrideUrl)
        val isSignedCloud = KestrelHeaderSanitizer.isSignedCloudUrl(overrideUrl)
        val sanitized = KestrelHeaderSanitizer.sanitizeMap(task.headers)
        var hasUa = false
        var hasReferer = false
        sanitized.forEach { (k, v) ->
            val lk = k.lowercase(Locale.US)
            if (lk == "range" || lk == "host" || lk == "content-length" || lk == "connection") return@forEach
            if (isSignedCloud && (lk == "referer" || lk == "origin")) return@forEach
            if (lk == "user-agent") hasUa = true
            if (lk == "referer") hasReferer = true
            builder.header(k, v)
        }
        if (!hasUa) {
            val defaultUa = if (isGoogleVideo) {
                KestrelHeaderSanitizer.resolveGoogleVideoUserAgent(overrideUrl)
            } else {
                KestrelHeaderSanitizer.sanitizeValue(KestrelCookieJar.getEffectiveUserAgent(overrideUrl))
            }
            if (defaultUa.isNotBlank()) builder.header("User-Agent", defaultUa)
        }
        val refererValue = task.referer?.let { KestrelHeaderSanitizer.sanitizeValue(it) }
        if (!hasReferer && !isSignedCloud && !refererValue.isNullOrBlank()) {
            builder.header("Referer", refererValue)
        }
        if (rangeHeader != null) {
            builder.header("Range", rangeHeader)
        }
        return builder.build()
    }

    private data class HlsVariant(
        val url: String,
        val height: Int,
        val bandwidth: Long,
        val audioGroupId: String?
    )

    private data class HlsAudioRendition(
        val groupId: String,
        val name: String,
        val language: String,
        val uri: String?,
        val isDefault: Boolean,
        val autoSelect: Boolean
    )

    private fun pickBestHlsVariant(masterUrl: String, masterText: String, preferredQuality: String): HlsVariant? {
        val lines = masterText.lines().map { it.trim() }
        val variants = mutableListOf<HlsVariant>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                val bw = Regex("BANDWIDTH=(\\d+)").find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                val height = Regex("RESOLUTION=\\d+x(\\d+)").find(line)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val audioGroup = Regex("AUDIO=\"([^\"]+)\"").find(line)?.groupValues?.getOrNull(1)
                val nextUri = lines.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") }
                if (!nextUri.isNullOrBlank()) {
                    variants += HlsVariant(resolveRelativeUrl(masterUrl, nextUri), height, bw, audioGroup)
                }
            }
            i++
        }
        if (variants.isEmpty()) return null
        val targetHeight = StreamMetadataParser.qualityRank(preferredQuality)
        val exact = variants.firstOrNull { it.height == targetHeight }
        return exact ?: variants.maxByOrNull { it.height * 1_000_000L + it.bandwidth }
    }

    private fun pickBestHlsAudioRendition(
        masterUrl: String,
        masterText: String,
        audioGroupId: String?,
        preferredLanguage: String
    ): HlsAudioRendition? {
        val renditions = masterText.lines()
            .map { it.trim() }
            .filter { it.startsWith("#EXT-X-MEDIA:", ignoreCase = true) && it.contains("TYPE=AUDIO", ignoreCase = true) }
            .mapNotNull { line ->
                val uri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.getOrNull(1)
                    ?.let { resolveRelativeUrl(masterUrl, it) }
                if (uri.isNullOrBlank()) return@mapNotNull null
                val grp = Regex("GROUP-ID=\"([^\"]+)\"").find(line)?.groupValues?.getOrNull(1).orEmpty()
                val name = Regex("NAME=\"([^\"]+)\"").find(line)?.groupValues?.getOrNull(1).orEmpty()
                val lang = Regex("LANGUAGE=\"([^\"]+)\"").find(line)?.groupValues?.getOrNull(1).orEmpty()
                val isDef = line.contains("DEFAULT=YES", ignoreCase = true)
                val autoSel = line.contains("AUTOSELECT=YES", ignoreCase = true)
                HlsAudioRendition(grp, name, lang, uri, isDef, autoSel)
            }
        if (renditions.isEmpty()) return null
        val pool = if (!audioGroupId.isNullOrBlank()) {
            renditions.filter { it.groupId.equals(audioGroupId, ignoreCase = true) }.ifEmpty { renditions }
        } else {
            renditions
        }
        val pref = preferredLanguage.lowercase(Locale.US)
        val wantDub = "dub" in pref || "eng" in pref
        val wantSub = "sub" in pref || "jpn" in pref || "japan" in pref
        val scored = pool.maxByOrNull { r ->
            val meta = "${r.name} ${r.language}".lowercase(Locale.US)
            var score = 0
            if (wantDub && ("en" == r.language.lowercase(Locale.US) || "eng" in meta || "english" in meta || "dub" in meta)) score += 100
            if (wantSub && ("ja" == r.language.lowercase(Locale.US) || "jpn" in meta || "japanese" in meta)) score += 100
            if ("hindi" in pref && ("hi" == r.language.lowercase(Locale.US) || "hin" in meta || "hindi" in meta)) score += 100
            if ("bengali" in pref || "bangla" in pref) {
                if ("bn" == r.language.lowercase(Locale.US) || "ben" in meta || "bengali" in meta || "bangla" in meta) score += 100
            }
            if ("tamil" in pref && ("ta" == r.language.lowercase(Locale.US) || "tam" in meta || "tamil" in meta)) score += 100
            if ("telugu" in pref && ("te" == r.language.lowercase(Locale.US) || "tel" in meta || "telugu" in meta)) score += 100
            if (r.isDefault) score += 20
            if (r.autoSelect) score += 10
            score
        }
        return scored
    }

    private data class TrackProbeResult(val extractorOpened: Boolean, val hasVideo: Boolean, val hasAudio: Boolean)

    private fun inspectMediaTracks(file: File): TrackProbeResult {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            var hasVideo = false
            var hasAudio = false
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) hasVideo = true
                if (mime.startsWith("audio/")) hasAudio = true
            }
            TrackProbeResult(extractorOpened = true, hasVideo = hasVideo, hasAudio = hasAudio)
        } catch (_: Throwable) {
            TrackProbeResult(extractorOpened = false, hasVideo = false, hasAudio = false)
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun looksLikeErrorPayload(bytes: ByteArray, length: Int): Boolean {
        val count = minOf(length, 64)
        if (count <= 0) return true
        val head = String(bytes, 0, count, Charsets.UTF_8).trimStart().lowercase(Locale.US)
        return head.startsWith("<!doctype") || head.startsWith("<html") ||
            head.startsWith("<head") || head.startsWith("{\"error") ||
            head.startsWith("{\"message") || head.startsWith("<?xml")
    }

    private fun looksLikeErrorFile(file: File): Boolean = runCatching {
        val buf = ByteArray(64)
        val n = file.inputStream().use { it.read(buf) }
        n <= 0 || looksLikeErrorPayload(buf, n)
    }.getOrDefault(false)

    private fun muxVideoAndAudioToMp4(videoFile: File, audioFile: File, outputFile: File): Boolean {
        val vExt = MediaExtractor()
        val aExt = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            vExt.setDataSource(videoFile.absolutePath)
            aExt.setDataSource(audioFile.absolutePath)
            var vSrcIdx = -1
            var vFmt: MediaFormat? = null
            for (i in 0 until vExt.trackCount) {
                val fmt = vExt.getTrackFormat(i)
                if (fmt.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/")) {
                    vSrcIdx = i
                    vFmt = fmt
                    break
                }
            }
            var aSrcIdx = -1
            var aFmt: MediaFormat? = null
            for (i in 0 until aExt.trackCount) {
                val fmt = aExt.getTrackFormat(i)
                if (fmt.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    aSrcIdx = i
                    aFmt = fmt
                    break
                }
            }
            if (vSrcIdx < 0 || vFmt == null || aSrcIdx < 0 || aFmt == null) return false

            if (outputFile.exists()) outputFile.delete()
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val vDst = muxer.addTrack(vFmt)
            val aDst = muxer.addTrack(aFmt)
            muxer.start()

            val buffer = ByteBuffer.allocate(1024 * 1024)
            val info = MediaCodec.BufferInfo()

            vExt.selectTrack(vSrcIdx)
            while (true) {
                val size = vExt.readSampleData(buffer, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = vExt.sampleTime
                info.flags = if ((vExt.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                muxer.writeSampleData(vDst, buffer, info)
                vExt.advance()
            }

            aExt.selectTrack(aSrcIdx)
            while (true) {
                val size = aExt.readSampleData(buffer, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = aExt.sampleTime
                info.flags = if ((aExt.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                muxer.writeSampleData(aDst, buffer, info)
                aExt.advance()
            }
            muxer.stop()
            true
        } catch (_: Throwable) {
            runCatching { outputFile.delete() }
            false
        } finally {
            runCatching { muxer?.release() }
            runCatching { vExt.release() }
            runCatching { aExt.release() }
        }
    }

    private data class HlsSegment(
        val url: String,
        val keyUri: String?,
        val ivBytes: ByteArray
    )

    private data class ParsedHlsMedia(
        val initMapUrl: String?,
        val segments: List<HlsSegment>
    )

    private fun parseMediaPlaylist(playlistUrl: String, playlistText: String): ParsedHlsMedia {
        val segments = mutableListOf<HlsSegment>()
        var mediaSequence = 0L
        var currentKeyUri: String? = null
        var currentExplicitIv: ByteArray? = null
        var initMapUrl: String? = null

        val lines = playlistText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var segIndex = 0L
        for (line in lines) {
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:", ignoreCase = true) -> {
                    mediaSequence = line.substringAfter(':').trim().toLongOrNull() ?: 0L
                }
                line.startsWith("#EXT-X-MAP:", ignoreCase = true) -> {
                    val uri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.getOrNull(1)
                    if (!uri.isNullOrBlank()) {
                        initMapUrl = resolveRelativeUrl(playlistUrl, uri)
                    }
                }
                line.startsWith("#EXT-X-KEY:", ignoreCase = true) -> {
                    val method = Regex("METHOD=([^,\\s]+)").find(line)?.groupValues?.getOrNull(1).orEmpty()
                    if (method.equals("AES-128", ignoreCase = true)) {
                        val uri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.getOrNull(1)
                        currentKeyUri = uri?.let { resolveRelativeUrl(playlistUrl, it) }
                        val ivHex = Regex("IV=0x([0-9a-fA-F]+)").find(line)?.groupValues?.getOrNull(1)
                        currentExplicitIv = ivHex?.let { hexToBytes16(it) }
                    } else if (method.equals("NONE", ignoreCase = true)) {
                        currentKeyUri = null
                        currentExplicitIv = null
                    }
                }
                !line.startsWith("#") -> {
                    val seqNum = mediaSequence + segIndex
                    val iv = currentExplicitIv ?: sequenceToIv16(seqNum)
                    segments += HlsSegment(
                        url = resolveRelativeUrl(playlistUrl, line),
                        keyUri = currentKeyUri,
                        ivBytes = iv
                    )
                    segIndex++
                }
            }
        }
        return ParsedHlsMedia(initMapUrl = initMapUrl, segments = segments)
    }

    private fun resolveRelativeUrl(baseUrl: String, relative: String): String {
        if (relative.startsWith("http://", true) || relative.startsWith("https://", true)) return relative
        return runCatching { URI(baseUrl).resolve(relative).toString() }.getOrDefault(relative)
    }

    private fun decryptAes128Cbc(data: ByteArray, key: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(data)
    }

    private fun hexToBytes16(hex: String): ByteArray {
        val padded = hex.padStart(32, '0').takeLast(32)
        return ByteArray(16) { idx ->
            padded.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
    }

    private fun sequenceToIv16(seq: Long): ByteArray {
        val out = ByteArray(16)
        for (i in 0 until 8) {
            out[15 - i] = ((seq ushr (i * 8)) and 0xFF).toByte()
        }
        return out
    }

    private fun readChunkCheckpoint(file: File): ChunkCheckpoint? = runCatching {
        if (!file.exists()) return null
        json.decodeFromString(ChunkCheckpoint.serializer(), file.readText())
    }.getOrNull()

    private fun writeChunkCheckpoint(
        file: File,
        totalBytes: Long,
        starts: LongArray,
        ends: LongArray,
        progress: AtomicLongArray
    ) {
        runCatching {
            val states = starts.indices.map { idx ->
                ChunkState(start = starts[idx], end = ends[idx], downloaded = progress.get(idx))
            }
            file.writeText(json.encodeToString(ChunkCheckpoint.serializer(), ChunkCheckpoint(totalBytes, states)))
        }
    }

    private fun loadPersistedIndex() {
        val loaded = synchronized(indexLock) {
            runCatching {
                if (!indexFile.exists()) return@runCatching emptyList()
                json.decodeFromString(ListSerializer(DownloadTask.serializer()), indexFile.readText())
            }.getOrDefault(emptyList())
        }
        val normalized = loaded.map { task ->
            when {
                // Auto-resume downloads interrupted by app close/process kill!
                task.status == DownloadStatus.DOWNLOADING -> task.copy(
                    status = DownloadStatus.QUEUED,
                    speedBytesPerSec = 0L,
                    activeThreads = 0,
                    errorMessage = null
                )
                task.status == DownloadStatus.COMPLETED -> {
                    val f = File(task.localFilePath)
                    val isMusic = task.providerId == MUSIC_PROVIDER_ID
                    val minSize = if (isMusic) MIN_VALID_AUDIO_BYTES else MIN_VALID_VIDEO_BYTES
                    when {
                        !f.exists() -> task.copy(
                            status = DownloadStatus.FAILED,
                            errorMessage = "Offline file missing from storage"
                        )
                        f.length() < minSize || looksLikeErrorFile(f) -> task.copy(
                            status = DownloadStatus.FAILED,
                            errorMessage = "Incomplete or corrupted file — tap retry"
                        )
                        else -> task
                    }
                }
                else -> task
            }
        }
        _downloads.value = normalized
    }

    private fun persistIndexAsync() {
        scope.launch { persistIndex() }
    }

    private fun persistIndex() {
        synchronized(indexLock) {
            runCatching {
                val payload = json.encodeToString(ListSerializer(DownloadTask.serializer()), _downloads.value)
                val tmp = File(downloadsDir, "downloads_index.tmp")
                tmp.writeText(payload)
                if (!tmp.renameTo(indexFile)) {
                    tmp.copyTo(indexFile, overwrite = true)
                    tmp.delete()
                }
            }
        }
    }

    private fun updateTask(taskId: String, transform: (DownloadTask) -> DownloadTask) {
        var updatedTask: DownloadTask? = null
        _downloads.update { list ->
            list.map {
                if (it.id == taskId) {
                    transform(it).also { next -> updatedTask = next }
                } else it
            }
        }
        updatedTask?.let { task ->
            if (task.status == DownloadStatus.DOWNLOADING) {
                postProgressNotification(task)
            }
        }
    }

    private fun cleanupTempFiles(task: DownloadTask) {
        File("${task.localFilePath}.part").takeIf { it.exists() }?.delete()
        File("${task.localFilePath}.chunks.json").takeIf { it.exists() }?.delete()
        task.sidecarAudioPath?.takeIf { it.isNotBlank() }?.let { File(it).takeIf { f -> f.exists() }?.delete() }
        File(downloadsDir, "${task.id}_hls_tmp").takeIf { it.exists() }?.deleteRecursively()
        File(downloadsDir, "${task.id}_hls_audio_tmp").takeIf { it.exists() }?.deleteRecursively()
    }

    private fun inferFileExtension(source: StreamSource): String {
        val urlLower = source.url.lowercase(Locale.US)
        return when {
            source.format == StreamFormat.HLS || ".m3u8" in urlLower -> "ts"
            ".mkv" in urlLower -> "mkv"
            ".webm" in urlLower -> "webm"
            ".ts" in urlLower -> "ts"
            else -> "mp4"
        }
    }

    private fun buildSafeFileName(
        title: String,
        episode: Episode?,
        quality: String,
        language: String,
        idSuffix: String,
        ext: String
    ): String {
        val epTag = episode?.let { ep ->
            if (ep.season != null && ep.episodeNumber != null) "S${ep.season}E${ep.episodeNumber}"
            else if (ep.episodeNumber != null) "E${ep.episodeNumber}"
            else ep.name.take(18)
        }.orEmpty()
        val raw = listOf(title.take(40), epTag, quality, language, idSuffix)
            .filter { it.isNotBlank() }
            .joinToString("_")
        val safe = raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").replace(Regex("_+"), "_")
        return "$safe.$ext"
    }

    private fun createTurboExecutor(): ThreadPoolExecutor {
        val counter = AtomicInteger(0)
        return ThreadPoolExecutor(
            0,
            Int.MAX_VALUE,
            60L,
            TimeUnit.SECONDS,
            SynchronousQueue(),
            ThreadFactory { r ->
                Thread(r, "kestrel-turbo-dl-${counter.incrementAndGet()}").apply { isDaemon = true }
            }
        )
    }

    companion object {
        @Volatile
        internal var activeInstance: HighSpeedDownloadManager? = null

        const val DOWNLOAD_CHANNEL_ID = "kestrel_transfer_vault"
        const val MUSIC_PROVIDER_ID = "kestrel_music"
        const val DIRECT_MAX_CONNECTIONS = 12
        const val HLS_MAX_CONCURRENCY = 16
        const val IO_BUFFER_BYTES = 256 * 1024
        const val MIN_MULTITHREAD_BYTES = 4L * 1024 * 1024
        const val MIN_VALID_VIDEO_BYTES = 32L * 1024
        const val MIN_VALID_AUDIO_BYTES = 4L * 1024
        const val MAX_CHUNK_RETRIES = 6
    }
}

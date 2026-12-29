// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.pluginhost.torrent

import android.content.Context
import android.net.Uri
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.libtorrent4j.AlertListener
import org.libtorrent4j.Priority
import org.libtorrent4j.SessionManager
import org.libtorrent4j.SessionParams
import org.libtorrent4j.SettingsPack
import org.libtorrent4j.TorrentFlags
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo
import org.libtorrent4j.alerts.AddTorrentAlert
import org.libtorrent4j.alerts.Alert
import org.libtorrent4j.alerts.AlertType
import org.libtorrent4j.alerts.MetadataReceivedAlert
import org.libtorrent4j.alerts.PieceFinishedAlert
import org.libtorrent4j.swig.settings_pack
import org.libtorrent4j.swig.torrent_flags_t
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.ServerSocket
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min

data class TorrentPlaybackSession(
    val infoHash: String,
    val streamUrl: String,
    val fileName: String,
    val fileIndex: Int,
    val fileSize: Long,
    val pieceLength: Int,
    val firstPieceIndex: Int,
    val lastPieceIndex: Int
)

data class TorrentHealthSnapshot(
    val infoHash: String = "",
    val stateLabel: String = "Idle",
    val peers: Int = 0,
    val seeds: Int = 0,
    val downloadRateBytesPerSec: Long = 0L,
    val progressFraction: Float = 0f,
    val isReadyForPlayback: Boolean = false
)

/**
 * Built-in libtorrent4j + NanoHTTPD sequential BitTorrent streaming engine.
 * Converts any valid `magnet:?` URI or infoHash into a seekable HTTP/1.1
 * `206 Partial Content` localhost URL for Media3 playback with sliding piece
 * deadlines (eliminating freezes after the initial prebuffer window).
 */
@Singleton
class KestrelTorrentStreamingEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "KestrelTorrentEngine"
        private const val PREBUFFER_PIECES = 4
        private const val LOOKAHEAD_PIECES = 8
        private const val READ_WAIT_TIMEOUT_MS = 20_000L
        private val VIDEO_EXTENSIONS = setOf(
            "mkv", "mp4", "m4v", "webm", "mov", "avi", "ts", "m2ts", "flv"
        )
        private val PUBLIC_TRACKERS = listOf(
            "udp://tracker.opentrackr.org:1337/announce",
            "udp://open.stealth.si:80/announce",
            "udp://tracker.torrent.eu.org:451/announce",
            "udp://tracker.bittor.pw:1337/announce",
            "udp://public.popcorn-tracker.org:6969/announce",
            "udp://tracker.dler.org:6969/announce",
            "udp://exodus.desync.com:6969/announce",
            "https://tracker.tamersunion.org:443/announce"
        )
    }

    private val cacheRoot = File(context.cacheDir, "kestrel_torrent_cache").apply { mkdirs() }
    @Volatile private var sessionStarted = false
    private val sessionManager by lazy { SessionManager() }

    private val activeHandles = ConcurrentHashMap<String, TorrentHandle>()
    private val metadataWaiters = ConcurrentHashMap<String, CompletableDeferred<TorrentInfo>>()
    private val pieceWaiters = ConcurrentHashMap<String, ConcurrentHashMap<Int, CompletableDeferred<Unit>>>()

    private val _health = MutableStateFlow(TorrentHealthSnapshot())
    val health: StateFlow<TorrentHealthSnapshot> = _health.asStateFlow()

    private var proxyServer: LocalTorrentHttpServer? = null
    @Volatile private var proxyPort: Int = 0

    @Synchronized
    fun ensureStarted() {
        if (sessionStarted) return
        val pack = SettingsPack()
        pack.setBoolean(settings_pack.bool_types.enable_dht.swigValue(), true)
        pack.setBoolean(settings_pack.bool_types.enable_lsd.swigValue(), true)
        pack.setBoolean(settings_pack.bool_types.enable_upnp.swigValue(), true)
        pack.setBoolean(settings_pack.bool_types.enable_natpmp.swigValue(), true)
        pack.setInteger(settings_pack.int_types.connections_limit.swigValue(), 220)
        pack.setInteger(settings_pack.int_types.download_rate_limit.swigValue(), 0)
        pack.setInteger(settings_pack.int_types.upload_rate_limit.swigValue(), 512 * 1024)
        pack.setInteger(settings_pack.int_types.active_downloads.swigValue(), 4)
        pack.setInteger(settings_pack.int_types.alert_queue_size.swigValue(), 5000)

        sessionManager.addListener(object : AlertListener {
            override fun types(): IntArray = intArrayOf(
                AlertType.ADD_TORRENT.swig(),
                AlertType.METADATA_RECEIVED.swig(),
                AlertType.PIECE_FINISHED.swig()
            )

            override fun alert(alert: Alert<*>) {
                when (alert) {
                    is AddTorrentAlert -> {
                        val handle = alert.handle()
                        if (handle != null && handle.isValid) {
                            val hash = handle.infoHash().toHex().lowercase(Locale.US)
                            activeHandles[hash] = handle
                            handle.setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)
                            handle.torrentFile()?.let { info ->
                                metadataWaiters[hash]?.complete(info)
                            }
                        }
                    }

                    is MetadataReceivedAlert -> {
                        val handle = alert.handle()
                        if (handle != null && handle.isValid) {
                            val hash = handle.infoHash().toHex().lowercase(Locale.US)
                            handle.torrentFile()?.let { info ->
                                metadataWaiters[hash]?.complete(info)
                            }
                        }
                    }

                    is PieceFinishedAlert -> {
                        val handle = alert.handle()
                        if (handle != null && handle.isValid) {
                            val hash = handle.infoHash().toHex().lowercase(Locale.US)
                            val piece = alert.pieceIndex()
                            pieceWaiters[hash]?.remove(piece)?.complete(Unit)
                            updateHealthSnapshot(handle, hash)
                        }
                    }
                }
            }
        })

        sessionManager.start(SessionParams(pack))
        val port = findFreePort()
        proxyPort = port
        proxyServer = LocalTorrentHttpServer(port).apply {
            start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
        }
        sessionStarted = true
        Log.i(TAG, "libtorrent4j + NanoHTTPD sequential engine started on 127.0.0.1:$port")
    }

    suspend fun prepareSequentialStream(
        magnetOrHash: String,
        requestedFileIdx: Int? = null,
        extraTrackers: List<String> = emptyList(),
        metadataTimeoutMs: Long = 25_000L
    ): TorrentPlaybackSession = withContext(Dispatchers.IO) {
        ensureStarted()

        val magnet = normalizeMagnetUri(magnetOrHash, requestedFileIdx, extraTrackers)
        val infoHash = extractInfoHash(magnet)
            ?: throw IllegalArgumentException("Invalid magnet/infoHash: $magnetOrHash")

        val saveDir = File(cacheRoot, infoHash).apply { mkdirs() }
        val waiter = metadataWaiters.getOrPut(infoHash) { CompletableDeferred() }

        val existingHandle = activeHandles[infoHash]
        val torrentInfo: TorrentInfo = if (existingHandle != null && existingHandle.isValid && existingHandle.torrentFile() != null) {
            existingHandle.torrentFile()!!
        } else {
            sessionManager.download(magnet, saveDir, torrent_flags_t())
            withTimeoutOrNull(metadataTimeoutMs) { waiter.await() }
                ?: run {
                    metadataWaiters.remove(infoHash, waiter)
                    throw IOException("Timed out fetching torrent metadata for $infoHash (check peers/DHT).")
                }
        }

        val handle = activeHandles[infoHash]
            ?: throw IOException("Torrent handle lost for $infoHash")

        val chosenFileIndex = selectTargetFileIndex(torrentInfo, requestedFileIdx)
        val fileStorage = torrentInfo.files()
        val fileName = fileStorage.fileName(chosenFileIndex)
        val filePathRelative = fileStorage.filePath(chosenFileIndex)
        val fileOffset = fileStorage.fileOffset(chosenFileIndex)
        val fileSize = fileStorage.fileSize(chosenFileIndex)
        val pieceLength = torrentInfo.pieceLength()
        val totalPieces = torrentInfo.numPieces()

        val firstPiece = (fileOffset / pieceLength).toInt().coerceIn(0, max(0, totalPieces - 1))
        val lastPiece = ((fileOffset + max(0L, fileSize - 1L)) / pieceLength).toInt()
            .coerceIn(firstPiece, max(0, totalPieces - 1))

        val filePriorities = Array(fileStorage.numFiles()) { idx ->
            if (idx == chosenFileIndex) Priority.TOP_PRIORITY else Priority.IGNORE
        }
        handle.prioritizeFiles(filePriorities)
        handle.setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)

        prioritizeSlidingWindow(handle, firstPiece, lastPiece, firstPiece)
        // Also fetch trailing pieces for MP4/MKV moov/cue index atoms.
        val tailStart = max(firstPiece, lastPiece - 2)
        for (p in tailStart..lastPiece) {
            handle.piecePriority(p, Priority.TOP_PRIORITY)
            handle.setPieceDeadline(p, 250)
        }

        handle.resume()
        waitForPieceRange(handle, infoHash, firstPiece, min(lastPiece, firstPiece + 1), 15_000L)
        updateHealthSnapshot(handle, infoHash)

        val encodedName = Uri.encode(fileName)
        val streamUrl = "http://127.0.0.1:$proxyPort/stream/$infoHash/$chosenFileIndex/$encodedName"

        TorrentPlaybackSession(
            infoHash = infoHash,
            streamUrl = streamUrl,
            fileName = File(filePathRelative).name,
            fileIndex = chosenFileIndex,
            fileSize = fileSize,
            pieceLength = pieceLength,
            firstPieceIndex = firstPiece,
            lastPieceIndex = lastPiece
        )
    }

    fun stopTorrent(infoHash: String, removeData: Boolean = false) {
        val norm = infoHash.lowercase(Locale.US)
        activeHandles.remove(norm)?.let { handle ->
            if (handle.isValid) {
                sessionManager.remove(handle)
            }
        }
        metadataWaiters.remove(norm)?.cancel()
        pieceWaiters.remove(norm)?.values?.forEach { it.cancel() }
        if (removeData) {
            File(cacheRoot, norm).deleteRecursively()
        }
    }

    fun shutdown() {
        runCatching { proxyServer?.stop() }
        proxyServer = null
        if (sessionStarted) {
            runCatching { sessionManager.stop() }
            sessionStarted = false
        }
        activeHandles.clear()
        metadataWaiters.values.forEach { it.cancel() }
        metadataWaiters.clear()
        pieceWaiters.values.forEach { map -> map.values.forEach { it.cancel() } }
        pieceWaiters.clear()
    }

    private fun prioritizeSlidingWindow(
        handle: TorrentHandle,
        currentPiece: Int,
        lastPiece: Int,
        minFloorPiece: Int
    ) {
        val end = min(lastPiece, currentPiece + LOOKAHEAD_PIECES)
        for (p in max(minFloorPiece, currentPiece)..end) {
            val priority = if (p <= currentPiece + PREBUFFER_PIECES) Priority.TOP_PRIORITY else Priority.SIX
            handle.piecePriority(p, priority)
            handle.setPieceDeadline(p, 80 + (p - currentPiece) * 60)
        }
    }

    private suspend fun waitForPieceRange(
        handle: TorrentHandle,
        infoHash: String,
        startPiece: Int,
        endPiece: Int,
        timeoutMs: Long
    ): Boolean {
        val map = pieceWaiters.getOrPut(infoHash) { ConcurrentHashMap() }
        val startMs = System.currentTimeMillis()
        for (piece in startPiece..endPiece) {
            if (handle.havePiece(piece)) continue
            val deferred = map.getOrPut(piece) { CompletableDeferred() }
            val remaining = timeoutMs - (System.currentTimeMillis() - startMs)
            if (remaining <= 0L) return false
            handle.piecePriority(piece, Priority.TOP_PRIORITY)
            handle.setPieceDeadline(piece, 50)
            val completed = withTimeoutOrNull(remaining) { deferred.await() }
            if (completed == null && !handle.havePiece(piece)) {
                map.remove(piece, deferred)
                return false
            }
        }
        return true
    }

    private fun blockingWaitForPiece(handle: TorrentHandle, infoHash: String, piece: Int, lastFilePiece: Int): Boolean {
        if (!handle.isValid) return false
        if (handle.havePiece(piece)) {
            prioritizeSlidingWindow(handle, piece + 1, lastFilePiece, piece + 1)
            return true
        }
        prioritizeSlidingWindow(handle, piece, lastFilePiece, piece)
        val map = pieceWaiters.getOrPut(infoHash) { ConcurrentHashMap() }
        val deferred = map.getOrPut(piece) { CompletableDeferred() }
        if (handle.havePiece(piece)) {
            map.remove(piece, deferred)
            return true
        }
        val ok = runBlocking {
            withTimeoutOrNull(READ_WAIT_TIMEOUT_MS) { deferred.await() } != null
        }
        val hasIt = handle.isValid && handle.havePiece(piece)
        if (!ok && !hasIt) {
            map.remove(piece, deferred)
        }
        return hasIt
    }

    private fun updateHealthSnapshot(handle: TorrentHandle, hash: String) {
        if (!handle.isValid) return
        val status = handle.status()
        _health.value = TorrentHealthSnapshot(
            infoHash = hash,
            stateLabel = status.state().name,
            peers = status.numPeers(),
            seeds = status.numSeeds(),
            downloadRateBytesPerSec = status.downloadPayloadRate().toLong(),
            progressFraction = status.progress().coerceIn(0f, 1f),
            isReadyForPlayback = status.progress() > 0.01f || status.numPeers() > 0
        )
    }

    private fun selectTargetFileIndex(info: TorrentInfo, requestedIdx: Int?): Int {
        val fs = info.files()
        val count = fs.numFiles()
        if (count <= 0) throw IOException("Torrent contains no files.")
        if (requestedIdx != null && requestedIdx in 0 until count) {
            return requestedIdx
        }
        var bestIdx = 0
        var bestSize = -1L
        for (i in 0 until count) {
            val name = fs.fileName(i)
            val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
            val size = fs.fileSize(i)
            if (ext in VIDEO_EXTENSIONS && size > bestSize) {
                bestSize = size
                bestIdx = i
            }
        }
        if (bestSize <= 0L) {
            for (i in 0 until count) {
                val size = fs.fileSize(i)
                if (size > bestSize) {
                    bestSize = size
                    bestIdx = i
                }
            }
        }
        return bestIdx
    }

    private fun normalizeMagnetUri(
        input: String,
        fileIdx: Int?,
        extraTrackers: List<String>
    ): String {
        val trimmed = input.trim()
        val base = if (trimmed.startsWith("magnet:", ignoreCase = true)) {
            trimmed
        } else {
            val cleanHash = trimmed.lowercase(Locale.US).replace(Regex("[^a-f0-9]"), "")
            require(cleanHash.length == 40 || cleanHash.length == 32) {
                "Invalid infoHash length (${cleanHash.length})."
            }
            "magnet:?xt=urn:btih:$cleanHash"
        }
        val sb = StringBuilder(base)
        val existingLower = base.lowercase(Locale.US)
        if (fileIdx != null && "&so=" !in existingLower && "?so=" !in existingLower) {
            sb.append("&so=").append(fileIdx)
        }
        (PUBLIC_TRACKERS + extraTrackers)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .forEach { tracker ->
                val encoded = URLEncoder.encode(tracker, "UTF-8")
                if (!existingLower.contains(tracker.lowercase(Locale.US)) &&
                    !existingLower.contains(encoded.lowercase(Locale.US))
                ) {
                    sb.append("&tr=").append(encoded)
                }
            }
        return sb.toString()
    }

    private fun extractInfoHash(magnet: String): String? {
        val match = Regex("""urn:btih:([A-Za-z0-9]{32,40})""", RegexOption.IGNORE_CASE).find(magnet)
        return match?.groupValues?.getOrNull(1)?.lowercase(Locale.US)
    }

    private fun findFreePort(): Int = ServerSocket(0).use { it.localPort }

    private fun mimeForFileName(name: String): String = when (name.substringAfterLast('.', "").lowercase(Locale.US)) {
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "avi" -> "video/x-msvideo"
        "ts", "m2ts" -> "video/mp2t"
        else -> "application/octet-stream"
    }

    private inner class LocalTorrentHttpServer(port: Int) : NanoHTTPD("127.0.0.1", port) {
        override fun serve(session: IHTTPSession): Response {
            val segments = session.uri.trim('/').split('/')
            if (segments.size < 3 || segments[0] != "stream") {
                return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found")
            }
            val infoHash = segments[1].lowercase(Locale.US)
            val fileIndex = segments[2].toIntOrNull()
                ?: return newFixedLengthResponse(Response.Status.BAD_REQUEST, MIME_PLAINTEXT, "Invalid file index")
            val handle = activeHandles[infoHash]
                ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Torrent inactive")
            val info = handle.torrentFile()
                ?: return newFixedLengthResponse(Response.Status.SERVICE_UNAVAILABLE, MIME_PLAINTEXT, "Metadata unavailable")
            val fs = info.files()
            if (fileIndex !in 0 until fs.numFiles()) {
                return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "File index out of range")
            }

            val fileSize = fs.fileSize(fileIndex)
            val fileOffset = fs.fileOffset(fileIndex)
            val pieceLength = info.pieceLength()
            val lastFilePiece = ((fileOffset + max(0L, fileSize - 1L)) / pieceLength).toInt()
                .coerceIn(0, max(0, info.numPieces() - 1))
            val mime = mimeForFileName(fs.fileName(fileIndex))
            val diskFile = File(File(cacheRoot, infoHash), fs.filePath(fileIndex))

            if (session.method == Method.HEAD) {
                return newFixedLengthResponse(Response.Status.OK, mime, "").apply {
                    addHeader("Accept-Ranges", "bytes")
                    addHeader("Content-Length", fileSize.toString())
                }
            }

            val rangeHeader = session.headers["range"] ?: session.headers["Range"]
            var start = 0L
            var end = (fileSize - 1L).coerceAtLeast(0L)
            var isPartial = false
            if (!rangeHeader.isNullOrBlank() && rangeHeader.startsWith("bytes=")) {
                isPartial = true
                val spec = rangeHeader.removePrefix("bytes=").substringBefore(',').trim()
                val dash = spec.indexOf('-')
                if (dash >= 0) {
                    val sPart = spec.substring(0, dash).trim()
                    val ePart = spec.substring(dash + 1).trim()
                    if (sPart.isNotEmpty()) {
                        start = sPart.toLongOrNull() ?: 0L
                    }
                    if (ePart.isNotEmpty()) {
                        end = ePart.toLongOrNull() ?: end
                    } else if (sPart.isEmpty()) {
                        val suffix = ePart.toLongOrNull() ?: 0L
                        start = max(0L, fileSize - suffix)
                    }
                }
            }
            if (start >= fileSize || start < 0L || end < start) {
                return newFixedLengthResponse(
                    Response.Status.RANGE_NOT_SATISFIABLE,
                    MIME_PLAINTEXT,
                    "Requested range not satisfiable"
                ).apply {
                    addHeader("Content-Range", "bytes */$fileSize")
                }
            }
            end = min(end, fileSize - 1L)
            val contentLength = end - start + 1L

            val stream = TorrentPieceInputStream(
                handle = handle,
                infoHash = infoHash,
                file = diskFile,
                fileOffsetInTorrent = fileOffset,
                pieceLength = pieceLength,
                lastFilePiece = lastFilePiece,
                startOffset = start,
                totalBytes = contentLength
            )
            val status = if (isPartial) Response.Status.PARTIAL_CONTENT else Response.Status.OK
            return newFixedLengthResponse(status, mime, stream, contentLength).apply {
                addHeader("Accept-Ranges", "bytes")
                addHeader("Content-Length", contentLength.toString())
                if (isPartial) {
                    addHeader("Content-Range", "bytes $start-$end/$fileSize")
                }
            }
        }
    }

    private inner class TorrentPieceInputStream(
        private val handle: TorrentHandle,
        private val infoHash: String,
        private val file: File,
        private val fileOffsetInTorrent: Long,
        private val pieceLength: Int,
        private val lastFilePiece: Int,
        startOffset: Long,
        private val totalBytes: Long
    ) : InputStream() {
        private var currentPos: Long = startOffset
        private var remaining: Long = totalBytes
        private var raf: RandomAccessFile? = null
        private var closed = false

        override fun read(): Int {
            val single = ByteArray(1)
            val n = read(single, 0, 1)
            return if (n <= 0) -1 else single[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (closed || remaining <= 0L || len <= 0) return -1
            val absOffset = fileOffsetInTorrent + currentPos
            val pieceIndex = (absOffset / pieceLength).toInt()
            if (!blockingWaitForPiece(handle, infoHash, pieceIndex, lastFilePiece)) {
                throw IOException("Timed out waiting for torrent piece #$pieceIndex")
            }
            val reader = raf ?: run {
                if (!file.exists()) {
                    throw IOException("Torrent cache file missing for $infoHash")
                }
                RandomAccessFile(file, "r").also { raf = it }
            }
            val toRead = min(len.toLong(), remaining).toInt()
            reader.seek(currentPos)
            val bytesRead = reader.read(b, off, toRead)
            if (bytesRead <= 0) return -1
            currentPos += bytesRead
            remaining -= bytesRead
            return bytesRead
        }

        override fun close() {
            closed = true
            runCatching { raf?.close() }
            raf = null
        }
    }
}

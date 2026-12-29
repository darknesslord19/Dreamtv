// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.kestrel.core.network.KestrelHeaderSanitizer
import com.kestrel.core.preferences.AudioOutputDriver
import com.kestrel.core.preferences.HardwareDecodeMode
import com.kestrel.core.preferences.InternalPlayerEngine
import com.kestrel.core.preferences.InternalPlayerEngineStore
import com.kestrel.core.preferences.KestrelExternalApps
import com.kestrel.core.preferences.KestrelStudioConfigStore
import com.kestrel.domain.model.StreamSource
import com.kestrel.domain.model.TvDecoderPriority
import java.io.File
import java.util.Locale

enum class DecoderCompatMode {
    STANDARD,
    SOFTWARE_HEVC_FALLBACK,
    RELAXED_CAPABILITIES
}

@OptIn(UnstableApi::class)
object KestrelDecoderCompat {

    fun buildRenderersFactory(
        context: Context,
        mode: DecoderCompatMode,
        tvPriority: TvDecoderPriority = TvDecoderPriority.DEVICE_DEFAULT,
        forceAsyncQueueing: Boolean = false,
        audioProcessors: Array<AudioProcessor> = emptyArray(),
        forceBackupFfmpeg: Boolean = false
    ): DefaultRenderersFactory {
        val cinemaConfig = KestrelStudioConfigStore.get(context).cinemaConfig.value
        val activeEngine = InternalPlayerEngineStore.get(context).engine.value
        val useBackupFfmpeg = forceBackupFfmpeg || activeEngine == InternalPlayerEngine.BACKUP_FFMPEG
        val directives = cinemaConfig.parseDirectives()

        val resolvedPriority = when {
            useBackupFfmpeg -> tvPriority
            cinemaConfig.decodeStrategy == HardwareDecodeMode.HYBRID_PLUS -> tvPriority
            cinemaConfig.decodeStrategy == HardwareDecodeMode.HARDWARE_STRICT -> TvDecoderPriority.HARDWARE_FIRST
            else -> TvDecoderPriority.SOFTWARE_FALLBACK
        }
        val resolvedMode = if (cinemaConfig.decodeStrategy == HardwareDecodeMode.SOFTWARE_SAFE) {
            DecoderCompatMode.SOFTWARE_HEVC_FALLBACK
        } else {
            mode
        }
        val selector = buildMediaCodecSelector(mode = resolvedMode, tvPriority = resolvedPriority)

        // Only enable float PCM output when the user explicitly requests `float-audio=true`.
        // Forcing float output or AudioTrack playbackParams on standard routes breaks audio on
        // several MediaTek/Exynos/Snapdragon OEM HALs (silent playback even at 100% volume).
        val floatAudioDirective = directives["float-audio"]?.equals("true", ignoreCase = true) == true
        val joiningTimeMs = directives["joining-time-ms"]?.toLongOrNull()?.coerceIn(1_000L, 15_000L) ?: 5_000L
        val disableHwFallback = !useBackupFfmpeg && directives["strict-hw-only"]?.equals("true", ignoreCase = true) == true
        val asyncQueueingDirective = directives["async-queueing"]?.equals("true", ignoreCase = true)
        // Disabled by default even in HYBRID_PLUS (HW+): MediaCodec async queueing causes black
        // video frames with working audio on several Android 12-15 SoCs (MediaTek/Exynos/Snapdragon).
        // Users can still explicitly opt in via cinema directive `async-queueing=true`.
        val useAsyncQueueing = if (useBackupFfmpeg) false else (asyncQueueingDirective ?: forceAsyncQueueing)
        val preferFfmpeg = useBackupFfmpeg ||
            resolvedMode == DecoderCompatMode.SOFTWARE_HEVC_FALLBACK ||
            resolvedMode == DecoderCompatMode.RELAXED_CAPABILITIES ||
            (directives["ffmpeg-prefer"]?.equals("true", ignoreCase = true)
                ?: (cinemaConfig.decodeStrategy == HardwareDecodeMode.SOFTWARE_SAFE))

        val factory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                ctx: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                val builder = DefaultAudioSink.Builder(ctx)
                    .setEnableFloatOutput(if (floatAudioDirective) true else enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(
                        when {
                            cinemaConfig.audioOutputRoute == AudioOutputDriver.LOW_LATENCY_OPENSL -> true
                            else -> enableAudioTrackPlaybackParams
                        }
                    )
                if (audioProcessors.isNotEmpty()) {
                    builder.setAudioProcessors(audioProcessors)
                }
                return builder.build()
            }
        }

        val extMode = if (preferFfmpeg) {
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
        } else {
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
        }

        return factory
            .setExtensionRendererMode(extMode)
            .setEnableDecoderFallback(!disableHwFallback)
            .setMediaCodecSelector(selector)
            .setAllowedVideoJoiningTimeMs(joiningTimeMs)
            .apply {
                if (useAsyncQueueing && resolvedMode == DecoderCompatMode.STANDARD && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    forceEnableMediaCodecAsynchronousQueueing()
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    forceDisableMediaCodecAsynchronousQueueing()
                }
            }
    }

    fun buildMediaCodecSelector(
        mode: DecoderCompatMode,
        tvPriority: TvDecoderPriority = TvDecoderPriority.DEVICE_DEFAULT
    ): MediaCodecSelector {
        return when (mode) {
            DecoderCompatMode.STANDARD -> when (tvPriority) {
                TvDecoderPriority.DEVICE_DEFAULT -> MediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
                    val codecs = MediaCodecSelector.DEFAULT.getDecoderInfos(
                        mimeType,
                        requiresSecure,
                        requiresTunneling
                    )
                    if (!MimeTypes.isVideo(mimeType)) {
                        codecs
                    } else if (mimeType.equals(MimeTypes.VIDEO_DOLBY_VISION, ignoreCase = true) &&
                        codecs.none { it.name.contains("dolby", ignoreCase = true) || it.name.contains("dovi", ignoreCase = true) }
                    ) {
                        val hevc = MediaCodecSelector.DEFAULT.getDecoderInfos(
                            MimeTypes.VIDEO_H265,
                            requiresSecure,
                            requiresTunneling
                        )
                        sortHardwareFirst((codecs + hevc).distinctBy { it.name })
                    } else {
                        sortHardwareFirst(codecs)
                    }
                }
                TvDecoderPriority.HARDWARE_FIRST -> MediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
                    val codecs = MediaCodecSelector.DEFAULT.getDecoderInfos(
                        mimeType,
                        requiresSecure,
                        requiresTunneling
                    )
                    if (!MimeTypes.isVideo(mimeType)) {
                        codecs
                    } else {
                        sortHardwareFirst(codecs)
                    }
                }
                TvDecoderPriority.SOFTWARE_FALLBACK -> MediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
                    val codecs = MediaCodecSelector.DEFAULT.getDecoderInfos(
                        mimeType,
                        requiresSecure,
                        requiresTunneling
                    )
                    sortSoftwareFirst(codecs)
                }
            }
            DecoderCompatMode.SOFTWARE_HEVC_FALLBACK -> MediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
                val direct = MediaCodecSelector.DEFAULT.getDecoderInfos(
                    mimeType,
                    requiresSecure,
                    requiresTunneling
                )
                if (!MimeTypes.isVideo(mimeType)) {
                    return@MediaCodecSelector direct
                }
                val expanded = if (mimeType.equals(MimeTypes.VIDEO_DOLBY_VISION, ignoreCase = true)) {
                    (direct + MediaCodecSelector.DEFAULT.getDecoderInfos(
                        MimeTypes.VIDEO_H265,
                        requiresSecure,
                        requiresTunneling
                    )).distinctBy { it.name }
                } else {
                    direct
                }
                // Keep HW AVC first unless caller escalated to RELAXED_CAPABILITIES (which tries SW/FFmpeg for Hi10p).
                if (mimeType.equals(MimeTypes.VIDEO_H264, ignoreCase = true)) {
                    return@MediaCodecSelector sortHardwareFirst(expanded)
                }
                sortSoftwareFirst(expanded)
            }
            DecoderCompatMode.RELAXED_CAPABILITIES -> MediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
                val direct = MediaCodecSelector.DEFAULT.getDecoderInfos(
                    mimeType,
                    false,
                    false
                )
                if (!MimeTypes.isVideo(mimeType)) {
                    return@MediaCodecSelector direct
                }
                val expanded = when {
                    mimeType.equals(MimeTypes.VIDEO_DOLBY_VISION, ignoreCase = true) -> {
                        (direct + MediaCodecSelector.DEFAULT.getDecoderInfos(MimeTypes.VIDEO_H265, false, false))
                            .distinctBy { it.name }
                    }
                    else -> direct
                }
                val softwareOnly = expanded.filter { isSoftwareCodec(it) }
                if (softwareOnly.isNotEmpty()) {
                    softwareOnly + expanded.filterNot { isSoftwareCodec(it) }
                } else {
                    expanded
                }
            }
        }
    }

    private fun sortHardwareFirst(codecs: List<MediaCodecInfo>): List<MediaCodecInfo> =
        runCatching {
            codecs.sortedWith(
                compareBy<MediaCodecInfo>(
                    { it.softwareOnly },
                    { !it.hardwareAccelerated },
                    { isSoftwareCodec(it) }
                )
            )
        }.getOrDefault(codecs)

    private fun sortSoftwareFirst(codecs: List<MediaCodecInfo>): List<MediaCodecInfo> =
        runCatching {
            codecs.sortedWith(
                compareBy<MediaCodecInfo>(
                    { !isSoftwareCodec(it) },
                    { !it.softwareOnly },
                    { it.hardwareAccelerated }
                )
            )
        }.getOrDefault(codecs)

    private fun isSoftwareCodec(info: MediaCodecInfo): Boolean {
        if (info.softwareOnly) return true
        val lower = info.name.lowercase(Locale.US)
        return lower.startsWith("c2.android.") ||
            lower.startsWith("omx.google.") ||
            lower.contains(".sw.") ||
            lower.contains("ffmpeg")
    }

    fun isCapabilitiesOrDecoderError(error: PlaybackException): Boolean {
        val codeName = error.errorCodeName
        if (codeName == "ERROR_CODE_DECODER_INIT_FAILED" ||
            codeName == "ERROR_CODE_DECODER_QUERY_FAILED" ||
            codeName == "ERROR_CODE_DECODING_FAILED" ||
            codeName == "ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES" ||
            codeName == "ERROR_CODE_DECODING_FORMAT_UNSUPPORTED"
        ) {
            return true
        }
        var cur: Throwable? = error
        var depth = 0
        while (cur != null && depth < 6) {
            val msg = (cur.message ?: "") + " " + cur.javaClass.simpleName
            if (msg.contains("NO_EXCEEDS_CAPABILITIES", ignoreCase = true) ||
                msg.contains("ExceedsCapabilities", ignoreCase = true) ||
                msg.contains("MediaCodecVideoRenderer", ignoreCase = true) ||
                msg.contains("DecoderInitializationException", ignoreCase = true)
            ) {
                return true
            }
            cur = cur.cause
            depth++
        }
        return false
    }

    fun isLocalSource(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        return trimmed.startsWith("/") ||
            trimmed.startsWith("file:", ignoreCase = true) ||
            trimmed.startsWith("content:", ignoreCase = true)
    }

    fun isPlayableMediaUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return false
        if (trimmed.startsWith("magnet:", ignoreCase = true)) return false
        if (isLocalSource(trimmed)) return true
        val lower = trimmed.lowercase(java.util.Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        val host = runCatching { Uri.parse(trimmed.replace(" ", "%20")).host }.getOrNull()
        return !host.isNullOrBlank()
    }

    fun normalizePlaybackUri(rawUrl: String): Uri {
        val trimmed = rawUrl.trim()
        return when {
            trimmed.startsWith("/") -> Uri.fromFile(File(trimmed))
            trimmed.startsWith("file://", ignoreCase = true) -> {
                val path = runCatching { Uri.parse(trimmed).path }.getOrNull()
                if (!path.isNullOrBlank()) {
                    Uri.fromFile(File(path))
                } else {
                    Uri.parse(trimmed)
                }
            }
            trimmed.startsWith("content://", ignoreCase = true) -> Uri.parse(trimmed)
            else -> {
                val sanitized = trimmed
                    .replace(" ", "%20")
                    .replace("|", "%7C")
                    .replace("\\", "/")
                val parsed = Uri.parse(sanitized)
                if (parsed.scheme.isNullOrBlank() && sanitized.startsWith("//")) {
                    Uri.parse("https:$sanitized")
                } else {
                    parsed
                }
            }
        }
    }

    data class ExternalPlayerApp(
        val packageName: String,
        val label: String
    )

    fun queryInstalledExternalPlayers(context: Context): List<ExternalPlayerApp> =
        KestrelExternalApps.queryInstalledVideoPlayers(context).map {
            ExternalPlayerApp(packageName = it.packageName, label = it.label)
        }

    fun openExternalPlayer(
        context: Context,
        source: StreamSource,
        title: String,
        preferredPackage: String? = null,
        resumePositionMs: Long = 0L
    ): Boolean {
        val raw = source.url.trim()
        val mime = if (raw.endsWith(".m4a", true) || raw.endsWith(".mp3", true) || raw.endsWith(".opus", true)) {
            "audio/*"
        } else {
            "video/*"
        }
        val uri: Uri = if (isLocalSource(raw)) {
            val file = if (raw.startsWith("file://", true)) {
                File(normalizePlaybackUri(raw).path ?: raw.removePrefix("file://"))
            } else {
                File(raw)
            }
            runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }.getOrElse {
                normalizePlaybackUri(raw)
            }
        } else {
            Uri.parse(raw)
        }
        val cleanHeaders = KestrelHeaderSanitizer.sanitizeMap(source.headers)
        source.referer?.takeIf { it.isNotBlank() }?.let { ref ->
            val cleanRef = KestrelHeaderSanitizer.sanitizeValue(ref)
            if (cleanRef.isNotBlank() && cleanHeaders.keys.none { it.equals("referer", ignoreCase = true) }) {
                cleanHeaders["Referer"] = cleanRef
            }
        }
        val headerArray = cleanHeaders.flatMap { (k, v) -> listOf(k, v) }.toTypedArray()

        val targetPkg = preferredPackage?.trim()?.takeIf { it.isNotBlank() }
            ?: KestrelStudioConfigStore.get(context).cinemaConfig.value.preferredExternalPlayerPackage
                .trim().takeIf { it.isNotBlank() }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra("title", title)
            if (resumePositionMs > 0L) {
                putExtra("position", resumePositionMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                putExtra("from_start", false)
            }
            if (headerArray.isNotEmpty()) {
                putExtra("headers", headerArray)
                val ref = cleanHeaders.entries.firstOrNull { it.key.equals("referer", true) }?.value
                val ua = cleanHeaders.entries.firstOrNull { it.key.equals("user-agent", true) }?.value
                if (!ref.isNullOrBlank()) putExtra("referer", ref)
                if (!ua.isNullOrBlank()) putExtra("user_agent", ua)
            }
        }

        if (!targetPkg.isNullOrBlank()) {
            val directIntent = Intent(intent).setPackage(targetPkg)
            val launchedDirect = runCatching {
                context.startActivity(directIntent)
                true
            }.getOrDefault(false)
            if (launchedDirect) return true
        }

        return runCatching {
            val chooser = Intent.createChooser(intent, "Open in External Player").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrElse {
            Toast.makeText(context, "No external video player app found", Toast.LENGTH_SHORT).show()
            false
        }
    }
}


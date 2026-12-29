// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.pluginhost.compat

import android.net.Uri
import com.kestrel.core.diag.KestrelCrashAndLogcatManager
import com.kestrel.core.network.KestrelHeaderSanitizer
import com.kestrel.domain.model.StreamSource
import java.util.Locale

object SmartTubeAudioResolver {
    private const val MAX_HEADER_ENTRIES = 256
    private val headerLock = Any()
    private val companionHeadersByUrl = object : LinkedHashMap<String, Map<String, String>>(64, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, Map<String, String>>?
        ): Boolean = size > MAX_HEADER_ENTRIES
    }

    // Covers progressive M4A, Opus, HLS audio-only (233/234), and surround EAC3/AC3/AAC (256/258/325/327/328/380)
    private val AUDIO_ONLY_ITAG = Regex(
        """itag(?:=|%3d)(139|140|141|233|234|249|250|251|256|258|325|327|328|380|599|600)\b""",
        RegexOption.IGNORE_CASE
    )

    // Covers H.264, VP9, VP9-Premium, AV1, and HDR adaptive video-only itags (including 605..628 & 694..701)
    private val ADAPTIVE_VIDEO_ONLY_ITAG = Regex(
        """itag(?:=|%3d)(133|134|135|136|137|160|242|243|244|247|248|271|278|298|299|302|303|308|313|315|394|395|396|397|398|399|400|401|571|602|603|604|605|606|609|612|614|616|617|620|623|625|628|694|695|696|697|698|699|700|701)\b""",
        RegexOption.IGNORE_CASE
    )

    private val MUXED_VIDEO_AUDIO_ITAG = Regex(
        """itag(?:=|%3d)(18|22|37|38|59|78|91|92|93|94|95|96)\b""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Public single source of truth used by both [SmartTubeAudioResolver] and `CloudStreamAdapter`
     * so adaptive video-only streams are NEVER emitted silently before companion audio is attached.
     */
    fun isVideoOnly(src: StreamSource): Boolean {
        val urlLower = src.url.lowercase(Locale.US)
        val decodedLower = runCatching { Uri.decode(urlLower) }.getOrDefault(urlLower)
        val pathOnly = urlLower.substringBefore('?').substringBefore('#')
        val meta = "${src.qualityLabel} ${src.extractorName}".lowercase(Locale.US)
        if (isAudioOnly(src)) return false
        if (MUXED_VIDEO_AUDIO_ITAG.containsMatchIn(urlLower)) return false
        if (ADAPTIVE_VIDEO_ONLY_ITAG.containsMatchIn(urlLower)) return true
        if ("video only" in meta || "video-only" in meta || "no audio" in meta || "silent" in meta) {
            return true
        }
        val isVideoMime = "mime=video/" in decodedLower || "mime=video%2f" in urlLower
        val isHlsManifest = pathOnly.endsWith(".m3u8") || "/hls_playlist/" in pathOnly
        return isVideoMime && !isHlsManifest
    }

    fun isMuxed(src: StreamSource): Boolean =
        MUXED_VIDEO_AUDIO_ITAG.containsMatchIn(src.url.lowercase(Locale.US))

    fun attachCompanionAudio(sources: List<StreamSource>): List<StreamSource> {
        if (sources.isEmpty()) return sources
        val sanitizedSources = sources.map(::sanitizeGoogleVideoHeaders)
        val audioStreams = sanitizedSources.filter {
            isAudioOnly(it) && it.url.startsWith("http", ignoreCase = true)
        }
        if (audioStreams.isEmpty()) {
            val videoOnlyCount = sanitizedSources.count { isVideoOnly(it) }
            if (videoOnlyCount > 0) {
                KestrelCrashAndLogcatManager.logDiagnostic(
                    component = "SmartTubeAudio",
                    provider = sanitizedSources.firstOrNull()?.providerName.orEmpty(),
                    operation = "attachCompanionAudio",
                    status = "NO_AUDIO_CANDIDATES",
                    details = "total=${sanitizedSources.size} videoOnly=$videoOnlyCount"
                )
            }
            // If no adaptive audio exists, prefer muxed streams (itag 18/22/etc.) first so playback has sound.
            val muxed = sanitizedSources.filter { !isVideoOnly(it) }
            return if (muxed.isNotEmpty()) muxed + sanitizedSources.filter { isVideoOnly(it) } else sanitizedSources
        }

        // Pre-register sanitized headers for every discovered audio stream.
        audioStreams.forEach { audio ->
            registerCompanionHeaders(
                audio.url,
                prepareCompanionAudioHeaders(audio.url, audio.headers, audio.referer)
            )
        }

        var pairedCount = 0
        val paired = sanitizedSources.mapNotNull { src ->
            if (isAudioOnly(src)) return@mapNotNull null
            if (!src.companionAudioUrl.isNullOrBlank()) {
                val existingAudioUrl = src.companionAudioUrl!!.trim()
                if (existingAudioUrl.startsWith("http", ignoreCase = true) && companionHeadersFor(existingAudioUrl) == null) {
                    registerCompanionHeaders(
                        existingAudioUrl,
                        prepareCompanionAudioHeaders(existingAudioUrl, src.headers, src.referer)
                    )
                }
                pairedCount++
                return@mapNotNull src
            }
            if (isVideoOnly(src)) {
                val bestAudio = pickBestAudioForVideo(src, audioStreams)
                pairedCount++
                src.copy(
                    companionAudioUrl = bestAudio.url,
                    audioTags = (src.audioTags + bestAudio.audioTags + listOfNotNull(
                        bestAudio.qualityLabel.takeIf { it.isNotBlank() }
                    )).distinct()
                )
            } else {
                src
            }
        }
        if (pairedCount > 0) {
            KestrelCrashAndLogcatManager.logDiagnostic(
                component = "SmartTubeAudio",
                provider = sanitizedSources.firstOrNull()?.providerName.orEmpty(),
                operation = "attachCompanionAudio",
                status = "PAIRED",
                details = "videoPaired=$pairedCount audioCandidates=${audioStreams.size} totalOut=${paired.size}"
            )
        }
        return paired.ifEmpty { sanitizedSources }
    }

    fun pickBestAudioForVideo(video: StreamSource, audioStreams: List<StreamSource>): StreamSource {
        val videoClient = extractGoogleClient(video.url)
        val matchingClientAudio = if (videoClient.isNotEmpty()) {
            audioStreams.filter { extractGoogleClient(it.url) == videoClient }
        } else {
            emptyList()
        }
        val candidates = if (matchingClientAudio.isNotEmpty()) matchingClientAudio else audioStreams
        return candidates.maxByOrNull { scoreAudio(it) } ?: audioStreams.first()
    }

    private fun extractGoogleClient(url: String): String =
        if (!KestrelHeaderSanitizer.isGoogleVideoUrl(url)) ""
        else runCatching { Uri.parse(url).getQueryParameter("c").orEmpty().uppercase(Locale.US) }.getOrDefault("")

    fun registerCompanionHeaders(audioUrl: String, headers: Map<String, String>) {
        val key = audioUrl.trim()
        if (key.isEmpty()) return
        synchronized(headerLock) {
            companionHeadersByUrl[key] = headers.toMap()
        }
    }

    fun companionHeadersFor(audioUrl: String?): Map<String, String>? {
        val key = audioUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return synchronized(headerLock) { companionHeadersByUrl[key] }
    }

    fun prepareCompanionAudioHeaders(
        audioUrl: String,
        rawHeaders: Map<String, String> = emptyMap(),
        referer: String? = null
    ): Map<String, String> {
        val cached = companionHeadersFor(audioUrl)
        val merged = if (cached != null && rawHeaders.isEmpty()) cached else rawHeaders
        val isGoogleVideo = KestrelHeaderSanitizer.isGoogleVideoUrl(audioUrl)
        val isStrictSigned = KestrelHeaderSanitizer.isStrictlyHeaderlessSignedUrl(audioUrl)
        val (ua, cleaned) = KestrelHeaderSanitizer.preparePlaybackHeaders(
            url = audioUrl,
            rawHeaders = merged,
            referer = if (isGoogleVideo || isStrictSigned) null else referer
        )
        return LinkedHashMap<String, String>(cleaned).apply {
            if (isGoogleVideo || isStrictSigned) {
                keys.removeAll { it.equals("referer", ignoreCase = true) || it.equals("origin", ignoreCase = true) }
            }
            if (keys.none { it.equals("user-agent", ignoreCase = true) } && ua.isNotBlank()) {
                put("User-Agent", ua)
            }
            if (keys.none { it.equals("accept", ignoreCase = true) }) {
                put("Accept", "*/*")
            }
            put("Accept-Encoding", "identity")
        }
    }

    private fun sanitizeGoogleVideoHeaders(src: StreamSource): StreamSource {
        if (!KestrelHeaderSanitizer.isGoogleVideoUrl(src.url)) return src
        val (ua, safeHeaders) = KestrelHeaderSanitizer.preparePlaybackHeaders(
            url = src.url,
            rawHeaders = src.headers,
            referer = null
        )
        val withUa = LinkedHashMap<String, String>(safeHeaders).apply {
            keys.removeAll { it.equals("referer", ignoreCase = true) || it.equals("origin", ignoreCase = true) }
            if (keys.none { it.equals("user-agent", ignoreCase = true) } && ua.isNotBlank()) {
                put("User-Agent", ua)
            }
        }
        return src.copy(headers = withUa, referer = null)
    }

    fun isAudioOnly(src: StreamSource): Boolean {
        val urlLower = src.url.lowercase(Locale.US)
        val decodedLower = runCatching { Uri.decode(urlLower) }.getOrDefault(urlLower)
        val pathOnly = urlLower.substringBefore('?').substringBefore('#')
        val meta = "${src.qualityLabel} ${src.extractorName}".lowercase(Locale.US).trim()
        return "mime=audio/" in decodedLower ||
            "mime=audio%2f" in urlLower ||
            "mime%3daudio" in urlLower ||
            "audio only" in meta ||
            "audio-only" in meta ||
            "audio_only" in meta ||
            "audio track" in meta ||
            meta == "audio" ||
            meta.endsWith(" audio") ||
            pathOnly.endsWith(".m4a") ||
            pathOnly.endsWith(".opus") ||
            pathOnly.endsWith(".aac") ||
            pathOnly.endsWith(".mp3") ||
            pathOnly.endsWith(".ogg") ||
            AUDIO_ONLY_ITAG.containsMatchIn(urlLower)
    }

    private fun scoreAudio(src: StreamSource): Int {
        val raw = "${src.qualityLabel} ${src.extractorName} ${src.url}".lowercase(Locale.US).replace("%3d", "=")
        var score = when {
            "itag=141" in raw -> 115
            "itag=140" in raw || "mp4a" in raw || "m4a" in raw -> 100
            "itag=258" in raw || "itag=328" in raw -> 92
            "itag=234" in raw || "itag=233" in raw -> 88
            "itag=139" in raw -> 80
            "itag=251" in raw -> 75
            "itag=250" in raw || "opus" in raw -> 65
            "itag=249" in raw -> 55
            else -> 40
        }
        if ("english" in raw || "orig" in raw || "default" in raw) score += 12
        score += (src.qualityScore.coerceIn(0, 500) / 50)
        return score
    }
}

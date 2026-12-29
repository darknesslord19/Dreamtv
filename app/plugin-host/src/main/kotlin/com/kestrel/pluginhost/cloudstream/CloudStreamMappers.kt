// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.pluginhost.cloudstream

import com.kestrel.core.network.KestrelHeaderSanitizer
import com.kestrel.domain.model.ActorCredit
import com.kestrel.domain.model.CatalogRow
import com.kestrel.domain.model.Episode
import com.kestrel.domain.model.MediaDetails
import com.kestrel.domain.model.MediaSummary
import com.kestrel.domain.model.MediaType
import com.kestrel.domain.model.SeasonInfo
import com.kestrel.domain.model.StreamFormat
import com.kestrel.domain.model.StreamSource
import com.kestrel.domain.model.SubtitleTrack
import com.kestrel.domain.model.TrailerInfo
import com.lagradost.cloudstream3.AnimeLoadResponse
import com.lagradost.cloudstream3.AnimeSearchResponse
import com.lagradost.cloudstream3.EpisodeResponse
import com.lagradost.cloudstream3.HomePageList
import com.lagradost.cloudstream3.LiveStreamLoadResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.MovieSearchResponse
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TorrentLoadResponse
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.TvSeriesSearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import java.security.MessageDigest

internal object CloudStreamMappers {

    fun mapTvType(type: TvType?): MediaType = when (type) {
        TvType.Movie, TvType.AnimeMovie -> MediaType.MOVIE
        TvType.TvSeries, TvType.AsianDrama -> MediaType.TV_SERIES
        TvType.Anime -> MediaType.ANIME
        TvType.Live -> MediaType.LIVE
        TvType.OVA -> MediaType.OVA
        TvType.Cartoon -> MediaType.CARTOON
        TvType.Documentary -> MediaType.DOCUMENTARY
        else -> MediaType.OTHER
    }

    fun mapHomePageList(
        list: HomePageList,
        providerId: String,
        providerName: String,
        hasNext: Boolean,
        baseUrl: String = ""
    ): CatalogRow = CatalogRow(
        id = stableId("$providerId:${list.name}"),
        providerId = providerId,
        providerName = providerName,
        title = list.name,
        items = list.list.map { mapSearchResponse(it, providerId, providerName, baseUrl) },
        hasNextPage = hasNext
    )

    fun mapSearchResponse(
        item: SearchResponse,
        providerId: String,
        providerName: String,
        baseUrl: String = ""
    ): MediaSummary {
        val year = when (item) {
            is MovieSearchResponse -> item.year
            is TvSeriesSearchResponse -> item.year
            is AnimeSearchResponse -> item.year
            else -> null
        }
        return MediaSummary(
            id = stableId("$providerId:${item.url}"),
            providerId = providerId,
            providerName = providerName,
            title = item.name,
            url = resolveItemUrl(item.url, baseUrl) ?: item.url,
            type = mapTvType(item.type),
            posterUrl = resolveUrl(item.posterUrl, baseUrl),
            posterHeaders = item.posterHeaders.orEmpty(),
            year = year,
            rating = item.score?.toDouble(10)?.takeIf { it >= 0.1 },
            qualityLabel = formatQualityLabel(item.quality?.name)
        )
    }

    private fun formatQualityLabel(raw: String?): String? {
        val name = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when (name.lowercase()) {
            "cam", "camrip", "hdcam" -> "CAM"
            "telesync", "ts", "hdts" -> "TS"
            "telecine", "tc", "hdtc" -> "TC"
            "workprint" -> "WP"
            "sd" -> "SD"
            "hq" -> "HQ"
            "hd", "webdl", "web_dl", "webrip" -> "HD"
            "blueray", "bluray", "bdrip", "brrip" -> "BluRay"
            "dvd", "dvdrip" -> "DVD"
            "uhd", "fourk", "4k" -> "4K"
            else -> name
        }
    }

    fun mapLoadResponse(
        response: LoadResponse,
        providerId: String,
        providerName: String,
        baseUrl: String = ""
    ): MediaDetails {
        val mappedEpisodes = when (response) {
            is TvSeriesLoadResponse -> response.episodes.mapIndexed { idx, ep -> mapEpisode(ep, idx, baseUrl) }
            is AnimeLoadResponse -> response.episodes.entries
                .flatMap { (dubStatus, list) ->
                    list.mapIndexed { idx, ep ->
                        val base = mapEpisode(ep, idx, baseUrl)
                        base.copy(name = "[${dubStatus.name}] ${base.name}")
                    }
                }
            else -> emptyList()
        }
        val playData = when (response) {
            is MovieLoadResponse -> response.dataUrl
            is LiveStreamLoadResponse -> response.dataUrl
            is TorrentLoadResponse -> response.magnet ?: response.torrent
            else -> mappedEpisodes.firstOrNull()?.dataUrl
        }
        val epResponse = response as? EpisodeResponse
        val seasons = epResponse?.seasonNames.orEmpty().map { s ->
            SeasonInfo(
                season = s.season,
                name = s.name,
                posterUrl = mappedEpisodes.firstOrNull { it.season == s.season }?.posterUrl
                    ?: resolveUrl(response.posterUrl, baseUrl)
            )
        }
        val trailers = response.trailers.mapIndexedNotNull { idx, t ->
            val tUrl = t.extractorUrl.trim()
            if (tUrl.isBlank()) return@mapIndexedNotNull null
            TrailerInfo(
                url = tUrl,
                title = if (response.trailers.size > 1) "Trailer ${idx + 1}" else "Trailer",
                thumbnailUrl = resolveUrl(response.backgroundPosterUrl ?: response.posterUrl, baseUrl)
            )
        }
        val poster = resolveUrl(response.posterUrl, baseUrl)
        val backdrop = resolveUrl(response.backgroundPosterUrl, baseUrl) ?: poster
        val logo = resolveUrl(response.logoUrl, baseUrl)

        return MediaDetails(
            id = stableId("$providerId:${response.url}"),
            providerId = providerId,
            providerName = providerName,
            title = response.name,
            url = response.url,
            type = mapTvType(response.type),
            plot = response.plot,
            posterUrl = poster,
            backdropUrl = backdrop,
            logoUrl = logo,
            posterHeaders = response.posterHeaders.orEmpty(),
            year = response.year,
            durationMinutes = response.duration,
            rating = response.score?.toDouble(10)?.takeIf { it >= 0.1 },
            contentRating = response.contentRating?.takeIf { it.isNotBlank() },
            showStatus = epResponse?.showStatus?.name?.lowercase()?.replaceFirstChar { it.uppercase() },
            tags = response.tags.orEmpty(),
            actors = response.actors.orEmpty().map { actorData ->
                ActorCredit(
                    name = actorData.actor.name,
                    role = actorData.roleString ?: actorData.role?.name,
                    imageUrl = resolveUrl(actorData.actor.image, baseUrl)
                )
            },
            trailers = trailers,
            seasons = seasons,
            episodes = mappedEpisodes,
            recommendations = response.recommendations.orEmpty().map {
                mapSearchResponse(it, providerId, providerName, baseUrl)
            },
            playDataUrl = playData
        )
    }

    private fun mapEpisode(
        ep: com.lagradost.cloudstream3.Episode,
        index: Int,
        baseUrl: String
    ): Episode = Episode(
        id = stableId("${ep.data}:${ep.season}:${ep.episode}:$index"),
        name = ep.name?.takeIf { it.isNotBlank() }
            ?: "Episode ${ep.episode ?: (index + 1)}",
        season = ep.season,
        episodeNumber = ep.episode ?: (index + 1),
        dataUrl = ep.data,
        posterUrl = resolveUrl(ep.posterUrl, baseUrl),
        description = ep.description,
        runtimeMinutes = ep.runTime,
        rating = ep.score?.toDouble(10)?.takeIf { it >= 0.1 },
        airDateEpochMs = ep.date
    )

    fun mapExtractorLink(
        link: ExtractorLink,
        providerId: String,
        providerName: String
    ): StreamSource {
        val rawUrl = when {
            link.url.startsWith("//") -> "https:${link.url}"
            else -> link.url
        }
        val extractorName = link.name.ifBlank { link.source }
        val patched = com.kestrel.core.network.KizakuLiveProviderPatcher.applyToStream(
            rawUrl = rawUrl,
            providerName = providerName,
            extractorName = extractorName,
            rawHeaders = link.headers,
            rawReferer = link.referer
        )
        // Check URL hints even when link.type == ExtractorLinkType.VIDEO (the default in
        // CloudStream's newExtractorLink), and keep ambiguous/extension-less links as OTHER
        // so ExoPlayer + DisguisedHlsMediaInterceptor auto-sniff HLS/DASH/MP4/MKV/TS cleanly.
        val inferred = inferFormatFromUrl(patched.url)
        val format = when {
            patched.forceMime == "hls" -> StreamFormat.HLS
            patched.forceMime == "dash" -> StreamFormat.DASH
            patched.forceMime == "mp4" -> StreamFormat.MP4
            // Keep MKV/WebM as OTHER so ExoPlayer auto-sniffs Matroska instead of forcing MP4.
            patched.forceMime == "mkv" -> StreamFormat.OTHER
            link.type == ExtractorLinkType.M3U8 -> StreamFormat.HLS
            link.type == ExtractorLinkType.DASH -> StreamFormat.DASH
            inferred != StreamFormat.OTHER -> inferred
            link.type == ExtractorLinkType.VIDEO -> StreamFormat.OTHER
            else -> StreamFormat.OTHER
        }
        val qualityLabel = Qualities.entries.firstOrNull { it.value == link.quality }?.let {
            if (it == Qualities.Unknown) "Auto" else "${it.value}p"
        } ?: if (link.quality > 0) "${link.quality}p" else "Auto"
        val safeHeaders = KestrelHeaderSanitizer.sanitizeMap(patched.headers)
        return StreamSource(
            id = stableId("$providerId:${patched.url}:$extractorName"),
            providerId = providerId,
            providerName = providerName,
            extractorName = extractorName,
            url = patched.url,
            qualityLabel = qualityLabel,
            qualityScore = link.quality,
            format = format,
            headers = safeHeaders,
            referer = patched.referer?.let(KestrelHeaderSanitizer::sanitizeValue)?.takeIf { it.isNotBlank() }
        )
    }

    fun mapSubtitleFile(sub: SubtitleFile): SubtitleTrack {
        val normalizedUrl = sub.url.trim().let { u ->
            if (u.startsWith("//")) "https:$u" else u
        }
        return SubtitleTrack(
            url = normalizedUrl,
            language = sub.langTag ?: sub.lang,
            label = sub.lang,
            headers = KestrelHeaderSanitizer.sanitizeMap(sub.headers.orEmpty())
        )
    }

    private fun resolveItemUrl(raw: String?, baseUrl: String): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return when {
            trimmed.startsWith("{") || trimmed.startsWith("[") -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") && baseUrl.isNotBlank() ->
                "${baseUrl.trimEnd('/')}$trimmed"
            else -> trimmed
        }
    }

    private fun resolveUrl(raw: String?, baseUrl: String): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("data:", ignoreCase = true) -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") && baseUrl.isNotBlank() ->
                "${baseUrl.trimEnd('/')}$trimmed"
            baseUrl.isNotBlank() -> "${baseUrl.trimEnd('/')}/$trimmed"
            else -> trimmed
        }
    }

    private fun inferFormatFromUrl(url: String): StreamFormat {
        val lower = url.lowercase()
        val pathOnly = lower.substringBefore('?').substringBefore('#')
        val queryOnly = lower.substringAfter('?', "").substringBefore('#')
        val isHlsQuery = "format=hls" in queryOnly ||
            "type=hls" in queryOnly ||
            "mime=hls" in queryOnly ||
            "format=m3u8" in queryOnly ||
            "type=m3u8" in queryOnly ||
            "mpegurl" in queryOnly
        val isDashQuery = "format=dash" in queryOnly ||
            "type=dash" in queryOnly ||
            "dash+xml" in queryOnly
        return when {
            pathOnly.endsWith(".m3u8") || pathOnly.endsWith(".m3u") ||
                "/hls/" in pathOnly || "master.txt" in pathOnly || "playlist.txt" in pathOnly ||
                "/hls_variant/" in pathOnly || "/hls_playlist/" in pathOnly ||
                isHlsQuery -> StreamFormat.HLS
            pathOnly.endsWith(".mpd") || "/dash/" in pathOnly || isDashQuery -> StreamFormat.DASH
            pathOnly.endsWith(".mp4") || pathOnly.endsWith(".m4v") -> StreamFormat.MP4
            // Leave .mkv / .webm / extension-less URLs as OTHER so container sniffing stays accurate.
            else -> StreamFormat.OTHER
        }
    }

    private fun stableId(seed: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray())
        return bytes.take(12).joinToString("") { "%02x".format(it) }
    }
}

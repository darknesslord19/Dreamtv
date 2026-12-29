// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.music.remote

import com.kestrel.feature.music.model.LyricsState
import com.kestrel.feature.music.model.SyncLyricLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Serializable
private data class LrcLibTrackDto(
    @SerialName("trackName") val trackName: String = "",
    @SerialName("artistName") val artistName: String = "",
    @SerialName("duration") val duration: Double = 0.0,
    @SerialName("plainLyrics") val plainLyrics: String? = null,
    @SerialName("syncedLyrics") val syncedLyrics: String? = null
)

@Singleton
class LyricsClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    private val lrcLineRegex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]\s*(.*)""")

    suspend fun fetchLyrics(
        videoId: String,
        title: String,
        artist: String,
        durationSeconds: Int,
        timingOffsetMs: Int = 0
    ): LyricsState = withContext(Dispatchers.IO) {
        val cleanedTitle = cleanTrackTitle(title)
        val cleanedArtist = artist.substringBefore(",").substringBefore("•").trim()

        val candidates = buildList {
            addAll(queryLrcLib(trackName = cleanedTitle, artistName = cleanedArtist))
            if (isEmpty()) {
                addAll(queryLrcLib(query = "$cleanedTitle $cleanedArtist".trim()))
            }
        }
        if (candidates.isEmpty()) {
            return@withContext LyricsState(
                videoId = videoId,
                isLoading = false,
                error = "No lyrics found for this track."
            )
        }

        val best = pickBestMatch(candidates, cleanedTitle, cleanedArtist, durationSeconds)
        val synced = parseLrcLines(best?.syncedLyrics.orEmpty(), timingOffsetMs)
        val plain = best?.plainLyrics?.takeIf { it.isNotBlank() }

        LyricsState(
            videoId = videoId,
            isLoading = false,
            syncedLines = synced,
            plainLyrics = plain,
            error = if (synced.isEmpty() && plain == null) "Lyrics unavailable." else null
        )
    }

    private fun queryLrcLib(
        trackName: String? = null,
        artistName: String? = null,
        query: String? = null
    ): List<LrcLibTrackDto> = runCatching {
        val urlBuilder = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
        if (!query.isNullOrBlank()) urlBuilder.addQueryParameter("q", query)
        if (!trackName.isNullOrBlank()) urlBuilder.addQueryParameter("track_name", trackName)
        if (!artistName.isNullOrBlank()) urlBuilder.addQueryParameter("artist_name", artistName)

        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", "KizaKuMusic/1.0")
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching emptyList()
            val body = resp.body?.string().orEmpty()
            json.decodeFromString<List<LrcLibTrackDto>>(body)
                .filter { !it.syncedLyrics.isNullOrBlank() || !it.plainLyrics.isNullOrBlank() }
        }
    }.getOrDefault(emptyList())

    private fun pickBestMatch(
        tracks: List<LrcLibTrackDto>,
        cleanTitle: String,
        cleanArtist: String,
        durationSeconds: Int
    ): LrcLibTrackDto? = tracks.maxByOrNull { t ->
        var score = 0.0
        if (!t.syncedLyrics.isNullOrBlank()) score += 2.0
        if (durationSeconds > 0 && t.duration > 0) {
            val diff = abs(t.duration - durationSeconds)
            when {
                diff <= 3.0 -> score += 2.0
                diff <= 8.0 -> score += 1.0
                diff > 20.0 -> score -= 1.5
            }
        }
        if (t.trackName.contains(cleanTitle, true) || cleanTitle.contains(t.trackName, true)) {
            score += 1.5
        }
        if (cleanArtist.isNotBlank() && (t.artistName.contains(cleanArtist, true) || cleanArtist.contains(t.artistName, true))) {
            score += 1.5
        }
        score
    }

    private fun parseLrcLines(rawLrc: String, offsetMs: Int): List<SyncLyricLine> {
        if (rawLrc.isBlank()) return emptyList()
        return rawLrc.lineSequence()
            .mapNotNull { line ->
                val m = lrcLineRegex.matchEntire(line.trim()) ?: return@mapNotNull null
                val mins = m.groupValues[1].toLongOrNull() ?: 0L
                val secs = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues[3]
                val ms = when (fracRaw.length) {
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    3 -> fracRaw.toLongOrNull() ?: 0L
                    else -> 0L
                }
                val text = m.groupValues[4].trim()
                if (text.isEmpty()) return@mapNotNull null
                val ts = (mins * 60_000L + secs * 1_000L + ms + offsetMs).coerceAtLeast(0L)
                SyncLyricLine(timestampMs = ts, text = text)
            }
            .sortedBy { it.timestampMs }
            .toList()
    }

    private fun cleanTrackTitle(raw: String): String = raw
        .replace(Regex("""\s*[\[(](official|lyrics?|audio|music video|mv|hd|4k|visualizer|remastered).*?[\])]""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s+-\s+(topic|vevo)$""", RegexOption.IGNORE_CASE), "")
        .trim()
}

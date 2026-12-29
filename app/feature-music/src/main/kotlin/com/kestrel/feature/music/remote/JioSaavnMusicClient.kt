// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.music.remote

import com.kestrel.feature.music.model.MusicCardItem
import com.kestrel.feature.music.model.MusicItemType
import com.kestrel.feature.music.model.MusicTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

data class JioSaavnSearchResult(
    val songs: List<MusicTrack>,
    val cards: List<MusicCardItem>,
    val artists: List<MusicCardItem>
)

@Singleton
class JioSaavnMusicClient @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    private val mirrors = listOf(
        "https://saavn.dev",
        "https://jiosaavn-api-privatecvc2.vercel.app",
        "https://saavn.sumit.co"
    )

    suspend fun searchSongs(query: String, limit: Int = 25): Result<JioSaavnSearchResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val enc = URLEncoder.encode(query.trim(), "UTF-8")
                val raw = fetchAcrossMirrors("/api/search/songs?query=$enc&limit=$limit")
                val root = JSONObject(raw)
                val results = root.optJSONObject("data")?.optJSONArray("results") ?: JSONArray()
                val songs = mutableListOf<MusicTrack>()
                val cards = mutableListOf<MusicCardItem>()
                val artistMap = linkedMapOf<String, MusicCardItem>()

                for (i in 0 until results.length()) {
                    val obj = results.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val title = cleanHtml(obj.optString("name"))
                    if (id.isBlank() || title.isBlank()) continue
                    val duration = obj.optInt("duration", 0)
                    val thumb = pickBestImage(obj.optJSONArray("image"))
                    val streamUrl = pickBestDownloadUrl(obj.optJSONArray("downloadUrl"))
                    val primaryArtists = obj.optJSONObject("artists")?.optJSONArray("primary") ?: JSONArray()
                    val artistNames = mutableListOf<String>()
                    for (a in 0 until primaryArtists.length()) {
                        val art = primaryArtists.optJSONObject(a) ?: continue
                        val aName = cleanHtml(art.optString("name"))
                        if (aName.isNotBlank()) {
                            artistNames += aName
                            val aId = art.optString("id")
                            if (aId.isNotBlank() && aId !in artistMap) {
                                artistMap[aId] = MusicCardItem(
                                    id = "saavn_artist:$aId",
                                    title = aName,
                                    subtitle = "Sanatçı",
                                    thumbnailUrl = pickBestImage(art.optJSONArray("image")),
                                    type = MusicItemType.ARTIST,
                                    artistId = aId
                                )
                            }
                        }
                    }
                    val artistLabel = artistNames.joinToString(", ").ifBlank { "JioSaavn" }
                    val albumTitle = cleanHtml(obj.optJSONObject("album")?.optString("name").orEmpty()).ifBlank { null }

                    val track = MusicTrack(
                        videoId = if (streamUrl.isNotBlank()) "saavn_url:$streamUrl" else "saavn:$id",
                        title = title,
                        artist = artistLabel,
                        albumTitle = albumTitle,
                        thumbnailUrl = thumb,
                        durationSeconds = duration
                    )
                    songs += track
                    cards += MusicCardItem(
                        id = track.videoId,
                        title = title,
                        subtitle = "$artistLabel • JioSaavn",
                        thumbnailUrl = thumb,
                        type = MusicItemType.SONG,
                        videoId = track.videoId,
                        durationSeconds = duration
                    )
                }

                JioSaavnSearchResult(
                    songs = songs,
                    cards = cards,
                    artists = artistMap.values.toList()
                )
            }
        }

    suspend fun fetchFeaturedMixes(mood: String = "trending"): Result<JioSaavnSearchResult> =
        searchSongs(mood, limit = 18)

    private fun fetchAcrossMirrors(path: String): String {
        var lastError: Throwable? = null
        for (base in mirrors) {
            val req = Request.Builder()
                .url("$base$path")
                .header("Accept", "application/json")
                .header("User-Agent", "KizaKu/1.0")
                .build()
            val res = runCatching {
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("JioSaavn mirror $base HTTP ${resp.code}")
                    resp.body?.string().orEmpty()
                }
            }
            res.onSuccess { body ->
                if (body.isNotBlank() && body.trimStart().startsWith("{")) return body
            }.onFailure { lastError = it }
        }
        throw (lastError ?: IOException("All JioSaavn mirrors failed"))
    }

    private fun pickBestImage(arr: JSONArray?): String {
        if (arr == null || arr.length() == 0) return ""
        for (preferred in listOf("500x500", "150x150", "50x50")) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optString("quality") == preferred) {
                    val u = obj.optString("url").ifBlank { obj.optString("link") }
                    if (u.startsWith("http")) return u
                }
            }
        }
        val last = arr.optJSONObject(arr.length() - 1) ?: return ""
        return last.optString("url").ifBlank { last.optString("link") }
    }

    private fun pickBestDownloadUrl(arr: JSONArray?): String {
        if (arr == null || arr.length() == 0) return ""
        for (preferred in listOf("320kbps", "160kbps", "96kbps")) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optString("quality") == preferred) {
                    val u = obj.optString("url").ifBlank { obj.optString("link") }
                    if (u.startsWith("http")) return u
                }
            }
        }
        val last = arr.optJSONObject(arr.length() - 1) ?: return ""
        return last.optString("url").ifBlank { last.optString("link") }
    }

    private fun cleanHtml(raw: String): String = raw
        .replace("&quot;", "\"")
        .replace("&amp;", "&")
        .replace("&#039;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .trim()
}

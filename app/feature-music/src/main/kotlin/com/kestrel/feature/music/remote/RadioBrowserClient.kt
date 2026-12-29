// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.music.remote

import com.kestrel.feature.music.model.RadioStation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Live Radio Browser API client (`de1.api.radio-browser.info` with failover mirrors).
 * Returns real playable radio streams & station metadata — zero fabricated stations.
 */
@Singleton
class RadioBrowserClient @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    companion object {
        private val MIRRORS = listOf(
            "https://de1.api.radio-browser.info",
            "https://nl1.api.radio-browser.info",
            "https://fr1.api.radio-browser.info"
        )
    }

    suspend fun fetchTopStations(limit: Int = 30): Result<List<RadioStation>> =
        queryStations("/json/stations/topvote/$limit")

    suspend fun fetchPopularStations(limit: Int = 30): Result<List<RadioStation>> =
        queryStations("/json/stations/topclick/$limit")

    suspend fun fetchByGenre(tag: String, limit: Int = 30): Result<List<RadioStation>> =
        queryStations(
            path = "/json/stations/bytag/${tag.trim().lowercase()}",
            params = mapOf("limit" to limit.toString(), "order" to "votes", "reverse" to "true", "hidebroken" to "true")
        )

    suspend fun fetchByCountry(countryCode: String, limit: Int = 30): Result<List<RadioStation>> =
        queryStations(
            path = "/json/stations/bycountrycodeexact/${countryCode.trim().uppercase()}",
            params = mapOf("limit" to limit.toString(), "order" to "votes", "reverse" to "true", "hidebroken" to "true")
        )

    suspend fun searchStations(query: String, limit: Int = 30): Result<List<RadioStation>> =
        queryStations(
            path = "/json/stations/search",
            params = mapOf(
                "name" to query.trim(),
                "limit" to limit.toString(),
                "order" to "votes",
                "reverse" to "true",
                "hidebroken" to "true"
            )
        )

    suspend fun fetchGenres(limit: Int = 24): Result<List<String>> = withContext(Dispatchers.IO) {
        fetchNames("/json/tags", limit, "stationcount")
    }

    suspend fun fetchCountries(limit: Int = 24): Result<List<Pair<String, String>>> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = fetchWithMirrors("/json/countries", mapOf("order" to "stationcount", "reverse" to "true", "limit" to limit.toString()))
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val name = obj.optString("name").trim()
                val code = obj.optString("iso_3166_1").trim()
                if (name.isNotEmpty() && code.length == 2) name to code else null
            }
        }
    }

    private suspend fun queryStations(
        path: String,
        params: Map<String, String> = mapOf("hidebroken" to "true")
    ): Result<List<RadioStation>> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = fetchWithMirrors(path, params)
            val arr = JSONArray(raw)
            val out = mutableListOf<RadioStation>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url_resolved").ifBlank { o.optString("url") }.trim()
                if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) continue
                val name = o.optString("name").trim()
                if (name.isBlank()) continue
                out += RadioStation(
                    stationUuid = o.optString("stationuuid", url),
                    name = name,
                    streamUrl = url,
                    faviconUrl = o.optString("favicon").trim(),
                    country = o.optString("country").trim(),
                    countryCode = o.optString("countrycode").trim(),
                    tags = o.optString("tags").trim(),
                    codec = o.optString("codec").trim(),
                    bitrateKbps = o.optInt("bitrate", 0),
                    votes = o.optInt("votes", 0)
                )
            }
            out.distinctBy { it.stationUuid }
        }
    }

    private fun fetchNames(path: String, limit: Int, order: String): Result<List<String>> = runCatching {
        val raw = fetchWithMirrors(path, mapOf("order" to order, "reverse" to "true", "limit" to limit.toString(), "hidebroken" to "true"))
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.optString("name")?.trim()?.takeIf { it.isNotBlank() }
        }
    }

    private fun fetchWithMirrors(path: String, params: Map<String, String>): String {
        var lastError: Throwable? = null
        for (base in MIRRORS) {
            try {
                val urlBuilder = "$base$path".toHttpUrl().newBuilder()
                params.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
                val req = Request.Builder()
                    .url(urlBuilder.build())
                    .header("User-Agent", "KizaKuMusic/1.0")
                    .header("Accept", "application/json")
                    .build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IOException("Radio mirror $base returned HTTP ${resp.code}")
                    }
                    return resp.body?.string().orEmpty()
                }
            } catch (err: Throwable) {
                lastError = err
            }
        }
        throw lastError ?: IOException("All Radio Browser mirrors are currently unreachable.")
    }
}

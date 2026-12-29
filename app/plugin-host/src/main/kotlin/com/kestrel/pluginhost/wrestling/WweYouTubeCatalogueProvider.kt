// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.pluginhost.wrestling

import com.kestrel.core.network.KestrelHeaderSanitizer
import com.kestrel.domain.model.StreamFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

enum class WweSection(val title: String, val searchQuery: String) {
    WWE("WWE", "WWE official full match highlights"),
    RAW("RAW", "WWE Monday Night RAW highlights official"),
    SMACKDOWN("SmackDown", "WWE Friday Night SmackDown highlights official"),
    NXT("NXT", "WWE NXT highlights official"),
    HIGHLIGHTS("WWE Highlights", "WWE Top 10 moments highlights official"),
    SHOWS("WWE Shows", "WWE full episode show official")
}

data class WweVideoItem(
    val videoId: String,
    val title: String,
    val section: WweSection,
    val channelName: String,
    val thumbnailUrl: String,
    val durationLabel: String = "",
    val viewsLabel: String = "",
    val publishedLabel: String = ""
)

data class WweResolvedStream(
    val videoId: String,
    val title: String,
    val streamUrl: String,
    val format: StreamFormat,
    val qualityLabel: String,
    val headers: Map<String, String> = emptyMap(),
    val companionAudioUrl: String? = null
)

private data class InnerTubeClientProfile(
    val clientName: String,
    val clientVersion: String,
    val clientId: String,
    val userAgent: String,
    val osName: String = "Windows",
    val osVersion: String = "10.0",
    val deviceMake: String? = null,
    val deviceModel: String? = null,
    val androidSdkVersion: Int? = null,
    val embedUrl: String? = null,
    val sendClientHeaders: Boolean = true
)

/**
 * Dedicated built-in WWE-only YouTube catalogue backed by live InnerTube data.
 * Rejects unrelated YouTube recommendations, non-WWE promotions, and WWE 2K game clips.
 */
@Singleton
class WweYouTubeCatalogueProvider @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    companion object {
        private const val SEARCH_ENDPOINT = "https://www.youtube.com/youtubei/v1/search?prettyPrint=false"
        private const val PLAYER_ENDPOINT = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        private val WWE_OFFICIAL_CHANNELS = listOf(
            "wwe", "wwe on fox", "wwe music", "wwe vault", "wwe evolve", "wwe hindi", "wwe network"
        )
        private val WWE_POSITIVE_TERMS = listOf(
            "wwe", "monday night raw", "friday night smackdown", "wrestlemania",
            "summerslam", "royal rumble", "survivor series", "nxt"
        )
        private val NON_WWE_REJECT_TERMS = listOf(
            "aew", "tna", "impact wrestling", "ufc", "mma", "boxing",
            "wwe 2k", "2k24", "2k25", "2k26", "gameplay", "reaction", "podcast", "nba", "nfl"
        )

        private val SEARCH_CLIENT = InnerTubeClientProfile(
            clientName = "WEB",
            clientVersion = "2.20260401.01.00",
            clientId = "1",
            userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36",
            sendClientHeaders = false
        )

        private val PLAYER_CLIENTS = listOf(
            InnerTubeClientProfile(
                clientName = "VISIONOS",
                clientVersion = "1.02",
                clientId = "101",
                userAgent = "com.google.visionos.youtube/1.02 (Apple Vision Pro; U; visionOS 2.3)",
                osName = "visionOS",
                osVersion = "2.3",
                deviceMake = "Apple",
                deviceModel = "RealityDevice14,1"
            ),
            InnerTubeClientProfile(
                clientName = "ANDROID_VR",
                clientVersion = "1.65.10",
                clientId = "28",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
                osName = "Android",
                osVersion = "12L",
                deviceMake = "Oculus",
                deviceModel = "Quest 3",
                androidSdkVersion = 32
            ),
            InnerTubeClientProfile(
                clientName = "IOS_PRODUCER",
                clientVersion = "0.147.945",
                clientId = "92",
                userAgent = "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X)",
                osName = "iPhone",
                osVersion = "18.3.2.22D82",
                deviceMake = "Apple",
                deviceModel = "iPhone16,2"
            ),
            InnerTubeClientProfile(
                clientName = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
                clientVersion = "2.0",
                clientId = "85",
                userAgent = "Mozilla/5.0 (SMART-TV; Linux; Tizen 6.5) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 TV Safari/537.36",
                osName = "Tizen",
                osVersion = "6.5",
                embedUrl = "https://www.youtube.com"
            ),
            InnerTubeClientProfile(
                clientName = "IOS",
                clientVersion = "21.26.4",
                clientId = "5",
                userAgent = "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X)",
                osName = "iPhone",
                osVersion = "18.3.2.22D82",
                deviceMake = "Apple",
                deviceModel = "iPhone16,2"
            )
        )

        private val PIPED_HOSTS = listOf(
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.adminforge.de",
            "https://api.piped.private.coffee"
        )
    }

    suspend fun fetchSection(
        section: WweSection,
        customQuery: String? = null
    ): Result<List<WweVideoItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val effectiveQuery = if (!customQuery.isNullOrBlank()) {
                if ("wwe" in customQuery.lowercase(Locale.US)) customQuery else "WWE $customQuery"
            } else {
                section.searchQuery
            }
            val bodyJson = JSONObject()
                .put("query", effectiveQuery)
                .put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject()
                            .put("clientName", SEARCH_CLIENT.clientName)
                            .put("clientVersion", SEARCH_CLIENT.clientVersion)
                            .put("hl", "en")
                            .put("gl", "US")
                    )
                )
            val req = Request.Builder()
                .url(SEARCH_ENDPOINT)
                .post(bodyJson.toString().toRequestBody(JSON_MEDIA))
                .header("User-Agent", SEARCH_CLIENT.userAgent)
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/")
                .header("Accept", "application/json")
                .build()

            val raw = okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("YouTube search returned HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
            parseSearchResponse(raw, section).distinctBy { it.videoId }
        }
    }

    suspend fun resolveStream(video: WweVideoItem): Result<WweResolvedStream> = withContext(Dispatchers.IO) {
        val errors = mutableListOf<String>()

        for (client in PLAYER_CLIENTS) {
            try {
                val clientObj = JSONObject()
                    .put("clientName", client.clientName)
                    .put("clientVersion", client.clientVersion)
                    .put("hl", "en")
                    .put("gl", "US")
                    .put("osName", client.osName)
                    .put("osVersion", client.osVersion)
                    .apply {
                        client.deviceMake?.let { put("deviceMake", it) }
                        client.deviceModel?.let { put("deviceModel", it) }
                        client.androidSdkVersion?.let { put("androidSdkVersion", it) }
                    }
                val contextObj = JSONObject().put("client", clientObj).apply {
                    client.embedUrl?.let { embed ->
                        put("thirdParty", JSONObject().put("embedUrl", embed))
                    }
                }
                val bodyJson = JSONObject()
                    .put("videoId", video.videoId)
                    .put("contentCheckOk", true)
                    .put("racyCheckOk", true)
                    .put("context", contextObj)

                val rb = Request.Builder()
                    .url(PLAYER_ENDPOINT)
                    .post(bodyJson.toString().toRequestBody(JSON_MEDIA))
                    .header("User-Agent", client.userAgent)
                    .header("Origin", "https://www.youtube.com")
                    .header("Accept", "application/json")
                if (client.sendClientHeaders) {
                    rb.header("X-YouTube-Client-Name", client.clientId)
                    rb.header("X-YouTube-Client-Version", client.clientVersion)
                }

                val raw = okHttpClient.newCall(rb.build()).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        errors += "${client.clientName}: HTTP ${resp.code}"
                        continue
                    }
                    resp.body?.string().orEmpty()
                }

                val root = JSONObject(raw)
                val playability = root.optJSONObject("playabilityStatus")
                val status = playability?.optString("status").orEmpty()
                if (status.isNotBlank() && !status.equals("OK", ignoreCase = true)) {
                    val reason = playability?.optString("reason").orEmpty().ifBlank { status }
                    errors += "${client.clientName}: $reason"
                    continue
                }

                val streamingData = root.optJSONObject("streamingData") ?: continue
                // Never send Referer/Origin to googlevideo.com CDNs (triggers HTTP 403!).
                val cdnHeaders = mapOf(
                    "User-Agent" to client.userAgent,
                    "Accept" to "*/*"
                )

                // 1. Prefer native HLS manifest (adaptive A/V muxed, instant ExoPlayer start).
                val hlsUrl = streamingData.optString("hlsManifestUrl").trim()
                if (hlsUrl.startsWith("http", ignoreCase = true)) {
                    return@withContext Result.success(
                        WweResolvedStream(
                            videoId = video.videoId,
                            title = video.title,
                            streamUrl = hlsUrl,
                            format = StreamFormat.HLS,
                            qualityLabel = "Auto HD (HLS)",
                            headers = cdnHeaders
                        )
                    )
                }

                // 2. Muxed progressive MP4 (itag 22 = 720p, itag 18 = 360p).
                val formats = streamingData.optJSONArray("formats")
                var bestMp4Url = ""
                var bestHeight = 0
                if (formats != null) {
                    for (i in 0 until formats.length()) {
                        val f = formats.optJSONObject(i) ?: continue
                        val url = f.optString("url").trim()
                        val mime = f.optString("mimeType").lowercase(Locale.US)
                        val height = f.optInt("height", 0)
                        if (url.startsWith("http", ignoreCase = true) && mime.contains("video/mp4") && height >= bestHeight) {
                            bestHeight = height
                            bestMp4Url = url
                        }
                    }
                }
                if (bestMp4Url.isNotBlank()) {
                    return@withContext Result.success(
                        WweResolvedStream(
                            videoId = video.videoId,
                            title = video.title,
                            streamUrl = bestMp4Url,
                            format = StreamFormat.MP4,
                            qualityLabel = if (bestHeight > 0) "${bestHeight}p" else "HD MP4",
                            headers = cdnHeaders
                        )
                    )
                }

                // 3. Adaptive video + AAC companion audio (MergingMediaSource — fixes empty formats[]).
                val adaptive = streamingData.optJSONArray("adaptiveFormats")
                val (videoPair, audioUrl) = pickBestAdaptivePair(adaptive)
                if (videoPair != null && audioUrl != null) {
                    return@withContext Result.success(
                        WweResolvedStream(
                            videoId = video.videoId,
                            title = video.title,
                            streamUrl = videoPair.first,
                            format = StreamFormat.MP4,
                            qualityLabel = "${videoPair.second}p HD",
                            headers = cdnHeaders,
                            companionAudioUrl = audioUrl
                        )
                    )
                }
                errors += "${client.clientName}: no direct playable URL returned"
            } catch (err: Throwable) {
                errors += "${client.clientName}: ${err.message?.take(80) ?: err.javaClass.simpleName}"
            }
        }

        // 4. Piped fallback API if all InnerTube clients are blocked on this IP.
        for (host in PIPED_HOSTS) {
            runCatching {
                val req = Request.Builder()
                    .url("$host/streams/${video.videoId}")
                    .header("User-Agent", KestrelHeaderSanitizer.CHROME_DESKTOP_UA)
                    .header("Accept", "application/json")
                    .build()
                val raw = okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("Piped HTTP ${resp.code}")
                    resp.body?.string().orEmpty()
                }
                val root = JSONObject(raw)
                val hls = root.optString("hls").trim()
                if (hls.startsWith("http", ignoreCase = true)) {
                    return@withContext Result.success(
                        WweResolvedStream(
                            videoId = video.videoId,
                            title = video.title,
                            streamUrl = hls,
                            format = StreamFormat.HLS,
                            qualityLabel = "Auto HD (Piped HLS)",
                            headers = mapOf("User-Agent" to KestrelHeaderSanitizer.CHROME_DESKTOP_UA)
                        )
                    )
                }
            }.onFailure { err ->
                errors += "PIPED: ${err.message?.take(60)}"
            }
        }

        Result.failure(
            IOException(
                "Unable to resolve playable YouTube stream for this WWE video. " +
                    errors.take(2).joinToString(" | ").ifBlank { "Video may be age- or region-restricted." }
            )
        )
    }

    private fun pickBestAdaptivePair(adaptive: JSONArray?): Pair<Pair<String, Int>?, String?> {
        if (adaptive == null) return null to null
        var bestVideo: Pair<String, Int>? = null
        var bestVideoScore = -1
        var bestAudioUrl: String? = null
        var bestAudioScore = -1
        for (i in 0 until adaptive.length()) {
            val f = adaptive.optJSONObject(i) ?: continue
            val url = f.optString("url").trim()
            if (!url.startsWith("http", ignoreCase = true)) continue
            val mime = f.optString("mimeType").lowercase(Locale.US)
            val bitrate = f.optInt("bitrate", 0)
            if (mime.startsWith("video/mp4") && "avc1" in mime) {
                val h = f.optInt("height", 0)
                if (h in 360..1080) {
                    val score = h * 10_000 + (bitrate / 1000)
                    if (score > bestVideoScore) {
                        bestVideoScore = score
                        bestVideo = url to h
                    }
                }
            } else if (mime.startsWith("audio/mp4") || "mp4a" in mime) {
                val score = 100_000 + (bitrate / 1000)
                if (score > bestAudioScore) {
                    bestAudioScore = score
                    bestAudioUrl = url
                }
            } else if (mime.startsWith("audio/webm") && bestAudioScore < 50_000) {
                val score = bitrate / 1000
                if (score > bestAudioScore) {
                    bestAudioScore = score
                    bestAudioUrl = url
                }
            }
        }
        return bestVideo to bestAudioUrl
    }

    internal fun parseSearchResponse(rawJson: String, section: WweSection): List<WweVideoItem> {
        val out = mutableListOf<WweVideoItem>()
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return out
        val sections = root.optJSONObject("contents")
            ?.optJSONObject("twoColumnSearchResultsRenderer")
            ?.optJSONObject("primaryContents")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents") ?: return out

        for (i in 0 until sections.length()) {
            val items = sections.optJSONObject(i)
                ?.optJSONObject("itemSectionRenderer")
                ?.optJSONArray("contents") ?: continue
            for (j in 0 until items.length()) {
                val vr = items.optJSONObject(j)?.optJSONObject("videoRenderer") ?: continue
                val videoId = vr.optString("videoId").trim()
                if (videoId.isBlank()) continue
                val title = readText(vr.optJSONObject("title")).trim()
                if (title.isBlank()) continue
                val channel = readText(vr.optJSONObject("ownerText"))
                    .ifBlank { readText(vr.optJSONObject("shortBylineText")) }
                    .trim()
                if (!isStrictlyWwe(title, channel)) continue
                val duration = readText(vr.optJSONObject("lengthText")).trim()
                val views = readText(vr.optJSONObject("shortViewCountText"))
                    .ifBlank { readText(vr.optJSONObject("viewCountText")) }
                    .trim()
                val published = readText(vr.optJSONObject("publishedTimeText")).trim()
                val thumb = pickBestThumbnail(vr.optJSONObject("thumbnail")?.optJSONArray("thumbnails"), videoId)
                out += WweVideoItem(
                    videoId = videoId,
                    title = title,
                    section = section,
                    channelName = channel.ifBlank { "WWE" },
                    thumbnailUrl = thumb,
                    durationLabel = duration,
                    viewsLabel = views,
                    publishedLabel = published
                )
            }
        }
        return out
    }

    internal fun isStrictlyWwe(title: String, channel: String): Boolean {
        val tLower = title.lowercase(Locale.US)
        val cLower = channel.lowercase(Locale.US)
        val isOfficialChannel = WWE_OFFICIAL_CHANNELS.any { cLower == it || cLower.startsWith("$it ") }
        if (NON_WWE_REJECT_TERMS.any { term -> term in tLower }) {
            if (!isOfficialChannel || "wwe 2k" in tLower) return false
        }
        return isOfficialChannel || WWE_POSITIVE_TERMS.any { term -> term in tLower || term in cLower }
    }

    private fun readText(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText")
        if (simple.isNotBlank()) return simple
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString()
    }

    private fun pickBestThumbnail(arr: JSONArray?, videoId: String): String {
        var bestUrl = ""
        var bestWidth = -1
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url").trim()
                val w = obj.optInt("width", 0)
                if (url.startsWith("http") && w >= bestWidth) {
                    bestWidth = w
                    bestUrl = url
                }
            }
        }
        return bestUrl.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
    }
}

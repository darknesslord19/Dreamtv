// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.data.integrations

import com.kestrel.core.network.KestrelHeaderSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

@Serializable
data class JellyfinSession(
    val serverUrl: String,
    val userId: String,
    val accessToken: String,
    val serverVersion: String
)

@Serializable
data class DiscordNowPlaying(
    val title: String,
    val subtitle: String,
    val mediaType: String,
    val positionMs: Long,
    val durationMs: Long,
    val posterUrl: String? = null,
    val isPlaying: Boolean = true
)

class KizakuIntegrationsClient(
    private val okHttpClient: OkHttpClient
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    // ==================== 1. JELLYFIN 12 ====================

    suspend fun signInJellyfin12(
        serverUrl: String,
        username: String,
        password: String,
        deviceId: String = "kizaku-android-tv"
    ): Result<JellyfinSession> = withContext(Dispatchers.IO) {
        runCatching {
            val base = serverUrl.trim().trimEnd('/')
            val infoReq = Request.Builder()
                .url("$base/System/Info/Public")
                .header("User-Agent", KestrelHeaderSanitizer.CHROME_MOBILE_UA)
                .build()
            val version = okHttpClient.newCall(infoReq).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Jellyfin unreachable (HTTP ${resp.code})")
                JSONObject(resp.body?.string().orEmpty()).optString("Version", "12.0")
            }

            val authHeader =
                "MediaBrowser Client=\"KizaKu\", Device=\"Android\", DeviceId=\"$deviceId\", Version=\"0.8.1\""
            val payload = JSONObject()
                .put("Username", username)
                .put("Pw", password)
                .toString()

            val authReq = Request.Builder()
                .url("$base/Users/AuthenticateByName")
                .header("Authorization", authHeader)
                .header("X-Emby-Authorization", authHeader)
                .header("User-Agent", KestrelHeaderSanitizer.CHROME_MOBILE_UA)
                .post(payload.toRequestBody(jsonMedia))
                .build()

            okHttpClient.newCall(authReq).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Jellyfin auth failed (HTTP ${resp.code})")
                val json = JSONObject(resp.body?.string().orEmpty())
                val token = json.optString("AccessToken")
                val userId = json.optJSONObject("User")?.optString("Id").orEmpty()
                if (token.isBlank() || userId.isBlank()) throw IOException("Invalid Jellyfin auth response")
                JellyfinSession(base, userId, token, version)
            }
        }
    }

    suspend fun reportJellyfinProgress(
        session: JellyfinSession,
        itemId: String,
        positionMs: Long,
        isPaused: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val ticks = positionMs.coerceAtLeast(0L) * 10_000L
            val body = JSONObject()
                .put("ItemId", itemId)
                .put("PositionTicks", ticks)
                .put("IsPaused", isPaused)
                .put("PlayMethod", "DirectPlay")
                .toString()
            val req = Request.Builder()
                .url("${session.serverUrl}/Sessions/Playing/Progress")
                .header("X-Emby-Token", session.accessToken)
                .header("Authorization", "MediaBrowser Token=\"${session.accessToken}\"")
                .post(body.toRequestBody(jsonMedia))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 204) {
                    throw IOException("Jellyfin progress update failed: HTTP ${resp.code}")
                }
            }
        }
    }

    // ==================== 2. MANGABAKA TRACKING ====================

    suspend fun syncMangaBakaProgress(
        apiBaseUrl: String = "https://api.mangabaka.org/v1",
        accessToken: String,
        seriesId: String,
        chapterNumber: Int,
        status: String = "reading"
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject()
                .put("status", status)
                .put("chapters_read", chapterNumber)
                .toString()
            val req = Request.Builder()
                .url("${apiBaseUrl.trimEnd('/')}/library/$seriesId")
                .header("Authorization", "Bearer ${accessToken.trim()}")
                .header("User-Agent", "KizaKu/0.8.1")
                .patch(payload.toRequestBody(jsonMedia))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("MangaBaka sync HTTP ${resp.code}")
                true
            }
        }
    }

    // ==================== 3. DISCORD "NOW PLAYING" ====================

    fun buildDiscordActivityJson(state: DiscordNowPlaying): String {
        val nowSec = System.currentTimeMillis() / 1000L
        val posSec = (state.positionMs / 1000L).coerceAtLeast(0L)
        val durSec = (state.durationMs / 1000L).coerceAtLeast(0L)
        val activity = JSONObject()
            .put("name", "KizaKu")
            .put("type", 3) // Watching
            .put("details", state.title)
            .put("state", if (state.isPlaying) state.subtitle else "Paused · ${state.subtitle}")

        if (state.isPlaying && durSec > posSec) {
            activity.put(
                "timestamps",
                JSONObject()
                    .put("start", nowSec - posSec)
                    .put("end", nowSec + (durSec - posSec))
            )
        }
        val assets = JSONObject().put("large_text", "KizaKu v0.8.1")
        if (!state.posterUrl.isNullOrBlank()) {
            assets.put("large_image", state.posterUrl)
        }
        activity.put("assets", assets)
        return activity.toString()
    }

    suspend fun publishDiscordWebhookPresence(
        relayEndpointUrl: String,
        bearerToken: String?,
        state: DiscordNowPlaying
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val reqBuilder = Request.Builder()
                .url(relayEndpointUrl.trim())
                .header("User-Agent", "KizaKu/0.8.1")
                .post(buildDiscordActivityJson(state).toRequestBody(jsonMedia))
            if (!bearerToken.isNullOrBlank()) {
                reqBuilder.header("Authorization", "Bearer ${bearerToken.trim()}")
            }
            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Discord RPC relay HTTP ${resp.code}")
                true
            }
        }
    }
}

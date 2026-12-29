// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.core.debrid

import com.kestrel.core.network.KestrelHeaderSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

enum class DebridProvider(
    val displayName: String,
    val baseUrl: String,
    val tokenHelpUrl: String
) {
    REAL_DEBRID("Real-Debrid", "https://api.real-debrid.com/rest/1.0", "https://real-debrid.com/apitoken"),
    ALL_DEBRID("AllDebrid", "https://api.alldebrid.com/v4", "https://alldebrid.com/apikeys/"),
    PREMIUMIZE("Premiumize", "https://www.premiumize.me/api", "https://www.premiumize.me/account"),
    TORBOX("TorBox", "https://api.torbox.app/v1/api", "https://torbox.app/settings")
}

data class DebridAccountStatus(
    val provider: DebridProvider,
    val username: String,
    val isPremium: Boolean,
    val expirationIso: String = "",
    val statusMessage: String = "Connected"
)

data class DebridResolvedStream(
    val provider: DebridProvider,
    val filename: String,
    val directUrl: String,
    val fileSizeBytes: Long = 0L
)

/**
 * Multi-provider Debrid client (Real-Debrid, AllDebrid, Premiumize, TorBox).
 * Never fabricates premium/cached status and never logs API tokens.
 */
@Singleton
class DebridManager @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    companion object {
        private val VIDEO_EXTENSIONS = setOf("mkv", "mp4", "m4v", "webm", "mov", "avi", "ts", "m2ts")
        private val BTIH_REGEX = Regex("""urn:btih:([A-Za-z0-9]{32,40})""", RegexOption.IGNORE_CASE)
    }

    suspend fun verifyAccount(
        provider: DebridProvider,
        apiKey: String
    ): Result<DebridAccountStatus> = withContext(Dispatchers.IO) {
        val token = apiKey.trim()
        if (token.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("${provider.displayName} API key cannot be empty."))
        }
        runCatching {
            when (provider) {
                DebridProvider.REAL_DEBRID -> verifyRealDebrid(token)
                DebridProvider.ALL_DEBRID -> verifyAllDebrid(token)
                DebridProvider.PREMIUMIZE -> verifyPremiumize(token)
                DebridProvider.TORBOX -> verifyTorBox(token)
            }
        }
    }

    suspend fun resolveMagnet(
        provider: DebridProvider,
        apiKey: String,
        magnetOrHash: String
    ): Result<DebridResolvedStream> = withContext(Dispatchers.IO) {
        val token = apiKey.trim()
        if (token.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Configure ${provider.displayName} API key first."))
        }
        val magnet = normalizeMagnet(magnetOrHash)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid magnet link or infoHash."))
        runCatching {
            when (provider) {
                DebridProvider.REAL_DEBRID -> resolveRealDebridMagnet(token, magnet)
                DebridProvider.ALL_DEBRID -> resolveAllDebridMagnet(token, magnet)
                DebridProvider.PREMIUMIZE -> resolvePremiumizeMagnet(token, magnet)
                DebridProvider.TORBOX -> resolveTorBoxMagnet(token, magnet)
            }
        }
    }

    private fun verifyRealDebrid(token: String): DebridAccountStatus {
        val json = getJson("${DebridProvider.REAL_DEBRID.baseUrl}/user", "Bearer $token", "Real-Debrid")
        val username = json.optString("username").ifBlank { "RD User" }
        val type = json.optString("type").lowercase(Locale.US)
        val exp = json.optString("expiration").take(10)
        return DebridAccountStatus(
            provider = DebridProvider.REAL_DEBRID,
            username = username,
            isPremium = type == "premium",
            expirationIso = exp,
            statusMessage = if (type == "premium") "Premium active" else "Free account (premium required for instant links)"
        )
    }

    private fun verifyAllDebrid(token: String): DebridAccountStatus {
        val url = "${DebridProvider.ALL_DEBRID.baseUrl}/user?agent=KizaKu&apikey=${URLEncoder.encode(token, "UTF-8")}"
        val root = getJson(url, providerLabel = "AllDebrid")
        if (root.optString("status") != "success") {
            val msg = root.optJSONObject("error")?.optString("message").orEmpty().ifBlank { "Invalid AllDebrid API key." }
            throw IOException(msg)
        }
        val user = root.optJSONObject("data")?.optJSONObject("user") ?: JSONObject()
        val isPremium = user.optBoolean("isPremium", false)
        val premiumUntil = user.optLong("premiumUntil", 0L)
        return DebridAccountStatus(
            provider = DebridProvider.ALL_DEBRID,
            username = user.optString("username").ifBlank { "AllDebrid User" },
            isPremium = isPremium,
            expirationIso = formatEpochSeconds(premiumUntil),
            statusMessage = if (isPremium) "Premium active" else "Free account"
        )
    }

    private fun verifyPremiumize(token: String): DebridAccountStatus {
        val url = "${DebridProvider.PREMIUMIZE.baseUrl}/account/info?apikey=${URLEncoder.encode(token, "UTF-8")}"
        val root = getJson(url, providerLabel = "Premiumize")
        if (root.optString("status") != "success") {
            throw IOException(root.optString("message").ifBlank { "Invalid Premiumize API key." })
        }
        val customer = root.optString("customer_id").ifBlank { "Premiumize User" }
        val premiumUntil = root.optLong("premium_until", 0L)
        val isPremium = premiumUntil > System.currentTimeMillis() / 1000L
        return DebridAccountStatus(
            provider = DebridProvider.PREMIUMIZE,
            username = customer,
            isPremium = isPremium,
            expirationIso = formatEpochSeconds(premiumUntil),
            statusMessage = if (isPremium) "Premium active" else "Account expired or free"
        )
    }

    private fun verifyTorBox(token: String): DebridAccountStatus {
        val root = getJson("${DebridProvider.TORBOX.baseUrl}/user/me", "Bearer $token", "TorBox")
        if (!root.optBoolean("success", false)) {
            throw IOException(root.optString("detail").ifBlank { "Invalid TorBox API token." })
        }
        val data = root.optJSONObject("data") ?: JSONObject()
        val plan = data.optInt("plan", 0)
        val isPremium = plan > 0 || data.optBoolean("is_subscribed", false)
        return DebridAccountStatus(
            provider = DebridProvider.TORBOX,
            username = data.optString("email").ifBlank { "TorBox User" },
            isPremium = isPremium,
            expirationIso = data.optString("premium_expires_at").take(10),
            statusMessage = if (isPremium) "Plan active" else "Free tier"
        )
    }

    private fun resolveRealDebridMagnet(token: String, magnet: String): DebridResolvedStream {
        val addBody = FormBody.Builder().add("magnet", magnet).build()
        val added = postForm("${DebridProvider.REAL_DEBRID.baseUrl}/torrents/addMagnet", addBody, "Bearer $token", "Real-Debrid")
        val torrentId = added.optString("id").takeIf { it.isNotBlank() }
            ?: throw IOException("Real-Debrid did not return a torrent ID.")
        try {
            val info = getJson("${DebridProvider.REAL_DEBRID.baseUrl}/torrents/info/$torrentId", "Bearer $token", "Real-Debrid")
            val bestFileId = pickBestVideoFileId(info.optJSONArray("files"))
            val selectBody = FormBody.Builder()
                .add("files", bestFileId?.toString() ?: "all")
                .build()
            postForm("${DebridProvider.REAL_DEBRID.baseUrl}/torrents/selectFiles/$torrentId", selectBody, "Bearer $token", "Real-Debrid")

            val updated = getJson("${DebridProvider.REAL_DEBRID.baseUrl}/torrents/info/$torrentId", "Bearer $token", "Real-Debrid")
            val status = updated.optString("status").lowercase(Locale.US)
            val links = updated.optJSONArray("links")
            if (links == null || links.length() == 0) {
                throw IOException("Torrent is not cached on Real-Debrid yet (status: $status).")
            }
            val chosenLink = pickBestRdLink(links, updated.optJSONArray("files"))
            if (chosenLink.isBlank()) throw IOException("Real-Debrid returned no selectable link.")

            val unrestrictBody = FormBody.Builder().add("link", chosenLink).build()
            val unrestricted = postForm("${DebridProvider.REAL_DEBRID.baseUrl}/unrestrict/link", unrestrictBody, "Bearer $token", "Real-Debrid")
            val directUrl = unrestricted.optString("download").trim()
            if (!directUrl.startsWith("http", ignoreCase = true)) {
                throw IOException("Real-Debrid failed to unrestrict stream URL.")
            }
            return DebridResolvedStream(
                provider = DebridProvider.REAL_DEBRID,
                filename = unrestricted.optString("filename", "stream.mp4"),
                directUrl = directUrl,
                fileSizeBytes = unrestricted.optLong("filesize", 0L)
            )
        } catch (err: Throwable) {
            deleteQuietly("${DebridProvider.REAL_DEBRID.baseUrl}/torrents/delete/$torrentId", "Bearer $token")
            throw err
        }
    }

    private fun resolveAllDebridMagnet(token: String, magnet: String): DebridResolvedStream {
        val body = FormBody.Builder()
            .add("magnets[]", magnet)
            .build()
        val encKey = URLEncoder.encode(token, "UTF-8")
        val upload = postForm("${DebridProvider.ALL_DEBRID.baseUrl}/magnet/upload?agent=KizaKu&apikey=$encKey", body, providerLabel = "AllDebrid")
        val magnetObj = upload.optJSONObject("data")?.optJSONArray("magnets")?.optJSONObject(0)
            ?: throw IOException("AllDebrid upload failed.")
        val magnetId = magnetObj.optInt("id", -1)
        val status = getJson("${DebridProvider.ALL_DEBRID.baseUrl}/magnet/status?agent=KizaKu&apikey=$encKey&id=$magnetId", providerLabel = "AllDebrid")
        val magData = status.optJSONObject("data")?.optJSONObject("magnets") ?: JSONObject()
        val ready = magData.optBoolean("ready", false) || magData.optString("status").equals("Ready", ignoreCase = true)
        if (!ready) {
            throw IOException("Torrent is not cached on AllDebrid yet (${magData.optString("status", "pending")}).")
        }
        val bestLink = pickBestAllDebridLink(magData.optJSONArray("links"))
        if (bestLink.isBlank()) throw IOException("AllDebrid returned no playable video links.")
        val unlocked = getJson(
            "${DebridProvider.ALL_DEBRID.baseUrl}/link/unlock?agent=KizaKu&apikey=$encKey&link=${URLEncoder.encode(bestLink, "UTF-8")}",
            providerLabel = "AllDebrid"
        )
        val data = unlocked.optJSONObject("data") ?: throw IOException("AllDebrid unlock failed.")
        val directUrl = data.optString("link").trim()
        if (!directUrl.startsWith("http", ignoreCase = true)) {
            throw IOException("AllDebrid did not return a direct stream URL.")
        }
        return DebridResolvedStream(
            provider = DebridProvider.ALL_DEBRID,
            filename = data.optString("filename", "stream.mp4"),
            directUrl = directUrl,
            fileSizeBytes = data.optLong("filesize", 0L)
        )
    }

    private fun resolvePremiumizeMagnet(token: String, magnet: String): DebridResolvedStream {
        val body = FormBody.Builder()
            .add("apikey", token)
            .add("src", magnet)
            .build()
        val dl = postForm("${DebridProvider.PREMIUMIZE.baseUrl}/transfer/directdl", body, providerLabel = "Premiumize")
        if (dl.optString("status") != "success") {
            throw IOException(dl.optString("message").ifBlank { "Torrent is not cached on Premiumize." })
        }
        val content = dl.optJSONArray("content") ?: throw IOException("Premiumize returned no files.")
        var best: JSONObject? = null
        var bestSize = -1L
        for (i in 0 until content.length()) {
            val f = content.optJSONObject(i) ?: continue
            val path = f.optString("path", "")
            val size = f.optLong("size", 0L)
            if (isVideoFilename(path) && !isSampleFilename(path) && size > bestSize) {
                bestSize = size
                best = f
            }
        }
        val target = best ?: content.optJSONObject(0) ?: throw IOException("Premiumize empty file list.")
        val url = target.optString("stream_link").ifBlank { target.optString("link") }.trim()
        if (!url.startsWith("http", ignoreCase = true)) {
            throw IOException("Premiumize did not return a playable URL.")
        }
        return DebridResolvedStream(
            provider = DebridProvider.PREMIUMIZE,
            filename = target.optString("path", "stream.mp4").substringAfterLast('/'),
            directUrl = url,
            fileSizeBytes = target.optLong("size", 0L)
        )
    }

    private fun resolveTorBoxMagnet(token: String, magnet: String): DebridResolvedStream {
        val body = FormBody.Builder()
            .add("magnet", magnet)
            .add("seed", "1")
            .build()
        val create = postForm("${DebridProvider.TORBOX.baseUrl}/torrents/createtorrent", body, "Bearer $token", "TorBox")
        val torrentId = create.optJSONObject("data")?.optInt("torrent_id")
            ?: throw IOException(create.optString("detail").ifBlank { "TorBox create failed." })
        val list = getJson("${DebridProvider.TORBOX.baseUrl}/torrents/mylist?id=$torrentId", "Bearer $token", "TorBox")
        val torrent = list.optJSONObject("data") ?: throw IOException("TorBox torrent lookup failed.")
        val files = torrent.optJSONArray("files") ?: throw IOException("TorBox torrent has no files yet.")
        var chosenFile: JSONObject? = null
        var bestSize = -1L
        for (i in 0 until files.length()) {
            val f = files.optJSONObject(i) ?: continue
            val name = f.optString("short_name", f.optString("name", ""))
            val size = f.optLong("size", 0L)
            if (isVideoFilename(name) && !isSampleFilename(name) && size > bestSize) {
                bestSize = size
                chosenFile = f
            }
        }
        val finalFile = chosenFile ?: files.optJSONObject(0) ?: throw IOException("TorBox empty file list.")
        val fileId = finalFile.optInt("id")
        val dl = getJson(
            "${DebridProvider.TORBOX.baseUrl}/torrents/requestdl?token=${URLEncoder.encode(token, "UTF-8")}&torrent_id=$torrentId&file_id=$fileId&zip_link=false",
            providerLabel = "TorBox"
        )
        val url = dl.optString("data").trim()
        if (!url.startsWith("http", ignoreCase = true)) {
            throw IOException(dl.optString("detail").ifBlank { "TorBox download link not ready yet." })
        }
        return DebridResolvedStream(
            provider = DebridProvider.TORBOX,
            filename = finalFile.optString("short_name", finalFile.optString("name", "stream.mp4")),
            directUrl = url,
            fileSizeBytes = finalFile.optLong("size", 0L)
        )
    }

    private fun normalizeMagnet(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.startsWith("magnet:", ignoreCase = true) && BTIH_REGEX.containsMatchIn(trimmed)) {
            return trimmed
        }
        val clean = trimmed.lowercase(Locale.US).replace(Regex("[^a-f0-9]"), "")
        return if (clean.length == 40 || clean.length == 32) "magnet:?xt=urn:btih:$clean" else null
    }

    private fun pickBestVideoFileId(files: JSONArray?): Int? {
        if (files == null || files.length() == 0) return null
        var bestVideoId: Int? = null
        var bestVideoSize = -1L
        var fallbackId: Int? = null
        var fallbackSize = -1L
        for (i in 0 until files.length()) {
            val obj = files.optJSONObject(i) ?: continue
            val id = obj.optInt("id", -1)
            if (id <= 0) continue
            val path = obj.optString("path", "")
            val bytes = obj.optLong("bytes", 0L)
            if (isVideoFilename(path) && !isSampleFilename(path) && bytes > bestVideoSize) {
                bestVideoSize = bytes
                bestVideoId = id
            }
            if (bytes > fallbackSize) {
                fallbackSize = bytes
                fallbackId = id
            }
        }
        return bestVideoId ?: fallbackId
    }

    private fun pickBestRdLink(links: JSONArray, files: JSONArray?): String {
        if (links.length() == 1) return links.optString(0).orEmpty()
        if (files != null && files.length() > 0) {
            val selectedFiles = mutableListOf<JSONObject>()
            for (i in 0 until files.length()) {
                val obj = files.optJSONObject(i) ?: continue
                if (obj.optInt("selected", 0) == 1) selectedFiles.add(obj)
            }
            if (selectedFiles.size == links.length()) {
                var bestIdx = 0
                var bestBytes = -1L
                for (i in selectedFiles.indices) {
                    val f = selectedFiles[i]
                    val path = f.optString("path", "")
                    val bytes = f.optLong("bytes", 0L)
                    if (isVideoFilename(path) && !isSampleFilename(path) && bytes > bestBytes) {
                        bestBytes = bytes
                        bestIdx = i
                    }
                }
                val candidate = links.optString(bestIdx).orEmpty()
                if (candidate.isNotBlank()) return candidate
            }
        }
        return links.optString(0).orEmpty()
    }

    private fun pickBestAllDebridLink(links: JSONArray?): String {
        if (links == null || links.length() == 0) return ""
        var bestLink = ""
        var bestSize = -1L
        for (i in 0 until links.length()) {
            val obj = links.optJSONObject(i) ?: continue
            val filename = obj.optString("filename", "")
            val size = obj.optLong("size", 0L)
            val link = obj.optString("link").trim()
            if (link.isBlank()) continue
            if (isVideoFilename(filename) && !isSampleFilename(filename) && size > bestSize) {
                bestSize = size
                bestLink = link
            }
        }
        return bestLink.ifBlank { links.optJSONObject(0)?.optString("link").orEmpty() }
    }

    private fun isVideoFilename(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase(Locale.US) in VIDEO_EXTENSIONS

    private fun isSampleFilename(name: String): Boolean {
        val lower = name.substringAfterLast('/').lowercase(Locale.US)
        return lower.contains("sample") && !lower.contains("sampler")
    }

    private fun formatEpochSeconds(epochSec: Long): String {
        if (epochSec <= 0L) return ""
        return runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            sdf.format(Date(epochSec * 1000L))
        }.getOrDefault("")
    }

    private fun mapHttpError(providerLabel: String, code: Int, rawBody: String): String {
        val jsonMsg = runCatching {
            val j = JSONObject(rawBody)
            j.optString("error").ifBlank { j.optString("message").ifBlank { j.optString("detail") } }
        }.getOrDefault("")
        return when (code) {
            401 -> "$providerLabel authentication failed (invalid or revoked API key)."
            403 -> "$providerLabel access denied (active premium required). ${jsonMsg.take(100)}".trim()
            429 -> "$providerLabel rate limit reached. Please retry shortly."
            451 -> "$providerLabel unavailable for legal reasons (HTTP 451)."
            else -> "$providerLabel HTTP $code${if (jsonMsg.isNotBlank()) ": ${jsonMsg.take(140)}" else ""}"
        }
    }

    private fun deleteQuietly(url: String, auth: String) {
        runCatching {
            val req = Request.Builder()
                .url(url)
                .delete()
                .header("Authorization", auth)
                .header("User-Agent", KestrelHeaderSanitizer.CHROME_DESKTOP_UA)
                .build()
            okHttpClient.newCall(req).execute().close()
        }
    }

    private fun getJson(url: String, auth: String? = null, providerLabel: String = "Debrid"): JSONObject {
        val rb = Request.Builder()
            .url(url)
            .header("User-Agent", KestrelHeaderSanitizer.CHROME_DESKTOP_UA)
            .header("Accept", "application/json")
        if (!auth.isNullOrBlank()) rb.header("Authorization", auth)
        okHttpClient.newCall(rb.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException(mapHttpError(providerLabel, resp.code, raw))
            return if (raw.isBlank()) JSONObject() else JSONObject(raw)
        }
    }

    private fun postForm(url: String, body: FormBody, auth: String? = null, providerLabel: String = "Debrid"): JSONObject {
        val rb = Request.Builder()
            .url(url)
            .post(body)
            .header("User-Agent", KestrelHeaderSanitizer.CHROME_DESKTOP_UA)
            .header("Accept", "application/json")
        if (!auth.isNullOrBlank()) rb.header("Authorization", auth)
        okHttpClient.newCall(rb.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful && resp.code != 204) throw IOException(mapHttpError(providerLabel, resp.code, raw))
            return if (raw.isBlank()) JSONObject() else JSONObject(raw)
        }
    }
}

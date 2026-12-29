// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.data.telegram

import com.kestrel.core.diag.KestrelCrashAndLogcatManager
import com.kestrel.core.network.KestrelHeaderSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class TelegramBotInfo(
    val valid: Boolean,
    val id: Long = 0L,
    val username: String = "",
    val firstName: String = "",
    val error: String? = null
)

data class TelegramMovieResult(
    val messageId: Long,
    val title: String,
    val quality: String,
    val sizeLabel: String,
    val streamOrMagnetUrl: String,
    val sourceBot: String,
    val thumbnailUrl: String = "",
    val durationLabel: String = "",
    val viewsLabel: String = "",
    val fileId: String = "",
    val fileSizeBytes: Long = 0L,
    val isVideo: Boolean = false
)

data class TelegramChannelSnapshot(
    val handle: String,
    val title: String,
    val subscribersLabel: String = "",
    val description: String = "",
    val avatarUrl: String = "",
    val items: List<TelegramMovieResult> = emptyList(),
    val nextBeforeId: Long? = null,
    val isPrivateOrUnavailable: Boolean = false,
    val message: String? = null
)

/**
 * Real Telegram public channel reader + Bot API client.
 * - Never hardcodes credentials, never logs tokens, and honestly reports
 *   private/unavailable channels and Telegram's 20 MB Bot API `getFile` limit.
 */
@Singleton
class TelegramBotMovieSearch @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    companion object {
        const val DEFAULT_BOT_API_BASE_URL = "https://api.telegram.org"
        const val BOT_API_MAX_FILE_BYTES = 20L * 1024L * 1024L
        const val LOCAL_BOT_API_MAX_FILE_BYTES = 2000L * 1024L * 1024L
        private val handleRegex = Regex("""^[A-Za-z][A-Za-z0-9_]{3,31}$""")
        private val urlRegex = Regex("""(https?://[^\s"'<>]+|magnet:\?xt=urn:btih:[A-Za-z0-9]{32,40}[^\s"'<>]*)""", RegexOption.IGNORE_CASE)
        private val qualityRegex = Regex("""\b(2160p|4K|1440p|1080p|720p|480p|HDRip|WEB-DL|WEBRip|BluRay)\b""", RegexOption.IGNORE_CASE)
        private val sizeRegex = Regex("""\b\d+(?:\.\d+)?\s?(?:GB|MB)\b""", RegexOption.IGNORE_CASE)
        private val postSplitRegex = Regex("""<div class="tgme_widget_message_wrap""")
        private val postIdRegex = Regex("""data-post="[^"]+/(\d+)"""")
        private val textRegex = Regex("""<div class="tgme_widget_message_text[^>]*>(.*?)</div>""", RegexOption.DOT_MATCHES_ALL)
        private val videoSrcRegex = Regex("""<video[^>]+src="([^"]+)"""")
        private val thumbRegex = Regex("""tgme_widget_message_video_thumb[^>]*background-image:url\('([^']+)'\)""")
        private val durationRegex = Regex("""<time class="message_video_duration"[^>]*>([^<]+)</time>""")
        private val viewsRegex = Regex("""<span class="tgme_widget_message_views">([^<]+)</span>""")
        private val titleRegex = Regex("""<div class="tgme_channel_info_header_title"[^>]*><span[^>]*>(.*?)</span>""", RegexOption.DOT_MATCHES_ALL)
        private val subsRegex = Regex("""<div class="tgme_channel_info_counter"[^>]*><span class="counter_value">([^<]+)</span>""")
        private val descRegex = Regex("""<div class="tgme_channel_info_description"[^>]*>(.*?)</div>""", RegexOption.DOT_MATCHES_ALL)
        private val avatarRegex = Regex("""<img class="tgme_page_photo_image"[^>]+src="([^"]+)"""")
        private val brTagRegex = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
        private val htmlTagRegex = Regex("""<[^>]+>""")
        private val wsRegex = Regex("""[ \t]+""")
    }

    private fun normalizeApiBaseUrl(customApiBaseUrl: String): String {
        val raw = customApiBaseUrl.trim().trimEnd('/')
        if (raw.isEmpty()) return DEFAULT_BOT_API_BASE_URL
        if (!raw.startsWith("http://", ignoreCase = true) && !raw.startsWith("https://", ignoreCase = true)) {
            throw IOException("Custom Telegram Bot API URL must start with http:// or https://.")
        }
        return raw
    }

    private fun isLocalBotApiServer(apiBase: String): Boolean {
        val lower = apiBase.lowercase(Locale.US).trimEnd('/')
        return lower != DEFAULT_BOT_API_BASE_URL
    }

    private fun safeErrMsg(raw: String?): String =
        KestrelHeaderSanitizer.redactSecrets(raw.orEmpty())

    suspend fun validateBotToken(
        botToken: String,
        customApiBaseUrl: String = ""
    ): TelegramBotInfo = withContext(Dispatchers.IO) {
        val token = botToken.trim()
        if (!token.contains(':') || token.length < 20) {
            return@withContext TelegramBotInfo(valid = false, error = "Bot token format looks invalid.")
        }
        runCatching {
            val apiBase = normalizeApiBaseUrl(customApiBaseUrl)
            val req = Request.Builder()
                .url("$apiBase/bot$token/getMe")
                .header("User-Agent", KestrelHeaderSanitizer.CHROME_MOBILE_UA)
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val root = runCatching { JSONObject(raw) }.getOrNull()
                if (!resp.isSuccessful || root?.optBoolean("ok", false) != true) {
                    val desc = safeErrMsg(root?.optString("description").orEmpty().ifBlank { "HTTP ${resp.code}" })
                    TelegramBotInfo(valid = false, error = "Telegram rejected token: $desc")
                } else {
                    val result = root.optJSONObject("result") ?: JSONObject()
                    TelegramBotInfo(
                        valid = true,
                        id = result.optLong("id", 0L),
                        username = result.optString("username"),
                        firstName = result.optString("first_name")
                    )
                }
            }
        }.getOrElse { err ->
            TelegramBotInfo(
                valid = false,
                error = safeErrMsg(err.message).ifBlank { "Unable to reach Telegram Bot API." }
            )
        }
    }

    suspend fun resolveBotFileDownloadUrl(
        botToken: String,
        fileId: String,
        knownFileSizeBytes: Long = 0L,
        customApiBaseUrl: String = "",
        streamProxyUrl: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val token = botToken.trim()
            val id = fileId.trim()
            if (token.isEmpty() || id.isEmpty()) {
                throw IOException("Bot token and file ID are required.")
            }
            val apiBase = normalizeApiBaseUrl(customApiBaseUrl)
            val isLocalServer = isLocalBotApiServer(apiBase)
            val maxAllowedBytes = if (isLocalServer) LOCAL_BOT_API_MAX_FILE_BYTES else BOT_API_MAX_FILE_BYTES

            if (!isLocalServer && knownFileSizeBytes > BOT_API_MAX_FILE_BYTES) {
                KestrelCrashAndLogcatManager.logDiagnostic(
                    component = "TelegramBot",
                    provider = "Telegram",
                    operation = "resolveFile",
                    status = "REJECTED_TOO_BIG",
                    details = "size=${formatFileSize(knownFileSizeBytes)} limit=20MB mode=cloud"
                )
                throw IOException(
                    "File is ${formatFileSize(knownFileSizeBytes)}, which exceeds Telegram's 20 MB hosted Bot API limit. " +
                        "Configure a self-hosted local Telegram Bot API server (--local, supports up to 2 GB) " +
                        "with an HTTP Range stream proxy in Bot Config, or open the file in Telegram."
                )
            }

            val encodedId = URLEncoder.encode(id, "UTF-8")
            val req = Request.Builder()
                .url("$apiBase/bot$token/getFile?file_id=$encodedId")
                .header("User-Agent", KestrelHeaderSanitizer.CHROME_MOBILE_UA)
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val root = runCatching { JSONObject(raw) }.getOrNull()
                if (!resp.isSuccessful || root?.optBoolean("ok", false) != true) {
                    val desc = safeErrMsg(root?.optString("description").orEmpty().ifBlank { "HTTP ${resp.code}" })
                    if (desc.contains("file is too big", ignoreCase = true) && !isLocalServer) {
                        throw IOException(
                            "Telegram Bot API limit reached: hosted api.telegram.org cannot stream files larger than 20 MB. " +
                                "Configure a self-hosted local Telegram Bot API server (--local, up to 2 GB) " +
                                "plus an HTTP Range stream proxy URL in Bot Config."
                        )
                    }
                    throw IOException("Telegram getFile failed: $desc")
                }
                val result = root.optJSONObject("result") ?: throw IOException("Empty getFile response.")
                val size = result.optLong("file_size", knownFileSizeBytes)
                if (size > maxAllowedBytes) {
                    throw IOException(
                        "File exceeds ${if (isLocalServer) "2 GB local" else "20 MB hosted"} Telegram Bot API limit (${formatFileSize(size)})."
                    )
                }
                val filePath = result.optString("file_path").trim()
                if (filePath.isEmpty()) throw IOException("Telegram did not return a downloadable file_path.")

                if (filePath.startsWith("/")) {
                    // Self-hosted telegram-bot-api --local returns an absolute local filesystem path
                    // rather than an HTTP file URL. Route through a user-configured HTTP Range proxy
                    // so ExoPlayer can seek and stream without buffering the entire file into memory.
                    val cleanProxy = streamProxyUrl.trim().trimEnd('/')
                    if (cleanProxy.isNotEmpty() &&
                        (cleanProxy.startsWith("http://", ignoreCase = true) || cleanProxy.startsWith("https://", ignoreCase = true))
                    ) {
                        val encodedPath = URLEncoder.encode(filePath, "UTF-8")
                        val sep = if ('?' in cleanProxy) "&" else "?"
                        return@use "$cleanProxy${sep}file_id=$encodedId&path=$encodedPath"
                    }
                    throw IOException(
                        "Local Bot API server returned a filesystem path instead of an HTTP stream URL. " +
                            "Configure an HTTP Range stream proxy URL in Bot Config to stream large files (>20 MB) in ExoPlayer."
                    )
                }

                "$apiBase/file/bot$token/$filePath"
            }
        }.recoverCatching { err ->
            throw IOException(safeErrMsg(err.message).ifBlank { "Could not resolve Telegram file URL." })
        }
    }

    suspend fun fetchPublicChannelFeed(
        channelInput: String,
        beforePostId: Long? = null
    ): Result<TelegramChannelSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val handle = extractChannelHandle(channelInput)
                ?: throw IllegalArgumentException("Enter a valid public Telegram link or @username.")
            val url = buildString {
                append("https://t.me/s/").append(handle)
                if (beforePostId != null && beforePostId > 0L) append("?before=").append(beforePostId)
            }
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", KestrelHeaderSanitizer.CHROME_DESKTOP_UA)
                .header("Accept", "text/html,application/xhtml+xml")
                .build()
            val html = okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Telegram returned HTTP ${resp.code} for @$handle.")
                }
                resp.body?.string().orEmpty()
            }
            if (!html.contains("tgme_widget_message_wrap")) {
                // Telegram disables t.me/s/ web previews for some public channels while keeping
                // the public profile page https://t.me/<handle> reachable. Fetch profile metadata
                // so we distinguish "preview disabled" from truly private/non-existent handles.
                val profileReq = Request.Builder()
                    .url("https://t.me/$handle")
                    .header("User-Agent", KestrelHeaderSanitizer.CHROME_DESKTOP_UA)
                    .header("Accept", "text/html,application/xhtml+xml")
                    .build()
                val profileHtml = runCatching {
                    okHttpClient.newCall(profileReq).execute().use { r ->
                        if (r.isSuccessful) r.body?.string().orEmpty() else ""
                    }
                }.getOrDefault("")
                val profileTitle = Regex("""<div class="tgme_page_title"[^>]*>.*?<span[^>]*>(.*?)</span>""", RegexOption.DOT_MATCHES_ALL)
                    .find(profileHtml)?.groupValues?.getOrNull(1)?.let(::cleanHtmlText).orEmpty()
                val profileExtra = Regex("""<div class="tgme_page_extra"[^>]*>(.*?)</div>""", RegexOption.DOT_MATCHES_ALL)
                    .find(profileHtml)?.groupValues?.getOrNull(1)?.let(::cleanHtmlText).orEmpty()
                val profileDesc = Regex("""<div class="tgme_page_description"[^>]*>(.*?)</div>""", RegexOption.DOT_MATCHES_ALL)
                    .find(profileHtml)?.groupValues?.getOrNull(1)?.let(::cleanHtmlText).orEmpty()
                val profileAvatar = avatarRegex.find(profileHtml)?.groupValues?.getOrNull(1).orEmpty()
                val hasPublicProfile = profileTitle.isNotBlank() || profileExtra.isNotBlank()
                return@runCatching TelegramChannelSnapshot(
                    handle = handle,
                    title = profileTitle.ifBlank { "@$handle" },
                    subscribersLabel = profileExtra,
                    description = profileDesc,
                    avatarUrl = profileAvatar,
                    isPrivateOrUnavailable = true,
                    message = if (hasPublicProfile) {
                        "Public channel found, but Telegram disabled web preview posts (t.me/s/$handle). Add your Bot as Admin and forward/post videos, or open it in Telegram."
                    } else {
                        "Channel is private, invite-only, or has no public web preview posts."
                    }
                )
            }

            val title = titleRegex.find(html)?.groupValues?.getOrNull(1)?.let(::cleanHtmlText).orEmpty().ifBlank { "@$handle" }
            val subscribers = subsRegex.find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val description = descRegex.find(html)?.groupValues?.getOrNull(1)?.let(::cleanHtmlText).orEmpty()
            val avatar = avatarRegex.find(html)?.groupValues?.getOrNull(1).orEmpty()

            val chunks = postSplitRegex.split(html).drop(1)
            val items = mutableListOf<TelegramMovieResult>()
            var minPostId = Long.MAX_VALUE
            for (chunk in chunks) {
                val postId = postIdRegex.find(chunk)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: continue
                if (postId < minPostId) minPostId = postId
                val textHtml = textRegex.find(chunk)?.groupValues?.getOrNull(1).orEmpty()
                val cleanedText = cleanHtmlText(textHtml)
                val videoSrc = videoSrcRegex.find(chunk)?.groupValues?.getOrNull(1).orEmpty()
                val matchUrl = urlRegex.find(cleanedText)?.value.orEmpty()
                val playableUrl = videoSrc.ifBlank { matchUrl }
                if (playableUrl.isBlank() && cleanedText.isBlank()) continue

                val thumb = thumbRegex.find(chunk)?.groupValues?.getOrNull(1).orEmpty()
                val duration = durationRegex.find(chunk)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                val views = viewsRegex.find(chunk)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                val displayTitle = cleanedText.lineSequence().firstOrNull { it.isNotBlank() }?.take(120) ?: "Post #$postId"
                val quality = qualityRegex.find(cleanedText)?.value?.uppercase(Locale.US) ?: if (videoSrc.isNotBlank()) "VIDEO" else "POST"
                val size = sizeRegex.find(cleanedText)?.value?.uppercase(Locale.US).orEmpty()
                val isVideoItem = videoSrc.isNotBlank() || duration.isNotBlank()

                items += TelegramMovieResult(
                    messageId = postId,
                    title = displayTitle,
                    quality = quality,
                    sizeLabel = size.ifBlank { "Telegram" },
                    streamOrMagnetUrl = playableUrl,
                    sourceBot = "@$handle",
                    thumbnailUrl = thumb,
                    durationLabel = duration,
                    viewsLabel = views,
                    isVideo = isVideoItem
                )
            }
            TelegramChannelSnapshot(
                handle = handle,
                title = title,
                subscribersLabel = subscribers,
                description = description,
                avatarUrl = avatar,
                items = items.reversed(),
                nextBeforeId = if (minPostId != Long.MAX_VALUE && items.size >= 5) minPostId else null,
                isPrivateOrUnavailable = false
            )
        }
    }

    /**
     * Reads recent videos/documents/links sent directly to your bot or posted to any
     * channel where your bot is an Admin (NO fake sendMessage self-echo loop).
     * Pass [customApiBaseUrl] if you run a self-hosted telegram-bot-api / WebStream proxy
     * to unlock files larger than Telegram's 20 MB hosted Bot API limit.
     */
    suspend fun fetchBotInboxUpdates(
        botToken: String,
        chatIdFilter: String = "",
        query: String = "",
        customApiBaseUrl: String = ""
    ): Result<List<TelegramMovieResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = botToken.trim()
            if (token.isEmpty()) throw IOException("Enter your BotFather token first.")
            val apiBase = normalizeApiBaseUrl(customApiBaseUrl)
            val botInfo = validateBotToken(token, apiBase)
            if (!botInfo.valid) throw IOException(botInfo.error ?: "Invalid BotFather token.")

            val req = Request.Builder()
                .url("$apiBase/bot$token/getUpdates?limit=100&timeout=0")
                .header("User-Agent", KestrelHeaderSanitizer.CHROME_MOBILE_UA)
                .build()
            val raw = okHttpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val desc = safeErrMsg(runCatching { JSONObject(body).optString("description") }.getOrDefault(""))
                    throw IOException("Telegram getUpdates HTTP ${resp.code}${if (desc.isNotBlank()) ": $desc" else ""}")
                }
                body
            }
            parseUpdates(raw, query.trim(), chatIdFilter.trim(), botInfo.username)
        }.recoverCatching { err ->
            throw IOException(safeErrMsg(err.message).ifBlank { "Telegram bot inbox fetch failed." })
        }
    }

    suspend fun searchViaBot(
        botToken: String,
        chatId: String,
        query: String,
        customApiBaseUrl: String = ""
    ): Result<List<TelegramMovieResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = botToken.trim()
            val targetChat = chatId.trim()
            val q = query.trim()
            if (token.isEmpty()) throw IOException("Telegram Bot API token is required.")
            if (targetChat.isEmpty()) throw IOException("Target chat/channel ID is required for Bot Search.")
            if (q.isEmpty()) throw IOException("Enter a search query.")

            val apiBase = normalizeApiBaseUrl(customApiBaseUrl)
            val botInfo = validateBotToken(token, apiBase)
            if (!botInfo.valid) {
                throw IOException(botInfo.error ?: "Invalid Telegram Bot API token.")
            }

            val sendBody = FormBody.Builder()
                .add("chat_id", targetChat)
                .add("text", q)
                .build()
            val sendReq = Request.Builder()
                .url("$apiBase/bot$token/sendMessage")
                .header("User-Agent", KestrelHeaderSanitizer.CHROME_MOBILE_UA)
                .post(sendBody)
                .build()
            okHttpClient.newCall(sendReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val desc = safeErrMsg(runCatching { JSONObject(raw).optString("description") }.getOrDefault(""))
                    throw IOException("Telegram sendMessage HTTP ${resp.code}${if (desc.isNotBlank()) ": $desc" else ""}")
                }
            }

            val updatesReq = Request.Builder()
                .url("$apiBase/bot$token/getUpdates?limit=50&timeout=4")
                .header("User-Agent", KestrelHeaderSanitizer.CHROME_MOBILE_UA)
                .build()
            val raw = okHttpClient.newCall(updatesReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val desc = safeErrMsg(runCatching { JSONObject(body).optString("description") }.getOrDefault(""))
                    throw IOException("Telegram getUpdates HTTP ${resp.code}${if (desc.isNotBlank()) ": $desc" else ""}")
                }
                body
            }
            parseUpdates(raw, q, targetChat, botInfo.username)
        }.recoverCatching { err ->
            throw IOException(safeErrMsg(err.message).ifBlank { "Telegram bot search failed." })
        }
    }

    private fun parseUpdates(
        rawJson: String,
        query: String,
        targetChatId: String,
        fallbackBotUsername: String
    ): List<TelegramMovieResult> {
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("result") ?: return emptyList()
        val lowerQ = query.lowercase(Locale.US)
        val out = mutableListOf<TelegramMovieResult>()
        for (i in 0 until arr.length()) {
            val upd = arr.optJSONObject(i) ?: continue
            val msg = upd.optJSONObject("message") ?: upd.optJSONObject("channel_post") ?: continue
            val chatId = msg.optJSONObject("chat")?.optString("id").orEmpty()
            val chatUsername = msg.optJSONObject("chat")?.optString("username").orEmpty()
            val cleanTarget = targetChatId.trim()
            val normalizedTarget = cleanTarget.removePrefix("@").lowercase(Locale.US)
            val normalizedChatId = chatId.removePrefix("-100").removePrefix("-")
            val normalizedTargetId = cleanTarget.removePrefix("-100").removePrefix("-")
            val chatMatches = cleanTarget.isBlank() ||
                chatId == cleanTarget ||
                (normalizedTargetId.isNotBlank() && normalizedTargetId.all(Char::isDigit) && normalizedChatId == normalizedTargetId) ||
                chatUsername.lowercase(Locale.US) == normalizedTarget
            if (!chatMatches) {
                continue
            }
            val videoObj = msg.optJSONObject("video")
            val docObj = msg.optJSONObject("document")
            val docMime = docObj?.optString("mime_type").orEmpty()
            val isVideoDoc = docObj != null && (docMime.startsWith("video/") || docObj.optString("file_name").lowercase(Locale.US).let {
                it.endsWith(".mp4") || it.endsWith(".mkv") || it.endsWith(".webm") || it.endsWith(".mov")
            })
            val mediaFileId = videoObj?.optString("file_id").orEmpty()
                .ifBlank { if (isVideoDoc) docObj?.optString("file_id").orEmpty() else "" }
            val mediaFileSize = videoObj?.optLong("file_size", 0L)
                ?: if (isVideoDoc) docObj?.optLong("file_size", 0L) ?: 0L else 0L
            val text = msg.optString("text").ifBlank { msg.optString("caption") }
                .ifBlank { docObj?.optString("file_name").orEmpty() }
            val matchUrl = urlRegex.find(text)?.value.orEmpty()
            if (matchUrl.isBlank() && mediaFileId.isBlank()) continue
            if (lowerQ.length > 2) {
                val tokens = lowerQ.replace(Regex("[._\\-]+"), " ").split(Regex("\\s+")).filter { it.length >= 2 }
                val normText = text.lowercase(Locale.US).replace(Regex("[._\\-]+"), " ")
                if (tokens.isNotEmpty() && normText.isNotBlank() && tokens.any { it !in normText }) continue
            }
            val title = text.lineSequence().firstOrNull { it.isNotBlank() }?.take(120) ?: query
            val quality = qualityRegex.find(text)?.value?.uppercase(Locale.US)
                ?: if (videoObj != null) {
                    val h = videoObj.optInt("height", 0)
                    if (h > 0) "${h}p" else "VIDEO"
                } else "HD"
            val size = sizeRegex.find(text)?.value?.uppercase(Locale.US)
                ?: if (mediaFileSize > 0L) formatFileSize(mediaFileSize) else "Unknown"
            val duration = videoObj?.optInt("duration", 0)?.takeIf { it > 0 }?.let(::formatDuration).orEmpty()
            val botName = msg.optJSONObject("from")?.optString("username").orEmpty()
                .ifBlank { fallbackBotUsername }
                .ifBlank { "TelegramBot" }
            out += TelegramMovieResult(
                messageId = msg.optLong("message_id"),
                title = title,
                quality = quality,
                sizeLabel = size,
                streamOrMagnetUrl = matchUrl,
                sourceBot = "@$botName",
                durationLabel = duration,
                fileId = mediaFileId,
                fileSizeBytes = mediaFileSize,
                isVideo = true
            )
        }
        return out.distinctBy { "${it.streamOrMagnetUrl}|${it.fileId}|${it.messageId}" }
    }

    private fun extractChannelHandle(input: String): String? {
        var clean = input.trim()
        clean = clean.removePrefix("https://").removePrefix("http://").removePrefix("www.")
        clean = clean.removePrefix("t.me/s/").removePrefix("t.me/")
            .removePrefix("telegram.me/s/").removePrefix("telegram.me/")
        clean = clean.removePrefix("@").substringBefore('/').substringBefore('?').substringBefore('#').trim()
        return clean.takeIf { handleRegex.matches(it) }
    }

    private fun cleanHtmlText(raw: String): String = raw
        .replace(brTagRegex, "\n")
        .replace(htmlTagRegex, "")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#036;", "$")
        .replace("&nbsp;", " ")
        .replace(wsRegex, " ")
        .trim()

    private fun formatFileSize(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) String.format(Locale.US, "%.2f GB", mb / 1024.0)
        else String.format(Locale.US, "%.1f MB", mb)
    }

    private fun formatDuration(totalSec: Int): String {
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%d:%02d", m, s)
    }
}

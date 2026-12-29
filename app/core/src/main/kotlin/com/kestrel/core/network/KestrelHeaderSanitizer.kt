// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.core.network

import android.net.Uri
import okhttp3.Headers
import okhttp3.Request
import java.util.Locale

/**
 * Sanitizes HTTP header names and values coming from untrusted/third-party plugins
 * (e.g. Cyrillic homoglyph `е` U+0435 inside `User-Agent: ... (KHTML, likе Gecko) ...`
 * which causes OkHttp `headersCheckValue()` to throw `IllegalArgumentException`).
 *
 * Also aligns YouTube / `googlevideo.com` client User-Agents with modern InnerTube
 * clients (`VISIONOS 1.02`, `ANDROID_VR 1.60.19` matching SmartTube-v13.cs3,
 * `IOS_PRODUCER 0.147.945`, `IOS 21.26.4`, `ANDROID 20.10.38`) so SmartTube and
 * adaptive streams never fail silently or HTTP 403.
 */
object KestrelHeaderSanitizer {

    const val CHROME_DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
    const val CHROME_MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
    const val YT_VISIONOS_UA =
        "com.google.visionos.youtube/1.02 (Apple Vision Pro; U; visionOS 2.3)"
    const val YT_IOS_PRODUCER_UA =
        "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X)"
    const val YT_ANDROID_UA =
        "com.google.android.youtube/20.10.38 (Linux; U; Android 14; en_US; Pixel 8; Build/AP2A.240805.005) gzip"
    const val YT_IOS_UA =
        "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X)"
    // Aligned with SmartTube-v13.cs3 InnerTube.kt ANDROID_VR client UA
    const val YT_ANDROID_VR_UA =
        "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12; GB) gzip"
    const val YT_TV_UA =
        "Mozilla/5.0 (SMART-TV; Linux; Tizen 6.5) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 TV Safari/537.36"

    private val HOP_BY_HOP_STRIP = setOf(
        "host",
        "content-length",
        "transfer-encoding",
        "connection",
        "keep-alive",
        "proxy-connection",
        "upgrade",
        "te",
        "accept-encoding"
    )

    fun sanitizeName(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw.trim()) {
            if (ch.code in 0x21..0x7E && ch !in "()<>@,;:\\\"/[]?={}") {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun sanitizeValue(raw: String): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            val mapped = mapHomoglyph(ch)
            when {
                mapped != null -> sb.append(mapped)
                ch == '\t' || ch.code in 0x20..0x7E -> sb.append(ch)
            }
        }
        return sb.toString().replace(Regex("\\s{2,}"), " ").trim()
    }

    fun sanitizeUserAgent(raw: String?, fallback: String = CHROME_DESKTOP_UA): String {
        val cleaned = raw?.let(::sanitizeValue).orEmpty()
        return if (cleaned.length >= 4 && cleaned.contains('/')) cleaned else fallback
    }

    fun sanitizeMap(
        headers: Map<String, String>,
        stripHopByHop: Boolean = true
    ): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>(headers.size)
        for ((k, v) in headers) {
            val cleanName = sanitizeName(k)
            if (cleanName.isEmpty()) continue
            if (stripHopByHop && cleanName.lowercase(Locale.US) in HOP_BY_HOP_STRIP) continue
            val cleanValue = sanitizeValue(v)
            if (cleanValue.isNotEmpty()) {
                out[cleanName] = cleanValue
            }
        }
        return out
    }

    fun buildSafeHeaders(headers: Map<String, String>): Headers {
        val builder = Headers.Builder()
        for ((name, value) in sanitizeMap(headers)) {
            runCatching { builder.set(name, value) }
        }
        return builder.build()
    }

    fun Request.Builder.safeHeader(name: String, value: String?): Request.Builder {
        if (value.isNullOrBlank()) return this
        val cleanName = sanitizeName(name)
        val cleanValue = sanitizeValue(value)
        if (cleanName.isNotEmpty() && cleanValue.isNotEmpty()) {
            runCatching { header(cleanName, cleanValue) }
        }
        return this
    }

    fun preparePlaybackHeaders(
        url: String,
        rawHeaders: Map<String, String>,
        referer: String?,
        fallbackUserAgent: String = CHROME_DESKTOP_UA
    ): Pair<String, LinkedHashMap<String, String>> {
        val cleanHeaders = sanitizeMap(rawHeaders, stripHopByHop = true)
        val cleanRef = referer?.let(::sanitizeValue)?.takeIf { it.startsWith("http", ignoreCase = true) }
        if (cleanRef != null && cleanHeaders.keys.none { it.equals("Referer", ignoreCase = true) }) {
            cleanHeaders["Referer"] = cleanRef
        }
        if (isGoogleVideoUrl(url)) {
            // Referer/Origin from unrelated web pages causes HTTP 403 on googlevideo.com segments.
            // Preserve any valid plugin-supplied User-Agent so it matches the signed client token.
            val existingYtUaKey = cleanHeaders.keys.firstOrNull { it.equals("User-Agent", ignoreCase = true) }
            val suppliedYtUa = existingYtUaKey?.let { cleanHeaders[it] }
                ?.let(::sanitizeValue)
                ?.takeIf { it.length >= 4 && it.contains('/') }
            cleanHeaders.keys.removeAll {
                it.equals("Referer", true) ||
                    it.equals("Origin", true) ||
                    it.equals("User-Agent", true) ||
                    it.equals("Range", true)
            }
            val ytUa = suppliedYtUa ?: resolveGoogleVideoUserAgent(url)
            cleanHeaders["User-Agent"] = ytUa
            return ytUa to cleanHeaders
        }
        val existingUaKey = cleanHeaders.keys.firstOrNull { it.equals("User-Agent", ignoreCase = true) }
        val ua = sanitizeUserAgent(existingUaKey?.let { cleanHeaders[it] }, fallbackUserAgent)
        if (existingUaKey != null) cleanHeaders.remove(existingUaKey)
        cleanHeaders["User-Agent"] = ua
        cleanHeaders.keys.removeAll { it.equals("Range", ignoreCase = true) }
        return ua to cleanHeaders
    }

    fun containsIllegalHeaderChars(value: String): Boolean =
        value.any { ch -> ch != '\t' && ch.code !in 0x20..0x7E }

    fun describeIllegalChars(value: String): List<String> =
        value.mapIndexedNotNull { idx, ch ->
            if (ch != '\t' && ch.code !in 0x20..0x7E) {
                "index=$idx code=0x${ch.code.toString(16).uppercase(Locale.US)} char='$ch' -> '${mapHomoglyph(ch) ?: "DROP"}'"
            } else {
                null
            }
        }

    fun isGoogleVideoUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase(Locale.US)
        return "googlevideo.com" in lower || "videoplayback?" in lower
    }

    fun isSignedCloudUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase(Locale.US)
        return isGoogleVideoUrl(lower) ||
            "r2.cloudflarestorage.com" in lower ||
            ".r2.dev/" in lower ||
            "pixeldrain." in lower ||
            "x-amz-signature=" in lower ||
            "x-amz-credential=" in lower ||
            "x-amz-security-token=" in lower ||
            "x-goog-signature=" in lower ||
            "x-goog-credential=" in lower ||
            "storage.googleapis.com/" in lower ||
            "backblazeb2.com/" in lower ||
            "digitaloceanspaces.com/" in lower ||
            "wasabisys.com/" in lower ||
            ("s3." in lower && ".amazonaws.com/" in lower) ||
            (("token=" in lower || "sig=" in lower || "signature=" in lower) && "b-cdn.net/" in lower)
    }

    /**
     * Subset of signed URLs that strictly reject third-party Referer/Origin headers (API/presigned
     * object storage endpoints and GoogleVideo). Excludes token-gated CDNs like `b-cdn.net` and
     * public `.r2.dev` buckets, which may legitimately require the plugin's Referer/Origin.
     */
    fun isStrictlyHeaderlessSignedUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase(Locale.US)
        return isGoogleVideoUrl(lower) ||
            "r2.cloudflarestorage.com" in lower ||
            ("pixeldrain." in lower && "/api/file/" in lower) ||
            "x-amz-signature=" in lower ||
            "x-amz-credential=" in lower ||
            "x-amz-security-token=" in lower ||
            "x-goog-signature=" in lower ||
            "x-goog-credential=" in lower ||
            "storage.googleapis.com/" in lower ||
            ("s3." in lower && ".amazonaws.com/" in lower)
    }

    fun isSharedMultiTenantCdnHost(host: String?): Boolean {
        val h = host?.lowercase(Locale.US)?.trim().orEmpty()
        if (h.isEmpty()) return false
        return SHARED_CDN_SUFFIXES.any { suffix -> h == suffix.removePrefix(".") || h.endsWith(suffix) }
    }

    fun extractOrigin(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return runCatching {
            val uri = java.net.URI(url.trim())
            val scheme = uri.scheme?.lowercase(Locale.US)?.takeIf { it == "http" || it == "https" } ?: return@runCatching null
            val host = uri.host?.lowercase(Locale.US)?.takeIf { it.isNotBlank() } ?: return@runCatching null
            val port = uri.port
            if (port > 0 && port != 80 && port != 443) "$scheme://$host:$port" else "$scheme://$host"
        }.getOrNull()
    }

    /**
     * Produces a sanitized header map safe to send after an HTTP redirect to [targetUrl]:
     * strips stale cross-origin Referer/Origin on signed cloud storage / GoogleVideo targets
     * and aligns User-Agent for GoogleVideo redirects.
     */
    fun sanitizeRedirectHeaders(request: Request, targetUrl: String): Request {
        val isGoogleVideo = isGoogleVideoUrl(targetUrl)
        val isStrictSigned = isStrictlyHeaderlessSignedUrl(targetUrl)
        val targetHost = runCatching { java.net.URI(targetUrl).host?.lowercase(Locale.US) }.getOrNull().orEmpty()
        val refHost = request.header("Referer")?.let {
            runCatching { java.net.URI(it).host?.lowercase(Locale.US) }.getOrNull()
        }.orEmpty()
        val crossOriginToStrictSigned = isStrictSigned && refHost.isNotEmpty() && refHost != targetHost
        val existingUa = request.header("User-Agent")?.let(::sanitizeValue)?.takeIf { it.length >= 4 && it.contains('/') }
        val needsGoogleVideoUa = isGoogleVideo && existingUa == null
        val needsIdentity = request.header("Accept-Encoding")?.let { !it.equals("identity", ignoreCase = true) } == true
        val needsStripGoogleRef = isGoogleVideo && (request.header("Referer") != null || request.header("Origin") != null)
        if (!crossOriginToStrictSigned && !needsStripGoogleRef && !needsGoogleVideoUa && !needsIdentity) {
            return request
        }
        return request.newBuilder().apply {
            if (isGoogleVideo || crossOriginToStrictSigned) {
                removeHeader("Referer")
                removeHeader("Origin")
            }
            if (needsGoogleVideoUa) {
                header("User-Agent", resolveGoogleVideoUserAgent(targetUrl))
            }
            header("Accept-Encoding", "identity")
        }.build()
    }

    /**
     * Redacts Telegram bot tokens, Bearer tokens, Authorization values, API keys, and
     * sensitive query parameters so logs, crash reports, and error banners never expose secrets.
     */
    fun redactSecrets(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        return raw
            .replace(TELEGRAM_BOT_TOKEN_REGEX, "bot***")
            .replace(BEARER_TOKEN_REGEX, "$1***")
            .replace(SENSITIVE_QUERY_REGEX, "$1=***")
            .replace(SENSITIVE_HEADER_VALUE_REGEX, "$1: ***")
    }

    fun redactUrl(url: String?): String {
        if (url.isNullOrBlank()) return ""
        val redacted = redactSecrets(url.trim())
        return runCatching {
            val uri = java.net.URI(redacted)
            val scheme = uri.scheme ?: return@runCatching redacted.take(120)
            val host = uri.host ?: return@runCatching redacted.take(120)
            val path = uri.rawPath.orEmpty().take(96)
            val hasQuery = !uri.rawQuery.isNullOrEmpty()
            "$scheme://$host$path${if (hasQuery) "?..." else ""}"
        }.getOrElse { redacted.substringBefore('?').take(120) }
    }

    private val SHARED_CDN_SUFFIXES = listOf(
        ".workers.dev",
        ".pages.dev",
        ".r2.dev",
        ".r2.cloudflarestorage.com",
        ".cloudfront.net",
        ".akamaized.net",
        ".fastly.net",
        ".b-cdn.net",
        ".jsdelivr.net",
        ".googleusercontent.com",
        ".storage.googleapis.com",
        ".amazonaws.com",
        ".digitaloceanspaces.com",
        ".backblazeb2.com",
        ".wasabisys.com",
        ".googlevideo.com"
    )

    private val TELEGRAM_BOT_TOKEN_REGEX = Regex("""\bbot\d{5,}:[A-Za-z0-9_-]{20,}\b""")
    private val BEARER_TOKEN_REGEX = Regex("""(?i)(Bearer\s+)[A-Za-z0-9\-._~+/]+=*""")
    private val SENSITIVE_QUERY_REGEX = Regex(
        """(?i)([?&](?:token|api_?key|apikey|access_token|auth|authorization|signature|sig|x-amz-signature|x-goog-signature|password|pass|secret|key|cookie|session)=)[^&\s"']+"""
    )
    private val SENSITIVE_HEADER_VALUE_REGEX = Regex(
        """(?i)(Authorization|Cookie|Set-Cookie|X-Api-Key|X-Auth-Token)\s*:\s*[^\r\n]+"""
    )

    fun resolveGoogleVideoUserAgent(url: String): String {
        val client = runCatching {
            Uri.parse(url).getQueryParameter("c")?.uppercase(Locale.US)
        }.getOrNull().orEmpty()
        return when {
            client.startsWith("VISIONOS") -> YT_VISIONOS_UA
            client.startsWith("IOS_PRODUCER") -> YT_IOS_PRODUCER_UA
            client.startsWith("IOS") -> YT_IOS_UA
            client.startsWith("ANDROID_VR") -> YT_ANDROID_VR_UA
            client.startsWith("ANDROID") -> YT_ANDROID_UA
            client.startsWith("TVHTML5") || client.startsWith("TV_") || client == "TV" -> YT_TV_UA
            client == "MWEB" -> CHROME_MOBILE_UA
            client.startsWith("WEB") -> CHROME_DESKTOP_UA
            else -> CHROME_DESKTOP_UA
        }
    }

    private fun mapHomoglyph(ch: Char): Char? = when (ch) {
        '\u0430' -> 'a'
        '\u0435' -> 'e'
        '\u043E' -> 'o'
        '\u0440' -> 'p'
        '\u0441' -> 'c'
        '\u0443' -> 'y'
        '\u0445' -> 'x'
        '\u0456' -> 'i'
        '\u0458' -> 'j'
        '\u0455' -> 's'
        '\u04BB' -> 'h'
        '\u043A' -> 'k'
        '\u043C' -> 'm'
        '\u0442' -> 't'
        '\u0410' -> 'A'
        '\u0412' -> 'B'
        '\u0415' -> 'E'
        '\u041A' -> 'K'
        '\u041C' -> 'M'
        '\u041D' -> 'H'
        '\u041E' -> 'O'
        '\u0420' -> 'P'
        '\u0421' -> 'C'
        '\u0422' -> 'T'
        '\u0425' -> 'X'
        '\u0406' -> 'I'
        '\u0391' -> 'A'
        '\u0392' -> 'B'
        '\u0395' -> 'E'
        '\u039F' -> 'O'
        '\u03A1' -> 'P'
        '\u03BF' -> 'o'
        '\u03B5' -> 'e'
        '\u00A0', '\u2007', '\u202F' -> ' '
        '\u2013', '\u2014', '\u2212' -> '-'
        '\u2018', '\u2019' -> '\''
        '\u201C', '\u201D' -> '"'
        '\u200B', '\u200C', '\u200D', '\uFEFF' -> null
        else -> null
    }
}

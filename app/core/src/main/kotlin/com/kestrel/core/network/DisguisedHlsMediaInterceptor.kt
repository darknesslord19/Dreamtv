// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.core.network

import com.kestrel.core.diag.KestrelCrashAndLogcatManager
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.Source
import okio.buffer
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Self-healing media interceptor strictly scoped to player video/playlist requests:
 * - 100% transparent pass-through for all non-player scraper, AJAX, handshake, and HTML API
 *   requests (even when they carry Referer or Origin headers).
 * - Zero-overhead fast path for GoogleVideo, plugin-owned decrypted streams (e.g. HDMovie2
 *   getVideoInterceptor), direct MP4/MKV/WebM/DASH/audio, and standard `video/mp2t` segments.
 * - Rewrites Pixeldrain `/u/<id>` and `/l/<id>` viewer links to `/api/file/<id>?download`
 *   while preserving the original TLD (e.g. `.dev` or `.com`).
 * - Recovers from CDN hotlink 403/401/400 across header strategies, NEVER poisoning
 *   `hostStrategyCache` with an HTML error/block page.
 * - Converts HTTP 200 HTML block/error pages into explicit HTTP 502 responses only for real
 *   player media requests (eliminating misleading `ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED`).
 */
object DisguisedHlsMediaInterceptor : Interceptor {

    private enum class HeaderStrategy {
        ORIGINAL,
        NO_ORIGIN,
        REFERER_ONLY,
        UA_ONLY,
        REFERER_ORIGIN,
        STREAM_ORIGIN
    }

    private const val TS_SYNC_BYTE: Byte = 0x47
    private const val TS_PACKET_SIZE = 188
    private const val MAX_PREFIX_SCAN = 2048
    private const val PLAYLIST_PEEK_BYTES = 1024L
    private const val BINARY_PEEK_BYTES = 2048L
    private const val MAX_PLAYLIST_DEDUPE_BYTES = 2L * 1024L * 1024L

    private val HLS_MIME = "application/vnd.apple.mpegurl; charset=utf-8".toMediaType()
    private val TS_MIME = "video/mp2t".toMediaType()
    private val MP4_MIME = "video/mp4".toMediaType()
    private val MKV_MIME = "video/x-matroska".toMediaType()
    private val TEXT_PLAIN_MIME = "text/plain; charset=utf-8".toMediaType()

    private val DISGUISED_EXT_HINT = Regex(
        """\.(jpg|jpeg|png|gif|webp|bmp|ico|html|htm|css|js|txt|woff|woff2|svg|bin|dat)(\?|$)""",
        RegexOption.IGNORE_CASE
    )
    private val MEDIA_PATH_HINT = Regex(
        """(\.(m3u8|m3u|mpd|ts|m4s|mp4|m4v|mkv|webm|aac|mp3)(\?|$|#)|/(hls|dash|playlist|master|manifest|chunk|seg|segment)/|master\.txt|playlist\.txt)""",
        RegexOption.IGNORE_CASE
    )
    private val PIXELDRAIN_VIEW_URL = Regex(
        """^https?://(?:www\.)?pixeldrain\.([a-z0-9.-]+)/(?:u|l)/([A-Za-z0-9_-]+)""",
        RegexOption.IGNORE_CASE
    )

    private const val MAX_RETRY_AFTER_MS = 3_000L
    private const val MAX_HEADER_FALLBACK_PROBES = 3

    private val hostStrategyCache = ConcurrentHashMap<String, HeaderStrategy>()

    fun clearHostCache() {
        hostStrategyCache.clear()
    }

    fun clearHost(host: String) {
        val target = host.lowercase(Locale.US)
        hostStrategyCache.keys.removeAll { it == target || it.startsWith("$target|") }
    }

    private fun strategyCacheKey(hostLower: String, req: Request): String {
        val refOrigin = KestrelHeaderSanitizer.extractOrigin(req.header("Referer"))
            ?: KestrelHeaderSanitizer.extractOrigin(req.header("Origin"))
            ?: "none"
        return "$hostLower|$refOrigin"
    }

    private fun parseRetryAfterMs(response: Response): Long {
        val raw = response.header("Retry-After")?.trim()?.takeIf { it.isNotEmpty() } ?: return 1_200L
        raw.toLongOrNull()?.let { sec ->
            return (sec * 1_000L).coerceIn(500L, MAX_RETRY_AFTER_MS)
        }
        return 1_500L
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val rawIncoming = chain.request()
        val isPluginOwned = VideoInterceptorRegistry.isPluginOwnedRequest(rawIncoming)
        val strippedReq = VideoInterceptorRegistry.stripInternalHeader(rawIncoming)
        if (isPluginOwned) {
            val cleanPluginReq = strippedReq.newBuilder()
                .removeHeader(KestrelCloudflareAutoBypass.HEADER_MEDIA_STREAM)
                .build()
            return chain.proceed(cleanPluginReq)
        }

        val urlStrRaw = strippedReq.url.toString()
        val hostLower = strippedReq.url.host.lowercase(Locale.US)
        if (hostLower == "127.0.0.1" || hostLower == "localhost") {
            return chain.proceed(strippedReq)
        }
        val isGoogleVideo = KestrelHeaderSanitizer.isGoogleVideoUrl(urlStrRaw)
        if (isGoogleVideo) {
            return chain.proceed(strippedReq)
        }

        val isGet = strippedReq.method.equals("GET", ignoreCase = true)
        val isExplicitMediaRequest = strippedReq.header(KestrelCloudflareAutoBypass.HEADER_MEDIA_STREAM) == "1"
        val hasRange = strippedReq.header("Range") != null
        val isRealMediaExt = MEDIA_PATH_HINT.containsMatchIn(urlStrRaw)

        // CRITICAL: Never intercept, mutate headers, or cache strategies for general scraper,
        // HTML page, AJAX, or API calls — even if they carry Referer or Origin headers!
        if (!isGet || (!isExplicitMediaRequest && !hasRange && !isRealMediaExt)) {
            return chain.proceed(strippedReq)
        }

        val originalReq = rewriteKnownViewerUrls(strippedReq)
        val urlStr = originalReq.url.toString()
        val pathOnly = urlStr.substringBefore('?').substringBefore('#').lowercase(Locale.US)
        val isStrictSigned = KestrelHeaderSanitizer.isStrictlyHeaderlessSignedUrl(urlStr) ||
            (hostLower.contains("pixeldrain.") && "/api/file/" in pathOnly)
        val isSignedCloud = KestrelHeaderSanitizer.isSignedCloudUrl(urlStr) || isStrictSigned

        val isApiLike = originalReq.header("Accept").orEmpty().let { a ->
            a.contains("application/json", ignoreCase = true) ||
                a.contains("text/html", ignoreCase = true)
        } ||
            (urlStr.contains("/api/", ignoreCase = true) && !(hostLower.contains("pixeldrain.") && "/api/file/" in pathOnly)) ||
            urlStr.contains("/ajax/", ignoreCase = true) ||
            pathOnly.endsWith(".json")

        val canProbeHeaders = !isApiLike && (isExplicitMediaRequest || hasRange || isSignedCloud || isRealMediaExt)
        val cacheKey = strategyCacheKey(hostLower, originalReq)
        val isMultiTenantCdn = KestrelHeaderSanitizer.isSharedMultiTenantCdnHost(hostLower)

        val cachedStrategy = if (canProbeHeaders && !isStrictSigned) hostStrategyCache[cacheKey] else null
        val startStrategy = when {
            isStrictSigned -> HeaderStrategy.UA_ONLY
            cachedStrategy != null -> cachedStrategy
            else -> HeaderStrategy.ORIGINAL
        }
        val needsCustomSanitize = originalReq.header("Connection") != null ||
            originalReq.header("Keep-Alive") != null ||
            originalReq.header("Accept-Encoding")?.let { !it.equals("identity", ignoreCase = true) } == true

        val initialReq = if (canProbeHeaders && (
                startStrategy != HeaderStrategy.ORIGINAL ||
                    needsCustomSanitize ||
                    shouldApplySolvedUa(originalReq, urlStr)
                )
        ) {
            applyStrategy(originalReq, startStrategy, stripRange = false)
        } else {
            originalReq
        }

        var response = proceedWithProbeFlag(chain, initialReq, markProbe = canProbeHeaders)

        // Retry HTTP 416 Range Not Satisfiable once without Range header.
        if (response.code == 416 && !initialReq.header("Range").isNullOrBlank() && !chain.call().isCanceled()) {
            response.close()
            val noRangeReq = applyStrategy(originalReq, startStrategy, stripRange = true)
            response = proceedWithProbeFlag(chain, noRangeReq, markProbe = canProbeHeaders)
        }

        val initialCt = response.header("Content-Type").orEmpty().lowercase(Locale.US)
        val serverHeader = response.header("Server").orEmpty().lowercase(Locale.US)
        val isExplicitCfChallenge = response.header("cf-mitigated").equals("challenge", ignoreCase = true)
        val isJsonApi = initialCt.contains("application/json")
        val isHtmlTurnstileChallenge = (response.code == 403 || response.code == 503 || response.code == 429) &&
            (initialCt.contains("text/html") || initialCt.contains("application/xhtml")) &&
            runCatching {
                val peek = response.peekBody(8_192L).string()
                val pl = peek.lowercase(Locale.US)
                KestrelCookieJar.isCloudflareOrWafHtml(peek) ||
                    "cf-turnstile" in pl ||
                    "challenge-platform" in pl ||
                    "__cf_chl_opt" in pl ||
                    "just a moment" in pl ||
                    "checking your browser" in pl ||
                    "attention required" in pl ||
                    ("cloudflare" in serverHeader && "enable javascript" in pl)
            }.getOrDefault(false)

        // Controlled single retry with Retry-After backoff on HTTP 429 rate limits (never probe headers on 429!).
        if (response.code == 429 && isExplicitMediaRequest && !chain.call().isCanceled()) {
            val waitMs = parseRetryAfterMs(response)
            KestrelCrashAndLogcatManager.logDiagnostic(
                component = "MediaHTTP",
                provider = hostLower,
                operation = "fetch",
                status = "HTTP_429_BACKOFF",
                details = "url=${KestrelHeaderSanitizer.redactUrl(urlStr)} waitMs=$waitMs"
            )
            response.close()
            try {
                Thread.sleep(waitMs)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
            if (!chain.call().isCanceled()) {
                response = proceedWithProbeFlag(chain, initialReq, markProbe = true)
            }
        }

        // Probe fallback header strategies on CDN hotlink 403/401/400 (bounded to avoid 429 storms).
        if (canProbeHeaders && response.code in listOf(403, 401, 400) &&
            !isExplicitCfChallenge && !isJsonApi && !isHtmlTurnstileChallenge &&
            !isStrictSigned && !chain.call().isCanceled()
        ) {
            if (cachedStrategy != null) {
                hostStrategyCache.remove(cacheKey, cachedStrategy)
            }
            val hadReferer = !originalReq.header("Referer").isNullOrBlank()
            val candidateOrder = if (hadReferer) {
                listOf(
                    HeaderStrategy.REFERER_ONLY,
                    HeaderStrategy.REFERER_ORIGIN,
                    HeaderStrategy.NO_ORIGIN,
                    HeaderStrategy.UA_ONLY
                )
            } else {
                listOf(
                    HeaderStrategy.STREAM_ORIGIN,
                    HeaderStrategy.UA_ONLY,
                    HeaderStrategy.ORIGINAL
                )
            }
            val fallbacks = candidateOrder.filter { it != startStrategy }.take(MAX_HEADER_FALLBACK_PROBES)

            for (strategy in fallbacks) {
                if (chain.call().isCanceled()) break
                val candidateReq = applyStrategy(originalReq, strategy, stripRange = false)
                val candidateResp = runCatching {
                    proceedWithProbeFlag(chain, candidateReq, markProbe = true)
                }.getOrNull() ?: continue
                if (candidateResp.isSuccessful) {
                    val ct = candidateResp.header("Content-Type").orEmpty().lowercase(Locale.US)
                    val isHtmlPage = ct.contains("text/html") || ct.contains("application/xhtml")
                    response.close()
                    // Never poison cache with an HTML error page or strip Referer globally on shared CDNs.
                    if (!isHtmlPage && !(isMultiTenantCdn && strategy == HeaderStrategy.UA_ONLY)) {
                        hostStrategyCache[cacheKey] = strategy
                    }
                    KestrelCrashAndLogcatManager.logDiagnostic(
                        component = "MediaHTTP",
                        provider = hostLower,
                        operation = "headerFallback",
                        status = "RECOVERED_${strategy.name}",
                        details = "url=${KestrelHeaderSanitizer.redactUrl(urlStr)} ct=$ct"
                    )
                    response = candidateResp
                    break
                } else {
                    val failCode = candidateResp.code
                    candidateResp.close()
                    // Stop probing immediately if server rate-limits us.
                    if (failCode == 429) {
                        KestrelCrashAndLogcatManager.logDiagnostic(
                            component = "MediaHTTP",
                            provider = hostLower,
                            operation = "headerFallback",
                            status = "ABORTED_HTTP_429",
                            details = "url=${KestrelHeaderSanitizer.redactUrl(urlStr)}"
                        )
                        break
                    }
                }
            }
        }

        // Report real Cloudflare/WAF challenges explicitly instead of silently looping or treating HTML as video.
        if ((isExplicitCfChallenge || isHtmlTurnstileChallenge) &&
            (response.code == 403 || response.code == 503) &&
            canProbeHeaders &&
            KestrelGlobalInterceptors.isMediaHeaderProbe.get() != true &&
            !chain.call().isCanceled()
        ) {
            val cfDelegate = KestrelGlobalInterceptors.cloudflareDelegate
            if (cfDelegate != null) {
                val prevCode = response.code
                response.close()
                val retryWithCf = originalReq.newBuilder()
                    .removeHeader(KestrelCloudflareAutoBypass.HEADER_MEDIA_STREAM)
                    .build()
                val cfResp = runCatching {
                    cfDelegate.intercept(
                        object : Interceptor.Chain by chain {
                            override fun request(): Request = retryWithCf
                        }
                    )
                }.getOrNull()
                if (cfResp != null) {
                    response = cfResp
                } else {
                    KestrelCrashAndLogcatManager.logDiagnostic(
                        component = "MediaHTTP",
                        provider = hostLower,
                        operation = "cfChallenge",
                        status = "UNAVAILABLE_HTTP_$prevCode",
                        details = "url=${KestrelHeaderSanitizer.redactUrl(urlStr)}"
                    )
                    return response.newBuilder()
                        .code(prevCode)
                        .message("Challenge page returned instead of playable stream")
                        .removeHeader("Content-Encoding")
                        .removeHeader("Content-Range")
                        .header("Content-Type", "text/plain; charset=utf-8")
                        .body(
                            "Server returned HTTP $prevCode challenge page instead of a playable stream."
                                .toResponseBody(TEXT_PLAIN_MIME)
                        )
                        .build()
                }
            }
        }

        if (!response.isSuccessful) {
            if (isExplicitMediaRequest) {
                KestrelCrashAndLogcatManager.logDiagnostic(
                    component = "MediaHTTP",
                    provider = hostLower,
                    operation = "fetch",
                    status = "HTTP_${response.code}",
                    details = "url=${KestrelHeaderSanitizer.redactUrl(urlStr)} ct=${response.header("Content-Type").orEmpty()}"
                )
            }
            return response
        }
        val body = response.body ?: return response
        if (body.contentLength() == 0L) return response

        val rawContentType = response.header("Content-Type").orEmpty().lowercase(Locale.US)

        if (rawContentType.startsWith("audio/") ||
            rawContentType.contains("dash+xml") ||
            rawContentType.contains("application/json") ||
            rawContentType.contains("text/vtt") ||
            rawContentType.contains("application/x-subrip") ||
            isSignedCloud
        ) {
            return response
        }

        val isMpegUrlDeclared = rawContentType.contains("mpegurl")
        val isVideoMp2tDeclared = rawContentType.contains("mp2t")
        val isStandardSegmentExt = pathOnly.endsWith(".mp4") ||
            pathOnly.endsWith(".mkv") ||
            pathOnly.endsWith(".webm") ||
            pathOnly.endsWith(".m4s") ||
            pathOnly.endsWith(".m4v")
        // Only peek ambiguous/disguised/text/octet-stream responses or missing Content-Type
        // for HTML block pages; clean declared video/* streams pass through with zero stalling peek.
        val shouldGuardForHtmlOnBinary = isExplicitMediaRequest && !isSignedCloud && (
            rawContentType.isBlank() ||
                rawContentType.contains("octet-stream") ||
                rawContentType.startsWith("text/") ||
                DISGUISED_EXT_HINT.containsMatchIn(urlStr)
            )
        if (rawContentType.startsWith("video/") && !isVideoMp2tDeclared && !shouldGuardForHtmlOnBinary) {
            return response
        }
        if (isStandardSegmentExt && !shouldGuardForHtmlOnBinary && (rawContentType.isBlank() || rawContentType.startsWith("video/") || rawContentType.contains("octet-stream"))) {
            return response
        }
        if ((pathOnly.endsWith(".ts") || pathOnly.endsWith(".aac")) && isVideoMp2tDeclared) {
            return response
        }

        val isHtmlDeclared = rawContentType.contains("text/html") || rawContentType.contains("application/xhtml")
        val mightBeDisguisedMedia =
            isMpegUrlDeclared ||
                isVideoMp2tDeclared ||
                rawContentType.isBlank() ||
                rawContentType.startsWith("image/") ||
                rawContentType.startsWith("text/") ||
                rawContentType.contains("octet-stream") ||
                rawContentType.contains("javascript") ||
                DISGUISED_EXT_HINT.containsMatchIn(urlStr) ||
                (isHtmlDeclared && isExplicitMediaRequest) ||
                shouldGuardForHtmlOnBinary

        if (!mightBeDisguisedMedia) return response

        val peekBytes = if (isMpegUrlDeclared || rawContentType.startsWith("text/") || isHtmlDeclared) {
            PLAYLIST_PEEK_BYTES
        } else {
            BINARY_PEEK_BYTES
        }

        return try {
            val source = body.source()
            val reqAmount = if (isMpegUrlDeclared || rawContentType.startsWith("text/") || isHtmlDeclared) {
                minOf(peekBytes, 512L)
            } else {
                minOf(peekBytes, 256L)
            }
            source.request(reqAmount)
            val buffered = source.buffer
            val available = minOf(buffered.size, peekBytes).toInt()
            if (available < 8) return response

            if (isVideoMp2tDeclared && buffered.size > 0L && buffered[0L] == TS_SYNC_BYTE) {
                return response
            }

            val sample = buffered.clone().readByteArray(available.toLong())

            // Never feed an HTTP 200 HTML block/error/challenge page into ExoPlayer regardless of
            // declared Content-Type (text/html, octet-stream, text/plain, blank, mpegurl, or spoofed video/*).
            val isHtmlPayload = looksLikeHtmlDocument(sample)
            if (isHtmlPayload && isExplicitMediaRequest) {
                KestrelCrashAndLogcatManager.logDiagnostic(
                    component = "MediaHTTP",
                    provider = hostLower,
                    operation = "sniff",
                    status = "HTML_INSTEAD_OF_MEDIA",
                    details = "url=${KestrelHeaderSanitizer.redactUrl(urlStr)} declaredCt=$rawContentType"
                )
                response.close()
                return response.newBuilder()
                    .code(502)
                    .message("Stream host returned HTML instead of video")
                    .removeHeader("Content-Encoding")
                    .removeHeader("Content-Range")
                    .header("Content-Type", "text/plain; charset=utf-8")
                    .body(
                        "Server returned an HTML page instead of a playable stream (declared Content-Type: ${rawContentType.ifBlank { "none" }}). Try another server."
                            .toResponseBody(TEXT_PLAIN_MIME)
                    )
                    .build()
            }

            if (isHtmlDeclared && isHtmlPayload) {
                return response
            }

            if (isStandardSegmentExt && rawContentType.startsWith("video/") && !isVideoMp2tDeclared) {
                return response
            }

            val hadContentEncoding = !response.header("Content-Encoding").isNullOrBlank()
            val declaredLen = if (hadContentEncoding) -1L else body.contentLength()

            // Case 1: Disguised, BOM-prefixed, or duplicate-#EXTM3U HLS playlist.
            val extM3uOffset = findExtM3uOffset(sample)
            if (extM3uOffset >= 0) {
                val hasDup = hasDuplicateExtM3uHeader(sample, extM3uOffset)
                if (extM3uOffset == 0 && isMpegUrlDeclared && !hasDup) {
                    return response
                }
                if (extM3uOffset > 0) {
                    source.skip(extM3uOffset.toLong())
                }
                if (hasDup) {
                    val exceedsMax = source.request(MAX_PLAYLIST_DEDUPE_BYTES + 1L)
                    if (!exceedsMax && source.buffer.size <= MAX_PLAYLIST_DEDUPE_BYTES) {
                        val rawPlaylist = source.readUtf8()
                        val cleaned = collapseDuplicateExtM3u(rawPlaylist)
                        val bytes = cleaned.toByteArray(Charsets.UTF_8)
                        return response.newBuilder()
                            .removeHeader("Content-Encoding")
                            .removeHeader("Content-Range")
                            .header("Content-Type", "application/vnd.apple.mpegurl; charset=utf-8")
                            .header("Content-Length", bytes.size.toString())
                            .body(Buffer().write(bytes).asResponseBody(HLS_MIME, bytes.size.toLong()))
                            .build()
                    }
                }
                val adjustedLen = if (declaredLen > extM3uOffset) declaredLen - extM3uOffset else -1L
                return rebuildStreamResponse(
                    response = response,
                    source = source,
                    mediaType = HLS_MIME,
                    contentTypeHeader = "application/vnd.apple.mpegurl; charset=utf-8",
                    adjustedLen = adjustedLen,
                    dropRange = extM3uOffset > 0 || hadContentEncoding
                )
            }

            if (isMpegUrlDeclared || isHtmlDeclared) {
                return response
            }

            // Case 2: Disguised / octet-stream MP4 container (ISO BMFF 'ftyp').
            if (looksLikeMp4(sample)) {
                return rebuildStreamResponse(
                    response = response,
                    source = source,
                    mediaType = MP4_MIME,
                    contentTypeHeader = "video/mp4",
                    adjustedLen = declaredLen,
                    dropRange = hadContentEncoding
                )
            }

            // Case 3: Disguised / octet-stream MKV / WebM container (EBML 0x1A45DFA3).
            if (looksLikeEbml(sample)) {
                return rebuildStreamResponse(
                    response = response,
                    source = source,
                    mediaType = MKV_MIME,
                    contentTypeHeader = "video/x-matroska",
                    adjustedLen = declaredLen,
                    dropRange = hadContentEncoding
                )
            }

            // Case 4: Disguised MPEG-TS segment (pure or leading fake image preamble).
            val tsOffset = findVerifiedTsSyncOffset(sample)
            if (tsOffset >= 0) {
                if (tsOffset > 0) {
                    source.skip(tsOffset.toLong())
                }
                val adjustedLen = if (declaredLen > tsOffset) declaredLen - tsOffset else -1L
                return rebuildStreamResponse(
                    response = response,
                    source = source,
                    mediaType = TS_MIME,
                    contentTypeHeader = "video/mp2t",
                    adjustedLen = adjustedLen,
                    dropRange = tsOffset > 0 || hadContentEncoding
                )
            }

            response
        } catch (_: Throwable) {
            response
        }
    }

    private fun rewriteKnownViewerUrls(req: Request): Request {
        val rawUrl = req.url.toString()
        val m = PIXELDRAIN_VIEW_URL.find(rawUrl) ?: return req
        val tld = m.groupValues[1]
        val fileId = m.groupValues[2]
        val directUrl = "https://pixeldrain.$tld/api/file/$fileId?download".toHttpUrlOrNull() ?: return req
        return req.newBuilder()
            .url(directUrl)
            .removeHeader("Referer")
            .removeHeader("Origin")
            .build()
    }

    private fun rebuildStreamResponse(
        response: Response,
        source: Source,
        mediaType: okhttp3.MediaType,
        contentTypeHeader: String,
        adjustedLen: Long,
        dropRange: Boolean
    ): Response {
        val builder = response.newBuilder()
            .removeHeader("Content-Encoding")
            .header("Content-Type", contentTypeHeader)
        if (dropRange) {
            builder.removeHeader("Content-Range")
        }
        if (adjustedLen >= 0L) {
            builder.header("Content-Length", adjustedLen.toString())
        } else {
            builder.removeHeader("Content-Length")
        }
        return builder
            .body(PassThroughSource(source).buffer().asResponseBody(mediaType, adjustedLen))
            .build()
    }

    private fun proceedWithProbeFlag(
        chain: Interceptor.Chain,
        request: Request,
        markProbe: Boolean
    ): Response {
        if (!markProbe) return chain.proceed(request)
        val prev = KestrelGlobalInterceptors.isMediaHeaderProbe.get() ?: false
        KestrelGlobalInterceptors.isMediaHeaderProbe.set(true)
        return try {
            chain.proceed(request)
        } finally {
            KestrelGlobalInterceptors.isMediaHeaderProbe.set(prev)
        }
    }

    private fun shouldApplySolvedUa(req: Request, urlStr: String): Boolean {
        val solvedUa = KestrelCookieJar.getUserAgentForHost(urlStr) ?: return false
        val explicitUa = req.header("User-Agent")?.trim().orEmpty()
        if (explicitUa.isBlank()) return true
        // Preserve explicit plugin User-Agent unless this host actually has a matching cf_clearance cookie.
        if (!KestrelCookieJar.hasCfClearanceCookie(urlStr)) return false
        if (!explicitUa.contains("Mozilla/", ignoreCase = true)) return false
        return explicitUa != solvedUa
    }

    private fun applyStrategy(
        baseReq: Request,
        strategy: HeaderStrategy,
        stripRange: Boolean
    ): Request {
        val builder = baseReq.newBuilder()
        val urlStr = baseReq.url.toString()
        val explicitUa = baseReq.header("User-Agent")
            ?.let { KestrelHeaderSanitizer.sanitizeValue(it) }
            ?.takeIf { it.isNotBlank() }
        val isCustomAppUa = explicitUa != null && !explicitUa.contains("Mozilla/", ignoreCase = true)
        val hasClearance = !isCustomAppUa && KestrelCookieJar.hasCfClearanceCookie(urlStr)
        val solvedUa = if (isCustomAppUa) null else KestrelCookieJar.getUserAgentForHost(urlStr)?.let {
            KestrelHeaderSanitizer.sanitizeValue(it).takeIf { s -> s.isNotBlank() }
        }
        val effectiveUa = when {
            hasClearance && solvedUa != null -> solvedUa
            explicitUa != null -> explicitUa
            solvedUa != null -> solvedUa
            else -> KestrelHeaderSanitizer.sanitizeValue(KestrelCookieJar.getEffectiveUserAgent(urlStr))
        }
        val existingRef = baseReq.header("Referer")
            ?.let { KestrelHeaderSanitizer.sanitizeValue(it) }
            ?.takeIf { it.isNotBlank() }

        builder.removeHeader("Connection")
        builder.removeHeader("Keep-Alive")
        baseReq.header("Accept-Encoding")?.let { enc ->
            if (!enc.equals("identity", ignoreCase = true)) builder.removeHeader("Accept-Encoding")
        }

        builder.header("User-Agent", effectiveUa)
        if (baseReq.header("Accept").isNullOrBlank()) {
            builder.header("Accept", "*/*")
        }
        if (stripRange) {
            builder.removeHeader("Range")
        }

        when (strategy) {
            HeaderStrategy.ORIGINAL -> Unit
            HeaderStrategy.REFERER_ORIGIN -> {
                if (!existingRef.isNullOrBlank()) {
                    val refOrigin = runCatching {
                        val u = URI(existingRef)
                        val scheme = u.scheme?.takeIf { it.isNotBlank() }
                        val host = u.host?.takeIf { it.isNotBlank() }
                        val p = u.port
                        if (scheme != null && host != null) {
                            if (p > 0 && p != 80 && p != 443) "$scheme://$host:$p" else "$scheme://$host"
                        } else null
                    }.getOrNull()
                    if (!refOrigin.isNullOrBlank()) {
                        builder.header("Referer", existingRef)
                        builder.header("Origin", refOrigin)
                    }
                }
            }
            HeaderStrategy.NO_ORIGIN -> builder.removeHeader("Origin")
            HeaderStrategy.REFERER_ONLY -> {
                builder.removeHeader("Origin")
                if (!existingRef.isNullOrBlank()) {
                    builder.header("Referer", existingRef)
                }
            }
            HeaderStrategy.UA_ONLY -> {
                builder.removeHeader("Origin")
                builder.removeHeader("Referer")
            }
            HeaderStrategy.STREAM_ORIGIN -> {
                val streamOrigin = runCatching {
                    val u = URI(urlStr)
                    val p = u.port
                    if (p > 0 && p != 80 && p != 443) "${u.scheme}://${u.host}:$p" else "${u.scheme}://${u.host}"
                }.getOrNull()
                if (!streamOrigin.isNullOrBlank()) {
                    builder.header("Referer", "$streamOrigin/")
                    builder.header("Origin", streamOrigin)
                }
            }
        }
        return builder.build()
    }

    private fun looksLikeHtmlDocument(bytes: ByteArray): Boolean {
        val len = minOf(bytes.size, 1024)
        var start = 0
        if (len >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            start = 3
        }
        val head = String(bytes, start, len - start, Charsets.UTF_8).trimStart().lowercase(Locale.US)
        return head.startsWith("<!doctype html") ||
            head.startsWith("<html") ||
            head.startsWith("<head") ||
            head.startsWith("<body") ||
            head.startsWith("<script") ||
            head.startsWith("<meta") ||
            head.startsWith("<title") ||
            head.startsWith("<div") ||
            head.startsWith("<style") ||
            head.startsWith("<center") ||
            head.startsWith("<!--") ||
            (head.startsWith("<?xml") && "<error>" in head)
    }

    private fun hasDuplicateExtM3uHeader(bytes: ByteArray, firstOffset: Int): Boolean {
        val sub = String(bytes, firstOffset, minOf(bytes.size - firstOffset, 128), Charsets.UTF_8)
        return Regex("""^#EXTM3U(?:\s+#EXTM3U)+""").containsMatchIn(sub)
    }

    private fun collapseDuplicateExtM3u(playlist: String): String {
        val trimmed = playlist.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        return trimmed.replace(Regex("""^#EXTM3U(?:\s*[\r\n]+\s*#EXTM3U)+"""), "#EXTM3U")
    }

    private fun findExtM3uOffset(bytes: ByteArray): Int {
        var i = 0
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            i = 3
        }
        val limit = minOf(bytes.size - 7, MAX_PREFIX_SCAN)
        if (limit < i) return -1
        for (pos in i..limit) {
            if (bytes[pos] == '#'.code.toByte() &&
                bytes[pos + 1] == 'E'.code.toByte() &&
                bytes[pos + 2] == 'X'.code.toByte() &&
                bytes[pos + 3] == 'T'.code.toByte() &&
                bytes[pos + 4] == 'M'.code.toByte() &&
                bytes[pos + 5] == '3'.code.toByte() &&
                bytes[pos + 6] == 'U'.code.toByte()
            ) {
                return pos
            }
        }
        return -1
    }

    private fun looksLikeMp4(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        return bytes[4] == 'f'.code.toByte() &&
            bytes[5] == 't'.code.toByte() &&
            bytes[6] == 'y'.code.toByte() &&
            bytes[7] == 'p'.code.toByte()
    }

    private fun looksLikeEbml(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        return bytes[0] == 0x1A.toByte() &&
            bytes[1] == 0x45.toByte() &&
            bytes[2] == 0xDF.toByte() &&
            bytes[3] == 0xA3.toByte()
    }

    private fun findVerifiedTsSyncOffset(bytes: ByteArray): Int {
        val maxOff = minOf(MAX_PREFIX_SCAN, bytes.size - TS_PACKET_SIZE * 2 - 1)
        if (maxOff < 0) return -1
        for (off in 0..maxOff) {
            if (bytes[off] == TS_SYNC_BYTE &&
                bytes[off + TS_PACKET_SIZE] == TS_SYNC_BYTE &&
                bytes[off + TS_PACKET_SIZE * 2] == TS_SYNC_BYTE
            ) {
                return off
            }
        }
        return -1
    }

    private class PassThroughSource(delegate: Source) : ForwardingSource(delegate) {
        override fun read(sink: Buffer, byteCount: Long): Long = super.read(sink, byteCount)
    }
}

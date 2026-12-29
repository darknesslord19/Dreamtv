// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.core.network

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Automatic CloudStream-style (CS3 `CloudflareKiller`) Cloudflare / Turnstile interceptor:
 * - Never runs on the main thread (prevents ANR/deadlocks).
 * - Never stalls on media header probes, `Range` streaming requests, static media files,
 *   signed cloud URLs (`googlevideo.com`, `r2.cloudflarestorage.com`, `pixeldrain.*`, S3),
 *   or HTTP 429 rate limits.
 * - Matches CloudStream's exact signal checks (`Server` header in Cloudflare/DDoS-Guard or
 *   `cf-mitigated: challenge` + interstitial HTML) instead of running WebView on generic 403s.
 * - Preserves multi-value HTTP headers instead of flattening duplicate header names.
 * - Records `lastAttemptedChallengeFailed()` on a ThreadLocal so the caller delegate knows
 *   whether a fallback to the legacy WebView fetch interceptor is genuinely warranted.
 * - Serializes solves per host with a Mutex so parallel plugin calls don't spawn N WebViews.
 */
class KestrelCloudflareAutoBypass(
    private val appContext: Context,
    private val cookieJar: KestrelCookieJar,
    private val solveTimeoutMs: Long = 12_000L
) : Interceptor {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val hostLocks = ConcurrentHashMap<String, Mutex>()
    private val hostCooldownUntilMs = ConcurrentHashMap<String, Long>()
    private val solvedAtMs = ConcurrentHashMap<String, Long>()

    override fun intercept(chain: Interceptor.Chain): Response {
        challengeFailedFlag.set(false)
        val original = chain.request()

        // Never intercept explicit bypass-skip calls or player media stream segment fetches.
        if (original.header(HEADER_SKIP_CF) == "1" || original.header(HEADER_MEDIA_STREAM) == "1") {
            return chain.proceed(
                original.newBuilder()
                    .removeHeader(HEADER_SKIP_CF)
                    .removeHeader(HEADER_MEDIA_STREAM)
                    .build()
            )
        }

        val url = original.url.toString()
        val host = original.url.host.lowercase(Locale.US)
        val firstReq = sanitizeRequestPreservingMultiHeaders(original)

        // Never trigger Cloudflare WebView solving on signed media CDNs or media probes.
        val skipChallengeSolve =
            shouldSkipUrl(url, host, firstReq) ||
                KestrelGlobalInterceptors.isMediaHeaderProbe.get() == true ||
                Looper.myLooper() == Looper.getMainLooper()

        val firstResp = chain.proceed(firstReq)
        if (skipChallengeSolve) {
            return firstResp
        }

        val isExplicitCfMitigated = firstResp.header("cf-mitigated").equals("challenge", ignoreCase = true)
        if (!isExplicitCfMitigated && !isChallengeResponse(firstResp)) {
            return firstResp
        }

        val challengeCode = firstResp.code
        val challengeServer = firstResp.header("Server").orEmpty()
        val challengeCt = firstResp.header("Content-Type").orEmpty()
        val now = System.currentTimeMillis()
        val cooldownEnd = hostCooldownUntilMs[host] ?: 0L
        if (now < cooldownEnd && !isExplicitCfMitigated) {
            // Host recently failed headless WebView solve; return immediately without stalling.
            return firstResp
        }

        // If another thread just solved this host, retry immediately before opening a WebView.
        val preSolveTime = solvedAtMs[host] ?: 0L
        val preCookies = runCatching { CookieManager.getInstance().getCookie(url).orEmpty() }.getOrDefault("")
        if (preCookies.contains("cf_clearance=") && System.currentTimeMillis() - preSolveTime < 15_000L) {
            firstResp.close()
            val retryUa = KestrelHeaderSanitizer.sanitizeUserAgent(
                cookieJar.getUserAgentForHost(url),
                KestrelHeaderSanitizer.CHROME_MOBILE_UA
            )
            val quickRetry = firstReq.newBuilder()
                .header("User-Agent", retryUa)
                .header("Cookie", KestrelHeaderSanitizer.sanitizeValue(preCookies))
                .build()
            val quickResp = chain.proceed(quickRetry)
            if (!isChallengeResponse(quickResp)) {
                return quickResp
            }
            quickResp.close()
        } else {
            firstResp.close()
        }

        val solved = runBlocking {
            val mutex = hostLocks.getOrPut(host) { Mutex() }
            mutex.withLock {
                val recentSolve = solvedAtMs[host] ?: 0L
                if (System.currentTimeMillis() - recentSolve < 8_000L) {
                    return@withLock true
                }
                val result = solveInWebView(url)
                if (result) {
                    solvedAtMs[host] = System.currentTimeMillis()
                    hostCooldownUntilMs.remove(host)
                } else {
                    hostCooldownUntilMs[host] = System.currentTimeMillis() + HOST_FAIL_COOLDOWN_MS
                }
                result
            }
        }

        if (!solved) {
            challengeFailedFlag.set(true)
            // Do NOT send a duplicate failing request (avoids amplifying HTTP 429 rate limits).
            // Return an honest synthetic response preserving the original challenge HTTP status.
            return Response.Builder()
                .request(firstReq)
                .protocol(Protocol.HTTP_1_1)
                .code(challengeCode)
                .message("Access challenge not completed")
                .header("Content-Type", "text/plain; charset=utf-8")
                .header("X-Kestrel-Cf-Status", "unsolved")
                .apply {
                    if (challengeServer.isNotBlank()) header("Server", KestrelHeaderSanitizer.sanitizeValue(challengeServer))
                    if (isExplicitCfMitigated) header("cf-mitigated", "challenge")
                }
                .body(
                    "Host $host returned HTTP $challengeCode ($challengeCt) challenge page that could not be completed automatically."
                        .toResponseBody("text/plain; charset=utf-8".toMediaType())
                )
                .build()
        }

        val resolvedUa = KestrelHeaderSanitizer.sanitizeUserAgent(
            cookieJar.getUserAgentForHost(url),
            KestrelHeaderSanitizer.CHROME_MOBILE_UA
        )
        val retryCookies = runCatching {
            CookieManager.getInstance().getCookie(url).orEmpty()
        }.getOrDefault("")
        val retryBuilder = firstReq.newBuilder()
            .header("User-Agent", resolvedUa)
        if (retryCookies.isNotBlank()) {
            retryBuilder.header("Cookie", KestrelHeaderSanitizer.sanitizeValue(retryCookies))
        }
        val retryResp = chain.proceed(retryBuilder.build())
        if (retryResp.code == 403 || retryResp.code == 503) {
            challengeFailedFlag.set(isChallengeResponse(retryResp))
        }
        return retryResp
    }

    private fun sanitizeRequestPreservingMultiHeaders(original: Request): Request {
        val builder = original.newBuilder()
        var changed = false
        val headers = original.headers
        val seenNames = HashSet<String>()
        for (i in 0 until headers.size) {
            val rawName = headers.name(i)
            val rawValue = headers.value(i)
            val cleanName = KestrelHeaderSanitizer.sanitizeName(rawName)
            val cleanValue = KestrelHeaderSanitizer.sanitizeValue(rawValue)
            if (cleanName != rawName || cleanValue != rawValue) {
                changed = true
                if (seenNames.add(rawName.lowercase(Locale.US))) {
                    builder.removeHeader(rawName)
                }
                if (cleanName.isNotBlank() && cleanValue.isNotBlank()) {
                    builder.addHeader(cleanName, cleanValue)
                }
            }
        }
        return if (changed) builder.build() else original
    }

    private fun shouldSkipUrl(url: String, host: String, req: Request): Boolean {
        if (req.header("Range") != null) return true
        val lower = url.lowercase(Locale.US)
        if (KestrelHeaderSanitizer.isGoogleVideoUrl(lower) ||
            KestrelHeaderSanitizer.isSignedCloudUrl(lower) ||
            host.endsWith(".r2.cloudflarestorage.com") ||
            host.endsWith(".r2.dev") ||
            host.contains("pixeldrain.") ||
            lower.contains("x-amz-signature=")
        ) {
            return true
        }
        val pathOnly = lower.substringBefore('?').substringBefore('#')
        return STATIC_MEDIA_EXTS.any { pathOnly.endsWith(it) }
    }

    private fun isChallengeResponse(response: Response): Boolean {
        val code = response.code
        // Never run Cloudflare WebView solver on 429 rate limits or non-403/503 responses.
        if (code != 403 && code != 503) return false
        if (response.header("cf-mitigated").equals("challenge", ignoreCase = true)) return true
        val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.US)
        if (!contentType.contains("text/html") && !contentType.contains("application/xhtml")) {
            return false
        }
        val server = response.header("Server").orEmpty().lowercase(Locale.US)
        val isCfOrDdosServer = server.contains("cloudflare") || server.contains("ddos-guard")
        if (!isCfOrDdosServer && response.header("cf-ray").isNullOrBlank()) {
            return false
        }
        val preview = runCatching { response.peekBody(12_288L).string() }.getOrDefault("")
        if (preview.isBlank()) return false
        val previewLower = preview.lowercase(Locale.US)
        return KestrelCookieJar.isCloudflareOrWafHtml(preview) ||
            previewLower.contains("cf-turnstile") ||
            previewLower.contains("/cdn-cgi/challenge-platform/") ||
            previewLower.contains("checking your browser") ||
            previewLower.contains("just a moment...") ||
            previewLower.contains("__cf_chl_opt")
    }

    private suspend fun solveInWebView(targetUrl: String): Boolean {
        val result = withTimeoutOrNull(solveTimeoutMs) {
            suspendCancellableCoroutine { cont ->
                var webViewRef: WebView? = null
                var finished = false
                val pollRunnable = object : Runnable {
                    override fun run() {
                        if (finished) return
                        val cookies = runCatching {
                            CookieManager.getInstance().getCookie(targetUrl).orEmpty()
                        }.getOrDefault("")
                        if (cookies.contains("cf_clearance=")) {
                            cookieJar.syncFromWebView(targetUrl)
                            finished = true
                            cleanup(webViewRef)
                            if (cont.isActive) cont.resume(true)
                            return
                        }
                        mainHandler.postDelayed(this, 450L)
                    }
                }

                mainHandler.post {
                    try {
                        val wv = createSolverWebView()
                        webViewRef = wv
                        val cleanUa = KestrelHeaderSanitizer.sanitizeUserAgent(
                            wv.settings.userAgentString,
                            KestrelHeaderSanitizer.CHROME_MOBILE_UA
                        )
                        wv.settings.userAgentString = cleanUa
                        cookieJar.setUserAgentForHost(targetUrl, cleanUa)
                        wv.webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (finished) return
                                val checkUrl = url ?: targetUrl
                                val cookies = runCatching {
                                    CookieManager.getInstance().getCookie(checkUrl).orEmpty()
                                }.getOrDefault("")
                                val title = view?.title.orEmpty().lowercase(Locale.US)
                                val stillChallenged = title.contains("just a moment") ||
                                    title.contains("attention required") ||
                                    title.contains("ddos-guard")
                                if (!stillChallenged && cookies.contains("cf_clearance=")) {
                                    cookieJar.syncFromWebView(checkUrl)
                                    finished = true
                                    mainHandler.removeCallbacks(pollRunnable)
                                    cleanup(webViewRef)
                                    if (cont.isActive) cont.resume(true)
                                }
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true && !finished) {
                                    finished = true
                                    mainHandler.removeCallbacks(pollRunnable)
                                    cleanup(webViewRef)
                                    if (cont.isActive) cont.resume(false)
                                }
                            }
                        }
                        wv.loadUrl(targetUrl)
                        mainHandler.postDelayed(pollRunnable, 800L)
                    } catch (_: Throwable) {
                        if (!finished) {
                            finished = true
                            if (cont.isActive) cont.resume(false)
                        }
                    }
                }

                cont.invokeOnCancellation {
                    finished = true
                    mainHandler.removeCallbacks(pollRunnable)
                    mainHandler.post { cleanup(webViewRef) }
                }
            }
        }
        return result == true
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createSolverWebView(): WebView {
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        return WebView(appContext).apply {
            cm.setAcceptThirdPartyCookies(this, true)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.loadsImagesAutomatically = false
            settings.blockNetworkImage = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            // Keep the genuine WebView User-Agent so cookies remain consistent with the client engine.
            val baseUa = settings.userAgentString.orEmpty()
            settings.userAgentString = KestrelHeaderSanitizer.sanitizeUserAgent(
                baseUa,
                KestrelHeaderSanitizer.CHROME_MOBILE_UA
            )
        }
    }

    private fun cleanup(wv: WebView?) {
        if (wv == null) return
        runCatching {
            wv.stopLoading()
            wv.loadUrl("about:blank")
            wv.clearHistory()
            wv.destroy()
        }
    }

    fun clearHostCooldowns() {
        hostCooldownUntilMs.clear()
        solvedAtMs.clear()
    }

    companion object {
        const val HEADER_SKIP_CF = "X-Kestrel-Skip-Cf"
        const val HEADER_MEDIA_STREAM = "X-Kestrel-Media-Stream"
        private const val HOST_FAIL_COOLDOWN_MS = 45_000L

        private val challengeFailedFlag: ThreadLocal<Boolean> = ThreadLocal.withInitial { false }

        private val STATIC_MEDIA_EXTS = listOf(
            ".m3u8", ".m3u", ".mpd", ".ts", ".m4s", ".mp4", ".m4v", ".mkv", ".webm",
            ".aac", ".mp3", ".m4a", ".opus", ".ogg", ".flac", ".vtt", ".srt", ".ass",
            ".jpg", ".jpeg", ".png", ".gif", ".webp", ".avif", ".svg", ".ico", ".woff", ".woff2"
        )

        fun lastAttemptedChallengeFailed(): Boolean = challengeFailedFlag.get() == true
    }
}

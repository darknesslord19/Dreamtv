// SPDX-License-Identifier: GPL-3.0-or-later
package com.lagradost.cloudstream3.network

import android.util.Log
import android.webkit.CookieManager
import com.hikari.app.net.Http
import com.kestrel.core.network.KestrelCloudflareAutoBypass
import com.kestrel.core.network.KestrelCookieJar
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Headers
import okhttp3.Headers.Companion.toHeaders
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

/**
 * CloudStream `:app` CloudflareKiller interceptor matching upstream `recloudstream/cloudstream`
 * behavior with full Cloudflare status code coverage (`403, 429, 503, 520, 521, 522, 524, 525, 530`).
 * Plain API 429 rate limits without Cloudflare challenge HTML/headers are ignored so WebView is
 * never spun up unnecessarily.
 */
class CloudflareKiller : Interceptor {
    companion object {
        const val TAG = "CloudflareKiller"
        private val ERROR_CODES = setOf(403, 429, 503, 520, 521, 522, 524, 525, 530)
        private val CLOUDFLARE_SERVERS = setOf("cloudflare-nginx", "cloudflare")
        private const val HOST_FAIL_COOLDOWN_MS = 35_000L
        private val hostLocks = ConcurrentHashMap<String, Mutex>()
        private val hostCooldownUntilMs = ConcurrentHashMap<String, Long>()
        private val activeUrls = ThreadLocal.withInitial { HashSet<String>() }

        fun parseCookieMap(cookie: String): Map<String, String> {
            return cookie.split(";").associate {
                val split = it.split("=", limit = 2)
                (split.getOrNull(0)?.trim() ?: "") to (split.getOrNull(1)?.trim() ?: "")
            }.filter { it.key.isNotBlank() && it.value.isNotBlank() }
        }

        private fun resolveCloudStreamBaseClient(): OkHttpClient? = runCatching {
            val mainApiKt = Class.forName("com.lagradost.cloudstream3.MainAPIKt")
            val getApp = mainApiKt.methods.firstOrNull { it.name == "getApp" && it.parameterCount == 0 }
            val requestsObj = getApp?.invoke(null) ?: return@runCatching null
            val getBaseClient = requestsObj.javaClass.methods.firstOrNull {
                it.name == "getBaseClient" && it.parameterCount == 0
            }
            getBaseClient?.invoke(requestsObj) as? OkHttpClient
        }.getOrNull()
    }

    val savedCookies: MutableMap<String, Map<String, String>> = ConcurrentHashMap()

    fun getCookieHeaders(url: String): Headers {
        val host = runCatching { URI(url).host }.getOrNull().orEmpty()
        val headerMap = LinkedHashMap<String, String>()
        val solvedUa = KestrelCookieJar.getUserAgentForHost(url)
        if (!solvedUa.isNullOrBlank()) {
            headerMap["User-Agent"] = solvedUa
        }
        val cached = savedCookies[host].orEmpty().toMutableMap()
        runCatching {
            val raw = CookieManager.getInstance()?.getCookie(url)
            if (!raw.isNullOrBlank()) {
                cached.putAll(parseCookieMap(raw))
            }
        }
        if (cached.isNotEmpty()) {
            headerMap["Cookie"] = cached.entries.joinToString("; ") { "${it.key}=${it.value}" }
        }
        return headerMap.toHeaders()
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val urlKey = request.url.toString()
        val inFlight = activeUrls.get() ?: HashSet<String>().also { activeUrls.set(it) }
        if (!inFlight.add(urlKey)) {
            return chain.proceed(request)
        }
        return try {
            runBlocking {
                val host = request.url.host
                val cached = savedCookies[host]
                if (!cached.isNullOrEmpty()) {
                    val response = proceedWithCookies(chain, request, cached)
                    if (!isCloudflareChallenge(response)) {
                        return@runBlocking response
                    }
                    val fallbackResp = snapshotErrorResponse(response)
                    response.close()
                    savedCookies.remove(host)
                    bypassCloudflare(chain, request, forceWebView = true)?.let {
                        Log.d(TAG, "Refreshed cloudflare clearance for ${request.url}")
                        return@runBlocking it
                    }
                    return@runBlocking fallbackResp
                }

                val response = chain.proceed(request)
                if (!isCloudflareChallenge(response)) {
                    return@runBlocking response
                }
                val fallbackResp = snapshotErrorResponse(response)
                response.close()
                bypassCloudflare(chain, request, forceWebView = false)?.let {
                    Log.d(TAG, "Succeeded bypassing cloudflare: ${request.url}")
                    return@runBlocking it
                }
                Log.d(TAG, "Failed cloudflare at: ${request.url}")
                fallbackResp
            }
        } finally {
            inFlight.remove(urlKey)
        }
    }

    private fun snapshotErrorResponse(response: Response): Response {
        val ct = response.header("Content-Type")?.takeIf { it.isNotBlank() } ?: "text/plain; charset=utf-8"
        val mediaType = runCatching { ct.toMediaType() }.getOrElse { "text/plain; charset=utf-8".toMediaType() }
        val previewBytes = runCatching { response.peekBody(65_536L).bytes() }.getOrDefault(ByteArray(0))
        return response.newBuilder()
            .removeHeader("Content-Encoding")
            .header("Content-Type", ct)
            .header("Content-Length", previewBytes.size.toString())
            .body(previewBytes.toResponseBody(mediaType))
            .build()
    }

    private fun isCloudflareChallenge(response: Response): Boolean {
        if (response.code !in ERROR_CODES) return false
        val cfMitigated = response.header("cf-mitigated")?.lowercase().orEmpty()
        if ("challenge" in cfMitigated) return true
        // Only inspect HTML challenge interstitials; never launch WebView on empty-body
        // origin/CDN errors (e.g. HTTP 403/521/522/524) or plain API rate limits.
        val ct = response.header("Content-Type")?.lowercase().orEmpty()
        if (ct.isNotBlank() && !ct.contains("text/html") && !ct.contains("application/xhtml")) {
            return false
        }
        val peek = runCatching { response.peekBody(12_288L).string() }.getOrDefault("")
        if (peek.isBlank()) return false
        return KestrelCookieJar.isCloudflareOrWafHtml(peek)
    }

    private fun getWebViewCookie(url: String): String? = runCatching {
        CookieManager.getInstance()?.getCookie(url)
    }.getOrNull()

    private fun trySolveWithSavedCookies(request: Request): Boolean {
        val url = request.url.toString()
        val cookie = getWebViewCookie(url) ?: return false
        val solved = cookie.contains("cf_clearance")
        if (solved) {
            savedCookies[request.url.host] = parseCookieMap(cookie)
            KestrelCookieJar.syncFromWebView(url, KestrelCookieJar.getUserAgentForHost(url), cookie)
        }
        return solved
    }

    private fun proceedWithCookies(
        chain: Interceptor.Chain,
        request: Request,
        cookies: Map<String, String>
    ): Response {
        val reqUrl = request.url.toString()
        val mergedCookies = LinkedHashMap<String, String>()
        mergedCookies.putAll(cookies)
        request.header("Cookie")?.let { existing ->
            mergedCookies.putAll(parseCookieMap(existing))
        }
        val builder = request.newBuilder()
        val hasClearance = mergedCookies.keys.any { it.equals("cf_clearance", ignoreCase = true) }
        val explicitUa = request.header("User-Agent")?.takeIf { it.isNotBlank() }
        val solvedUa = KestrelCookieJar.getUserAgentForHost(reqUrl)
        if (solvedUa != null && (explicitUa == null || hasClearance)) {
            builder.header("User-Agent", solvedUa)
        }
        if (mergedCookies.isNotEmpty()) {
            builder.header("Cookie", mergedCookies.entries.joinToString("; ") { "${it.key}=${it.value}" })
        }
        // Prevent recursive triple-solving inside KestrelCloudflareAutoBypass/CloudflareInterceptor
        // once CloudflareKiller has already supplied clearance cookies.
        builder.header(KestrelCloudflareAutoBypass.HEADER_SKIP_CF, "1")
        val rebuilt = builder.build()
        val baseClient = resolveCloudStreamBaseClient()
        return if (baseClient != null && baseClient.interceptors.none { it === this }) {
            baseClient.newCall(rebuilt).execute()
        } else {
            chain.proceed(rebuilt)
        }
    }

    private suspend fun bypassCloudflare(
        chain: Interceptor.Chain,
        request: Request,
        forceWebView: Boolean
    ): Response? {
        val host = request.url.host
        val url = request.url.toString()
        val mutex = hostLocks.computeIfAbsent(host) { Mutex() }
        val cookies = mutex.withLock {
            if (!forceWebView) {
                savedCookies[host]?.takeIf { it.isNotEmpty() }?.let { return@withLock it }
                if (trySolveWithSavedCookies(request)) {
                    return@withLock savedCookies[host]
                }
            }
            val cooldownUntil = hostCooldownUntilMs[host] ?: 0L
            if (!forceWebView && System.currentTimeMillis() < cooldownUntil) {
                return@withLock null
            }
            val passthroughHeaders = buildMap<String, String> {
                request.header("User-Agent")?.takeIf { it.isNotBlank() }?.let { put("User-Agent", it) }
                request.header("Referer")?.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
                request.header("Accept-Language")?.takeIf { it.isNotBlank() }?.let { put("Accept-Language", it) }
            }
            Log.d(TAG, "Loading webview to solve cloudflare for $url")
            val rendered = runCatching {
                Http.renderPageForWaf(
                    url = url,
                    headers = passthroughHeaders,
                    timeoutMs = 20_000L
                )
            }.getOrNull()
            if (rendered != null) {
                val targetUrl = rendered.finalUrl.ifBlank { url }
                KestrelCookieJar.syncFromWebView(targetUrl, rendered.userAgent, rendered.cookies)
                if (targetUrl != url) {
                    KestrelCookieJar.syncFromWebView(url, rendered.userAgent, rendered.cookies)
                }
                val combinedCookie = rendered.cookies.ifBlank { getWebViewCookie(url).orEmpty() }
                val solvedChallenge = combinedCookie.contains("cf_clearance") ||
                    (rendered.html.isNotBlank() && !KestrelCookieJar.isCloudflareOrWafHtml(rendered.html))
                if (solvedChallenge && combinedCookie.isNotBlank()) {
                    val map = parseCookieMap(combinedCookie)
                    if (map.isNotEmpty()) {
                        savedCookies[host] = map
                        hostCooldownUntilMs.remove(host)
                    }
                } else {
                    hostCooldownUntilMs[host] = System.currentTimeMillis() + HOST_FAIL_COOLDOWN_MS
                }
            } else {
                hostCooldownUntilMs[host] = System.currentTimeMillis() + HOST_FAIL_COOLDOWN_MS
            }
            savedCookies[host]
        } ?: return null
        return proceedWithCookies(chain, request, cookies)
    }
}

package com.kizaku.sdk

import com.kestrel.core.network.KestrelCookieJar
import com.kestrel.core.network.KestrelDohDns
import com.kestrel.core.network.KestrelGlobalInterceptors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Headers.Companion.toHeaders
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.util.concurrent.TimeUnit

class ZakuHttpClient(
    private val defaultUserAgent: String =
        "Mozilla/5.0 (Linux; Android 14; Kestrel) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
) {
    // Share DoH, CookieJar, Accept-Encoding sanitizer, and automatic Cloudflare WebView bypass.
    // DisguisedHlsMediaInterceptor is intentionally omitted here because ZakuHttpClient fetches HTML/JSON APIs.
    val okHttp: OkHttpClient = OkHttpClient.Builder()
        .dns(KestrelDohDns)
        .cookieJar(KestrelCookieJar)
        .addInterceptor(KestrelGlobalInterceptors.acceptEncodingSanitizer)
        .addInterceptor(KestrelGlobalInterceptors.cloudflareBypass)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(28, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun getText(
        url: String,
        headers: Map<String, String> = emptyMap()
    ): String = withContext(Dispatchers.IO) {
        val merged = buildMap<String, String> {
            put("User-Agent", defaultUserAgent)
            put("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
            putAll(headers)
        }
        val request = Request.Builder()
            .url(url)
            .headers(merged.toHeaders())
            .get()
            .build()

        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw ZakuNetworkException(response.code, "HTTP ${response.code} for $url")
            }
            response.body?.string().orEmpty()
        }
    }

    suspend fun getDocument(
        url: String,
        headers: Map<String, String> = emptyMap()
    ): Document {
        val html = getText(url, headers)
        return Jsoup.parse(html, url)
    }

    suspend fun postForm(
        url: String,
        formParams: Map<String, String>,
        headers: Map<String, String> = emptyMap()
    ): String = withContext(Dispatchers.IO) {
        val formBody = FormBody.Builder().apply {
            formParams.forEach { (k, v) -> add(k, v) }
        }.build()

        val merged = buildMap<String, String> {
            put("User-Agent", defaultUserAgent)
            putAll(headers)
        }

        val request = Request.Builder()
            .url(url)
            .headers(merged.toHeaders())
            .post(formBody)
            .build()

        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw ZakuNetworkException(response.code, "HTTP ${response.code} for $url")
            }
            response.body?.string().orEmpty()
        }
    }
}

class ZakuNetworkException(val statusCode: Int, message: String) : Exception(message)

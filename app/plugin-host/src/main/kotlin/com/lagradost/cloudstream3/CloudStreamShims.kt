// SPDX-License-Identifier: GPL-3.0-or-later
package com.lagradost.cloudstream3

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import com.kestrel.core.network.KestrelCookieJar
import com.kestrel.core.network.KestrelDohDns
import com.kestrel.core.network.KestrelGlobalInterceptors
import com.kestrel.core.network.KestrelHeaderSanitizer
import com.kestrel.core.network.KestrelNetShieldRuntime
import com.lagradost.cloudstream3.utils.DataStore
import com.lagradost.cloudstream3.utils.Event
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.downloader.Response as NpResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.File
import java.lang.ref.WeakReference
import java.util.concurrent.TimeUnit

/**
 * Host-level compatibility shims matching CloudStream3's `:app` runtime API
 * (`CloudStreamApp.Companion`, `AcraApplication.Companion`, `CommonActivity`, `MainActivity`).
 * Compiled with Jetpack Compose enabled so `$stable` fields match `.cs3` expectations.
 *
 * CRITICAL FIX: `DisguisedHlsMediaInterceptor` is intentionally NOT installed on CloudStream's
 * NiceHttp `OkHttpClient` — it belongs strictly on the ExoPlayer client inside
 * `KestrelFastPlaybackHelper` so plugin HTML/JSON/embed requests are never corrupted before
 * Cloudflare bypass runs.
 */
open class CloudStreamApp : Application() {
    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        context = base
    }

    companion object {
        private const val BROWSER_UA =
            "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"

        @Volatile
        private var _context: WeakReference<Context>? = null

        @Volatile
        private var appContext: Context? = null

        var context: Context?
            get() = _context?.get() ?: appContext
            private set(value) {
                appContext = value?.applicationContext ?: appContext
                _context = value?.let { WeakReference(it) }
            }

        tailrec fun Context.getActivity(): Activity? = when (this) {
            is Activity -> this
            is ContextWrapper -> baseContext.getActivity()
            else -> CommonActivity.activity
        }

        fun bindContextOnly(context: Context) {
            val ctx = context.applicationContext ?: context
            if (appContext == null) {
                appContext = ctx
                _context = WeakReference(ctx)
            }
        }

        fun init(context: Context) {
            val ctx = context.applicationContext
            appContext = ctx
            _context = WeakReference(ctx)
            val tunedClient = configureCloudStreamNetworking(ctx)
            ensureNewPipeInitialized(tunedClient)
        }

        @Volatile
        private var newPipeInitialized = false

        private fun ensureNewPipeInitialized(baseClient: OkHttpClient?) {
            if (newPipeInitialized) return
            synchronized(this) {
                if (newPipeInitialized) return
                runCatching {
                    val npClient = (baseClient?.newBuilder() ?: OkHttpClient.Builder()
                        .dns(KestrelDohDns)
                        .cookieJar(KestrelCookieJar)
                        .addInterceptor(KestrelGlobalInterceptors.acceptEncodingSanitizer)
                        .addInterceptor(KestrelGlobalInterceptors.cloudflareBypass))
                        .connectTimeout(15, TimeUnit.SECONDS)
                        .readTimeout(30, TimeUnit.SECONDS)
                        .writeTimeout(15, TimeUnit.SECONDS)
                        .followRedirects(true)
                        .followSslRedirects(true)
                        .retryOnConnectionFailure(true)
                        .build()
                    NewPipe.init(KestrelNewPipeDownloader(npClient))
                    newPipeInitialized = true
                    Log.i("KestrelCS3", "NewPipeExtractor initialized for CloudStream YouTube/SmartTube plugins")
                }.onFailure {
                    Log.w("KestrelCS3", "NewPipeExtractor init failed: ${it.message}")
                }
            }
        }

        private class KestrelNewPipeDownloader(
            private val client: OkHttpClient
        ) : Downloader() {
            override fun execute(request: NpRequest): NpResponse {
                val httpMethod = request.httpMethod()
                val url = request.url()
                val headers = request.headers()
                val dataToSend = request.dataToSend()
                val requestBody: RequestBody? = dataToSend?.toRequestBody(null, 0, dataToSend.size)
                val reqBuilder = okhttp3.Request.Builder()
                    .method(httpMethod, requestBody)
                    .url(url)
                var hasUa = false
                for ((headerName, headerValueList) in headers) {
                    val cleanName = KestrelHeaderSanitizer.sanitizeName(headerName)
                    if (cleanName.isEmpty()) continue
                    if (cleanName.equals("user-agent", ignoreCase = true) && headerValueList.any { it.isNotBlank() }) {
                        hasUa = true
                    }
                    if (headerValueList.size > 1) {
                        reqBuilder.removeHeader(cleanName)
                        for (headerValue in headerValueList) {
                            val cleanVal = KestrelHeaderSanitizer.sanitizeValue(headerValue)
                            if (cleanVal.isNotEmpty()) {
                                reqBuilder.addHeader(cleanName, cleanVal)
                            }
                        }
                    } else if (headerValueList.size == 1) {
                        val cleanVal = KestrelHeaderSanitizer.sanitizeValue(headerValueList[0])
                        if (cleanVal.isNotEmpty()) {
                            reqBuilder.header(cleanName, cleanVal)
                        }
                    }
                }
                if (!hasUa) {
                    reqBuilder.header("User-Agent", KestrelHeaderSanitizer.CHROME_DESKTOP_UA)
                }
                client.newCall(reqBuilder.build()).execute().use { response ->
                    if (response.code == 429) {
                        throw ReCaptchaException("reCaptcha Challenge requested", url)
                    }
                    val bodyString = response.body?.string().orEmpty()
                    val latestUrl = response.request.url.toString()
                    return NpResponse(
                        response.code,
                        response.message,
                        response.headers.toMultimap(),
                        bodyString,
                        latestUrl
                    )
                }
            }
        }

        private fun configureCloudStreamNetworking(context: Context): OkHttpClient? {
            var updatedClient: OkHttpClient? = null
            runCatching {
                val mainApiKt = Class.forName("com.lagradost.cloudstream3.MainAPIKt")
                val getApp = mainApiKt.methods.firstOrNull { it.name == "getApp" && it.parameterCount == 0 }
                val requestsObj = getApp?.invoke(null) ?: return@runCatching
                val reqClass = requestsObj.javaClass

                runCatching {
                    val setHeaders = reqClass.methods.firstOrNull {
                        it.name == "setDefaultHeaders" && it.parameterCount == 1
                    }
                    setHeaders?.invoke(
                        requestsObj,
                        mapOf(
                            "User-Agent" to BROWSER_UA,
                            "Accept-Language" to "en-US,en;q=0.9"
                        )
                    )
                }

                runCatching {
                    val getBaseClient = reqClass.methods.firstOrNull {
                        it.name == "getBaseClient" && it.parameterCount == 0
                    }
                    val setBaseClient = reqClass.methods.firstOrNull {
                        it.name == "setBaseClient" && it.parameterCount == 1
                    }
                    val client = getBaseClient?.invoke(requestsObj) as? OkHttpClient
                    if (client != null && setBaseClient != null) {
                        val csDispatcher = Dispatcher().apply {
                            maxRequests = 96
                            maxRequestsPerHost = 16
                        }
                        val builder = KestrelNetShieldRuntime.applyNetShield(client.newBuilder())
                            .dispatcher(csDispatcher)
                            .connectionPool(ConnectionPool(20, 5, TimeUnit.MINUTES))
                            .dns(KestrelDohDns)
                            .cookieJar(KestrelCookieJar)
                            .cache(null)
                            .connectTimeout(14, TimeUnit.SECONDS)
                            .readTimeout(28, TimeUnit.SECONDS)
                            .writeTimeout(15, TimeUnit.SECONDS)
                            .retryOnConnectionFailure(true)
                            .followRedirects(true)
                            .followSslRedirects(true)
                        builder.interceptors().removeAll {
                            it === KestrelGlobalInterceptors.acceptEncodingSanitizer ||
                                it === KestrelGlobalInterceptors.cloudflareBypass ||
                                it.javaClass.simpleName == "DisguisedHlsMediaInterceptor"
                        }
                        val updated = builder
                            .addInterceptor(KestrelGlobalInterceptors.acceptEncodingSanitizer)
                            .addInterceptor(KestrelGlobalInterceptors.cloudflareBypass)
                            .build()
                        setBaseClient.invoke(requestsObj, updated)
                        updatedClient = updated
                    }
                }
            }.onFailure {
                Log.w("KestrelCS3", "CloudStream NiceHttp tuning skipped: ${it.message}")
            }
            return updatedClient
        }

        fun <T : Any> getKeyClass(path: String, valueType: Class<T>): T? =
            DataStore.getKey(path, valueType)

        fun <T : Any> setKeyClass(path: String, value: T) {
            DataStore.setKey(path, value)
        }

        fun <T : Any> getKey(path: String, valueType: Class<T>): T? =
            DataStore.getKey(path, valueType)

        fun <T> getKey(folder: String, path: String, valueType: Class<T>): T? =
            DataStore.getKey(folder, path, valueType)

        inline fun <reified T : Any> getKey(path: String): T? =
            getKeyClass(path, T::class.java)

        inline fun <reified T : Any> getKey(path: String, defVal: T?): T? =
            getKeyClass(path, T::class.java) ?: defVal

        inline fun <reified T : Any> getKey(folder: String, path: String): T? =
            getKey(folder, path, T::class.java)

        inline fun <reified T : Any> getKey(folder: String, path: String, defVal: T?): T? =
            getKey(folder, path, T::class.java) ?: defVal

        fun <T> setKey(path: String, value: T) {
            DataStore.setKey(path, value)
        }

        fun <T> setKey(folder: String, path: String, value: T) {
            DataStore.setKey(folder, path, value)
        }

        fun getKeys(folder: String): List<String>? =
            DataStore.getKeys(folder)

        fun removeKeys(folder: String): Int? =
            DataStore.removeKeys(folder)

        fun removeKey(path: String) {
            DataStore.removeKey(path)
        }

        fun removeKey(folder: String, path: String) {
            DataStore.removeKey(folder, path)
        }

        @Suppress("UNUSED_PARAMETER")
        fun openBrowser(url: String, fallbackWebView: Boolean = false, fragment: Fragment? = null) {
            val ctx = CommonActivity.activity ?: com.hikari.app.HikariApp.mainActivity ?: context ?: return
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(intent)
            }.onFailure {
                Log.w("KestrelCS3", "openBrowser failed for $url: ${it.message}")
            }
        }

        fun openBrowser(url: String, activity: Activity?) {
            val ctx = activity ?: CommonActivity.activity ?: com.hikari.app.HikariApp.mainActivity ?: context ?: return
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(intent)
            }.onFailure {
                Log.w("KestrelCS3", "openBrowser failed for $url: ${it.message}")
            }
        }
    }
}

/**
 * Legacy alias expected by CloudStream .cs3 plugins that access `AcraApplication.Companion`.
 */
class AcraApplication {
    companion object {
        val context: Context?
            get() = CloudStreamApp.context

        fun <T : Any> getKeyClass(path: String, valueType: Class<T>): T? =
            CloudStreamApp.getKeyClass(path, valueType)

        fun <T : Any> setKeyClass(path: String, value: T) {
            CloudStreamApp.setKeyClass(path, value)
        }

        fun <T : Any> getKey(path: String, valueType: Class<T>): T? =
            CloudStreamApp.getKey(path, valueType)

        fun <T> getKey(folder: String, path: String, valueType: Class<T>): T? =
            CloudStreamApp.getKey(folder, path, valueType)

        inline fun <reified T : Any> getKey(path: String): T? =
            CloudStreamApp.getKey(path)

        inline fun <reified T : Any> getKey(path: String, defVal: T?): T? =
            CloudStreamApp.getKey(path, defVal)

        inline fun <reified T : Any> getKey(folder: String, path: String): T? =
            CloudStreamApp.getKey(folder, path)

        inline fun <reified T : Any> getKey(folder: String, path: String, defVal: T?): T? =
            CloudStreamApp.getKey(folder, path, defVal)

        fun <T> setKey(path: String, value: T) =
            CloudStreamApp.setKey(path, value)

        fun <T> setKey(folder: String, path: String, value: T) =
            CloudStreamApp.setKey(folder, path, value)

        fun getKeys(folder: String): List<String>? =
            CloudStreamApp.getKeys(folder)

        fun removeKeys(folder: String): Int? =
            CloudStreamApp.removeKeys(folder)

        fun removeKey(path: String) =
            CloudStreamApp.removeKey(path)

        fun removeKey(folder: String, path: String) =
            CloudStreamApp.removeKey(folder, path)
    }
}

object CommonActivity {
    @Volatile
    private var activityRef: WeakReference<Activity>? = null

    var activity: Activity?
        get() = activityRef?.get()
        private set(value) {
            activityRef = value?.let { WeakReference(it) }
        }

    fun setActivityInstance(instance: Activity?) {
        activity = instance
    }

    fun showToast(message: String?, duration: Int? = Toast.LENGTH_SHORT) {
        val ctx = activity ?: CloudStreamApp.context ?: return
        if (message.isNullOrBlank()) return
        val toastDuration = duration ?: Toast.LENGTH_SHORT
        Handler(Looper.getMainLooper()).post {
            runCatching { Toast.makeText(ctx, message, toastDuration).show() }
        }
    }

    fun showToast(@StringRes message: Int, duration: Int? = Toast.LENGTH_SHORT) {
        val ctx = activity ?: CloudStreamApp.context ?: return
        val toastDuration = duration ?: Toast.LENGTH_SHORT
        Handler(Looper.getMainLooper()).post {
            runCatching { Toast.makeText(ctx, message, toastDuration).show() }
        }
    }

    fun showToast(act: Activity?, message: String?, duration: Int? = Toast.LENGTH_SHORT) {
        val ctx = act ?: activity ?: CloudStreamApp.context ?: return
        if (message.isNullOrBlank()) return
        val toastDuration = duration ?: Toast.LENGTH_SHORT
        Handler(Looper.getMainLooper()).post {
            runCatching { Toast.makeText(ctx, message, toastDuration).show() }
        }
    }
}

/**
 * Compatibility shim for CloudStream's `:app` `MainActivity.Companion` events and fields.
 */
class MainActivity {
    companion object {
        const val TAG = "MAINACT"
        const val ANIMATED_OUTLINE: Boolean = false
        const val API_NAME_EXTRA_KEY = "API_NAME_EXTRA_KEY"

        var activityResultLauncher: Any? = null
        var lastError: String? = null
        var nextSearchQuery: String? = null

        val afterPluginsLoadedEvent = Event<Boolean>()
        val mainPluginsLoadedEvent = Event<Boolean>()
        val afterRepositoryLoadedEvent = Event<Boolean>()
        val reloadHomeEvent = Event<Boolean>()
        val reloadAccountEvent = Event<Boolean>()
        val bookmarksUpdatedEvent = Event<Boolean>()

        fun setLastError(context: Context) {
            runCatching {
                val errorFile = context.filesDir.resolve("last_error")
                if (errorFile.exists() && errorFile.isFile) {
                    lastError = errorFile.readText()
                    errorFile.delete()
                }
            }
        }

        fun deleteFileOnExit(file: File) {
            runCatching { file.deleteOnExit() }
        }
    }
}

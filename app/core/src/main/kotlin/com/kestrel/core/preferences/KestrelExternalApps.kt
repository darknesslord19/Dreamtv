// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.core.preferences

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import com.kestrel.core.network.KestrelHeaderSanitizer
import java.util.Locale

data class ExternalAppOption(
    val packageName: String,
    val label: String
)

/**
 * Shared discovery and launch helpers for external video players and external download managers
 * (1DM/1DM+, ADM, FDM, Seal, YTDLnis, aria2app, browsers, etc.).
 *
 * Kept in `:core` so `:feature-settings`, `:feature-details`, and `:feature-player` can all use it
 * without cross-feature module dependencies.
 */
object KestrelExternalApps {

    private val KNOWN_DOWNLOAD_MANAGERS = listOf(
        "idm.internet.download.manager.plus",
        "idm.internet.download.manager",
        "idm.internet.download.manager.adm.lite",
        "com.dv.adm.pay",
        "com.dv.adm",
        "org.freedownloadmanager.fdm",
        "com.gianlu.aria2app",
        "com.junkfood.seal",
        "com.deniscerri.ytdl",
        "com.tachibana.downloader",
        "com.abdownloadmanager"
    )

    private val KNOWN_BROWSERS = setOf(
        "com.android.chrome",
        "com.brave.browser",
        "org.mozilla.firefox",
        "com.kiwibrowser.browser",
        "com.microsoft.emmx",
        "com.opera.browser",
        "com.sec.android.app.sbrowser",
        "com.vivaldi.browser"
    )

    private val SEND_ONLY_DOWNLOADERS = setOf(
        "com.junkfood.seal",
        "com.deniscerri.ytdl"
    )

    fun queryInstalledVideoPlayers(context: Context): List<ExternalAppOption> {
        val pm = context.packageManager
        val probe = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse("https://example.com/video.mp4"), "video/*")
        }
        return queryActivities(context, pm, probe)
            .sortedBy { it.label.lowercase(Locale.US) }
    }

    fun queryInstalledDownloaders(context: Context): List<ExternalAppOption> {
        val pm = context.packageManager
        val byPackage = LinkedHashMap<String, ExternalAppOption>()

        val probes = listOf(
            Intent(Intent.ACTION_VIEW).setDataAndType(
                Uri.parse("https://example.com/movie.mp4"),
                "application/octet-stream"
            ),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/movie.mp4")),
            Intent(Intent.ACTION_VIEW).setDataAndType(
                Uri.parse("https://example.com/movie.mp4"),
                "video/*"
            )
        )
        probes.forEach { intent ->
            queryActivities(context, pm, intent).forEach { opt ->
                byPackage.putIfAbsent(opt.packageName, opt)
            }
        }
        // Also detect popular share-intent downloaders (Seal / YTDLnis) even if they don't match VIEW probes
        KNOWN_DOWNLOAD_MANAGERS.forEach { pkg ->
            if (pkg != context.packageName && !byPackage.containsKey(pkg)) {
                val label = runCatching {
                    val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0L))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getApplicationInfo(pkg, 0)
                    }
                    pm.getApplicationLabel(appInfo)?.toString()?.trim()?.ifBlank { pkg } ?: pkg
                }.getOrNull()
                if (!label.isNullOrBlank()) {
                    byPackage[pkg] = ExternalAppOption(packageName = pkg, label = label)
                }
            }
        }

        return byPackage.values.sortedWith(
            compareBy<ExternalAppOption> { opt ->
                val dmIndex = KNOWN_DOWNLOAD_MANAGERS.indexOf(opt.packageName)
                when {
                    dmIndex >= 0 -> dmIndex
                    opt.packageName in KNOWN_BROWSERS -> 100
                    else -> 200
                }
            }.thenBy { it.label.lowercase(Locale.US) }
        )
    }

    fun isDedicatedDownloadManager(packageName: String): Boolean =
        packageName in KNOWN_DOWNLOAD_MANAGERS

    fun openExternalDownloader(
        context: Context,
        url: String,
        title: String,
        headers: Map<String, String> = emptyMap(),
        referer: String? = null,
        preferredPackage: String? = null
    ): Boolean {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
            !cleanUrl.startsWith("https://", ignoreCase = true)
        ) {
            Toast.makeText(context, "Only HTTP/HTTPS links can be sent to an external downloader", Toast.LENGTH_SHORT).show()
            return false
        }
        val uri = runCatching { Uri.parse(cleanUrl) }.getOrNull() ?: run {
            Toast.makeText(context, "Invalid download URL", Toast.LENGTH_SHORT).show()
            return false
        }

        val cleanHeaders = KestrelHeaderSanitizer.sanitizeMap(headers)
        if (KestrelHeaderSanitizer.isGoogleVideoUrl(cleanUrl)) {
            if (cleanHeaders.keys.none { it.equals("user-agent", ignoreCase = true) }) {
                cleanHeaders["User-Agent"] = KestrelHeaderSanitizer.resolveGoogleVideoUserAgent(cleanUrl)
            }
        } else {
            referer?.takeIf { it.isNotBlank() }?.let { rawRef ->
                val cleanRef = KestrelHeaderSanitizer.sanitizeValue(rawRef)
                if (cleanRef.isNotBlank() && cleanHeaders.keys.none { it.equals("referer", ignoreCase = true) }) {
                    cleanHeaders["Referer"] = cleanRef
                }
            }
        }

        val safeTitle = title.trim().ifBlank { "Video" }
        val ext = when {
            cleanUrl.contains(".m3u8", ignoreCase = true) -> "m3u8"
            cleanUrl.contains(".mkv", ignoreCase = true) -> "mkv"
            cleanUrl.contains(".webm", ignoreCase = true) -> "webm"
            else -> "mp4"
        }
        val safeFilename = safeTitle
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            .trim()
            .take(80)
            .ifBlank { "video" }
            .let { if (it.endsWith(".$ext", ignoreCase = true)) it else "$it.$ext" }

        val headerArray = cleanHeaders.flatMap { (k, v) -> listOf(k, v) }.toTypedArray()
        val headersBundle = Bundle().apply {
            cleanHeaders.forEach { (k, v) -> putString(k, v) }
        }
        val refValue = cleanHeaders.entries.firstOrNull { it.key.equals("referer", true) }?.value
        val uaValue = cleanHeaders.entries.firstOrNull { it.key.equals("user-agent", true) }?.value

        fun applyDownloadExtras(intent: Intent) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            intent.putExtra("title", safeTitle)
            intent.putExtra(Intent.EXTRA_TITLE, safeTitle)
            intent.putExtra("filename", safeFilename)
            intent.putExtra("android.intent.extra.FILENAME", safeFilename)
            if (headerArray.isNotEmpty()) {
                intent.putExtra("headers", headerArray)
                intent.putExtra("extra_headers", headersBundle)
            }
            if (!refValue.isNullOrBlank()) {
                intent.putExtra("referer", refValue)
                intent.putExtra("Referer", refValue)
            }
            if (!uaValue.isNullOrBlank()) {
                intent.putExtra("user_agent", uaValue)
                intent.putExtra("User-Agent", uaValue)
            }
        }

        val targetPkg = preferredPackage?.trim()?.takeIf { it.isNotBlank() }
        if (targetPkg != null) {
            if (targetPkg in SEND_ONLY_DOWNLOADERS) {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    setPackage(targetPkg)
                    putExtra(Intent.EXTRA_TEXT, cleanUrl)
                    putExtra(Intent.EXTRA_TITLE, safeTitle)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (runCatching { context.startActivity(sendIntent); true }.getOrDefault(false)) {
                    return true
                }
            }

            val viewDirect = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(targetPkg)
                applyDownloadExtras(this)
            }
            if (runCatching { context.startActivity(viewDirect); true }.getOrDefault(false)) {
                return true
            }

            val mimeDirect = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, if (ext == "m3u8") "application/vnd.apple.mpegurl" else "video/*")
                setPackage(targetPkg)
                applyDownloadExtras(this)
            }
            if (runCatching { context.startActivity(mimeDirect); true }.getOrDefault(false)) {
                return true
            }

            val sendFallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage(targetPkg)
                putExtra(Intent.EXTRA_TEXT, cleanUrl)
                putExtra(Intent.EXTRA_TITLE, safeTitle)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(sendFallback); true }.getOrDefault(false)) {
                return true
            }
        }

        val genericView = Intent(Intent.ACTION_VIEW, uri).apply {
            applyDownloadExtras(this)
        }
        return runCatching {
            val chooser = Intent.createChooser(genericView, "Download with…").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrElse {
            runCatching {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, cleanUrl)
                    putExtra(Intent.EXTRA_TITLE, safeTitle)
                }
                context.startActivity(
                    Intent.createChooser(share, "Send link to downloader…")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            }.getOrElse {
                Toast.makeText(context, "No external downloader or browser app found", Toast.LENGTH_SHORT).show()
                false
            }
        }
    }

    private fun queryActivities(
        context: Context,
        pm: PackageManager,
        probe: Intent
    ): List<ExternalAppOption> = runCatching {
        val matches = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(probe, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(probe, 0)
        }
        matches.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName
                ?.takeIf { it.isNotBlank() && it != context.packageName }
                ?: return@mapNotNull null
            val label = info.loadLabel(pm)?.toString()?.trim()?.ifBlank { pkg } ?: pkg
            ExternalAppOption(packageName = pkg, label = label)
        }.distinctBy { it.packageName }
    }.getOrDefault(emptyList())
}

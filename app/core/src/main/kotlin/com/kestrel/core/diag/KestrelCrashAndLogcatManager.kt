// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.core.diag

import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import com.kestrel.core.network.KestrelHeaderSanitizer
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Lightweight, zero-overhead Crash Reporter & Logcat Diagnostics Manager.
 *
 * - Installs a global [Thread.UncaughtExceptionHandler] that synchronously captures the full
 *   stack trace, device/memory info, and last 250 lines of `logcat` to `filesDir/logs/`.
 * - Maintains a bounded in-memory ring buffer of app events (plugin loads, player errors,
 *   suppressed promo dialogs, server search errors) and optionally appends to a 1 MB rotating file.
 * - Exports full live logcat + crash report bundles as shareable `.txt` files via FileProvider
 *   or saves directly into the user's Downloads folder.
 */
object KestrelCrashAndLogcatManager {
    private const val TAG = "KizakuDiag"
    private const val LOGS_DIR = "logs"
    private const val LATEST_CRASH_FILE = "latest_crash.txt"
    private const val SESSION_LOG_FILE = "session_events.log"
    private const val PREFS_NAME = "kizaku_diag_prefs"
    private const val KEY_UNREAD_CRASH = "unread_crash_pending"
    private const val KEY_KEEP_LOGS = "keep_local_logs"
    private const val MAX_RING_LINES = 400
    private const val MAX_SESSION_FILE_BYTES = 1024L * 1024L

    private val lock = Any()
    private val ringBuffer = ArrayDeque<String>(MAX_RING_LINES)
    private val fileExecutor = Executors.newSingleThreadExecutor()
    private val timeFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    private val fileStampFmt = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var installed = false

    @Volatile
    var keepLocalLogs: Boolean = true
        private set

    fun install(context: Context) {
        val ctx = context.applicationContext ?: context
        appContext = ctx
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        keepLocalLogs = prefs.getBoolean(KEY_KEEP_LOGS, true)

        if (installed) return
        synchronized(this) {
            if (installed) return
            installed = true
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    writeCrashReport(ctx, thread, throwable)
                }
                previousHandler?.uncaughtException(thread, throwable)
            }
            log(TAG, "I", "Crash & logcat manager initialized (${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE})")
        }
    }

    fun setKeepLocalLogs(context: Context, enabled: Boolean) {
        keepLocalLogs = enabled
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_KEEP_LOGS, enabled)
                .apply()
        }
    }

    fun hasUnreadCrash(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val pending = prefs.getBoolean(KEY_UNREAD_CRASH, false)
        if (!pending) return false
        return File(logsDir(context), LATEST_CRASH_FILE).exists()
    }

    fun markCrashSeen(context: Context) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_UNREAD_CRASH, false)
                .apply()
        }
    }

    fun logDiagnostic(
        component: String,
        provider: String,
        operation: String,
        status: String,
        details: String = "",
        error: Throwable? = null
    ) {
        val level = if (error != null || status.contains("FAIL", true) || status.contains("ERROR", true)) "W" else "I"
        val cleanDetails = KestrelHeaderSanitizer.redactSecrets(details)
        val msg = buildString {
            append('[').append(provider.ifBlank { "unknown" }).append("] ")
            append(operation).append(" -> ").append(status)
            if (cleanDetails.isNotBlank()) append(" | ").append(cleanDetails)
        }
        log(component, level, msg, error)
    }

    fun log(tag: String, level: String, message: String, error: Throwable? = null) {
        if (!keepLocalLogs && level != "E" && level != "W") return
        val ts = synchronized(lock) { timeFmt.format(Date()) }
        val safeMessage = KestrelHeaderSanitizer.redactSecrets(message)
        val safeErrorMsg = error?.message?.let(KestrelHeaderSanitizer::redactSecrets)
        val line = buildString {
            append(ts).append(" [").append(level).append('/').append(tag).append("] ").append(safeMessage)
            if (error != null) {
                append(" :: ").append(error.javaClass.simpleName).append(": ").append(safeErrorMsg)
            }
        }
        synchronized(lock) {
            while (ringBuffer.size >= MAX_RING_LINES) ringBuffer.removeFirst()
            ringBuffer.addLast(line)
        }
        val ctx = appContext
        if (ctx != null && keepLocalLogs) {
            fileExecutor.execute {
                runCatching {
                    val f = File(logsDir(ctx), SESSION_LOG_FILE)
                    if (f.length() > MAX_SESSION_FILE_BYTES) {
                        val trimmed = f.readLines().takeLast(250).joinToString("\n")
                        f.writeText(trimmed + "\n")
                    }
                    f.appendText(line + "\n")
                }
            }
        }
    }

    fun readLatestCrash(context: Context): String {
        val f = File(logsDir(context), LATEST_CRASH_FILE)
        return if (f.exists()) runCatching { f.readText() }.getOrDefault("") else ""
    }

    fun readPreviewText(context: Context): String {
        val sb = StringBuilder()
        val crash = readLatestCrash(context)
        if (crash.isNotBlank()) {
            sb.append("=== LATEST CRASH ===\n")
            sb.append(crash.take(3_500)).append("\n\n")
        }
        val recent = synchronized(lock) { ringBuffer.toList().takeLast(60) }
        if (recent.isNotEmpty()) {
            sb.append("=== RECENT APP EVENTS ===\n")
            recent.forEach { sb.append(it).append('\n') }
        }
        val liveTail = captureLogcatLines(maxLines = 120)
        if (liveTail.isNotBlank()) {
            sb.append("\n=== LIVE LOGCAT (LAST 120 LINES) ===\n")
            sb.append(liveTail.takeLast(5_000))
        }
        return sb.toString().ifBlank { "No crashes or logs recorded yet." }
    }

    fun exportFullLogcatBundle(context: Context): File {
        val dir = logsDir(context)
        val stamp = synchronized(lock) { fileStampFmt.format(Date()) }
        val outFile = File(dir, "kizaku_logcat_$stamp.txt")
        val content = buildString {
            appendLine(buildDeviceHeader(context))
            val crash = readLatestCrash(context)
            if (crash.isNotBlank()) {
                appendLine()
                appendLine("================ LATEST CRASH REPORT ================")
                appendLine(crash)
            }
            val sessionFile = File(dir, SESSION_LOG_FILE)
            if (sessionFile.exists()) {
                appendLine()
                appendLine("================ SESSION EVENTS LOG =================")
                appendLine(runCatching { sessionFile.readText() }.getOrDefault(""))
            } else {
                val recent = synchronized(lock) { ringBuffer.toList() }
                if (recent.isNotEmpty()) {
                    appendLine()
                    appendLine("================ IN-MEMORY EVENTS ===================")
                    recent.forEach { appendLine(it) }
                }
            }
            appendLine()
            appendLine("================ LIVE ANDROID LOGCAT ================")
            appendLine(captureLogcatLines(maxLines = 900).ifBlank { "(logcat returned empty output)" })
        }
        outFile.writeText(content)
        pruneOldExports(dir)
        return outFile
    }

    fun shareLogFile(context: Context, file: File) {
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Kizaku Logcat & Crash Report (${file.name})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(
            Intent.createChooser(shareIntent, "Share Kizaku Logcat").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }

    fun saveLogToDownloads(context: Context, file: File): String {
        val fileName = file.name
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/KizakuLogs")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create file in Downloads")
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: error("Could not write log file to Downloads")
            "Downloads/KizakuLogs/$fileName"
        } else {
            val targetDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: logsDir(context)
            targetDir.mkdirs()
            val dst = File(targetDir, fileName)
            file.copyTo(dst, overwrite = true)
            dst.absolutePath
        }
    }

    fun copyLatestCrashToClipboard(context: Context): Boolean {
        val text = readLatestCrash(context).ifBlank { readPreviewText(context) }
        if (text.isBlank()) return false
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
        cm.setPrimaryClip(ClipData.newPlainText("Kizaku Crash Log", text))
        return true
    }

    fun clearAllLogs(context: Context) {
        synchronized(lock) { ringBuffer.clear() }
        runCatching {
            val dir = logsDir(context)
            dir.listFiles()?.forEach { runCatching { it.delete() } }
            markCrashSeen(context)
        }
    }

    private fun writeCrashReport(ctx: Context, thread: Thread, throwable: Throwable) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val stamp = synchronized(lock) { fileStampFmt.format(Date()) }
        val report = buildString {
            appendLine(buildDeviceHeader(ctx))
            appendLine("Crash Time: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date())}")
            appendLine("Thread: ${thread.name} (id=${thread.id})")
            appendLine()
            appendLine("--- STACK TRACE ---")
            appendLine(sw.toString())
            val events = synchronized(lock) { ringBuffer.toList().takeLast(80) }
            if (events.isNotEmpty()) {
                appendLine()
                appendLine("--- RECENT APP EVENTS ---")
                events.forEach { appendLine(it) }
            }
            appendLine()
            appendLine("--- LOGCAT AT CRASH ---")
            appendLine(captureLogcatLines(maxLines = 250))
        }
        val dir = logsDir(ctx)
        File(dir, LATEST_CRASH_FILE).writeText(report)
        File(dir, "crash_$stamp.txt").writeText(report)
        pruneOldExports(dir)
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_UNREAD_CRASH, true)
            .commit()
        Log.e(TAG, "Saved crash report to ${File(dir, LATEST_CRASH_FILE).absolutePath}")
    }

    private fun buildDeviceHeader(ctx: Context): String {
        val pkgInfo = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull()
        val versionName = pkgInfo?.versionName ?: "unknown"
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo?.longVersionCode ?: -1L
        } else {
            @Suppress("DEPRECATION")
            pkgInfo?.versionCode?.toLong() ?: -1L
        }
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)
        val availMb = mi.availMem / (1024L * 1024L)
        val totalMb = mi.totalMem / (1024L * 1024L)
        val rt = Runtime.getRuntime()
        val heapUsedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
        val heapMaxMb = rt.maxMemory() / (1024L * 1024L)
        return buildString {
            appendLine("Kizaku Diagnostic Report")
            appendLine("Package: ${ctx.packageName} v$versionName ($versionCode)")
            appendLine("PID: ${Process.myPid()}")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("ABIs: ${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine("System RAM: ${availMb}MB free / ${totalMb}MB total (lowMemory=${mi.lowMemory})")
            appendLine("App Heap: ${heapUsedMb}MB used / ${heapMaxMb}MB max")
        }
    }

    private fun captureLogcatLines(maxLines: Int): String {
        return runCatching {
            val pid = Process.myPid().toString()
            val proc = ProcessBuilder("logcat", "-d", "-v", "time", "--pid=$pid", "-t", maxLines.toString())
                .redirectErrorStream(true)
                .start()
            val out = BufferedReader(InputStreamReader(proc.inputStream)).use { br ->
                br.readText()
            }
            proc.waitFor()
            if (out.isNotBlank()) out else {
                val fallback = ProcessBuilder("logcat", "-d", "-v", "time", "-t", maxLines.toString())
                    .redirectErrorStream(true)
                    .start()
                val fb = BufferedReader(InputStreamReader(fallback.inputStream)).use { it.readText() }
                fallback.waitFor()
                fb
            }
        }.getOrDefault("")
    }

    private fun logsDir(context: Context): File {
        return File(context.applicationContext.filesDir, LOGS_DIR).apply { mkdirs() }
    }

    private fun pruneOldExports(dir: File) {
        runCatching {
            val files = dir.listFiles { f ->
                f.isFile && (f.name.startsWith("crash_") || f.name.startsWith("kizaku_logcat_"))
            }?.sortedByDescending { it.lastModified() }.orEmpty()
            files.drop(10).forEach { runCatching { it.delete() } }
        }
    }
}

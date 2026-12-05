package com.sayho.sayload.data

import android.app.Application
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local-only crash and ANR log. Nothing is uploaded. The next launch can show the report so the
 * user can copy or share it by hand.
 */
object CrashReporter {
    private const val FILE = "crash_report.txt"
    private const val PREFS = "crash_prefs"
    private const val KEY_EXIT = "last_exit_ts"
    private const val MAX_CHARS = 24000

    @Volatile
    private var installed = false

    fun install(app: Application) {
        if (installed) return
        installed = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                append(app, header(app, "CRASH", thread.name) + android.util.Log.getStackTraceString(error) + "\n")
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Looks at how the previous process ended (Android 11+): records ANRs and native crashes. */
    fun checkPreviousExit(app: Application) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        runCatching {
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val exits = am.getHistoricalProcessExitReasons(app.packageName, 0, 8)
            if (exits.isEmpty()) return
            val last = prefs.getLong(KEY_EXIT, -1L)
            val newest = exits.maxOf { it.timestamp }
            if (last >= 0) {
                exits.filter { it.timestamp > last }
                    .filter { it.reason == ApplicationExitInfo.REASON_ANR || it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE }
                    .forEach { info ->
                        val kind = if (info.reason == ApplicationExitInfo.REASON_ANR) "ANR (app not responding)" else "NATIVE CRASH"
                        val trace = runCatching {
                            info.traceInputStream?.bufferedReader()?.use { it.readText() }?.take(8000)
                        }.getOrNull()
                        append(
                            app,
                            header(app, kind, "process exit at " + stamp(info.timestamp)) +
                                (info.description ?: "") + "\n" + (trace ?: "") + "\n"
                        )
                    }
            }
            prefs.edit().putLong(KEY_EXIT, newest).apply()
        }
    }

    fun pending(context: Context): String? {
        val f = File(context.filesDir, FILE)
        return runCatching { if (f.exists()) f.readText().takeIf { it.isNotBlank() } else null }.getOrNull()
    }

    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE).delete() }
    }

    @Suppress("DEPRECATION")
    private fun versionCodeOf(pi: android.content.pm.PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()

    private fun stamp(ts: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(ts))

    private fun header(context: Context, kind: String, where: String): String {
        val version = runCatching {
            val pi = context.packageManager.getPackageInfo(context.packageName, 0)
            "${pi.versionName} (${versionCodeOf(pi)})"
        }.getOrDefault("?")
        return buildString {
            append("=== SayLoad ").append(kind).append(" ===\n")
            append("Time: ").append(stamp(System.currentTimeMillis())).append('\n')
            append("App: ").append(version).append('\n')
            append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
            append("Android: ").append(Build.VERSION.RELEASE).append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n")
            append("ABI: ").append(Build.SUPPORTED_ABIS.firstOrNull() ?: "?").append('\n')
            append("Where: ").append(where).append("\n\n")
        }
    }

    @Synchronized
    private fun append(context: Context, text: String) {
        val f = File(context.filesDir, FILE)
        val old = runCatching { if (f.exists()) f.readText() else "" }.getOrDefault("")
        val merged = (old + text)
        f.writeText(if (merged.length > MAX_CHARS) merged.takeLast(MAX_CHARS) else merged)
    }
}

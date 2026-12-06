package com.sayho.sayload.data

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val version: String,
    val tag: String,
    val notes: String,
    val apkUrl: String,
    val sizeBytes: Long
)

/**
 * Checks the public GitHub release feed for a newer build and installs it through the system
 * package installer. No Play Store, no account, no server of ours.
 */
object UpdateChecker {
    private const val API = "https://api.github.com/repos/sayho974/nazzel-downloader/releases/latest"
    private const val PREFS = "update_prefs"
    private const val KEY_LAST = "last_check"
    private const val TAG = "SayLoad"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    /** The newer build when one is out; the UI watches this. */
    val available = MutableStateFlow<UpdateInfo?>(null)

    fun currentVersion(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty().ifBlank { "0" }
    }.getOrDefault("0")

    /** True when [remote] is a higher dotted version than [current]. */
    fun isNewer(current: String, remote: String): Boolean {
        fun parts(v: String) = v.trim().removePrefix("v").removePrefix("V")
            .split('.', '-', '+')
            .mapNotNull { it.toIntOrNull() }
        val a = parts(current)
        val b = parts(remote)
        if (b.isEmpty()) return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (y != x) return y > x
        }
        return false
    }

    fun lastChecked(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_LAST, 0L)

    /** At most one network check every 12 hours unless [force]. Never throws. */
    suspend fun check(context: Context, force: Boolean = false): UpdateInfo? = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong(KEY_LAST, 0L) < 12 * 3600_000L) {
            return@withContext available.value
        }
        val info = runCatching { fetchLatest() }.onFailure { Log.i(TAG, "update check failed ${it.message}") }.getOrNull()
        prefs.edit().putLong(KEY_LAST, now).apply()
        if (info == null) return@withContext available.value
        val current = currentVersion(context)
        val newer = isNewer(current, info.version)
        Log.i(TAG, "update check current=$current latest=${info.version} newer=$newer")
        available.value = if (newer) info else null
        available.value
    }

    private fun fetchLatest(): UpdateInfo {
        val request = Request.Builder()
            .url(API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "SayLoad-Android")
            .build()
        val body = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            response.body?.string().orEmpty()
        }
        if (body.isBlank()) throw IllegalStateException("empty response")
        val json = JSONObject(body)
        val tag = json.optString("tag_name").ifBlank { throw IllegalStateException("no tag") }
        val version = tag.removePrefix("v").removePrefix("V")
        var apkUrl = ""
        var apkSize = 0L
        var otherUrl = ""
        var otherSize = 0L
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                if (!name.endsWith(".apk")) continue
                val url = asset.optString("browser_download_url")
                val size = asset.optLong("size", 0L)
                if (name.contains("arm64") && apkUrl.isBlank()) {
                    apkUrl = url
                    apkSize = size
                } else if (otherUrl.isBlank()) {
                    otherUrl = url
                    otherSize = size
                }
            }
        }
        if (apkUrl.isBlank()) {
            apkUrl = otherUrl
            apkSize = otherSize
        }
        if (apkUrl.isBlank()) throw IllegalStateException("no apk asset")
        return UpdateInfo(version, tag, json.optString("body"), apkUrl, apkSize)
    }

    suspend fun download(context: Context, info: UpdateInfo, onProgress: (Int) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val out = File(dir, "SayLoad-${info.version}.apk")
            if (out.exists() && out.length() > 0L && (info.sizeBytes <= 0L || out.length() == info.sizeBytes)) {
                onProgress(100)
                return@withContext out
            }
            val request = Request.Builder()
                .url(info.apkUrl)
                .header("User-Agent", "SayLoad-Android")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
                val total = response.body?.contentLength() ?: 0L
                val input = response.body?.byteStream() ?: throw IllegalStateException("no body")
                input.use { source ->
                    out.outputStream().use { sink ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        var lastPct = -1
                        while (true) {
                            val read = source.read(buffer)
                            if (read <= 0) break
                            sink.write(buffer, 0, read)
                            done += read
                            if (total > 0L) {
                                val pct = ((done * 100L) / total).toInt()
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(pct)
                                }
                            }
                        }
                    }
                }
            }
            if (out.length() <= 0L) throw IllegalStateException("empty apk")
            onProgress(100)
            out
        }

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Sends the user to the system screen that lets this app install packages. */
    fun openInstallPermission(context: Context) {
        runCatching {
            context.startActivity(
                Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                    .setData(android.net.Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** Opens the system installer for [file]. Returns false when the permission is still missing. */
    fun install(context: Context, file: File): Boolean {
        if (!canInstall(context)) {
            openInstallPermission(context)
            return false
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            context.startActivity(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            true
        }.getOrDefault(false)
    }
}

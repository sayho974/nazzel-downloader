package com.sayho.sayload.data

import com.sayho.sayload.i18n.Tr
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import android.content.Context
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Thin, Arabic-error-aware wrapper around youtubedl-android (yt-dlp + FFmpeg).
 */
@Singleton
class DownloadEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: okhttp3.OkHttpClient
) {

    companion object {
        private val URL_REGEX = Regex("""https?://[^\s"'<>]+""")
        private var engineReady = false
        @Volatile var lastInitError: String? = null
    }

    /** Writes the in-app browser's cookies for this URL to a Netscape cookie file, or null if none. */
    private fun cookieFileFor(url: String): File? = runCatching {
        val host = android.net.Uri.parse(url).host ?: return null
        val raw = android.webkit.CookieManager.getInstance().getCookie(url)
        if (raw.isNullOrBlank()) return null
        val domain = "." + host.removePrefix("www.").removePrefix("m.")
        val sb = StringBuilder("# Netscape HTTP Cookie File\n")
        raw.split(";").forEach { part ->
            val i = part.indexOf('=')
            if (i > 0) {
                val name = part.substring(0, i).trim()
                val value = part.substring(i + 1).trim()
                sb.append("$domain\tTRUE\t/\tTRUE\t2147483647\t$name\t$value\n")
            }
        }
        val f = File(context.cacheDir, "cookies.txt")
        f.writeText(sb.toString())
        f
    }.getOrNull()

    private fun outputName(url: String): String =
        if (url.contains("instagram.com"))
            // Instagram: yt-dlp puts the handle in "channel", the numeric owner id in
            // "uploader_id" and the display name in "uploader". Name the file
            // <username>__<media id>, falling back to the numeric id only if the handle is missing.
            "%(channel,uploader_id|instagram)s__%(id)s.%(ext)s"
        else "%(title).120B.%(ext)s"

    /** Extracts the first http(s) link found inside a shared text. */
    fun extractUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val match = URL_REGEX.find(text) ?: return null
        return match.value.trimEnd('.', ',', ')', ']', '"', '\'', '،')
    }

    fun ensureInitialized() {
        if (engineReady) return
        synchronized(this) {
            if (engineReady) return
            EngineLog.init(context)
            try {
                YoutubeDL.getInstance().init(context)
                try {
                    FFmpeg.getInstance().init(context)
                } catch (t: Throwable) {
                    EngineLog.add("init", "ffmpeg init FAILED " + EngineLog.stack(t))
                    throw t
                }
                engineReady = true
                lastInitError = null
                EngineLog.add("init", "ok")
            } catch (t: Throwable) {
                lastInitError = EngineLog.stack(t)
                EngineLog.add("init", "FAILED " + lastInitError)
                throw IllegalStateException("engine init failed: " + (t.message ?: t.javaClass.simpleName), t)
            }
        }
    }

    fun engineVersion(): String? {
        runCatching { ensureInitialized() }
        val stored = runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()
        if (!stored.isNullOrBlank()) return stored
        return runCatching {
            val request = YoutubeDLRequest(listOf<String>()).addOption("--version")
            YoutubeDL.getInstance().execute(request, null, null).out.trim().lines().firstOrNull()
        }.getOrNull()
    }

    suspend fun updateEngine(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized()
            val status = YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
            context.getSharedPreferences("sayload_engine", Context.MODE_PRIVATE)
                .edit().putLong("last_update", System.currentTimeMillis()).apply()
            EngineLog.add("update", "manual status=$status version=${engineVersion()}")
            if (status == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE) Tr.t("المحرك محدّث بالفعل") else Tr.t("تم تحديث المحرك")
        }.onFailure { EngineLog.add("update", "manual FAILED " + EngineLog.stack(it)) }
    }

    private val updating = java.util.concurrent.atomic.AtomicBoolean(false)

    @Synchronized
    private fun updateBlocking(reason: String): Boolean {
        updating.set(true)
        return try {
            ensureInitialized()
            val status = YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
            context.getSharedPreferences("sayload_engine", Context.MODE_PRIVATE)
                .edit().putLong("last_update", System.currentTimeMillis()).apply()
            EngineLog.add("update", "$reason status=$status version=${engineVersion()}")
            true
        } catch (t: Throwable) {
            EngineLog.add("update", "$reason FAILED " + EngineLog.stack(t))
            false
        } finally {
            updating.set(false)
        }
    }

    /** Silent background refresh: at launch, and at most every 12 hours. */
    suspend fun refreshIfStale(force: Boolean = false) = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences("sayload_engine", Context.MODE_PRIVATE)
        val last = prefs.getLong("last_update", 0L)
        if (!force && System.currentTimeMillis() - last < 12L * 3600 * 1000) return@withContext
        updateBlocking("auto")
    }

    /** If a silent update is running, wait for it (bounded) so the first request uses the new engine. */
    private fun waitForUpdate() {
        var waited = 0
        while (updating.get() && waited < 60_000) {
            Thread.sleep(250); waited += 250
        }
    }

    private fun looksOutdated(t: Throwable): Boolean {
        val m = (t.message ?: "").lowercase()
        return listOf(
            "http error 403", "unable to extract", "nsig", "player", "signature", "http error 400",
            "sign in to confirm", "unable to download", "requested format is not available", "unexpected"
        ).any { m.contains(it) }
    }

    private fun retryAfterUpdate(): Boolean {
        val prefs = context.getSharedPreferences("sayload_engine", Context.MODE_PRIVATE)
        val last = prefs.getLong("last_update", 0L)
        if (System.currentTimeMillis() - last < 20L * 60 * 1000) return false
        return updateBlocking("auto-retry")
    }

    private fun infoFile(url: String) = File(context.cacheDir, "info/" + url.hashCode().toUInt().toString(16) + ".json")

    /** Text report shown on the diagnostics screen. */
    fun report(): String {
        val sb = StringBuilder()
        val pkg = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
        sb.append("SayLoad ").append(pkg?.versionName ?: "?").append('\n')
        sb.append("Device: ").append(android.os.Build.MANUFACTURER).append(' ').append(android.os.Build.MODEL)
            .append(" / Android ").append(android.os.Build.VERSION.RELEASE).append(" (API ").append(android.os.Build.VERSION.SDK_INT).append(")\n")
        sb.append("ABIs: ").append(android.os.Build.SUPPORTED_ABIS.joinToString(",")).append('\n')
        sb.append("Engine (yt-dlp): ").append(engineVersion() ?: "unknown").append('\n')
        sb.append("Init error: ").append(lastInitError ?: "none").append('\n')
        val libDir = File(context.applicationInfo.nativeLibraryDir)
        sb.append("Native libs: ").append(libDir.listFiles()?.joinToString(", ") { it.name + "=" + it.length() / 1024 + "K" } ?: "none").append('\n')
        val base = File(context.noBackupFilesDir, "youtubedl-android")
        sb.append("Engine dir: ").append(base.absolutePath).append(" exists=").append(base.exists()).append('\n')
        sb.append("--- log ---\n").append(EngineLog.text())
        return sb.toString()
    }

    /** Runs the whole path once (network, search, extraction, a tiny real download) and logs each step. */
    fun selfTest() {
        EngineLog.add("test", "start")
        runCatching { engineVersion() }.onSuccess { EngineLog.add("test", "yt-dlp version=$it") }
            .onFailure { EngineLog.add("test", "version FAILED " + EngineLog.stack(it)) }
        runCatching {
            val code = okHttpClient.newCall(okhttp3.Request.Builder().url("https://www.youtube.com/generate_204").build())
                .execute().use { it.code }
            EngineLog.add("test", "https probe youtube.com -> HTTP $code")
        }.onFailure { EngineLog.add("test", "https probe FAILED " + EngineLog.stack(it)) }
        runCatching {
            ensureInitialized()
            val request = YoutubeDLRequest("https://www.youtube.com/watch?v=jNQXAC9IVRw")
                .addOption("--dump-single-json").addOption("--no-warnings").addOption("--no-cache-dir")
            val out = YoutubeDL.getInstance().execute(request, null, null).out
            EngineLog.add("test", "extract OK, ${out.length} chars, has formats=" + out.contains("\"formats\""))
        }.onFailure { EngineLog.add("test", "extract FAILED " + (it.message ?: it.javaClass.simpleName).take(700)) }
        val dir = File(context.cacheDir, "selftest")
        runCatching {
            dir.deleteRecursively()
            val file = download(
                url = "https://www.youtube.com/watch?v=jNQXAC9IVRw",
                selector = "bv*[height<=240]+ba/b[height<=240]",
                isAudio = false, audioFormat = null, audioBitrate = 0, speedLimitKbps = 0,
                subtitleLang = null, mergeSubtitles = false, tempDir = dir, processId = "selftest"
            ) { }
            EngineLog.add("test", "download OK ${file.name} ${file.length() / 1024}K")
        }.onFailure { EngineLog.add("test", "download FAILED " + (it.message ?: it.javaClass.simpleName).take(700)) }
        dir.deleteRecursively()
        EngineLog.add("test", "end")
    }

    // ---------------------------------------------------------------- analysis

    private val analysisCache = object : LinkedHashMap<String, Pair<Long, MediaInfo>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, MediaInfo>>?) = size > 24
    }

    /** Starts analysing in the background so a later tap is instant. */
    suspend fun prefetch(url: String) {
        if (cachedInfo(url) == null) analyze(url)
    }

    private fun cachedInfo(url: String): MediaInfo? = synchronized(analysisCache) {
        analysisCache[url]?.takeIf { System.currentTimeMillis() - it.first < 10 * 60 * 1000 }?.second
    }

    suspend fun analyze(url: String): Result<MediaInfo> {
        cachedInfo(url)?.let { return Result.success(it) }
        return analyzeUncached(url).onSuccess { info ->
            synchronized(analysisCache) { analysisCache[url] = System.currentTimeMillis() to info }
        }
    }

    private suspend fun analyzeUncached(url: String): Result<MediaInfo> = withContext(Dispatchers.IO) {
        if (isImageUrl(url)) return@withContext Result.success(imageInfo(url))
        runCatching {
            ensureInitialized()
            waitForUpdate()
            fun run(): MediaInfo {
                val request = YoutubeDLRequest(url)
                    .addOption("--dump-single-json")
                    .addOption("--no-warnings")
                    .addOption("--no-cache-dir")
                    .addOption("--flat-playlist")
                cookieFileFor(url)?.let { request.addOption("--cookies", it.absolutePath) }
                val response = YoutubeDL.getInstance().execute(request, null, null)
                val json = response.out.lineSequence().firstOrNull { it.trimStart().startsWith("{") }
                    ?: throw IllegalStateException(Tr.t("لم يرجع المحرك أي بيانات"))
                val media = parseMedia(url, JSONObject(json))
                if (!media.isPlaylist) runCatching {
                    val f = infoFile(url); f.parentFile?.mkdirs(); f.writeText(json)
                }
                return media
            }
            try { run() } catch (t: Throwable) {
                if (looksOutdated(t) && retryAfterUpdate()) run() else throw t
            }
        }.recoverCatching { throw IllegalStateException(arabicError(it))
        }
    }

    private val searchCache = object : LinkedHashMap<String, Pair<Long, List<PlaylistEntry>>>(16, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, Pair<Long, List<PlaylistEntry>>>?
        ): Boolean = size > 12
    }

    /** YouTube search: real results, sorted by relevance or upload date, with a real duration filter. */
    /** HTTP requests used by the last [search] call: 1 for YouTube's own endpoint, 0 on a cache hit. */
    @Volatile
    var lastSearchRequests: Int = 0
        private set

    suspend fun search(
        query: String,
        sort: String = "RELEVANCE",
        duration: String = "ALL",
        limit: Int = 20,
        start: Int = 1
    ): Result<List<PlaylistEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val cacheKey = "$query|$sort|$duration|$limit|$start"
            synchronized(searchCache) {
                val hit = searchCache[cacheKey]
                if (hit != null && System.currentTimeMillis() - hit.first < 10 * 60_000L) {
                    lastSearchRequests = 0
                    return@withContext Result.success(hit.second)
                }
            }
            // YouTube's own search endpoint first: one request, no engine run, no python boot.
            val direct = if (start <= 1) runCatching { searchInnertube(query, sort, duration, limit) }.getOrNull() else null
            val result = if (!direct.isNullOrEmpty()) direct
                else searchViaEngine(query, sort, duration, limit, start)
            synchronized(searchCache) { searchCache[cacheKey] = System.currentTimeMillis() to result }
            result
        }.recoverCatching { throw IllegalStateException(arabicError(it)) }
    }

    /** The old path: a full yt-dlp run (24+ requests, python boot). Kept as the fallback and for paging. */
    private suspend fun searchViaEngine(
        query: String,
        sort: String,
        duration: String,
        limit: Int,
        start: Int
    ): List<PlaylistEntry> {
        ensureInitialized()
        lastSearchRequests = 0
        val prefix = if (sort == "DATE") "ytsearchdate" else "ytsearch"
        val wanted = if (duration == "ALL") limit else limit * 2
        val fetchCount = if (start > 1) start + wanted - 1 else wanted
        val target = "$prefix$fetchCount:$query"
        val request = YoutubeDLRequest(target)
            .addOption("--dump-single-json")
            .addOption("--no-warnings")
            .addOption("--no-cache-dir")
            .addOption("--flat-playlist")
        if (start > 1) request.addOption("--playlist-start", start)
        val response = YoutubeDL.getInstance().execute(request, null, null)
        val json = response.out.lineSequence().firstOrNull { it.trimStart().startsWith("{") }
            ?: throw IllegalStateException(Tr.t("لم يرجع المحرك أي نتائج"))
        val all = parsePlaylist(target, JSONObject(json)).entries
        val filtered = when (duration) {
            "SHORT" -> all.filter { it.durationSec in 1..239 }
            "MEDIUM" -> all.filter { it.durationSec in 240..1200 }
            "LONG" -> all.filter { it.durationSec > 1200 }
            else -> all
        }
        return filtered.take(limit)
    }

    // ------------------------------------------------ YouTube's own search endpoint

    private fun innertubeParams(sort: String, duration: String, channelsOnly: Boolean = false): String {
        fun varint(value: Int): ByteArray {
            var v = value
            val out = java.io.ByteArrayOutputStream()
            while (true) {
                val b = v and 0x7f
                v = v ushr 7
                if (v == 0) { out.write(b); break } else out.write(b or 0x80)
            }
            return out.toByteArray()
        }
        val buf = java.io.ByteArrayOutputStream()
        if (sort == "DATE") { buf.write(0x08); buf.write(varint(1)) }
        if (channelsOnly) {
            // filter field 2 (type) = 2 (channel)
            val inner = byteArrayOf(0x10) + varint(2)
            buf.write(0x12); buf.write(varint(inner.size)); buf.write(inner)
        } else {
            val dur = when (duration) { "SHORT" -> 1; "MEDIUM" -> 3; "LONG" -> 2; else -> 0 }
            if (dur != 0) {
                val inner = byteArrayOf(0x18) + varint(dur)
                buf.write(0x12); buf.write(varint(inner.size)); buf.write(inner)
            }
        }
        return android.util.Base64.encodeToString(
            buf.toByteArray(),
            android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP
        )
    }

    private fun innertubeSearchBody(query: String, params: String): String {
        val payload = JSONObject()
            .put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", "MWEB")
                        .put("clientVersion", "2.20240726.00.00")
                        .put("hl", if (Tr.lang == "ar") "ar" else "en")
                        .put("gl", "US")
                )
            )
            .put("query", query)
        if (params.isNotEmpty()) payload.put("params", params)
        return payload.toString()
    }

    private fun innertubeSearchCall(query: String, params: String): Pair<String, Long> {
        val request = okhttp3.Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/search?key=$INNERTUBE_KEY&prettyPrint=false")
            .post(innertubeSearchBody(query, params).toRequestBody("application/json".toMediaType()))
            .header("Content-Type", "application/json")
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 13; SayLoad) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36")
            .header("Accept-Language", if (Tr.lang == "ar") "ar,en;q=0.8" else "en,ar;q=0.8")
            .build()
        val started = System.currentTimeMillis()
        val body = okHttpClient.newCall(request).execute().use { it.body?.string() ?: "" }
        return body to (System.currentTimeMillis() - started)
    }

    private fun searchInnertube(query: String, sort: String, duration: String, limit: Int): List<PlaylistEntry> {
        val params = innertubeParams(sort, duration)
        val (body, ms) = innertubeSearchCall(query, params)
        if (body.isBlank()) throw IllegalStateException(Tr.t("لم يرجع المحرك أي نتائج"))
        lastSearchRequests = 1
        val videos = mutableListOf<JSONObject>()
        collectRenderers(JSONObject(body), "videoWithContextRenderer", videos)
        val entries = videos.mapIndexedNotNull { i, v -> entryFromSearchRenderer(v, i) }
        android.util.Log.i("SayLoad", "innertube search ms=$ms bytes=${body.length} videos=${entries.size} params=$params")
        if (entries.isEmpty()) throw IllegalStateException(Tr.t("لم يرجع المحرك أي نتائج"))
        return entries.take(limit)
    }

    private fun collectRenderers(node: Any?, name: String, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject(name)?.let { out.add(it) }
                val keys = node.keys()
                while (keys.hasNext()) collectRenderers(node.opt(keys.next()), name, out)
            }
            is JSONArray -> for (i in 0 until node.length()) collectRenderers(node.opt(i), name, out)
        }
    }

    private fun entryFromSearchRenderer(v: JSONObject, index: Int): PlaylistEntry? {
        val id = v.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")
            ?.optString("videoId").orEmpty().ifBlank { v.optString("videoId") }
        if (id.isBlank()) return null
        val title = v.optJSONObject("headline")?.optJSONArray("runs")?.optJSONObject(0)
            ?.optString("text").orEmpty()
        if (title.isBlank()) return null
        val byline = v.optJSONObject("shortBylineText")?.optJSONArray("runs")?.optJSONObject(0)
        val channelName = byline?.optString("text").orEmpty()
        val browse = byline?.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
        val handle = browse?.optString("canonicalBaseUrl").orEmpty()
        val channelId = browse?.optString("browseId").orEmpty()
        val channelUrl = when {
            handle.startsWith("/@") -> "https://www.youtube.com$handle"
            channelId.isNotBlank() -> "https://www.youtube.com/channel/$channelId"
            else -> ""
        }
        val durationText = v.optJSONObject("lengthText")?.optJSONArray("runs")?.optJSONObject(0)
            ?.optString("text").orEmpty()
        val viewsText = v.optJSONObject("shortViewCountText")?.optJSONArray("runs")?.optJSONObject(0)
            ?.optString("text").orEmpty()
        return PlaylistEntry(
            id = id,
            title = title,
            url = "https://www.youtube.com/watch?v=$id",
            durationSec = parseDurationText(durationText),
            thumbnail = searchThumbnail(v.optJSONObject("thumbnail")?.optJSONArray("thumbnails")),
            uploader = channelName,
            views = parseCountText(viewsText),
            index = index,
            channelUrl = channelUrl,
            channelName = channelName
        )
    }

    /** 320x180 thumb when YouTube offers it: a tenth of the bytes of the 720 one. */
    private fun searchThumbnail(thumbs: JSONArray?): String? {
        if (thumbs == null) return null
        var fallback: String? = null
        for (i in 0 until thumbs.length()) {
            val u = thumbs.optJSONObject(i)?.optString("url").orEmpty()
            if (u.isBlank()) continue
            if (u.contains("mqdefault")) return u
            if (fallback == null) fallback = u
        }
        return fallback
    }

    private fun parseDurationText(text: String): Long {
        if (text.isBlank()) return 0
        var total = 0L
        for (part in text.trim().split(":")) {
            val n = part.filter { it.isDigit() }.toLongOrNull() ?: return 0
            total = total * 60 + n
        }
        return total
    }

    private fun parseCountText(text: String): Long {
        val digits = text.filter { it.isDigit() }
        val n = digits.toLongOrNull() ?: return 0
        val lower = text.lowercase()
        return when {
            text.contains("ألف") || lower.contains("k") -> n * 1_000
            text.contains("مليون") || lower.contains("m") -> n * 1_000_000
            else -> n
        }
    }

    /** Search suggestions from YouTube's public suggestion endpoint. */
    suspend fun suggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        runCatching {
            val url = "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=ar&q=" +
                java.net.URLEncoder.encode(query, "UTF-8")
            val request = okhttp3.Request.Builder().url(url).build()
            val body = okHttpClient.newCall(request).execute().use { it.body?.string() ?: "" }
            val array = JSONArray(body)
            val items = array.optJSONArray(1) ?: return@runCatching emptyList<String>()
            (0 until items.length()).mapNotNull { items.optString(it).takeIf { v -> v.isNotBlank() } }
        }.getOrDefault(emptyList())
    }

    suspend fun analyzePlaylist(url: String): Result<PlaylistInfo> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized()
            fun fetch(target: String): PlaylistInfo {
                val request = YoutubeDLRequest(target)
                    .addOption("--dump-single-json")
                    .addOption("--no-warnings")
                    .addOption("--no-cache-dir")
                    .addOption("--flat-playlist")
                    .addOption("--playlist-end", 60)
                val response = YoutubeDL.getInstance().execute(request, null, null)
                val json = response.out.lineSequence().firstOrNull { it.trimStart().startsWith("{") }
                    ?: throw IllegalStateException(Tr.t("لم يرجع المحرك أي بيانات"))
                return parsePlaylist(target, JSONObject(json))
            }
            val target = channelVideosUrl(url)
            val first = fetch(target)
            if (first.entries.isNotEmpty() || target == url) first else fetch(url)
        }.recoverCatching { throw IllegalStateException(arabicError(it)) }
    }

    /**
     * A channel root URL only lists the channel's tabs, never its videos, so the
     * playlist screen came up empty. Channels are read from their Videos tab.
     */
    private fun channelVideosUrl(url: String): String {
        val u = url.trim().trimEnd('/')
        val isChannel = u.contains("youtube.com/@") || u.contains("/channel/") ||
            u.contains("/c/") || u.contains("/user/")
        if (!isChannel) return url
        if (u.endsWith("/videos") || u.endsWith("/shorts") || u.endsWith("/streams") || u.endsWith("/playlists")) return url
        return "$u/videos"
    }

    private fun parseMedia(url: String, root: JSONObject): MediaInfo {
        val type = root.optString("_type")
        if (type == "playlist" || type == "multi_video") {
            val entries = root.optJSONArray("entries")
            val count = root.optInt("playlist_count", entries?.length() ?: 0)
            return MediaInfo(
                url = url,
                id = root.optString("id"),
                title = root.optString("title", Tr.t("قائمة")),
                thumbnail = firstThumbnail(root),
                uploader = root.optString("uploader").ifBlank { root.optString("channel") },
                webpageUrl = root.optString("webpage_url", url),
                isPlaylist = true,
                isChannel = root.has("channel") || root.has("channel_id"),
                entryCount = count
            )
        }

        val duration = root.optLong("duration", 0)
        val formats = mutableListOf<FormatOption>()
        val formatsArray = root.optJSONArray("formats")

        var bestAudioSize = 0L
        var bestAudioId = ""
        if (formatsArray != null) {
            var bestAudioScore = -1
            for (i in 0 until formatsArray.length()) {
                val f = formatsArray.optJSONObject(i) ?: continue
                val vcodec = codecOf(f, "vcodec")
                val acodec = codecOf(f, "acodec")
                if (vcodec == "none" && acodec != "none" && acodec.isNotEmpty()) {
                    val size = f.optLong("filesize", 0).takeIf { it > 0 }
                        ?: f.optLong("filesize_approx", 0).takeIf { it > 0 }
                        ?: estimateVideoSize(f, duration)
                    val abr = f.optInt("abr", 0).let { if (it > 0) it else f.optInt("tbr", 0) }
                    val score = abr + (if (f.optString("ext") == "m4a") 10000 else 0)
                    if (score > bestAudioScore) {
                        bestAudioScore = score
                        bestAudioSize = size
                        bestAudioId = f.optString("format_id")
                    }
                }
            }
        }

        if (formatsArray != null) {
            // video: keep one consistent stream for every height (video-only, h264/mp4 first)
            val byHeight = LinkedHashMap<Int, JSONObject>()
            for (i in 0 until formatsArray.length()) {
                val f = formatsArray.optJSONObject(i) ?: continue
                if (codecOf(f, "vcodec") == "none") continue
                val height = heightOf(f)
                if (height <= 0) continue
                val current = byHeight[height]
                if (current == null || scoreFormat(f) > scoreFormat(current)) byHeight[height] = f
            }
            byHeight.entries.sortedByDescending { it.key }.forEach { (height, f) ->
                val size = f.optLong("filesize", 0).takeIf { it > 0 }
                    ?: f.optLong("filesize_approx", 0).takeIf { it > 0 }
                    ?: estimateVideoSize(f, duration)
                val acodecV = codecOf(f, "acodec")
                val hasAudio = acodecV != "none"
                val totalSize = if (size > 0 && !hasAudio && bestAudioSize > 0) size + bestAudioSize else size
                val id = f.optString("format_id")
                val selector = when {
                    id.isBlank() -> "bv*[height<=$height]+ba/b[height<=$height]"
                    hasAudio -> "$id/b[height<=$height]"
                    bestAudioId.isNotBlank() -> "$id+$bestAudioId/$id+ba/b[height<=$height]"
                    else -> "$id+ba/b[height<=$height]"
                }
                val codec = f.optString("vcodec").substringBefore('.').uppercase()
                formats += FormatOption(
                    id = id,
                    kind = "VIDEO",
                    label = labelFor(height, f.optInt("fps", 0)),
                    ext = "mp4",
                    height = height,
                    bitrateKbps = f.optInt("tbr", 0),
                    sizeBytes = totalSize,
                    selector = selector,
                    note = codec
                )
            }
        }

        // audio presets
        val audioPresets = listOf(
            Triple("MP3 320", "mp3", 320),
            Triple("MP3 192", "mp3", 192),
            Triple("MP3 128", "mp3", 128),
            Triple("MP3 96", "mp3", 96),
            Triple("M4A 256", "m4a", 256),
            Triple("M4A 192", "m4a", 192),
            Triple("AAC 192", "aac", 192),
            Triple("OPUS 160", "opus", 160),
            Triple("OGG 192", "ogg", 192),
            Triple("WAV", "wav", 0)
        )
        audioPresets.forEach { (label, fmt, bitrate) ->
            formats += FormatOption(
                id = "audio_$fmt$bitrate",
                kind = "AUDIO",
                label = label,
                ext = fmt,
                bitrateKbps = bitrate,
                sizeBytes = if (duration > 0) (bitrate * 1000L / 8L) * duration else 0,
                selector = "ba/b",
                note = fmt.uppercase()
            )
        }

        val subs = mutableListOf<String>()
        root.optJSONObject("subtitles")?.keys()?.forEach { subs += it }
        root.optJSONObject("automatic_captions")?.keys()?.forEach { if (!subs.contains(it)) subs += it }

        return MediaInfo(
            url = url,
            id = root.optString("id"),
            title = root.optString("title", Tr.t("بدون عنوان")),
            thumbnail = firstThumbnail(root),
            durationSec = duration,
            uploader = root.optString("uploader").ifBlank { root.optString("channel") },
            webpageUrl = root.optString("webpage_url", url),
            isPlaylist = false,
            formats = formats,
            subtitles = subs.take(40),
            description = root.optString("description").takeIf { it.isNotBlank() },
            extractor = root.optString("extractor").ifBlank { root.optString("extractor_key") },
            timestampSec = root.optLong("timestamp", 0),
            mediaId = root.optString("id"),
            channelUrl = root.optString("channel_url").ifBlank { root.optString("uploader_url") },
            username = root.optString("uploader_id")
                .ifBlank { root.optString("channel") }
                .ifBlank { root.optString("uploader") }
                .removePrefix("@")
        )
    }

    /** Codec text; JSON null or missing becomes "" (unknown), only a real "none" means no stream. */
    private fun codecOf(f: JSONObject, key: String): String {
        if (!f.has(key) || f.isNull(key)) return ""
        return f.optString(key, "").trim().lowercase().let { if (it == "null") "" else it }
    }

    /** Height from height, resolution, format ids/notes (sd/hd, 720p), or a sensible default for unlabeled video files. */
    private fun heightOf(f: JSONObject): Int {
        val h = f.optInt("height", 0)
        if (h > 0) return h
        val res = if (f.isNull("resolution")) "" else f.optString("resolution", "")
        Regex("(\\d{2,4})x(\\d{2,4})").find(res)?.let { return it.groupValues[2].toInt() }
        val tag = (if (f.isNull("format_note")) "" else f.optString("format_note", "")) + " " + f.optString("format_id", "") + " " + res
        Regex("(\\d{3,4})p").find(tag)?.let { return it.groupValues[1].toInt() }
        val w = f.optInt("width", 0)
        if (w > 0) return (w * 9 / 16)
        val lower = tag.lowercase()
        if (Regex("\\bhd\\b|^hd| hd").containsMatchIn(lower)) return 720
        if (Regex("\\bsd\\b|^sd| sd").containsMatchIn(lower)) return 360
        val ext = f.optString("ext", "").lowercase()
        if (ext in setOf("mp4", "webm", "mkv", "mov", "m4v", "avi", "flv", "ogv", "3gp") && codecOf(f, "acodec") != "none") return 480
        return 0
    }

    private fun scoreFormat(f: JSONObject): Int {
        var score = minOf(f.optInt("tbr", 0), 4000)
        val vcodec = f.optString("vcodec")
        if (vcodec.startsWith("avc")) score += 100000
        if (f.optString("ext") == "mp4") score += 20000
        if (f.optString("acodec", "none") == "none") score += 5000 // video-only: pairs with the same audio everywhere
        return score
    }

    private fun labelFor(height: Int, fps: Int): String = when {
        height >= 4320 -> "4320p 8K"
        height >= 2160 -> "2160p 4K"
        height >= 1440 -> "1440p"
        height >= 1080 -> if (fps >= 50) "1080p60" else "1080p"
        height >= 720 -> if (fps >= 50) "720p60" else "720p"
        else -> "${height}p"
    }

    private fun estimateVideoSize(f: JSONObject, duration: Long): Long {
        val tbr = f.optInt("tbr", 0)
        return if (tbr > 0 && duration > 0) tbr * 1000L / 8L * duration else 0
    }

    private fun firstThumbnail(root: JSONObject): String? {
        val thumbs = root.optJSONArray("thumbnails")
        if (thumbs != null && thumbs.length() > 0) {
            var fallback: String? = null
            for (i in 0 until thumbs.length()) {
                val t = thumbs.optJSONObject(i) ?: continue
                val u = t.optString("url")
                if (u.isBlank()) continue
                if (fallback == null) fallback = u
                val w = t.optInt("width", 0)
                if (w in 240..480) return smallThumb(u)
            }
            if (fallback != null) return smallThumb(fallback)
        }
        return root.optString("thumbnail").takeIf { it.isNotBlank() }?.let { smallThumb(it) }
    }

    /**
     * YouTube offers hq720 (about 180 KB). A list row is 140x80dp, so the 320x180
     * variant (about 10 KB) is all we need. Same picture, one eighteenth of the bytes.
     */
    private fun smallThumb(url: String): String {
        if (url.contains("ytimg.com/vi/")) {
            val id = url.substringAfter("/vi/").substringBefore('/')
            if (id.isNotBlank()) return "https://i.ytimg.com/vi/$id/mqdefault.jpg"
        }
        return url
    }

    private fun parsePlaylist(url: String, root: JSONObject): PlaylistInfo {
        val entriesArray = root.optJSONArray("entries")
        val list = mutableListOf<PlaylistEntry>()
        if (entriesArray != null) {
            for (i in 0 until entriesArray.length()) {
                val e = entriesArray.optJSONObject(i) ?: continue
                // a channel root returns its tabs (Videos / Live / Shorts) as nested playlists
                if (e.optString("_type") == "playlist" && e.optString("url").isBlank()) continue
                val videoUrl = e.optString("url").ifBlank {
                    e.optString("webpage_url").ifBlank {
                        e.optString("id").let { if (it.isBlank()) "" else "https://www.youtube.com/watch?v=$it" }
                    }
                }
                if (videoUrl.isBlank()) continue
                list += PlaylistEntry(
                    id = e.optString("id"),
                    title = e.optString("title", Tr.t("بدون عنوان")),
                    url = videoUrl,
                    durationSec = e.optLong("duration", 0),
                    thumbnail = firstThumbnail(e),
                    uploader = e.optString("uploader").ifBlank { e.optString("channel") },
                    views = e.optLong("view_count", 0),
                    index = i,
                    channelUrl = e.optString("channel_url").ifBlank { e.optString("uploader_url") },
                    channelName = e.optString("channel").ifBlank { e.optString("uploader") }
                )
            }
        }
        val isChannel = root.has("channel") || root.has("channel_id") || root.optString("_type") == "playlist" && root.optString("ie_key") == "YoutubeTab"
        return PlaylistInfo(
            title = root.optString("title", Tr.t("قائمة التشغيل")),
            url = url,
            isChannel = isChannel,
            entries = list,
            total = root.optInt("playlist_count", list.size)
        )
    }

    // ---------------------------------------------------------------- download

    data class ProgressUpdate(val percent: Float, val etaSeconds: Long, val line: String)

    /**
     * Downloads one task into [tempDir] and returns the produced media file.
     */
    private val INNERTUBE_KEY = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"

    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "avif", "bmp")

    fun isImageUrl(url: String): Boolean {
        val ext = url.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase()
        return ext in imageExtensions
    }

    private fun imageInfo(url: String): MediaInfo {
        val ext = url.substringBefore('?').substringBefore('#').substringAfterLast('.', "jpg").lowercase()
        val name = url.substringBefore('?').substringAfterLast('/').substringBeforeLast('.', "image")
        return MediaInfo(
            url = url,
            title = name.ifBlank { "image" },
            webpageUrl = url,
            extractor = "image",
            formats = listOf(
                FormatOption(id = "image", kind = "IMAGE", label = Tr.t("صورة"), ext = ext, selector = "b")
            )
        )
    }

    /** Saves a picture straight from the network, no yt-dlp involved. */
    fun downloadImage(
        url: String,
        tempDir: File,
        processId: String,
        headers: Map<String, String> = emptyMap()
    ): File {
        tempDir.mkdirs()
        val rawExt = url.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase()
        val ext = if (rawExt in imageExtensions) rawExt else "jpg"
        val out = File(tempDir, "img_$processId.$ext")
        var conn: java.net.HttpURLConnection? = null
        try {
            conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 30_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
                if (getRequestProperty("User-Agent") == null) {
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13; SayLoad)")
                }
            }
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException(Tr.f("تعذّر تنزيل الصورة (رمز %s)", code))
            conn.inputStream.use { input -> out.outputStream().use { input.copyTo(it) } }
            if (out.length() <= 0L) throw IllegalStateException(Tr.t("الملف فارغ"))
        } finally {
            runCatching { conn?.disconnect() }
        }
        return out
    }

    /** Direct playable URL for the in-app stream preview (single progressive stream). */
    suspend fun directUrl(url: String, selector: String = "b[height<=720]/b"): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureInitialized()
                val request = YoutubeDLRequest(url)
                    .addOption("-f", selector)
                    .addOption("-g")
                    .addOption("--no-playlist")
                    .addOption("--no-warnings")
                cookieFileFor(url)?.let { request.addOption("--cookies", it.absolutePath) }
                val out = YoutubeDL.getInstance().execute(request, null, null).out
                out.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("http") }
                    ?: throw IllegalStateException(Tr.t("تعذّر تجهيز المعاينة"))
            }.recoverCatching { throw IllegalStateException(arabicError(it)) }
        }

    fun download(
        url: String,
        selector: String,
        isAudio: Boolean,
        audioFormat: String?,
        audioBitrate: Int,
        speedLimitKbps: Int,
        videoContainer: String = "mp4",
        subtitleLang: String?,
        mergeSubtitles: Boolean,
        tempDir: File,
        processId: String,
        headers: Map<String, String> = emptyMap(),
        onProgress: (ProgressUpdate) -> Unit
    ): File {
        ensureInitialized()
        tempDir.mkdirs()
        fun build(useInfo: Boolean): YoutubeDLRequest {
        val request = (if (useInfo) YoutubeDLRequest(listOf<String>()).addOption("--load-info-json", infoFile(url).absolutePath) else YoutubeDLRequest(url))
            .addOption("-f", selector)
            .addOption("-o", File(tempDir, outputName(url)).absolutePath)
            .addOption("--no-playlist")
            .addOption("--no-warnings")
            .addOption("--newline")
            .addOption("--no-mtime")
            .addOption("--continue")
            .addOption("--retries", 10)
            .addOption("--fragment-retries", 10)
        cookieFileFor(url)?.let { request.addOption("--cookies", it.absolutePath) }

        if (isAudio) {
            request.addOption("-x")
            request.addOption("--audio-format", audioFormat ?: "mp3")
            request.addOption("--audio-quality", "${audioBitrate}K")
            request.addOption("--embed-thumbnail")
            request.addOption("--embed-metadata")
        } else {
            request.addOption("--merge-output-format", videoContainer)
            if (videoContainer != "mp4") request.addOption("--remux-video", videoContainer)
        }

        // the page's own headers, needed by many CDNs for streamed media
        headers.forEach { (key, value) ->
            if (key.isNotBlank() && value.isNotBlank()) request.addOption("--add-header", "$key: $value")
        }

        // multi-connection download of DASH/HLS fragments where the server allows it
        request.addOption("--concurrent-fragments", 16)
        // big ranged requests avoid per-connection throttling (notably on YouTube)
        request.addOption("--http-chunk-size", "10M")
        request.addOption("--buffer-size", "256K")

        if (speedLimitKbps > 0) request.addOption("--limit-rate", "${speedLimitKbps}K")

        if (!subtitleLang.isNullOrBlank()) {
            request.addOption("--write-subs")
            request.addOption("--write-auto-subs")
            request.addOption("--sub-langs", subtitleLang)
            if (mergeSubtitles) request.addOption("--embed-subs")
        }

        return request
        }
        waitForUpdate()
        // reuse the extraction done while the format sheet was open: skips ~10-20s of start-up
        val cached = infoFile(url).takeIf { it.exists() && System.currentTimeMillis() - it.lastModified() < 25 * 60 * 1000 }
        fun exec(req: YoutubeDLRequest) = YoutubeDL.getInstance().execute(req, processId) { progress, eta, line ->
            onProgress(ProgressUpdate(progress, eta, line ?: ""))
        }
        var response = if (cached != null) {
            try { exec(build(true)) } catch (t: Throwable) {
                EngineLog.add("download", "cached-info run failed, retrying with URL: " + (t.message ?: "").take(200))
                null
            }
        } else null
        if (response == null) {
            response = try { exec(build(false)) } catch (t: Throwable) {
                EngineLog.add("download", "attempt 1 failed: " + (t.message ?: t.javaClass.simpleName).take(500))
                try {
                    if (looksOutdated(t) && retryAfterUpdate()) exec(build(false)) else throw t
                } catch (t2: Throwable) {
                    // last resort: relaxed format plus alternate YouTube clients
                    EngineLog.add("download", "attempt 2 failed: " + (t2.message ?: t2.javaClass.simpleName).take(500))
                    val fb = build(false)
                    fb.addOption("--extractor-args", "youtube:player_client=tv,ios,web")
                    fb.addOption("-f", if (isAudio) "ba/b" else "bv*+ba/b")
                    try { exec(fb) } catch (t3: Throwable) {
                        EngineLog.add("download", "fallback failed: " + (t3.message ?: t3.javaClass.simpleName).take(500))
                        throw t3
                    }
                }
            }
        }
        if (response.exitCode != 0 && response.out.isBlank()) {
            throw IllegalStateException(arabicError(RuntimeException(response.err)))
        }
        val produced = tempDir.listFiles()
            ?.filter { it.isFile && it.length() > 0 && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
            ?.filter { !it.extension.lowercase().matches(Regex("(srt|vtt|ass|jpg|png|webp|description|json)")) }
            ?.maxByOrNull { it.length() }
            ?: throw IllegalStateException(Tr.t("لم يتم إنشاء الملف. جرّب جودة أخرى."))
        return produced
    }

    fun cancel(processId: String): Boolean =
        runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }.getOrDefault(false)

    /** Maps engine errors to a clear Arabic message and always keeps the real reason visible. */
    fun arabicError(t: Throwable): String {
        val original = t.message ?: ""
        val raw = original.lowercase()
        EngineLog.add("error", EngineLog.stack(t) + " :: " + original.take(800))
        val detail = original.lines().lastOrNull { it.contains("ERROR", ignoreCase = true) }
            ?: original.lines().lastOrNull { it.isNotBlank() }
            ?: t.javaClass.simpleName
        val tail = "\n" + detail.trim().take(220)
        val network = listOf(
            "unable to resolve host", "name or service not known", "temporary failure in name resolution",
            "network is unreachable", "connection refused", "connection reset", "timed out", "no route to host",
            "failed to establish a new connection", "unknownhostexception", "no address associated"
        )
        return when {
            raw.contains("engine init failed") ->
                Tr.t("تعذّر تشغيل محرك التحميل على هذا الجهاز.") + tail
            raw.contains("unsupported url") || raw.contains("no suitable") ->
                Tr.t("الرابط غير مدعوم أو غير صالح.")
            raw.contains("private video") ->
                Tr.t("هذا الفيديو خاص ولا يمكن تحميله.")
            raw.contains("age") && raw.contains("confirm") ->
                Tr.t("الفيديو مقيّد بالعمر ويحتاج تسجيل دخول.")
            raw.contains("sign in") || raw.contains("login") || raw.contains("cookies") ->
                Tr.t("المحتوى يحتاج تسجيل دخول. سجّل الدخول من المتصفح المدمج ثم أعد المحاولة.") + tail
            raw.contains("not available in your country") || raw.contains("geo") ->
                Tr.t("المحتوى محجوب جغرافياً.")
            raw.contains("http error 429") || raw.contains("too many requests") ->
                Tr.t("المنصة حدّت الطلبات مؤقتاً (429). جرّب بعد قليل أو قلّل التحميلات المتزامنة.")
            raw.contains("http error 403") ->
                Tr.t("رفضت المنصة الطلب (403). سيتم تحديث المحرك تلقائياً، أعد المحاولة بعد قليل.") + tail
            raw.contains("ffmpeg") ->
                Tr.t("أداة FFmpeg غير جاهزة.") + tail
            network.any { raw.contains(it) } ->
                Tr.t("تعذّر الاتصال بالشبكة. تحقق من الإنترنت وأعد المحاولة.") + tail
            raw.contains("requested format") ->
                Tr.t("الجودة المطلوبة غير متاحة لهذا الفيديو. اختر جودة أخرى.")
            raw.contains("live event") || raw.contains("is live") ->
                Tr.t("البث المباشر غير مدعوم للتحميل.")
            raw.contains("memory") -> Tr.t("الذاكرة غير كافية لمعالجة هذا الملف.")
            original.isNotBlank() -> Tr.t("فشل التحميل: ") + original.take(300)
            else -> Tr.t("فشل غير معروف. سنحدّث المحرك تلقائياً، أعد المحاولة بعد قليل.") + tail
        }
    }

    // ------------------------------------------------------------ channel / lists search

    private fun searchUrl(query: String, filter: String): String =
        "https://www.youtube.com/results?search_query=" + java.net.URLEncoder.encode(query, "UTF-8") + "&sp=" + filter

    /** First channel that matches a YouTube search, with its subscriber count when known. */
    suspend fun searchChannel(query: String): Result<ChannelInfo> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized()
            val request = YoutubeDLRequest(searchUrl(query, "EgIQAg%3D%3D"))
                .addOption("--dump-single-json")
                .addOption("--no-warnings")
                .addOption("--no-cache-dir")
                .addOption("--flat-playlist")
                .addOption("--playlist-end", 1)
            val response = YoutubeDL.getInstance().execute(request, null, null)
            val json = response.out.lineSequence().firstOrNull { it.trimStart().startsWith("{") }
                ?: throw IllegalStateException("no channel data")
            val e = JSONObject(json).optJSONArray("entries")?.optJSONObject(0)
                ?: throw IllegalStateException("no channel")
            ChannelInfo(
                name = e.optString("title").ifBlank { e.optString("channel") },
                url = e.optString("url").ifBlank { e.optString("channel_url") },
                thumbnail = firstThumbnail(e),
                subscribers = e.optLong("channel_follower_count", 0)
            )
        }
    }

    /** Channels that match a search: one innertube request, engine only as fallback. */
    suspend fun searchChannels(query: String, limit: Int = 12): Result<List<ChannelInfo>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val direct = runCatching { channelsInnertube(query, limit) }.getOrNull()
                val list = if (!direct.isNullOrEmpty()) direct else channelsViaEngine(query, limit)
                if (list.isEmpty()) throw IllegalStateException(Tr.t("لا توجد قنوات لهذا البحث"))
                list
            }.recoverCatching { throw IllegalStateException(arabicError(it)) }
        }

    private fun channelsInnertube(query: String, limit: Int): List<ChannelInfo> {
        val params = innertubeParams("RELEVANCE", "ALL", channelsOnly = true)
        val (body, ms) = innertubeSearchCall(query, params)
        if (body.isBlank()) throw IllegalStateException(Tr.t("لا توجد قنوات لهذا البحث"))
        lastSearchRequests = 1
        val raw = mutableListOf<JSONObject>()
        collectRenderers(JSONObject(body), "compactChannelRenderer", raw)
        val list = raw.mapNotNull { c ->
            val id = c.optString("channelId")
            val name = c.optJSONObject("displayName")?.optJSONArray("runs")?.optJSONObject(0)
                ?.optString("text").orEmpty()
            if (id.isBlank() || name.isBlank()) return@mapNotNull null
            val avatar = searchThumbnail(c.optJSONObject("thumbnail")?.optJSONArray("thumbnails"))
                ?.let { if (it.startsWith("//")) "https:$it" else it }
            ChannelInfo(
                name = name,
                url = "https://www.youtube.com/channel/$id",
                thumbnail = avatar,
                subscribers = parseCountText(
                    c.optJSONObject("subscriberCountText")?.optJSONArray("runs")?.optJSONObject(0)
                        ?.optString("text").orEmpty()
                )
            )
        }
        android.util.Log.i("SayLoad", "innertube channels ms=$ms bytes=${body.length} found=${list.size}")
        return list.take(limit)
    }

    private fun channelsViaEngine(query: String, limit: Int): List<ChannelInfo> {
        ensureInitialized()
        lastSearchRequests = 0
        val request = YoutubeDLRequest(searchUrl(query, "EgIQAg%3D%3D"))
            .addOption("--dump-single-json")
            .addOption("--no-warnings")
            .addOption("--no-cache-dir")
            .addOption("--flat-playlist")
            .addOption("--playlist-end", limit)
        val response = YoutubeDL.getInstance().execute(request, null, null)
        val json = response.out.lineSequence().firstOrNull { it.trimStart().startsWith("{") }
            ?: throw IllegalStateException(Tr.t("لا توجد قنوات لهذا البحث"))
        val entries = JSONObject(json).optJSONArray("entries")
            ?: throw IllegalStateException(Tr.t("لا توجد قنوات لهذا البحث"))
        return (0 until minOf(entries.length(), limit)).mapNotNull { i ->
            val e = entries.optJSONObject(i) ?: return@mapNotNull null
            val channelUrl = e.optString("url").ifBlank { e.optString("channel_url") }
            if (channelUrl.isBlank()) return@mapNotNull null
            ChannelInfo(
                name = e.optString("title").ifBlank { e.optString("channel") },
                url = channelUrl,
                thumbnail = firstThumbnail(e),
                subscribers = e.optLong("channel_follower_count", 0)
            )
        }
    }

    /** Real stream sizes, taken from YouTube's player endpoint (one small request per video). */
    data class StreamSizes(
        val videoBytes: Map<Int, Long> = emptyMap(),
        val audioBytes: Long = 0
    ) {
        /** Video stream at or below [height] plus the audio track, 0 when nothing is known. */
        fun bytesFor(height: Int): Long {
            if (videoBytes.isEmpty()) return 0
            val pick = videoBytes.keys.filter { it <= height }.maxOrNull()
                ?: videoBytes.keys.minOrNull() ?: return 0
            return (videoBytes[pick] ?: 0L) + audioBytes
        }
    }

    private val sizeCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, StreamSizes>>()

    /** The 11 character video id of a watch link, or null when the link is not a video. */
    fun videoIdOf(url: String): String? {
        val m = Regex("""(?:v=|/shorts/|/embed/|youtu\.be/|/live/)([A-Za-z0-9_-]{11})""").find(url)
        if (m != null) return m.groupValues[1]
        return if (Regex("""^[A-Za-z0-9_-]{11}$""").matches(url)) url else null
    }

    suspend fun streamSizes(videoId: String): Result<StreamSizes> = withContext(Dispatchers.IO) {
        val cached = sizeCache[videoId]
        if (cached != null && System.currentTimeMillis() - cached.first < 30 * 60_000L) {
            return@withContext Result.success(cached.second)
        }
        runCatching {
            if (videoId.isBlank()) throw IllegalStateException(Tr.t("لا يوجد حجم معروف"))
            val payload = JSONObject()
                .put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject()
                            .put("clientName", "ANDROID_VR")
                            .put("clientVersion", "1.60.19")
                            .put("deviceMake", "Oculus")
                            .put("deviceModel", "Quest 3")
                            .put("androidSdkVersion", 32)
                            .put("osName", "Android")
                            .put("osVersion", "12L")
                            .put("hl", if (Tr.lang == "ar") "ar" else "en")
                            .put("gl", "US")
                    )
                )
                .put("videoId", videoId)
                .put("contentCheckOk", true)
                .put("racyCheckOk", true)
            val request = okhttp3.Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/player?key=$INNERTUBE_KEY&prettyPrint=false")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .header("Content-Type", "application/json")
                .header("User-Agent", "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L) gzip")
                .header("Accept-Language", if (Tr.lang == "ar") "ar,en;q=0.8" else "en,ar;q=0.8")
                .build()
            val started = System.currentTimeMillis()
            val body = okHttpClient.newCall(request).execute().use { it.body?.string() ?: "" }
            val ms = System.currentTimeMillis() - started
            if (body.isBlank()) throw IllegalStateException(Tr.t("لا يوجد حجم معروف"))
            val formats = JSONObject(body).optJSONObject("streamingData")?.optJSONArray("adaptiveFormats")
                ?: throw IllegalStateException(Tr.t("لا يوجد حجم معروف"))
            val perHeight = mutableMapOf<Int, Pair<Boolean, Long>>()
            var audioM4a = 0L
            var audioAny = 0L
            for (i in 0 until formats.length()) {
                val f = formats.optJSONObject(i) ?: continue
                val mime = f.optString("mimeType")
                val size = f.optString("contentLength").toLongOrNull() ?: 0L
                if (size <= 0L) continue
                val height = f.optInt("height", 0)
                val isMp4 = mime.contains("mp4")
                if (height > 0 && mime.startsWith("video/")) {
                    val cur = perHeight[height]
                    if (cur == null || (isMp4 && !cur.first) || (isMp4 == cur.first && size > cur.second)) {
                        perHeight[height] = isMp4 to size
                    }
                } else if (mime.startsWith("audio/")) {
                    if (size > audioAny) audioAny = size
                    if (isMp4 && size > audioM4a) audioM4a = size
                }
            }
            val video = perHeight.mapValues { it.value.second }
            val audio = if (audioM4a > 0) audioM4a else audioAny
            if (video.isEmpty() && audio <= 0) throw IllegalStateException(Tr.t("لا يوجد حجم معروف"))
            val sizes = StreamSizes(videoBytes = video, audioBytes = audio)
            sizeCache[videoId] = System.currentTimeMillis() to sizes
            android.util.Log.i("SayLoad", "sizes ms=$ms heights=${video.keys.sorted()} audio=${audio}B")
            sizes
        }
    }

    data class CommentItem(val author: String, val text: String, val likes: Long, val avatar: String?)

    /** Top comments. Slow by nature: the engine has to fetch the watch page and the comment threads. */
    suspend fun comments(url: String, limit: Int = 20): Result<List<CommentItem>> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized()
            val request = YoutubeDLRequest(url)
                .addOption("--dump-single-json")
                .addOption("--skip-download")
                .addOption("--no-warnings")
                .addOption("--write-comments")
                .addOption("--extractor-args", "youtube:comment_sort=top;max_comments=$limit,all,$limit")
            val response = YoutubeDL.getInstance().execute(request, null, null)
            val json = response.out.lineSequence().firstOrNull { it.trimStart().startsWith("{") }
                ?: throw IllegalStateException(Tr.t("لم نتمكن من قراءة التعليقات"))
            val arr = JSONObject(json).optJSONArray("comments")
                ?: throw IllegalStateException(Tr.t("لا توجد تعليقات متاحة"))
            (0 until minOf(arr.length(), limit)).mapNotNull { i ->
                val c = arr.optJSONObject(i) ?: return@mapNotNull null
                val text = c.optString("text")
                if (text.isBlank()) return@mapNotNull null
                CommentItem(
                    author = c.optString("author"),
                    text = text,
                    likes = c.optLong("like_count", 0),
                    avatar = c.optString("author_thumbnail").takeIf { it.isNotBlank() }
                )
            }
        }.recoverCatching { throw IllegalStateException(arabicError(it)) }
    }

    /**
     * YouTube's own up-next list, straight from the same innertube "next" endpoint the
     * web player and SnapTube use. yt-dlp dropped related videos, this still has them.
     */
    suspend fun upNext(videoId: String, limit: Int = 20): Result<List<PlaylistEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (videoId.isBlank()) throw IllegalStateException(Tr.t("لا توجد مقترحات"))
                val payload = JSONObject()
                    .put(
                        "context",
                        JSONObject().put(
                            "client",
                            JSONObject()
                                .put("clientName", "WEB")
                                .put("clientVersion", "2.20240726.00.00")
                                .put("hl", if (Tr.lang == "ar") "ar" else "en")
                                .put("gl", "US")
                        )
                    )
                    .put("videoId", videoId)
                val request = okhttp3.Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/next?key=$INNERTUBE_KEY&prettyPrint=false")
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .header("Content-Type", "application/json")
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 13; SayLoad) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36")
                    .header("Accept-Language", if (Tr.lang == "ar") "ar,en;q=0.8" else "en,ar;q=0.8")
                    .header("X-Youtube-Client-Name", "1")
                    .header("X-Youtube-Client-Version", "2.20240726.00.00")
                    .build()
                val body = okHttpClient.newCall(request).execute().use { it.body?.string() ?: "" }
                if (body.isBlank()) throw IllegalStateException(Tr.t("لا توجد مقترحات"))
                val root = JSONObject(body)
                val results = root.optJSONObject("contents")
                    ?.optJSONObject("twoColumnWatchNextResults")
                    ?.optJSONObject("secondaryResults")
                    ?.optJSONObject("secondaryResults")
                    ?.optJSONArray("results")
                    ?: throw IllegalStateException(Tr.t("لا توجد مقترحات"))
                val out = mutableListOf<PlaylistEntry>()
                for (i in 0 until results.length()) {
                    if (out.size >= limit) break
                    val lockup = results.optJSONObject(i)?.optJSONObject("lockupViewModel") ?: continue
                    val endpoint = lockup.optJSONObject("rendererContext")
                        ?.optJSONObject("commandContext")
                        ?.optJSONObject("onTap")
                        ?.optJSONObject("innertubeCommand")
                        ?.optJSONObject("watchEndpoint")
                    val id = endpoint?.optString("videoId").orEmpty()
                    if (id.isBlank()) continue
                    val metadata = lockup.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")
                    val title = metadata?.optJSONObject("title")?.optString("content").orEmpty()
                    if (title.isBlank()) continue
                    val avatar = metadata?.optJSONObject("image")
                        ?.optJSONObject("decoratedAvatarViewModel")
                        ?.optJSONObject("avatar")
                        ?.optJSONObject("avatarViewModel")
                        ?.optJSONObject("image")
                        ?.optJSONArray("sources")
                        ?.optJSONObject(0)
                        ?.optString("url")
                    val channel = metadata?.optJSONObject("metadata")
                        ?.optJSONObject("contentMetadataViewModel")
                        ?.optJSONArray("metadataRows")
                        ?.optJSONObject(0)
                        ?.optJSONArray("metadataParts")
                        ?.optJSONObject(0)
                        ?.optJSONObject("text")
                        ?.optString("content").orEmpty()
                    val badge = lockup.optJSONObject("contentImage")
                        ?.optJSONObject("thumbnailViewModel")
                        ?.optJSONArray("overlays")
                        ?.optJSONObject(0)
                        ?.optJSONObject("thumbnailBottomOverlayViewModel")
                        ?.optJSONArray("badges")
                        ?.optJSONObject(0)
                        ?.optJSONObject("thumbnailBadgeViewModel")
                        ?.optString("text").orEmpty()
                    val thumb = "https://i.ytimg.com/vi/$id/mqdefault.jpg"
                    out += PlaylistEntry(
                        id = id,
                        title = title,
                        url = "https://www.youtube.com/watch?v=$id",
                        durationSec = durationFromText(badge),
                        thumbnail = thumb,
                        uploader = channel,
                        index = i,
                        channelName = channel,
                        channelAvatar = avatar
                    )
                }
                if (out.isEmpty()) throw IllegalStateException(Tr.t("لا توجد مقترحات"))
                out
            }.recoverCatching { throw IllegalStateException(arabicError(it)) }
        }

    private fun durationFromText(text: String): Long {
        val parts = text.trim().split(':').mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            2 -> parts[0] * 60 + parts[1]
            1 -> parts[0]
            else -> 0
        }
    }

    /** Suggestions built from a real search on the title; used only if up-next fails. */
    suspend fun related(url: String, title: String): Result<List<PlaylistEntry>> {
        val query = title.trim().take(70)
        if (query.isBlank()) return Result.success(emptyList())
        val selfId = url.substringAfter("v=", "").substringBefore('&')
        return search(query, "RELEVANCE", "ALL", limit = 12).map { list ->
            list.filter { selfId.isBlank() || !it.url.contains(selfId) }.take(10)
        }
    }

    /** YouTube playlists that match a search. */
    suspend fun searchPlaylists(query: String): Result<List<PlaylistEntry>> =
        analyzePlaylist(searchUrl(query, "EgIQAw%3D%3D")).map { it.entries.take(20) }
}

package com.sayho.sayload.data

import com.sayho.sayload.i18n.Tr
import android.content.Context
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
    }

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
            YoutubeDL.getInstance().init(context)
            engineReady = true
        }
    }

    fun engineVersion(): String? = runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()

    suspend fun updateEngine(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized()
            val status = YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
            if (status == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE) Tr.t("المحرك محدّث بالفعل") else Tr.t("تم تحديث المحرك")
        }
    }

    // ---------------------------------------------------------------- analysis

    suspend fun analyze(url: String): Result<MediaInfo> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized()
            val request = YoutubeDLRequest(url)
                .addOption("--dump-single-json")
                .addOption("--no-warnings")
                .addOption("--no-cache-dir")
                .addOption("--flat-playlist")
            val response = YoutubeDL.getInstance().execute(request, null, null)
            val json = response.out.lineSequence().firstOrNull { it.trimStart().startsWith("{") }
                ?: throw IllegalStateException(Tr.t("لم يرجع المحرك أي بيانات"))
            parseMedia(url, JSONObject(json))
        }.recoverCatching { throw IllegalStateException(arabicError(it))
        }
    }

    /** YouTube search: real results, sorted by relevance or upload date, with a real duration filter. */
    suspend fun search(
        query: String,
        sort: String = "RELEVANCE",
        duration: String = "ALL",
        limit: Int = 20,
        start: Int = 1
    ): Result<List<PlaylistEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized()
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
            filtered.take(limit)
        }.recoverCatching { throw IllegalStateException(arabicError(it)) }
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
            val request = YoutubeDLRequest(url)
                .addOption("--dump-single-json")
                .addOption("--no-warnings")
                .addOption("--no-cache-dir")
                .addOption("--flat-playlist")
            val response = YoutubeDL.getInstance().execute(request, null, null)
            val json = response.out.lineSequence().firstOrNull { it.trimStart().startsWith("{") }
                ?: throw IllegalStateException(Tr.t("لم يرجع المحرك أي بيانات"))
            parsePlaylist(url, JSONObject(json))
        }.recoverCatching { throw IllegalStateException(arabicError(it)) }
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
        var bestAudioBitrate = 0
        if (formatsArray != null) {
            for (i in 0 until formatsArray.length()) {
                val f = formatsArray.optJSONObject(i) ?: continue
                val vcodec = f.optString("vcodec", "none")
                val acodec = f.optString("acodec", "none")
                if (vcodec == "none" && acodec != "none") {
                    val size = f.optLong("filesize", 0).takeIf { it > 0 } ?: f.optLong("filesize_approx", 0)
                    if (size > bestAudioSize) {
                        bestAudioSize = size
                        bestAudioBitrate = f.optInt("abr", 0).let { if (it > 0) it else f.optInt("tbr", 0) }
                    }
                }
            }
        }

        if (formatsArray != null) {
            // video: keep the best stream for every height
            val byHeight = LinkedHashMap<Int, JSONObject>()
            for (i in 0 until formatsArray.length()) {
                val f = formatsArray.optJSONObject(i) ?: continue
                if (f.optString("vcodec", "none") == "none") continue
                val height = f.optInt("height", 0)
                if (height <= 0) continue
                val current = byHeight[height]
                if (current == null || scoreFormat(f) > scoreFormat(current)) byHeight[height] = f
            }
            byHeight.entries.sortedByDescending { it.key }.forEach { (height, f) ->
                val size = f.optLong("filesize", 0).takeIf { it > 0 }
                    ?: f.optLong("filesize_approx", 0).takeIf { it > 0 }
                    ?: estimateVideoSize(f, duration)
                val totalSize = if (size > 0 && bestAudioSize > 0) size + bestAudioSize else size
                formats += FormatOption(
                    id = f.optString("format_id"),
                    kind = "VIDEO",
                    label = labelFor(height, f.optInt("fps", 0)),
                    ext = "mp4",
                    height = height,
                    bitrateKbps = f.optInt("tbr", 0),
                    sizeBytes = totalSize,
                    selector = "bv*[height<=$height]+ba/b[height<=$height]",
                    note = f.optString("format_note")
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
            username = root.optString("uploader_id")
                .ifBlank { root.optString("channel") }
                .ifBlank { root.optString("uploader") }
                .removePrefix("@")
        )
    }

    private fun scoreFormat(f: JSONObject): Int {
        var score = f.optInt("tbr", 0)
        if (f.optString("ext") == "mp4") score += 10000
        val vcodec = f.optString("vcodec")
        if (vcodec.startsWith("avc")) score += 5000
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
            for (i in thumbs.length() - 1 downTo 0) {
                val t = thumbs.optJSONObject(i) ?: continue
                val u = t.optString("url")
                if (u.isNotBlank()) return u
            }
        }
        return root.optString("thumbnail").takeIf { it.isNotBlank() }
    }

    private fun parsePlaylist(url: String, root: JSONObject): PlaylistInfo {
        val entriesArray = root.optJSONArray("entries")
        val list = mutableListOf<PlaylistEntry>()
        if (entriesArray != null) {
            for (i in 0 until entriesArray.length()) {
                val e = entriesArray.optJSONObject(i) ?: continue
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
                    index = i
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
        val request = YoutubeDLRequest(url)
            .addOption("-f", selector)
            .addOption("-o", File(tempDir, "%(title).120B.%(ext)s").absolutePath)
            .addOption("--no-playlist")
            .addOption("--no-warnings")
            .addOption("--newline")
            .addOption("--no-mtime")
            .addOption("--continue")
            .addOption("--retries", 10)
            .addOption("--fragment-retries", 10)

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
        request.addOption("--concurrent-fragments", 4)

        if (speedLimitKbps > 0) request.addOption("--limit-rate", "${speedLimitKbps}K")

        if (!subtitleLang.isNullOrBlank()) {
            request.addOption("--write-subs")
            request.addOption("--write-auto-subs")
            request.addOption("--sub-langs", subtitleLang)
            if (mergeSubtitles) request.addOption("--embed-subs")
        }

        val response = YoutubeDL.getInstance().execute(request, processId) { progress, eta, line ->
            onProgress(ProgressUpdate(progress, eta, line ?: ""))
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

    /** Maps engine errors to a clear Arabic message. */
    fun arabicError(t: Throwable): String {
        val raw = (t.message ?: "").lowercase()
        val original = t.message ?: ""
        return when {
            raw.contains("unsupported url") || raw.contains("no suitable") ->
                Tr.t("الرابط غير مدعوم أو غير صالح.")
            raw.contains("private video") || raw.contains("private") ->
                Tr.t("هذا الفيديو خاص ولا يمكن تحميله.")
            raw.contains("age") && raw.contains("confirm") ->
                Tr.t("الفيديو مقيّد بالعمر ويحتاج تسجيل دخول.")
            raw.contains("sign in") || raw.contains("login") || raw.contains("cookies") ->
                Tr.t("المحتوى يحتاج تسجيل دخول. سجّل الدخول من المتصفح المدمج ثم أعد المحاولة.")
            raw.contains("not available in your country") || raw.contains("geo") ->
                Tr.t("المحتوى محجوب جغرافياً.")
            raw.contains("http error 429") || raw.contains("too many requests") ->
                Tr.t("المنصة حدّت الطلبات مؤقتاً (429). جرّب بعد قليل أو قلّل التحميلات المتزامنة.")
            raw.contains("unable to download") || raw.contains("connection") || raw.contains("timed out") ||
                raw.contains("unable to resolve host") ->
                Tr.t("تعذّر الاتصال بالشبكة. تحقق من الإنترنت وأعد المحاولة.")
            raw.contains("requested format") ->
                Tr.t("الجودة المطلوبة غير متاحة لهذا الفيديو. اختر جودة أخرى.")
            raw.contains("live event") || raw.contains("is live") ->
                Tr.t("البث المباشر غير مدعوم للتحميل.")
            raw.contains("memory") -> Tr.t("الذاكرة غير كافية لمعالجة هذا الملف.")
            original.isNotBlank() -> Tr.t("فشل التحميل: ") + original.take(240)
            else -> Tr.t("فشل غير معروف. جرّب تحديث محرك التحميل من الإعدادات.")
        }
    }
}

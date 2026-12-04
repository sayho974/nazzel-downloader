package com.sayho.sayload.browser

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

data class SniffedMedia(
    val url: String,
    val kind: String = "FILE",
    val label: String = "",
    val sizeBytes: Long = 0,
    val headers: Map<String, String> = emptyMap(),
    val note: String? = null,
    val playable: Boolean = true
)

/**
 * Watches the media requests a page really plays (direct files, HLS and DASH manifests,
 * including ones fired from embedded player iframes) so they can be downloaded with the
 * page's own Referer / User-Agent / Cookie headers.
 */
@Singleton
class MediaSniffer @Inject constructor(
    private val client: OkHttpClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _items = MutableStateFlow<List<SniffedMedia>>(emptyList())
    val items: StateFlow<List<SniffedMedia>> = _items.asStateFlow()

    private val seen = mutableSetOf<String>()
    private var pageUrl: String = ""
    private var pageHeaders: Map<String, String> = emptyMap()

    fun startPage(url: String, headers: Map<String, String> = emptyMap()) {
        pageUrl = url
        pageHeaders = headers
        seen.clear()
        _items.value = emptyList()
    }

    fun clear() {
        seen.clear()
        _items.value = emptyList()
    }

    /** Called for every request the WebView (and its iframes) makes. */
    fun offer(rawUrl: String, requestHeaders: Map<String, String>) {
        if (rawUrl.startsWith("blob:") || rawUrl.startsWith("data:")) {
            add(
                SniffedMedia(
                    url = rawUrl,
                    kind = "UNREADABLE",
                    label = "blob",
                    headers = headersOf(requestHeaders),
                    note = "blob",
                    playable = false
                )
            )
            return
        }
        val lower = rawUrl.substringBefore('?').lowercase()
        val kind = when {
            lower.endsWith(".m3u8") -> "HLS"
            lower.endsWith(".mpd") -> "DASH"
            lower.endsWith(".mp4") || lower.endsWith(".webm") || lower.endsWith(".m4v") ||
                lower.endsWith(".mov") || lower.endsWith(".mkv") || lower.endsWith(".ts") -> "FILE"
            else -> return
        }
        if (lower.contains("/thumb") || lower.contains("preview")) return
        if (!markSeen(rawUrl)) return
        val headers = headersOf(requestHeaders)
        scope.launch {
            when (kind) {
                "HLS" -> expandHls(rawUrl, headers)
                "DASH" -> expandDash(rawUrl, headers)
                else -> add(SniffedMedia(url = rawUrl, kind = "FILE", label = "MP4/WebM", sizeBytes = headSize(rawUrl, headers), headers = headers))
            }
        }
    }

    private fun markSeen(url: String): Boolean = synchronized(seen) { seen.add(url) }

    private fun add(item: SniffedMedia) {
        _items.value = (_items.value + item)
            .distinctBy { it.url }
            .take(30)
    }

    private fun headersOf(requestHeaders: Map<String, String>): Map<String, String> {
        val picked = linkedMapOf<String, String>()
        requestHeaders.forEach { (key, value) ->
            when (key.lowercase()) {
                "user-agent", "referer", "cookie", "origin", "accept" -> picked[key] = value
            }
        }
        if (picked.keys.none { it.equals("Referer", true) } && pageUrl.isNotBlank()) {
            picked["Referer"] = pageUrl
        }
        if (pageHeaders.isNotEmpty()) {
            pageHeaders.forEach { (k, v) -> if (picked.keys.none { it.equals(k, true) }) picked[k] = v }
        }
        return picked
    }

    private fun fetch(url: String, headers: Map<String, String>): String? = runCatching {
        val builder = Request.Builder().url(url)
        headers.forEach { (k, v) -> runCatching { builder.header(k, v) } }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) null else response.body?.string()
        }
    }.getOrNull()

    private fun headSize(url: String, headers: Map<String, String>): Long = runCatching {
        val builder = Request.Builder().url(url).head()
        headers.forEach { (k, v) -> runCatching { builder.header(k, v) } }
        client.newCall(builder.build()).execute().use { response ->
            response.header("Content-Length")?.toLongOrNull() ?: 0L
        }
    }.getOrDefault(0L)

    /** Splits an HLS master playlist into one entry per variant with its resolution. */
    private suspend fun expandHls(url: String, headers: Map<String, String>) {
        val body = fetch(url, headers)
        if (body == null) {
            add(SniffedMedia(url = url, kind = "HLS", label = "HLS", headers = headers))
            return
        }
        val lines = body.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val variants = mutableListOf<SniffedMedia>()
        var pendingLabel: String? = null
        for (line in lines) {
            when {
                line.startsWith("#EXT-X-STREAM-INF") -> {
                    val resolution = Regex("RESOLUTION=(\\d+)x(\\d+)").find(line)
                    val bandwidth = Regex("BANDWIDTH=(\\d+)").find(line)
                    pendingLabel = when {
                        resolution != null -> "${resolution.groupValues[2]}p"
                        bandwidth != null -> "${bandwidth.groupValues[1].toLong() / 1000} kbps"
                        else -> null
                    }
                }
                line.startsWith("#") -> Unit
                else -> {
                    val absolute = resolve(url, line)
                    if (markSeen(absolute)) {
                        variants += SniffedMedia(
                            url = absolute,
                            kind = "HLS",
                            label = pendingLabel ?: "HLS",
                            headers = headers
                        )
                    }
                    pendingLabel = null
                }
            }
        }
        if (variants.isEmpty()) {
            add(SniffedMedia(url = url, kind = "HLS", label = "HLS", headers = headers))
        } else {
            variants.sortedByDescending { it.label.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
                .forEach { add(it) }
        }
    }

    /** Reads a DASH manifest, keeps it when it is a plain stream and flags DRM. */
    private suspend fun expandDash(url: String, headers: Map<String, String>) {
        val body = fetch(url, headers)
        if (body == null) {
            add(SniffedMedia(url = url, kind = "DASH", label = "DASH", headers = headers))
            return
        }
        val drm = body.contains("ContentProtection", ignoreCase = true)
        val heights = Regex("height=\"(\\d+)\"").findAll(body).mapNotNull { it.groupValues[1].toIntOrNull() }.toList()
        val label = heights.maxOrNull()?.let { "${it}p" } ?: "DASH"
        add(
            SniffedMedia(
                url = url,
                kind = "DASH",
                label = label,
                headers = headers,
                note = if (drm) "drm" else null,
                playable = !drm
            )
        )
    }

    private fun resolve(base: String, relative: String): String = runCatching {
        java.net.URI(base).resolve(relative).toString()
    }.getOrDefault(relative)
}

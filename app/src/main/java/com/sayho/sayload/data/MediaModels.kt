package com.sayho.sayload.data

import com.sayho.sayload.i18n.Tr
data class FormatOption(
    val id: String,
    val kind: String,          // VIDEO / AUDIO
    val label: String,         // "1080p" / "MP3 192"
    val ext: String,
    val height: Int = 0,
    val bitrateKbps: Int = 0,
    val sizeBytes: Long = 0,
    val selector: String,
    val note: String = ""
)

data class MediaInfo(
    val url: String,
    val id: String = "",
    val title: String,
    val thumbnail: String? = null,
    val durationSec: Long = 0,
    val uploader: String? = null,
    val webpageUrl: String = "",
    val isPlaylist: Boolean = false,
    val isChannel: Boolean = false,
    val entryCount: Int = 0,
    val formats: List<FormatOption> = emptyList(),
    val subtitles: List<String> = emptyList(),
    val description: String? = null,
    val extractor: String = "",
    val timestampSec: Long = 0,
    val mediaId: String = "",
    val username: String = "",
    val channelUrl: String = ""
) {
    fun videoFormats(): List<FormatOption> = formats.filter { it.kind == "VIDEO" }
    fun audioFormats(): List<FormatOption> = formats.filter { it.kind == "AUDIO" }
    fun bestVideo(): FormatOption? = videoFormats().maxByOrNull { it.height }
    fun bestAudio(): FormatOption? = audioFormats().firstOrNull()
}

data class PlaylistEntry(
    val id: String,
    val title: String,
    val url: String,
    val durationSec: Long = 0,
    val thumbnail: String? = null,
    val uploader: String? = null,
    val views: Long = 0,
    val index: Int = 0,
    val channelUrl: String = "",
    val channelName: String = "",
    val channelAvatar: String? = null
)

data class PlaylistInfo(
    val title: String,
    val url: String,
    val isChannel: Boolean = false,
    val entries: List<PlaylistEntry> = emptyList(),
    val total: Int = 0
)

enum class PlaylistSort(private val arabicLabel: String) {
    NEWEST("الأحدث أولاً"),
    OLDEST("الأقدم أولاً"),
    VIEWS("الأكثر مشاهدة");

    val label: String get() = Tr.t(arabicLabel)
}

data class DownloadOptions(
    val isPrivate: Boolean = false,
    val wifiOnly: Boolean = false,
    val onlyWhileCharging: Boolean = false,
    val scheduledAt: Long? = null
)

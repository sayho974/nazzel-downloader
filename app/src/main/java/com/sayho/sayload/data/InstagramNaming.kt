package com.sayho.sayload.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Instagram files follow the account's other tool: username__YYYY-MM-DD_HH-mm__mediaid
 * with the publish time in the phone's timezone. Falls back to the title when the
 * username or the media id cannot be read.
 */
object InstagramNaming {

    private const val IG_EPOCH_MS = 1314220021721L

    fun isInstagram(info: MediaInfo): Boolean =
        info.extractor.contains("instagram", ignoreCase = true) ||
            info.webpageUrl.contains("instagram.com", ignoreCase = true) ||
            info.url.contains("instagram.com", ignoreCase = true)

    fun publishMillis(info: MediaInfo): Long {
        if (info.timestampSec > 0) return info.timestampSec * 1000
        val id = info.mediaId.toLongOrNull() ?: return 0L
        return (id shr 23) + IG_EPOCH_MS
    }

    fun fileName(info: MediaInfo, useDateAndId: Boolean): String {
        if (!useDateAndId || !isInstagram(info)) return info.title
        val user = info.username.trim()
        val id = info.mediaId.trim()
        if (user.isBlank() || id.isBlank()) return info.title
        val millis = publishMillis(info)
        if (millis <= 0) return info.title
        val format = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
        return "${user}__${format.format(Date(millis))}__$id"
    }
}

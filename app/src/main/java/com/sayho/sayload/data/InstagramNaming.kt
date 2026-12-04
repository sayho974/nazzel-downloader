package com.sayho.sayload.data

/**
 * Instagram files are named like the account's other tool: username__mediaid
 * (for example dr_hend_hatem__2983141354708407720). yt-dlp reports the shortcode,
 * so it is decoded into the real numeric media id (the pk) with Instagram's
 * base64 alphabet. Falls back to the video title when username or id cannot be read.
 */
object InstagramNaming {

    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    fun isInstagram(info: MediaInfo): Boolean =
        info.extractor.contains("instagram", ignoreCase = true) ||
            info.webpageUrl.contains("instagram.com", ignoreCase = true) ||
            info.url.contains("instagram.com", ignoreCase = true)

    /** Numeric media id (pk). Accepts an already numeric id or a shortcode. */
    fun mediaId(info: MediaInfo): String {
        val raw = info.mediaId.trim()
        if (raw.isEmpty()) return ""
        if (raw.all { it.isDigit() }) return raw
        return shortcodeToId(raw)
    }

    /** Instagram shortcodes are the media id encoded in base64 with a custom alphabet. */
    fun shortcodeToId(shortcode: String): String {
        var value = 0L
        for (ch in shortcode) {
            val index = ALPHABET.indexOf(ch)
            if (index < 0) return ""
            value = value * 64 + index
        }
        return if (value > 0) value.toString() else ""
    }

    fun fileName(info: MediaInfo, useMediaId: Boolean): String {
        if (!useMediaId || !isInstagram(info)) return info.title
        val user = info.username.trim().trimStart('@')
        val id = mediaId(info)
        if (user.isBlank() || id.isBlank()) return info.title
        return "${user}__$id"
    }
}

package com.sayho.sayload.data

import com.sayho.sayload.i18n.Tr
import java.io.File

object FileNamer {

    private val forbidden = Regex("""[\\/:*?"<>|\n\r\t]""")

    /** Safe file name: drops forbidden characters, trims long names and keeps Arabic/emoji intact. */
    fun sanitize(name: String, maxLength: Int = 120): String {
        var cleaned = name.replace(forbidden, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd('.')
        if (cleaned.length > maxLength) cleaned = cleaned.take(maxLength).trim()
        if (cleaned.isBlank()) cleaned = "nazzel_${System.currentTimeMillis()}"
        return cleaned
    }

    fun uniqueFile(dir: File, title: String, ext: String): File {
        var candidate = File(dir, "$title.$ext")
        var i = 2
        while (candidate.exists()) {
            candidate = File(dir, "$title ($i).$ext")
            i++
        }
        return candidate
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0) return Tr.t("غير معروف")
        val units = listOf(Tr.t("بايت"), Tr.t("ك.ب"), Tr.t("م.ب"), Tr.t("ج.ب"))
        var value = bytes.toDouble()
        var unit = 0
        while (value >= 1024 && unit < units.lastIndex) {
            value /= 1024
            unit++
        }
        return String.format("%.1f %s", value, units[unit])
    }

    fun formatDuration(seconds: Long): String {
        if (seconds <= 0) return "--:--"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%d:%02d", m, s)
    }

    fun formatSpeed(bytesPerSecond: Long): String = formatBytes(bytesPerSecond) + Tr.t("/ث")
}

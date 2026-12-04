package com.sayho.sayload.ui.home

import androidx.compose.ui.graphics.Color

data class Platform(val name: String, val url: String, val color: Color)

val defaultPlatforms = listOf(
    Platform("يوتيوب", "https://m.youtube.com", Color(0xFFFF0033)),
    Platform("تيك توك", "https://www.tiktok.com", Color(0xFF00F2EA)),
    Platform("فيسبوك", "https://m.facebook.com", Color(0xFF1877F2)),
    Platform("إنستجرام", "https://www.instagram.com", Color(0xFFE1306C)),
    Platform("X", "https://x.com", Color(0xFF1D9BF0)),
    Platform("ساوند كلاود", "https://m.soundcloud.com", Color(0xFFFF5500)),
    Platform("ديلي موشن", "https://www.dailymotion.com", Color(0xFF0066DC)),
    Platform("فيميو", "https://vimeo.com", Color(0xFF1AB7EA))
)

val defaultPlatformOrder: String = defaultPlatforms.joinToString(",") { it.name }

/** Applies the stored order and hidden list to the platform grid. */
fun visiblePlatforms(order: String, hidden: String): List<Platform> {
    val hiddenSet = hidden.split(",").filter { it.isNotBlank() }.toSet()
    val orderList = order.split(",").filter { it.isNotBlank() }
    val ordered = orderList.mapNotNull { name -> defaultPlatforms.firstOrNull { it.name == name } } +
        defaultPlatforms.filter { p -> p.name !in orderList }
    return ordered.filter { it.name !in hiddenSet }
}

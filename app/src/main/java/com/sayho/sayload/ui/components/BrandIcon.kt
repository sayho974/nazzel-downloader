package com.sayho.sayload.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Simple original brand-style site icons drawn in code (no external assets). Picked by URL or name. */
@Composable
fun BrandIcon(key: String, size: Dp = 52.dp) {
    val k = key.lowercase()
    when {
        k.contains("youtube") || k.contains("يوتيوب") -> Box(Modifier.size(size).clip(CircleShape).background(Color(0xFFFF0000)), Alignment.Center) {
            Canvas(Modifier.size(size * 0.42f)) {
                val p = Path().apply {
                    moveTo(this@Canvas.size.width * 0.15f, 0f)
                    lineTo(this@Canvas.size.width, this@Canvas.size.height / 2f)
                    lineTo(this@Canvas.size.width * 0.15f, this@Canvas.size.height)
                    close()
                }
                drawPath(p, Color.White)
            }
        }
        k.contains("instagram") || k.contains("إنستجرام") -> Box(
            Modifier.size(size).clip(CircleShape).background(
                Brush.linearGradient(listOf(Color(0xFFFEDA77), Color(0xFFF58529), Color(0xFFDD2A7B), Color(0xFF8134AF), Color(0xFF515BD4)))
            ), Alignment.Center
        ) {
            Canvas(Modifier.size(size * 0.5f)) {
                val w = this.size.width
                val sw = w * 0.1f
                drawRoundRect(Color.White, Offset(sw / 2, sw / 2), Size(w - sw, w - sw), CornerRadius(w * 0.3f), style = Stroke(sw))
                drawCircle(Color.White, w * 0.2f, style = Stroke(sw))
                drawCircle(Color.White, w * 0.05f, Offset(w * 0.75f, w * 0.25f))
            }
        }
        k.contains("facebook") || k.contains("فيسبوك") -> Box(Modifier.size(size).clip(CircleShape).background(Color(0xFF1877F2)), Alignment.Center) {
            Text("f", color = Color.White, fontWeight = FontWeight.Black, fontSize = (size.value * 0.6f).sp)
        }
        k.contains("tiktok") || k.contains("تيك") -> Box(Modifier.size(size).clip(CircleShape).background(Color(0xFF111111)), Alignment.Center) {
            Text("\u266A", color = Color(0xFF25F4EE), fontWeight = FontWeight.Black, fontSize = (size.value * 0.55f).sp, modifier = Modifier.padding(end = 1.5.dp))
            Text("\u266A", color = Color(0xFFFE2C55), fontWeight = FontWeight.Black, fontSize = (size.value * 0.55f).sp, modifier = Modifier.padding(start = 1.5.dp))
        }
        k.contains("x.com") || k == "x" -> Box(Modifier.size(size).clip(CircleShape).background(Color.Black), Alignment.Center) {
            Text("X", color = Color.White, fontWeight = FontWeight.Black, fontSize = (size.value * 0.5f).sp)
        }
        k.contains("soundcloud") || k.contains("ساوند") -> Box(Modifier.size(size).clip(CircleShape).background(Color(0xFFFF5500)), Alignment.Center) {
            Text("\u2601", color = Color.White, fontSize = (size.value * 0.5f).sp)
        }
        k.contains("dailymotion") || k.contains("ديلي") -> Box(Modifier.size(size).clip(CircleShape).background(Color(0xFF0066DC)), Alignment.Center) {
            Text("d", color = Color.White, fontWeight = FontWeight.Black, fontSize = (size.value * 0.6f).sp)
        }
        k.contains("vimeo") || k.contains("فيميو") -> Box(Modifier.size(size).clip(CircleShape).background(Color(0xFF1AB7EA)), Alignment.Center) {
            Text("v", color = Color.White, fontWeight = FontWeight.Black, fontSize = (size.value * 0.6f).sp)
        }
        else -> Box(Modifier.size(size).clip(CircleShape).background(Color(0xFF444444)), Alignment.Center) {
            Text(key.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.45f).sp)
        }
    }
}

package com.sayho.sayload.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

@Composable
private fun pulse(): Float {
    val t = rememberInfiniteTransition(label = "skeleton")
    val a by t.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "skeleton-alpha"
    )
    return a
}

@Composable
fun SkeletonRows(count: Int = 5, modifier: Modifier = Modifier) {
    val a = pulse()
    val color = MaterialTheme.colorScheme.surfaceVariant
    Column(modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        repeat(count) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Box(Modifier.size(width = 120.dp, height = 68.dp).alpha(a).clip(RoundedCornerShape(12.dp)).background(color))
                Spacer(Modifier.width(12.dp))
                Column {
                    Box(Modifier.fillMaxWidth(0.9f).height(14.dp).alpha(a).clip(RoundedCornerShape(6.dp)).background(color))
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth(0.6f).height(14.dp).alpha(a).clip(RoundedCornerShape(6.dp)).background(color))
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth(0.35f).height(10.dp).alpha(a).clip(RoundedCornerShape(6.dp)).background(color))
                }
            }
        }
    }
}

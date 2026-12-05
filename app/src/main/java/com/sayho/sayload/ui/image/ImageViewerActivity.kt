package com.sayho.sayload.ui.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sayho.sayload.i18n.Tr
import com.sayho.sayload.ui.theme.NazzelTheme
import java.io.File

/** Simple viewer for downloaded pictures: pinch to zoom, drag to pan. */
class ImageViewerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val raw = intent.getStringExtra("uri").orEmpty()
        val title = intent.getStringExtra("title") ?: Tr.t("صورة")
        setContent {
            NazzelTheme {
                var bitmap by remember { mutableStateOf<Bitmap?>(null) }
                var failed by remember { mutableStateOf(false) }
                LaunchedEffect(raw) {
                    val loaded = runCatching {
                        val stream = if (raw.startsWith("content://")) {
                            contentResolver.openInputStream(Uri.parse(raw))
                        } else File(raw).inputStream()
                        stream?.use { BitmapFactory.decodeStream(it) }
                    }.getOrNull()
                    bitmap = loaded
                    failed = loaded == null
                }
                var scale by remember { mutableFloatStateOf(1f) }
                var dx by remember { mutableFloatStateOf(0f) }
                var dy by remember { mutableFloatStateOf(0f) }
                Column(Modifier.fillMaxSize().background(Color.Black)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { finish() }) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = Tr.t("رجوع"), tint = Color.White)
                        }
                        Text(
                            title,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        val bmp = bitmap
                        when {
                            bmp != null -> Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            scale = (scale * zoom).coerceIn(1f, 6f)
                                            if (scale <= 1.02f) {
                                                dx = 0f
                                                dy = 0f
                                            } else {
                                                dx += pan.x
                                                dy += pan.y
                                            }
                                        }
                                    }
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        translationX = dx
                                        translationY = dy
                                    }
                            )
                            failed -> Text(Tr.t("تعذّر فتح الصورة"), color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

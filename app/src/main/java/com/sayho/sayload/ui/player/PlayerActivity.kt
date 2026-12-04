package com.sayho.sayload.ui.player

import com.sayho.sayload.i18n.Tr
import android.app.PictureInPictureParams
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.sayho.sayload.ui.theme.NazzelTheme
import kotlinx.coroutines.delay

class PlayerActivity : ComponentActivity() {

    private var player: ExoPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.getStringExtra("uri")
        val title = intent.getStringExtra("title") ?: Tr.t("تشغيل")
        val mime = intent.getStringExtra("mime")

        if (uri != null) {
            player = ExoPlayer.Builder(this).build().apply {
                setMediaItem(
                    MediaItem.Builder()
                        .setUri(Uri.parse(uri))
                        .setMimeType(mime)
                        .build()
                )
                prepare()
                playWhenReady = true
            }
        }

        setContent {
            NazzelTheme {
                PlayerUi(
                    title = title,
                    player = player,
                    onBack = { finish() },
                    onPip = { enterPip() }
                )
            }
        }
    }

    private fun enterPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            runCatching { enterPictureInPictureMode(params) }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            player?.isPlaying == true &&
            !isInPictureInPictureMode
        ) {
            enterPip()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: android.content.res.Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (!isInPictureInPictureMode) player?.playWhenReady = true
    }

    override fun onStop() {
        super.onStop()
        if (!isInPictureInPictureMode) player?.pause()
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}

@Composable
private fun PlayerUi(title: String, player: ExoPlayer?, onBack: () -> Unit, onPip: () -> Unit) {
    var isPlaying by remember { mutableStateOf(player?.isPlaying ?: false) }
    var position by remember { mutableFloatStateOf(0f) }
    var duration by remember { mutableFloatStateOf(1f) }
    var speed by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        player?.addListener(listener)
        while (true) {
            delay(500)
            player?.let {
                position = it.currentPosition.toFloat()
                duration = it.duration.coerceAtLeast(1).toFloat()
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = Tr.t("رجوع")) }
            IconButton(onClick = onPip) {
                Icon(Icons.Filled.PictureInPictureAlt, contentDescription = Tr.t("نافذة عائمة"))
            }
            Text(
                title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall
            )
        }

        Box(Modifier.weight(1f)) {
            if (player != null) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        val view = PlayerView(ctx)
                        view.useController = false
                        view.player = player
                        view
                    }
                )
            } else {
                Text(Tr.t("تعذّر تشغيل الملف"), modifier = Modifier.align(Alignment.Center))
            }
        }

        Column(Modifier.padding(16.dp)) {
            Slider(
                value = if (duration > 0) (position / duration).coerceIn(0f, 1f) else 0f,
                onValueChange = { fraction ->
                    player?.seekTo((fraction * duration).toLong())
                }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    if (isPlaying) player?.pause() else player?.play()
                    isPlaying = !isPlaying
                }) {
                    Icon(
                        if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = Tr.t("تشغيل/إيقاف")
                    )
                }
                Text(
                    com.sayho.sayload.data.FileNamer.formatDuration((position / 1000).toLong()) + " / " +
                        com.sayho.sayload.data.FileNamer.formatDuration((duration / 1000).toLong()),
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0.5f, 1f, 1.25f, 1.5f, 2f).forEach { value ->
                    FilterChip(
                        selected = speed == value,
                        onClick = {
                            speed = value
                            player?.setPlaybackSpeed(value)
                        },
                        label = { Text("${value}x") }
                    )
                }
            }
        }
    }
}

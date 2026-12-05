package com.sayho.sayload.ui.player

import com.sayho.sayload.i18n.Tr
import android.app.PictureInPictureParams
import android.content.ComponentName
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import com.google.common.util.concurrent.ListenableFuture
import com.sayho.sayload.player.PlaybackService
import com.sayho.sayload.ui.theme.NazzelTheme
import kotlinx.coroutines.delay

/**
 * Plays through [PlaybackService] (a MediaSession), so video and audio keep playing
 * when the screen goes away. Remembers the position of every played item.
 */
class PlayerActivity : ComponentActivity() {

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private val controllerState = mutableStateOf<MediaController?>(null)
    private var lastSaved = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = intent.getStringExtra("title") ?: Tr.t("تشغيل")
        val uris = intent.getStringArrayListExtra("uris")
        val titles = intent.getStringArrayListExtra("titles")
        val startIndex = intent.getIntExtra("index", 0)

        val items: List<Pair<String, String>> = when {
            !uris.isNullOrEmpty() -> uris.mapIndexed { i, u -> u to (titles?.getOrNull(i) ?: "") }
            intent.getStringExtra("uri") != null -> listOf(intent.getStringExtra("uri")!! to title)
            else -> emptyList()
        }

        setContent {
            NazzelTheme {
                PlayerUi(
                    title = title,
                    controller = controllerState.value,
                    onBack = { finish() },
                    onPip = { enterPip() }
                )
            }
        }

        if (items.isNotEmpty()) connect(items, startIndex.coerceIn(0, items.lastIndex))
    }

    private fun connect(items: List<Pair<String, String>>, startIndex: Int) {
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching {
                val c = future.get()
                val mediaItems = items.map { (uri, name) ->
                    MediaItem.Builder()
                        .setUri(uri)
                        .setMediaId(uri)
                        .setMediaMetadata(MediaMetadata.Builder().setTitle(name).build())
                        .build()
                }
                c.setMediaItems(mediaItems, startIndex, positionOf(items[startIndex].first))
                c.prepare()
                c.playWhenReady = true
                c.addListener(object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) {
                        savePosition(player)
                    }
                })
                controllerState.value = c
                android.util.Log.i("SayLoad", "player session items=${mediaItems.size}")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun prefs() = getSharedPreferences("playpos", MODE_PRIVATE)

    private fun positionOf(uri: String): Long = prefs().getLong(uri, 0L).coerceAtLeast(0L)

    private fun savePosition(player: Player) {
        val now = System.currentTimeMillis()
        if (now - lastSaved < 2000) return
        lastSaved = now
        val id = player.currentMediaItem?.mediaId ?: return
        val pos = player.currentPosition
        if (pos > 1000) prefs().edit().putLong(id, pos).apply()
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
            controllerState.value?.isPlaying == true &&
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
        if (!isInPictureInPictureMode) controllerState.value?.playWhenReady = true
    }

    override fun onPause() {
        controllerState.value?.let { savePosition(it) }
        super.onPause()
    }

    override fun onDestroy() {
        controllerState.value?.release()
        controllerState.value = null
        controllerFuture?.let { runCatching { MediaController.releaseFuture(it) } }
        controllerFuture = null
        super.onDestroy()
    }
}

@Composable
private fun PlayerUi(title: String, controller: MediaController?, onBack: () -> Unit, onPip: () -> Unit) {
    var isPlaying by remember { mutableStateOf(false) }
    var position by remember { mutableFloatStateOf(0f) }
    var duration by remember { mutableFloatStateOf(1f) }
    var speed by remember { mutableFloatStateOf(1f) }
    var fullscreen by remember { mutableStateOf(false) }
    var hasNext by remember { mutableStateOf(false) }
    var hasPrev by remember { mutableStateOf(false) }
    var nowTitle by remember(title) { mutableStateOf(title) }

    LaunchedEffect(controller) {
        val c = controller ?: return@LaunchedEffect
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val name = mediaItem?.mediaMetadata?.title?.toString()
                if (!name.isNullOrBlank()) nowTitle = name
                hasNext = c.hasNextMediaItem()
                hasPrev = c.hasPreviousMediaItem()
            }
        }
        c.addListener(listener)
        hasNext = c.hasNextMediaItem()
        hasPrev = c.hasPreviousMediaItem()
        while (true) {
            position = c.currentPosition.coerceAtLeast(0).toFloat()
            duration = c.duration.coerceAtLeast(1).toFloat()
            isPlaying = c.isPlaying
            speed = c.playbackParameters.speed
            delay(500)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(if (fullscreen) Color.Black else MaterialTheme.colorScheme.background)
    ) {
        if (!fullscreen) {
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
                    nowTitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }

        Box(Modifier.weight(1f)) {
            if (controller != null) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                        }
                    },
                    update = { view -> view.player = controller }
                )
            } else {
                Text(Tr.t("تعذّر تشغيل الملف"), modifier = Modifier.align(Alignment.Center))
            }
        }

        if (!fullscreen) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Slider(
                    value = if (duration > 0) (position / duration).coerceIn(0f, 1f) else 0f,
                    onValueChange = { fraction -> controller?.seekTo((fraction * duration).toLong()) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { controller?.seekToPreviousMediaItem() },
                            enabled = hasPrev
                        ) { Icon(Icons.Filled.SkipPrevious, contentDescription = Tr.t("السابق")) }
                        IconButton(onClick = {
                            if (isPlaying) controller?.pause() else controller?.play()
                        }) {
                            Icon(
                                if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = Tr.t("تشغيل/إيقاف")
                            )
                        }
                        IconButton(
                            onClick = { controller?.seekToNextMediaItem() },
                            enabled = hasNext
                        ) { Icon(Icons.Filled.SkipNext, contentDescription = Tr.t("التالي")) }
                    }
                    Text(
                        com.sayho.sayload.data.FileNamer.formatDuration((position / 1000).toLong()) + " / " +
                            com.sayho.sayload.data.FileNamer.formatDuration((duration / 1000).toLong()),
                        style = MaterialTheme.typography.labelSmall
                    )
                    IconButton(onClick = { fullscreen = true }) {
                        Icon(Icons.Filled.Fullscreen, contentDescription = Tr.t("شاشة كاملة"))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.5f, 1f, 1.25f, 1.5f, 2f).forEach { value ->
                        FilterChip(
                            selected = speed == value,
                            onClick = {
                                speed = value
                                controller?.setPlaybackSpeed(value)
                            },
                            label = { Text("${value}x") }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = { fullscreen = false }) {
                    Icon(Icons.Filled.FullscreenExit, contentDescription = Tr.t("خروج من الشاشة الكاملة"), tint = Color.White)
                }
            }
        }
    }
}

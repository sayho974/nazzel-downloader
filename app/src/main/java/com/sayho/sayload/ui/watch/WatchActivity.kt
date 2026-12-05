package com.sayho.sayload.ui.watch

import com.sayho.sayload.i18n.Tr
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import com.google.common.util.concurrent.ListenableFuture
import com.sayho.sayload.data.DownloadEngine
import com.sayho.sayload.data.MediaInfo
import com.sayho.sayload.data.PlaylistEntry
import com.sayho.sayload.download.DownloadQueue
import com.sayho.sayload.download.DownloadService
import com.sayho.sayload.player.PlaybackService
import com.sayho.sayload.ui.MainActivity
import com.sayho.sayload.ui.components.Thumbnail
import com.sayho.sayload.ui.home.SayNavy
import com.sayho.sayload.ui.home.SayOrange
import com.sayho.sayload.ui.home.formatCount
import com.sayho.sayload.ui.theme.NazzelTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Watch screen: the player, the title, audio-only mode, a menu, download, the channel,
 * the description, all comments, and YouTube's own up-next list.
 */
@AndroidEntryPoint
class WatchActivity : ComponentActivity() {

    @Inject
    lateinit var engine: DownloadEngine

    @Inject
    lateinit var queue: DownloadQueue

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private val controllerState = mutableStateOf<MediaController?>(null)
    private val infoState = mutableStateOf<MediaInfo?>(null)
    private val errorState = mutableStateOf<String?>(null)
    private val relatedState = mutableStateOf<List<PlaylistEntry>>(emptyList())
    private val commentsState = mutableStateOf<List<DownloadEngine.CommentItem>>(emptyList())
    private val commentsStatus = mutableStateOf("loading")
    private val commentsError = mutableStateOf<String?>(null)
    private val allCommentsState = mutableStateOf<List<DownloadEngine.CommentItem>>(emptyList())
    private val downloading = mutableStateOf(false)
    private var watchUrl = ""
    private var pendingTitle = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        watchUrl = intent.getStringExtra("url").orEmpty()
        pendingTitle = intent.getStringExtra("title").orEmpty()
        setContent {
            NazzelTheme {
                WatchScreen(
                    title = infoState.value?.title?.takeIf { it.isNotBlank() } ?: pendingTitle,
                    info = infoState.value,
                    error = errorState.value,
                    controller = controllerState.value,
                    related = relatedState.value,
                    comments = commentsState.value,
                    commentsStatus = commentsStatus.value,
                    commentsError = commentsError.value,
                    downloading = downloading.value,
                    onBack = { finish() },
                    onOpenChannel = { channelUrl -> openChannel(channelUrl) },
                    onOpenVideo = { entry -> openVideo(entry) },
                    onDownload = { downloadNow() },
                    onLoadAllComments = { loadAllComments() },
                    allComments = { allCommentsState.value },
                    onShare = { shareVideo() }
                )
            }
        }
        connectController()
        load()
    }

    private fun connectController() {
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching { controllerState.value = future.get() }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun load() {
        if (watchUrl.isBlank()) {
            errorState.value = Tr.t("رابط غير صالح")
            return
        }
        lifecycleScope.launch {
            val info = engine.analyze(watchUrl).getOrElse { t ->
                errorState.value = t.message ?: Tr.t("تعذّر قراءة الفيديو")
                null
            }
            infoState.value = info
            val title = info?.title?.takeIf { it.isNotBlank() } ?: pendingTitle
            engine.directUrl(watchUrl).onSuccess { direct ->
                controllerState.value?.let { controller ->
                    controller.setMediaItem(
                        MediaItem.Builder()
                            .setUri(direct)
                            .setMediaId(watchUrl)
                            .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
                            .build()
                    )
                    controller.prepare()
                    controller.playWhenReady = true
                }
            }
            val id = info?.mediaId?.takeIf { it.isNotBlank() }
                ?: watchUrl.substringAfter("v=", "").substringBefore('&')
            engine.upNext(id, 20)
                .recoverCatching { engine.related(watchUrl, title).getOrThrow() }
                .onSuccess { relatedState.value = it }
            engine.comments(watchUrl, 15)
                .onSuccess {
                    commentsState.value = it
                    commentsStatus.value = "done"
                }
                .onFailure {
                    commentsStatus.value = "failed"
                    commentsError.value = it.message
                }
        }
    }

    private fun loadAllComments() {
        lifecycleScope.launch {
            engine.comments(watchUrl, 50).onSuccess { allCommentsState.value = it }
        }
    }

    private fun downloadNow() {
        if (downloading.value) return
        downloading.value = true
        lifecycleScope.launch {
            val info = engine.analyze(watchUrl).getOrNull()
            val format = info?.bestVideo() ?: info?.videoFormats()?.firstOrNull()
                ?: info?.bestAudio() ?: info?.audioFormats()?.firstOrNull()
            if (info != null && format != null) {
                queue.enqueue(info, format)
                DownloadService.start(this@WatchActivity)
                Toast.makeText(this@WatchActivity, Tr.t("بدأ التحميل"), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this@WatchActivity, Tr.t("تعذّر تجهيز التحميل"), Toast.LENGTH_SHORT).show()
            }
            downloading.value = false
        }
    }

    private fun shareVideo() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, watchUrl)
        }
        runCatching { startActivity(Intent.createChooser(intent, Tr.t("مشاركة"))) }
    }

    private fun openChannel(channelUrl: String) {
        if (channelUrl.isBlank()) return
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra("open_channel", channelUrl)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        )
        finish()
    }

    private fun openVideo(entry: PlaylistEntry) {
        startActivity(
            Intent(this, WatchActivity::class.java)
                .putExtra("url", entry.url)
                .putExtra("title", entry.title)
        )
        finish()
    }

    override fun onDestroy() {
        controllerState.value?.release()
        controllerState.value = null
        controllerFuture?.let { runCatching { MediaController.releaseFuture(it) } }
        controllerFuture = null
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WatchScreen(
    title: String,
    info: MediaInfo?,
    error: String?,
    controller: MediaController?,
    related: List<PlaylistEntry>,
    comments: List<DownloadEngine.CommentItem>,
    commentsStatus: String,
    commentsError: String?,
    downloading: Boolean,
    onBack: () -> Unit,
    onOpenChannel: (String) -> Unit,
    onOpenVideo: (PlaylistEntry) -> Unit,
    onDownload: () -> Unit,
    onLoadAllComments: () -> Unit,
    allComments: () -> List<DownloadEngine.CommentItem>,
    onShare: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var audioOnly by remember { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var showComments by remember { mutableStateOf(false) }

    val playerBox: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier.background(Color.Black)) {
            when {
                controller == null -> CircularProgressIndicator(
                    Modifier.align(Alignment.Center),
                    color = SayOrange
                )
                audioOnly -> Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("🎧", style = MaterialTheme.typography.displaySmall)
                    Text(Tr.t("صوت فقط"), color = Color.White, style = MaterialTheme.typography.bodySmall)
                }
                else -> AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = true
                            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                        }
                    },
                    update = { view -> view.player = controller }
                )
            }
        }
    }

    if (fullscreen) {
        Box(Modifier.fillMaxSize()) {
            playerBox(Modifier.fillMaxSize())
            IconButton(
                onClick = { fullscreen = false },
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
            ) {
                Icon(Icons.Filled.FullscreenExit, contentDescription = Tr.t("خروج من الشاشة الكاملة"), tint = Color.White)
            }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            playerBox(Modifier.fillMaxSize())
            IconButton(
                onClick = onBack,
                modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
            ) {
                Icon(Icons.Filled.ArrowBack, contentDescription = Tr.t("رجوع"), tint = Color.White)
            }
            IconButton(
                onClick = { fullscreen = true },
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
            ) {
                Icon(Icons.Filled.Fullscreen, contentDescription = Tr.t("شاشة كاملة"), tint = Color.White)
            }
        }

        LazyColumn(Modifier.weight(1f)) {
            item {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text(
                        title,
                        maxLines = if (expanded) 4 else 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = audioOnly,
                            onClick = { audioOnly = !audioOnly },
                            label = { Text(Tr.t("صوت فقط")) }
                        )
                        Spacer(Modifier.width(6.dp))
                        Button(
                            onClick = onDownload,
                            enabled = !downloading,
                            colors = ButtonDefaults.buttonColors(containerColor = SayOrange, contentColor = SayNavy)
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(Tr.t("تنزيل"))
                        }
                        Spacer(Modifier.weight(1f))
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = Tr.t("المزيد"))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(Tr.t("مشاركة")) },
                                    leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        onShare()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(Tr.t("تنزيل")) },
                                    leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        onDownload()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (error != null) {
                item {
                    Text(
                        error,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val name = info?.uploader ?: ""
                    Box(
                        Modifier
                            .size(40.dp)
                            .background(SayOrange, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(name.take(1).ifBlank { "?" }, color = SayNavy, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(
                        Modifier
                            .weight(1f)
                            .clickable(enabled = !info?.channelUrl.isNullOrBlank()) {
                                onOpenChannel(info?.channelUrl.orEmpty())
                            }
                    ) {
                        Text(
                            name.ifBlank { Tr.t("قناة") },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if ((info?.durationSec ?: 0) > 0) {
                            Text(
                                com.sayho.sayload.data.FileNamer.formatDuration(info?.durationSec ?: 0),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (!info?.channelUrl.isNullOrBlank()) {
                        Button(
                            onClick = { onOpenChannel(info?.channelUrl.orEmpty()) },
                            colors = ButtonDefaults.buttonColors(containerColor = SayOrange, contentColor = SayNavy)
                        ) { Text(Tr.t("القناة")) }
                    }
                }
            }

            val description = info?.description
            if (!description.isNullOrBlank()) {
                item {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                        Text(
                            description,
                            maxLines = if (expanded) 40 else 3,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall
                        )
                        TextButton(onClick = { expanded = !expanded }) {
                            Text(if (expanded) Tr.t("عرض أقل") else Tr.t("المزيد"))
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = comments.isNotEmpty()) {
                            onLoadAllComments()
                            showComments = true
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        Tr.f("التعليقات (%s)", comments.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.weight(1f))
                    if (comments.isNotEmpty()) Text(Tr.t("عرض الكل"), color = SayOrange, style = MaterialTheme.typography.labelMedium)
                }
            }
            if (commentsStatus == "loading") {
                item {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }
            }
            if (commentsStatus == "failed") {
                item {
                    Text(
                        Tr.t("التعليقات غير متاحة لهذا الفيديو") + (commentsError?.let { ": $it" } ?: ""),
                        modifier = Modifier.padding(horizontal = 12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(comments.take(3)) { comment ->
                Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(comment.author, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        if (comment.likes > 0) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                formatCount(comment.likes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(comment.text, style = MaterialTheme.typography.bodySmall, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }

            if (related.isNotEmpty()) {
                item {
                    Text(
                        Tr.t("مقترحات"),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(related) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenVideo(entry) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box {
                            Thumbnail(entry.thumbnail, Modifier.size(width = 140.dp, height = 80.dp))
                            if (entry.durationSec > 0) {
                                Text(
                                    com.sayho.sayload.data.FileNamer.formatDuration(entry.durationSec),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .background(Color(0xCC000000), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(entry.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Thumbnail(entry.channelAvatar, Modifier.size(20.dp), corner = 10)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    entry.uploader ?: entry.channelName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showComments) {
        ModalBottomSheet(onDismissRequest = { showComments = false }) {
            val list = if (allComments().isNotEmpty()) allComments() else comments
            LazyColumn(Modifier.fillMaxWidth().padding(12.dp)) {
                item {
                    Text(
                        Tr.f("التعليقات (%s)", list.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(list) { comment ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(comment.author, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            if (comment.likes > 0) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    formatCount(comment.likes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(comment.text, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (list.isEmpty()) {
                    item { Text(Tr.t("لا توجد تعليقات"), style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}

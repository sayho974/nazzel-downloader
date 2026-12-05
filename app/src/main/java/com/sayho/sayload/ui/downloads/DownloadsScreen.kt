package com.sayho.sayload.ui.downloads

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sayho.sayload.data.FileNamer
import com.sayho.sayload.data.db.DownloadEntity
import com.sayho.sayload.data.db.DownloadStatus
import com.sayho.sayload.i18n.Tr
import com.sayho.sayload.ui.components.EmptyState
import com.sayho.sayload.ui.components.ProgressBar
import com.sayho.sayload.ui.components.Thumbnail
import com.sayho.sayload.ui.home.SayOrange

@Composable
fun DownloadsScreen(viewModel: DownloadsViewModel = hiltViewModel()) {
    val active by viewModel.active.collectAsStateWithLifecycle()
    val completed by viewModel.completed.collectAsStateWithLifecycle()
    var showQueue by remember { mutableStateOf(false) }

    val all = (active + completed).distinctBy { it.id }.sortedByDescending { it.createdAt }
    val pending = all.filter { it.status != DownloadStatus.DONE }
    val done = all.filter { it.status == DownloadStatus.DONE }

    if (showQueue) {
        BackHandler { showQueue = false }
        QueueScreen(pending, viewModel) { showQueue = false }
    } else {
        MainList(pending, done, viewModel) { showQueue = true }
    }
}

@Composable
private fun MainList(
    pending: List<DownloadEntity>,
    done: List<DownloadEntity>,
    viewModel: DownloadsViewModel,
    onOpenQueue: () -> Unit
) {
    var query by remember { mutableStateOf<String?>(null) }
    var kindFilter by remember { mutableStateOf("ALL") }
    val shown = done
        .filter { kindFilter == "ALL" || it.kind == kindFilter }
        .filter { query.isNullOrBlank() || it.title.contains(query!!, ignoreCase = true) }

    LazyColumn(Modifier.fillMaxSize()) {
        if (pending.isNotEmpty()) {
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpenQueue() }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        Tr.t("جارٍ التنزيل") + " (" + pending.size + ")",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                }
            }
            item { PendingRow(pending.first(), viewModel, compact = true) }
        }
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    Tr.t("تم التنزيل"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { kindFilter = when (kindFilter) { "ALL" -> "VIDEO"; "VIDEO" -> "AUDIO"; else -> "ALL" } }) {
                    Icon(Icons.Filled.FilterList, contentDescription = Tr.t("تصفية"), tint = if (kindFilter == "ALL") MaterialTheme.colorScheme.onSurface else SayOrange)
                }
                IconButton(onClick = viewModel::clearCompleted) {
                    Icon(Icons.Filled.Delete, contentDescription = Tr.t("مسح المكتملة"))
                }
                IconButton(onClick = { query = if (query == null) "" else null }) {
                    Icon(Icons.Filled.Search, contentDescription = Tr.t("بحث"))
                }
            }
        }
        if (query != null) {
            item {
                OutlinedTextField(
                    value = query ?: "",
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(Tr.t("بحث")) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                )
            }
        }
        if (shown.isEmpty()) {
            item { EmptyState(Tr.t("لا توجد عناصر في هذا القسم")) }
        } else {
            items(shown, key = { it.id }) { task -> DoneRow(task, viewModel) }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun QueueScreen(pending: List<DownloadEntity>, viewModel: DownloadsViewModel, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = Tr.t("رجوع")) }
            Text(
                Tr.t("جارٍ التنزيل"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = viewModel::cancelAll) { Icon(Icons.Filled.Delete, contentDescription = Tr.t("إلغاء الكل")) }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .clickable { viewModel.resumeAll() }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.ArrowCircleDown, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(Tr.t("متابعة الكل"), style = MaterialTheme.typography.bodyMedium)
            }
            Row(
                Modifier
                    .weight(1f)
                    .clickable { viewModel.pauseAll() }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.PauseCircle, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(Tr.t("إيقاف الكل"), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (pending.isEmpty()) {
            EmptyState(Tr.t("لا توجد عناصر في هذا القسم"))
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(pending, key = { it.id }) { task -> PendingRow(task, viewModel, compact = false) }
            }
        }
    }
}

private fun statusText(task: DownloadEntity): String = when (task.status) {
    DownloadStatus.RUNNING -> FileNamer.formatSpeed(task.speedBps)
    DownloadStatus.PAUSED -> Tr.t("متوقف مؤقتاً")
    DownloadStatus.QUEUED -> Tr.t("في الانتظار")
    DownloadStatus.WAITING_NETWORK -> Tr.t("بانتظار الشبكة")
    DownloadStatus.SCHEDULED -> Tr.t("مجدول")
    DownloadStatus.FAILED -> task.error ?: Tr.t("فشل التحميل")
    else -> ""
}

@Composable
private fun PendingRow(task: DownloadEntity, viewModel: DownloadsViewModel, compact: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Thumbnail(task.thumbnail, Modifier.size(width = 104.dp, height = 62.dp), corner = 8)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(task.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            ProgressBar(task.progress)
            Spacer(Modifier.height(4.dp))
            Row {
                Text(
                    "${(task.progress * 100).let { String.format(java.util.Locale.US, "%.1f", it) }}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                Text(
                    statusText(task),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (task.status == DownloadStatus.FAILED || task.status == DownloadStatus.WAITING_NETWORK)
                        MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (!compact) {
            val running = task.status == DownloadStatus.RUNNING
            IconButton(onClick = {
                when {
                    running -> viewModel.pause(task.id)
                    task.status == DownloadStatus.FAILED -> viewModel.retry(task.id)
                    else -> viewModel.resume(task.id)
                }
            }) {
                Icon(
                    when {
                        running -> Icons.Outlined.PauseCircle
                        task.status == DownloadStatus.FAILED -> Icons.Filled.Refresh
                        else -> Icons.Outlined.ArrowCircleDown
                    },
                    contentDescription = null
                )
            }
            IconButton(onClick = { viewModel.cancel(task.id) }) {
                Icon(Icons.Filled.Delete, contentDescription = Tr.t("إلغاء"))
            }
        }
    }
}

@Composable
private fun DoneRow(task: DownloadEntity, viewModel: DownloadsViewModel) {
    var menu by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val durationText by androidx.compose.runtime.produceState<String?>(null, task.filePath) {
        val path = task.filePath
        value = if (path.isNullOrBlank() || task.isPrivate) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val r = android.media.MediaMetadataRetriever()
                try {
                    val uri = android.net.Uri.parse(path)
                    if (uri.scheme.isNullOrBlank()) r.setDataSource(path) else r.setDataSource(ctx, uri)
                    val ms = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    if (ms > 0) {
                        val t = ms / 1000
                        if (t >= 3600) String.format(java.util.Locale.US, "%d:%02d:%02d", t / 3600, (t % 3600) / 60, t % 60)
                        else String.format(java.util.Locale.US, "%d:%02d", t / 60, t % 60)
                    } else null
                } finally { r.release() }
            }.getOrNull()
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !task.filePath.isNullOrBlank() && !task.isPrivate) {
                runCatching {
                    if (task.kind == "IMAGE") {
                        ctx.startActivity(
                            android.content.Intent(ctx, com.sayho.sayload.ui.image.ImageViewerActivity::class.java)
                                .putExtra("uri", task.filePath)
                                .putExtra("title", task.title)
                        )
                        return@runCatching
                    }
                    ctx.startActivity(
                        android.content.Intent(ctx, com.sayho.sayload.ui.player.PlayerActivity::class.java)
                            .putExtra("uri", task.filePath)
                            .putExtra("title", task.title)
                            .putExtra("mime", if (task.kind == "AUDIO") "audio/*" else "video/mp4")
                    )
                }
            }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Thumbnail(task.thumbnail, Modifier.size(width = 104.dp, height = 70.dp), corner = 8)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                task.title + if (task.qualityLabel.isNotBlank()) " (" + task.qualityLabel + ")" else "",
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!task.subtitlesLang.isNullOrBlank()) {
                    Icon(Icons.Filled.ClosedCaption, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (task.totalBytes > 0) {
                    Text("MB " + String.format(java.util.Locale.US, "%.1f", task.totalBytes / 1048576.0), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                durationText?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(
                    if (task.kind == "AUDIO") Icons.Filled.MusicNote else Icons.Filled.PlayCircleOutline,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = null) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(Tr.t("حذف من القائمة")) },
                    onClick = { menu = false; viewModel.cancel(task.id) }
                )
            }
        }
    }
}

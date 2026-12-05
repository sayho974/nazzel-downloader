package com.sayho.sayload.ui.downloads

import com.sayho.sayload.i18n.Tr
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.sayho.sayload.ui.components.EmptyState
import com.sayho.sayload.ui.components.ProgressBar
import com.sayho.sayload.ui.components.Thumbnail

private val tabTitles = listOf("الجارية", "المكتملة", "الفاشلة", "المجدولة")

@Composable
fun DownloadsScreen(viewModel: DownloadsViewModel = hiltViewModel()) {
    val active by viewModel.active.collectAsStateWithLifecycle()
    val completed by viewModel.completed.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }

    val all = (active + completed).distinctBy { it.id }.sortedByDescending { it.createdAt }
    val list = viewModel.filter(all, tab)

    Column(Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = tab,
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentColor = com.sayho.sayload.ui.home.SayOrange
        ) {
            tabTitles.forEachIndexed { index, title ->
                Tab(selected = tab == index, onClick = { tab = index }, text = { Text(Tr.t(title)) })
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AssistChip(onClick = viewModel::pauseAll, label = { Text(Tr.t("إيقاف الكل")) })
            AssistChip(onClick = viewModel::resumeAll, label = { Text(Tr.t("استئناف الكل")) })
            AssistChip(onClick = viewModel::cancelAll, label = { Text(Tr.t("إلغاء الكل")) })
            if (tab == 1) AssistChip(onClick = viewModel::clearCompleted, label = { Text(Tr.t("مسح المكتملة")) })
        }
        if (list.isEmpty()) {
            EmptyState(Tr.t("لا توجد عناصر في هذا القسم"))
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(list, key = { it.id }) { task ->
                    DownloadCard(
                        task = task,
                        onPause = { viewModel.pause(task.id) },
                        onResume = { viewModel.resume(task.id) },
                        onCancel = { viewModel.cancel(task.id) },
                        onRetry = { viewModel.retry(task.id) },
                        onUp = { viewModel.move(task.id, true) },
                        onDown = { viewModel.move(task.id, false) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadCard(
    task: DownloadEntity,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        shape = RoundedCornerShape(0.dp)
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Thumbnail(task.thumbnail, Modifier.size(width = 96.dp, height = 56.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        task.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        listOfNotNull(
                            task.qualityLabel,
                            task.kind.let { if (it == "AUDIO") Tr.t("صوت") else Tr.t("فيديو") },
                            FileNamer.formatBytes(task.totalBytes).takeIf { task.totalBytes > 0 }
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            when (task.status) {
                DownloadStatus.RUNNING -> {
                    ProgressBar(task.progress)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${(task.progress * 100).toInt()}٪ • ${FileNamer.formatSpeed(task.speedBps)} • " +
                            Tr.f("متبقي %s", FileNamer.formatDuration(task.etaSeconds)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DownloadStatus.PAUSED -> Text(Tr.t("متوقف مؤقتاً"), style = MaterialTheme.typography.labelSmall)
                DownloadStatus.QUEUED -> Text(Tr.t("في الانتظار"), style = MaterialTheme.typography.labelSmall)
                DownloadStatus.WAITING_NETWORK -> Text(
                    Tr.t("بانتظار الشبكة"), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
                DownloadStatus.SCHEDULED -> Text(Tr.t("مجدول"), style = MaterialTheme.typography.labelSmall)
                DownloadStatus.FAILED -> Text(
                    task.error ?: Tr.t("فشل التحميل"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
                DownloadStatus.DONE -> Text(
                    Tr.f("مكتمل • %s", FileNamer.formatBytes(task.totalBytes)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                if (task.status == DownloadStatus.RUNNING) {
                    IconButton(onClick = onPause) { Icon(Icons.Filled.Pause, contentDescription = Tr.t("إيقاف")) }
                }
                if (task.status == DownloadStatus.PAUSED || task.status == DownloadStatus.WAITING_NETWORK) {
                    IconButton(onClick = onResume) { Icon(Icons.Filled.PlayArrow, contentDescription = Tr.t("استئناف")) }
                }
                if (task.status == DownloadStatus.FAILED) {
                    IconButton(onClick = onRetry) { Icon(Icons.Filled.Refresh, contentDescription = Tr.t("إعادة المحاولة")) }
                }
                if (task.status == DownloadStatus.QUEUED || task.status == DownloadStatus.PAUSED) {
                    IconButton(onClick = onUp) { Icon(Icons.Filled.ArrowUpward, contentDescription = Tr.t("أعلى")) }
                    IconButton(onClick = onDown) { Icon(Icons.Filled.ArrowDownward, contentDescription = Tr.t("أسفل")) }
                }
                if (task.status != DownloadStatus.DONE) {
                    IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, contentDescription = Tr.t("إلغاء")) }
                }
            }
        }
    }
}

package com.sayho.sayload.ui.playlist

import com.sayho.sayload.i18n.Tr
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.sayho.sayload.data.PlaylistSort
import com.sayho.sayload.ui.components.EmptyState
import com.sayho.sayload.ui.components.Thumbnail

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistScreen(viewModel: PlaylistViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showDownloadSheet by remember { mutableStateOf(false) }
    var showRangeDialog by remember { mutableStateOf(false) }
    var rangeFrom by remember { mutableStateOf("1") }
    var rangeTo by remember { mutableStateOf("10") }
    var quality by remember { mutableStateOf("1080p") }
    var audioOnly by remember { mutableStateOf(false) }
    var isPrivate by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Text(
            state.playlist?.title?.takeIf { it.isNotBlank() }
                ?: if (state.playlist?.isChannel == true) Tr.t("قناة") else Tr.t("قائمة التشغيل"),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        if (state.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Column
        }

        if (state.error != null) {
            EmptyState(Tr.t("تعذّر تحميل القائمة"), state.error)
            return@Column
        }

        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::setQuery,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            placeholder = { Text(Tr.t("ابحث داخل القناة/القائمة")) },
            singleLine = true
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PlaylistSort.entries.forEach { sort ->
                FilterChip(
                    selected = state.sort == sort,
                    onClick = { viewModel.setSort(sort) },
                    label = { Text(sort.label) }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AssistChip(onClick = viewModel::selectAll, label = { Text(Tr.t("تحديد الكل")) })
            AssistChip(onClick = viewModel::clearSelection, label = { Text(Tr.t("إلغاء التحديد")) })
            AssistChip(onClick = { showRangeDialog = true }, label = { Text(Tr.t("نطاق")) })
        }

        val entries = state.visibleEntries()
        if (entries.isEmpty()) {
            EmptyState(
                Tr.t("لا توجد فيديوهات"),
                Tr.t("لم نتمكن من قراءة فيديوهات هذه القناة. اضغط رجوع ثم افتحها مرة أخرى.")
            )
            return@Column
        }
        Text(
            Tr.f("المحدد: %s من %s", state.selected.size, entries.size),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (state.progressText != null) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                state.progressText!!,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelSmall
            )
        }

        LazyColumn(Modifier.weight(1f)) {
            items(entries, key = { it.id + it.index }) { entry ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clickable { viewModel.toggle(entry.id) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = state.selected.contains(entry.id),
                            onCheckedChange = { viewModel.toggle(entry.id) }
                        )
                        Thumbnail(entry.thumbnail, Modifier.size(width = 88.dp, height = 50.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                entry.title,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                FileNamer.formatDuration(entry.durationSec),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { showDownloadSheet = true },
                enabled = state.selected.isNotEmpty() && !state.downloading,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(Tr.t("تحميل المحدد"))
            }
        }
    }

    if (showDownloadSheet) {
        ModalBottomSheet(onDismissRequest = { showDownloadSheet = false }) {
            Column(Modifier.padding(16.dp)) {
                // real sizes: one small player request per selected item, four at a time
                LaunchedEffect(Unit) { viewModel.loadSizes() }
                Text(Tr.t("جودة التحميل للمحدد"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                val chosen = state.visibleEntries().filter { state.selected.contains(it.id) }
                val known = chosen.mapNotNull { state.sizes[it.id] }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("360p", "720p", "1080p", "2160p").forEach { option ->
                        val h = option.removeSuffix("p").toIntOrNull() ?: 0
                        val total = known.sumOf { it.bytesFor(h) }
                        FilterChip(
                            selected = quality == option && !audioOnly,
                            onClick = { quality = option; audioOnly = false },
                            label = {
                                Column {
                                    Text(option)
                                    if (total > 0L) {
                                        Text(sizeLabel(total), style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val audioTotal = known.sumOf { it.audioBytes }
                    FilterChip(
                        selected = audioOnly,
                        onClick = { audioOnly = true },
                        label = {
                            Column {
                                Text(Tr.t("صوت فقط"))
                                if (audioTotal > 0L) {
                                    Text(sizeLabel(audioTotal), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    )
                    FilterChip(selected = isPrivate, onClick = { isPrivate = !isPrivate }, label = { Text(Tr.t("مكتبة خاصة")) })
                }
                Spacer(Modifier.height(8.dp))
                val pickedHeight = quality.removeSuffix("p").toIntOrNull() ?: 0
                val pickedTotal = if (audioOnly) known.sumOf { it.audioBytes } else known.sumOf { it.bytesFor(pickedHeight) }
                val unknown = chosen.size - known.size
                Text(
                    when {
                        state.sizesTotal == 0 || state.sizesTotal > state.sizesDone ->
                            Tr.f("جارٍ حساب الحجم... %s من %s", state.sizesDone, state.sizesTotal)
                        known.isEmpty() -> Tr.t("الحجم غير معروف لهذه العناصر")
                        unknown > 0 ->
                            Tr.f("الحجم التقريبي %s • %s عنصر بدون حجم معروف", sizeLabel(pickedTotal), unknown)
                        else -> Tr.f("الحجم التقريبي %s", sizeLabel(pickedTotal))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        viewModel.downloadSelected(quality, audioOnly, isPrivate)
                        showDownloadSheet = false
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(Tr.f("ابدأ التحميل (%s)", state.selected.size)) }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showRangeDialog) {
        AlertDialog(
            onDismissRequest = { showRangeDialog = false },
            title = { Text(Tr.t("تحديد نطاق")) },
            text = {
                Column {
                    Text(Tr.t("من رقم الفيديو"), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = rangeFrom, onValueChange = { rangeFrom = it }, singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    Text(Tr.t("إلى رقم الفيديو"), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = rangeTo, onValueChange = { rangeTo = it }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.selectRange(rangeFrom.toIntOrNull() ?: 1, rangeTo.toIntOrNull() ?: 1)
                    showRangeDialog = false
                }) { Text(Tr.t("تحديد")) }
            },
            dismissButton = { TextButton(onClick = { showRangeDialog = false }) { Text(Tr.t("إلغاء")) } }
        )
    }
}

private fun sizeLabel(bytes: Long): String {
    if (bytes <= 0L) return ""
    val mb = bytes / 1048576.0
    return if (mb >= 1024.0) "≈ " + String.format(java.util.Locale.US, "%.1f GB", mb / 1024.0)
    else "≈ " + String.format(java.util.Locale.US, "%.0f MB", mb)
}

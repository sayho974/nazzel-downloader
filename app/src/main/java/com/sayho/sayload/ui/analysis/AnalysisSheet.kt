package com.sayho.sayload.ui.analysis

import com.sayho.sayload.i18n.Tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import com.sayho.sayload.data.FileNamer
import com.sayho.sayload.data.DownloadOptions
import com.sayho.sayload.data.FormatOption
import com.sayho.sayload.data.MediaInfo
import com.sayho.sayload.ui.components.Thumbnail

/**
 * The shared "analysis" surface used by the home screen and the share popup:
 * thumbnail + title + duration + channel, then clear video/audio tabs with every quality.
 */
@Composable
fun AnalysisContent(
    info: MediaInfo,
    defaultTab: String,
    defaultQuality: String,
    isPrivate: Boolean,
    busy: Boolean,
    onDownload: (FormatOption, DownloadOptions) -> Unit,
    onOpenApp: (() -> Unit)? = null,
    onOpenPlaylist: (() -> Unit)? = null,
    error: String? = null,
    onRetry: (() -> Unit)? = null
) {
    var tab by remember(info.url) { mutableStateOf(if (defaultTab == "AUDIO") 1 else 0) }
    var privateMode by remember { mutableStateOf(isPrivate) }
    var schedule by remember { mutableStateOf("NOW") }
    val videoFormats = info.videoFormats()
    val audioFormats = info.audioFormats()
    val formats = if (tab == 0) videoFormats else audioFormats
    val remembered = remember(info.url, tab) {
        val preferred = formats.firstOrNull { it.label.equals(defaultQuality, true) }
        mutableStateOf(preferred?.id ?: formats.firstOrNull()?.id)
    }
    val selected = formats.firstOrNull { it.id == remembered.value } ?: formats.firstOrNull()

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumbnail(info.thumbnail, Modifier.size(width = 132.dp, height = 78.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    info.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    listOfNotNull(
                        FileNamer.formatDuration(info.durationSec),
                        info.uploader
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (info.isPlaylist) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        Tr.f("قائمة/قناة • %s عنصر", info.entryCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (info.isPlaylist) {
            Row(modifier = Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onOpenPlaylist?.invoke() }, modifier = Modifier.weight(1f)) {
                    Text(Tr.t("فتح القائمة في التطبيق"))
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(Tr.t("فيديو")) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(Tr.t("صوت")) })
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val best = if (tab == 0) videoFormats.maxByOrNull { it.height } else audioFormats.firstOrNull()
                    if (best != null) onDownload(best, buildOptions(privateMode, schedule))
                },
                modifier = Modifier.weight(1f)
            ) { Text(if (tab == 0) Tr.t("أفضل جودة فيديو") else Tr.t("أفضل جودة صوت")) }
            FilterChip(
                selected = privateMode,
                onClick = { privateMode = !privateMode },
                label = { Text(Tr.t("مكتبة خاصة")) }
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "NOW" to Tr.t("الآن"),
                "WIFI" to Tr.t("عند الواي فاي"),
                "CHARGING" to Tr.t("أثناء الشحن"),
                "HOUR" to Tr.t("بعد ساعة")
            ).forEach { (value, label) ->
                FilterChip(
                    selected = schedule == value,
                    onClick = { schedule = value },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        if (error != null) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                if (onRetry != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onRetry) { Text(Tr.t("إعادة المحاولة")) }
                }
            }
        }

        LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
            items(formats) { format ->
                val isSelected = format.id == selected?.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { remembered.value = format.id }
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(format.label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            listOf(
                                format.ext.uppercase(),
                                FileNamer.formatBytes(format.sizeBytes),
                                format.note
                            ).filter { it.isNotBlank() }.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isSelected) {
                        Text(Tr.t("محدد"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { selected?.let { onDownload(it, buildOptions(privateMode, schedule)) } },
                enabled = selected != null && !busy,
                modifier = Modifier.weight(1f)
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                } else {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(Tr.t("تحميل"))
            }
            if (onOpenApp != null) {
                OutlinedButton(onClick = onOpenApp) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
        Box(Modifier.height(8.dp))
    }
}

private fun buildOptions(isPrivate: Boolean, schedule: String): DownloadOptions = when (schedule) {
    "WIFI" -> DownloadOptions(isPrivate = isPrivate, wifiOnly = true)
    "CHARGING" -> DownloadOptions(isPrivate = isPrivate, onlyWhileCharging = true)
    "HOUR" -> DownloadOptions(isPrivate = isPrivate, scheduledAt = System.currentTimeMillis() + 3600_000)
    else -> DownloadOptions(isPrivate = isPrivate)
}

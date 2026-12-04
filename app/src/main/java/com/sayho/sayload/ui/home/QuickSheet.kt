package com.sayho.sayload.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sayho.sayload.data.FileNamer
import com.sayho.sayload.data.FormatOption
import com.sayho.sayload.data.MediaInfo
import com.sayho.sayload.i18n.Tr

private fun fastAudio(info: MediaInfo): FormatOption? =
    info.audioFormats().firstOrNull { it.id == "audio_m4a192" } ?: info.bestAudio()

private fun classicMp3(info: MediaInfo): FormatOption? =
    info.audioFormats().firstOrNull { it.id == "audio_mp3128" }

private fun fastVideo(info: MediaInfo): FormatOption? =
    info.videoFormats().filter { it.height <= 360 }.maxByOrNull { it.height }
        ?: info.videoFormats().minByOrNull { it.height }

private fun highVideo(info: MediaInfo): FormatOption? =
    info.videoFormats().filter { it.height <= 720 }.maxByOrNull { it.height } ?: info.bestVideo()

private fun sizeText(f: FormatOption): String =
    if (f.sizeBytes > 0) "MB " + String.format(java.util.Locale.US, "%.1f", f.sizeBytes / 1048576.0) else ""

@Composable
fun QuickDownloadContent(
    info: MediaInfo?,
    error: String?,
    onDownload: (FormatOption) -> Unit,
    onMore: () -> Unit,
    onSubtitles: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(Tr.t("تنزيل الفيديو بصيغة"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            IconButton(onClick = onSubtitles) { Icon(Icons.Filled.ClosedCaption, contentDescription = "CC") }
        }
        Spacer(Modifier.height(8.dp))

        if (info == null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                if (error == null) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                } else {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.height(24.dp))
            return@Column
        }

        val musicOptions = listOfNotNull(
            fastAudio(info)?.let { Triple(Tr.t("سريع"), it, true) },
            classicMp3(info)?.let { Triple(Tr.t("MP3 كلاسيكي (128K)"), it, true) }
        )
        val videoOptions = listOfNotNull(
            fastVideo(info)?.let { Triple(Tr.t("سريع") + " (" + it.label + ")", it, false) },
            highVideo(info)?.let { Triple(Tr.t("جودة عالية") + " (" + it.label + ")", it, false) }
        ).distinctBy { it.second.id }

        var selectedId by remember(info.id) { mutableStateOf(videoOptions.lastOrNull()?.second?.id ?: musicOptions.firstOrNull()?.second?.id) }
        val all = musicOptions + videoOptions

        if (musicOptions.isNotEmpty()) {
            Text(Tr.t("الموسيقى"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            musicOptions.forEach { (label, f, _) ->
                OptionRow(label, sizeText(f), selectedId == f.id, isMusic = true) { selectedId = f.id }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (videoOptions.isNotEmpty()) {
            Text(Tr.t("فيديو"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            videoOptions.forEach { (label, f, _) ->
                OptionRow(label, sizeText(f), selectedId == f.id, isMusic = false) { selectedId = f.id }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onMore() }
                .padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(Tr.t("المزيد من التنسيقات"), style = MaterialTheme.typography.bodyMedium)
            Icon(Icons.Filled.ChevronLeft, contentDescription = null)
        }

        Button(
            onClick = { all.firstOrNull { it.second.id == selectedId }?.let { onDownload(it.second) } },
            enabled = all.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(27.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SayOrange, contentColor = SayNavy)
        ) { Text(Tr.t("تنزيل"), fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun OptionRow(label: String, size: String, selected: Boolean, isMusic: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (isMusic) Icons.Filled.MusicNote else Icons.Filled.PlayCircleOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(size, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        RadioButton(
            selected = selected,
            onClick = onSelect,
            colors = RadioButtonDefaults.colors(selectedColor = SayOrange)
        )
    }
}

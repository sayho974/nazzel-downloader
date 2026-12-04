package com.sayho.sayload.ui.music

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.sayho.sayload.data.FileNamer
import com.sayho.sayload.ui.components.EmptyState
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicScreen(viewModel: MusicViewModel = hiltViewModel()) {
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val openPlaylist by viewModel.openPlaylist.collectAsStateWithLifecycle()
    val openTracks by viewModel.openPlaylistTracks.collectAsStateWithLifecycle()
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var showPicker by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }

    LaunchedEffect(state.currentTitle, state.playing) {
        while (true) {
            position = state.positionMs
            delay(700)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    state.currentTitle.ifBlank { Tr.t("لا شيء قيد التشغيل") },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Slider(
                    value = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f,
                    onValueChange = { fraction ->
                        viewModel.seekTo((fraction * state.durationMs).toLong())
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        FileNamer.formatDuration(state.positionMs / 1000),
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        FileNamer.formatDuration(state.durationMs / 1000),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = viewModel::toggleShuffle) {
                        Icon(
                            Icons.Filled.Shuffle,
                            contentDescription = Tr.t("عشوائي"),
                            tint = if (state.shuffle) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = viewModel::previous) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = Tr.t("السابق"))
                    }
                    IconButton(onClick = viewModel::toggle) {
                        Icon(
                            if (state.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = Tr.t("تشغيل/إيقاف"),
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    IconButton(onClick = viewModel::next) {
                        Icon(Icons.Filled.SkipNext, contentDescription = Tr.t("التالي"))
                    }
                    IconButton(onClick = viewModel::cycleRepeat) {
                        Icon(
                            if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                            contentDescription = Tr.t("تكرار"),
                            tint = if (state.repeatMode == Player.REPEAT_MODE_OFF)
                                MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 15, 30, 60).forEach { minutes ->
                        AssistChip(
                            onClick = { viewModel.startSleepTimer(minutes) },
                            label = {
                                Text(
                                    when {
                                        minutes == 0 -> Tr.t("إلغاء المؤقت")
                                        state.sleepMinutesLeft > 0 -> Tr.f("باقي %s د", state.sleepMinutesLeft)
                                        else -> Tr.f("نوم %s د", minutes)
                                    }
                                )
                            }
                        )
                    }
                }
            }
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                AssistChip(
                    onClick = { showCreate = true },
                    label = { Text(Tr.t("قائمة جديدة")) },
                    leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
            items(playlists.size) { index ->
                val playlist = playlists[index]
                AssistChip(
                    onClick = { viewModel.openPlaylist(playlist.id) },
                    label = { Text(playlist.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }

        if (tracks.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                    text = Tr.t("لا توجد ملفات صوتية"),
                    hint = Tr.t("نزّل ملفات صوتية أو MP3 لتظهر هنا في المشغل")
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(tracks.size) { index ->
                    val track = tracks[index]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.playFrom(tracks, index) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                track.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                FileNamer.formatBytes(track.sizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { viewModel.playFrom(tracks, index) }) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = Tr.t("تشغيل"))
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text(Tr.t("قائمة جديدة")) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    placeholder = { Text(Tr.t("اسم القائمة")) }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.createPlaylist(newName)
                    newName = ""
                    showCreate = false
                }) { Text(Tr.t("حفظ")) }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text(Tr.t("إلغاء")) } }
        )
    }

    openPlaylist?.let { playlist ->
        ModalBottomSheet(onDismissRequest = { viewModel.openPlaylist(null) }) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        playlist.name,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { viewModel.playPlaylist(playlist.id) }) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = Tr.t("تشغيل القائمة"))
                    }
                    IconButton(onClick = { showPicker = true }) {
                        Icon(Icons.Filled.Add, contentDescription = Tr.t("إضافة ملفات"))
                    }
                    IconButton(onClick = { viewModel.deletePlaylist(playlist.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = Tr.t("حذف القائمة"))
                    }
                }
                if (openTracks.isEmpty()) {
                    Text(
                        Tr.t("لا توجد عناصر في هذا القسم"),
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(380.dp)) {
                        items(openTracks.size) { index ->
                            val track = openTracks[index]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    track.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { viewModel.removeTrackFromPlaylist(track.id) }) {
                                    Icon(Icons.Filled.Close, contentDescription = Tr.t("حذف"))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPicker && openPlaylist != null) {
        ModalBottomSheet(onDismissRequest = { showPicker = false }) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    Tr.t("إضافة ملفات"),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(16.dp)
                )
                LazyColumn(modifier = Modifier.height(380.dp)) {
                    items(tracks.size) { index ->
                        val track = tracks[index]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                track.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = {
                                viewModel.addTrackToPlaylist(openPlaylist!!.id, track)
                            }) { Icon(Icons.Filled.Add, contentDescription = Tr.t("إضافة")) }
                        }
                    }
                }
            }
        }
    }
}

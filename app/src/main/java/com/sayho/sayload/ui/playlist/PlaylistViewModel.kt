package com.sayho.sayload.ui.playlist

import com.sayho.sayload.i18n.Tr
import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sayho.sayload.data.DownloadEngine
import com.sayho.sayload.data.FormatOption
import com.sayho.sayload.data.PlaylistEntry
import com.sayho.sayload.data.PlaylistInfo
import com.sayho.sayload.data.PlaylistSort
import com.sayho.sayload.data.SettingsRepository
import com.sayho.sayload.data.db.DownloadDao
import com.sayho.sayload.download.DownloadQueue
import com.sayho.sayload.download.DownloadService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject

data class PlaylistUiState(
    val loading: Boolean = false,
    val playlist: PlaylistInfo? = null,
    val error: String? = null,
    val sort: PlaylistSort = PlaylistSort.NEWEST,
    val query: String = "",
    val selected: Set<String> = emptySet(),
    val sizes: Map<String, DownloadEngine.StreamSizes> = emptyMap(),
    val sizesDone: Int = 0,
    val sizesTotal: Int = 0,
    val downloading: Boolean = false,
    val progressText: String? = null,
    val message: String? = null
) {
    fun visibleEntries(): List<PlaylistEntry> {
        val entries = playlist?.entries ?: return emptyList()
        val filtered = if (query.isBlank()) entries else entries.filter { it.title.contains(query, true) }
        return when (sort) {
            PlaylistSort.NEWEST -> filtered
            PlaylistSort.OLDEST -> filtered.reversed()
            PlaylistSort.VIEWS -> filtered.sortedByDescending { it.views }
        }
    }
}

@HiltViewModel
class PlaylistViewModel @Inject constructor(
    private val engine: DownloadEngine,
    private val queue: DownloadQueue,
    private val settingsRepository: SettingsRepository,
    private val downloadDao: DownloadDao,
    @ApplicationContext private val context: Context,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val url: String = savedStateHandle.get<String>("url") ?: ""

    private val _state = MutableStateFlow(PlaylistUiState())
    val state: StateFlow<PlaylistUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        if (url.isBlank()) {
            _state.update { it.copy(error = Tr.t("رابط غير صالح")) }
            return
        }
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val defaultSort = runCatching {
                PlaylistSort.valueOf(settingsRepository.settings.first().playlistSort)
            }.getOrDefault(PlaylistSort.NEWEST)
            val result = kotlinx.coroutines.withTimeoutOrNull(60_000) { engine.analyzePlaylist(url) }
                ?: Result.failure(IllegalStateException(Tr.t("انتهت مهلة تحميل القناة")))
            result
                .onSuccess { playlist ->
                    _state.update { it.copy(loading = false, playlist = playlist, sort = defaultSort) }
                }
                .onFailure { t ->
                    _state.update { it.copy(loading = false, error = t.message ?: Tr.t("تعذّر تحميل القائمة")) }
                }
        }
    }

    fun setSort(sort: PlaylistSort) = _state.update { it.copy(sort = sort) }
    fun setQuery(query: String) = _state.update { it.copy(query = query) }

    fun toggle(id: String) = _state.update {
        val selected = if (it.selected.contains(id)) it.selected - id else it.selected + id
        it.copy(selected = selected)
    }

    fun selectAll() = _state.update { state ->
        state.copy(selected = state.visibleEntries().map { it.id }.toSet())
    }

    fun clearSelection() = _state.update { it.copy(selected = emptySet()) }

    fun selectRange(from: Int, to: Int) = _state.update { state ->
        val entries = state.visibleEntries()
        val start = (minOf(from, to) - 1).coerceAtLeast(0)
        val end = (maxOf(from, to) - 1).coerceAtMost(entries.lastIndex)
        if (end < start || start > entries.lastIndex) state
        else state.copy(selected = entries.subList(start, end + 1).map { it.id }.toSet())
    }

    fun clearMessage() = _state.update { it.copy(message = null) }

    private var sizeJob: Job? = null

    /** Real file sizes for the selected items, one small player request each, four at a time. */
    fun loadSizes() {
        val entries = _state.value.visibleEntries().filter { _state.value.selected.contains(it.id) }
        if (entries.isEmpty()) return
        val missing = entries.filter { !_state.value.sizes.containsKey(it.id) }
        if (missing.isEmpty()) return
        sizeJob?.cancel()
        _state.update { it.copy(sizesTotal = entries.size, sizesDone = entries.size - missing.size) }
        sizeJob = viewModelScope.launch {
            val gate = Semaphore(4)
            val jobs = missing.map { entry ->
                async(Dispatchers.IO) {
                    gate.withPermit {
                        val id = engine.videoIdOf(entry.url) ?: return@withPermit null
                        val sizes = engine.streamSizes(id).getOrNull() ?: return@withPermit null
                        entry.id to sizes
                    }
                }
            }
            jobs.forEach { job ->
                val pair = job.await()
                _state.update {
                    if (pair != null) it.copy(sizes = it.sizes + pair, sizesDone = it.sizesDone + 1)
                    else it.copy(sizesDone = it.sizesDone + 1)
                }
            }
        }
    }

    fun downloadSelected(qualityLabel: String, audioOnly: Boolean, isPrivate: Boolean) {
        val entries = _state.value.visibleEntries().filter { _state.value.selected.contains(it.id) }
        if (entries.isEmpty()) {
            _state.update { it.copy(message = Tr.t("اختر فيديو واحد على الأقل")) }
            return
        }
        _state.update { it.copy(downloading = true, progressText = Tr.t("جارٍ الإضافة...")) }
        viewModelScope.launch {
            val numberFiles = settingsRepository.settings.first().numberFiles
            val format = buildFormat(qualityLabel, audioOnly)
            var added = 0
            var skipped = 0
            entries.forEachIndexed { index, entry ->
                val already = downloadDao.countByTitle(entry.title) > 0
                if (already) {
                    skipped++
                } else {
                    val title = if (numberFiles) {
                        val number = (index + 1).toString().padStart(2, '0')
                        "$number - ${entry.title}"
                    } else entry.title
                    queue.enqueueSingle(
                        url = entry.url,
                        title = title,
                        thumbnail = entry.thumbnail,
                        uploader = entry.uploader,
                        format = format,
                        isPrivate = isPrivate
                    )
                    added++
                }
                _state.update { it.copy(progressText = Tr.f("تمت إضافة %s من %s", index + 1, entries.size)) }
            }
            DownloadService.start(context)
            _state.update {
                it.copy(
                    downloading = false,
                    progressText = null,
                    message = Tr.f("أضيف %s ملف للطابور", added) + if (skipped > 0) Tr.f(" • تخطي %s محمّل مسبقاً", skipped) else ""
                )
            }
        }
    }

    private fun buildFormat(qualityLabel: String, audioOnly: Boolean): FormatOption {
        if (audioOnly) {
            return FormatOption(
                id = "audio_mp3_192",
                kind = "AUDIO",
                label = "MP3 192",
                ext = "mp3",
                bitrateKbps = 192,
                selector = "ba/b"
            )
        }
        val height = when (qualityLabel) {
            "144p" -> 144
            "240p" -> 240
            "360p" -> 360
            "480p" -> 480
            "720p" -> 720
            "1080p" -> 1080
            "1440p" -> 1440
            "2160p" -> 2160
            else -> 1080
        }
        return FormatOption(
            id = "video_$height",
            kind = "VIDEO",
            label = qualityLabel,
            ext = "mp4",
            height = height,
            selector = "bv*[height<=$height]+ba/b[height<=$height]"
        )
    }
}

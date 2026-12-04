package com.sayho.sayload.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sayho.sayload.data.DownloadEngine
import com.sayho.sayload.data.DownloadOptions
import com.sayho.sayload.data.FormatOption
import com.sayho.sayload.data.MediaInfo
import com.sayho.sayload.data.PlaylistEntry
import com.sayho.sayload.data.db.DownloadDao
import com.sayho.sayload.data.db.DownloadEntity
import com.sayho.sayload.data.db.HistoryDao
import com.sayho.sayload.data.db.SearchHistoryEntity
import com.sayho.sayload.download.DownloadQueue
import com.sayho.sayload.download.DownloadService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class HomeUiState(
    val url: String = "",
    val analyzing: Boolean = false,
    val info: MediaInfo? = null,
    val error: String? = null,
    val trending: List<PlaylistEntry> = emptyList(),
    val loadingTrending: Boolean = false,
    val message: String? = null,
    val busy: Boolean = false,
    val searchQuery: String = "",
    val searching: Boolean = false,
    val searchResults: List<PlaylistEntry> = emptyList()
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val engine: DownloadEngine,
    private val queue: DownloadQueue,
    private val historyDao: HistoryDao,
    private val downloadDao: DownloadDao,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    val recent: StateFlow<List<DownloadEntity>> = downloadDao.observeCompleted()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searches = historyDao.observeSearch()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        queue.start()
    }

    fun setUrl(value: String) = _state.update { it.copy(url = value) }

    fun pasteFromClipboard() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
        val text = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        val url = engine.extractUrl(text) ?: return
        _state.update { it.copy(url = url) }
        analyze()
    }

    fun analyze() {
        val raw = _state.value.url.trim()
        if (raw.isBlank()) return
        val url = engine.extractUrl(raw) ?: raw
        _state.update { it.copy(analyzing = true, error = null, info = null) }
        viewModelScope.launch {
            historyDao.addSearch(SearchHistoryEntity(url))
            val result = engine.analyze(url)
            result.onSuccess { info ->
                _state.update { it.copy(analyzing = false, info = info, url = url) }
            }.onFailure { t ->
                _state.update { it.copy(analyzing = false, error = t.message ?: "فشل التحليل") }
            }
        }
    }

    fun setSearchQuery(value: String) = _state.update { it.copy(searchQuery = value) }

    fun search() {
        val query = _state.value.searchQuery.trim()
        if (query.isBlank()) return
        _state.update { it.copy(searching = true, error = null, searchResults = emptyList()) }
        viewModelScope.launch {
            historyDao.addSearch(SearchHistoryEntity(query))
            engine.analyzePlaylist("ytsearch20:$query")
                .onSuccess { playlist ->
                    _state.update { it.copy(searching = false, searchResults = playlist.entries) }
                }
                .onFailure { t ->
                    _state.update { it.copy(searching = false, error = t.message ?: "تعذّر البحث") }
                }
        }
    }

    fun clearSearch() = _state.update { it.copy(searchResults = emptyList(), searchQuery = "") }

    fun removeSearch(query: String) = viewModelScope.launch { historyDao.removeSearch(query) }

    fun useClipboardUrl(url: String) {
        _state.update { it.copy(url = url) }
        analyze()
    }

    fun download(format: FormatOption, options: DownloadOptions) {
        val info = _state.value.info ?: return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            queue.enqueue(
                info = info,
                format = format,
                isPrivate = options.isPrivate,
                scheduledAt = options.scheduledAt,
                wifiOnly = options.wifiOnly,
                onlyWhileCharging = options.onlyWhileCharging
            )
            DownloadService.start(context)
            _state.update { it.copy(busy = false, message = "بدأ التحميل", info = null, url = "") }
        }
    }

    fun loadTrending() {
        if (_state.value.loadingTrending || _state.value.trending.isNotEmpty()) return
        _state.update { it.copy(loadingTrending = true) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                engine.analyzePlaylist("https://www.youtube.com/feed/trending")
            }
            result.onSuccess { playlist ->
                _state.update { it.copy(loadingTrending = false, trending = playlist.entries.take(20)) }
            }.onFailure {
                _state.update { it.copy(loadingTrending = false) }
            }
        }
    }

    fun openEntry(entry: PlaylistEntry) {
        _state.update { it.copy(url = entry.url) }
        analyze()
    }

    fun downloadTrending(entry: PlaylistEntry) {
        viewModelScope.launch {
            val info = engine.analyze(entry.url).getOrNull() ?: return@launch
            val format = info.bestVideo() ?: info.videoFormats().firstOrNull() ?: return@launch
            queue.enqueue(info, format)
            DownloadService.start(context)
            _state.update { it.copy(message = "بدأ التحميل: ${entry.title}") }
        }
    }

    fun clearMessage() = _state.update { it.copy(message = null) }

    fun dismissInfo() = _state.update { it.copy(info = null) }

    fun clearError() = _state.update { it.copy(error = null) }
}

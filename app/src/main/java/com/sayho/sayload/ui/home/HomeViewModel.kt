package com.sayho.sayload.ui.home

import com.sayho.sayload.i18n.Tr
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sayho.sayload.data.DownloadEngine
import com.sayho.sayload.data.DownloadOptions
import com.sayho.sayload.data.FormatOption
import com.sayho.sayload.data.MediaInfo
import com.sayho.sayload.data.PlaylistEntry
import com.sayho.sayload.data.db.DownloadDao
import com.sayho.sayload.data.db.BookmarkEntity
import com.sayho.sayload.data.db.BrowseHistoryEntity
import com.sayho.sayload.data.db.DownloadEntity
import com.sayho.sayload.data.db.HistoryDao
import com.sayho.sayload.data.db.SearchHistoryEntity
import com.sayho.sayload.download.DownloadQueue
import com.sayho.sayload.download.DownloadService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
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
    val searchResults: List<PlaylistEntry> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val searchSort: String = "RELEVANCE",
    val searchDuration: String = "ALL"
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val engine: DownloadEngine,
    private val queue: DownloadQueue,
    private val historyDao: HistoryDao,
    private val downloadDao: DownloadDao,
    libraryDao: com.sayho.sayload.data.db.LibraryDao,
    private val sniffer: com.sayho.sayload.browser.MediaSniffer,
    watchDao: com.sayho.sayload.data.db.WatchDao,
    settingsRepository: com.sayho.sayload.data.SettingsRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    val recent: StateFlow<List<DownloadEntity>> = downloadDao.observeCompleted()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searches = historyDao.observeSearch()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<com.sayho.sayload.data.Settings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.sayho.sayload.data.Settings())

    val musicTracks: StateFlow<List<com.sayho.sayload.data.db.LibraryItemEntity>> = libraryDao.observeAll()
        .map { list ->
            list.filter { !it.isPrivate && (it.kind == "AUDIO" || it.mimeType.startsWith("audio")) }.take(8)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentWatched: StateFlow<List<com.sayho.sayload.data.db.WatchEntity>> = watchDao.observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sniffed: StateFlow<List<com.sayho.sayload.browser.SniffedMedia>> = sniffer.items

    fun startSniffing(url: String) = sniffer.startPage(url)

    fun observeRequest(url: String, headers: Map<String, String>) = sniffer.offer(url, headers)

    fun clearSniffed() = sniffer.clear()

    fun downloadSniffed(item: com.sayho.sayload.browser.SniffedMedia) {
        if (!item.playable) {
            val key = if (item.note == "drm") "البث محمي بحماية DRM ولا يمكن تنزيله."
            else "هذا البث غير قابل للقراءة (blob) ولا يمكن تنزيله."
            _state.update { it.copy(message = Tr.t(key)) }
            return
        }
        viewModelScope.launch {
            val fallback = item.url.substringBefore('?').substringAfterLast('/').ifBlank { "stream" }
            val title = Tr.t("بث من المتصفح") + " - " + item.label + " - " + fallback.take(24)
            queue.enqueueSniffed(
                url = item.url,
                title = title,
                label = item.label,
                headers = item.headers,
                sizeBytes = item.sizeBytes
            )
            _state.update { it.copy(message = Tr.t("أضيف إلى الطابور")) }
        }
    }

    val bookmarks: StateFlow<List<BookmarkEntity>> = historyDao.observeBookmarks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val browseHistory: StateFlow<List<BrowseHistoryEntity>> = historyDao.observeBrowse()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun recordBrowse(url: String, title: String) {
        if (!url.startsWith("http")) return
        viewModelScope.launch {
            historyDao.removeBrowseByUrl(url)
            historyDao.addBrowse(BrowseHistoryEntity(url = url, title = title.ifBlank { url }))
        }
    }

    fun toggleBookmark(url: String, title: String) {
        if (!url.startsWith("http")) return
        viewModelScope.launch {
            if (historyDao.findBookmark(url) != null) historyDao.removeBookmark(url)
            else historyDao.addBookmark(BookmarkEntity(url = url, title = title.ifBlank { url }))
        }
    }

    fun removeBookmark(url: String) = viewModelScope.launch { historyDao.removeBookmark(url) }

    fun removeBrowse(url: String) = viewModelScope.launch { historyDao.removeBrowseByUrl(url) }

    fun clearBrowse() = viewModelScope.launch { historyDao.clearBrowse() }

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
                _state.update { it.copy(analyzing = false, error = t.message ?: Tr.t("فشل التحليل")) }
            }
        }
    }

    private var suggestJob: Job? = null

    fun setSearchQuery(value: String) {
        _state.update { it.copy(searchQuery = value) }
        suggestJob?.cancel()
        if (value.length < 2) {
            _state.update { it.copy(suggestions = emptyList()) }
            return
        }
        suggestJob = viewModelScope.launch {
            delay(280)
            val items = engine.suggestions(value)
            _state.update { it.copy(suggestions = items.take(8)) }
        }
    }

    fun setSearchSort(sort: String) {
        _state.update { it.copy(searchSort = sort) }
        if (_state.value.searchResults.isNotEmpty()) search()
    }

    fun setSearchDuration(duration: String) {
        _state.update { it.copy(searchDuration = duration) }
        if (_state.value.searchResults.isNotEmpty()) search()
    }

    fun search() {
        val query = _state.value.searchQuery.trim()
        if (query.isBlank()) return
        _state.update { it.copy(searching = true, error = null, searchResults = emptyList(), suggestions = emptyList()) }
        viewModelScope.launch {
            historyDao.addSearch(SearchHistoryEntity(query))
            engine.search(query, _state.value.searchSort, _state.value.searchDuration)
                .onSuccess { entries ->
                    _state.update { it.copy(searching = false, searchResults = entries) }
                }
                .onFailure { t ->
                    _state.update { it.copy(searching = false, error = t.message ?: Tr.t("تعذّر البحث")) }
                }
        }
    }

    fun loadMore() {
        val current = _state.value
        val query = current.searchQuery.trim()
        if (query.isBlank() || current.searching) return
        _state.update { it.copy(searching = true) }
        viewModelScope.launch {
            engine.search(query, current.searchSort, current.searchDuration, start = current.searchResults.size + 1)
                .onSuccess { entries ->
                    _state.update { it.copy(searching = false, searchResults = it.searchResults + entries) }
                }
                .onFailure { t ->
                    _state.update { it.copy(searching = false, message = t.message) }
                }
        }
    }

    fun clearSearch() = _state.update { it.copy(searchResults = emptyList(), searchQuery = "", suggestions = emptyList()) }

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
            _state.update { it.copy(busy = false, message = Tr.t("بدأ التحميل"), info = null, url = "") }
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
            _state.update { it.copy(message = Tr.f("بدأ التحميل: %s", entry.title)) }
        }
    }

    fun clearMessage() = _state.update { it.copy(message = null) }

    fun dismissInfo() = _state.update { it.copy(info = null) }

    fun clearError() = _state.update { it.copy(error = null) }
}

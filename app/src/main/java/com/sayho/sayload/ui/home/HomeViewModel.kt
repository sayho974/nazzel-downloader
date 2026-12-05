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
    val searchDuration: String = "ALL",
    val searchTab: String = "ALL",
    val channel: com.sayho.sayload.data.ChannelInfo? = null,
    val lists: List<PlaylistEntry> = emptyList(),
    val listsLoading: Boolean = false,
    val quickEntry: PlaylistEntry? = null,
    val quickInfo: MediaInfo? = null,
    val quickError: String? = null,
    val selected: Set<String> = emptySet(),
    val selectMode: Boolean = false,
    val channels: List<com.sayho.sayload.data.ChannelInfo> = emptyList(),
    val channelsLoading: Boolean = false
) {
    val resultsMode: Boolean get() = searching || searchResults.isNotEmpty() || error != null && searchQuery.isNotBlank()
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val engine: DownloadEngine,
    private val queue: DownloadQueue,
    private val historyDao: HistoryDao,
    private val downloadDao: DownloadDao,
    libraryDao: com.sayho.sayload.data.db.LibraryDao,
    private val sniffer: com.sayho.sayload.browser.MediaSniffer,
    watchDao: com.sayho.sayload.data.db.WatchDao,
    private val settingsRepository: com.sayho.sayload.data.SettingsRepository,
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
        _state.update {
            it.copy(
                searching = true, error = null, searchResults = emptyList(), suggestions = emptyList(),
                channel = null, lists = emptyList(), searchTab = "ALL"
            )
        }
        viewModelScope.launch {
            historyDao.addSearch(SearchHistoryEntity(query))
            val started = System.currentTimeMillis()
            engine.search(query, _state.value.searchSort, _state.value.searchDuration)
                .onSuccess { entries ->
                    val ms = System.currentTimeMillis() - started
                    // the channel comes out of the same result set now, no second engine run
                    val lead = entries.firstOrNull { it.channelUrl.isNotBlank() }
                    val channel = if (lead != null && (channelMatches(lead.channelName, query) ||
                            entries.count { it.channelUrl == lead.channelUrl } >= 2)
                    ) {
                        com.sayho.sayload.data.ChannelInfo(
                            name = lead.channelName,
                            url = lead.channelUrl,
                            thumbnail = lead.thumbnail,
                            subscribers = 0
                        )
                    } else null
                    _state.update { it.copy(searching = false, searchResults = entries, channel = channel) }
                    android.util.Log.i("SayLoad", "search ms=$ms results=${entries.size} engineRuns=${if (engine.lastSearchRequests > 0) 0 else 1} reqs=${engine.lastSearchRequests}")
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

    fun clearSearch() = _state.update {
        it.copy(
            searchResults = emptyList(), searchQuery = "", suggestions = emptyList(), error = null,
            channel = null, lists = emptyList(), searchTab = "ALL", selected = emptySet(), selectMode = false,
            channels = emptyList(), channelsLoading = false,
            url = "", info = null, quickEntry = null, quickInfo = null, quickError = null
        )
    }

    // ---- multi-select over whatever results list is showing
    fun startSelect() = _state.update { it.copy(selectMode = true) }

    fun toggleSelect(url: String) = _state.update { s ->
        val sel = if (s.selected.contains(url)) s.selected - url else s.selected + url
        s.copy(selected = sel, selectMode = true)
    }

    fun selectAllResults() = _state.update {
        it.copy(selectMode = true, selected = it.searchResults.map { e -> e.url }.toSet())
    }

    fun clearSelection() = _state.update { it.copy(selectMode = false, selected = emptySet()) }

    fun downloadSelected() {
        val chosen = _state.value.searchResults.filter { _state.value.selected.contains(it.url) }.take(40)
        if (chosen.isEmpty()) {
            _state.update { it.copy(message = Tr.t("اختر عنصراً واحداً على الأقل")) }
            return
        }
        _state.update { it.copy(busy = true, message = Tr.t("جارٍ الإضافة...")) }
        viewModelScope.launch {
            var added = 0
            chosen.forEach { entry ->
                runCatching {
                    val info = engine.analyze(entry.url).getOrNull() ?: return@runCatching
                    val format = info.bestVideo() ?: info.videoFormats().firstOrNull()
                        ?: info.bestAudio() ?: info.audioFormats().firstOrNull()
                    if (format != null) {
                        queue.enqueue(info, format)
                        added++
                    }
                }
            }
            DownloadService.start(context)
            android.util.Log.i("SayLoad", "bulk added=$added")
            _state.update {
                it.copy(
                    busy = false, selectMode = false, selected = emptySet(),
                    message = Tr.f("أضيف %s ملف للطابور", added)
                )
            }
        }
    }

    /** Stream preview: resolve a direct stream URL for a result and open the player. */
    fun previewStream(entry: PlaylistEntry) {
        _state.update { it.copy(message = Tr.t("جارٍ تجهيز المعاينة...")) }
        viewModelScope.launch {
            engine.directUrl(entry.url)
                .onSuccess { direct ->
                    val intent = android.content.Intent(context, com.sayho.sayload.ui.player.PlayerActivity::class.java)
                        .putExtra("uri", direct)
                        .putExtra("title", entry.title)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                    android.util.Log.i("SayLoad", "preview ready")
                    _state.update { it.copy(message = null) }
                }
                .onFailure { t -> _state.update { it.copy(message = t.message) } }
        }
    }

    private fun channelMatches(name: String, query: String): Boolean {
        fun norm(v: String) = v.lowercase().filter { it.isLetterOrDigit() }
        val a = norm(name)
        val b = norm(query)
        return b.length >= 3 && a.isNotEmpty() && (a.contains(b) || b.contains(a))
    }

    /** One box for both: a link is analysed, anything else is searched. */
    fun submitQuery(text: String) {
        val value = text.trim()
        if (value.isBlank()) return
        val link = engine.extractUrl(value)
        if (link != null && link == value.trimEnd('.', ',')) {
            _state.update { it.copy(url = link) }
            analyze()
        } else {
            _state.update { it.copy(searchQuery = value) }
            search()
        }
    }

    fun searchFor(query: String) {
        _state.update { it.copy(searchQuery = query) }
        search()
    }

    fun setSearchTab(tab: String) {
        _state.update { it.copy(searchTab = tab) }
        val current = _state.value
        if (tab == "CHANNELS" && current.channels.isEmpty() && !current.channelsLoading && current.searchQuery.isNotBlank()) {
            _state.update { it.copy(channelsLoading = true) }
            viewModelScope.launch {
                engine.searchChannels(current.searchQuery.trim())
                    .onSuccess { list -> _state.update { it.copy(channels = list, channelsLoading = false) } }
                    .onFailure { t -> _state.update { it.copy(channelsLoading = false, message = t.message) } }
            }
        }
        if (tab == "LISTS" && current.lists.isEmpty() && !current.listsLoading && current.searchQuery.isNotBlank()) {
            _state.update { it.copy(listsLoading = true) }
            viewModelScope.launch {
                engine.searchPlaylists(current.searchQuery.trim())
                    .onSuccess { list -> _state.update { it.copy(lists = list, listsLoading = false) } }
                    .onFailure { t -> _state.update { it.copy(listsLoading = false, message = t.message) } }
            }
        }
    }

    fun clearAllSearches() = viewModelScope.launch { historyDao.clearSearch() }

    fun openQuick(entry: PlaylistEntry) {
        _state.update { it.copy(quickEntry = entry, quickInfo = null, quickError = null) }
        viewModelScope.launch {
            engine.analyze(entry.url)
                .onSuccess { info -> _state.update { if (it.quickEntry?.url == entry.url) it.copy(quickInfo = info) else it } }
                .onFailure { t -> _state.update { if (it.quickEntry?.url == entry.url) it.copy(quickError = t.message ?: Tr.t("تعذّر جلب خيارات التحميل")) else it } }
        }
    }

    fun dismissQuick() = _state.update { it.copy(quickEntry = null, quickInfo = null, quickError = null) }

    fun quickMoreFormats() {
        val info = _state.value.quickInfo ?: return
        _state.update { it.copy(info = info, quickEntry = null, quickInfo = null, quickError = null) }
    }

    fun quickDownload(format: FormatOption) {
        val info = _state.value.quickInfo ?: return
        viewModelScope.launch {
            queue.enqueue(info = info, format = format)
            DownloadService.start(context)
            _state.update { it.copy(quickEntry = null, quickInfo = null, quickError = null, message = Tr.t("بدأ التحميل")) }
        }
    }

    fun toggleSubtitles() {
        viewModelScope.launch {
            val on = !settings.value.downloadSubtitles
            settingsRepository.setDownloadSubtitles(on)
            _state.update { it.copy(message = if (on) Tr.t("سيتم تنزيل الترجمة") else Tr.t("تم إيقاف الترجمة")) }
        }
    }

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

    /** Tapping a result opens the watch screen, the way YouTube does. */
    fun openEntry(entry: PlaylistEntry) {
        val intent = android.content.Intent(context, com.sayho.sayload.ui.watch.WatchActivity::class.java)
            .putExtra("url", entry.url)
            .putExtra("title", entry.title)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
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

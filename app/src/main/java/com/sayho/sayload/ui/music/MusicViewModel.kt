package com.sayho.sayload.ui.music

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.sayho.sayload.data.db.LibraryDao
import com.sayho.sayload.data.db.LibraryItemEntity
import com.sayho.sayload.player.PlaybackService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MusicUiState(
    val connected: Boolean = false,
    val playing: Boolean = false,
    val currentTitle: String = "",
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val queueSize: Int = 0,
    val sleepMinutesLeft: Int = 0
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class MusicViewModel @Inject constructor(
    libraryDao: LibraryDao,
    private val playlistDao: com.sayho.sayload.data.db.PlaylistDao,
    private val watchDao: com.sayho.sayload.data.db.WatchDao,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val tracks: StateFlow<List<LibraryItemEntity>> = libraryDao.observeAll()
        .map { list -> list.filter { !it.isPrivate && (it.kind == "AUDIO" || it.mimeType.startsWith("audio")) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<com.sayho.sayload.data.db.PlaylistEntity>> =
        playlistDao.observePlaylists()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val openPlaylistId = MutableStateFlow<Long?>(null)

    val openPlaylist: StateFlow<com.sayho.sayload.data.db.PlaylistEntity?> =
        kotlinx.coroutines.flow.combine(playlists, openPlaylistId) { all, id ->
            all.firstOrNull { it.id == id }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val openPlaylistTracks: StateFlow<List<com.sayho.sayload.data.db.PlaylistTrackEntity>> =
        openPlaylistId.flatMapLatest { id ->
            if (id == null) kotlinx.coroutines.flow.flowOf(emptyList())
            else playlistDao.observeTracks(id)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun openPlaylist(id: Long?) { openPlaylistId.value = id }

    fun createPlaylist(name: String) = viewModelScope.launch {
        if (name.isBlank()) return@launch
        val id = playlistDao.insertPlaylist(com.sayho.sayload.data.db.PlaylistEntity(name = name.trim()))
        openPlaylistId.value = id
    }

    fun deletePlaylist(id: Long) = viewModelScope.launch {
        playlistDao.deleteTracksOf(id)
        playlistDao.deletePlaylist(id)
        if (openPlaylistId.value == id) openPlaylistId.value = null
    }

    fun addTrackToPlaylist(playlistId: Long, track: LibraryItemEntity) = viewModelScope.launch {
        val existing = playlistDao.tracks(playlistId)
        if (existing.none { it.uri == track.uri }) {
            playlistDao.insertTrack(
                com.sayho.sayload.data.db.PlaylistTrackEntity(
                    playlistId = playlistId,
                    uri = track.uri,
                    title = track.title,
                    position = existing.size
                )
            )
        }
    }

    fun removeTrackFromPlaylist(trackId: Long) = viewModelScope.launch {
        playlistDao.deleteTrack(trackId)
    }

    fun playPlaylist(playlistId: Long) = viewModelScope.launch {
        val c = controller ?: return@launch
        val tracks = playlistDao.tracks(playlistId)
        if (tracks.isEmpty()) return@launch
        val items = tracks.map { track ->
            MediaItem.Builder()
                .setUri(track.uri)
                .setMediaId(track.uri)
                .setMediaMetadata(
                    androidx.media3.common.MediaMetadata.Builder().setTitle(track.title).build()
                )
                .build()
        }
        c.setMediaItems(items, 0, 0)
        c.prepare()
        c.play()
    }

    private val _state = MutableStateFlow(MusicUiState())
    val state: StateFlow<MusicUiState> = _state.asStateFlow()

    private var controller: MediaController? = null
    private var sleepJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            sync(player)
        }
    }

    init {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            runCatching {
                controller = future.get().also { it.addListener(listener) }
                _state.update { it.copy(connected = true) }
                sync(controller!!)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun sync(player: Player) {
        _state.update {
            it.copy(
                playing = player.isPlaying,
                currentTitle = player.currentMediaItem?.mediaMetadata?.title?.toString()
                    ?: player.currentMediaItem?.mediaId?.substringAfterLast('/') ?: "",
                positionMs = player.currentPosition.coerceAtLeast(0),
                durationMs = player.duration.coerceAtLeast(0),
                shuffle = player.shuffleModeEnabled,
                repeatMode = player.repeatMode,
                queueSize = player.mediaItemCount
            )
        }
    }

    fun playFrom(list: List<LibraryItemEntity>, startIndex: Int) {
        val c = controller ?: return
        val items = list.map { entity ->
            MediaItem.Builder()
                .setUri(entity.uri)
                .setMediaId(entity.uri)
                .setMediaMetadata(
                    androidx.media3.common.MediaMetadata.Builder()
                        .setTitle(entity.title)
                        .build()
                )
                .build()
        }
        if (items.isEmpty()) return
        val chosen = list[startIndex.coerceIn(0, list.lastIndex)]
        viewModelScope.launch {
            runCatching {
                watchDao.removeByUri(chosen.uri)
                watchDao.insert(
                    com.sayho.sayload.data.db.WatchEntity(
                        uri = chosen.uri,
                        title = chosen.title,
                        mimeType = chosen.mimeType,
                        kind = chosen.kind
                    )
                )
            }
        }
        c.setMediaItems(items, startIndex.coerceIn(0, items.lastIndex), 0)
        c.prepare()
        c.play()
    }

    fun toggle() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun next() = controller?.seekToNextMediaItem()
    fun previous() = controller?.seekToPreviousMediaItem()
    fun seekTo(ms: Long) = controller?.seekTo(ms)

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun startSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        if (minutes <= 0) {
            _state.update { it.copy(sleepMinutesLeft = 0) }
            return
        }
        sleepJob = viewModelScope.launch {
            var left = minutes
            _state.update { it.copy(sleepMinutesLeft = left) }
            while (left > 0) {
                delay(60_000)
                left -= 1
                _state.update { it.copy(sleepMinutesLeft = left) }
            }
            controller?.pause()
        }
    }

    override fun onCleared() {
        sleepJob?.cancel()
        controller?.removeListener(listener)
        controller?.release()
        controller = null
        super.onCleared()
    }
}

package com.sayho.nazzel.ui.share

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sayho.nazzel.data.DownloadEngine
import com.sayho.nazzel.data.FormatOption
import com.sayho.nazzel.data.MediaInfo
import com.sayho.nazzel.data.Settings
import com.sayho.nazzel.data.SettingsRepository
import com.sayho.nazzel.download.DownloadQueue
import com.sayho.nazzel.download.DownloadService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ShareUiState(
    val url: String? = null,
    val analyzing: Boolean = false,
    val info: MediaInfo? = null,
    val error: String? = null,
    val downloading: Boolean = false,
    val finished: Boolean = false,
    val startedTitle: String? = null
)

@HiltViewModel
class ShareViewModel @Inject constructor(
    private val engine: DownloadEngine,
    private val queue: DownloadQueue,
    private val settingsRepository: SettingsRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _state = MutableStateFlow(ShareUiState())
    val state: StateFlow<ShareUiState> = _state.asStateFlow()

    private var handled = false

    fun handleIntent(intent: Intent?) {
        if (handled || intent == null) return
        handled = true
        val text = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_SEND_MULTIPLE ->
                intent.getStringArrayListExtra(Intent.EXTRA_TEXT)?.joinToString(" ")
            else -> intent.dataString
        }
        val url = engine.extractUrl(text) ?: engine.extractUrl(intent.dataString)
        if (url == null) {
            _state.update { it.copy(error = "لم يتم العثور على رابط في النص المشارك") }
            return
        }
        _state.update { it.copy(url = url, analyzing = true) }
        viewModelScope.launch {
            queue.start()
            val settings = settingsRepository.settings.first()
            engine.analyze(url)
                .onSuccess { info ->
                    _state.update { it.copy(analyzing = false, info = info) }
                    if (settings.shareSkipSheet && !info.isPlaylist) {
                        val format = pickDefault(info, settings)
                        if (format != null) download(format, false)
                    }
                }
                .onFailure { t ->
                    _state.update { it.copy(analyzing = false, error = t.message ?: "تعذّر تحليل الرابط") }
                }
        }
    }

    private fun pickDefault(info: MediaInfo, settings: Settings): FormatOption? {
        return if (settings.shareDefaultTab == "AUDIO") {
            info.audioFormats().firstOrNull()
        } else {
            info.videoFormats().firstOrNull { it.label == settings.shareDefaultQuality }
                ?: info.videoFormats().firstOrNull()
        }
    }

    fun retry() {
        val url = _state.value.url ?: return
        _state.update { it.copy(analyzing = true, error = null) }
        viewModelScope.launch {
            engine.analyze(url)
                .onSuccess { info -> _state.update { it.copy(analyzing = false, info = info) } }
                .onFailure { t -> _state.update { it.copy(analyzing = false, error = t.message) } }
        }
    }

    fun download(format: FormatOption, isPrivate: Boolean) {
        val info = _state.value.info ?: return
        _state.update { it.copy(downloading = true) }
        viewModelScope.launch {
            queue.enqueue(info, format, isPrivate)
            DownloadService.start(context)
            _state.update { it.copy(downloading = false, finished = true, startedTitle = info.title) }
        }
    }
}

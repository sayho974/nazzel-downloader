package com.sayho.sayload.ui.share

import com.sayho.sayload.i18n.Tr
import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sayho.sayload.data.DownloadEngine
import com.sayho.sayload.data.DownloadOptions
import com.sayho.sayload.data.FormatOption
import com.sayho.sayload.data.MediaInfo
import com.sayho.sayload.data.Settings
import com.sayho.sayload.data.SettingsRepository
import com.sayho.sayload.download.DownloadQueue
import com.sayho.sayload.download.DownloadService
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
            _state.update { it.copy(error = Tr.t("لم يتم العثور على رابط في النص المشارك")) }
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
                        if (format != null) download(format, DownloadOptions())
                    }
                }
                .onFailure { t ->
                    _state.update { it.copy(analyzing = false, error = t.message ?: Tr.t("تعذّر تحليل الرابط")) }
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

    fun download(format: FormatOption, options: DownloadOptions) {
        val info = _state.value.info ?: return
        _state.update { it.copy(downloading = true) }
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
            _state.update { it.copy(downloading = false, finished = true, startedTitle = info.title) }
        }
    }
}

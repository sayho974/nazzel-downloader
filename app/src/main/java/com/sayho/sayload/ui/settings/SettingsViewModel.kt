package com.sayho.sayload.ui.settings

import com.sayho.sayload.i18n.Tr
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sayho.sayload.data.DownloadEngine
import com.sayho.sayload.data.Settings
import com.sayho.sayload.data.SettingsRepository
import com.sayho.sayload.data.ThemeMode
import com.sayho.sayload.data.db.DownloadDao
import com.sayho.sayload.data.db.HistoryDao
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val engine: DownloadEngine,
    private val historyDao: HistoryDao,
    private val downloadDao: DownloadDao,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val settings: StateFlow<Settings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, Settings())

    private val _engineVersion = MutableStateFlow<String?>(null)
    val engineVersion: StateFlow<String?> = _engineVersion.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _working = MutableStateFlow(false)
    val working: StateFlow<Boolean> = _working.asStateFlow()

    init {
        viewModelScope.launch {
            _engineVersion.value = withContext(Dispatchers.IO) { engine.engineVersion() }
        }
    }

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { repository.setTheme(mode) }
    fun setVideoQuality(value: String) = viewModelScope.launch { repository.setDefaultVideoQuality(value) }
    fun setAudioFormat(value: String) = viewModelScope.launch { repository.setDefaultAudio(value) }
    fun setAudioBitrate(value: String) = viewModelScope.launch { repository.setDefaultAudioBitrate(value) }
    fun setConcurrencyWifi(value: Int) = viewModelScope.launch { repository.setConcurrencyWifi(value) }
    fun setConcurrencyMobile(value: Int) = viewModelScope.launch { repository.setConcurrencyMobile(value) }
    fun setAllowMobileData(value: Boolean) = viewModelScope.launch { repository.setAllowMobileData(value) }
    fun setWifiOnly(value: Boolean) = viewModelScope.launch { repository.setWifiOnly(value) }
    fun setSpeedLimit(value: Int) = viewModelScope.launch { repository.setSpeedLimit(value) }
    fun setBigFileWarn(value: Int) = viewModelScope.launch { repository.setBigFileWarn(value) }
    fun setPlaylistSort(value: String) = viewModelScope.launch { repository.setPlaylistSort(value) }
    fun setNumberFiles(value: Boolean) = viewModelScope.launch { repository.setNumberFiles(value) }
    fun setShareTab(value: String) = viewModelScope.launch { repository.setShareDefaultTab(value) }
    fun setShareQuality(value: String) = viewModelScope.launch { repository.setShareDefaultQuality(value) }
    fun setShareSkip(value: Boolean) = viewModelScope.launch { repository.setShareSkipSheet(value) }
    fun setSaveFolder(value: String) = viewModelScope.launch { repository.setSaveFolder(value) }
    fun setSubtitles(value: Boolean) = viewModelScope.launch { repository.setDownloadSubtitles(value) }
    fun setSubtitleLang(value: String) = viewModelScope.launch { repository.setSubtitleLang(value) }
    fun setAutoUpdate(value: Boolean) = viewModelScope.launch { repository.setAutoUpdateEngine(value) }
    fun setVideoContainer(value: String) = viewModelScope.launch { repository.setVideoContainer(value) }
    fun setInstagramNaming(value: String) = viewModelScope.launch { repository.setInstagramNaming(value) }

    fun setBiometricUnlock(value: Boolean) = viewModelScope.launch { repository.setBiometricUnlock(value) }
    fun setAutoLockOnLeave(value: Boolean) = viewModelScope.launch { repository.setAutoLockOnLeave(value) }
    fun setLanguage(value: String) = viewModelScope.launch { repository.setLanguage(value) }
    fun setShowSearch(value: Boolean) = viewModelScope.launch { repository.setShowSearch(value) }
    fun setShowPlatforms(value: Boolean) = viewModelScope.launch { repository.setShowPlatforms(value) }
    fun setShowTrending(value: Boolean) = viewModelScope.launch { repository.setShowTrending(value) }
    fun setShowWatched(value: Boolean) = viewModelScope.launch { repository.setShowWatched(value) }
    fun setShowMusic(value: Boolean) = viewModelScope.launch { repository.setShowMusic(value) }
    fun setShowRecent(value: Boolean) = viewModelScope.launch { repository.setShowRecent(value) }
    fun togglePlatform(name: String) = viewModelScope.launch {
        val hidden = settings.value.hiddenPlatforms.split(",").filter { it.isNotBlank() }.toMutableList()
        if (name in hidden) hidden.remove(name) else hidden.add(name)
        repository.setHiddenPlatforms(hidden.joinToString(","))
    }

    fun movePlatform(name: String, up: Boolean) = viewModelScope.launch {
        val current = settings.value.platformOrder.split(",").filter { it.isNotBlank() }.toMutableList()
        com.sayho.sayload.ui.home.defaultPlatforms.forEach { if (it.name !in current) current.add(it.name) }
        val index = current.indexOf(name)
        if (index < 0) return@launch
        val target = if (up) index - 1 else index + 1
        if (target !in current.indices) return@launch
        val moved = current[index]
        current[index] = current[target]
        current[target] = moved
        repository.setPlatformOrder(current.joinToString(","))
    }

    fun moveHomeSection(id: String, up: Boolean) = viewModelScope.launch {
        val current = settings.value.homeOrder.split(",").filter { it.isNotBlank() }.toMutableList()
        listOf("SEARCH", "PLATFORMS", "TRENDING", "MUSIC", "WATCHED", "RECENT").forEach { if (it !in current) current.add(it) }
        val index = current.indexOf(id)
        if (index < 0) return@launch
        val target = if (up) index - 1 else index + 1
        if (target !in current.indices) return@launch
        val moved = current[index]
        current[index] = current[target]
        current[target] = moved
        repository.setHomeOrder(current.joinToString(","))
    }

    fun resetAll() = viewModelScope.launch {
        repository.resetAll()
        _message.value = Tr.t("تمت استعادة الإعدادات الافتراضية")
    }

    fun setAppLock(value: Boolean) = viewModelScope.launch {
        repository.setAppLock(value)
        if (!value) repository.setPinHash("")
    }

    fun setPin(pin: String) = viewModelScope.launch {
        repository.setPinHash(if (pin.isBlank()) "" else sha256(pin))
        _message.value = if (pin.isBlank()) Tr.t("تم إلغاء رمز القفل") else Tr.t("تم حفظ رمز القفل")
    }

    fun updateEngine() = viewModelScope.launch {
        _working.value = true
        val result = engine.updateEngine()
        _message.value = result.getOrElse { it.message ?: Tr.t("فشل تحديث المحرك") }
        _engineVersion.value = withContext(Dispatchers.IO) { engine.engineVersion() }
        _working.value = false
    }

    fun clearCacheAndHistory() = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            context.cacheDir.listFiles()?.forEach { file ->
                if (file.isDirectory && file.name.startsWith("dl_")) file.deleteRecursively()
            }
        }
        historyDao.clearSearch()
        historyDao.clearBrowse()
        downloadDao.clearCompleted()
        _message.value = Tr.t("تم مسح الكاش والسجل")
    }

    fun clearMessage() { _message.value = null }

    fun cacheSizeLabel(): String {
        val size = context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        return com.sayho.sayload.data.FileNamer.formatBytes(size)
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
}

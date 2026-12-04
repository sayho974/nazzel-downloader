package com.sayho.sayload.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode { SYSTEM, DARK, LIGHT }

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val defaultVideoQuality: String = "1080p",
    val defaultAudioFormat: String = "mp3",
    val defaultAudioBitrate: String = "192",
    val concurrencyWifi: Int = 3,
    val concurrencyMobile: Int = 1,
    val allowMobileData: Boolean = true,
    val wifiOnly: Boolean = false,
    val speedLimitKbps: Int = 0,
    val shareDefaultTab: String = "VIDEO",
    val shareDefaultQuality: String = "1080p",
    val shareSkipSheet: Boolean = false,
    val playlistSort: String = "NEWEST",
    val numberFiles: Boolean = false,
    val appLock: Boolean = false,
    val autoUpdateEngine: Boolean = false,
    val bigFileWarnMb: Int = 100,
    val saveFolder: String = "Movies/Nazzel",
    val downloadSubtitles: Boolean = false,
    val subtitleLang: String = "ar",
    val pinHash: String = "",
    val videoContainer: String = "mp4",
    val instagramNaming: String = "MEDIA_ID",
    val showTrending: Boolean = true,
    val showPlatforms: Boolean = true,
    val showRecent: Boolean = true,
    val showSearch: Boolean = true,
    val showMusic: Boolean = true,
    val showWatched: Boolean = true,
    val homeOrder: String = "SEARCH,PLATFORMS,TRENDING,MUSIC,WATCHED,RECENT",
    val language: String = "ar",
    val biometricUnlock: Boolean = true,
    val autoLockOnLeave: Boolean = true,
    val platformOrder: String = "",
    val hiddenPlatforms: String = ""
)

@Singleton
class SettingsRepository @Inject constructor(
    private val store: DataStore<Preferences>
) {
    private object Keys {
        val theme = stringPreferencesKey("theme")
        val videoQuality = stringPreferencesKey("video_quality")
        val audioFormat = stringPreferencesKey("audio_format")
        val audioBitrate = stringPreferencesKey("audio_bitrate")
        val concWifi = intPreferencesKey("conc_wifi")
        val concMobile = intPreferencesKey("conc_mobile")
        val allowMobile = booleanPreferencesKey("allow_mobile")
        val wifiOnly = booleanPreferencesKey("wifi_only")
        val speedLimit = intPreferencesKey("speed_limit")
        val shareTab = stringPreferencesKey("share_tab")
        val shareQuality = stringPreferencesKey("share_quality")
        val shareSkip = booleanPreferencesKey("share_skip")
        val playlistSort = stringPreferencesKey("playlist_sort")
        val numberFiles = booleanPreferencesKey("number_files")
        val appLock = booleanPreferencesKey("app_lock")
        val autoUpdate = booleanPreferencesKey("auto_update_engine")
        val bigFileWarn = intPreferencesKey("big_file_warn")
        val saveFolder = stringPreferencesKey("save_folder")
        val downloadSubs = booleanPreferencesKey("download_subs")
        val subtitleLang = stringPreferencesKey("subtitle_lang")
        val pinHash = stringPreferencesKey("pin_hash")
        val videoContainer = stringPreferencesKey("video_container")
        val instagramNaming = stringPreferencesKey("instagram_naming")
        val showTrending = booleanPreferencesKey("show_trending")
        val showPlatforms = booleanPreferencesKey("show_platforms")
        val showRecent = booleanPreferencesKey("show_recent")
        val showSearch = booleanPreferencesKey("show_search")
        val showMusic = booleanPreferencesKey("show_music")
        val showWatched = booleanPreferencesKey("show_watched")
        val homeOrder = stringPreferencesKey("home_order")
        val language = stringPreferencesKey("language")
        val biometricUnlock = booleanPreferencesKey("biometric_unlock")
        val autoLockOnLeave = booleanPreferencesKey("auto_lock_leave")
        val platformOrder = stringPreferencesKey("platform_order")
        val hiddenPlatforms = stringPreferencesKey("hidden_platforms")
    }

    val settings: Flow<Settings> = store.data.map { p ->
        Settings(
            theme = runCatching { ThemeMode.valueOf(p[Keys.theme] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
            defaultVideoQuality = p[Keys.videoQuality] ?: "1080p",
            defaultAudioFormat = p[Keys.audioFormat] ?: "mp3",
            defaultAudioBitrate = p[Keys.audioBitrate] ?: "192",
            concurrencyWifi = p[Keys.concWifi] ?: 3,
            concurrencyMobile = p[Keys.concMobile] ?: 1,
            allowMobileData = p[Keys.allowMobile] ?: true,
            wifiOnly = p[Keys.wifiOnly] ?: false,
            speedLimitKbps = p[Keys.speedLimit] ?: 0,
            shareDefaultTab = p[Keys.shareTab] ?: "VIDEO",
            shareDefaultQuality = p[Keys.shareQuality] ?: "1080p",
            shareSkipSheet = p[Keys.shareSkip] ?: false,
            playlistSort = p[Keys.playlistSort] ?: "NEWEST",
            numberFiles = p[Keys.numberFiles] ?: false,
            appLock = p[Keys.appLock] ?: false,
            autoUpdateEngine = p[Keys.autoUpdate] ?: false,
            bigFileWarnMb = p[Keys.bigFileWarn] ?: 100,
            saveFolder = p[Keys.saveFolder] ?: "Movies/Nazzel",
            downloadSubtitles = p[Keys.downloadSubs] ?: false,
            subtitleLang = p[Keys.subtitleLang] ?: "ar",
            pinHash = p[Keys.pinHash] ?: "",
            videoContainer = p[Keys.videoContainer] ?: "mp4",
            instagramNaming = p[Keys.instagramNaming] ?: "MEDIA_ID",
            showTrending = p[Keys.showTrending] ?: true,
            showPlatforms = p[Keys.showPlatforms] ?: true,
            showRecent = p[Keys.showRecent] ?: true,
            showSearch = p[Keys.showSearch] ?: true,
            showMusic = p[Keys.showMusic] ?: true,
            showWatched = p[Keys.showWatched] ?: true,
            homeOrder = p[Keys.homeOrder] ?: "SEARCH,PLATFORMS,TRENDING,MUSIC,WATCHED,RECENT",
            language = p[Keys.language] ?: "ar",
            biometricUnlock = p[Keys.biometricUnlock] ?: true,
            autoLockOnLeave = p[Keys.autoLockOnLeave] ?: true,
            platformOrder = p[Keys.platformOrder] ?: "",
            hiddenPlatforms = p[Keys.hiddenPlatforms] ?: ""
        )
    }

    suspend fun setTheme(mode: ThemeMode) = store.edit { it[Keys.theme] = mode.name }
    suspend fun setDefaultVideoQuality(q: String) = store.edit { it[Keys.videoQuality] = q }
    suspend fun setDefaultAudio(format: String) = store.edit { it[Keys.audioFormat] = format }
    suspend fun setDefaultAudioBitrate(b: String) = store.edit { it[Keys.audioBitrate] = b }
    suspend fun setConcurrencyWifi(n: Int) = store.edit { it[Keys.concWifi] = n.coerceIn(1, 10) }
    suspend fun setConcurrencyMobile(n: Int) = store.edit { it[Keys.concMobile] = n.coerceIn(1, 10) }
    suspend fun setAllowMobileData(v: Boolean) = store.edit { it[Keys.allowMobile] = v }
    suspend fun setWifiOnly(v: Boolean) = store.edit { it[Keys.wifiOnly] = v }
    suspend fun setSpeedLimit(kbps: Int) = store.edit { it[Keys.speedLimit] = kbps }
    suspend fun setShareDefaultTab(tab: String) = store.edit { it[Keys.shareTab] = tab }
    suspend fun setShareDefaultQuality(q: String) = store.edit { it[Keys.shareQuality] = q }
    suspend fun setShareSkipSheet(v: Boolean) = store.edit { it[Keys.shareSkip] = v }
    suspend fun setPlaylistSort(sort: String) = store.edit { it[Keys.playlistSort] = sort }
    suspend fun setNumberFiles(v: Boolean) = store.edit { it[Keys.numberFiles] = v }
    suspend fun setAppLock(v: Boolean) = store.edit { it[Keys.appLock] = v }
    suspend fun setAutoUpdateEngine(v: Boolean) = store.edit { it[Keys.autoUpdate] = v }
    suspend fun setBigFileWarn(mb: Int) = store.edit { it[Keys.bigFileWarn] = mb }
    suspend fun setSaveFolder(f: String) = store.edit { it[Keys.saveFolder] = f }
    suspend fun setDownloadSubtitles(v: Boolean) = store.edit { it[Keys.downloadSubs] = v }
    suspend fun setSubtitleLang(v: String) = store.edit { it[Keys.subtitleLang] = v }
    suspend fun setPinHash(v: String) = store.edit { it[Keys.pinHash] = v }
    suspend fun setVideoContainer(v: String) = store.edit { it[Keys.videoContainer] = v }
    suspend fun setInstagramNaming(v: String) = store.edit { it[Keys.instagramNaming] = v }
    suspend fun setShowTrending(v: Boolean) = store.edit { it[Keys.showTrending] = v }
    suspend fun setShowPlatforms(v: Boolean) = store.edit { it[Keys.showPlatforms] = v }
    suspend fun setShowRecent(v: Boolean) = store.edit { it[Keys.showRecent] = v }
    suspend fun setShowSearch(v: Boolean) = store.edit { it[Keys.showSearch] = v }
    suspend fun setShowMusic(v: Boolean) = store.edit { it[Keys.showMusic] = v }
    suspend fun setShowWatched(v: Boolean) = store.edit { it[Keys.showWatched] = v }
    suspend fun setHomeOrder(v: String) = store.edit { it[Keys.homeOrder] = v }
    suspend fun setLanguage(v: String) = store.edit { it[Keys.language] = v }
    suspend fun setBiometricUnlock(v: Boolean) = store.edit { it[Keys.biometricUnlock] = v }
    suspend fun setAutoLockOnLeave(v: Boolean) = store.edit { it[Keys.autoLockOnLeave] = v }
    suspend fun setPlatformOrder(v: String) = store.edit { it[Keys.platformOrder] = v }
    suspend fun setHiddenPlatforms(v: String) = store.edit { it[Keys.hiddenPlatforms] = v }

    /** Restores every preference to its default value. */
    suspend fun resetAll() = store.edit { it.clear() }
}

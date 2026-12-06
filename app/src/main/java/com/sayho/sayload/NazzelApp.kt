package com.sayho.sayload

import android.app.Application
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.yausername.youtubedl_android.YoutubeDL
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class NazzelApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var engine: com.sayho.sayload.data.DownloadEngine

    @Inject
    lateinit var settingsRepository: com.sayho.sayload.data.SettingsRepository

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        com.sayho.sayload.data.CrashReporter.install(this)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { com.sayho.sayload.data.UpdateChecker.check(this@NazzelApp) }
        }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { com.sayho.sayload.data.CrashReporter.checkPreviousExit(this@NazzelApp) }
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            settingsRepository.settings.collect { settings ->
                com.sayho.sayload.i18n.Tr.lang = settings.language
            }
        }
        // The download engine (yt-dlp + FFmpeg) is initialised lazily in the background so the
        // first screen and the share sheet stay fast.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            com.sayho.sayload.data.EngineLog.init(this@NazzelApp)
            com.sayho.sayload.data.EngineLog.add("app", "started")
            try {
                engine.ensureInitialized()
                Log.i(TAG, "engine ready")
            } catch (t: Throwable) {
                Log.e(TAG, "engine init failed", t)
            }
            engine.refreshIfStale()
            runCatching { engine.engineVersion() } // warm the Python runtime so the first download starts fast
        }
    }

    companion object {
        const val TAG = "Nazzel"
    }
}

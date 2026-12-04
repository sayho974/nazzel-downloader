package com.sayho.nazzel

import android.app.Application
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class NazzelApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // The download engine (yt-dlp + FFmpeg) is initialised lazily in the background so the
        // first screen and the share sheet stay fast.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                YoutubeDL.getInstance().init(this@NazzelApp)
                Log.i(TAG, "engine ready: ${YoutubeDL.getInstance().version(this@NazzelApp)}")
            } catch (t: Throwable) {
                Log.e(TAG, "engine init failed", t)
            }
        }
    }

    companion object {
        const val TAG = "Nazzel"
    }
}

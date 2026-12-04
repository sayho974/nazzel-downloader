package com.sayho.nazzel.download

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Downloads are resumed by WorkManager once the network is back.
    }
}

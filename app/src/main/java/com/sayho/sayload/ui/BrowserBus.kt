package com.sayho.sayload.ui

import kotlinx.coroutines.flow.MutableStateFlow

/** Lets the home screen hand a URL to the in-app browser tab. */
object BrowserBus {
    val pendingUrl = MutableStateFlow<String?>(null)

    fun open(url: String) {
        pendingUrl.value = url
    }

    fun consume(): String? {
        val value = pendingUrl.value
        pendingUrl.value = null
        return value
    }
}

package com.sayho.sayload.ui.home

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * A tiny bus so the bottom Home tab can ask the Home screen to reset itself
 * (clear the query, the results and any open sheet) even when it is already showing.
 */
object HomeBus {
    val reset = MutableStateFlow(0)

    fun requestReset() {
        reset.value = reset.value + 1
    }
}

package com.sayho.sayload.ui.log

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sayho.sayload.data.DownloadEngine
import com.sayho.sayload.data.EngineLog
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class LogViewModel @Inject constructor(
    private val engine: DownloadEngine
) : ViewModel() {

    private val _text = MutableStateFlow("loading...")
    val text: StateFlow<String> = _text.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _text.value = withContext(Dispatchers.IO) { engine.report() }
        }
    }

    fun test() {
        viewModelScope.launch {
            _busy.value = true
            withContext(Dispatchers.IO) { engine.selfTest() }
            _busy.value = false
            refresh()
        }
    }

    fun update() {
        viewModelScope.launch {
            _busy.value = true
            engine.refreshIfStale(force = true)
            _busy.value = false
            refresh()
        }
    }

    fun clear() {
        EngineLog.clear()
        refresh()
    }
}

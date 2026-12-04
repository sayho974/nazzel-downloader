package com.sayho.sayload.ui.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sayho.sayload.data.db.DownloadDao
import com.sayho.sayload.data.db.DownloadEntity
import com.sayho.sayload.data.db.DownloadStatus
import com.sayho.sayload.download.DownloadQueue
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    private val queue: DownloadQueue,
    downloadDao: DownloadDao
) : ViewModel() {

    val active: StateFlow<List<DownloadEntity>> = queue.activeTasks
    val completed: StateFlow<List<DownloadEntity>> = downloadDao.observeCompleted()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        queue.start()
    }

    fun pause(id: Long) = queue.pause(id)
    fun resume(id: Long) = queue.resume(id)
    fun cancel(id: Long) = queue.cancel(id)
    fun retry(id: Long) = queue.retry(id)
    fun move(id: Long, up: Boolean) = queue.move(id, up)
    fun pauseAll() = queue.pauseAll()
    fun resumeAll() = queue.resumeAll()
    fun cancelAll() = queue.cancelAll()
    fun clearCompleted() = queue.clearCompleted()

    fun filter(list: List<DownloadEntity>, tab: Int): List<DownloadEntity> = when (tab) {
        0 -> list.filter {
            it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.WAITING_NETWORK
        }
        1 -> list.filter { it.status == DownloadStatus.DONE }
        2 -> list.filter { it.status == DownloadStatus.FAILED }
        else -> list.filter { it.status == DownloadStatus.SCHEDULED }
    }
}

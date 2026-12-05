package com.sayho.sayload.download

import com.sayho.sayload.i18n.Tr
import android.content.Context
import android.util.Log
import com.sayho.sayload.data.DownloadEngine
import com.sayho.sayload.data.InstagramNaming
import com.sayho.sayload.data.FormatOption
import com.sayho.sayload.data.LibraryRepository
import com.sayho.sayload.data.MediaInfo
import com.sayho.sayload.data.NetType
import com.sayho.sayload.data.NetworkMonitor
import com.sayho.sayload.data.Settings
import com.sayho.sayload.data.SettingsRepository
import com.sayho.sayload.data.db.DownloadDao
import com.sayho.sayload.data.db.DownloadEntity
import com.sayho.sayload.data.db.DownloadStatus
import com.yausername.youtubedl_android.YoutubeDL
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the download queue: per-network concurrency limits, pause/resume/cancel, retries,
 * duplicate detection, free-space checks and moving finished files into the library.
 */
@Singleton
class DownloadQueue @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: DownloadDao,
    private val engine: DownloadEngine,
    private val settingsRepository: SettingsRepository,
    private val network: NetworkMonitor,
    private val library: LibraryRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val jobs = mutableMapOf<Long, Job>()
    private val processIds = mutableMapOf<Long, String>()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private val _runningCount = MutableStateFlow(0)
    val runningCount: StateFlow<Int> = _runningCount

    private var currentSettings = Settings()
    private var started = false

    val activeTasks: StateFlow<List<DownloadEntity>> = dao.observeActive()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val completedTasks: StateFlow<List<DownloadEntity>> = dao.observeCompleted()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Puts anything that was left RUNNING by a killed process back in the queue. */
    fun resumeStalled() {
        scope.launch {
            dao.activeTasks().forEach { task ->
                if (task.status == DownloadStatus.RUNNING && !jobs.containsKey(task.id)) {
                    dao.setStatus(task.id, DownloadStatus.QUEUED)
                }
            }
            pump()
        }
    }

    fun start() {
        if (started) return
        started = true
        network.start()
        scope.launch {
            settingsRepository.settings.collect {
                currentSettings = it
                pump()
            }
        }
        scope.launch {
            network.state.collect { pump() }
        }
        // Anything that was mid-flight when the process died goes back to the queue.
        scope.launch {
            dao.activeTasks().forEach { task ->
                if (task.status == DownloadStatus.RUNNING) dao.setStatus(task.id, DownloadStatus.QUEUED)
            }
            pump()
        }
        // scheduled downloads
        scope.launch {
            while (true) {
                delay(30_000)
                val now = System.currentTimeMillis()
                dao.activeTasks().filter { it.scheduledAt != null && it.scheduledAt > 0 }.forEach { task ->
                    if ((task.scheduledAt ?: 0) <= now && task.status == DownloadStatus.SCHEDULED) {
                        dao.setStatus(task.id, DownloadStatus.QUEUED)
                        pump()
                    }
                }
            }
        }
    }

    // --------------------------------------------------------------- enqueue

    suspend fun enqueue(
        info: MediaInfo,
        format: FormatOption,
        isPrivate: Boolean = false,
        playlistId: String? = null,
        playlistTitle: String? = null,
        position: Int = 0,
        scheduledAt: Long? = null,
        wifiOnly: Boolean = false,
        onlyWhileCharging: Boolean = false
    ): Long {
        val fileName = InstagramNaming.fileName(info, currentSettings.instagramNaming != "TITLE")
        val duplicate = dao.countByTitle(fileName)
        val entity = DownloadEntity(
            url = info.webpageUrl.ifBlank { info.url },
            title = fileName,
            thumbnail = info.thumbnail,
            uploader = info.uploader,
            kind = format.kind,
            qualityLabel = format.label,
            formatSelector = format.selector,
            audioFormat = if (format.kind == "AUDIO") format.ext else null,
            ext = format.ext,
            status = if (scheduledAt != null && scheduledAt > System.currentTimeMillis()) DownloadStatus.SCHEDULED else DownloadStatus.QUEUED,
            totalBytes = format.sizeBytes,
            playlistId = playlistId,
            playlistTitle = playlistTitle,
            position = position,
            isPrivate = isPrivate,
            scheduledAt = scheduledAt,
            wifiOnly = wifiOnly,
            onlyWhileCharging = onlyWhileCharging
        )
        val id = dao.insert(entity)
        if (duplicate > 0) _messages.tryEmit(Tr.f("الملف \"%s\" محمّل بالفعل في المكتبة", info.title))
        pump()
        return id
    }

    suspend fun enqueueSingle(
        url: String,
        title: String,
        thumbnail: String?,
        uploader: String?,
        format: FormatOption,
        isPrivate: Boolean = false
    ): Long {
        val entity = DownloadEntity(
            url = url,
            title = title,
            thumbnail = thumbnail,
            uploader = uploader,
            kind = format.kind,
            qualityLabel = format.label,
            formatSelector = format.selector,
            audioFormat = if (format.kind == "AUDIO") format.ext else null,
            ext = format.ext,
            totalBytes = format.sizeBytes,
            isPrivate = isPrivate
        )
        val id = dao.insert(entity)
        pump()
        return id
    }

    /** Queues a stream that the in-app browser sniffed from the page itself. */
    suspend fun enqueueSniffed(
        url: String,
        title: String,
        label: String,
        headers: Map<String, String>,
        sizeBytes: Long = 0,
        isPrivate: Boolean = false
    ): Long {
        val encoded = headers.entries.joinToString("\n") { "${it.key}: ${it.value}" }
        val entity = DownloadEntity(
            url = url,
            title = title,
            kind = "VIDEO",
            qualityLabel = label,
            formatSelector = "b",
            ext = "mp4",
            totalBytes = sizeBytes,
            isPrivate = isPrivate,
            headers = encoded.ifBlank { null }
        )
        val id = dao.insert(entity)
        pump()
        return id
    }

    private fun parseHeaders(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.lineSequence()
            .mapNotNull { line ->
                val index = line.indexOf(':')
                if (index <= 0) null
                else line.substring(0, index).trim() to line.substring(index + 1).trim()
            }
            .toMap()
    }

    // --------------------------------------------------------------- controls

    fun pause(id: Long) {
        scope.launch {
            dao.setStatus(id, DownloadStatus.PAUSED)
            processIds[id]?.let { engine.cancel(it) }
            jobs.remove(id)?.cancel()
            updateRunning()
        }
    }

    fun resume(id: Long) {
        scope.launch {
            dao.setStatus(id, DownloadStatus.QUEUED)
            pump()
        }
    }

    fun cancel(id: Long) {
        scope.launch {
            processIds[id]?.let { engine.cancel(it) }
            jobs.remove(id)?.cancel()
            dao.delete(id)
            File(context.cacheDir, "dl_$id").deleteRecursively()
            updateRunning()
            pump()
        }
    }

    fun retry(id: Long) {
        scope.launch {
            dao.setStatus(id, DownloadStatus.QUEUED, null)
            pump()
        }
    }

    fun clearCompleted() {
        scope.launch { dao.clearCompleted() }
    }

    fun pauseAll() {
        scope.launch {
            dao.activeTasks().filter { it.status == DownloadStatus.RUNNING }.forEach { task ->
                dao.setStatus(task.id, DownloadStatus.PAUSED)
                processIds[task.id]?.let { engine.cancel(it) }
                jobs.remove(task.id)?.cancel()
            }
            updateRunning()
        }
    }

    fun resumeAll() {
        scope.launch {
            dao.activeTasks().filter { it.status == DownloadStatus.PAUSED }.forEach {
                dao.setStatus(it.id, DownloadStatus.QUEUED)
            }
            pump()
        }
    }

    fun cancelAll() {
        scope.launch {
            dao.activeTasks().forEach { task ->
                processIds[task.id]?.let { engine.cancel(it) }
                jobs.remove(task.id)?.cancel()
                dao.delete(task.id)
                File(context.cacheDir, "dl_${task.id}").deleteRecursively()
            }
            updateRunning()
        }
    }

    fun move(id: Long, up: Boolean) {
        scope.launch {
            val list = dao.activeTasks().sortedWith(compareBy({ it.position }, { it.createdAt }))
            val index = list.indexOfFirst { it.id == id }
            if (index < 0) return@launch
            val other = if (up) index - 1 else index + 1
            if (other !in list.indices) return@launch
            val a = list[index]
            val b = list[other]
            dao.update(a.copy(position = other))
            dao.update(b.copy(position = index))
            pump()
        }
    }

    // --------------------------------------------------------------- engine

    private fun updateRunning() {
        _runningCount.value = jobs.size
    }

    private suspend fun pump() {
        val net = network.readCurrent()
        val allowed = when {
            net == NetType.NONE -> false
            currentSettings.wifiOnly && net != NetType.WIFI -> false
            net == NetType.MOBILE && !currentSettings.allowMobileData -> false
            else -> true
        }
        if (!allowed) {
            jobs.keys.toList().forEach { id ->
                dao.setStatus(id, DownloadStatus.WAITING_NETWORK)
                processIds[id]?.let { engine.cancel(it) }
                jobs.remove(id)?.cancel()
            }
            updateRunning()
            return
        }

        val limit = if (net == NetType.WIFI) currentSettings.concurrencyWifi else currentSettings.concurrencyMobile
        val running = jobs.size

        if (running > limit) {
            jobs.keys.toList().take(running - limit).forEach { id ->
                dao.setStatus(id, DownloadStatus.PAUSED)
                processIds[id]?.let { engine.cancel(it) }
                jobs.remove(id)?.cancel()
            }
            updateRunning()
        }

        val free = limit - jobs.size
        if (free <= 0) return

        val candidates = dao.activeTasks()
            .filter { (it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.WAITING_NETWORK) && !jobs.containsKey(it.id) }
            .filter { !it.wifiOnly || net == NetType.WIFI }
            .sortedWith(compareBy({ it.position }, { it.createdAt }))
            .take(free)

        candidates.forEach { task ->
            if (network.isOnline()) {
                launchTask(task)
            } else {
                dao.setStatus(task.id, DownloadStatus.WAITING_NETWORK)
            }
        }
        updateRunning()
    }

    private fun launchTask(task: DownloadEntity) {
        val job = scope.launch { runTask(task) }
        jobs[task.id] = job
        updateRunning()
    }

    private suspend fun runTask(task: DownloadEntity) {
        val tempDir = File(context.cacheDir, "dl_${task.id}")
        val processId = "nazzel_${task.id}"
        processIds[task.id] = processId
        dao.setStatus(task.id, DownloadStatus.RUNNING)

        if (!hasFreeSpace(task.totalBytes)) {
            dao.update(
                task.copy(
                    status = DownloadStatus.FAILED,
                    error = Tr.t("المساحة غير كافية. حرّر مساحة ثم أعد المحاولة.")
                )
            )
            jobs.remove(task.id)
            processIds.remove(task.id)
            updateRunning()
            pump()
            return
        }

        var lastUpdate = 0L
        var lastBytes = 0L
        var lastTime = System.currentTimeMillis()

        try {
            val file = withContext(Dispatchers.IO) {
                if (task.kind == "IMAGE") {
                    Log.i("SayLoad", "image task ${task.id}")
                    return@withContext engine.downloadImage(
                        url = task.url,
                        tempDir = tempDir,
                        processId = processId,
                        headers = parseHeaders(task.headers)
                    )
                }
                engine.download(
                    url = task.url,
                    selector = task.formatSelector,
                    isAudio = task.kind == "AUDIO",
                    audioFormat = task.audioFormat,
                    audioBitrate = task.qualityLabel.filter { it.isDigit() }.takeLast(3).toIntOrNull() ?: 192,
                    speedLimitKbps = currentSettings.speedLimitKbps,
                    videoContainer = currentSettings.videoContainer,
                    subtitleLang = if (currentSettings.downloadSubtitles) currentSettings.subtitleLang else null,
                    mergeSubtitles = currentSettings.downloadSubtitles,
                    tempDir = tempDir,
                    processId = processId,
                    headers = parseHeaders(task.headers)
                ) { update ->
                    val now = System.currentTimeMillis()
                    if (now - lastUpdate < 700) return@download
                    lastUpdate = now
                    val total = task.totalBytes
                    val downloaded = if (total > 0) (total * (update.percent / 100f)).toLong() else 0L
                    val deltaBytes = (downloaded - lastBytes).coerceAtLeast(0)
                    val deltaTime = (now - lastTime).coerceAtLeast(1)
                    val speed = if (deltaBytes > 0) deltaBytes * 1000 / deltaTime else 0
                    lastBytes = downloaded
                    lastTime = now
                    scope.launch {
                        dao.setProgress(
                            id = task.id,
                            progress = (update.percent / 100f).coerceIn(0f, 0.99f),
                            downloaded = downloaded,
                            total = total,
                            speed = speed,
                            eta = update.etaSeconds
                        )
                    }
                }
            }

            val fresh = dao.find(task.id) ?: return
            if (fresh.status == DownloadStatus.PAUSED || fresh.status == DownloadStatus.WAITING_NETWORK) {
                return
            }

            val durationMs = runCatching {
                val retriever = android.media.MediaMetadataRetriever()
                retriever.setDataSource(file.absolutePath)
                retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            }.getOrDefault(0L)

            val item = library.importFile(
                tempFile = file,
                title = task.title,
                kind = task.kind,
                isPrivate = task.isPrivate,
                thumbnail = task.thumbnail,
                sourceUrl = task.url,
                durationMs = durationMs
            )
            if (item == null) {
                dao.update(task.copy(status = DownloadStatus.FAILED, error = Tr.t("تعذّر حفظ الملف في المكتبة")))
            } else {
                dao.update(
                    task.copy(
                        status = DownloadStatus.DONE,
                        progress = 1f,
                        filePath = item.uri,
                        totalBytes = if (item.sizeBytes > 0) item.sizeBytes else task.totalBytes,
                        downloadedBytes = item.sizeBytes,
                        speedBps = 0,
                        etaSeconds = 0,
                        finishedAt = System.currentTimeMillis()
                    )
                )
                _messages.tryEmit(Tr.f("تم تحميل: %s", task.title))
            }
            tempDir.deleteRecursively()
        } catch (e: YoutubeDL.CanceledException) {
            // paused or cancelled by the user / by a network change
            Log.i("Nazzel", "download ${task.id} cancelled")
        } catch (e: InterruptedException) {
            Log.i("Nazzel", "download ${task.id} interrupted")
        } catch (t: Throwable) {
            val fresh = dao.find(task.id)
            if (fresh != null && fresh.status != DownloadStatus.PAUSED && fresh.status != DownloadStatus.WAITING_NETWORK) {
                dao.update(
                    fresh.copy(
                        status = DownloadStatus.FAILED,
                        error = engine.arabicError(t),
                        speedBps = 0
                    )
                )
            }
            tempDir.deleteRecursively()
        } finally {
            jobs.remove(task.id)
            processIds.remove(task.id)
            updateRunning()
            pump()
        }
    }

    private fun hasFreeSpace(needed: Long): Boolean {
        val target = if (needed > 0) needed else 200L * 1024 * 1024
        return runCatching {
            val stat = android.os.StatFs(android.os.Environment.getExternalStorageDirectory().path)
            stat.availableBytes > target + 100L * 1024 * 1024
        }.getOrDefault(true)
    }
}

package com.sayho.sayload.ui.library

import com.sayho.sayload.i18n.Tr
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sayho.sayload.data.LibraryRepository
import com.sayho.sayload.data.Settings
import com.sayho.sayload.data.SettingsRepository
import com.sayho.sayload.data.db.LibraryItemEntity
import com.sayho.sayload.ui.player.PlayerActivity
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject

enum class LibrarySort(private val arabicLabel: String) {
    NEWEST("الأحدث"),
    OLDEST("الأقدم"),
    NAME("الاسم"),
    SIZE("الحجم");

    val label: String get() = Tr.t(arabicLabel)
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repo: LibraryRepository,
    private val watchDao: com.sayho.sayload.data.db.WatchDao,
    settingsRepository: SettingsRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val sort = MutableStateFlow(LibrarySort.NEWEST)
    private val kind = MutableStateFlow("ALL")
    private val unlocked = MutableStateFlow(false)

    val settings: StateFlow<Settings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, Settings())

    val queryFlow: StateFlow<String> = query
    val sortFlow: StateFlow<LibrarySort> = sort
    val kindFlow: StateFlow<String> = kind
    val unlockedFlow: StateFlow<Boolean> = unlocked

    val items: StateFlow<List<LibraryItemEntity>> = combine(
        repo.observeAll(), query, sort, kind, unlocked
    ) { all, q, s, k, isUnlocked ->
        all.asSequence()
            .filter { isUnlocked || !it.isPrivate }
            .filter { q.isBlank() || it.title.contains(q, ignoreCase = true) }
            .filter { k == "ALL" || it.kind == k }
            .toList()
            .let { list ->
                when (s) {
                    LibrarySort.NEWEST -> list.sortedByDescending { it.addedAt }
                    LibrarySort.OLDEST -> list.sortedBy { it.addedAt }
                    LibrarySort.NAME -> list.sortedBy { it.title }
                    LibrarySort.SIZE -> list.sortedByDescending { it.sizeBytes }
                }
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setQuery(value: String) { query.value = value }
    fun setSort(value: LibrarySort) { sort.value = value }
    fun setKind(value: String) { kind.value = value }
    fun lock() { unlocked.value = false }

    fun unlockWithPin(pin: String): Boolean {
        val hash = settings.value.pinHash
        if (hash.isBlank()) {
            unlocked.value = true
            return true
        }
        val ok = hash == sha256(pin)
        if (ok) unlocked.value = true
        return ok
    }

    fun unlock() { unlocked.value = true }

    fun delete(item: LibraryItemEntity) = viewModelScope.launch { repo.delete(item) }

    fun rename(item: LibraryItemEntity, newTitle: String) = viewModelScope.launch {
        if (newTitle.isNotBlank()) repo.rename(item, newTitle.trim())
    }

    fun moveToPrivate(item: LibraryItemEntity) = viewModelScope.launch { repo.moveToPrivate(item) }

    fun shareIntent(item: LibraryItemEntity): Intent {
        val uri: Uri = if (item.uri.startsWith("content://")) {
            Uri.parse(item.uri)
        } else {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(item.uri))
        }
        return Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun play(item: LibraryItemEntity) = viewModelScope.launch {
        runCatching {
            if (item.isPrivate) return@runCatching
            watchDao.removeByUri(item.uri)
            watchDao.insert(
                com.sayho.sayload.data.db.WatchEntity(
                    uri = item.uri,
                    title = item.title,
                    mimeType = item.mimeType,
                    kind = item.kind
                )
            )
        }
        val path = repo.playable(item)
        if (item.kind == "IMAGE") {
            val viewer = Intent(context, com.sayho.sayload.ui.image.ImageViewerActivity::class.java)
                .putExtra("uri", path)
                .putExtra("title", item.title)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(viewer) }
            return@launch
        }
        val intent = Intent(context, PlayerActivity::class.java)
            .putExtra("uri", path)
            .putExtra("title", item.title)
            .putExtra("mime", item.mimeType)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun share(item: LibraryItemEntity) = viewModelScope.launch {
        val path = repo.playable(item)
        val resolved = if (item.uri == path) item else item.copy(uri = path)
        val intent = shareIntent(resolved).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching {
            context.startActivity(Intent.createChooser(intent, Tr.t("مشاركة")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }
}

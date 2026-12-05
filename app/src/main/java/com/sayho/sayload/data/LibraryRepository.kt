package com.sayho.sayload.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.sayho.sayload.data.db.LibraryDao
import com.sayho.sayload.data.db.LibraryItemEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val libraryDao: LibraryDao,
    private val settingsRepository: SettingsRepository,
    private val vaultCrypto: VaultCrypto
) {
    fun observeAll(): Flow<List<LibraryItemEntity>> = libraryDao.observeAll()

    suspend fun all(): List<LibraryItemEntity> = libraryDao.all()

    /**
     * Moves a finished download into the public Movies/Music collection (or the private vault)
     * and records it in the library.
     */
    suspend fun importFile(
        tempFile: File,
        title: String,
        kind: String,
        isPrivate: Boolean,
        thumbnail: String? = null,
        sourceUrl: String? = null,
        durationMs: Long = 0
    ): LibraryItemEntity? = withContext(Dispatchers.IO) {
        val safeTitle = FileNamer.sanitize(title).ifBlank { "nazzel_${System.currentTimeMillis()}" }
        val ext = tempFile.extension.ifBlank {
            when (kind) {
                "AUDIO" -> "mp3"
                "IMAGE" -> "jpg"
                else -> "mp4"
            }
        }
        val mime = mimeFor(ext, kind)

        if (isPrivate) {
            val dir = File(context.filesDir, "vault").apply { mkdirs() }
            val dest = FileNamer.uniqueFile(dir, safeTitle, "$ext.enc")
            vaultCrypto.encrypt(tempFile, dest)
            tempFile.delete()
            val item = LibraryItemEntity(
                title = safeTitle,
                uri = dest.absolutePath,
                mimeType = mime,
                kind = kind,
                sizeBytes = dest.length(),
                durationMs = durationMs,
                thumbnail = thumbnail,
                sourceUrl = sourceUrl,
                isPrivate = true
            )
            val id = libraryDao.insert(item)
            return@withContext item.copy(id = id)
        }

        val stored: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveWithMediaStore(tempFile, safeTitle, ext, mime, kind)
        } else {
            saveLegacy(tempFile, safeTitle, ext, kind)
        }
        tempFile.delete()
        if (stored == null) return@withContext null

        val item = LibraryItemEntity(
            title = safeTitle,
            uri = stored.toString(),
            mimeType = mime,
            kind = kind,
            sizeBytes = runCatching { File(tempFile.absolutePath).length() }.getOrDefault(0L),
            durationMs = durationMs,
            thumbnail = thumbnail,
            sourceUrl = sourceUrl,
            isPrivate = false
        )
        val id = libraryDao.insert(item)
        item.copy(id = id)
    }

    private fun saveWithMediaStore(file: File, title: String, ext: String, mime: String, kind: String): Uri? {
        val resolver = context.contentResolver
        val collection = when (kind) {
            "AUDIO" -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            "IMAGE" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            else -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val relative = when (kind) {
            "AUDIO" -> "${Environment.DIRECTORY_MUSIC}/Nazzel"
            "IMAGE" -> "${Environment.DIRECTORY_PICTURES}/SayLoad"
            else -> kotlinx.coroutines.runBlocking { settingsRepository.settings.firstOrNull()?.saveFolder }
                ?: "${Environment.DIRECTORY_MOVIES}/Nazzel"
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$title.$ext")
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: return null
        runCatching {
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        }.onFailure {
            resolver.delete(uri, null, null)
            return null
        }
        val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        resolver.update(uri, done, null, null)
        return uri
    }

    private fun saveLegacy(file: File, title: String, ext: String, kind: String): Uri? {
        val base = when (kind) {
            "AUDIO" -> Environment.DIRECTORY_MUSIC
            "IMAGE" -> Environment.DIRECTORY_PICTURES
            else -> Environment.DIRECTORY_MOVIES
        }
        val folder = if (kind == "IMAGE") "SayLoad" else "Nazzel"
        val dir = File(Environment.getExternalStoragePublicDirectory(base), folder).apply { mkdirs() }
        val dest = FileNamer.uniqueFile(dir, title, ext)
        return runCatching {
            file.copyTo(dest, overwrite = true)
            MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), null, null)
            Uri.fromFile(dest)
        }.getOrNull()
    }

    fun mimeFor(ext: String, kind: String): String = when (ext.lowercase()) {
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "opus" -> "audio/opus"
        "ogg" -> "audio/ogg"
        "wav" -> "audio/wav"
        "flac" -> "audio/flac"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "bmp" -> "image/bmp"
        "avif" -> "image/avif"
        else -> when (kind) {
            "AUDIO" -> "audio/*"
            "IMAGE" -> "image/*"
            else -> "video/*"
        }
    }

    suspend fun delete(item: LibraryItemEntity) = withContext(Dispatchers.IO) {
        runCatching {
            if (item.uri.startsWith("content://")) {
                context.contentResolver.delete(Uri.parse(item.uri), null, null)
            } else {
                File(item.uri).delete()
            }
        }
        libraryDao.delete(item)
    }

    suspend fun rename(item: LibraryItemEntity, newTitle: String) = withContext(Dispatchers.IO) {
        val rawExt = item.uri.substringAfterLast('.', "")
        val ext = if (rawExt == "enc") item.uri.substringBeforeLast('.').substringAfterLast('.', "") else rawExt
        val newName = when {
            item.isPrivate && ext.isNotBlank() -> "$newTitle.$ext.enc"
            ext.isBlank() -> newTitle
            else -> "$newTitle.$ext"
        }
        runCatching {
            if (item.uri.startsWith("content://")) {
                val values = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, newName) }
                context.contentResolver.update(Uri.parse(item.uri), values, null, null)
            } else {
                val old = File(item.uri)
                val dest = File(old.parentFile, newName)
                old.renameTo(dest)
            }
        }
        libraryDao.update(item.copy(title = newTitle))
    }

    suspend fun moveToPrivate(item: LibraryItemEntity): Boolean = withContext(Dispatchers.IO) {
        if (item.isPrivate) return@withContext true
        val dir = File(context.filesDir, "vault").apply { mkdirs() }
        val ext = item.uri.substringAfterLast('.', "mp4").removeSuffix(".enc")
        val dest = FileNamer.uniqueFile(dir, item.title, "$ext.enc")
        val plain = File(context.cacheDir, "vault-tmp-${System.currentTimeMillis()}.$ext")
        val ok = runCatching {
            if (item.uri.startsWith("content://")) {
                context.contentResolver.openInputStream(Uri.parse(item.uri))?.use { input ->
                    plain.outputStream().use { input.copyTo(it) }
                } ?: return@runCatching false
            } else {
                File(item.uri).copyTo(plain, overwrite = true)
            }
            vaultCrypto.encrypt(plain, dest)
            plain.delete()
            true
        }.getOrDefault(false)
        if (ok) {
            runCatching {
                if (item.uri.startsWith("content://")) context.contentResolver.delete(Uri.parse(item.uri), null, null)
                else File(item.uri).delete()
            }
            libraryDao.update(item.copy(uri = dest.absolutePath, isPrivate = true))
        }
        ok
    }

    /**
     * Returns a readable path for the player or a share intent. Private items are decrypted
     * into the app cache first; the plain copy is removed the next time this is called.
     */
    suspend fun playable(item: LibraryItemEntity): String = withContext(Dispatchers.IO) {
        if (!item.isPrivate || item.uri.startsWith("content://")) return@withContext item.uri
        val src = File(item.uri)
        if (!src.exists() || !vaultCrypto.isEncrypted(src)) return@withContext item.uri
        val dir = File(context.cacheDir, "vault-play").apply { mkdirs() }
        dir.listFiles()?.forEach { stale -> if (stale.lastModified() < System.currentTimeMillis() - 3_600_000) stale.delete() }
        val ext = src.name.substringAfterLast('.', "mp4").removeSuffix(".enc")
        val dest = File(dir, "v${item.id}_${FileNamer.sanitize(item.title)}.$ext")
        if (!dest.exists() || dest.length() == 0L) vaultCrypto.decrypt(src, dest)
        dest.absolutePath
    }

    suspend fun setPrivate(item: LibraryItemEntity, value: Boolean) = withContext(Dispatchers.IO) {
        libraryDao.update(item.copy(isPrivate = value))
    }
}

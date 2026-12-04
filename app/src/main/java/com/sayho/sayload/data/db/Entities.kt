package com.sayho.sayload.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

object DownloadStatus {
    const val QUEUED = "QUEUED"
    const val RUNNING = "RUNNING"
    const val PAUSED = "PAUSED"
    const val DONE = "DONE"
    const val FAILED = "FAILED"
    const val WAITING_NETWORK = "WAITING_NETWORK"
    const val SCHEDULED = "SCHEDULED"
}

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val thumbnail: String? = null,
    val uploader: String? = null,
    val kind: String = "VIDEO",
    val qualityLabel: String = "",
    val formatSelector: String = "bv*+ba/b",
    val audioFormat: String? = null,
    val ext: String = "mp4",
    val status: String = DownloadStatus.QUEUED,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    val speedBps: Long = 0,
    val etaSeconds: Long = 0,
    val error: String? = null,
    val filePath: String? = null,
    val tempPath: String? = null,
    val playlistId: String? = null,
    val playlistTitle: String? = null,
    val position: Int = 0,
    val isPrivate: Boolean = false,
    val subtitlesLang: String? = null,
    val mergeSubtitles: Boolean = false,
    val scheduledAt: Long? = null,
    val wifiOnly: Boolean = false,
    val onlyWhileCharging: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val finishedAt: Long? = null,
    val headers: String? = null
)

@Entity(tableName = "library")
data class LibraryItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val uri: String,
    val mimeType: String = "video/mp4",
    val kind: String = "VIDEO",
    val sizeBytes: Long = 0,
    val durationMs: Long = 0,
    val thumbnail: String? = null,
    val sourceUrl: String? = null,
    val isPrivate: Boolean = false,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val at: Long = System.currentTimeMillis()
)

@Entity(tableName = "browse_history")
data class BrowseHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String = "",
    val at: Long = System.currentTimeMillis()
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey val url: String,
    val title: String = "",
    val at: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlist_tracks")
data class PlaylistTrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    val uri: String,
    val title: String,
    val position: Int = 0,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "watch_history")
data class WatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uri: String,
    val title: String,
    val mimeType: String = "video/mp4",
    val kind: String = "VIDEO",
    val at: Long = System.currentTimeMillis()
)

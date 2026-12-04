package com.sayho.sayload.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {

    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status IN ('QUEUED','RUNNING','PAUSED','WAITING_NETWORK','FAILED','SCHEDULED') ORDER BY position ASC, createdAt ASC")
    fun observeActive(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status = 'DONE' ORDER BY finishedAt DESC")
    fun observeCompleted(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun find(id: Long): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE status IN ('QUEUED','RUNNING','PAUSED','WAITING_NETWORK')")
    suspend fun activeTasks(): List<DownloadEntity>

    @Query("SELECT * FROM downloads")
    suspend fun all(): List<DownloadEntity>

    @Query("SELECT COUNT(*) FROM downloads WHERE status = 'RUNNING'")
    suspend fun runningCount(): Int

    @Insert
    suspend fun insert(item: DownloadEntity): Long

    @Update
    suspend fun update(item: DownloadEntity)

    @Query("UPDATE downloads SET status = :status, error = :error WHERE id = :id")
    suspend fun setStatus(id: Long, status: String, error: String? = null)

    @Query("UPDATE downloads SET progress = :progress, downloadedBytes = :downloaded, totalBytes = :total, speedBps = :speed, etaSeconds = :eta WHERE id = :id")
    suspend fun setProgress(id: Long, progress: Float, downloaded: Long, total: Long, speed: Long, eta: Long)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM downloads WHERE status = 'DONE'")
    suspend fun clearCompleted()

    @Query("SELECT COUNT(*) FROM downloads WHERE title = :title AND status = 'DONE'")
    suspend fun countByTitle(title: String): Int
}

@Dao
interface LibraryDao {

    @Query("SELECT * FROM library ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<LibraryItemEntity>>

    @Query("SELECT * FROM library WHERE isPrivate = 0 ORDER BY addedAt DESC")
    fun observePublic(): Flow<List<LibraryItemEntity>>

    @Query("SELECT * FROM library ORDER BY addedAt DESC")
    suspend fun all(): List<LibraryItemEntity>

    @Insert
    suspend fun insert(item: LibraryItemEntity): Long

    @Update
    suspend fun update(item: LibraryItemEntity)

    @Delete
    suspend fun delete(item: LibraryItemEntity)

    @Query("DELETE FROM library WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface HistoryDao {

    @Query("SELECT * FROM search_history ORDER BY at DESC LIMIT 30")
    fun observeSearch(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addSearch(item: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun removeSearch(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearSearch()

    @Query("SELECT * FROM browse_history ORDER BY at DESC LIMIT 200")
    fun observeBrowse(): Flow<List<BrowseHistoryEntity>>

    @Insert
    suspend fun addBrowse(item: BrowseHistoryEntity)

    @Query("DELETE FROM browse_history")
    suspend fun clearBrowse()

    @Query("DELETE FROM browse_history WHERE url = :url")
    suspend fun removeBrowseByUrl(url: String)

    @Query("SELECT * FROM bookmarks ORDER BY at DESC")
    fun observeBookmarks(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE url = :url")
    suspend fun findBookmark(url: String): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addBookmark(item: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun removeBookmark(url: String)
}

@Dao
interface PlaylistDao {

    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC, addedAt ASC")
    fun observeTracks(playlistId: Long): Flow<List<PlaylistTrackEntity>>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC, addedAt ASC")
    suspend fun tracks(playlistId: Long): List<PlaylistTrackEntity>

    @Insert
    suspend fun insertPlaylist(item: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :id")
    suspend fun deleteTracksOf(id: Long)

    @Insert
    suspend fun insertTrack(item: PlaylistTrackEntity): Long

    @Query("DELETE FROM playlist_tracks WHERE id = :id")
    suspend fun deleteTrack(id: Long)
}

@Dao
interface WatchDao {

    @Query("SELECT * FROM watch_history ORDER BY at DESC LIMIT 30")
    fun observeRecent(): Flow<List<WatchEntity>>

    @Query("DELETE FROM watch_history WHERE uri = :uri")
    suspend fun removeByUri(uri: String)

    @Insert
    suspend fun insert(item: WatchEntity): Long

    @Query("DELETE FROM watch_history")
    suspend fun clear()
}

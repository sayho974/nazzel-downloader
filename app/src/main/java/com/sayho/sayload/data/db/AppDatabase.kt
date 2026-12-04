package com.sayho.sayload.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        DownloadEntity::class,
        LibraryItemEntity::class,
        SearchHistoryEntity::class,
        BrowseHistoryEntity::class,
        BookmarkEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        WatchEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun libraryDao(): LibraryDao
    abstract fun historyDao(): HistoryDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun watchDao(): WatchDao

    companion object {
        const val NAME = "nazzel.db"
    }
}

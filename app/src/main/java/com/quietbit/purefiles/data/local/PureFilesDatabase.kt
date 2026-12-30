package com.quietbit.purefiles.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        FavoriteFileEntity::class,
        RecentFileEntity::class,
        NetworkProfileEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class PureFilesDatabase : RoomDatabase() {
    abstract fun favoriteFileDao(): FavoriteFileDao
    abstract fun recentFileDao(): RecentFileDao
    abstract fun networkProfileDao(): NetworkProfileDao
}

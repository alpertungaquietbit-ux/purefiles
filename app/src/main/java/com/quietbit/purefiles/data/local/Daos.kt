package com.quietbit.purefiles.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteFileDao {
    @Query("SELECT * FROM favorite_files ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<FavoriteFileEntity>>

    @Query("SELECT * FROM favorite_files ORDER BY addedAt DESC")
    suspend fun getAll(): List<FavoriteFileEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_files WHERE path = :path)")
    suspend fun isFavorite(path: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FavoriteFileEntity)

    @Query("DELETE FROM favorite_files WHERE path = :path")
    suspend fun deleteByPath(path: String)
}

@Dao
interface RecentFileDao {
    @Query("SELECT * FROM recent_files ORDER BY accessedAt DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 50): List<RecentFileEntity>

    @Query("SELECT * FROM recent_files ORDER BY accessedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<RecentFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecentFileEntity)

    @Query("DELETE FROM recent_files WHERE path = :path")
    suspend fun deleteByPath(path: String)

    @Query("DELETE FROM recent_files WHERE path NOT IN (SELECT path FROM recent_files ORDER BY accessedAt DESC LIMIT 100)")
    suspend fun trimOldEntries()
}

@Dao
interface NetworkProfileDao {
    @Query("SELECT * FROM network_profiles ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<NetworkProfileEntity>>

    @Query("SELECT * FROM network_profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): NetworkProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: NetworkProfileEntity): Long

    @Query("DELETE FROM network_profiles WHERE id = :id")
    suspend fun deleteById(id: Long)
}

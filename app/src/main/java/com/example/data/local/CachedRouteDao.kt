package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CachedRouteDao {

    @Query("SELECT * FROM cached_routes ORDER BY updatedAt DESC LIMIT 120")
    fun observeAll(): Flow<List<CachedRouteEntity>>

    @Query("SELECT * FROM cached_routes WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getByKey(cacheKey: String): CachedRouteEntity?

    @Query("SELECT * FROM cached_routes ORDER BY updatedAt DESC")
    suspend fun getAll(): List<CachedRouteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: CachedRouteEntity): Long

    @Query("DELETE FROM cached_routes WHERE cacheKey = :cacheKey")
    suspend fun deleteByKey(cacheKey: String)

    @Query("SELECT * FROM cached_routes WHERE cacheKey LIKE :prefix ORDER BY updatedAt DESC")
    suspend fun getUserDrivenRoutes(prefix: String = "USER:%"): List<CachedRouteEntity>

    @Query(
        """
        DELETE FROM cached_routes
        WHERE cacheKey NOT LIKE 'USER:%'
          AND id NOT IN (
              SELECT id FROM cached_routes
              WHERE cacheKey NOT LIKE 'USER:%'
              ORDER BY updatedAt DESC
              LIMIT :keepCount
          )
        """
    )
    suspend fun trimOldest(keepCount: Int = 80)

    @Query(
        """
        DELETE FROM cached_routes
        WHERE cacheKey LIKE 'USER:%'
          AND id NOT IN (
              SELECT id FROM cached_routes
              WHERE cacheKey LIKE 'USER:%'
              ORDER BY updatedAt DESC
              LIMIT :keepCount
          )
        """
    )
    suspend fun trimUserDrivenOldest(keepCount: Int = 60)

    @Query("DELETE FROM cached_routes")
    suspend fun clearAll()
}

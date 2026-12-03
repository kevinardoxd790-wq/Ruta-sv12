package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface OfflinePlaceDao {

    @Query("SELECT COUNT(*) FROM offline_places_fts")
    suspend fun count(): Int

    @Insert
    suspend fun insertAll(places: List<OfflinePlaceFtsEntity>)

    @Query("DELETE FROM offline_places_fts")
    suspend fun clearAll()

    @Query(
        """
        SELECT * FROM offline_places_fts
        WHERE normalizedName MATCH :ftsQuery
        ORDER BY rankPriority DESC,
            ((latitude - :refLat) * (latitude - :refLat) + (longitude - :refLon) * (longitude - :refLon)) ASC
        LIMIT :limit
        """
    )
    suspend fun searchFts(
        ftsQuery: String,
        refLat: Double = 13.6929,
        refLon: Double = -89.2182,
        limit: Int = 500
    ): List<OfflinePlaceFtsEntity>
}

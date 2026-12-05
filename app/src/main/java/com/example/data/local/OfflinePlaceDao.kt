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

    @Insert
    suspend fun insertOne(place: OfflinePlaceFtsEntity)

    @Query(
        """
        SELECT COUNT(*) FROM offline_places_fts
        WHERE name = :name
          AND ABS(latitude - :lat) < 0.002
          AND ABS(longitude - :lon) < 0.002
        """
    )
    suspend fun countNearbyExact(name: String, lat: Double, lon: Double): Int

    @Query("DELETE FROM offline_places_fts")
    suspend fun clearAll()

    @Query(
        """
        SELECT * FROM offline_places_fts
        WHERE normalizedName MATCH :ftsQuery
        ORDER BY (
            ((latitude - :refLat) * (latitude - :refLat) + (longitude - :refLon) * (longitude - :refLon))
            - (rankPriority * 0.00045)
        ) ASC
        LIMIT :limit
        """
    )
    suspend fun searchFts(
        ftsQuery: String,
        refLat: Double = 13.6929,
        refLon: Double = -89.2182,
        limit: Int = 1500
    ): List<OfflinePlaceFtsEntity>
}

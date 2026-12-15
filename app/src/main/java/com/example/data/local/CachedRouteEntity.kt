package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "cached_routes",
    indices = [
        Index(value = ["cacheKey"], unique = true),
        Index(value = ["updatedAt"])
    ]
)
data class CachedRouteEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val cacheKey: String,
    val destinationLabel: String,
    val profileName: String,
    val originLatitude: Double,
    val originLongitude: Double,
    val destinationLatitude: Double,
    val destinationLongitude: Double,
    val blockedSignature: String,
    val routePointsEncoded: String,
    val offRoadTailEncoded: String,
    val offRoadTailMeters: Double,
    val totalDistanceMeters: Double,
    val totalTimeMillis: Long,
    val stepsSerialized: String,
    val updatedAt: Long = System.currentTimeMillis()
)

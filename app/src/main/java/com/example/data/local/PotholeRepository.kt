package com.example.data.local

import com.example.location.OfflineLocationTracker
import kotlinx.coroutines.flow.Flow

class PotholeRepository(private val dao: PotholeDao) {
    val allPotholes: Flow<List<PotholeEntity>> = dao.getAllPotholes()

    suspend fun getAllOnce(): List<PotholeEntity> = dao.getAllPotholesList()

    /**
     * Inserts a pothole unless one already exists within [dedupeRadiusMeters].
     * Returns true if a new pothole was inserted, false if an existing nearby marker already covered it.
     */
    suspend fun addPotholeIfNotDuplicate(
        latitude: Double,
        longitude: Double,
        streetName: String = "",
        notes: String = "",
        createdAt: Long = System.currentTimeMillis(),
        dedupeRadiusMeters: Double = 15.0
    ): Boolean {
        val existing = dao.getAllPotholesList()
        val duplicate = existing.any {
            OfflineLocationTracker.haversineMeters(
                it.latitude,
                it.longitude,
                latitude,
                longitude
            ) <= dedupeRadiusMeters
        }
        if (duplicate) return false
        dao.insertPothole(
            PotholeEntity(
                streetName = streetName.trim(),
                notes = notes.trim(),
                latitude = latitude,
                longitude = longitude,
                createdAt = createdAt
            )
        )
        return true
    }

    suspend fun deleteById(id: Int) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()
}

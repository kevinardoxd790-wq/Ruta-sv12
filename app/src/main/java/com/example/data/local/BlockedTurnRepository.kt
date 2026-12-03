package com.example.data.local

import com.example.location.OfflineLocationTracker
import kotlinx.coroutines.flow.Flow
import kotlin.math.abs

class BlockedTurnRepository(private val dao: BlockedTurnDao) {

    val confirmedBlocked: Flow<List<BlockedTurnEntity>> = dao.observeConfirmedBlocked()

    suspend fun getConfirmedBlocked(): List<BlockedTurnEntity> = dao.getConfirmedBlocked()

    suspend fun markConfirmedWrongWay(
        streetName: String,
        latitude: Double,
        longitude: Double,
        directionBearingDeg: Float,
        radiusMeters: Double = DEFAULT_BLOCK_RADIUS_METERS
    ): BlockedTurnEntity {
        val existing = findMatchingTurn(latitude, longitude, directionBearingDeg)
        val now = System.currentTimeMillis()
        if (existing != null) {
            val updated = existing.copy(
                streetName = streetName.ifBlank { existing.streetName },
                missedCount = maxOf(existing.missedCount, 2),
                isConfirmedBlocked = true,
                lastUpdatedAt = now
            )
            dao.update(updated)
            return updated
        }
        val created = BlockedTurnEntity(
            streetName = streetName,
            latitude = latitude,
            longitude = longitude,
            radiusMeters = radiusMeters,
            directionBearingDeg = directionBearingDeg,
            missedCount = 2,
            isConfirmedBlocked = true,
            lastUpdatedAt = now
        )
        val rowId = dao.insert(created).toInt()
        return created.copy(id = rowId)
    }

    /**
     * Records a silent missed-turn event when the driver kept going straight past an instructed
     * turn. On the second occurrence in the same spot & direction, auto-promotes to permanent block.
     */
    suspend fun recordAutoMissedTurn(
        streetName: String,
        latitude: Double,
        longitude: Double,
        directionBearingDeg: Float,
        radiusMeters: Double = DEFAULT_BLOCK_RADIUS_METERS
    ): BlockedTurnEntity {
        val existing = findMatchingTurn(latitude, longitude, directionBearingDeg)
        val now = System.currentTimeMillis()
        if (existing != null) {
            val nextCount = existing.missedCount + 1
            val confirmed = existing.isConfirmedBlocked || nextCount >= AUTO_CONFIRM_THRESHOLD
            val updated = existing.copy(
                streetName = streetName.ifBlank { existing.streetName },
                missedCount = nextCount,
                isConfirmedBlocked = confirmed,
                lastUpdatedAt = now
            )
            dao.update(updated)
            return updated
        }
        val created = BlockedTurnEntity(
            streetName = streetName,
            latitude = latitude,
            longitude = longitude,
            radiusMeters = radiusMeters,
            directionBearingDeg = directionBearingDeg,
            missedCount = 1,
            isConfirmedBlocked = false,
            lastUpdatedAt = now
        )
        val rowId = dao.insert(created).toInt()
        return created.copy(id = rowId)
    }

    suspend fun deleteById(id: Int) {
        dao.deleteById(id)
    }

    suspend fun clearAll() {
        dao.clearAll()
    }

    private suspend fun findMatchingTurn(
        latitude: Double,
        longitude: Double,
        directionBearingDeg: Float
    ): BlockedTurnEntity? {
        val all = dao.getAll()
        return all.firstOrNull { item ->
            val dist = OfflineLocationTracker.haversineMeters(
                latitude, longitude, item.latitude, item.longitude
            )
            if (dist > MATCH_RADIUS_METERS) return@firstOrNull false
            if (directionBearingDeg < 0f || item.directionBearingDeg < 0f) return@firstOrNull true
            val delta = shortestAngleDiff(directionBearingDeg, item.directionBearingDeg)
            abs(delta) <= 65f
        }
    }

    private fun shortestAngleDiff(a: Float, b: Float): Float {
        var diff = ((a - b + 540f) % 360f) - 180f
        if (diff < -180f) diff += 360f
        return diff
    }

    companion object {
        const val DEFAULT_BLOCK_RADIUS_METERS = 14.0
        private const val MATCH_RADIUS_METERS = 35.0
        private const val AUTO_CONFIRM_THRESHOLD = 2
    }
}

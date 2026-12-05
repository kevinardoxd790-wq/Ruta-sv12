package com.example.data.local

import com.example.location.OfflineLocationTracker
import kotlinx.coroutines.flow.Flow

class RouteHistoryRepository(private val dao: RouteHistoryDao) {

    val history: Flow<List<RouteHistoryEntity>> = dao.observeHistory()

    suspend fun recordRoute(
        originLabel: String,
        originLat: Double,
        originLon: Double,
        destinationLabel: String,
        destinationLat: Double,
        destinationLon: Double,
        profileName: String,
        distanceMeters: Double,
        durationMillis: Long,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val cleanDest = destinationLabel.trim().ifEmpty { "Destino offline" }
        val cleanOrigin = originLabel.trim().ifEmpty { "Mi GPS" }
        val latest = dao.getLatest()
        if (latest != null &&
            latest.destinationLabel.equals(cleanDest, ignoreCase = true) &&
            OfflineLocationTracker.haversineMeters(
                latest.destinationLatitude,
                latest.destinationLongitude,
                destinationLat,
                destinationLon
            ) <= 60.0 &&
            (nowMs - latest.timestamp) <= 30 * 60_000L
        ) {
            dao.update(
                latest.copy(
                    originLabel = cleanOrigin,
                    originLatitude = originLat,
                    originLongitude = originLon,
                    profileName = profileName,
                    distanceMeters = distanceMeters,
                    durationMillis = durationMillis,
                    timestamp = nowMs
                )
            )
            return
        }

        dao.insert(
            RouteHistoryEntity(
                originLabel = cleanOrigin,
                originLatitude = originLat,
                originLongitude = originLon,
                destinationLabel = cleanDest,
                destinationLatitude = destinationLat,
                destinationLongitude = destinationLon,
                profileName = profileName,
                distanceMeters = distanceMeters,
                durationMillis = durationMillis,
                timestamp = nowMs
            )
        )
    }

    suspend fun deleteById(id: Int) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()
}

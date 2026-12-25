package com.example.util

import com.example.data.local.RouteHistoryEntity
import java.util.Calendar
import java.util.Locale

data class OfflineTripSummary(
    val totalTrips: Int,
    val monthTrips: Int,
    val totalKm: Double,
    val monthKm: Double,
    val favoriteDestination: String?,
    val favoriteDestinationCount: Int,
    val totalMinutes: Long
)

object TripStatsCalculator {

    fun compute(
        history: List<RouteHistoryEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): OfflineTripSummary {
        if (history.isEmpty()) {
            return OfflineTripSummary(
                totalTrips = 0,
                monthTrips = 0,
                totalKm = 0.0,
                monthKm = 0.0,
                favoriteDestination = null,
                favoriteDestinationCount = 0,
                totalMinutes = 0L
            )
        }

        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val monthStartMillis = cal.timeInMillis

        var totalMeters = 0.0
        var monthMeters = 0.0
        var monthTrips = 0
        var totalDurationMs = 0L
        val countsByDest = LinkedHashMap<String, Pair<String, Int>>()

        for (item in history) {
            val dist = item.distanceMeters.coerceAtLeast(0.0)
            totalMeters += dist
            totalDurationMs += item.durationMillis.coerceAtLeast(0L)
            if (item.timestamp >= monthStartMillis) {
                monthTrips++
                monthMeters += dist
            }
            val rawLabel = item.destinationLabel.trim()
            if (rawLabel.isNotEmpty()) {
                val key = rawLabel.lowercase(Locale.ROOT)
                val existing = countsByDest[key]
                if (existing == null) {
                    countsByDest[key] = rawLabel to 1
                } else {
                    countsByDest[key] = existing.first to (existing.second + 1)
                }
            }
        }

        val topDest = countsByDest.values.maxByOrNull { it.second }
        return OfflineTripSummary(
            totalTrips = history.size,
            monthTrips = monthTrips,
            totalKm = totalMeters / 1000.0,
            monthKm = monthMeters / 1000.0,
            favoriteDestination = topDest?.first,
            favoriteDestinationCount = topDest?.second ?: 0,
            totalMinutes = totalDurationMs / 60_000L
        )
    }

    fun formatKm(km: Double): String {
        return if (km >= 100.0) {
            String.format(Locale.US, "%.0f km", km)
        } else {
            String.format(Locale.US, "%.1f km", km)
        }
    }
}

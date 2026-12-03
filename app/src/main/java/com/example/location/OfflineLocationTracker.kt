package com.example.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class GpsPosition(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val bearing: Float,
    val speedMps: Float,
    val provider: String,
    val timestamp: Long
)

object OfflineLocationTracker {

    private const val FRESH_GPS_WINDOW_MS = 15_000L
    private const val MAX_NETWORK_ACCURACY_METERS = 55f
    private const val MAX_SUBSEQUENT_ACCURACY_METERS = 90f

    internal fun shouldAcceptLocationFix(
        provider: String?,
        accuracyMeters: Float,
        nowElapsedMs: Long,
        lastGpsFixElapsedMs: Long,
        hasAnyFix: Boolean
    ): Boolean {
        if (hasAnyFix && accuracyMeters > MAX_SUBSEQUENT_ACCURACY_METERS) {
            return false
        }
        val isGps = provider == LocationManager.GPS_PROVIDER
        if (!isGps) {
            val gpsIsFresh = lastGpsFixElapsedMs > 0L && (nowElapsedMs - lastGpsFixElapsedMs) <= FRESH_GPS_WINDOW_MS
            if (gpsIsFresh) return false
            if (hasAnyFix && accuracyMeters > MAX_NETWORK_ACCURACY_METERS) return false
        }
        return true
    }

    @SuppressLint("MissingPermission")
    fun observeLocation(context: Context): Flow<GpsPosition?> = callbackFlow {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

        // Emit best known last location immediately if available, preferring recent real GPS
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        val candidates = providers.mapNotNull { provider ->
            runCatching {
                if (locationManager.isProviderEnabled(provider)) {
                    locationManager.getLastKnownLocation(provider)
                } else {
                    null
                }
            }.getOrNull()
        }
        val nowWallMs = System.currentTimeMillis()
        val recentGps = candidates.firstOrNull {
            it.provider == LocationManager.GPS_PROVIDER && (nowWallMs - it.time) <= 60_000L
        }
        val bestLast = recentGps ?: candidates.maxByOrNull { it.time }

        var lastLocation: Location? = bestLast
        var lastGpsFixElapsedMs = if (bestLast?.provider == LocationManager.GPS_PROVIDER &&
            (nowWallMs - bestLast.time) <= FRESH_GPS_WINDOW_MS
        ) {
            SystemClock.elapsedRealtime()
        } else {
            0L
        }

        fun Location.toGpsPosition(): GpsPosition {
            val prev = lastLocation
            val computedBearing = when {
                hasBearing() && bearing != 0f -> bearing
                prev != null && haversineMeters(prev.latitude, prev.longitude, latitude, longitude) > 1.5 ->
                    com.example.util.RouteGeometry.bearingDegrees(
                        prev.latitude, prev.longitude, latitude, longitude
                    )
                else -> 0f
            }
            lastLocation = this
            return GpsPosition(
                latitude = latitude,
                longitude = longitude,
                accuracyMeters = accuracy,
                bearing = computedBearing,
                speedMps = if (hasSpeed()) speed else 0f,
                provider = provider ?: "gps",
                timestamp = time
            )
        }

        trySend(bestLast?.toGpsPosition())

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val nowElapsed = SystemClock.elapsedRealtime()
                val acc = if (location.hasAccuracy()) location.accuracy else 25f
                if (!shouldAcceptLocationFix(
                        provider = location.provider,
                        accuracyMeters = acc,
                        nowElapsedMs = nowElapsed,
                        lastGpsFixElapsedMs = lastGpsFixElapsedMs,
                        hasAnyFix = lastLocation != null
                    )
                ) {
                    return
                }
                if (location.provider == LocationManager.GPS_PROVIDER) {
                    lastGpsFixElapsedMs = nowElapsed
                }
                trySend(location.toGpsPosition())
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        val registered = mutableListOf<String>()
        for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            runCatching {
                if (locationManager.allProviders.contains(provider)) {
                    locationManager.requestLocationUpdates(
                        provider,
                        500L,
                        0f,
                        listener,
                        Looper.getMainLooper()
                    )
                    registered.add(provider)
                }
            }
        }

        awaitClose {
            runCatching { locationManager.removeUpdates(listener) }
        }
    }

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadius = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadius * c
    }
}

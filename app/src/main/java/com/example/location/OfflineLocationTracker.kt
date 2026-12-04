package com.example.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Build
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

    internal const val MAX_CACHED_FIX_AGE_MS = 120_000L
    internal const val STALE_LIVE_FIX_RECOVERY_MS = 45_000L
    private const val FRESH_GPS_WINDOW_MS = 15_000L
    private const val MAX_NETWORK_ACCURACY_METERS = 55f
    private const val MAX_SUBSEQUENT_ACCURACY_METERS = 90f
    private const val MAX_COLD_RECOVERY_ACCURACY_METERS = 250f

    internal fun isFreshFixTimestamp(
        fixTimeWallMs: Long,
        nowWallMs: Long,
        maxAgeMs: Long = MAX_CACHED_FIX_AGE_MS
    ): Boolean {
        if (fixTimeWallMs <= 0L) return false
        val ageMs = nowWallMs - fixTimeWallMs
        return ageMs in -5_000L..maxAgeMs
    }

    internal fun shouldAcceptLocationFix(
        provider: String?,
        accuracyMeters: Float,
        nowElapsedMs: Long,
        lastGpsFixElapsedMs: Long,
        hasAnyFix: Boolean,
        lastAcceptedFixElapsedMs: Long = nowElapsedMs
    ): Boolean {
        val isRecoveringFromStaleOrColdStart = !hasAnyFix ||
            (lastAcceptedFixElapsedMs > 0L && (nowElapsedMs - lastAcceptedFixElapsedMs) >= STALE_LIVE_FIX_RECOVERY_MS)
        if (isRecoveringFromStaleOrColdStart) {
            return accuracyMeters <= MAX_COLD_RECOVERY_ACCURACY_METERS
        }

        if (accuracyMeters > MAX_SUBSEQUENT_ACCURACY_METERS) {
            return false
        }
        val isGps = provider == LocationManager.GPS_PROVIDER
        if (!isGps) {
            val gpsIsFresh = lastGpsFixElapsedMs > 0L && (nowElapsedMs - lastGpsFixElapsedMs) <= FRESH_GPS_WINDOW_MS
            val isFused = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && provider == LocationManager.FUSED_PROVIDER
            if (isFused) {
                if (gpsIsFresh && accuracyMeters > 30f) return false
                if (accuracyMeters > MAX_NETWORK_ACCURACY_METERS) return false
            } else {
                if (gpsIsFresh) return false
                if (accuracyMeters > MAX_NETWORK_ACCURACY_METERS) return false
            }
        }
        return true
    }

    @SuppressLint("MissingPermission")
    fun observeLocation(context: Context): Flow<GpsPosition?> = callbackFlow {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

        val providerCandidates = buildList {
            add(LocationManager.GPS_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }

        val nowWallMs = System.currentTimeMillis()
        val freshCandidates = providerCandidates.mapNotNull { provider ->
            runCatching {
                if (locationManager.allProviders.contains(provider)) {
                    locationManager.getLastKnownLocation(provider)
                } else {
                    null
                }
            }.getOrNull()
        }.filter { loc ->
            isFreshFixTimestamp(loc.time, nowWallMs)
        }

        val recentGps = freshCandidates
            .filter { it.provider == LocationManager.GPS_PROVIDER && (nowWallMs - it.time) <= 45_000L }
            .maxByOrNull { it.time }
        val bestLast = recentGps ?: freshCandidates.maxByOrNull { it.time }

        var lastLocation: Location? = bestLast
        var lastAcceptedFixElapsedMs = if (bestLast != null) {
            val ageMs = (nowWallMs - bestLast.time).coerceAtLeast(0L)
            (SystemClock.elapsedRealtime() - ageMs).coerceAtLeast(1L)
        } else {
            0L
        }
        var lastGpsFixElapsedMs = if (bestLast?.provider == LocationManager.GPS_PROVIDER &&
            (nowWallMs - bestLast.time) <= FRESH_GPS_WINDOW_MS
        ) {
            lastAcceptedFixElapsedMs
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
                accuracyMeters = if (hasAccuracy()) accuracy else 25f,
                bearing = computedBearing,
                speedMps = if (hasSpeed()) speed else 0f,
                provider = provider ?: "gps",
                timestamp = time
            )
        }

        if (bestLast != null) {
            trySend(bestLast.toGpsPosition())
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val nowCallbackWallMs = System.currentTimeMillis()
                if (location.time > 0L && !isFreshFixTimestamp(location.time, nowCallbackWallMs)) {
                    return
                }
                val nowElapsed = SystemClock.elapsedRealtime()
                val acc = if (location.hasAccuracy()) location.accuracy else 25f
                if (!shouldAcceptLocationFix(
                        provider = location.provider,
                        accuracyMeters = acc,
                        nowElapsedMs = nowElapsed,
                        lastGpsFixElapsedMs = lastGpsFixElapsedMs,
                        hasAnyFix = lastLocation != null,
                        lastAcceptedFixElapsedMs = lastAcceptedFixElapsedMs
                    )
                ) {
                    return
                }
                lastAcceptedFixElapsedMs = nowElapsed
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

        for (provider in providerCandidates) {
            runCatching {
                if (locationManager.allProviders.contains(provider)) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val req = LocationRequest.Builder(500L)
                            .setMinUpdateIntervalMillis(250L)
                            .setMinUpdateDistanceMeters(0f)
                            .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                            .build()
                        locationManager.requestLocationUpdates(
                            provider,
                            req,
                            context.mainExecutor,
                            listener
                        )
                    } else {
                        locationManager.requestLocationUpdates(
                            provider,
                            500L,
                            0f,
                            listener,
                            Looper.getMainLooper()
                        )
                    }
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

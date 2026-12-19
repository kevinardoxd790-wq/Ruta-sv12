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
            val gpsAgeMs = if (lastGpsFixElapsedMs > 0L) (nowElapsedMs - lastGpsFixElapsedMs) else Long.MAX_VALUE
            val gpsIsFresh = gpsAgeMs in 0L..FRESH_GPS_WINDOW_MS
            val isFused = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && provider == LocationManager.FUSED_PROVIDER
            if (isFused) {
                if (gpsIsFresh && (gpsAgeMs <= 2_500L || accuracyMeters > 15f)) return false
                if (accuracyMeters > MAX_NETWORK_ACCURACY_METERS) return false
            } else {
                if (gpsIsFresh) return false
                if (accuracyMeters > MAX_NETWORK_ACCURACY_METERS) return false
            }
        }
        return true
    }

    internal class GpsMotionFilter {
        private var hasAnchor = false
        private var anchorLat = 0.0
        private var anchorLon = 0.0
        private var anchorElapsedMs = 0L

        private var hasPrev = false
        private var prevLat = 0.0
        private var prevLon = 0.0
        private var prevElapsedMs = 0L

        private var consecutiveMovingFixes = 0
        private var filteredSpeedMps = 0f

        fun update(
            latitude: Double,
            longitude: Double,
            accuracyMeters: Float,
            rawSpeedMps: Float,
            hasSpeed: Boolean,
            speedAccuracyMps: Float?,
            provider: String?,
            elapsedMs: Long
        ): Float {
            if (!hasAnchor || (elapsedMs - anchorElapsedMs) > 15_000L && filteredSpeedMps == 0f) {
                anchorLat = latitude
                anchorLon = longitude
                anchorElapsedMs = elapsedMs
                hasAnchor = true
            }
            val dtStepSec = if (hasPrev) ((elapsedMs - prevElapsedMs) / 1000.0).coerceAtLeast(0.05) else 1.0
            val stepDistMeters = if (hasPrev) {
                haversineMeters(prevLat, prevLon, latitude, longitude)
            } else {
                0.0
            }
            prevLat = latitude
            prevLon = longitude
            prevElapsedMs = elapsedMs
            hasPrev = true

            val isTrustedLocationProvider = provider == LocationManager.GPS_PROVIDER ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && provider == LocationManager.FUSED_PROVIDER)
            if (!isTrustedLocationProvider) {
                resetToStationary(latitude, longitude, elapsedMs)
                return 0f
            }

            if (!hasSpeed || !rawSpeedMps.isFinite() || rawSpeedMps < DEADBAND_SPEED_MPS) {
                resetToStationary(latitude, longitude, elapsedMs)
                return 0f
            }

            if (!accuracyMeters.isFinite() || accuracyMeters > MAX_SPEED_HORIZONTAL_ACCURACY_METERS) {
                resetToStationary(latitude, longitude, elapsedMs)
                return 0f
            }

            if (speedAccuracyMps != null && speedAccuracyMps.isFinite()) {
                if (speedAccuracyMps > MAX_SPEED_ACCURACY_MPS || speedAccuracyMps > rawSpeedMps * 0.8f) {
                    if (filteredSpeedMps == 0f) {
                        consecutiveMovingFixes = 0
                        return 0f
                    }
                    // When already driving, keep decaying rather than jumping to noisy speed
                    filteredSpeedMps = (filteredSpeedMps * 0.7f).let { if (it < 1.1f) 0f else it }
                    return filteredSpeedMps
                }
            }

            val distFromAnchor = haversineMeters(anchorLat, anchorLon, latitude, longitude)
            val anchorDtSec = ((elapsedMs - anchorElapsedMs) / 1000.0).coerceAtLeast(0.1)

            if (filteredSpeedMps == 0f) {
                // Stationary -> Moving transition guard: stops indoor multipath spikes (e.g., single-fix 8–44 km/h jumps).
                if (rawSpeedMps < DEPARTURE_CONFIRM_SPEED_MPS) {
                    consecutiveMovingFixes = 0
                    return 0f
                }
                consecutiveMovingFixes++
                val requiredDepartureMeters = maxOf(6.5, minOf(accuracyMeters.toDouble(), 24.0) * 0.45)
                if (consecutiveMovingFixes < 2 || distFromAnchor < requiredDepartureMeters) {
                    return 0f
                }
                // Also verify that recent step wasn't stationary zero-movement while speed spiked
                if (stepDistMeters < 1.2 && distFromAnchor < 10.0) {
                    return 0f
                }
                filteredSpeedMps = rawSpeedMps.coerceAtMost(MAX_PLAUSIBLE_CAR_SPEED_MPS)
                anchorLat = latitude
                anchorLon = longitude
                anchorElapsedMs = elapsedMs
                return filteredSpeedMps
            }

            // Already moving: guard against red-light Doppler lag (high raw speed while pinned within 2.5m for >= 3s)
            if (anchorDtSec >= 3.0) {
                val netSpeedFromAnchor = distFromAnchor / anchorDtSec
                if (netSpeedFromAnchor < 0.75 && rawSpeedMps >= 2.5f) {
                    resetToStationary(latitude, longitude, elapsedMs)
                    return 0f
                }
                anchorLat = latitude
                anchorLon = longitude
                anchorElapsedMs = elapsedMs
            }

            // Reject impossible 1-second acceleration spikes (> +36 km/h in <= 1.5s)
            val clampedRaw = rawSpeedMps.coerceAtMost(MAX_PLAUSIBLE_CAR_SPEED_MPS)
            if (dtStepSec <= 1.5 && (clampedRaw - filteredSpeedMps) > 10.0f) {
                return filteredSpeedMps
            }

            val smoothed = filteredSpeedMps * 0.55f + clampedRaw * 0.45f
            filteredSpeedMps = if (smoothed < 1.1f) {
                resetToStationary(latitude, longitude, elapsedMs)
                0f
            } else {
                smoothed
            }
            return filteredSpeedMps
        }

        private fun resetToStationary(lat: Double, lon: Double, elapsedMs: Long) {
            consecutiveMovingFixes = 0
            filteredSpeedMps = 0f
            anchorLat = lat
            anchorLon = lon
            anchorElapsedMs = elapsedMs
            hasAnchor = true
        }

        companion object {
            private const val DEADBAND_SPEED_MPS = 1.4f // ~5.0 km/h
            private const val DEPARTURE_CONFIRM_SPEED_MPS = 1.6f // ~5.8 km/h
            private const val MAX_SPEED_HORIZONTAL_ACCURACY_METERS = 45f
            private const val MAX_SPEED_ACCURACY_MPS = 5.0f
            private const val MAX_PLAUSIBLE_CAR_SPEED_MPS = 55.0f // ~198 km/h
        }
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
        val motionFilter = GpsMotionFilter()

        fun Location.toGpsPosition(fixElapsedMs: Long): GpsPosition {
            val prev = lastLocation
            val acc = if (hasAccuracy()) accuracy else 25f
            val speedAcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasSpeedAccuracy()) {
                speedAccuracyMetersPerSecond
            } else {
                null
            }
            val filteredSpeed = motionFilter.update(
                latitude = latitude,
                longitude = longitude,
                accuracyMeters = acc,
                rawSpeedMps = if (hasSpeed()) speed else 0f,
                hasSpeed = hasSpeed(),
                speedAccuracyMps = speedAcc,
                provider = provider,
                elapsedMs = fixElapsedMs
            )
            val computedBearing = when {
                filteredSpeed >= 1.5f && hasBearing() && bearing != 0f -> bearing
                filteredSpeed >= 1.5f && prev != null &&
                    haversineMeters(prev.latitude, prev.longitude, latitude, longitude) > 3.5 ->
                    com.example.util.RouteGeometry.bearingDegrees(
                        prev.latitude, prev.longitude, latitude, longitude
                    )
                else -> 0f
            }
            lastLocation = this
            return GpsPosition(
                latitude = latitude,
                longitude = longitude,
                accuracyMeters = acc,
                bearing = computedBearing,
                speedMps = filteredSpeed,
                provider = provider ?: "gps",
                timestamp = time
            )
        }

        if (bestLast != null) {
            // Cached initial fix starts at 0 km/h (stationary until sustained motion is confirmed)
            motionFilter.update(
                latitude = bestLast.latitude,
                longitude = bestLast.longitude,
                accuracyMeters = if (bestLast.hasAccuracy()) bestLast.accuracy else 25f,
                rawSpeedMps = 0f,
                hasSpeed = false,
                speedAccuracyMps = null,
                provider = bestLast.provider,
                elapsedMs = lastAcceptedFixElapsedMs
            )
            trySend(
                GpsPosition(
                    latitude = bestLast.latitude,
                    longitude = bestLast.longitude,
                    accuracyMeters = if (bestLast.hasAccuracy()) bestLast.accuracy else 25f,
                    bearing = 0f,
                    speedMps = 0f,
                    provider = bestLast.provider ?: "gps",
                    timestamp = bestLast.time
                )
            )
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
                trySend(location.toGpsPosition(nowElapsed))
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

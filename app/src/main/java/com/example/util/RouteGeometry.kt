package com.example.util

import com.example.location.OfflineLocationTracker
import com.example.map.OfflineRouteResult
import com.example.map.RouteLevelSpan
import com.example.map.RouteRoadLevel
import com.graphhopper.util.Instruction
import org.mapsforge.core.model.LatLong
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class RouteSnapAnalysis(
    val distanceToRouteMeters: Double,
    val snappedLat: Double,
    val snappedLon: Double,
    val segmentBearingDegrees: Float,
    val nearestSegmentIndex: Int,
    val remainingDistanceMeters: Double,
    val isNearOffRoadTail: Boolean,
    val distanceAlongRouteMeters: Double = 0.0
)

data class RouteSample(
    val latitude: Double,
    val longitude: Double,
    val segmentIndex: Int,
    val bearingDegrees: Float,
    val distanceAlongRouteMeters: Double
)

data class LeveledRouteSegment(
    val level: RouteRoadLevel,
    val points: List<LatLong>
)

enum class RouteLevelTurnDirection {
    LEFT,
    RIGHT,
    STRAIGHT
}

data class OverpassArrowMarker(
    val latitude: Double,
    val longitude: Double,
    val bearingDegrees: Float,
    val turnDirection: RouteLevelTurnDirection = RouteLevelTurnDirection.STRAIGHT
)

data class RouteManeuverArrow(
    val points: List<LatLong>,
    val headTipBearingDegrees: Float,
    val streetName: String = "",
    val sign: Int = 0
)

data class RouteLevelCue(
    val level: RouteRoadLevel,
    val isApproaching: Boolean,
    val distanceMeters: Double,
    val spanKey: Int,
    val turnDirection: RouteLevelTurnDirection = RouteLevelTurnDirection.STRAIGHT,
    val placeName: String = "",
    val entryLat: Double = 0.0,
    val entryLon: Double = 0.0,
    val entryBearingDegrees: Float = 0f
)

object RouteGeometry {

    fun computeCumulativeDistances(points: List<LatLong>): DoubleArray {
        if (points.isEmpty()) return DoubleArray(0)
        val cumulative = DoubleArray(points.size)
        cumulative[0] = 0.0
        for (i in 1 until points.size) {
            val segLen = OfflineLocationTracker.haversineMeters(
                points[i - 1].latitude,
                points[i - 1].longitude,
                points[i].latitude,
                points[i].longitude
            )
            cumulative[i] = cumulative[i - 1] + segLen
        }
        return cumulative
    }

    fun analyzePositionOnRoute(
        lat: Double,
        lon: Double,
        route: OfflineRouteResult,
        previousSegmentIndex: Int? = null,
        previousProgressMeters: Double? = null,
        headingDegrees: Float? = null
    ): RouteSnapAnalysis {
        val points = route.routePoints
        if (points.isEmpty()) {
            val direct = OfflineLocationTracker.haversineMeters(
                lat, lon, route.destination.latitude, route.destination.longitude
            )
            return RouteSnapAnalysis(
                distanceToRouteMeters = direct,
                snappedLat = lat,
                snappedLon = lon,
                segmentBearingDegrees = bearingDegrees(
                    lat, lon, route.destination.latitude, route.destination.longitude
                ),
                nearestSegmentIndex = 0,
                remainingDistanceMeters = direct,
                isNearOffRoadTail = false,
                distanceAlongRouteMeters = 0.0
            )
        }
        if (points.size == 1) {
            val d = OfflineLocationTracker.haversineMeters(
                lat, lon, points[0].latitude, points[0].longitude
            )
            return RouteSnapAnalysis(
                distanceToRouteMeters = d,
                snappedLat = points[0].latitude,
                snappedLon = points[0].longitude,
                segmentBearingDegrees = 0f,
                nearestSegmentIndex = 0,
                remainingDistanceMeters = d + route.offRoadTailMeters,
                isNearOffRoadTail = route.offRoadTailMeters > 25.0 && d < 60.0,
                distanceAlongRouteMeters = 0.0
            )
        }

        val cumulative = computeCumulativeDistances(points)
        val metersPerDegLat = 111_320.0
        val metersPerDegLon = (111_320.0 * cos(Math.toRadians(lat))).coerceAtLeast(1000.0)

        var bestDistSq = Double.MAX_VALUE
        var bestScore = Double.MAX_VALUE
        var bestSnapLat = points[0].latitude
        var bestSnapLon = points[0].longitude
        var bestSegIdx = 0
        var bestT = 0.0
        var bestBearing = 0f

        var fwdDistSq = Double.MAX_VALUE
        var fwdScore = Double.MAX_VALUE
        var fwdSnapLat = points[0].latitude
        var fwdSnapLon = points[0].longitude
        var fwdSegIdx = -1
        var fwdT = 0.0
        var fwdBearing = 0f

        val validHeading = headingDegrees?.takeIf { it.isFinite() }
        val minForwardSeg = previousSegmentIndex?.coerceIn(0, points.size - 2) ?: 0

        for (i in 0 until points.size - 1) {
            val a = points[i]
            val b = points[i + 1]

            val ax = (a.longitude - lon) * metersPerDegLon
            val ay = (a.latitude - lat) * metersPerDegLat
            val bx = (b.longitude - lon) * metersPerDegLon
            val by = (b.latitude - lat) * metersPerDegLat

            val dx = bx - ax
            val dy = by - ay
            val lenSq = dx * dx + dy * dy
            val t = if (lenSq > 1e-6) {
                ((-ax * dx - ay * dy) / lenSq).coerceIn(0.0, 1.0)
            } else {
                0.0
            }

            val px = ax + t * dx
            val py = ay + t * dy
            val distSq = px * px + py * py
            val dist = sqrt(distSq)
            val segBearing = bearingDegrees(a.latitude, a.longitude, b.latitude, b.longitude)

            // At overpasses/underpasses (stacked or crossing streets), horizontal distance alone
            // cannot distinguish the lower collector road from the upper main road. Penalize
            // segments whose bearing diverges from the user's travel heading while preserving
            // the true physical distance for off-route detection.
            val headingPenalty = if (validHeading != null && dist <= 45.0) {
                computeHeadingMismatchPenaltyMeters(validHeading, segBearing)
            } else {
                0.0
            }
            val candidateScore = dist + headingPenalty

            if (candidateScore < bestScore || (candidateScore == bestScore && distSq < bestDistSq)) {
                bestScore = candidateScore
                bestDistSq = distSq
                bestSegIdx = i
                bestT = t
                bestSnapLat = a.latitude + t * (b.latitude - a.latitude)
                bestSnapLon = a.longitude + t * (b.longitude - a.longitude)
                bestBearing = segBearing
            }

            if (previousSegmentIndex != null && i >= minForwardSeg &&
                (candidateScore < fwdScore || (candidateScore == fwdScore && distSq < fwdDistSq))
            ) {
                fwdScore = candidateScore
                fwdDistSq = distSq
                fwdSegIdx = i
                fwdT = t
                fwdSnapLat = a.latitude + t * (b.latitude - a.latitude)
                fwdSnapLon = a.longitude + t * (b.longitude - a.longitude)
                fwdBearing = segBearing
            }
        }

        // Prefer monotonic forward progress when the forward candidate is still cleanly on-route
        // so intersections, loops, or GPS micro-jitter never flicker the trimmed route backward.
        val bestDist = sqrt(bestDistSq)
        val fwdDist = if (fwdSegIdx >= 0) sqrt(fwdDistSq) else Double.MAX_VALUE
        val useForward = previousSegmentIndex != null &&
            fwdSegIdx >= 0 &&
            bestSegIdx < minForwardSeg &&
            fwdDist <= 35.0 &&
            (fwdDist - bestDist) <= 15.0 &&
            (fwdScore - bestScore) <= 18.0

        val chosenSegIdx = if (useForward) fwdSegIdx else bestSegIdx
        val chosenT = if (useForward) fwdT else bestT
        var chosenLat = if (useForward) fwdSnapLat else bestSnapLat
        var chosenLon = if (useForward) fwdSnapLon else bestSnapLon
        var chosenBearing = if (useForward) fwdBearing else bestBearing
        val chosenDist = if (useForward) fwdDist else bestDist

        val segLength = cumulative[chosenSegIdx + 1] - cumulative[chosenSegIdx]
        var progressMeters = cumulative[chosenSegIdx] + segLength * chosenT

        // Prevent tiny backward jitter (< 6m) when already snapped to route
        if (previousProgressMeters != null &&
            chosenDist <= 35.0 &&
            progressMeters < previousProgressMeters &&
            (previousProgressMeters - progressMeters) < 6.0
        ) {
            progressMeters = previousProgressMeters
            val clampedSample = samplePointAtDistance(points, cumulative, progressMeters, 8.0)
            chosenLat = clampedSample.latitude
            chosenLon = clampedSample.longitude
            chosenBearing = clampedSample.bearingDegrees
        }

        val totalPolyDist = cumulative.last()
        val remaining = (totalPolyDist - progressMeters).coerceAtLeast(0.0) + route.offRoadTailMeters

        // Check if user is near the off-road tail segment (e.g., entering farm/rural terrain)
        val nearTail = if (route.offRoadTailPoints.size >= 2) {
            val tailStart = route.offRoadTailPoints.first()
            val tailEnd = route.offRoadTailPoints.last()
            val tailDist = distanceToSegmentMeters(lat, lon, tailStart, tailEnd, metersPerDegLat, metersPerDegLon)
            tailDist < 55.0
        } else {
            false
        }

        return RouteSnapAnalysis(
            distanceToRouteMeters = chosenDist,
            snappedLat = chosenLat,
            snappedLon = chosenLon,
            segmentBearingDegrees = chosenBearing,
            nearestSegmentIndex = chosenSegIdx,
            remainingDistanceMeters = remaining,
            isNearOffRoadTail = nearTail,
            distanceAlongRouteMeters = progressMeters
        )
    }

    fun samplePointAtDistance(
        points: List<LatLong>,
        cumulativeDistances: DoubleArray,
        distanceMeters: Double,
        lookAheadMetersForBearing: Double = 8.0
    ): RouteSample {
        if (points.isEmpty() || cumulativeDistances.isEmpty()) {
            return RouteSample(0.0, 0.0, 0, 0f, 0.0)
        }
        if (points.size == 1 || cumulativeDistances.size == 1) {
            return RouteSample(points[0].latitude, points[0].longitude, 0, 0f, 0.0)
        }

        val total = cumulativeDistances.last()
        val d = distanceMeters.coerceIn(0.0, total)
        val segIdx = findSegmentIndexForDistance(cumulativeDistances, d)

        val segStart = cumulativeDistances[segIdx]
        val segEnd = cumulativeDistances[segIdx + 1]
        val segLen = segEnd - segStart
        val t = if (segLen > 1e-6) ((d - segStart) / segLen).coerceIn(0.0, 1.0) else 0.0

        val a = points[segIdx]
        val b = points[segIdx + 1]
        val lat = a.latitude + t * (b.latitude - a.latitude)
        val lon = a.longitude + t * (b.longitude - a.longitude)

        val bearing = if (lookAheadMetersForBearing > 0.0 && total > d + 0.5) {
            val lookDist = (d + lookAheadMetersForBearing).coerceAtMost(total)
            val lookSeg = findSegmentIndexForDistance(cumulativeDistances, lookDist)
            val lookStart = cumulativeDistances[lookSeg]
            val lookLen = cumulativeDistances[lookSeg + 1] - lookStart
            val lookT = if (lookLen > 1e-6) ((lookDist - lookStart) / lookLen).coerceIn(0.0, 1.0) else 0.0
            val la = points[lookSeg]
            val lb = points[lookSeg + 1]
            val lookLat = la.latitude + lookT * (lb.latitude - la.latitude)
            val lookLon = la.longitude + lookT * (lb.longitude - la.longitude)
            if (OfflineLocationTracker.haversineMeters(lat, lon, lookLat, lookLon) > 0.6) {
                bearingDegrees(lat, lon, lookLat, lookLon)
            } else {
                fallbackSegmentBearing(points, segIdx)
            }
        } else {
            fallbackSegmentBearing(points, segIdx)
        }

        return RouteSample(
            latitude = lat,
            longitude = lon,
            segmentIndex = segIdx,
            bearingDegrees = bearing,
            distanceAlongRouteMeters = d
        )
    }

    fun buildRemainingPolylineFromDistance(
        points: List<LatLong>,
        cumulativeDistances: DoubleArray,
        startDistanceMeters: Double
    ): List<LatLong> {
        if (points.size < 2 || cumulativeDistances.size != points.size) return emptyList()
        val total = cumulativeDistances.last()
        if (startDistanceMeters >= total - 0.3) return emptyList()

        val start = samplePointAtDistance(points, cumulativeDistances, startDistanceMeters, 0.0)
        val remaining = ArrayList<LatLong>(points.size - start.segmentIndex + 1)
        val startLatLong = LatLong(start.latitude, start.longitude)
        remaining.add(startLatLong)

        for (i in (start.segmentIndex + 1) until points.size) {
            val pt = points[i]
            val isDuplicateStart = abs(pt.latitude - start.latitude) < 1e-7 &&
                abs(pt.longitude - start.longitude) < 1e-7
            if (!isDuplicateStart || i == points.lastIndex) {
                remaining.add(pt)
            }
        }

        if (remaining.size < 2) {
            remaining.add(points.last())
        }
        return remaining
    }

    /**
     * Splits the remaining portion of the route starting at [startDistanceMeters] into contiguous
     * NORMAL / BRIDGE / TUNNEL polylines so underpasses render dashed underneath crossing streets
     * and bridges/overpasses render elevated on top without straight connector artifacts.
     */
    fun buildRemainingLeveledSegments(
        points: List<LatLong>,
        cumulativeDistances: DoubleArray,
        levelSpans: List<RouteLevelSpan>,
        startDistanceMeters: Double
    ): List<LeveledRouteSegment> {
        if (points.size < 2 || cumulativeDistances.size != points.size) return emptyList()
        val total = cumulativeDistances.last()
        if (startDistanceMeters >= total - 0.3) return emptyList()

        if (levelSpans.isEmpty()) {
            val pts = buildRemainingPolylineFromDistance(points, cumulativeDistances, startDistanceMeters)
            return if (pts.size >= 2) listOf(LeveledRouteSegment(RouteRoadLevel.NORMAL, pts)) else emptyList()
        }

        val edgeCount = points.size - 1
        val edgeLevels = Array(edgeCount) { RouteRoadLevel.NORMAL }
        for (span in levelSpans) {
            val from = span.fromPointIndex.coerceIn(0, edgeCount - 1)
            val toExclusive = span.toPointIndex.coerceIn(0, edgeCount)
            for (e in from until toExclusive) {
                edgeLevels[e] = span.level
            }
        }

        val start = samplePointAtDistance(points, cumulativeDistances, startDistanceMeters, 0.0)
        val startEdge = start.segmentIndex.coerceIn(0, edgeCount - 1)
        val startPoint = LatLong(start.latitude, start.longitude)

        val segments = ArrayList<LeveledRouteSegment>()
        var currentLevel = edgeLevels[startEdge]
        var currentPoints = ArrayList<LatLong>()
        currentPoints.add(startPoint)

        for (e in startEdge until edgeCount) {
            val lvl = edgeLevels[e]
            val edgeEnd = points[e + 1]
            if (lvl != currentLevel) {
                if (currentPoints.size >= 2) {
                    segments.add(LeveledRouteSegment(currentLevel, currentPoints))
                }
                val bridgeStart = currentPoints.last()
                currentLevel = lvl
                currentPoints = ArrayList()
                currentPoints.add(bridgeStart)
            }
            val prev = currentPoints.last()
            val isDup = abs(edgeEnd.latitude - prev.latitude) < 1e-7 &&
                abs(edgeEnd.longitude - prev.longitude) < 1e-7
            if (!isDup || e == edgeCount - 1) {
                currentPoints.add(edgeEnd)
            }
        }

        if (currentPoints.size >= 2) {
            segments.add(LeveledRouteSegment(currentLevel, currentPoints))
        }
        return segments
    }

    /**
     * Evaluates whether the driver is currently inside or approaching a bridge/overpass or
     * tunnel/underpass span along [route] within [lookAheadMeters].
     */
    fun evaluateRouteLevelCue(
        route: OfflineRouteResult,
        cumulativeDistances: DoubleArray,
        currentProgressMeters: Double,
        lookAheadMeters: Double = 130.0
    ): RouteLevelCue? {
        val spans = route.levelSpans
        if (spans.isEmpty() || cumulativeDistances.size != route.routePoints.size || route.routePoints.size < 2) {
            return null
        }
        val maxIdx = cumulativeDistances.lastIndex
        // First check if currently inside a bridge/tunnel span
        for (idx in spans.indices) {
            val span = spans[idx]
            val fromIdx = span.fromPointIndex.coerceIn(0, maxIdx)
            val toIdx = span.toPointIndex.coerceIn(fromIdx, maxIdx)
            val startDist = cumulativeDistances[fromIdx]
            val endDist = cumulativeDistances[toIdx]
            if (currentProgressMeters in startDist..endDist && (endDist - startDist) >= 8.0) {
                return buildRouteLevelCue(
                    route = route,
                    cumulativeDistances = cumulativeDistances,
                    span = span,
                    spanKey = idx,
                    fromIdx = fromIdx,
                    startDist = startDist,
                    endDist = endDist,
                    isApproaching = false,
                    distanceMeters = (endDist - currentProgressMeters).coerceAtLeast(0.0)
                )
            }
        }
        // Otherwise check upcoming span within lookAheadMeters
        var bestUpcoming: RouteLevelCue? = null
        for (idx in spans.indices) {
            val span = spans[idx]
            val fromIdx = span.fromPointIndex.coerceIn(0, maxIdx)
            val toIdx = span.toPointIndex.coerceIn(fromIdx, maxIdx)
            val startDist = cumulativeDistances[fromIdx]
            val endDist = cumulativeDistances[toIdx]
            if ((endDist - startDist) < 12.0) continue
            val ahead = startDist - currentProgressMeters
            if (ahead > 0.0 && ahead <= lookAheadMeters) {
                if (bestUpcoming == null || ahead < bestUpcoming.distanceMeters) {
                    bestUpcoming = buildRouteLevelCue(
                        route = route,
                        cumulativeDistances = cumulativeDistances,
                        span = span,
                        spanKey = idx,
                        fromIdx = fromIdx,
                        startDist = startDist,
                        endDist = endDist,
                        isApproaching = true,
                        distanceMeters = ahead
                    )
                }
            }
        }
        return bestUpcoming
    }

    /**
     * Returns upcoming or currently active BRIDGE/overpass entry arrow markers ahead of
     * [startDistanceMeters] so the map draws a clear directional arrow at each overpass ramp.
     */
    fun buildUpcomingOverpassArrows(
        route: OfflineRouteResult,
        cumulativeDistances: DoubleArray,
        startDistanceMeters: Double
    ): List<OverpassArrowMarker> {
        val spans = route.levelSpans
        val points = route.routePoints
        if (spans.isEmpty() || points.size < 2 || cumulativeDistances.size != points.size) {
            return emptyList()
        }
        val maxIdx = cumulativeDistances.lastIndex
        val result = ArrayList<OverpassArrowMarker>()
        for (span in spans) {
            if (span.level != RouteRoadLevel.BRIDGE) continue
            val fromIdx = span.fromPointIndex.coerceIn(0, maxIdx)
            val toIdx = span.toPointIndex.coerceIn(fromIdx, maxIdx)
            val startDist = cumulativeDistances[fromIdx]
            val endDist = cumulativeDistances[toIdx]
            if ((endDist - startDist) < 8.0 || endDist <= startDistanceMeters) continue

            val entryPoint = points[fromIdx]
            val (entryBearing, turnDirection) = computeSpanEntryBearingAndTurn(
                points = points,
                cumulativeDistances = cumulativeDistances,
                startDist = startDist,
                endDist = endDist
            )
            result.add(
                OverpassArrowMarker(
                    latitude = entryPoint.latitude,
                    longitude = entryPoint.longitude,
                    bearingDegrees = entryBearing,
                    turnDirection = turnDirection
                )
            )
        }
        return result
    }

    /**
     * Returns true when a GraphHopper maneuver sign represents an actual turn, exit,
     * highway fork, roundabout transition, or U-turn where a driver must deviate.
     */
    fun isManeuverBendSign(sign: Int): Boolean = when (sign) {
        Instruction.TURN_SLIGHT_LEFT,
        Instruction.TURN_LEFT,
        Instruction.TURN_SHARP_LEFT,
        Instruction.TURN_SLIGHT_RIGHT,
        Instruction.TURN_RIGHT,
        Instruction.TURN_SHARP_RIGHT,
        Instruction.KEEP_LEFT,
        Instruction.KEEP_RIGHT,
        Instruction.USE_ROUNDABOUT,
        Instruction.LEAVE_ROUNDABOUT,
        Instruction.U_TURN_LEFT,
        Instruction.U_TURN_RIGHT,
        Instruction.U_TURN_UNKNOWN -> true
        else -> false
    }

    /**
     * Builds ONE bend-following maneuver arrow sitting strictly over the next upcoming turn,
     * crossing, or highway exit/fork (never scattered across the entire map).
     *
     * The returned points follow the actual polyline vertices from [tailBackMeters] before
     * the maneuver through [headForwardMeters] past it so the arrow hugs the exact road bend.
     */
    fun buildUpcomingManeuverBendArrow(
        route: OfflineRouteResult,
        cumulativeDistances: DoubleArray,
        activeStepIndex: Int,
        startDistanceMeters: Double,
        maxLookAheadMeters: Double = 650.0,
        tailBackMeters: Double = 28.0,
        headForwardMeters: Double = 32.0
    ): RouteManeuverArrow? {
        val points = route.routePoints
        val steps = route.steps
        if (points.size < 2 || steps.isEmpty() || cumulativeDistances.size != points.size) {
            return null
        }
        val total = cumulativeDistances.last()
        if (total < 15.0) return null

        val firstCandidate = (activeStepIndex + 1).coerceAtLeast(1)
        if (firstCandidate > steps.lastIndex) return null

        for (stepIdx in firstCandidate..steps.lastIndex) {
            val step = steps[stepIdx]
            if (!isManeuverBendSign(step.sign)) continue

            val stepDist = findClosestDistanceAlongRoute(
                points = points,
                cumulativeDistances = cumulativeDistances,
                targetLat = step.lat,
                targetLon = step.lon,
                minDistanceMeters = (startDistanceMeters - 20.0).coerceAtLeast(0.0)
            ) ?: continue

            val ahead = stepDist - startDistanceMeters
            if (ahead < -15.0) continue
            if (ahead > maxLookAheadMeters) return null

            val tailDist = (stepDist - tailBackMeters)
                .coerceAtLeast(startDistanceMeters)
                .coerceAtLeast(0.0)
            val headDist = (stepDist + headForwardMeters)
                .coerceAtMost(total)
            if (headDist - tailDist < 12.0) return null

            val arrowPoints = slicePolylineBetweenDistances(points, cumulativeDistances, tailDist, headDist)
            if (arrowPoints.size < 2) return null

            val tipSample = samplePointAtDistance(
                points = points,
                cumulativeDistances = cumulativeDistances,
                distanceMeters = (headDist - 8.0).coerceAtLeast(tailDist),
                lookAheadMetersForBearing = 10.0
            )
            return RouteManeuverArrow(
                points = arrowPoints,
                headTipBearingDegrees = tipSample.bearingDegrees,
                streetName = step.streetName.trim(),
                sign = step.sign
            )
        }
        return null
    }

    private fun findClosestDistanceAlongRoute(
        points: List<LatLong>,
        cumulativeDistances: DoubleArray,
        targetLat: Double,
        targetLon: Double,
        minDistanceMeters: Double
    ): Double? {
        val metersPerDegLat = 111_320.0
        val metersPerDegLon = (111_320.0 * cos(Math.toRadians(targetLat))).coerceAtLeast(1000.0)
        var bestDistSq = Double.MAX_VALUE
        var bestAlong = -1.0
        var fallbackDistSq = Double.MAX_VALUE
        var fallbackAlong = -1.0

        for (i in 0 until points.size - 1) {
            val a = points[i]
            val b = points[i + 1]
            val ax = (a.longitude - targetLon) * metersPerDegLon
            val ay = (a.latitude - targetLat) * metersPerDegLat
            val bx = (b.longitude - targetLon) * metersPerDegLon
            val by = (b.latitude - targetLat) * metersPerDegLat
            val dx = bx - ax
            val dy = by - ay
            val lenSq = dx * dx + dy * dy
            val t = if (lenSq > 1e-6) ((-ax * dx - ay * dy) / lenSq).coerceIn(0.0, 1.0) else 0.0
            val px = ax + t * dx
            val py = ay + t * dy
            val distSq = px * px + py * py
            val along = cumulativeDistances[i] + (cumulativeDistances[i + 1] - cumulativeDistances[i]) * t

            if (distSq < fallbackDistSq) {
                fallbackDistSq = distSq
                fallbackAlong = along
            }
            if (along >= minDistanceMeters && distSq < bestDistSq) {
                bestDistSq = distSq
                bestAlong = along
            }
        }
        return when {
            bestAlong >= 0.0 && bestDistSq <= 40.0 * 40.0 -> bestAlong
            fallbackAlong >= 0.0 && fallbackDistSq <= 40.0 * 40.0 -> fallbackAlong
            else -> null
        }
    }

    private fun slicePolylineBetweenDistances(
        points: List<LatLong>,
        cumulativeDistances: DoubleArray,
        startDist: Double,
        endDist: Double
    ): List<LatLong> {
        val result = ArrayList<LatLong>()
        val startSample = samplePointAtDistance(points, cumulativeDistances, startDist, 0.0)
        val endSample = samplePointAtDistance(points, cumulativeDistances, endDist, 0.0)
        result.add(LatLong(startSample.latitude, startSample.longitude))

        for (i in (startSample.segmentIndex + 1) until points.size) {
            val d = cumulativeDistances[i]
            if (d <= startDist + 0.6) continue
            if (d >= endDist - 0.6) break
            val pt = points[i]
            val prev = result.last()
            if (abs(pt.latitude - prev.latitude) > 1e-6 || abs(pt.longitude - prev.longitude) > 1e-6) {
                result.add(pt)
            }
        }

        val last = result.last()
        if (abs(endSample.latitude - last.latitude) > 1e-6 || abs(endSample.longitude - last.longitude) > 1e-6) {
            result.add(LatLong(endSample.latitude, endSample.longitude))
        }
        return result
    }

    private fun buildRouteLevelCue(
        route: OfflineRouteResult,
        cumulativeDistances: DoubleArray,
        span: RouteLevelSpan,
        spanKey: Int,
        fromIdx: Int,
        startDist: Double,
        endDist: Double,
        isApproaching: Boolean,
        distanceMeters: Double
    ): RouteLevelCue {
        val entryPoint = route.routePoints[fromIdx]
        val (entryBearing, turnDirection) = computeSpanEntryBearingAndTurn(
            points = route.routePoints,
            cumulativeDistances = cumulativeDistances,
            startDist = startDist,
            endDist = endDist
        )
        val placeName = resolveNearestLevelPlaceName(
            route = route,
            entryLat = entryPoint.latitude,
            entryLon = entryPoint.longitude
        )
        return RouteLevelCue(
            level = span.level,
            isApproaching = isApproaching,
            distanceMeters = distanceMeters,
            spanKey = spanKey,
            turnDirection = turnDirection,
            placeName = placeName,
            entryLat = entryPoint.latitude,
            entryLon = entryPoint.longitude,
            entryBearingDegrees = entryBearing
        )
    }

    private fun computeSpanEntryBearingAndTurn(
        points: List<LatLong>,
        cumulativeDistances: DoubleArray,
        startDist: Double,
        endDist: Double
    ): Pair<Float, RouteLevelTurnDirection> {
        val lookAhead = (endDist - startDist).coerceIn(4.0, 25.0)
        val entrySample = samplePointAtDistance(
            points = points,
            cumulativeDistances = cumulativeDistances,
            distanceMeters = startDist,
            lookAheadMetersForBearing = lookAhead
        )
        val entryBearing = entrySample.bearingDegrees
        val turnDirection = if (startDist >= 6.0) {
            val backDist = (startDist - 25.0).coerceAtLeast(0.0)
            val incomingSample = samplePointAtDistance(
                points = points,
                cumulativeDistances = cumulativeDistances,
                distanceMeters = backDist,
                lookAheadMetersForBearing = (startDist - backDist).coerceAtLeast(4.0)
            )
            val signedDelta = shortestSignedAngleDeltaDegrees(incomingSample.bearingDegrees, entryBearing)
            when {
                signedDelta < -18f -> RouteLevelTurnDirection.LEFT
                signedDelta > 18f -> RouteLevelTurnDirection.RIGHT
                else -> RouteLevelTurnDirection.STRAIGHT
            }
        } else {
            RouteLevelTurnDirection.STRAIGHT
        }
        return entryBearing to turnDirection
    }

    private fun resolveNearestLevelPlaceName(
        route: OfflineRouteResult,
        entryLat: Double,
        entryLon: Double
    ): String {
        var bestName = ""
        var bestDist = 220.0
        for (step in route.steps) {
            val rawName = step.streetName.trim().trimEnd(',', '.', ';')
            if (rawName.isBlank()) continue
            val d = OfflineLocationTracker.haversineMeters(entryLat, entryLon, step.lat, step.lon)
            if (d < bestDist) {
                bestDist = d
                bestName = rawName
            }
        }
        return bestName
    }

    internal fun computeHeadingMismatchPenaltyMeters(headingDeg: Float, segmentBearingDeg: Float): Double {
        val diff = shortestAngleDiffDegrees(headingDeg, segmentBearingDeg)
        return when {
            diff <= 35f -> 0.0
            diff <= 70f -> ((diff - 35f) / 35f) * 10.0
            diff <= 115f -> 18.0
            else -> 26.0
        }
    }

    private fun findSegmentIndexForDistance(cumulativeDistances: DoubleArray, d: Double): Int {
        val lastSeg = cumulativeDistances.size - 2
        if (d <= 0.0) return 0
        if (d >= cumulativeDistances.last()) return lastSeg

        var low = 0
        var high = lastSeg
        while (low <= high) {
            val mid = (low + high) ushr 1
            val s = cumulativeDistances[mid]
            val e = cumulativeDistances[mid + 1]
            when {
                d < s -> high = mid - 1
                d > e -> low = mid + 1
                else -> return mid
            }
        }
        return low.coerceIn(0, lastSeg)
    }

    private fun fallbackSegmentBearing(points: List<LatLong>, segIdx: Int): Float {
        var idx = segIdx
        while (idx < points.size - 1) {
            val a = points[idx]
            val b = points[idx + 1]
            if (abs(a.latitude - b.latitude) > 1e-8 || abs(a.longitude - b.longitude) > 1e-8) {
                return bearingDegrees(a.latitude, a.longitude, b.latitude, b.longitude)
            }
            idx++
        }
        idx = segIdx
        while (idx >= 0 && idx < points.size - 1) {
            val a = points[idx]
            val b = points[idx + 1]
            if (abs(a.latitude - b.latitude) > 1e-8 || abs(a.longitude - b.longitude) > 1e-8) {
                return bearingDegrees(a.latitude, a.longitude, b.latitude, b.longitude)
            }
            idx--
        }
        return 0f
    }

    private fun distanceToSegmentMeters(
        lat: Double,
        lon: Double,
        a: LatLong,
        b: LatLong,
        metersPerDegLat: Double,
        metersPerDegLon: Double
    ): Double {
        val ax = (a.longitude - lon) * metersPerDegLon
        val ay = (a.latitude - lat) * metersPerDegLat
        val bx = (b.longitude - lon) * metersPerDegLon
        val by = (b.latitude - lat) * metersPerDegLat
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        val t = if (lenSq > 1e-6) ((-ax * dx - ay * dy) / lenSq).coerceIn(0.0, 1.0) else 0.0
        val px = ax + t * dx
        val py = ay + t * dy
        return sqrt(px * px + py * py)
    }

    fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lon2 - lon1)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        val theta = Math.toDegrees(atan2(y, x))
        return ((theta + 360.0) % 360.0).toFloat()
    }

    fun shortestSignedAngleDeltaDegrees(fromDeg: Float, toDeg: Float): Float {
        var diff = ((toDeg - fromDeg + 540f) % 360f) - 180f
        if (diff < -180f) diff += 360f
        return diff
    }

    fun shortestAngleDiffDegrees(a: Float, b: Float): Float =
        abs(shortestSignedAngleDeltaDegrees(b, a))

    fun projectPointMeters(
        lat: Double,
        lon: Double,
        bearingDegrees: Float,
        distanceMeters: Double
    ): Pair<Double, Double> {
        val rad = Math.toRadians(bearingDegrees.toDouble())
        val metersPerDegLat = 111_320.0
        val metersPerDegLon = (111_320.0 * cos(Math.toRadians(lat))).coerceAtLeast(1000.0)
        val dLat = (distanceMeters * cos(rad)) / metersPerDegLat
        val dLon = (distanceMeters * sin(rad)) / metersPerDegLon
        return (lat + dLat) to (lon + dLon)
    }

    /**
     * Walks [offsetIntoSegmentMeters] forward along [route] starting from the point closest to
     * ([anchorLat], [anchorLon]) so a wrong-way block circle sits cleanly INSIDE the target street
     * rather than overlapping the intersection corner. Returns (lat, lon, directionBearing).
     */
    fun computeForwardBlockPointOnRoute(
        route: OfflineRouteResult,
        anchorLat: Double,
        anchorLon: Double,
        offsetIntoSegmentMeters: Double = 30.0
    ): Triple<Double, Double, Float>? {
        val points = route.routePoints
        if (points.size < 2) return null
        val cumulative = computeCumulativeDistances(points)
        val total = cumulative.lastOrNull() ?: return null
        if (total < 12.0) return null

        val snap = analyzePositionOnRoute(anchorLat, anchorLon, route)
        val targetDist = (snap.distanceAlongRouteMeters + offsetIntoSegmentMeters)
            .coerceAtMost((total - 6.0).coerceAtLeast(snap.distanceAlongRouteMeters))
        if (targetDist <= snap.distanceAlongRouteMeters + 4.0) return null

        val sample = samplePointAtDistance(points, cumulative, targetDist, lookAheadMetersForBearing = 10.0)
        return Triple(sample.latitude, sample.longitude, sample.bearingDegrees)
    }
}


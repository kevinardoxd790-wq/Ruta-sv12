package com.example

import com.example.map.OfflineRouteResult
import com.example.map.RouteLevelSpan
import com.example.map.RouteProfile
import com.example.map.RouteRoadLevel
import com.example.util.RouteGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.model.LatLong

class RouteLevelSeparationTest {

    private fun buildSampleRoute(
        points: List<LatLong>,
        levelSpans: List<RouteLevelSpan> = emptyList()
    ): OfflineRouteResult {
        val cum = RouteGeometry.computeCumulativeDistances(points)
        return OfflineRouteResult(
            profile = RouteProfile.CAR,
            origin = points.first(),
            destination = points.last(),
            routePoints = points,
            offRoadTailPoints = emptyList(),
            offRoadTailMeters = 0.0,
            totalDistanceMeters = cum.lastOrNull() ?: 0.0,
            totalTimeMillis = 60_000L,
            steps = emptyList(),
            levelSpans = levelSpans
        )
    }

    @Test
    fun headingAwareSnapPrefersAlignedUnderpassOverPerpendicularBridge() {
        // Segment 0: east-west road (heading ~90 deg) passing near (13.7000, -89.2200)
        // Segment 1: north-south overpass (heading ~0 deg) crossing slightly closer to the test point
        val points = listOf(
            LatLong(13.70000, -89.22050),
            LatLong(13.70000, -89.21950),
            LatLong(13.69950, -89.22000),
            LatLong(13.70050, -89.22000)
        )
        val route = buildSampleRoute(points)

        // Position is ~2 m north of the E-W street and right on the N-S line (0 m from seg 2)
        val snap = RouteGeometry.analyzePositionOnRoute(
            lat = 13.70002,
            lon = -89.22000,
            route = route,
            headingDegrees = 90f
        )

        assertEquals("Heading ~90° should lock onto the E-W segment (0)", 0, snap.nearestSegmentIndex)
        assertTrue("Reported distance should remain physical distance (~2.2 m)", snap.distanceToRouteMeters in 1.0..5.0)
    }

    @Test
    fun buildRemainingLeveledSegmentsSplitsTunnelNormalAndBridgeCleanly() {
        val points = listOf(
            LatLong(13.7000, -89.2200),
            LatLong(13.7000, -89.2190), // edge 0: NORMAL
            LatLong(13.7000, -89.2180), // edge 1: TUNNEL
            LatLong(13.7000, -89.2170), // edge 2: NORMAL
            LatLong(13.7000, -89.2160), // edge 3: BRIDGE
            LatLong(13.7000, -89.2150)  // edge 4: NORMAL
        )
        val cum = RouteGeometry.computeCumulativeDistances(points)
        val spans = listOf(
            RouteLevelSpan(fromPointIndex = 1, toPointIndex = 2, level = RouteRoadLevel.TUNNEL),
            RouteLevelSpan(fromPointIndex = 3, toPointIndex = 4, level = RouteRoadLevel.BRIDGE)
        )

        val fullSegments = RouteGeometry.buildRemainingLeveledSegments(points, cum, spans, 0.0)
        assertEquals(
            listOf(
                RouteRoadLevel.NORMAL,
                RouteRoadLevel.TUNNEL,
                RouteRoadLevel.NORMAL,
                RouteRoadLevel.BRIDGE,
                RouteRoadLevel.NORMAL
            ),
            fullSegments.map { it.level }
        )
        assertTrue(fullSegments.all { it.points.size == 2 })

        // Trimmed to midpoint of the tunnel edge should begin with TUNNEL
        val midTunnelDist = (cum[1] + cum[2]) / 2.0
        val trimmed = RouteGeometry.buildRemainingLeveledSegments(points, cum, spans, midTunnelDist)
        assertEquals(
            listOf(
                RouteRoadLevel.TUNNEL,
                RouteRoadLevel.NORMAL,
                RouteRoadLevel.BRIDGE,
                RouteRoadLevel.NORMAL
            ),
            trimmed.map { it.level }
        )
    }

    @Test
    fun evaluateRouteLevelCueDetectsApproachingInsideAndClearStates() {
        val points = listOf(
            LatLong(13.7000, -89.2200),
            LatLong(13.7000, -89.2180), // ~216 m normal
            LatLong(13.7000, -89.2170), // ~108 m tunnel
            LatLong(13.7000, -89.2150)  // ~216 m normal
        )
        val cum = RouteGeometry.computeCumulativeDistances(points)
        val route = buildSampleRoute(
            points,
            listOf(RouteLevelSpan(fromPointIndex = 1, toPointIndex = 2, level = RouteRoadLevel.TUNNEL))
        )

        // Far away (> 130 m before tunnel)
        assertNull(RouteGeometry.evaluateRouteLevelCue(route, cum, 10.0, lookAheadMeters = 130.0))

        // Approaching (80 m before tunnel)
        val approaching = RouteGeometry.evaluateRouteLevelCue(route, cum, cum[1] - 80.0, lookAheadMeters = 130.0)
        assertNotNull(approaching)
        assertEquals(RouteRoadLevel.TUNNEL, approaching!!.level)
        assertTrue(approaching.isApproaching)
        assertEquals(80.0, approaching.distanceMeters, 1.0)

        // Inside tunnel
        val inside = RouteGeometry.evaluateRouteLevelCue(route, cum, (cum[1] + cum[2]) / 2.0, lookAheadMeters = 130.0)
        assertNotNull(inside)
        assertEquals(RouteRoadLevel.TUNNEL, inside!!.level)
        assertFalse(inside.isApproaching)

        // Past tunnel
        assertNull(RouteGeometry.evaluateRouteLevelCue(route, cum, cum[2] + 10.0, lookAheadMeters = 130.0))
    }

    @Test
    fun overpassCueDetectsLeftTurnPlaceNameAndEntryArrow() {
        // Approach heading East (90°), then turn North (0° = LEFT) onto a bridge/overpass
        val points = listOf(
            LatLong(13.70000, -89.22120),
            LatLong(13.70000, -89.22020), // ~108 m eastbound approach
            LatLong(13.70090, -89.22020), // ~100 m northbound BRIDGE (left turn)
            LatLong(13.70180, -89.22020)  // ~100 m normal exit
        )
        val cum = RouteGeometry.computeCumulativeDistances(points)
        val step = com.example.map.RouteStep(
            index = 0,
            sign = -2,
            instructionText = "Gira a la izquierda",
            streetName = "Bulevar Los Próceres",
            distanceMeters = 100.0,
            timeMillis = 15_000L,
            lat = 13.70002,
            lon = -89.22020
        )
        val route = OfflineRouteResult(
            profile = RouteProfile.CAR,
            origin = points.first(),
            destination = points.last(),
            routePoints = points,
            offRoadTailPoints = emptyList(),
            offRoadTailMeters = 0.0,
            totalDistanceMeters = cum.last(),
            totalTimeMillis = 60_000L,
            steps = listOf(step),
            levelSpans = listOf(RouteLevelSpan(fromPointIndex = 1, toPointIndex = 2, level = RouteRoadLevel.BRIDGE))
        )

        val cue = RouteGeometry.evaluateRouteLevelCue(route, cum, cum[1] - 70.0, lookAheadMeters = 130.0)
        assertNotNull(cue)
        assertEquals(RouteRoadLevel.BRIDGE, cue!!.level)
        assertTrue(cue.isApproaching)
        assertEquals(com.example.util.RouteLevelTurnDirection.LEFT, cue.turnDirection)
        assertEquals("Bulevar Los Próceres", cue.placeName)

        val arrowsBefore = RouteGeometry.buildUpcomingOverpassArrows(route, cum, startDistanceMeters = 10.0)
        assertEquals(1, arrowsBefore.size)
        assertEquals(com.example.util.RouteLevelTurnDirection.LEFT, arrowsBefore.first().turnDirection)
        assertTrue("Bridge heading north should be near 0°/360°", arrowsBefore.first().bearingDegrees < 10f || arrowsBefore.first().bearingDegrees > 350f)

        val arrowsAfter = RouteGeometry.buildUpcomingOverpassArrows(route, cum, startDistanceMeters = cum[2] + 5.0)
        assertTrue("Past overpass arrow should disappear after exiting bridge", arrowsAfter.isEmpty())
    }

    @Test
    fun maneuverBendArrowHugsTurnCornerOnlyWhenWithinLookAhead() {
        // Northbound straight road turning RIGHT (East) onto 17 Av. Sur
        val points = listOf(
            LatLong(13.69200, -89.22000),
            LatLong(13.69800, -89.22000), // ~668 m north
            LatLong(13.69800, -89.21900)  // ~108 m east (90° right turn)
        )
        val cum = RouteGeometry.computeCumulativeDistances(points)
        val route = OfflineRouteResult(
            profile = RouteProfile.CAR,
            origin = points.first(),
            destination = points.last(),
            routePoints = points,
            offRoadTailPoints = emptyList(),
            offRoadTailMeters = 0.0,
            totalDistanceMeters = cum.last(),
            totalTimeMillis = 90_000L,
            steps = listOf(
                com.example.map.RouteStep(0, com.graphhopper.util.Instruction.CONTINUE_ON_STREET, "Continúa", "17 Av. Norte", 668.0, 60_000L, 13.69200, -89.22000),
                com.example.map.RouteStep(1, com.graphhopper.util.Instruction.TURN_RIGHT, "Gira a la derecha", "17 Av. Sur", 108.0, 20_000L, 13.69800, -89.22000),
                com.example.map.RouteStep(2, com.graphhopper.util.Instruction.FINISH, "Llega", "", 0.0, 0L, 13.69800, -89.21900)
            )
        )

        // Too far away (> 650 m) -> no arrow clutter on map
        assertNull(
            RouteGeometry.buildUpcomingManeuverBendArrow(
                route = route,
                cumulativeDistances = cum,
                activeStepIndex = 0,
                startDistanceMeters = 0.0
            )
        )

        // Approaching corner (~180 m before turn) -> arrow hugs exact corner vertex!
        val approachingStart = cum[1] - 180.0
        val arrow = RouteGeometry.buildUpcomingManeuverBendArrow(
            route = route,
            cumulativeDistances = cum,
            activeStepIndex = 0,
            startDistanceMeters = approachingStart
        )
        assertNotNull(arrow)
        assertEquals("17 Av. Sur", arrow!!.streetName)
        assertTrue("Arrow should bend through at least 3 points (incoming, corner, outgoing)", arrow.points.size >= 3)
        assertTrue("Outgoing tip bearing should point East (~90°)", arrow.headTipBearingDegrees in 80f..100f)
    }
}

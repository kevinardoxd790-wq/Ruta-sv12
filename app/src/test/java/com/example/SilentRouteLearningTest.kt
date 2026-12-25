package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CachedRouteRepository
import com.example.map.OfflineRouteResult
import com.example.map.RouteProfile
import com.example.map.RouteStep
import com.example.util.RecordedTrackPoint
import com.example.util.SilentRouteLearner
import com.graphhopper.util.Instruction
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mapsforge.core.model.LatLong
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SilentRouteLearningTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: CachedRouteRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = CachedRouteRepository(db.cachedRouteDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `appendTrackPoint filters noise close fixes and teleports`() {
        val track = mutableListOf<RecordedTrackPoint>()

        // First good point accepted
        assertTrue(SilentRouteLearner.appendTrackPoint(track, RecordedTrackPoint(13.6980, -89.2180, 1000L, 10f)))
        // Inaccurate fix rejected
        assertFalse(SilentRouteLearner.appendTrackPoint(track, RecordedTrackPoint(13.6990, -89.2180, 4000L, 50f)))
        // Too close (< 18m) rejected
        assertFalse(SilentRouteLearner.appendTrackPoint(track, RecordedTrackPoint(13.69805, -89.2180, 4000L, 8f)))
        // Impossible teleport rejected (> 80 m/s)
        assertFalse(SilentRouteLearner.appendTrackPoint(track, RecordedTrackPoint(13.7500, -89.2180, 5000L, 8f)))
        // Valid next point (~110m north) accepted
        assertTrue(SilentRouteLearner.appendTrackPoint(track, RecordedTrackPoint(13.6990, -89.2180, 12_000L, 8f)))
        assertEquals(2, track.size)
    }

    @Test
    fun `deviation detector distinguishes same corridor vs alternate street`() {
        val suggested = OfflineRouteResult(
            profile = RouteProfile.CAR,
            origin = LatLong(13.6900, -89.2000),
            destination = LatLong(13.7000, -89.2000),
            routePoints = listOf(
                LatLong(13.6900, -89.2000),
                LatLong(13.6950, -89.2000),
                LatLong(13.7000, -89.2000)
            ),
            offRoadTailPoints = emptyList(),
            offRoadTailMeters = 0.0,
            totalDistanceMeters = 1110.0,
            totalTimeMillis = 120_000L,
            steps = emptyList()
        )

        val samePath = listOf(
            RecordedTrackPoint(13.6900, -89.2000, 0L, 6f),
            RecordedTrackPoint(13.6925, -89.2001, 20_000L, 6f),
            RecordedTrackPoint(13.6950, -89.1999, 40_000L, 6f),
            RecordedTrackPoint(13.6975, -89.2001, 60_000L, 6f),
            RecordedTrackPoint(13.7000, -89.2000, 80_000L, 6f)
        )
        assertFalse(SilentRouteLearner.isSignificantlyDifferentFromRoute(samePath, suggested))

        // Alternate parallel avenue ~200m east
        val alternatePath = listOf(
            RecordedTrackPoint(13.6900, -89.2000, 0L, 6f),
            RecordedTrackPoint(13.6925, -89.1982, 20_000L, 6f),
            RecordedTrackPoint(13.6950, -89.1982, 40_000L, 6f),
            RecordedTrackPoint(13.6975, -89.1982, 60_000L, 6f),
            RecordedTrackPoint(13.7000, -89.2000, 80_000L, 6f)
        )
        assertTrue(SilentRouteLearner.isSignificantlyDifferentFromRoute(alternatePath, suggested))
    }

    @Test
    fun `isDuplicateRoute keeps distinct corridors of similar length`() {
        val routeA = OfflineRouteResult(
            profile = RouteProfile.CAR,
            origin = LatLong(13.6900, -89.2000),
            destination = LatLong(13.7000, -89.2000),
            routePoints = listOf(
                LatLong(13.6900, -89.2000),
                LatLong(13.6950, -89.2020),
                LatLong(13.7000, -89.2000)
            ),
            offRoadTailPoints = emptyList(),
            offRoadTailMeters = 0.0,
            totalDistanceMeters = 1200.0,
            totalTimeMillis = 120_000L,
            steps = emptyList()
        )
        val routeB = routeA.copy(
            routePoints = listOf(
                LatLong(13.6900, -89.2000),
                LatLong(13.6950, -89.1980),
                LatLong(13.7000, -89.2000)
            )
        )
        val routeACopy = routeA.copy()

        assertFalse(SilentRouteLearner.isDuplicateRoute(routeA, routeB))
        assertTrue(SilentRouteLearner.isDuplicateRoute(routeA, routeACopy))
    }

    @Test
    fun `fallback driven route builds valid steps ending with FINISH`() {
        val pts = listOf(
            LatLong(13.6900, -89.2000),
            LatLong(13.6920, -89.2000),
            LatLong(13.6920, -89.1980),
            LatLong(13.6940, -89.1980)
        )
        val built = SilentRouteLearner.buildFallbackDrivenRoute(pts, RouteProfile.CAR, 90_000L)
        assertTrue(built.totalDistanceMeters > 500.0)
        assertTrue(built.steps.size >= 2)
        assertEquals(Instruction.FINISH, built.steps.last().sign)
    }

    @Test
    fun `preferred driven route survives cache trimming and matches across nearby coordinates`() = runBlocking {
        val learnedRoute = OfflineRouteResult(
            profile = RouteProfile.CAR,
            origin = LatLong(13.69000, -89.20000),
            destination = LatLong(13.70000, -89.20000),
            routePoints = listOf(
                LatLong(13.69000, -89.20000),
                LatLong(13.69500, -89.19800),
                LatLong(13.70000, -89.20000)
            ),
            offRoadTailPoints = emptyList(),
            offRoadTailMeters = 0.0,
            totalDistanceMeters = 1320.0,
            totalTimeMillis = 150_000L,
            steps = listOf(
                RouteStep(0, Instruction.CONTINUE_ON_STREET, "Continúa", "Alameda Roosevelt", 1320.0, 150_000L, 13.69, -89.20),
                RouteStep(1, Instruction.FINISH, "Destino", "", 0.0, 0L, 13.70, -89.20)
            )
        )

        repository.saveUserDrivenRouteSilently(learnedRoute, "Chamba")

        // Fill regular cache past MAX_CACHED_ROUTES (80) to trigger trimOldest
        for (i in 1..90) {
            val offset = i * 0.01
            val regular = learnedRoute.copy(
                origin = LatLong(13.50 + offset, -89.10),
                destination = LatLong(13.51 + offset, -89.10),
                routePoints = listOf(LatLong(13.50 + offset, -89.10), LatLong(13.51 + offset, -89.10))
            )
            repository.saveRouteSilently(regular, "Dest $i", emptyList())
        }

        // Slightly offset origin (~45m) and destination (~35m) should still match
        val matched = repository.findPreferredDrivenRoute(
            startLat = 13.6904,
            startLon = -89.2001,
            endLat = 13.7003,
            endLon = -89.2001,
            profile = RouteProfile.CAR
        )
        assertNotNull(matched)
        assertEquals(1320.0, matched?.totalDistanceMeters ?: 0.0, 0.1)
        assertEquals("Alameda Roosevelt", matched?.corridorSummary)

        // Different profile should NOT match
        val wrongProfile = repository.findPreferredDrivenRoute(
            startLat = 13.6904,
            startLon = -89.2001,
            endLat = 13.7003,
            endLon = -89.2001,
            profile = RouteProfile.FOOT
        )
        assertNull(wrongProfile)

        // Saving a newer driven route for the same pair replaces the old one cleanly
        val updatedRoute = learnedRoute.copy(
            totalDistanceMeters = 1180.0,
            totalTimeMillis = 135_000L
        )
        repository.saveUserDrivenRouteSilently(updatedRoute, "Chamba")
        val reloaded = repository.findPreferredDrivenRoute(
            startLat = 13.6904,
            startLon = -89.2001,
            endLat = 13.7003,
            endLon = -89.2001,
            profile = RouteProfile.CAR
        )
        assertEquals(1180.0, reloaded?.totalDistanceMeters ?: 0.0, 0.1)
        assertEquals(1, db.cachedRouteDao().getUserDrivenRoutes().size)
    }
}

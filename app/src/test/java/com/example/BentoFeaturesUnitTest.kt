package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.RouteHistoryEntity
import com.example.map.RouteProfile
import com.example.navigation.OfflineNavigationController
import com.example.ui.SpeedAlertOptions
import com.example.ui.VehicleMarkerColor
import com.example.ui.VehicleMarkerStyle
import com.example.util.TripStatsCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BentoFeaturesUnitTest {

    @Test
    fun `trip stats computes monthly totals and favorite destination accurately`() {
        val now = System.currentTimeMillis()
        val oldMillis = now - 45L * 24L * 60L * 60L * 1000L
        val history = listOf(
            RouteHistoryEntity(1, "Mi GPS", 13.69, -89.20, "Chamba", 13.70, -89.21, "CAR", 5200.0, 600_000L, now - 10_000L),
            RouteHistoryEntity(2, "Mi GPS", 13.69, -89.20, "chamba", 13.70, -89.21, "MOTO", 4800.0, 480_000L, now - 5_000L),
            RouteHistoryEntity(3, "Chamba", 13.70, -89.21, "Casita", 13.69, -89.20, "CAR", 5000.0, 540_000L, oldMillis)
        )

        val summary = TripStatsCalculator.compute(history, nowMillis = now)
        assertEquals(3, summary.totalTrips)
        assertEquals(2, summary.monthTrips)
        assertEquals(15.0, summary.totalKm, 0.01)
        assertEquals(10.0, summary.monthKm, 0.01)
        assertEquals("Chamba", summary.favoriteDestination)
        assertEquals(2, summary.favoriteDestinationCount)
        assertEquals("10.0 km", TripStatsCalculator.formatKm(summary.monthKm))
    }

    @Test
    fun `empty trip stats return clean zero values`() {
        val summary = TripStatsCalculator.compute(emptyList())
        assertEquals(0, summary.totalTrips)
        assertEquals(0, summary.monthTrips)
        assertEquals(0.0, summary.totalKm, 0.001)
        assertNull(summary.favoriteDestination)
    }

    @Test
    fun `moto profile reuses car graph and counts as motorized`() {
        assertEquals("car", RouteProfile.MOTO.ghName)
        assertTrue(RouteProfile.MOTO.isMotorized)
        assertTrue(RouteProfile.CAR.isMotorized)
        assertFalse(RouteProfile.FOOT.isMotorized)
    }

    @Test
    fun `vehicle style color and speed alert preferences persist cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(VehicleMarkerStyle.ARROW, VehicleMarkerStyle.fromId("unknown"))
        assertEquals(VehicleMarkerColor.BLUE, VehicleMarkerColor.fromId("unknown"))

        OfflineNavigationController.saveVehicleMarkerStyle(context, VehicleMarkerStyle.MOTO)
        OfflineNavigationController.saveVehicleMarkerColor(context, VehicleMarkerColor.EMERALD)
        OfflineNavigationController.saveSpeedAlertEnabled(context, false)
        OfflineNavigationController.saveSpeedAlertOffsetKmh(context, 15)

        assertEquals(VehicleMarkerStyle.MOTO, OfflineNavigationController.loadVehicleMarkerStyle(context))
        assertEquals(VehicleMarkerColor.EMERALD, OfflineNavigationController.loadVehicleMarkerColor(context))
        assertFalse(OfflineNavigationController.loadSpeedAlertEnabled(context))
        assertEquals(15, OfflineNavigationController.loadSpeedAlertOffsetKmh(context))
        assertTrue(SpeedAlertOptions.offsetsKmh.contains(15))
    }
}

package com.example

import android.Manifest
import android.app.Application
import androidx.car.app.HandshakeInfo
import androidx.car.app.model.Distance
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.SearchTemplate
import androidx.car.app.navigation.model.Maneuver
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.testing.TestCarContext
import androidx.car.app.versioning.CarAppApiLevels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.test.core.app.ApplicationProvider
import com.example.auto.CarManeuverMapper
import com.example.auto.CarMapSurfaceController
import com.example.auto.CarNavigationScreen
import com.example.auto.CarSavedPlacesScreen
import com.example.auto.CarSearchScreen
import com.example.auto.RutaSvCarAppService
import com.example.map.OfflineRouteResult
import com.example.map.RouteProfile
import com.example.map.RouteStep
import com.example.navigation.OfflineNavigationController
import com.example.ui.MainUiState
import com.example.ui.SelectedPoint
import com.graphhopper.util.Instruction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mapsforge.core.model.LatLong
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AndroidAutoIntegrationTest {

    private class FakeOwners : LifecycleOwner, SavedStateRegistryOwner {
        private val lifecycleRegistry = LifecycleRegistry(this)
        private val savedStateController = SavedStateRegistryController.create(this)

        init {
            savedStateController.performAttach()
            savedStateController.performRestore(null)
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
        }

        override val lifecycle: Lifecycle
            get() = lifecycleRegistry

        override val savedStateRegistry: SavedStateRegistry
            get() = savedStateController.savedStateRegistry
    }

    @Test
    fun carManeuverMapperConvertsDistancesAndSigns() {
        val shortDist = CarManeuverMapper.toDistance(348.0)
        assertEquals(Distance.UNIT_METERS, shortDist.displayUnit)
        assertEquals(350.0, shortDist.displayDistance, 0.01)

        val longDist = CarManeuverMapper.toDistance(2380.0)
        assertEquals(Distance.UNIT_KILOMETERS_P1, longDist.displayUnit)
        assertEquals(2.4, longDist.displayDistance, 0.01)

        assertEquals(Maneuver.TYPE_TURN_NORMAL_LEFT, CarManeuverMapper.toManeuverType(Instruction.TURN_LEFT))
        assertEquals(Maneuver.TYPE_TURN_NORMAL_RIGHT, CarManeuverMapper.toManeuverType(Instruction.TURN_RIGHT))
        assertEquals(Maneuver.TYPE_ROUNDABOUT_ENTER_CCW, CarManeuverMapper.toManeuverType(Instruction.USE_ROUNDABOUT))
        assertEquals(Maneuver.TYPE_DESTINATION, CarManeuverMapper.toManeuverType(Instruction.FINISH))
        assertEquals(R.drawable.ic_car_turn_left, CarManeuverMapper.toIconResId(Instruction.TURN_LEFT))
        assertEquals(R.drawable.ic_car_flag, CarManeuverMapper.toIconResId(Instruction.FINISH))
    }

    @Test
    fun carManeuverMapperBuildsRoutingInfoAndTrip() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val carContext = TestCarContext.createCarContext(app)

        val steps = listOf(
            RouteStep(0, Instruction.CONTINUE_ON_STREET, "Continúa por Alameda Roosevelt", "Alameda Roosevelt", 200.0, 20_000L, 13.698, -89.210),
            RouteStep(1, Instruction.TURN_RIGHT, "Gira a la derecha hacia Blvd. Los Próceres", "Blvd. Los Próceres", 450.0, 45_000L, 13.685, -89.220),
            RouteStep(2, Instruction.FINISH, "Llegaste a tu destino", "", 0.0, 0L, 13.679, -89.235)
        )
        val route = OfflineRouteResult(
            profile = RouteProfile.CAR,
            origin = LatLong(13.698, -89.210),
            destination = LatLong(13.679, -89.235),
            routePoints = listOf(LatLong(13.698, -89.210), LatLong(13.685, -89.220), LatLong(13.679, -89.235)),
            offRoadTailPoints = emptyList(),
            offRoadTailMeters = 0.0,
            totalDistanceMeters = 1400.0,
            totalTimeMillis = 120_000L,
            steps = steps
        )
        val state = MainUiState(
            destination = SelectedPoint(13.679, -89.235, "Multiplaza"),
            routeResult = route,
            isNavigating = true,
            activeStepIndex = 0,
            distanceToNextTurnMeters = 180.0,
            remainingDistanceMeters = 1400.0,
            remainingTimeMillis = 120_000L,
            currentRoadName = "Alameda Roosevelt"
        )

        val routingInfo = CarManeuverMapper.buildRoutingInfo(carContext, state)
        assertNotNull(routingInfo)
        assertEquals(Maneuver.TYPE_TURN_NORMAL_RIGHT, routingInfo!!.currentStep?.maneuver?.type)
        assertEquals(Maneuver.TYPE_DESTINATION, routingInfo.nextStep?.maneuver?.type)

        val trip = CarManeuverMapper.buildTrip(carContext, state)
        assertNotNull(trip)
        assertEquals(1, trip!!.destinations.size)
        assertEquals("Multiplaza", trip.destinations.first().name?.toString())
        assertEquals("Alameda Roosevelt", trip.currentRoad?.toString())
    }

    @Test
    fun carAppServiceAndScreensBuildValidTemplates() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val service = Robolectric.setupService(RutaSvCarAppService::class.java)
        assertNotNull(service.createHostValidator())

        val carContext = TestCarContext.createCarContext(app)
        carContext.updateHandshakeInfo(
            HandshakeInfo("com.google.android.projection.gearhead", CarAppApiLevels.getLatest())
        )
        val controller = OfflineNavigationController.getInstance(app)
        val owners = FakeOwners()
        val surfaceController = CarMapSurfaceController(carContext, controller, owners, owners)

        // Initially without GPS permission -> prompts for GPS or lets user continue
        val navScreen = CarNavigationScreen(carContext, controller, surfaceController)
        val initialTemplate = navScreen.onGetTemplate()
        assertTrue(initialTemplate is MessageTemplate || initialTemplate is NavigationTemplate)

        // Grant GPS permission -> returns full NavigationTemplate with ActionStrip + MapActionStrip
        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        controller.refreshLocationPermission()
        val navTemplate = navScreen.onGetTemplate() as NavigationTemplate
        assertNotNull(navTemplate.actionStrip)
        assertNotNull(navTemplate.mapActionStrip)

        val searchScreen = CarSearchScreen(carContext, controller)
        val searchTemplate = searchScreen.onGetTemplate() as SearchTemplate
        assertNotNull(searchTemplate.itemList)
        assertTrue(searchTemplate.itemList!!.items.isNotEmpty())

        val savedScreen = CarSavedPlacesScreen(carContext, controller)
        val listTemplate = savedScreen.onGetTemplate() as ListTemplate
        assertNotNull(listTemplate.singleList)
        assertTrue(listTemplate.singleList!!.items.isNotEmpty())

        val session = service.onCreateSession()
        assertNotNull(session)
    }
}

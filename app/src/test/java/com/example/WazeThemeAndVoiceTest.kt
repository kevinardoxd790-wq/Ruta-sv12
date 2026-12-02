package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.OfflineVoiceNavigator
import com.example.map.OfflineRouteResult
import com.example.map.RouteProfile
import com.example.map.RouteStep
import com.graphhopper.util.Instruction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.mapsforge.core.model.LatLong
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.rendertheme.AssetsRenderTheme
import org.mapsforge.map.model.DisplayModel
import org.mapsforge.map.rendertheme.rule.RenderThemeHandler
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WazeThemeAndVoiceTest {

    @Test
    fun wazeLightAndNightXmlThemesParseWithMapsforgeRenderThemeHandler() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        AndroidGraphicFactory.createInstance(app)
        val displayModel = DisplayModel()

        val lightTheme = AssetsRenderTheme(app.assets, "", "themes/waze_light_theme.xml")
        val compiledLight = RenderThemeHandler.getRenderTheme(
            AndroidGraphicFactory.INSTANCE,
            displayModel,
            lightTheme
        )
        assertNotNull(compiledLight)
        compiledLight.destroy()

        val nightTheme = AssetsRenderTheme(app.assets, "", "themes/waze_night_theme.xml")
        val compiledNight = RenderThemeHandler.getRenderTheme(
            AndroidGraphicFactory.INSTANCE,
            displayModel,
            nightTheme
        )
        assertNotNull(compiledNight)
        compiledNight.destroy()
    }

    @Test
    fun roundMetersForSpeechFormatsNaturalSpanishDistances() {
        assertEquals("30 metros", OfflineVoiceNavigator.roundMetersForSpeech(32.0))
        assertEquals("125 metros", OfflineVoiceNavigator.roundMetersForSpeech(121.0))
        assertEquals("350 metros", OfflineVoiceNavigator.roundMetersForSpeech(348.0))
        assertEquals("1 kilómetro", OfflineVoiceNavigator.roundMetersForSpeech(1020.0))
        assertEquals("2.4 kilómetros", OfflineVoiceNavigator.roundMetersForSpeech(2380.0))
    }

    @Test
    fun offlineVoiceNavigatorHandlesProgressAndResetWithoutErrors() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val navigator = OfflineVoiceNavigator(context)
        val route = OfflineRouteResult(
            profile = RouteProfile.CAR,
            origin = LatLong(13.7000, -89.2400),
            destination = LatLong(13.7089, -89.2422),
            routePoints = listOf(
                LatLong(13.7000, -89.2400),
                LatLong(13.7040, -89.2400),
                LatLong(13.7089, -89.2422)
            ),
            offRoadTailPoints = emptyList(),
            offRoadTailMeters = 0.0,
            totalDistanceMeters = 1050.0,
            totalTimeMillis = 120_000L,
            steps = listOf(
                RouteStep(0, Instruction.CONTINUE_ON_STREET, "Continúa por Paseo Escalón", "Paseo General Escalón", 450.0, 45_000L, 13.7000, -89.2400),
                RouteStep(1, Instruction.TURN_LEFT, "Gira a la izquierda hacia 89 Av. Norte", "89 Avenida Norte", 600.0, 75_000L, 13.7040, -89.2400),
                RouteStep(2, Instruction.FINISH, "Llegaste a Torre Futura", "", 0.0, 0L, 13.7089, -89.2422)
            )
        )

        navigator.onNavigationProgress(route, activeStepIndex = 0, distanceToTurnMeters = 450.0, isNavigating = true, isVoiceEnabled = true)
        navigator.onNavigationProgress(route, activeStepIndex = 0, distanceToTurnMeters = 340.0, isNavigating = true, isVoiceEnabled = true)
        navigator.onNavigationProgress(route, activeStepIndex = 0, distanceToTurnMeters = 115.0, isNavigating = true, isVoiceEnabled = true)
        navigator.onNavigationProgress(route, activeStepIndex = 0, distanceToTurnMeters = 28.0, isNavigating = true, isVoiceEnabled = true)
        navigator.setVoiceEnabled(false)
        navigator.resetRouteState()
        navigator.shutdown()
    }
}

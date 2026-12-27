package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.OfflineVoiceNavigator
import com.example.audio.VoiceSpeechBackend
import com.example.map.OfflineRouteResult
import com.example.map.RouteProfile
import com.example.map.RouteStep
import com.example.ui.components.WazeLaneDirection
import com.example.ui.components.WazeLaneGuidanceModel
import com.graphhopper.util.Instruction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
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

    private class FakeSpeechBackend : VoiceSpeechBackend {
        val spokenTexts = mutableListOf<String>()
        val spokenIds = mutableListOf<String>()
        var currentlySpeaking = false
        var stopCount = 0
        private var finishedListener: ((String) -> Unit)? = null

        override fun setOnUtteranceFinished(listener: (String) -> Unit) {
            finishedListener = listener
        }

        override fun speak(text: String, utteranceId: String): Boolean {
            spokenTexts.add(text)
            spokenIds.add(utteranceId)
            currentlySpeaking = true
            return true
        }

        override fun isSpeaking(): Boolean = currentlySpeaking

        override fun stop() {
            stopCount++
            currentlySpeaking = false
        }

        override fun shutdown() {
            currentlySpeaking = false
        }

        fun finishCurrentUtterance() {
            val id = spokenIds.lastOrNull() ?: return
            currentlySpeaking = false
            finishedListener?.invoke(id)
        }
    }

    private fun sampleRoute(): OfflineRouteResult = OfflineRouteResult(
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
        val route = sampleRoute()

        navigator.onNavigationProgress(route, activeStepIndex = 0, distanceToTurnMeters = 450.0, isNavigating = true, isVoiceEnabled = true)
        navigator.onNavigationProgress(route, activeStepIndex = 0, distanceToTurnMeters = 340.0, isNavigating = true, isVoiceEnabled = true)
        navigator.onNavigationProgress(route, activeStepIndex = 0, distanceToTurnMeters = 115.0, isNavigating = true, isVoiceEnabled = true)
        navigator.onNavigationProgress(route, activeStepIndex = 0, distanceToTurnMeters = 28.0, isNavigating = true, isVoiceEnabled = true)
        navigator.setVoiceEnabled(false)
        navigator.resetRouteState()
        navigator.shutdown()
    }

    @Test
    fun voiceNavigatorDoesNotInterruptCurrentSpeechAndSpeaksUnpassedNextCueOnFinish() {
        val backend = FakeSpeechBackend()
        var nowMs = 1_000L
        val navigator = OfflineVoiceNavigator(backend) { nowMs }
        val route = sampleRoute()

        // Start near cue at 115 m before Turn 1
        navigator.onNavigationProgress(route, activeStepIndex = 0, distanceToTurnMeters = 115.0, isNavigating = true, isVoiceEnabled = true)
        assertEquals(1, backend.spokenTexts.size)
        assertTrue(backend.spokenTexts[0].contains("125 metros"))

        // Car reaches immediate turn point (30 m) while first phrase is STILL speaking -> do NOT cut it off
        nowMs += 800L
        navigator.onNavigationProgress(route, activeStepIndex = 0, distanceToTurnMeters = 30.0, isNavigating = true, isVoiceEnabled = true)
        assertEquals(1, backend.spokenTexts.size)
        assertEquals(0, backend.stopCount)

        // First phrase finishes and Turn 1 (30 m) has NOT been passed yet -> speak Turn 1 immediately
        backend.finishCurrentUtterance()
        assertEquals(2, backend.spokenTexts.size)
        assertEquals("Gira a la izquierda hacia 89 Avenida Norte.", backend.spokenTexts[1])
    }

    @Test
    fun voiceNavigatorSkipsPassedCueWhenCurrentSpeechFinishes() {
        val backend = FakeSpeechBackend()
        var nowMs = 1_000L
        val navigator = OfflineVoiceNavigator(backend) { nowMs }
        val route = sampleRoute()

        // Start near cue at 115 m before Turn 1
        navigator.onNavigationProgress(route, activeStepIndex = 0, distanceToTurnMeters = 115.0, isNavigating = true, isVoiceEnabled = true)
        assertEquals(1, backend.spokenTexts.size)

        // Car finishes turning onto step 1 BEFORE first utterance ends; next finish is only 60 m away (between windows)
        nowMs += 900L
        navigator.onNavigationProgress(route, activeStepIndex = 1, distanceToTurnMeters = 60.0, isNavigating = true, isVoiceEnabled = true)
        assertEquals(1, backend.spokenTexts.size)

        // First phrase ends: Turn 1 was already passed, and 60 m is past the near zone -> stays silent (never speaks late Turn 1)
        backend.finishCurrentUtterance()
        assertEquals(1, backend.spokenTexts.size)

        // When car reaches unpassed destination immediate cue (35 m), it speaks arrival cleanly
        navigator.onNavigationProgress(route, activeStepIndex = 1, distanceToTurnMeters = 35.0, isNavigating = true, isVoiceEnabled = true)
        assertEquals(2, backend.spokenTexts.size)
        assertEquals("Has llegado a tu destino.", backend.spokenTexts[1])
    }

    @Test
    fun wazeLaneGuidanceModelHighlightsActiveLaneAndDimsOthersAcrossTurns() {
        val straightStep = RouteStep(0, Instruction.CONTINUE_ON_STREET, "Continúa recto", "Alameda Roosevelt", 300.0, 30_000L, 13.7, -89.2)
        val rightStep = RouteStep(1, Instruction.TURN_RIGHT, "Gira a la derecha", "89 Av. Sur", 200.0, 20_000L, 13.7, -89.2)
        val leftStep = RouteStep(2, Instruction.TURN_LEFT, "Gira a la izquierda", "Calle La Mascota", 150.0, 15_000L, 13.7, -89.2)

        val straightLanes = WazeLaneGuidanceModel.forStep(straightStep, rightStep)
        assertEquals(3, straightLanes.size)
        assertFalse(straightLanes[0].isActive)
        assertTrue(straightLanes[1].isActive)
        assertEquals(WazeLaneDirection.STRAIGHT, straightLanes[1].direction)
        assertFalse(straightLanes[2].isActive)

        val rightLanes = WazeLaneGuidanceModel.forStep(rightStep, leftStep)
        assertEquals(3, rightLanes.size)
        assertFalse(rightLanes[0].isActive)
        assertFalse(rightLanes[1].isActive)
        assertTrue(rightLanes[2].isActive)
        assertEquals(WazeLaneDirection.RIGHT, rightLanes[2].direction)

        val leftLanes = WazeLaneGuidanceModel.forStep(leftStep, null)
        assertEquals(3, leftLanes.size)
        assertTrue(leftLanes[0].isActive)
        assertEquals(WazeLaneDirection.LEFT, leftLanes[0].direction)
        assertFalse(leftLanes[1].isActive)
        assertFalse(leftLanes[2].isActive)
    }

    @Test
    fun voiceNavigatorSpeaksAutomaticAlertWithCooldownAndDoesNotInterruptTurn() {
        val backend = FakeSpeechBackend()
        var nowMs = 1_000L
        val navigator = OfflineVoiceNavigator(backend) { nowMs }

        // Idle -> speaks automatic alert immediately
        navigator.speakAutomaticAlert("signal_1", "Semáforo adelante en 70 metros.", isVoiceEnabled = true)
        assertEquals(1, backend.spokenTexts.size)
        assertEquals("Semáforo adelante en 70 metros.", backend.spokenTexts[0])

        // While still speaking -> does not interrupt
        nowMs += 500L
        navigator.speakAutomaticAlert("speed_60", "Límite 60.", isVoiceEnabled = true)
        assertEquals(1, backend.spokenTexts.size)

        // Finish first alert; same key within 18s cooldown stays silent
        backend.finishCurrentUtterance()
        nowMs += 7_000L
        navigator.speakAutomaticAlert("signal_1", "Semáforo adelante en 40 metros.", isVoiceEnabled = true)
        assertEquals(1, backend.spokenTexts.size)

        // Different key after global 6s gap speaks cleanly
        navigator.speakAutomaticAlert("crossing_2", "Cruce peatonal adelante.", isVoiceEnabled = true)
        assertEquals(2, backend.spokenTexts.size)
        assertEquals("Cruce peatonal adelante.", backend.spokenTexts[1])
    }

    @Test
    fun classicVoiceSpeaksCleanRerouteAndDetourAnnouncements() {
        val backend = FakeSpeechBackend()
        val navigator = OfflineVoiceNavigator(backend) { 1_000L }

        navigator.speakRerouteAnnouncement(isVoiceEnabled = true)
        assertEquals(1, backend.spokenTexts.size)
        assertEquals("Recalculando ruta.", backend.spokenTexts[0])
        backend.finishCurrentUtterance()

        navigator.speakBlockedTurnDetour(isVoiceEnabled = true)
        assertEquals(2, backend.spokenTexts.size)
        assertEquals("Desvío listo, recalculando ruta.", backend.spokenTexts[1])
    }

    @Test
    fun voiceNavigatorAnnouncesEnteringNewStreetWhenNextTurnIsOver65mAway() {
        val backend = FakeSpeechBackend()
        val navigator = OfflineVoiceNavigator(backend) { 1_000L }
        val route = OfflineRouteResult(
            profile = RouteProfile.CAR,
            origin = LatLong(13.69, -89.22),
            destination = LatLong(13.70, -89.21),
            routePoints = emptyList(),
            offRoadTailPoints = emptyList(),
            offRoadTailMeters = 0.0,
            totalDistanceMeters = 700.0,
            totalTimeMillis = 60_000L,
            steps = listOf(
                RouteStep(0, Instruction.CONTINUE_ON_STREET, "Continúa", "17 Av. Norte", 250.0, 20_000L, 13.69, -89.22),
                RouteStep(1, Instruction.TURN_RIGHT, "Gira a la derecha", "17 Av. Sur", 220.0, 20_000L, 13.695, -89.22),
                RouteStep(2, Instruction.TURN_SLIGHT_RIGHT, "Desvíate", "CA-1", 230.0, 20_000L, 13.695, -89.21)
            )
        )

        // User turns onto 17 Av. Sur with 220 m until the highway deviation
        navigator.onNavigationProgress(
            route = route,
            activeStepIndex = 1,
            distanceToTurnMeters = 220.0,
            isNavigating = true,
            isVoiceEnabled = true
        )
        assertEquals(1, backend.spokenTexts.size)
        assertTrue(backend.spokenTexts[0].startsWith("Ahora en 17 Av. Sur."))
        assertTrue(backend.spokenTexts[0].contains("desvíate levemente a la derecha hacia CA-1."))

        // Same street shouldn't repeat after speech finishes
        backend.finishCurrentUtterance()
        navigator.onNavigationProgress(
            route = route,
            activeStepIndex = 1,
            distanceToTurnMeters = 200.0,
            isNavigating = true,
            isVoiceEnabled = true
        )
        assertEquals(1, backend.spokenTexts.size)
    }
}

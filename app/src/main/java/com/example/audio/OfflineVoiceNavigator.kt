package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.map.OfflineRouteResult
import com.example.map.RouteStep
import com.graphhopper.util.Instruction
import java.util.Locale
import kotlin.math.roundToInt

private enum class VoiceThreshold {
    START_SEGMENT,
    FAR_350,
    NEAR_120,
    IMMEDIATE_35
}

class OfflineVoiceNavigator(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var tts: TextToSpeech? = null
    @Volatile
    private var isReady: Boolean = false
    private var pendingUtterance: String? = null
    private var focusRequest: AudioFocusRequest? = null

    private var lastRouteRef: OfflineRouteResult? = null
    private val announcedByTargetStep = HashMap<Int, MutableSet<VoiceThreshold>>()

    init {
        runCatching {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    configureSpanishLocale()
                    isReady = true
                    pendingUtterance?.let { queued ->
                        pendingUtterance = null
                        speakNow(queued)
                    }
                }
            }.apply {
                setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        abandonAudioFocus()
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        abandonAudioFocus()
                    }
                })
            }
        }
    }

    private fun configureSpanishLocale() {
        val engine = tts ?: return
        val preferredLocales = listOf(
            Locale("es", "SV"),
            Locale("es", "419"),
            Locale("es", "MX"),
            Locale("es", "ES"),
            Locale("es")
        )
        for (locale in preferredLocales) {
            val res = engine.isLanguageAvailable(locale)
            if (res >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = locale
                break
            }
        }
        engine.setSpeechRate(1.02f)
    }

    fun onNavigationProgress(
        route: OfflineRouteResult?,
        activeStepIndex: Int,
        distanceToTurnMeters: Double,
        isNavigating: Boolean,
        isVoiceEnabled: Boolean
    ) {
        if (!isVoiceEnabled || !isNavigating || route == null || route.steps.isEmpty()) {
            return
        }

        val isNewRoute = lastRouteRef !== route
        if (isNewRoute) {
            lastRouteRef = route
            announcedByTargetStep.clear()
        }

        val clampedActive = activeStepIndex.coerceIn(0, route.steps.lastIndex)
        val targetIndex = if (clampedActive < route.steps.lastIndex) clampedActive + 1 else clampedActive
        val targetStep = route.steps[targetIndex]
        val currentStep = route.steps[clampedActive]

        val spokenSet = announcedByTargetStep.getOrPut(targetIndex) { mutableSetOf() }

        // 1. Immediate turn / arrival cue (<= 40 m)
        if (distanceToTurnMeters <= 40.0 && spokenSet.add(VoiceThreshold.IMMEDIATE_35)) {
            val phrase = if (targetStep.sign == Instruction.FINISH) {
                "Has llegado a tu destino."
            } else {
                buildManeuverPhrase(targetStep, now = true)
            }
            speak(phrase)
            return
        }

        // 2. Near cue (75 m .. 150 m)
        if (distanceToTurnMeters in 75.0..150.0 && spokenSet.add(VoiceThreshold.NEAR_120)) {
            val rounded = roundMetersForSpeech(distanceToTurnMeters)
            val phrase = if (targetStep.sign == Instruction.FINISH) {
                "En $rounded, llegarás a tu destino."
            } else {
                "En $rounded, ${buildManeuverPhrase(targetStep, now = false)}"
            }
            speak(phrase)
            return
        }

        // 3. Far cue (260 m .. 430 m)
        if (distanceToTurnMeters in 260.0..430.0 && spokenSet.add(VoiceThreshold.FAR_350)) {
            val rounded = roundMetersForSpeech(distanceToTurnMeters)
            val phrase = if (targetStep.sign == Instruction.FINISH) {
                "En $rounded, llegarás a tu destino."
            } else {
                "En $rounded, ${buildManeuverPhrase(targetStep, now = false)}"
            }
            speak(phrase)
            return
        }

        // 4. Segment start / route start cue when there is > 180m ahead
        if (distanceToTurnMeters > 180.0 && spokenSet.add(VoiceThreshold.START_SEGMENT)) {
            val rounded = roundMetersForSpeech(distanceToTurnMeters)
            val street = currentStep.streetName.takeIf { it.isNotBlank() }
            val phrase = if (isNewRoute) {
                val firstAction = if (street != null) {
                    "Continúa por $street durante $rounded"
                } else {
                    "Continúa recto durante $rounded"
                }
                if (targetStep.sign == Instruction.FINISH) {
                    "$firstAction hacia tu destino."
                } else {
                    "$firstAction, luego ${buildManeuverPhrase(targetStep, now = false)}"
                }
            } else {
                if (street != null) {
                    "Continúa recto por $street durante $rounded."
                } else {
                    "Continúa recto durante $rounded."
                }
            }
            speak(phrase)
        }
    }

    fun resetRouteState() {
        lastRouteRef = null
        announcedByTargetStep.clear()
        pendingUtterance = null
        runCatching { tts?.stop() }
        abandonAudioFocus()
    }

    fun setVoiceEnabled(enabled: Boolean) {
        if (!enabled) {
            pendingUtterance = null
            runCatching { tts?.stop() }
            abandonAudioFocus()
        }
    }

    fun shutdown() {
        pendingUtterance = null
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        abandonAudioFocus()
    }

    private fun speak(text: String) {
        if (!isReady) {
            pendingUtterance = text
            return
        }
        speakNow(text)
    }

    private fun speakNow(text: String) {
        val engine = tts ?: return
        requestAudioFocus()
        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
        }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "rutasv_${System.nanoTime()}")
    }

    private fun requestAudioFocus() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .build()
                focusRequest = req
                audioManager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        }
    }

    private fun abandonAudioFocus() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
        }
    }

    private fun buildManeuverPhrase(step: RouteStep, now: Boolean): String {
        val street = step.streetName.takeIf { it.isNotBlank() }
        val onto = if (street != null) " hacia $street" else ""
        val verb = when (step.sign) {
            Instruction.TURN_SLIGHT_LEFT -> "gira levemente a la izquierda$onto"
            Instruction.TURN_LEFT -> "gira a la izquierda$onto"
            Instruction.TURN_SHARP_LEFT -> "gira cerrado a la izquierda$onto"
            Instruction.TURN_SLIGHT_RIGHT -> "gira levemente a la derecha$onto"
            Instruction.TURN_RIGHT -> "gira a la derecha$onto"
            Instruction.TURN_SHARP_RIGHT -> "gira cerrado a la derecha$onto"
            Instruction.KEEP_LEFT -> "mantente a la izquierda$onto"
            Instruction.KEEP_RIGHT -> "mantente a la derecha$onto"
            Instruction.USE_ROUNDABOUT -> "entra en la rotonda$onto"
            Instruction.LEAVE_ROUNDABOUT -> "sal de la rotonda$onto"
            Instruction.U_TURN_LEFT, Instruction.U_TURN_RIGHT, Instruction.U_TURN_UNKNOWN ->
                "da vuelta en U$onto"
            Instruction.CONTINUE_ON_STREET -> if (street != null) "continúa recto por $street" else "continúa recto"
            Instruction.FINISH -> "llegarás a tu destino"
            else -> if (street != null) "continúa por $street" else "continúa recto"
        }
        return if (now) {
            verb.replaceFirstChar { it.uppercase() } + "."
        } else {
            "$verb."
        }
    }

    companion object {
        fun roundMetersForSpeech(meters: Double): String {
            return when {
                meters < 60.0 -> "${((meters / 10.0).roundToInt() * 10).coerceAtLeast(10)} metros"
                meters < 300.0 -> "${((meters / 25.0).roundToInt() * 25)} metros"
                meters < 1000.0 -> "${((meters / 50.0).roundToInt() * 50)} metros"
                else -> {
                    val km = meters / 1000.0
                    val roundedKm = (km * 10.0).roundToInt() / 10.0
                    if (roundedKm == 1.0) "1 kilómetro"
                    else String.format(Locale.US, "%.1f kilómetros", roundedKm)
                }
            }
        }
    }
}

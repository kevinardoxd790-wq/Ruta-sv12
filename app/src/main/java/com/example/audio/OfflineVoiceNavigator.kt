package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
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

private data class NavProgressSnapshot(
    val route: OfflineRouteResult,
    val activeStepIndex: Int,
    val distanceToTurnMeters: Double,
    val isNavigating: Boolean,
    val isVoiceEnabled: Boolean
)

internal interface VoiceSpeechBackend {
    fun setOnUtteranceFinished(listener: (String) -> Unit)
    fun speak(text: String, utteranceId: String): Boolean
    fun isSpeaking(): Boolean
    fun stop()
    fun shutdown()
}

private class AndroidTtsSpeechBackend(context: Context) : VoiceSpeechBackend {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var tts: TextToSpeech? = null
    @Volatile
    private var isReady: Boolean = false
    private var pendingUtterance: Pair<String, String>? = null
    private var focusRequest: AudioFocusRequest? = null
    @Volatile
    private var onFinishedListener: ((String) -> Unit)? = null

    init {
        runCatching {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    configureSpanishLocale()
                    isReady = true
                    val queued = synchronized(this) {
                        pendingUtterance.also { pendingUtterance = null }
                    }
                    if (queued != null) {
                        val started = speakNow(queued.first, queued.second)
                        if (!started) {
                            onFinishedListener?.invoke(queued.second)
                        }
                    }
                } else {
                    val failed = synchronized(this) {
                        pendingUtterance.also { pendingUtterance = null }
                    }
                    if (failed != null) {
                        onFinishedListener?.invoke(failed.second)
                    }
                }
            }.apply {
                setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit

                    override fun onDone(utteranceId: String?) {
                        abandonAudioFocus()
                        if (utteranceId != null) {
                            onFinishedListener?.invoke(utteranceId)
                        }
                    }

                    override fun onStop(utteranceId: String?, interrupted: Boolean) {
                        abandonAudioFocus()
                        if (utteranceId != null) {
                            onFinishedListener?.invoke(utteranceId)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        abandonAudioFocus()
                        if (utteranceId != null) {
                            onFinishedListener?.invoke(utteranceId)
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        abandonAudioFocus()
                        if (utteranceId != null) {
                            onFinishedListener?.invoke(utteranceId)
                        }
                    }
                })
            }
        }
    }

    override fun setOnUtteranceFinished(listener: (String) -> Unit) {
        onFinishedListener = listener
    }

    override fun speak(text: String, utteranceId: String): Boolean {
        if (!isReady) {
            synchronized(this) {
                pendingUtterance = text to utteranceId
            }
            return tts != null
        }
        return speakNow(text, utteranceId)
    }

    override fun isSpeaking(): Boolean {
        val hasPending = synchronized(this) { pendingUtterance != null }
        return hasPending || runCatching { tts?.isSpeaking == true }.getOrDefault(false)
    }

    override fun stop() {
        synchronized(this) {
            pendingUtterance = null
        }
        runCatching { tts?.stop() }
        abandonAudioFocus()
    }

    override fun shutdown() {
        synchronized(this) {
            pendingUtterance = null
        }
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        abandonAudioFocus()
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
        engine.setPitch(1.02f)
        engine.setSpeechRate(1.02f)
    }

    private fun speakNow(text: String, utteranceId: String): Boolean {
        val engine = tts ?: return false
        requestAudioFocus()
        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
        }
        val res = runCatching {
            engine.speak(text, TextToSpeech.QUEUE_ADD, params, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)
        if (res != TextToSpeech.SUCCESS) {
            abandonAudioFocus()
            return false
        }
        return true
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
}

class OfflineVoiceNavigator internal constructor(
    private val speechBackend: VoiceSpeechBackend,
    private val elapsedMsProvider: () -> Long = { SystemClock.elapsedRealtime() }
) {
    constructor(context: Context) : this(
        speechBackend = AndroidTtsSpeechBackend(context.applicationContext)
    )

    private val lock = Any()
    private var lastRouteRef: OfflineRouteResult? = null
    private val announcedByTargetStep = HashMap<Int, MutableSet<VoiceThreshold>>()
    private val lastAlertSpokenAtMs = HashMap<String, Long>()
    private var lastAnyAlertSpokenAtMs: Long = 0L
    private var pendingNewRouteAnnouncement: Boolean = false
    private var lastAnnouncedEnteredStreet: String? = null
    private var latestSnapshot: NavProgressSnapshot? = null

    private var activeUtteranceId: String? = null
    private var activeUtteranceStartedAtMs: Long = 0L
    private var utteranceSequence: Long = 0L

    init {
        speechBackend.setOnUtteranceFinished { completedId ->
            handleUtteranceFinished(completedId)
        }
    }

    fun speakRerouteAnnouncement(isVoiceEnabled: Boolean) {
        if (!isVoiceEnabled) return
        val dispatch = synchronized(lock) {
            if (isSpeechActiveLocked()) {
                return@synchronized null
            }
            reserveUtteranceLocked("Recalculando ruta.")
        }
        if (dispatch != null) {
            dispatchSpeech(dispatch)
        }
    }

    fun speakBlockedTurnDetour(isVoiceEnabled: Boolean) {
        if (!isVoiceEnabled) return
        val dispatch = synchronized(lock) {
            if (isSpeechActiveLocked()) {
                return@synchronized null
            }
            reserveUtteranceLocked("Desvío listo, recalculando ruta.")
        }
        if (dispatch != null) {
            dispatchSpeech(dispatch)
        }
    }

    fun onNavigationProgress(
        route: OfflineRouteResult?,
        activeStepIndex: Int,
        distanceToTurnMeters: Double,
        isNavigating: Boolean,
        isVoiceEnabled: Boolean
    ) {
        val dispatch: Pair<String, String>? = synchronized(lock) {
            if (!isVoiceEnabled || !isNavigating || route == null || route.steps.isEmpty()) {
                latestSnapshot = null
                return@synchronized null
            }

            latestSnapshot = NavProgressSnapshot(
                route = route,
                activeStepIndex = activeStepIndex,
                distanceToTurnMeters = distanceToTurnMeters,
                isNavigating = isNavigating,
                isVoiceEnabled = isVoiceEnabled
            )

            if (lastRouteRef !== route) {
                lastRouteRef = route
                announcedByTargetStep.clear()
                lastAnnouncedEnteredStreet = null
                pendingNewRouteAnnouncement = true
            }

            // Never interrupt an active spoken phrase; wait until it finishes cleanly.
            if (isSpeechActiveLocked()) {
                return@synchronized null
            }

            evaluateAndReserveSpeechLocked()
        }

        if (dispatch != null) {
            dispatchSpeech(dispatch)
        }
    }

    fun speakAutomaticAlert(
        alertKey: String,
        phrase: String,
        isVoiceEnabled: Boolean
    ) {
        if (!isVoiceEnabled || phrase.isBlank()) return
        val dispatch: Pair<String, String>? = synchronized(lock) {
            if (isSpeechActiveLocked()) {
                return@synchronized null
            }
            val now = elapsedMsProvider()
            val prevForKey = lastAlertSpokenAtMs[alertKey]
            if (prevForKey != null && (now - prevForKey) < AUTOMATIC_ALERT_COOLDOWN_MS) {
                return@synchronized null
            }
            if (lastAnyAlertSpokenAtMs > 0L && (now - lastAnyAlertSpokenAtMs) < GLOBAL_ALERT_GAP_MS) {
                return@synchronized null
            }
            lastAlertSpokenAtMs[alertKey] = now
            lastAnyAlertSpokenAtMs = now
            reserveUtteranceLocked(phrase)
        }
        if (dispatch != null) {
            dispatchSpeech(dispatch)
        }
    }

    fun resetRouteState() {
        synchronized(lock) {
            lastRouteRef = null
            announcedByTargetStep.clear()
            lastAlertSpokenAtMs.clear()
            lastAnyAlertSpokenAtMs = 0L
            pendingNewRouteAnnouncement = false
            lastAnnouncedEnteredStreet = null
            latestSnapshot = null
            activeUtteranceId = null
            activeUtteranceStartedAtMs = 0L
        }
        speechBackend.stop()
    }

    fun setVoiceEnabled(enabled: Boolean) {
        if (!enabled) {
            synchronized(lock) {
                latestSnapshot = latestSnapshot?.copy(isVoiceEnabled = false)
                activeUtteranceId = null
                activeUtteranceStartedAtMs = 0L
            }
            speechBackend.stop()
        }
    }

    fun shutdown() {
        resetRouteState()
        speechBackend.shutdown()
    }

    private fun handleUtteranceFinished(completedId: String) {
        val nextDispatch: Pair<String, String>? = synchronized(lock) {
            if (activeUtteranceId == completedId) {
                activeUtteranceId = null
                activeUtteranceStartedAtMs = 0L
            } else if (activeUtteranceId != null && isSpeechActiveLocked()) {
                return@synchronized null
            }
            evaluateAndReserveSpeechLocked()
        }
        if (nextDispatch != null) {
            dispatchSpeech(nextDispatch)
        }
    }

    private fun isSpeechActiveLocked(): Boolean {
        val id = activeUtteranceId ?: return false
        if (id.isEmpty()) return false
        if (speechBackend.isSpeaking()) return true
        val elapsed = (elapsedMsProvider() - activeUtteranceStartedAtMs).coerceAtLeast(0L)
        if (elapsed > STALE_SPEECH_GRACE_MS && !speechBackend.isSpeaking()) {
            activeUtteranceId = null
            activeUtteranceStartedAtMs = 0L
            return false
        }
        return true
    }

    private fun evaluateAndReserveSpeechLocked(): Pair<String, String>? {
        val snap = latestSnapshot ?: return null
        if (!snap.isVoiceEnabled || !snap.isNavigating || snap.route.steps.isEmpty()) {
            return null
        }

        val route = snap.route
        val clampedActive = snap.activeStepIndex.coerceIn(0, route.steps.lastIndex)
        val targetIndex = if (clampedActive < route.steps.lastIndex) clampedActive + 1 else clampedActive
        val targetStep = route.steps[targetIndex]
        val currentStep = route.steps[clampedActive]
        val distance = snap.distanceToTurnMeters

        val spokenSet = announcedByTargetStep.getOrPut(targetIndex) { mutableSetOf() }

        // 1. Immediate turn / arrival cue (<= 45 m)
        if (distance <= IMMEDIATE_CUE_MAX_METERS && spokenSet.add(VoiceThreshold.IMMEDIATE_35)) {
            spokenSet.add(VoiceThreshold.START_SEGMENT)
            spokenSet.add(VoiceThreshold.FAR_350)
            spokenSet.add(VoiceThreshold.NEAR_120)
            pendingNewRouteAnnouncement = false
            val phrase = if (targetStep.sign == Instruction.FINISH) {
                "Has llegado a tu destino."
            } else {
                buildManeuverPhrase(targetStep, now = true)
            }
            return reserveUtteranceLocked(phrase)
        }

        // 2. Near cue (75 m .. 160 m)
        if (distance in NEAR_CUE_MIN_METERS..NEAR_CUE_MAX_METERS &&
            spokenSet.add(VoiceThreshold.NEAR_120)
        ) {
            spokenSet.add(VoiceThreshold.START_SEGMENT)
            spokenSet.add(VoiceThreshold.FAR_350)
            pendingNewRouteAnnouncement = false
            val rounded = roundMetersForSpeech(distance)
            val phrase = if (targetStep.sign == Instruction.FINISH) {
                "En $rounded, llegarás a tu destino."
            } else {
                "En $rounded, ${buildManeuverPhrase(targetStep, now = false)}"
            }
            return reserveUtteranceLocked(phrase)
        }

        // 3. Far cue (260 m .. 430 m)
        if (distance in FAR_CUE_MIN_METERS..FAR_CUE_MAX_METERS &&
            spokenSet.add(VoiceThreshold.FAR_350)
        ) {
            spokenSet.add(VoiceThreshold.START_SEGMENT)
            val wasNewRoute = pendingNewRouteAnnouncement
            pendingNewRouteAnnouncement = false
            val rounded = roundMetersForSpeech(distance)
            val phrase = if (wasNewRoute) {
                buildNewRoutePhrase(currentStep, targetStep, rounded)
            } else if (targetStep.sign == Instruction.FINISH) {
                "En $rounded, llegarás a tu destino."
            } else {
                "En $rounded, ${buildManeuverPhrase(targetStep, now = false)}"
            }
            return reserveUtteranceLocked(phrase)
        }

        // 3b. Announce entering a new named street right after completing a turn/exit
        // (only when next turn/arrival is > 65 m ahead so it never delays urgent turn cues).
        val currentStreetName = currentStep.streetName.trim().takeIf { it.isNotBlank() }
        val prevStreetName = if (clampedActive > 0) {
            route.steps[clampedActive - 1].streetName.trim().takeIf { it.isNotBlank() }
        } else {
            null
        }
        val isNewStreetEntry = clampedActive > 0 &&
            currentStreetName != null &&
            !currentStreetName.equals(prevStreetName, ignoreCase = true) &&
            !currentStreetName.equals(lastAnnouncedEnteredStreet, ignoreCase = true) &&
            distance > ENTERED_STREET_MIN_DIST_TO_NEXT_METERS
        if (isNewStreetEntry) {
            lastAnnouncedEnteredStreet = currentStreetName
            pendingNewRouteAnnouncement = false
            val phrase = if (distance > START_CUE_MIN_METERS && targetStep.sign != Instruction.FINISH) {
                spokenSet.add(VoiceThreshold.START_SEGMENT)
                val rounded = roundMetersForSpeech(distance)
                "Ahora en $currentStreetName. En $rounded, ${buildManeuverPhrase(targetStep, now = false)}"
            } else {
                "Ahora en $currentStreetName."
            }
            return reserveUtteranceLocked(phrase)
        }

        // 4. Segment start / route start cue when > 180 m ahead
        if (distance > START_CUE_MIN_METERS && spokenSet.add(VoiceThreshold.START_SEGMENT)) {
            val wasNewRoute = pendingNewRouteAnnouncement
            pendingNewRouteAnnouncement = false
            val rounded = roundMetersForSpeech(distance)
            val street = currentStreetName
            if (street != null) {
                lastAnnouncedEnteredStreet = street
            }
            val phrase = if (wasNewRoute) {
                buildNewRoutePhrase(currentStep, targetStep, rounded)
            } else if (street != null) {
                "Continúa recto por $street durante $rounded."
            } else {
                "Continúa recto durante $rounded."
            }
            return reserveUtteranceLocked(phrase)
        }

        return null
    }

    private fun reserveUtteranceLocked(text: String): Pair<String, String> {
        utteranceSequence += 1L
        val utteranceId = "rutasv_$utteranceSequence"
        activeUtteranceId = utteranceId
        activeUtteranceStartedAtMs = elapsedMsProvider()
        return text to utteranceId
    }

    private fun dispatchSpeech(dispatch: Pair<String, String>) {
        val (text, utteranceId) = dispatch
        val started = speechBackend.speak(text, utteranceId)
        if (!started) {
            synchronized(lock) {
                if (activeUtteranceId == utteranceId) {
                    activeUtteranceId = null
                    activeUtteranceStartedAtMs = 0L
                }
            }
        }
    }

    private fun buildNewRoutePhrase(
        currentStep: RouteStep,
        targetStep: RouteStep,
        rounded: String
    ): String {
        val street = currentStep.streetName.takeIf { it.isNotBlank() }
        val firstAction = if (street != null) {
            "Continúa por $street durante $rounded"
        } else {
            "Continúa recto durante $rounded"
        }
        return if (targetStep.sign == Instruction.FINISH) {
            "$firstAction hacia tu destino."
        } else {
            "$firstAction, luego ${buildManeuverPhrase(targetStep, now = false)}"
        }
    }

    private fun buildManeuverPhrase(step: RouteStep, now: Boolean): String {
        val street = step.streetName.takeIf { it.isNotBlank() }
        val onto = if (street != null) " hacia $street" else ""
        val verb = when (step.sign) {
            Instruction.TURN_SLIGHT_LEFT -> "desvíate levemente a la izquierda$onto"
            Instruction.TURN_LEFT -> "gira a la izquierda$onto"
            Instruction.TURN_SHARP_LEFT -> "gira cerrado a la izquierda$onto"
            Instruction.TURN_SLIGHT_RIGHT -> "desvíate levemente a la derecha$onto"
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
        private const val STALE_SPEECH_GRACE_MS = 2_000L
        private const val AUTOMATIC_ALERT_COOLDOWN_MS = 18_000L
        private const val GLOBAL_ALERT_GAP_MS = 6_000L
        private const val IMMEDIATE_CUE_MAX_METERS = 45.0
        private const val ENTERED_STREET_MIN_DIST_TO_NEXT_METERS = 65.0
        private const val NEAR_CUE_MIN_METERS = 75.0
        private const val NEAR_CUE_MAX_METERS = 160.0
        private const val FAR_CUE_MIN_METERS = 260.0
        private const val FAR_CUE_MAX_METERS = 430.0
        private const val START_CUE_MIN_METERS = 180.0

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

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
import kotlin.random.Random

enum class VoiceStyle(
    val id: String,
    val label: String,
    val subtitle: String
) {
    NORMAL(
        id = "normal",
        label = "Normal",
        subtitle = "Indicaciones claras y directas"
    ),
    SALVADORAN(
        id = "salvadoreno",
        label = "Salvadoreño",
        subtitle = "Frases al azar con sabor guanaco"
    );

    companion object {
        fun fromId(rawId: String?): VoiceStyle {
            val clean = rawId?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.id == clean } ?: SALVADORAN
        }
    }
}

enum class SpeechTone(
    val pitch: Float,
    val speechRate: Float
) {
    CALM(pitch = 1.06f, speechRate = 1.02f),
    ALERT(pitch = 1.14f, speechRate = 1.07f),
    EXCITED(pitch = 1.20f, speechRate = 1.09f),
    CELEBRATE(pitch = 1.24f, speechRate = 1.05f)
}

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

private data class PendingSpeechDispatch(
    val text: String,
    val utteranceId: String,
    val tone: SpeechTone
)

internal interface VoiceSpeechBackend {
    fun setOnUtteranceFinished(listener: (String) -> Unit)
    fun speak(text: String, utteranceId: String): Boolean
    fun speak(text: String, utteranceId: String, tone: SpeechTone): Boolean =
        speak(text, utteranceId)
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
    private var pendingUtterance: PendingSpeechDispatch? = null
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
                        val started = speakNow(queued.text, queued.utteranceId, queued.tone)
                        if (!started) {
                            onFinishedListener?.invoke(queued.utteranceId)
                        }
                    }
                } else {
                    val failed = synchronized(this) {
                        pendingUtterance.also { pendingUtterance = null }
                    }
                    if (failed != null) {
                        onFinishedListener?.invoke(failed.utteranceId)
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

    override fun speak(text: String, utteranceId: String): Boolean =
        speak(text, utteranceId, SpeechTone.CALM)

    override fun speak(text: String, utteranceId: String, tone: SpeechTone): Boolean {
        if (!isReady) {
            synchronized(this) {
                pendingUtterance = PendingSpeechDispatch(text, utteranceId, tone)
            }
            return tts != null
        }
        return speakNow(text, utteranceId, tone)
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
        engine.setPitch(SpeechTone.CALM.pitch)
        engine.setSpeechRate(SpeechTone.CALM.speechRate)
    }

    private fun speakNow(text: String, utteranceId: String, tone: SpeechTone): Boolean {
        val engine = tts ?: return false
        requestAudioFocus()
        runCatching {
            engine.setPitch(tone.pitch)
            engine.setSpeechRate(tone.speechRate)
        }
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
    initialStyle: VoiceStyle = VoiceStyle.NORMAL,
    private val phraseIndexPicker: (Int) -> Int = { size -> Random.nextInt(size) },
    private val elapsedMsProvider: () -> Long = { SystemClock.elapsedRealtime() }
) {
    constructor(context: Context) : this(
        speechBackend = AndroidTtsSpeechBackend(context.applicationContext),
        initialStyle = VoiceStyle.SALVADORAN
    )

    private val lock = Any()
    private var voiceStyle: VoiceStyle = initialStyle
    private var lastPickedPhrase: String? = null
    private var lastRouteRef: OfflineRouteResult? = null
    private val announcedByTargetStep = HashMap<Int, MutableSet<VoiceThreshold>>()
    private val lastAlertSpokenAtMs = HashMap<String, Long>()
    private var lastAnyAlertSpokenAtMs: Long = 0L
    private var pendingNewRouteAnnouncement: Boolean = false
    private var latestSnapshot: NavProgressSnapshot? = null

    private var activeUtteranceId: String? = null
    private var activeUtteranceStartedAtMs: Long = 0L
    private var utteranceSequence: Long = 0L

    init {
        speechBackend.setOnUtteranceFinished { completedId ->
            handleUtteranceFinished(completedId)
        }
    }

    fun setVoiceStyle(style: VoiceStyle) {
        synchronized(lock) {
            voiceStyle = style
            lastPickedPhrase = null
        }
    }

    fun getVoiceStyle(): VoiceStyle = synchronized(lock) { voiceStyle }

    fun speakSamplePhrase(style: VoiceStyle = getVoiceStyle()) {
        val (phrase, tone) = synchronized(lock) {
            voiceStyle = style
            if (style == VoiceStyle.SALVADORAN) {
                val chosen = pickRandomLocked(SALVADORAN_SAMPLE_PHRASES)
                val sampleTone = if (chosen.contains("destino") || chosen.contains("papá")) {
                    SpeechTone.CELEBRATE
                } else {
                    SpeechTone.EXCITED
                }
                chosen to sampleTone
            } else {
                "En 125 metros, gira a la derecha. Has llegado a tu destino." to SpeechTone.EXCITED
            }
        }
        speechBackend.stop()
        val dispatch = synchronized(lock) {
            reserveUtteranceLocked(phrase, tone)
        }
        dispatchSpeech(dispatch)
    }

    fun speakRerouteAnnouncement(isVoiceEnabled: Boolean) {
        if (!isVoiceEnabled) return
        val dispatch = synchronized(lock) {
            val (phrase, tone) = if (voiceStyle == VoiceStyle.SALVADORAN) {
                pickRandomLocked(SALVADORAN_REROUTE_PHRASES) to SpeechTone.EXCITED
            } else {
                "Recalculando ruta." to SpeechTone.ALERT
            }
            if (isSpeechActiveLocked()) {
                return@synchronized null
            }
            reserveUtteranceLocked(phrase, tone)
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
            val (phrase, tone) = if (voiceStyle == VoiceStyle.SALVADORAN) {
                "¡Va, ese cruce lo quitamos! Ya te tiré otro desvío." to SpeechTone.EXCITED
            } else {
                "Desvío listo, recalculando ruta." to SpeechTone.ALERT
            }
            reserveUtteranceLocked(phrase, tone)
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
        val dispatch: PendingSpeechDispatch? = synchronized(lock) {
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
        val dispatch: PendingSpeechDispatch? = synchronized(lock) {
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
            val tone = if (voiceStyle == VoiceStyle.SALVADORAN) SpeechTone.ALERT else SpeechTone.CALM
            reserveUtteranceLocked(phrase, tone)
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
        synchronized(lock) {
            lastRouteRef = null
            announcedByTargetStep.clear()
            lastAlertSpokenAtMs.clear()
            lastAnyAlertSpokenAtMs = 0L
            pendingNewRouteAnnouncement = false
            latestSnapshot = null
            activeUtteranceId = null
            activeUtteranceStartedAtMs = 0L
        }
        speechBackend.shutdown()
    }

    private fun handleUtteranceFinished(completedId: String) {
        val nextDispatch: PendingSpeechDispatch? = synchronized(lock) {
            if (activeUtteranceId != completedId) {
                return@synchronized null
            }
            activeUtteranceId = null
            activeUtteranceStartedAtMs = 0L
            evaluateAndReserveSpeechLocked()
        }

        if (nextDispatch != null) {
            dispatchSpeech(nextDispatch)
        }
    }

    private fun isSpeechActiveLocked(): Boolean {
        val activeId = activeUtteranceId ?: return false
        if (activeId.isEmpty()) return false
        val elapsed = elapsedMsProvider() - activeUtteranceStartedAtMs
        if (elapsed > STALE_SPEECH_GRACE_MS && !speechBackend.isSpeaking()) {
            activeUtteranceId = null
            activeUtteranceStartedAtMs = 0L
            return false
        }
        return true
    }

    private fun evaluateAndReserveSpeechLocked(): PendingSpeechDispatch? {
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
        val isSalvadorean = voiceStyle == VoiceStyle.SALVADORAN

        val spokenSet = announcedByTargetStep.getOrPut(targetIndex) { mutableSetOf() }

        // 1. Immediate turn / arrival cue (<= 45 m)
        if (distance <= IMMEDIATE_CUE_MAX_METERS && spokenSet.add(VoiceThreshold.IMMEDIATE_35)) {
            spokenSet.add(VoiceThreshold.START_SEGMENT)
            spokenSet.add(VoiceThreshold.FAR_350)
            spokenSet.add(VoiceThreshold.NEAR_120)
            pendingNewRouteAnnouncement = false
            return if (isSalvadorean) {
                if (targetStep.sign == Instruction.FINISH) {
                    reserveUtteranceLocked(
                        pickRandomLocked(SALVADORAN_ARRIVAL_PHRASES),
                        SpeechTone.CELEBRATE
                    )
                } else {
                    reserveUtteranceLocked(
                        buildSalvadoranImmediatePhraseLocked(targetStep),
                        SpeechTone.ALERT
                    )
                }
            } else {
                val phrase = if (targetStep.sign == Instruction.FINISH) {
                    "Has llegado a tu destino."
                } else {
                    buildNormalManeuverPhrase(targetStep, now = true)
                }
                val tone = if (targetStep.sign == Instruction.FINISH) SpeechTone.CELEBRATE else SpeechTone.ALERT
                reserveUtteranceLocked(phrase, tone)
            }
        }

        // 2. Near cue (75 m .. 160 m)
        if (distance in NEAR_CUE_MIN_METERS..NEAR_CUE_MAX_METERS &&
            spokenSet.add(VoiceThreshold.NEAR_120)
        ) {
            spokenSet.add(VoiceThreshold.START_SEGMENT)
            spokenSet.add(VoiceThreshold.FAR_350)
            pendingNewRouteAnnouncement = false
            val rounded = roundMetersForSpeech(distance)
            return if (isSalvadorean) {
                val (phrase, tone) = buildSalvadoranUpcomingPhraseLocked(targetStep, rounded)
                reserveUtteranceLocked(phrase, tone)
            } else {
                val phrase = if (targetStep.sign == Instruction.FINISH) {
                    "En $rounded, llegarás a tu destino."
                } else {
                    "En $rounded, ${buildNormalManeuverPhrase(targetStep, now = false)}"
                }
                reserveUtteranceLocked(phrase, SpeechTone.ALERT)
            }
        }

        // 3. Far cue (260 m .. 430 m)
        if (distance in FAR_CUE_MIN_METERS..FAR_CUE_MAX_METERS &&
            spokenSet.add(VoiceThreshold.FAR_350)
        ) {
            spokenSet.add(VoiceThreshold.START_SEGMENT)
            val wasNewRoute = pendingNewRouteAnnouncement
            pendingNewRouteAnnouncement = false
            val rounded = roundMetersForSpeech(distance)
            return if (isSalvadorean) {
                if (wasNewRoute) {
                    reserveUtteranceLocked(
                        buildSalvadoranNewRoutePhraseLocked(currentStep, targetStep, rounded),
                        SpeechTone.EXCITED
                    )
                } else {
                    val (phrase, tone) = buildSalvadoranUpcomingPhraseLocked(targetStep, rounded)
                    reserveUtteranceLocked(phrase, tone)
                }
            } else {
                val phrase = if (wasNewRoute) {
                    buildNormalNewRoutePhrase(currentStep, targetStep, rounded)
                } else if (targetStep.sign == Instruction.FINISH) {
                    "En $rounded, llegarás a tu destino."
                } else {
                    "En $rounded, ${buildNormalManeuverPhrase(targetStep, now = false)}"
                }
                reserveUtteranceLocked(phrase, if (wasNewRoute) SpeechTone.EXCITED else SpeechTone.CALM)
            }
        }

        // 4. Segment start / route start cue when > 180 m ahead
        if (distance > START_CUE_MIN_METERS && spokenSet.add(VoiceThreshold.START_SEGMENT)) {
            val wasNewRoute = pendingNewRouteAnnouncement
            pendingNewRouteAnnouncement = false
            val rounded = roundMetersForSpeech(distance)
            val street = currentStep.streetName.takeIf { it.isNotBlank() }
            return if (isSalvadorean) {
                if (wasNewRoute) {
                    reserveUtteranceLocked(
                        buildSalvadoranNewRoutePhraseLocked(currentStep, targetStep, rounded),
                        SpeechTone.EXCITED
                    )
                } else {
                    reserveUtteranceLocked(
                        buildSalvadoranStraightPhraseLocked(street, rounded),
                        SpeechTone.CALM
                    )
                }
            } else {
                val phrase = if (wasNewRoute) {
                    buildNormalNewRoutePhrase(currentStep, targetStep, rounded)
                } else if (street != null) {
                    "Continúa recto por $street durante $rounded."
                } else {
                    "Continúa recto durante $rounded."
                }
                reserveUtteranceLocked(phrase, if (wasNewRoute) SpeechTone.EXCITED else SpeechTone.CALM)
            }
        }

        return null
    }

    private fun reserveUtteranceLocked(text: String, tone: SpeechTone): PendingSpeechDispatch {
        utteranceSequence += 1L
        val utteranceId = "rutasv_$utteranceSequence"
        activeUtteranceId = utteranceId
        activeUtteranceStartedAtMs = elapsedMsProvider()
        return PendingSpeechDispatch(text = text, utteranceId = utteranceId, tone = tone)
    }

    private fun dispatchSpeech(dispatch: PendingSpeechDispatch) {
        val started = speechBackend.speak(dispatch.text, dispatch.utteranceId, dispatch.tone)
        if (!started) {
            synchronized(lock) {
                if (activeUtteranceId == dispatch.utteranceId) {
                    activeUtteranceId = null
                    activeUtteranceStartedAtMs = 0L
                }
            }
        }
    }

    private fun pickRandomLocked(options: List<String>): String {
        if (options.size <= 1) {
            val single = options.firstOrNull().orEmpty()
            lastPickedPhrase = single
            return single
        }
        var idx = phraseIndexPicker(options.size).coerceIn(0, options.lastIndex)
        if (options[idx] == lastPickedPhrase) {
            idx = (idx + 1) % options.size
        }
        val chosen = options[idx]
        lastPickedPhrase = chosen
        return chosen
    }

    private fun buildSalvadoranNewRoutePhraseLocked(
        currentStep: RouteStep,
        targetStep: RouteStep,
        rounded: String
    ): String {
        val opener = pickRandomLocked(SALVADORAN_ROUTE_START_PHRASES)
        val street = currentStep.streetName.takeIf { it.isNotBlank() }
        val tail = if (targetStep.sign == Instruction.FINISH) {
            if (street != null) "Dale por $street durante $rounded directo a tu destino."
            else "Dale $rounded directo hacia tu destino."
        } else {
            val nextTurn = buildSalvadoranUpcomingClause(targetStep)
            if (street != null) "Agarrá por $street durante $rounded, luego $nextTurn"
            else "Dale recto $rounded y luego $nextTurn"
        }
        return "$opener $tail"
    }

    private fun buildSalvadoranStraightPhraseLocked(street: String?, rounded: String): String {
        val options = if (street != null) {
            listOf(
                "¡Seguí recto por $street, no te me desviés! Faltan $rounded.",
                "¡Dale derecho por $street un buen tramo, vas cabal! Son $rounded."
            )
        } else {
            listOf(
                "¡Seguí recto, no te me desviés! Faltan $rounded.",
                "¡Dale derecho un buen tramo, vas cabal! Son $rounded."
            )
        }
        return pickRandomLocked(options)
    }

    private fun buildSalvadoranUpcomingPhraseLocked(
        step: RouteStep,
        rounded: String
    ): Pair<String, SpeechTone> {
        if (step.sign == Instruction.FINISH) {
            val options = listOf(
                "¡Ya casi llegamos! En $rounded es tu destino.",
                "¡Falta poquito! En $rounded llegás a tu destino."
            )
            return pickRandomLocked(options) to SpeechTone.EXCITED
        }
        val street = step.streetName.takeIf { it.isNotBlank() }
        val onto = if (street != null) " hacia $street" else ""
        val options = when (step.sign) {
            Instruction.TURN_SLIGHT_LEFT, Instruction.TURN_LEFT, Instruction.TURN_SHARP_LEFT -> {
                val side = when (step.sign) {
                    Instruction.TURN_SLIGHT_LEFT -> "levemente a la izquierda"
                    Instruction.TURN_SHARP_LEFT -> "cerrado a la izquierda"
                    else -> "a la izquierda"
                }
                listOf(
                    "En $rounded, doblá $side$onto.",
                    "¡Aguas! Preparate para agarrar $side$onto en $rounded.",
                    "¡Ojo! En $rounded tirate $side$onto."
                )
            }
            Instruction.TURN_SLIGHT_RIGHT, Instruction.TURN_RIGHT, Instruction.TURN_SHARP_RIGHT -> {
                val side = when (step.sign) {
                    Instruction.TURN_SLIGHT_RIGHT -> "levemente a la derecha"
                    Instruction.TURN_SHARP_RIGHT -> "cerrado a la derecha"
                    else -> "a la derecha"
                }
                listOf(
                    "En $rounded, doblá $side$onto.",
                    "¡Aguas! Preparate para agarrar $side$onto en $rounded.",
                    "¡Ojo! En $rounded tirate $side$onto."
                )
            }
            Instruction.KEEP_LEFT -> listOf(
                "¡Ojo! En $rounded, mantenete a la izquierda$onto.",
                "¡Aguas! Preparate para agarrar el lado izquierdo$onto en $rounded."
            )
            Instruction.KEEP_RIGHT -> listOf(
                "¡Ojo! En $rounded, mantenete a la derecha$onto.",
                "¡Aguas! Preparate para agarrar el lado derecho$onto en $rounded."
            )
            Instruction.USE_ROUNDABOUT -> listOf(
                "¡Ahí viene la rotonda en $rounded, ojo a la salida!$onto",
                "En $rounded entrás al redondel, ¡salite donde toca!$onto"
            )
            Instruction.LEAVE_ROUNDABOUT -> listOf(
                "En $rounded salite de la rotonda$onto.",
                "¡Preparate! En $rounded es la salida del redondel$onto."
            )
            Instruction.U_TURN_LEFT, Instruction.U_TURN_RIGHT, Instruction.U_TURN_UNKNOWN -> listOf(
                "¡Aguas! En $rounded, donde podás, ¡date vuelta en U!$onto",
                "En $rounded toca darse la vuelta, hacete un retorno con cuidado$onto."
            )
            else -> listOf(
                "¡Seguí recto por $rounded$onto, no te me desviés!",
                "¡Dale derecho por $rounded$onto, vas cabal!"
            )
        }
        return pickRandomLocked(options) to SpeechTone.ALERT
    }

    private fun buildSalvadoranImmediatePhraseLocked(step: RouteStep): String {
        val street = step.streetName.takeIf { it.isNotBlank() }
        val onto = if (street != null) " hacia $street" else ""
        val options = when (step.sign) {
            Instruction.TURN_SLIGHT_LEFT, Instruction.TURN_LEFT, Instruction.TURN_SHARP_LEFT -> listOf(
                "¡Ya mero! Tirate a la izquierda$onto.",
                "¡Aquí mero! Doblá a la izquierda$onto.",
                "¡Ahora sí! Agarrá a la izquierda$onto."
            )
            Instruction.TURN_SLIGHT_RIGHT, Instruction.TURN_RIGHT, Instruction.TURN_SHARP_RIGHT -> listOf(
                "¡Ya mero! Tirate a la derecha$onto.",
                "¡Aquí mero! Doblá a la derecha$onto.",
                "¡Ahora sí! Agarrá a la derecha$onto."
            )
            Instruction.KEEP_LEFT -> listOf(
                "¡Aquí mero! Mantenete a la izquierda$onto.",
                "¡Ya mero! Pegate a la izquierda$onto."
            )
            Instruction.KEEP_RIGHT -> listOf(
                "¡Aquí mero! Mantenete a la derecha$onto.",
                "¡Ya mero! Pegate a la derecha$onto."
            )
            Instruction.USE_ROUNDABOUT -> listOf(
                "¡Ahí viene la rotonda, ojo a la salida!$onto",
                "¡Entrá despacio al redondel y salite donde toca!$onto"
            )
            Instruction.LEAVE_ROUNDABOUT -> listOf(
                "¡Aquí mero es la salida de la rotonda$onto!",
                "¡Ya mero! Salite del redondel$onto."
            )
            Instruction.U_TURN_LEFT, Instruction.U_TURN_RIGHT, Instruction.U_TURN_UNKNOWN -> listOf(
                "¡Ahí donde podás, date vuelta en U!$onto",
                "¡Toca darse la vuelta! Hacete un retorno con cuidado$onto."
            )
            else -> listOf(
                "¡Seguí recto$onto, no te me desviés!",
                "¡Dale derecho$onto, vas cabal!"
            )
        }
        return pickRandomLocked(options)
    }

    private fun buildSalvadoranUpcomingClause(step: RouteStep): String {
        val street = step.streetName.takeIf { it.isNotBlank() }
        val onto = if (street != null) " hacia $street" else ""
        return when (step.sign) {
            Instruction.TURN_SLIGHT_LEFT, Instruction.TURN_LEFT, Instruction.TURN_SHARP_LEFT ->
                "doblás a la izquierda$onto."
            Instruction.TURN_SLIGHT_RIGHT, Instruction.TURN_RIGHT, Instruction.TURN_SHARP_RIGHT ->
                "doblás a la derecha$onto."
            Instruction.KEEP_LEFT -> "te mantenés a la izquierda$onto."
            Instruction.KEEP_RIGHT -> "te mantenés a la derecha$onto."
            Instruction.USE_ROUNDABOUT -> "entrás al redondel$onto."
            Instruction.LEAVE_ROUNDABOUT -> "salís de la rotonda$onto."
            Instruction.U_TURN_LEFT, Instruction.U_TURN_RIGHT, Instruction.U_TURN_UNKNOWN ->
                "te das vuelta en U$onto."
            else -> "seguís recto$onto."
        }
    }

    private fun buildNormalNewRoutePhrase(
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
            "$firstAction, luego ${buildNormalManeuverPhrase(targetStep, now = false)}"
        }
    }

    private fun buildNormalManeuverPhrase(step: RouteStep, now: Boolean): String {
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
        private const val STALE_SPEECH_GRACE_MS = 2_000L
        private const val AUTOMATIC_ALERT_COOLDOWN_MS = 18_000L
        private const val GLOBAL_ALERT_GAP_MS = 6_000L
        private const val IMMEDIATE_CUE_MAX_METERS = 45.0
        private const val NEAR_CUE_MIN_METERS = 75.0
        private const val NEAR_CUE_MAX_METERS = 160.0
        private const val FAR_CUE_MIN_METERS = 260.0
        private const val FAR_CUE_MAX_METERS = 430.0
        private const val START_CUE_MIN_METERS = 180.0

        internal val SALVADORAN_ROUTE_START_PHRASES = listOf(
            "¡Ponele coco, que este volado ya empezó!",
            "¡Vámonos con todo, fijate en el mapa y dale con cuidado!",
            "¡Ya estuvo, arrancamos pues! Ojo al camino."
        )

        internal val SALVADORAN_REROUTE_PHRASES = listOf(
            "¡Híjole, te pasaste! Aguantame que te busco otro camino.",
            "¡No pasa nada, ya le damos otro rumbo a este volado!",
            "¡Te pasaste del cruce! Tranquilo, ya te busco otra ruta."
        )

        internal val SALVADORAN_ARRIVAL_PHRASES = listOf(
            "¡Ya llegaste, papá! Misión cumplida.",
            "¡Cabalito, aquí mero es tu destino!",
            "¡Buena onda, llegamos sin novedad!"
        )

        internal val SALVADORAN_SAMPLE_PHRASES = listOf(
            "¡Ponele coco, que este volado ya empezó!",
            "¡Aguas! Preparate para agarrar a la derecha en 125 metros.",
            "¡Híjole, te pasaste! Aguantame que te busco otro camino.",
            "¡Ya llegaste, papá! Misión cumplida.",
            "¡Cabalito, aquí mero es tu destino!"
        )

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

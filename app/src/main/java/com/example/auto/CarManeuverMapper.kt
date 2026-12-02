package com.example.auto

import android.content.Context
import androidx.car.app.CarContext
import androidx.car.app.model.CarIcon
import androidx.car.app.model.DateTimeWithZone
import androidx.car.app.model.Distance
import androidx.car.app.navigation.model.Destination
import androidx.car.app.navigation.model.Maneuver
import androidx.car.app.navigation.model.RoutingInfo
import androidx.car.app.navigation.model.Step
import androidx.car.app.navigation.model.TravelEstimate
import androidx.car.app.navigation.model.Trip
import androidx.core.graphics.drawable.IconCompat
import com.example.R
import com.example.map.RouteStep
import com.example.ui.MainUiState
import com.graphhopper.util.Instruction
import java.util.TimeZone
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object CarManeuverMapper {

    fun toDistance(meters: Double): Distance {
        val safeMeters = if (meters.isNaN() || meters.isInfinite()) 0.0 else meters.coerceAtLeast(0.0)
        return if (safeMeters < 1000.0) {
            val roundedMeters = ((safeMeters / 10.0).roundToInt() * 10).coerceAtLeast(0)
            Distance.create(roundedMeters.toDouble(), Distance.UNIT_METERS)
        } else {
            val km = (safeMeters / 100.0).roundToLong() / 10.0
            Distance.create(km, Distance.UNIT_KILOMETERS_P1)
        }
    }

    fun toManeuverType(sign: Int): Int {
        return when (sign) {
            Instruction.TURN_SLIGHT_LEFT -> Maneuver.TYPE_TURN_SLIGHT_LEFT
            Instruction.TURN_LEFT -> Maneuver.TYPE_TURN_NORMAL_LEFT
            Instruction.TURN_SHARP_LEFT -> Maneuver.TYPE_TURN_SHARP_LEFT
            Instruction.TURN_SLIGHT_RIGHT -> Maneuver.TYPE_TURN_SLIGHT_RIGHT
            Instruction.TURN_RIGHT -> Maneuver.TYPE_TURN_NORMAL_RIGHT
            Instruction.TURN_SHARP_RIGHT -> Maneuver.TYPE_TURN_SHARP_RIGHT
            Instruction.KEEP_LEFT -> Maneuver.TYPE_KEEP_LEFT
            Instruction.KEEP_RIGHT -> Maneuver.TYPE_KEEP_RIGHT
            Instruction.USE_ROUNDABOUT -> Maneuver.TYPE_ROUNDABOUT_ENTER_CCW
            Instruction.LEAVE_ROUNDABOUT -> Maneuver.TYPE_ROUNDABOUT_EXIT_CCW
            Instruction.U_TURN_LEFT -> Maneuver.TYPE_U_TURN_LEFT
            Instruction.U_TURN_RIGHT -> Maneuver.TYPE_U_TURN_RIGHT
            Instruction.U_TURN_UNKNOWN -> Maneuver.TYPE_U_TURN_LEFT
            Instruction.FINISH -> Maneuver.TYPE_DESTINATION
            Instruction.REACHED_VIA -> Maneuver.TYPE_STRAIGHT
            Instruction.CONTINUE_ON_STREET -> Maneuver.TYPE_STRAIGHT
            else -> Maneuver.TYPE_STRAIGHT
        }
    }

    fun toIconResId(sign: Int): Int {
        return when (sign) {
            Instruction.TURN_SLIGHT_LEFT,
            Instruction.KEEP_LEFT -> R.drawable.ic_car_turn_slight_left
            Instruction.TURN_LEFT -> R.drawable.ic_car_turn_left
            Instruction.TURN_SHARP_LEFT -> R.drawable.ic_car_turn_sharp_left
            Instruction.TURN_SLIGHT_RIGHT,
            Instruction.KEEP_RIGHT -> R.drawable.ic_car_turn_slight_right
            Instruction.TURN_RIGHT -> R.drawable.ic_car_turn_right
            Instruction.TURN_SHARP_RIGHT -> R.drawable.ic_car_turn_sharp_right
            Instruction.USE_ROUNDABOUT,
            Instruction.LEAVE_ROUNDABOUT -> R.drawable.ic_car_roundabout
            Instruction.U_TURN_LEFT,
            Instruction.U_TURN_RIGHT,
            Instruction.U_TURN_UNKNOWN -> R.drawable.ic_car_u_turn
            Instruction.FINISH -> R.drawable.ic_car_flag
            else -> R.drawable.ic_car_straight
        }
    }

    fun buildStep(context: Context, step: RouteStep): Step {
        val icon = CarIcon.Builder(
            IconCompat.createWithResource(context, toIconResId(step.sign))
        ).build()
        val maneuver = Maneuver.Builder(toManeuverType(step.sign))
            .setIcon(icon)
            .build()
        val cue = step.instructionText.ifBlank {
            step.streetName.ifBlank { "Continúa recto" }
        }
        return Step.Builder(cue)
            .setManeuver(maneuver)
            .apply {
                if (step.streetName.isNotBlank()) {
                    setRoad(step.streetName)
                }
            }
            .build()
    }

    fun buildTravelEstimate(
        distanceMeters: Double,
        remainingTimeMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): TravelEstimate {
        val safeMillis = remainingTimeMillis.coerceAtLeast(60_000L)
        val arrivalEpochMillis = nowMillis + safeMillis
        val arrivalDateTime = DateTimeWithZone.create(arrivalEpochMillis, TimeZone.getDefault())
        return TravelEstimate.Builder(toDistance(distanceMeters), arrivalDateTime)
            .setRemainingTimeSeconds((safeMillis / 1000L).coerceAtLeast(60L))
            .build()
    }

    fun buildRoutingInfo(carContext: CarContext, state: MainUiState): RoutingInfo? {
        if (state.isRouting) {
            return RoutingInfo.Builder()
                .setLoading(true)
                .build()
        }
        val route = state.routeResult ?: return null
        if (route.steps.isEmpty()) return null

        val activeIdx = state.activeStepIndex.coerceIn(0, route.steps.lastIndex)
        val targetIdx = if (activeIdx < route.steps.lastIndex) activeIdx + 1 else activeIdx
        val currentStepModel = buildStep(carContext, route.steps[targetIdx])
        val stepDistanceMeters = if (targetIdx == activeIdx) {
            state.remainingDistanceMeters
        } else {
            state.distanceToNextTurnMeters
        }

        val builder = RoutingInfo.Builder()
            .setCurrentStep(currentStepModel, toDistance(stepDistanceMeters))

        if (targetIdx + 1 <= route.steps.lastIndex) {
            builder.setNextStep(buildStep(carContext, route.steps[targetIdx + 1]))
        }
        return builder.build()
    }

    fun buildTrip(carContext: CarContext, state: MainUiState): Trip? {
        val destination = state.destination ?: return null
        val route = state.routeResult ?: return null
        if (route.steps.isEmpty()) return null

        val destModel = Destination.Builder()
            .setName(destination.label.ifBlank { "Destino" })
            .apply {
                destination.nearestRoad?.takeIf { it.isNotBlank() }?.let { setAddress(it) }
            }
            .build()
        val destEstimate = buildTravelEstimate(
            distanceMeters = state.remainingDistanceMeters,
            remainingTimeMillis = state.remainingTimeMillis
        )

        val activeIdx = state.activeStepIndex.coerceIn(0, route.steps.lastIndex)
        val targetIdx = if (activeIdx < route.steps.lastIndex) activeIdx + 1 else activeIdx
        val targetStep = route.steps[targetIdx]
        val stepModel = buildStep(carContext, targetStep)
        val stepDistance = if (targetIdx == activeIdx) {
            state.remainingDistanceMeters
        } else {
            state.distanceToNextTurnMeters
        }
        val stepEstimate = buildTravelEstimate(
            distanceMeters = stepDistance,
            remainingTimeMillis = targetStep.timeMillis
        )

        return Trip.Builder()
            .addDestination(destModel, destEstimate)
            .addStep(stepModel, stepEstimate)
            .apply {
                state.currentRoadName?.takeIf { it.isNotBlank() }?.let { setCurrentRoad(it) }
            }
            .build()
    }
}

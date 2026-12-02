package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.map.RouteStep
import com.example.ui.MainViewModel
import com.graphhopper.util.Instruction
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

enum class WazeLaneDirection {
    LEFT,
    SLIGHT_LEFT,
    SHARP_LEFT,
    STRAIGHT,
    SLIGHT_RIGHT,
    RIGHT,
    SHARP_RIGHT,
    U_TURN_LEFT,
    U_TURN_RIGHT,
    ROUNDABOUT,
    DESTINATION
}

data class WazeLaneSlot(
    val direction: WazeLaneDirection,
    val isActive: Boolean
)

object WazeLaneGuidanceModel {

    fun forStep(step: RouteStep?, thenStep: RouteStep? = null): List<WazeLaneSlot> {
        val sign = step?.sign ?: Instruction.CONTINUE_ON_STREET
        return when (sign) {
            Instruction.TURN_LEFT -> listOf(
                WazeLaneSlot(WazeLaneDirection.LEFT, isActive = true),
                WazeLaneSlot(WazeLaneDirection.STRAIGHT, isActive = false),
                WazeLaneSlot(WazeLaneDirection.RIGHT, isActive = false)
            )
            Instruction.TURN_SLIGHT_LEFT, Instruction.KEEP_LEFT -> listOf(
                WazeLaneSlot(WazeLaneDirection.SLIGHT_LEFT, isActive = true),
                WazeLaneSlot(WazeLaneDirection.STRAIGHT, isActive = false),
                WazeLaneSlot(WazeLaneDirection.RIGHT, isActive = false)
            )
            Instruction.TURN_SHARP_LEFT -> listOf(
                WazeLaneSlot(WazeLaneDirection.SHARP_LEFT, isActive = true),
                WazeLaneSlot(WazeLaneDirection.STRAIGHT, isActive = false),
                WazeLaneSlot(WazeLaneDirection.RIGHT, isActive = false)
            )
            Instruction.TURN_RIGHT -> listOf(
                WazeLaneSlot(WazeLaneDirection.LEFT, isActive = false),
                WazeLaneSlot(WazeLaneDirection.STRAIGHT, isActive = false),
                WazeLaneSlot(WazeLaneDirection.RIGHT, isActive = true)
            )
            Instruction.TURN_SLIGHT_RIGHT, Instruction.KEEP_RIGHT -> listOf(
                WazeLaneSlot(WazeLaneDirection.LEFT, isActive = false),
                WazeLaneSlot(WazeLaneDirection.STRAIGHT, isActive = false),
                WazeLaneSlot(WazeLaneDirection.SLIGHT_RIGHT, isActive = true)
            )
            Instruction.TURN_SHARP_RIGHT -> listOf(
                WazeLaneSlot(WazeLaneDirection.LEFT, isActive = false),
                WazeLaneSlot(WazeLaneDirection.STRAIGHT, isActive = false),
                WazeLaneSlot(WazeLaneDirection.SHARP_RIGHT, isActive = true)
            )
            Instruction.U_TURN_LEFT, Instruction.U_TURN_UNKNOWN -> listOf(
                WazeLaneSlot(WazeLaneDirection.U_TURN_LEFT, isActive = true),
                WazeLaneSlot(WazeLaneDirection.STRAIGHT, isActive = false),
                WazeLaneSlot(WazeLaneDirection.RIGHT, isActive = false)
            )
            Instruction.U_TURN_RIGHT -> listOf(
                WazeLaneSlot(WazeLaneDirection.LEFT, isActive = false),
                WazeLaneSlot(WazeLaneDirection.STRAIGHT, isActive = false),
                WazeLaneSlot(WazeLaneDirection.U_TURN_RIGHT, isActive = true)
            )
            Instruction.USE_ROUNDABOUT, Instruction.LEAVE_ROUNDABOUT -> listOf(
                WazeLaneSlot(WazeLaneDirection.LEFT, isActive = false),
                WazeLaneSlot(WazeLaneDirection.ROUNDABOUT, isActive = true),
                WazeLaneSlot(WazeLaneDirection.RIGHT, isActive = false)
            )
            Instruction.FINISH -> listOf(
                WazeLaneSlot(WazeLaneDirection.LEFT, isActive = false),
                WazeLaneSlot(WazeLaneDirection.DESTINATION, isActive = true),
                WazeLaneSlot(WazeLaneDirection.RIGHT, isActive = false)
            )
            else -> {
                val leftDir = when (thenStep?.sign) {
                    Instruction.TURN_SLIGHT_LEFT, Instruction.KEEP_LEFT -> WazeLaneDirection.SLIGHT_LEFT
                    Instruction.TURN_SHARP_LEFT -> WazeLaneDirection.SHARP_LEFT
                    else -> WazeLaneDirection.LEFT
                }
                val rightDir = when (thenStep?.sign) {
                    Instruction.TURN_SLIGHT_RIGHT, Instruction.KEEP_RIGHT -> WazeLaneDirection.SLIGHT_RIGHT
                    Instruction.TURN_SHARP_RIGHT -> WazeLaneDirection.SHARP_RIGHT
                    else -> WazeLaneDirection.RIGHT
                }
                listOf(
                    WazeLaneSlot(leftDir, isActive = false),
                    WazeLaneSlot(WazeLaneDirection.STRAIGHT, isActive = true),
                    WazeLaneSlot(rightDir, isActive = false)
                )
            }
        }
    }
}

@Composable
fun WazeBlackTopManeuverBar(
    step: RouteStep?,
    thenStep: RouteStep?,
    distanceToTurnMeters: Double,
    destinationLabel: String,
    isRouting: Boolean,
    signToIcon: (Int) -> ImageVector,
    onOpenSteps: () -> Unit,
    modifier: Modifier = Modifier
) {
    val laneSlots = WazeLaneGuidanceModel.forStep(step, thenStep)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start
    ) {
        Surface(
            color = Color(0xFF0A0D12),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenSteps)
                .testTag("maneuver_top_bar")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 8.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 3-lane Waze guidance strip: active direction glows white, others stay dimmed
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 460.dp)
                        .height(IntrinsicSize.Min)
                        .padding(horizontal = 14.dp)
                        .testTag("maneuver_lane_strip"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    laneSlots.forEachIndexed { index, slot ->
                        if (index > 0) {
                            LaneDividerLine(
                                modifier = Modifier
                                    .width(2.dp)
                                    .fillMaxHeight()
                                    .padding(vertical = 8.dp)
                            )
                        }
                        WazeLaneSlotCell(
                            slot = slot,
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                                .testTag("maneuver_lane_$index")
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                Text(
                    text = if (isRouting) "Calculando…" else MainViewModel.formatDistance(distanceToTurnMeters),
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = step?.streetName?.takeIf { it.isNotBlank() }
                        ?: step?.instructionText
                        ?: destinationLabel,
                    color = Color(0xFF29B6F6),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                )
            }
        }

        if (!isRouting && thenStep != null && (step?.distanceMeters ?: Double.MAX_VALUE) <= 450.0) {
            Surface(
                color = Color(0xFF1F2937),
                shape = RoundedCornerShape(bottomEnd = 16.dp),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .clickable(onClick = onOpenSteps)
                    .testTag("maneuver_then_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Luego",
                        color = Color(0xFFCBD5E1),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = signToIcon(thenStep.sign),
                        contentDescription = "Maniobra posterior",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    val thenRoad = thenStep.streetName.takeIf { it.isNotBlank() }
                    if (thenRoad != null) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = thenRoad,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 180.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LaneDividerLine(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val dashHeight = 7.dp.toPx()
        val gapHeight = 5.dp.toPx()
        var y = 0f
        val x = size.width / 2f
        while (y < size.height) {
            val endY = (y + dashHeight).coerceAtMost(size.height)
            drawLine(
                color = Color(0xFF334155),
                start = Offset(x, y),
                end = Offset(x, endY),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round
            )
            y += dashHeight + gapHeight
        }
    }
}

@Composable
private fun WazeLaneSlotCell(
    slot: WazeLaneSlot,
    modifier: Modifier = Modifier
) {
    val arrowColor by animateColorAsState(
        targetValue = if (slot.isActive) Color.White else Color(0xFF4B5563),
        animationSpec = tween(durationMillis = 250),
        label = "lane_arrow_color"
    )
    val bgColor by animateColorAsState(
        targetValue = if (slot.isActive) Color.White.copy(alpha = 0.09f) else Color.Transparent,
        animationSpec = tween(durationMillis = 250),
        label = "lane_bg_color"
    )
    val barColor by animateColorAsState(
        targetValue = if (slot.isActive) Color.White else Color.Transparent,
        animationSpec = tween(durationMillis = 250),
        label = "lane_bar_color"
    )

    Box(
        modifier = modifier
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(44.dp)
                .padding(bottom = 2.dp)
        ) {
            drawLaneDirectionArrow(
                direction = slot.direction,
                color = arrowColor,
                strokeWidthPx = (if (slot.isActive) 4.2.dp else 3.2.dp).toPx()
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 3.dp)
                .width(26.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(barColor)
        )
    }
}

private fun DrawScope.drawLaneDirectionArrow(
    direction: WazeLaneDirection,
    color: Color,
    strokeWidthPx: Float
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val bottomY = h * 0.86f
    val stroke = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val headLen = w * 0.21f

    when (direction) {
        WazeLaneDirection.STRAIGHT -> {
            val tip = Offset(cx, h * 0.16f)
            drawLine(color, Offset(cx, bottomY), tip, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
            drawArrowHead(color, tip, angleRad = -PI.toFloat() / 2f, headLen = headLen, strokeWidthPx = strokeWidthPx)
        }

        WazeLaneDirection.LEFT -> {
            val path = Path().apply {
                moveTo(w * 0.62f, bottomY)
                lineTo(w * 0.62f, h * 0.46f)
                quadraticTo(w * 0.62f, h * 0.30f, w * 0.46f, h * 0.30f)
                lineTo(w * 0.20f, h * 0.30f)
            }
            drawPath(path, color = color, style = stroke)
            drawArrowHead(color, Offset(w * 0.20f, h * 0.30f), angleRad = PI.toFloat(), headLen = headLen, strokeWidthPx = strokeWidthPx)
        }

        WazeLaneDirection.SLIGHT_LEFT -> {
            val tip = Offset(w * 0.26f, h * 0.20f)
            val knee = Offset(w * 0.60f, h * 0.54f)
            val path = Path().apply {
                moveTo(w * 0.60f, bottomY)
                lineTo(knee.x, knee.y)
                lineTo(tip.x, tip.y)
            }
            drawPath(path, color = color, style = stroke)
            val ang = atan2((tip.y - knee.y), (tip.x - knee.x))
            drawArrowHead(color, tip, angleRad = ang, headLen = headLen, strokeWidthPx = strokeWidthPx)
        }

        WazeLaneDirection.SHARP_LEFT -> {
            val tip = Offset(w * 0.20f, h * 0.56f)
            val path = Path().apply {
                moveTo(w * 0.68f, bottomY)
                lineTo(w * 0.68f, h * 0.34f)
                quadraticTo(w * 0.68f, h * 0.18f, w * 0.46f, h * 0.28f)
                lineTo(tip.x, tip.y)
            }
            drawPath(path, color = color, style = stroke)
            val ang = atan2((tip.y - h * 0.28f), (tip.x - w * 0.46f))
            drawArrowHead(color, tip, angleRad = ang, headLen = headLen, strokeWidthPx = strokeWidthPx)
        }

        WazeLaneDirection.RIGHT -> {
            val path = Path().apply {
                moveTo(w * 0.38f, bottomY)
                lineTo(w * 0.38f, h * 0.46f)
                quadraticTo(w * 0.38f, h * 0.30f, w * 0.54f, h * 0.30f)
                lineTo(w * 0.80f, h * 0.30f)
            }
            drawPath(path, color = color, style = stroke)
            drawArrowHead(color, Offset(w * 0.80f, h * 0.30f), angleRad = 0f, headLen = headLen, strokeWidthPx = strokeWidthPx)
        }

        WazeLaneDirection.SLIGHT_RIGHT -> {
            val tip = Offset(w * 0.74f, h * 0.20f)
            val knee = Offset(w * 0.40f, h * 0.54f)
            val path = Path().apply {
                moveTo(w * 0.40f, bottomY)
                lineTo(knee.x, knee.y)
                lineTo(tip.x, tip.y)
            }
            drawPath(path, color = color, style = stroke)
            val ang = atan2((tip.y - knee.y), (tip.x - knee.x))
            drawArrowHead(color, tip, angleRad = ang, headLen = headLen, strokeWidthPx = strokeWidthPx)
        }

        WazeLaneDirection.SHARP_RIGHT -> {
            val tip = Offset(w * 0.80f, h * 0.56f)
            val path = Path().apply {
                moveTo(w * 0.32f, bottomY)
                lineTo(w * 0.32f, h * 0.34f)
                quadraticTo(w * 0.32f, h * 0.18f, w * 0.54f, h * 0.28f)
                lineTo(tip.x, tip.y)
            }
            drawPath(path, color = color, style = stroke)
            val ang = atan2((tip.y - h * 0.28f), (tip.x - w * 0.54f))
            drawArrowHead(color, tip, angleRad = ang, headLen = headLen, strokeWidthPx = strokeWidthPx)
        }

        WazeLaneDirection.U_TURN_LEFT -> {
            val tip = Offset(w * 0.28f, h * 0.72f)
            val path = Path().apply {
                moveTo(w * 0.68f, bottomY)
                lineTo(w * 0.68f, h * 0.42f)
                arcTo(
                    rect = Rect(w * 0.28f, h * 0.20f, w * 0.68f, h * 0.60f),
                    startAngleDegrees = 0f,
                    sweepAngleDegrees = -180f,
                    forceMoveTo = false
                )
                lineTo(tip.x, tip.y)
            }
            drawPath(path, color = color, style = stroke)
            drawArrowHead(color, tip, angleRad = PI.toFloat() / 2f, headLen = headLen * 0.9f, strokeWidthPx = strokeWidthPx)
        }

        WazeLaneDirection.U_TURN_RIGHT -> {
            val tip = Offset(w * 0.72f, h * 0.72f)
            val path = Path().apply {
                moveTo(w * 0.32f, bottomY)
                lineTo(w * 0.32f, h * 0.42f)
                arcTo(
                    rect = Rect(w * 0.32f, h * 0.20f, w * 0.72f, h * 0.60f),
                    startAngleDegrees = 180f,
                    sweepAngleDegrees = 180f,
                    forceMoveTo = false
                )
                lineTo(tip.x, tip.y)
            }
            drawPath(path, color = color, style = stroke)
            drawArrowHead(color, tip, angleRad = PI.toFloat() / 2f, headLen = headLen * 0.9f, strokeWidthPx = strokeWidthPx)
        }

        WazeLaneDirection.ROUNDABOUT -> {
            val ringCenter = Offset(cx, h * 0.48f)
            val ringR = w * 0.17f
            drawCircle(color = color, radius = ringR, center = ringCenter, style = stroke)
            drawLine(color, Offset(cx, bottomY), Offset(cx, ringCenter.y + ringR), strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
            val tip = Offset(cx, h * 0.14f)
            drawLine(color, Offset(cx, ringCenter.y - ringR), tip, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
            drawArrowHead(color, tip, angleRad = -PI.toFloat() / 2f, headLen = headLen * 0.85f, strokeWidthPx = strokeWidthPx)
        }

        WazeLaneDirection.DESTINATION -> {
            val poleX = w * 0.34f
            drawLine(color, Offset(poleX, bottomY), Offset(poleX, h * 0.22f), strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
            val flagPath = Path().apply {
                moveTo(poleX, h * 0.22f)
                lineTo(w * 0.76f, h * 0.32f)
                lineTo(poleX, h * 0.46f)
                close()
            }
            drawPath(flagPath, color = color)
        }
    }
}

private fun DrawScope.drawArrowHead(
    color: Color,
    tip: Offset,
    angleRad: Float,
    headLen: Float,
    strokeWidthPx: Float
) {
    val spread = (38.0 * PI / 180.0).toFloat()
    val backAngle1 = angleRad + PI.toFloat() - spread
    val backAngle2 = angleRad + PI.toFloat() + spread
    val p1 = Offset(tip.x + cos(backAngle1) * headLen, tip.y + sin(backAngle1) * headLen)
    val p2 = Offset(tip.x + cos(backAngle2) * headLen, tip.y + sin(backAngle2) * headLen)
    val path = Path().apply {
        moveTo(p1.x, p1.y)
        lineTo(tip.x, tip.y)
        lineTo(p2.x, p2.y)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Original playful cartoon drawings & micro-animations for RutaSV Offline.
 * Bold rounded outlines + cheerful flat fills inspired by friendly navigation apps,
 * staying sharp at every density without inflating APK size.
 */

private val InkOutline = Color(0xFF142133)

enum class BuddyMood {
    HAPPY,
    WAVING,
    READY
}

/**
 * Cheerful little RutaSV car-buddy mascot with soft cyan/teal shell, rosy cheeks,
 * smiling eyes, wheels, and a tiny glowing GPS roof pin. Gently bounces and blinks.
 */
@Composable
fun RutaSvBuddyMascot(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    mood: BuddyMood = BuddyMood.HAPPY,
    bodyColor: Color = Color(0xFF67E8F9),
    cheekColor: Color = Color(0xFFFDA4AF),
    interactive: Boolean = true
) {
    val infinite = rememberInfiniteTransition(label = "rutasv_buddy")
    val bobOffset by infinite.animateFloat(
        initialValue = -2.2f,
        targetValue = 2.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "buddy_bob"
    )
    val tiltDeg by infinite.animateFloat(
        initialValue = -3.2f,
        targetValue = 3.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "buddy_tilt"
    )
    val antennaGlow by infinite.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "buddy_antenna"
    )

    var tapTick by remember { mutableIntStateOf(0) }
    var isExcited by remember { mutableIntStateOf(0) }
    LaunchedEffect(tapTick) {
        if (tapTick > 0) {
            isExcited = 1
            delay(420)
            isExcited = 0
        }
    }

    val scaleBonus = if (isExcited > 0) 1.12f else 1.0f
    val extraRotation = if (isExcited > 0) -10f else 0f

    val clickModifier = if (interactive) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null
        ) { tapTick++ }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .size(size)
            .then(clickModifier)
            .graphicsLayer {
                translationY = bobOffset * density
                rotationZ = tiltDeg + extraRotation
                scaleX = scaleBonus
                scaleY = scaleBonus
            }
    ) {
        val w = this.size.width
        val h = this.size.height
        val stroke = (w * 0.055f).coerceAtLeast(2f)

        // Ground shadow ellipse
        drawOval(
            color = Color(0x280F172A),
            topLeft = Offset(w * 0.20f, h * 0.87f),
            size = Size(w * 0.60f, h * 0.09f)
        )

        // Tiny antenna stalk + glowing pin on roof
        drawLine(
            color = InkOutline,
            start = Offset(w * 0.50f, h * 0.22f),
            end = Offset(w * 0.50f, h * 0.11f),
            strokeWidth = stroke * 0.9f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = Color(0xFF00BFA5).copy(alpha = 0.28f * antennaGlow),
            radius = w * 0.105f,
            center = Offset(w * 0.50f, h * 0.095f)
        )
        drawCircle(
            color = Color(0xFF22E5C7),
            radius = w * 0.068f,
            center = Offset(w * 0.50f, h * 0.095f)
        )
        drawCircle(
            color = InkOutline,
            radius = w * 0.068f,
            center = Offset(w * 0.50f, h * 0.095f),
            style = Stroke(width = stroke * 0.72f)
        )

        // Wheels
        val wheelR = w * 0.095f
        val wheelY = h * 0.82f
        drawCircle(color = InkOutline, radius = wheelR, center = Offset(w * 0.34f, wheelY))
        drawCircle(color = Color(0xFFE2E8F0), radius = wheelR * 0.40f, center = Offset(w * 0.34f, wheelY))
        drawCircle(color = InkOutline, radius = wheelR, center = Offset(w * 0.68f, wheelY))
        drawCircle(color = Color(0xFFE2E8F0), radius = wheelR * 0.40f, center = Offset(w * 0.68f, wheelY))

        // Rounded cheerful buddy car silhouette
        val bodyPath = Path().apply {
            moveTo(w * 0.15f, h * 0.62f)
            cubicTo(w * 0.12f, h * 0.38f, w * 0.27f, h * 0.22f, w * 0.50f, h * 0.22f)
            cubicTo(w * 0.74f, h * 0.22f, w * 0.89f, h * 0.38f, w * 0.87f, h * 0.62f)
            cubicTo(w * 0.86f, h * 0.77f, w * 0.74f, h * 0.81f, w * 0.50f, h * 0.81f)
            cubicTo(w * 0.26f, h * 0.81f, w * 0.14f, h * 0.77f, w * 0.15f, h * 0.62f)
            close()
        }
        drawPath(bodyPath, color = bodyColor)

        // Soft glossy highlight arc on forehead
        drawArc(
            color = Color.White.copy(alpha = 0.62f),
            startAngle = 200f,
            sweepAngle = 72f,
            useCenter = false,
            topLeft = Offset(w * 0.24f, h * 0.28f),
            size = Size(w * 0.36f, h * 0.24f),
            style = Stroke(width = stroke * 0.9f, cap = StrokeCap.Round)
        )

        // Main bold outline
        drawPath(
            path = bodyPath,
            color = InkOutline,
            style = Stroke(width = stroke, join = StrokeJoin.Round, cap = StrokeCap.Round)
        )

        // Rosy cheeks
        drawOval(
            color = cheekColor.copy(alpha = 0.75f),
            topLeft = Offset(w * 0.22f, h * 0.56f),
            size = Size(w * 0.13f, h * 0.08f)
        )
        drawOval(
            color = cheekColor.copy(alpha = 0.75f),
            topLeft = Offset(w * 0.67f, h * 0.56f),
            size = Size(w * 0.13f, h * 0.08f)
        )

        // Expressive happy eyes (arches)
        val eyeStroke = Stroke(width = stroke * 0.88f, cap = StrokeCap.Round)
        drawArc(
            color = InkOutline,
            startAngle = 200f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(w * 0.30f, h * 0.42f),
            size = Size(w * 0.14f, h * 0.13f),
            style = eyeStroke
        )
        if (mood == BuddyMood.WAVING || isExcited > 0) {
            drawCircle(
                color = InkOutline,
                radius = w * 0.042f,
                center = Offset(w * 0.64f, h * 0.48f)
            )
            drawCircle(
                color = Color.White,
                radius = w * 0.015f,
                center = Offset(w * 0.628f, h * 0.466f)
            )
        } else {
            drawArc(
                color = InkOutline,
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(w * 0.57f, h * 0.42f),
                size = Size(w * 0.14f, h * 0.13f),
                style = eyeStroke
            )
        }

        // Big cheerful open smile
        val mouthPath = Path().apply {
            moveTo(w * 0.38f, h * 0.58f)
            lineTo(w * 0.64f, h * 0.58f)
            cubicTo(w * 0.63f, h * 0.73f, w * 0.39f, h * 0.73f, w * 0.38f, h * 0.58f)
            close()
        }
        drawPath(mouthPath, color = Color(0xFF7F1D1D))
        drawOval(
            color = Color(0xFFFB7185),
            topLeft = Offset(w * 0.44f, h * 0.645f),
            size = Size(w * 0.14f, h * 0.06f)
        )
        drawPath(
            mouthPath,
            color = InkOutline,
            style = Stroke(width = stroke * 0.75f, join = StrokeJoin.Round)
        )

        // Small happy twinkle when ready
        if (mood == BuddyMood.READY) {
            drawMiniSparkle(Offset(w * 0.87f, h * 0.24f), w * 0.08f, Color(0xFFFACC15))
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMiniSparkle(
    center: Offset,
    radius: Float,
    color: Color
) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, color = color)
}

@Composable
fun HouseCartoonIcon(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.07f).coerceAtLeast(1.6f)

        val walls = Path().apply {
            moveTo(w * 0.20f, h * 0.46f)
            lineTo(w * 0.50f, h * 0.22f)
            lineTo(w * 0.80f, h * 0.46f)
            lineTo(w * 0.80f, h * 0.84f)
            lineTo(w * 0.20f, h * 0.84f)
            close()
        }
        drawPath(walls, color = Color(0xFFFFEDD5))
        drawPath(walls, color = InkOutline, style = Stroke(width = s, join = StrokeJoin.Round))

        // Door
        drawRoundRect(
            color = Color(0xFFFB923C),
            topLeft = Offset(w * 0.42f, h * 0.56f),
            size = Size(w * 0.16f, h * 0.28f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.42f, h * 0.56f),
            size = Size(w * 0.16f, h * 0.28f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
            style = Stroke(width = s * 0.8f)
        )

        // Warm coral-red roof
        val roof = Path().apply {
            moveTo(w * 0.10f, h * 0.49f)
            lineTo(w * 0.50f, h * 0.15f)
            lineTo(w * 0.90f, h * 0.49f)
        }
        drawPath(
            roof,
            color = Color(0xFFEF4444),
            style = Stroke(width = s * 2.0f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            roof,
            color = InkOutline,
            style = Stroke(width = s * 0.72f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun BriefcaseCartoonIcon(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.07f).coerceAtLeast(1.6f)

        // Handle
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.36f, h * 0.18f),
            size = Size(w * 0.28f, h * 0.20f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
            style = Stroke(width = s * 1.1f)
        )
        // Body
        drawRoundRect(
            color = Color(0xFFD97706),
            topLeft = Offset(w * 0.12f, h * 0.32f),
            size = Size(w * 0.76f, h * 0.52f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
        )
        // Top flap
        drawRoundRect(
            color = Color(0xFFF59E0B),
            topLeft = Offset(w * 0.12f, h * 0.32f),
            size = Size(w * 0.76f, h * 0.24f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
        )
        // Outline
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.12f, h * 0.32f),
            size = Size(w * 0.76f, h * 0.52f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = Stroke(width = s)
        )
        // Clasp
        drawRoundRect(
            color = Color(0xFFFEF08A),
            topLeft = Offset(w * 0.43f, h * 0.48f),
            size = Size(w * 0.14f, h * 0.14f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.43f, h * 0.48f),
            size = Size(w * 0.14f, h * 0.14f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
            style = Stroke(width = s * 0.75f)
        )
    }
}

@Composable
fun BookmarkCartoonIcon(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.07f).coerceAtLeast(1.6f)
        val path = Path().apply {
            moveTo(w * 0.24f, h * 0.18f)
            quadraticTo(w * 0.24f, h * 0.14f, w * 0.30f, h * 0.14f)
            lineTo(w * 0.70f, h * 0.14f)
            quadraticTo(w * 0.76f, h * 0.14f, w * 0.76f, h * 0.18f)
            lineTo(w * 0.76f, h * 0.84f)
            lineTo(w * 0.50f, h * 0.68f)
            lineTo(w * 0.24f, h * 0.84f)
            close()
        }
        drawPath(path, color = Color(0xFFFF7A1A))
        drawLine(
            color = Color(0xFFFFD8A8),
            start = Offset(w * 0.34f, h * 0.25f),
            end = Offset(w * 0.34f, h * 0.60f),
            strokeWidth = s * 0.9f,
            cap = StrokeCap.Round
        )
        drawPath(path, color = InkOutline, style = Stroke(width = s, join = StrokeJoin.Round))
    }
}

@Composable
fun FuelCartoonIcon(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.07f).coerceAtLeast(1.6f)

        // Hose on right
        val hose = Path().apply {
            moveTo(w * 0.66f, h * 0.42f)
            cubicTo(w * 0.86f, h * 0.42f, w * 0.86f, h * 0.76f, w * 0.76f, h * 0.74f)
            lineTo(w * 0.76f, h * 0.32f)
            lineTo(w * 0.70f, h * 0.26f)
        }
        drawPath(hose, color = InkOutline, style = Stroke(width = s * 1.1f, cap = StrokeCap.Round))

        // Pump body
        drawRoundRect(
            color = Color(0xFF10B981),
            topLeft = Offset(w * 0.18f, h * 0.18f),
            size = Size(w * 0.48f, h * 0.66f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
        )
        // Screen window
        drawRoundRect(
            color = Color(0xFFECFDF5),
            topLeft = Offset(w * 0.26f, h * 0.27f),
            size = Size(w * 0.32f, h * 0.20f),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.26f, h * 0.27f),
            size = Size(w * 0.32f, h * 0.20f),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
            style = Stroke(width = s * 0.75f)
        )
        // Base & outline
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.18f, h * 0.18f),
            size = Size(w * 0.48f, h * 0.66f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
            style = Stroke(width = s)
        )
        drawLine(
            color = InkOutline,
            start = Offset(w * 0.12f, h * 0.85f),
            end = Offset(w * 0.72f, h * 0.85f),
            strokeWidth = s * 1.2f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun FoodCartoonIcon(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.07f).coerceAtLeast(1.6f)

        // Fork (left)
        drawLine(
            color = Color(0xFF38BDF8),
            start = Offset(w * 0.32f, h * 0.46f),
            end = Offset(w * 0.32f, h * 0.84f),
            strokeWidth = s * 1.6f,
            cap = StrokeCap.Round
        )
        drawArc(
            color = InkOutline,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.20f, h * 0.22f),
            size = Size(w * 0.24f, h * 0.24f),
            style = Stroke(width = s * 0.9f, cap = StrokeCap.Round)
        )
        listOf(0.22f, 0.32f, 0.42f).forEach { x ->
            drawLine(
                color = InkOutline,
                start = Offset(w * x, h * 0.16f),
                end = Offset(w * x, h * 0.34f),
                strokeWidth = s * 0.85f,
                cap = StrokeCap.Round
            )
        }
        drawLine(
            color = InkOutline,
            start = Offset(w * 0.32f, h * 0.46f),
            end = Offset(w * 0.32f, h * 0.84f),
            strokeWidth = s * 0.85f,
            cap = StrokeCap.Round
        )

        // Spoon (right)
        drawLine(
            color = Color(0xFFFB7185),
            start = Offset(w * 0.68f, h * 0.48f),
            end = Offset(w * 0.68f, h * 0.84f),
            strokeWidth = s * 1.6f,
            cap = StrokeCap.Round
        )
        drawOval(
            color = Color(0xFF38BDF8),
            topLeft = Offset(w * 0.56f, h * 0.16f),
            size = Size(w * 0.24f, h * 0.32f)
        )
        drawOval(
            color = InkOutline,
            topLeft = Offset(w * 0.56f, h * 0.16f),
            size = Size(w * 0.24f, h * 0.32f),
            style = Stroke(width = s * 0.9f)
        )
        drawLine(
            color = InkOutline,
            start = Offset(w * 0.68f, h * 0.48f),
            end = Offset(w * 0.68f, h * 0.84f),
            strokeWidth = s * 0.85f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun HospitalCartoonIcon(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.07f).coerceAtLeast(1.6f)
        drawRoundRect(
            color = Color(0xFFFEE2E2),
            topLeft = Offset(w * 0.14f, h * 0.14f),
            size = Size(w * 0.72f, h * 0.72f),
            cornerRadius = CornerRadius(w * 0.22f, w * 0.22f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.14f, h * 0.14f),
            size = Size(w * 0.72f, h * 0.72f),
            cornerRadius = CornerRadius(w * 0.22f, w * 0.22f),
            style = Stroke(width = s)
        )
        val crossColor = Color(0xFFEF4444)
        drawRoundRect(
            color = crossColor,
            topLeft = Offset(w * 0.42f, h * 0.27f),
            size = Size(w * 0.16f, h * 0.46f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
        )
        drawRoundRect(
            color = crossColor,
            topLeft = Offset(w * 0.27f, h * 0.42f),
            size = Size(w * 0.46f, h * 0.16f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
        )
    }
}

@Composable
fun ParkCartoonIcon(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.068f).coerceAtLeast(1.5f)
        // Trunk
        drawRoundRect(
            color = Color(0xFF92400E),
            topLeft = Offset(w * 0.43f, h * 0.56f),
            size = Size(w * 0.14f, h * 0.28f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.43f, h * 0.56f),
            size = Size(w * 0.14f, h * 0.28f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
            style = Stroke(width = s * 0.8f)
        )
        // Fluffy canopy
        drawCircle(color = Color(0xFF22C55E), radius = w * 0.22f, center = Offset(w * 0.34f, h * 0.46f))
        drawCircle(color = Color(0xFF4ADE80), radius = w * 0.22f, center = Offset(w * 0.66f, h * 0.46f))
        drawCircle(color = Color(0xFF16A34A), radius = w * 0.25f, center = Offset(w * 0.50f, h * 0.32f))
        drawCircle(color = InkOutline, radius = w * 0.22f, center = Offset(w * 0.34f, h * 0.46f), style = Stroke(width = s * 0.8f))
        drawCircle(color = InkOutline, radius = w * 0.22f, center = Offset(w * 0.66f, h * 0.46f), style = Stroke(width = s * 0.8f))
        drawCircle(color = InkOutline, radius = w * 0.25f, center = Offset(w * 0.50f, h * 0.32f), style = Stroke(width = s * 0.8f))
        drawCircle(color = Color(0xFF22C55E), radius = w * 0.21f, center = Offset(w * 0.50f, h * 0.42f))
    }
}

@Composable
fun BankCartoonIcon(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.07f).coerceAtLeast(1.6f)
        drawCircle(color = Color(0xFFFACC15), radius = w * 0.36f, center = Offset(w * 0.50f, h * 0.50f))
        drawCircle(color = Color(0xFFFEF08A), radius = w * 0.26f, center = Offset(w * 0.50f, h * 0.50f))
        drawCircle(color = InkOutline, radius = w * 0.36f, center = Offset(w * 0.50f, h * 0.50f), style = Stroke(width = s))
        // Simple '$' vertical bar + S curve
        drawLine(
            color = InkOutline,
            start = Offset(w * 0.50f, h * 0.28f),
            end = Offset(w * 0.50f, h * 0.72f),
            strokeWidth = s * 0.85f,
            cap = StrokeCap.Round
        )
        val sPath = Path().apply {
            moveTo(w * 0.58f, h * 0.37f)
            cubicTo(w * 0.42f, h * 0.30f, w * 0.38f, h * 0.47f, w * 0.50f, h * 0.50f)
            cubicTo(w * 0.62f, h * 0.53f, w * 0.58f, h * 0.70f, w * 0.42f, h * 0.63f)
        }
        drawPath(sPath, color = InkOutline, style = Stroke(width = s * 0.85f, cap = StrokeCap.Round))
    }
}

@Composable
fun CalendarCartoonIcon(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.068f).coerceAtLeast(1.5f)
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.14f, h * 0.22f),
            size = Size(w * 0.72f, h * 0.64f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
        )
        drawRoundRect(
            color = Color(0xFF0EA5E9),
            topLeft = Offset(w * 0.14f, h * 0.22f),
            size = Size(w * 0.72f, h * 0.22f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.14f, h * 0.22f),
            size = Size(w * 0.72f, h * 0.64f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            style = Stroke(width = s)
        )
        listOf(0.32f, 0.68f).forEach { x ->
            drawLine(
                color = InkOutline,
                start = Offset(w * x, h * 0.14f),
                end = Offset(w * x, h * 0.29f),
                strokeWidth = s * 1.1f,
                cap = StrokeCap.Round
            )
        }
        // Checkmark
        val check = Path().apply {
            moveTo(w * 0.34f, h * 0.62f)
            lineTo(w * 0.46f, h * 0.72f)
            lineTo(w * 0.67f, h * 0.52f)
        }
        drawPath(
            check,
            color = Color(0xFF10B981),
            style = Stroke(width = s * 1.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun MapPinCartoonIcon(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.07f).coerceAtLeast(1.6f)
        val pin = Path().apply {
            addOval(Rect(w * 0.22f, h * 0.14f, w * 0.78f, h * 0.64f))
            moveTo(w * 0.28f, h * 0.52f)
            lineTo(w * 0.50f, h * 0.86f)
            lineTo(w * 0.72f, h * 0.52f)
            close()
        }
        drawPath(pin, color = Color(0xFFEF4444))
        drawPath(pin, color = InkOutline, style = Stroke(width = s, join = StrokeJoin.Round))
        drawCircle(color = Color.White, radius = w * 0.13f, center = Offset(w * 0.50f, h * 0.39f))
        drawCircle(color = InkOutline, radius = w * 0.13f, center = Offset(w * 0.50f, h * 0.39f), style = Stroke(width = s * 0.7f))
    }
}

@Composable
fun ClipboardCartoonIcon(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.068f).coerceAtLeast(1.5f)
        drawRoundRect(
            color = Color(0xFFBAE6FD),
            topLeft = Offset(w * 0.20f, h * 0.20f),
            size = Size(w * 0.60f, h * 0.66f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.20f, h * 0.20f),
            size = Size(w * 0.60f, h * 0.66f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
            style = Stroke(width = s)
        )
        // Clip top
        drawRoundRect(
            color = Color(0xFF0099FF),
            topLeft = Offset(w * 0.36f, h * 0.13f),
            size = Size(w * 0.28f, h * 0.14f),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.36f, h * 0.13f),
            size = Size(w * 0.28f, h * 0.14f),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
            style = Stroke(width = s * 0.75f)
        )
        // Lines
        listOf(0.42f, 0.56f, 0.70f).forEachIndexed { idx, y ->
            drawLine(
                color = InkOutline,
                start = Offset(w * 0.32f, h * y),
                end = Offset(w * if (idx == 2) 0.56f else 0.68f, h * y),
                strokeWidth = s * 0.8f,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun CompassCartoonIcon(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    val infinite = rememberInfiniteTransition(label = "compass_wiggle")
    val angle by infinite.animateFloat(
        initialValue = -10f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "needle_angle"
    )
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.07f).coerceAtLeast(1.6f)
        val c = Offset(w * 0.50f, h * 0.50f)
        drawCircle(color = Color(0xFFE0F2FE), radius = w * 0.36f, center = c)
        drawCircle(color = InkOutline, radius = w * 0.36f, center = c, style = Stroke(width = s))
        rotate(degrees = angle, pivot = c) {
            val topNeedle = Path().apply {
                moveTo(c.x, h * 0.24f)
                lineTo(c.x + w * 0.10f, c.y)
                lineTo(c.x - w * 0.10f, c.y)
                close()
            }
            val botNeedle = Path().apply {
                moveTo(c.x, h * 0.76f)
                lineTo(c.x + w * 0.10f, c.y)
                lineTo(c.x - w * 0.10f, c.y)
                close()
            }
            drawPath(topNeedle, color = Color(0xFFEF4444))
            drawPath(botNeedle, color = Color(0xFF0099FF))
            drawPath(topNeedle, color = InkOutline, style = Stroke(width = s * 0.55f, join = StrokeJoin.Round))
            drawPath(botNeedle, color = InkOutline, style = Stroke(width = s * 0.55f, join = StrokeJoin.Round))
        }
        drawCircle(color = Color.White, radius = w * 0.055f, center = c)
    }
}

@Composable
fun SparkleStarCartoonIcon(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    val infinite = rememberInfiniteTransition(label = "sparkle_spin")
    val pulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sparkle_pulse"
    )
    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = pulse
                scaleY = pulse
            }
    ) {
        val w = this.size.width
        val h = this.size.height
        drawMiniSparkle(Offset(w * 0.46f, h * 0.52f), w * 0.30f, Color(0xFFF59E0B))
        drawMiniSparkle(Offset(w * 0.76f, h * 0.26f), w * 0.14f, Color(0xFF22E5C7))
    }
}

/**
 * Clean 3-bar hamburger icon styled like the top-left button in the Waze screenshot,
 * with an optional red notification dot when an update is available.
 */
@Composable
fun PlayfulMenuIcon(
    showBadgeDot: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 2.6.dp.toPx()
        drawLine(
            color = tint,
            start = Offset(w * 0.14f, h * 0.28f),
            end = Offset(w * 0.62f, h * 0.28f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.14f, h * 0.52f),
            end = Offset(w * 0.86f, h * 0.52f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.14f, h * 0.76f),
            end = Offset(w * 0.70f, h * 0.76f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        if (showBadgeDot) {
            drawCircle(
                color = Color(0xFFEF4444),
                radius = 4.2.dp.toPx(),
                center = Offset(w * 0.82f, h * 0.24f)
            )
        }
    }
}

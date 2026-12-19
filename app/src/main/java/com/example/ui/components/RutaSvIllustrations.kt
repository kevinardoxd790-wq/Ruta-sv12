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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Chunky, playful, sticker-style animated vector illustrations for RutaSV Offline.
 * Bold rounded ink outlines, warm highlights, and gentle idle animations following
 * the lively feel of friendly navigation apps while keeping RutaSV's own identity.
 */

private val InkOutline = Color(0xFF111827)

enum class BuddyMood {
    HAPPY,
    WAVING,
    READY
}

/**
 * Cheerful chunky RutaSV car-buddy mascot with plump silhouette, bold rounded ink,
 * rosy cheeks, big happy grin, bouncing wheels, and a glowing GPS roof pin.
 */
@Composable
fun RutaSvBuddyMascot(
    modifier: Modifier = Modifier,
    size: Dp = 68.dp,
    mood: BuddyMood = BuddyMood.HAPPY,
    bodyColor: Color = Color(0xFF6CE5F7),
    cheekColor: Color = Color(0xFFFB7185),
    interactive: Boolean = true
) {
    val infinite = rememberInfiniteTransition(label = "rutasv_buddy")
    val bobOffset by infinite.animateFloat(
        initialValue = -2.8f,
        targetValue = 2.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "buddy_bob"
    )
    val squash by infinite.animateFloat(
        initialValue = 1.03f,
        targetValue = 0.97f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "buddy_squash"
    )
    val tiltDeg by infinite.animateFloat(
        initialValue = -3.8f,
        targetValue = 3.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "buddy_tilt"
    )
    val antennaGlow by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 820, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "buddy_antenna"
    )

    var tapTick by remember { mutableIntStateOf(0) }
    var isExcited by remember { mutableIntStateOf(0) }
    LaunchedEffect(tapTick) {
        if (tapTick > 0) {
            isExcited = 1
            delay(460)
            isExcited = 0
        }
    }

    val scaleBonus = if (isExcited > 0) 1.15f else 1.0f
    val extraRotation = if (isExcited > 0) -11f else 0f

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
                scaleX = (2f - squash) * scaleBonus
                scaleY = squash * scaleBonus
            }
    ) {
        val w = this.size.width
        val h = this.size.height
        val stroke = (w * 0.068f).coerceAtLeast(2.2f)

        // Soft bouncy ground shadow
        drawOval(
            color = Color(0x240F172A),
            topLeft = Offset(w * 0.16f, h * 0.87f),
            size = Size(w * 0.68f, h * 0.095f)
        )

        // Tiny glowing GPS antenna pin on top
        drawLine(
            color = InkOutline,
            start = Offset(w * 0.50f, h * 0.24f),
            end = Offset(w * 0.50f, h * 0.115f),
            strokeWidth = stroke * 0.82f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = Color(0xFF00D1B2).copy(alpha = 0.28f * antennaGlow),
            radius = w * 0.115f,
            center = Offset(w * 0.50f, h * 0.10f)
        )
        drawCircle(
            color = Color(0xFF2EE6C9),
            radius = w * 0.072f,
            center = Offset(w * 0.50f, h * 0.10f)
        )
        drawCircle(
            color = InkOutline,
            radius = w * 0.072f,
            center = Offset(w * 0.50f, h * 0.10f),
            style = Stroke(width = stroke * 0.68f)
        )

        // Chunky rounded wheels
        val wheelR = w * 0.105f
        val wheelY = h * 0.81f
        drawCircle(color = InkOutline, radius = wheelR, center = Offset(w * 0.33f, wheelY))
        drawCircle(color = Color.White, radius = wheelR * 0.34f, center = Offset(w * 0.33f, wheelY))
        drawCircle(color = InkOutline, radius = wheelR, center = Offset(w * 0.69f, wheelY))
        drawCircle(color = Color.White, radius = wheelR * 0.34f, center = Offset(w * 0.69f, wheelY))

        // Plump friendly buddy silhouette
        val bodyPath = Path().apply {
            moveTo(w * 0.11f, h * 0.63f)
            cubicTo(w * 0.09f, h * 0.36f, w * 0.25f, h * 0.21f, w * 0.50f, h * 0.21f)
            cubicTo(w * 0.76f, h * 0.21f, w * 0.91f, h * 0.36f, w * 0.89f, h * 0.63f)
            cubicTo(w * 0.87f, h * 0.78f, w * 0.74f, h * 0.81f, w * 0.50f, h * 0.81f)
            cubicTo(w * 0.25f, h * 0.81f, w * 0.13f, h * 0.78f, w * 0.11f, h * 0.63f)
            close()
        }
        drawPath(bodyPath, color = bodyColor)

        // Subtle warm bottom shading for 3D sticker depth
        drawOval(
            color = Color(0xFF0099CC).copy(alpha = 0.20f),
            topLeft = Offset(w * 0.14f, h * 0.63f),
            size = Size(w * 0.72f, h * 0.18f)
        )

        // Glossy jelly highlight bubble
        drawOval(
            color = Color.White.copy(alpha = 0.72f),
            topLeft = Offset(w * 0.24f, h * 0.28f),
            size = Size(w * 0.22f, h * 0.10f)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.65f),
            radius = w * 0.032f,
            center = Offset(w * 0.51f, h * 0.30f)
        )

        // Thick bold cartoon outline
        drawPath(
            path = bodyPath,
            color = InkOutline,
            style = Stroke(width = stroke, join = StrokeJoin.Round, cap = StrokeCap.Round)
        )

        // Rosy plump cheeks
        drawOval(
            color = cheekColor.copy(alpha = 0.62f),
            topLeft = Offset(w * 0.20f, h * 0.56f),
            size = Size(w * 0.13f, h * 0.085f)
        )
        drawOval(
            color = cheekColor.copy(alpha = 0.62f),
            topLeft = Offset(w * 0.68f, h * 0.56f),
            size = Size(w * 0.13f, h * 0.085f)
        )

        // Expressive eyes
        val eyeStroke = Stroke(width = stroke * 0.85f, cap = StrokeCap.Round)
        drawArc(
            color = InkOutline,
            startAngle = 195f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(w * 0.28f, h * 0.42f),
            size = Size(w * 0.15f, h * 0.13f),
            style = eyeStroke
        )
        if (mood == BuddyMood.WAVING || isExcited > 0) {
            drawCircle(
                color = InkOutline,
                radius = w * 0.048f,
                center = Offset(w * 0.65f, h * 0.485f)
            )
            drawCircle(
                color = Color.White,
                radius = w * 0.018f,
                center = Offset(w * 0.635f, h * 0.468f)
            )
        } else {
            drawArc(
                color = InkOutline,
                startAngle = 195f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(w * 0.57f, h * 0.42f),
                size = Size(w * 0.15f, h * 0.13f),
                style = eyeStroke
            )
        }

        // Joyful chunky open smile
        val mouthPath = Path().apply {
            moveTo(w * 0.36f, h * 0.58f)
            lineTo(w * 0.65f, h * 0.58f)
            cubicTo(w * 0.64f, h * 0.74f, w * 0.37f, h * 0.74f, w * 0.36f, h * 0.58f)
            close()
        }
        drawPath(mouthPath, color = Color(0xFF7F1D1D))
        drawOval(
            color = Color(0xFFFB7185),
            topLeft = Offset(w * 0.43f, h * 0.645f),
            size = Size(w * 0.16f, h * 0.07f)
        )
        drawPath(
            mouthPath,
            color = InkOutline,
            style = Stroke(width = stroke * 0.68f, join = StrokeJoin.Round)
        )

        if (mood == BuddyMood.READY) {
            drawMiniSparkle(Offset(w * 0.89f, h * 0.22f), w * 0.085f, Color(0xFFFACC15))
        }
    }
}

private fun DrawScope.drawMiniSparkle(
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
fun HouseCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.085f).coerceAtLeast(1.9f)

        val walls = Path().apply {
            moveTo(w * 0.17f, h * 0.48f)
            lineTo(w * 0.50f, h * 0.20f)
            lineTo(w * 0.83f, h * 0.48f)
            lineTo(w * 0.83f, h * 0.84f)
            lineTo(w * 0.17f, h * 0.84f)
            close()
        }
        drawPath(walls, color = Color(0xFFFFF1E0))
        drawPath(walls, color = InkOutline, style = Stroke(width = s, join = StrokeJoin.Round))

        // Chunky warm door
        drawRoundRect(
            color = Color(0xFFFF8A4C),
            topLeft = Offset(w * 0.41f, h * 0.55f),
            size = Size(w * 0.18f, h * 0.29f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.41f, h * 0.55f),
            size = Size(w * 0.18f, h * 0.29f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
            style = Stroke(width = s * 0.78f)
        )

        // Plump coral-red roof with ink edge
        val roof = Path().apply {
            moveTo(w * 0.09f, h * 0.50f)
            lineTo(w * 0.50f, h * 0.14f)
            lineTo(w * 0.91f, h * 0.50f)
        }
        drawPath(
            roof,
            color = InkOutline,
            style = Stroke(width = s * 2.35f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            roof,
            color = Color(0xFFFF6B57),
            style = Stroke(width = s * 1.35f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun BriefcaseCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.085f).coerceAtLeast(1.9f)

        // Rounded handle
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.34f, h * 0.16f),
            size = Size(w * 0.32f, h * 0.22f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = Stroke(width = s * 1.0f)
        )
        // Plump body
        drawRoundRect(
            color = Color(0xFFC25B00),
            topLeft = Offset(w * 0.10f, h * 0.31f),
            size = Size(w * 0.80f, h * 0.54f),
            cornerRadius = CornerRadius(w * 0.16f, w * 0.16f)
        )
        drawRoundRect(
            color = Color(0xFFFF981A),
            topLeft = Offset(w * 0.10f, h * 0.31f),
            size = Size(w * 0.80f, h * 0.27f),
            cornerRadius = CornerRadius(w * 0.16f, w * 0.16f)
        )
        // Shine pill
        drawLine(
            color = Color(0xFFFFE5B4),
            start = Offset(w * 0.22f, h * 0.40f),
            end = Offset(w * 0.42f, h * 0.40f),
            strokeWidth = s * 0.7f,
            cap = StrokeCap.Round
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.10f, h * 0.31f),
            size = Size(w * 0.80f, h * 0.54f),
            cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
            style = Stroke(width = s)
        )
        // Bright gold clasp
        drawRoundRect(
            color = Color(0xFFFFE042),
            topLeft = Offset(w * 0.42f, h * 0.48f),
            size = Size(w * 0.16f, h * 0.16f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.42f, h * 0.48f),
            size = Size(w * 0.16f, h * 0.16f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
            style = Stroke(width = s * 0.75f)
        )
    }
}

@Composable
fun BookmarkCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.085f).coerceAtLeast(1.9f)
        val path = Path().apply {
            moveTo(w * 0.21f, h * 0.19f)
            quadraticTo(w * 0.21f, h * 0.12f, w * 0.29f, h * 0.12f)
            lineTo(w * 0.71f, h * 0.12f)
            quadraticTo(w * 0.79f, h * 0.12f, w * 0.79f, h * 0.19f)
            lineTo(w * 0.79f, h * 0.85f)
            lineTo(w * 0.50f, h * 0.67f)
            lineTo(w * 0.21f, h * 0.85f)
            close()
        }
        drawPath(path, color = Color(0xFFFF7A1A))
        drawLine(
            color = Color(0xFFFFDFB8),
            start = Offset(w * 0.34f, h * 0.24f),
            end = Offset(w * 0.34f, h * 0.58f),
            strokeWidth = s * 0.85f,
            cap = StrokeCap.Round
        )
        drawPath(path, color = InkOutline, style = Stroke(width = s, join = StrokeJoin.Round))
    }
}

@Composable
fun FuelCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.085f).coerceAtLeast(1.9f)

        val hose = Path().apply {
            moveTo(w * 0.65f, h * 0.42f)
            cubicTo(w * 0.88f, h * 0.42f, w * 0.88f, h * 0.78f, w * 0.77f, h * 0.74f)
            lineTo(w * 0.77f, h * 0.30f)
            lineTo(w * 0.70f, h * 0.24f)
        }
        drawPath(hose, color = InkOutline, style = Stroke(width = s * 1.0f, cap = StrokeCap.Round))

        drawRoundRect(
            color = Color(0xFF1CC87B),
            topLeft = Offset(w * 0.16f, h * 0.16f),
            size = Size(w * 0.50f, h * 0.68f),
            cornerRadius = CornerRadius(w * 0.13f, w * 0.13f)
        )
        drawRoundRect(
            color = Color(0xFFECFDF5),
            topLeft = Offset(w * 0.25f, h * 0.26f),
            size = Size(w * 0.32f, h * 0.22f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.25f, h * 0.26f),
            size = Size(w * 0.32f, h * 0.22f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
            style = Stroke(width = s * 0.72f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.16f, h * 0.16f),
            size = Size(w * 0.50f, h * 0.68f),
            cornerRadius = CornerRadius(w * 0.13f, w * 0.13f),
            style = Stroke(width = s)
        )
        drawLine(
            color = InkOutline,
            start = Offset(w * 0.10f, h * 0.85f),
            end = Offset(w * 0.74f, h * 0.85f),
            strokeWidth = s * 1.05f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun FoodCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.085f).coerceAtLeast(1.8f)

        // Fork
        drawLine(
            color = Color(0xFF38BDF8),
            start = Offset(w * 0.32f, h * 0.46f),
            end = Offset(w * 0.32f, h * 0.84f),
            strokeWidth = s * 1.55f,
            cap = StrokeCap.Round
        )
        drawArc(
            color = InkOutline,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.19f, h * 0.22f),
            size = Size(w * 0.26f, h * 0.25f),
            style = Stroke(width = s * 0.88f, cap = StrokeCap.Round)
        )
        listOf(0.21f, 0.32f, 0.43f).forEach { x ->
            drawLine(
                color = InkOutline,
                start = Offset(w * x, h * 0.14f),
                end = Offset(w * x, h * 0.34f),
                strokeWidth = s * 0.82f,
                cap = StrokeCap.Round
            )
        }
        drawLine(
            color = InkOutline,
            start = Offset(w * 0.32f, h * 0.46f),
            end = Offset(w * 0.32f, h * 0.84f),
            strokeWidth = s * 0.80f,
            cap = StrokeCap.Round
        )

        // Spoon
        drawLine(
            color = Color(0xFFFF8A4C),
            start = Offset(w * 0.69f, h * 0.48f),
            end = Offset(w * 0.69f, h * 0.84f),
            strokeWidth = s * 1.55f,
            cap = StrokeCap.Round
        )
        drawOval(
            color = Color(0xFF67E8F9),
            topLeft = Offset(w * 0.56f, h * 0.14f),
            size = Size(w * 0.26f, h * 0.35f)
        )
        drawOval(
            color = InkOutline,
            topLeft = Offset(w * 0.56f, h * 0.14f),
            size = Size(w * 0.26f, h * 0.35f),
            style = Stroke(width = s * 0.88f)
        )
        drawLine(
            color = InkOutline,
            start = Offset(w * 0.69f, h * 0.48f),
            end = Offset(w * 0.69f, h * 0.84f),
            strokeWidth = s * 0.80f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun HospitalCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.085f).coerceAtLeast(1.9f)
        drawRoundRect(
            color = Color(0xFFFFE4E6),
            topLeft = Offset(w * 0.12f, h * 0.12f),
            size = Size(w * 0.76f, h * 0.76f),
            cornerRadius = CornerRadius(w * 0.24f, w * 0.24f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.12f, h * 0.12f),
            size = Size(w * 0.76f, h * 0.76f),
            cornerRadius = CornerRadius(w * 0.24f, w * 0.24f),
            style = Stroke(width = s)
        )
        val crossColor = Color(0xFFFF4D5A)
        drawRoundRect(
            color = crossColor,
            topLeft = Offset(w * 0.41f, h * 0.26f),
            size = Size(w * 0.18f, h * 0.48f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
        )
        drawRoundRect(
            color = crossColor,
            topLeft = Offset(w * 0.26f, h * 0.41f),
            size = Size(w * 0.48f, h * 0.18f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
        )
    }
}

@Composable
fun ParkCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.08f).coerceAtLeast(1.8f)
        drawRoundRect(
            color = Color(0xFF92400E),
            topLeft = Offset(w * 0.42f, h * 0.54f),
            size = Size(w * 0.16f, h * 0.31f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.42f, h * 0.54f),
            size = Size(w * 0.16f, h * 0.31f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
            style = Stroke(width = s * 0.85f)
        )
        drawCircle(color = Color(0xFF22C55E), radius = w * 0.23f, center = Offset(w * 0.32f, h * 0.45f))
        drawCircle(color = Color(0xFF4ADE80), radius = w * 0.23f, center = Offset(w * 0.68f, h * 0.45f))
        drawCircle(color = Color(0xFF16A34A), radius = w * 0.26f, center = Offset(w * 0.50f, h * 0.30f))
        drawCircle(color = InkOutline, radius = w * 0.23f, center = Offset(w * 0.32f, h * 0.45f), style = Stroke(width = s * 0.85f))
        drawCircle(color = InkOutline, radius = w * 0.23f, center = Offset(w * 0.68f, h * 0.45f), style = Stroke(width = s * 0.85f))
        drawCircle(color = InkOutline, radius = w * 0.26f, center = Offset(w * 0.50f, h * 0.30f), style = Stroke(width = s * 0.85f))
        drawCircle(color = Color(0xFF34D399), radius = w * 0.22f, center = Offset(w * 0.50f, h * 0.41f))
        drawCircle(color = Color(0xFFBBF7D0), radius = w * 0.06f, center = Offset(w * 0.40f, h * 0.26f))
    }
}

@Composable
fun BankCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.085f).coerceAtLeast(1.9f)
        drawCircle(color = Color(0xFFFACC15), radius = w * 0.38f, center = Offset(w * 0.50f, h * 0.50f))
        drawCircle(color = Color(0xFFFEF08A), radius = w * 0.27f, center = Offset(w * 0.50f, h * 0.50f))
        drawCircle(color = InkOutline, radius = w * 0.38f, center = Offset(w * 0.50f, h * 0.50f), style = Stroke(width = s))
        drawLine(
            color = InkOutline,
            start = Offset(w * 0.50f, h * 0.27f),
            end = Offset(w * 0.50f, h * 0.73f),
            strokeWidth = s * 0.82f,
            cap = StrokeCap.Round
        )
        val sPath = Path().apply {
            moveTo(w * 0.59f, h * 0.36f)
            cubicTo(w * 0.41f, h * 0.29f, w * 0.37f, h * 0.47f, w * 0.50f, h * 0.50f)
            cubicTo(w * 0.63f, h * 0.53f, w * 0.59f, h * 0.71f, w * 0.41f, h * 0.64f)
        }
        drawPath(sPath, color = InkOutline, style = Stroke(width = s * 0.82f, cap = StrokeCap.Round))
    }
}

@Composable
fun CalendarCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.085f).coerceAtLeast(1.9f)
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.12f, h * 0.21f),
            size = Size(w * 0.76f, h * 0.66f),
            cornerRadius = CornerRadius(w * 0.15f, w * 0.15f)
        )
        drawRoundRect(
            color = Color(0xFF0099FF),
            topLeft = Offset(w * 0.12f, h * 0.21f),
            size = Size(w * 0.76f, h * 0.24f),
            cornerRadius = CornerRadius(w * 0.15f, w * 0.15f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.12f, h * 0.21f),
            size = Size(w * 0.76f, h * 0.66f),
            cornerRadius = CornerRadius(w * 0.15f, w * 0.15f),
            style = Stroke(width = s)
        )
        listOf(0.32f, 0.68f).forEach { x ->
            drawLine(
                color = InkOutline,
                start = Offset(w * x, h * 0.12f),
                end = Offset(w * x, h * 0.29f),
                strokeWidth = s * 1.05f,
                cap = StrokeCap.Round
            )
        }
        val check = Path().apply {
            moveTo(w * 0.32f, h * 0.62f)
            lineTo(w * 0.45f, h * 0.73f)
            lineTo(w * 0.69f, h * 0.51f)
        }
        drawPath(
            check,
            color = Color(0xFF10B981),
            style = Stroke(width = s * 1.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun MapPinCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.085f).coerceAtLeast(1.9f)
        val pin = Path().apply {
            addOval(Rect(w * 0.19f, h * 0.12f, w * 0.81f, h * 0.65f))
            moveTo(w * 0.26f, h * 0.52f)
            lineTo(w * 0.50f, h * 0.88f)
            lineTo(w * 0.74f, h * 0.52f)
            close()
        }
        drawPath(pin, color = Color(0xFFFF5A5F))
        drawPath(pin, color = InkOutline, style = Stroke(width = s, join = StrokeJoin.Round))
        drawCircle(color = Color.White, radius = w * 0.145f, center = Offset(w * 0.50f, h * 0.39f))
        drawCircle(color = InkOutline, radius = w * 0.145f, center = Offset(w * 0.50f, h * 0.39f), style = Stroke(width = s * 0.72f))
    }
}

@Composable
fun ClipboardCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.082f).coerceAtLeast(1.8f)
        drawRoundRect(
            color = Color(0xFFBAE6FD),
            topLeft = Offset(w * 0.18f, h * 0.20f),
            size = Size(w * 0.64f, h * 0.67f),
            cornerRadius = CornerRadius(w * 0.13f, w * 0.13f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.18f, h * 0.20f),
            size = Size(w * 0.64f, h * 0.67f),
            cornerRadius = CornerRadius(w * 0.13f, w * 0.13f),
            style = Stroke(width = s)
        )
        drawRoundRect(
            color = Color(0xFF0099FF),
            topLeft = Offset(w * 0.34f, h * 0.11f),
            size = Size(w * 0.32f, h * 0.16f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.34f, h * 0.11f),
            size = Size(w * 0.32f, h * 0.16f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
            style = Stroke(width = s * 0.78f)
        )
        listOf(0.43f, 0.57f, 0.71f).forEachIndexed { idx, y ->
            drawLine(
                color = InkOutline,
                start = Offset(w * 0.31f, h * y),
                end = Offset(w * if (idx == 2) 0.56f else 0.69f, h * y),
                strokeWidth = s * 0.8f,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun GearCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp, animate: Boolean = true) {
    val infinite = rememberInfiniteTransition(label = "gear_spin")
    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "gear_angle"
    )
    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                if (animate) rotationZ = angle
            }
    ) {
        val w = this.size.width
        val h = this.size.height
        val c = Offset(w / 2f, h / 2f)
        val s = (w * 0.08f).coerceAtLeast(1.8f)

        val teeth = 8
        val outerR = w * 0.42f
        val innerR = w * 0.30f
        val path = Path()
        for (i in 0 until teeth) {
            val a1 = ((i * 360f / teeth) - 12f) * PI / 180.0
            val a2 = ((i * 360f / teeth) + 12f) * PI / 180.0
            val a3 = (((i + 0.5f) * 360f / teeth) - 10f) * PI / 180.0
            val a4 = (((i + 0.5f) * 360f / teeth) + 10f) * PI / 180.0
            val p1 = Offset(c.x + (outerR * cos(a1)).toFloat(), c.y + (outerR * sin(a1)).toFloat())
            val p2 = Offset(c.x + (outerR * cos(a2)).toFloat(), c.y + (outerR * sin(a2)).toFloat())
            val p3 = Offset(c.x + (innerR * cos(a3)).toFloat(), c.y + (innerR * sin(a3)).toFloat())
            val p4 = Offset(c.x + (innerR * cos(a4)).toFloat(), c.y + (innerR * sin(a4)).toFloat())
            if (i == 0) path.moveTo(p1.x, p1.y) else path.lineTo(p1.x, p1.y)
            path.lineTo(p2.x, p2.y)
            path.lineTo(p3.x, p3.y)
            path.lineTo(p4.x, p4.y)
        }
        path.close()
        drawPath(path, color = Color(0xFF94A3B8))
        drawCircle(color = Color(0xFFCBD5E1), radius = innerR * 0.92f, center = c)
        drawPath(path, color = InkOutline, style = Stroke(width = s, join = StrokeJoin.Round))
        drawCircle(color = Color.White, radius = w * 0.145f, center = c)
        drawCircle(color = InkOutline, radius = w * 0.145f, center = c, style = Stroke(width = s * 0.85f))
    }
}

@Composable
fun VoiceCartoonIcon(enabled: Boolean, modifier: Modifier = Modifier, size: Dp = 30.dp) {
    val infinite = rememberInfiniteTransition(label = "voice_wave")
    val waveAlpha by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wave_alpha"
    )
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.08f).coerceAtLeast(1.8f)
        val body = Path().apply {
            moveTo(w * 0.18f, h * 0.38f)
            lineTo(w * 0.34f, h * 0.38f)
            lineTo(w * 0.56f, h * 0.20f)
            lineTo(w * 0.56f, h * 0.80f)
            lineTo(w * 0.34f, h * 0.62f)
            lineTo(w * 0.18f, h * 0.62f)
            close()
        }
        drawPath(body, color = if (enabled) Color(0xFF38BDF8) else Color(0xFFFCA5A5))
        drawPath(body, color = InkOutline, style = Stroke(width = s, join = StrokeJoin.Round))
        if (enabled) {
            drawArc(
                color = Color(0xFF0099FF).copy(alpha = waveAlpha),
                startAngle = -45f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(w * 0.46f, h * 0.32f),
                size = Size(w * 0.28f, h * 0.36f),
                style = Stroke(width = s * 0.9f, cap = StrokeCap.Round)
            )
            drawArc(
                color = Color(0xFF0099FF).copy(alpha = waveAlpha * 0.7f),
                startAngle = -45f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(w * 0.42f, h * 0.20f),
                size = Size(w * 0.46f, h * 0.60f),
                style = Stroke(width = s * 0.85f, cap = StrokeCap.Round)
            )
        } else {
            drawLine(
                color = Color(0xFFEF4444),
                start = Offset(w * 0.66f, h * 0.38f),
                end = Offset(w * 0.86f, h * 0.62f),
                strokeWidth = s * 1.0f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color(0xFFEF4444),
                start = Offset(w * 0.86f, h * 0.38f),
                end = Offset(w * 0.66f, h * 0.62f),
                strokeWidth = s * 1.0f,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun ThemeDayNightCartoonIcon(isNightMode: Boolean, modifier: Modifier = Modifier, size: Dp = 30.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.08f).coerceAtLeast(1.8f)
        val c = Offset(w / 2f, h / 2f)
        if (isNightMode) {
            drawCircle(color = Color(0xFF6366F1), radius = w * 0.34f, center = c)
            drawCircle(color = Color(0xFFFDE047), radius = w * 0.22f, center = Offset(w * 0.46f, h * 0.50f))
            drawCircle(color = Color(0xFF6366F1), radius = w * 0.19f, center = Offset(w * 0.55f, h * 0.44f))
            drawCircle(color = InkOutline, radius = w * 0.34f, center = c, style = Stroke(width = s))
        } else {
            listOf(0, 45, 90, 135, 180, 225, 270, 315).forEach { deg ->
                val rad = deg * PI / 180.0
                drawLine(
                    color = Color(0xFFF59E0B),
                    start = Offset(c.x + (w * 0.28f * cos(rad)).toFloat(), c.y + (w * 0.28f * sin(rad)).toFloat()),
                    end = Offset(c.x + (w * 0.40f * cos(rad)).toFloat(), c.y + (w * 0.40f * sin(rad)).toFloat()),
                    strokeWidth = s * 0.95f,
                    cap = StrokeCap.Round
                )
            }
            drawCircle(color = Color(0xFFFACC15), radius = w * 0.23f, center = c)
            drawCircle(color = InkOutline, radius = w * 0.23f, center = c, style = Stroke(width = s * 0.85f))
        }
    }
}

@Composable
fun CompassCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    val infinite = rememberInfiniteTransition(label = "compass_wiggle")
    val angle by infinite.animateFloat(
        initialValue = -12f,
        targetValue = 12f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "needle_angle"
    )
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.082f).coerceAtLeast(1.8f)
        val c = Offset(w * 0.50f, h * 0.50f)
        drawCircle(color = Color(0xFFE0F2FE), radius = w * 0.37f, center = c)
        drawCircle(color = InkOutline, radius = w * 0.37f, center = c, style = Stroke(width = s))
        rotate(degrees = angle, pivot = c) {
            val topNeedle = Path().apply {
                moveTo(c.x, h * 0.22f)
                lineTo(c.x + w * 0.11f, c.y)
                lineTo(c.x - w * 0.11f, c.y)
                close()
            }
            val botNeedle = Path().apply {
                moveTo(c.x, h * 0.78f)
                lineTo(c.x + w * 0.11f, c.y)
                lineTo(c.x - w * 0.11f, c.y)
                close()
            }
            drawPath(topNeedle, color = Color(0xFFFF5A5F))
            drawPath(botNeedle, color = Color(0xFF0099FF))
            drawPath(topNeedle, color = InkOutline, style = Stroke(width = s * 0.55f, join = StrokeJoin.Round))
            drawPath(botNeedle, color = InkOutline, style = Stroke(width = s * 0.55f, join = StrokeJoin.Round))
        }
        drawCircle(color = Color.White, radius = w * 0.06f, center = c)
    }
}

@Composable
fun SparkleStarCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    val infinite = rememberInfiniteTransition(label = "sparkle_spin")
    val pulse by infinite.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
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
        drawMiniSparkle(Offset(w * 0.45f, h * 0.52f), w * 0.32f, Color(0xFFF59E0B))
        drawMiniSparkle(Offset(w * 0.77f, h * 0.25f), w * 0.16f, Color(0xFF22E5C7))
    }
}

@Composable
fun PlayfulMenuIcon(
    showBadgeDot: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 2.8.dp.toPx()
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
                color = Color(0xFFFF5A5F),
                radius = 4.4.dp.toPx(),
                center = Offset(w * 0.82f, h * 0.24f)
            )
        }
    }
}

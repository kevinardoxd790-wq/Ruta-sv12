package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Chunky, playful, sticker-style vector & bitmap-cached illustrations for RutaSV Offline.
 * Static icons are rasterized once into an ImageBitmap per size so scrolling, dragging, and
 * drawers run smoothly without per-frame Path allocations.
 */

private val InkOutline = Color(0xFF111827)

enum class BuddyMood {
    HAPPY,
    WAVING,
    READY
}

@Composable
private fun rememberCachedCartoonBitmap(
    cacheKey: Any,
    size: Dp,
    drawBlock: DrawScope.() -> Unit
): ImageBitmap {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val sizePx = with(density) { size.toPx().roundToInt().coerceAtLeast(24) }
    return remember(cacheKey, sizePx) {
        val bitmap = ImageBitmap(sizePx, sizePx)
        val composeCanvas = ComposeCanvas(bitmap)
        val drawScope = CanvasDrawScope()
        val pxSize = Size(sizePx.toFloat(), sizePx.toFloat())
        drawScope.draw(density, layoutDirection, composeCanvas, pxSize) {
            drawBlock()
        }
        bitmap
    }
}

@Composable
private fun CachedCartoonImage(
    cacheKey: Any,
    size: Dp,
    modifier: Modifier = Modifier,
    drawBlock: DrawScope.() -> Unit
) {
    val bitmap = rememberCachedCartoonBitmap(cacheKey, size, drawBlock)
    Image(
        bitmap = bitmap,
        contentDescription = null,
        modifier = modifier.size(size)
    )
}

@Composable
fun RutaSvBuddyMascot(
    modifier: Modifier = Modifier,
    size: Dp = 68.dp,
    mood: BuddyMood = BuddyMood.HAPPY,
    bodyColor: Color = Color(0xFF6CE5F7),
    cheekColor: Color = Color(0xFFFB7185),
    interactive: Boolean = true,
    animate: Boolean = true,
    mascot: RutaSvMascot = LocalRutaSvMascot.current
) {
    SalvadoranMascotCanvas(
        mascot = mascot,
        mood = mood,
        modifier = modifier,
        size = size,
        interactive = interactive,
        animate = animate
    )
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
    CachedCartoonImage(cacheKey = "house_cartoon", size = size, modifier = modifier) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.082f).coerceAtLeast(1.8f)

        val walls = Path().apply {
            moveTo(w * 0.16f, h * 0.48f)
            lineTo(w * 0.50f, h * 0.20f)
            lineTo(w * 0.84f, h * 0.48f)
            lineTo(w * 0.84f, h * 0.85f)
            lineTo(w * 0.16f, h * 0.85f)
            close()
        }
        drawPath(walls, color = Color(0xFFFFF7ED))
        drawRect(
            color = Color(0xFF0099FF),
            topLeft = Offset(w * 0.16f, h * 0.75f),
            size = Size(w * 0.68f, h * 0.10f)
        )
        drawPath(walls, color = InkOutline, style = Stroke(width = s, join = StrokeJoin.Round))

        drawRoundRect(
            color = Color(0xFF0099FF),
            topLeft = Offset(w * 0.40f, h * 0.52f),
            size = Size(w * 0.20f, h * 0.33f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.40f, h * 0.52f),
            size = Size(w * 0.20f, h * 0.33f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = Stroke(width = s * 0.72f)
        )
        drawCircle(color = Color(0xFFFDE047), radius = w * 0.025f, center = Offset(w * 0.54f, h * 0.69f))

        drawCircle(color = Color(0xFF22C55E), radius = w * 0.06f, center = Offset(w * 0.25f, h * 0.79f))
        drawCircle(color = Color(0xFFEC4899), radius = w * 0.036f, center = Offset(w * 0.23f, h * 0.76f))

        val roof = Path().apply {
            moveTo(w * 0.08f, h * 0.50f)
            lineTo(w * 0.50f, h * 0.13f)
            lineTo(w * 0.92f, h * 0.50f)
        }
        drawPath(
            roof,
            color = InkOutline,
            style = Stroke(width = s * 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            roof,
            color = Color(0xFFD95B26),
            style = Stroke(width = s * 1.45f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawLine(
            color = Color(0xFFFDBA74),
            start = Offset(w * 0.22f, h * 0.40f),
            end = Offset(w * 0.48f, h * 0.18f),
            strokeWidth = s * 0.55f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun BriefcaseCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    CachedCartoonImage(cacheKey = "briefcase_cartoon", size = size, modifier = modifier) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.082f).coerceAtLeast(1.8f)

        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.34f, h * 0.15f),
            size = Size(w * 0.32f, h * 0.22f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = Stroke(width = s * 1.0f)
        )
        drawRoundRect(
            color = Color(0xFFD97706),
            topLeft = Offset(w * 0.10f, h * 0.30f),
            size = Size(w * 0.80f, h * 0.55f),
            cornerRadius = CornerRadius(w * 0.16f, w * 0.16f)
        )
        drawRoundRect(
            color = Color(0xFFF59E0B),
            topLeft = Offset(w * 0.10f, h * 0.30f),
            size = Size(w * 0.80f, h * 0.26f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
        )
        drawLine(
            color = Color(0xFFFEF3C7),
            start = Offset(w * 0.22f, h * 0.39f),
            end = Offset(w * 0.42f, h * 0.39f),
            strokeWidth = s * 0.7f,
            cap = StrokeCap.Round
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.10f, h * 0.30f),
            size = Size(w * 0.80f, h * 0.55f),
            cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
            style = Stroke(width = s)
        )
        drawRoundRect(
            color = Color(0xFFFACC15),
            topLeft = Offset(w * 0.41f, h * 0.46f),
            size = Size(w * 0.18f, h * 0.18f),
            cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.41f, h * 0.46f),
            size = Size(w * 0.18f, h * 0.18f),
            cornerRadius = CornerRadius(w * 0.07f, w * 0.07f),
            style = Stroke(width = s * 0.72f)
        )
    }
}

@Composable
fun BookmarkCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    CachedCartoonImage(cacheKey = "bookmark_cartoon", size = size, modifier = modifier) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.082f).coerceAtLeast(1.8f)
        val path = Path().apply {
            moveTo(w * 0.19f, h * 0.18f)
            quadraticTo(w * 0.19f, h * 0.11f, w * 0.28f, h * 0.11f)
            lineTo(w * 0.72f, h * 0.11f)
            quadraticTo(w * 0.81f, h * 0.11f, w * 0.81f, h * 0.18f)
            lineTo(w * 0.81f, h * 0.86f)
            lineTo(w * 0.50f, h * 0.67f)
            lineTo(w * 0.19f, h * 0.86f)
            close()
        }
        drawPath(path, color = Color(0xFFFF6B4A))
        drawLine(
            color = Color(0xFFFFE4DC),
            start = Offset(w * 0.33f, h * 0.24f),
            end = Offset(w * 0.33f, h * 0.56f),
            strokeWidth = s * 0.8f,
            cap = StrokeCap.Round
        )
        drawPath(path, color = InkOutline, style = Stroke(width = s, join = StrokeJoin.Round))
        drawMiniSparkle(Offset(w * 0.53f, h * 0.38f), w * 0.135f, Color(0xFFFDE047))
    }
}

@Composable
fun FuelCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    CachedCartoonImage(cacheKey = "fuel_cartoon", size = size, modifier = modifier) {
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
            color = Color(0xFF0099FF),
            topLeft = Offset(w * 0.16f, h * 0.16f),
            size = Size(w * 0.50f, h * 0.68f),
            cornerRadius = CornerRadius(w * 0.13f, w * 0.13f)
        )
        drawRoundRect(
            color = Color(0xFFE0F2FE),
            topLeft = Offset(w * 0.24f, h * 0.25f),
            size = Size(w * 0.34f, h * 0.23f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
        )
        drawRoundRect(
            color = InkOutline,
            topLeft = Offset(w * 0.24f, h * 0.25f),
            size = Size(w * 0.34f, h * 0.23f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
            style = Stroke(width = s * 0.7f)
        )
        // Cute fuel drop badge on bottom
        drawCircle(color = Color(0xFFFACC15), radius = w * 0.085f, center = Offset(w * 0.41f, h * 0.64f))
        drawCircle(color = InkOutline, radius = w * 0.085f, center = Offset(w * 0.41f, h * 0.64f), style = Stroke(width = s * 0.5f))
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
    CachedCartoonImage(cacheKey = "food_pupusas_comal", size = size, modifier = modifier) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.075f).coerceAtLeast(1.7f)

        // Steam wisps rising off the hot comal
        listOf(0.32f, 0.52f, 0.70f).forEach { x ->
            val steam = Path().apply {
                moveTo(w * x, h * 0.28f)
                quadraticTo(w * (x - 0.05f), h * 0.20f, w * (x + 0.03f), h * 0.12f)
            }
            drawPath(
                steam,
                color = Color(0xFF94A3B8),
                style = Stroke(width = s * 0.72f, cap = StrokeCap.Round)
            )
        }
        // Dark clay comal base
        drawOval(
            color = Color(0xFF334155),
            topLeft = Offset(w * 0.06f, h * 0.46f),
            size = Size(w * 0.88f, h * 0.40f)
        )
        drawOval(
            color = InkOutline,
            topLeft = Offset(w * 0.06f, h * 0.46f),
            size = Size(w * 0.88f, h * 0.40f),
            style = Stroke(width = s * 0.9f)
        )
        // Two golden pupusas on the comal
        drawOval(
            color = Color(0xFFF3B85B),
            topLeft = Offset(w * 0.14f, h * 0.36f),
            size = Size(w * 0.48f, h * 0.34f)
        )
        drawOval(
            color = InkOutline,
            topLeft = Offset(w * 0.14f, h * 0.36f),
            size = Size(w * 0.48f, h * 0.34f),
            style = Stroke(width = s * 0.78f)
        )
        drawOval(
            color = Color(0xFFF5C56F),
            topLeft = Offset(w * 0.38f, h * 0.42f),
            size = Size(w * 0.48f, h * 0.34f)
        )
        // Melted cheese & toasty grill marks
        drawOval(
            color = Color(0xFFFEF08A),
            topLeft = Offset(w * 0.56f, h * 0.47f),
            size = Size(w * 0.16f, h * 0.10f)
        )
        drawCircle(color = Color(0xFF78350F).copy(alpha = 0.5f), radius = w * 0.03f, center = Offset(w * 0.32f, h * 0.48f))
        drawCircle(color = Color(0xFF78350F).copy(alpha = 0.5f), radius = w * 0.025f, center = Offset(w * 0.49f, h * 0.59f))
        drawOval(
            color = InkOutline,
            topLeft = Offset(w * 0.38f, h * 0.42f),
            size = Size(w * 0.48f, h * 0.34f),
            style = Stroke(width = s * 0.8f)
        )
        // Crisp curtido cabbage & salsa roja dollop
        drawOval(
            color = Color(0xFFFDE68A),
            topLeft = Offset(w * 0.22f, h * 0.62f),
            size = Size(w * 0.22f, h * 0.14f)
        )
        drawOval(
            color = Color(0xFFEF4444),
            topLeft = Offset(w * 0.36f, h * 0.59f),
            size = Size(w * 0.17f, h * 0.12f)
        )
        drawOval(
            color = InkOutline,
            topLeft = Offset(w * 0.36f, h * 0.59f),
            size = Size(w * 0.17f, h * 0.12f),
            style = Stroke(width = s * 0.5f)
        )
    }
}

@Composable
fun CoffeeCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    CachedCartoonImage(cacheKey = "coffee_salvadoran", size = size, modifier = modifier) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.08f).coerceAtLeast(1.7f)

        // Steam curls
        listOf(0.38f, 0.56f).forEach { x ->
            val steam = Path().apply {
                moveTo(w * x, h * 0.30f)
                quadraticTo(w * (x - 0.06f), h * 0.20f, w * (x + 0.04f), h * 0.11f)
            }
            drawPath(steam, color = Color(0xFF94A3B8), style = Stroke(width = s * 0.72f, cap = StrokeCap.Round))
        }
        // Handle
        drawOval(
            color = InkOutline,
            topLeft = Offset(w * 0.62f, h * 0.41f),
            size = Size(w * 0.22f, h * 0.24f),
            style = Stroke(width = s * 1.0f)
        )
        // Saucer
        drawOval(
            color = Color(0xFFE0F2FE),
            topLeft = Offset(w * 0.12f, h * 0.74f),
            size = Size(w * 0.72f, h * 0.14f)
        )
        drawOval(
            color = InkOutline,
            topLeft = Offset(w * 0.12f, h * 0.74f),
            size = Size(w * 0.72f, h * 0.14f),
            style = Stroke(width = s * 0.75f)
        )
        // Cup body
        val cup = Path().apply {
            moveTo(w * 0.20f, h * 0.36f)
            lineTo(w * 0.70f, h * 0.36f)
            lineTo(w * 0.64f, h * 0.74f)
            quadraticTo(w * 0.45f, h * 0.80f, w * 0.26f, h * 0.74f)
            close()
        }
        drawPath(cup, color = Color(0xFF0099FF))
        drawOval(
            color = Color(0xFF78350F),
            topLeft = Offset(w * 0.22f, h * 0.33f),
            size = Size(w * 0.46f, h * 0.10f)
        )
        drawPath(cup, color = InkOutline, style = Stroke(width = s * 0.9f, join = StrokeJoin.Round))
        drawLine(
            color = Color.White.copy(alpha = 0.6f),
            start = Offset(w * 0.30f, h * 0.47f),
            end = Offset(w * 0.33f, h * 0.66f),
            strokeWidth = s * 0.65f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun HospitalCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    CachedCartoonImage(cacheKey = "hospital_cartoon", size = size, modifier = modifier) {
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
    CachedCartoonImage(cacheKey = "park_boqueron_volcano", size = size, modifier = modifier) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.08f).coerceAtLeast(1.7f)
        // Fluffy cloud puff drifting over El Boquerón crater
        drawCircle(color = Color.White, radius = w * 0.085f, center = Offset(w * 0.39f, h * 0.17f))
        drawCircle(color = Color.White, radius = w * 0.105f, center = Offset(w * 0.48f, h * 0.15f))
        drawCircle(color = InkOutline, radius = w * 0.105f, center = Offset(w * 0.48f, h * 0.15f), style = Stroke(width = s * 0.5f))

        // Green Salvadoran volcano cone (El Boquerón style)
        val volcano = Path().apply {
            moveTo(w * 0.07f, h * 0.83f)
            lineTo(w * 0.35f, h * 0.27f)
            lineTo(w * 0.54f, h * 0.27f)
            lineTo(w * 0.82f, h * 0.83f)
            close()
        }
        drawPath(volcano, color = Color(0xFF16A34A))
        // Lighter sunlit slope
        val slopeHighlight = Path().apply {
            moveTo(w * 0.35f, h * 0.27f)
            lineTo(w * 0.45f, h * 0.27f)
            lineTo(w * 0.36f, h * 0.83f)
            lineTo(w * 0.07f, h * 0.83f)
            close()
        }
        drawPath(slopeHighlight, color = Color(0xFF22C55E))
        drawPath(volcano, color = InkOutline, style = Stroke(width = s, join = StrokeJoin.Round))

        // Pink Maquilishuat blossom tree in the foreground right
        drawLine(
            color = Color(0xFF78350F),
            start = Offset(w * 0.78f, h * 0.85f),
            end = Offset(w * 0.78f, h * 0.56f),
            strokeWidth = s * 1.1f,
            cap = StrokeCap.Round
        )
        drawCircle(color = Color(0xFFF472B6), radius = w * 0.17f, center = Offset(w * 0.78f, h * 0.50f))
        drawCircle(color = Color(0xFFFBCFE8), radius = w * 0.065f, center = Offset(w * 0.73f, h * 0.45f))
        drawCircle(color = InkOutline, radius = w * 0.17f, center = Offset(w * 0.78f, h * 0.50f), style = Stroke(width = s * 0.75f))
    }
}

@Composable
fun BankCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    CachedCartoonImage(cacheKey = "bank_cartoon", size = size, modifier = modifier) {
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
    CachedCartoonImage(cacheKey = "calendar_cartoon", size = size, modifier = modifier) {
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
    CachedCartoonImage(cacheKey = "mappin_cartoon", size = size, modifier = modifier) {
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
        drawPath(pin, color = Color(0xFFEF4444))
        drawPath(pin, color = InkOutline, style = Stroke(width = s, join = StrokeJoin.Round))
        drawCircle(color = Color.White, radius = w * 0.16f, center = Offset(w * 0.50f, h * 0.39f))
        drawCircle(color = InkOutline, radius = w * 0.16f, center = Offset(w * 0.50f, h * 0.39f), style = Stroke(width = s * 0.65f))
    }
}

@Composable
fun ClipboardCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    CachedCartoonImage(cacheKey = "clipboard_cartoon", size = size, modifier = modifier) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.082f).coerceAtLeast(1.8f)
        drawRoundRect(
            color = Color(0xFFE0F2FE),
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
        listOf(0.45f, 0.59f, 0.73f).forEachIndexed { idx, y ->
            drawLine(
                color = if (idx == 0) Color(0xFF0099FF) else InkOutline,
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
    val angle = if (animate) {
        val infinite = rememberInfiniteTransition(label = "gear_spin")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "gear_angle"
        ).value
    } else {
        0f
    }
    val bitmap = rememberCachedCartoonBitmap("gear_cartoon", size) {
        val w = this.size.width
        val h = this.size.height
        val c = Offset(w / 2f, h / 2f)
        val s = (w * 0.08f).coerceAtLeast(1.8f)

        val teeth = 8
        val outerR = w * 0.42f
        val innerR = w * 0.30f
        val gearPath = Path().apply {
            for (i in 0 until teeth) {
                val a1 = ((i * 360f / teeth) - 12f) * PI / 180.0
                val a2 = ((i * 360f / teeth) + 12f) * PI / 180.0
                val a3 = (((i + 0.5f) * 360f / teeth) - 10f) * PI / 180.0
                val a4 = (((i + 0.5f) * 360f / teeth) + 10f) * PI / 180.0
                val p1x = c.x + (outerR * cos(a1)).toFloat()
                val p1y = c.y + (outerR * sin(a1)).toFloat()
                val p2x = c.x + (outerR * cos(a2)).toFloat()
                val p2y = c.y + (outerR * sin(a2)).toFloat()
                val p3x = c.x + (innerR * cos(a3)).toFloat()
                val p3y = c.y + (innerR * sin(a3)).toFloat()
                val p4x = c.x + (innerR * cos(a4)).toFloat()
                val p4y = c.y + (innerR * sin(a4)).toFloat()
                if (i == 0) moveTo(p1x, p1y) else lineTo(p1x, p1y)
                lineTo(p2x, p2y)
                lineTo(p3x, p3y)
                lineTo(p4x, p4y)
            }
            close()
        }
        drawPath(gearPath, color = Color(0xFF0099FF))
        drawCircle(color = Color(0xFFF59E0B), radius = innerR * 0.88f, center = c)
        drawPath(gearPath, color = InkOutline, style = Stroke(width = s, join = StrokeJoin.Round))
        drawCircle(color = Color.White, radius = w * 0.145f, center = c)
        drawCircle(color = InkOutline, radius = w * 0.145f, center = c, style = Stroke(width = s * 0.85f))
    }
    Image(
        bitmap = bitmap,
        contentDescription = null,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                if (animate) rotationZ = angle
            }
    )
}

@Composable
fun VoiceCartoonIcon(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    animate: Boolean = true
) {
    val waveAlpha = if (enabled && animate) {
        val infinite = rememberInfiniteTransition(label = "voice_wave")
        infinite.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "wave_alpha"
        ).value
    } else {
        1.0f
    }
    val bodyPath = remember { Path() }
    var cachedW = remember { 0f }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.08f).coerceAtLeast(1.8f)
        if (cachedW != w) {
            cachedW = w
            bodyPath.reset()
            bodyPath.moveTo(w * 0.18f, h * 0.38f)
            bodyPath.lineTo(w * 0.34f, h * 0.38f)
            bodyPath.lineTo(w * 0.56f, h * 0.20f)
            bodyPath.lineTo(w * 0.56f, h * 0.80f)
            bodyPath.lineTo(w * 0.34f, h * 0.62f)
            bodyPath.lineTo(w * 0.18f, h * 0.62f)
            bodyPath.close()
        }
        drawPath(bodyPath, color = if (enabled) Color(0xFF38BDF8) else Color(0xFFFCA5A5))
        drawPath(bodyPath, color = InkOutline, style = Stroke(width = s, join = StrokeJoin.Round))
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
    CachedCartoonImage(cacheKey = "theme_day_night_$isNightMode", size = size, modifier = modifier) {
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
fun CompassCartoonIcon(
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    animate: Boolean = true
) {
    val angle = if (animate) {
        val infinite = rememberInfiniteTransition(label = "compass_wiggle")
        infinite.animateFloat(
            initialValue = -12f,
            targetValue = 12f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "needle_angle"
        ).value
    } else {
        0f
    }
    val topNeedle = remember { Path() }
    val botNeedle = remember { Path() }
    var cachedW = remember { 0f }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.082f).coerceAtLeast(1.8f)
        val c = Offset(w * 0.50f, h * 0.50f)
        if (cachedW != w) {
            cachedW = w
            topNeedle.reset()
            topNeedle.moveTo(c.x, h * 0.22f)
            topNeedle.lineTo(c.x + w * 0.11f, c.y)
            topNeedle.lineTo(c.x - w * 0.11f, c.y)
            topNeedle.close()

            botNeedle.reset()
            botNeedle.moveTo(c.x, h * 0.78f)
            botNeedle.lineTo(c.x + w * 0.11f, c.y)
            botNeedle.lineTo(c.x - w * 0.11f, c.y)
            botNeedle.close()
        }
        drawCircle(color = Color(0xFFE0F2FE), radius = w * 0.37f, center = c)
        drawCircle(color = InkOutline, radius = w * 0.37f, center = c, style = Stroke(width = s))
        rotate(degrees = angle, pivot = c) {
            drawPath(topNeedle, color = Color(0xFFFF5A5F))
            drawPath(botNeedle, color = Color(0xFF0099FF))
            drawPath(topNeedle, color = InkOutline, style = Stroke(width = s * 0.55f, join = StrokeJoin.Round))
            drawPath(botNeedle, color = InkOutline, style = Stroke(width = s * 0.55f, join = StrokeJoin.Round))
        }
        drawCircle(color = Color.White, radius = w * 0.06f, center = c)
    }
}

@Composable
fun SparkleStarCartoonIcon(
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    animate: Boolean = true
) {
    val pulse = if (animate) {
        val infinite = rememberInfiniteTransition(label = "sparkle_spin")
        infinite.animateFloat(
            initialValue = 0.88f,
            targetValue = 1.10f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "sparkle_pulse"
        ).value
    } else {
        1.0f
    }
    val bitmap = rememberCachedCartoonBitmap("sparkle_star_cartoon", size) {
        val w = this.size.width
        val h = this.size.height
        drawMiniSparkle(Offset(w * 0.45f, h * 0.52f), w * 0.32f, Color(0xFFF59E0B))
        drawMiniSparkle(Offset(w * 0.77f, h * 0.25f), w * 0.16f, Color(0xFF0099FF))
    }
    Image(
        bitmap = bitmap,
        contentDescription = null,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                if (animate) {
                    scaleX = pulse
                    scaleY = pulse
                }
            }
    )
}

private data class ConfettiSpeck(
    val xFrac: Float,
    val startYFrac: Float,
    val endYFrac: Float,
    val driftXFrac: Float,
    val radiusDp: Float,
    val color: Color
)

private val ArrivalConfettiSpecks = listOf(
    ConfettiSpeck(0.10f, 0.25f, 0.08f, -0.04f, 3.2f, Color(0xFF0099FF)),
    ConfettiSpeck(0.18f, 0.40f, 0.10f, -0.03f, 2.8f, Color(0xFFFACC15)),
    ConfettiSpeck(0.28f, 0.22f, 0.05f, 0.02f, 3.0f, Color(0xFF22C55E)),
    ConfettiSpeck(0.42f, 0.30f, 0.06f, -0.02f, 2.6f, Color(0xFFEC4899)),
    ConfettiSpeck(0.56f, 0.24f, 0.08f, 0.03f, 3.2f, Color(0xFF0099FF)),
    ConfettiSpeck(0.68f, 0.35f, 0.09f, 0.02f, 2.8f, Color(0xFFF59E0B)),
    ConfettiSpeck(0.79f, 0.20f, 0.05f, 0.04f, 3.0f, Color(0xFFA855F7)),
    ConfettiSpeck(0.90f, 0.32f, 0.11f, 0.03f, 2.8f, Color(0xFF22C55E))
)

/**
 * One-shot 1.1 s celebratory sparkle burst on arrival (zero continuous CPU usage after finishing).
 */
@Composable
fun ArrivalConfettiBurst(
    triggerKey: Any,
    modifier: Modifier = Modifier
) {
    val progress = remember(triggerKey) { Animatable(0f) }
    LaunchedEffect(triggerKey) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1100, easing = FastOutSlowInEasing)
        )
    }
    if (progress.value < 1f) {
        Canvas(modifier = modifier) {
            val t = progress.value
            val alpha = ((1f - t) * 1.4f).coerceIn(0f, 1f)
            val w = size.width
            val h = size.height
            ArrivalConfettiSpecks.forEach { speck ->
                val cx = w * (speck.xFrac + speck.driftXFrac * t)
                val cy = h * (speck.startYFrac + (speck.endYFrac - speck.startYFrac) * t)
                drawCircle(
                    color = speck.color.copy(alpha = alpha),
                    radius = speck.radiusDp.dp.toPx(),
                    center = Offset(cx, cy)
                )
            }
        }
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

@Composable
fun PupusaCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.055f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val ink = Color(0xFF1F2937)

        // Small dark comal plate base
        drawOval(
            color = Color(0xFF374151),
            topLeft = Offset(w * 0.06f, h * 0.62f),
            size = Size(w * 0.88f, h * 0.28f)
        )
        drawOval(
            color = ink,
            topLeft = Offset(w * 0.06f, h * 0.62f),
            size = Size(w * 0.88f, h * 0.28f),
            style = stroke
        )

        // Warm golden masa pupusa body
        drawOval(
            color = Color(0xFFF6C667),
            topLeft = Offset(w * 0.14f, h * 0.28f),
            size = Size(w * 0.72f, h * 0.50f)
        )
        // Melted cheese peek along center edge
        drawOval(
            color = Color(0xFFFFF4BD),
            topLeft = Offset(w * 0.30f, h * 0.48f),
            size = Size(w * 0.40f, h * 0.14f)
        )
        // Toasted comal spots
        drawCircle(color = Color(0xFFB45309), radius = w * 0.055f, center = Offset(w * 0.34f, h * 0.43f))
        drawCircle(color = Color(0xFF92400E), radius = w * 0.048f, center = Offset(w * 0.60f, h * 0.40f))
        drawCircle(color = Color(0xFFB45309), radius = w * 0.040f, center = Offset(w * 0.48f, h * 0.58f))

        drawOval(
            color = ink,
            topLeft = Offset(w * 0.14f, h * 0.28f),
            size = Size(w * 0.72f, h * 0.50f),
            style = stroke
        )

        // Little warm steam curls
        val steam1 = Path().apply {
            moveTo(w * 0.36f, h * 0.21f)
            quadraticTo(w * 0.31f, h * 0.14f, w * 0.37f, h * 0.08f)
        }
        val steam2 = Path().apply {
            moveTo(w * 0.58f, h * 0.20f)
            quadraticTo(w * 0.64f, h * 0.13f, w * 0.58f, h * 0.07f)
        }
        drawPath(steam1, color = Color(0xFF94A3B8), style = Stroke(width = w * 0.05f, cap = StrokeCap.Round))
        drawPath(steam2, color = Color(0xFF94A3B8), style = Stroke(width = w * 0.05f, cap = StrokeCap.Round))
    }
}

@Composable
fun PharmacyCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val ink = Color(0xFF1F2937)
        val stroke = Stroke(width = w * 0.055f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Capsule/rounded shield card
        drawRoundRect(
            color = Color(0xFF10B981),
            topLeft = Offset(w * 0.12f, h * 0.12f),
            size = Size(w * 0.76f, h * 0.76f),
            cornerRadius = CornerRadius(w * 0.24f, w * 0.24f)
        )
        drawRoundRect(
            color = ink,
            topLeft = Offset(w * 0.12f, h * 0.12f),
            size = Size(w * 0.76f, h * 0.76f),
            cornerRadius = CornerRadius(w * 0.24f, w * 0.24f),
            style = stroke
        )
        // White medical cross
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.41f, h * 0.27f),
            size = Size(w * 0.18f, h * 0.46f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.27f, h * 0.41f),
            size = Size(w * 0.46f, h * 0.18f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
        )
    }
}

@Composable
fun MotoCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp, tint: Color = Color(0xFF0B66FF)) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val ink = Color(0xFF1F2937)
        val stroke = Stroke(width = w * 0.065f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Wheels
        drawCircle(color = Color(0xFF334155), radius = w * 0.15f, center = Offset(w * 0.24f, h * 0.68f))
        drawCircle(color = Color.White, radius = w * 0.065f, center = Offset(w * 0.24f, h * 0.68f))
        drawCircle(color = Color(0xFF334155), radius = w * 0.15f, center = Offset(w * 0.76f, h * 0.68f))
        drawCircle(color = Color.White, radius = w * 0.065f, center = Offset(w * 0.76f, h * 0.68f))

        // Body & tank
        val body = Path().apply {
            moveTo(w * 0.24f, h * 0.64f)
            lineTo(w * 0.42f, h * 0.46f)
            lineTo(w * 0.62f, h * 0.46f)
            lineTo(w * 0.76f, h * 0.64f)
        }
        drawPath(body, color = tint, style = Stroke(width = w * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(body, color = ink, style = Stroke(width = w * 0.045f, cap = StrokeCap.Round, join = StrokeJoin.Round))

        // Handlebar & fork
        drawLine(ink, Offset(w * 0.76f, h * 0.68f), Offset(w * 0.66f, h * 0.30f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(ink, Offset(w * 0.56f, h * 0.30f), Offset(w * 0.76f, h * 0.28f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        // Seat
        drawLine(Color(0xFF111827), Offset(w * 0.30f, h * 0.42f), Offset(w * 0.50f, h * 0.42f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
    }
}

@Composable
fun CarCartoonIcon(modifier: Modifier = Modifier, size: Dp = 30.dp, tint: Color = Color(0xFF0B66FF)) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val ink = Color(0xFF1F2937)
        val stroke = Stroke(width = w * 0.055f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Roof cabin
        val cabin = Path().apply {
            moveTo(w * 0.22f, h * 0.46f)
            lineTo(w * 0.34f, h * 0.24f)
            lineTo(w * 0.66f, h * 0.24f)
            lineTo(w * 0.78f, h * 0.46f)
            close()
        }
        drawPath(cabin, color = Color(0xFFDBEAFE))
        drawPath(cabin, color = ink, style = stroke)

        // Lower body
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.10f, h * 0.43f),
            size = Size(w * 0.80f, h * 0.26f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
        )
        drawRoundRect(
            color = ink,
            topLeft = Offset(w * 0.10f, h * 0.43f),
            size = Size(w * 0.80f, h * 0.26f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
            style = stroke
        )
        // Wheels
        drawCircle(color = ink, radius = w * 0.11f, center = Offset(w * 0.27f, h * 0.71f))
        drawCircle(color = Color.White, radius = w * 0.045f, center = Offset(w * 0.27f, h * 0.71f))
        drawCircle(color = ink, radius = w * 0.11f, center = Offset(w * 0.73f, h * 0.71f))
        drawCircle(color = Color.White, radius = w * 0.045f, center = Offset(w * 0.73f, h * 0.71f))
    }
}


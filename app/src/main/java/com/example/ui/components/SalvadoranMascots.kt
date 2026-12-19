package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

private val MascotInk = Color(0xFF111827)

enum class RutaSvMascot(
    val id: String,
    val label: String,
    val subtitle: String
) {
    JALAPENO(
        id = "jalapeno",
        label = "Jalapeños",
        subtitle = "Picantitos"
    ),
    NACHO(
        id = "nacho",
        label = "Nachos",
        subtitle = "Sabor queso"
    ),
    PLATANITOS(
        id = "platanitos",
        label = "Platanitos",
        subtitle = "Crujientes"
    ),
    MAX_MANI(
        id = "max_mani",
        label = "Max Maní",
        subtitle = "Japonés"
    ),
    FRUTSI(
        id = "frutsi",
        label = "Frutsi",
        subtitle = "Uva helada"
    ),
    PUPUSAS(
        id = "pupusas",
        label = "Pupusas",
        subtitle = "Recién hechas"
    );

    companion object {
        fun fromId(rawId: String?): RutaSvMascot {
            val clean = rawId?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.id == clean } ?: JALAPENO
        }
    }
}

val LocalRutaSvMascot = compositionLocalOf { RutaSvMascot.JALAPENO }

@Composable
internal fun SalvadoranMascotCanvas(
    mascot: RutaSvMascot,
    mood: BuddyMood,
    modifier: Modifier = Modifier,
    size: Dp = 76.dp,
    interactive: Boolean = true
) {
    val infinite = rememberInfiniteTransition(label = "sv_mascot_${mascot.id}")
    val bobOffset by infinite.animateFloat(
        initialValue = -2.6f,
        targetValue = 2.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 980, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sv_bob"
    )
    val squash by infinite.animateFloat(
        initialValue = 1.032f,
        targetValue = 0.968f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 980, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sv_squash"
    )
    val tiltDeg by infinite.animateFloat(
        initialValue = -3.8f,
        targetValue = 3.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sv_tilt"
    )
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1700, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sv_phase"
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
        val s = (w * 0.044f).coerceAtLeast(1.8f)

        // Bouncy ground shadow
        drawOval(
            color = Color(0x200F172A),
            topLeft = Offset(w * 0.16f, h * 0.89f),
            size = Size(w * 0.68f, h * 0.08f)
        )

        val excited = mood == BuddyMood.WAVING || isExcited > 0

        when (mascot) {
            RutaSvMascot.JALAPENO -> drawJalapenosBag(w, h, s, phase, excited)
            RutaSvMascot.NACHO -> drawNachosBag(w, h, s, phase, excited)
            RutaSvMascot.PLATANITOS -> drawPlatanitosBag(w, h, s, phase, excited)
            RutaSvMascot.MAX_MANI -> drawMaxManiBag(w, h, s, phase, excited)
            RutaSvMascot.FRUTSI -> drawFrutsiGrapeBottle(w, h, s, phase, excited)
            RutaSvMascot.PUPUSAS -> drawPupusaCharacter(w, h, s, phase, excited)
        }
    }
}

private fun DrawScope.drawCrinkledSnackBag(
    left: Float,
    right: Float,
    top: Float,
    bottom: Float,
    fillColor: Color,
    stroke: Float
): Path {
    val midX = (left + right) / 2f
    val bagW = right - left
    val path = Path().apply {
        moveTo(left, top)
        lineTo(right, top)
        lineTo(right, top + (bottom - top) * 0.08f)
        cubicTo(
            right - bagW * 0.07f, top + (bottom - top) * 0.30f,
            right - bagW * 0.07f, top + (bottom - top) * 0.70f,
            right, bottom - (bottom - top) * 0.06f
        )
        lineTo(right, bottom)
        lineTo(left, bottom)
        lineTo(left, bottom - (bottom - top) * 0.06f)
        cubicTo(
            left + bagW * 0.07f, top + (bottom - top) * 0.70f,
            left + bagW * 0.07f, top + (bottom - top) * 0.30f,
            left, top + (bottom - top) * 0.08f
        )
        close()
    }
    drawPath(path, color = fillColor)
    // Glossy vertical foil highlight
    drawLine(
        color = Color.White.copy(alpha = 0.28f),
        start = Offset(midX - bagW * 0.29f, top + (bottom - top) * 0.14f),
        end = Offset(midX - bagW * 0.29f, bottom - (bottom - top) * 0.14f),
        strokeWidth = (bagW * 0.07f).coerceAtLeast(2f),
        cap = StrokeCap.Round
    )
    return path
}

private fun DrawScope.drawOutlinedLabel(
    text: String,
    centerX: Float,
    baselineY: Float,
    textSizePx: Float,
    fillColor: Color,
    outlineColor: Color,
    outlineWidthPx: Float,
    skewX: Float = 0f
) {
    val canvas = drawContext.canvas.nativeCanvas
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = textSizePx
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSkewX = skewX
    }
    paint.style = Paint.Style.STROKE
    paint.strokeJoin = Paint.Join.ROUND
    paint.strokeWidth = outlineWidthPx
    paint.color = outlineColor.toArgb()
    canvas.drawText(text, centerX, baselineY, paint)

    paint.style = Paint.Style.FILL
    paint.color = fillColor.toArgb()
    canvas.drawText(text, centerX, baselineY, paint)
}

private fun DrawScope.drawMiniRedCrestBadge(w: Float, centerY: Float, widthFrac: Float, heightFrac: Float, h: Float) {
    val bw = w * widthFrac
    val bh = h * heightFrac
    val left = (w - bw) / 2f
    val top = centerY - bh / 2f
    drawRoundRect(
        color = Color(0xFFFDE047),
        topLeft = Offset(left - 2f, top - 2f),
        size = Size(bw + 4f, bh + 4f),
        cornerRadius = CornerRadius(bh * 0.28f, bh * 0.28f)
    )
    drawRoundRect(
        color = Color(0xFFE11D2E),
        topLeft = Offset(left, top),
        size = Size(bw, bh),
        cornerRadius = CornerRadius(bh * 0.24f, bh * 0.24f)
    )
    drawOutlinedLabel(
        text = "DIANA",
        centerX = w / 2f,
        baselineY = centerY + bh * 0.28f,
        textSizePx = bh * 0.68f,
        fillColor = Color(0xFFFDE047),
        outlineColor = Color(0xFF991B1B),
        outlineWidthPx = bh * 0.14f
    )
}

private fun DrawScope.drawMiniAnimatedFace(
    centerX: Float,
    centerY: Float,
    spanW: Float,
    stroke: Float,
    wink: Boolean,
    cheekColor: Color = Color(0xFFFF6B6B)
) {
    // Rosy cheeks
    drawOval(
        color = cheekColor.copy(alpha = 0.65f),
        topLeft = Offset(centerX - spanW * 0.60f, centerY + spanW * 0.06f),
        size = Size(spanW * 0.24f, spanW * 0.14f)
    )
    drawOval(
        color = cheekColor.copy(alpha = 0.65f),
        topLeft = Offset(centerX + spanW * 0.36f, centerY + spanW * 0.06f),
        size = Size(spanW * 0.24f, spanW * 0.14f)
    )
    // Little white eye circles for high visibility against dark/colorful packaging
    val eyeR = spanW * 0.135f
    val eyeY = centerY - spanW * 0.07f
    drawCircle(color = Color.White, radius = eyeR, center = Offset(centerX - spanW * 0.27f, eyeY))
    drawCircle(color = MascotInk, radius = eyeR, center = Offset(centerX - spanW * 0.27f, eyeY), style = Stroke(width = stroke * 0.65f))
    drawCircle(color = MascotInk, radius = eyeR * 0.52f, center = Offset(centerX - spanW * 0.25f, eyeY))
    drawCircle(color = Color.White, radius = eyeR * 0.22f, center = Offset(centerX - spanW * 0.29f, eyeY - eyeR * 0.22f))

    if (wink) {
        drawArc(
            color = MascotInk,
            startAngle = 195f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(centerX + spanW * 0.13f, eyeY - eyeR * 0.7f),
            size = Size(eyeR * 2.1f, eyeR * 1.5f),
            style = Stroke(width = stroke * 0.85f, cap = StrokeCap.Round)
        )
    } else {
        drawCircle(color = Color.White, radius = eyeR, center = Offset(centerX + spanW * 0.27f, eyeY))
        drawCircle(color = MascotInk, radius = eyeR, center = Offset(centerX + spanW * 0.27f, eyeY), style = Stroke(width = stroke * 0.65f))
        drawCircle(color = MascotInk, radius = eyeR * 0.52f, center = Offset(centerX + spanW * 0.25f, eyeY))
        drawCircle(color = Color.White, radius = eyeR * 0.22f, center = Offset(centerX + spanW * 0.21f, eyeY - eyeR * 0.22f))
    }

    // Happy wide smile pill
    val smile = Path().apply {
        moveTo(centerX - spanW * 0.22f, centerY + spanW * 0.11f)
        lineTo(centerX + spanW * 0.22f, centerY + spanW * 0.11f)
        cubicTo(
            centerX + spanW * 0.20f, centerY + spanW * 0.34f,
            centerX - spanW * 0.20f, centerY + spanW * 0.34f,
            centerX - spanW * 0.22f, centerY + spanW * 0.11f
        )
        close()
    }
    drawPath(smile, color = Color(0xFF7F1D1D))
    drawOval(
        color = Color(0xFFFB7185),
        topLeft = Offset(centerX - spanW * 0.11f, centerY + spanW * 0.20f),
        size = Size(spanW * 0.22f, spanW * 0.10f)
    )
    drawPath(smile, color = MascotInk, style = Stroke(width = stroke * 0.58f, join = StrokeJoin.Round))
}

/**
 * 1. Jalapeños — deep emerald striped bag, red top banner, readable "Jalapeños",
 * golden orange tortilla chips + green chili pepper, animated flame sparkle & happy face.
 */
private fun DrawScope.drawJalapenosBag(w: Float, h: Float, s: Float, phase: Float, excited: Boolean) {
    val left = w * 0.14f
    val right = w * 0.86f
    val top = h * 0.10f
    val bottom = h * 0.87f

    val bagPath = drawCrinkledSnackBag(left, right, top, bottom, Color(0xFF008F39), s)
    // Darker green vertical stripes matching the reference photo
    listOf(0.24f, 0.45f, 0.66f).forEach { xf ->
        drawRect(
            color = Color(0xFF006B2B).copy(alpha = 0.55f),
            topLeft = Offset(w * xf, top + h * 0.04f),
            size = Size(w * 0.09f, h * 0.36f)
        )
    }
    // Crunchy golden-orange chips at the bottom half
    val chipFill = Color(0xFFF97316)
    val chipTri1 = Path().apply {
        moveTo(w * 0.18f, h * 0.83f); lineTo(w * 0.36f, h * 0.48f); lineTo(w * 0.54f, h * 0.83f); close()
    }
    val chipTri2 = Path().apply {
        moveTo(w * 0.43f, h * 0.83f); lineTo(w * 0.65f, h * 0.46f); lineTo(w * 0.82f, h * 0.83f); close()
    }
    val chipTri3 = Path().apply {
        moveTo(w * 0.25f, h * 0.85f); lineTo(w * 0.52f, h * 0.58f); lineTo(w * 0.77f, h * 0.85f); close()
    }
    drawPath(chipTri1, color = chipFill)
    drawPath(chipTri2, color = Color(0xFFFB923C))
    drawPath(chipTri3, color = Color(0xFFF59E0B))

    // Shiny green jalapeño pepper across bottom-center
    rotate(degrees = -22f, pivot = Offset(w * 0.52f, h * 0.72f)) {
        val pepper = Path().apply {
            moveTo(w * 0.34f, h * 0.76f)
            cubicTo(w * 0.42f, h * 0.64f, w * 0.66f, h * 0.62f, w * 0.70f, h * 0.72f)
            cubicTo(w * 0.72f, h * 0.78f, w * 0.46f, h * 0.83f, w * 0.34f, h * 0.76f)
            close()
        }
        drawPath(pepper, color = Color(0xFF16A34A))
        drawOval(color = Color(0xFF86EFAC).copy(alpha = 0.7f), topLeft = Offset(w * 0.44f, h * 0.68f), size = Size(w * 0.14f, h * 0.035f))
        drawPath(pepper, color = Color(0xFF14532D), style = Stroke(width = s * 0.6f, join = StrokeJoin.Round))
    }

    // Bag outline + seal lines
    drawPath(bagPath, color = MascotInk, style = Stroke(width = s, join = StrokeJoin.Round))
    drawLine(color = MascotInk.copy(alpha = 0.45f), start = Offset(left, top + h * 0.06f), end = Offset(right, top + h * 0.06f), strokeWidth = s * 0.5f)
    drawLine(color = MascotInk.copy(alpha = 0.45f), start = Offset(left, bottom - h * 0.05f), end = Offset(right, bottom - h * 0.05f), strokeWidth = s * 0.5f)

    // Red crest logo + bold readable "Jalapeños"
    drawMiniRedCrestBadge(w, top + h * 0.16f, 0.40f, 0.12f, h)
    drawOutlinedLabel(
        text = "Jalapeños",
        centerX = w * 0.50f,
        baselineY = h * 0.47f,
        textSizePx = w * 0.145f,
        fillColor = Color.White,
        outlineColor = Color(0xFF0A2A5E),
        outlineWidthPx = w * 0.038f,
        skewX = -0.10f
    )

    // Cute expressive face
    drawMiniAnimatedFace(centerX = w * 0.50f, centerY = h * 0.61f, spanW = w * 0.42f, stroke = s, wink = excited)

    // Animated spicy spark on top-right
    val drift = sin(phase * PI * 2.0).toFloat() * h * 0.03f
    drawMiniStar(Offset(w * 0.89f, h * 0.17f + drift), w * 0.07f, Color(0xFFFF5A1F))
}

/**
 * 2. Nachos — bright yellow-orange bag, red top banner, readable "Nachos",
 * golden orange tortilla chips + wedge of Swiss cheese, animated sparkle & happy face.
 */
private fun DrawScope.drawNachosBag(w: Float, h: Float, s: Float, phase: Float, excited: Boolean) {
    val left = w * 0.14f
    val right = w * 0.86f
    val top = h * 0.10f
    val bottom = h * 0.87f

    val bagPath = drawCrinkledSnackBag(left, right, top, bottom, Color(0xFFFFB703), s)
    // Bright top yellow sheen
    drawRect(
        color = Color(0xFFFFDA3E).copy(alpha = 0.65f),
        topLeft = Offset(left + w * 0.05f, top + h * 0.04f),
        size = Size((right - left) - w * 0.10f, h * 0.34f)
    )
    // Crispy orange tortilla chips across bottom
    val chip1 = Path().apply { moveTo(w * 0.17f, h * 0.84f); lineTo(w * 0.40f, h * 0.49f); lineTo(w * 0.60f, h * 0.84f); close() }
    val chip2 = Path().apply { moveTo(w * 0.44f, h * 0.84f); lineTo(w * 0.68f, h * 0.47f); lineTo(w * 0.83f, h * 0.84f); close() }
    drawPath(chip1, color = Color(0xFFEA580C))
    drawPath(chip2, color = Color(0xFFF97316))

    // Iconic yellow cheese wedge peeking at bottom-center
    val cheese = Path().apply {
        moveTo(w * 0.36f, h * 0.80f)
        lineTo(w * 0.56f, h * 0.68f)
        lineTo(w * 0.68f, h * 0.80f)
        close()
    }
    drawPath(cheese, color = Color(0xFFFEF08A))
    drawCircle(color = Color(0xFFF59E0B), radius = w * 0.025f, center = Offset(w * 0.50f, h * 0.76f))
    drawCircle(color = Color(0xFFF59E0B), radius = w * 0.018f, center = Offset(w * 0.59f, h * 0.77f))

    drawPath(bagPath, color = MascotInk, style = Stroke(width = s, join = StrokeJoin.Round))
    drawLine(color = MascotInk.copy(alpha = 0.4f), start = Offset(left, top + h * 0.06f), end = Offset(right, top + h * 0.06f), strokeWidth = s * 0.5f)
    drawLine(color = MascotInk.copy(alpha = 0.4f), start = Offset(left, bottom - h * 0.05f), end = Offset(right, bottom - h * 0.05f), strokeWidth = s * 0.5f)

    drawMiniRedCrestBadge(w, top + h * 0.16f, 0.40f, 0.12f, h)
    drawOutlinedLabel(
        text = "Nachos",
        centerX = w * 0.50f,
        baselineY = h * 0.47f,
        textSizePx = w * 0.185f,
        fillColor = Color.White,
        outlineColor = Color(0xFF0A2A5E),
        outlineWidthPx = w * 0.042f,
        skewX = -0.10f
    )

    drawMiniAnimatedFace(centerX = w * 0.50f, centerY = h * 0.62f, spanW = w * 0.42f, stroke = s, wink = excited, cheekColor = Color(0xFFEF4444))

    val drift = sin(phase * PI * 2.0).toFloat() * h * 0.03f
    drawMiniStar(Offset(w * 0.11f, h * 0.22f - drift), w * 0.065f, Color(0xFFFACC15))
}

/**
 * 3. Platanitos — lime-green bag, red top banner, readable "Platanitos",
 * golden round fried plantain slices at bottom, animated shine & happy face.
 */
private fun DrawScope.drawPlatanitosBag(w: Float, h: Float, s: Float, phase: Float, excited: Boolean) {
    val left = w * 0.14f
    val right = w * 0.86f
    val top = h * 0.10f
    val bottom = h * 0.87f

    val bagPath = drawCrinkledSnackBag(left, right, top, bottom, Color(0xFF45A817), s)
    // Bright lime upper band
    drawRect(
        color = Color(0xFF74C92B).copy(alpha = 0.55f),
        topLeft = Offset(left + w * 0.04f, top + h * 0.05f),
        size = Size((right - left) - w * 0.08f, h * 0.36f)
    )
    // Round golden fried plantain slices filling bottom half
    val slices = listOf(
        Triple(0.29f, 0.74f, 0.14f),
        Triple(0.50f, 0.78f, 0.15f),
        Triple(0.71f, 0.73f, 0.14f),
        Triple(0.39f, 0.66f, 0.13f),
        Triple(0.62f, 0.66f, 0.13f)
    )
    slices.forEach { (xf, yf, rf) ->
        drawCircle(color = Color(0xFFFACC15), radius = w * rf, center = Offset(w * xf, h * yf))
        drawCircle(color = Color(0xFFCA8A04), radius = w * rf, center = Offset(w * xf, h * yf), style = Stroke(width = s * 0.45f))
        drawCircle(color = Color(0xFFA16207).copy(alpha = 0.5f), radius = w * rf * 0.3f, center = Offset(w * xf, h * yf))
    }

    drawPath(bagPath, color = MascotInk, style = Stroke(width = s, join = StrokeJoin.Round))
    drawLine(color = MascotInk.copy(alpha = 0.4f), start = Offset(left, top + h * 0.06f), end = Offset(right, top + h * 0.06f), strokeWidth = s * 0.5f)
    drawLine(color = MascotInk.copy(alpha = 0.4f), start = Offset(left, bottom - h * 0.05f), end = Offset(right, bottom - h * 0.05f), strokeWidth = s * 0.5f)

    drawMiniRedCrestBadge(w, top + h * 0.16f, 0.40f, 0.12f, h)
    drawOutlinedLabel(
        text = "Platanitos",
        centerX = w * 0.50f,
        baselineY = h * 0.47f,
        textSizePx = w * 0.135f,
        fillColor = Color.White,
        outlineColor = Color(0xFF78350F),
        outlineWidthPx = w * 0.04f,
        skewX = -0.06f
    )

    drawMiniAnimatedFace(centerX = w * 0.50f, centerY = h * 0.62f, spanW = w * 0.42f, stroke = s, wink = excited)

    val drift = sin(phase * PI * 2.0 + 1.0).toFloat() * h * 0.025f
    drawMiniStar(Offset(w * 0.89f, h * 0.25f + drift), w * 0.065f, Color(0xFFFDE047))
}

/**
 * 4. Max Maní Japonés — tall narrow red bag, deep blue "MAX" band, yellow "MANÍ",
 * white "Japonés" tag, brown coated peanuts at bottom, animated bounce & face.
 */
private fun DrawScope.drawMaxManiBag(w: Float, h: Float, s: Float, phase: Float, excited: Boolean) {
    val left = w * 0.22f
    val right = w * 0.78f
    val top = h * 0.09f
    val bottom = h * 0.88f

    val bagPath = drawCrinkledSnackBag(left, right, top, bottom, Color(0xFFD91E18), s)

    // Deep blue stripe for "MAX"
    drawRect(
        color = Color(0xFF0B3B95),
        topLeft = Offset(left + w * 0.015f, top + h * 0.16f),
        size = Size((right - left) - w * 0.03f, h * 0.16f)
    )
    // Yellow circle sun accent behind peanuts
    drawCircle(
        color = Color(0xFFFACC15),
        radius = w * 0.11f,
        center = Offset(w * 0.50f, h * 0.56f)
    )
    // Brown crunchy Japanese-coated peanuts filling bottom third
    val peanuts = listOf(
        Triple(0.34f, 0.77f, 0.10f),
        Triple(0.50f, 0.79f, 0.11f),
        Triple(0.66f, 0.77f, 0.10f),
        Triple(0.41f, 0.68f, 0.10f),
        Triple(0.60f, 0.68f, 0.10f)
    )
    peanuts.forEach { (xf, yf, rf) ->
        drawOval(
            color = Color(0xFF8D4F2A),
            topLeft = Offset(w * (xf - rf), h * (yf - rf * 0.7f)),
            size = Size(w * rf * 2f, h * rf * 1.4f)
        )
        drawOval(
            color = Color(0xFF5C2D12),
            topLeft = Offset(w * (xf - rf), h * (yf - rf * 0.7f)),
            size = Size(w * rf * 2f, h * rf * 1.4f),
            style = Stroke(width = s * 0.42f)
        )
    }

    drawPath(bagPath, color = MascotInk, style = Stroke(width = s, join = StrokeJoin.Round))
    drawLine(color = MascotInk.copy(alpha = 0.45f), start = Offset(left, top + h * 0.05f), end = Offset(right, top + h * 0.05f), strokeWidth = s * 0.45f)
    drawLine(color = MascotInk.copy(alpha = 0.45f), start = Offset(left, bottom - h * 0.045f), end = Offset(right, bottom - h * 0.045f), strokeWidth = s * 0.45f)

    drawMiniRedCrestBadge(w, top + h * 0.11f, 0.34f, 0.10f, h)
    drawOutlinedLabel(
        text = "MAX",
        centerX = w * 0.50f,
        baselineY = h * 0.37f,
        textSizePx = w * 0.165f,
        fillColor = Color(0xFFFDE047),
        outlineColor = Color(0xFF0A1D4E),
        outlineWidthPx = w * 0.025f
    )
    drawOutlinedLabel(
        text = "MANÍ",
        centerX = w * 0.50f,
        baselineY = h * 0.50f,
        textSizePx = w * 0.145f,
        fillColor = Color(0xFFFDE047),
        outlineColor = Color(0xFF7F1D1D),
        outlineWidthPx = w * 0.025f
    )

    drawMiniAnimatedFace(centerX = w * 0.50f, centerY = h * 0.67f, spanW = w * 0.36f, stroke = s, wink = excited, cheekColor = Color(0xFFFDE047))

    val drift = sin(phase * PI * 2.0).toFloat() * h * 0.025f
    drawMiniStar(Offset(w * 0.85f, h * 0.22f + drift), w * 0.065f, Color(0xFFFACC15))
}

/**
 * 5. Frutsi Uva — matches the exact purple ribbed squeeze bottle photo:
 * translucent flat-crimped top cap, ribbed bottle neck & bottom, bright purple label
 * with bold white blue-outlined "FRUTSI" text, shimmering condensation droplets & cute face.
 */
private fun DrawScope.drawFrutsiGrapeBottle(w: Float, h: Float, s: Float, phase: Float, excited: Boolean) {
    val dropShift = sin(phase * PI * 2.0).toFloat() * h * 0.015f

    // Translucent ribbed top foil cap
    drawRoundRect(
        color = Color(0xFFE9D5FF),
        topLeft = Offset(w * 0.32f, h * 0.09f),
        size = Size(w * 0.36f, h * 0.10f),
        cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
    )
    drawRoundRect(
        color = Color(0xFFF8FAFC),
        topLeft = Offset(w * 0.30f, h * 0.07f),
        size = Size(w * 0.40f, h * 0.045f),
        cornerRadius = CornerRadius(w * 0.02f, w * 0.02f)
    )

    // Iconic tall purple grape bottle silhouette
    val bottle = Path().apply {
        moveTo(w * 0.33f, h * 0.17f)
        lineTo(w * 0.67f, h * 0.17f)
        // Neck tapers out smoothly into ribbed shoulders
        cubicTo(w * 0.67f, h * 0.28f, w * 0.78f, h * 0.34f, w * 0.78f, h * 0.45f)
        lineTo(w * 0.79f, h * 0.80f)
        cubicTo(w * 0.79f, h * 0.87f, w * 0.69f, h * 0.89f, w * 0.50f, h * 0.89f)
        cubicTo(w * 0.31f, h * 0.89f, w * 0.21f, h * 0.87f, w * 0.21f, h * 0.80f)
        lineTo(w * 0.22f, h * 0.45f)
        cubicTo(w * 0.22f, h * 0.34f, w * 0.33f, h * 0.28f, w * 0.33f, h * 0.17f)
        close()
    }
    drawPath(bottle, color = Color(0xFF7E2B6B))
    // Lighter translucent grape sheen on top half
    drawOval(
        color = Color(0xFFA855A0).copy(alpha = 0.65f),
        topLeft = Offset(w * 0.27f, h * 0.19f),
        size = Size(w * 0.44f, h * 0.25f)
    )
    // Ribbed bottle horizontal lines (top + bottom matching the reference photo)
    listOf(0.45f, 0.77f, 0.82f).forEach { yf ->
        drawLine(
            color = Color(0xFF4C1D42).copy(alpha = 0.55f),
            start = Offset(w * 0.23f, h * yf),
            end = Offset(w * 0.77f, h * yf),
            strokeWidth = s * 0.55f,
            cap = StrokeCap.Round
        )
    }
    // Iconic vibrant magenta-purple label wrap
    drawRect(
        color = Color(0xFF93278F),
        topLeft = Offset(w * 0.215f, h * 0.47f),
        size = Size(w * 0.57f, h * 0.26f)
    )
    drawRect(
        color = Color(0xFFC026D3).copy(alpha = 0.55f),
        topLeft = Offset(w * 0.215f, h * 0.47f),
        size = Size(w * 0.57f, h * 0.06f)
    )

    // Condensation water droplets on bottle
    drawCircle(color = Color.White.copy(alpha = 0.75f), radius = w * 0.022f, center = Offset(w * 0.38f, h * 0.27f + dropShift))
    drawCircle(color = Color.White.copy(alpha = 0.65f), radius = w * 0.018f, center = Offset(w * 0.64f, h * 0.34f - dropShift))
    drawCircle(color = Color.White.copy(alpha = 0.65f), radius = w * 0.020f, center = Offset(w * 0.31f, h * 0.82f + dropShift))

    // Bottle ink outline
    drawPath(bottle, color = MascotInk, style = Stroke(width = s, join = StrokeJoin.Round))
    drawRoundRect(
        color = MascotInk,
        topLeft = Offset(w * 0.30f, h * 0.07f),
        size = Size(w * 0.40f, h * 0.10f),
        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
        style = Stroke(width = s * 0.72f)
    )

    // Crisp readable "FRUTSI" logo across label band
    drawOutlinedLabel(
        text = "FRUTSI",
        centerX = w * 0.50f,
        baselineY = h * 0.595f,
        textSizePx = w * 0.165f,
        fillColor = Color.White,
        outlineColor = Color(0xFF0A2A7A),
        outlineWidthPx = w * 0.036f,
        skewX = -0.06f
    )

    // Cute animated face peeking neatly on the bottom half of the purple bottle
    drawMiniAnimatedFace(centerX = w * 0.50f, centerY = h * 0.70f, spanW = w * 0.34f, stroke = s * 0.9f, wink = excited, cheekColor = Color(0xFFFDE047))
}

/**
 * 6. Pupusas — steaming golden Salvadoran pupusa with melty cheese drip,
 * toasted plancha spots, salsa accent, animated steam wisps & readable "Pupusa" badge.
 */
private fun DrawScope.drawPupusaCharacter(w: Float, h: Float, s: Float, phase: Float, excited: Boolean) {
    // Rising animated steam wisps
    listOf(0.32f, 0.50f, 0.68f).forEachIndexed { idx, xFrac ->
        val drift = ((phase + idx * 0.33f) % 1f)
        val yBase = h * 0.25f - drift * h * 0.13f
        val alpha = (1f - drift).coerceIn(0f, 1f) * 0.85f
        val steam = Path().apply {
            moveTo(w * xFrac, yBase)
            cubicTo(
                w * (xFrac - 0.04f), yBase - h * 0.05f,
                w * (xFrac + 0.04f), yBase - h * 0.08f,
                w * xFrac, yBase - h * 0.12f
            )
        }
        drawPath(
            steam,
            color = Color(0xFF94A3B8).copy(alpha = alpha),
            style = Stroke(width = s * 0.8f, cap = StrokeCap.Round)
        )
    }

    // Little red salsa bowl peeking behind right
    drawOval(color = Color(0xFFEF4444), topLeft = Offset(w * 0.64f, h * 0.60f), size = Size(w * 0.28f, h * 0.24f))
    drawOval(color = MascotInk, topLeft = Offset(w * 0.64f, h * 0.60f), size = Size(w * 0.28f, h * 0.24f), style = Stroke(width = s * 0.8f))

    // Golden toasted masa disc
    drawOval(color = Color(0xFFD97706), topLeft = Offset(w * 0.09f, h * 0.31f), size = Size(w * 0.82f, h * 0.52f))
    drawOval(color = Color(0xFFFEF08A), topLeft = Offset(w * 0.11f, h * 0.32f), size = Size(w * 0.78f, h * 0.44f))
    drawOval(color = Color(0xFFF5C06B), topLeft = Offset(w * 0.10f, h * 0.27f), size = Size(w * 0.80f, h * 0.48f))

    // Toasted comal spots
    drawOval(color = Color(0xFF92400E).copy(alpha = 0.55f), topLeft = Offset(w * 0.22f, h * 0.35f), size = Size(w * 0.11f, h * 0.055f))
    drawOval(color = Color(0xFF92400E).copy(alpha = 0.45f), topLeft = Offset(w * 0.64f, h * 0.36f), size = Size(w * 0.13f, h * 0.055f))
    drawOval(color = Color(0xFFEF4444), topLeft = Offset(w * 0.68f, h * 0.43f), size = Size(w * 0.12f, h * 0.07f))

    drawOval(
        color = MascotInk,
        topLeft = Offset(w * 0.09f, h * 0.27f),
        size = Size(w * 0.82f, h * 0.53f),
        style = Stroke(width = s)
    )

    // Cheese drip
    val cheeseDrip = Path().apply {
        moveTo(w * 0.23f, h * 0.72f)
        cubicTo(w * 0.25f, h * 0.84f, w * 0.34f, h * 0.84f, w * 0.36f, h * 0.75f)
        close()
    }
    drawPath(cheeseDrip, color = Color(0xFFFEF08A))
    drawPath(cheeseDrip, color = MascotInk, style = Stroke(width = s * 0.72f, join = StrokeJoin.Round))

    drawMiniAnimatedFace(centerX = w * 0.50f, centerY = h * 0.54f, spanW = w * 0.44f, stroke = s, wink = excited)

    // Small readable pill ribbon
    drawRoundRect(
        color = Color(0xFFDC2626),
        topLeft = Offset(w * 0.24f, h * 0.75f),
        size = Size(w * 0.52f, h * 0.14f),
        cornerRadius = CornerRadius(h * 0.07f, h * 0.07f)
    )
    drawOutlinedLabel(
        text = "Pupusa",
        centerX = w * 0.50f,
        baselineY = h * 0.85f,
        textSizePx = w * 0.125f,
        fillColor = Color.White,
        outlineColor = Color(0xFF7F1D1D),
        outlineWidthPx = w * 0.02f
    )
}

private fun DrawScope.drawMiniStar(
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

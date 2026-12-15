package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.AppIcons

private data class ReleaseFeatureItem(
    val icon: ImageVector,
    val circleColor: Color,
    val title: String,
    val description: String
)

@Composable
fun ReleaseNotesDialog(
    versionName: String,
    isNightMode: Boolean,
    onDismiss: () -> Unit
) {
    val surfaceBg = if (isNightMode) Color(0xFF061326) else Color(0xFFF8FBFF)
    val cardBg = if (isNightMode) Color(0xFF0D2038).copy(alpha = 0.94f) else Color(0xFFEAF1F8)
    val cardBorder = if (isNightMode) Color(0xFF1E3F66) else Color(0xFFD5E2EF)
    val titleColor = if (isNightMode) Color(0xFFF8FAFC) else Color(0xFF0B2240)
    val subtitleColor = if (isNightMode) Color(0xFFCBD5E1) else Color(0xFF334155)
    val brandTeal = if (isNightMode) Color(0xFF22E5C7) else Color(0xFF009E93)
    val dividerTint = if (isNightMode) Color(0xFF1F5E78) else Color(0xFF64748B).copy(alpha = 0.55f)
    val ctaContainer = if (isNightMode) Color(0xFF22E5C7) else Color(0xFF0B3C5D)
    val ctaContent = if (isNightMode) Color(0xFF05182B) else Color.White

    val items = listOf(
        ReleaseFeatureItem(
            icon = Icons.Default.Search,
            circleColor = Color(0xFF007BFF),
            title = "Más de 112,000 lugares disponibles sin internet",
            description = "Explora todo El Salvador con comercios, plazas, centros comerciales, gasolineras, hospitales y colonias ordenados por cercanía."
        ),
        ReleaseFeatureItem(
            icon = AppIcons.Traffic,
            circleColor = Color(0xFFFF8C00),
            title = "Semáforos visibles y mayor nivel de acercamiento",
            description = "Ahora ves los semáforos en las intersecciones, acercamiento hasta manzanas y edificios y más nombres en pantalla."
        ),
        ReleaseFeatureItem(
            icon = AppIcons.Directions,
            circleColor = Color(0xFF00A859),
            title = "Rutas más precisas y control de sentidos",
            description = "Prioriza calles y avenidas principales, respeta mejor sentidos únicos y rotondas, aprende bloqueos y permite reportar sentido contrario al instante."
        ),
        ReleaseFeatureItem(
            icon = AppIcons.DarkMode,
            circleColor = Color(0xFF0095D9),
            title = "Modo claro y nocturno según la hora",
            description = "Cambia automáticamente a mapa de día de 6:00 a. m. a 5:59 p. m. y a modo oscuro por la noche, con cambio manual cuando quieras."
        ),
        ReleaseFeatureItem(
            icon = Icons.Default.Home,
            circleColor = Color(0xFF6C3CE9),
            title = "Casa, Trabajo e historial en tu teléfono",
            description = "Fija tu Casa y Trabajo con un toque, guarda búsquedas y viajes anteriores y conserva rutas recientes en silencio para ir sin señal."
        ),
        ReleaseFeatureItem(
            icon = AppIcons.MyLocation,
            circleColor = Color(0xFF0891B2),
            title = "Aviso rápido para compartir tu ubicación al llegar",
            description = "Al llegar a tu destino aparece 30 segundos un cartel para enviarla lista para abrir en Google Maps o Waze, y luego desaparece solo."
        ),
        ReleaseFeatureItem(
            icon = AppIcons.GpsFixed,
            circleColor = Color(0xFFF41F7B),
            title = "Pantalla siempre encendida y GPS más estable",
            description = "Mantiene la pantalla activa al conducir, evita saltos falsos y muestra primero toda la ruta completa antes de iniciar tu viaje."
        )
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        KeepScreenOnEffect()
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = surfaceBg,
            tonalElevation = 10.dp,
            shadowElevation = 18.dp,
            border = BorderStroke(
                1.dp,
                if (isNightMode) Color(0xFF1B3B5C) else Color(0xFFD0DFEE)
            ),
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 18.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .heightIn(max = 720.dp)
                .testTag("release_notes_dialog")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        val w = size.width
                        val h = size.height
                        if (isNightMode) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xFF050F1E),
                                        Color(0xFF081B33),
                                        Color(0xFF051122)
                                    )
                                )
                            )
                            val topLeftAccent = Path().apply {
                                moveTo(0f, 0f)
                                lineTo(w * 0.28f, 0f)
                                lineTo(0f, h * 0.14f)
                                close()
                            }
                            drawPath(topLeftAccent, Color(0xFF0E4D6B).copy(alpha = 0.55f))
                            drawLine(
                                color = Color(0xFF22E5C7).copy(alpha = 0.45f),
                                start = Offset(0f, h * 0.09f),
                                end = Offset(w * 0.18f, 0f),
                                strokeWidth = 4.dp.toPx()
                            )
                            val bottomRightWave = Path().apply {
                                moveTo(w * 0.65f, h)
                                lineTo(w, h * 0.87f)
                                lineTo(w, h)
                                close()
                            }
                            drawPath(bottomRightWave, Color(0xFF0E4D6B).copy(alpha = 0.65f))
                            drawLine(
                                color = Color(0xFF22E5C7).copy(alpha = 0.5f),
                                start = Offset(w * 0.78f, h),
                                end = Offset(w, h * 0.90f),
                                strokeWidth = 4.dp.toPx()
                            )
                        } else {
                            drawRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color(0xFFFFFFFF),
                                        Color(0xFFF3F8FE),
                                        Color(0xFFE9F2FB)
                                    ),
                                    center = Offset(w * 0.5f, h * 0.3f),
                                    radius = h * 0.8f
                                )
                            )
                            val bottomLeftNavy = Path().apply {
                                moveTo(0f, h * 0.88f)
                                cubicTo(
                                    w * 0.12f, h * 0.94f,
                                    w * 0.24f, h * 0.97f,
                                    w * 0.36f, h
                                )
                                lineTo(0f, h)
                                close()
                            }
                            drawPath(bottomLeftNavy, Color(0xFF0B3C5D).copy(alpha = 0.88f))
                            val bottomRightTeal = Path().apply {
                                moveTo(w * 0.62f, h)
                                cubicTo(
                                    w * 0.78f, h * 0.95f,
                                    w * 0.90f, h * 0.91f,
                                    w, h * 0.86f
                                )
                                lineTo(w, h)
                                close()
                            }
                            drawPath(bottomRightTeal, Color(0xFF14B8A6).copy(alpha = 0.65f))
                        }
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp, bottom = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Top bar with optional badge + Close button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isNightMode) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0xFF092A3D),
                                border = BorderStroke(1.2.dp, brandTeal)
                            ) {
                                Text(
                                    text = "NOVEDADES",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    letterSpacing = 0.8.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("release_notes_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cerrar novedades",
                                tint = titleColor
                            )
                        }
                    }

                    // Brand Logo + Wordmark Row matching the mockup
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF0B325B),
                            shadowElevation = 6.dp,
                            border = BorderStroke(
                                1.dp,
                                if (isNightMode) brandTeal.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier.size(66.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_rutasv_logo),
                                contentDescription = "Logo RutaSV Offline",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(66.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                        }

                        Spacer(Modifier.width(14.dp))

                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(54.dp)
                                .background(brandTeal)
                        )

                        Spacer(Modifier.width(14.dp))

                        Column {
                            Text(
                                text = "RutaSV",
                                fontSize = 27.sp,
                                lineHeight = 27.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontStyle = FontStyle.Italic,
                                color = titleColor
                            )
                            Text(
                                text = "Offline",
                                fontSize = 24.sp,
                                lineHeight = 25.sp,
                                fontWeight = FontWeight.Bold,
                                fontStyle = FontStyle.Italic,
                                color = brandTeal
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Version pill badge
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isNightMode) Color(0xFF08263A) else Color(0xFFB5F5E3),
                        border = BorderStroke(
                            1.2.dp,
                            if (isNightMode) brandTeal else Color(0xFF5EEAD4)
                        )
                    ) {
                        Text(
                            text = if (isNightMode) "VERSIÓN $versionName" else "NOVEDADES • VERSIÓN $versionName",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.9.sp,
                            color = if (isNightMode) Color.White else Color(0xFF064E3B),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                        )
                    }

                    Spacer(Modifier.height(6.dp))

                    Text(
                        text = "Resumen de todo lo que hace hoy tu app\ndespués de esta actualización.",
                        style = MaterialTheme.typography.bodySmall,
                        color = subtitleColor,
                        textAlign = TextAlign.Center,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(horizontal = 22.dp)
                    )

                    Spacer(Modifier.height(10.dp))

                    // Scrollable feature cards list
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items.forEachIndexed { index, item ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = cardBg,
                                border = BorderStroke(1.dp, cardBorder),
                                shadowElevation = if (isNightMode) 0.dp else 1.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(item.circleColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    Spacer(Modifier.width(10.dp))

                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .height(38.dp)
                                            .background(dividerTint)
                                    )

                                    Spacer(Modifier.width(10.dp))

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "${index + 1}. ${item.title}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = titleColor,
                                            lineHeight = 16.sp
                                        )
                                        Text(
                                            text = item.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = subtitleColor,
                                            lineHeight = 15.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Bottom pill CTA button
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ctaContainer,
                            contentColor = ctaContent
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .height(50.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("release_notes_confirm_button")
                    ) {
                        Text(
                            text = stringResource(R.string.release_notes_confirm),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = AppIcons.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

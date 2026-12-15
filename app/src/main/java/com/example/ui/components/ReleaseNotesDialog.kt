package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.AppIcons

private data class ReleaseFeatureItem(
    val icon: ImageVector,
    val accentColor: Color,
    val containerColor: Color,
    val title: String,
    val description: String
)

@Composable
fun ReleaseNotesDialog(
    versionName: String,
    onDismiss: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val items = listOf(
        ReleaseFeatureItem(
            icon = Icons.Default.Search,
            accentColor = scheme.primary,
            containerColor = scheme.primaryContainer,
            title = "Más de 112,000 lugares disponibles sin internet",
            description = "Se amplió el directorio completo de El Salvador con comercios, plazas, centros comerciales, gasolineras, hospitales, oficinas y colonias ordenados por cercanía."
        ),
        ReleaseFeatureItem(
            icon = AppIcons.Traffic,
            accentColor = scheme.tertiary,
            containerColor = scheme.tertiaryContainer,
            title = "Semáforos visibles y mayor nivel de acercamiento",
            description = "Ahora ves los semáforos en las intersecciones, puedes acercar el mapa hasta el detalle de manzanas y edificios y distinguir más nombres desde lejos."
        ),
        ReleaseFeatureItem(
            icon = AppIcons.Directions,
            accentColor = scheme.secondary,
            containerColor = scheme.secondaryContainer,
            title = "Rutas más precisas y control de sentidos contrarios",
            description = "Prioriza calles y avenidas principales, respeta mejor sentidos únicos y rotondas, aprende automáticamente calles bloqueadas y ofrece el botón Sentido contrario para recalcular al instante."
        ),
        ReleaseFeatureItem(
            icon = AppIcons.DarkMode,
            accentColor = scheme.primary,
            containerColor = scheme.primaryContainer,
            title = "Modo claro y nocturno automático por horario",
            description = "El mapa y la app cambian solos a modo día de 6:00 a. m. a 5:59 p. m. y a modo oscuro desde las 6:00 p. m., con cambio manual disponible en el menú."
        ),
        ReleaseFeatureItem(
            icon = Icons.Default.Home,
            accentColor = scheme.secondary,
            containerColor = scheme.secondaryContainer,
            title = "Casa, Trabajo e historial automático en tu teléfono",
            description = "Fija tu Casa y Trabajo con un toque, guarda automáticamente tus búsquedas y rutas anteriores y conserva rutas recientes en silencio para abrirlas aunque no tengas señal."
        ),
        ReleaseFeatureItem(
            icon = AppIcons.MyLocation,
            accentColor = scheme.tertiary,
            containerColor = scheme.tertiaryContainer,
            title = "Aviso rápido para compartir tu ubicación al llegar",
            description = "Al llegar a tu destino aparece durante 30 segundos un cartel para compartir tu ubicación lista para abrir en Google Maps o Waze, y luego desaparece solo."
        ),
        ReleaseFeatureItem(
            icon = AppIcons.GpsFixed,
            accentColor = scheme.primary,
            containerColor = scheme.primaryContainer,
            title = "Pantalla siempre encendida y GPS más estable",
            description = "Mantiene la pantalla activa mientras conduces o revisas paneles y filtra saltos falsos de ubicación para mantener la flecha firme sobre tu calle."
        )
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        KeepScreenOnEffect()
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = scheme.surface,
            tonalElevation = 8.dp,
            shadowElevation = 14.dp,
            border = BorderStroke(1.dp, scheme.outline.copy(alpha = 0.6f)),
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .testTag("release_notes_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    scheme.primary,
                                    scheme.secondary
                                )
                            )
                        )
                        .padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.White.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "NOVEDADES • VERSIÓN $versionName",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.release_notes_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = "Resumen de todo lo que hace hoy tu app después de esta actualización.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("release_notes_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cerrar novedades",
                                tint = Color.White
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items.forEachIndexed { index, item ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = scheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, scheme.outline.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(item.containerColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = null,
                                        tint = item.accentColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "${index + 1}. ${item.title}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.onSurface
                                    )
                                    Text(
                                        text = item.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                        lineHeight = 17.sp
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = scheme.outline.copy(alpha = 0.5f))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(scheme.surface)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = scheme.primary,
                            contentColor = scheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("release_notes_confirm_button")
                    ) {
                        Text(
                            text = stringResource(R.string.release_notes_confirm),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

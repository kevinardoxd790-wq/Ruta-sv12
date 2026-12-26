package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.RouteHistoryEntity
import com.example.data.local.SavedPlaceEntity
import com.example.ui.theme.AppIcons

/**
 * Reusable vibrant rounded icon badge with gradient surface so icons never look flat or dull.
 */
@Composable
fun VibrantIconBadge(
    startColor: Color,
    endColor: Color,
    size: Dp = 40.dp,
    cornerRadius: Dp = 13.dp,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(colors = listOf(startColor, endColor))
            ),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/**
 * Vibrant horizontal category ribbon — each chip searches the real offline El Salvador POI index.
 */
@Composable
fun RutaSvCategoryTilesRow(
    onOpenSavedPlaces: () -> Unit,
    onSearchCategory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        VibrantCategoryCard(
            label = "Pupuserías",
            accentStart = Color(0xFFFF8A00),
            accentEnd = Color(0xFFEA580C),
            softTint = Color(0xFFFFF3E0),
            testTagName = "category_pupusas_tile",
            onClick = { onSearchCategory("Pupuseria") }
        ) { PupusaCartoonIcon(size = 24.dp) }

        VibrantCategoryCard(
            label = "Gasolineras",
            accentStart = Color(0xFFF43F5E),
            accentEnd = Color(0xFFE11D48),
            softTint = Color(0xFFFFE4E6),
            testTagName = "category_fuel_tile",
            onClick = { onSearchCategory("Gasolinera") }
        ) { FuelCartoonIcon(size = 22.dp) }

        VibrantCategoryCard(
            label = "Farmacias",
            accentStart = Color(0xFF10B981),
            accentEnd = Color(0xFF059669),
            softTint = Color(0xFFD1FAE5),
            testTagName = "category_pharmacy_tile",
            onClick = { onSearchCategory("Farmacia") }
        ) { PharmacyCartoonIcon(size = 22.dp) }

        VibrantCategoryCard(
            label = "Comida",
            accentStart = Color(0xFFEC4899),
            accentEnd = Color(0xFFDB2777),
            softTint = Color(0xFFFCE7F3),
            testTagName = "category_food_tile",
            onClick = { onSearchCategory("Comida") }
        ) { FoodCartoonIcon(size = 22.dp) }

        VibrantCategoryCard(
            label = "Cafecito",
            accentStart = Color(0xFFD97706),
            accentEnd = Color(0xFF92400E),
            softTint = Color(0xFFFEF3C7),
            testTagName = "category_coffee_tile",
            onClick = { onSearchCategory("Cafe") }
        ) { CoffeeCartoonIcon(size = 22.dp) }

        VibrantCategoryCard(
            label = "Salud",
            accentStart = Color(0xFF0EA5E9),
            accentEnd = Color(0xFF2563EB),
            softTint = Color(0xFFE0F2FE),
            testTagName = "category_health_tile",
            onClick = { onSearchCategory("Salud") }
        ) { HospitalCartoonIcon(size = 22.dp) }

        VibrantCategoryCard(
            label = "Parques",
            accentStart = Color(0xFF22C55E),
            accentEnd = Color(0xFF15803D),
            softTint = Color(0xFFDCFCE7),
            testTagName = "category_parks_tile",
            onClick = { onSearchCategory("Parque") }
        ) { ParkCartoonIcon(size = 22.dp) }

        VibrantCategoryCard(
            label = "Bancos",
            accentStart = Color(0xFF6366F1),
            accentEnd = Color(0xFF4338CA),
            softTint = Color(0xFFE0E7FF),
            testTagName = "category_banks_tile",
            onClick = { onSearchCategory("Banco") }
        ) { BankCartoonIcon(size = 22.dp) }
    }
}

@Composable
private fun VibrantCategoryCard(
    label: String,
    accentStart: Color,
    accentEnd: Color,
    softTint: Color,
    testTagName: String,
    onClick: () -> Unit,
    iconContent: @Composable () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.surface.red < 0.3f
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isDark) accentEnd.copy(alpha = 0.22f) else softTint.copy(alpha = 0.9f),
        border = BorderStroke(
            1.dp,
            if (isDark) accentStart.copy(alpha = 0.45f) else accentStart.copy(alpha = 0.28f)
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(testTagName)
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VibrantIconBadge(
                startColor = accentStart,
                endColor = accentEnd,
                size = 36.dp,
                cornerRadius = 11.dp
            ) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        iconContent()
                    }
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Compact status chip highlighting 100% offline El Salvador map readiness.
 */
@Composable
fun RutaSvOfflineReadyPill(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color(0xFF10B981).copy(alpha = 0.14f),
        border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF10B981))
            )
            Text(
                text = "Offline listo • El Salvador",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (MaterialTheme.colorScheme.surface.red < 0.3f) {
                    Color(0xFF6EE7B7)
                } else {
                    Color(0xFF047857)
                }
            )
        }
    }
}

/**
 * Non-Waze 2x2 Bento quick actions deck (no Casita/Chamba, no mascots).
 */
@Composable
fun RutaSvQuickDashboardGrid(
    savedPlaces: List<SavedPlaceEntity>,
    onOpenSavedPlaces: () -> Unit,
    onOpenCrosshair: () -> Unit,
    onOpenSavedPlace: (SavedPlaceEntity) -> Unit,
    onOpenContacts: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BentoActionCard(
                label = "Fijar en mapa",
                subtitle = "Elige punto exacto",
                accentStart = Color(0xFF0EA5E9),
                accentEnd = Color(0xFF0284C7),
                testTagName = "dashboard_pin_button",
                onClick = onOpenCrosshair,
                modifier = Modifier.weight(1f)
            ) { MapPinCartoonIcon(size = 20.dp) }

            BentoActionCard(
                label = "Favoritos",
                subtitle = if (savedPlaces.isEmpty()) "Sin lugares aún" else "${savedPlaces.size} guardados",
                accentStart = Color(0xFFF59E0B),
                accentEnd = Color(0xFFD97706),
                testTagName = "dashboard_saved_button",
                onClick = onOpenSavedPlaces,
                modifier = Modifier.weight(1f)
            ) { BookmarkCartoonIcon(size = 20.dp) }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BentoActionCard(
                label = "Contactos",
                subtitle = "Buscar o llamar",
                accentStart = Color(0xFFF43F5E),
                accentEnd = Color(0xFFBE123C),
                testTagName = "dashboard_contacts_button",
                onClick = onOpenContacts,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = AppIcons.Explore,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            BentoActionCard(
                label = "Calendario",
                subtitle = "Próximos eventos",
                accentStart = Color(0xFF8B5CF6),
                accentEnd = Color(0xFF6D28D9),
                testTagName = "dashboard_calendar_button",
                onClick = onOpenCalendar,
                modifier = Modifier.weight(1f)
            ) { CalendarCartoonIcon(size = 20.dp) }
        }

        if (savedPlaces.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                savedPlaces.take(8).forEach { place ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .widthIn(min = 104.dp, max = 168.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenSavedPlace(place) }
                            .minimumInteractiveComponentSize()
                            .testTag("quick_saved_${place.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF59E0B))
                            )
                            Text(
                                text = place.name,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BentoActionCard(
    label: String,
    subtitle: String,
    accentStart: Color,
    accentEnd: Color,
    testTagName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconContent: @Composable () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.surface.red < 0.3f
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (isDark) accentStart.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        ),
        shadowElevation = if (isDark) 0.dp else 2.dp,
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(testTagName)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VibrantIconBadge(
                startColor = accentStart,
                endColor = accentEnd,
                size = 38.dp,
                cornerRadius = 12.dp
            ) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (testTagName == "dashboard_contacts_button") {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .background(
                                        Brush.linearGradient(listOf(accentStart, accentEnd)),
                                        RoundedCornerShape(9.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                iconContent()
                            }
                        } else {
                            iconContent()
                        }
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Clean non-Waze timeline cards for recent routes and quick paste action (no mascots, no Casita/Chamba).
 */
fun LazyListScope.rutaSvSearchHomeSections(
    routeHistory: List<RouteHistoryEntity>,
    onOpenHistoryItem: (RouteHistoryEntity) -> Unit,
    onDeleteHistoryItem: (Int) -> Unit,
    onClearHistory: (() -> Unit)?,
    onPasteLinkClick: () -> Unit,
    keyPrefix: String,
    userNickname: String = ""
) {
    item(key = "${keyPrefix}_paste_banner") {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .clip(RoundedCornerShape(20.dp))
                .clickable(onClick = onPasteLinkClick)
                .minimumInteractiveComponentSize()
                .testTag("${keyPrefix}_opt_paste")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VibrantIconBadge(
                    startColor = Color(0xFF0099FF),
                    endColor = Color(0xFF2563EB),
                    size = 40.dp,
                    cornerRadius = 12.dp
                ) {
                    Icon(
                        imageVector = AppIcons.ContentPaste,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pegar enlace o coordenadas",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Abre enlaces de Google Maps al instante sin internet",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    item(key = "${keyPrefix}_recents_header") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Rutas recientes",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (onClearHistory != null && routeHistory.isNotEmpty()) {
                TextButton(
                    onClick = onClearHistory,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${keyPrefix}_clear_history_button")
                ) {
                    Text("Limpiar")
                }
            }
        }
    }

    if (routeHistory.isEmpty()) {
        item(key = "${keyPrefix}_recents_empty") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VibrantIconBadge(
                        startColor = Color(0xFF0EA5E9),
                        endColor = Color(0xFF1D4ED8),
                        size = 42.dp,
                        cornerRadius = 13.dp
                    ) {
                        Icon(
                            imageVector = AppIcons.Explore,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = if (userNickname.isNotBlank()) "¿Listo para salir, $userNickname?" else "Tu historial está vacío",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Cada ruta que calcules aparecerá aquí como tarjeta rápida.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    } else {
        itemsIndexed(
            items = routeHistory,
            key = { _, item -> "${keyPrefix}_rh_${item.id}" }
        ) { _, item ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onOpenHistoryItem(item) }
                    .minimumInteractiveComponentSize()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VibrantIconBadge(
                        startColor = Color(0xFF38BDF8),
                        endColor = Color(0xFF2563EB),
                        size = 36.dp,
                        cornerRadius = 11.dp
                    ) {
                        Icon(
                            imageVector = AppIcons.Directions,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.destinationLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val km = String.format(java.util.Locale.US, "%.1f km", item.distanceMeters / 1000.0)
                        val modeLabel = when (item.profileName.uppercase()) {
                            "MOTO" -> "Moto"
                            "FOOT" -> "A pie"
                            else -> "Carro"
                        }
                        Text(
                            text = "$modeLabel • $km",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { onDeleteHistoryItem(item.id) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = AppIcons.DeleteOutline,
                            contentDescription = "Eliminar del historial",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

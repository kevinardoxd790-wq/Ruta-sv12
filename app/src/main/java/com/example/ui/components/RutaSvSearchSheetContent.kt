package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.ElSalvadorPlaces
import com.example.data.local.RouteHistoryEntity
import com.example.data.local.SavedPlaceEntity
import com.example.data.local.SearchedLocationEntity
import com.example.ui.MainViewModel
import com.example.ui.theme.AppIcons
import com.example.util.CoordinateParser

/**
 * Reusable vibrant rounded icon badge with gradient surface.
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
 * Side-by-side classic action pills matching the screenshot:
 * Left soft-mint "Pegar ubic." | Right outlined "Inicio: Mi GPS".
 */
@Composable
fun ClassicMenuActionPillsRow(
    onPasteLinkClick: () -> Unit,
    onOriginClick: () -> Unit,
    originLabel: String = "Inicio: Mi GPS",
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onPasteLinkClick)
                .minimumInteractiveComponentSize()
                .testTag("classic_paste_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = AppIcons.ContentPaste,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Pegar ubic.",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onOriginClick)
                .minimumInteractiveComponentSize()
                .testTag("classic_origin_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = AppIcons.GpsFixed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = originLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Shared classic menu row with rounded-square tinted icon, title, subtitle, optional right label, and optional delete icon.
 */
@Composable
fun ClassicMenuRow(
    title: String,
    subtitle: String,
    leadingIcon: ImageVector,
    iconTint: Color,
    iconContainerColor: Color,
    rightLabel: String? = null,
    onClick: () -> Unit,
    onDeleteClick: (() -> Unit)? = null,
    testTagName: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
            .padding(start = 6.dp, end = if (onDeleteClick != null) 0.dp else 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(
                    color = iconContainerColor,
                    shape = RoundedCornerShape(12.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (rightLabel != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = rightLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (onDeleteClick != null) {
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = AppIcons.DeleteOutline,
                    contentDescription = "Eliminar registro local",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

/**
 * Classic sectioned menu matching the user's screenshot:
 * 1) TUS LUGARES GUARDADOS
 * 2) BÚSQUEDAS EN ESTE TELÉFONO
 * 3) HISTORIAL DE RUTAS
 * 4) MUNICIPIOS, PLAYAS Y PUNTOS DE EL SALVADOR (optional)
 * 5) CALENDARIO Y CONTACTOS (at the bottom)
 */
fun LazyListScope.rutaSvClassicMenuSections(
    savedPlaces: List<SavedPlaceEntity>,
    searchedLocations: List<SearchedLocationEntity>,
    routeHistory: List<RouteHistoryEntity>,
    includeGazetteerHighlights: Boolean,
    onOpenSavedPlace: (SavedPlaceEntity) -> Unit,
    onOpenSearchedLocation: ((SearchedLocationEntity) -> Unit)?,
    onDeleteSearchedLocation: ((Int) -> Unit)?,
    onOpenHistoryItem: (RouteHistoryEntity) -> Unit,
    onDeleteHistoryItem: (Int) -> Unit,
    onClearHistory: (() -> Unit)?,
    onSelectGazetteerPlace: ((lat: Double, lon: Double, name: String, type: String, dept: String) -> Unit)?,
    onOpenCalendar: () -> Unit,
    onOpenContacts: () -> Unit,
    keyPrefix: String
) {
    // 1. TUS LUGARES GUARDADOS
    if (savedPlaces.isNotEmpty()) {
        item(key = "${keyPrefix}_saved_header") {
            Text(
                text = "TUS LUGARES GUARDADOS",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
            )
        }
        itemsIndexed(
            items = savedPlaces.take(6),
            key = { _, place -> "${keyPrefix}_saved_${place.id}" }
        ) { _, place ->
            ClassicMenuRow(
                title = place.name,
                subtitle = "${place.category} • ${CoordinateParser.formatCoordinates(place.latitude, place.longitude)}",
                leadingIcon = AppIcons.Bookmark,
                iconTint = MaterialTheme.colorScheme.secondary,
                iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                onClick = { onOpenSavedPlace(place) },
                testTagName = "${keyPrefix}_saved_row_${place.id}"
            )
        }
        item(key = "${keyPrefix}_saved_divider") {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
    }

    // 2. BÚSQUEDAS EN ESTE TELÉFONO
    if (searchedLocations.isNotEmpty() && onOpenSearchedLocation != null) {
        item(key = "${keyPrefix}_searches_header") {
            Text(
                text = "BÚSQUEDAS EN ESTE TELÉFONO",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
            )
        }
        itemsIndexed(
            items = searchedLocations.take(6),
            key = { _, item -> "${keyPrefix}_search_${item.id}" }
        ) { _, item ->
            ClassicMenuRow(
                title = item.name,
                subtitle = listOf(item.category, item.subtitle)
                    .filter { it.isNotBlank() }
                    .joinToString(" • "),
                leadingIcon = AppIcons.History,
                iconTint = MaterialTheme.colorScheme.primary,
                iconContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                onClick = { onOpenSearchedLocation(item) },
                onDeleteClick = onDeleteSearchedLocation?.let { del -> { del(item.id) } },
                testTagName = "${keyPrefix}_search_row_${item.id}"
            )
        }
        item(key = "${keyPrefix}_searches_divider") {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
    }

    // 3. HISTORIAL DE RUTAS
    item(key = "${keyPrefix}_history_header") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "HISTORIAL DE RUTAS",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.secondary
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
        item(key = "${keyPrefix}_history_empty") {
            Text(
                text = "Aún no tienes rutas recientes. Calcula una ruta y aparecerá aquí.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
            )
        }
    } else {
        itemsIndexed(
            items = routeHistory.take(8),
            key = { _, item -> "${keyPrefix}_rh_${item.id}" }
        ) { _, item ->
            val km = String.format(java.util.Locale.US, "%.1f km", item.distanceMeters / 1000.0)
            val originText = item.originLabel.ifBlank { "Mi GPS" }
            val durationText = if (item.durationMillis > 0L) {
                MainViewModel.formatDuration(item.durationMillis)
            } else {
                null
            }
            ClassicMenuRow(
                title = item.destinationLabel,
                subtitle = "Desde $originText • $km",
                leadingIcon = AppIcons.Directions,
                iconTint = MaterialTheme.colorScheme.primary,
                iconContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                rightLabel = durationText,
                onClick = { onOpenHistoryItem(item) },
                onDeleteClick = { onDeleteHistoryItem(item.id) },
                testTagName = "${keyPrefix}_history_row_${item.id}"
            )
        }
    }

    item(key = "${keyPrefix}_history_divider") {
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
            modifier = Modifier.padding(vertical = 8.dp)
        )
    }

    // 4. MUNICIPIOS, PLAYAS Y PUNTOS DE EL SALVADOR (shown in search sheet)
    if (includeGazetteerHighlights && onSelectGazetteerPlace != null) {
        val highlights = ElSalvadorPlaces.search("").take(6)
        item(key = "${keyPrefix}_gazetteer_header") {
            Text(
                text = "MUNICIPIOS, PLAYAS Y PUNTOS DE EL SALVADOR",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
            )
        }
        itemsIndexed(
            items = highlights,
            key = { _, place -> "${keyPrefix}_sv_${place.id}" }
        ) { _, place ->
            ClassicMenuRow(
                title = place.name,
                subtitle = "${place.type} • ${place.department}",
                leadingIcon = Icons.Default.LocationOn,
                iconTint = MaterialTheme.colorScheme.primary,
                iconContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                onClick = {
                    onSelectGazetteerPlace(
                        place.latitude,
                        place.longitude,
                        place.name,
                        place.type,
                        place.department
                    )
                }
            )
        }
        item(key = "${keyPrefix}_gazetteer_divider") {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
    }

    // 5. CALENDARIO Y CONTACTOS (at the bottom, matching user request)
    item(key = "${keyPrefix}_agenda_header") {
        Text(
            text = "CALENDARIO Y CONTACTOS",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
        )
    }
    item(key = "${keyPrefix}_calendar_row") {
        ClassicMenuRow(
            title = "Calendario",
            subtitle = "Ver próximos eventos y lugares",
            leadingIcon = Icons.Default.DateRange,
            iconTint = Color(0xFF7C3AED),
            iconContainerColor = Color(0xFF7C3AED).copy(alpha = 0.14f),
            onClick = onOpenCalendar,
            testTagName = "${keyPrefix}_calendar_button"
        )
    }
    item(key = "${keyPrefix}_contacts_row") {
        ClassicMenuRow(
            title = "Contactos",
            subtitle = "Buscar direcciones de tus contactos",
            leadingIcon = Icons.Default.Person,
            iconTint = Color(0xFFE11D48),
            iconContainerColor = Color(0xFFE11D48).copy(alpha = 0.14f),
            onClick = onOpenContacts,
            testTagName = "${keyPrefix}_contacts_button"
        )
    }
}

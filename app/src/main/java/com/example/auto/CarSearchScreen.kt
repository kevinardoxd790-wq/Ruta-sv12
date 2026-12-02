package com.example.auto

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.Row
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template
import androidx.lifecycle.lifecycleScope
import com.example.data.ElSalvadorPlaces
import com.example.location.OfflineLocationTracker
import com.example.navigation.OfflineNavigationController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private data class CarSearchRowModel(
    val title: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double
)

class CarSearchScreen(
    carContext: CarContext,
    private val controller: OfflineNavigationController
) : Screen(carContext) {

    private var currentQuery: String = ""
    private var isLoading: Boolean = false
    private var results: List<CarSearchRowModel> = defaultSuggestions()
    private var searchJob: Job? = null

    private fun maxListItems(): Int {
        val apiLevel = runCatching { carContext.carAppApiLevel }.getOrDefault(1)
        return if (apiLevel >= 2) {
            runCatching {
                carContext.getCarService(ConstraintManager::class.java)
                    .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
            }.getOrDefault(6).coerceIn(4, 12)
        } else {
            6
        }
    }

    private fun defaultSuggestions(): List<CarSearchRowModel> {
        val gps = controller.uiState.value.gpsPosition
        return ElSalvadorPlaces.all.take(maxListItems()).map { place ->
            val distSuffix = gps?.let {
                val m = OfflineLocationTracker.haversineMeters(
                    it.latitude, it.longitude, place.latitude, place.longitude
                )
                " • ${formatDistanceShort(m)}"
            } ?: ""
            CarSearchRowModel(
                title = place.name,
                subtitle = "${place.department} • ${place.type}$distSuffix",
                latitude = place.latitude,
                longitude = place.longitude
            )
        }
    }

    private fun formatDistanceShort(meters: Double): String {
        return if (meters < 1000.0) {
            "${meters.roundToInt()} m"
        } else {
            val km = (meters / 100.0).roundToInt() / 10.0
            "$km km"
        }
    }

    private fun runSearch(rawQuery: String, immediate: Boolean) {
        currentQuery = rawQuery
        searchJob?.cancel()
        val trimmed = rawQuery.trim()
        if (trimmed.length < 2) {
            isLoading = false
            results = defaultSuggestions()
            invalidate()
            return
        }

        isLoading = true
        invalidate()

        val limit = maxListItems()
        searchJob = lifecycleScope.launch {
            if (!immediate) {
                delay(120L)
            }
            val ftsMatches = controller.searchPlacesOffline(trimmed, maxResults = limit)
            val mapped = if (ftsMatches.isNotEmpty()) {
                ftsMatches.map { match ->
                    val distSuffix = match.distanceMeters?.let { " • ${formatDistanceShort(it)}" } ?: ""
                    CarSearchRowModel(
                        title = match.name,
                        subtitle = "${match.subtitle}$distSuffix",
                        latitude = match.latitude,
                        longitude = match.longitude
                    )
                }
            } else {
                val gps = controller.uiState.value.gpsPosition
                ElSalvadorPlaces.search(trimmed).take(limit).map { place ->
                    val distSuffix = gps?.let {
                        val m = OfflineLocationTracker.haversineMeters(
                            it.latitude, it.longitude, place.latitude, place.longitude
                        )
                        " • ${formatDistanceShort(m)}"
                    } ?: ""
                    CarSearchRowModel(
                        title = place.name,
                        subtitle = "${place.department} • ${place.type}$distSuffix",
                        latitude = place.latitude,
                        longitude = place.longitude
                    )
                }
            }
            results = mapped
            isLoading = false
            invalidate()
        }
    }

    override fun onGetTemplate(): Template {
        val listBuilder = ItemList.Builder()
            .setNoItemsMessage("Sin resultados offline para \"$currentQuery\"")

        val limit = maxListItems()
        for (item in results.take(limit)) {
            listBuilder.addItem(
                Row.Builder()
                    .setTitle(item.title)
                    .addText(item.subtitle)
                    .setOnClickListener {
                        controller.setDestinationPoint(
                            lat = item.latitude,
                            lon = item.longitude,
                            label = item.title,
                            autoRoute = true
                        )
                        screenManager.pop()
                    }
                    .build()
            )
        }

        return SearchTemplate.Builder(object : SearchTemplate.SearchCallback {
            override fun onSearchTextChanged(searchText: String) {
                runSearch(searchText, immediate = false)
            }

            override fun onSearchSubmitted(searchText: String) {
                runSearch(searchText, immediate = true)
            }
        })
            .setHeaderAction(Action.BACK)
            .setSearchHint("Buscar lugar o calle en El Salvador")
            .setShowKeyboardByDefault(true)
            .setLoading(isLoading)
            .setItemList(listBuilder.build())
            .build()
    }
}

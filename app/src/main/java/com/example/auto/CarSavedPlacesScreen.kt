package com.example.auto

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.example.data.ElSalvadorPlaces
import com.example.navigation.OfflineNavigationController
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class CarSavedPlacesScreen(
    carContext: CarContext,
    private val controller: OfflineNavigationController
) : Screen(carContext) {

    private var collectJob: Job? = null

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                collectJob = lifecycleScope.launch {
                    controller.savedPlaces.collect {
                        invalidate()
                    }
                }
            }

            override fun onDestroy(owner: LifecycleOwner) {
                collectJob?.cancel()
                collectJob = null
            }
        })
    }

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

    override fun onGetTemplate(): Template {
        val saved = controller.savedPlaces.value
        val state = controller.uiState.value
        val maxItems = maxListItems()
        val listBuilder = ItemList.Builder()
            .setNoItemsMessage("Aún no tienes lugares guardados.")

        var addedCount = 0

        if (state.gpsPosition == null && state.manualOrigin == null && addedCount < maxItems) {
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("Usar San Salvador como inicio")
                    .addText("Útil mientras el GPS obtiene señal")
                    .setOnClickListener {
                        controller.startSanSalvadorFallbackOriginAndRoute()
                        screenManager.pop()
                    }
                    .build()
            )
            addedCount++
        }

        if (saved.isNotEmpty()) {
            for (place in saved) {
                if (addedCount >= maxItems) break
                val subtitle = place.notes.ifBlank { place.category }
                listBuilder.addItem(
                    Row.Builder()
                        .setTitle(place.name)
                        .addText(subtitle)
                        .setOnClickListener {
                            controller.openSavedPlace(place)
                            screenManager.pop()
                        }
                        .build()
                )
                addedCount++
            }
        } else {
            for (popular in ElSalvadorPlaces.all) {
                if (addedCount >= maxItems) break
                listBuilder.addItem(
                    Row.Builder()
                        .setTitle(popular.name)
                        .addText("${popular.department} • ${popular.type}")
                        .setOnClickListener {
                            controller.setDestinationPoint(
                                lat = popular.latitude,
                                lon = popular.longitude,
                                label = popular.name,
                                autoRoute = true
                            )
                            screenManager.pop()
                        }
                        .build()
                )
                addedCount++
            }
        }

        return ListTemplate.Builder()
            .setHeaderAction(Action.BACK)
            .setTitle("Lugares guardados")
            .setSingleList(listBuilder.build())
            .build()
    }
}

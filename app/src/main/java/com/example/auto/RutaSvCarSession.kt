package com.example.auto

import android.app.Application
import android.content.Intent
import android.content.res.Configuration
import androidx.car.app.AppManager
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.navigation.NavigationManager
import androidx.car.app.navigation.NavigationManagerCallback
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import com.example.navigation.OfflineNavigationController
import org.mapsforge.map.android.graphics.AndroidGraphicFactory

class RutaSvCarSession : Session(), SavedStateRegistryOwner {

    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private lateinit var controller: OfflineNavigationController
    private lateinit var surfaceController: CarMapSurfaceController

    init {
        savedStateRegistryController.performAttach()
        savedStateRegistryController.performRestore(null)

        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                if (::surfaceController.isInitialized) {
                    surfaceController.releaseSurfaceResources()
                }
            }
        })
    }

    override fun onCreateScreen(intent: Intent): Screen {
        (carContext.applicationContext as? Application)?.let { app ->
            if (AndroidGraphicFactory.INSTANCE == null) {
                AndroidGraphicFactory.createInstance(app)
            }
        }
        controller = OfflineNavigationController.getInstance(carContext)
        controller.refreshLocationPermission()
        controller.initializeOfflineData()

        surfaceController = CarMapSurfaceController(
            carContext = carContext,
            controller = controller,
            lifecycleOwner = this,
            savedStateRegistryOwner = this
        )
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(surfaceController)

        carContext.getCarService(NavigationManager::class.java).setNavigationManagerCallback(
            object : NavigationManagerCallback {
                override fun onStopNavigation() {
                    controller.clearRoute()
                }

                override fun onAutoDriveEnabled() {
                    // Real GPS only; never simulate movement.
                }
            }
        )

        handleCarIntent(intent)
        return CarNavigationScreen(carContext, controller, surfaceController)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleCarIntent(intent)
    }

    override fun onCarConfigurationChanged(newConfiguration: Configuration) {
        super.onCarConfigurationChanged(newConfiguration)
        if (::surfaceController.isInitialized) {
            surfaceController.updateDarkMode(carContext.isDarkMode)
        }
    }

    private fun handleCarIntent(intent: Intent) {
        val raw = intent.dataString ?: intent.getStringExtra(Intent.EXTRA_TEXT)
        if (!raw.isNullOrBlank()) {
            controller.onIncomingTextOrUri(raw)
        }
    }
}

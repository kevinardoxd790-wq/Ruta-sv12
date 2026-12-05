package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Keeps the screen reliably awake on Android 15 (both Activity window and any Dialog/BottomSheet
 * windows), re-asserting FLAG_KEEP_SCREEN_ON and View.keepScreenOn on lifecycle resume.
 */
@Composable
fun KeepScreenOnEffect(enabled: Boolean = true) {
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(view, lifecycleOwner, enabled) {
        fun applyKeepAwake(active: Boolean) {
            view.keepScreenOn = active
            val dialogWindow = findDialogWindow(view)
            val activityWindow = findActivity(view.context)?.window
            val targetWindow = dialogWindow ?: activityWindow
            if (targetWindow != null) {
                if (active) {
                    targetWindow.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else if (dialogWindow != null) {
                    dialogWindow.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }

        applyKeepAwake(enabled)

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_RESUME) {
                applyKeepAwake(enabled)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (findDialogWindow(view) != null) {
                applyKeepAwake(false)
            }
        }
    }
}

private fun findDialogWindow(view: View): Window? {
    var parent = view.parent
    while (parent != null) {
        if (parent is DialogWindowProvider) {
            return parent.window
        }
        parent = parent.parent
    }
    return null
}

private tailrec fun findActivity(context: Context): Activity? = when (context) {
    is Activity -> context
    is ContextWrapper -> findActivity(context.baseContext)
    else -> null
}

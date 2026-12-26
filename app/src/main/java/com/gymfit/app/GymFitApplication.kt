package com.gymfit.app

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.gymfit.app.core.Notifications
import kotlinx.coroutines.launch

class GymFitApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Parse the bundled exercise, animation and body-map data off the main thread.
        container.appScope.launch {
            container.catalog.all
            container.animations.get("")
            container.bodyMap.map
        }
        Notifications.createChannels(this)
        container.updater.scheduleBackgroundChecks()
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                container.updater.onAppForeground()
                container.appScope.launch { container.steps.refresh() }
                container.appScope.launch { container.drive.onAppForeground() }
            }

            override fun onStop(owner: LifecycleOwner) {
                container.updater.onAppBackground()
                container.appScope.launch { container.drive.onAppBackground() }
            }
        })
    }
}

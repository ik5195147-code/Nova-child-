package com.novaguard.child

import android.app.Application
import android.content.Context
import com.novaguard.child.data.local.ChildPrefs
import com.novaguard.child.data.remote.ChildBackend
import com.novaguard.child.data.usage.ExemptPackages
import com.novaguard.child.data.usage.UsageTracker
import com.novaguard.child.sync.SyncManager
import com.novaguard.child.util.Notifier

/** Manual dependency container shared by the activities and services. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val prefs = ChildPrefs(appContext)
    val backend = ChildBackend(appContext)
    val notifier = Notifier(appContext)
    val exempt = ExemptPackages(appContext)
    val usage = UsageTracker(appContext, exempt)
    val syncManager = SyncManager(appContext, prefs, backend, usage, notifier, exempt)
}

class NovaChildApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // If this phone is already paired, resume syncing as soon as the process starts.
        container.syncManager.start()
    }
}

package com.novaguard.child.sync

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.novaguard.child.NovaChildApp
import com.novaguard.child.util.Notifier

/**
 * Keeps the app alive so status and limits stay in sync. Android requires a visible
 * notification for this, so the child can always see that NOVA GUARD is running.
 */
class SyncForegroundService : Service() {

    override fun onCreate() {
        super.onCreate()
        val notification = (application as NovaChildApp).container.notifier.serviceNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                Notifier.SERVICE_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(Notifier.SERVICE_NOTIFICATION_ID, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        (application as NovaChildApp).container.syncManager.start()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        /** Never throws: Android may refuse to start a foreground service from the background. */
        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, SyncForegroundService::class.java))
            } catch (e: Exception) {
                // The app still syncs while its process is alive.
            }
        }
    }
}

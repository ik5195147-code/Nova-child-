package com.novaguard.child.util

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.novaguard.child.R

/** Notifications shown on the child phone. The running-service notification is always visible. */
class Notifier(context: Context) {

    private val appContext = context.applicationContext

    init {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = appContext.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_SERVICE, "NOVA GUARD is active", NotificationManager.IMPORTANCE_LOW)
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ALERTS, "Time limit alerts", NotificationManager.IMPORTANCE_HIGH)
            )
        }
    }

    fun serviceNotification(): Notification =
        NotificationCompat.Builder(appContext, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_nova)
            .setContentTitle("NOVA GUARD is active")
            .setContentText("Connected to your parent's NOVA GUARD app.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    @SuppressLint("MissingPermission")
    fun alert(id: Int, title: String, text: String) {
        if (!Permissions.hasNotifications(appContext)) return
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_nova)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        NotificationManagerCompat.from(appContext).notify(id, notification)
    }

    companion object {
        const val CHANNEL_SERVICE = "nova_service"
        const val CHANNEL_ALERTS = "nova_alerts"
        const val SERVICE_NOTIFICATION_ID = 1001
    }
}

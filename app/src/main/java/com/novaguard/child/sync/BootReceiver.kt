package com.novaguard.child.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.novaguard.child.NovaChildApp

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val container = (context.applicationContext as NovaChildApp).container
        if (container.prefs.link.value != null) {
            SyncForegroundService.start(context)
        }
    }
}

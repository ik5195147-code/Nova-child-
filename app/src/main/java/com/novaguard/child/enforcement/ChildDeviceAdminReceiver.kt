package com.novaguard.child.enforcement

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import com.novaguard.child.NovaChildApp
import com.novaguard.child.domain.model.EventType

/**
 * Makes removing NOVA GUARD Child one step slower: Android requires deactivating admin first,
 * on the standard system screen, before Settings lets the app be uninstalled. It never hides the
 * app, never blocks that system screen, and the child can turn it off at any time like any other
 * permission; this only tells the parent honestly when that happens.
 */
class ChildDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        val container = (context.applicationContext as NovaChildApp).container
        val link = container.prefs.link.value ?: return
        container.backend.postEvent(
            link.sessionId, EventType.PERMISSION_REVOKED, "Protection turned off",
            "Uninstall protection was turned off on ${link.deviceName}."
        )
    }
}

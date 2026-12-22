package com.novaguard.child.util

import android.Manifest
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.app.admin.DevicePolicyManager
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.novaguard.child.enforcement.ChildDeviceAdminReceiver
import com.novaguard.child.enforcement.EnforcementService

data class PermissionState(
    val usageAccess: Boolean = false,
    val accessibility: Boolean = false,
    val notifications: Boolean = true,
    val batteryUnrestricted: Boolean = false,
    val location: Boolean = false,
    val deviceAdmin: Boolean = false
) {
    /** Both are needed for time limits to work. */
    val enforcementReady: Boolean get() = usageAccess && accessibility
}

object Permissions {

    fun read(context: Context): PermissionState = PermissionState(
        usageAccess = hasUsageAccess(context),
        accessibility = isAccessibilityEnabled(context),
        notifications = hasNotifications(context),
        batteryUnrestricted = isBatteryUnrestricted(context),
        location = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED,
        deviceAdmin = isDeviceAdminActive(context)
    )

    fun isDeviceAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
        val admin = ComponentName(context, ChildDeviceAdminReceiver::class.java)
        return dpm.isAdminActive(admin)
    }

    /** Android's own "Activate device administrator?" screen. The child can decline it. */
    fun deviceAdminIntent(context: Context): Intent {
        val admin = ComponentName(context, ChildDeviceAdminReceiver::class.java)
        return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "This makes uninstalling NOVA GUARD Child require turning this off first. " +
                    "Your parent is told if you turn it off."
            )
    }

    @Suppress("DEPRECATION")
    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = ops.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val mine = ComponentName(context, EnforcementService::class.java).flattenToString()
        val mineShort = ComponentName(context, EnforcementService::class.java).flattenToShortString()
        return enabled.split(':').any { it.equals(mine, true) || it.equals(mineShort, true) }
    }

    fun hasNotifications(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

    fun isBatteryUnrestricted(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun openUsageAccessSettings(context: Context) = open(context, Settings.ACTION_USAGE_ACCESS_SETTINGS)
    fun openAccessibilitySettings(context: Context) = open(context, Settings.ACTION_ACCESSIBILITY_SETTINGS)
    fun openBatterySettings(context: Context) =
        open(context, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

    private fun open(context: Context, action: String) {
        try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

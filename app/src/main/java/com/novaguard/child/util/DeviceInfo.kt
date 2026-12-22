package com.novaguard.child.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.novaguard.child.domain.model.DeviceReport

/** Reads the few facts the parent is allowed to see: battery, charging and Wi-Fi name. */
object DeviceInfo {

    fun defaultDeviceName(): String {
        val maker = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        val model = Build.MODEL.orEmpty()
        return if (model.startsWith(maker, ignoreCase = true)) model else "$maker $model".trim()
    }

    fun collect(context: Context, deviceName: String): DeviceReport {
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        var percent: Int? = null
        var charging: Boolean? = null
        if (battery != null) {
            val level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) percent = (level * 100) / scale
            charging = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        }
        return DeviceReport(
            deviceName = deviceName,
            batteryPercent = percent,
            charging = charging,
            wifiName = wifiName(context),
            timestampMillis = System.currentTimeMillis()
        )
    }

    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    @Suppress("DEPRECATION")
    private fun wifiName(context: Context): String? {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return null
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return null
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return null
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return null
        val rawSsid: String? = try {
            wm.connectionInfo?.ssid
        } catch (e: SecurityException) {
            null
        }
        val ssid = rawSsid ?: return null
        val cleaned = ssid.trim('"')
        return if (cleaned.isBlank() || cleaned == "<unknown ssid>") null else cleaned
    }
}

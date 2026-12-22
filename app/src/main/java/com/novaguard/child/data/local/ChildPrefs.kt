package com.novaguard.child.data.local

import android.content.Context
import com.novaguard.child.domain.model.AppLimitSettings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ChildLink(val sessionId: String, val deviceName: String, val pairedAtMillis: Long)

/** Small local store (SharedPreferences) for the pairing link, the latest limits and event bookkeeping. */
class ChildPrefs(context: Context) {

    private val sp = context.applicationContext.getSharedPreferences("nova_child", Context.MODE_PRIVATE)

    private val _link = MutableStateFlow(readLink())
    val link: StateFlow<ChildLink?> = _link.asStateFlow()

    private val _limits = MutableStateFlow(readLimits())
    val limits: StateFlow<AppLimitSettings> = _limits.asStateFlow()

    private fun readLink(): ChildLink? {
        val sid = sp.getString(KEY_SESSION, null) ?: return null
        return ChildLink(
            sessionId = sid,
            deviceName = sp.getString(KEY_DEVICE_NAME, "") ?: "",
            pairedAtMillis = sp.getLong(KEY_PAIRED_AT, 0L)
        )
    }

    private fun readLimits(): AppLimitSettings {
        val json = sp.getString(KEY_LIMITS, null) ?: return AppLimitSettings()
        return AppLimitsJsonCodec.decode(json)
    }

    fun saveLink(link: ChildLink) {
        sp.edit()
            .putString(KEY_SESSION, link.sessionId)
            .putString(KEY_DEVICE_NAME, link.deviceName)
            .putLong(KEY_PAIRED_AT, link.pairedAtMillis)
            .remove(KEY_LIMITS)
            .putLong(KEY_LIMITS_UPDATED_AT, 0L)
            .remove(KEY_SENT_DAY)
            .remove(KEY_SENT_KEYS)
            .apply()
        _limits.value = AppLimitSettings()
        _link.value = link
    }

    fun clearLink() {
        sp.edit().clear().apply()
        _limits.value = AppLimitSettings()
        _link.value = null
    }

    val limitsUpdatedAt: Long get() = sp.getLong(KEY_LIMITS_UPDATED_AT, 0L)

    fun saveLimits(json: String, updatedAt: Long) {
        sp.edit().putString(KEY_LIMITS, json).putLong(KEY_LIMITS_UPDATED_AT, updatedAt).apply()
        _limits.value = AppLimitsJsonCodec.decode(json)
    }

    /** Returns true the first time [key] is marked today, false afterwards. Resets every day. */
    @Synchronized
    fun markSentToday(key: String): Boolean {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        var keys = sp.getStringSet(KEY_SENT_KEYS, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (sp.getString(KEY_SENT_DAY, null) != today) {
            keys = mutableSetOf()
            sp.edit().putString(KEY_SENT_DAY, today).apply()
        }
        if (!keys.add(key)) return false
        sp.edit().putStringSet(KEY_SENT_KEYS, keys).apply()
        return true
    }

    var batteryAlertActive: Boolean
        get() = sp.getBoolean(KEY_BATTERY_ALERT, false)
        set(value) = sp.edit().putBoolean(KEY_BATTERY_ALERT, value).apply()

    var lastExtensionRequestMillis: Long
        get() = sp.getLong(KEY_LAST_EXTENSION, 0L)
        set(value) = sp.edit().putLong(KEY_LAST_EXTENSION, value).apply()

    private companion object {
        const val KEY_SESSION = "session_id"
        const val KEY_DEVICE_NAME = "device_name"
        const val KEY_PAIRED_AT = "paired_at"
        const val KEY_LIMITS = "limits_json"
        const val KEY_LIMITS_UPDATED_AT = "limits_updated_at"
        const val KEY_SENT_DAY = "sent_day"
        const val KEY_SENT_KEYS = "sent_keys"
        const val KEY_BATTERY_ALERT = "battery_alert_active"
        const val KEY_LAST_EXTENSION = "last_extension_request"
    }
}

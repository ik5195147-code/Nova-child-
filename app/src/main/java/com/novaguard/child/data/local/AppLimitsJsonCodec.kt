package com.novaguard.child.data.local

import com.novaguard.child.domain.model.AppLimit
import com.novaguard.child.domain.model.AppLimitSettings
import com.novaguard.child.domain.model.CustomSchedule
import com.novaguard.child.domain.model.ModeSchedule
import com.novaguard.child.domain.model.TimeWindow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Serialises [AppLimitSettings] to and from JSON. Corrupt data falls back to defaults. */
object AppLimitsJsonCodec {

    fun encode(settings: AppLimitSettings): String {
        val root = JSONObject()
        root.put("masterEnabled", settings.masterEnabled)
        root.put("deviceDailyLimitMinutes", settings.deviceDailyLimitMinutes ?: JSONObject.NULL)

        val apps = JSONArray()
        settings.appLimits.forEach { app ->
            val o = JSONObject()
            o.put("id", app.id)
            o.put("label", app.appLabel)
            o.put("package", app.packageName)
            o.put("minutes", app.dailyLimitMinutes)
            o.put("enabled", app.enabled)
            apps.put(o)
        }
        root.put("appLimits", apps)

        root.put("studyMode", modeToJson(settings.studyMode))
        root.put("sleepMode", modeToJson(settings.sleepMode))

        val schedules = JSONArray()
        settings.customSchedules.forEach { s ->
            val o = JSONObject()
            o.put("id", s.id)
            o.put("name", s.name)
            o.put("days", JSONArray(s.days.sorted()))
            o.put("start", s.window.startMinuteOfDay)
            o.put("end", s.window.endMinuteOfDay)
            o.put("enabled", s.enabled)
            schedules.put(o)
        }
        root.put("schedules", schedules)
        return root.toString()
    }

    fun decode(json: String): AppLimitSettings {
        val defaults = AppLimitSettings()
        return try {
            val root = JSONObject(json)

            val apps = mutableListOf<AppLimit>()
            val appArray = root.optJSONArray("appLimits") ?: JSONArray()
            for (i in 0 until appArray.length()) {
                val o = appArray.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val pkg = o.optString("package")
                if (id.isBlank() || pkg.isBlank()) continue
                apps += AppLimit(
                    id = id,
                    appLabel = o.optString("label", pkg),
                    packageName = pkg,
                    dailyLimitMinutes = o.optInt("minutes", 60),
                    enabled = o.optBoolean("enabled", true)
                )
            }

            val schedules = mutableListOf<CustomSchedule>()
            val scheduleArray = root.optJSONArray("schedules") ?: JSONArray()
            for (i in 0 until scheduleArray.length()) {
                val o = scheduleArray.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isBlank()) continue
                val dayArray = o.optJSONArray("days") ?: JSONArray()
                val days = mutableSetOf<Int>()
                for (d in 0 until dayArray.length()) {
                    val day = dayArray.optInt(d, 0)
                    if (day in 1..7) days += day
                }
                schedules += CustomSchedule(
                    id = id,
                    name = o.optString("name", "Schedule"),
                    days = days,
                    window = TimeWindow(o.optInt("start", 0), o.optInt("end", 0)),
                    enabled = o.optBoolean("enabled", true)
                )
            }

            AppLimitSettings(
                masterEnabled = root.optBoolean("masterEnabled", false),
                deviceDailyLimitMinutes =
                    if (root.isNull("deviceDailyLimitMinutes")) null
                    else root.optInt("deviceDailyLimitMinutes"),
                appLimits = apps,
                studyMode = modeFromJson(root.optJSONObject("studyMode"), defaults.studyMode),
                sleepMode = modeFromJson(root.optJSONObject("sleepMode"), defaults.sleepMode),
                customSchedules = schedules
            )
        } catch (e: JSONException) {
            defaults
        }
    }

    private fun modeToJson(mode: ModeSchedule): JSONObject {
        val o = JSONObject()
        o.put("enabled", mode.enabled)
        o.put("start", mode.window.startMinuteOfDay)
        o.put("end", mode.window.endMinuteOfDay)
        return o
    }

    private fun modeFromJson(o: JSONObject?, fallback: ModeSchedule): ModeSchedule {
        if (o == null) return fallback
        return ModeSchedule(
            enabled = o.optBoolean("enabled", fallback.enabled),
            window = TimeWindow(
                o.optInt("start", fallback.window.startMinuteOfDay),
                o.optInt("end", fallback.window.endMinuteOfDay)
            )
        )
    }
}

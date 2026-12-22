package com.novaguard.child.domain.enforcement

import com.novaguard.child.domain.model.AppLimitSettings
import com.novaguard.child.domain.model.CustomSchedule

/** Foreground time used today, in milliseconds. */
data class UsageSnapshot(
    val perAppMillis: Map<String, Long> = emptyMap(),
    val deviceMillis: Long = 0L
)

enum class BlockReason { SLEEP_MODE, STUDY_MODE, SCHEDULE, APP_LIMIT, DEVICE_LIMIT }

sealed interface BlockDecision {
    data object Allowed : BlockDecision
    data class Blocked(val reason: BlockReason, val message: String) : BlockDecision
}

/** A limit that is about to run out. */
data class LimitWarning(val key: String, val label: String, val remainingMinutes: Int)

/** A limit that has been reached. */
data class LimitReached(val key: String, val label: String, val isDevice: Boolean)

/**
 * Pure decision logic: given the parent's settings, the current time and today's usage, should the
 * app in front be blocked? No Android classes are used here, so it is unit tested.
 */
object LimitEvaluator {

    private const val MILLIS_PER_MINUTE = 60_000L

    /**
     * @param isoDay 1 = Monday ... 7 = Sunday
     * @param isExempt true for the child app itself, launcher, phone, keyboard and system UI
     */
    fun evaluate(
        settings: AppLimitSettings,
        packageName: String,
        minuteOfDay: Int,
        isoDay: Int,
        usage: UsageSnapshot,
        isExempt: Boolean
    ): BlockDecision {
        if (!settings.masterEnabled || isExempt) return BlockDecision.Allowed

        if (settings.sleepMode.enabled && settings.sleepMode.window.contains(minuteOfDay)) {
            return BlockDecision.Blocked(BlockReason.SLEEP_MODE, "Sleep mode is on. Time to rest.")
        }
        if (settings.studyMode.enabled && settings.studyMode.window.contains(minuteOfDay)) {
            return BlockDecision.Blocked(BlockReason.STUDY_MODE, "Study mode is on. Focus time.")
        }
        settings.customSchedules.firstOrNull { isScheduleActive(it, minuteOfDay, isoDay) }?.let {
            return BlockDecision.Blocked(BlockReason.SCHEDULE, "\"${it.name}\" is active right now.")
        }

        val appLimit = settings.appLimits.firstOrNull { it.enabled && it.packageName == packageName }
        if (appLimit != null) {
            val used = usage.perAppMillis[packageName] ?: 0L
            if (used >= appLimit.dailyLimitMinutes * MILLIS_PER_MINUTE) {
                return BlockDecision.Blocked(
                    BlockReason.APP_LIMIT,
                    "Today's limit for ${appLimit.appLabel} (${appLimit.dailyLimitMinutes} min) is used up."
                )
            }
        }

        val deviceLimit = settings.deviceDailyLimitMinutes
        if (deviceLimit != null && usage.deviceMillis >= deviceLimit * MILLIS_PER_MINUTE) {
            return BlockDecision.Blocked(
                BlockReason.DEVICE_LIMIT,
                "Today's phone time limit ($deviceLimit min) is used up."
            )
        }
        return BlockDecision.Allowed
    }

    /** True if [schedule] blocks at this moment. A window that crosses midnight spills into the next day. */
    fun isScheduleActive(schedule: CustomSchedule, minuteOfDay: Int, isoDay: Int): Boolean {
        if (!schedule.enabled) return false
        val w = schedule.window
        if (w.startMinuteOfDay == w.endMinuteOfDay) return false
        val previousDay = if (isoDay == 1) 7 else isoDay - 1
        return if (!w.crossesMidnight) {
            isoDay in schedule.days && w.contains(minuteOfDay)
        } else {
            (isoDay in schedule.days && minuteOfDay >= w.startMinuteOfDay) ||
                (previousDay in schedule.days && minuteOfDay < w.endMinuteOfDay)
        }
    }

    /** Limits with [thresholdMinutes] or less left (but not yet reached). */
    fun warnings(
        settings: AppLimitSettings,
        usage: UsageSnapshot,
        thresholdMinutes: Int = 5
    ): List<LimitWarning> {
        if (!settings.masterEnabled) return emptyList()
        val result = mutableListOf<LimitWarning>()
        settings.appLimits.filter { it.enabled }.forEach { app ->
            val left = app.dailyLimitMinutes * MILLIS_PER_MINUTE - (usage.perAppMillis[app.packageName] ?: 0L)
            if (left > 0 && left <= thresholdMinutes * MILLIS_PER_MINUTE) {
                result += LimitWarning("app:${app.packageName}", app.appLabel, ceilMinutes(left))
            }
        }
        settings.deviceDailyLimitMinutes?.let { limit ->
            val left = limit * MILLIS_PER_MINUTE - usage.deviceMillis
            if (left > 0 && left <= thresholdMinutes * MILLIS_PER_MINUTE) {
                result += LimitWarning("device", "Phone time", ceilMinutes(left))
            }
        }
        return result
    }

    /** Limits that have been reached today. */
    fun reached(settings: AppLimitSettings, usage: UsageSnapshot): List<LimitReached> {
        if (!settings.masterEnabled) return emptyList()
        val result = mutableListOf<LimitReached>()
        settings.appLimits.filter { it.enabled }.forEach { app ->
            if ((usage.perAppMillis[app.packageName] ?: 0L) >= app.dailyLimitMinutes * MILLIS_PER_MINUTE) {
                result += LimitReached("app:${app.packageName}", app.appLabel, false)
            }
        }
        settings.deviceDailyLimitMinutes?.let { limit ->
            if (usage.deviceMillis >= limit * MILLIS_PER_MINUTE) {
                result += LimitReached("device", "Phone time", true)
            }
        }
        return result
    }

    private fun ceilMinutes(millis: Long): Int = ((millis + MILLIS_PER_MINUTE - 1) / MILLIS_PER_MINUTE).toInt()
}

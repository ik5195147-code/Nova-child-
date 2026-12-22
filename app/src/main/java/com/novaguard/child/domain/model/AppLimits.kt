package com.novaguard.child.domain.model

/** A window of the day in minutes since midnight. If [startMinuteOfDay] > [endMinuteOfDay] it spans midnight. */
data class TimeWindow(val startMinuteOfDay: Int, val endMinuteOfDay: Int) {

    val crossesMidnight: Boolean
        get() = startMinuteOfDay > endMinuteOfDay

    /** True if [minuteOfDay] falls inside the window. The start is inclusive, the end is exclusive. */
    fun contains(minuteOfDay: Int): Boolean = when {
        startMinuteOfDay == endMinuteOfDay -> false
        startMinuteOfDay < endMinuteOfDay -> minuteOfDay in startMinuteOfDay until endMinuteOfDay
        else -> minuteOfDay >= startMinuteOfDay || minuteOfDay < endMinuteOfDay
    }
}

data class ModeSchedule(val enabled: Boolean, val window: TimeWindow)

data class AppLimit(
    val id: String,
    val appLabel: String,
    val packageName: String,
    val dailyLimitMinutes: Int,
    val enabled: Boolean
)

/** [days] uses ISO numbering: 1 = Monday ... 7 = Sunday. */
data class CustomSchedule(
    val id: String,
    val name: String,
    val days: Set<Int>,
    val window: TimeWindow,
    val enabled: Boolean
)

data class AppLimitSettings(
    val masterEnabled: Boolean = false,
    /** Overall daily device limit in minutes, or null for no limit. */
    val deviceDailyLimitMinutes: Int? = null,
    val appLimits: List<AppLimit> = emptyList(),
    val studyMode: ModeSchedule = ModeSchedule(false, TimeWindow(16 * 60, 18 * 60)),
    val sleepMode: ModeSchedule = ModeSchedule(false, TimeWindow(22 * 60, 7 * 60)),
    val customSchedules: List<CustomSchedule> = emptyList()
)

sealed interface SyncResult {
    data object Success : SyncResult
    data class Unavailable(val reason: String) : SyncResult
    data class Failure(val message: String) : SyncResult
}

package com.novaguard.child.data.usage

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import com.novaguard.child.domain.enforcement.UsageSnapshot
import com.novaguard.child.util.Permissions
import java.util.Calendar

/**
 * Works out today's foreground time per app from Android's usage events (needs "Usage access").
 * The result is cached for a few seconds because several callers ask often.
 */
class UsageTracker(context: Context, private val exempt: ExemptPackages) {

    private val appContext = context.applicationContext
    private var cached: UsageSnapshot = UsageSnapshot()
    private var cachedAt = 0L

    fun hasAccess(): Boolean = Permissions.hasUsageAccess(appContext)

    @Synchronized
    fun snapshot(nowMillis: Long = System.currentTimeMillis()): UsageSnapshot {
        if (nowMillis - cachedAt < CACHE_MS) return cached
        val result = compute(nowMillis)
        cached = result
        cachedAt = nowMillis
        return result
    }

    private fun compute(now: Long): UsageSnapshot {
        val usm = appContext.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return UsageSnapshot()
        val events: UsageEvents = try {
            usm.queryEvents(startOfDay(now), now)
        } catch (e: SecurityException) {
            return UsageSnapshot()
        }

        val activeClasses = HashMap<String, MutableSet<String>>()
        val startedAt = HashMap<String, Long>()
        val totals = HashMap<String, Long>()

        fun close(pkg: String, at: Long) {
            val start = startedAt.remove(pkg) ?: return
            totals[pkg] = (totals[pkg] ?: 0L) + (at - start).coerceAtLeast(0L)
        }

        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val cls = event.className ?: ""
            when (event.eventType) {
                EVENT_RESUMED -> {
                    val set = activeClasses.getOrPut(pkg) { mutableSetOf() }
                    if (set.isEmpty()) startedAt[pkg] = event.timeStamp
                    set.add(cls)
                }
                EVENT_PAUSED -> {
                    val set = activeClasses[pkg]
                    if (set != null) {
                        set.remove(cls)
                        if (set.isEmpty()) close(pkg, event.timeStamp)
                    }
                }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                    activeClasses.values.forEach { it.clear() }
                    startedAt.keys.toList().forEach { close(it, event.timeStamp) }
                }
            }
        }
        startedAt.keys.toList().forEach { close(it, now) }

        val device = totals.filterKeys { !exempt.isExempt(it) }.values.sum()
        return UsageSnapshot(perAppMillis = totals, deviceMillis = device)
    }

    private fun startOfDay(now: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private companion object {
        const val CACHE_MS = 4_000L

        // MOVE_TO_FOREGROUND / ACTIVITY_RESUMED = 1 and MOVE_TO_BACKGROUND / ACTIVITY_PAUSED = 2.
        // Literals work on every supported Android version.
        const val EVENT_RESUMED = 1
        const val EVENT_PAUSED = 2
    }
}

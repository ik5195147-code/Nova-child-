package com.novaguard.child.sync

import android.content.Context
import com.novaguard.child.data.local.ChildLink
import com.novaguard.child.data.local.ChildPrefs
import com.novaguard.child.data.remote.ChildBackend
import com.novaguard.child.data.usage.ExemptPackages
import com.novaguard.child.data.usage.InstalledAppsReporter
import com.novaguard.child.data.usage.UsageTracker
import com.novaguard.child.domain.enforcement.LimitEvaluator
import com.novaguard.child.domain.enforcement.UsageSnapshot
import com.novaguard.child.domain.model.EventType
import com.novaguard.child.util.DeviceInfo
import com.novaguard.child.util.Notifier
import com.novaguard.child.util.Permissions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Runs while the child phone is paired: sends the device status, receives the parent's limits,
 * and reports events (warnings, limits reached, low battery, extension requests).
 */
class SyncManager(
    private val context: Context,
    private val prefs: ChildPrefs,
    private val backend: ChildBackend,
    private val usage: UsageTracker,
    private val notifier: Notifier,
    private val exempt: ExemptPackages
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    // Null until the first check, so a cold start never reports a "revoked" permission
    // that was simply never granted yet.
    private var lastAccessibilityEnabled: Boolean? = null
    private var lastUsageAccessEnabled: Boolean? = null

    /** Safe to call repeatedly. Does nothing if Firebase is not configured. */
    @Synchronized
    fun start() {
        if (job?.isActive == true || !backend.isConfigured) return
        job = scope.launch {
            prefs.link.collectLatest { link ->
                if (link != null) runLinked(link)
            }
        }
    }

    private suspend fun runLinked(link: ChildLink) = coroutineScope {
        launch { heartbeatLoop(link) }
        launch { limitsLoop(link) }
        launch { monitorLoop(link) }
        launch { appsCatalogLoop(link) }
    }

    /**
     * Sends the list of installable apps (name, icon) so the parent can pick from what is really
     * on this phone, rather than typing a package name. Sent right after pairing, then refreshed
     * occasionally to pick up newly installed or removed apps.
     */
    private suspend fun appsCatalogLoop(link: ChildLink) {
        while (scope.isActive) {
            try {
                val apps = withContext(Dispatchers.Default) {
                    InstalledAppsReporter(context, exempt).collect()
                }
                backend.publishAppsCatalog(link.sessionId, apps)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The next refresh tries again.
            }
            delay(CATALOG_REFRESH_MS)
        }
    }

    private suspend fun heartbeatLoop(link: ChildLink) {
        while (scope.isActive) {
            if (DeviceInfo.isOnline(context)) {
                try {
                    backend.writeDeviceReport(link.sessionId, DeviceInfo.collect(context, link.deviceName))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // The next beat tries again.
                }
            }
            delay(HEARTBEAT_MS)
        }
    }

    private suspend fun limitsLoop(link: ChildLink) {
        while (scope.isActive) {
            try {
                backend.observeLimits(link.sessionId).collect { remote ->
                    if (remote != null && remote.updatedAt != prefs.limitsUpdatedAt) {
                        prefs.saveLimits(remote.json, remote.updatedAt)
                        backend.ackLimits(link.sessionId, remote.updatedAt)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Listener failed (offline, rules). Retry shortly.
            }
            delay(RETRY_MS)
        }
    }

    private suspend fun monitorLoop(link: ChildLink) {
        while (scope.isActive) {
            try {
                checkLimitsAndBattery(link)
                checkTamper(link)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Ignore one failed pass.
            }
            delay(MONITOR_MS)
        }
    }

    /**
     * Tells the parent, honestly and visibly, if a permission the limits depend on is turned off
     * on this phone. This is a transparency feature, not a lock: the child can still turn these
     * off in Settings at any time, and is told so in the consent screen.
     */
    private fun checkTamper(link: ChildLink) {
        val accessibility = Permissions.isAccessibilityEnabled(context)
        val usage = Permissions.hasUsageAccess(context)

        if (lastAccessibilityEnabled == true && !accessibility) {
            backend.postEvent(
                link.sessionId, EventType.PERMISSION_REVOKED, "Time limits turned off",
                "The \"NOVA GUARD time limits\" accessibility permission was turned off on " +
                    "${link.deviceName}. Time limits will not be enforced until it is turned back on."
            )
        }
        if (lastUsageAccessEnabled == true && !usage) {
            backend.postEvent(
                link.sessionId, EventType.PERMISSION_REVOKED, "Usage access turned off",
                "Usage access was turned off on ${link.deviceName}. App and device time will not " +
                    "be counted until it is turned back on."
            )
        }
        lastAccessibilityEnabled = accessibility
        lastUsageAccessEnabled = usage
    }

    private fun checkLimitsAndBattery(link: ChildLink) {
        val settings = prefs.limits.value
        val snapshot = if (usage.hasAccess()) usage.snapshot() else UsageSnapshot()

        LimitEvaluator.reached(settings, snapshot).forEach { reached ->
            if (prefs.markSentToday("reached:${reached.key}")) {
                val text = "${reached.label} reached its daily limit."
                backend.postEvent(link.sessionId, EventType.TIME_LIMIT_REACHED, "Time limit reached", text)
            }
        }
        LimitEvaluator.warnings(settings, snapshot).forEach { warning ->
            if (prefs.markSentToday("warn:${warning.key}")) {
                val text = "${warning.label}: about ${warning.remainingMinutes} min left today."
                backend.postEvent(link.sessionId, EventType.SCREEN_TIME_WARNING, "Time almost up", text)
                notifier.alert(warning.key.hashCode(), "Time almost up", text)
            }
        }

        val report = DeviceInfo.collect(context, link.deviceName)
        val percent = report.batteryPercent
        if (percent != null) {
            val charging = report.charging == true
            if (!charging && percent <= LOW_BATTERY && !prefs.batteryAlertActive) {
                prefs.batteryAlertActive = true
                backend.postEvent(
                    link.sessionId, EventType.BATTERY_ALERT, "Low battery", "Battery is at $percent%."
                )
            } else if ((charging || percent >= LOW_BATTERY_RESET) && prefs.batteryAlertActive) {
                prefs.batteryAlertActive = false
            }
        }
    }

    /** Called when the child taps "Ask for more time". Returns false if asked too recently. */
    fun requestExtension(appLabel: String): Boolean {
        val link = prefs.link.value ?: return false
        val now = System.currentTimeMillis()
        if (now - prefs.lastExtensionRequestMillis < EXTENSION_COOLDOWN_MS) return false
        prefs.lastExtensionRequestMillis = now
        backend.postEvent(
            link.sessionId, EventType.EXTENSION_REQUEST, "More time requested",
            "Your child asked for more time on $appLabel."
        )
        return true
    }

    /** Tells the parent, then forgets the pairing on this phone. */
    suspend fun reportConnected(link: ChildLink) {
        backend.postEvent(
            link.sessionId, EventType.CHILD_CONNECTED, "Child connected",
            "${link.deviceName} is now connected."
        )
    }

    suspend fun unpair() {
        val link = prefs.link.value
        if (link != null) {
            backend.postEventAndWait(
                link.sessionId, EventType.CHILD_DISCONNECTED, "Child disconnected",
                "${link.deviceName} was disconnected from NOVA GUARD."
            )
        }
        prefs.clearLink()
    }

    private companion object {
        const val HEARTBEAT_MS = 20_000L
        const val MONITOR_MS = 10_000L
        const val RETRY_MS = 10_000L
        const val LOW_BATTERY = 15
        const val LOW_BATTERY_RESET = 25
        const val EXTENSION_COOLDOWN_MS = 5 * 60_000L
        const val CATALOG_REFRESH_MS = 6 * 60 * 60_000L
    }
}

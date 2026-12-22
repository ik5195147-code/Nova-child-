package com.novaguard.child.enforcement

import android.accessibilityservice.AccessibilityService
import android.os.PowerManager
import android.view.accessibility.AccessibilityEvent
import com.novaguard.child.NovaChildApp
import com.novaguard.child.domain.enforcement.BlockDecision
import com.novaguard.child.domain.enforcement.LimitEvaluator
import com.novaguard.child.domain.enforcement.UsageSnapshot
import com.novaguard.child.sync.SyncForegroundService
import java.util.Calendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Notices which app is in front and shows a visible "time is up" screen when the parent's rules say
 * it must be blocked. It listens only to window-change events: it cannot read screen content,
 * passwords or messages (see accessibility_service_config.xml).
 */
class EnforcementService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile private var currentPackage: String? = null
    private var lastBlockAt = 0L

    private val container get() = (application as NovaChildApp).container

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (container.prefs.link.value != null) SyncForegroundService.start(this)
        scope.launch {
            while (isActive) {
                delay(CHECK_MS)
                check()
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) {
            // Our own screen (the block screen): nothing to enforce.
            currentPackage = null
            return
        }
        if (container.exempt.isTransientOverlay(pkg)) return
        currentPackage = pkg
        scope.launch { check() }
    }

    private suspend fun check() {
        val pkg = currentPackage ?: return
        if (container.prefs.link.value == null) return
        val power = getSystemService(PowerManager::class.java)
        if (power != null && !power.isInteractive) return
        val settings = container.prefs.limits.value
        if (!settings.masterEnabled) return

        val decision = withContext(Dispatchers.Default) {
            val usage = if (container.usage.hasAccess()) container.usage.snapshot() else UsageSnapshot()
            val cal = Calendar.getInstance()
            val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            val isoDay = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1
            LimitEvaluator.evaluate(
                settings, pkg, minuteOfDay, isoDay, usage, container.exempt.isExempt(pkg)
            )
        }
        if (decision is BlockDecision.Blocked) block(pkg, decision)
    }

    private suspend fun block(pkg: String, decision: BlockDecision.Blocked) {
        val now = System.currentTimeMillis()
        if (now - lastBlockAt < DEBOUNCE_MS) return
        lastBlockAt = now
        currentPackage = null

        val label = container.prefs.limits.value.appLimits
            .firstOrNull { it.packageName == pkg }?.appLabel ?: labelOf(pkg)
        performGlobalAction(GLOBAL_ACTION_HOME)
        delay(200)
        startActivity(BlockActivity.intent(this, label, decision.message))
    }

    private fun labelOf(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val CHECK_MS = 3_000L
        const val DEBOUNCE_MS = 1_500L
    }
}

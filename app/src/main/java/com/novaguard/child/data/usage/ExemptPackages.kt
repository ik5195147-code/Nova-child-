package com.novaguard.child.data.usage

import android.content.Context
import android.content.Intent
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager

/**
 * Apps that are never blocked so the phone stays safe to use: this app, the home screen, phone
 * calls and emergency, the keyboard, system UI and Settings.
 */
class ExemptPackages(context: Context) {

    private val appContext = context.applicationContext

    private val fixed: Set<String> = setOf(
        appContext.packageName,
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.samsung.android.incallui",
        "com.samsung.android.app.telephonyui",
        "com.android.emergency",
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller"
    )

    /** Windows that appear on top of an app (keyboard, system dialogs) and say nothing about the app below. */
    private val overlays: Set<String> = setOf(
        "android",
        "com.android.systemui",
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller"
    )

    @Volatile private var dynamic: Set<String> = emptySet()
    @Volatile private var keyboards: Set<String> = emptySet()
    @Volatile private var refreshedAt = 0L

    fun isExempt(packageName: String): Boolean {
        refreshIfStale()
        return packageName in fixed || packageName in dynamic || packageName in keyboards
    }

    /** True for keyboard and system overlay windows, which must not replace the "current app". */
    fun isTransientOverlay(packageName: String): Boolean {
        refreshIfStale()
        return packageName in overlays || packageName in keyboards
    }

    private fun refreshIfStale() {
        val now = System.currentTimeMillis()
        if (now - refreshedAt < REFRESH_MS) return
        refreshedAt = now
        val found = mutableSetOf<String>()
        try {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            appContext.packageManager.queryIntentActivities(home, 0)
                .forEach { found += it.activityInfo.packageName }
        } catch (e: Exception) {
            // Keep whatever was found before.
        }
        try {
            appContext.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let { found += it }
        } catch (e: Exception) {
            // Missing permission or telephony: the fixed list still covers common dialers.
        }
        dynamic = found
        try {
            val imm = appContext.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            keyboards = imm?.enabledInputMethodList?.map { it.packageName }?.toSet() ?: emptySet()
        } catch (e: Exception) {
            // Keep the previous keyboard list.
        }
    }

    private companion object {
        const val REFRESH_MS = 60_000L
    }
}

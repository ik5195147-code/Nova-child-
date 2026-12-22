package com.novaguard.child.data.usage

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.Base64
import java.io.ByteArrayOutputStream

data class InstalledAppSnapshot(val packageName: String, val label: String, val iconBase64: String)

/**
 * Lists the apps a child could actually open (anything with a launcher icon), with a small icon
 * for the parent to recognise them by. System, keyboard and essential apps (see [ExemptPackages])
 * are left out, since those are never offered as something to block.
 */
class InstalledAppsReporter(private val context: Context, private val exempt: ExemptPackages) {

    fun collect(maxApps: Int = MAX_APPS): List<InstalledAppSnapshot> {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = try {
            pm.queryIntentActivities(launcherIntent, 0)
        } catch (e: Exception) {
            return emptyList()
        }
        val seen = HashSet<String>()
        val result = mutableListOf<InstalledAppSnapshot>()
        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == context.packageName) continue
            if (!seen.add(pkg)) continue
            if (exempt.isExempt(pkg)) continue
            val label = try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) {
                pkg
            }
            val icon = try {
                encodeIcon(pm.getApplicationIcon(pkg))
            } catch (e: Exception) {
                null
            } ?: continue
            result += InstalledAppSnapshot(pkg, label, icon)
            if (result.size >= maxApps) break
        }
        return result.sortedBy { it.label.lowercase() }
    }

    private fun encodeIcon(drawable: Drawable): String {
        val bitmap = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, ICON_SIZE, ICON_SIZE)
        drawable.draw(canvas)
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        bitmap.recycle()
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }

    private companion object {
        const val ICON_SIZE = 96
        const val MAX_APPS = 400
    }
}

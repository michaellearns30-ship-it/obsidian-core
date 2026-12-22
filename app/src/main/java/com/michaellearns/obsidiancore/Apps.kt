package com.michaellearns.obsidiancore

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import com.michaellearns.obsidiancore.core.AppInfo

object Apps {

    /** Installed apps that show in the launcher (one entry per package). */
    fun load(context: Context): List<AppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = try {
            pm.queryIntentActivities(intent, 0)
        } catch (e: Exception) {
            emptyList()
        }
        val seen = LinkedHashMap<String, AppInfo>()
        for (ri in resolved) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (seen.containsKey(pkg)) continue
            val label = try {
                ri.loadLabel(pm).toString().ifBlank { pkg }
            } catch (e: Exception) {
                pkg
            }
            seen[pkg] = AppInfo(label, pkg)
        }
        return seen.values.sortedBy { it.label.lowercase() }
    }

    fun launch(context: Context, pkg: String): Boolean {
        val pm = context.packageManager
        val intent = pm.getLaunchIntentForPackage(pkg) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun icon(context: Context, pkg: String): Drawable? {
        return try {
            context.packageManager.getApplicationIcon(pkg)
        } catch (e: Exception) {
            try {
                context.packageManager.defaultActivityIcon
            } catch (e2: Exception) {
                null
            }
        }
    }
}

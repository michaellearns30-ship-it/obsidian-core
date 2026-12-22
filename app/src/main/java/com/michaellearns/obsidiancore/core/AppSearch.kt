package com.michaellearns.obsidiancore.core

object AppSearch {

    /** Filter installed apps by label or package. Empty query lists apps A to Z. */
    fun filter(apps: List<AppInfo>, query: String, limit: Int = 40): List<AppInfo> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            return apps.sortedBy { it.label.lowercase() }.take(limit)
        }
        return apps
            .filter { it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q) }
            .sortedWith(
                compareBy<AppInfo>({ if (it.label.lowercase().startsWith(q)) 0 else 1 }, { it.label.lowercase() })
            )
            .take(limit)
    }

    /**
     * Find one app for launch_app. Order:
     * exact package id, exact label, label starts with the text (shortest first),
     * label contains the text, package contains the text.
     */
    fun findForLaunch(apps: List<AppInfo>, query: String): AppInfo? {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return null
        return apps.firstOrNull { it.pkg.lowercase() == q }
            ?: apps.firstOrNull { it.label.lowercase() == q }
            ?: apps.filter { it.label.lowercase().startsWith(q) }.minByOrNull { it.label.length }
            ?: apps.filter { it.label.lowercase().contains(q) }.minByOrNull { it.label.length }
            ?: apps.firstOrNull { it.pkg.lowercase().contains(q) }
    }
}

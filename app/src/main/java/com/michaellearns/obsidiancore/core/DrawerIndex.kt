package com.michaellearns.obsidiancore.core

/** Default drawer categories. Mike can assign any app to one of these, or leave it as None. */
enum class AppCategory(val id: String, val label: String) {
    DEV("DEV", "DEV"),
    AI("AI", "AI"),
    AUDIO("AUDIO", "3D & AUDIO"),
    SHOP("SHOP", "SHOP"),
    FAMILY("FAMILY", "FAMILY");

    companion object {
        fun parse(raw: String?): AppCategory? =
            values().firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) }
    }
}

data class DrawerSection(val tag: String, val apps: List<AppInfo>)

/** Pure logic for the app drawer: filter by query and category, then group A to Z. */
object DrawerIndex {

    /**
     * Apps to show for a search query and a category.
     * category null means ALL. Results are A to Z by label, then package id.
     */
    fun visible(
        apps: List<AppInfo>,
        cats: Map<String, AppCategory>,
        query: String,
        category: AppCategory?
    ): List<AppInfo> {
        val q = query.trim().lowercase()
        return apps
            .filter { category == null || cats[it.pkg] == category }
            .filter { q.isEmpty() || it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q) }
            .sortedWith(compareBy<AppInfo>({ it.label.uppercase() }, { it.pkg }))
    }

    /** Section tag for an app label: its first letter A to Z, or "#" for anything else. */
    fun tagFor(label: String): String {
        val c = label.trim().firstOrNull()?.uppercaseChar()
        return if (c != null && c in 'A'..'Z') c.toString() else "#"
    }

    /** Group apps into letter sections in A to Z order, with "#" last. */
    fun sections(apps: List<AppInfo>): List<DrawerSection> {
        val groups = LinkedHashMap<String, MutableList<AppInfo>>()
        for (app in apps) {
            groups.getOrPut(tagFor(app.label)) { ArrayList() }.add(app)
        }
        val keys = groups.keys.sortedWith(compareBy<String>({ if (it == "#") 1 else 0 }, { it }))
        return keys.map { DrawerSection(it, groups[it] ?: emptyList()) }
    }
}

package com.michaellearns.obsidiancore.core

enum class Mode {
    BAY, FORGE, HOME;

    fun next(): Mode {
        val all = values()
        return all[(ordinal + 1) % all.size]
    }

    fun previous(): Mode {
        val all = values()
        return all[(ordinal + all.size - 1) % all.size]
    }

    companion object {
        fun parse(raw: String?): Mode? =
            values().firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
    }
}

enum class ToolPermission {
    ALLOWED, ASK, BLOCKED;

    companion object {
        fun parse(raw: String?): ToolPermission? =
            values().firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
    }
}

data class ToolSpec(
    val id: String,
    val title: String,
    val summary: String,
    val args: String,
    val defaultPermission: ToolPermission
)

data class AppInfo(val label: String, val pkg: String)

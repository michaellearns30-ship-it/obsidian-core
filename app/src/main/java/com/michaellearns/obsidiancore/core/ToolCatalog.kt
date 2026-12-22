package com.michaellearns.obsidiancore.core

/**
 * The full list of MCP tools for v1. Each one has its own permission switch.
 * read_notes is the companion of write_note (item 5 in the spec).
 */
object ToolCatalog {

    val tools: List<ToolSpec> = listOf(
        ToolSpec(
            id = "launcher_status",
            title = "Launcher status",
            summary = "Report the current mode, battery %, charging state, time, date and each tool's setting.",
            args = "none",
            defaultPermission = ToolPermission.ALLOWED
        ),
        ToolSpec(
            id = "set_mode",
            title = "Switch mode",
            summary = "Switch the launcher to BAY, FORGE or HOME.",
            args = "mode: BAY | FORGE | HOME",
            defaultPermission = ToolPermission.ASK
        ),
        ToolSpec(
            id = "launch_app",
            title = "Open an app",
            summary = "Open an installed app by name or package id. Says so if the app is not found.",
            args = "name: app name or package id",
            defaultPermission = ToolPermission.ASK
        ),
        ToolSpec(
            id = "open_url",
            title = "Open a web link",
            summary = "Open an http or https link in the default browser.",
            args = "url: http or https link",
            defaultPermission = ToolPermission.ASK
        ),
        ToolSpec(
            id = "write_note",
            title = "Save a note",
            summary = "Save a short text note in the launcher's notes list.",
            args = "text: note text",
            defaultPermission = ToolPermission.ASK
        ),
        ToolSpec(
            id = "read_notes",
            title = "Read notes",
            summary = "List the notes saved in the launcher.",
            args = "none",
            defaultPermission = ToolPermission.ALLOWED
        )
    )

    fun find(id: String?): ToolSpec? = tools.firstOrNull { it.id == id }

    fun defaultPermissions(): Map<String, ToolPermission> =
        tools.associate { it.id to it.defaultPermission }
}

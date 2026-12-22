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
            title = "Set mode",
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
            title = "Open a link",
            summary = "Open an http or https link in the default browser.",
            args = "url: http or https link",
            defaultPermission = ToolPermission.ASK
        ),
        ToolSpec(
            id = "write_note",
            title = "Write a note",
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
        ),
        ToolSpec(
            id = "bh_tap",
            title = "Tap a point",
            summary = "Tap the screen at x, y in pixels through Buffy Hands.",
            args = "x: number, y: number",
            defaultPermission = ToolPermission.ASK
        ),
        ToolSpec(
            id = "bh_swipe",
            title = "Swipe the screen",
            summary = "Swipe from one point to another through Buffy Hands.",
            args = "x1, y1, x2, y2, ms optional",
            defaultPermission = ToolPermission.ASK
        ),
        ToolSpec(
            id = "bh_type",
            title = "Type text",
            summary = "Put text into the focused text field through Buffy Hands. Says so if the field refuses.",
            args = "text: text to type",
            defaultPermission = ToolPermission.ASK
        ),
        ToolSpec(
            id = "bh_key",
            title = "Press a key",
            summary = "Send BACK, HOME, ENTER, DELETE or RECENTS through Buffy Hands.",
            args = "key: BACK | HOME | ENTER | DELETE | RECENTS",
            defaultPermission = ToolPermission.ASK
        ),
        ToolSpec(
            id = "bh_pointer",
            title = "Show the pointer",
            summary = "Draw or hide the small pointer ring at x, y through Buffy Hands.",
            args = "x, y optional, show: true | false",
            defaultPermission = ToolPermission.ASK
        ),
        ToolSpec(
            id = "bh_screen",
            title = "Read the screen",
            summary = "Report the screen size in pixels and the foreground app package.",
            args = "none",
            defaultPermission = ToolPermission.ALLOWED
        ),
        ToolSpec(
            id = "bh_box_show",
            title = "Show Buffy box",
            summary = "Show the Buffy box: a small floating text box over the current app with Send and Close. It never takes focus and never opens the keyboard. The result repeats the exact text so Buffy can confirm it.",
            args = "text: text to show, place: top | bottom optional (default bottom), timeout: seconds optional (10 to 180, default 90)",
            defaultPermission = ToolPermission.ASK
        ),
        ToolSpec(
            id = "bh_box_send",
            title = "Send from Buffy box",
            summary = "Put the text shown in the Buffy box into the focused text field of the app under it, without opening the keyboard. Says so and types nothing if no field is focused or the field is in the launcher.",
            args = "none",
            defaultPermission = ToolPermission.ASK
        ),
        ToolSpec(
            id = "bh_box_tap",
            title = "Tap to focus",
            summary = "Tap a point while the Buffy box is up, to focus a text field in the app under it. Separate call from bh_box_send. The tap point must not be under the box.",
            args = "x: number, y: number",
            defaultPermission = ToolPermission.ASK
        )
    )

    fun find(id: String?): ToolSpec? = tools.firstOrNull { it.id == id }

    fun defaultPermissions(): Map<String, ToolPermission> =
        tools.associate { it.id to it.defaultPermission }
}

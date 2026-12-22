package com.michaellearns.obsidiancore.core

/**
 * Pure logic for the floating MCP dot (v0.4.0).
 *
 * The dot and the vault "MCP link" switch share one stored value: the
 * Prefs boolean under KEY ("mcp_link"). There is no separate dot setting.
 */
object McpDot {
    const val LINK_KEY = "mcp_link"
    const val ENABLED_KEY = "dot_enabled"
    const val X_KEY = "dot_x"
    const val Y_KEY = "dot_y"
    const val SIZE_DP = 48

    /** Short tap flips the link: on becomes off, off becomes on. */
    fun toggled(linkOn: Boolean): Boolean = !linkOn

    /** Short label shown on the dot. */
    fun label(linkOn: Boolean): String = if (linkOn) "MCP ON" else "MCP OFF"

    /** Green dot means connected (the MCP link is on). Gray means not. */
    fun isConnected(linkOn: Boolean): Boolean = linkOn

    /**
     * Flip the link through the given read/write pair and return the new value.
     * The dot and the vault both go through the same Prefs key (LINK_KEY).
     */
    fun toggleLink(read: () -> Boolean, write: (Boolean) -> Unit): Boolean {
        val next = toggled(read())
        write(next)
        return next
    }

    /** Keep the dot fully on screen with a small margin. */
    fun clamp(x: Int, y: Int, screenW: Int, screenH: Int, size: Int, margin: Int): Pair<Int, Int> {
        val maxX = (screenW - size - margin).coerceAtLeast(margin)
        val maxY = (screenH - size - margin).coerceAtLeast(margin)
        return Pair(x.coerceIn(margin, maxX), y.coerceIn(margin, maxY))
    }
}

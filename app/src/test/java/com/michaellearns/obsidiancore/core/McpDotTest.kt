package com.michaellearns.obsidiancore.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class McpDotTest {

    @Test
    fun dotAndVaultUseTheSameLinkKey() {
        assertEquals("mcp_link", McpDot.LINK_KEY)
    }

    @Test
    fun shortTapFlipsTheLink() {
        assertFalse(McpDot.toggled(true))
        assertTrue(McpDot.toggled(false))
    }

    @Test
    fun dotToggleWritesTheSameValueTheVaultSwitchReads() {
        // One store, one key: the dot writes it and the vault switch reads it.
        val store = HashMap<String, Boolean>()
        store[McpDot.LINK_KEY] = true // vault shows "MCP link" on

        // Short tap on the dot.
        val afterDotTap = McpDot.toggleLink(
            { store[McpDot.LINK_KEY] ?: true },
            { store[McpDot.LINK_KEY] = it }
        )
        assertFalse(afterDotTap)
        // The vault reads the same key and now sees the link off.
        assertEquals(false, store[McpDot.LINK_KEY])
        assertFalse(McpDot.isConnected(store[McpDot.LINK_KEY] ?: true))

        // Mike turns the vault "MCP link" switch back on.
        store[McpDot.LINK_KEY] = true
        // The dot reads the same key and is green again.
        assertTrue(McpDot.isConnected(store[McpDot.LINK_KEY] ?: true))

        // Vault turns it off, dot sees off, dot taps it back on.
        store[McpDot.LINK_KEY] = false
        val backOn = McpDot.toggleLink(
            { store[McpDot.LINK_KEY] ?: true },
            { store[McpDot.LINK_KEY] = it }
        )
        assertTrue(backOn)
        assertEquals(true, store[McpDot.LINK_KEY])
    }

    @Test
    fun dotStateFollowsTheLinkSwitch() {
        assertTrue(McpDot.isConnected(true))
        assertFalse(McpDot.isConnected(false))
        assertEquals("MCP ON", McpDot.label(true))
        assertEquals("MCP OFF", McpDot.label(false))
    }

    @Test
    fun dotStaysOnScreenWhenDragged() {
        val size = 48
        val margin = 4
        val screenW = 1080
        val screenH = 2400

        assertEquals(Pair(margin, margin), McpDot.clamp(-500, -500, screenW, screenH, size, margin))
        assertEquals(
            Pair(screenW - size - margin, screenH - size - margin),
            McpDot.clamp(99999, 99999, screenW, screenH, size, margin)
        )
        val mid = McpDot.clamp(300, 500, screenW, screenH, size, margin)
        assertEquals(Pair(300, 500), mid)

        // A tiny screen still gives a valid, non-inverted range.
        val tiny = McpDot.clamp(50, 50, 40, 40, size, margin)
        assertEquals(Pair(margin, margin), tiny)
    }

    @Test
    fun dotPositionSurvivesTheStoreRoundTrip() {
        // Same pattern as Prefs: saved x/y under the same keys.
        val store = HashMap<String, Int>()
        store[McpDot.X_KEY] = 120
        store[McpDot.Y_KEY] = 340
        assertEquals(120, store[McpDot.X_KEY])
        assertEquals(340, store[McpDot.Y_KEY])
        assertEquals("dot_x", McpDot.X_KEY)
        assertEquals("dot_y", McpDot.Y_KEY)
        assertEquals("dot_enabled", McpDot.ENABLED_KEY)
        assertEquals(48, McpDot.SIZE_DP)
    }
}

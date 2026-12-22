package com.michaellearns.obsidiancore.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class McpPollTest {

    private val now = 1_800_000_000_000L

    private fun state(
        masterOn: Boolean = true,
        linkOn: Boolean = true,
        toolAllowed: Boolean = true,
        toolPausedUntil: Long = 0L,
        allPausedUntil: Long = 0L,
        permission: ToolPermission? = ToolPermission.ALLOWED,
        tokenOk: Boolean = true
    ) = McpPoll.vaultState(
        masterOn = masterOn,
        linkOn = linkOn,
        toolAllowed = toolAllowed,
        toolPausedUntil = toolPausedUntil,
        allPausedUntil = allPausedUntil,
        permission = permission,
        tokenOk = tokenOk
    )

    @Test
    fun backgroundServiceRunsOnlyWhenMasterLinkAndBackgroundAreOn() {
        assertTrue(McpPoll.shouldRun(masterOn = true, linkOn = true, backgroundOn = true))
        assertFalse(McpPoll.shouldRun(masterOn = false, linkOn = true, backgroundOn = true))
        assertFalse(McpPoll.shouldRun(masterOn = true, linkOn = false, backgroundOn = true))
        assertFalse(McpPoll.shouldRun(masterOn = true, linkOn = true, backgroundOn = false))
        assertFalse(McpPoll.shouldRun(masterOn = false, linkOn = false, backgroundOn = false))
    }

    @Test
    fun backgroundServiceStopsWhenMasterTurnsOff() {
        assertFalse(McpPoll.shouldRun(masterOn = false, linkOn = true, backgroundOn = true))
    }

    @Test
    fun backgroundServiceStopsWhenLinkTurnsOff() {
        assertFalse(McpPoll.shouldRun(masterOn = true, linkOn = false, backgroundOn = true))
    }

    @Test
    fun backgroundServiceStopsWhenBackgroundSwitchTurnsOff() {
        assertFalse(McpPoll.shouldRun(masterOn = true, linkOn = true, backgroundOn = false))
    }

    @Test
    fun backgroundGateStillDeniesWhenMasterIsOff() {
        for (spec in ToolCatalog.tools) {
            val check = McpPoll.check(spec.id, now, state(masterOn = false))
            assertEquals("master off for ${spec.id}", VaultDecision.DENY, check.decision)
            assertTrue(check.reason.startsWith("Denied:"))
            assertTrue(check.reason.contains(spec.id))
        }
    }

    @Test
    fun backgroundGateStillDeniesWhenLinkIsOff() {
        val check = McpPoll.check("write_note", now, state(linkOn = false))
        assertEquals(VaultDecision.DENY, check.decision)
        assertTrue(check.reason.contains("write_note"))
        assertTrue(check.reason.contains("link is off"))
    }

    @Test
    fun backgroundGateStillDeniesWhenCheckboxIsOffOrToolIsBlocked() {
        val offBox = McpPoll.check("set_mode", now, state(toolAllowed = false))
        assertEquals(VaultDecision.DENY, offBox.decision)
        assertTrue(offBox.reason.contains("set_mode"))

        val blocked = McpPoll.check("set_mode", now, state(permission = ToolPermission.BLOCKED))
        assertEquals(VaultDecision.DENY, blocked.decision)
        assertTrue(blocked.reason.contains("set_mode"))
    }

    @Test
    fun backgroundGateStillAppliesPauses() {
        val until = now + 15 * 60_000L
        val toolPause = McpPoll.check("open_url", now, state(toolPausedUntil = until))
        assertEquals(VaultDecision.DENY, toolPause.decision)
        assertTrue(toolPause.reason.contains("open_url"))
        assertTrue(toolPause.reason.contains("paused until"))

        val allPause = McpPoll.check("read_notes", now, state(allPausedUntil = until))
        assertEquals(VaultDecision.DENY, allPause.decision)
        assertTrue(allPause.reason.contains("paused until"))

        val expired = McpPoll.check("launch_app", now, state(toolPausedUntil = now - 1_000L))
        assertEquals(VaultDecision.ASK, expired.decision)
        assertTrue(expired.pauseExpired)
    }

    @Test
    fun backgroundGateStillAsksAndRunsLikeTheScreenPath() {
        val run = McpPoll.check("launcher_status", now, state(permission = ToolPermission.ALLOWED))
        assertEquals(VaultDecision.RUN, run.decision)

        val ask = McpPoll.check("set_mode", now, state(permission = ToolPermission.ASK))
        assertEquals(VaultDecision.ASK, ask.decision)

        val badToken = McpPoll.check("read_notes", now, state(tokenOk = false))
        assertEquals(VaultDecision.DENY, badToken.decision)
        assertTrue(badToken.reason.contains("token"))
    }
}

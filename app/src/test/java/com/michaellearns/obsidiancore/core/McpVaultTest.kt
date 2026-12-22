package com.michaellearns.obsidiancore.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class McpVaultTest {

    private val now = 1_800_000_000_000L

    private fun state(
        masterOn: Boolean = true,
        linkOn: Boolean = true,
        toolAllowed: Boolean = true,
        toolPausedUntil: Long = 0L,
        allPausedUntil: Long = 0L,
        permission: ToolPermission? = ToolPermission.ALLOWED,
        tokenOk: Boolean = true
    ) = VaultState(
        masterOn = masterOn,
        linkOn = linkOn,
        toolAllowed = toolAllowed,
        toolPausedUntil = toolPausedUntil,
        allPausedUntil = allPausedUntil,
        permission = permission,
        tokenOk = tokenOk
    )

    @Test
    fun everythingAllowedKeepsTheExistingToolBehavior() {
        assertEquals(
            VaultDecision.RUN,
            McpVault.check("launcher_status", now, state(permission = ToolPermission.ALLOWED)).decision
        )
        assertEquals(
            VaultDecision.RUN,
            McpVault.check("read_notes", now, state(permission = ToolPermission.ALLOWED)).decision
        )
        assertEquals(
            VaultDecision.ASK,
            McpVault.check("set_mode", now, state(permission = ToolPermission.ASK)).decision
        )
        assertEquals(
            VaultDecision.ASK,
            McpVault.check("launch_app", now, state(permission = ToolPermission.ASK)).decision
        )
        assertEquals(
            VaultDecision.ASK,
            McpVault.check("open_url", now, state(permission = ToolPermission.ASK)).decision
        )
        assertEquals(
            VaultDecision.ASK,
            McpVault.check("write_note", now, state(permission = ToolPermission.ASK)).decision
        )
    }

    @Test
    fun eachToolBlockedByItsCheckboxIsDeniedByName() {
        for (spec in ToolCatalog.tools) {
            val check = McpVault.check(
                spec.id, now,
                state(toolAllowed = false, permission = ToolPermission.ALLOWED)
            )
            assertEquals("checkbox block for ${spec.id}", VaultDecision.DENY, check.decision)
            assertTrue(check.reason.startsWith("Denied:"))
            assertTrue(check.reason.contains(spec.id))
            assertTrue(check.reason.contains("blocked"))
        }
    }

    @Test
    fun eachToolBlockedByItsSettingIsDeniedByName() {
        for (spec in ToolCatalog.tools) {
            val check = McpVault.check(
                spec.id, now,
                state(toolAllowed = true, permission = ToolPermission.BLOCKED)
            )
            assertEquals("setting block for ${spec.id}", VaultDecision.DENY, check.decision)
            assertTrue(check.reason.contains(spec.id))
        }
    }

    @Test
    fun masterSwitchOffDeniesEveryToolByName() {
        for (spec in ToolCatalog.tools) {
            val check = McpVault.check(
                spec.id, now,
                state(masterOn = false, permission = ToolPermission.ALLOWED)
            )
            assertEquals(VaultDecision.DENY, check.decision)
            assertTrue(check.reason.startsWith("Denied:"))
            assertTrue(check.reason.contains(spec.id))
            assertTrue(check.reason.contains("MCP access is off"))
        }
    }

    @Test
    fun linkSwitchOffDeniesByName() {
        val check = McpVault.check(
            "write_note", now,
            state(linkOn = false, permission = ToolPermission.ALLOWED)
        )
        assertEquals(VaultDecision.DENY, check.decision)
        assertTrue(check.reason.startsWith("Denied:"))
        assertTrue(check.reason.contains("write_note"))
        assertTrue(check.reason.contains("link is off"))
    }

    @Test
    fun activeToolPauseBlocksUntilTheTimeAndNamesTheTool() {
        val until = now + 15 * 60_000L
        val check = McpVault.check(
            "set_mode", now,
            state(toolPausedUntil = until, permission = ToolPermission.ALLOWED)
        )
        assertEquals(VaultDecision.DENY, check.decision)
        assertTrue(check.reason.startsWith("Denied:"))
        assertTrue(check.reason.contains("set_mode"))
        assertTrue(check.reason.contains("paused until"))
        assertTrue(check.reason.contains(McpVault.formatTime(until, now)))
        assertFalse(check.pauseExpired)
    }

    @Test
    fun activePauseAllBlocksEveryToolByName() {
        val until = now + 60 * 60_000L
        for (spec in ToolCatalog.tools) {
            val check = McpVault.check(
                spec.id, now,
                state(allPausedUntil = until, permission = ToolPermission.ALLOWED)
            )
            assertEquals(VaultDecision.DENY, check.decision)
            assertTrue(check.reason.contains(spec.id))
            assertTrue(check.reason.contains("paused until"))
        }
    }

    @Test
    fun expiredToolPauseAsksMikeAgainInsteadOfSilentlyAllowing() {
        val check = McpVault.check(
            "launch_app", now,
            state(toolPausedUntil = now - 1_000L, permission = ToolPermission.ALLOWED)
        )
        assertEquals(VaultDecision.ASK, check.decision)
        assertTrue(check.pauseExpired)
    }

    @Test
    fun expiredPauseAllAsksMikeAgainInsteadOfSilentlyAllowing() {
        for (spec in ToolCatalog.tools) {
            val check = McpVault.check(
                spec.id, now,
                state(allPausedUntil = now - 1_000L, permission = ToolPermission.ALLOWED)
            )
            assertEquals("expired pause for ${spec.id}", VaultDecision.ASK, check.decision)
            assertTrue(check.pauseExpired)
        }
    }

    @Test
    fun expiredPauseStillBlockedWhenCheckboxIsOff() {
        val check = McpVault.check(
            "open_url", now,
            state(toolAllowed = false, toolPausedUntil = now - 1_000L, permission = ToolPermission.ALLOWED)
        )
        assertEquals(VaultDecision.DENY, check.decision)
        assertTrue(check.reason.contains("open_url"))
        assertTrue(check.pauseExpired)
    }

    @Test
    fun wrongOrMissingTokenIsDeniedByName() {
        val check = McpVault.check(
            "set_mode", now,
            state(tokenOk = false, permission = ToolPermission.ALLOWED)
        )
        assertEquals(VaultDecision.DENY, check.decision)
        assertTrue(check.reason.contains("set_mode"))
        assertTrue(check.reason.contains("token"))
    }

    @Test
    fun unknownToolIsDenied() {
        val check = McpVault.check("read_sms", now, state(permission = null))
        assertEquals(VaultDecision.DENY, check.decision)
        assertTrue(check.reason.contains("read_sms"))
    }

    @Test
    fun tokenIsCheckedBeforeMasterSwitch() {
        val check = McpVault.check(
            "set_mode", now,
            state(tokenOk = false, masterOn = false, linkOn = false)
        )
        assertEquals(VaultDecision.DENY, check.decision)
        assertTrue(check.reason.contains("token"))
    }

    @Test
    fun masterSwitchIsCheckedBeforeLinkSwitch() {
        val check = McpVault.check(
            "set_mode", now,
            state(masterOn = false, linkOn = false)
        )
        assertEquals(VaultDecision.DENY, check.decision)
        assertTrue(check.reason.contains("MCP access is off"))
    }
}

package com.michaellearns.obsidiancore.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuffyHandsTest {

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
    fun allHandsToolsAreInTheCatalogWithPlainNames() {
        assertEquals(
            listOf(
                "bh_tap", "bh_swipe", "bh_type", "bh_key", "bh_pointer", "bh_screen",
                "bh_box_show", "bh_box_send", "bh_box_tap"
            ),
            BuffyHands.toolIds
        )
        for (id in BuffyHands.toolIds) {
            val spec = ToolCatalog.find(id)
            assertNotNull("catalog entry for $id", spec)
            assertTrue(spec!!.title.isNotBlank())
            assertTrue(spec.summary.isNotBlank())
            assertTrue(BuffyHands.isHandsTool(id))
        }
        assertFalse(BuffyHands.isHandsTool("set_mode"))
        assertFalse(BuffyHands.isHandsTool(null))
    }

    @Test
    fun allowedToolRunsWhenSwitchAndServiceAreOn() {
        for (id in BuffyHands.toolIds) {
            val check = BuffyHands.check(
                id, now,
                switchOn = true, serviceEnabled = true,
                state = state(permission = ToolPermission.ALLOWED)
            )
            assertEquals("allowed $id", VaultDecision.RUN, check.decision)
        }
    }

    @Test
    fun askToolAsksWhenSwitchAndServiceAreOn() {
        val check = BuffyHands.check(
            "bh_tap", now,
            switchOn = true, serviceEnabled = true,
            state = state(permission = ToolPermission.ASK)
        )
        assertEquals(VaultDecision.ASK, check.decision)
    }

    @Test
    fun switchOffDeniesEachToolAndSaysTheSwitchIsOff() {
        for (id in BuffyHands.toolIds) {
            val check = BuffyHands.check(
                id, now,
                switchOn = false, serviceEnabled = true,
                state = state(permission = ToolPermission.ALLOWED)
            )
            assertEquals("switch off $id", VaultDecision.DENY, check.decision)
            assertTrue(check.reason.startsWith("Denied:"))
            assertTrue(check.reason.contains(id))
            assertTrue(check.reason.contains("Buffy Hands switch is off"))
            assertFalse(check.reason.contains("accessibility service is not enabled"))
        }
    }

    @Test
    fun serviceNotEnabledDeniesEachToolAndSaysSo() {
        for (id in BuffyHands.toolIds) {
            val check = BuffyHands.check(
                id, now,
                switchOn = true, serviceEnabled = false,
                state = state(permission = ToolPermission.ALLOWED)
            )
            assertEquals("service off $id", VaultDecision.DENY, check.decision)
            assertTrue(check.reason.startsWith("Denied:"))
            assertTrue(check.reason.contains(id))
            assertTrue(check.reason.contains("accessibility service is not enabled"))
        }
    }

    @Test
    fun bothMissingNamesBoth() {
        val msg = BuffyHands.availabilityError("bh_type", switchOn = false, serviceEnabled = false)
        assertNotNull(msg)
        assertTrue(msg!!.startsWith("Denied:"))
        assertTrue(msg.contains("bh_type"))
        assertTrue(msg.contains("Buffy Hands switch is off"))
        assertTrue(msg.contains("accessibility service is not enabled"))
    }

    @Test
    fun allowedWhenBothAreOnReturnsNoError() {
        assertNull(BuffyHands.availabilityError("bh_screen", switchOn = true, serviceEnabled = true))
    }

    @Test
    fun masterOffDeniesEveryHandsToolByName() {
        for (id in BuffyHands.toolIds) {
            val check = BuffyHands.check(
                id, now,
                switchOn = true, serviceEnabled = true,
                state = state(masterOn = false)
            )
            assertEquals(VaultDecision.DENY, check.decision)
            assertTrue(check.reason.startsWith("Denied:"))
            assertTrue(check.reason.contains(id))
            assertTrue(check.reason.contains("MCP access is off"))
        }
    }

    @Test
    fun linkOffDeniesEveryHandsToolByName() {
        for (id in BuffyHands.toolIds) {
            val check = BuffyHands.check(
                id, now,
                switchOn = true, serviceEnabled = true,
                state = state(linkOn = false)
            )
            assertEquals(VaultDecision.DENY, check.decision)
            assertTrue(check.reason.contains(id))
            assertTrue(check.reason.contains("link is off"))
        }
    }

    @Test
    fun checkboxOffOrBlockedSettingDeniesEveryHandsTool() {
        for (id in BuffyHands.toolIds) {
            val offBox = BuffyHands.check(
                id, now, switchOn = true, serviceEnabled = true,
                state = state(toolAllowed = false)
            )
            assertEquals("checkbox off $id", VaultDecision.DENY, offBox.decision)
            assertTrue(offBox.reason.contains(id))
            assertTrue(offBox.reason.contains("blocked"))

            val blocked = BuffyHands.check(
                id, now, switchOn = true, serviceEnabled = true,
                state = state(permission = ToolPermission.BLOCKED)
            )
            assertEquals("blocked $id", VaultDecision.DENY, blocked.decision)
            assertTrue(blocked.reason.contains(id))
        }
    }

    @Test
    fun activePauseDeniesEveryHandsTool() {
        val until = now + 15 * 60_000L
        for (id in BuffyHands.toolIds) {
            val toolPause = BuffyHands.check(
                id, now, switchOn = true, serviceEnabled = true,
                state = state(toolPausedUntil = until)
            )
            assertEquals(VaultDecision.DENY, toolPause.decision)
            assertTrue(toolPause.reason.contains(id))
            assertTrue(toolPause.reason.contains("paused until"))

            val allPause = BuffyHands.check(
                id, now, switchOn = true, serviceEnabled = true,
                state = state(allPausedUntil = until)
            )
            assertEquals(VaultDecision.DENY, allPause.decision)
            assertTrue(allPause.reason.contains("paused until"))
        }
    }

    @Test
    fun expiredPauseAsksAgainInsteadOfRunning() {
        for (id in BuffyHands.toolIds) {
            val check = BuffyHands.check(
                id, now, switchOn = true, serviceEnabled = true,
                state = state(toolPausedUntil = now - 1_000L, permission = ToolPermission.ALLOWED)
            )
            assertEquals("expired pause $id", VaultDecision.ASK, check.decision)
            assertTrue(check.pauseExpired)
        }
    }

    @Test
    fun wrongTokenDeniesHandsToolsFirst() {
        val check = BuffyHands.check(
            "bh_tap", now, switchOn = false, serviceEnabled = false,
            state = state(tokenOk = false)
        )
        assertEquals(VaultDecision.DENY, check.decision)
        assertTrue(check.reason.contains("token"))
        assertTrue(check.reason.contains("bh_tap"))
    }

    @Test
    fun vaultGateRunsBeforeTheHandsSwitches() {
        // Master off must answer as a normal vault denial, not as a hands denial.
        val check = BuffyHands.check(
            "bh_key", now, switchOn = false, serviceEnabled = false,
            state = state(masterOn = false)
        )
        assertEquals(VaultDecision.DENY, check.decision)
        assertTrue(check.reason.contains("MCP access is off"))
        assertFalse(check.reason.contains("Buffy Hands"))
    }

    @Test
    fun keyNamesParseForgivingly() {
        assertEquals(HandsKey.BACK, HandsKey.parse("BACK"))
        assertEquals(HandsKey.HOME, HandsKey.parse(" home "))
        assertEquals(HandsKey.ENTER, HandsKey.parse("Enter"))
        assertEquals(HandsKey.DELETE, HandsKey.parse("delete"))
        assertEquals(HandsKey.RECENTS, HandsKey.parse("RECENTS"))
        assertNull(HandsKey.parse("POWER"))
        assertNull(HandsKey.parse(null))
        assertNull(HandsKey.parse(""))
    }

    @Test
    fun swipeDurationDefaultsAndIsClamped() {
        assertEquals(300L, BuffyHands.swipeMs(null))
        assertEquals(300L, BuffyHands.swipeMs(0L))
        assertEquals(500L, BuffyHands.swipeMs(500L))
        assertEquals(50L, BuffyHands.swipeMs(5L))
        assertEquals(5000L, BuffyHands.swipeMs(99_999L))
    }

    @Test
    fun pointsMustBeInsideTheScreen() {
        assertTrue(BuffyHands.inScreen(0, 0, 1080, 2400))
        assertTrue(BuffyHands.inScreen(1079, 2399, 1080, 2400))
        assertFalse(BuffyHands.inScreen(-1, 10, 1080, 2400))
        assertFalse(BuffyHands.inScreen(10, -1, 1080, 2400))
        assertFalse(BuffyHands.inScreen(1080, 10, 1080, 2400))
        assertFalse(BuffyHands.inScreen(10, 2400, 1080, 2400))
    }
}

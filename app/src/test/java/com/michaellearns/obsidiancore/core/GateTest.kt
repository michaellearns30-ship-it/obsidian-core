package com.michaellearns.obsidiancore.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GateTest {

    @Test
    fun allowedToolRunsWithoutAsking() {
        assertEquals(GateDecision.Run, Gate.decide("launcher_status", ToolPermission.ALLOWED, tokenOk = true))
    }

    @Test
    fun askToolAsksMikeFirst() {
        assertEquals(GateDecision.Ask, Gate.decide("set_mode", ToolPermission.ASK, tokenOk = true))
    }

    @Test
    fun blockedToolIsRefusedWithNoPrompt() {
        val d = Gate.decide("open_url", ToolPermission.BLOCKED, tokenOk = true)
        assertTrue(d is GateDecision.Refuse)
        assertEquals("Blocked in settings.", (d as GateDecision.Refuse).reason)
    }

    @Test
    fun wrongOrMissingTokenIsAlwaysRefusedEvenForAllowedTool() {
        val d = Gate.decide("launcher_status", ToolPermission.ALLOWED, tokenOk = false)
        assertTrue(d is GateDecision.Refuse)
        assertEquals("Wrong or missing token.", (d as GateDecision.Refuse).reason)
    }

    @Test
    fun unknownToolIsAlwaysRefused() {
        val d = Gate.decide("read_sms", null, tokenOk = true)
        assertTrue(d is GateDecision.Refuse)
        assertTrue((d as GateDecision.Refuse).reason.contains("Unknown tool"))
    }

    @Test
    fun unknownToolWithWrongTokenIsRefusedForToken() {
        val d = Gate.decide("read_sms", ToolPermission.ALLOWED, tokenOk = false)
        assertTrue(d is GateDecision.Refuse)
        assertEquals("Wrong or missing token.", (d as GateDecision.Refuse).reason)
    }

    @Test
    fun askAnswers() {
        assertEquals(GateDecision.Run, Gate.afterAsk(UserDecision.ALLOW_ONCE))
        assertEquals(GateDecision.Run, Gate.afterAsk(UserDecision.ALWAYS_ALLOW))
        val denied = Gate.afterAsk(UserDecision.DENY)
        assertTrue(denied is GateDecision.Refuse)
        assertEquals("Denied by Mike.", (denied as GateDecision.Refuse).reason)
    }

    @Test
    fun onlyAlwaysAllowPersistsThePermission() {
        assertTrue(Gate.shouldPersistAllow(UserDecision.ALWAYS_ALLOW))
        assertFalse(Gate.shouldPersistAllow(UserDecision.ALLOW_ONCE))
        assertFalse(Gate.shouldPersistAllow(UserDecision.DENY))
    }

    @Test
    fun modeCycleWrapsInBothDirections() {
        assertEquals(Mode.FORGE, Mode.BAY.next())
        assertEquals(Mode.HOME, Mode.FORGE.next())
        assertEquals(Mode.BAY, Mode.HOME.next())
        assertEquals(Mode.HOME, Mode.BAY.previous())
        assertEquals(Mode.FORGE, Mode.HOME.previous())
        assertEquals(Mode.FORGE, Mode.parse(" forge "))
        assertEquals(null, Mode.parse("sleep"))
    }
}

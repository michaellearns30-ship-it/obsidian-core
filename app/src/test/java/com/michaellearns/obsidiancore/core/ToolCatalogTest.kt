package com.michaellearns.obsidiancore.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ToolCatalogTest {

    @Test
    fun catalogHasTheSixV1ToolsPlusTheSixBuffyHandsToolsPlusTheBuffyBoxTools() {
        assertEquals(
            listOf(
                "launcher_status", "set_mode", "launch_app", "open_url", "write_note", "read_notes",
                "bh_tap", "bh_swipe", "bh_type", "bh_key", "bh_pointer", "bh_screen",
                "bh_box_show", "bh_box_send", "bh_box_tap"
            ),
            ToolCatalog.tools.map { it.id }
        )
    }

    @Test
    fun dangerousToolsAreNotInTheCatalog() {
        for (id in listOf(
            "read_notifications", "send_sms", "read_sms", "read_files", "read_contacts",
            "screen_capture", "force_stop", "private_dns", "alert_slider"
        )) {
            assertNull(ToolCatalog.find(id))
        }
    }

    @Test
    fun everyToolHasPlainEnglishTextAndADefault() {
        for (t in ToolCatalog.tools) {
            assertNotNull(ToolCatalog.find(t.id))
            assertEquals(t.id, ToolCatalog.find(t.id)!!.id)
            assertEquals(true, t.title.isNotBlank())
            assertEquals(true, t.summary.isNotBlank())
            assertEquals(true, t.args.isNotBlank())
        }
    }

    @Test
    fun safeReadOnlyToolsDefaultToAllowedAndActionsDefaultToAsk() {
        val defaults = ToolCatalog.defaultPermissions()
        assertEquals(ToolPermission.ALLOWED, defaults["launcher_status"])
        assertEquals(ToolPermission.ALLOWED, defaults["read_notes"])
        assertEquals(ToolPermission.ASK, defaults["set_mode"])
        assertEquals(ToolPermission.ASK, defaults["launch_app"])
        assertEquals(ToolPermission.ASK, defaults["open_url"])
        assertEquals(ToolPermission.ASK, defaults["write_note"])
        assertEquals(ToolPermission.ALLOWED, defaults["bh_screen"])
        assertEquals(ToolPermission.ASK, defaults["bh_tap"])
        assertEquals(ToolPermission.ASK, defaults["bh_swipe"])
        assertEquals(ToolPermission.ASK, defaults["bh_type"])
        assertEquals(ToolPermission.ASK, defaults["bh_key"])
        assertEquals(ToolPermission.ASK, defaults["bh_pointer"])
        assertEquals(ToolPermission.ASK, defaults["bh_box_show"])
        assertEquals(ToolPermission.ASK, defaults["bh_box_send"])
        assertEquals(ToolPermission.ASK, defaults["bh_box_tap"])
        assertEquals(15, defaults.size)
    }

    @Test
    fun permissionParsingIsForgiving() {
        assertEquals(ToolPermission.ALLOWED, ToolPermission.parse(" allowed "))
        assertEquals(ToolPermission.ASK, ToolPermission.parse("Ask"))
        assertEquals(ToolPermission.BLOCKED, ToolPermission.parse("BLOCKED"))
        assertNull(ToolPermission.parse("maybe"))
    }
}

package com.michaellearns.obsidiancore.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {

    private val now = 1_800_000_000_000L

    private fun fullSnapshot(): BackupSnapshot = BackupSnapshot(
        currentMode = Mode.FORGE,
        modes = mapOf(
            Mode.BAY to ModeLists(
                pins = listOf("com.android.chrome", "com.google.android.apps.photos"),
                dock = listOf("com.android.dialer")
            ),
            Mode.FORGE to ModeLists(
                pins = listOf("com.termux", "com.google.android.apps.gemini"),
                dock = listOf("com.android.chrome", "com.termux")
            ),
            Mode.HOME to ModeLists(
                pins = listOf("com.oneplus.camera"),
                dock = listOf("com.android.dialer", "com.android.mms")
            )
        ),
        categories = mapOf(
            "com.termux" to AppCategory.DEV,
            "com.google.android.apps.gemini" to AppCategory.AI,
            "com.spotify.music" to AppCategory.AUDIO,
            "com.amazon.mShop.android.shopping" to AppCategory.SHOP,
            "com.whatsapp" to AppCategory.FAMILY
        ),
        vault = VaultBackup(
            master = false,
            link = true,
            toolAllowed = ToolCatalog.tools.associate { it.id to (it.id != "bh_tap" && it.id != "set_mode") },
            toolPermissions = ToolCatalog.tools.associate {
                it.id to when (it.id) {
                    "launcher_status" -> ToolPermission.ALLOWED
                    "open_url" -> ToolPermission.BLOCKED
                    "bh_screen" -> ToolPermission.ASK
                    else -> ToolPermission.ALLOWED
                }
            },
            pauseAllUntil = now + 60_000L,
            pauses = mapOf("write_note" to now + 15 * 60_000L, "bh_type" to now + 5 * 60_000L)
        ),
        floating = FloatingBackup(enabled = false, x = 42, y = 300),
        backgroundOn = false,
        handsOn = true,
        gestures = mapOf(
            GestureTrigger.DOUBLE_TAP to GestureAction(GestureKind.OPEN_APP, "com.brave.browser"),
            GestureTrigger.TWO_FINGER_UP to GestureAction(GestureKind.OPEN_SEARCH)
        ),
        hidden = HiddenBackup(
            apps = setOf("com.termux", "com.spotify.music"),
            pinHash = "a".repeat(64),
            pinSalt = "b".repeat(32)
        ),
        iconSize = IconSize.BIGGER
    )

    private fun json(snapshot: BackupSnapshot = fullSnapshot()): String =
        Backup.exportText(snapshot, "0.8.0", now)

    @Test
    fun fullRoundTripKeepsEveryValue() {
        val snapshot = fullSnapshot()
        val text = json(snapshot)
        val read = Backup.decode(text)
        assertTrue("decode must be valid", read.skipped.isEmpty())
        assertEquals(snapshot, read.snapshot)
    }

    @Test
    fun exportHasVersionAppVersionAndNoTokenOrNotes() {
        val text = json()
        val root = JSONObject(text)
        assertEquals("obsidian-core", root.getString("app"))
        assertEquals(true, root.getBoolean("backup"))
        assertEquals(1, root.getInt("version"))
        assertEquals("0.8.0", root.getString("appVersion"))
        assertEquals(now, root.getLong("exportedAt"))
        val notes = root.getJSONObject("notes")
        assertFalse(notes.getBoolean("included"))
        assertEquals(Backup.NOTES_NOTE, notes.getString("note"))
        // The MCP token and shared secrets must never be in the backup.
        assertFalse(text.contains(RowCodec.ROOM_TOKEN))
        assertFalse(text.contains("token"))
        assertFalse(text.contains("oc-7f3a9c2e1b6d4f80"))
    }

    @Test
    fun restoreMessageCountsModesPinsCategoriesAndVault() {
        val read = Backup.decode(json())
        val msg = Backup.restoredMessage(Backup.counts(read.snapshot!!), read.skipped)
        // 2+1 + 2+2 + 1+2 = 10 pins/dock apps
        assertEquals("Restored 3 modes, 10 pins, 5 categories, vault settings.", msg)
    }

    @Test
    fun badOrForeignFileIsRejected() {
        assertNull("plain text", Backup.decode("hello world").snapshot)
        assertNull("json array", Backup.decode("[1,2,3]").snapshot)
        assertNull("other json object", Backup.decode("{\"foo\":\"bar\"}").snapshot)
        assertNull(
            "another app",
            Backup.decode("{\"app\":\"other-app\",\"backup\":true,\"version\":1,\"settings\":{}}").snapshot
        )
        assertNull(
            "backup flag missing",
            Backup.decode("{\"app\":\"obsidian-core\",\"version\":1,\"settings\":{}}").snapshot
        )
        assertNull(
            "settings missing",
            Backup.decode("{\"app\":\"obsidian-core\",\"backup\":true,\"version\":1}").snapshot
        )
    }

    @Test
    fun missingOrBadVersionIsRejected() {
        val noVersion = JSONObject(json()).apply { remove("version") }
        assertNull(Backup.decode(noVersion.toString()).snapshot)

        val zero = JSONObject(json()).apply { put("version", 0) }
        assertNull(Backup.decode(zero.toString()).snapshot)

        val stringVersion = JSONObject(json()).apply { put("version", "1") }
        assertNull(Backup.decode(stringVersion.toString()).snapshot)
    }

    @Test
    fun emptyFileIsRejected() {
        assertNull(Backup.decode(null).snapshot)
        assertNull(Backup.decode("").snapshot)
        assertNull(Backup.decode("   \n\t ").snapshot)
    }

    @Test
    fun unknownSettingIsSkippedAndNamed() {
        val snapshot = fullSnapshot()
        val root = JSONObject(json(snapshot))
        val settings = root.getJSONObject("settings")
        settings.put("futureSetting", "some value")
        settings.put("anotherNewThing", 42)

        val read = Backup.decode(root.toString())
        assertNotNull(read.snapshot)
        assertEquals(setOf("futureSetting", "anotherNewThing"), read.skipped.toSet())
        assertEquals(2, read.skipped.size)
        assertEquals(snapshot, read.snapshot)

        val msg = Backup.restoredMessage(Backup.counts(read.snapshot!!), read.skipped)
        assertTrue(msg.startsWith("Restored 3 modes, 10 pins, 5 categories, vault settings."))
        assertTrue(msg.contains("Skipped unknown settings: "))
        assertTrue(msg.contains("futureSetting"))
        assertTrue(msg.contains("anotherNewThing"))
        assertTrue(msg.endsWith("."))
    }

    @Test
    fun unknownVaultToolAndBadValuesAreSkipped() {
        val snapshot = fullSnapshot()
        val root = JSONObject(json(snapshot))
        val settings = root.getJSONObject("settings")
        val vault = settings.getJSONObject("vault")
        vault.getJSONObject("toolAllowed").put("future_tool", true)
        vault.getJSONObject("toolPermissions").put("future_tool", "ALLOWED")
        vault.getJSONObject("toolPermissions").put("set_mode", "WHATEVER")
        vault.getJSONObject("pauses").put("future_tool", now + 1000L)
        vault.put("master", "not-a-bool")
        settings.put("backgroundListening", "yes")
        settings.getJSONObject("modes").getJSONObject("HOME").put("pins", "not-a-list")
        settings.getJSONObject("categories").put("com.bad.app", "NOT_A_CATEGORY")

        val read = Backup.decode(root.toString())
        val got = read.snapshot
        assertNotNull(got)
        assertTrue(read.skipped.contains("vault.toolAllowed.future_tool"))
        assertTrue(read.skipped.contains("vault.toolPermissions.future_tool"))
        assertTrue(read.skipped.contains("vault.toolPermissions.set_mode"))
        assertTrue(read.skipped.contains("vault.pauses.future_tool"))
        assertTrue(read.skipped.contains("vault.master"))
        assertTrue(read.skipped.contains("backgroundListening"))
        assertTrue(read.skipped.contains("modes.HOME.pins"))
        assertTrue(read.skipped.contains("categories.com.bad.app"))
        // Bad values keep the safe default; good values still come through.
        assertTrue(got!!.vault.master)
        assertTrue(got.backgroundOn)
        assertEquals(ToolCatalog.find("set_mode")!!.defaultPermission, got.vault.toolPermissions["set_mode"])
        assertTrue(got.modes[Mode.HOME]!!.pins.isEmpty())
        assertEquals(listOf("com.android.dialer", "com.android.mms"), got.modes[Mode.HOME]!!.dock)
        assertFalse(got.categories.containsKey("com.bad.app"))
        assertEquals(AppCategory.DEV, got.categories["com.termux"])
    }

    @Test
    fun newerFileVersionStillRestoresKnownSettings() {
        val snapshot = fullSnapshot()
        val root = JSONObject(json(snapshot))
        root.put("version", 9)
        val read = Backup.decode(root.toString())
        assertEquals(snapshot, read.snapshot)
    }

    @Test
    fun minimalValidBackupUsesDefaults() {
        val text = "{\"app\":\"obsidian-core\",\"backup\":true,\"version\":1,\"settings\":{}}"
        val read = Backup.decode(text)
        assertNotNull(read.snapshot)
        assertEquals(Backup.defaultSnapshot(), read.snapshot)
    }
}

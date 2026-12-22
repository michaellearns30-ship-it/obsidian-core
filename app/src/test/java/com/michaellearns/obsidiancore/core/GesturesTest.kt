package com.michaellearns.obsidiancore.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GesturesTest {

    private val now = 1_800_000_000_000L

    private fun action(kind: GestureKind, value: String = "") = GestureAction(kind, value)

    @Test
    fun actionEncodeAndDecodeRoundTrip() {
        val cases = listOf(
            action(GestureKind.OPEN_APP, "com.brave.browser"),
            action(GestureKind.OPEN_DRAWER),
            action(GestureKind.OPEN_SEARCH),
            action(GestureKind.OPEN_VAULT),
            action(GestureKind.OPEN_SETTINGS),
            action(GestureKind.OPEN_URL, "https://example.com/path?q=1")
        )
        for (a in cases) {
            val text = Gestures.encode(a)
            assertTrue(text.isNotEmpty())
            assertEquals("round trip $a", a, Gestures.decode(text))
        }
        assertEquals("app:com.brave.browser", Gestures.encode(action(GestureKind.OPEN_APP, "com.brave.browser")))
        assertEquals("drawer", Gestures.encode(action(GestureKind.OPEN_DRAWER)))
        assertEquals("url:https://example.com", Gestures.encode(action(GestureKind.OPEN_URL, "https://example.com")))
    }

    @Test
    fun offAndBadValuesDecodeToNull() {
        assertNull(Gestures.decode(null))
        assertNull(Gestures.decode(""))
        assertNull(Gestures.decode("   "))
        assertNull(Gestures.decode("off"))
        assertNull(Gestures.decode("OFF"))
        assertNull(Gestures.decode("launch_everything"))
        assertNull(Gestures.decode("app:"))
        assertNull(Gestures.decode("app:  "))
        assertNull(Gestures.decode("url:"))
        assertNull(Gestures.decode("url:file:///sdcard/x"))
        assertNull(Gestures.decode("url:javascript:alert(1)"))
        assertNull(Gestures.decode("url:http://"))
        assertNull(Gestures.decode("url:https:///nohost"))
        assertNull(Gestures.decode("url:https://has space.com"))
        // A known kind that needs no value ignores extra text after the colon.
        assertEquals(action(GestureKind.OPEN_DRAWER), Gestures.decode("drawer:whatever"))
        assertEquals("", Gestures.encode(null))
        assertEquals("", Gestures.encode(action(GestureKind.OPEN_APP, "")))
        assertEquals("", Gestures.encode(action(GestureKind.OPEN_URL, "ftp://x")))
    }

    @Test
    fun urlMustBeHttpOrHttps() {
        assertEquals("http://a.b", Gestures.normalizeUrl("  http://a.b  "))
        assertEquals("https://a.b/c?d=1", Gestures.normalizeUrl("https://a.b/c?d=1"))
        assertEquals("HTTPS://A.B", Gestures.normalizeUrl("HTTPS://A.B"))
        assertNull(Gestures.normalizeUrl("a.b"))
        assertNull(Gestures.normalizeUrl("www.a.b"))
        assertNull(Gestures.normalizeUrl("ftp://a.b"))
        assertNull(Gestures.normalizeUrl(""))
        assertNull(Gestures.normalizeUrl(null))
    }

    @Test
    fun hintShowsNotSetOrWhatItWillDo() {
        assertEquals("Not set", Gestures.hint(null))
        val labels = mapOf("com.brave.browser" to "Brave")
        val lookup: (String) -> String = { labels[it] ?: it }
        assertEquals("Open Brave", Gestures.hint(action(GestureKind.OPEN_APP, "com.brave.browser"), lookup))
        assertEquals("Open com.unknown.app", Gestures.hint(action(GestureKind.OPEN_APP, "com.unknown.app"), lookup))
        assertEquals("Open the app drawer", Gestures.hint(action(GestureKind.OPEN_DRAWER)))
        assertEquals("Open search", Gestures.hint(action(GestureKind.OPEN_SEARCH)))
        assertEquals("Open the MCP Vault", Gestures.hint(action(GestureKind.OPEN_VAULT)))
        assertEquals("Open Settings", Gestures.hint(action(GestureKind.OPEN_SETTINGS)))
        assertEquals("Open https://a.b", Gestures.hint(action(GestureKind.OPEN_URL, "https://a.b")))
    }

    @Test
    fun triggerKeysAreStable() {
        assertEquals("gesture_double_tap", Gestures.key(GestureTrigger.DOUBLE_TAP))
        assertEquals("gesture_two_finger_up", Gestures.key(GestureTrigger.TWO_FINGER_UP))
        assertEquals("gesture_two_finger_down", Gestures.key(GestureTrigger.TWO_FINGER_DOWN))
        assertEquals(GestureTrigger.DOUBLE_TAP, GestureTrigger.parse("double_tap"))
        assertEquals(GestureTrigger.TWO_FINGER_UP, GestureTrigger.parse("TWO_FINGER_UP"))
        assertNull(GestureTrigger.parse("three_finger"))
    }

    @Test
    fun storageRoundTripThroughKeysAndText() {
        // Same steps Prefs uses: write text under gesture_<key>, read it back.
        val store = HashMap<String, String>()
        val chosen = mapOf(
            GestureTrigger.DOUBLE_TAP to action(GestureKind.OPEN_APP, "com.brave.browser"),
            GestureTrigger.TWO_FINGER_UP to action(GestureKind.OPEN_SEARCH),
            GestureTrigger.TWO_FINGER_DOWN to null
        )
        for ((trigger, a) in chosen) {
            val text = Gestures.encode(a)
            if (text.isEmpty()) store.remove(Gestures.key(trigger)) else store[Gestures.key(trigger)] = text
        }
        assertEquals(2, store.size)
        for (trigger in GestureTrigger.values()) {
            assertEquals("stored ${trigger.key}", chosen[trigger], Gestures.decode(store[Gestures.key(trigger)]))
        }
    }

    @Test
    fun twoFingerEventsMapOnlyToTwoFingerActions() {
        val min = 64f
        assertEquals(GestureTrigger.TWO_FINGER_UP, Gestures.twoFingerSwipe(-200f, 10f, min))
        assertEquals(GestureTrigger.TWO_FINGER_DOWN, Gestures.twoFingerSwipe(200f, -10f, min))
        // Short drags and sideways drags do nothing.
        assertNull(Gestures.twoFingerSwipe(-30f, 0f, min))
        assertNull(Gestures.twoFingerSwipe(30f, 0f, min))
        assertNull(Gestures.twoFingerSwipe(-100f, 200f, min))
        assertNull(Gestures.twoFingerSwipe(0f, 0f, min))
        // A two-finger drag never maps to the double tap trigger.
        for (dy in listOf(-400f, -100f, 0f, 100f, 400f)) {
            val t = Gestures.twoFingerSwipe(dy, 0f, min)
            assertTrue(t != GestureTrigger.DOUBLE_TAP)
        }
    }

    @Test
    fun doubleTapCountsOnlyWithOneFinger() {
        assertEquals(GestureTrigger.DOUBLE_TAP, Gestures.doubleTapTrigger(1))
        assertNull(Gestures.doubleTapTrigger(0))
        assertNull(Gestures.doubleTapTrigger(2))
        assertNull(Gestures.doubleTapTrigger(3))
    }

    // ------------------------------------------------------------------ backup

    private fun snapshotWithGestures(): BackupSnapshot {
        val base = Backup.defaultSnapshot()
        return base.copy(
            currentMode = Mode.BAY,
            modes = base.modes + (Mode.BAY to ModeLists(listOf("com.brave.browser"), listOf("com.android.dialer"))),
            vault = Backup.defaultVault().copy(master = false),
            backgroundOn = false,
            handsOn = true,
            gestures = mapOf(
                GestureTrigger.DOUBLE_TAP to action(GestureKind.OPEN_APP, "com.brave.browser"),
                GestureTrigger.TWO_FINGER_UP to action(GestureKind.OPEN_SEARCH),
                GestureTrigger.TWO_FINGER_DOWN to action(GestureKind.OPEN_URL, "https://example.com")
            )
        )
    }

    @Test
    fun backupRoundTripIncludesGestures() {
        val snapshot = snapshotWithGestures()
        val text = Backup.exportText(snapshot, "0.8.0", now)
        assertFalse(text.contains("token"))
        val read = Backup.decode(text)
        assertTrue(read.skipped.isEmpty())
        assertEquals(snapshot, read.snapshot)
        assertEquals(3, read.snapshot!!.gestures.size)
    }

    @Test
    fun oldBackupWithoutGesturesKeepsDefaults() {
        val snapshot = snapshotWithGestures()
        val root = JSONObject(Backup.exportText(snapshot, "0.8.0", now))
        root.put("appVersion", "0.7.0")
        val settings = root.getJSONObject("settings")
        settings.remove("gestures")
        val read = Backup.decode(root.toString())
        assertTrue("no skipped names for an old file", read.skipped.isEmpty())
        assertNotNull(read.snapshot)
        assertTrue(read.snapshot!!.gestures.isEmpty())
        // Every other setting still restores.
        assertEquals(Mode.BAY, read.snapshot!!.currentMode)
        assertEquals(listOf("com.brave.browser"), read.snapshot!!.modes[Mode.BAY]!!.pins)
        assertEquals(false, read.snapshot!!.vault.master)
        assertEquals(false, read.snapshot!!.backgroundOn)
        assertEquals(true, read.snapshot!!.handsOn)
    }

    @Test
    fun unknownGestureKeysAndBadActionsAreSkipped() {
        val root = JSONObject(Backup.exportText(snapshotWithGestures(), "0.8.0", now))
        val gestures = root.getJSONObject("settings").getJSONObject("gestures")
        gestures.put("three_finger_up", "drawer")
        gestures.put("double_tap", "launch_everything")
        gestures.put("two_finger_down", 42)
        val read = Backup.decode(root.toString())
        assertNotNull(read.snapshot)
        assertTrue(read.skipped.contains("gestures.three_finger_up"))
        assertTrue(read.skipped.contains("gestures.double_tap"))
        assertTrue(read.skipped.contains("gestures.two_finger_down"))
        // The good one still comes through; bad ones stay Off.
        assertEquals(
            mapOf(GestureTrigger.TWO_FINGER_UP to action(GestureKind.OPEN_SEARCH)),
            read.snapshot!!.gestures
        )
        val msg = Backup.restoredMessage(Backup.counts(read.snapshot!!), read.skipped)
        assertTrue(msg.contains("Skipped unknown settings: "))
        assertTrue(msg.contains("gestures.three_finger_up"))
    }

    @Test
    fun gesturesInTheFileArePlainStrings() {
        val root = JSONObject(Backup.exportText(snapshotWithGestures(), "0.8.0", now))
        val gestures = root.getJSONObject("settings").getJSONObject("gestures")
        assertEquals("app:com.brave.browser", gestures.getString("double_tap"))
        assertEquals("search", gestures.getString("two_finger_up"))
        assertEquals("url:https://example.com", gestures.getString("two_finger_down"))
    }
}

package com.michaellearns.obsidiancore.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HiddenTest {

    private val now = 1_800_000_000_000L

    private val apps = listOf(
        AppInfo("Brave", "com.brave.browser"),
        AppInfo("Camera", "com.oneplus.camera"),
        AppInfo("Chrome", "com.android.chrome"),
        AppInfo("Clock", "com.oneplus.deskclock"),
        AppInfo("Settings", "com.android.settings")
    )

    // ------------------------------------------------------------------ PIN hash and check

    @Test
    fun rightPinPassesAndWrongPinFails() {
        val rec = Hidden.make("2468")
        assertNotNull(rec)
        assertTrue(Hidden.verify("2468", rec))
        assertFalse(Hidden.verify("2469", rec))
        assertFalse(Hidden.verify("8642", rec))
        assertFalse(Hidden.verify("02468", rec))
        assertFalse(Hidden.verify("", rec))
        assertFalse(Hidden.verify(null, rec))
        assertFalse(Hidden.verify("2468", null))
    }

    @Test
    fun fourAndEightDigitsAreAccepted() {
        assertTrue(Hidden.validPin("1234"))
        assertTrue(Hidden.validPin("0000"))
        assertTrue(Hidden.validPin("12345678"))
        assertNotNull(Hidden.make("1234"))
        assertNotNull(Hidden.make("12345678"))
        assertTrue(Hidden.verify("12345678", Hidden.make("12345678")))
    }

    @Test
    fun shortLongAndNonDigitPinsAreRefused() {
        assertFalse(Hidden.validPin(null))
        assertFalse(Hidden.validPin(""))
        assertFalse(Hidden.validPin("123"))
        assertFalse(Hidden.validPin("123456789"))
        assertFalse(Hidden.validPin("1234567890123"))
        assertFalse(Hidden.validPin("12a4"))
        assertFalse(Hidden.validPin("12 34"))
        assertFalse(Hidden.validPin("12.4"))
        assertFalse(Hidden.validPin("-123"))
        assertNull(Hidden.make("123"))
        assertNull(Hidden.make("123456789"))
        assertNull(Hidden.make("abcd"))
        assertNull(Hidden.make(null))
        assertFalse(Hidden.verify("123", Hidden.make("1234")))
    }

    @Test
    fun saltDiffersEachTimeAndOnlyHashIsStored() {
        val a = Hidden.make("2468")
        val b = Hidden.make("2468")
        assertNotNull(a)
        assertNotNull(b)
        assertNotEquals(a!!.salt, b!!.salt)
        assertNotEquals(a.hash, b.hash)
        assertTrue(Hidden.validRecord(a))
        assertEquals(Hidden.HASH_BYTES * 2, a.hash.length)
        assertEquals(Hidden.SALT_BYTES * 2, a.salt.length)
        assertTrue(a.hash.all { it in '0'..'9' || it in 'a'..'f' })
        assertTrue(a.salt.all { it in '0'..'9' || it in 'a'..'f' })
        // The record has only a hash and a salt, no field with the digits.
        assertEquals(2, PinRecord::class.java.declaredFields.size)
        // Same PIN with the same salt gives the same hash.
        val c1 = Hidden.make("2468", a.salt)
        val c2 = Hidden.make("2468", a.salt)
        assertEquals(a.hash, c1!!.hash)
        assertEquals(c1.hash, c2!!.hash)
        // A different PIN with the same salt gives a different hash.
        val other = Hidden.make("1357", a.salt)
        assertNotEquals(a.hash, other!!.hash)
    }

    @Test
    fun badPinRecordIsRefused() {
        assertFalse(Hidden.validRecord(null))
        assertFalse(Hidden.validRecord(PinRecord("", "")))
        assertFalse(Hidden.validRecord(PinRecord("not-a-hash", "abc")))
        assertFalse(Hidden.validRecord(PinRecord("a".repeat(64), "b".repeat(31))))
        assertFalse(Hidden.validRecord(PinRecord("g".repeat(64), "b".repeat(32))))
        assertFalse(Hidden.verify("2468", PinRecord("", "")))
        assertFalse(Hidden.verify("2468", PinRecord("zz".repeat(32), "b".repeat(32))))
        assertFalse(Hidden.verify("2468", PinRecord("ab".repeat(32), "zz".repeat(16))))
        // A well-formed hash that does not match the PIN is refused.
        val rec = Hidden.make("2468")
        val wrong = PinRecord("ab".repeat(32), rec!!.salt)
        assertTrue(Hidden.validRecord(wrong))
        assertFalse(Hidden.verify("2468", wrong))
    }

    // ------------------------------------------------------------------ wrong-try wait

    @Test
    fun waitStartsAfterFiveWrongTriesAndGrows() {
        assertEquals(0L, Hidden.waitMs(0))
        assertEquals(0L, Hidden.waitMs(1))
        assertEquals(0L, Hidden.waitMs(4))
        assertEquals(5_000L, Hidden.waitMs(5))
        assertEquals(10_000L, Hidden.waitMs(6))
        assertEquals(20_000L, Hidden.waitMs(7))
        assertEquals(40_000L, Hidden.waitMs(8))
        assertEquals(60_000L, Hidden.waitMs(9))
    }

    @Test
    fun waitNeverPassesOneMinute() {
        var last = 0L
        for (fails in 0..100) {
            val w = Hidden.waitMs(fails)
            assertTrue("wait is never negative", w >= 0L)
            assertTrue("wait capped at one minute at fails=$fails", w <= 60_000L)
            assertTrue("wait never shrinks at fails=$fails", w >= last)
            last = w
        }
        assertEquals(60_000L, Hidden.waitMs(50))
        assertEquals(60_000L, Hidden.waitMs(1000))
    }

    @Test
    fun pinTriesLockAfterFiveWrongAndGrowWithTime() {
        var state = PinTries.reset()
        var t = now
        // First five wrong tries need no wait.
        for (i in 1..5) {
            assertTrue("try $i allowed", PinTries.canTry(state, t))
            state = PinTries.wrong(state, t)
            if (i < 5) {
                assertEquals(0L, state.lockedUntil)
                assertTrue(PinTries.canTry(state, t))
            }
        }
        assertEquals(5, state.fails)
        assertEquals(now + 5_000L, state.lockedUntil)
        assertFalse(PinTries.canTry(state, t))
        assertEquals(5, PinTries.secondsLeft(state, t))
        // A try before the wait ends is refused, and time moves on.
        t += 2_000L
        assertFalse(PinTries.canTry(state, t))
        assertEquals(3, PinTries.secondsLeft(state, t))
        // After the wait a try is allowed again.
        t = state.lockedUntil
        assertTrue(PinTries.canTry(state, t))
        // Next wrong tries wait longer: 10 s, 20 s, 40 s, then 60 s and no more.
        val expected = listOf(10_000L, 20_000L, 40_000L, 60_000L, 60_000L)
        for (w in expected) {
            state = PinTries.wrong(state, t)
            assertEquals(w, state.lockedUntil - t)
            assertFalse(PinTries.canTry(state, t))
            t = state.lockedUntil
            assertTrue(PinTries.canTry(state, t))
        }
        assertEquals(10, state.fails)
        // The wait is never forever: one minute later a try is allowed again.
        state = PinTries.wrong(state, t)
        assertEquals(60_000L, state.lockedUntil - t)
        assertTrue(PinTries.canTry(state, t + 60_000L))
        // A right PIN resets the tries.
        val fresh = PinTries.reset()
        assertEquals(0, fresh.fails)
        assertEquals(0L, fresh.lockedUntil)
    }

    // ------------------------------------------------------------------ hidden filtering

    @Test
    fun hiddenAppsDropOutOfDrawerAndSearchLists() {
        val hidden = setOf("com.android.chrome", "com.oneplus.camera")
        val shown = HiddenApps.filter(apps, hidden)
        assertEquals(listOf("Brave", "Clock", "Settings"), shown.map { it.label })

        // Drawer list (no query, ALL) has no hidden app.
        val drawer = DrawerIndex.visible(shown, emptyMap(), "", null).map { it.label }
        assertEquals(listOf("Brave", "Clock", "Settings"), drawer)
        // Drawer search for a hidden app finds nothing.
        assertEquals(emptyList<String>(), DrawerIndex.visible(shown, emptyMap(), "chrome", null).map { it.label })
        assertEquals(emptyList<String>(), DrawerIndex.visible(shown, emptyMap(), "camera", null).map { it.label })
        // Search list for a hidden app finds nothing; other apps still found.
        assertEquals(emptyList<String>(), AppSearch.filter(shown, "chrome").map { it.label })
        assertEquals(emptyList<String>(), AppSearch.filter(shown, "oneplus.camera").map { it.label })
        assertEquals(listOf("Clock"), AppSearch.filter(shown, "clo").map { it.label })
        // Gesture app picker uses the same filtered list.
        assertEquals(emptyList<String>(), AppSearch.filter(HiddenApps.filter(apps, hidden), "cam").map { it.label })
        // A hidden app is not found for launch by name either.
        assertNull(AppSearch.findForLaunch(shown, "Chrome"))
    }

    @Test
    fun hiddenListShowsOnlyHiddenInstalledApps() {
        val hidden = setOf("com.android.chrome", "com.oneplus.camera", "com.not.installed")
        val listed = HiddenApps.listed(apps, hidden)
        assertEquals(listOf("Camera", "Chrome"), listed.map { it.label })
        assertEquals(emptyList<String>(), HiddenApps.listed(apps, emptySet()).map { it.label })
        assertEquals(emptyList<String>(), HiddenApps.listed(emptyList(), hidden).map { it.label })
        assertTrue(HiddenApps.isHidden("com.android.chrome", hidden))
        assertFalse(HiddenApps.isHidden("com.brave.browser", hidden))
        // With nothing hidden, every app stays visible.
        assertEquals(apps, HiddenApps.filter(apps, emptySet()))
    }

    // ------------------------------------------------------------------ backup

    private fun snapshotWithHidden(): BackupSnapshot {
        val base = Backup.defaultSnapshot()
        val rec = Hidden.make("2468")
        return base.copy(
            currentMode = Mode.BAY,
            hidden = HiddenBackup(
                apps = setOf("com.android.chrome", "com.oneplus.camera"),
                pinHash = rec!!.hash,
                pinSalt = rec.salt
            )
        )
    }

    @Test
    fun backupRoundTripKeepsHiddenAppsAndPinRecord() {
        val snapshot = snapshotWithHidden()
        val text = Backup.exportText(snapshot, "0.9.0", now)
        assertFalse(text.contains("token"))
        val hiddenJson = JSONObject(text).getJSONObject("settings").getJSONObject("hidden")
        assertFalse(hiddenJson.has("pin"))
        assertFalse(hiddenJson.has("digits"))
        val read = Backup.decode(text)
        assertTrue("no skipped names", read.skipped.isEmpty())
        assertEquals(snapshot, read.snapshot)
        val got = read.snapshot!!.hidden
        assertEquals(setOf("com.android.chrome", "com.oneplus.camera"), got.apps)
        assertTrue(Hidden.validRecord(PinRecord(got.pinHash, got.pinSalt)))
        assertTrue(Hidden.verify("2468", PinRecord(got.pinHash, got.pinSalt)))
        assertFalse(Hidden.verify("8642", PinRecord(got.pinHash, got.pinSalt)))
    }

    @Test
    fun exportWritesHiddenAppsAndPinHashAsPlainFields() {
        val root = JSONObject(Backup.exportText(snapshotWithHidden(), "0.9.0", now))
        val h = root.getJSONObject("settings").getJSONObject("hidden")
        val arr = h.getJSONArray("apps")
        val listed = (0 until arr.length()).map { arr.getString(it) }.toSet()
        assertEquals(setOf("com.android.chrome", "com.oneplus.camera"), listed)
        val rec = Hidden.make("2468")
        assertEquals(Hidden.HASH_BYTES * 2, h.getString("pinHash").length)
        assertEquals(Hidden.SALT_BYTES * 2, h.getString("pinSalt").length)
        assertNotNull(rec)
    }

    @Test
    fun oldBackupWithoutHiddenRestoresWithNothingHidden() {
        val root = JSONObject(Backup.exportText(snapshotWithHidden(), "0.9.0", now))
        root.put("appVersion", "0.8.0")
        val settings = root.getJSONObject("settings")
        settings.remove("hidden")
        val read = Backup.decode(root.toString())
        assertTrue("old file skips nothing", read.skipped.isEmpty())
        assertNotNull(read.snapshot)
        assertEquals(HiddenBackup(), read.snapshot!!.hidden)
        assertTrue(read.snapshot!!.hidden.apps.isEmpty())
        assertEquals("", read.snapshot!!.hidden.pinHash)
        assertEquals("", read.snapshot!!.hidden.pinSalt)
        // Every other setting still restores.
        assertEquals(Mode.BAY, read.snapshot!!.currentMode)
    }

    @Test
    fun badPinHashInFileIsSkippedAndNamed() {
        val root = JSONObject(Backup.exportText(snapshotWithHidden(), "0.9.0", now))
        val h = root.getJSONObject("settings").getJSONObject("hidden")
        h.put("pinHash", "not-a-hash")
        h.put("pinSalt", "abc")
        val read = Backup.decode(root.toString())
        assertNotNull(read.snapshot)
        assertTrue(read.skipped.contains("hidden.pinHash"))
        assertTrue(read.skipped.contains("hidden.pinSalt"))
        val got = read.snapshot!!.hidden
        // No PIN comes back from a bad record, but the hidden app list still restores.
        assertEquals("", got.pinHash)
        assertEquals("", got.pinSalt)
        assertEquals(setOf("com.android.chrome", "com.oneplus.camera"), got.apps)
        val msg = Backup.restoredMessage(Backup.counts(read.snapshot!!), read.skipped)
        assertTrue(msg.contains("Skipped unknown settings: "))
        assertTrue(msg.contains("hidden.pinHash"))
    }

    @Test
    fun missingSaltOrWrongTypePinHashIsSkipped() {
        val root = JSONObject(Backup.exportText(snapshotWithHidden(), "0.9.0", now))
        val h = root.getJSONObject("settings").getJSONObject("hidden")
        h.remove("pinSalt")
        var read = Backup.decode(root.toString())
        assertTrue(read.skipped.contains("hidden.pinHash"))
        assertEquals("", read.snapshot!!.hidden.pinHash)
        assertEquals("", read.snapshot!!.hidden.pinSalt)

        val root2 = JSONObject(Backup.exportText(snapshotWithHidden(), "0.9.0", now))
        val h2 = root2.getJSONObject("settings").getJSONObject("hidden")
        h2.put("pinHash", 12345)
        read = Backup.decode(root2.toString())
        assertTrue(read.skipped.contains("hidden.pinHash"))
        assertTrue(read.skipped.contains("hidden.pinSalt"))
        assertEquals("", read.snapshot!!.hidden.pinHash)
    }

    @Test
    fun badHiddenEntriesAndUnknownKeysAreSkipped() {
        val root = JSONObject(Backup.exportText(snapshotWithHidden(), "0.9.0", now))
        val h = root.getJSONObject("settings").getJSONObject("hidden")
        h.put("three_finger_hidden", true)
        h.getJSONArray("apps").put(42)
        h.getJSONArray("apps").put("   ")
        val read = Backup.decode(root.toString())
        assertTrue(read.skipped.contains("hidden.three_finger_hidden"))
        assertTrue(read.skipped.contains("hidden.apps"))
        assertEquals(setOf("com.android.chrome", "com.oneplus.camera"), read.snapshot!!.hidden.apps)
        assertTrue(Hidden.validRecord(PinRecord(read.snapshot!!.hidden.pinHash, read.snapshot!!.hidden.pinSalt)))
    }

    @Test
    fun hiddenSettingsMustBeAnObject() {
        val root = JSONObject(Backup.exportText(snapshotWithHidden(), "0.9.0", now))
        root.getJSONObject("settings").put("hidden", "nope")
        val read = Backup.decode(root.toString())
        assertNotNull(read.snapshot)
        assertTrue(read.skipped.contains("hidden"))
        assertEquals(HiddenBackup(), read.snapshot!!.hidden)
    }
}

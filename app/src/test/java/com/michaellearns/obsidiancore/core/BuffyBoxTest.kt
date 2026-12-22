package com.michaellearns.obsidiancore.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuffyBoxTest {

    private val now = 1_800_000_000_000L
    private val own = "com.michaellearns.obsidiancore"

    private fun box(
        text: String = "Hello from Buffy",
        place: BoxPlace = BoxPlace.BOTTOM,
        timeoutMs: Long = 90_000L,
        shownAt: Long = now
    ) = BoxState(text, place, shownAt, timeoutMs)

    @Test
    fun placeParsingIsForgivingAndDefaultsToBottom() {
        assertEquals(BoxPlace.TOP, BoxPlace.parse("top"))
        assertEquals(BoxPlace.TOP, BoxPlace.parse(" TOP "))
        assertEquals(BoxPlace.BOTTOM, BoxPlace.parse("bottom"))
        assertEquals(BoxPlace.BOTTOM, BoxPlace.parse("Bottom"))
        assertEquals(BoxPlace.BOTTOM, BoxPlace.parse(null))
        assertEquals(BoxPlace.BOTTOM, BoxPlace.parse(""))
        assertEquals(BoxPlace.BOTTOM, BoxPlace.parse("middle"))
        assertEquals("top", BoxPlace.TOP.id())
        assertEquals("bottom", BoxPlace.BOTTOM.id())
    }

    @Test
    fun timeoutDefaultsTo90SecondsAndIsClamped() {
        assertEquals(90_000L, BuffyBox.timeoutMs(null))
        assertEquals(90_000L, BuffyBox.timeoutMs(0L))
        assertEquals(90_000L, BuffyBox.timeoutMs(-5L))
        assertEquals(10_000L, BuffyBox.timeoutMs(1L))
        assertEquals(10_000L, BuffyBox.timeoutMs(10L))
        assertEquals(45_000L, BuffyBox.timeoutMs(45L))
        assertEquals(180_000L, BuffyBox.timeoutMs(180L))
        assertEquals(180_000L, BuffyBox.timeoutMs(9999L))
    }

    @Test
    fun showKeepsTheExactTextAndTheChosenPlace() {
        val r = BuffyBox.show("  Gemini, open the camera  ", "top", 30L, now)
        assertNull(r.error)
        val s = r.state
        assertNotNull(s)
        assertEquals("  Gemini, open the camera  ", s!!.text)
        assertEquals(BoxPlace.TOP, s.place)
        assertEquals(30_000L, s.timeoutMs)
        assertEquals(now, s.shownAt)
        assertEquals(now + 30_000L, s.expiresAt())
    }

    @Test
    fun showDefaultsToBottomAnd90Seconds() {
        val r = BuffyBox.show("Hi", null, null, now)
        assertEquals(BoxPlace.BOTTOM, r.state!!.place)
        assertEquals(90_000L, r.state!!.timeoutMs)
    }

    @Test
    fun showRefusesEmptyTextAndShowsNothing() {
        for (raw in listOf(null, "", "   ", "\n\t")) {
            val r = BuffyBox.show(raw, "top", 30L, now)
            assertNull("state for ${raw?.length}", r.state)
            assertNotNull(r.error)
            assertTrue(r.error!!.contains("bh_box_show"))
            assertTrue(r.error!!.contains("Nothing was shown"))
            assertFalse(r.error!!.contains("Denied:"))
        }
    }

    @Test
    fun showCutsVeryLongTextAt2000Characters() {
        val long = "a".repeat(2500)
        val r = BuffyBox.show(long, null, null, now)
        assertEquals(BuffyBox.MAX_TEXT, r.state!!.text.length)
        assertEquals(2000, BuffyBox.MAX_TEXT)
    }

    @Test
    fun showMessageNamesTheExactTextLengthPlaceAndTimeout() {
        val s = box(text = "Hello world", place = BoxPlace.TOP, timeoutMs = 45_000L)
        val msg = BuffyBox.showMessage(s)
        assertTrue(msg.contains("top"))
        assertTrue(msg.contains("11 chars"))
        assertTrue(msg.contains("Hello world"))
        assertTrue(msg.contains("45 s"))
        assertTrue(msg.contains("Close"))
        assertTrue(msg.contains("bh_box_send"))
    }

    @Test
    fun previewFlattensNewlinesAndCutsLongText() {
        assertEquals("line one line two", BuffyBox.preview("line one\nline two"))
        assertEquals("short", BuffyBox.preview("  short  "))
        val cut = BuffyBox.preview("x".repeat(300), 20)
        assertEquals(20, cut.length)
        assertTrue(cut.endsWith("\u2026"))
        assertEquals(BuffyBox.PREVIEW_CHARS, BuffyBox.preview("x".repeat(300)).length)
        assertEquals(BuffyBox.PREVIEW_CHARS, BuffyBox.preview("y".repeat(1000)).length)
    }

    @Test
    fun boxExpiresAtItsTimeout() {
        val b = box(timeoutMs = 90_000L)
        assertFalse(BuffyBox.isExpired(b, now))
        assertFalse(BuffyBox.isExpired(b, now + 89_999L))
        assertTrue(BuffyBox.isExpired(b, now + 90_000L))
        assertTrue(BuffyBox.isExpired(b, now + 500_000L))
    }

    @Test
    fun sendIsAllowedWithABoxAndAFocusedFieldInAnotherApp() {
        val err = BuffyBox.sendError(box(), now + 1_000L, true, "com.google.android.apps.bard", own)
        assertNull(err)
        val err2 = BuffyBox.sendError(box(), now, true, "com.android.chrome", own)
        assertNull(err2)
    }

    @Test
    fun sendWithoutABoxIsRefusedClearly() {
        val err = BuffyBox.sendError(null, now, true, "com.google.android.apps.bard", own)
        assertNotNull(err)
        assertTrue(err!!.contains("bh_box_show"))
        assertTrue(err.contains("Nothing was typed"))
    }

    @Test
    fun sendWithoutAFocusedFieldSaysSoAndTypesNothing() {
        val err = BuffyBox.sendError(box(), now, false, null, own)
        assertNotNull(err)
        assertTrue(err!!.contains("No focused text field is visible"))
        assertTrue(err.contains("Nothing was typed"))
        val nullPkg = BuffyBox.sendError(box(), now, false, "com.google.android.apps.bard", own)
        assertNotNull(nullPkg)
    }

    @Test
    fun sendNeverTypesIntoTheLaunchersOwnFocusedField() {
        val err = BuffyBox.sendError(box(), now, true, own, own)
        assertNotNull(err)
        assertTrue(err!!.contains("Obsidian Core"))
        assertTrue(err.contains("not in the app under the box"))
        assertTrue(err.contains("Nothing was typed"))
    }

    @Test
    fun sendAfterTimeoutIsRefusedAndSaysTheBoxClosed() {
        val err = BuffyBox.sendError(box(timeoutMs = 30_000L), now + 30_000L, true, "com.android.chrome", own)
        assertNotNull(err)
        assertTrue(err!!.contains("timed out"))
        assertTrue(err.contains("bh_box_show"))
        assertTrue(err.contains("Nothing was typed"))
    }

    @Test
    fun aNullFieldPackageDoesNotCrashOrBlock() {
        // A field with an unknown package is not the launcher, so the check passes.
        assertNull(BuffyBox.sendError(box(), now, true, null, own))
    }

    @Test
    fun sendMessageNamesTheCountThePackageAndTheKeyboard() {
        val msg = BuffyBox.sendMessage(12, "com.google.android.apps.bard")
        assertTrue(msg.contains("12"))
        assertTrue(msg.contains("com.google.android.apps.bard"))
        assertTrue(msg.contains("box closed"))
        assertTrue(msg.contains("keyboard was not opened"))
    }
}

package com.michaellearns.obsidiancore.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {

    private val now = 1_800_000_000_000L

    // ------------------------------------------------------------------ parse and storage

    @Test
    fun fiveStepsExistInOrderWithNormalAsDefault() {
        assertEquals(
            listOf("Small", "Normal", "Large", "Bigger", "Biggest"),
            IconSize.values().map { it.label }
        )
        assertEquals(
            listOf("small", "normal", "large", "bigger", "biggest"),
            IconSize.values().map { it.id }
        )
        assertEquals(IconSize.NORMAL, IconSize.DEFAULT)
        assertEquals(IconSize.NORMAL, Look.fromString(null))
        assertEquals(IconSize.NORMAL, Look.fromString(""))
        assertEquals(IconSize.NORMAL, Look.fromString("normal"))
    }

    @Test
    fun parseReadsIdOrLabelAnyCase() {
        for (s in IconSize.values()) {
            assertEquals(s, IconSize.parse(s.id))
            assertEquals(s, IconSize.parse(s.label))
            assertEquals(s, IconSize.parse("  " + s.id.uppercase() + "  "))
            assertEquals(s, IconSize.parse(s.label.uppercase()))
        }
    }

    @Test
    fun badOrMissingValueFallsBackToNormal() {
        assertNull(IconSize.parse(null))
        assertNull(IconSize.parse(""))
        assertNull(IconSize.parse("   "))
        assertNull(IconSize.parse("giant"))
        assertNull(IconSize.parse("huge"))
        assertNull(IconSize.parse("5"))
        assertEquals(IconSize.NORMAL, Look.fromString("giant"))
        assertEquals(IconSize.NORMAL, Look.fromString("42"))
        assertEquals(IconSize.NORMAL, Look.fromString("   "))
        // Nothing is ever hidden or dropped; a bad value is just Normal.
        assertEquals(IconSize.NORMAL, Look.fromString("SMALLEST"))
    }

    @Test
    fun storageRoundTripThroughKeyAndText() {
        // Same steps Prefs uses: write the id under icon_size, read it back.
        val store = HashMap<String, String>()
        for (s in IconSize.values()) {
            store[Look.KEY] = s.id
            assertEquals(s, Look.fromString(store[Look.KEY]))
        }
        // A stored bad value reads back as Normal.
        store[Look.KEY] = "mega"
        assertEquals(IconSize.NORMAL, Look.fromString(store[Look.KEY]))
        store.remove(Look.KEY)
        assertEquals(IconSize.NORMAL, Look.fromString(store[Look.KEY]))
    }

    // ------------------------------------------------------------------ size math

    @Test
    fun computedSizesGrowInOrderForEveryElement() {
        val steps = IconSize.values().toList()
        assertEquals(5, steps.size)
        for (i in 1 until steps.size) {
            val a = steps[i - 1]
            val b = steps[i]
            assertTrue("grid icon grows ${a.label}->${b.label}", b.gridIconDp > a.gridIconDp)
            assertTrue("grid label grows ${a.label}->${b.label}", b.gridLabelSp > a.gridLabelSp)
            assertTrue("grid height grows ${a.label}->${b.label}", b.gridHeightDp > a.gridHeightDp)
            assertTrue("drawer icon grows ${a.label}->${b.label}", b.drawerIconDp > a.drawerIconDp)
            assertTrue("drawer label grows ${a.label}->${b.label}", b.drawerLabelSp > a.drawerLabelSp)
            assertTrue("hidden icon grows ${a.label}->${b.label}", b.hiddenIconDp > a.hiddenIconDp)
            assertTrue("hidden label grows ${a.label}->${b.label}", b.hiddenLabelSp > a.hiddenLabelSp)
        }
    }

    @Test
    fun normalKeepsTodaysSizes() {
        val n = IconSize.NORMAL
        assertEquals(46, n.gridIconDp)
        assertEquals(11.0f, n.gridLabelSp, 0.001f)
        assertEquals(170, n.gridHeightDp)
        assertEquals(44, n.drawerIconDp)
        assertEquals(10.5f, n.drawerLabelSp, 0.001f)
        assertEquals(38, n.hiddenIconDp)
        assertEquals(15.0f, n.hiddenLabelSp, 0.001f)
    }

    @Test
    fun fiveColumnGridAtBiggestSizeFitsNarrowPhone() {
        // Cell math on a 360 dp wide phone: 5 columns, 24 dp side padding, 4 dp gaps.
        assertEquals(64, Look.cellDp(360, 5))
        assertEquals(81, Look.cellDp(360, 4))
        for (s in IconSize.values()) {
            assertTrue("${s.label} fits 5 columns at 360 dp", Look.fitsGrid(s, 360, 5))
            assertTrue("${s.label} fits 4 columns at 360 dp", Look.fitsGrid(s, 360, 4))
        }
        // Biggest still fits a 5-column grid on a 360 dp screen and does not
        // pass the cell width, even with the gaps counted.
        val biggest = IconSize.BIGGEST
        val cell = Look.cellDp(360, 5)
        assertTrue(biggest.gridIconDp <= cell)
        assertTrue(biggest.drawerIconDp <= cell)
        assertEquals(62, biggest.gridIconDp)
        assertEquals(62, biggest.drawerIconDp)
        // Gaps plus cells never pass the screen width.
        val used = cell * 5 + Look.GRID_GAP_DP * 4 + Look.GRID_PAD_DP
        assertTrue("used $used dp <= 360 dp", used <= 360)
    }

    @Test
    fun biggestDoesNotFitAnExtremelyNarrowScreenInFiveColumns() {
        // Honest limit: on a 280 dp screen a 5-column grid at Biggest is too tight.
        assertFalse(Look.fitsGrid(IconSize.BIGGEST, 280, 5))
        // Every size still fits a 4-column grid on a 300 dp screen.
        for (s in IconSize.values()) {
            assertTrue("${s.label} fits 4 columns at 300 dp", Look.fitsGrid(s, 300, 4))
        }
        assertFalse(Look.fitsGrid(IconSize.NORMAL, 360, 0))
    }

    @Test
    fun hiddenListIconNeverWiderThanItsLabelRoom() {
        // The hidden list row is full width with the label beside the icon,
        // so the icon only has to stay modest and grow in order.
        for (s in IconSize.values()) {
            assertTrue(s.hiddenIconDp >= 30)
            assertTrue(s.hiddenIconDp <= 56)
            assertTrue(s.hiddenLabelSp >= 12f)
            assertTrue(s.hiddenLabelSp <= 21f)
        }
    }

    // ------------------------------------------------------------------ backup

    private fun snapshotWithSize(size: IconSize): BackupSnapshot =
        Backup.defaultSnapshot().copy(
            currentMode = Mode.FORGE,
            backgroundOn = false,
            iconSize = size
        )

    @Test
    fun backupRoundTripKeepsIconSize() {
        for (s in IconSize.values()) {
            val snapshot = snapshotWithSize(s)
            val text = Backup.exportText(snapshot, "0.10.0", now)
            val read = Backup.decode(text)
            assertTrue("no skipped names for ${s.label}", read.skipped.isEmpty())
            assertEquals(snapshot, read.snapshot)
            assertEquals(s, read.snapshot!!.iconSize)
        }
    }

    @Test
    fun exportWritesIconSizeAsPlainText() {
        val root = JSONObject(Backup.exportText(snapshotWithSize(IconSize.BIGGER), "0.10.0", now))
        assertEquals("bigger", root.getJSONObject("settings").getString("iconSize"))
    }

    @Test
    fun oldBackupWithoutIconSizeRestoresNormalWithNothingSkipped() {
        val root = JSONObject(Backup.exportText(snapshotWithSize(IconSize.BIGGEST), "0.10.0", now))
        root.put("appVersion", "0.9.0")
        val settings = root.getJSONObject("settings")
        settings.remove("iconSize")
        val read = Backup.decode(root.toString())
        assertTrue("old file skips nothing", read.skipped.isEmpty())
        assertNotNull(read.snapshot)
        assertEquals(IconSize.NORMAL, read.snapshot!!.iconSize)
        assertEquals(Mode.FORGE, read.snapshot!!.currentMode)
        assertEquals(false, read.snapshot!!.backgroundOn)
        // An older file without gestures or hidden settings still restores too.
        settings.remove("gestures")
        settings.remove("hidden")
        val older = Backup.decode(root.toString())
        assertTrue(older.skipped.isEmpty())
        assertEquals(IconSize.NORMAL, older.snapshot!!.iconSize)
    }

    @Test
    fun badIconSizeInFileIsSkippedAndFallsBackToNormal() {
        val root = JSONObject(Backup.exportText(snapshotWithSize(IconSize.LARGE), "0.10.0", now))
        root.getJSONObject("settings").put("iconSize", "giant")
        val read = Backup.decode(root.toString())
        assertNotNull(read.snapshot)
        assertEquals(listOf("iconSize"), read.skipped)
        assertEquals(IconSize.NORMAL, read.snapshot!!.iconSize)
        val msg = Backup.restoredMessage(Backup.counts(read.snapshot!!), read.skipped)
        assertTrue(msg.contains("Skipped unknown settings: iconSize."))

        val root2 = JSONObject(Backup.exportText(snapshotWithSize(IconSize.LARGE), "0.10.0", now))
        root2.getJSONObject("settings").put("iconSize", 3)
        val read2 = Backup.decode(root2.toString())
        assertEquals(listOf("iconSize"), read2.skipped)
        assertEquals(IconSize.NORMAL, read2.snapshot!!.iconSize)

        // A known label with a different case is accepted.
        val root3 = JSONObject(Backup.exportText(snapshotWithSize(IconSize.SMALL), "0.10.0", now))
        root3.getJSONObject("settings").put("iconSize", "BIGGEST")
        val read3 = Backup.decode(root3.toString())
        assertTrue(read3.skipped.isEmpty())
        assertEquals(IconSize.BIGGEST, read3.snapshot!!.iconSize)
    }
}

package com.michaellearns.obsidiancore.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DrawerIndexTest {

    private val apps = listOf(
        AppInfo("Termux", "com.termux"),
        AppInfo("Brave", "com.brave.browser"),
        AppInfo("Zed", "dev.zed"),
        AppInfo("Buffy Drawer", "com.buffy.drawer"),
        AppInfo("Caustic", "com.caustic"),
        AppInfo("3D Viewer", "com.viewer3d"),
        AppInfo("ai chat", "com.aichat")
    )

    private val cats = mapOf(
        "com.termux" to AppCategory.DEV,
        "dev.zed" to AppCategory.DEV,
        "com.caustic" to AppCategory.AUDIO,
        "com.aichat" to AppCategory.AI
    )

    @Test
    fun allAppsAreSortedAZ() {
        val out = DrawerIndex.visible(apps, cats, "", null)
        assertEquals(
            listOf("3D Viewer", "ai chat", "Brave", "Buffy Drawer", "Caustic", "Termux", "Zed"),
            out.map { it.label }
        )
    }

    @Test
    fun categoryChipFiltersApps() {
        assertEquals(listOf("Termux", "Zed"), DrawerIndex.visible(apps, cats, "", AppCategory.DEV).map { it.label })
        assertEquals(listOf("Caustic"), DrawerIndex.visible(apps, cats, "", AppCategory.AUDIO).map { it.label })
        assertEquals(emptyList<String>(), DrawerIndex.visible(apps, cats, "", AppCategory.SHOP).map { it.label })
    }

    @Test
    fun queryFiltersWithinCategory() {
        assertEquals(listOf("Zed"), DrawerIndex.visible(apps, cats, "ze", AppCategory.DEV).map { it.label })
        assertEquals(emptyList<String>(), DrawerIndex.visible(apps, cats, "term", AppCategory.AI).map { it.label })
        assertEquals(listOf("Brave"), DrawerIndex.visible(apps, cats, "browser", null).map { it.label })
    }

    @Test
    fun tagsUseFirstLetterOrHash() {
        assertEquals("T", DrawerIndex.tagFor("Termux"))
        assertEquals("3", DrawerIndex.tagFor("3D Viewer"))
        assertEquals("A", DrawerIndex.tagFor("  ai chat"))
        assertEquals("#", DrawerIndex.tagFor(""))
        assertEquals("#", DrawerIndex.tagFor("!!! "))
    }

    @Test
    fun sectionsGroupByLetterWithHashLast() {
        val extra = apps + AppInfo("!!! bomb", "com.bomb")
        val secs = DrawerIndex.sections(DrawerIndex.visible(extra, cats, "", null))
        assertEquals(listOf("3", "A", "B", "C", "T", "Z", "#"), secs.map { it.tag })
        assertEquals(listOf("Brave", "Buffy Drawer"), secs.first { it.tag == "B" }.apps.map { it.label })
        assertEquals(listOf("3D Viewer"), secs.first { it.tag == "3" }.apps.map { it.label })
        assertEquals(listOf("!!! bomb"), secs.last().apps.map { it.label })
    }

    @Test
    fun emptyInputGivesNoSections() {
        assertEquals(emptyList<DrawerSection>(), DrawerIndex.sections(emptyList()))
        assertEquals(emptyList<AppInfo>(), DrawerIndex.visible(emptyList(), emptyMap(), "", null))
    }

    @Test
    fun categoryParseIsCaseInsensitive() {
        assertEquals(AppCategory.AUDIO, AppCategory.parse(" audio "))
        assertEquals(AppCategory.DEV, AppCategory.parse("Dev"))
        assertNull(AppCategory.parse("games"))
        assertNull(AppCategory.parse(null))
        assertEquals("3D & AUDIO", AppCategory.AUDIO.label)
    }
}

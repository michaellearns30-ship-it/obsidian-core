package com.michaellearns.obsidiancore.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppSearchTest {

    private val apps = listOf(
        AppInfo("Chrome", "com.android.chrome"),
        AppInfo("Camera", "com.oneplus.camera"),
        AppInfo("Clock", "com.oneplus.deskclock"),
        AppInfo("Settings", "com.android.settings"),
        AppInfo("Brave", "com.brave.browser")
    )

    @Test
    fun filterMatchesNameAndPackage() {
        assertEquals(listOf("Camera"), AppSearch.filter(apps, "cam").map { it.label })
        assertEquals(listOf("Clock"), AppSearch.filter(apps, "deskclock").map { it.label })
        assertEquals(listOf("Brave"), AppSearch.filter(apps, "b").map { it.label })
        assertEquals(listOf("Chrome"), AppSearch.filter(apps, "chrome").map { it.label }.take(1))
    }

    @Test
    fun startsWithMatchesComeFirst() {
        val extra = apps + AppInfo("Acme", "com.acme.cam")
        val results = AppSearch.filter(extra, "cam").map { it.label }
        assertEquals(listOf("Camera", "Acme"), results)
    }

    @Test
    fun emptyQueryListsAllAppsAZ() {
        val all = AppSearch.filter(apps, "").map { it.label }
        assertEquals(listOf("Brave", "Camera", "Chrome", "Clock", "Settings"), all)
    }

    @Test
    fun limitIsRespected() {
        assertEquals(2, AppSearch.filter(apps, "", limit = 2).size)
        assertEquals(1, AppSearch.filter(apps, "o", limit = 1).size)
    }

    @Test
    fun findForLaunchPrefersExactThenPrefix() {
        assertEquals("com.android.chrome", AppSearch.findForLaunch(apps, "com.android.chrome")?.pkg)
        assertEquals("com.android.chrome", AppSearch.findForLaunch(apps, "chrome")?.pkg)
        assertEquals("com.android.settings", AppSearch.findForLaunch(apps, "sett")?.pkg)
        assertEquals("Brave", AppSearch.findForLaunch(apps, "rave")?.label)
        assertNull(AppSearch.findForLaunch(apps, "not installed"))
        assertNull(AppSearch.findForLaunch(apps, "   "))
    }
}

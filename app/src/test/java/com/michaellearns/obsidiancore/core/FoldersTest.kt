package com.michaellearns.obsidiancore.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FoldersTest {

    private val now = 1_800_000_000_000L

    private fun app(label: String, pkg: String) = AppInfo(label, pkg)

    private val apps = listOf(
        app("Brave", "com.brave.browser"),
        app("Chrome", "com.android.chrome"),
        app("Maps", "com.google.android.apps.maps"),
        app("Termux", "com.termux")
    )
    private val installed = apps.map { it.pkg }.toSet()

    // ------------------------------------------------------------------ create, rename, change apps, delete

    @Test
    fun createAddsFolderWithNameAndApps() {
        val start = emptyList<Folder>()
        val out = Folders.create(start, "  Tools  ", listOf("com.termux", "com.brave.browser", "com.termux"))
        assertNotNull(out)
        assertEquals(1, out!!.size)
        assertEquals("Tools", out[0].name)
        // Repeats and blanks are dropped, order is kept.
        assertEquals(listOf("com.termux", "com.brave.browser"), out[0].apps)
        // The old list is not changed.
        assertTrue(start.isEmpty())
    }

    @Test
    fun createAllowsAnEmptyFolder() {
        val out = Folders.create(emptyList(), "Empty", emptyList())!!
        assertEquals(1, out.size)
        assertTrue(out[0].apps.isEmpty())
        assertEquals(0, Folders.count(out[0], installed, emptySet()))
        assertEquals("0 apps", Folders.countLabel(Folders.count(out[0], installed, emptySet())))
    }

    @Test
    fun blankOrTooLongNameIsRefused() {
        assertNull(Folders.cleanName(null))
        assertNull(Folders.cleanName(""))
        assertNull(Folders.cleanName("   "))
        assertNull(Folders.cleanName("x".repeat(Folders.MAX_NAME_LEN + 1)))
        assertEquals("x".repeat(Folders.MAX_NAME_LEN), Folders.cleanName("  " + "x".repeat(Folders.MAX_NAME_LEN) + "  "))
        assertNull(Folders.create(emptyList(), "   ", listOf("com.termux")))
        assertNull(Folders.create(emptyList(), null, emptyList()))
        assertNull(Folders.create(emptyList(), "a".repeat(60), emptyList()))
    }

    @Test
    fun tooManyFoldersOrAppsAreCappedAndRefused() {
        var list = emptyList<Folder>()
        for (i in 0 until Folders.MAX_FOLDERS) {
            list = Folders.create(list, "F$i", emptyList())!!
        }
        assertEquals(Folders.MAX_FOLDERS, list.size)
        assertNull(Folders.create(list, "One more", emptyList()))

        val many = (0 until 40).map { "com.app$it" }
        val capped = Folders.create(emptyList(), "Many", many)!!
        assertEquals(Folders.MAX_APPS, capped[0].apps.size)
    }

    @Test
    fun renameKeepsAppsAndOtherFolders() {
        val start = listOf(
            Folder("Tools", listOf("com.termux")),
            Folder("Web", listOf("com.brave.browser"))
        )
        val out = Folders.rename(start, 0, "  Work  ")!!
        assertEquals(listOf("Work", "Web"), out.map { it.name })
        assertEquals(listOf("com.termux"), out[0].apps)
        assertEquals(start[1], out[1])
        // Bad index or bad name changes nothing.
        assertNull(Folders.rename(start, 5, "Work"))
        assertNull(Folders.rename(start, -1, "Work"))
        assertNull(Folders.rename(start, 0, "  "))
        assertNull(Folders.rename(start, 1, "y".repeat(Folders.MAX_NAME_LEN + 1)))
        // Same name is fine (no rename).
        assertEquals(start, Folders.rename(start, 0, "Tools"))
    }

    @Test
    fun changeAppsReplacesListAndDropsRepeats() {
        val start = listOf(
            Folder("Tools", listOf("com.termux")),
            Folder("Web", listOf("com.brave.browser"))
        )
        val out = Folders.changeApps(start, 1, listOf("com.android.chrome", "com.google.android.apps.maps", "com.android.chrome", " "))!!
        assertEquals(listOf("com.android.chrome", "com.google.android.apps.maps"), out[1].apps)
        assertEquals("Web", out[1].name)
        assertEquals(start[0], out[0])
        // Empty list is allowed.
        val empty = Folders.changeApps(start, 0, emptyList())!!
        assertTrue(empty[0].apps.isEmpty())
        assertNull(Folders.changeApps(start, 4, listOf("com.termux")))
    }

    @Test
    fun deleteRemovesOnlyThatFolder() {
        val start = listOf(
            Folder("Tools", listOf("com.termux")),
            Folder("Web", listOf("com.brave.browser")),
            Folder("Maps", listOf("com.google.android.apps.maps"))
        )
        val out = Folders.delete(start, 1)
        assertEquals(listOf("Tools", "Maps"), out.map { it.name })
        assertEquals(listOf("com.termux"), out[0].apps)
        // Deleting the same index again does nothing bad; a bad index returns the list as is.
        assertEquals(start, Folders.delete(start, 9))
        assertEquals(start, Folders.delete(start, -1))
        // The deleted folder's app is still installed and is a single app again.
        val remaining = Folders.delete(start, 1)
        assertEquals(
            listOf("com.brave.browser", "com.android.chrome"),
            Folders.singleApps(apps, remaining).map { it.pkg }
        )
    }

    @Test
    fun sameAppInTwoFoldersIsAllowed() {
        val a = Folders.create(emptyList(), "Web", listOf("com.brave.browser"))!!
        val b = Folders.create(a, "Favs", listOf("com.brave.browser", "com.termux"))!!
        assertEquals(2, b.size)
        assertEquals(listOf("com.brave.browser"), b[0].apps)
        assertEquals(listOf("com.brave.browser", "com.termux"), b[1].apps)
        assertEquals(setOf("com.brave.browser", "com.termux"), Folders.memberPkgs(b))
        // The app shows in both folder pages and is not a single app.
        val hidden = emptySet<String>()
        assertEquals(listOf("com.brave.browser"), Folders.visiblePkgs(b[0], installed, hidden))
        assertEquals(listOf("com.brave.browser", "com.termux"), Folders.visiblePkgs(b[1], installed, hidden))
        assertEquals(listOf("com.android.chrome", "com.google.android.apps.maps"), Folders.singleApps(apps, b).map { it.pkg })
    }

    // ------------------------------------------------------------------ hidden and uninstalled apps

    @Test
    fun hiddenAppInFolderStaysHiddenAndIsNotCounted() {
        val folder = Folder("Web", listOf("com.brave.browser", "com.android.chrome", "com.termux"))
        val hidden = setOf("com.android.chrome")
        val shown = Folders.visiblePkgs(folder, installed, hidden)
        assertEquals(listOf("com.brave.browser", "com.termux"), shown)
        assertEquals(2, Folders.count(folder, installed, hidden))
        assertEquals("2 apps", Folders.countLabel(2))
        assertEquals(listOf("Brave", "Termux"), Folders.visibleApps(folder, apps, hidden).map { it.label })
    }

    @Test
    fun allHiddenFolderShowsZeroAndEmptyPage() {
        val folder = Folder("Web", listOf("com.brave.browser", "com.android.chrome"))
        val hidden = setOf("com.brave.browser", "com.android.chrome")
        assertEquals(0, Folders.count(folder, installed, hidden))
        assertEquals("0 apps", Folders.countLabel(0))
        assertTrue(Folders.visiblePkgs(folder, installed, hidden).isEmpty())
        assertTrue(Folders.visibleApps(folder, apps, hidden).isEmpty())
        // A genuinely empty folder says the same.
        assertEquals("Nothing to show here.", Folders.EMPTY_PAGE_MESSAGE)
    }

    @Test
    fun uninstalledAppInFolderIsLeftOutWithoutCrash() {
        val folder = Folder("Mixed", listOf("com.gone.app", "com.termux", "com.also.gone"))
        assertEquals(listOf("com.termux"), Folders.visiblePkgs(folder, installed, emptySet()))
        assertEquals(1, Folders.count(folder, installed, emptySet()))
        assertEquals("1 app", Folders.countLabel(1))
        assertEquals(listOf("Termux"), Folders.visibleApps(folder, apps, emptySet()).map { it.label })
        // A folder where every app is uninstalled counts zero and shows nothing.
        val gone = Folder("Old", listOf("com.gone.app"))
        assertEquals(0, Folders.count(gone, installed, emptySet()))
        assertTrue(Folders.visibleApps(gone, apps, emptySet()).isEmpty())
    }

    // ------------------------------------------------------------------ drawer and search

    @Test
    fun drawerShowsSingleAppsOutsideFoldersAndSearchFindsFolderApps() {
        val folders = listOf(
            Folder("Tools", listOf("com.termux")),
            Folder("Web", listOf("com.brave.browser", "com.android.chrome"))
        )
        val hidden = emptySet<String>()
        val allVisible = HiddenApps.filter(apps, hidden)
        // The drawer grid (ALL, no query) shows only the single apps.
        val grid = DrawerIndex.visible(Folders.singleApps(allVisible, folders), emptyMap(), "", null)
        assertEquals(listOf("Maps"), grid.map { it.label })
        // Drawer search searches every visible app, so it finds an app inside a folder.
        val hits = DrawerIndex.visible(allVisible, emptyMap(), "term", null)
        assertEquals(listOf("com.termux"), hits.map { it.pkg })
        val hits2 = DrawerIndex.visible(allVisible, emptyMap(), "brave", null)
        assertEquals(listOf("com.brave.browser"), hits2.map { it.pkg })
        // A hidden app in a folder is not found by search either.
        val withHidden = HiddenApps.filter(apps, setOf("com.termux"))
        assertTrue(DrawerIndex.visible(withHidden, emptyMap(), "term", null).isEmpty())
    }

    // ------------------------------------------------------------------ backup

    private fun snapshotWithFolders(folders: List<Folder>): BackupSnapshot =
        Backup.defaultSnapshot().copy(currentMode = Mode.FORGE, folders = folders)

    @Test
    fun backupRoundTripKeepsFolders() {
        val folders = listOf(
            Folder("Tools", listOf("com.termux", "com.brave.browser")),
            Folder("Kids", listOf("com.termux")),
            Folder("Empty", emptyList())
        )
        val snapshot = snapshotWithFolders(folders)
        val text = Backup.exportText(snapshot, "0.11.0", now)
        val read = Backup.decode(text)
        assertTrue("nothing skipped", read.skipped.isEmpty())
        assertEquals(snapshot, read.snapshot)
        assertEquals(folders, read.snapshot!!.folders)
        val root = JSONObject(text)
        val arr = root.getJSONObject("settings").getJSONArray("folders")
        assertEquals(3, arr.length())
        assertEquals("Tools", arr.getJSONObject(0).getString("name"))
        assertEquals("com.termux", arr.getJSONObject(0).getJSONArray("apps").getString(0))
    }

    @Test
    fun oldBackupWithoutFoldersRestoresNoFoldersNothingSkipped() {
        val root = JSONObject(Backup.exportText(snapshotWithFolders(listOf(Folder("Tools", listOf("com.termux")))), "0.11.0", now))
        root.put("appVersion", "0.10.0")
        root.getJSONObject("settings").remove("folders")
        val read = Backup.decode(root.toString())
        assertTrue("old file skips nothing", read.skipped.isEmpty())
        assertNotNull(read.snapshot)
        assertTrue(read.snapshot!!.folders.isEmpty())
    }

    @Test
    fun badFoldersInFileAreSkippedAndTheRestRestores() {
        fun base(): JSONObject =
            JSONObject(Backup.exportText(snapshotWithFolders(listOf(Folder("Tools", listOf("com.termux")))), "0.11.0", now))

        // Not a list at all.
        val notList = base().apply { getJSONObject("settings").put("folders", "Tools") }
        val r1 = Backup.decode(notList.toString())
        assertEquals(listOf("folders"), r1.skipped)
        assertTrue(r1.snapshot!!.folders.isEmpty())

        // A good folder next to bad entries: good one keeps, bad one is skipped.
        val mixed = base()
        val arr = org.json.JSONArray()
        arr.put(JSONObject().apply { put("name", "  "); put("apps", org.json.JSONArray()) })
        arr.put(JSONObject().apply {
            put("name", "Good")
            put("apps", org.json.JSONArray(listOf("com.termux", 7)))
        })
        mixed.getJSONObject("settings").put("folders", arr)
        val r2 = Backup.decode(mixed.toString())
        assertEquals(listOf("folders"), r2.skipped)
        assertEquals(listOf("Good"), r2.snapshot!!.folders.map { it.name })
        assertEquals(listOf("com.termux"), r2.snapshot!!.folders[0].apps)

        // Too-long folder name is skipped.
        val long = base()
        long.getJSONObject("settings").put("folders", org.json.JSONArray(listOf(
            JSONObject().apply {
                put("name", "z".repeat(Folders.MAX_NAME_LEN + 1))
                put("apps", org.json.JSONArray())
            }
        )))
        val r3 = Backup.decode(long.toString())
        assertEquals(listOf("folders"), r3.skipped)
        assertTrue(r3.snapshot!!.folders.isEmpty())
    }
}

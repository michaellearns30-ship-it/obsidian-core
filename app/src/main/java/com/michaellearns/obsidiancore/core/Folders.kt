package com.michaellearns.obsidiancore.core

/** One folder: a name and the package names of the apps it holds, in the order picked. */
data class Folder(val name: String, val apps: List<String>)

/**
 * Pure folder rules (v0.11.0). No Android code.
 *
 * A folder is just a name and a list of package names. The apps stay installed
 * and normal; folders only change how the drawer shows them. An app can sit in
 * more than one folder. A hidden app in a folder stays hidden: it is not shown
 * and not counted. A folder that names an app that is no longer installed
 * simply shows the apps it still has.
 */
object Folders {
    const val MAX_NAME_LEN = 24
    const val MAX_APPS = 24
    const val MAX_FOLDERS = 20
    const val EMPTY_PAGE_MESSAGE = "Nothing to show here."

    /** Trimmed name, or null when it is blank or too long. */
    fun cleanName(raw: String?): String? {
        val t = raw?.trim() ?: return null
        if (t.isEmpty()) return null
        if (t.length > MAX_NAME_LEN) return null
        return t
    }

    /** Package list without blanks or repeats, capped. */
    fun cleanApps(raw: List<String>): List<String> =
        raw.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_APPS)

    /** New folder at the end of the list, or null when the name is bad or the list is full. */
    fun create(folders: List<Folder>, name: String?, apps: List<String>): List<Folder>? {
        val n = cleanName(name) ?: return null
        if (folders.size >= MAX_FOLDERS) return null
        return folders + Folder(n, cleanApps(apps))
    }

    /** Rename the folder at [index]. Null when the index or the name is bad. */
    fun rename(folders: List<Folder>, index: Int, name: String?): List<Folder>? {
        if (index !in folders.indices) return null
        val n = cleanName(name) ?: return null
        return folders.mapIndexed { i, f -> if (i == index) f.copy(name = n) else f }
    }

    /** Replace the apps of the folder at [index]. Null when the index is bad. */
    fun changeApps(folders: List<Folder>, index: Int, apps: List<String>): List<Folder>? {
        if (index !in folders.indices) return null
        val cleaned = cleanApps(apps)
        return folders.mapIndexed { i, f -> if (i == index) f.copy(apps = cleaned) else f }
    }

    /** Remove the folder at [index]. The apps themselves are never touched. */
    fun delete(folders: List<Folder>, index: Int): List<Folder> {
        if (index !in folders.indices) return folders
        return folders.filterIndexed { i, _ -> i != index }
    }

    /** Every package that sits in at least one folder. */
    fun memberPkgs(folders: List<Folder>): Set<String> =
        folders.flatMap { it.apps }.toSet()

    /**
     * Packages a folder really shows: installed (present in [installed]) and
     * not hidden. Order follows the folder.
     */
    fun visiblePkgs(folder: Folder, installed: Set<String>, hidden: Set<String>): List<String> =
        folder.apps.filter { it in installed && it !in hidden }

    /** Number shown on the folder row and in Settings. Hidden and uninstalled apps do not count. */
    fun count(folder: Folder, installed: Set<String>, hidden: Set<String>): Int =
        visiblePkgs(folder, installed, hidden).size

    /** "0 apps", "1 app", "3 apps". */
    fun countLabel(n: Int): String = if (n == 1) "1 app" else "$n apps"

    /**
     * Apps for the folder page, in folder order. Missing (uninstalled) apps are
     * left out; hidden apps are left out.
     */
    fun visibleApps(folder: Folder, apps: List<AppInfo>, hidden: Set<String>): List<AppInfo> {
        val byPkg = apps.associateBy { it.pkg }
        return visiblePkgs(folder, byPkg.keys, hidden).mapNotNull { byPkg[it] }
    }

    /**
     * Apps shown as single apps in the drawer grid: everything that is not in
     * any folder. An app in two folders is still removed only once.
     */
    fun singleApps(apps: List<AppInfo>, folders: List<Folder>): List<AppInfo> {
        val members = memberPkgs(folders)
        return apps.filter { it.pkg !in members }
    }
}

package com.michaellearns.obsidiancore.core

import org.json.JSONArray
import org.json.JSONObject

/** Pinned grid and dock for one mode. */
data class ModeLists(val pins: List<String>, val dock: List<String>)

/** The MCP vault settings that are part of a backup. The MCP token is never included. */
data class VaultBackup(
    val master: Boolean,
    val link: Boolean,
    val toolAllowed: Map<String, Boolean>,
    val toolPermissions: Map<String, ToolPermission>,
    val pauseAllUntil: Long,
    val pauses: Map<String, Long>
)

/** The floating MCP dot on/off and its saved place. */
data class FloatingBackup(val enabled: Boolean, val x: Int, val y: Int)

/** The hidden apps and the salted PIN hash + salt. The PIN digits are never stored. */
data class HiddenBackup(
    val apps: Set<String> = emptySet(),
    val pinHash: String = "",
    val pinSalt: String = ""
)

/** Everything a backup file holds. */
data class BackupSnapshot(
    val currentMode: Mode,
    val modes: Map<Mode, ModeLists>,
    val categories: Map<String, AppCategory>,
    val vault: VaultBackup,
    val floating: FloatingBackup,
    val backgroundOn: Boolean,
    val handsOn: Boolean,
    val gestures: Map<GestureTrigger, GestureAction> = emptyMap(),
    val hidden: HiddenBackup = HiddenBackup(),
    val iconSize: IconSize = IconSize.NORMAL,
    val folders: List<Folder> = emptyList()
)

/** What the restore message counts. */
data class BackupCounts(val modes: Int, val pins: Int, val categories: Int)

/**
 * Result of reading a backup file. snapshot is null when the text is not an
 * Obsidian Core backup. skipped names any settings that were not understood
 * (unknown key, unknown tool id or a wrong value type); they are left alone.
 */
data class BackupRead(val snapshot: BackupSnapshot?, val skipped: List<String>)

/**
 * Backup and restore (v0.7.0): pure JSON rules, no Android code.
 *
 * Export writes one JSON object with every setting Mike can change. Import
 * checks the file is an Obsidian Core backup with a version field, applies
 * known settings, and skips anything unknown instead of crashing.
 * Notes are not part of the backup and the file says so.
 */
object Backup {
    const val APP_ID = "obsidian-core"
    const val BACKUP_VERSION = 1
    const val INVALID_MESSAGE = "That file is not an Obsidian Core backup."
    const val CONFIRM_MESSAGE = "This replaces your current settings. Continue?"
    const val NOTES_NOTE = "Notes are not included in this backup."

    private val SETTINGS_KEYS = setOf(
        "currentMode", "modes", "categories", "vault",
        "floatingButton", "backgroundListening", "buffyHands", "gestures", "hidden", "iconSize",
        "folders"
    )
    private val VAULT_KEYS = setOf(
        "master", "link", "toolAllowed", "toolPermissions", "pauseAllUntil", "pauses"
    )

    /** Default vault settings, used for any part missing from an older backup file. */
    fun defaultVault(): VaultBackup = VaultBackup(
        master = true,
        link = true,
        toolAllowed = ToolCatalog.tools.associate { it.id to true },
        toolPermissions = ToolCatalog.defaultPermissions(),
        pauseAllUntil = 0L,
        pauses = emptyMap()
    )

    fun defaultSnapshot(): BackupSnapshot = BackupSnapshot(
        currentMode = Mode.HOME,
        modes = Mode.values().associateWith { ModeLists(emptyList(), emptyList()) },
        categories = emptyMap(),
        vault = defaultVault(),
        floating = FloatingBackup(enabled = true, x = -1, y = -1),
        backgroundOn = true,
        handsOn = false
    )

    /** Build the backup JSON object. appVersion is the launcher version that wrote it. */
    fun export(snapshot: BackupSnapshot, appVersion: String, now: Long): JSONObject {
        val root = JSONObject()
        root.put("app", APP_ID)
        root.put("backup", true)
        root.put("version", BACKUP_VERSION)
        root.put("appVersion", appVersion)
        root.put("exportedAt", now)

        val notes = JSONObject()
        notes.put("included", false)
        notes.put("note", NOTES_NOTE)
        root.put("notes", notes)

        val s = JSONObject()
        s.put("currentMode", snapshot.currentMode.name)

        val modes = JSONObject()
        for (m in Mode.values()) {
            val ml = snapshot.modes[m] ?: ModeLists(emptyList(), emptyList())
            val mo = JSONObject()
            mo.put("pins", JSONArray(ml.pins))
            mo.put("dock", JSONArray(ml.dock))
            modes.put(m.name, mo)
        }
        s.put("modes", modes)

        val cats = JSONObject()
        for ((pkg, cat) in snapshot.categories) cats.put(pkg, cat.id)
        s.put("categories", cats)

        val v = JSONObject()
        v.put("master", snapshot.vault.master)
        v.put("link", snapshot.vault.link)
        val allow = JSONObject()
        for ((id, on) in snapshot.vault.toolAllowed) allow.put(id, on)
        v.put("toolAllowed", allow)
        val perms = JSONObject()
        for ((id, p) in snapshot.vault.toolPermissions) perms.put(id, p.name)
        v.put("toolPermissions", perms)
        v.put("pauseAllUntil", snapshot.vault.pauseAllUntil)
        val pauses = JSONObject()
        for ((id, until) in snapshot.vault.pauses) if (until > 0L) pauses.put(id, until)
        v.put("pauses", pauses)
        s.put("vault", v)

        val f = JSONObject()
        f.put("enabled", snapshot.floating.enabled)
        f.put("x", snapshot.floating.x)
        f.put("y", snapshot.floating.y)
        s.put("floatingButton", f)

        s.put("backgroundListening", snapshot.backgroundOn)
        s.put("buffyHands", snapshot.handsOn)

        val g = JSONObject()
        for (t in GestureTrigger.values()) {
            g.put(t.key, Gestures.encode(snapshot.gestures[t]))
        }
        s.put("gestures", g)

        val h = JSONObject()
        h.put("apps", JSONArray(snapshot.hidden.apps.sorted()))
        h.put("pinHash", snapshot.hidden.pinHash)
        h.put("pinSalt", snapshot.hidden.pinSalt)
        s.put("hidden", h)
        s.put("iconSize", snapshot.iconSize.id)

        val fArr = JSONArray()
        for (folder in snapshot.folders) {
            val fo = JSONObject()
            fo.put("name", folder.name)
            fo.put("apps", JSONArray(folder.apps))
            fArr.put(fo)
        }
        s.put("folders", fArr)
        root.put("settings", s)
        return root
    }

    /** Friendly JSON text for the exported file. */
    fun exportText(snapshot: BackupSnapshot, appVersion: String, now: Long): String =
        export(snapshot, appVersion, now).toString(2)

    /**
     * Read backup text. Returns snapshot null for a bad, empty or foreign file
     * (including a file with no version field). Never throws.
     */
    fun decode(text: String?): BackupRead {
        val invalid = BackupRead(null, emptyList())
        if (text.isNullOrBlank()) return invalid
        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            return invalid
        }
        if (root.optString("app", "") != APP_ID) return invalid
        if (root.optBoolean("backup", false) != true) return invalid
        val versionRaw = root.opt("version")
        if (versionRaw !is Number) return invalid
        val version = try {
            versionRaw.toDouble().toInt()
        } catch (e: Exception) {
            return invalid
        }
        if (version < 1) return invalid
        val s = root.optJSONObject("settings") ?: return invalid

        val skipped = ArrayList<String>()
        for (k in s.keys()) if (k !in SETTINGS_KEYS) skipped.add(k)

        val base = defaultSnapshot()

        // current mode
        var currentMode = base.currentMode
        if (s.has("currentMode")) {
            val m = Mode.parse(s.optString("currentMode", ""))
            if (m != null) currentMode = m else skipped.add("currentMode")
        }

        // pins and dock per mode
        val modesOut = LinkedHashMap<Mode, ModeLists>()
        val modesObj = s.optJSONObject("modes")
        if (s.has("modes") && modesObj == null) skipped.add("modes")
        val modeNames = Mode.values().map { it.name }.toSet()
        if (modesObj != null) {
            for (k in modesObj.keys()) if (k !in modeNames) skipped.add("modes.$k")
        }
        for (m in Mode.values()) {
            if (modesObj == null || !modesObj.has(m.name)) {
                modesOut[m] = ModeLists(emptyList(), emptyList())
                continue
            }
            val entry = modesObj.optJSONObject(m.name)
            if (entry == null) {
                skipped.add("modes.${m.name}")
                modesOut[m] = ModeLists(emptyList(), emptyList())
                continue
            }
            val pins = readStringList(entry, "pins")
            if (pins == null) {
                if (entry.has("pins")) skipped.add("modes.${m.name}.pins")
            }
            val dock = readStringList(entry, "dock")
            if (dock == null) {
                if (entry.has("dock")) skipped.add("modes.${m.name}.dock")
            }
            for (k in entry.keys()) {
                if (k != "pins" && k != "dock") skipped.add("modes.${m.name}.$k")
            }
            modesOut[m] = ModeLists(
                pins ?: emptyList(),
                dock ?: emptyList()
            )
        }

        // categories
        val catsOut = LinkedHashMap<String, AppCategory>()
        val catsObj = s.optJSONObject("categories")
        if (s.has("categories") && catsObj == null) skipped.add("categories")
        if (catsObj != null) {
            for (pkg in catsObj.keys()) {
                val raw = catsObj.opt(pkg)
                val cat = if (raw is String) AppCategory.parse(raw) else null
                if (cat != null) catsOut[pkg] = cat else skipped.add("categories.$pkg")
            }
        }

        // vault
        val vault = readVault(s, skipped)

        // floating button
        var floating = base.floating
        val fObj = s.optJSONObject("floatingButton")
        if (s.has("floatingButton") && fObj == null) skipped.add("floatingButton")
        if (fObj != null) {
            for (k in fObj.keys()) if (k != "enabled" && k != "x" && k != "y") skipped.add("floatingButton.$k")
            val enabled = readBool(fObj, "enabled")
            if (fObj.has("enabled") && enabled == null) skipped.add("floatingButton.enabled")
            val x = readInt(fObj, "x")
            if (fObj.has("x") && x == null) skipped.add("floatingButton.x")
            val y = readInt(fObj, "y")
            if (fObj.has("y") && y == null) skipped.add("floatingButton.y")
            floating = FloatingBackup(
                enabled = enabled ?: base.floating.enabled,
                x = x ?: base.floating.x,
                y = y ?: base.floating.y
            )
        }

        // background listening
        var backgroundOn = base.backgroundOn
        if (s.has("backgroundListening")) {
            val b = readBool(s, "backgroundListening")
            if (b != null) backgroundOn = b else skipped.add("backgroundListening")
        }

        // Buffy Hands
        var handsOn = base.handsOn
        if (s.has("buffyHands")) {
            val b = readBool(s, "buffyHands")
            if (b != null) handsOn = b else skipped.add("buffyHands")
        }

        // gestures (missing in a v0.7.0 backup: keep the Off defaults, nothing skipped)
        val gesturesOut = LinkedHashMap<GestureTrigger, GestureAction>()
        val gObj = s.optJSONObject("gestures")
        if (s.has("gestures") && gObj == null) skipped.add("gestures")
        if (gObj != null) {
            val knownTriggers = GestureTrigger.values().map { it.key }.toSet()
            for (k in gObj.keys()) if (k !in knownTriggers) skipped.add("gestures.$k")
            for (t in GestureTrigger.values()) {
                if (!gObj.has(t.key)) continue
                val raw = gObj.opt(t.key)
                if (raw !is String) {
                    skipped.add("gestures.${t.key}")
                    continue
                }
                if (raw.isBlank()) continue
                val action = Gestures.decode(raw)
                if (action != null) gesturesOut[t] = action else skipped.add("gestures.${t.key}")
            }
        }

        // hidden apps and PIN record (missing in a v0.8.0 backup: nothing hidden, no PIN, nothing skipped)
        var hiddenOut = HiddenBackup()
        val hObj = s.optJSONObject("hidden")
        if (s.has("hidden") && hObj == null) skipped.add("hidden")
        if (hObj != null) {
            for (k in hObj.keys()) {
                if (k != "apps" && k != "pinHash" && k != "pinSalt") skipped.add("hidden.$k")
            }
            val hiddenAppsOut = LinkedHashSet<String>()
            val appsArr = hObj.optJSONArray("apps")
            if (hObj.has("apps") && appsArr == null) skipped.add("hidden.apps")
            if (appsArr != null) {
                for (i in 0 until appsArr.length()) {
                    val v = appsArr.opt(i)
                    if (v is String && v.isNotBlank()) hiddenAppsOut.add(v.trim()) else skipped.add("hidden.apps")
                }
            }
            var pinHash = ""
            var pinSalt = ""
            val rawHash = hObj.opt("pinHash")
            val rawSalt = hObj.opt("pinSalt")
            if (hObj.has("pinHash") && rawHash !is String) skipped.add("hidden.pinHash")
            if (hObj.has("pinSalt") && rawSalt !is String) skipped.add("hidden.pinSalt")
            val hashText = if (rawHash is String) rawHash.trim() else ""
            val saltText = if (rawSalt is String) rawSalt.trim() else ""
            if (hashText.isNotEmpty() || saltText.isNotEmpty()) {
                val rec = PinRecord(hashText, saltText)
                if (Hidden.validRecord(rec)) {
                    pinHash = hashText
                    pinSalt = saltText
                } else {
                    if (hashText.isNotEmpty()) skipped.add("hidden.pinHash")
                    if (saltText.isNotEmpty()) skipped.add("hidden.pinSalt")
                }
            }
            hiddenOut = HiddenBackup(hiddenAppsOut, pinHash, pinSalt)
        }

        // icon size (missing in a v0.9.0 backup: Normal, nothing skipped)
        var iconSize = base.iconSize
        if (s.has("iconSize")) {
            val raw = s.opt("iconSize")
            val parsed = if (raw is String) IconSize.parse(raw) else null
            if (parsed != null) iconSize = parsed else skipped.add("iconSize")
        }

        // folders (missing in a v0.10.0 backup: no folders, nothing skipped)
        val foldersOut = ArrayList<Folder>()
        if (s.has("folders")) {
            val arr = s.optJSONArray("folders")
            if (arr == null) {
                skipped.add("folders")
            } else {
                for (i in 0 until arr.length()) {
                    val fo = arr.optJSONObject(i)
                    val name = if (fo != null) Folders.cleanName(fo.optString("name", "")) else null
                    if (fo == null || name == null) {
                        skipped.add("folders")
                        continue
                    }
                    val appsArr = fo.optJSONArray("apps")
                    if (fo.has("apps") && appsArr == null) skipped.add("folders")
                    val pkgList = ArrayList<String>()
                    if (appsArr != null) {
                        for (j in 0 until appsArr.length()) {
                            val v = appsArr.opt(j)
                            if (v is String) pkgList.add(v) else skipped.add("folders")
                        }
                    }
                    if (foldersOut.size < Folders.MAX_FOLDERS) {
                        foldersOut.add(Folder(name, Folders.cleanApps(pkgList)))
                    }
                }
            }
        }

        val snapshot = BackupSnapshot(
            currentMode = currentMode,
            modes = modesOut,
            categories = catsOut,
            vault = vault,
            floating = floating,
            backgroundOn = backgroundOn,
            handsOn = handsOn,
            gestures = gesturesOut,
            hidden = hiddenOut,
            iconSize = iconSize,
            folders = foldersOut
        )
        return BackupRead(snapshot, skipped.distinct())
    }

    /** Counts shown in the restore message. Pins include grid pins and dock apps. */
    fun counts(snapshot: BackupSnapshot): BackupCounts = BackupCounts(
        modes = Mode.values().size,
        pins = snapshot.modes.values.sumOf { it.pins.size + it.dock.size },
        categories = snapshot.categories.size
    )

    /** "Restored 3 modes, 27 pins, 12 categories, vault settings." plus any skipped names. */
    fun restoredMessage(counts: BackupCounts, skipped: List<String> = emptyList()): String {
        var msg = "Restored ${counts.modes} modes, ${counts.pins} pins, ${counts.categories} categories, vault settings."
        if (skipped.isNotEmpty()) {
            msg += " Skipped unknown settings: ${skipped.joinToString(", ")}."
        }
        return msg
    }

    // ------------------------------------------------------------------ helpers

    private fun readVault(s: JSONObject, skipped: ArrayList<String>): VaultBackup {
        val base = defaultVault()
        val v = s.optJSONObject("vault")
        if (s.has("vault") && v == null) {
            skipped.add("vault")
            return base
        }
        if (v == null) return base

        for (k in v.keys()) if (k !in VAULT_KEYS) skipped.add("vault.$k")

        var master = base.master
        if (v.has("master")) {
            val b = readBool(v, "master")
            if (b != null) master = b else skipped.add("vault.master")
        }
        var link = base.link
        if (v.has("link")) {
            val b = readBool(v, "link")
            if (b != null) link = b else skipped.add("vault.link")
        }

        val knownTools = ToolCatalog.tools.map { it.id }.toSet()

        // Per-tool checkbox (true = checked). Missing tool id keeps the default (checked).
        val allowedOut = LinkedHashMap<String, Boolean>()
        allowedOut.putAll(base.toolAllowed)
        val allowObj = v.optJSONObject("toolAllowed")
        if (v.has("toolAllowed") && allowObj == null) skipped.add("vault.toolAllowed")
        if (allowObj != null) {
            for (id in allowObj.keys()) {
                if (id !in knownTools) {
                    skipped.add("vault.toolAllowed.$id")
                    continue
                }
                val b = if (allowObj.opt(id) is Boolean) allowObj.optBoolean(id) else null
                if (b != null) allowedOut[id] = b else skipped.add("vault.toolAllowed.$id")
            }
        }

        // Per-tool setting: Allowed, Ask me or Blocked.
        val permsOut = LinkedHashMap<String, ToolPermission>()
        permsOut.putAll(base.toolPermissions)
        val permObj = v.optJSONObject("toolPermissions")
        if (v.has("toolPermissions") && permObj == null) skipped.add("vault.toolPermissions")
        if (permObj != null) {
            for (id in permObj.keys()) {
                if (id !in knownTools) {
                    skipped.add("vault.toolPermissions.$id")
                    continue
                }
                val raw = permObj.opt(id)
                val p = if (raw is String) ToolPermission.parse(raw) else null
                if (p != null) permsOut[id] = p else skipped.add("vault.toolPermissions.$id")
            }
        }

        var pauseAll = base.pauseAllUntil
        if (v.has("pauseAllUntil")) {
            val n = readLong(v, "pauseAllUntil")
            if (n != null) pauseAll = n.coerceAtLeast(0L) else skipped.add("vault.pauseAllUntil")
        }

        val pausesOut = LinkedHashMap<String, Long>()
        val pausesObj = v.optJSONObject("pauses")
        if (v.has("pauses") && pausesObj == null) skipped.add("vault.pauses")
        if (pausesObj != null) {
            for (id in pausesObj.keys()) {
                if (id !in knownTools) {
                    skipped.add("vault.pauses.$id")
                    continue
                }
                val n = readLong(pausesObj, id)
                if (n != null) {
                    if (n > 0L) pausesOut[id] = n
                } else {
                    skipped.add("vault.pauses.$id")
                }
            }
        }

        return VaultBackup(
            master = master,
            link = link,
            toolAllowed = allowedOut,
            toolPermissions = permsOut,
            pauseAllUntil = pauseAll,
            pauses = pausesOut
        )
    }

    private fun readStringList(o: JSONObject, key: String): List<String>? {
        val arr = o.optJSONArray(key) ?: return null
        val out = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val v = arr.opt(i)
            if (v !is String) return null
            if (v.isNotBlank()) out.add(v)
        }
        return out
    }

    private fun readBool(o: JSONObject, key: String): Boolean? =
        if (o.opt(key) is Boolean) o.optBoolean(key) else null

    private fun readInt(o: JSONObject, key: String): Int? {
        val v = o.opt(key)
        if (v !is Number) return null
        val d = v.toDouble()
        if (d != Math.floor(d) || d < Int.MIN_VALUE || d > Int.MAX_VALUE) return null
        return d.toInt()
    }

    private fun readLong(o: JSONObject, key: String): Long? {
        val v = o.opt(key)
        if (v !is Number) return null
        val d = v.toDouble()
        if (d != Math.floor(d)) return null
        return v.toLong()
    }
}

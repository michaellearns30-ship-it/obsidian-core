package com.michaellearns.obsidiancore

import android.content.Context
import android.content.SharedPreferences
import com.michaellearns.obsidiancore.core.AppCategory
import com.michaellearns.obsidiancore.core.Backup
import com.michaellearns.obsidiancore.core.BackupSnapshot
import com.michaellearns.obsidiancore.core.FloatingBackup
import com.michaellearns.obsidiancore.core.GestureAction
import com.michaellearns.obsidiancore.core.GestureTrigger
import com.michaellearns.obsidiancore.core.Gestures
import com.michaellearns.obsidiancore.core.Hidden
import com.michaellearns.obsidiancore.core.Folder
import com.michaellearns.obsidiancore.core.Folders
import com.michaellearns.obsidiancore.core.IconSize
import com.michaellearns.obsidiancore.core.Look
import com.michaellearns.obsidiancore.core.HiddenBackup
import com.michaellearns.obsidiancore.core.PinLock
import com.michaellearns.obsidiancore.core.PinRecord
import com.michaellearns.obsidiancore.core.PinTries
import com.michaellearns.obsidiancore.core.ModeLists
import com.michaellearns.obsidiancore.core.VaultBackup
import com.michaellearns.obsidiancore.core.BuffyHands
import com.michaellearns.obsidiancore.core.McpDot
import com.michaellearns.obsidiancore.core.McpPoll
import com.michaellearns.obsidiancore.core.Mode
import com.michaellearns.obsidiancore.core.ToolCatalog
import com.michaellearns.obsidiancore.core.ToolPermission
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class LogEntry(
    val ts: Long,
    val tool: String,
    val args: String,
    val status: String,
    val text: String,
    val from: String
)

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("obsidian_core", Context.MODE_PRIVATE)

    // ---- mode ----
    fun mode(): Mode = Mode.parse(sp.getString("mode", null)) ?: Mode.HOME
    fun setMode(mode: Mode) {
        sp.edit().putString("mode", mode.name).apply()
    }

    // ---- MCP tool permissions ----
    fun permission(toolId: String): ToolPermission? {
        val parsed = ToolPermission.parse(sp.getString("tool_$toolId", null))
        if (parsed != null) return parsed
        return ToolCatalog.find(toolId)?.defaultPermission
    }

    fun setPermission(toolId: String, permission: ToolPermission) {
        sp.edit().putString("tool_$toolId", permission.name).apply()
    }

    fun allPermissions(): Map<String, ToolPermission> =
        ToolCatalog.tools.associate { it.id to (permission(it.id) ?: ToolPermission.BLOCKED) }

    // ---- MCP permissions vault (v0.3.0) ----
    fun mcpMaster(): Boolean = sp.getBoolean("mcp_master", true)
    fun setMcpMaster(on: Boolean) {
        sp.edit().putBoolean("mcp_master", on).apply()
    }

    // One value for the vault switch, the home chip and the floating dot.
    fun mcpLink(): Boolean = sp.getBoolean(McpDot.LINK_KEY, true)
    fun setMcpLink(on: Boolean) {
        sp.edit().putBoolean(McpDot.LINK_KEY, on).apply()
    }
    fun toggleMcpLink(): Boolean = McpDot.toggleLink({ mcpLink() }, { setMcpLink(it) })

    // ---- floating MCP dot (v0.4.0) ----
    fun dotEnabled(): Boolean = sp.getBoolean(McpDot.ENABLED_KEY, true)
    fun setDotEnabled(on: Boolean) {
        sp.edit().putBoolean(McpDot.ENABLED_KEY, on).apply()
    }
    fun dotX(): Int = sp.getInt(McpDot.X_KEY, -1)
    fun dotY(): Int = sp.getInt(McpDot.Y_KEY, -1)
    fun setDotPosition(x: Int, y: Int) {
        sp.edit().putInt(McpDot.X_KEY, x).putInt(McpDot.Y_KEY, y).apply()
    }
    fun registerListener(l: SharedPreferences.OnSharedPreferenceChangeListener) {
        sp.registerOnSharedPreferenceChangeListener(l)
    }
    fun unregisterListener(l: SharedPreferences.OnSharedPreferenceChangeListener) {
        sp.unregisterOnSharedPreferenceChangeListener(l)
    }

    // ---- background MCP listening (v0.5.0) ----
    fun backgroundOn(): Boolean = sp.getBoolean(McpPoll.BG_KEY, true)
    fun setBackgroundOn(on: Boolean) {
        sp.edit().putBoolean(McpPoll.BG_KEY, on).apply()
    }
    fun notifAsked(): Boolean = sp.getBoolean(McpPoll.NOTIF_ASKED_KEY, false)
    fun setNotifAsked(asked: Boolean) {
        sp.edit().putBoolean(McpPoll.NOTIF_ASKED_KEY, asked).apply()
    }

    // ---- Buffy Hands (v0.6.0), default off ----
    fun handsOn(): Boolean = sp.getBoolean(BuffyHands.SWITCH_KEY, false)
    fun setHandsOn(on: Boolean) {
        sp.edit().putBoolean(BuffyHands.SWITCH_KEY, on).apply()
    }

    fun toolAllowed(toolId: String): Boolean = sp.getBoolean("vault_allow_$toolId", true)
    fun setToolAllowed(toolId: String, on: Boolean) {
        sp.edit().putBoolean("vault_allow_$toolId", on).apply()
    }

    fun pauseUntil(toolId: String): Long = sp.getLong("pause_$toolId", 0L)
    fun setPauseUntil(toolId: String, until: Long) {
        val e = sp.edit()
        if (until <= 0L) e.remove("pause_$toolId") else e.putLong("pause_$toolId", until)
        e.apply()
    }

    fun pauseAllUntil(): Long = sp.getLong("pause_all", 0L)
    fun setPauseAllUntil(until: Long) {
        val e = sp.edit()
        if (until <= 0L) e.remove("pause_all") else e.putLong("pause_all", until)
        e.apply()
    }

    /**
     * A pause that has run out never silently re-allows a tool.
     * Clear the old pause and turn the tool setting to Ask (keep Blocked tools blocked).
     */
    fun expirePauses(now: Long) {
        val e = sp.edit()
        var changed = false
        val all = sp.getLong("pause_all", 0L)
        if (all > 0L && all <= now) {
            e.remove("pause_all")
            for (spec in ToolCatalog.tools) {
                if (permission(spec.id) != ToolPermission.BLOCKED) {
                    e.putString("tool_${spec.id}", ToolPermission.ASK.name)
                }
            }
            changed = true
        }
        for (spec in ToolCatalog.tools) {
            val p = sp.getLong("pause_${spec.id}", 0L)
            if (p > 0L && p <= now) {
                e.remove("pause_${spec.id}")
                if (permission(spec.id) != ToolPermission.BLOCKED) {
                    e.putString("tool_${spec.id}", ToolPermission.ASK.name)
                }
                changed = true
            }
        }
        if (changed) e.apply()
    }

    // ---- pinned apps per mode ----
    fun pinned(mode: Mode): List<String> = readList("pins_${mode.name}")
    fun dock(mode: Mode): List<String> = readList("dock_${mode.name}")

    fun setPinned(mode: Mode, pkgs: List<String>) = writeList("pins_${mode.name}", pkgs.distinct().take(MAX_GRID))
    fun setDock(mode: Mode, pkgs: List<String>) = writeList("dock_${mode.name}", pkgs.distinct().take(MAX_DOCK))

    fun pinGrid(mode: Mode, pkg: String) {
        val cur = pinned(mode)
        if (pkg in cur) return
        if (cur.size >= MAX_GRID) return
        setPinned(mode, cur + pkg)
    }

    fun unpinGrid(mode: Mode, pkg: String) = setPinned(mode, pinned(mode) - pkg)

    fun pinDock(mode: Mode, pkg: String) {
        val cur = dock(mode)
        if (pkg in cur) return
        if (cur.size >= MAX_DOCK) return
        setDock(mode, cur + pkg)
    }

    fun unpinDock(mode: Mode, pkg: String) = setDock(mode, dock(mode) - pkg)

    // ---- drawer categories (chosen by Mike; default None) ----
    fun category(pkg: String): AppCategory? = AppCategory.parse(sp.getString("cat_$pkg", null))

    fun setCategory(pkg: String, category: AppCategory?) {
        val e = sp.edit()
        if (category == null) e.remove("cat_$pkg") else e.putString("cat_$pkg", category.id)
        e.apply()
    }

    fun categories(): Map<String, AppCategory> {
        val out = HashMap<String, AppCategory>()
        for ((key, value) in sp.all) {
            if (!key.startsWith("cat_")) continue
            val pkg = key.removePrefix("cat_")
            val cat = AppCategory.parse(value as? String)
            if (cat != null) out[pkg] = cat
        }
        return out
    }

    // ---- notes ----
    fun notes(): List<JSONObject> {
        val out = ArrayList<JSONObject>()
        val raw = sp.getString("notes", null) ?: return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(it) }
        } catch (e: Exception) {
            // ignore broken data
        }
        return out
    }

    fun addNote(text: String, now: Long): Int {
        val arr = JSONArray()
        val fresh = JSONObject()
        fresh.put("text", text)
        fresh.put("at", now)
        arr.put(fresh)
        for (n in notes()) arr.put(n)
        while (arr.length() > 100) arr.remove(arr.length() - 1)
        sp.edit().putString("notes", arr.toString()).apply()
        return arr.length()
    }

    // ---- recent request log (newest first) ----
    fun log(): List<LogEntry> {
        val out = ArrayList<LogEntry>()
        val raw = sp.getString("log", null) ?: return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    LogEntry(
                        ts = o.optLong("ts", 0L),
                        tool = o.optString("tool", ""),
                        args = o.optString("args", ""),
                        status = o.optString("status", ""),
                        text = o.optString("text", ""),
                        from = o.optString("from", "")
                    )
                )
            }
        } catch (e: Exception) {
            // ignore broken data
        }
        return out
    }

    fun addLog(entry: LogEntry) {
        val arr = JSONArray()
        val o = JSONObject()
        o.put("ts", entry.ts)
        o.put("tool", entry.tool)
        o.put("args", entry.args)
        o.put("status", entry.status)
        o.put("text", entry.text)
        o.put("from", entry.from)
        arr.put(o)
        for (old in log()) {
            if (arr.length() >= MAX_LOG) break
            val p = JSONObject()
            p.put("ts", old.ts)
            p.put("tool", old.tool)
            p.put("args", old.args)
            p.put("status", old.status)
            p.put("text", old.text)
            p.put("from", old.from)
            arr.put(p)
        }
        sp.edit().putString("log", arr.toString()).apply()
    }

    // ---- bridge status ----
    fun clientId(): String {
        var id = sp.getString("clientId", null)
        if (id.isNullOrBlank()) {
            id = "page-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12)
            sp.edit().putString("clientId", id).apply()
        }
        return id
    }

    fun lastPoll(): Long = sp.getLong("lastPoll", 0L)
    fun setLastPoll(ts: Long) {
        sp.edit().putLong("lastPoll", ts).apply()
    }

    fun bridgeError(): String = sp.getString("bridgeError", "") ?: ""
    fun setBridgeError(message: String) {
        sp.edit().putString("bridgeError", message).apply()
    }

    // ---- home screen gestures (v0.8.0), default off ----
    fun gesture(trigger: GestureTrigger): GestureAction? =
        Gestures.decode(sp.getString(Gestures.key(trigger), null))

    fun setGesture(trigger: GestureTrigger, action: GestureAction?) {
        val text = Gestures.encode(action)
        val e = sp.edit()
        if (text.isEmpty()) e.remove(Gestures.key(trigger)) else e.putString(Gestures.key(trigger), text)
        e.apply()
    }

    // ---- hidden apps and PIN (v0.9.0) ----

    /** Packages hidden from the drawer, search, home grid and dock, and gesture app picker. */
    fun hiddenApps(): Set<String> = readList("hidden_apps").toSet()

    fun setHidden(pkg: String, hidden: Boolean) {
        val cur = hiddenApps().toMutableSet()
        if (hidden) cur.add(pkg) else cur.remove(pkg)
        writeList("hidden_apps", cur.toList())
    }

    fun setHiddenApps(pkgs: Set<String>) {
        writeList("hidden_apps", pkgs.toList())
    }

    /** The stored PIN record, or null when no PIN is set or the stored record is bad. */
    fun pinRecord(): PinRecord? {
        val hash = sp.getString("pin_hash", null) ?: return null
        val salt = sp.getString("pin_salt", null) ?: return null
        val rec = PinRecord(hash, salt)
        return if (Hidden.validRecord(rec)) rec else null
    }

    fun hasPin(): Boolean = pinRecord() != null

    /** Store a new PIN as a salted hash. Returns false when the PIN is not 4 to 8 digits. */
    fun setPin(pin: String): Boolean {
        val rec = Hidden.make(pin) ?: return false
        sp.edit().putString("pin_hash", rec.hash).putString("pin_salt", rec.salt)
            .putInt("pin_fails", 0).putLong("pin_locked_until", 0L).apply()
        return true
    }

    /** Remove the PIN. Hidden apps stay hidden. */
    fun removePin() {
        sp.edit().remove("pin_hash").remove("pin_salt")
            .putInt("pin_fails", 0).putLong("pin_locked_until", 0L).apply()
    }

    fun pinLock(): PinLock = PinLock(sp.getInt("pin_fails", 0), sp.getLong("pin_locked_until", 0L))

    fun pinLockedUntil(): Long = sp.getLong("pin_locked_until", 0L)

    /** Count one wrong PIN try and store the short wait that follows it. */
    fun recordPinWrong(now: Long): PinLock {
        val next = PinTries.wrong(pinLock(), now)
        sp.edit().putInt("pin_fails", next.fails).putLong("pin_locked_until", next.lockedUntil).apply()
        return next
    }

    fun clearPinFails() {
        sp.edit().putInt("pin_fails", 0).putLong("pin_locked_until", 0L).apply()
    }

    // ---- icon size (v0.10.0), default Normal ----

    fun iconSize(): IconSize = Look.fromString(sp.getString(Look.KEY, null))

    fun setIconSize(size: IconSize) {
        sp.edit().putString(Look.KEY, size.id).apply()
    }

    // ---- folders (v0.11.0) ----

    /** Folders stored as one JSON list of name and package names. Bad data reads as no folders. */
    fun folders(): List<Folder> {
        val raw = sp.getString("folders", null) ?: return emptyList()
        val out = ArrayList<Folder>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = Folders.cleanName(o.optString("name", "")) ?: continue
                val appsArr = o.optJSONArray("apps") ?: continue
                val pkgs = ArrayList<String>()
                for (j in 0 until appsArr.length()) {
                    val v = appsArr.opt(j)
                    if (v is String) pkgs.add(v)
                }
                if (out.size < Folders.MAX_FOLDERS) out.add(Folder(name, Folders.cleanApps(pkgs)))
            }
        } catch (e: Exception) {
            // ignore broken data
        }
        return out
    }

    fun setFolders(list: List<Folder>) {
        val arr = JSONArray()
        for (folder in list.take(Folders.MAX_FOLDERS)) {
            val o = JSONObject()
            o.put("name", folder.name)
            o.put("apps", JSONArray(Folders.cleanApps(folder.apps)))
            arr.put(o)
        }
        sp.edit().putString("folders", arr.toString()).apply()
    }

    // ---- backup and restore (v0.7.0) ----

    /** Every setting Mike can change, ready to export. Notes and the MCP token are not included. */
    fun backupSnapshot(): BackupSnapshot = BackupSnapshot(
        currentMode = mode(),
        modes = Mode.values().associateWith { ModeLists(pinned(it), dock(it)) },
        categories = categories(),
        vault = VaultBackup(
            master = mcpMaster(),
            link = mcpLink(),
            toolAllowed = ToolCatalog.tools.associate { it.id to toolAllowed(it.id) },
            toolPermissions = ToolCatalog.tools.associate {
                it.id to (permission(it.id) ?: ToolPermission.BLOCKED)
            },
            pauseAllUntil = pauseAllUntil().coerceAtLeast(0L),
            pauses = ToolCatalog.tools.mapNotNull { spec ->
                val until = pauseUntil(spec.id)
                if (until > 0L) spec.id to until else null
            }.toMap()
        ),
        floating = FloatingBackup(enabled = dotEnabled(), x = dotX(), y = dotY()),
        backgroundOn = backgroundOn(),
        handsOn = handsOn(),
        gestures = GestureTrigger.values().mapNotNull { t ->
            gesture(t)?.let { t to it }
        }.toMap(),
        hidden = HiddenBackup(
            apps = hiddenApps(),
            pinHash = pinRecord()?.hash ?: "",
            pinSalt = pinRecord()?.salt ?: ""
        ),
        iconSize = iconSize(),
        folders = folders()
    )

    /** Replace every backed-up setting with the snapshot. Notes, log and bridge status stay. */
    fun applyBackup(snapshot: BackupSnapshot) {
        val e = sp.edit()
        e.putString("mode", snapshot.currentMode.name)
        for (m in Mode.values()) {
            val ml = snapshot.modes[m] ?: ModeLists(emptyList(), emptyList())
            e.putString("pins_${m.name}", jsonList(ml.pins.distinct().take(MAX_GRID)))
            e.putString("dock_${m.name}", jsonList(ml.dock.distinct().take(MAX_DOCK)))
        }
        for (key in sp.all.keys) {
            if (key.startsWith("cat_")) e.remove(key)
        }
        for ((pkg, cat) in snapshot.categories) e.putString("cat_$pkg", cat.id)

        e.putBoolean("mcp_master", snapshot.vault.master)
        e.putBoolean(McpDot.LINK_KEY, snapshot.vault.link)
        e.remove("pause_all")
        if (snapshot.vault.pauseAllUntil > 0L) e.putLong("pause_all", snapshot.vault.pauseAllUntil)
        for (spec in ToolCatalog.tools) {
            e.putBoolean("vault_allow_${spec.id}", snapshot.vault.toolAllowed[spec.id] ?: true)
            val perm = snapshot.vault.toolPermissions[spec.id] ?: spec.defaultPermission
            e.putString("tool_${spec.id}", perm.name)
            e.remove("pause_${spec.id}")
            val until = snapshot.vault.pauses[spec.id] ?: 0L
            if (until > 0L) e.putLong("pause_${spec.id}", until)
        }

        e.putBoolean(McpDot.ENABLED_KEY, snapshot.floating.enabled)
        e.putInt(McpDot.X_KEY, snapshot.floating.x)
        e.putInt(McpDot.Y_KEY, snapshot.floating.y)
        e.putBoolean(McpPoll.BG_KEY, snapshot.backgroundOn)
        e.putBoolean(BuffyHands.SWITCH_KEY, snapshot.handsOn)
        for (t in GestureTrigger.values()) {
            val text = Gestures.encode(snapshot.gestures[t])
            if (text.isEmpty()) e.remove(Gestures.key(t)) else e.putString(Gestures.key(t), text)
        }

        // hidden apps and the PIN record
        e.remove("hidden_apps")
        if (snapshot.hidden.apps.isNotEmpty()) e.putString("hidden_apps", jsonList(snapshot.hidden.apps.toList()))
        e.remove("pin_hash")
        e.remove("pin_salt")
        e.putInt("pin_fails", 0)
        e.putLong("pin_locked_until", 0L)
        val hiddenRecord = PinRecord(snapshot.hidden.pinHash, snapshot.hidden.pinSalt)
        if (Hidden.validRecord(hiddenRecord)) {
            e.putString("pin_hash", hiddenRecord.hash)
            e.putString("pin_salt", hiddenRecord.salt)
        }
        e.putString(Look.KEY, snapshot.iconSize.id)
        e.remove("folders")
        if (snapshot.folders.isNotEmpty()) {
            val arr = JSONArray()
            for (folder in snapshot.folders.take(Folders.MAX_FOLDERS)) {
                val o = JSONObject()
                o.put("name", folder.name)
                o.put("apps", JSONArray(Folders.cleanApps(folder.apps)))
                arr.put(o)
            }
            e.putString("folders", arr.toString())
        }
        e.apply()
    }

    private fun jsonList(list: List<String>): String {
        val arr = JSONArray()
        for (v in list) arr.put(v)
        return arr.toString()
    }

    private fun readList(key: String): List<String> {
        val raw = sp.getString(key, null) ?: return emptyList()
        val out = ArrayList<String>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val v = arr.optString(i, "")
                if (v.isNotBlank()) out.add(v)
            }
        } catch (e: Exception) {
            // ignore
        }
        return out
    }

    private fun writeList(key: String, list: List<String>) {
        val arr = JSONArray()
        for (v in list) arr.put(v)
        sp.edit().putString(key, arr.toString()).apply()
    }

    companion object {
        const val MAX_GRID = 12
        const val MAX_DOCK = 5
        const val MAX_LOG = 40
    }
}

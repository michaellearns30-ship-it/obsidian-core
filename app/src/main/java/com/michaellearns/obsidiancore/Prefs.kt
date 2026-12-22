package com.michaellearns.obsidiancore

import android.content.Context
import android.content.SharedPreferences
import com.michaellearns.obsidiancore.core.AppCategory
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

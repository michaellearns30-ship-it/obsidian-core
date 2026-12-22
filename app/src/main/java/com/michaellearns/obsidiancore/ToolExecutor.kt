package com.michaellearns.obsidiancore

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import com.michaellearns.obsidiancore.core.AppSearch
import com.michaellearns.obsidiancore.core.BuffyHands
import com.michaellearns.obsidiancore.core.Mode
import com.michaellearns.obsidiancore.core.ToolCatalog
import com.michaellearns.obsidiancore.core.ToolPermission
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ToolResult(val status: String, val text: String, val data: JSONObject?)

class ToolExecutor(private val context: Context, private val prefs: Prefs) {

    private data class Battery(val pct: Int, val charging: Boolean, val tempC: Double?)

    fun askText(tool: String, args: JSONObject): String = when (tool) {
        "launcher_status" -> "Read the launcher status: mode, battery, charging state, time, date and tool settings."
        "set_mode" -> "Switch the launcher mode to ${args.optString("mode", "(no mode given)").ifBlank { "(no mode given)" }}."
        "launch_app" -> "Open the app \"${argString(args, "name", "package", "app", "id").ifBlank { "(no app given)" }}\"."
        "open_url" -> "Open this link in the default browser:\n${args.optString("url", "(no url given)")}"
        "write_note" -> "Save a new note in the launcher:\n\"${args.optString("text", args.optString("note", "")).take(300)}\""
        "read_notes" -> "Read your saved notes."
        "bh_tap" -> "Tap the screen at (${args.optString("x", "?")}, ${args.optString("y", "?")})."
        "bh_swipe" -> "Swipe the screen from (${args.optString("x1", "?")}, ${args.optString("y1", "?")}) to (${args.optString("x2", "?")}, ${args.optString("y2", "?")})."
        "bh_type" -> "Type this text into the focused field:\n\"${args.optString("text", "").take(200)}\""
        "bh_key" -> "Press the key ${args.optString("key", "(none)")}."
        "bh_pointer" -> "Show or hide the pointer ring at (${args.optString("x", "?")}, ${args.optString("y", "?")})."
        "bh_screen" -> "Read the screen size and the foreground app."
        "bh_box_show" -> "Show the Buffy box over the current app with this text:\n\"${args.optString("text", args.optString("message", "")).take(200)}\"\nPlace: ${args.optString("place", "bottom").ifBlank { "bottom" }}."
        "bh_box_send" -> "Send the text shown in the Buffy box into the focused text field of the app under it. The keyboard stays down."
        "bh_box_tap" -> "Tap the screen at (${args.optString("x", "?")}, ${args.optString("y", "?")}) to focus a text field while the Buffy box is up."
        else -> "Run the tool $tool."
    }

    fun execute(tool: String, args: JSONObject): ToolResult = when (tool) {
        "launcher_status" -> launcherStatus()
        "set_mode" -> setMode(args)
        "launch_app" -> launchApp(args)
        "open_url" -> openUrl(args)
        "write_note" -> writeNote(args)
        "read_notes" -> readNotes()
        "bh_tap" -> handsTap(args)
        "bh_swipe" -> handsSwipe(args)
        "bh_type" -> handsType(args)
        "bh_key" -> handsKey(args)
        "bh_pointer" -> handsPointer(args)
        "bh_screen" -> handsScreen()
        "bh_box_show" -> handsBoxShow(args)
        "bh_box_send" -> handsBoxSend()
        "bh_box_tap" -> handsBoxTap(args)
        else -> ToolResult("error", "Unknown tool: $tool.", null)
    }

    // ------------------------------------------------------------------ Buffy Hands

    private fun handsGate(tool: String): ToolResult? {
        val err = BuffyHands.availabilityError(tool, prefs.handsOn(), BuffyHandsService.isEnabled())
        if (err != null) return ToolResult("error", err, null)
        if (BuffyHandsService.current() == null) {
            return ToolResult(
                "error",
                "Denied: Buffy Hands accessibility service is not enabled in phone settings. Tool: $tool.",
                null
            )
        }
        return null
    }

    private fun handsResult(o: BuffyHandsService.HandsOutcome): ToolResult =
        ToolResult(if (o.ok) "done" else "error", o.text, o.data)

    private fun handsTap(args: JSONObject): ToolResult {
        handsGate("bh_tap")?.let { return it }
        val x = argInt(args, "x") ?: return ToolResult("error", "bh_tap needs whole-number x and y in pixels.", null)
        val y = argInt(args, "y") ?: return ToolResult("error", "bh_tap needs whole-number x and y in pixels.", null)
        val s = BuffyHandsService.current() ?: return ToolResult("error", "Denied: Buffy Hands accessibility service is not enabled in phone settings. Tool: bh_tap.", null)
        return handsResult(s.tap(x, y))
    }

    private fun handsSwipe(args: JSONObject): ToolResult {
        handsGate("bh_swipe")?.let { return it }
        val x1 = argInt(args, "x1") ?: return ToolResult("error", "bh_swipe needs whole-number x1, y1, x2 and y2 in pixels.", null)
        val y1 = argInt(args, "y1") ?: return ToolResult("error", "bh_swipe needs whole-number x1, y1, x2 and y2 in pixels.", null)
        val x2 = argInt(args, "x2") ?: return ToolResult("error", "bh_swipe needs whole-number x1, y1, x2 and y2 in pixels.", null)
        val y2 = argInt(args, "y2") ?: return ToolResult("error", "bh_swipe needs whole-number x1, y1, x2 and y2 in pixels.", null)
        val ms = argLong(args, "ms")
        val s = BuffyHandsService.current() ?: return ToolResult("error", "Denied: Buffy Hands accessibility service is not enabled in phone settings. Tool: bh_swipe.", null)
        return handsResult(s.swipe(x1, y1, x2, y2, ms ?: 0L))
    }

    private fun handsType(args: JSONObject): ToolResult {
        handsGate("bh_type")?.let { return it }
        val text = args.optString("text", "")
        if (text.isEmpty()) return ToolResult("error", "bh_type needs text.", null)
        val s = BuffyHandsService.current() ?: return ToolResult("error", "Denied: Buffy Hands accessibility service is not enabled in phone settings. Tool: bh_type.", null)
        return handsResult(s.typeText(text))
    }

    private fun handsKey(args: JSONObject): ToolResult {
        handsGate("bh_key")?.let { return it }
        val key = args.optString("key", "").trim()
        if (key.isBlank()) return ToolResult("error", "bh_key needs key: BACK, HOME, ENTER, DELETE or RECENTS.", null)
        val s = BuffyHandsService.current() ?: return ToolResult("error", "Denied: Buffy Hands accessibility service is not enabled in phone settings. Tool: bh_key.", null)
        return handsResult(s.pressKey(key))
    }

    private fun handsPointer(args: JSONObject): ToolResult {
        handsGate("bh_pointer")?.let { return it }
        val show = if (args.has("show")) args.optBoolean("show", true) else true
        val x = argInt(args, "x")
        val y = argInt(args, "y")
        val s = BuffyHandsService.current() ?: return ToolResult("error", "Denied: Buffy Hands accessibility service is not enabled in phone settings. Tool: bh_pointer.", null)
        return handsResult(s.pointer(x, y, show))
    }

    private fun handsScreen(): ToolResult {
        handsGate("bh_screen")?.let { return it }
        val s = BuffyHandsService.current() ?: return ToolResult("error", "Denied: Buffy Hands accessibility service is not enabled in phone settings. Tool: bh_screen.", null)
        return handsResult(s.screen())
    }

    private fun handsBoxShow(args: JSONObject): ToolResult {
        handsGate("bh_box_show")?.let { return it }
        val text = args.optString("text", args.optString("message", ""))
        if (text.isBlank()) return ToolResult("error", "bh_box_show needs text. Nothing was shown.", null)
        val place = args.optString("place", "")
        val timeout = argLong(args, "timeout") ?: argLong(args, "timeoutSeconds") ?: argLong(args, "seconds")
        val s = BuffyHandsService.current() ?: return ToolResult("error", "Denied: Buffy Hands accessibility service is not enabled in phone settings. Tool: bh_box_show.", null)
        return handsResult(s.showBox(text, place, timeout))
    }

    private fun handsBoxSend(): ToolResult {
        handsGate("bh_box_send")?.let { return it }
        val s = BuffyHandsService.current() ?: return ToolResult("error", "Denied: Buffy Hands accessibility service is not enabled in phone settings. Tool: bh_box_send.", null)
        return handsResult(s.sendBox())
    }

    private fun handsBoxTap(args: JSONObject): ToolResult {
        handsGate("bh_box_tap")?.let { return it }
        val x = argInt(args, "x") ?: return ToolResult("error", "bh_box_tap needs whole-number x and y in pixels.", null)
        val y = argInt(args, "y") ?: return ToolResult("error", "bh_box_tap needs whole-number x and y in pixels.", null)
        val s = BuffyHandsService.current() ?: return ToolResult("error", "Denied: Buffy Hands accessibility service is not enabled in phone settings. Tool: bh_box_tap.", null)
        return handsResult(s.boxTap(x, y))
    }

    private fun argInt(args: JSONObject, key: String): Int? {
        if (!args.has(key) || args.isNull(key)) return null
        return when (val v = args.opt(key)) {
            is Number -> v.toInt()
            is String -> v.trim().toIntOrNull()
            else -> null
        }
    }

    private fun argLong(args: JSONObject, key: String): Long? {
        if (!args.has(key) || args.isNull(key)) return null
        return when (val v = args.opt(key)) {
            is Number -> v.toLong()
            is String -> v.trim().toLongOrNull()
            else -> null
        }
    }

    private fun launcherStatus(): ToolResult {
        val now = Calendar.getInstance()
        val time = SimpleDateFormat("HH:mm", Locale.US).format(now.time)
        val date = SimpleDateFormat("EEE dd MMM yyyy", Locale.US).format(now.time)
        val b = readBattery()
        val perms = JSONObject()
        val parts = ArrayList<String>()
        val nowMs = System.currentTimeMillis()
        val master = prefs.mcpMaster()
        val link = prefs.mcpLink()
        for (spec in ToolCatalog.tools) {
            val p = prefs.permission(spec.id) ?: ToolPermission.BLOCKED
            val state = when {
                !master -> "blocked"
                prefs.pauseAllUntil() > nowMs || prefs.pauseUntil(spec.id) > nowMs -> "paused"
                !prefs.toolAllowed(spec.id) || p == ToolPermission.BLOCKED -> "blocked"
                else -> p.name.lowercase()
            }
            perms.put(spec.id, state)
            parts.add("${spec.id}=$state")
        }
        val data = JSONObject()
        data.put("mcpMaster", master)
        data.put("mcpLink", link)
        data.put("mode", prefs.mode().name)
        data.put("batteryPct", b.pct)
        data.put("charging", b.charging)
        if (b.tempC != null) data.put("batteryTempC", b.tempC) else data.put("batteryTempC", JSONObject.NULL)
        data.put("time", time)
        data.put("date", date)
        data.put("tools", perms)

        val batteryText = if (b.pct >= 0) "${b.pct}%" + (if (b.charging) " (charging)" else "") else "unknown"
        val tempText = if (b.tempC != null) String.format(Locale.US, ", battery temp %.1f°C", b.tempC) else ""
        val text = "Mode ${prefs.mode().name}. Battery $batteryText$tempText. $time, $date. Tools: ${parts.joinToString(", ")}."
        return ToolResult("done", text, data)
    }

    private fun setMode(args: JSONObject): ToolResult {
        val raw = args.optString("mode", "")
        val mode = Mode.parse(raw)
            ?: return ToolResult("error", "Mode not changed. \"$raw\" is not BAY, FORGE or HOME.", null)
        prefs.setMode(mode)
        val data = JSONObject().put("mode", mode.name)
        return ToolResult("done", "Mode switched to ${mode.name}.", data)
    }

    private fun launchApp(args: JSONObject): ToolResult {
        val query = argString(args, "name", "package", "app", "id")
        if (query.isBlank()) return ToolResult("error", "No app name or package id was given.", null)
        val apps = Apps.load(context)
        val found = AppSearch.findForLaunch(apps, query)
            ?: return ToolResult("error", "App not found: \"$query\". Not installed, or not visible to the launcher.", null)
        val opened = Apps.launch(context, found.pkg)
        val data = JSONObject().put("name", found.label).put("package", found.pkg)
        return if (opened) {
            ToolResult("done", "Opened ${found.label} (${found.pkg}).", data)
        } else {
            ToolResult("error", "Found ${found.label} (${found.pkg}) but could not open it.", data)
        }
    }

    private fun openUrl(args: JSONObject): ToolResult {
        var url = args.optString("url", "").trim()
        if (url.isBlank()) return ToolResult("error", "No url was given.", null)
        if (url.contains("://") && !url.startsWith("http://", true) && !url.startsWith("https://", true)) {
            return ToolResult("error", "Refused: only http and https links are allowed.", null)
        }
        if (!url.contains("://")) url = "https://$url"
        val uri = try {
            Uri.parse(url)
        } catch (e: Exception) {
            return ToolResult("error", "That link could not be read.", null)
        }
        val intent = Intent(Intent.ACTION_VIEW, uri)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            ToolResult("done", "Opened the link in the default browser: $url", JSONObject().put("url", url))
        } catch (e: Exception) {
            ToolResult("error", "No browser could open this link.", JSONObject().put("url", url))
        }
    }

    private fun writeNote(args: JSONObject): ToolResult {
        val text = args.optString("text", args.optString("note", "")).trim()
        if (text.isBlank()) return ToolResult("error", "No note text was given.", null)
        val saved = text.take(2000)
        val count = prefs.addNote(saved, System.currentTimeMillis())
        val data = JSONObject().put("saved", true).put("count", count)
        return ToolResult("done", "Note saved. You now have $count note(s).", data)
    }

    private fun readNotes(): ToolResult {
        val notes = prefs.notes()
        val arr = JSONArray()
        val lines = ArrayList<String>()
        for (n in notes) {
            arr.put(n)
            lines.add(n.optString("text", ""))
        }
        val data = JSONObject().put("notes", arr).put("count", notes.size)
        val text = if (notes.isEmpty()) {
            "No notes saved yet."
        } else {
            "${notes.size} note(s): " + lines.joinToString(" | ")
        }
        return ToolResult("done", text, data)
    }

    private fun argString(args: JSONObject, vararg keys: String): String {
        for (k in keys) {
            val v = args.optString(k, "")
            if (v.isNotBlank()) return v.trim()
        }
        return ""
    }

    private fun readBattery(): Battery {
        return try {
            val intent: Intent? = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (intent == null) return Battery(-1, false, null)
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val pct = if (level >= 0 && scale > 0) Math.round(level * 100f / scale) else -1
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            val tenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            val temp = if (tenths != Int.MIN_VALUE && tenths > -1000) tenths / 10.0 else null
            Battery(pct, charging, temp)
        } catch (e: Exception) {
            Battery(-1, false, null)
        }
    }
}

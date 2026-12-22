package com.michaellearns.obsidiancore.core

import org.json.JSONArray
import org.json.JSONObject

data class RemoteCommand(
    val id: String,
    val command: String,
    val args: JSONObject,
    val token: String?,
    val status: String,
    val from: String
)

/**
 * Reads and writes the JSON inside the workshop_ledger row for Obsidian Core.
 * The row id is "obsidian-core-room". The row data uses the same keys as other
 * rooms: page, room, commands, createdAt, updatedAt, plus token for this app.
 */
object RowCodec {

    const val TABLE = "workshop_ledger"
    const val ROW_ID = "obsidian-core-room"
    const val ROOM_TOKEN = "oc-7f3a9c2e1b6d4f80"
    const val COMMAND_CAP = 30

    fun parseCommands(data: JSONObject): List<RemoteCommand> {
        val arr = data.optJSONArray("commands") ?: return emptyList()
        val out = ArrayList<RemoteCommand>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "")
            if (id.isEmpty()) continue
            val args = o.optJSONObject("args") ?: JSONObject()
            out.add(
                RemoteCommand(
                    id = id,
                    command = o.optString("command", ""),
                    args = args,
                    token = if (o.has("token") && !o.isNull("token")) o.optString("token", "") else null,
                    status = o.optString("status", "pending"),
                    from = o.optString("from", "")
                )
            )
        }
        return out
    }

    fun pending(data: JSONObject): List<RemoteCommand> =
        parseCommands(data).filter { it.status == "pending" }

    fun findCommand(data: JSONObject, id: String): JSONObject? {
        val arr = data.optJSONArray("commands") ?: return null
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("id", "") == id) return o
        }
        return null
    }

    /** Write the result and status back onto the matching command. Returns false if the command is gone. */
    fun applyResult(data: JSONObject, id: String, commandStatus: String, result: JSONObject, now: Long): Boolean {
        val o = findCommand(data, id) ?: return false
        o.put("status", commandStatus)
        o.put("doneAt", now)
        o.put("result", result)
        return true
    }

    fun makeResult(status: String, text: String, resultData: JSONObject?, now: Long, ms: Long): JSONObject {
        val r = JSONObject()
        r.put("text", text)
        r.put("status", status)
        r.put("ts", now)
        r.put("ms", ms)
        r.put("data", resultData ?: JSONObject())
        return r
    }

    fun appendCommand(data: JSONObject, command: JSONObject, cap: Int = COMMAND_CAP) {
        val arr = data.optJSONArray("commands") ?: JSONArray()
        arr.put(command)
        while (arr.length() > cap) arr.remove(0)
        data.put("commands", arr)
    }

    fun newCommand(
        id: String,
        command: String,
        args: JSONObject,
        token: String,
        from: String,
        now: Long
    ): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("command", command)
        o.put("args", args)
        o.put("token", token)
        o.put("from", from)
        o.put("status", "pending")
        o.put("ts", now)
        return o
    }

    fun initialData(clientId: String, nowIso: String, epochMs: Long): JSONObject {
        val data = JSONObject()
        val page = JSONObject()
        page.put("clientId", clientId)
        page.put("connectedAt", epochMs)
        page.put("lastSeen", epochMs)
        data.put("page", page)
        data.put("room", ROW_ID)
        data.put("token", ROOM_TOKEN)
        data.put("commands", JSONArray())
        data.put("createdAt", nowIso)
        data.put("updatedAt", nowIso)
        return data
    }
}

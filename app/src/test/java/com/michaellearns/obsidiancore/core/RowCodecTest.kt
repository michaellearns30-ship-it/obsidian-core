package com.michaellearns.obsidiancore.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RowCodecTest {

    private fun dataWith(vararg cmds: JSONObject): JSONObject {
        val data = RowCodec.initialData("page-test", "2026-12-22T00:00:00.000Z", 1000L)
        val arr = JSONArray()
        for (c in cmds) arr.put(c)
        data.put("commands", arr)
        return data
    }

    @Test
    fun initialDataHasTheExpectedKeys() {
        val d = RowCodec.initialData("page-test", "2026-12-22T00:00:00.000Z", 1000L)
        assertEquals("obsidian-core-room", d.getString("room"))
        assertEquals(RowCodec.ROOM_TOKEN, d.getString("token"))
        assertEquals("page-test", d.getJSONObject("page").getString("clientId"))
        assertEquals(1000L, d.getJSONObject("page").getLong("lastSeen"))
        assertEquals("2026-12-22T00:00:00.000Z", d.getString("createdAt"))
        assertEquals("2026-12-22T00:00:00.000Z", d.getString("updatedAt"))
        assertEquals(0, d.getJSONArray("commands").length())
    }

    @Test
    fun readsPendingCommandsOnly() {
        val pending = RowCodec.newCommand("c1", "set_mode", JSONObject().put("mode", "BAY"), RowCodec.ROOM_TOKEN, "Buffy", 2000L)
        val done = JSONObject()
            .put("id", "c0")
            .put("command", "launcher_status")
            .put("status", "done")
        val data = dataWith(done, pending)
        val list = RowCodec.pending(data)
        assertEquals(1, list.size)
        assertEquals("c1", list[0].id)
        assertEquals("set_mode", list[0].command)
        assertEquals("BAY", list[0].args.getString("mode"))
        assertEquals(RowCodec.ROOM_TOKEN, list[0].token)
        assertEquals("Buffy", list[0].from)
    }

    @Test
    fun commandWithNoTokenReadsAsNull() {
        val c = JSONObject().put("id", "c2").put("command", "open_url").put("status", "pending")
        val data = dataWith(c)
        assertNull(RowCodec.pending(data)[0].token)
    }

    @Test
    fun commandWithNoArgsGetsEmptyObject() {
        val c = JSONObject().put("id", "c3").put("command", "read_notes").put("status", "pending")
        val data = dataWith(c)
        assertEquals(0, RowCodec.pending(data)[0].args.length())
    }

    @Test
    fun applyResultWritesStatusResultAndDoneAt() {
        val c = RowCodec.newCommand("c1", "set_mode", JSONObject().put("mode", "FORGE"), RowCodec.ROOM_TOKEN, "Buffy", 2000L)
        val data = dataWith(c)
        val res = RowCodec.makeResult("done", "Mode switched to FORGE.", JSONObject().put("mode", "FORGE"), 3000L, 12L)
        assertTrue(RowCodec.applyResult(data, "c1", "done", res, 3000L))
        assertEquals(0, RowCodec.pending(data).size)
        val stored = RowCodec.findCommand(data, "c1")!!
        assertEquals("done", stored.getString("status"))
        assertEquals(3000L, stored.getLong("doneAt"))
        assertEquals("Mode switched to FORGE.", stored.getJSONObject("result").getString("text"))
        assertEquals("done", stored.getJSONObject("result").getString("status"))
        assertEquals(12L, stored.getJSONObject("result").getLong("ms"))
        assertEquals("FORGE", stored.getJSONObject("result").getJSONObject("data").getString("mode"))
    }

    @Test
    fun applyResultForMissingCommandReturnsFalse() {
        val data = dataWith()
        val res = RowCodec.makeResult("done", "x", null, 1L, 1L)
        assertFalse(RowCodec.applyResult(data, "missing", "done", res, 1L))
    }

    @Test
    fun errorResultKeepsErrorStatus() {
        val c = RowCodec.newCommand("c1", "launch_app", JSONObject().put("name", "Nope"), RowCodec.ROOM_TOKEN, "Buffy", 2000L)
        val data = dataWith(c)
        val res = RowCodec.makeResult("error", "App not found: \"Nope\".", null, 2500L, 3L)
        RowCodec.applyResult(data, "c1", "error", res, 2500L)
        val stored = RowCodec.findCommand(data, "c1")!!
        assertEquals("error", stored.getString("status"))
        assertEquals("error", stored.getJSONObject("result").getString("status"))
    }

    @Test
    fun appendCommandKeepsListCapped() {
        val data = dataWith()
        for (i in 0 until 40) {
            RowCodec.appendCommand(data, RowCodec.newCommand("c$i", "read_notes", JSONObject(), RowCodec.ROOM_TOKEN, "Buffy", i.toLong()), cap = 30)
        }
        val arr = data.getJSONArray("commands")
        assertEquals(30, arr.length())
        assertEquals("c10", arr.getJSONObject(0).getString("id"))
        assertEquals("c39", arr.getJSONObject(29).getString("id"))
    }

    @Test
    fun fullServerToAppRoundTrip() {
        val serverCommand = JSONObject()
            .put("id", "cmd-1")
            .put("command", "launch_app")
            .put("args", JSONObject().put("name", "Camera"))
            .put("token", RowCodec.ROOM_TOKEN)
            .put("from", "Buffy")
            .put("status", "pending")
            .put("ts", 5000L)
        val data = dataWith(serverCommand)

        val cmd = RowCodec.pending(data).single()
        val permission = ToolCatalog.find(cmd.command)?.defaultPermission
        val decision = Gate.decide(cmd.command, permission, cmd.token == RowCodec.ROOM_TOKEN)
        assertEquals(GateDecision.Ask, decision)

        val answer = Gate.afterAsk(UserDecision.ALLOW_ONCE)
        assertEquals(GateDecision.Run, answer)
        val result = RowCodec.makeResult("done", "Opened Camera (com.oneplus.camera).", JSONObject().put("name", "Camera"), 6000L, 20L)
        assertTrue(RowCodec.applyResult(data, cmd.id, "done", result, 6000L))

        assertEquals(0, RowCodec.pending(data).size)
        val written = RowCodec.findCommand(data, "cmd-1")!!
        assertEquals("done", written.getString("status"))
        assertEquals("Opened Camera (com.oneplus.camera).", written.getJSONObject("result").getString("text"))
    }
}

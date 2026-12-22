package com.michaellearns.obsidiancore

import com.michaellearns.obsidiancore.core.RowCodec
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Talks to the single Supabase workshop_ledger row for Obsidian Core.
 * Uses plain HttpURLConnection, no extra libraries.
 */
class BridgeClient(private val prefs: Prefs) {

    data class Row(val version: Int, val data: JSONObject)

    private fun request(method: String, url: String, body: String?, prefer: String?): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 10000
            conn.readTimeout = 12000
            conn.setRequestProperty("apikey", KEY)
            conn.setRequestProperty("Authorization", "Bearer $KEY")
            conn.setRequestProperty("Accept", "application/json")
            if (prefer != null) conn.setRequestProperty("Prefer", prefer)
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = if (stream == null) "" else BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            return Pair(code, text)
        } finally {
            conn.disconnect()
        }
    }

    private fun rowUrl(): String = "$BASE/rest/v1/${RowCodec.TABLE}?id=eq.${RowCodec.ROW_ID}&select=*"

    private fun nowIso(): String {
        val f = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        f.timeZone = TimeZone.getTimeZone("UTC")
        return f.format(Date())
    }

    fun fetch(): Row {
        val (code, text) = request("GET", rowUrl(), null, null)
        if (code !in 200..299) throw IOException("Read failed (HTTP $code): ${text.take(160)}")
        val arr = JSONArray(text)
        if (arr.length() == 0) return createRow()
        return parseRow(arr.getJSONObject(0))
    }

    private fun parseRow(o: JSONObject): Row {
        val data = o.optJSONObject("data") ?: JSONObject()
        val version = o.optInt("version", 1)
        return Row(version, data)
    }

    private fun createRow(): Row {
        val now = System.currentTimeMillis()
        val data = RowCodec.initialData(prefs.clientId(), nowIso(), now)
        val body = JSONObject().put("id", RowCodec.ROW_ID).put("version", 1).put("data", data).toString()
        val (code, text) = request("POST", "$BASE/rest/v1/${RowCodec.TABLE}", body, "return=representation")
        if (code in 200..299) {
            val arr = JSONArray(text)
            if (arr.length() > 0) return parseRow(arr.getJSONObject(0))
        }
        val (code2, text2) = request("GET", rowUrl(), null, null)
        if (code2 !in 200..299) throw IOException("Create failed (HTTP $code): ${text.take(160)}")
        val arr2 = JSONArray(text2)
        if (arr2.length() == 0) throw IOException("Row ${RowCodec.ROW_ID} is missing (HTTP $code).")
        return parseRow(arr2.getJSONObject(0))
    }

    /**
     * Read the row, let the caller change data, then write it back with a version check.
     * Retries when another writer changed the row at the same time.
     */
    fun update(mutator: (JSONObject) -> Unit) {
        var lastCode = 0
        for (attempt in 0 until 5) {
            val row = fetch()
            val data = row.data
            mutator(data)
            val now = System.currentTimeMillis()
            data.put("updatedAt", nowIso())
            if (!data.has("room")) data.put("room", RowCodec.ROW_ID)
            if (!data.has("token")) data.put("token", RowCodec.ROOM_TOKEN)
            if (!data.has("createdAt")) data.put("createdAt", nowIso())
            val page = data.optJSONObject("page") ?: JSONObject().also { data.put("page", it) }
            if (!page.has("clientId")) page.put("clientId", prefs.clientId())
            if (!page.has("connectedAt")) page.put("connectedAt", now)
            page.put("lastSeen", now)
            if (!data.has("commands")) data.put("commands", JSONArray())

            val body = JSONObject().put("data", data).put("version", row.version + 1).toString()
            val url = "$BASE/rest/v1/${RowCodec.TABLE}?id=eq.${RowCodec.ROW_ID}&version=eq.${row.version}"
            val (code, text) = request("PATCH", url, body, "return=representation")
            lastCode = code
            if (code in 200..299) {
                val arr = try {
                    JSONArray(text)
                } catch (e: Exception) {
                    JSONArray()
                }
                if (arr.length() > 0) return
                // Zero rows changed: another writer won the race. Try again.
            } else if (code != 409) {
                throw IOException("Write failed (HTTP $code): ${text.take(160)}")
            }
        }
        throw IOException("Write conflict: row changed 5 times, last HTTP $lastCode.")
    }

    companion object {
        const val BASE = "https://tlkvwteyhlplrnszjhqv.supabase.co"
        const val KEY = "sb_publishable_rqTZkbcMU_wDP2Gx3bAlGA_93DZvSr8"
    }
}

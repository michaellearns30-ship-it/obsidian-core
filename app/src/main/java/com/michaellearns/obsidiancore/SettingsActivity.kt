package com.michaellearns.obsidiancore

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.michaellearns.obsidiancore.core.Backup
import com.michaellearns.obsidiancore.core.RowCodec
import com.michaellearns.obsidiancore.core.ToolCatalog
import com.michaellearns.obsidiancore.core.ToolPermission
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SettingsActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var container: LinearLayout
    private var backupStatus: String = ""
    private var backupStatusIsError: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Ui.BLACK)
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            @Suppress("DEPRECATION")
            v.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
            insets
        }

        container = LinearLayout(this)
        container.orientation = LinearLayout.VERTICAL
        container.setPadding(dp(16), dp(8), dp(16), dp(28))
        scroll.addView(container, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(scroll)
        render()
    }

    override fun onStart() {
        super.onStart()
        Foreground.enter()
    }

    override fun onStop() {
        super.onStop()
        Foreground.leave()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun dp(v: Int): Int = Ui.dp(this, v)

    private fun render() {
        container.removeAllViews()

        // Header
        val back = Ui.text(this, "\u2039  Back to home", 14f, Ui.MUTED, true)
        back.setPadding(0, dp(8), 0, dp(8))
        back.setOnClickListener { finish() }
        container.addView(back)

        val title = Ui.text(this, "OBSIDIAN CORE", 24f, Ui.NUMERAL, true)
        title.letterSpacing = 0.08f
        container.addView(title)
        val sub = Ui.text(this, "Settings and MCP tools", 14f, Ui.MUTED)
        sub.setPadding(0, dp(2), 0, dp(14))
        container.addView(sub)

        // ---- MCP tools ----
        sectionLabel("MCP TOOLS")
        val explain = Ui.text(
            this,
            "These are the tools an AI can ask this launcher to run. " +
                "Allowed: the AI can run the tool without asking. " +
                "Ask me: the phone asks you first, with Allow once, Always allow or Deny. " +
                "Blocked: refused every time with no prompt. " +
                "Anything not in this list is always refused. " +
                "When you pick Always allow, the tool becomes Allowed.",
            13f, Ui.MUTED
        )
        explain.setLineSpacing(0f, 1.15f)
        explain.setPadding(0, 0, 0, dp(12))
        container.addView(explain)

        val vaultBtn = Ui.text(this, "OPEN MCP VAULT  \u25b8  master, link, checkboxes, pauses", 12f, Ui.NUMERAL, true)
        vaultBtn.setPadding(dp(12), dp(12), dp(12), dp(12))
        vaultBtn.background = Ui.rounded(this, Ui.SLATE, Ui.CRIMSON, 12)
        vaultBtn.setOnClickListener { startActivity(Intent(this, VaultActivity::class.java)) }
        val vlp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        vlp.bottomMargin = dp(12)
        container.addView(vaultBtn, vlp)

        for (spec in ToolCatalog.tools) {
            val current = prefs.permission(spec.id) ?: ToolPermission.BLOCKED
            val card = LinearLayout(this)
            card.orientation = LinearLayout.VERTICAL
            card.setPadding(dp(14), dp(12), dp(14), dp(12))
            card.background = Ui.rounded(this, Ui.SLATE, Ui.STROKE, 14)

            val head = LinearLayout(this)
            head.orientation = LinearLayout.HORIZONTAL
            head.gravity = Gravity.CENTER_VERTICAL
            val name = Ui.text(this, spec.title, 17f, Ui.NUMERAL, true)
            head.addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val id = Ui.text(this, spec.id, 12f, Ui.DIM)
            head.addView(id)
            card.addView(head)

            val summary = Ui.text(this, spec.summary, 13f, Ui.TEXT)
            summary.setLineSpacing(0f, 1.1f)
            summary.setPadding(0, dp(4), 0, 0)
            card.addView(summary)

            val args = Ui.text(this, "Args: ${spec.args}", 12f, Ui.DIM)
            args.setPadding(0, dp(2), 0, dp(10))
            card.addView(args)

            val seg = LinearLayout(this)
            seg.orientation = LinearLayout.HORIZONTAL
            for (p in ToolPermission.values()) {
                val label = when (p) {
                    ToolPermission.ALLOWED -> "Allowed"
                    ToolPermission.ASK -> "Ask me"
                    ToolPermission.BLOCKED -> "Blocked"
                }
                val active = p == current
                val b = Ui.text(this, label, 12f, if (active) Ui.NUMERAL else Ui.MUTED, active)
                b.gravity = Gravity.CENTER
                b.setPadding(0, dp(10), 0, dp(10))
                b.background = Ui.rounded(this, if (active) Ui.CRIMSON else Ui.SLATE_LIGHT, if (active) 0 else Ui.STROKE, 10)
                b.setOnClickListener {
                    prefs.setPermission(spec.id, p)
                    render()
                }
                val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                lp.setMargins(dp(3), 0, dp(3), 0)
                seg.addView(b, lp)
            }
            card.addView(seg)

            val clp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            clp.bottomMargin = dp(10)
            container.addView(card, clp)
        }

        // ---- recent requests ----
        sectionLabel("RECENT TOOL REQUESTS")
        val log = prefs.log()
        if (log.isEmpty()) {
            val none = Ui.text(this, "No requests yet. They appear here when the AI sends a command.", 13f, Ui.MUTED)
            none.setPadding(0, 0, 0, dp(14))
            container.addView(none)
        } else {
            val fmt = SimpleDateFormat("dd MMM HH:mm:ss", Locale.US)
            for (entry in log) {
                val card = LinearLayout(this)
                card.orientation = LinearLayout.VERTICAL
                card.setPadding(dp(12), dp(10), dp(12), dp(10))
                card.background = Ui.rounded(this, Ui.SLATE, 0, 12)

                val head = LinearLayout(this)
                head.orientation = LinearLayout.HORIZONTAL
                head.gravity = Gravity.CENTER_VERTICAL
                val tool = Ui.text(this, entry.tool.ifBlank { "(no tool)" }, 14f, Ui.NUMERAL, true)
                head.addView(tool, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

                val st = entry.status.lowercase()
                val good = st == "done"
                val chip = Ui.text(this, st.uppercase(Locale.US), 11f, if (good) Ui.OK else Ui.ERROR, true)
                chip.setPadding(dp(8), dp(3), dp(8), dp(3))
                chip.background = Ui.rounded(this, Ui.SLATE_LIGHT, 0, 8)
                head.addView(chip)
                card.addView(head)

                val meta = Ui.text(
                    this,
                    fmt.format(Date(entry.ts)) + "  \u00b7  from " + entry.from.ifBlank { "unknown" },
                    11f, Ui.DIM
                )
                meta.setPadding(0, dp(2), 0, 0)
                card.addView(meta)

                if (entry.args.isNotBlank()) {
                    val a = Ui.text(this, entry.args, 12f, Ui.MUTED)
                    a.setPadding(0, dp(4), 0, 0)
                    card.addView(a)
                }
                val text = Ui.text(this, entry.text.ifBlank { "(no text)" }, 13f, Ui.TEXT)
                text.setLineSpacing(0f, 1.1f)
                text.setPadding(0, dp(4), 0, 0)
                card.addView(text)

                val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                lp.bottomMargin = dp(8)
                container.addView(card, lp)
            }
        }

        // ---- backup ----
        sectionLabel("BACKUP")
        val backupCard = LinearLayout(this)
        backupCard.orientation = LinearLayout.VERTICAL
        backupCard.setPadding(dp(14), dp(12), dp(14), dp(12))
        backupCard.background = Ui.rounded(this, Ui.SLATE, Ui.STROKE, 14)

        val backupText = Ui.text(
            this,
            "Export saves every setting in this launcher to one JSON file: modes, pins, dock apps, " +
                "app categories, MCP vault settings, floating button and its place, background " +
                "listening and Buffy Hands. Notes are not included. The MCP token is not included. " +
                "Import reads a backup file and replaces your current settings.",
            12.5f, Ui.MUTED
        )
        backupText.setLineSpacing(0f, 1.1f)
        backupCard.addView(backupText)

        val btnRow = LinearLayout(this)
        btnRow.orientation = LinearLayout.HORIZONTAL
        val exportBtn = Ui.text(this, "EXPORT BACKUP", 12f, Ui.NUMERAL, true)
        exportBtn.letterSpacing = 0.06f
        exportBtn.gravity = Gravity.CENTER
        exportBtn.setPadding(dp(10), dp(12), dp(10), dp(12))
        exportBtn.background = Ui.rounded(this, Ui.SLATE_LIGHT, Ui.CRIMSON, 10)
        exportBtn.setOnClickListener { startExport() }
        val elp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        elp.setMargins(0, dp(10), dp(4), 0)
        btnRow.addView(exportBtn, elp)

        val importBtn = Ui.text(this, "IMPORT BACKUP", 12f, Ui.NUMERAL, true)
        importBtn.letterSpacing = 0.06f
        importBtn.gravity = Gravity.CENTER
        importBtn.setPadding(dp(10), dp(12), dp(10), dp(12))
        importBtn.background = Ui.rounded(this, Ui.SLATE_LIGHT, Ui.CRIMSON, 10)
        importBtn.setOnClickListener { startImport() }
        val ilp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        ilp.setMargins(dp(4), dp(10), 0, 0)
        btnRow.addView(importBtn, ilp)
        backupCard.addView(btnRow)

        if (backupStatus.isNotBlank()) {
            val status = Ui.text(
                this, backupStatus, 12.5f,
                if (backupStatusIsError) Ui.ERROR else Ui.OK, true
            )
            status.setLineSpacing(0f, 1.1f)
            status.setPadding(0, dp(10), 0, 0)
            backupCard.addView(status)
        }

        val blp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        blp.bottomMargin = dp(4)
        container.addView(backupCard, blp)

        // ---- bridge ----
        sectionLabel("MCP BRIDGE")
        val bridge = LinearLayout(this)
        bridge.orientation = LinearLayout.VERTICAL
        bridge.setPadding(dp(14), dp(12), dp(14), dp(12))
        bridge.background = Ui.rounded(this, Ui.SLATE, Ui.STROKE, 14)

        val lastPoll = prefs.lastPoll()
        val pollText = if (lastPoll > 0L)
            SimpleDateFormat("dd MMM HH:mm:ss", Locale.US).format(Date(lastPoll))
        else "not yet"
        val err = prefs.bridgeError()
        val lines = listOf(
            "Row id:  ${RowCodec.ROW_ID}",
            "Table:  public.${RowCodec.TABLE}",
            "Base URL:  ${BridgeClient.BASE}",
            "Shared token:  ${RowCodec.ROOM_TOKEN}",
            "Polls every 4 seconds while the app is on screen. It stops when the app is in the background.",
            "Last poll:  $pollText",
            if (err.isBlank()) "Last error:  none" else "Last error:  $err"
        )
        for (line in lines) {
            val t = Ui.text(this, line, 12f, if (line.startsWith("Last error") && err.isNotBlank()) Ui.ERROR else Ui.MUTED)
            t.setLineSpacing(0f, 1.1f)
            t.setPadding(0, dp(2), 0, dp(2))
            bridge.addView(t)
        }
        container.addView(bridge)
    }

    // ---- backup and restore (v0.7.0) ----

    private fun appVersion(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (e: Exception) {
        ""
    }

    private fun startExport() {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/json")
            .putExtra(Intent.EXTRA_TITLE, "obsidian-core-backup-$stamp.json")
        try {
            startActivityForResult(intent, REQ_EXPORT)
        } catch (e: Exception) {
            backupStatus = "No file picker found on this phone."
            backupStatusIsError = true
            render()
        }
    }

    private fun startImport() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/json")
        try {
            startActivityForResult(intent, REQ_IMPORT)
        } catch (e: Exception) {
            backupStatus = "No file picker found on this phone."
            backupStatusIsError = true
            render()
        }
    }

    private fun showBackupResult(message: String, isError: Boolean) {
        backupStatus = message
        backupStatusIsError = isError
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        render()
    }

    @Deprecated("Uses the plain Activity result callback, no AndroidX.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        if (requestCode == REQ_EXPORT) {
            val text = Backup.exportText(prefs.backupSnapshot(), appVersion(), System.currentTimeMillis())
            val written = try {
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(text.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
                true
            } catch (e: Exception) {
                false
            }
            if (written) {
                showBackupResult("Backup exported.", false)
            } else {
                showBackupResult("Could not write the backup file. Nothing changed.", true)
            }
            return
        }
        if (requestCode == REQ_IMPORT) {
            val text = try {
                contentResolver.openInputStream(uri)?.use { readLimited(it, MAX_BACKUP_BYTES) }
            } catch (e: Exception) {
                ""
            }
            val read = Backup.decode(text)
            val snapshot = read.snapshot
            if (snapshot == null) {
                showBackupResult(Backup.INVALID_MESSAGE, true)
                return
            }
            AlertDialog.Builder(this)
                .setTitle("Import backup")
                .setMessage(Backup.CONFIRM_MESSAGE)
                .setPositiveButton("Continue") { _, _ -> applyImported(read) }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun applyImported(read: com.michaellearns.obsidiancore.core.BackupRead) {
        val snapshot = read.snapshot ?: return
        prefs.applyBackup(snapshot)
        // Match the running services to the restored switches.
        McpDotService.sync(this)
        McpPollService.sync(this)
        if (!snapshot.handsOn) BuffyHandsService.hidePointerIfRunning()
        val msg = Backup.restoredMessage(Backup.counts(snapshot), read.skipped)
        showBackupResult(msg, false)
    }

    /** Read at most max+1 bytes; null when the file is too big. */
    private fun readLimited(input: InputStream, max: Int): String? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > max) return null
            out.write(buf, 0, n)
        }
        return out.toString("UTF-8")
    }

    private fun sectionLabel(value: String) {
        val t: TextView = Ui.text(this, value, 12f, Ui.NUMERAL, true)
        t.letterSpacing = 0.14f
        t.setPadding(0, dp(14), 0, dp(6))
        container.addView(t)
    }

    companion object {
        private const val REQ_EXPORT = 701
        private const val REQ_IMPORT = 702
        private const val MAX_BACKUP_BYTES = 1_048_576
    }
}

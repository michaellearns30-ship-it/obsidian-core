package com.michaellearns.obsidiancore

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.EditText
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.michaellearns.obsidiancore.core.AppSearch
import com.michaellearns.obsidiancore.core.Backup
import com.michaellearns.obsidiancore.core.Folder
import com.michaellearns.obsidiancore.core.Folders
import com.michaellearns.obsidiancore.core.GestureAction
import com.michaellearns.obsidiancore.core.GestureKind
import com.michaellearns.obsidiancore.core.GestureTrigger
import com.michaellearns.obsidiancore.core.Gestures
import com.michaellearns.obsidiancore.core.Hidden
import com.michaellearns.obsidiancore.core.IconSize
import com.michaellearns.obsidiancore.core.PinTries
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

        // ---- look: icon size ----
        sectionLabel("LOOK")
        addLookSection()

        // ---- folders ----
        sectionLabel("FOLDERS")
        addFoldersSection()

        // ---- gestures ----
        sectionLabel("GESTURES")
        addGesturesSection()

        // ---- hidden apps with a PIN ----
        sectionLabel("HIDDEN APPS")
        addHiddenSection()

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
                "listening, Buffy Hands, icon size, folders, gestures, the hidden app list and the salted PIN hash " +
                "with its salt (never the PIN digits). Notes are not included. The MCP token is " +
                "not included. Import reads a backup file and replaces your current settings.",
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

    // ---- look: icon size (v0.10.0) ----

    private fun addLookSection() {
        val current = prefs.iconSize()

        val rowTitle = Ui.text(this, "Icon size", 16f, Ui.NUMERAL, true)
        rowTitle.setPadding(0, 0, 0, dp(6))
        container.addView(rowTitle)

        val seg = LinearLayout(this)
        seg.orientation = LinearLayout.HORIZONTAL
        for (size in IconSize.values()) {
            val active = size == current
            val b = Ui.text(this, size.label, 11f, if (active) Ui.NUMERAL else Ui.MUTED, active)
            b.gravity = Gravity.CENTER
            b.setPadding(0, dp(10), 0, dp(10))
            b.background = Ui.rounded(this, if (active) Ui.CRIMSON else Ui.SLATE_LIGHT, if (active) 0 else Ui.STROKE, 10)
            b.setOnClickListener {
                prefs.setIconSize(size)
                render()
            }
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            lp.setMargins(dp(2), 0, dp(2), 0)
            seg.addView(b, lp)
        }
        container.addView(seg, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val hint = Ui.text(
            this,
            if (current == IconSize.NORMAL) "Normal is the default size." else "Icon size: ${current.label}.",
            12f, Ui.DIM, true
        )
        hint.setPadding(0, dp(6), 0, dp(8))
        container.addView(hint)

        // Sample row: the chosen icon and label size shown in place.
        val sample = LinearLayout(this)
        sample.orientation = LinearLayout.HORIZONTAL
        sample.gravity = Gravity.CENTER
        sample.setPadding(dp(8), dp(10), dp(8), dp(10))
        sample.background = Ui.rounded(this, Ui.SLATE, Ui.STROKE, 14)
        val sampleIcon = try {
            Apps.icon(this, packageName)
        } catch (e: Exception) {
            null
        }
        for (name in listOf("App", "Search", "Maps")) {
            val cell = LinearLayout(this)
            cell.orientation = LinearLayout.VERTICAL
            cell.gravity = Gravity.CENTER_HORIZONTAL
            cell.setPadding(dp(8), dp(4), dp(8), dp(4))
            val iv = ImageView(this)
            if (sampleIcon != null) iv.setImageDrawable(sampleIcon) else iv.setImageResource(android.R.drawable.sym_def_app_icon)
            cell.addView(iv, LinearLayout.LayoutParams(dp(current.gridIconDp), dp(current.gridIconDp)))
            val label = Ui.text(this, name, current.gridLabelSp, Ui.TEXT)
            label.gravity = Gravity.CENTER
            label.maxLines = 1
            label.setPadding(0, dp(3), 0, 0)
            cell.addView(label)
            sample.addView(cell, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        container.addView(sample, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val note = Ui.text(
            this,
            "Changes the home grid, dock, drawer and hidden apps list together. " +
                "The home screen updates as soon as you go back to it.",
            12f, Ui.MUTED
        )
        note.setLineSpacing(0f, 1.1f)
        note.setPadding(0, dp(6), 0, dp(6))
        container.addView(note)
    }

    // ---- folders (v0.11.0) ----

    private fun addFoldersSection() {
        val folders = prefs.folders()

        val note = Ui.text(
            this,
            "Folders show at the top of the app drawer as one row each. Tap a folder to open its apps. " +
                "The apps stay installed; deleting a folder never deletes an app. " +
                "A hidden app in a folder stays hidden.",
            12.5f, Ui.MUTED
        )
        note.setLineSpacing(0f, 1.1f)
        note.setPadding(0, 0, 0, dp(10))
        container.addView(note)

        val newBtn = Ui.text(this, "NEW FOLDER", 12f, Ui.NUMERAL, true)
        newBtn.letterSpacing = 0.06f
        newBtn.gravity = Gravity.CENTER
        newBtn.setPadding(dp(12), dp(12), dp(12), dp(12))
        newBtn.background = Ui.rounded(this, Ui.SLATE_LIGHT, Ui.CRIMSON, 12)
        newBtn.setOnClickListener { newFolderDialog() }
        val nlp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        nlp.bottomMargin = dp(10)
        container.addView(newBtn, nlp)

        if (folders.isEmpty()) {
            val none = Ui.text(this, "No folders yet.", 13f, Ui.MUTED)
            none.setPadding(0, dp(2), 0, dp(8))
            container.addView(none)
            return
        }

        val installed = try {
            Apps.load(this)
        } catch (e: Exception) {
            emptyList()
        }
        val installedPkgs = installed.map { it.pkg }.toSet()
        val byPkg = installed.associateBy { it.pkg }
        val hidden = prefs.hiddenApps()

        for ((index, folder) in folders.withIndex()) {
            val card = LinearLayout(this)
            card.orientation = LinearLayout.VERTICAL
            card.setPadding(dp(14), dp(12), dp(14), dp(12))
            card.background = Ui.rounded(this, Ui.SLATE, Ui.STROKE, 14)

            val head = LinearLayout(this)
            head.orientation = LinearLayout.HORIZONTAL
            head.gravity = Gravity.CENTER_VERTICAL
            val name = Ui.text(this, folder.name, 16f, Ui.NUMERAL, true)
            name.maxLines = 1
            name.ellipsize = TextUtils.TruncateAt.END
            head.addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val shownPkgs = Folders.visiblePkgs(folder, installedPkgs, hidden)
            val count = Ui.text(this, Folders.countLabel(shownPkgs.size), 12f, Ui.MUTED, true)
            head.addView(count)
            card.addView(head)

            val appsText = if (shownPkgs.isEmpty()) {
                "No apps shown."
            } else {
                shownPkgs.map { byPkg[it]?.label ?: it }.joinToString(", ")
            }
            val appsLine = Ui.text(this, appsText, 12.5f, Ui.MUTED)
            appsLine.setLineSpacing(0f, 1.1f)
            appsLine.setPadding(0, dp(4), 0, 0)
            card.addView(appsLine)

            val hint = Ui.text(this, "Long-press to rename, change apps or delete.", 11f, Ui.DIM)
            hint.setPadding(0, dp(6), 0, 0)
            card.addView(hint)

            card.setOnLongClickListener {
                folderActionsDialog(index, folder)
                true
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dp(8)
            container.addView(card, lp)
        }
    }

    private fun folderActionsDialog(index: Int, folder: Folder) {
        val labels = arrayOf("RENAME", "CHANGE APPS", "DELETE")
        AlertDialog.Builder(this)
            .setTitle(folder.name)
            .setItems(labels) { _, which ->
                when (which) {
                    0 -> renameFolderDialog(index, folder)
                    1 -> changeFolderAppsDialog(index, folder)
                    2 -> deleteFolderDialog(index, folder)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun nameInput(text: String): EditText {
        val input = EditText(this)
        input.hint = "Folder name"
        input.setSingleLine(true)
        input.setTextColor(Ui.NUMERAL)
        input.setHintTextColor(Ui.DIM)
        input.setTextSize(16f)
        input.inputType = InputType.TYPE_CLASS_TEXT
        if (text.isNotEmpty()) input.setText(text)
        input.setPadding(dp(16), dp(12), dp(16), dp(12))
        return input
    }

    private fun newFolderDialog() {
        val input = nameInput("")
        val wrap = LinearLayout(this)
        wrap.setPadding(dp(20), dp(8), dp(20), 0)
        wrap.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val dlg = AlertDialog.Builder(this)
            .setTitle("New folder")
            .setMessage("Pick a name, then pick its apps. Up to ${Folders.MAX_NAME_LEN} characters.")
            .setView(wrap)
            .setPositiveButton("Next", null)
            .setNegativeButton("Cancel", null)
            .create()
        dlg.show()
        dlg.getButton(AlertDialog.BUTTON_POSITIVE)?.setOnClickListener {
            val name = Folders.cleanName(input.text.toString())
            if (name == null) {
                Toast.makeText(this, "Type a name of 1 to ${Folders.MAX_NAME_LEN} characters.", Toast.LENGTH_LONG).show()
            } else {
                dlg.dismiss()
                folderAppsDialog("Apps in $name", emptyList()) { picked ->
                    val out = Folders.create(prefs.folders(), name, picked)
                    if (out == null) {
                        Toast.makeText(this, "Could not save the folder. The folder list may be full.", Toast.LENGTH_LONG).show()
                    } else {
                        prefs.setFolders(out)
                        render()
                    }
                }
            }
        }
    }

    private fun renameFolderDialog(index: Int, folder: Folder) {
        val input = nameInput(folder.name)
        val wrap = LinearLayout(this)
        wrap.setPadding(dp(20), dp(8), dp(20), 0)
        wrap.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        AlertDialog.Builder(this)
            .setTitle("Rename folder")
            .setView(wrap)
            .setPositiveButton("Save") { _, _ ->
                val out = Folders.rename(prefs.folders(), index, input.text.toString())
                if (out == null) {
                    Toast.makeText(this, "Type a name of 1 to ${Folders.MAX_NAME_LEN} characters.", Toast.LENGTH_LONG).show()
                } else {
                    prefs.setFolders(out)
                    render()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun changeFolderAppsDialog(index: Int, folder: Folder) {
        folderAppsDialog("Apps in ${folder.name}", folder.apps) { picked ->
            val out = Folders.changeApps(prefs.folders(), index, picked)
            if (out != null) {
                prefs.setFolders(out)
                render()
            }
        }
    }

    private fun deleteFolderDialog(index: Int, folder: Folder) {
        AlertDialog.Builder(this)
            .setTitle("Delete folder")
            .setMessage("Delete the folder \"${folder.name}\"? The apps stay installed.")
            .setPositiveButton("Delete") { _, _ ->
                prefs.setFolders(Folders.delete(prefs.folders(), index))
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** Searchable app list with a checkbox each. Calls onSave with the picked packages. */
    private fun folderAppsDialog(title: String, initial: List<String>, onSave: (List<String>) -> Unit) {
        val checked = LinkedHashSet<String>(initial)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(12), dp(8), dp(12), dp(4))

        val input = EditText(this)
        input.hint = "Search apps"
        input.setSingleLine(true)
        input.setTextColor(Ui.NUMERAL)
        input.setHintTextColor(Ui.DIM)
        input.setTextSize(15f)
        input.inputType = InputType.TYPE_CLASS_TEXT
        col.addView(input)

        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        val scroll = ScrollView(this)
        scroll.addView(list, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(320)))

        val hidden = prefs.hiddenApps()
        val allApps = try {
            Apps.load(this)
        } catch (e: Exception) {
            emptyList()
        }
        val visibleApps = allApps.filter { it.pkg !in hidden }

        fun fill(query: String) {
            list.removeAllViews()
            val found = AppSearch.filter(visibleApps, query, 200)
            if (found.isEmpty()) {
                val none = Ui.text(this, "No app found.", 13f, Ui.MUTED)
                none.setPadding(dp(4), dp(12), dp(4), dp(12))
                list.addView(none)
                return
            }
            for (app in found) {
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER_VERTICAL
                row.setPadding(dp(4), dp(10), dp(4), dp(10))

                val inFolder = app.pkg in checked
                val box = Ui.text(
                    this,
                    if (inFolder) "[x]" else "[ ]",
                    15f,
                    if (inFolder) Ui.CRIMSON_BRIGHT else Ui.DIM,
                    true
                )
                box.setPadding(0, 0, dp(10), 0)
                row.addView(box)

                val label = Ui.text(this, app.label, 15f, Ui.TEXT)
                row.addView(label)

                row.setOnClickListener {
                    val nowIn = app.pkg !in checked
                    if (nowIn) checked.add(app.pkg) else checked.remove(app.pkg)
                    box.text = if (nowIn) "[x]" else "[ ]"
                    box.setTextColor(if (nowIn) Ui.CRIMSON_BRIGHT else Ui.DIM)
                }
                list.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
        }
        fill("")
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                fill(s?.toString() ?: "")
            }
        })

        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(col)
            .setPositiveButton("Save") { _, _ -> onSave(checked.toList()) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---- home screen gestures (v0.8.0) ----

    private fun addGesturesSection() {
        val appLabels = try {
            Apps.load(this).associate { it.pkg to it.label }
        } catch (e: Exception) {
            emptyMap()
        }
        val note = Ui.text(
            this,
            "These work on empty home screen space only. Taps on icons, the dock, the mode strip " +
                "and the APPS handle keep working as before, and so do the one-finger swipes.",
            12.5f, Ui.MUTED
        )
        note.setLineSpacing(0f, 1.1f)
        note.setPadding(0, 0, 0, dp(10))
        container.addView(note)

        for (trigger in GestureTrigger.values()) {
            val action = prefs.gesture(trigger)
            val card = LinearLayout(this)
            card.orientation = LinearLayout.VERTICAL
            card.setPadding(dp(14), dp(12), dp(14), dp(12))
            card.background = Ui.rounded(this, Ui.SLATE, if (action == null) Ui.STROKE else Ui.CRIMSON, 14)

            val name = Ui.text(this, trigger.label, 16f, Ui.NUMERAL, true)
            card.addView(name)

            val hint = Ui.text(
                this,
                Gestures.hint(action) { pkg -> appLabels[pkg] ?: pkg },
                12.5f,
                if (action == null) Ui.DIM else Ui.OK,
                true
            )
            hint.setPadding(0, dp(3), 0, 0)
            card.addView(hint)

            card.setOnClickListener { gesturePicker(trigger) }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dp(8)
            container.addView(card, lp)
        }
    }

    private fun gesturePicker(trigger: GestureTrigger) {
        val labels = arrayOf(
            "Off",
            "Open an app",
            "Open the app drawer",
            "Open search",
            "Open the MCP Vault",
            "Open Settings",
            "Open a link"
        )
        AlertDialog.Builder(this)
            .setTitle(trigger.label)
            .setItems(labels) { _, which ->
                when (which) {
                    0 -> { prefs.setGesture(trigger, null); render() }
                    1 -> gestureAppPicker(trigger)
                    2 -> { prefs.setGesture(trigger, GestureAction(GestureKind.OPEN_DRAWER)); render() }
                    3 -> { prefs.setGesture(trigger, GestureAction(GestureKind.OPEN_SEARCH)); render() }
                    4 -> { prefs.setGesture(trigger, GestureAction(GestureKind.OPEN_VAULT)); render() }
                    5 -> { prefs.setGesture(trigger, GestureAction(GestureKind.OPEN_SETTINGS)); render() }
                    6 -> gestureLinkDialog(trigger)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun gestureAppPicker(trigger: GestureTrigger) {
        val apps = try {
            Apps.load(this)
        } catch (e: Exception) {
            emptyList()
        }
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20), dp(8), dp(20), dp(4))

        val input = EditText(this)
        input.hint = "Search apps"
        input.setSingleLine(true)
        input.setTextColor(Ui.NUMERAL)
        input.setHintTextColor(Ui.DIM)
        input.setTextSize(15f)
        input.inputType = InputType.TYPE_CLASS_TEXT
        col.addView(input)

        val scroll = ScrollView(this)
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        scroll.addView(list, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(320)))

        val dialog = AlertDialog.Builder(this)
            .setTitle("Open an app")
            .setView(col)
            .setNegativeButton("Cancel", null)
            .create()

        val hiddenPkgs = prefs.hiddenApps()
        fun fill(query: String) {
            list.removeAllViews()
            val found = AppSearch.filter(apps.filter { it.pkg !in hiddenPkgs }, query, 60)
            if (found.isEmpty()) {
                val none = Ui.text(this, "No app found.", 13f, Ui.MUTED)
                none.setPadding(dp(4), dp(12), dp(4), dp(12))
                list.addView(none)
                return
            }
            for (app in found) {
                val item = Ui.text(this, app.label, 15f, Ui.TEXT)
                item.setPadding(dp(4), dp(12), dp(4), dp(12))
                item.setOnClickListener {
                    prefs.setGesture(trigger, GestureAction(GestureKind.OPEN_APP, app.pkg))
                    dialog.dismiss()
                    render()
                }
                list.addView(item)
            }
        }
        fill("")
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                fill(s?.toString() ?: "")
            }
        })
        dialog.show()
    }

    private fun gestureLinkDialog(trigger: GestureTrigger) {
        val existing = prefs.gesture(trigger)
        val input = EditText(this)
        input.hint = "https://example.com"
        input.setSingleLine(true)
        input.setTextColor(Ui.NUMERAL)
        input.setHintTextColor(Ui.DIM)
        input.setTextSize(15f)
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        if (existing != null && existing.kind == GestureKind.OPEN_URL) input.setText(existing.value)
        input.setPadding(dp(16), dp(12), dp(16), dp(12))
        val wrap = LinearLayout(this)
        wrap.setPadding(dp(20), dp(8), dp(20), 0)
        wrap.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        AlertDialog.Builder(this)
            .setTitle("Open a link")
            .setMessage("Type a link that starts with http:// or https://.")
            .setView(wrap)
            .setPositiveButton("Save") { _, _ ->
                val url = Gestures.normalizeUrl(input.text.toString())
                if (url == null) {
                    Toast.makeText(this, "Use a link that starts with http:// or https://.", Toast.LENGTH_LONG).show()
                } else {
                    prefs.setGesture(trigger, GestureAction(GestureKind.OPEN_URL, url))
                    render()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---- hidden apps with a PIN (v0.9.0) ----

    private fun hiddenCountText(n: Int): String =
        if (n == 0) "Nothing hidden." else if (n == 1) "1 hidden app." else "$n hidden apps."

    private fun addHiddenSection() {
        val hidden = prefs.hiddenApps().toMutableSet()
        val hasPin = prefs.hasPin()

        val note = Ui.text(
            this,
            "Checked apps disappear from the app drawer, search results, the home grid and dock, " +
                "and the app picker for gestures. They open only from the hidden list. " +
                Hidden.PLAIN_NOTE,
            12.5f, Ui.MUTED
        )
        note.setLineSpacing(0f, 1.1f)
        note.setPadding(0, 0, 0, dp(10))
        container.addView(note)

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(14), dp(12), dp(14), dp(12))
        card.background = Ui.rounded(this, Ui.SLATE, Ui.STROKE, 14)

        val state = Ui.text(
            this,
            if (hasPin) "PIN set. The hidden list asks for the PIN." else Hidden.NO_PIN_MESSAGE,
            13f,
            if (hasPin) Ui.OK else Ui.ERROR,
            true
        )
        card.addView(state)

        val plain = Ui.text(
            this,
            "The phone stores only a salted hash of the PIN, never the digits. " +
                "A wrong PIN adds a short wait after five tries, at most one minute.",
            12f, Ui.DIM
        )
        plain.setLineSpacing(0f, 1.1f)
        plain.setPadding(0, dp(3), 0, dp(10))
        card.addView(plain)

        fun addButton(label: String, primary: Boolean, onClick: () -> Unit) {
            val b = Ui.text(this, label, 12f, if (primary) Ui.NUMERAL else Ui.TEXT, true)
            b.letterSpacing = 0.06f
            b.gravity = Gravity.CENTER
            b.setPadding(dp(12), dp(12), dp(12), dp(12))
            b.background = Ui.rounded(
                this,
                if (primary) Ui.CRIMSON else Ui.SLATE_LIGHT,
                if (primary) 0 else Ui.STROKE,
                12
            )
            b.setOnClickListener { onClick() }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dp(8)
            card.addView(b, lp)
        }

        addButton(if (hasPin) "CHANGE PIN" else "SET PIN", false) {
            if (hasPin) changePinDialog() else setPinDialog()
        }
        if (hasPin) {
            addButton("REMOVE PIN", false) { removePinDialog() }
        }
        addButton("OPEN HIDDEN APPS", true) {
            startActivity(Intent(this, HiddenAppsActivity::class.java))
        }
        val clp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        clp.bottomMargin = dp(6)
        container.addView(card, clp)

        val pickTitle = Ui.text(this, "CHOOSE HIDDEN APPS", 12f, Ui.MUTED, true)
        pickTitle.letterSpacing = 0.08f
        pickTitle.setPadding(0, dp(8), 0, dp(4))
        container.addView(pickTitle)

        val countLabel = Ui.text(this, hiddenCountText(hidden.size), 12f, Ui.DIM, true)
        countLabel.setPadding(0, 0, 0, dp(6))
        container.addView(countLabel)

        val input = EditText(this)
        input.hint = "Search apps"
        input.setSingleLine(true)
        input.setTextColor(Ui.NUMERAL)
        input.setHintTextColor(Ui.DIM)
        input.setTextSize(15f)
        input.inputType = InputType.TYPE_CLASS_TEXT
        input.background = Ui.rounded(this, Ui.SLATE, Ui.STROKE, 12)
        input.setPadding(dp(12), dp(10), dp(12), dp(10))
        container.addView(input)

        val allApps = try {
            Apps.load(this)
        } catch (e: Exception) {
            emptyList()
        }
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        list.setPadding(0, dp(6), 0, 0)
        val listScroll = ScrollView(this)
        listScroll.isVerticalScrollBarEnabled = false
        listScroll.addView(list, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val slp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(320))
        slp.bottomMargin = dp(10)
        container.addView(listScroll, slp)

        fun fill(query: String) {
            list.removeAllViews()
            val found = AppSearch.filter(allApps, query, 200)
            if (found.isEmpty()) {
                val none = Ui.text(this, "No app found.", 13f, Ui.MUTED)
                none.setPadding(dp(4), dp(12), dp(4), dp(12))
                list.addView(none)
                return
            }
            for (app in found) {
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER_VERTICAL
                row.setPadding(dp(4), dp(10), dp(4), dp(10))

                val box = Ui.text(
                    this,
                    if (app.pkg in hidden) "[x]" else "[ ]",
                    15f,
                    if (app.pkg in hidden) Ui.CRIMSON_BRIGHT else Ui.DIM,
                    true
                )
                box.setPadding(0, 0, dp(10), 0)
                row.addView(box)

                val label = Ui.text(this, app.label, 15f, Ui.TEXT)
                row.addView(label)

                row.setOnClickListener {
                    val nowHidden = app.pkg !in hidden
                    prefs.setHidden(app.pkg, nowHidden)
                    if (nowHidden) hidden.add(app.pkg) else hidden.remove(app.pkg)
                    box.text = if (nowHidden) "[x]" else "[ ]"
                    box.setTextColor(if (nowHidden) Ui.CRIMSON_BRIGHT else Ui.DIM)
                    countLabel.text = hiddenCountText(hidden.size)
                }
                list.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
        }
        fill("")
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                fill(s?.toString() ?: "")
            }
        })
    }

    private fun pinField(hint: String): EditText {
        val e = EditText(this)
        e.hint = hint
        e.setSingleLine(true)
        e.setTextColor(Ui.NUMERAL)
        e.setHintTextColor(Ui.DIM)
        e.setTextSize(16f)
        e.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        e.setPadding(dp(12), dp(10), dp(12), dp(10))
        return e
    }

    private fun pinForm(vararg hints: String): Pair<LinearLayout, List<EditText>> {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20), dp(8), dp(20), 0)
        val fields = ArrayList<EditText>()
        for (h in hints) {
            val f = pinField(h)
            fields.add(f)
            col.addView(f, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        return Pair(col, fields)
    }

    /** Check the current PIN for Change PIN / Remove PIN. Returns false and shows a short message when wrong or waiting. */
    private fun currentPinOk(typed: String): Boolean {
        val now = System.currentTimeMillis()
        val lock = prefs.pinLock()
        val secs = PinTries.secondsLeft(lock, now)
        if (!PinTries.canTry(lock, now)) {
            Toast.makeText(this, "Wait $secs s before the next try.", Toast.LENGTH_LONG).show()
            return false
        }
        if (Hidden.verify(typed, prefs.pinRecord())) return true
        val next = prefs.recordPinWrong(now)
        val wait = PinTries.secondsLeft(next, now)
        val msg = if (wait > 0) "Wrong PIN. Wait $wait s before the next try." else "Wrong PIN."
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        return false
    }

    private fun setPinDialog() {
        val (col, fields) = pinForm("PIN (4 to 8 digits)", "Type the PIN again")
        val dlg = AlertDialog.Builder(this)
            .setTitle("Set PIN")
            .setMessage(
                "Pick 4 to 8 digits. The phone stores only a salted hash, never the digits. " +
                    "The PIN is asked before the hidden list opens. " + Hidden.PLAIN_NOTE
            )
            .setView(col)
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
            .create()
        dlg.show()
        dlg.getButton(AlertDialog.BUTTON_POSITIVE)?.setOnClickListener {
            val p1 = fields[0].text.toString()
            val p2 = fields[1].text.toString()
            when {
                !Hidden.validPin(p1) ->
                    Toast.makeText(this, "Use 4 to 8 digits only.", Toast.LENGTH_LONG).show()
                p1 != p2 ->
                    Toast.makeText(this, "The two PINs do not match.", Toast.LENGTH_LONG).show()
                prefs.setPin(p1) -> {
                    dlg.dismiss()
                    render()
                }
                else -> Toast.makeText(this, "Could not save the PIN.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun changePinDialog() {
        val (col, fields) = pinForm("Current PIN", "New PIN (4 to 8 digits)", "Type the new PIN again")
        val dlg = AlertDialog.Builder(this)
            .setTitle("Change PIN")
            .setView(col)
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
            .create()
        dlg.show()
        dlg.getButton(AlertDialog.BUTTON_POSITIVE)?.setOnClickListener {
            if (!currentPinOk(fields[0].text.toString())) return@setOnClickListener
            val p1 = fields[1].text.toString()
            val p2 = fields[2].text.toString()
            when {
                !Hidden.validPin(p1) ->
                    Toast.makeText(this, "Use 4 to 8 digits only.", Toast.LENGTH_LONG).show()
                p1 != p2 ->
                    Toast.makeText(this, "The two new PINs do not match.", Toast.LENGTH_LONG).show()
                prefs.setPin(p1) -> {
                    dlg.dismiss()
                    render()
                }
                else -> Toast.makeText(this, "Could not save the PIN.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun removePinDialog() {
        val (col, fields) = pinForm("Current PIN")
        val dlg = AlertDialog.Builder(this)
            .setTitle("Remove PIN")
            .setMessage("Hidden apps stay hidden. The hidden list opens without a PIN after this.")
            .setView(col)
            .setPositiveButton("Remove", null)
            .setNegativeButton("Cancel", null)
            .create()
        dlg.show()
        dlg.getButton(AlertDialog.BUTTON_POSITIVE)?.setOnClickListener {
            if (!currentPinOk(fields[0].text.toString())) return@setOnClickListener
            prefs.removePin()
            dlg.dismiss()
            render()
            Toast.makeText(this, "PIN removed. Hidden apps stay hidden.", Toast.LENGTH_LONG).show()
        }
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

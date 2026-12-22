package com.michaellearns.obsidiancore

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.michaellearns.obsidiancore.core.RowCodec
import com.michaellearns.obsidiancore.core.ToolCatalog
import com.michaellearns.obsidiancore.core.ToolPermission
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SettingsActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var container: LinearLayout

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

    private fun sectionLabel(value: String) {
        val t: TextView = Ui.text(this, value, 12f, Ui.NUMERAL, true)
        t.letterSpacing = 0.14f
        t.setPadding(0, dp(14), 0, dp(6))
        container.addView(t)
    }
}

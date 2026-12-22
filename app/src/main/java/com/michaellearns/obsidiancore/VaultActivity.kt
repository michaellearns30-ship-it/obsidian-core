package com.michaellearns.obsidiancore

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.Toast
import com.michaellearns.obsidiancore.core.BuffyHands
import com.michaellearns.obsidiancore.core.McpVault
import com.michaellearns.obsidiancore.core.ToolCatalog
import com.michaellearns.obsidiancore.core.ToolPermission
import com.michaellearns.obsidiancore.core.ToolSpec

/**
 * The MCP permissions vault: master switch, link switch, background listening,
 * Buffy Hands, floating button, pause all, and one checkbox + pause control per
 * MCP tool. Real state only, stored on the phone.
 */
class VaultActivity : Activity() {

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
        // Starts the floating dot as soon as the overlay permission is granted.
        McpDotService.sync(this)
        // Start or stop background listening to match the switches.
        McpPollService.sync(this)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        render()
    }

    private fun dp(v: Int): Int = Ui.dp(this, v)

    private fun tint(): ColorStateList = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
        intArrayOf(Ui.CRIMSON_BRIGHT, Ui.STROKE)
    )

    private fun render() {
        val now = System.currentTimeMillis()
        // A pause that ran out turns into "ask me again" before we show anything.
        prefs.expirePauses(now)
        container.removeAllViews()

        val back = Ui.text(this, "\u2039  Back to home", 14f, Ui.MUTED, true)
        back.setPadding(0, dp(8), 0, dp(8))
        back.setOnClickListener { finish() }
        container.addView(back)

        val title = Ui.text(this, "MCP VAULT", 24f, Ui.NUMERAL, true)
        title.letterSpacing = 0.08f
        container.addView(title)
        val sub = Ui.text(this, "Allow or block each MCP tool", 14f, Ui.MUTED)
        sub.setPadding(0, dp(2), 0, dp(14))
        container.addView(sub)

        // ---- master switch ----
        sectionLabel("MASTER")
        addSwitchCard(
            title = "MCP access",
            desc = "Master switch for all MCP tools.",
            checked = prefs.mcpMaster()
        ) { on ->
            prefs.setMcpMaster(on)
            McpPollService.sync(this)
            render()
        }
        val masterHint = Ui.text(
            this,
            if (prefs.mcpMaster()) "On: the tool switches below decide what can run."
            else "Off: every MCP tool is blocked. Callers get a denied answer.",
            12f, if (prefs.mcpMaster()) Ui.MUTED else Ui.ERROR
        )
        masterHint.setPadding(dp(4), dp(8), dp(4), 0)
        container.addView(masterHint)

        // ---- link switch ----
        sectionLabel("MCP LINK")
        addSwitchCard(
            title = "MCP link",
            desc = "Other chats reach this launcher through the Supabase room link. Off: their calls are refused.",
            checked = prefs.mcpLink()
        ) { on ->
            prefs.setMcpLink(on)
            McpPollService.sync(this)
            render()
        }

        // ---- background listening ----
        sectionLabel("BACKGROUND LISTENING")
        addBackgroundSection()

        // ---- Buffy Hands ----
        sectionLabel("BUFFY HANDS")
        addHandsSection()

        // ---- floating MCP dot ----
        sectionLabel("FLOATING BUTTON")
        addDotSection()

        // ---- explanation ----
        val explain = Ui.text(
            this,
            "A blocked tool returns a denied answer to the caller and does nothing. " +
                "A pause blocks a tool for a set time. When the time runs out, the phone asks you again " +
                "before the tool can run; it is not silently allowed again.",
            13f, Ui.MUTED
        )
        explain.setLineSpacing(0f, 1.15f)
        explain.setPadding(0, dp(12), 0, dp(2))
        container.addView(explain)

        // ---- pause all ----
        sectionLabel("PAUSE ALL")
        val allUntil = prefs.pauseAllUntil()
        val allPaused = allUntil > now
        val allCard = LinearLayout(this)
        allCard.orientation = LinearLayout.VERTICAL
        allCard.setPadding(dp(14), dp(12), dp(14), dp(12))
        allCard.background = Ui.rounded(this, Ui.SLATE, if (allPaused) Ui.CRIMSON_BRIGHT else Ui.STROKE, 14)

        val allRow = LinearLayout(this)
        allRow.orientation = LinearLayout.HORIZONTAL
        allRow.gravity = Gravity.CENTER_VERTICAL
        val allCol = LinearLayout(this)
        allCol.orientation = LinearLayout.VERTICAL
        val allName = Ui.text(this, "All tools", 16f, Ui.NUMERAL, true)
        allCol.addView(allName)
        val allState = Ui.text(
            this,
            if (allPaused) "Paused until ${McpVault.formatTime(allUntil, now)}" else "Not paused",
            12f, if (allPaused) Ui.CRIMSON_BRIGHT else Ui.MUTED
        )
        allState.setPadding(0, dp(2), 0, 0)
        allCol.addView(allState)
        allRow.addView(allCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val allBtn = Ui.text(this, if (allPaused) "END PAUSE" else "PAUSE ALL", 11f, Ui.NUMERAL, true)
        allBtn.letterSpacing = 0.06f
        allBtn.setPadding(dp(10), dp(8), dp(10), dp(8))
        allBtn.background = Ui.rounded(this, Ui.SLATE_LIGHT, Ui.STROKE, 8)
        allBtn.setOnClickListener {
            if (allPaused) {
                prefs.setPauseAllUntil(0L)
                render()
            } else {
                pauseDialog("Pause all tools") { until ->
                    prefs.setPauseAllUntil(until)
                    Toast.makeText(this, "All tools paused until ${McpVault.formatTime(until, System.currentTimeMillis())}", Toast.LENGTH_SHORT).show()
                    render()
                }
            }
        }
        allRow.addView(allBtn)
        allCard.addView(allRow)
        container.addView(allCard)

        // ---- per tool ----
        sectionLabel("TOOLS  \u00b7  ONE CHECKBOX PER TOOL")
        for (spec in ToolCatalog.tools) {
            addToolCard(spec, now, allPaused, allUntil)
        }

        // ---- link to settings/log ----
        val settingsBtn = Ui.text(this, "OPEN REQUEST LOG & BRIDGE SETTINGS  \u25b8", 12f, Ui.MUTED, true)
        settingsBtn.letterSpacing = 0.06f
        settingsBtn.gravity = Gravity.CENTER
        settingsBtn.setPadding(dp(12), dp(14), dp(12), dp(14))
        settingsBtn.background = Ui.rounded(this, Ui.SLATE, Ui.STROKE, 12)
        settingsBtn.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        val slp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        slp.topMargin = dp(16)
        container.addView(settingsBtn, slp)
    }

    private fun addHandsSection() {
        val serviceOn = BuffyHandsService.isEnabled()
        addSwitchCard(
            title = "Buffy Hands",
            desc = "Lets the MCP caller tap, swipe, type and press keys in other apps through Android's accessibility service. It does nothing until you turn it on here and enable the accessibility service in phone settings.",
            checked = prefs.handsOn()
        ) { on ->
            prefs.setHandsOn(on)
            if (!on) BuffyHandsService.hidePointerIfRunning()
            render()
        }
        val state = Ui.text(
            this,
            when {
                !prefs.handsOn() && !serviceOn ->
                    "Off: Buffy Hands switch is off, and the accessibility service is not enabled."
                !prefs.handsOn() ->
                    "Switch is off: hands tools are blocked. The accessibility service is enabled."
                !serviceOn ->
                    "Switch is on, but the accessibility service is not enabled. Turn on \"Obsidian Core Buffy Hands\" in Accessibility settings."
                else ->
                    "On: hands tools can tap, swipe, type, press keys and show the pointer ring."
            },
            12f, Ui.MUTED
        )
        state.setLineSpacing(0f, 1.1f)
        state.setPadding(dp(4), dp(8), dp(4), 0)
        container.addView(state)

        val btn = Ui.text(this, "OPEN ACCESSIBILITY SETTINGS", 12f, Ui.NUMERAL, true)
        btn.letterSpacing = 0.06f
        btn.gravity = Gravity.CENTER
        btn.setPadding(dp(12), dp(12), dp(12), dp(12))
        btn.background = Ui.rounded(this, Ui.SLATE_LIGHT, Ui.CRIMSON, 10)
        btn.setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (e: Exception) {
                try {
                    startActivity(Intent(Settings.ACTION_SETTINGS))
                } catch (e2: Exception) {
                    Toast.makeText(this, "Open Settings > Accessibility and turn on Obsidian Core Buffy Hands.", Toast.LENGTH_LONG).show()
                }
            }
        }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(8)
        lp.bottomMargin = dp(4)
        container.addView(btn, lp)

        val note = Ui.text(
            this,
            "In the list, find \"Obsidian Core Buffy Hands\" and turn it on. Come back here: the line above changes when the service is on.",
            12f, Ui.MUTED
        )
        note.setLineSpacing(0f, 1.1f)
        note.setPadding(dp(4), dp(6), dp(4), 0)
        container.addView(note)
    }

    private fun addBackgroundSection() {
        addSwitchCard(
            title = "Background listening",
            desc = "Keeps the MCP link listening while you are in other apps. A quiet notification says \"Obsidian Core MCP is listening\". Off: calls only arrive while the launcher is open on screen.",
            checked = prefs.backgroundOn()
        ) { on ->
            prefs.setBackgroundOn(on)
            McpPollService.sync(this)
            render()
        }
        val state = Ui.text(
            this,
            when {
                !prefs.mcpMaster() -> "Not running: MCP access is off."
                !prefs.mcpLink() -> "Not running: MCP link is off."
                !prefs.backgroundOn() -> "Off: the launcher still listens while it is open on screen."
                else -> "On: checks for calls about every 4 seconds, also while you use other apps."
            },
            12f, Ui.MUTED
        )
        state.setLineSpacing(0f, 1.1f)
        state.setPadding(dp(4), dp(8), dp(4), 0)
        container.addView(state)

        if (Build.VERSION.SDK_INT >= 33 && !notificationsGranted()) {
            val card = LinearLayout(this)
            card.orientation = LinearLayout.VERTICAL
            card.setPadding(dp(14), dp(12), dp(14), dp(12))
            card.background = Ui.rounded(this, Ui.SLATE, Ui.STROKE, 14)

            val line = Ui.text(
                this,
                "Notifications are off for Obsidian Core. The listening notification tells you the MCP link is on in the background. Allow notifications so you can see it.",
                12.5f, Ui.MUTED
            )
            line.setLineSpacing(0f, 1.1f)
            card.addView(line)

            val btn = Ui.text(
                this,
                if (prefs.notifAsked()) "OPEN NOTIFICATION SETTINGS" else "ALLOW NOTIFICATIONS",
                12f, Ui.NUMERAL, true
            )
            btn.letterSpacing = 0.06f
            btn.gravity = Gravity.CENTER
            btn.setPadding(dp(12), dp(12), dp(12), dp(12))
            btn.background = Ui.rounded(this, Ui.SLATE_LIGHT, Ui.CRIMSON, 10)
            btn.setOnClickListener {
                if (prefs.notifAsked()) {
                    try {
                        startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                        )
                    } catch (e: Exception) {
                        try {
                            startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:$packageName")
                                )
                            )
                        } catch (e2: Exception) {
                            Toast.makeText(this, "Open Settings > Apps > Obsidian Core > Notifications.", Toast.LENGTH_LONG).show()
                        }
                    }
                } else {
                    prefs.setNotifAsked(true)
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
                }
            }
            card.addView(btn)

            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dp(8)
            container.addView(card, lp)
        }
    }

    private fun notificationsGranted(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun addDotSection() {
        val canOverlay = Settings.canDrawOverlays(this)
        if (!canOverlay) {
            val card = LinearLayout(this)
            card.orientation = LinearLayout.VERTICAL
            card.setPadding(dp(14), dp(12), dp(14), dp(12))
            card.background = Ui.rounded(this, Ui.SLATE, Ui.STROKE, 14)

            val name = Ui.text(this, "Floating MCP button", 17f, Ui.NUMERAL, true)
            card.addView(name)
            val body = Ui.text(
                this,
                "A small round dot that sits over any app. Green means the MCP link is on, gray means it is off. " +
                    "Tap the dot to flip the link. Long-press it to open this vault. It opens no screen on a short tap. " +
                    "The dot appears after you allow \"Display over other apps\" for Obsidian Core. " +
                    "Without it the launcher works exactly as before.",
                12.5f, Ui.MUTED
            )
            body.setLineSpacing(0f, 1.1f)
            body.setPadding(0, dp(3), 0, dp(10))
            card.addView(body)

            val btn = Ui.text(this, "OPEN DISPLAY OVER OTHER APPS SETTING", 12f, Ui.NUMERAL, true)
            btn.letterSpacing = 0.06f
            btn.gravity = Gravity.CENTER
            btn.setPadding(dp(12), dp(12), dp(12), dp(12))
            btn.background = Ui.rounded(this, Ui.SLATE_LIGHT, Ui.CRIMSON, 10)
            btn.setOnClickListener {
                try {
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    )
                } catch (e: Exception) {
                    try {
                        startActivity(Intent(Settings.ACTION_SETTINGS))
                    } catch (e2: Exception) {
                        Toast.makeText(this, "Could not open the setting. Open Settings > Apps > Obsidian Core > Display over other apps.", Toast.LENGTH_LONG).show()
                    }
                }
            }
            card.addView(btn)

            val note = Ui.text(
                this,
                "After you grant it, come back here. The dot starts at once when the Floating button switch is on (default on).",
                12f, Ui.MUTED
            )
            note.setPadding(0, dp(8), 0, 0)
            card.addView(note)

            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dp(4)
            container.addView(card, lp)
            return
        }

        addSwitchCard(
            title = "Floating button",
            desc = "Round dot over other apps. Green: MCP link on. Gray: MCP link off. Tap to flip the link; long-press for this vault.",
            checked = prefs.dotEnabled()
        ) { on ->
            prefs.setDotEnabled(on)
            McpDotService.sync(this)
            render()
        }
        val hint = Ui.text(
            this,
            if (prefs.dotEnabled())
                "Overlay permission granted. The dot sits at the top-left edge over any app. Drag it to move it; the place is remembered."
            else
                "Floating button is off. Turn it on to show the dot.",
            12f, Ui.MUTED
        )
        hint.setLineSpacing(0f, 1.1f)
        hint.setPadding(dp(4), dp(8), dp(4), 0)
        container.addView(hint)
    }

    private fun addSwitchCard(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.HORIZONTAL
        card.gravity = Gravity.CENTER_VERTICAL
        card.setPadding(dp(14), dp(12), dp(14), dp(12))
        card.background = Ui.rounded(this, Ui.SLATE, if (checked) Ui.CRIMSON else Ui.STROKE, 14)

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        val name = Ui.text(this, title, 17f, Ui.NUMERAL, true)
        col.addView(name)
        val body = Ui.text(this, desc, 12.5f, Ui.MUTED)
        body.setLineSpacing(0f, 1.1f)
        body.setPadding(0, dp(3), dp(8), 0)
        col.addView(body)
        card.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val sw = Switch(this)
        sw.isChecked = checked
        sw.thumbTintList = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(Ui.CRIMSON_BRIGHT, Ui.DIM)
        )
        sw.trackTintList = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(Ui.CRIMSON, Ui.SLATE_LIGHT)
        )
        sw.setOnCheckedChangeListener { _: CompoundButton, on: Boolean -> onChange(on) }
        card.addView(sw)

        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = dp(4)
        container.addView(card, lp)
    }

    private fun addToolCard(spec: ToolSpec, now: Long, allPaused: Boolean, allUntil: Long) {
        val perm = prefs.permission(spec.id) ?: ToolPermission.BLOCKED
        val allowed = prefs.toolAllowed(spec.id)
        val toolUntil = prefs.pauseUntil(spec.id)
        val toolPaused = toolUntil > now
        val paused = allPaused || toolPaused
        val pausedUntil = maxOf(if (allPaused) allUntil else 0L, if (toolPaused) toolUntil else 0L)
        val effectiveChecked = allowed && perm != ToolPermission.BLOCKED

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(12), dp(10), dp(12), dp(10))
        card.background = Ui.rounded(this, Ui.SLATE, if (paused) Ui.CRIMSON_BRIGHT else Ui.STROKE, 14)

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL

        val cb = CheckBox(this)
        cb.isChecked = effectiveChecked
        cb.buttonTintList = tint()
        cb.setOnCheckedChangeListener { _, checked ->
            prefs.setToolAllowed(spec.id, checked)
            if (checked) {
                // If the tool was Blocked in Settings, checking the vault box gives it its default back.
                if ((prefs.permission(spec.id) ?: ToolPermission.BLOCKED) == ToolPermission.BLOCKED) {
                    val def = spec.defaultPermission
                    prefs.setPermission(spec.id, if (def == ToolPermission.BLOCKED) ToolPermission.ASK else def)
                }
            }
            render()
        }
        row.addView(cb)

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(2), 0, dp(6), 0)

        val name = Ui.text(this, spec.title, 16f, Ui.NUMERAL, true)
        col.addView(name)
        val id = Ui.text(this, spec.id, 11.5f, Ui.DIM)
        id.setPadding(0, dp(1), 0, 0)
        col.addView(id)

        val stateText: String
        val stateColor: Int
        when {
            !prefs.mcpMaster() -> {
                stateText = "Blocked \u2014 MCP access is off"
                stateColor = Ui.ERROR
            }
            paused -> {
                stateText = "Paused until ${McpVault.formatTime(pausedUntil, now)}"
                stateColor = Ui.CRIMSON_BRIGHT
            }
            !allowed || perm == ToolPermission.BLOCKED -> {
                stateText = "Blocked"
                stateColor = Ui.ERROR
            }
            BuffyHands.isHandsTool(spec.id) && !prefs.handsOn() -> {
                stateText = "Off \u2014 Buffy Hands switch is off"
                stateColor = Ui.ERROR
            }
            BuffyHands.isHandsTool(spec.id) && !BuffyHandsService.isEnabled() -> {
                stateText = "Off \u2014 accessibility service not enabled"
                stateColor = Ui.ERROR
            }
            perm == ToolPermission.ASK -> {
                stateText = "Allowed \u2014 asks each time"
                stateColor = Ui.OK
            }
            else -> {
                stateText = "Allowed"
                stateColor = Ui.OK
            }
        }
        val state = Ui.text(this, stateText, 12.5f, stateColor, true)
        state.setPadding(0, dp(3), 0, 0)
        col.addView(state)

        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        if (allPaused) {
            val locked = Ui.text(this, "ALL PAUSED", 10.5f, Ui.MUTED, true)
            locked.setPadding(dp(8), dp(6), dp(8), dp(6))
            locked.background = Ui.rounded(this, Ui.SLATE_LIGHT, Ui.STROKE, 8)
            row.addView(locked)
        } else {
            val pauseBtn = Ui.text(this, if (toolPaused) "END PAUSE" else "PAUSE", 10.5f, if (toolPaused) Ui.NUMERAL else Ui.MUTED, true)
            pauseBtn.letterSpacing = 0.06f
            pauseBtn.setPadding(dp(9), dp(7), dp(9), dp(7))
            pauseBtn.background = Ui.rounded(this, Ui.SLATE_LIGHT, if (toolPaused) Ui.CRIMSON_BRIGHT else Ui.STROKE, 8)
            pauseBtn.setOnClickListener {
                if (toolPaused) {
                    prefs.setPauseUntil(spec.id, 0L)
                    render()
                } else {
                    pauseDialog("Pause ${spec.title}") { until ->
                        prefs.setPauseUntil(spec.id, until)
                        Toast.makeText(this, "${spec.title} paused until ${McpVault.formatTime(until, System.currentTimeMillis())}", Toast.LENGTH_SHORT).show()
                        render()
                    }
                }
            }
            row.addView(pauseBtn)
        }
        card.addView(row)

        val clp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        clp.bottomMargin = dp(8)
        container.addView(card, clp)
    }

    private fun pauseDialog(title: String, onPick: (Long) -> Unit) {
        val mins = longArrayOf(5, 15, 60, 480)
        val labels = arrayOf("5 minutes", "15 minutes", "1 hour", "8 hours")
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(labels) { _, which ->
                onPick(System.currentTimeMillis() + mins[which] * 60_000L)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun sectionLabel(value: String) {
        val t = Ui.text(this, value, 12f, Ui.NUMERAL, true)
        t.letterSpacing = 0.14f
        t.setPadding(0, dp(16), 0, dp(6))
        container.addView(t)
    }

    companion object {
        private const val REQ_NOTIF = 101
    }
}

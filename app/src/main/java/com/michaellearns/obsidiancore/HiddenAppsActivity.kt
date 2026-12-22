package com.michaellearns.obsidiancore

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import com.michaellearns.obsidiancore.core.Hidden
import com.michaellearns.obsidiancore.core.HiddenApps
import com.michaellearns.obsidiancore.core.PinTries

/**
 * The hidden list (v0.9.0). Asks for the PIN first when one is set, then shows
 * only the hidden apps. Tapping an app opens it and closes this screen.
 * With no PIN set the list opens freely and says so.
 */
class HiddenAppsActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var root: LinearLayout
    private val handler = Handler(Looper.getMainLooper())
    private val entered = StringBuilder()
    private lateinit var dots: android.widget.TextView
    private lateinit var message: android.widget.TextView

    private val ticker = object : Runnable {
        override fun run() {
            if (!::message.isInitialized) return
            val left = prefs.pinLockedUntil() - System.currentTimeMillis()
            if (left > 0L) {
                message.text = "Wrong PIN. Wait ${(left + 999L) / 1000L} s before the next try."
                handler.postDelayed(this, 500L)
            } else {
                message.text = "You can try again now."
            }
        }
    }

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
        root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(16), dp(8), dp(16), dp(24))
        scroll.addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(scroll)

        if (prefs.pinRecord() == null) showList() else showGate()
    }

    override fun onStop() {
        super.onStop()
        handler.removeCallbacks(ticker)
    }

    private fun dp(v: Int): Int = Ui.dp(this, v)

    private fun header(subtitle: String) {
        val back = Ui.text(this, "\u2039  Back", 14f, Ui.MUTED, true)
        back.setPadding(0, dp(8), 0, dp(8))
        back.setOnClickListener { finish() }
        root.addView(back)

        val title = Ui.text(this, "HIDDEN APPS", 22f, Ui.NUMERAL, true)
        title.letterSpacing = 0.08f
        root.addView(title)

        val sub = Ui.text(this, subtitle, 13f, Ui.MUTED)
        sub.setPadding(0, dp(2), 0, dp(10))
        root.addView(sub)
    }

    // ------------------------------------------------------------------ PIN pad

    private fun showGate() {
        handler.removeCallbacks(ticker)
        entered.setLength(0)
        root.removeAllViews()
        header("Type your PIN to open the hidden list.")

        dots = Ui.text(this, "", 26f, Ui.NUMERAL, true)
        dots.gravity = Gravity.CENTER
        dots.letterSpacing = 0.2f
        dots.setPadding(0, dp(10), 0, dp(6))
        root.addView(dots, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)))

        message = Ui.text(this, "", 13f, Ui.ERROR, true)
        message.gravity = Gravity.CENTER
        message.setPadding(0, 0, 0, dp(10))
        message.text = if (PinTries.canTry(prefs.pinLock(), System.currentTimeMillis())) "" else waitText()
        root.addView(message)
        refreshDots()

        val grid = GridLayout(this)
        grid.columnCount = 3
        val cellW = ((resources.displayMetrics.widthPixels - dp(32) - dp(16)) / 3).coerceAtLeast(dp(60))
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "\u232b", "0", "OK")
        for (k in keys) {
            val isOk = k == "OK"
            val b = Ui.text(this, k, 22f, if (isOk) Ui.NUMERAL else Ui.TEXT, true)
            b.gravity = Gravity.CENTER
            b.background = Ui.rounded(this, if (isOk) Ui.CRIMSON else Ui.SLATE, if (isOk) 0 else Ui.STROKE, 12)
            b.setOnClickListener { onKey(k) }
            val lp = GridLayout.LayoutParams()
            lp.width = cellW
            lp.height = dp(60)
            lp.setMargins(dp(2), dp(4), dp(2), dp(4))
            grid.addView(b, lp)
        }
        root.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val hint = Ui.text(this, "4 to 8 digits. A wrong PIN adds a short wait after five tries.", 12f, Ui.DIM)
        hint.gravity = Gravity.CENTER
        hint.setPadding(0, dp(10), 0, 0)
        root.addView(hint, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun refreshDots() {
        dots.text = if (entered.isEmpty()) "\u2013 \u2013 \u2013 \u2013" else "\u25cf".repeat(entered.length)
    }

    private fun waitText(): String {
        val secs = PinTries.secondsLeft(prefs.pinLock(), System.currentTimeMillis())
        return if (secs > 0) "Wait $secs s before the next try." else ""
    }

    private fun onKey(k: String) {
        when (k) {
            "OK" -> tryOpen()
            "\u232b" -> {
                if (entered.isNotEmpty()) {
                    entered.deleteCharAt(entered.length - 1)
                    refreshDots()
                }
            }
            else -> {
                if (entered.length < Hidden.MAX_PIN) {
                    entered.append(k)
                    refreshDots()
                }
            }
        }
    }

    private fun tryOpen() {
        val rec = prefs.pinRecord()
        if (rec == null) {
            showList()
            return
        }
        val now = System.currentTimeMillis()
        val state = prefs.pinLock()
        if (!PinTries.canTry(state, now)) {
            entered.setLength(0)
            refreshDots()
            message.text = "Wrong PIN. " + waitText()
            handler.removeCallbacks(ticker)
            handler.postDelayed(ticker, 500L)
            return
        }
        val pin = entered.toString()
        if (pin.isEmpty()) {
            message.text = "Type your PIN first."
            return
        }
        if (Hidden.verify(pin, rec)) {
            prefs.clearPinFails()
            entered.setLength(0)
            showList()
            return
        }
        val next = prefs.recordPinWrong(now)
        entered.setLength(0)
        refreshDots()
        val secs = PinTries.secondsLeft(next, now)
        if (secs > 0) {
            message.text = "Wrong PIN. Wait $secs s before the next try."
            handler.removeCallbacks(ticker)
            handler.postDelayed(ticker, 500L)
        } else {
            message.text = "Wrong PIN. Try again."
        }
    }

    // ------------------------------------------------------------------ hidden list

    private fun showList() {
        handler.removeCallbacks(ticker)
        root.removeAllViews()
        header("Apps hidden from the drawer, search, home grid and gesture picker.")

        if (prefs.pinRecord() == null) {
            val warn = Ui.text(this, Hidden.NO_PIN_MESSAGE, 13f, Ui.ERROR, true)
            warn.setPadding(0, 0, 0, dp(6))
            root.addView(warn)
        }

        val plain = Ui.text(this, Hidden.PLAIN_NOTE, 12.5f, Ui.MUTED)
        plain.setLineSpacing(0f, 1.15f)
        plain.setPadding(0, dp(2), 0, dp(12))
        root.addView(plain)

        val hidden = prefs.hiddenApps()
        val installed = try {
            Apps.load(this)
        } catch (e: Exception) {
            emptyList()
        }
        val apps = HiddenApps.listed(installed, hidden)
        val look = prefs.iconSize()
        if (apps.isEmpty()) {
            val none = Ui.text(
                this,
                "No hidden apps yet. Turn on apps in Settings > HIDDEN APPS.",
                13f, Ui.MUTED
            )
            none.setPadding(0, dp(8), 0, dp(8))
            root.addView(none)
        }

        for (app in apps) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(10), dp(10), dp(10), dp(10))
            row.background = Ui.rounded(this, Ui.SLATE, Ui.STROKE, 12)

            val iv = ImageView(this)
            val icon = Apps.icon(this, app.pkg)
            if (icon != null) iv.setImageDrawable(icon) else iv.setImageResource(android.R.drawable.sym_def_app_icon)
            row.addView(iv, LinearLayout.LayoutParams(dp(look.hiddenIconDp), dp(look.hiddenIconDp)))

            val names = LinearLayout(this)
            names.orientation = LinearLayout.VERTICAL
            val label = Ui.text(this, app.label, look.hiddenLabelSp, Ui.TEXT)
            label.maxLines = 1
            label.ellipsize = TextUtils.TruncateAt.END
            names.addView(label)
            val pkg = Ui.text(this, app.pkg, 11f, Ui.DIM)
            pkg.maxLines = 1
            pkg.ellipsize = TextUtils.TruncateAt.END
            names.addView(pkg)

            val nlp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            nlp.leftMargin = dp(10)
            row.addView(names, nlp)

            row.setOnClickListener {
                if (Apps.launch(this, app.pkg)) {
                    finish()
                } else {
                    Toast.makeText(this, "Could not open ${app.label}.", Toast.LENGTH_SHORT).show()
                }
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dp(8)
            root.addView(row, lp)
        }

        val edit = Ui.text(this, "CHOOSE APPS IN SETTINGS", 12f, Ui.NUMERAL, true)
        edit.letterSpacing = 0.06f
        edit.gravity = Gravity.CENTER
        edit.setPadding(dp(12), dp(12), dp(12), dp(12))
        edit.background = Ui.rounded(this, Ui.SLATE, Ui.CRIMSON, 12)
        edit.setOnClickListener { finish() }
        val elp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        elp.topMargin = dp(8)
        root.addView(edit, elp)
    }
}

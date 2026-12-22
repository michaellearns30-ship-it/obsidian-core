package com.michaellearns.obsidiancore

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.net.Uri
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextView
import android.widget.Toast
import com.michaellearns.obsidiancore.core.AppCategory
import com.michaellearns.obsidiancore.core.AppInfo
import com.michaellearns.obsidiancore.core.AppSearch
import com.michaellearns.obsidiancore.core.GestureKind
import com.michaellearns.obsidiancore.core.Gestures
import com.michaellearns.obsidiancore.core.HiddenApps
import com.michaellearns.obsidiancore.core.GestureTrigger
import com.michaellearns.obsidiancore.core.MathEval
import com.michaellearns.obsidiancore.core.McpPoll
import com.michaellearns.obsidiancore.core.Mode
import com.michaellearns.obsidiancore.core.RemoteCommand
import com.michaellearns.obsidiancore.core.ToolCatalog
import com.michaellearns.obsidiancore.core.UserDecision
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MainActivity : Activity(), BridgeHost {

    private lateinit var prefs: Prefs
    private lateinit var executor: ToolExecutor
    private lateinit var ring: RingView
    private lateinit var gridContainer: GridLayout
    private lateinit var gridScroll: ScrollView
    private lateinit var dockContainer: LinearLayout
    private lateinit var hintText: TextView
    private lateinit var searchOverlay: FrameLayout
    private lateinit var searchInput: EditText
    private lateinit var resultsContainer: LinearLayout
    private lateinit var drawer: Drawer
    private lateinit var mcpChip: TextView

    private val modeButtons = HashMap<Mode, TextView>()
    private var appsList: List<AppInfo> = emptyList()
    private var appByPkg: Map<String, AppInfo> = emptyMap()

    private val handler = Handler(Looper.getMainLooper())
    private val pollHandler = Handler(Looper.getMainLooper())
    private var runner: BridgeRunner? = null
    private var polling = false
    private var searchOpen = false
    private var bridgeReceiverOn = false

    private val bridgeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == McpPollService.ACTION_CHANGED) {
                applyMode()
                refreshHero()
            }
        }
    }

    private val pollTask = object : Runnable {
        override fun run() {
            if (!polling) return
            runner?.poll()
            pollHandler.postDelayed(this, POLL_MS)
        }
    }

    private val clockTask = object : Runnable {
        override fun run() {
            refreshHero()
            handler.postDelayed(this, CLOCK_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        executor = ToolExecutor(this, prefs)

        appsList = Apps.load(this)
        appByPkg = appsList.associateBy { it.pkg }

        buildUi()
        applyMode()
        refreshHero()
    }

    override fun onStart() {
        super.onStart()
        Foreground.enter()
        // Start the floating MCP dot when the overlay permission is granted.
        McpDotService.sync(this)
        // Background listening runs in a foreground service when allowed.
        McpPollService.sync(this)
        if (McpPoll.shouldRun(prefs.mcpMaster(), prefs.mcpLink(), prefs.backgroundOn())) {
            // The service polls now. No second poll loop in this screen.
            stopPolling()
        } else {
            // Background listening is off: poll only while this screen is open.
            startPolling()
        }
        registerBridgeReceiver()
        handler.post(clockTask)
    }

    override fun onStop() {
        super.onStop()
        handler.removeCallbacks(clockTask)
        unregisterBridgeReceiver()
        stopPolling()
        Foreground.leave()
    }

    override fun onDestroy() {
        stopPolling()
        Foreground.onAllHidden = null
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        // Reload installed apps so a hidden or unhidden app updates at once.
        appsList = Apps.load(this)
        appByPkg = appsList.associateBy { it.pkg }
        refreshPinned()
        refreshMcpChip()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        applyMode()
        refreshHero()
    }

    override fun onBackPressed() {
        if (::drawer.isInitialized && drawer.isOpen) {
            drawer.close()
        } else if (searchOpen) {
            closeSearch()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    // ------------------------------------------------------------------ UI build

    private fun dp(v: Int): Int = Ui.dp(this, v)

    private fun buildUi() {
        val root = FrameLayout(this)
        root.setBackgroundColor(Ui.BLACK)
        root.setOnApplyWindowInsetsListener { v, insets ->
            @Suppress("DEPRECATION")
            v.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
            insets
        }

        val column = LinearLayout(this)
        column.orientation = LinearLayout.VERTICAL
        column.setBackgroundColor(Ui.BLACK)

        // Hero ring
        ring = RingView(this)
        column.addView(ring, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // Mode strip
        val strip = LinearLayout(this)
        strip.orientation = LinearLayout.HORIZONTAL
        strip.gravity = Gravity.CENTER
        strip.setPadding(dp(12), dp(4), dp(12), dp(4))
        for (mode in Mode.values()) {
            val b = TextView(this)
            b.text = mode.name
            b.gravity = Gravity.CENTER
            b.setTextSize(13f)
            b.letterSpacing = 0.12f
            b.setOnClickListener { setMode(mode) }
            val lp = LinearLayout.LayoutParams(0, dp(42), 1f)
            lp.setMargins(dp(4), 0, dp(4), 0)
            strip.addView(b, lp)
            modeButtons[mode] = b
        }
        column.addView(strip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // Drawer handle (tap or swipe up) + small MCP status chip that opens the vault.
        val handleRow = FrameLayout(this)
        handleRow.setPadding(0, dp(6), dp(12), dp(2))
        val drawerHandle = LinearLayout(this)
        drawerHandle.orientation = LinearLayout.VERTICAL
        drawerHandle.gravity = Gravity.CENTER_HORIZONTAL
        drawerHandle.setPadding(dp(12), 0, dp(12), 0)
        drawerHandle.setOnClickListener { drawer.open() }
        val handlePill = View(this)
        handlePill.background = Ui.rounded(this, Ui.STROKE, 0, 3)
        drawerHandle.addView(handlePill, LinearLayout.LayoutParams(dp(40), dp(5)))
        val handleLabel = Ui.text(this, "APPS  \u25b2", 10f, Ui.MUTED, true)
        handleLabel.letterSpacing = 0.14f
        handleLabel.setPadding(0, dp(4), 0, 0)
        drawerHandle.addView(handleLabel)
        val hlp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        hlp.gravity = Gravity.CENTER_HORIZONTAL
        handleRow.addView(drawerHandle, hlp)

        mcpChip = Ui.text(this, "MCP ON", 10f, Ui.TEXT, true)
        mcpChip.letterSpacing = 0.08f
        mcpChip.gravity = Gravity.CENTER
        mcpChip.setPadding(dp(10), dp(6), dp(10), dp(6))
        mcpChip.setOnClickListener { openVault() }
        val chipLp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        chipLp.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        handleRow.addView(mcpChip, chipLp)
        column.addView(handleRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // Space pushes the icons and dock to the lower half (one-hand reach)
        column.addView(Space(this), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // Bottom area
        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.VERTICAL
        bottom.setPadding(dp(12), 0, dp(12), dp(8))

        hintText = Ui.text(this, "", 12f, Ui.MUTED)
        hintText.gravity = Gravity.CENTER
        hintText.setPadding(dp(8), dp(2), dp(8), dp(6))
        bottom.addView(hintText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // Pinned grid (up to 12, 4 columns). Height follows the icon size.
        gridContainer = GridLayout(this)
        gridContainer.columnCount = GRID_COLUMNS
        gridScroll = ScrollView(this)
        gridScroll.isVerticalScrollBarEnabled = false
        gridScroll.addView(gridContainer, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        bottom.addView(gridScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(GRID_HEIGHT_DP)))

        // Dock (up to 5)
        dockContainer = LinearLayout(this)
        dockContainer.orientation = LinearLayout.HORIZONTAL
        dockContainer.gravity = Gravity.CENTER
        dockContainer.setPadding(0, dp(4), 0, dp(6))
        bottom.addView(dockContainer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // Command bar row
        val barRow = LinearLayout(this)
        barRow.orientation = LinearLayout.HORIZONTAL
        barRow.gravity = Gravity.CENTER_VERTICAL

        val commandBar = Ui.text(this, "Search apps  \u00b7  math  \u00b7  conversions", 14f, Ui.TEXT)
        commandBar.gravity = Gravity.CENTER_VERTICAL
        commandBar.setPadding(dp(16), 0, dp(16), 0)
        commandBar.background = Ui.rounded(this, Ui.SLATE, Ui.STROKE, 14)
        commandBar.setOnClickListener { openSearch() }
        barRow.addView(commandBar, LinearLayout.LayoutParams(0, dp(52), 1f))

        val settingsBtn = Ui.text(this, "\u2699", 20f, Ui.NUMERAL, true)
        settingsBtn.gravity = Gravity.CENTER
        settingsBtn.background = Ui.rounded(this, Ui.SLATE, Ui.STROKE, 14)
        settingsBtn.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        val slp = LinearLayout.LayoutParams(dp(52), dp(52))
        slp.setMargins(dp(8), 0, 0, 0)
        barRow.addView(settingsBtn, slp)

        bottom.addView(barRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        column.addView(bottom, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        root.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // One-finger swipes change mode or open the drawer. A double tap on empty
        // space runs its gesture. Two-finger swipes are tracked separately and never
        // reach the one-finger detector.
        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (prefs.gesture(GestureTrigger.DOUBLE_TAP) == null) return false
                if (Gestures.doubleTapTrigger(e.pointerCount) != GestureTrigger.DOUBLE_TAP) return false
                runGesture(GestureTrigger.DOUBLE_TAP)
                return true
            }
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (e1 == null) return false
                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                if (Math.abs(dx) > Math.abs(dy) * 1.4f && Math.abs(dx) > dp(56)) {
                    val cur = prefs.mode()
                    setMode(if (dx < 0) cur.next() else cur.previous())
                    return true
                }
                if (dy < -dp(64) && Math.abs(dy) > Math.abs(dx) * 1.4f) {
                    drawer.open()
                    return true
                }
                return false
            }
        })

        val twoFingerMin = dp(Gestures.MIN_SWIPE_DP).toFloat()
        var multiTouch = false
        var trackingTwo = false
        var startX = 0f
        var startY = 0f
        var lastX = 0f
        var lastY = 0f

        fun average(e: MotionEvent, count: Int): Pair<Float, Float> {
            val n = count.coerceIn(1, e.pointerCount)
            var sx = 0f
            var sy = 0f
            for (i in 0 until n) {
                sx += e.getX(i)
                sy += e.getY(i)
            }
            return Pair(sx / n, sy / n)
        }

        column.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    multiTouch = false
                    trackingTwo = false
                    detector.onTouchEvent(event)
                    true
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    multiTouch = true
                    if (event.pointerCount == 2) {
                        val avg = average(event, 2)
                        trackingTwo = true
                        startX = avg.first
                        startY = avg.second
                        lastX = startX
                        lastY = startY
                    } else {
                        trackingTwo = false
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (multiTouch) {
                        if (trackingTwo && event.pointerCount >= 2) {
                            val avg = average(event, 2)
                            lastX = avg.first
                            lastY = avg.second
                        }
                        true
                    } else {
                        detector.onTouchEvent(event)
                    }
                }
                MotionEvent.ACTION_POINTER_UP -> {
                    if (trackingTwo) {
                        // Count the lifting finger's last place in the final average.
                        val avg = average(event, 2)
                        lastX = avg.first
                        lastY = avg.second
                        trackingTwo = false
                        val trigger = Gestures.twoFingerSwipe(lastY - startY, lastX - startX, twoFingerMin)
                        if (trigger != null) runGesture(trigger)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!multiTouch) detector.onTouchEvent(event)
                    multiTouch = false
                    trackingTwo = false
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (!multiTouch) detector.onTouchEvent(event)
                    multiTouch = false
                    trackingTwo = false
                    true
                }
                else -> true
            }
        }

        root.addView(buildSearchOverlay(), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        drawer = Drawer(this, prefs, { app -> openApp(app) }, { app -> pinDialog(app) }, { openVault() })
        root.addView(drawer.root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        setContentView(root)
        Foreground.onAllHidden = { stopPolling() }
    }

    private fun buildSearchOverlay(): FrameLayout {
        searchOverlay = FrameLayout(this)
        searchOverlay.setBackgroundColor(Color.argb(250, 0, 0, 0))
        searchOverlay.isClickable = true
        searchOverlay.visibility = View.GONE

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(14), dp(12), dp(14), dp(8))

        val topRow = LinearLayout(this)
        topRow.orientation = LinearLayout.HORIZONTAL
        topRow.gravity = Gravity.CENTER_VERTICAL

        searchInput = EditText(this)
        searchInput.hint = "Apps, or math like 12*4 or 10 km to mi"
        searchInput.setTextColor(Ui.NUMERAL)
        searchInput.setHintTextColor(Ui.DIM)
        searchInput.setTextSize(16f)
        searchInput.setSingleLine(true)
        searchInput.inputType = InputType.TYPE_CLASS_TEXT
        searchInput.background = Ui.rounded(this, Ui.SLATE, Ui.STROKE, 14)
        searchInput.setPadding(dp(14), dp(12), dp(14), dp(12))
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                updateSearch(s?.toString() ?: "")
            }
        })
        topRow.addView(searchInput, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val closeBtn = Ui.text(this, "CLOSE", 12f, Ui.MUTED, true)
        closeBtn.gravity = Gravity.CENTER
        closeBtn.setPadding(dp(12), dp(14), dp(6), dp(14))
        closeBtn.setOnClickListener { closeSearch() }
        topRow.addView(closeBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        col.addView(topRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val scroll = ScrollView(this)
        resultsContainer = LinearLayout(this)
        resultsContainer.orientation = LinearLayout.VERTICAL
        resultsContainer.setPadding(0, dp(8), 0, dp(8))
        scroll.addView(resultsContainer, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        searchOverlay.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        return searchOverlay
    }

    // ------------------------------------------------------------------ mode + pins

    private fun setMode(mode: Mode) {
        prefs.setMode(mode)
        applyMode()
    }

    private fun applyMode() {
        val mode = prefs.mode()
        for ((m, b) in modeButtons) {
            val active = m == mode
            b.background = Ui.rounded(this, if (active) Ui.CRIMSON else Ui.SLATE, if (active) 0 else Ui.STROKE, 12)
            b.setTextColor(if (active) Ui.NUMERAL else Ui.MUTED)
            b.setTypeface(if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT)
        }
        refreshPinned()
    }

    private fun refreshPinned() {
        val mode = prefs.mode()
        val cellWidth = ((resources.displayMetrics.widthPixels - dp(24)) / GRID_COLUMNS).coerceAtLeast(dp(60))

        gridContainer.removeAllViews()
        val look = prefs.iconSize()
        val glp = gridScroll.layoutParams
        glp.height = dp(look.gridHeightDp)
        gridScroll.layoutParams = glp
        val hidden = prefs.hiddenApps()
        val pins = prefs.pinned(mode).filter { appByPkg.containsKey(it) && it !in hidden }
        for (pkg in pins) {
            val app = appByPkg[pkg] ?: continue
            val cell = makeAppCell(app, cellWidth) {
                pinDialog(app, showGridRemove = true)
            }
            val lp = GridLayout.LayoutParams()
            lp.width = cellWidth
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            gridContainer.addView(cell, lp)
        }

        dockContainer.removeAllViews()
        val docks = prefs.dock(mode).filter { appByPkg.containsKey(it) && it !in hidden }
        for (pkg in docks) {
            val app = appByPkg[pkg] ?: continue
            val cell = makeAppCell(app, cellWidth) {
                pinDialog(app, showDockRemove = true)
            }
            dockContainer.addView(cell, LinearLayout.LayoutParams(cellWidth, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        hintText.text = when {
            pins.isEmpty() && docks.isEmpty() ->
                "No apps pinned in ${mode.name} yet. Open Search and long-press an app to pin it to the grid or the dock."
            pins.isEmpty() ->
                "Grid is empty in ${mode.name}. Long-press an app in Search to pin it here."
            else -> ""
        }
        hintText.visibility = if (hintText.text.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun makeAppCell(app: AppInfo, cellWidth: Int, onLong: () -> Unit): LinearLayout {
        val look = prefs.iconSize()
        val cell = LinearLayout(this)
        cell.orientation = LinearLayout.VERTICAL
        cell.gravity = Gravity.CENTER_HORIZONTAL
        cell.setPadding(0, dp(5), 0, dp(5))

        val iv = ImageView(this)
        val icon = Apps.icon(this, app.pkg)
        if (icon != null) iv.setImageDrawable(icon) else iv.setImageResource(android.R.drawable.sym_def_app_icon)
        cell.addView(iv, LinearLayout.LayoutParams(dp(look.gridIconDp), dp(look.gridIconDp)))

        val label = Ui.text(this, app.label, look.gridLabelSp, Ui.TEXT)
        label.gravity = Gravity.CENTER
        label.maxLines = 1
        label.ellipsize = TextUtils.TruncateAt.END
        val llp = LinearLayout.LayoutParams(cellWidth - dp(8), ViewGroup.LayoutParams.WRAP_CONTENT)
        llp.topMargin = dp(2)
        cell.addView(label, llp)

        cell.setOnClickListener { openApp(app) }
        cell.setOnLongClickListener { onLong(); true }
        return cell
    }

    private fun openApp(app: AppInfo) {
        if (!Apps.launch(this, app.pkg)) {
            Toast.makeText(this, "Could not open ${app.label}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun pinDialog(app: AppInfo, showGridRemove: Boolean = false, showDockRemove: Boolean = false) {
        val mode = prefs.mode()
        val labels = ArrayList<String>()
        val actions = ArrayList<() -> Unit>()

        if (!showGridRemove) {
            labels.add("Pin to ${mode.name} grid")
            actions.add {
                prefs.pinGrid(mode, app.pkg)
                refreshPinned()
                Toast.makeText(this, "Pinned ${app.label} to ${mode.name} grid", Toast.LENGTH_SHORT).show()
            }
        }
        if (!showDockRemove) {
            labels.add("Pin to ${mode.name} dock")
            actions.add {
                prefs.pinDock(mode, app.pkg)
                refreshPinned()
                Toast.makeText(this, "Pinned ${app.label} to ${mode.name} dock", Toast.LENGTH_SHORT).show()
            }
        }
        if (showGridRemove) {
            labels.add("Remove from ${mode.name} grid")
            actions.add {
                prefs.unpinGrid(mode, app.pkg)
                refreshPinned()
            }
        }
        if (showDockRemove) {
            labels.add("Remove from ${mode.name} dock")
            actions.add {
                prefs.unpinDock(mode, app.pkg)
                refreshPinned()
            }
        }
        val currentCat = prefs.category(app.pkg)
        labels.add("Category: ${currentCat?.label ?: "None"}  (change)")
        actions.add { categoryDialog(app) }
        labels.add("Cancel")

        AlertDialog.Builder(this)
            .setTitle(app.label)
            .setItems(labels.toTypedArray()) { _, which ->
                if (which < actions.size) actions[which].invoke()
            }
            .show()
    }

    private fun categoryDialog(app: AppInfo) {
        val cats = ArrayList<AppCategory?>()
        cats.add(null)
        cats.addAll(AppCategory.values().toList())
        val labels = cats.map { it?.label ?: "None" }.toTypedArray()
        var checked = cats.indexOf(prefs.category(app.pkg))
        if (checked < 0) checked = 0
        AlertDialog.Builder(this)
            .setTitle("Category for ${app.label}")
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                prefs.setCategory(app.pkg, cats[which])
                dialog.dismiss()
                if (::drawer.isInitialized) drawer.refresh()
            }
            .show()
    }

    // ------------------------------------------------------------------ search

    private fun openSearch() {
        searchOpen = true
        searchOverlay.visibility = View.VISIBLE
        searchInput.setText("")
        searchInput.requestFocus()
        updateSearch("")
        handler.postDelayed({
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT)
        }, 120)
    }

    private fun closeSearch() {
        searchOpen = false
        searchOverlay.visibility = View.GONE
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(searchInput.windowToken, 0)
    }

    private fun updateSearch(query: String) {
        resultsContainer.removeAllViews()

        val math = MathEval.solve(query)
        if (math != null) {
            val tv = Ui.text(this, math, 20f, Ui.NUMERAL, true)
            tv.setPadding(dp(16), dp(14), dp(16), dp(14))
            tv.background = Ui.rounded(this, Ui.SLATE, Ui.CRIMSON, 14)
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dp(8)
            resultsContainer.addView(tv, lp)
        }

        val limit = if (query.isBlank()) 200 else 40
        val list = AppSearch.filter(HiddenApps.filter(appsList, prefs.hiddenApps()), query, limit)
        if (list.isEmpty()) {
            val tv = Ui.text(this, "No app found for \"$query\".", 14f, Ui.MUTED)
            tv.setPadding(dp(12), dp(14), dp(12), dp(14))
            resultsContainer.addView(tv)
            return
        }

        for (app in list) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(10), dp(8), dp(10), dp(8))

            val iv = ImageView(this)
            val icon = Apps.icon(this, app.pkg)
            if (icon != null) iv.setImageDrawable(icon) else iv.setImageResource(android.R.drawable.sym_def_app_icon)
            row.addView(iv, LinearLayout.LayoutParams(dp(38), dp(38)))

            val textCol = LinearLayout(this)
            textCol.orientation = LinearLayout.VERTICAL
            val name = Ui.text(this, app.label, 15f, Ui.TEXT)
            name.maxLines = 1
            name.ellipsize = TextUtils.TruncateAt.END
            textCol.addView(name)
            val pkg = Ui.text(this, app.pkg, 11f, Ui.DIM)
            pkg.maxLines = 1
            pkg.ellipsize = TextUtils.TruncateAt.END
            textCol.addView(pkg)

            val tlp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            tlp.leftMargin = dp(10)
            row.addView(textCol, tlp)

            row.setOnClickListener {
                closeSearch()
                openApp(app)
            }
            row.setOnLongClickListener {
                pinDialog(app)
                true
            }
            resultsContainer.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun openVault() {
        startActivity(Intent(this, VaultActivity::class.java))
    }

    // ------------------------------------------------------------------ home screen gestures

    /** Run the action chosen for a gesture trigger. Off does nothing. */
    private fun runGesture(trigger: GestureTrigger) {
        val action = prefs.gesture(trigger) ?: return
        when (action.kind) {
            GestureKind.OPEN_APP -> {
                val app = appByPkg[action.value]
                if (app != null && HiddenApps.isHidden(action.value, prefs.hiddenApps())) {
                    Toast.makeText(this, "${app.label} is hidden. Open it from the hidden list.", Toast.LENGTH_SHORT).show()
                } else if (app != null) {
                    openApp(app)
                } else if (!Apps.launch(this, action.value)) {
                    Toast.makeText(this, "That app is not installed.", Toast.LENGTH_SHORT).show()
                }
            }
            GestureKind.OPEN_DRAWER -> drawer.open()
            GestureKind.OPEN_SEARCH -> openSearch()
            GestureKind.OPEN_VAULT -> openVault()
            GestureKind.OPEN_SETTINGS -> startActivity(Intent(this, SettingsActivity::class.java))
            GestureKind.OPEN_URL -> {
                val url = Gestures.normalizeUrl(action.value) ?: return
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (e: Exception) {
                    Toast.makeText(this, "Could not open the link.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun registerBridgeReceiver() {
        if (bridgeReceiverOn) return
        try {
            val f = IntentFilter(McpPollService.ACTION_CHANGED)
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(bridgeReceiver, f, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(bridgeReceiver, f)
            }
            bridgeReceiverOn = true
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun unregisterBridgeReceiver() {
        if (!bridgeReceiverOn) return
        bridgeReceiverOn = false
        try {
            unregisterReceiver(bridgeReceiver)
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun refreshMcpChip() {
        if (!::mcpChip.isInitialized) return
        val now = System.currentTimeMillis()
        val master = prefs.mcpMaster()
        val link = prefs.mcpLink()
        val paused = prefs.pauseAllUntil() > now || ToolCatalog.tools.any { prefs.pauseUntil(it.id) > now }
        val text: String
        val color: Int
        val stroke: Int
        when {
            !master -> {
                text = "MCP OFF"; color = Ui.ERROR; stroke = Ui.CRIMSON
            }
            !link -> {
                text = "LINK OFF"; color = Ui.ERROR; stroke = Ui.CRIMSON
            }
            paused -> {
                text = "MCP PAUSED"; color = Ui.NUMERAL; stroke = Ui.CRIMSON_BRIGHT
            }
            else -> {
                text = "MCP ON"; color = Ui.TEXT; stroke = Ui.STROKE
            }
        }
        mcpChip.text = text
        mcpChip.setTextColor(color)
        mcpChip.background = Ui.rounded(this, Ui.SLATE, stroke, 8)
    }

    // ------------------------------------------------------------------ hero ring

    private fun refreshHero() {
        refreshMcpChip()
        val now = Calendar.getInstance()
        val time = SimpleDateFormat("HH:mm", Locale.US).format(now.time)
        val date = SimpleDateFormat("EEE dd MMM", Locale.US).format(now.time).uppercase(Locale.US)

        var batteryText = ""
        var tempText = ""
        try {
            val intent: Intent? = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (intent != null) {
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                if (level >= 0 && scale > 0) {
                    val pct = Math.round(level * 100f / scale)
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
                    batteryText = "BAT $pct%" + (if (charging) " CHG" else "")
                }
                val tenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                if (tenths != Int.MIN_VALUE && tenths > -1000) {
                    tempText = String.format(Locale.US, "TEMP %.1f\u00b0C", tenths / 10.0)
                }
            }
        } catch (e: Exception) {
            // real data only; leave the line blank if the phone will not give it
        }
        ring.setData(time, date, batteryText, tempText)
        refreshMcpChip()
    }

    // ------------------------------------------------------------------ MCP bridge

    private fun startPolling() {
        if (polling) return
        polling = true
        runner = BridgeRunner(this, prefs, executor)
        pollHandler.post(pollTask)
    }

    private fun stopPolling() {
        polling = false
        pollHandler.removeCallbacks(pollTask)
        runner?.stop()
        runner = null
    }

    override fun onAsk(cmd: RemoteCommand, askText: String, answer: (UserDecision) -> Unit) {
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            AlertDialog.Builder(this)
                .setTitle("MCP request: ${cmd.command}")
                .setMessage(
                    "$askText\n\nTool: ${cmd.command}\nFrom: ${cmd.from.ifBlank { "unknown" }}\n\nAllow this tool to run?"
                )
                .setCancelable(false)
                .setPositiveButton("Allow once") { _, _ -> answer(UserDecision.ALLOW_ONCE) }
                .setNeutralButton("Always allow") { _, _ -> answer(UserDecision.ALWAYS_ALLOW) }
                .setNegativeButton("Deny") { _, _ -> answer(UserDecision.DENY) }
                .show()
        }
    }

    override fun onBridgeChanged() {
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            applyMode()
            refreshHero()
        }
    }

    override fun isFinishingUi(): Boolean = isFinishing || isDestroyed

    companion object {
        private const val GRID_COLUMNS = 4
        private const val GRID_HEIGHT_DP = 170
        private const val POLL_MS = 4000L
        private const val CLOCK_MS = 15000L
    }
}

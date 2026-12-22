package com.michaellearns.obsidiancore

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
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
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.michaellearns.obsidiancore.core.AppCategory
import com.michaellearns.obsidiancore.core.AppInfo
import com.michaellearns.obsidiancore.core.DrawerIndex
import com.michaellearns.obsidiancore.core.Folder
import com.michaellearns.obsidiancore.core.Folders
import com.michaellearns.obsidiancore.core.HiddenApps
import com.michaellearns.obsidiancore.core.IconSize
import java.util.Locale

/**
 * The real app drawer. Shows every installed app the launcher can see, with a
 * search field, category chips, A to Z sections with crimson tags and etched
 * divider lines, a 4-column icon grid, and an A to Z jump strip.
 * Folders (v0.11.0) show as one row each at the top, above the single apps.
 * Swipe down on the header or the list, or press Back, to close.
 */
class Drawer(
    private val host: MainActivity,
    private val prefs: Prefs,
    private val onOpenApp: (AppInfo) -> Unit,
    private val onLongPressApp: (AppInfo) -> Unit,
    private val onOpenVault: () -> Unit
) {
    val root = FrameLayout(host)

    private val scroll: ScrollView
    private val list: LinearLayout
    private val input: EditText
    private val chipsRow: LinearLayout
    private val azStrip: LinearLayout
    private val folderPage: FrameLayout
    private var pageOpen = false
    private val sections = HashMap<String, View>()

    private var apps: List<AppInfo> = emptyList()
    private var category: AppCategory? = null
    private var query: String = ""
    private var open = false

    val isOpen: Boolean get() = open

    private fun dp(v: Int): Int = Ui.dp(host, v)

    init {
        val context: Context = host
        root.setBackgroundColor(Color.argb(252, 0, 0, 0))
        root.isClickable = true
        root.visibility = View.GONE

        val col = LinearLayout(context)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(12), dp(8), dp(12), dp(4))

        // Swipe down to close, on the header and on the list.
        val downDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (e1 == null) return false
                val dy = e2.y - e1.y
                val dx = e2.x - e1.x
                if (dy > dp(56) && Math.abs(dy) > Math.abs(dx) * 1.4f) {
                    close()
                    return true
                }
                return false
            }
        })
        val touch = View.OnTouchListener { _, e ->
            downDetector.onTouchEvent(e)
            false
        }

        // Header: search field + category chips
        val header = LinearLayout(context)
        header.orientation = LinearLayout.VERTICAL
        header.setPadding(0, 0, 0, dp(6))
        header.setOnTouchListener(touch)

        // Drawer top row: label + MCP Vault entry
        val topRow = LinearLayout(context)
        topRow.orientation = LinearLayout.HORIZONTAL
        topRow.gravity = Gravity.CENTER_VERTICAL
        topRow.setPadding(0, 0, 0, dp(6))
        val appsLabel = Ui.text(context, "APPS", 11f, Ui.DIM, true)
        appsLabel.letterSpacing = 0.14f
        topRow.addView(appsLabel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val vaultBtn = Ui.text(context, "[ MCP VAULT ]", 11f, Ui.NUMERAL, true)
        vaultBtn.letterSpacing = 0.08f
        vaultBtn.setPadding(dp(10), dp(6), dp(10), dp(6))
        vaultBtn.background = Ui.rounded(context, Ui.SLATE, Ui.CRIMSON, 8)
        vaultBtn.setOnClickListener {
            close()
            onOpenVault()
        }
        topRow.addView(vaultBtn)
        header.addView(topRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        input = EditText(context)
        input.hint = "Search apps"
        input.setTextColor(Ui.NUMERAL)
        input.setHintTextColor(Ui.DIM)
        input.setTextSize(15f)
        input.setSingleLine(true)
        input.inputType = InputType.TYPE_CLASS_TEXT
        input.background = Ui.rounded(context, Ui.SLATE, Ui.STROKE, 12)
        input.setPadding(dp(14), dp(10), dp(14), dp(10))
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString() ?: ""
                render()
            }
        })
        header.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val chipScroll = HorizontalScrollView(context)
        chipScroll.isHorizontalScrollBarEnabled = false
        chipsRow = LinearLayout(context)
        chipsRow.orientation = LinearLayout.HORIZONTAL
        chipsRow.setPadding(0, dp(8), 0, 0)
        chipScroll.addView(chipsRow, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        header.addView(chipScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // Content: scrolling list + A to Z strip on the right
        val content = FrameLayout(context)
        content.setOnTouchListener(touch)

        scroll = ScrollView(context)
        scroll.isVerticalScrollBarEnabled = false
        scroll.clipToPadding = false
        scroll.setPadding(0, 0, dp(22), 0)
        scroll.setOnTouchListener(touch)
        list = LinearLayout(context)
        list.orientation = LinearLayout.VERTICAL
        scroll.addView(list, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        azStrip = LinearLayout(context)
        azStrip.orientation = LinearLayout.VERTICAL
        azStrip.gravity = Gravity.CENTER_HORIZONTAL
        azStrip.setPadding(0, dp(14), 0, dp(14))
        val azLp = FrameLayout.LayoutParams(dp(22), ViewGroup.LayoutParams.MATCH_PARENT)
        azLp.gravity = Gravity.END or Gravity.TOP
        content.addView(azStrip, azLp)

        col.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val footer = Ui.text(context, "Swipe down to exit", 11f, Ui.DIM)
        footer.gravity = Gravity.CENTER
        footer.setPadding(0, dp(4), 0, dp(6))
        footer.setOnClickListener { close() }
        col.addView(footer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        root.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // Folder page: sits on top of the drawer list and shows one folder's apps.
        folderPage = FrameLayout(context)
        folderPage.setBackgroundColor(Color.argb(252, 0, 0, 0))
        folderPage.isClickable = true
        folderPage.visibility = View.GONE
        root.addView(folderPage, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    fun open() {
        apps = HiddenApps.filter(Apps.load(host), prefs.hiddenApps())
        query = ""
        category = null
        input.setText("")
        hideFolderPage()
        open = true
        render()
        root.visibility = View.VISIBLE
        scroll.scrollTo(0, 0)
    }

    fun close() {
        if (!open) return
        if (pageOpen) {
            hideFolderPage()
            return
        }
        open = false
        root.visibility = View.GONE
        val imm = host.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(input.windowToken, 0)
    }

    /** Rebuild the list, chips and A to Z strip from the current filter. */
    fun refresh() {
        render()
    }

    private fun render() {
        val cats = prefs.categories()
        val folders = prefs.folders()
        val showFolders = query.isBlank() && category == null && folders.isNotEmpty()
        // With no search and ALL, apps in folders sit in their folders, not as single apps.
        // Search and category chips still look at every visible app, so search finds a folder app directly.
        val pool = if (query.isBlank() && category == null) Folders.singleApps(apps, folders) else apps
        val shown = DrawerIndex.visible(pool, cats, query, category)
        val secs = DrawerIndex.sections(shown)
        renderChips()

        list.removeAllViews()
        sections.clear()

        val width = host.resources.displayMetrics.widthPixels
        val cellW = ((width - dp(24) - dp(22) - dp(26)) / 4).coerceAtLeast(dp(60))

        if (secs.isEmpty() && !showFolders) {
            val msg = if (query.isBlank())
                "No apps in this category yet. Open ALL, long-press an app and pick a category."
            else
                "No app matches \"$query\"."
            val empty = Ui.text(host, msg, 13f, Ui.MUTED)
            empty.setPadding(dp(8), dp(16), dp(8), dp(16))
            list.addView(empty, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        val pinned = prefs.pinned(prefs.mode())
        val size = prefs.iconSize()

        // Folder rows at the top of the drawer, above the single apps.
        if (showFolders) {
            val head = LinearLayout(host)
            head.orientation = LinearLayout.HORIZONTAL
            head.gravity = Gravity.CENTER_VERTICAL
            head.setPadding(0, dp(4), 0, dp(6))
            val tag = Ui.text(host, "[ FOLDERS ]", 11f, Ui.NUMERAL, true)
            tag.letterSpacing = 0.1f
            tag.setPadding(dp(8), dp(3), dp(8), dp(3))
            tag.background = Ui.rounded(host, Ui.CRIMSON, 0, 6)
            head.addView(tag)
            val line = EtchLine(host)
            val llp = LinearLayout.LayoutParams(0, dp(14), 1f)
            llp.leftMargin = dp(8)
            head.addView(line, llp)
            list.addView(head, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            for (folder in folders) {
                list.addView(makeFolderRow(folder), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
        }

        for (sec in secs) {
            // Crimson section tag + etched divider line
            val head = LinearLayout(host)
            head.orientation = LinearLayout.HORIZONTAL
            head.gravity = Gravity.CENTER_VERTICAL
            head.setPadding(0, dp(12), 0, dp(4))

            val tag = Ui.text(host, "[ ${sec.tag} ]", 11f, Ui.NUMERAL, true)
            tag.letterSpacing = 0.1f
            tag.setPadding(dp(8), dp(3), dp(8), dp(3))
            tag.background = Ui.rounded(host, Ui.CRIMSON, 0, 6)
            head.addView(tag)

            val line = EtchLine(host)
            val llp = LinearLayout.LayoutParams(0, dp(14), 1f)
            llp.leftMargin = dp(8)
            head.addView(line, llp)

            list.addView(head, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            sections[sec.tag] = head

            // 4-column grid of real apps with their real icons and names
            val grid = GridLayout(host)
            grid.columnCount = 4
            for (app in sec.apps) {
                val lp = GridLayout.LayoutParams()
                lp.width = cellW
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                grid.addView(makeCell(app, cellW, app.pkg in pinned, size), lp)
            }
            list.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        renderAz(secs.map { it.tag }.toSet())
    }

    /** One folder row: a folder icon, the name and the visible app count. Tap opens the folder page. */
    private fun makeFolderRow(folder: Folder): LinearLayout {
        val row = LinearLayout(host)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(10), dp(8), dp(10), dp(8))
        row.background = Ui.rounded(host, Ui.SLATE, Ui.STROKE, 12)

        val glyph = FolderGlyph(host)
        row.addView(glyph, LinearLayout.LayoutParams(dp(38), dp(38)))

        val textCol = LinearLayout(host)
        textCol.orientation = LinearLayout.VERTICAL
        val name = Ui.text(host, folder.name, 15f, Ui.NUMERAL, true)
        name.maxLines = 1
        name.ellipsize = TextUtils.TruncateAt.END
        textCol.addView(name)
        val shown = Folders.visibleApps(folder, apps, prefs.hiddenApps())
        val count = Ui.text(host, Folders.countLabel(shown.size), 12f, Ui.MUTED)
        textCol.addView(count)
        val tlp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        tlp.leftMargin = dp(12)
        row.addView(textCol, tlp)

        val arrow = Ui.text(host, "\u203a", 20f, Ui.DIM, true)
        row.addView(arrow)

        row.setOnClickListener { showFolder(folder) }
        return row
    }

    /** Open one folder as a small page over the drawer, with the same grid and icon size. */
    private fun showFolder(folder: Folder) {
        folderPage.removeAllViews()
        pageOpen = true
        folderPage.visibility = View.VISIBLE

        val col = LinearLayout(host)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(12), dp(8), dp(12), dp(12))

        val back = Ui.text(host, "\u2039  Back to drawer", 14f, Ui.MUTED, true)
        back.setPadding(0, dp(8), 0, dp(8))
        back.setOnClickListener { hideFolderPage() }
        col.addView(back)

        val title = Ui.text(host, folder.name, 22f, Ui.NUMERAL, true)
        col.addView(title)

        val shown = Folders.visibleApps(folder, apps, prefs.hiddenApps())
        val count = Ui.text(host, Folders.countLabel(shown.size), 12f, Ui.MUTED)
        count.setPadding(0, dp(2), 0, dp(8))
        col.addView(count)

        if (shown.isEmpty()) {
            val empty = Ui.text(host, Folders.EMPTY_PAGE_MESSAGE, 14f, Ui.MUTED)
            empty.setPadding(dp(4), dp(18), dp(4), dp(18))
            col.addView(empty)
        } else {
            val width = host.resources.displayMetrics.widthPixels
            val cellW = ((width - dp(24) - dp(22) - dp(26)) / 4).coerceAtLeast(dp(60))
            val size = prefs.iconSize()
            val pinned = prefs.pinned(prefs.mode())
            val grid = GridLayout(host)
            grid.columnCount = 4
            for (app in shown) {
                val lp = GridLayout.LayoutParams()
                lp.width = cellW
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                grid.addView(makeCell(app, cellW, app.pkg in pinned, size), lp)
            }
            col.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        val scroll = ScrollView(host)
        scroll.isVerticalScrollBarEnabled = false
        scroll.addView(col, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        folderPage.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun hideFolderPage() {
        pageOpen = false
        folderPage.removeAllViews()
        folderPage.visibility = View.GONE
    }

    private fun renderChips() {
        chipsRow.removeAllViews()
        val entries = ArrayList<Pair<AppCategory?, String>>()
        entries.add(null to "ALL")
        for (c in AppCategory.values()) entries.add(c to c.label.uppercase(Locale.US))
        for ((cat, label) in entries) {
            val active = cat == category
            val chip = Ui.text(host, "[ $label ]", 11f, if (active) Ui.NUMERAL else Ui.MUTED, active)
            chip.letterSpacing = 0.06f
            chip.gravity = Gravity.CENTER
            chip.setPadding(dp(9), dp(6), dp(9), dp(6))
            chip.background = Ui.rounded(host, if (active) Ui.CRIMSON else Ui.SLATE, if (active) 0 else Ui.STROKE, 8)
            chip.setOnClickListener {
                category = cat
                render()
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.rightMargin = dp(6)
            chipsRow.addView(chip, lp)
        }
    }

    private fun makeCell(app: AppInfo, cellW: Int, pinned: Boolean, size: IconSize): LinearLayout {
        val cell = LinearLayout(host)
        cell.orientation = LinearLayout.VERTICAL
        cell.gravity = Gravity.CENTER_HORIZONTAL
        cell.setPadding(0, dp(6), 0, dp(5))

        val iv = ImageView(host)
        val icon = Apps.icon(host, app.pkg)
        if (icon != null) iv.setImageDrawable(icon) else iv.setImageResource(android.R.drawable.sym_def_app_icon)
        cell.addView(iv, LinearLayout.LayoutParams(dp(size.drawerIconDp), dp(size.drawerIconDp)))

        if (pinned) {
            // Small crimson dot marks an app pinned in the current mode.
            val dot = View(host)
            dot.background = Ui.rounded(host, Ui.CRIMSON, 0, 3)
            val dlp = LinearLayout.LayoutParams(dp(5), dp(5))
            dlp.topMargin = dp(3)
            cell.addView(dot, dlp)
        }

        val label = Ui.text(host, app.label, size.drawerLabelSp, Ui.TEXT)
        label.gravity = Gravity.CENTER
        label.maxLines = 1
        label.ellipsize = TextUtils.TruncateAt.END
        val llp = LinearLayout.LayoutParams(cellW - dp(6), ViewGroup.LayoutParams.WRAP_CONTENT)
        llp.topMargin = dp(2)
        cell.addView(label, llp)

        cell.setOnClickListener { onOpenApp(app) }
        cell.setOnLongClickListener {
            onLongPressApp(app)
            true
        }
        return cell
    }

    private fun renderAz(present: Set<String>) {
        azStrip.removeAllViews()
        for (ch in 'A'..'Z') {
            val letter = ch.toString()
            val has = present.contains(letter)
            val tv = TextView(host)
            tv.text = letter
            tv.setTextSize(9.5f)
            tv.gravity = Gravity.CENTER
            tv.setTextColor(if (has) Ui.TEXT else Ui.DIM)
            tv.typeface = if (has) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
            if (!has) tv.alpha = 0.35f
            tv.setPadding(0, 0, 0, 0)
            tv.setOnClickListener {
                if (!has) return@setOnClickListener
                val target = sections[letter] ?: return@setOnClickListener
                scroll.post { scroll.smoothScrollTo(0, (target.top - dp(4)).coerceAtLeast(0)) }
            }
            azStrip.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
    }

    /** Small folder icon drawn in code: slate body with a crimson outline and a tab. */
    private class FolderGlyph(context: Context) : View(context) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Ui.SLATE_LIGHT
        }
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * resources.displayMetrics.density
            color = Ui.CRIMSON
        }
        private val path = Path()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val l = w * 0.06f
            val r = w * 0.94f
            val top = h * 0.24f
            val bottom = h * 0.84f
            val tabH = h * 0.14f
            val tabW = w * 0.40f
            path.reset()
            path.moveTo(l, top)
            path.lineTo(l + tabW, top)
            path.lineTo(l + tabW + w * 0.07f, top + tabH)
            path.lineTo(r, top + tabH)
            path.lineTo(r, bottom)
            path.lineTo(l, bottom)
            path.close()
            canvas.drawPath(path, fill)
            canvas.drawPath(path, line)
        }
    }

    /** Thin etched divider: a line with small carved notches, like the art's Aztec fret. */
    private class EtchLine(context: Context) : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val d = resources.displayMetrics.density

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f) return
            val cy = h / 2f
            p.style = Paint.Style.STROKE
            p.strokeWidth = 1f * d
            p.color = Color.parseColor("#3A3A46")
            canvas.drawLine(0f, cy, w, cy, p)
            p.color = Color.parseColor("#2A2A33")
            val step = 9f * d
            val hh = h * 0.26f
            var x = step
            while (x < w - step * 0.5f) {
                canvas.drawLine(x, cy - hh, x, cy + hh, p)
                canvas.drawLine((x - step * 0.5f).coerceAtLeast(0f), cy - hh, x, cy - hh, p)
                canvas.drawLine(x, cy + hh, (x + step * 0.5f).coerceAtMost(w), cy + hh, p)
                x += step
            }
        }
    }
}

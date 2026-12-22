package com.michaellearns.obsidiancore

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import com.michaellearns.obsidiancore.core.McpDot

/**
 * The floating MCP dot: a small round overlay that sits over any app.
 * Green when the MCP link is on, gray when it is off.
 * Short tap flips the Prefs link value (the one the vault switch uses).
 * Long-press opens the MCP Vault. Drag moves it and the position is saved.
 * It opens no screen on a short tap. No permission -> it does not start, and
 * the launcher works exactly as before.
 */
class McpDotService : Service() {

    private lateinit var prefs: Prefs
    private lateinit var wm: WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var dot: FrameLayout? = null
    private var label: TextView? = null
    private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val l = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == McpDot.LINK_KEY) {
                handler.post { refresh() }
            } else if (key == McpDot.ENABLED_KEY && !prefs.dotEnabled()) {
                handler.post { stopSelf() }
            }
        }
        listener = l
        prefs.registerListener(l)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this) || !prefs.dotEnabled()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (dot == null) addDot()
        refresh()
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        listener?.let { prefs.unregisterListener(it) }
        listener = null
        dot?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
                // view already removed
            }
        }
        dot = null
        label = null
        super.onDestroy()
    }

    private fun addDot() {
        val size = Ui.dp(this, 48)
        val margin = Ui.dp(this, 4)
        val metrics = resources.displayMetrics
        val screenW = metrics.widthPixels
        val screenH = metrics.heightPixels

        val view = FrameLayout(this)
        val bg = GradientDrawable()
        bg.shape = GradientDrawable.OVAL
        bg.setColor(Ui.DOT_GRAY)
        view.background = bg
        view.alpha = 0.92f

        val tv = TextView(this)
        tv.text = "MCP"
        tv.setTextSize(10f)
        tv.gravity = Gravity.CENTER
        tv.setTypeface(Typeface.DEFAULT_BOLD)
        tv.letterSpacing = 0.04f
        tv.setTextColor(Ui.MUTED)
        view.addView(
            tv,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )

        val p = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        p.gravity = Gravity.TOP or Gravity.START

        val savedX = prefs.dotX()
        val savedY = prefs.dotY()
        val startX = if (savedX >= 0) savedX else Ui.dp(this, 8)
        val startY = if (savedY >= 0) savedY else Ui.dp(this, 96)
        val first = McpDot.clamp(startX, startY, screenW, screenH, size, margin)
        p.x = first.first
        p.y = first.second

        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var downX = 0
        var downY = 0
        var dragging = false
        var longFired = false

        val longPress = Runnable {
            if (!dragging) {
                longFired = true
                openVault()
            }
        }

        view.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = e.rawX
                    downRawY = e.rawY
                    downX = p.x
                    downY = p.y
                    dragging = false
                    longFired = false
                    handler.postDelayed(longPress, LONG_PRESS_MS)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downRawX
                    val dy = e.rawY - downRawY
                    if (!dragging && (Math.abs(dx) > slop || Math.abs(dy) > slop)) {
                        dragging = true
                        handler.removeCallbacks(longPress)
                    }
                    if (dragging) {
                        val next = McpDot.clamp(
                            downX + dx.toInt(),
                            downY + dy.toInt(),
                            screenW,
                            screenH,
                            size,
                            margin
                        )
                        p.x = next.first
                        p.y = next.second
                        try {
                            wm.updateViewLayout(view, p)
                        } catch (ex: Exception) {
                            // view removed
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPress)
                    if (dragging) {
                        prefs.setDotPosition(p.x, p.y)
                    } else if (e.actionMasked == MotionEvent.ACTION_UP && !longFired) {
                        // Short tap: flip the shared Prefs link value. Opens nothing.
                        prefs.toggleMcpLink()
                        refresh()
                    }
                    dragging = false
                    true
                }
                else -> true
            }
        }

        dot = view
        label = tv
        try {
            wm.addView(view, p)
        } catch (e: Exception) {
            dot = null
            label = null
            stopSelf()
        }
    }

    private fun refresh() {
        val v = dot ?: return
        val tv = label ?: return
        val on = prefs.mcpLink()
        (v.background as? GradientDrawable)?.setColor(if (on) Ui.DOT_GREEN else Ui.DOT_GRAY)
        tv.setTextColor(if (on) Ui.NUMERAL else Ui.MUTED)
    }

    private fun openVault() {
        try {
            val i = Intent(this, VaultActivity::class.java)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            startActivity(i)
        } catch (e: Exception) {
            // vault could not open; do nothing
        }
    }

    companion object {
        private const val LONG_PRESS_MS = 500L

        /**
         * Start the dot when the overlay permission is granted and the vault
         * "Floating button" switch is on. Stop it otherwise. Never throws.
         */
        fun sync(context: Context) {
            val allowed = try {
                Settings.canDrawOverlays(context)
            } catch (e: Exception) {
                false
            }
            val enabled = Prefs(context).dotEnabled()
            if (!allowed || !enabled) {
                stop(context)
                return
            }
            try {
                context.startService(Intent(context, McpDotService::class.java))
            } catch (e: Exception) {
                // system refused the start; the launcher keeps working without the dot
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, McpDotService::class.java))
            } catch (e: Exception) {
                // nothing running
            }
        }
    }
}

package com.michaellearns.obsidiancore

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import com.michaellearns.obsidiancore.core.BoxPlace
import com.michaellearns.obsidiancore.core.BoxState
import com.michaellearns.obsidiancore.core.BuffyBox
import com.michaellearns.obsidiancore.core.BuffyHands
import com.michaellearns.obsidiancore.core.HandsKey
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Buffy Hands: the accessibility service that lets MCP tools tap, swipe, type,
 * press keys, show a small pointer ring and read the screen size + foreground
 * app package. It does no work until Mike turns it on in phone Accessibility
 * settings AND the Buffy Hands switch is on in the MCP Vault.
 *
 * The pointer ring is a TYPE_ACCESSIBILITY_OVERLAY, so it needs no extra
 * permission and exists only while this service is connected.
 */
class BuffyHandsService : AccessibilityService() {

    data class HandsOutcome(val ok: Boolean, val text: String, val data: JSONObject? = null)

    private val handler = Handler(Looper.getMainLooper())
    private var wm: WindowManager? = null
    private var ring: PointerRing? = null
    private var ringParams: WindowManager.LayoutParams? = null

    // Buffy box (v0.12.0): one small floating box, only Buffy controls it.
    @Volatile
    private var box: BoxState? = null
    private var boxView: LinearLayout? = null
    private var boxPreview: TextView? = null
    private var boxParams: WindowManager.LayoutParams? = null

    private val hideRing = Runnable {
        try {
            ring?.visibility = View.GONE
        } catch (e: Exception) {
            // ring already gone
        }
    }

    private val hideBoxRunnable = Runnable {
        hideBoxOnMain()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        // Gesture and window-content capabilities come from accessibility_service_config.xml.
        try {
            wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        } catch (e: Exception) {
            wm = null
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No event work. Buffy Hands only acts on MCP commands.
    }

    override fun onInterrupt() {
        // No event work.
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        handler.removeCallbacksAndMessages(null)
        try {
            ring?.let { wm?.removeView(it) }
        } catch (e: Exception) {
            // view already removed
        }
        ring = null
        ringParams = null
        try {
            boxView?.let { wm?.removeView(it) }
        } catch (e: Exception) {
            // box already removed
        }
        boxView = null
        boxPreview = null
        boxParams = null
        box = null
        super.onDestroy()
    }

    // ------------------------------------------------------------------ pointer ring

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
            return
        }
        val latch = CountDownLatch(1)
        handler.post {
            try {
                block()
            } finally {
                latch.countDown()
            }
        }
        try {
            latch.await(2, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    private fun ensureRing(): Boolean {
        if (ring != null) return true
        val w = wm ?: return false
        val size = Ui.dp(this, 40)
        val view = PointerRing(this)
        val lp = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        view.visibility = View.GONE
        return try {
            w.addView(view, lp)
            ring = view
            ringParams = lp
            true
        } catch (e: Exception) {
            ring = null
            ringParams = null
            false
        }
    }

    private fun showRingAt(x: Int, y: Int, autoHide: Boolean) {
        if (!ensureRing()) return
        val size = Ui.dp(this, 40)
        val lp = ringParams ?: return
        val (sw, sh) = screenSize()
        lp.x = (x - size / 2).coerceIn(0, (sw - size).coerceAtLeast(0))
        lp.y = (y - size / 2).coerceIn(0, (sh - size).coerceAtLeast(0))
        ring?.visibility = View.VISIBLE
        try {
            wm?.updateViewLayout(ring, lp)
        } catch (e: Exception) {
            // ring removed
        }
        handler.removeCallbacks(hideRing)
        if (autoHide) handler.postDelayed(hideRing, RING_MS)
    }

    private fun hideRingNow() {
        handler.removeCallbacks(hideRing)
        try {
            ring?.visibility = View.GONE
        } catch (e: Exception) {
            // ring removed
        }
    }

    /** Small, quiet ring in the app's crimson with a warm centre dot. */
    private class PointerRing(context: Context) : View(context) {
        private val d = resources.displayMetrics.density
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f * d
            color = Color.parseColor("#C13B3C")
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#33C13B3C")
        }
        private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#FFF6E6")
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val r = (minOf(width, height) / 2f) - stroke.strokeWidth
            if (r <= 0f) return
            canvas.drawCircle(cx, cy, r, fill)
            canvas.drawCircle(cx, cy, r, stroke)
            canvas.drawCircle(cx, cy, 2f * d, dot)
        }
    }

    // ------------------------------------------------------------------ screen size + app

    private fun screenSize(): Pair<Int, Int> {
        return try {
            if (Build.VERSION.SDK_INT >= 30) {
                val w = wm ?: (getSystemService(Context.WINDOW_SERVICE) as WindowManager)
                val b = w.currentWindowMetrics.bounds
                Pair(b.width(), b.height())
            } else {
                val m = resources.displayMetrics
                Pair(m.widthPixels, m.heightPixels)
            }
        } catch (e: Exception) {
            val m = resources.displayMetrics
            Pair(m.widthPixels, m.heightPixels)
        }
    }

    private fun foregroundPackage(): String {
        return try {
            rootInActiveWindow?.packageName?.toString() ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    private fun focusedNode(): AccessibilityNodeInfo? {
        return try {
            val root = rootInActiveWindow ?: return null
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?: root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
        } catch (e: Exception) {
            null
        }
    }

    // ------------------------------------------------------------------ gestures

    private fun dispatch(stroke: GestureDescription.StrokeDescription): HandsOutcome {
        val latch = CountDownLatch(1)
        val ok = AtomicBoolean(false)
        val done = AtomicBoolean(false)
        val cb = object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (done.compareAndSet(false, true)) {
                    ok.set(true)
                    latch.countDown()
                }
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                if (done.compareAndSet(false, true)) {
                    ok.set(false)
                    latch.countDown()
                }
            }
        }
        val sent = try {
            dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), cb, null)
        } catch (e: Exception) {
            return HandsOutcome(false, "The system refused the gesture: ${e.message ?: e.javaClass.simpleName}")
        }
        if (!sent) {
            return HandsOutcome(false, "The system refused the gesture: dispatchGesture returned false.")
        }
        val got = try {
            latch.await(4, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
        if (!got) return HandsOutcome(false, "The gesture got no answer from the system within 4 seconds.")
        return if (ok.get()) HandsOutcome(true, "") else HandsOutcome(false, "The system cancelled the gesture.")
    }

    fun tap(x: Int, y: Int): HandsOutcome {
        val (w, h) = screenSize()
        if (!BuffyHands.inScreen(x, y, w, h)) {
            return HandsOutcome(false, "Point ($x, $y) is outside the screen (${w}x${h}).")
        }
        onMain { showRingAt(x, y, true) }
        val path = Path()
        path.moveTo(x.toFloat(), y.toFloat())
        path.lineTo(x + 1f, y.toFloat())
        val r = dispatch(GestureDescription.StrokeDescription(path, 0L, 70L))
        if (r.ok) {
            return HandsOutcome(true, "Tapped ($x, $y).", JSONObject().put("x", x).put("y", y))
        }
        return HandsOutcome(false, "Tap failed: ${r.text}")
    }

    fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, ms: Long): HandsOutcome {
        val (w, h) = screenSize()
        if (!BuffyHands.inScreen(x1, y1, w, h)) {
            return HandsOutcome(false, "Start point ($x1, $y1) is outside the screen (${w}x${h}).")
        }
        if (!BuffyHands.inScreen(x2, y2, w, h)) {
            return HandsOutcome(false, "End point ($x2, $y2) is outside the screen (${w}x${h}).")
        }
        val dur = BuffyHands.swipeMs(ms)
        onMain { showRingAt(x2, y2, true) }
        val path = Path()
        path.moveTo(x1.toFloat(), y1.toFloat())
        path.lineTo(x2.toFloat(), y2.toFloat())
        val r = dispatch(GestureDescription.StrokeDescription(path, 0L, dur))
        if (r.ok) {
            val data = JSONObject()
                .put("x1", x1).put("y1", y1).put("x2", x2).put("y2", y2).put("ms", dur)
            return HandsOutcome(true, "Swiped from ($x1, $y1) to ($x2, $y2) in $dur ms.", data)
        }
        return HandsOutcome(false, "Swipe failed: ${r.text}")
    }

    // ------------------------------------------------------------------ typing

    fun typeText(text: String): HandsOutcome {
        if (text.isEmpty()) return HandsOutcome(false, "No text was given.")
        val root = try {
            rootInActiveWindow
        } catch (e: Exception) {
            null
        } ?: return HandsOutcome(false, "No active window is visible, so there is no text field to type into.")
        val node = try {
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?: root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
        } catch (e: Exception) {
            null
        } ?: return HandsOutcome(false, "No focused text field is visible. Tap a text field first.")

        val bundle = Bundle()
        bundle.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        val err = try {
            if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, bundle)) {
                return HandsOutcome(true, "Typed ${text.length} character(s) into the focused field.", JSONObject().put("chars", text.length))
            }
            "performAction returned false"
        } catch (e: Exception) {
            e.message ?: e.javaClass.simpleName
        }
        return HandsOutcome(false, "The focused field refused ACTION_SET_TEXT ($err). Nothing was typed.")
    }

    // ------------------------------------------------------------------ Buffy box

    /** Remove the box view and forget its state. Runs on the main thread. */
    private fun hideBoxOnMain() {
        handler.removeCallbacks(hideBoxRunnable)
        try {
            boxView?.let { wm?.removeView(it) }
        } catch (e: Exception) {
            // view already removed
        }
        boxView = null
        boxPreview = null
        boxParams = null
        box = null
    }

    /**
     * Build or update the box window. The window is NOT focusable and not touch
     * modal, so the app under it keeps input focus and its keyboard stays down.
     * TYPE_ACCESSIBILITY_OVERLAY needs no extra permission and exists only while
     * this accessibility service is connected.
     */
    private fun showBoxOnMain(state: BoxState): Boolean {
        val w = wm ?: return false
        if (boxView == null) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8))
            row.background = Ui.rounded(this, Ui.SLATE, Ui.CRIMSON, 14)
            row.elevation = Ui.dp(this, 6).toFloat()

            val preview = Ui.text(this, "", 13f, Ui.NUMERAL)
            preview.maxLines = 2
            preview.ellipsize = TextUtils.TruncateAt.END
            preview.setLineSpacing(0f, 1.05f)
            row.addView(preview, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            val send = Ui.text(this, "Send", 13f, Ui.NUMERAL, true)
            send.gravity = Gravity.CENTER
            send.setPadding(Ui.dp(this, 14), Ui.dp(this, 9), Ui.dp(this, 14), Ui.dp(this, 9))
            send.background = Ui.rounded(this, Ui.CRIMSON, 0, 10)
            send.setOnClickListener { onBoxSendClick() }
            val sendLp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            sendLp.leftMargin = Ui.dp(this, 8)
            row.addView(send, sendLp)

            val close = Ui.text(this, "Close", 13f, Ui.MUTED, true)
            close.gravity = Gravity.CENTER
            close.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9))
            close.background = Ui.rounded(this, Ui.SLATE_LIGHT, Ui.STROKE, 10)
            close.setOnClickListener {
                val s = this
                s.onMain { s.hideBoxOnMain() }
            }
            val closeLp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            closeLp.leftMargin = Ui.dp(this, 6)
            row.addView(close, closeLp)

            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
            lp.gravity = Gravity.TOP or Gravity.START
            try {
                w.addView(row, lp)
            } catch (e: Exception) {
                return false
            }
            boxView = row
            boxPreview = preview
            boxParams = lp
        }
        val view = boxView ?: return false
        val lp = boxParams ?: return false
        boxPreview?.text = BuffyBox.preview(state.text)
        lp.gravity = if (state.place == BoxPlace.TOP) {
            Gravity.TOP or Gravity.START
        } else {
            Gravity.BOTTOM or Gravity.START
        }
        // Keep clear of the status bar at the top and the gesture bar at the bottom.
        lp.y = if (state.place == BoxPlace.TOP) Ui.dp(this, 44) else Ui.dp(this, 96)
        return try {
            w.updateViewLayout(view, lp)
            true
        } catch (e: Exception) {
            try {
                w.addView(view, lp)
                true
            } catch (e2: Exception) {
                false
            }
        }
    }

    /** Show the Buffy box with the given text. The box times out on its own. */
    fun showBox(text: String?, placeRaw: String?, timeoutSec: Long?): HandsOutcome {
        val shown = BuffyBox.show(text, placeRaw, timeoutSec, System.currentTimeMillis())
        val state = shown.state
            ?: return HandsOutcome(false, shown.error ?: "bh_box_show needs text. Nothing was shown.")
        val ok = AtomicBoolean(false)
        onMain {
            if (showBoxOnMain(state)) {
                box = state
                handler.removeCallbacks(hideBoxRunnable)
                handler.postDelayed(hideBoxRunnable, state.timeoutMs)
                ok.set(true)
            }
        }
        if (!ok.get()) {
            return HandsOutcome(
                false,
                "The system refused the floating box. Check the accessibility service is on. Nothing was shown."
            )
        }
        val data = JSONObject()
            .put("shown", true)
            .put("text", state.text)
            .put("chars", state.text.length)
            .put("place", state.place.id())
            .put("timeoutSeconds", state.timeoutMs / 1000L)
            .put("expiresAt", state.expiresAt())
        return HandsOutcome(true, BuffyBox.showMessage(state), data)
    }

    /** What the Send button on the box does: same rules as bh_box_send. */
    private fun onBoxSendClick() {
        val s = this
        Thread {
            try {
                s.sendBox()
            } catch (e: Exception) {
                // Never crash the accessibility service from a button tap.
            }
        }.start()
    }

    /**
     * Send the box text into the focused text field of the app under the box.
     * Uses ACTION_SET_TEXT, which does not open the keyboard. If no field is
     * focused, or the focused field is the launcher's own, nothing is typed and
     * the answer says so. On success the box closes.
     */
    fun sendBox(): HandsOutcome {
        val now = System.currentTimeMillis()
        val snap = box
        val root = try {
            rootInActiveWindow
        } catch (e: Exception) {
            null
        }
        val node = try {
            root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?: root?.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
        } catch (e: Exception) {
            null
        }
        val pkg = try {
            node?.packageName?.toString()
        } catch (e: Exception) {
            null
        }
        val err = BuffyBox.sendError(snap, now, node != null, pkg, packageName)
        if (err != null) {
            if (snap != null && BuffyBox.isExpired(snap, now)) onMain { hideBoxOnMain() }
            return HandsOutcome(false, err, JSONObject().put("typed", false).put("boxShown", snap != null))
        }
        val text = snap!!.text
        val bundle = Bundle()
        bundle.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        val ok = try {
            node!!.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, bundle)
        } catch (e: Exception) {
            false
        }
        if (!ok) {
            return HandsOutcome(
                false,
                "The focused field refused the text (ACTION_SET_TEXT returned false). Nothing was typed. The box stays open.",
                JSONObject().put("typed", false).put("boxShown", true)
            )
        }
        onMain { hideBoxOnMain() }
        val target = pkg ?: "the focused field"
        val data = JSONObject()
            .put("typed", true)
            .put("chars", text.length)
            .put("package", target)
            .put("box", "closed")
        return HandsOutcome(true, BuffyBox.sendMessage(text.length, target), data)
    }

    /** Tap a point while the box is up, to focus a text field. Separate call from send. */
    fun boxTap(x: Int, y: Int): HandsOutcome {
        if (box == null) {
            return HandsOutcome(
                false,
                "The Buffy box is not showing. Call bh_box_show first, then tap the text field in the app. Nothing was tapped."
            )
        }
        return tap(x, y)
    }

    /** Hide the box when Mike turns the Buffy Hands switch off. */
    fun hideBoxIfShown() {
        try {
            onMain { hideBoxOnMain() }
        } catch (e: Exception) {
            // ignore
        }
    }

    // ------------------------------------------------------------------ keys

    fun pressKey(raw: String): HandsOutcome {
        val key = HandsKey.parse(raw)
            ?: return HandsOutcome(false, "Unknown key \"$raw\". Use BACK, HOME, ENTER, DELETE or RECENTS.")
        val out = when (key) {
            HandsKey.BACK -> global(GLOBAL_ACTION_BACK, "Pressed BACK.")
            HandsKey.HOME -> global(GLOBAL_ACTION_HOME, "Pressed HOME.")
            HandsKey.RECENTS -> global(GLOBAL_ACTION_RECENTS, "Pressed RECENTS.")
            HandsKey.ENTER -> enterKey()
            HandsKey.DELETE -> deleteKey()
        }
        return if (out.ok) HandsOutcome(true, out.text, JSONObject().put("key", key.name)) else out
    }

    private fun global(action: Int, okText: String): HandsOutcome {
        val ok = try {
            performGlobalAction(action)
        } catch (e: Exception) {
            false
        }
        return if (ok) HandsOutcome(true, okText) else HandsOutcome(false, "The system refused the global action.")
    }

    private fun enterKey(): HandsOutcome {
        if (Build.VERSION.SDK_INT < 30) {
            return HandsOutcome(false, "ENTER needs Android 11 or newer on this phone.")
        }
        val node = focusedNode()
            ?: return HandsOutcome(false, "No focused text field is visible for ENTER. Tap a text field first.")
        val ok = try {
            node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        } catch (e: Exception) {
            false
        }
        return if (ok) {
            HandsOutcome(true, "Pressed ENTER.")
        } else {
            HandsOutcome(false, "The focused field refused ENTER (ACTION_IME_ENTER returned false).")
        }
    }

    private fun deleteKey(): HandsOutcome {
        val node = focusedNode()
            ?: return HandsOutcome(false, "No focused text field is visible for DELETE. Tap a text field first.")
        val current = node.text?.toString() ?: ""
        if (current.isEmpty()) {
            return HandsOutcome(false, "The focused field is empty; nothing to delete.")
        }
        val bundle = Bundle()
        bundle.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, current.dropLast(1))
        val err = try {
            if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, bundle)) {
                return HandsOutcome(true, "Deleted one character.")
            }
            "performAction returned false"
        } catch (e: Exception) {
            e.message ?: e.javaClass.simpleName
        }
        return HandsOutcome(false, "The focused field refused DELETE via ACTION_SET_TEXT ($err).")
    }

    // ------------------------------------------------------------------ pointer + screen

    fun pointer(x: Int?, y: Int?, show: Boolean): HandsOutcome {
        if (!show) {
            onMain { hideRingNow() }
            return HandsOutcome(true, "Pointer hidden.", JSONObject().put("show", false))
        }
        if (x == null || y == null) {
            return HandsOutcome(false, "bh_pointer with show true needs x and y in pixels.")
        }
        val (w, h) = screenSize()
        if (!BuffyHands.inScreen(x, y, w, h)) {
            return HandsOutcome(false, "Point ($x, $y) is outside the screen (${w}x${h}).")
        }
        onMain {
            handler.removeCallbacks(hideRing)
            showRingAt(x, y, false)
        }
        return HandsOutcome(
            true,
            "Pointer shown at ($x, $y).",
            JSONObject().put("x", x).put("y", y).put("show", true)
        )
    }

    fun screen(): HandsOutcome {
        val (w, h) = screenSize()
        val pkg = foregroundPackage()
        val app = if (pkg.isBlank()) "unknown" else pkg
        val data = JSONObject().put("width", w).put("height", h).put("package", app)
        return HandsOutcome(true, "Screen ${w}x${h} pixels. Foreground app: $app.", data)
    }

    companion object {
        private const val RING_MS = 900L

        @Volatile
        private var instance: BuffyHandsService? = null

        /** True only while the phone has the accessibility service enabled and connected. */
        fun isEnabled(): Boolean = instance != null

        fun current(): BuffyHandsService? = instance

        /** Hide the pointer ring and the Buffy box when Mike turns the Buffy Hands switch off. */
        fun hidePointerIfRunning() {
            val s = instance ?: return
            try {
                s.onMain {
                    s.hideRingNow()
                    s.hideBoxOnMain()
                }
            } catch (e: Exception) {
                // ignore
            }
        }
    }
}

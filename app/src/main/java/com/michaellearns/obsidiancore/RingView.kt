package com.michaellearns.obsidiancore

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The hero ring: a drawn Aztec-style dial, dim slate grey with muted crimson accents.
 * Layers from outside in: starburst points, a ring of small square glyph cells,
 * tick marks, an inner ring of etched glyph panels, then a bright halo around
 * the centre. The numerals (date, time, battery %, battery temperature) stay
 * warm white and are the brightest thing on the ring. The ring does not rotate
 * and runs no timer: it only redraws when the caller passes new real values.
 */
class RingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var timeText = "--:--"
    private var dateText = ""
    private var batteryText = ""
    private var tempText = ""

    private val density = resources.displayMetrics.density
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val markPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    // Dim slate greys (structure only, never competes with the numbers).
    private val edgeColor = Color.parseColor("#2E2E38")
    private val bandColor = Color.parseColor("#3C3C47")
    private val thinColor = Color.parseColor("#33333E")
    private val burstLong = Color.parseColor("#2E2E38")
    private val burstShort = Color.parseColor("#22222A")
    private val cellLight = Color.parseColor("#262630")
    private val cellDark = Color.parseColor("#1C1C24")
    private val panelStroke = Color.parseColor("#3A3A45")
    private val glyphMark = Color.parseColor("#4E4E5C")
    private val tickMajor = Color.parseColor("#5A5A66")
    private val tickMinor = Color.parseColor("#2E2E38")
    private val haloGlow = Color.parseColor("#3A332B")
    private val haloLine = Color.parseColor("#C7B9A3")

    // Muted crimson: pointer, four cardinal cells, and the matching glyph marks.
    private val crimson = Ui.CRIMSON
    private val crimsonDim = Color.parseColor("#6B1E20")

    // Warm, bright numeral colours (the brightest things on the ring).
    private val numeralColor = Color.parseColor("#FFF8EC")
    private val dateColor = Color.parseColor("#F4EBDC")
    private val smallNumeralColor = Color.parseColor("#EDE3D2")

    fun setData(time: String, date: String, battery: String, temp: String) {
        timeText = time
        dateText = date
        batteryText = battery
        tempText = temp
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val want = (w * 0.84f).toInt()
            .coerceAtMost((345 * density).toInt())
            .coerceAtLeast((230 * density).toInt())
        setMeasuredDimension(w, want)
    }

    private fun px(cx: Float, r: Float, deg: Double): Float =
        cx + (r * cos(Math.toRadians(deg))).toFloat()

    private fun py(cy: Float, r: Float, deg: Double): Float =
        cy + (r * sin(Math.toRadians(deg))).toFloat()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w / 2f
        val cy = h / 2f
        val rBase = min(w, h) / 2f - 6f * density

        // --- centre disc (behind the numerals) ---
        fillPaint.style = Paint.Style.FILL
        fillPaint.color = Color.parseColor("#0C0C10")
        canvas.drawCircle(cx, cy, rBase * 0.585f, fillPaint)

        // --- outer starburst points ---
        val burstBase = rBase * 0.850f
        for (i in 0 until 24) {
            val deg = i * 15.0 - 90.0
            val tipR = if (i % 2 == 0) rBase * 0.988f else rBase * 0.935f
            val half = 3.3
            val path = Path()
            path.moveTo(px(cx, tipR, deg), py(cy, tipR, deg))
            path.lineTo(px(cx, burstBase, deg - half), py(cy, burstBase, deg - half))
            path.lineTo(px(cx, burstBase, deg + half), py(cy, burstBase, deg + half))
            path.close()
            fillPaint.color = if (i % 2 == 0) burstLong else burstShort
            canvas.drawPath(path, fillPaint)
        }

        // --- structural circles ---
        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = 1.2f * density
        ringPaint.color = edgeColor
        canvas.drawCircle(cx, cy, rBase * 0.990f, ringPaint)
        ringPaint.strokeWidth = 1.4f * density
        ringPaint.color = bandColor
        canvas.drawCircle(cx, cy, rBase * 0.842f, ringPaint)
        ringPaint.strokeWidth = 1.2f * density
        ringPaint.color = thinColor
        canvas.drawCircle(cx, cy, rBase * 0.836f, ringPaint)
        canvas.drawCircle(cx, cy, rBase * 0.742f, ringPaint)

        // --- ring of small square glyph cells ---
        val cellHalfW = rBase * 0.036f
        val cellHalfH = rBase * 0.039f
        val cellR = rBase * 0.789f
        val cellCenterY = cy - cellR
        for (i in 0 until 24) {
            val accent = i % 6 == 0
            canvas.save()
            canvas.rotate(i * 15f, cx, cy)
            val left = cx - cellHalfW
            val top = cellCenterY - cellHalfH
            val right = cx + cellHalfW
            val bottom = cellCenterY + cellHalfH
            fillPaint.color = when {
                accent -> crimsonDim
                i % 2 == 0 -> cellLight
                else -> cellDark
            }
            canvas.drawRect(left, top, right, bottom, fillPaint)

            markPaint.style = Paint.Style.STROKE
            markPaint.strokeWidth = 1.1f * density
            markPaint.color = if (accent) crimson else glyphMark
            when (i % 3) {
                0 -> {
                    val y = top + cellHalfH * 0.65f
                    canvas.drawLine(left + cellHalfW * 0.45f, y, right - cellHalfW * 0.45f, y, markPaint)
                    val y2 = bottom - cellHalfH * 0.65f
                    canvas.drawLine(left + cellHalfW * 0.45f, y2, right - cellHalfW * 0.45f, y2, markPaint)
                }
                1 -> {
                    canvas.drawCircle(cx, cellCenterY, cellHalfW * 0.34f, markPaint)
                }
                else -> {
                    val x1 = left + cellHalfW * 0.65f
                    val x2 = right - cellHalfW * 0.65f
                    canvas.drawLine(x1, top + cellHalfH * 0.45f, x1, bottom - cellHalfH * 0.45f, markPaint)
                    canvas.drawLine(x2, top + cellHalfH * 0.45f, x2, bottom - cellHalfH * 0.45f, markPaint)
                }
            }
            canvas.restore()
        }

        // --- inner ring of etched glyph panels (12 panels) ---
        val panelR = rBase * 0.642f
        val panelHalfW = rBase * 0.128f
        val panelHalfH = rBase * 0.028f
        val panelCenterY = cy - panelR
        for (i in 0 until 12) {
            canvas.save()
            canvas.rotate(i * 30f, cx, cy)
            val left = cx - panelHalfW
            val top = panelCenterY - panelHalfH
            val right = cx + panelHalfW
            val bottom = panelCenterY + panelHalfH
            ringPaint.style = Paint.Style.STROKE
            ringPaint.strokeWidth = 1.1f * density
            ringPaint.color = panelStroke
            canvas.drawRect(left, top, right, bottom, ringPaint)

            markPaint.style = Paint.Style.STROKE
            markPaint.strokeWidth = 1.0f * density
            markPaint.color = glyphMark
            when (i % 4) {
                0 -> canvas.drawLine(left + panelHalfW * 0.45f, panelCenterY, right - panelHalfW * 0.45f, panelCenterY, markPaint)
                1 -> {
                    canvas.drawCircle(cx - panelHalfW * 0.45f, panelCenterY, panelHalfH * 0.34f, markPaint)
                    canvas.drawCircle(cx + panelHalfW * 0.45f, panelCenterY, panelHalfH * 0.34f, markPaint)
                }
                2 -> {
                    val p = Path()
                    p.moveTo(cx, panelCenterY - panelHalfH * 0.50f)
                    p.lineTo(cx + panelHalfW * 0.35f, panelCenterY + panelHalfH * 0.45f)
                    p.lineTo(cx - panelHalfW * 0.35f, panelCenterY + panelHalfH * 0.45f)
                    p.close()
                    canvas.drawPath(p, markPaint)
                }
                else -> {
                    val y = panelCenterY
                    canvas.drawLine(cx - panelHalfW * 0.38f, y, cx + panelHalfW * 0.38f, y, markPaint)
                    canvas.drawLine(cx, panelCenterY - panelHalfH * 0.50f, cx, panelCenterY + panelHalfH * 0.50f, markPaint)
                }
            }
            canvas.restore()
        }

        // --- 60 minute ticks ---
        for (i in 0 until 60) {
            val deg = i * 6.0 - 90.0
            val major = i % 5 == 0
            val r1 = rBase * (if (major) 0.682f else 0.696f)
            val r2 = rBase * 0.726f
            ringPaint.strokeWidth = (if (major) 1.6f else 1.0f) * density
            ringPaint.color = if (major) tickMajor else tickMinor
            canvas.drawLine(px(cx, r1, deg), py(cy, r1, deg), px(cx, r2, deg), py(cy, r2, deg), ringPaint)
        }

        // --- crimson pointer at the top (the one active accent) ---
        fillPaint.style = Paint.Style.FILL
        fillPaint.color = crimson
        val tri = Path()
        tri.moveTo(cx, cy - rBase * 0.676f)
        tri.lineTo(cx - 5f * density, cy - rBase * 0.736f)
        tri.lineTo(cx + 5f * density, cy - rBase * 0.736f)
        tri.close()
        canvas.drawPath(tri, fillPaint)

        // --- warm halo ring around the centre ---
        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = 3.0f * density
        ringPaint.color = haloGlow
        canvas.drawCircle(cx, cy, rBase * 0.600f, ringPaint)
        ringPaint.strokeWidth = 1.2f * density
        ringPaint.color = haloLine
        canvas.drawCircle(cx, cy, rBase * 0.600f, ringPaint)

        // --- bright numerals (the brightest things on the ring) ---
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.typeface = Typeface.DEFAULT_BOLD

        // date (above the time)
        textPaint.color = dateColor
        textPaint.textSize = rBase * 0.115f
        canvas.drawText(dateText, cx, cy - rBase * 0.21f, textPaint)

        // time (big, centre)
        textPaint.color = numeralColor
        textPaint.textSize = rBase * 0.36f
        canvas.drawText(timeText, cx, cy + rBase * 0.14f, textPaint)

        // battery % and battery temperature (below the time)
        textPaint.color = smallNumeralColor
        textPaint.textSize = rBase * 0.095f
        if (batteryText.isNotEmpty()) {
            canvas.drawText(batteryText, cx, cy + rBase * 0.335f, textPaint)
        }
        if (tempText.isNotEmpty()) {
            canvas.drawText(tempText, cx, cy + rBase * 0.465f, textPaint)
        }
    }
}

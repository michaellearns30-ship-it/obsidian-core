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
 * The hero ring: a dark obsidian Aztec-calendar-style ring.
 * The numbers on it (date, time, battery %, battery temperature) are warm white
 * and are the brightest thing on the ring. No fake data: the caller passes real values.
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
    private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val outerColor = Color.parseColor("#3A3A46")
    private val innerColor = Color.parseColor("#26262E")
    private val glyphLight = Color.parseColor("#2B2B35")
    private val glyphDark = Color.parseColor("#1F1F27")
    private val tickMajor = Color.parseColor("#55555F")
    private val tickMinor = Color.parseColor("#30303A")

    // Warm, bright numeral colours (the brightest things on the ring).
    private val numeralColor = Color.parseColor("#FFF8EC")
    private val dateColor = Color.parseColor("#F1E7D6")
    private val smallNumeralColor = Color.parseColor("#EADFCC")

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

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w / 2f
        val cy = h / 2f
        val rBase = min(w, h) / 2f - 6f * density

        // --- rings ---
        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = 1.6f * density
        ringPaint.color = outerColor
        canvas.drawCircle(cx, cy, rBase * 0.985f, ringPaint)
        ringPaint.strokeWidth = 1.2f * density
        ringPaint.color = innerColor
        canvas.drawCircle(cx, cy, rBase * 0.70f, ringPaint)
        canvas.drawCircle(cx, cy, rBase * 0.57f, ringPaint)

        // --- engraved Aztec-calendar-style glyph blocks ---
        val glyphOuter = rBase * 0.95f
        val glyphInner = rBase * 0.735f
        glyphPaint.style = Paint.Style.FILL
        for (i in 0 until 24) {
            val deg = i * 15f - 90f
            val a = Math.toRadians(deg.toDouble())
            val even = i % 2 == 0
            val half = Math.toRadians(if (even) 3.6 else 4.8)
            val path = Path()
            path.moveTo(
                cx + (glyphOuter * cos(a - half)).toFloat(),
                cy + (glyphOuter * sin(a - half)).toFloat()
            )
            path.lineTo(
                cx + (glyphOuter * cos(a + half)).toFloat(),
                cy + (glyphOuter * sin(a + half)).toFloat()
            )
            path.lineTo(
                cx + (glyphInner * cos(a + half * 0.35)).toFloat(),
                cy + (glyphInner * sin(a + half * 0.35)).toFloat()
            )
            path.lineTo(
                cx + (glyphInner * cos(a - half * 0.35)).toFloat(),
                cy + (glyphInner * sin(a - half * 0.35)).toFloat()
            )
            path.close()
            glyphPaint.color = if (even) glyphLight else glyphDark
            canvas.drawPath(path, glyphPaint)

            // small carved notch on the odd blocks
            if (!even) {
                val notch = Path()
                val rTip = glyphInner * 1.03f
                val rBaseN = glyphInner * 1.10f
                val nh = Math.toRadians(2.0)
                notch.moveTo(
                    cx + (rTip * cos(a)).toFloat(),
                    cy + (rTip * sin(a)).toFloat()
                )
                notch.lineTo(
                    cx + (rBaseN * cos(a - nh)).toFloat(),
                    cy + (rBaseN * sin(a - nh)).toFloat()
                )
                notch.lineTo(
                    cx + (rBaseN * cos(a + nh)).toFloat(),
                    cy + (rBaseN * sin(a + nh)).toFloat()
                )
                notch.close()
                glyphPaint.color = Color.parseColor("#3A3A46")
                canvas.drawPath(notch, glyphPaint)
            }
        }

        // --- 60 minute ticks ---
        ringPaint.style = Paint.Style.STROKE
        for (i in 0 until 60) {
            val a = Math.toRadians((i * 6 - 90).toDouble())
            val major = i % 5 == 0
            val r1 = if (major) rBase * 0.675f else rBase * 0.69f
            val r2 = rBase * 0.72f
            ringPaint.strokeWidth = (if (major) 1.6f else 1.0f) * density
            ringPaint.color = if (major) tickMajor else tickMinor
            canvas.drawLine(
                cx + (r1 * cos(a)).toFloat(),
                cy + (r1 * sin(a)).toFloat(),
                cx + (r2 * cos(a)).toFloat(),
                cy + (r2 * sin(a)).toFloat(),
                ringPaint
            )
        }

        // --- crimson pointer at the top (the one active accent) ---
        ringPaint.style = Paint.Style.FILL
        ringPaint.color = Ui.CRIMSON
        val tri = Path()
        tri.moveTo(cx, cy - rBase * 0.60f)
        tri.lineTo(cx - 5.5f * density, cy - rBase * 0.665f)
        tri.lineTo(cx + 5.5f * density, cy - rBase * 0.665f)
        tri.close()
        canvas.drawPath(tri, ringPaint)

        // --- bright numerals (the brightest things on the ring) ---
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.typeface = Typeface.DEFAULT_BOLD

        textPaint.color = dateColor
        textPaint.textSize = rBase * 0.115f
        canvas.drawText(dateText, cx, cy - rBase * 0.21f, textPaint)

        textPaint.color = numeralColor
        textPaint.textSize = rBase * 0.36f
        canvas.drawText(timeText, cx, cy + rBase * 0.14f, textPaint)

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

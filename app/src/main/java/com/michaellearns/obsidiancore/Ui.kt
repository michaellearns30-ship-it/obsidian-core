package com.michaellearns.obsidiancore

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.TextView

object Ui {
    val BLACK = Color.parseColor("#000000")
    val SLATE = Color.parseColor("#141418")
    val SLATE_LIGHT = Color.parseColor("#1F1F25")
    val STROKE = Color.parseColor("#3A3A44")
    val CRIMSON = Color.parseColor("#9E2A2B")
    val CRIMSON_BRIGHT = Color.parseColor("#C13B3C")
    val NUMERAL = Color.parseColor("#FFF6E6")
    val TEXT = Color.parseColor("#E8E1D4")
    val MUTED = Color.parseColor("#9A9488")
    val DIM = Color.parseColor("#6E6A62")
    val ERROR = Color.parseColor("#E07A7A")
    val OK = Color.parseColor("#B9D4AE")
    val DOT_GREEN = Color.parseColor("#4C9A62")
    val DOT_GRAY = Color.parseColor("#4A4A4E")

    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    fun rounded(context: Context, fill: Int, stroke: Int = 0, radiusDp: Int = 12, strokeDp: Int = 1): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.cornerRadius = dp(context, radiusDp).toFloat()
        d.setColor(fill)
        if (stroke != 0) d.setStroke(dp(context, strokeDp), stroke)
        return d
    }

    fun text(context: Context, value: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView {
        val t = TextView(context)
        t.text = value
        t.setTextSize(sizeSp)
        t.setTextColor(color)
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD)
        return t
    }
}

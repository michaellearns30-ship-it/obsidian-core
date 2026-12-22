package com.michaellearns.obsidiancore.core

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Simple math and unit conversion for the command bar. Pure Kotlin, no Android code.
 * Returns a display string such as "= 4" or "= 6.2137 mi", or null when the text is not math.
 */
object MathEval {

    private data class Unit(val name: String, val group: String, val factor: Double)

    private val units: Map<String, Unit> = buildMap {
        fun add(name: String, group: String, factor: Double, vararg aliases: String) {
            val u = Unit(name, group, factor)
            put(name.lowercase(), u)
            for (a in aliases) put(a.lowercase(), u)
        }
        add("mm", "length", 0.001)
        add("cm", "length", 0.01)
        add("m", "length", 1.0)
        add("km", "length", 1000.0)
        add("in", "length", 0.0254, "inch", "inches")
        add("ft", "length", 0.3048, "foot", "feet")
        add("yd", "length", 0.9144, "yard", "yards")
        add("mi", "length", 1609.344, "mile", "miles")
        add("mg", "mass", 0.000001)
        add("g", "mass", 0.001, "gram", "grams")
        add("kg", "mass", 1.0, "kilo", "kilos")
        add("oz", "mass", 0.028349523125, "ounce", "ounces")
        add("lb", "mass", 0.45359237, "lbs", "pound", "pounds")
        add("b", "data", 1.0, "byte", "bytes")
        add("kb", "data", 1024.0)
        add("mb", "data", 1024.0 * 1024.0)
        add("gb", "data", 1024.0 * 1024.0 * 1024.0)
        add("tb", "data", 1024.0 * 1024.0 * 1024.0 * 1024.0)
        add("s", "time", 1.0, "sec", "secs", "second", "seconds")
        add("min", "time", 60.0, "mins", "minute", "minutes")
        add("h", "time", 3600.0, "hr", "hrs", "hour", "hours")
        add("day", "time", 86400.0, "days")
    }

    private val convertRegex = Regex(
        "^\\s*([-+]?\\d+(?:\\.\\d+)?)\\s*([a-zA-Z°]+)\\s*(?:to|in|as)\\s*([a-zA-Z°]+)\\s*$"
    )

    fun solve(input: String): String? {
        val raw = input.trim().lowercase()
        if (raw.isEmpty()) return null
        val converted = solveConversion(raw)
        if (converted != null) return converted

        // Plain math needs a digit and at least one operator.
        if (raw.none { it.isDigit() }) return null
        if (raw.none { it in "+-*/%^()x×÷" }) return null
        var expr = raw.replace("×", "*").replace("÷", "/").replace(" ", "")
        expr = expr.replace(Regex("(?<=[0-9)])x(?=[0-9(])"), "*")
        if (expr.any { !(it.isDigit() || it in ".+-*/%^()") }) return null
        val value = try {
            Parser(expr).parse()
        } catch (e: Exception) {
            return null
        }
        if (value.isNaN() || value.isInfinite()) return null
        return "= " + fmt(value)
    }

    private fun solveConversion(raw: String): String? {
        val m = convertRegex.matchEntire(raw) ?: return null
        val value = m.groupValues[1].toDoubleOrNull() ?: return null
        val fromKey = m.groupValues[2]
        val toKey = m.groupValues[3]

        val fromTemp = tempKey(fromKey)
        val toTemp = tempKey(toKey)
        if (fromTemp != null || toTemp != null) {
            if (fromTemp == null || toTemp == null) return null
            val celsius = when (fromTemp) {
                "C" -> value
                "F" -> (value - 32.0) * 5.0 / 9.0
                else -> value - 273.15
            }
            val out = when (toTemp) {
                "C" -> celsius
                "F" -> celsius * 9.0 / 5.0 + 32.0
                else -> celsius + 273.15
            }
            val label = when (toTemp) {
                "C" -> "°C"
                "F" -> "°F"
                else -> "K"
            }
            return "= ${fmt(out)} $label"
        }

        val from = units[fromKey] ?: return null
        val to = units[toKey] ?: return null
        if (from.group != to.group) return null
        val out = value * from.factor / to.factor
        return "= ${fmt(out)} ${to.name}"
    }

    private fun tempKey(raw: String): String? = when (raw.lowercase()) {
        "c", "°c", "celsius", "centigrade" -> "C"
        "f", "°f", "fahrenheit" -> "F"
        "k", "kelvin" -> "K"
        else -> null
    }

    fun fmt(value: Double): String {
        if (abs(value) < 1e-12) return "0"
        val rounded = (value * 10000.0).roundToLong() / 10000.0
        if (rounded == rounded.toLong().toDouble() && abs(rounded) < 1e15) {
            return rounded.toLong().toString()
        }
        var s = String.format(java.util.Locale.US, "%.4f", rounded)
        if (s.contains('.')) s = s.trimEnd('0').trimEnd('.')
        return s
    }

    private class Parser(private val s: String) {
        private var i = 0

        fun parse(): Double {
            val v = expr()
            if (i != s.length) throw IllegalArgumentException("trailing input")
            return v
        }

        private fun expr(): Double {
            var v = term()
            while (i < s.length && (s[i] == '+' || s[i] == '-')) {
                val op = s[i++]
                val r = term()
                v = if (op == '+') v + r else v - r
            }
            return v
        }

        private fun term(): Double {
            var v = power()
            while (i < s.length && (s[i] == '*' || s[i] == '/' || s[i] == '%')) {
                val op = s[i++]
                val r = power()
                v = when (op) {
                    '*' -> v * r
                    '/' -> {
                        if (r == 0.0) throw ArithmeticException("divide by zero")
                        v / r
                    }
                    else -> {
                        if (r == 0.0) throw ArithmeticException("mod by zero")
                        v % r
                    }
                }
            }
            return v
        }

        private fun power(): Double {
            val base = unary()
            if (i < s.length && s[i] == '^') {
                i++
                return base.pow(unary())
            }
            return base
        }

        private fun unary(): Double {
            if (i < s.length && (s[i] == '+' || s[i] == '-')) {
                val op = s[i++]
                val v = unary()
                return if (op == '-') -v else v
            }
            return primary()
        }

        private fun primary(): Double {
            if (i < s.length && s[i] == '(') {
                i++
                val v = expr()
                if (i >= s.length || s[i] != ')') throw IllegalArgumentException("missing )")
                i++
                return v
            }
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            if (start == i) throw IllegalArgumentException("number expected")
            return s.substring(start, i).toDouble()
        }
    }
}

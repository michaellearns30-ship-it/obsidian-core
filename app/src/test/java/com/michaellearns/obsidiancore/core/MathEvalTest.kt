package com.michaellearns.obsidiancore.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MathEvalTest {

    @Test
    fun plainArithmetic() {
        assertEquals("= 4", MathEval.solve("2+2"))
        assertEquals("= 14", MathEval.solve("2 + 3 * 4"))
        assertEquals("= 20", MathEval.solve("(2 + 3) * 4"))
        assertEquals("= 2.5", MathEval.solve("5 / 2"))
        assertEquals("= 8", MathEval.solve("2 ^ 3"))
        assertEquals("= -3", MathEval.solve("3 - 6"))
        assertEquals("= 1", MathEval.solve("10 % 3"))
        assertEquals("= 9", MathEval.solve("3x3"))
        assertEquals("= 3.5", MathEval.solve(" 7 \u00f7 2 "))
    }

    @Test
    fun badMathGivesNoResult() {
        assertNull(MathEval.solve(""))
        assertNull(MathEval.solve("chrome"))
        assertNull(MathEval.solve("2 +"))
        assertNull(MathEval.solve("1 / 0"))
        assertNull(MathEval.solve("2 +* 3"))
        assertNull(MathEval.solve("(2 + 3"))
        assertNull(MathEval.solve("42"))
    }

    @Test
    fun lengthConversions() {
        assertEquals("= 6.2137 mi", MathEval.solve("10 km to mi"))
        assertEquals("= 1609.344 m", MathEval.solve("1 mile in m"))
        assertEquals("= 30.48 cm", MathEval.solve("1 ft to cm"))
        assertEquals("= 2.54 cm", MathEval.solve("1 in to cm"))
    }

    @Test
    fun temperatureConversions() {
        assertEquals("= 68 \u00b0F", MathEval.solve("20 c to f"))
        assertEquals("= 0 \u00b0C", MathEval.solve("32 f to c"))
        assertEquals("= 100 \u00b0C", MathEval.solve("212 \u00b0F in celsius"))
        assertEquals("= 273.15 K", MathEval.solve("0 c to k"))
    }

    @Test
    fun massDataAndTimeConversions() {
        assertEquals("= 2.2046 lb", MathEval.solve("1 kg to lb"))
        assertEquals("= 1024 MB", MathEval.solve("1 gb to mb"))
        assertEquals("= 90 min", MathEval.solve("1.5 h to min"))
        assertEquals("= 86400 s", MathEval.solve("1 day to s"))
    }

    @Test
    fun mismatchedUnitsGiveNoResult() {
        assertNull(MathEval.solve("1 km to kg"))
        assertNull(MathEval.solve("10 bananas to apples"))
        assertNull(MathEval.solve("1 km to c"))
    }

    @Test
    fun numberFormatting() {
        assertEquals("0", MathEval.fmt(0.0))
        assertEquals("4", MathEval.fmt(4.00001))
        assertEquals("2.5", MathEval.fmt(2.5))
        assertEquals("0.3333", MathEval.fmt(1.0 / 3.0))
    }
}

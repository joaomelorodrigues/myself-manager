package com.myself.app.ui.theme

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class PickerMathTest {
    private val earliest = LocalDate(1926, 1, 1)
    private val today = LocalDate(2026, 11, 12)

    @Test
    fun dayIsClampedToTheMonth() {
        assertEquals(LocalDate(2023, 2, 28), clampDate(2023, 2, 31, earliest, today))
        assertEquals(LocalDate(2024, 2, 29), clampDate(2024, 2, 30, earliest, today))
        assertEquals(LocalDate(1990, 4, 30), clampDate(1990, 4, 31, earliest, today))
        assertEquals(LocalDate(1990, 1, 31), clampDate(1990, 1, 31, earliest, today))
        assertEquals(LocalDate(1990, 12, 1), clampDate(1990, 13, 0, earliest, today))
    }

    @Test
    fun dateStaysBetweenTheLimits() {
        assertEquals(today, clampDate(2026, 12, 25, earliest, today))
        assertEquals(today, clampDate(2026, 11, 13, earliest, today))
        assertEquals(LocalDate(2026, 11, 12), clampDate(2026, 11, 12, earliest, today))
        assertEquals(earliest, clampDate(1926, 1, 1, earliest, today))
    }

    @Test
    fun monthNamesAreShortAndInPortuguese() {
        assertEquals(12, PT_MONTHS_SHORT.size)
        assertEquals("jan", PT_MONTHS_SHORT.first())
        assertEquals("dez", PT_MONTHS_SHORT.last())
    }

    @Test
    fun rulerMapsValuesToMarksAndBack() {
        assertEquals(341, rulerCount(30f, 200f, 0.5f))
        assertEquals(0, rulerIndex(30f, 30f, 200f, 0.5f))
        assertEquals(89, rulerIndex(74.5f, 30f, 200f, 0.5f))
        assertEquals(340, rulerIndex(500f, 30f, 200f, 0.5f))
        assertEquals(0, rulerIndex(-3f, 30f, 200f, 0.5f))
        assertEquals(74.5f, rulerValue(89, 30f, 0.5f))
        for (i in 0 until rulerCount(30f, 200f, 0.5f)) {
            assertEquals(i, rulerIndex(rulerValue(i, 30f, 0.5f), 30f, 200f, 0.5f))
        }
        assertEquals(74.5f, rulerSnap(74.3f, 30f, 200f, 0.5f))
        assertEquals(74f, rulerSnap(74.2f, 30f, 200f, 0.5f))
        assertEquals(1.2f, rulerSnap(1.23f, 0f, 5f, 0.1f))
    }

    @Test
    fun rulerFindsTheLongAndMediumMarks() {
        assertTrue(rulerOnMultiple(75f, 5f))
        assertFalse(rulerOnMultiple(74.5f, 5f))
        assertTrue(rulerOnMultiple(74f, 1f))
        assertFalse(rulerOnMultiple(74.5f, 1f))
        assertTrue(rulerOnMultiple(rulerValue(90, 30f, 0.5f), 5f))
    }
}

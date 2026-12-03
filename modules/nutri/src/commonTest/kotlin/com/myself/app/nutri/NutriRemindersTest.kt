package com.myself.app.nutri

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/** Times are Lisbon wall-clock times, as the scheduler passes them. */
class NutriRemindersTest {
    @Test
    fun supperReminderIsAtTen() {
        val mondayEvening = LocalDateTime(2026, 11, 9, 21, 0)
        assertEquals(LocalDateTime(2026, 11, 9, 22, 0), nextSupperAt(mondayEvening) { true })
        // Past 22:00 it is tomorrow's.
        val late = LocalDateTime(2026, 11, 9, 22, 15)
        assertEquals(LocalDateTime(2026, 11, 10, 22, 0), nextSupperAt(late) { true })
    }

    @Test
    fun mealNoticeLeadsAndSkipsAClusterAlreadyDue() {
        val now = LocalDateTime(2026, 11, 9, 10, 0)
        val slots = listOf(
            MealSlot(LocalDateTime(2026, 11, 9, 13, 0), "Lunch"),
            MealSlot(LocalDateTime(2026, 11, 9, 13, 8), "Snack"),
            MealSlot(LocalDateTime(2026, 11, 9, 16, 30), "Dinner"),
        )
        val notice = nextMealNotice(slots, now, 15)
        assertEquals("Next meals", notice?.title)
        assertEquals("Lunch at 13:00 · Snack at 13:08", notice?.body)
        assertEquals(12, notice?.at?.hour)
        assertEquals(45, notice?.at?.minute)
        val later = LocalDateTime(2026, 11, 9, 12, 50)
        val next = nextMealNotice(slots, later, 15)
        assertEquals("Dinner at 16:30", next?.title)
    }

    @Test
    fun fastingSummaryOnlyWhenTomorrowWasChosen() {
        val now = LocalDateTime(2026, 11, 9, 18, 0)
        assertNull(nextFastSummary(now, emptyList()))
        val tomorrow = WindowDay(LocalDate(2026, 11, 10), "16:8", LocalTime(12, 0), LocalTime(20, 0))
        val note = nextFastSummary(now, listOf(tomorrow))
        assertEquals(9, note?.at?.day)
        assertEquals(21, note?.at?.hour)
        assertEquals(30, note?.at?.minute)
        assertEquals("16:8 · 12:00–20:00", note?.body)
        val open = nextWindowAlert(now, listOf(tomorrow), closing = false)
        assertEquals("16:8 window opens at 12:00", open?.title)
        assertEquals(10, open?.at?.day)
        assertEquals(11, open?.at?.hour)
        assertEquals(55, open?.at?.minute)
    }
}

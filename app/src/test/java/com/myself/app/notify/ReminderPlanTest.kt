package com.myself.app.notify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import com.myself.app.treino.programById
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderPlanTest {
    @Test
    fun trainingAlarmSkipsRestDays() {
        val plan = programById("corpo-12")
        val start = LocalDate.parse("2026-11-09")
        val tuesdayMorning = ZonedDateTime.of(2026, 11, 10, 9, 0, 0, 0, ZoneId.of("Europe/Lisbon"))
        val next = nextTrainingAlarm(plan, start, tuesdayMorning, 18, 0)!!
        assertEquals(11, next.dayOfMonth)
        assertEquals(18, next.hour)
    }

    @Test
    fun trainingAlarmSkipsADayAlreadyTrained() {
        val plan = programById("corpo-12")
        val start = LocalDate.parse("2026-11-09")
        val mondayMorning = ZonedDateTime.of(2026, 11, 9, 9, 0, 0, 0, ZoneId.of("Europe/Lisbon"))
        assertEquals(9, nextTrainingAlarm(plan, start, mondayMorning, 18, 0)!!.dayOfMonth)
        val trained = setOf(LocalDate.parse("2026-11-09"))
        assertEquals(11, nextTrainingAlarm(plan, start, mondayMorning, 18, 0, trained = trained)!!.dayOfMonth)
    }

    @Test
    fun finishedPlanSchedulesNoTrainingAlarm() {
        val plan = programById("corpo-12")
        val start = LocalDate.parse("2026-11-09")
        val longAfter = ZonedDateTime.of(2027, 6, 1, 9, 0, 0, 0, ZoneId.of("Europe/Lisbon"))
        assertNull(nextTrainingAlarm(plan, start, longAfter, 18, 0))
    }

    @Test
    fun menteReminderMovesToTomorrowWhenDoneToday() {
        val morning = ZonedDateTime.of(2026, 11, 10, 7, 0, 0, 0, ZoneId.of("Europe/Lisbon"))
        assertEquals(10, nextDailyAlarm(morning, 8, 0).dayOfMonth)
        assertEquals(11, nextDailyAlarm(morning, 8, 0, doneToday = true).dayOfMonth)
    }

    @Test
    fun bedtimeIsLaterTodayOrTomorrow() {
        val morning = ZonedDateTime.of(2026, 11, 10, 9, 0, 0, 0, ZoneId.of("Europe/Lisbon"))
        val tonight = nextDailyAlarm(morning, 23, 0)
        assertEquals(10, tonight.dayOfMonth)
        assertEquals(23, tonight.hour)
        val after = ZonedDateTime.of(2026, 11, 10, 23, 30, 0, 0, ZoneId.of("Europe/Lisbon"))
        assertEquals(11, nextDailyAlarm(after, 23, 0).dayOfMonth)
    }

    @Test
    fun mealNoticeLeadsAndSkipsAClusterAlreadyDue() {
        val zone = ZoneId.of("Europe/Lisbon")
        val now = ZonedDateTime.of(2026, 11, 9, 10, 0, 0, 0, zone)
        val slots = listOf(
            MealSlot(LocalDateTime.of(2026, 11, 9, 13, 0), "Almoço"),
            MealSlot(LocalDateTime.of(2026, 11, 9, 13, 8), "Lanche"),
            MealSlot(LocalDateTime.of(2026, 11, 9, 16, 30), "Jantar"),
        )
        val notice = nextMealNotice(slots, now, 15)
        assertEquals("Próximas refeições", notice?.title)
        assertEquals("Almoço às 13:00 · Lanche às 13:08", notice?.body)
        assertEquals(12, notice?.at?.hour)
        assertEquals(45, notice?.at?.minute)
        val later = ZonedDateTime.of(2026, 11, 9, 12, 50, 0, 0, zone)
        val next = nextMealNotice(slots, later, 15)
        assertEquals("Jantar às 16:30", next?.title)
    }

    @Test
    fun fastingSummaryOnlyWhenTomorrowWasChosen() {
        val now = ZonedDateTime.of(2026, 11, 9, 18, 0, 0, 0, ZoneId.of("Europe/Lisbon"))
        assertNull(nextFastSummary(now, emptyList()))
        val tomorrow = WindowDay(LocalDate.of(2026, 11, 10), "16:8", LocalTime.of(12, 0), LocalTime.of(20, 0))
        val note = nextFastSummary(now, listOf(tomorrow))
        assertEquals(9, note?.at?.dayOfMonth)
        assertEquals(21, note?.at?.hour)
        assertEquals(30, note?.at?.minute)
        assertEquals("16:8 · 12:00–20:00", note?.body)
        val open = nextWindowAlert(now, listOf(tomorrow), closing = false)
        assertEquals("Janela 16:8 abre às 12:00", open?.title)
        assertEquals(10, open?.at?.dayOfMonth)
        assertEquals(11, open?.at?.hour)
        assertEquals(55, open?.at?.minute)
    }

    @Test
    fun workoutCopyNamesTheSession() {
        val (title, body) = workoutCopy("Corpo inteiro 12 semanas", "Treino A", afternoon = true)
        assertEquals("Treino daqui a pouco", title)
        assertEquals("Corpo inteiro 12 semanas · Treino A", body)
    }
}

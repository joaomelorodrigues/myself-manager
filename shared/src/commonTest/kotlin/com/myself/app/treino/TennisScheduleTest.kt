package com.myself.app.treino

import com.myself.app.notify.nextTrainingAlarm
import com.myself.app.nutri.gymDayCodes
import com.myself.app.platform.plusDays
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TennisScheduleTest {
    private val start = LocalDate.parse("2026-11-09")
    private val tennis = DEFAULT_TENNIS

    @Test
    fun fullBodySlidesOffWednesdayAndFriday() {
        val corpo = programById("corpo-12")
        assertEquals(listOf(0, 1, -1, 2, -1, 3, -1), adaptPattern(corpo.pattern, tennis.blockedIndices()))
        assertEquals("A", slotOn(corpo, start, start, tennis)!!.dayId)
        assertEquals("B", slotOn(corpo, start, start.plusDays(1), tennis)!!.dayId)
        assertNull(slotOn(corpo, start, start.plusDays(2), tennis))
        assertEquals("C", slotOn(corpo, start, start.plusDays(3), tennis)!!.dayId)
        assertNull(slotOn(corpo, start, start.plusDays(4), tennis))
        assertEquals("Z", slotOn(corpo, start, start.plusDays(5), tennis)!!.dayId)
        assertEquals(setOf("Seg", "Ter", "Qui"), gymDayCodes(corpo, tennis))
    }

    @Test
    fun threeDayPlanKeepsADayBetweenSessions() {
        val strength = programById("forca-5x5")
        assertEquals(listOf(0, -1, -1, 1, -1, 0, -1), adaptPattern(strength.pattern, tennis.blockedIndices()))
        assertEquals(listOf(1, -1, -1, 0, -1, 1, -1), adaptPattern(strength.altPattern!!, tennis.blockedIndices()))
    }

    @Test
    fun untouchedDaysStayWhereTheyWere() {
        val busy = programById("semana-ocupada")
        assertEquals(busy.pattern, adaptPattern(busy.pattern, tennis.blockedIndices()))
        val corpo = programById("corpo-12")
        assertEquals(corpo.pattern, adaptPattern(corpo.pattern, emptySet()))
    }

    @Test
    fun remindersSkipTennisDays() {
        val corpo = programById("corpo-12")
        // Wednesday 11 Nov 2026, 09:00 in Lisbon.
        val wednesday = LocalDateTime(2026, 11, 11, 9, 0)
        val next = nextTrainingAlarm(
            program = corpo,
            start = start,
            now = wednesday,
            hour = 18,
            minute = 0,
            tennis = tennis,
        )!!
        assertEquals(12, next.day)
        assertEquals(18, next.hour)
    }
}

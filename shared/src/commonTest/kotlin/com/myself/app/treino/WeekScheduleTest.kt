package com.myself.app.treino

import com.myself.app.notify.nextTrainingAlarm
import com.myself.app.nutri.gymDayCodes
import com.myself.app.platform.plusDays
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The plan's own weekdays drive training, nutrition gym days, reminders, the week strip and the plan chips. */
class WeekScheduleTest {
    private val start = LocalDate.parse("2026-11-09")

    @Test
    fun fullBodyKeepsItsOwnWeekdays() {
        val corpo = programById("corpo-12")
        assertEquals("A", slotOn(corpo, start, start)!!.dayId)
        assertNull(slotOn(corpo, start, start.plusDays(1)))
        assertEquals("B", slotOn(corpo, start, start.plusDays(2))!!.dayId)
        assertNull(slotOn(corpo, start, start.plusDays(3)))
        assertEquals("C", slotOn(corpo, start, start.plusDays(4))!!.dayId)
        assertEquals("Z", slotOn(corpo, start, start.plusDays(5))!!.dayId)
        assertNull(slotOn(corpo, start, start.plusDays(6)))
        assertEquals(setOf("Seg", "Qua", "Sex"), gymDayCodes(corpo))
    }

    @Test
    fun threeDayPlanAlternatesItsWeeks() {
        val strength = programById("forca-5x5")
        assertEquals(listOf("A", "B", "A"), listOf(0, 2, 4).map { slotOn(strength, start, start.plusDays(it.toLong()))!!.dayId })
        val second = start.plusDays(7)
        assertEquals(listOf("B", "A", "B"), listOf(0, 2, 4).map { slotOn(strength, start, second.plusDays(it.toLong()))!!.dayId })
        assertEquals(second.plusDays(2), dateOf(strength, start, 2, "A"))
    }

    @Test
    fun sessionChipsNameThePlanWeekdays() {
        val corpo = programById("corpo-12")
        assertEquals("Seg", sessionChipLabel(corpo, "A"))
        assertEquals("Qua", sessionChipLabel(corpo, "B"))
        assertEquals("Sex", sessionChipLabel(corpo, "C"))
        assertEquals("Sáb", sessionChipLabel(corpo, "Z"))
        assertEquals("—", sessionChipLabel(corpo, "nada"))
        assertEquals("Seg · Sex", sessionChipLabel(programById("forca-5x5"), "A"))
    }

    @Test
    fun remindersFollowThePlanWeekdays() {
        val corpo = programById("corpo-12")
        // Wednesday 11 Nov 2026, 09:00 in Lisbon: Wednesday is a gym day.
        val wednesday = LocalDateTime(2026, 11, 11, 9, 0)
        val next = nextTrainingAlarm(
            program = corpo,
            start = start,
            now = wednesday,
            hour = 18,
            minute = 0,
        )!!
        assertEquals(11, next.day)
        assertEquals(18, next.hour)
    }

    @Test
    fun weekStripShowsPlannedRestAndToday() {
        val strip = weekStrip(programById("corpo-12"), start, start.plusDays(2), emptyList())
        assertEquals(
            listOf("planeado", "descanso", "hoje", "descanso", "planeado", "planeado", "descanso"),
            strip.map { it.state },
        )
    }
}

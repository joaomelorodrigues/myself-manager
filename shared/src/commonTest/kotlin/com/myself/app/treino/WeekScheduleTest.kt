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
    private val gym = programById(GYM_PLAN_ID)
    private val home = programById(HOME_PLAN_ID)

    @Test
    fun gymPlanKeepsItsOwnWeekdays() {
        assertEquals("GA", slotOn(gym, start, start)!!.dayId)
        assertNull(slotOn(gym, start, start.plusDays(1)))
        assertEquals("GB", slotOn(gym, start, start.plusDays(2))!!.dayId)
        assertNull(slotOn(gym, start, start.plusDays(3)))
        assertEquals("GC", slotOn(gym, start, start.plusDays(4))!!.dayId)
        assertEquals("GZ", slotOn(gym, start, start.plusDays(5))!!.dayId)
        assertNull(slotOn(gym, start, start.plusDays(6)))
        // Saturday's zone 2 is not a gym day for nutrition.
        assertEquals(setOf("Seg", "Qua", "Sex"), gymDayCodes(gym))
        // The old Saturday "Z" of the first plan stays out too.
        assertEquals(setOf("Seg", "Qua", "Sex"), gymDayCodes(programById("corpo-12")))
    }

    @Test
    fun homePlanTrainsOnSaturdayToo() {
        assertEquals(listOf("EA", "EB", "EC", "ED"), listOf(0, 2, 4, 5).map { slotOn(home, start, start.plusDays(it.toLong()))!!.dayId })
        // Intervals and core on Saturday are a real training day.
        assertEquals(setOf("Seg", "Qua", "Sex", "Sáb"), gymDayCodes(home))
        assertEquals(start.plusDays(12), dateOf(home, start, 2, "ED"))
    }

    @Test
    fun sessionChipsNameThePlanWeekdays() {
        assertEquals("Seg", sessionChipLabel(gym, "GA"))
        assertEquals("Qua", sessionChipLabel(gym, "GB"))
        assertEquals("Sex", sessionChipLabel(gym, "GC"))
        assertEquals("Sáb", sessionChipLabel(gym, "GZ"))
        assertEquals("—", sessionChipLabel(gym, "nada"))
        assertEquals("Sáb", sessionChipLabel(home, "ED"))
    }

    @Test
    fun remindersFollowThePlanWeekdays() {
        // Wednesday 11 Nov 2026, 09:00 in Lisbon: Wednesday is a gym day.
        val wednesday = LocalDateTime(2026, 11, 11, 9, 0)
        val next = nextTrainingAlarm(program = gym, start = start, now = wednesday, hour = 18, minute = 0)!!
        assertEquals(11, next.day)
        assertEquals(18, next.hour)
        // Thursday: the next one is Friday.
        val thursday = LocalDateTime(2026, 11, 12, 9, 0)
        assertEquals(13, nextTrainingAlarm(program = home, start = start, now = thursday, hour = 18, minute = 0)!!.day)
    }

    @Test
    fun weekStripShowsPlannedRestAndToday() {
        val strip = weekStrip(gym, start, start.plusDays(2), emptyList())
        assertEquals(
            listOf("planeado", "descanso", "hoje", "descanso", "planeado", "planeado", "descanso"),
            strip.map { it.state },
        )
    }

    @Test
    fun weekStripCountsAWorkoutOfTheReplacedPlan() {
        // Monday's workout was saved with the first plan (day "A"); the new plan calls Monday "GA".
        val monday = TreinoSession(date = "2026-11-09", week = 1, day = "A", finishedAt = "2026-11-09T19:00:00+00:00")
        val strip = weekStrip(gym, start, start.plusDays(2), listOf(monday))
        assertEquals("feito", strip[0].state)
        assertEquals("hoje", strip[2].state)
    }
}

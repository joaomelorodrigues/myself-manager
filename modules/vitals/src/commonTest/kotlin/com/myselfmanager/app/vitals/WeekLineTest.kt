package com.myselfmanager.app.vitals

import com.myselfmanager.app.platform.minusDays
import com.myselfmanager.app.ui.UiState
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WeekLineTest {
    private val date = LocalDate.parse("2026-11-09")
    private val later = LocalDate.parse("2026-12-01")

    /** Days up to [date], the last value being its own; null is a day without one. */
    private fun <T> days(vararg values: T?, day: (VitalsDay, T) -> VitalsDay): List<VitalsDay> =
        values.mapIndexed { index, value ->
            val empty = VitalsDay.empty(date.minusDays((values.lastIndex - index).toLong()))
            if (value == null) empty else day(empty, value)
        }

    private fun heart(vararg bpm: Int?) = days(*bpm) { day, value -> day.copy(heart = HeartView(restingBpm = value)) }

    private fun steps(vararg steps: Long?) = days(*steps) { day, value -> day.copy(activity = ActivityView(steps = value)) }

    @Test
    fun comparesWithTheDaysBefore() {
        assertEquals("2 below your week", weekLine(VitalsTopic.HEART, heart(56, 55, 57, 54), date, later))
        assertEquals("about the same as your week", weekLine(VitalsTopic.HEART, heart(56, 55, 57, 56), date, later))
        // The 99 is 8 days before: not of the week.
        assertEquals("4 above your week", weekLine(VitalsTopic.HEART, heart(99, 50, 50, 50, 50, 50, 50, 50, 54), date, later))
        val slept = days(7.0, 7.0, 7.0, 6.5) { day, value -> day.copy(sleep = SleepView(hours = value)) }
        assertEquals("30 min below your week", weekLine(VitalsTopic.SLEEP, slept, date, later))
    }

    @Test
    fun saysNothingWithTooLittle() {
        assertNull(weekLine(VitalsTopic.HEART, heart(56, null, 57, 54), date, later))
        assertNull(weekLine(VitalsTopic.HEART, heart(56, 55, 57, null), date, later))
    }

    @Test
    fun aDayStillGoingIsNotBelow() {
        val walked = steps(8000, 8000, 8000, 1000)
        assertNull(weekLine(VitalsTopic.ACTIVITY, walked, date, today = date))
        assertEquals("7,000 below your week", weekLine(VitalsTopic.ACTIVITY, walked, date, later))
        assertEquals("1,000 above your week", weekLine(VitalsTopic.ACTIVITY, steps(8000, 8000, 8000, 9000), date, today = date))
    }
}

class HealthStepTest {
    private val ready = UiState(healthAvailable = true, dataGranted = true, grantedCount = 20, requiredCount = 20, historyGranted = true, historyFeatureAvailable = true)

    @Test
    fun oneStepAtATime() {
        assertNull(ready.nextStep())
        assertNull(UiState().nextStep())
        assertEquals(HealthStep.ACCESS, ready.copy(dataGranted = false, grantedCount = 0, historyGranted = false).nextStep())
        assertEquals(HealthStep.ACCESS, ready.copy(grantedCount = 18, historyGranted = false).nextStep())
        assertEquals(HealthStep.HISTORY, ready.copy(grantedCount = 19, historyGranted = false).nextStep())
        // Nothing to do about a Health Connect without past data.
        assertNull(ready.copy(grantedCount = 19, historyGranted = false, historyFeatureAvailable = false).nextStep())
    }
}

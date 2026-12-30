package com.myselfmanager.app.notify

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDateTime

/** Times are Lisbon wall-clock times, as the scheduler passes them. */
class ReminderPlanTest {
    @Test
    fun mindReminderMovesToTomorrowWhenDoneToday() {
        val morning = LocalDateTime(2026, 11, 10, 7, 0)
        assertEquals(10, nextDailyAlarm(morning, 8, 0).day)
        assertEquals(11, nextDailyAlarm(morning, 8, 0, doneToday = true).day)
    }

    @Test
    fun bedtimeIsLaterTodayOrTomorrow() {
        val morning = LocalDateTime(2026, 11, 10, 9, 0)
        val tonight = nextDailyAlarm(morning, 23, 0)
        assertEquals(10, tonight.day)
        assertEquals(23, tonight.hour)
        val after = LocalDateTime(2026, 11, 10, 23, 30)
        assertEquals(11, nextDailyAlarm(after, 23, 0).day)
    }
}

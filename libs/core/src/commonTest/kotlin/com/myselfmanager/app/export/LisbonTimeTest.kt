package com.myselfmanager.app.export

import com.myselfmanager.app.platform.isBefore
import com.myselfmanager.app.platform.minusDays
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class LisbonTimeTest {
    @Test
    fun summerDayIsUtcPlusOneAndWinterTransitionIsTwentyFiveHours() {
        val summer = LisbonTime.dayRange(LocalDate.parse("2026-10-21"))
        assertEquals(24.hours, summer.second - summer.first)
        assertEquals("2026-10-21T00:00:00+01:00", LisbonTime.format(summer.first))

        val lateUtc = Instant.parse("2026-10-20T23:30:00Z")
        assertEquals("2026-10-21T00:30:00+01:00", LisbonTime.format(lateUtc))
        assertFalse(lateUtc.isBefore(summer.first))
        assertTrue(lateUtc.isBefore(summer.second))

        val fallBack = LisbonTime.dayRange(LocalDate.parse("2026-10-25"))
        assertEquals(25.hours, fallBack.second - fallBack.first)

        val springForward = LisbonTime.dayRange(LocalDate.parse("2026-03-29"))
        assertEquals(23.hours, springForward.second - springForward.first)

        val winter = LisbonTime.dayRange(LocalDate.parse("2026-01-15"))
        assertEquals("2026-01-15T00:00:00+00:00", LisbonTime.format(winter.first))
        assertEquals("2026-01-16T00:00:00+00:00", LisbonTime.format(winter.second))
        assertFalse(LisbonTime.format(winter.first).endsWith("Z"))
    }

    @Test
    fun delayUntilNextSixIsInTheFutureAndUnderADay() {
        val now = Instant.parse("2026-10-21T04:50:00Z") // 05:50 in Lisbon
        val delay = LisbonTime.delayUntil(hour = 6, now = now)
        assertEquals(10.minutes, delay)

        val after = Instant.parse("2026-10-21T06:30:00Z") // 07:30 in Lisbon
        val next = LisbonTime.delayUntil(hour = 6, now = after)
        assertEquals(22.hours + 30.minutes, next)
    }

    @Test
    fun scheduledRunIncludesTodayYesterdayAndPendingWhileBackfillAddsTheWindow() {
        val today = LocalDate.parse("2026-10-21")
        val pending = setOf(LocalDate.parse("2026-10-01"), today)
        assertEquals(
            listOf(
                LocalDate.parse("2026-10-01"),
                LocalDate.parse("2026-10-20"),
                LocalDate.parse("2026-10-21"),
            ),
            datesForRun(today, pending, backfillDays = null),
        )
        val backfill = datesForRun(today, pending, backfillDays = 7)
        assertEquals(8, backfill.size)
        assertEquals(LocalDate.parse("2026-10-01"), backfill.first())
        assertEquals(today, backfill.last())
        assertTrue(backfill.contains(today.minusDays(6)))
    }
}

package com.myselfmanager.app.workout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class SessionStatsTest {
    @Test
    fun volumePrsAndCalendar() {
        val first = session("2026-11-09", "A", "0043", "Barbell squat", 40.0, 8)
        val second = session("2026-11-16", "A", "0043", "Barbell squat", 45.0, 8)
        assertEquals(320.0, sessionVolume(first), 0.01)
        // The first time has nothing to beat.
        assertTrue(personalRecords(first, emptyList()).isEmpty())
        assertEquals(listOf("Barbell squat · 45 kg"), personalRecords(second, listOf(first)))
        assertTrue(personalRecords(second.copy(), listOf(second)).isEmpty() || personalRecords(
            session("2026-11-23", "A", "0043", "Barbell squat", 45.0, 8),
            listOf(second),
        ).isEmpty())
        assertEquals(listOf(LocalDate.parse("2026-11-09")), trainedCalendar(listOf(first.copy(finishedAt = "x"))))
        assertEquals(12, weeklyVolume(listOf(first.copy(finishedAt = "x"))).size)
        assertEquals(320.0, weeklyVolume(listOf(first.copy(finishedAt = "x")))[0].second, 0.01)
        assertEquals(2, currentStreak(listOf(first, second), LocalDate.parse("2026-11-16")))
    }

    @Test
    fun theBiggestGainComesFirst() {
        val squat = session("2026-11-09", "A", "0043", "Barbell squat", 100.0, 8)
        val curl = session("2026-11-09", "A", "0294", "Curl", 10.0, 8)
        val now = squat.copy(
            exercises = session("", "A", "0043", "Barbell squat", 105.0, 8).exercises +
                session("", "A", "0294", "Curl", 12.0, 8).exercises,
        )
        assertEquals(listOf("Curl · 12 kg", "Barbell squat · 105 kg"), personalRecords(now, listOf(squat, curl)))
    }

    private fun session(date: String, day: String, id: String, name: String, kg: Double, reps: Int) = WorkoutSession(
        date = date,
        week = 1,
        day = day,
        finishedAt = "2026-11-09T20:00:00+00:00",
        exercises = listOf(
            LoggedExercise(
                id = id,
                name = name,
                datasetName = "barbell full squat",
                sets = listOf(LoggedSet(kg, reps, true)),
            ),
        ),
    )
}

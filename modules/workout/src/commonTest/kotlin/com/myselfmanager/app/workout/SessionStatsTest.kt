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
        assertEquals(listOf("Barbell squat · 40 kg"), personalRecords(first, emptyList()))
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

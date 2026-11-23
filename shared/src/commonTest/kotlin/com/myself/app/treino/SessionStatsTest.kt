package com.myself.app.treino

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class SessionStatsTest {
    @Test
    fun volumePrsAndCalendar() {
        val first = session("2026-11-09", "A", "0043", "Agachamento com barra", 40.0, 8)
        val second = session("2026-11-16", "A", "0043", "Agachamento com barra", 45.0, 8)
        assertEquals(320.0, sessionVolume(first), 0.01)
        assertEquals(listOf("Agachamento com barra · 40 kg"), personalRecords(first, emptyList()))
        assertEquals(listOf("Agachamento com barra · 45 kg"), personalRecords(second, listOf(first)))
        assertTrue(personalRecords(second.copy(), listOf(second)).isEmpty() || personalRecords(
            session("2026-11-23", "A", "0043", "Agachamento com barra", 45.0, 8),
            listOf(second),
        ).isEmpty())
        val cells = trainedCalendar(listOf(first.copy(finishedAt = "x")))
        assertEquals(listOf(LocalDate.parse("2026-11-09")), cells.map { it.date })
        assertEquals(DayMark.DONE, cells.single().mark)
        assertEquals(12, weeklyVolume(listOf(first.copy(finishedAt = "x"))).size)
        assertEquals(320.0, weeklyVolume(listOf(first.copy(finishedAt = "x")))[0].second, 0.01)
        // Nothing is planned: an empty week is only today.
        assertEquals(
            listOf("sem treino", "hoje", "sem treino", "sem treino", "sem treino", "sem treino", "sem treino"),
            weekStrip(LocalDate.parse("2026-11-03"), emptyList(), hasPlan = true).map { it.state },
        )
        assertEquals(2, currentStreak(listOf(first, second), LocalDate.parse("2026-11-16")))
    }

    @Test
    fun plainMessagesHideNasCodes() {
        val text = mensagemSimples(
            "Synology upload failed (error 401). DSM response: {\"error\":{\"code\":401}}",
        )
        assertTrue(!text.contains("401"))
        assertTrue(!text.contains("DSM"))
        assertEquals(
            "O NAS não está acessível. Os dados ficam no telemóvel.",
            mensagemSimples("Could not reach the NAS. It is only available on home Wi-Fi or while OpenVPN is connected."),
        )
    }

    private fun session(date: String, day: String, id: String, name: String, kg: Double, reps: Int) = TreinoSession(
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

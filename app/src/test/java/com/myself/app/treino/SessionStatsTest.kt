package com.myself.app.treino

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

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
        val cells = planCalendar(programById("corpo-12"), LocalDate.parse("2026-11-09"), LocalDate.parse("2026-11-09"), listOf(first.copy(finishedAt = "x")))
        val monday = cells.first { it.week == 1 && it.dayId == "A" }
        assertEquals(DayMark.DONE, monday.mark)
        val wednesday = cells.first { it.week == 1 && it.dayId == "B" }
        assertEquals(DayMark.AHEAD, wednesday.mark)
        assertEquals(12, weeklyVolume(listOf(first.copy(finishedAt = "x"))).size)
        assertEquals(320.0, weeklyVolume(listOf(first.copy(finishedAt = "x")))[0].second, 0.01)
        val beforeStart = weekStrip(
            programById("corpo-12"),
            LocalDate.parse("2026-11-09"),
            LocalDate.parse("2026-11-03"),
            emptyList(),
        )
        assertEquals(
            listOf("planeado", "descanso", "planeado", "descanso", "planeado", "planeado", "descanso"),
            beforeStart.map { it.state },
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

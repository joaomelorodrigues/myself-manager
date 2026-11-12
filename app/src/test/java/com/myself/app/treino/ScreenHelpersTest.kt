package com.myself.app.treino

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenHelpersTest {
    @Test
    fun syncStatusMessagesAreTranslated() {
        assertEquals("Nada novo para enviar.", mensagemSimples("Nothing to upload."))
        assertEquals("Sincronização concluída.", mensagemSimples("Sync finished."))
        assertEquals("Definições do NAS guardadas.", mensagemSimples("Definições do NAS guardadas."))
        assertEquals(
            "O endereço do NAS tem de começar por http:// ou https://.",
            mensagemSimples("NAS URL must start with http:// or https://."),
        )
        assertEquals("O endereço do NAS não é válido.", mensagemSimples("NAS URL needs a host."))
        assertEquals("A pasta do NAS não é válida. Confirma em Definições.", mensagemSimples("Base folder is invalid"))
    }

    @Test
    fun bestLiftsKeepsTheHeaviestDoneSetPerExercise() {
        val old = session("2026-11-02", "Agachamento", LoggedSet(60.0, 5, true), LoggedSet(80.0, 5, false))
        val recent = session("2026-11-09", "Agachamento", LoggedSet(70.0, 5, true))
        val bodyweight = session("2026-11-09", "Prancha", LoggedSet(null, 30, true))
        val lifts = bestLifts(listOf(old, recent, bodyweight))
        assertEquals(listOf("Agachamento" to 70.0), lifts)
    }

    @Test
    fun bestLiftsIsEmptyWithoutHistory() {
        assertTrue(bestLifts(emptyList()).isEmpty())
    }

    private fun session(date: String, name: String, vararg sets: LoggedSet) = TreinoSession(
        date = date,
        week = 1,
        day = "A",
        finishedAt = "${date}T20:00:00+00:00",
        exercises = listOf(LoggedExercise(id = name, name = name, datasetName = name, sets = sets.toList())),
    )
}

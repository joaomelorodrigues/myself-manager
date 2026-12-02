package com.myself.app.migration

/*
 * Portuguese texts the workout code wrote before December 2026, when the app was in Portuguese.
 * They are kept only so that what older versions saved still reads: your plan's name in
 * workout-plans.json, and the sync messages in the sync log and the last error.
 */

/** The name older versions gave your plan in workout-plans.json (Portuguese, before December 2026). */
private const val OLD_PLAN_NAME = "O meu plano"

/** Your plan's name as the app writes it now: the old Portuguese default becomes [current]. */
fun englishPlanName(name: String, current: String): String = if (name.trim() == OLD_PLAN_NAME) current else name

/**
 * Pieces of the Portuguese sync messages older versions saved in the sync log and as the last
 * error (before December 2026), grouped by what they mean, so `simpleMessage` reads them like
 * the English ones. Matched ignoring case.
 */
object LegacySyncWords {
    val unreachable = listOf("não está acessível")
    val revoked = listOf("já não reconhece")
    val oneTimeCode = listOf("autenticador")
    val password = listOf("palavra-passe")
    val permission = listOf("permissão")
    val notInstalled = listOf("não está instalado")
    val notSetUp = listOf("Falta configurar")
    val logCleared = listOf("limpo")
    val connected = listOf("Ligação ao NAS")
    val finished = listOf("concluída", "Treinos enviados")
    val queued = listOf("fila")

    /** The app's own progress lines, shown as they are: "Ligado. …", "Definições do NAS guardadas.", "A falar com o NAS…". */
    fun isProgressLine(text: String): Boolean =
        text.contains("Ligado.") || text.contains("Definições do NAS") || text.startsWith("A falar") || text.startsWith("A entrar")

    /** A Portuguese line (an accented letter, or starting with the article "O " or "A "): the app's own words, shown as they are. */
    fun isPortuguese(text: String): Boolean =
        text.any { it.isLetter() && it.code > 127 } || text.startsWith("O ") || text.startsWith("A ")
}

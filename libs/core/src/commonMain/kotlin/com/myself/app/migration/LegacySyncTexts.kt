package com.myself.app.migration

/**
 * Sync messages the app saved in Portuguese before December 2026, and the English it writes now.
 *
 * Only the iOS app wrote these (Apple Health missing, the iPhone locked, no access to Apple
 * Health). They sit in the sync log and the last error on the phone, alone or inside a longer
 * line, so the store reads them back in English. Every other sync message was already English.
 */
object LegacySyncTexts {
    private val ENGLISH = mapOf(
        "O Apple Health não está disponível neste aparelho." to
            "Apple Health is not available on this device.",
        "O Apple Health só pode ser lido com o iPhone desbloqueado. Não foi enviado nada; tenta outra vez depois de desbloquear." to
            "Apple Health can only be read while the iPhone is unlocked. Nothing was sent; try again after unlocking.",
        "Falta dar acesso ao Apple Health. Em Saúde → Partilha → Apps → Myself, ativa os dados e sincroniza outra vez." to
            "Apple Health access is missing. In Health → Sharing → Apps → Myself, turn on the data and sync again.",
    )

    /** [message] with each old Portuguese message in English; anything else stays as it is. */
    fun inEnglish(message: String): String =
        ENGLISH.entries.fold(message) { text, (old, new) -> text.replace(old, new) }
}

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

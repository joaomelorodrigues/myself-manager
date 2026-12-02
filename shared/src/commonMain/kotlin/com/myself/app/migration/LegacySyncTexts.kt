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

package com.myself.app.sync

import com.myself.app.treino.mensagemSimples

/**
 * A NAS problem the person has to act on (code, password, folder, address), in plain words.
 * Null when there is no NAS, nothing is wrong, or the NAS is only out of reach for now:
 * that one retries by itself and the data waits on the phone, so it is not worth a warning.
 */
fun nasAlert(configured: Boolean, lastError: String?, otpNeeded: Boolean): String? {
    if (!configured) return null
    if (otpNeeded) return mensagemSimples("Synology needs a one-time code.")
    if (lastError.isNullOrBlank()) return null
    val plain = mensagemSimples(lastError)
    val passing = listOf(
        "não está acessível",
        "Sincronização concluída",
        "Nada novo para enviar",
        "dias sem dados",
        "Ligação ao NAS confirmada",
        "Fica na fila",
    )
    return plain.takeUnless { text -> passing.any { text.contains(it, ignoreCase = true) } }
}

/** Notify once per new problem: a background run that fails the same way again stays quiet. */
fun shouldNotifyNas(before: String?, after: String?): Boolean = after != null && after != before

package com.myselfmanager.app.migration

/*
 * Mind texts that the app saved in Portuguese until December 2026.
 *
 * Every Mind attempt in mind/history.json keeps a one-line "detail", such as
 * "N 2 · 80 % · 12/16 certas" or "1 240 pontos · série 6 · nível 7". New attempts are written in
 * English; the older lines are put into English when they are shown. No other file knows the
 * Portuguese forms. Once no history or backup holds them any more, this file can go.
 */

/**
 * The Portuguese words and phrases of an attempt's detail before December 2026, and their English
 * forms now. Applied in order and only as whole words, so longer phrases come first.
 */
private val LEGACY_DETAIL_PHRASES = listOf(
    "1 distrações notadas" to "1 distraction noticed",
    "distrações notadas" to "distractions noticed",
    "sem rondas certas" to "no rounds right",
    "rondas certas" to "rounds right",
    "certas num minuto" to "right in a minute",
    "certas" to "right",
    "certos" to "right",
    "Erros no vermelho" to "Red taps",
    "falhas no verde" to "missed greens",
    "efeito sem dados" to "effect: no data",
    "efeito" to "effect",
    "custo sem dados" to "cost: no data",
    "custo" to "cost",
    "Custo" to "Cost",
    "limiar" to "threshold",
    "por ordem" to "in order",
    "d' aproximado" to "approx. d'",
    "erros" to "errors",
    "erro" to "error",
    "ritmo por estabilizar" to "not steady yet",
    "alvos" to "targets",
    "1 letras" to "1 letter",
    "letras" to "letters",
    "contas abaixo de" to "sums below",
    "1 regras" to "1 rule",
    "regras" to "rules",
    "bola na faixa" to "ball in lane",
    "toques a mais" to "extra taps",
    "toque a mais" to "extra tap",
    "no jogo" to "in the game",
    "1 notas" to "1 note",
    "notas" to "notes",
    "nota" to "note",
    "1 ideias" to "1 idea",
    "ideias" to "ideas",
    "ideia" to "idea",
    "Humor" to "Mood",
    "Texto apagado" to "Text deleted",
    "Guardado neste telemóvel" to "Saved on this phone",
    "Sem palácio hoje" to "No palace today",
    "Sem cartões hoje" to "No cards today",
    "Não começou" to "Not started",
    "pontos" to "points",
    "ponto" to "point",
    "série" to "streak",
    "nível" to "level",
)

/** "12,3 s" → "12.3 s": one decimal after a comma. "1,240" (thousands in English) has three digits and is left alone. */
private val DECIMAL_COMMA = Regex("(\\d),(\\d)(\\D|$)")

/** "80 %" → "80%". */
private val PERCENT_SPACE = Regex("(\\d) %")

/** "1 240" with a narrow no-break space → "1,240". */
private val GROUP_SPACE = Regex("(\\d) (\\d)")

/**
 * An attempt's detail in English. Lines saved in Portuguese before December 2026 are translated;
 * English lines come back unchanged.
 */
fun englishMindDetail(detail: String): String {
    var text = detail
    LEGACY_DETAIL_PHRASES.forEach { (old, new) -> text = text.replaceWhole(old, new) }
    text = text.replace(DECIMAL_COMMA) { "${it.groupValues[1]}.${it.groupValues[2]}${it.groupValues[3]}" }
    text = text.replace(PERCENT_SPACE) { "${it.groupValues[1]}%" }
    text = text.replace(GROUP_SPACE) { "${it.groupValues[1]},${it.groupValues[2]}" }
    return text
}

/** Replaces [old] only where it stands on its own: no letter or digit right before or after it. */
private fun String.replaceWhole(old: String, new: String): String {
    val out = StringBuilder()
    var from = 0
    while (true) {
        val at = indexOf(old, from)
        if (at < 0) break
        val end = at + old.length
        val clearBefore = at == 0 || !this[at - 1].isLetterOrDigit()
        val clearAfter = end == length || !this[end].isLetterOrDigit()
        out.append(substring(from, at)).append(if (clearBefore && clearAfter) new else old)
        from = end
    }
    return out.append(substring(from)).toString()
}

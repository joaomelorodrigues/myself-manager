package com.myself.app.ui

import com.myself.app.platform.localTimeNow
import com.myself.app.platform.monthValue
import com.myself.app.platform.value
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

private val WEEKDAYS = listOf("segunda", "terça", "quarta", "quinta", "sexta", "sábado", "domingo")
private val MONTHS = listOf(
    "janeiro", "fevereiro", "março", "abril", "maio", "junho",
    "julho", "agosto", "setembro", "outubro", "novembro", "dezembro",
)

fun ptWeekday(date: LocalDate): String =
    listOf("Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo")[date.dayOfWeek.value - 1]

fun ptLongDate(date: LocalDate): String {
    val weekday = WEEKDAYS[date.dayOfWeek.value - 1]
    return "$weekday, ${date.day} de ${MONTHS[date.monthValue - 1]}"
}

fun ptShortDate(date: LocalDate): String {
    val months = listOf("jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez")
    return "${date.day} ${months[date.monthValue - 1]} ${date.year}"
}

fun ptMonthTitle(date: LocalDate): String {
    val month = MONTHS[date.monthValue - 1].replaceFirstChar { it.uppercase() }
    return "$month ${date.year}"
}

fun greetingNow(time: LocalTime = localTimeNow()): String = when (time.hour) {
    in 5..11 -> "Bom dia"
    in 12..19 -> "Boa tarde"
    else -> "Boa noite"
}

/** "Boa tarde, João": the greeting plus the first name from the profile, when there is one. */
fun greetingFor(name: String, time: LocalTime = localTimeNow()): String {
    val first = name.trim().substringBefore(' ')
    val greeting = greetingNow(time)
    return if (first.isEmpty()) greeting else "$greeting, $first"
}

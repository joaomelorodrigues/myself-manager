package com.myselfmanager.app.ui

import com.myselfmanager.app.platform.localTimeNow
import com.myselfmanager.app.platform.monthValue
import com.myselfmanager.app.platform.value
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

private val WEEKDAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private val MONTHS = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December",
)

/** "Tuesday". */
fun weekdayName(date: LocalDate): String = WEEKDAYS[date.dayOfWeek.value - 1]

/** "Tuesday, 2 December". */
fun longDate(date: LocalDate): String = "${weekdayName(date)}, ${date.day} ${MONTHS[date.monthValue - 1]}"

/** "2 Dec 2026". */
fun shortDate(date: LocalDate): String = "${date.day} ${MONTHS[date.monthValue - 1].take(3)} ${date.year}"

/** "December 2026". */
fun monthTitle(date: LocalDate): String = "${MONTHS[date.monthValue - 1]} ${date.year}"

fun greetingNow(time: LocalTime = localTimeNow()): String = when (time.hour) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    else -> "Good evening"
}

/** "Good afternoon, Ana": the greeting plus the first name from the profile, when there is one. */
fun greetingFor(name: String, time: LocalTime = localTimeNow()): String {
    val first = name.trim().substringBefore(' ')
    val greeting = greetingNow(time)
    return if (first.isEmpty()) greeting else "$greeting, $first"
}

package com.myself.app.network

import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** Someone it's time to talk to again. */
data class FollowUp(val personId: String, val name: String, val daysSince: Int)

/** Days without contact after which someone shows up as a follow-up. */
const val FOLLOW_UP_AFTER_DAYS = 30

/**
 * Everyone whose last contact was [afterDays] or more days before [today], longest first.
 * People without a last-contact date are left out (e.g. just imported from the contacts).
 */
fun followUps(people: List<Person>, today: LocalDate, afterDays: Int = FOLLOW_UP_AFTER_DAYS): List<FollowUp> =
    people.mapNotNull { person ->
        contactDate(person.lastContact)?.let { date -> FollowUp(person.id, person.name.trim(), date.daysUntil(today)) }
    }
        .filter { it.daysSince >= afterDays }
        .sortedWith(compareByDescending<FollowUp> { it.daysSince }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })

/** "há 45 dias", "há 3 meses", "há 1 ano". */
fun sinceLabel(days: Int): String = when {
    days < 60 -> "há $days dias"
    days < 365 -> "há ${days / 30} meses"
    days < 730 -> "há 1 ano"
    else -> "há ${days / 365} anos"
}

package com.myselfmanager.app.network

import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import com.myselfmanager.app.platform.isoDateOrNull
import com.myselfmanager.app.ui.shortDate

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
        isoDateOrNull(person.lastContact)?.let { date -> FollowUp(person.id, person.name.trim(), date.daysUntil(today)) }
    }
        .filter { it.daysSince >= afterDays }
        .sortedWith(compareByDescending<FollowUp> { it.daysSince }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })

/** Those to get back in touch with, the longest silence first, and everyone else by name. */
fun splitDue(people: List<Person>, today: LocalDate): Pair<List<Person>, List<Person>> {
    val byId = people.associateBy { it.id }
    val due = followUps(people, today).mapNotNull { byId[it.personId] }
    return due to sortPeople(people - due.toSet())
}

/** "today", "5 days ago", "3 weeks ago", "3 months ago", "1 year ago". */
fun sinceLabel(days: Int): String = when {
    days == 0 -> "today"
    days == 1 -> "yesterday"
    days < 14 -> "$days days ago"
    days < 60 -> "${days / 7} weeks ago"
    days < 365 -> "${days / 30} months ago"
    days < 730 -> "1 year ago"
    else -> "${days / 365} years ago"
}

/** How long ago [date] was, on its own: "3 weeks ago", "Yesterday"; a day still to come as a date. */
fun contactLabel(date: LocalDate, today: LocalDate): String =
    if (date > today) shortDate(date) else sinceLabel(date.daysUntil(today)).replaceFirstChar { it.uppercase() }

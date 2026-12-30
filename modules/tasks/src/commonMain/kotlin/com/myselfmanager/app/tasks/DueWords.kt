package com.myselfmanager.app.tasks

import com.myselfmanager.app.platform.plusDays
import com.myselfmanager.app.platform.plusWeeks
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month

/** A due day read from the last words of a task: "Buy paint tomorrow" is "Buy paint", due tomorrow. */
data class DueWords(
    /** What is left as the task's name. */
    val name: String,
    val due: LocalDate,
    /** The words that said the day. */
    val words: String,
)

private const val WEEKDAY = "monday|tuesday|wednesday|thursday|friday|saturday|sunday"

private val DUE_AT_END = Regex(
    """(.*?\S)\s+(((?:on|by)\s+)?(?:(today|tomorrow)|(next\s+week|$WEEKDAY)|in\s+(\d{1,3})\s+(day|week)s?|(\d{1,2})(?:st|nd|rd|th)?\s+([a-z]{3,9})(?:\s+(\d{4}))?))\s*""",
    RegexOption.IGNORE_CASE,
)

/** A name never ends in one of these: "Shop before friday" or "Meet Ana next monday" say something else. */
private val LEFT_HANGING = setOf(
    "a", "an", "the", "and", "or", "to", "of", "for", "from", "at", "in", "on", "by", "due", "with", "about", "between",
    "before", "after", "until", "till", "since", "than", "this", "next", "last", "every", "each", "not",
)

/**
 * The day the last words of [text] say, in English: "today", "tomorrow", a weekday (the next one,
 * never today), "next week" (in seven days), "in 3 days", "in 2 weeks", "5 Jan", "5 January 2027".
 * Null when there is none, or when the words may well be the name itself ("Read Monday").
 */
fun dueWords(text: String, today: LocalDate): DueWords? {
    val match = DUE_AT_END.matchEntire(text) ?: return null
    val (before, words, link, near, week, count, unit, day, month, year) = match.destructured
    val name = before.trim().trimEnd(',').trimEnd()
    val left = name.split(' ')
    if (left.last().lowercase() in LEFT_HANGING || left.last().none { it.isLetterOrDigit() }) return null
    // One word and a weekday or "on"/"by" may be a title or a phrase: "Read Monday", "Drop by tomorrow".
    if (left.size < 2 && (week.isNotEmpty() || link.isNotEmpty())) return null
    val due = when {
        near.isNotEmpty() -> if (near.equals("today", ignoreCase = true)) today else today.plusDays(1)
        week.startsWith("next", ignoreCase = true) -> today.plusWeeks(1)
        week.isNotEmpty() -> {
            val weekday = DayOfWeek.entries.first { it.name.equals(week, ignoreCase = true) }
            today.plusDays((weekday.ordinal - today.dayOfWeek.ordinal + 6).mod(7) + 1)
        }
        count.isNotEmpty() -> if (unit.equals("day", ignoreCase = true)) today.plusDays(count.toInt()) else today.plusWeeks(count.toInt())
        else -> dayOfMonth(day.toInt(), month, year.toIntOrNull(), today)
    } ?: return null
    return DueWords(name, due, words)
}

/** "5 Jan": this year's, or the next one to come. Null for a day that is not in the calendar, or is past. */
private fun dayOfMonth(day: Int, name: String, year: Int?, today: LocalDate): LocalDate? {
    val month = Month.entries.firstOrNull { it.name.startsWith(name, ignoreCase = true) } ?: return null
    // 29 February can be up to eight years away.
    val years = if (year != null) year..year else today.year..today.year + 8
    return years.firstNotNullOfOrNull { y ->
        runCatching { LocalDate(y, month, day) }.getOrNull()?.takeIf { it >= today }
    }
}

private val LINK = Regex("""https?://\S*[^\s.,;]""", RegexOption.IGNORE_CASE)

/** Text shared from another app as a new task: its first line is the name; its links and the other lines, the description. */
fun sharedTask(text: String): QuickAdd {
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val first = lines.firstOrNull { it.replace(LINK, "").any(Char::isLetterOrDigit) }
    val links = LINK.findAll(first.orEmpty()).map { it.value }.toList()
    val name = if (links.isEmpty()) first.orEmpty() else {
        first.orEmpty().replace(LINK, " ").replace(Regex("""\s+"""), " ").trim(' ', ':', '-', '–', '|', '.', ',')
    }
    return QuickAdd(name = name, notes = (links + (lines - setOfNotNull(first))).joinToString("\n"))
}

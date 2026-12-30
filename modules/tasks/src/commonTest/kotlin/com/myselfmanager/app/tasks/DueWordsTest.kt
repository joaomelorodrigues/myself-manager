package com.myselfmanager.app.tasks

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate

class DueWordsTest {
    /** A Friday. */
    private val today = LocalDate(2026, 11, 13)

    @Test
    fun theLastWordsSayTheDay() {
        listOf(
            Triple("Buy paint today", "Buy paint", "2026-11-13"),
            Triple("Buy paint tomorrow", "Buy paint", "2026-11-14"),
            Triple("Laundry TOMORROW ", "Laundry", "2026-11-14"),
            Triple("Call Rita sunday", "Call Rita", "2026-11-15"),
            Triple("Call Rita, Thursday", "Call Rita", "2026-11-19"),
            // Said on a Friday, "friday" is the next one.
            Triple("Call Rita friday", "Call Rita", "2026-11-20"),
            Triple("Send the report by monday", "Send the report", "2026-11-16"),
            Triple("Plan the trip next week", "Plan the trip", "2026-11-20"),
            Triple("Book flights in 3 days", "Book flights", "2026-11-16"),
            Triple("Book flights in 1 day", "Book flights", "2026-11-14"),
            Triple("Book flights in 2 weeks", "Book flights", "2026-11-27"),
            Triple("Pay rent 5 Jan", "Pay rent", "2027-01-05"),
            Triple("Pay rent on 1st december", "Pay rent", "2026-12-01"),
            Triple("Pay rent 13 Nov", "Pay rent", "2026-11-13"),
            Triple("Pay rent 5 January 2028", "Pay rent", "2028-01-05"),
            Triple("Leap party 29 Feb", "Leap party", "2028-02-29"),
            Triple("Watch Today tomorrow", "Watch Today", "2026-11-14"),
        ).forEach { (text, name, due) ->
            val said = dueWords(text, today)
            assertEquals(name to due, said?.name to said?.due?.toString(), text)
        }
    }

    @Test
    fun otherWordsStayInTheName() {
        listOf(
            "", " ", "Buy paint", "Today", " tomorrow", "Monday", "5 Jan", "on friday", "in 3 days", "next week", "Next friday",
            "Read Monday", "Watch Today show", "Sunday roast recipe", "Drop by tomorrow",
            "Shop before friday", "Meet Ana next monday", "Pack the day after tomorrow", "Leave from 3 to 5 Jan",
            "Buy 5 marbles", "Buy 5 marmalades", "Pay rent 31 Feb", "Pay rent 0 Jan", "File the bill of 5 Jan 2020",
            "Fix birthday", "Learn to cook in 3 daysails", "Buy paint tomorrow morning",
        ).forEach { assertNull(dueWords(it, today), it) }
    }

    @Test
    fun aDayPickedOrWordsKeptWinOverTheName() {
        val draft = QuickAdd(name = "Buy paint tomorrow")
        assertEquals("tomorrow", draft.said(today)?.words)
        assertNull(draft.copy(due = "2026-12-01").said(today))
        assertNull(draft.copy(keptWords = "tomorrow").said(today))
        assertEquals("2026-11-13", draft.copy(name = "Buy paint today", keptWords = "tomorrow").said(today)?.due?.toString())
    }

    @Test
    fun sharedTextIsANameAndADescription() {
        listOf(
            Triple("Call Rita", "Call Rita", ""),
            Triple("\nGran's shelf\nOak\n\nTwo metres", "Gran's shelf", "Oak\nTwo metres"),
            Triple("Look: https://a.test/x.", "Look", "https://a.test/x"),
            Triple("https://a.test/x\nA lamp", "A lamp", "https://a.test/x"),
            Triple("https://a.test/x", "", "https://a.test/x"),
        ).forEach { (text, name, notes) ->
            val draft = sharedTask(text)
            assertEquals(name to notes, draft.name to draft.notes, text)
        }
    }
}

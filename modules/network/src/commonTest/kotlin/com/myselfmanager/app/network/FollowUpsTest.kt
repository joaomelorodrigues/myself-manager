package com.myselfmanager.app.network

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class FollowUpsTest {
    private val today = LocalDate(2026, 11, 12)

    @Test
    fun onlyPeopleNotContactedForThirtyDaysLongestFirst() {
        val people = listOf(
            Person("a", "Ana", lastContact = "2026-10-13"), // 30 days
            Person("b", "Bruno", lastContact = "2026-11-01"), // 11 days
            Person("c", "Carla", lastContact = "2026-05-12"), // 184 days
            Person("d", "Duarte"), // never: left out
            Person("e", "Eva", lastContact = "not a date"),
        )
        assertEquals(
            listOf(FollowUp("c", "Carla", 184), FollowUp("a", "Ana", 30)),
            followUps(people, today),
        )
    }

    @Test
    fun labels() {
        assertEquals("today", sinceLabel(0))
        assertEquals("yesterday", sinceLabel(1))
        assertEquals("13 days ago", sinceLabel(13))
        assertEquals("3 weeks ago", sinceLabel(21))
        assertEquals("8 weeks ago", sinceLabel(59))
        assertEquals("2 months ago", sinceLabel(60))
        assertEquals("6 months ago", sinceLabel(184))
        assertEquals("1 year ago", sinceLabel(400))
        assertEquals("3 years ago", sinceLabel(1100))
    }

    @Test
    fun aDayStillToComeIsShownAsADate() {
        assertEquals("Yesterday", contactLabel(LocalDate(2026, 11, 11), today))
        assertEquals("20 Nov 2026", contactLabel(LocalDate(2026, 11, 20), today))
    }

    @Test
    fun thoseDueComeFirstAndTheRestByName() {
        val people = listOf(
            Person("z", "Zoe"),
            Person("a", "Ana", lastContact = "2026-10-01"),
            Person("b", "bruno", lastContact = "2026-11-01"),
            Person("c", "Carla", lastContact = "2026-05-12"),
        )
        val (due, others) = splitDue(people, today)
        assertEquals(listOf("Carla", "Ana"), due.map { it.name })
        assertEquals(listOf("bruno", "Zoe"), others.map { it.name })
    }

    @Test
    fun moreDetailsOpenOnlyForWhoHasThem() {
        assertEquals(false, PersonDraft(id = "a", name = "Ana", phone = "1").hasMore())
        assertEquals(true, PersonDraft(id = "a", name = "Ana", email = "ana@example.com").hasMore())
        assertEquals(true, PersonDraft(id = "a", name = "Ana", lastContact = "2026-11-01").hasMore())
    }
}

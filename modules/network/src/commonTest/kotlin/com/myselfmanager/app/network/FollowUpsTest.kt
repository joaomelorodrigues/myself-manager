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
        assertEquals("1 day ago", sinceLabel(1))
        assertEquals("30 days ago", sinceLabel(30))
        assertEquals("59 days ago", sinceLabel(59))
        assertEquals("6 months ago", sinceLabel(184))
        assertEquals("1 year ago", sinceLabel(400))
        assertEquals("3 years ago", sinceLabel(1100))
    }
}

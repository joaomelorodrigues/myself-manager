package com.myself.app.network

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
            Person("e", "Eva", lastContact = "não é data"),
        )
        assertEquals(
            listOf(FollowUp("c", "Carla", 184), FollowUp("a", "Ana", 30)),
            followUps(people, today),
        )
    }

    @Test
    fun labels() {
        assertEquals("há 30 dias", sinceLabel(30))
        assertEquals("há 59 dias", sinceLabel(59))
        assertEquals("há 6 meses", sinceLabel(184))
        assertEquals("há 1 ano", sinceLabel(400))
        assertEquals("há 3 anos", sinceLabel(1100))
    }
}

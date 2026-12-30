package com.myselfmanager.app.ui

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlinx.datetime.LocalTime

class OnboardingAndSyncTest {
    @Test
    fun profileAcceptsBlankAndValidValues() {
        assertNull(profileProblem("", "", ""))
        assertNull(profileProblem("1990-01-31", "178", "74,5"))
    }

    @Test
    fun profileRejectsBadValues() {
        assertEquals("Pick your date of birth on the calendar.", profileProblem("31/01/1990", "", ""))
        assertEquals("Height must be 100 to 250 cm.", profileProblem("", "1.78", ""))
        assertEquals("Weight must be 30 to 300 kg.", profileProblem("", "", "abc"))
    }

    @Test
    fun skippedProfileKeepsWhatIsValidAndDropsTheRest() {
        val skipped = onboardingProfile(" Ana ", "F", "31/01/1990", "178", "abc", " running ")
        assertEquals("Ana", skipped.name)
        assertEquals("F", skipped.sex)
        assertEquals("", skipped.birthDate)
        assertEquals("178", skipped.heightCm)
        assertEquals("", skipped.weightKg)
        assertEquals("running", skipped.goal)
        assertTrue(skipped.onboarded)
        val checked = onboardingProfile("", "", "1990-01-31", "1,78", "74,5", "")
        assertEquals("1990-01-31", checked.birthDate)
        assertEquals("", checked.heightCm)
        assertEquals("74.5", checked.weightKg)
    }

    @Test
    fun greetingUsesTheFirstNameWhenThereIsOne() {
        assertEquals("Good afternoon, João", greetingFor("  João Rodrigues ", LocalTime(15, 0)))
        assertEquals("Good morning", greetingFor("", LocalTime(8, 0)))
        assertEquals("Good evening, Ana", greetingFor("Ana", LocalTime(22, 30)))
    }
}

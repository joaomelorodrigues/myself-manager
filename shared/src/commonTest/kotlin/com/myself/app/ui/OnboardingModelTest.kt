package com.myself.app.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class OnboardingModelTest {
    private val today = LocalDate(2026, 11, 12)

    @Test
    fun ageCountsTheBirthdayOnlyOnceItHasCome() {
        assertEquals(36, ageOn(LocalDate(1990, 1, 1), today))
        assertEquals(35, ageOn(LocalDate(1990, 11, 13), today))
        assertEquals(36, ageOn(LocalDate(1990, 11, 12), today))
        assertEquals(0, ageOn(today, today))
        assertEquals(0, ageOn(LocalDate(2027, 1, 1), today))
        // Born on 29 February: in a common year the birthday counts from 1 March.
        assertEquals(25, ageOn(LocalDate(2000, 2, 29), LocalDate(2026, 2, 28)))
        assertEquals(26, ageOn(LocalDate(2000, 2, 29), LocalDate(2026, 3, 1)))
        assertEquals("1 ano", ageLabel(1))
        assertEquals("35 anos", ageLabel(35))
    }

    @Test
    fun birthWheelStartsOnTheSavedDateOrFirstOfJanuary1990() {
        assertEquals(LocalDate(1990, 1, 1), birthStart("", today))
        assertEquals(LocalDate(1990, 1, 1), birthStart("31/01/1990", today))
        assertEquals(LocalDate(1985, 3, 15), birthStart("1985-03-15", today))
        assertEquals(today, birthStart("2030-01-01", today))
        assertEquals(LocalDate(1926, 1, 1), birthStart("1900-05-05", today))
        assertEquals(LocalDate(1926, 1, 1)..today, birthRange(today))
    }

    @Test
    fun weightSnapsToHalfKilosAndIsStoredWithADot() {
        assertEquals(70f, weightStart(""))
        assertEquals(81.5f, weightStart("81,5"))
        assertEquals(74.5f, weightStart("74.4"))
        assertEquals(70f, weightStart("abc"))
        assertEquals(70f, weightStart("250"))
        assertEquals("74", weightStored(74f))
        assertEquals("74.5", weightStored(74.5f))
        assertEquals("74.5", weightStored(74.3f))
        assertEquals("200", weightStored(230f))
        assertEquals("74,5", weightShown(74.5f))
        assertEquals("30", weightShown(10f))
    }

    @Test
    fun heightWheelMapsCentimetresToRows() {
        assertEquals(170, heightStart(""))
        assertEquals(182, heightStart("182"))
        assertEquals(178, heightStart("177,6"))
        assertEquals(170, heightStart("1.78"))
        assertEquals(170, heightStart("250"))
        assertEquals(0, heightIndex(120))
        assertEquals(50, heightIndex(170))
        assertEquals(100, heightIndex(240))
        assertEquals(120, heightAt(0))
        assertEquals(220, heightAt(100))
        assertEquals(220, heightAt(500))
        for (cm in HEIGHT_RANGE) assertEquals(cm, heightAt(heightIndex(cm)))
    }

    @Test
    fun goalIsTheCardLabelOrWhatWasTyped() {
        assertEquals("Ganhar força", goalValue("Ganhar força", "ignorado"))
        assertEquals("Correr 10 km", goalValue(GOAL_OTHER, "  Correr 10 km "))
        assertEquals("", goalValue(GOAL_OTHER, "   "))
        assertEquals("", goalValue("", "algo"))
        assertEquals("Perder gordura", goalChoice("Perder gordura"))
        assertEquals(GOAL_OTHER, goalChoice("correr"))
        assertEquals("", goalChoice(" "))
    }

    @Test
    fun skippingLeavesOnlyThatQuestionBlank() {
        val answered = OnboardingAnswers("Ana", "F", "1985-03-15", "81.5", "168", "Ganhar força")
        assertEquals(answered.copy(name = ""), answered.skip(OnboardingStep.Name))
        assertEquals(answered.copy(sex = ""), answered.skip(OnboardingStep.Sex))
        assertEquals(answered.copy(birth = ""), answered.skip(OnboardingStep.Birth))
        assertEquals(answered.copy(weightKg = ""), answered.skip(OnboardingStep.Weight))
        assertEquals(answered.copy(heightCm = ""), answered.skip(OnboardingStep.Height))
        assertEquals(answered.copy(goal = ""), answered.skip(OnboardingStep.Goal))
        assertEquals(answered, answered.skip(OnboardingStep.Welcome))
        assertEquals(answered, answered.skip(OnboardingStep.Nas))
    }

    @Test
    fun savedProfileKeepsTheStoredFormat() {
        val profile = OnboardingAnswers("  Ana Lima ", "F", "1985-03-15", weightStored(81.5f), "168", "Ganhar força").toProfile()
        assertEquals("Ana Lima", profile.name)
        assertEquals("F", profile.sex)
        assertEquals("1985-03-15", profile.birthDate)
        assertEquals("81.5", profile.weightKg)
        assertEquals("168", profile.heightCm)
        assertEquals("Ganhar força", profile.goal)
        assertTrue(profile.onboarded)

        val skipped = OnboardingAnswers().toProfile()
        assertEquals("", skipped.name + skipped.sex + skipped.birthDate + skipped.weightKg + skipped.heightCm + skipped.goal)
        assertTrue(skipped.onboarded)
    }

    @Test
    fun onlyTheQuestionsInTheMiddleCanBeSkipped() {
        assertEquals(7, OnboardingStep.counted)
        assertEquals(
            listOf(OnboardingStep.Name, OnboardingStep.Sex, OnboardingStep.Birth, OnboardingStep.Weight, OnboardingStep.Height, OnboardingStep.Goal),
            OnboardingStep.entries.filter { it.skippable },
        )
    }

    @Test
    fun accentTitleColoursTheStarredWord() {
        val title = accentTitle("Como te *chamas*?")
        assertEquals("Como te chamas?", title.text)
        assertEquals(1, title.spanStyles.size)
        assertEquals(8, title.spanStyles[0].start)
        assertEquals(14, title.spanStyles[0].end)
    }
}

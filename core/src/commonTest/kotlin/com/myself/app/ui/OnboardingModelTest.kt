package com.myself.app.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
        assertEquals("1 year", ageLabel(1))
        assertEquals("35 years", ageLabel(35))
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
        assertEquals("74.5", weightShown(74.5f))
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
    fun typedWeightTakesACommaOrADotAndLandsOnTheRulerMarks() {
        assertEquals(74.5f, typedWeight("74,5"))
        assertEquals(74.5f, typedWeight("74.5"))
        assertEquals(81f, typedWeight(" 81 "))
        assertEquals(74f, typedWeight("74,"))
        assertEquals(74.5f, typedWeight("74,3")) // to the nearest half kilo
        assertEquals(74f, typedWeight("74,2"))
        assertEquals(30f, typedWeight("30"))
        assertEquals(200f, typedWeight("200"))
        assertEquals(200f, typedWeight("200,0"))
        assertEquals(null, typedWeight("29,5"))
        assertEquals(null, typedWeight("200,5"))
        assertEquals(null, typedWeight("250"))
        assertEquals(null, typedWeight("7"))
        assertEquals(null, typedWeight(""))
        assertEquals(null, typedWeight(","))
        assertEquals(null, typedWeight("7a"))
        assertEquals(null, typedWeight("-70"))
        assertEquals(null, typedWeight("1e2"))
        assertEquals(null, typedWeight(null))
        // What the typed value shows and saves.
        assertEquals("74.5", weightShown(typedWeight("74.3")!!))
        assertEquals("74.5", weightStored(typedWeight("74,5")!!))
    }

    @Test
    fun typedHeightIsWholeCentimetresOnTheWheel() {
        assertEquals(178, typedHeight("178"))
        assertEquals(178, typedHeight(" 178 "))
        assertEquals(120, typedHeight("120"))
        assertEquals(220, typedHeight("220"))
        assertEquals(null, typedHeight("119"))
        assertEquals(null, typedHeight("221"))
        assertEquals(null, typedHeight("17"))
        assertEquals(null, typedHeight("178,5"))
        assertEquals(null, typedHeight("1.78"))
        assertEquals(null, typedHeight(""))
        assertEquals(null, typedHeight(null))
        for (cm in HEIGHT_RANGE) assertEquals(cm, heightAt(heightIndex(typedHeight(cm.toString())!!)))
    }

    @Test
    fun theFieldsLetThroughOnlyWhatCanBecomeANumber() {
        for (ok in listOf("", "7", "74", "174", "74,", "74.", "74,5", "74.5", ",5")) assertTrue(weightInputAllowed(ok), ok)
        for (bad in listOf("1745", "74,55", "74,5,", "74a", "-7", "7 4", "74;5")) assertFalse(weightInputAllowed(bad), bad)
        for (ok in listOf("", "1", "17", "178")) assertTrue(heightInputAllowed(ok), ok)
        for (bad in listOf("1780", "17,8", "17.8", "a", " 178")) assertFalse(heightInputAllowed(bad), bad)
    }

    @Test
    fun aTypedNumberTurnsRedOnlyOnceItCannotBeUsed() {
        // Still being typed: no red yet.
        assertEquals(null, typedWeightProblem("7", tried = false))
        assertEquals(null, typedWeightProblem("", tried = false))
        assertEquals(null, typedWeightProblem("74,5", tried = true))
        // Too big already, or OK / "Continue" pressed on it.
        assertEquals(WEIGHT_PROBLEM, typedWeightProblem("250", tried = false))
        assertEquals(WEIGHT_PROBLEM, typedWeightProblem("7", tried = true))
        assertEquals(WEIGHT_PROBLEM, typedWeightProblem("", tried = true))
        assertEquals(null, typedHeightProblem("17", tried = false))
        assertEquals(null, typedHeightProblem("178", tried = true))
        assertEquals(HEIGHT_PROBLEM, typedHeightProblem("230", tried = false))
        assertEquals(HEIGHT_PROBLEM, typedHeightProblem("17", tried = true))
        assertEquals("Weight must be 30 to 200 kg.", WEIGHT_PROBLEM)
        assertEquals("Height must be 120 to 220 cm.", HEIGHT_PROBLEM)
    }

    @Test
    fun goalIsTheCardLabelOrWhatWasTyped() {
        assertEquals("Get stronger", goalValue("Get stronger", "ignored"))
        assertEquals("Run 10 km", goalValue(GOAL_OTHER, "  Run 10 km "))
        assertEquals("", goalValue(GOAL_OTHER, "   "))
        assertEquals("", goalValue("", "something"))
        assertEquals("Lose fat", goalChoice("Lose fat"))
        assertEquals(GOAL_OTHER, goalChoice("running"))
        assertEquals("", goalChoice(" "))
    }

    @Test
    fun aGoalSavedInPortugueseByAnOlderVersionSelectsItsEnglishCard() {
        assertEquals("Lose fat", goalChoice("Perder gordura"))
        assertEquals("Build muscle", goalChoice(" Ganhar músculo "))
        assertEquals("Get stronger", currentGoal("Ganhar força"))
        assertEquals("Stay fit", currentGoal("Manter a forma"))
        // Typed goals are the person's own words and stay as they are.
        assertEquals("correr", currentGoal(" correr "))
        assertEquals(GOAL_OTHER, goalChoice("correr"))
    }

    @Test
    fun skippingLeavesOnlyThatQuestionBlank() {
        val answered = OnboardingAnswers("Ana", "F", "1985-03-15", "81.5", "168", "Get stronger")
        assertEquals(answered.copy(name = ""), answered.skip(OnboardingStep.Name))
        assertEquals(answered.copy(sex = ""), answered.skip(OnboardingStep.Sex))
        assertEquals(answered.copy(birth = ""), answered.skip(OnboardingStep.Birth))
        assertEquals(answered.copy(weightKg = ""), answered.skip(OnboardingStep.Weight))
        assertEquals(answered.copy(heightCm = ""), answered.skip(OnboardingStep.Height))
        assertEquals(answered.copy(goal = ""), answered.skip(OnboardingStep.Goal))
        assertEquals(answered, answered.skip(OnboardingStep.Welcome))
        assertEquals(answered, answered.skip(OnboardingStep.Nas))
        assertEquals(answered, answered.skip(OnboardingStep.Modules))
    }

    @Test
    fun savedProfileKeepsTheStoredFormat() {
        val profile = OnboardingAnswers("  Ana Lima ", "F", "1985-03-15", weightStored(81.5f), "168", "Get stronger").toProfile()
        assertEquals("Ana Lima", profile.name)
        assertEquals("F", profile.sex)
        assertEquals("1985-03-15", profile.birthDate)
        assertEquals("81.5", profile.weightKg)
        assertEquals("168", profile.heightCm)
        assertEquals("Get stronger", profile.goal)
        assertTrue(profile.onboarded)

        val skipped = OnboardingAnswers().toProfile()
        assertEquals("", skipped.name + skipped.sex + skipped.birthDate + skipped.weightKg + skipped.heightCm + skipped.goal)
        assertTrue(skipped.onboarded)
    }

    @Test
    fun onlyTheQuestionsInTheMiddleCanBeSkipped() {
        assertEquals(8, OnboardingStep.counted)
        assertEquals(
            listOf(OnboardingStep.Name, OnboardingStep.Sex, OnboardingStep.Birth, OnboardingStep.Weight, OnboardingStep.Height, OnboardingStep.Goal, OnboardingStep.Modules),
            OnboardingStep.entries.filter { it.skippable },
        )
    }

    @Test
    fun accentTitleColoursTheStarredWord() {
        val title = accentTitle("What's your *name*?")
        assertEquals("What's your name?", title.text)
        assertEquals(1, title.spanStyles.size)
        assertEquals(12, title.spanStyles[0].start)
        assertEquals(16, title.spanStyles[0].end)
    }

    @Test
    fun theNasScreenNamesTheModulesThatKeepACopy() {
        assertEquals("Health", joinTitles(listOf("Health")))
        assertEquals("Workout and Health", joinTitles(listOf("Workout", "Health")))
        assertEquals("Workout, Meal Planner and Health", joinTitles(listOf("Workout", "Meal Planner", "Health")))
    }
}

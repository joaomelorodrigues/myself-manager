package com.myselfmanager.app.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.myselfmanager.app.lists.ListsModule
import com.myselfmanager.app.mind.MindModule
import com.myselfmanager.app.modules.Modules
import com.myselfmanager.app.modules.moduleSwitches
import com.myselfmanager.app.network.NetworkModule
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import com.myselfmanager.app.workout.WorkoutModule
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The onboarding asks which modules to use: what is turned off there is off in the app, and the
 * app opens from there.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class, qualifiers = "w390dp-h844dp")
class OnboardingModulesTest {
    @get:Rule
    val rule = createComposeRule()

    private val today = LocalDate(2026, 11, 12)
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @After
    fun allOnAgain() {
        Modules.all.forEach { app.moduleSwitches().set(it.id, on = true) }
    }

    private fun start(onDone: () -> Unit) {
        rule.setContent { HealthSyncTheme { OnboardingFlow(onDone, OnboardingStep.Modules, today) } }
    }

    @Test
    fun whatIsTurnedOffHereIsOffInTheAppAndTheRestIsOn() {
        var done = false
        start { done = true }
        tap("Lists")
        tap("Mind")
        tap("Continue")
        assertFalse(done)
        repeat(5) { tap("Skip") } // Health's questions

        val switches = app.moduleSwitches()
        assertFalse(switches.isOn(ListsModule.id))
        assertFalse(switches.isOn(MindModule.id))
        assertTrue(switches.isOn(WorkoutModule.id))
        assertTrue(done)
    }

    @Test
    fun withOneModuleOnTheAppOpensRightAway() {
        var done = false
        start { done = true }
        listOf("Workout", "Meal Planner", "Tasks", "Lists", "Mind", "Health").forEach(::tap)
        tap("Start")

        assertTrue(done)
        assertEquals(listOf("network"), Modules.all.filter { app.moduleSwitches().isOn(it.id) }.map { it.id })
    }

    @Test
    fun oneModuleAtLeastAndSkipKeepsThemAll() {
        start {}
        Modules.all.forEach { tap(it.title) }
        rule.onNodeWithText("Start").assertIsNotEnabled() // none chosen
        tap(NetworkModule.title)
        rule.onNodeWithText("Start").assertIsEnabled() // one is enough

        tap("Skip")
        repeat(5) { tap("Skip") } // Health's questions
        assertTrue(Modules.all.all { app.moduleSwitches().isOn(it.id) })
    }

    private fun tap(text: String) {
        rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }
}

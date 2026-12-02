package com.myself.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.lists.ListsModule
import com.myself.app.mind.MindModule
import com.myself.app.nutri.NutriModule
import com.myself.app.workout.WorkoutModule
import com.myself.app.modules.moduleSwitches
import com.myself.app.modules.remindersOff
import com.myself.app.notify.ReminderScheduler
import com.myself.app.platform.filesPath
import com.myself.app.tasks.Task
import com.myself.app.tasks.TasksFile
import com.myself.app.tasks.TasksStore
import com.myself.app.ui.theme.HealthSyncTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Modules in the real AppShell. Settings → Modules turns Lists off and on: off, it leaves More and a
 * share from another app says where to turn it on; on again, More and shares find it as before.
 * Mind off leaves Home, More and its reminders; Workout and Nutrition off leave the bar, Home and
 * theirs. A card on Home opens its module, and closing it goes back to Home; opened from More, it
 * goes back to More.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class ModulesFlowTest {
    @get:Rule
    val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @After
    fun tearDown() {
        AppEvents.shared.value = null
    }

    @Composable
    private fun Shell() {
        HealthSyncTheme {
            AppShell(
                health = UiState(),
                onGrant = {},
                onHealthSettings = {},
                onInstall = {},
                onSync = {},
                onBackfill = {},
                onAllHistory = {},
                onAllowPast = {},
                onTest = {},
                onBattery = {},
                onOtp = {},
                onDismissOtp = {},
                onSubmitOtp = {},
                onClearLog = {},
                onSave = { _, _, _, _, _, _ -> null },
            )
        }
    }

    private fun settle() {
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
    }

    private fun SemanticsNodeInteraction.tap() {
        performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    private fun shot(name: String) {
        settle()
        rule.onRoot().captureRoboImage(File(dir, "$name.png"))
    }

    /** From More: Settings → Modules → the module's switch. */
    private fun switchModule(title: String) {
        rule.onNodeWithText("Settings").tap()
        rule.onNodeWithContentDescription("Modules, closed").tap()
        rule.onNodeWithContentDescription(title).tap()
    }

    private fun switchLists() = switchModule(ListsModule.title)

    @Test
    fun listsTurnedOffLeaveMoreAndSharesSayWhereToTurnThemOn() {
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithContentDescription("More").tap()
        rule.onNodeWithText("Lists").assertExists()

        switchLists()
        assertFalse(app.moduleSwitches().isOn(ListsModule.id))
        rule.onNodeWithText("Off: Lists").assertExists()
        shot("settings-modules-lists-off")
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithText("Lists").assertDoesNotExist()
        shot("more-lists-off")

        AppEvents.shared.value = "https://letterboxd.com/film/dune-part-two/"
        settle()
        assertNull(AppEvents.shared.value)
        rule.onNodeWithText("Turn on Lists in Settings → Modules to keep what you share.").assertExists()
        rule.onNodeWithTag("lists").assertDoesNotExist()
    }

    @Test
    fun listsTurnedBackOnTakeSharesAgain() {
        app.moduleSwitches().set(ListsModule.id, on = false)
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithContentDescription("More").tap()
        rule.onNodeWithText("Lists").assertDoesNotExist()

        switchLists()
        assertTrue(app.moduleSwitches().isOn(ListsModule.id))
        rule.onNodeWithText("All on").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithText("Lists").assertExists()

        AppEvents.shared.value = "Milk"
        settle()
        rule.onNodeWithTag("lists").assertExists()
    }

    @Test
    fun mindTurnedOffLeavesHomeMoreAndItsReminders() {
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithText("Today's session").assertExists()
        rule.onNodeWithContentDescription("More").tap()
        rule.onNodeWithText("Mind").assertExists()
        assertTrue(app.remindersOff().isEmpty())

        switchModule(MindModule.title)
        assertFalse(app.moduleSwitches().isOn(MindModule.id))
        assertEquals(setOf(ReminderScheduler.ACTION_MIND, ReminderScheduler.ACTION_WELLBEING), app.remindersOff())
        rule.onNodeWithText("Off: Mind").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithText("Mind").assertDoesNotExist()
        rule.onNodeWithContentDescription("Today").tap()
        rule.onNodeWithText("Today's session").assertDoesNotExist()
        shot("home-mind-off")
    }

    @Test
    fun aHomeCardOpensItsModuleAndClosingGoesBackHome() {
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithText("Today's session").tap()
        // Mind takes the whole screen.
        rule.onNodeWithContentDescription("More").assertDoesNotExist()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithText("Today's session").assertExists()
        rule.onNodeWithContentDescription("More").assertExists()
    }

    @Test
    fun tasksCloseBackToWhereTheyWereOpened() {
        TasksStore(app.filesPath).write(TasksFile(tasks = listOf(Task(id = "t1", name = "Call the plumber"))))
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithTag("home-tasks").assertExists()
        shot("home-module-cards")
        rule.onNodeWithText("Nothing for today").tap()
        rule.onNodeWithText("Call the plumber").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-tasks").assertExists()

        rule.onNodeWithContentDescription("More").tap()
        rule.onNodeWithText("Tasks").tap()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithText("Settings").assertExists()
        rule.onNodeWithTag("home-tasks").assertDoesNotExist()
    }

    @Test
    fun workoutAndNutritionTurnedOffLeaveTheBarHomeAndTheirReminders() {
        rule.setContent { Shell() }
        settle()
        listOf("Workout", "Nutrition", "Progress").forEach { rule.onNodeWithContentDescription(it).assertExists() }
        rule.onNodeWithText("Next meal").assertExists()
        rule.onNodeWithText("Your day").assertExists()

        rule.onNodeWithContentDescription("More").tap()
        // They have their place in the bar, not in More.
        rule.onNodeWithText("Nutrition").assertDoesNotExist()
        switchModule(WorkoutModule.title)
        rule.onNodeWithContentDescription(NutriModule.title).tap()
        assertFalse(app.moduleSwitches().isOn(WorkoutModule.id))
        assertFalse(app.moduleSwitches().isOn(NutriModule.id))
        rule.onNodeWithText("Off: Workout, Nutrition").assertExists()
        val off = app.remindersOff()
        listOf(ReminderScheduler.ACTION_TRAIN, ReminderScheduler.ACTION_MORNING, ReminderScheduler.ACTION_MEAL, ReminderScheduler.ACTION_FAST_OPEN)
            .forEach { assertTrue(it, it in off) }
        assertFalse(ReminderScheduler.ACTION_BED in off)

        // Their reminders leave Settings too; bedtime and the NAS alerts stay.
        rule.onNodeWithContentDescription("Reminders, closed").tap()
        rule.onNodeWithText("Training day reminder").assertDoesNotExist()
        rule.onNodeWithText("Next meal").assertDoesNotExist()
        rule.onNodeWithText("Window opening").assertDoesNotExist()
        rule.onNodeWithText("Bedtime").assertExists()
        rule.onNodeWithText("NAS alerts").assertExists()

        rule.onNodeWithContentDescription("Close").tap()
        listOf("Workout", "Nutrition", "Progress").forEach { rule.onNodeWithContentDescription(it).assertDoesNotExist() }
        rule.onNodeWithContentDescription("Today").tap()
        rule.onNodeWithText("Next meal").assertDoesNotExist()
        // No module that is on has a part in the day.
        rule.onNodeWithText("Your day").assertDoesNotExist()
        shot("home-workout-nutrition-off")
    }

    @Test
    fun theNextMealOnHomeOpensItsRecipeInNutrition() {
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithText("Next meal").tap()
        rule.onNodeWithText("Your day").assertDoesNotExist()
        // The recipe, in the Nutrition tab.
        rule.onNodeWithContentDescription("More servings").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithContentDescription("Nutrition").assertExists()
    }

    companion object {
        private val dir = File("build/outputs/roborazzi")

        @JvmStatic
        @BeforeClass
        fun prepare() {
            dir.mkdirs()
        }
    }
}

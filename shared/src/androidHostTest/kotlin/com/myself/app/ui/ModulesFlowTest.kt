package com.myself.app.ui

import com.myself.app.vitals.VitalsReminders
import com.myself.app.workout.WorkoutReminders
import com.myself.app.mind.MindReminders
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.lists.ListsModule
import com.myself.app.export.LisbonTime
import com.myself.app.meals.MealSlot
import com.myself.app.meals.MealsFile
import com.myself.app.meals.MealsModule
import com.myself.app.meals.MealsStore
import com.myself.app.meals.PlannedMeal
import com.myself.app.meals.Recipe
import com.myself.app.mind.MindModule
import com.myself.app.workout.WorkoutModule
import com.myself.app.modules.moduleOrder
import com.myself.app.modules.moduleSwitches
import com.myself.app.modules.nasProblems
import com.myself.app.modules.remindersOff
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
 * The real AppShell as the skeleton modules are installed in: Home with a card for each module
 * that is on and no bottom bar or More; a card opens its module and the module's X goes back Home.
 * Settings → Modules turns modules off and on: off, a module leaves Home, its reminders and (Lists,
 * Meal Planner) the shares, which say where to turn them on. With both on, a share asks which keeps it. A module with settings has its own page for them,
 * from the ⚙ on its page or beside its switch in Settings → Modules.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myself.app.TestApp::class)
class ModulesFlowTest {
    @get:Rule
    val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @After
    fun tearDown() {
        AppEvents.shared.value = null
        AppEvents.openModule.value = null
        app.nasProblems().set(WorkoutModule.id, null)
    }

    @Composable
    private fun Shell() {
        // No password store here: the modules' NAS groups show a NAS that is not set up.
        androidx.compose.runtime.CompositionLocalProvider(
            com.myself.app.modules.LocalNasSettings provides com.myself.app.settings.NasSettings.defaults(),
        ) { HealthSyncTheme {
            AppShell(
                health = UiState(),
                onDismissOtp = {},
                onSubmitOtp = {},
            )
        } }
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

    /** From Home: Settings (the gear) → Modules → the module's switch. */
    private fun switchModule(title: String) {
        rule.onNodeWithContentDescription("Settings").tap()
        rule.onNodeWithContentDescription("Modules, closed").tap()
        rule.onNodeWithContentDescription(title).tap()
    }

    /** Each module's card on Home, in the order of Modules.all. */
    private val cards = listOf("home-workout", "home-meals", "home-tasks", "home-lists", "home-network", "home-mind", "home-vitals")

    @Test
    fun aModulesNasProblemShowsOnItsOwnCardUntilItIsCleared() {
        app.nasProblems().set(WorkoutModule.id, "1 workout isn't on the NAS yet. The NAS account can't write to this folder.")
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithText("1 workout isn't on the NAS yet. The NAS account can't write to this folder.").assertExists()
        shot("home_nas_problem")
        // A later upload that works clears it, even from a sync in the background.
        app.nasProblems().set(WorkoutModule.id, null)
        settle()
        rule.onNodeWithText("1 workout isn't on the NAS yet", substring = true).assertDoesNotExist()
    }

    @Test
    fun aConnectionProblemAModuleMetShowsOnItsCardAndNotInSettings() {
        app.nasProblems().setConnection(com.myself.app.vitals.VitalsModule.id, "The NAS can't be reached. Your data stays on the phone.")
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithText("The NAS can't be reached. Your data stays on the phone.").assertExists()
        rule.onNodeWithContentDescription("Settings").tap()
        rule.onNodeWithText("The NAS failed").assertDoesNotExist()
        rule.onNodeWithText("The NAS can't be reached. Your data stays on the phone.").assertDoesNotExist()
        app.nasProblems().clear(com.myself.app.vitals.VitalsModule.id)
    }

    @Test
    fun homeIsTheSkeletonWithACardForEveryModule() {
        rule.setContent { Shell() }
        settle()
        cards.forEach { rule.onNodeWithTag(it).assertExists() }
        // No bottom bar and no More: every module is on Home.
        listOf("Today", "Workout", "Nutrition", "Progress", "More").forEach { rule.onNodeWithContentDescription(it).assertDoesNotExist() }
        shot("home-skeleton")
    }

    @Test
    fun listsTurnedOffLeaveHomeAndSharesSayWhereToTurnThemOn() {
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithTag("home-lists").assertExists()

        switchModule(ListsModule.title)
        assertFalse(app.moduleSwitches().isOn(ListsModule.id))
        rule.onNodeWithText("Off: Lists").assertExists()
        shot("settings-modules-lists-off")
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-lists").assertDoesNotExist()
        // Meal Planner takes shares too: off as well, nothing is left to keep them.
        // (Settings → Modules is still open from before.)
        rule.onNodeWithContentDescription("Settings").tap()
        rule.onNodeWithContentDescription(MealsModule.title).tap()
        assertFalse(app.moduleSwitches().isOn(MealsModule.id))
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-meals").assertDoesNotExist()

        AppEvents.shared.value = "https://letterboxd.com/film/dune-part-two/"
        settle()
        assertNull(AppEvents.shared.value)
        rule.onNodeWithText("Turn on Meal Planner or Lists in Settings → Modules to keep what you share.").assertExists()
        rule.onNodeWithTag("lists").assertDoesNotExist()
        rule.onNodeWithTag("meals").assertDoesNotExist()
    }

    @Test
    fun withListsOffASharedRecipeGoesStraightToMealPlanner() {
        app.moduleSwitches().set(ListsModule.id, on = false)
        rule.setContent { Shell() }
        settle()

        AppEvents.shared.value = "Gran's soup\nBoil the stock."
        settle()
        assertNull(AppEvents.shared.value)
        rule.onNode(isDialog()).assertDoesNotExist()
        rule.onNodeWithTag("meals").assertExists()
        // Its editor, started from the shared lines.
        rule.onAllNodesWithText("Gran's soup").onFirst().assertExists()
    }

    @Test
    fun listsTurnedBackOnTakeSharesAgain() {
        app.moduleSwitches().set(ListsModule.id, on = false)
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithTag("home-lists").assertDoesNotExist()

        switchModule(ListsModule.title)
        assertTrue(app.moduleSwitches().isOn(ListsModule.id))
        rule.onNodeWithText("All on").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-lists").assertExists()

        // Lists and Meal Planner both take shares: the person picks which keeps it.
        AppEvents.shared.value = "Milk"
        settle()
        rule.onNodeWithTag("share-to-meals").assertExists()
        rule.onNode(isDialog()).captureRoboImage(File(dir, "share-chooser.png"))
        rule.onNodeWithTag("share-to-lists").tap()
        rule.onNode(isDialog()).assertDoesNotExist()
        rule.onNodeWithTag("lists").assertExists()
    }

    @Test
    fun aModuleTurnedOffIsAddedBackFromHome() {
        app.moduleSwitches().set(ListsModule.id, on = false)
        app.moduleSwitches().set(MindModule.id, on = false)
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithTag("home-lists").assertDoesNotExist()
        rule.onNodeWithTag("home-mind").assertDoesNotExist()
        // Last on Home, with the modules that are off.
        assertTrue(top("home-add-module") > top("home-vitals"))
        rule.onNodeWithText("Lists, Mind").assertExists()
        rule.onNodeWithTag("home-add-module").tap()
        rule.onNodeWithTag("add-module").assertExists()
        shot("add-module")

        rule.onNodeWithContentDescription("Add Lists").tap()
        assertTrue(app.moduleSwitches().isOn(ListsModule.id))
        rule.onNodeWithText("Lists is on Home.").assertExists()
        rule.onNodeWithContentDescription("Add Lists").assertDoesNotExist()
        rule.onNodeWithContentDescription("Add Mind").tap()
        assertTrue(app.moduleSwitches().isOn(MindModule.id))
        assertTrue(app.remindersOff().isEmpty())
        // Nothing left to add: back Home, with both cards and no "Add module".
        rule.onNodeWithTag("add-module").assertDoesNotExist()
        rule.onNodeWithTag("home-lists").assertExists()
        rule.onNodeWithTag("home-mind").assertExists()
        rule.onNodeWithTag("home-add-module").assertDoesNotExist()
    }

    @Test
    fun addModulesXGoesBackHome() {
        app.moduleSwitches().set(MealsModule.id, on = false)
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithTag("home-add-module").tap()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("add-module").assertDoesNotExist()
        rule.onNodeWithTag("home-add-module").assertExists()
        assertFalse(app.moduleSwitches().isOn(MealsModule.id))
    }

    @Test
    fun changeOrderInSettingsMovesACardOnHome() {
        rule.setContent { Shell() }
        settle()
        assertTrue(top("home-tasks") < top("home-lists"))
        rule.onNodeWithContentDescription("Settings").tap()
        rule.onNodeWithContentDescription("Modules, closed").tap()
        rule.onNodeWithText("Change order").tap()
        // TalkBack and VoiceOver move a module a place at a time: not the first up, nor the last down.
        rule.onNode(hasCustomAction("Move Workout up")).assertDoesNotExist()
        rule.onNode(hasCustomAction("Move Health down")).assertDoesNotExist()
        rule.onNode(hasCustomAction("Move Workout down")).assertExists()

        // Held, Lists lifts; dragged up past the middle of Tasks, it takes its place.
        rule.onNodeWithTag("order-lists").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(0f, -height * 0.4f))
            moveBy(Offset(0f, -height * 0.4f))
        }
        shot("settings-modules-dragging")
        rule.onNodeWithTag("order-lists").performTouchInput { up() }
        settle()
        assertEquals(listOf("workout", "meals", "lists", "tasks", "network", "mind", "vitals"), app.moduleOrder().ids.value)
        shot("settings-modules-order")

        // Its handle drags at once, no holding: Mind goes up two places, past Network and Tasks.
        rule.onNodeWithTag("order-mind").performTouchInput {
            down(centerRight - Offset(24.dp.toPx(), 0f))
            moveBy(Offset(0f, -height * 0.6f))
            moveBy(Offset(0f, -height * 0.6f))
            moveBy(Offset(0f, -height * 0.6f))
            up()
        }
        settle()
        assertEquals(listOf("workout", "meals", "lists", "mind", "tasks", "network", "vitals"), app.moduleOrder().ids.value)

        // And a place at a time, as TalkBack does it.
        rule.onNode(hasCustomAction("Move Mind down")).customAction("Move Mind down")
        settle()
        assertEquals(listOf("workout", "meals", "lists", "tasks", "mind", "network", "vitals"), app.moduleOrder().ids.value)

        rule.onNodeWithText("Done").tap()
        rule.onNodeWithContentDescription("Close").tap()
        assertTrue(top("home-lists") < top("home-tasks"))
        assertTrue(top("home-tasks") < top("home-mind"))
    }

    private fun hasCustomAction(label: String) = SemanticsMatcher("has the action \"$label\"") { node ->
        node.config.getOrNull(SemanticsActions.CustomActions)?.any { it.label == label } == true
    }

    private fun SemanticsNodeInteraction.customAction(label: String) {
        val action = fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == label }
        rule.runOnIdle { action.action() }
    }

    private fun top(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().positionInRoot.y

    @Test
    fun mindTurnedOffLeavesHomeAndItsReminders() {
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithTag("home-mind").assertExists()
        assertTrue(app.remindersOff().isEmpty())

        switchModule(MindModule.title)
        assertFalse(app.moduleSwitches().isOn(MindModule.id))
        assertEquals(setOf(MindReminders.ACTION_MIND, MindReminders.ACTION_WELLBEING), app.remindersOff())
        rule.onNodeWithText("Off: Mind").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-mind").assertDoesNotExist()
        shot("home-mind-off")
    }

    @Test
    fun aCardOpensItsModuleAndItsXGoesBackHome() {
        TasksStore(app.filesPath).write(TasksFile(tasks = listOf(Task(id = "t1", name = "Call the plumber"))))
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithTag("home-mind").tap()
        rule.onNodeWithTag("home-mind").assertDoesNotExist()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-mind").assertExists()

        rule.onNodeWithText("1 task to do").assertExists()
        rule.onNodeWithTag("home-tasks").tap()
        rule.onNodeWithText("Call the plumber").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-tasks").assertExists()
    }

    @Test
    fun workoutOpensProgressBesideItsTitle() {
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithText("No plan yet").assertExists()
        rule.onNodeWithTag("home-workout").tap()
        rule.onNodeWithTag("workout-no-plan").assertExists()
        rule.onNodeWithContentDescription("Progress").tap()
        rule.onNodeWithText("Progress").assertExists()
        shot("workout-progress")
        // Progress goes back to Workout, Workout back Home.
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("workout-no-plan").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-workout").assertExists()
    }

    @Test
    fun aModulesGearOpensItsSettingsAndItsXGoesBackToItsPage() {
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithTag("home-workout").tap()
        rule.onNodeWithContentDescription("Workout settings").tap()
        rule.onNodeWithTag("module-settings-workout").assertExists()
        rule.onNodeWithText("Workout settings").assertExists()
        // Only its own reminders.
        rule.onNodeWithText("Training day reminder").assertExists()
        rule.onNodeWithText("End of rest").assertExists()
        rule.onNodeWithText("Next meal").assertDoesNotExist()
        rule.onNodeWithText("Bedtime").assertDoesNotExist()
        // Its NAS group: without a NAS, it says Workout stays on the phone.
        rule.onNodeWithText("No NAS for Workout: it stays only on this phone. Set one up to keep a copy there.").assertExists()
        shot("settings-workout-from-its-page")
        // Its X (and back) go to Workout's page, Workout's X Home.
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("workout-no-plan").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-workout").assertExists()
    }

    @Test
    fun eachModuleWithSettingsHasItsGearOnItsPage() {
        rule.setContent { Shell() }
        settle()
        // Each page opened as a reminder would.
        fun open(id: String) {
            AppEvents.openModule.value = id
            settle()
            rule.onNodeWithTag("home-workout").assertDoesNotExist()
        }
        listOf("meals" to "Meal Planner", "mind" to "Mind", "vitals" to "Health").forEach { (id, title) ->
            open(id)
            rule.onNodeWithContentDescription("$title settings").assertExists()
            rule.onNodeWithContentDescription("Close").tap()
        }
        // Tasks, Lists and Network have nothing to set.
        listOf("tasks" to "Tasks", "lists" to "Lists", "network" to "Network").forEach { (id, title) ->
            open(id)
            rule.onNodeWithContentDescription("$title settings").assertDoesNotExist()
            rule.onNodeWithContentDescription("Close").tap()
        }
    }

    @Test
    fun settingsModulesOpensAModulesSettingsAndComesBackWithModulesOpen() {
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithContentDescription("Settings").tap()
        rule.onNodeWithContentDescription("Modules, closed").tap()
        listOf("Tasks", "Lists", "Network").forEach { rule.onNodeWithContentDescription("$it settings").assertDoesNotExist() }
        rule.onNodeWithContentDescription("Health settings").assertExists()
        shot("settings-modules-gears")
        rule.onNodeWithContentDescription("Mind settings").tap()
        rule.onNodeWithTag("module-settings-mind").assertExists()
        rule.onNodeWithText("Mind session").assertExists()
        rule.onNodeWithText("Evening wellbeing").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        // Back on Settings as it was left.
        rule.onNodeWithTag("module-settings-mind").assertDoesNotExist()
        rule.onNodeWithContentDescription("Modules, open").assertExists()
    }

    @Test
    fun healthTurnedOffTakesTheBedtimeReminder() {
        rule.setContent { Shell() }
        settle()
        assertFalse(VitalsReminders.ACTION_BED in app.remindersOff())
        switchModule("Health")
        assertTrue(VitalsReminders.ACTION_BED in app.remindersOff())
        rule.onNodeWithContentDescription("Health settings").assertDoesNotExist()
    }

    @Test
    fun aWorkoutReminderOpensWorkoutWhileItIsOn() {
        rule.setContent { Shell() }
        settle()
        AppEvents.openModule.value = WorkoutModule.id
        settle()
        assertNull(AppEvents.openModule.value)
        rule.onNodeWithTag("workout-no-plan").assertExists()
    }

    @Test
    fun aWorkoutReminderOpensNothingWithWorkoutOff() {
        app.moduleSwitches().set(WorkoutModule.id, on = false)
        rule.setContent { Shell() }
        settle()
        AppEvents.openModule.value = WorkoutModule.id
        settle()
        assertNull(AppEvents.openModule.value)
        rule.onNodeWithTag("workout-no-plan").assertDoesNotExist()
        rule.onNodeWithTag("home-mind").assertExists()
    }

    @Test
    fun workoutTurnedOffLeavesHomeAndItsReminders() {
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithTag("home-workout").assertExists()
        rule.onNodeWithText("Your day").assertExists()

        switchModule(WorkoutModule.title)
        assertFalse(app.moduleSwitches().isOn(WorkoutModule.id))
        rule.onNodeWithText("Off: Workout").assertExists()
        val off = app.remindersOff()
        listOf(WorkoutReminders.ACTION_TRAIN, WorkoutReminders.ACTION_MORNING).forEach { assertTrue(it, it in off) }
        assertFalse(VitalsReminders.ACTION_BED in off)

        // Its settings (reminders, NAS and NAS alerts) go with it; the others' stay. Notifications
        // only says what the system does: the NAS alerts are each module's.
        rule.onNodeWithContentDescription("Workout settings").assertDoesNotExist()
        rule.onNodeWithContentDescription("Mind settings").assertExists()
        rule.onNodeWithContentDescription("Notifications, closed").tap()
        rule.onNodeWithContentDescription("NAS alerts").assertDoesNotExist()
        rule.onNodeWithText("Training day reminder").assertDoesNotExist()

        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-workout").assertDoesNotExist()
        // No module that is on has a part in the day.
        rule.onNodeWithText("Your day").assertDoesNotExist()
        shot("home-workout-off")
    }

    @Test
    fun todaysMealOnHomeOpensItsRecipeAndMealPlannerGoesBackHome() {
        MealsStore(app.filesPath).write(
            MealsFile(
                recipes = listOf(Recipe("soup", "Caldo verde", ingredients = listOf("1 chouriço"), directions = listOf("Boil the stock."))),
                plan = listOf(PlannedMeal("m1", LisbonTime.today().toString(), MealSlot.DINNER.key, "soup")),
            ),
        )
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithText("Dinner today").assertExists()
        rule.onNodeWithTag("home-meals").tap()
        // The recipe, on Meal Planner's page; its X goes back to Meal Planner, Meal Planner's back Home.
        rule.onNodeWithContentDescription("Recipe options").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("meals-sections").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-meals").assertExists()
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

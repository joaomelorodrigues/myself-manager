package com.myselfmanager.app.ui

import com.myselfmanager.app.vitals.VitalsReminders
import com.myselfmanager.app.workout.WorkoutReminders
import com.myselfmanager.app.mind.MindReminders
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performTextInput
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
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.myselfmanager.app.lists.ListsModule
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.meals.MealSlot
import com.myselfmanager.app.meals.MealsFile
import com.myselfmanager.app.meals.MealsModule
import com.myselfmanager.app.meals.MealsStore
import com.myselfmanager.app.meals.PlannedMeal
import com.myselfmanager.app.meals.Recipe
import com.myselfmanager.app.mind.MindModule
import com.myselfmanager.app.workout.WorkoutModule
import com.myselfmanager.app.modules.moduleOrder
import com.myselfmanager.app.modules.moduleSwitches
import com.myselfmanager.app.modules.moduleProblems
import com.myselfmanager.app.modules.remindersOff
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.tasks.Task
import com.myselfmanager.app.tasks.TasksFile
import com.myselfmanager.app.tasks.TasksModule
import com.myselfmanager.app.tasks.TasksStore
import com.myselfmanager.app.ui.theme.HealthSyncTheme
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
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
class ModulesFlowTest {
    @get:Rule
    val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @After
    fun tearDown() {
        AppEvents.shared.value = null
        AppEvents.openModule.value = null
        app.moduleProblems().set(WorkoutModule.id, null)
    }

    @Composable
    private fun Shell() {
        HealthSyncTheme { AppShell(health = UiState()) }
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
    fun aModulesProblemShowsOnItsOwnCardUntilItIsCleared() {
        app.moduleProblems().set(WorkoutModule.id, "The server refused 1 workout.")
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithText("The server refused 1 workout.").assertExists()
        shot("home_module_problem")
        // A later sync that works clears it, even in the background.
        app.moduleProblems().set(WorkoutModule.id, null)
        settle()
        rule.onNodeWithText("The server refused 1 workout.").assertDoesNotExist()
    }

    @Test
    fun aConnectionProblemAModuleMetShowsOnItsCardAndNotInSettings() {
        app.moduleProblems().setConnection(com.myselfmanager.app.vitals.VitalsModule.id, com.myselfmanager.app.server.OUT_OF_REACH)
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithText(com.myselfmanager.app.server.OUT_OF_REACH).assertExists()
        rule.onNodeWithContentDescription("Settings").tap()
        rule.onNodeWithText(com.myselfmanager.app.server.OUT_OF_REACH).assertDoesNotExist()
        app.moduleProblems().clear(com.myselfmanager.app.vitals.VitalsModule.id)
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
        // Tasks takes shares too: off from the start.
        app.moduleSwitches().set(TasksModule.id, on = false)
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithTag("home-lists").assertExists()

        switchModule(ListsModule.title)
        assertFalse(app.moduleSwitches().isOn(ListsModule.id))
        rule.onNodeWithText("Off: Tasks, Lists").assertExists()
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
        rule.onNodeWithText("Turn on Meal Planner, Tasks or Lists in Settings → Modules to keep what you share.").assertExists()
        rule.onNodeWithTag("lists").assertDoesNotExist()
        rule.onNodeWithTag("meals").assertDoesNotExist()
    }

    @Test
    fun thePlusOnHomeKeepsATaskAndAGroceryWithoutLeavingHome() {
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithTag("home-add").tap()
        rule.onNodeWithTag("add-to-tasks").assertIsNotEnabled()
        shot("home-add")
        rule.onNodeWithTag("add-field").performTextInput("Buy paint tomorrow")
        settle()
        shot("home-add-written")
        rule.onNodeWithTag("add-to-tasks").tap()
        rule.onNodeWithTag("add-sheet").assertDoesNotExist()
        rule.onNodeWithText("Task added: Buy paint · Tomorrow").assertExists()
        rule.onNodeWithText("1 task to do").assertExists()
        shot("home-added")

        rule.onNodeWithTag("home-add").tap()
        rule.onNodeWithTag("add-field").performTextInput("2 lemons")
        rule.onNodeWithTag("add-to-meals").tap()
        rule.onNodeWithText("“2 lemons” added to Groceries.").assertExists()
        rule.onNodeWithText("1 to buy").assertExists()

        // A list has to be picked: Lists opens and asks which.
        rule.onNodeWithTag("home-add").tap()
        rule.onNodeWithTag("add-field").performTextInput("Frieren")
        rule.onNodeWithTag("add-to-lists").tap()
        rule.onNodeWithTag("lists").assertExists()
    }

    @Test
    fun withListsAndTasksOffASharedRecipeGoesStraightToMealPlanner() {
        app.moduleSwitches().set(ListsModule.id, on = false)
        app.moduleSwitches().set(TasksModule.id, on = false)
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
        assertTrue(place("home-add-module") > place("home-vitals"))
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
        assertTrue(place("home-tasks") < place("home-lists"))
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
        assertTrue(place("home-lists") < place("home-tasks"))
        assertTrue(place("home-tasks") < place("home-network"))
        // Mind has something for today, so it is above the ones that have nothing.
        assertTrue(place("home-mind") < place("home-lists"))
    }

    private fun hasCustomAction(label: String) = SemanticsMatcher("has the action \"$label\"") { node ->
        node.config.getOrNull(SemanticsActions.CustomActions)?.any { it.label == label } == true
    }

    private fun SemanticsNodeInteraction.customAction(label: String) {
        val action = fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == label }
        rule.runOnIdle { action.action() }
    }

    /** Where a card comes on Home: the quiet ones are two to a row. */
    private fun place(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().positionInRoot.let { it.y * 10 + it.x }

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
        // Its Server group: without a server, it says Workout stays on the phone.
        rule.onNodeWithText("Workout is only on this phone.", substring = true).assertExists()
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
        listOf("meals" to "Meal Planner", "mind" to "Mind", "vitals" to "Health", "tasks" to "Tasks", "lists" to "Lists").forEach { (id, title) ->
            open(id)
            rule.onNodeWithContentDescription("$title settings").assertExists()
            rule.onNodeWithContentDescription("Close").tap()
        }
        // Network has nothing to set.
        listOf("network" to "Network").forEach { (id, title) ->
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
        rule.onNodeWithContentDescription("Network settings").assertDoesNotExist()
        listOf("Health", "Tasks", "Lists").forEach { rule.onNodeWithContentDescription("$it settings").assertExists() }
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

        switchModule(WorkoutModule.title)
        assertFalse(app.moduleSwitches().isOn(WorkoutModule.id))
        rule.onNodeWithText("Off: Workout").assertExists()
        val off = app.remindersOff()
        listOf(WorkoutReminders.ACTION_TRAIN, WorkoutReminders.ACTION_MORNING).forEach { assertTrue(it, it in off) }
        assertFalse(VitalsReminders.ACTION_BED in off)

        // Its settings (reminders, server and its alerts) go with it; the others' stay. Settings
        // only says what the system does: the server alerts are each module's.
        rule.onNodeWithContentDescription("Workout settings").assertDoesNotExist()
        rule.onNodeWithContentDescription("Mind settings").assertExists()
        rule.onNodeWithContentDescription("Server alerts").assertDoesNotExist()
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

    /** Health needs to know the person: asked for as it is turned on, and not again once answered. */
    @Test
    fun turningHealthOnAsksWhatItsTargetsNeedOnce() {
        val profiles = com.myselfmanager.app.settings.ProfileStore(app.filesPath)
        val before = profiles.read()
        try {
            profiles.write(com.myselfmanager.app.settings.UserProfile("Alex", onboarded = true))
            app.moduleSwitches().set("vitals", false)
            rule.setContent { Shell() }
            settle()
            switchModule("Health")
            rule.onNodeWithContentDescription("Step 1 of 5").assertExists()
            rule.onNodeWithText("Male").tap()
            rule.mainClock.advanceTimeBy(600)
            rule.waitForIdle()
            repeat(3) {
                rule.onNodeWithText("Continue").tap()
                rule.waitForIdle()
            }
            rule.onNodeWithText("Lose fat").tap()
            rule.onNodeWithText("Done").tap()
            rule.waitForIdle()
            val saved = profiles.read()
            assertEquals("Alex", saved.name)
            assertTrue(saved.knowsYou)
            assertEquals("Lose fat", saved.goal)

            // Back in Settings, where it was.
            repeat(2) { rule.onNodeWithContentDescription("Health").tap() }
            assertTrue(app.moduleSwitches().isOn("vitals"))
            rule.onNodeWithContentDescription("Step 1 of 5").assertDoesNotExist()
        } finally {
            com.myselfmanager.app.ui.AppEvents.aboutYou.value = false
            app.moduleSwitches().set("vitals", true)
            profiles.write(before)
        }
    }
}

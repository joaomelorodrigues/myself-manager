package com.myself.app.workout

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.myself.app.platform.filesPath
import com.myself.app.ui.theme.HealthSyncTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Looking at an exercise from the catalogue, or going to the catalogue from the editor, is a
 * detour: coming back, each list is where it was left.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class PickerScrollTest {
    @get:Rule
    val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private lateinit var catalog: ExerciseCatalog

    @Before
    fun setUp() {
        catalog = CustomPlanFixtures.catalog()
        CustomPlanFixtures.installGifs(app, online = false)
        CustomPlanRegistry.clear()
        CustomPlanRegistry.reload(app.filesPath)
    }

    @After
    fun tearDown() {
        ExerciseGifs.install(null)
        CustomPlanRegistry.clear()
    }

    /** The editor on a saved plan of three days ("Workout A", "Workout B", "Workout C"). */
    private fun openEditor(): PlanBuilderViewModel {
        val plan = CustomPlanFixtures.plan(catalog).also { CustomPlanStore(app.filesPath).save(it) }
        val model = PlanBuilderViewModel(app)
        model.editPlan()
        rule.setContent {
            HealthSyncTheme {
                PlanEditor(model, onClose = {}, onSaved = {})
            }
        }
        settle()
        return model
    }

    private fun openPicker(day: String) {
        rule.onNodeWithTag("plan-editor").performScrollToNode(hasTestTag("add-to-$day"))
        rule.onNodeWithTag("add-to-$day").tap()
        rule.onNodeWithTag("exercise-picker").assertExists()
    }

    @Test
    fun closingAnExercisesPageKeepsThePlaceInTheCatalogue() {
        openEditor()
        openPicker("Workout A")
        val far = catalog.search(CatalogFilter())[60]
        rule.onNodeWithTag("catalog-list").performScrollToIndex(60)
        settle()
        rule.onNodeWithTag("catalog-${far.id}").assertIsDisplayed()

        rule.onNodeWithTag("catalog-${far.id}").tap()
        rule.onNodeWithTag("catalog-detail").assertExists()
        rule.onNodeWithContentDescription("Close").tap()

        rule.onNodeWithTag("catalog-detail").assertDoesNotExist()
        rule.onNodeWithTag("catalog-${far.id}").assertIsDisplayed()
    }

    @Test
    fun theChipsStayWhereTheyWereScrolledTo() {
        openEditor()
        openPicker("Workout A")
        val lastMuscle = catalog.targetOptions(CatalogFilter()).last().label
        rule.onNodeWithTag("filter-muscle").performScrollToNode(hasText(lastMuscle))
        settle()
        rule.onNode(inRow("filter-muscle", lastMuscle)).assertIsDisplayed()

        val first = catalog.search(CatalogFilter()).first()
        rule.onNodeWithTag("catalog-${first.id}").tap()
        rule.onNodeWithContentDescription("Close").tap()

        rule.onNode(inRow("filter-muscle", lastMuscle)).assertIsDisplayed()
    }

    @Test
    fun aNewFilterStillStartsAtTheTop() {
        openEditor()
        openPicker("Workout A")
        val far = catalog.search(CatalogFilter())[60]
        rule.onNodeWithTag("catalog-list").performScrollToIndex(60)
        settle()
        rule.onNodeWithTag("catalog-${far.id}").tap()
        rule.onNodeWithContentDescription("Close").tap()

        rule.onNodeWithTag("filter-body").performScrollToNode(hasText("Chest"))
        rule.onNode(inRow("filter-body", "Chest")).tap()
        val firstChest = catalog.search(CatalogFilter(bodyPart = "Chest")).first()
        rule.onNodeWithTag("catalog-${firstChest.id}").assertIsDisplayed()
    }

    @Test
    fun theCatalogueOpensAtTheTopEachTime() {
        val model = openEditor()
        openPicker("Workout A")
        rule.onNodeWithTag("catalog-list").performScrollToIndex(60)
        settle()
        model.closePicker()
        settle()

        openPicker("Workout A")
        val first = catalog.search(CatalogFilter()).first()
        rule.onNodeWithTag("catalog-${first.id}").assertIsDisplayed()
    }

    @Test
    fun comingBackFromTheCatalogueKeepsThePlaceInTheEditor() {
        val model = openEditor()
        openPicker("Workout C")
        model.closePicker()
        settle()

        rule.onNodeWithTag("exercise-picker").assertDoesNotExist()
        rule.onNodeWithTag("add-to-Workout C").assertIsDisplayed()
    }

    /** The chip [label] of one filter row: "Chest" is both an area and a muscle. */
    private fun inRow(row: String, label: String) = hasText(label) and hasAnyAncestor(hasTestTag(row))

    private fun settle() {
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
    }

    private fun SemanticsNodeInteraction.tap() {
        performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }
}

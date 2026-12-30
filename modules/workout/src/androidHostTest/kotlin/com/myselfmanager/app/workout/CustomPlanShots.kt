package com.myselfmanager.app.workout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Screenshots of your plan: the editor, the catalogue picker with its thumbnails, an exercise's
 * detail (animation, and offline), the Workout list and the player.
 * Images land in modules/workout/build/outputs/roborazzi.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
class CustomPlanShots {
    @get:Rule
    val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private lateinit var catalog: ExerciseCatalog

    @Before
    fun setUp() {
        catalog = CustomPlanFixtures.catalog()
        CustomPlanRegistry.clear()
        CustomPlanRegistry.reload(app.filesPath)
    }

    @After
    fun tearDown() {
        ExerciseGifs.install(null)
        CustomPlanRegistry.clear()
    }

    private fun saved(): CustomPlan = CustomPlanFixtures.plan(catalog).also { CustomPlanStore(app.filesPath).save(it) }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1600dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun editor() {
        CustomPlanFixtures.installGifs(app, online = false)
        val plan = saved()
        val model = PlanBuilderViewModel(app)
        model.editPlan()
        shot("my-plan-editor", thumbs = 3) {
            PlanEditor(model, onClose = {}, onSaved = {})
        }
    }

    /**
     * A workout's "⋯" menu open over the editor: lighter than the card, rounded, with an edge and
     * icons. The middle workout moves both ways. The menu is a popup, in its own window: the whole
     * screen is captured, not the root alone.
     */
    @Test
    fun editorMenu() {
        CustomPlanFixtures.installGifs(app, online = false)
        val plan = saved()
        val model = PlanBuilderViewModel(app)
        model.editPlan()
        rule.setContent {
            HealthSyncTheme {
                PlanEditor(model, onClose = {}, onSaved = {})
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("plan-editor").performScrollToNode(hasContentDescription("Options for Workout B"))
        rule.onNodeWithContentDescription("Options for Workout B").performClick()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        rule.onNodeWithTag("day-menu").assertExists()
        rule.onNodeWithText("Duplicate workout").assertExists()
        rule.onNodeWithText("Move up").assertExists()
        rule.onNodeWithText("Move down").assertExists()
        captureScreenRoboImage(File(dir, "my-plan-editor-menu.png"))
    }

    /** The workout's name is a field on its card: typed there, it is the new name. */
    @Test
    fun renameWorkoutOnItsCard() {
        CustomPlanFixtures.installGifs(app, online = false)
        val plan = saved()
        val model = PlanBuilderViewModel(app)
        model.editPlan()
        rule.setContent {
            HealthSyncTheme {
                PlanEditor(model, onClose = {}, onSaved = {})
            }
        }
        rule.waitForIdle()
        val day = plan.days[1]
        rule.onNodeWithTag("plan-editor").performScrollToNode(hasTestTag("day-name-${day.id}"))
        rule.onNodeWithTag("day-name-${day.id}").performTextReplacement("Legs")
        rule.waitForIdle()
        val draft = model.ui.value.draft!!
        assertEquals("Legs", draft.days[1].label)
        assertEquals(day.id, draft.days[1].id)
        assertEquals(plan.days.size, draft.days.size)
        assertTrue(model.ui.value.dirty)
        rule.onNodeWithContentDescription("Options for Legs").assertExists()
        assertTrue(model.save())
        assertEquals("Legs", CustomPlanStore(app.filesPath).find(plan.id)!!.days[1].label)
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1000dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun editorNew() {
        CustomPlanFixtures.installGifs(app, online = false)
        val model = PlanBuilderViewModel(app)
        model.editPlan()
        model.addDay()
        model.save()
        shot("my-plan-editor-new") {
            PlanEditor(model, onClose = {}, onSaved = {})
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1100dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun catalogScreen() {
        CustomPlanFixtures.installGifs(app, online = false)
        val plan = saved()
        val model = PlanBuilderViewModel(app)
        model.editPlan()
        model.openPicker(plan.days[0].id)
        model.setBodyPart("Chest")
        model.setEquipment("Dumbbells")
        val results = catalog.search(CatalogFilter(bodyPart = "Chest", equipment = "Dumbbells"))
        model.toggleSelected(results[1].id)
        model.toggleSelected(results[3].id)
        shot("catalog-filters", thumbs = 8) {
            PlanEditor(model, onClose = {}, onSaved = {})
        }
    }

    /** The choices of one filter, open over the catalogue; nothing picked yet. */
    @Test
    @Config(sdk = [33], qualifiers = "w360dp-h800dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun catalogFilterMenu() {
        CustomPlanFixtures.installGifs(app, online = false)
        val plan = saved()
        val model = PlanBuilderViewModel(app)
        model.editPlan()
        model.openPicker(plan.days[0].id)
        rule.setContent { HealthSyncTheme { PlanEditor(model, onClose = {}, onSaved = {}) } }
        rule.waitForIdle()
        rule.onNodeWithTag("filter-equipment").performClick()
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        rule.onNodeWithText("Kettlebell").assertExists()
        captureScreenRoboImage(File(dir, "catalog-filter-menu.png"))
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1100dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun catalogSearch() {
        CustomPlanFixtures.installGifs(app, online = false)
        val plan = saved()
        val model = PlanBuilderViewModel(app)
        model.editPlan()
        model.openPicker(plan.days[1].id)
        model.setQuery("squat")
        shot("catalog-search", thumbs = 6) {
            PlanEditor(model, onClose = {}, onSaved = {})
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1300dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun exerciseScreen() {
        CustomPlanFixtures.installGifs(app, online = true)
        shot("catalog-exercise") {
            CatalogExerciseDetail(catalog.byId("0047")!!, dayLabel = "Workout A", inDay = false, onAdd = {}, onClose = {})
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1300dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun exerciseOffline() {
        CustomPlanFixtures.installGifs(app, online = false)
        val exercise = catalog.byId("0534")!!
        shot("catalog-exercise-offline", thumbs = 1, waitFor = "gif-offline") {
            CatalogExerciseDetail(exercise, dayLabel = "Workout B", inDay = false, onAdd = {}, onClose = {})
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun playerMyPlan() {
        val cache = CustomPlanFixtures.installGifs(app, online = true)
        val plan = saved()
        runBlocking { cache.prefetch(plan.id, plan.gifs()) }
        val program = programById(plan.id)
        val start = LocalDate.parse("2026-11-16")
        val session = blankSession(start, 1, "Uforca1", program).copy(startedAt = "2026-11-16T18:00:00Z")
        shot("my-plan-player") {
            WorkoutScreen(
                state = WorkoutUi(
                    week = 1, day = "Uforca1", planId = program.id, planName = program.name, startDate = start, date = start,
                    phaseName = phaseFor(program, 1).name, session = session, page = "session", exerciseIndex = 0,
                ),
                onStart = {}, onFocus = {}, onToggle = { _, _ -> }, onBumpKg = { _, _, _ -> }, onBumpReps = { _, _, _ -> },
                onStopRest = {}, onFinish = {}, onBackToList = {},
            )
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun listMyPlan() {
        CustomPlanFixtures.installGifs(app, online = true)
        val plan = saved()
        val program = programById(plan.id)
        val start = LocalDate.parse("2026-11-16")
        shot("my-plan-list", thumbs = 0) {
            WorkoutScreen(
                state = WorkoutUi(
                    week = 1, day = "Uforca2", planId = program.id, planName = program.name, startDate = start, date = start,
                    phaseName = phaseFor(program, 1).name, session = blankSession(start, 1, "Uforca2", program), page = "list",
                ),
                onStart = {}, onFocus = {}, onToggle = { _, _ -> }, onBumpKg = { _, _, _ -> }, onBumpReps = { _, _, _ -> },
                onStopRest = {}, onFinish = {}, onBackToList = {},
            )
        }
    }

    /** Waits for [thumbs] thumbnails (decoded off the main thread) and for [waitFor], then captures. */
    private fun shot(name: String, thumbs: Int = 0, waitFor: String? = null, content: @Composable () -> Unit) {
        rule.setContent { HealthSyncTheme(content) }
        rule.waitForIdle()
        if (thumbs > 0) {
            rule.waitUntil(10_000) {
                Snapshot.sendApplyNotifications()
                rule.onAllNodesWithTag("catalog-thumb", useUnmergedTree = true).fetchSemanticsNodes().size >= thumbs
            }
        }
        if (waitFor != null) {
            rule.waitUntil(10_000) {
                Snapshot.sendApplyNotifications()
                rule.onAllNodesWithTag(waitFor, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
        }
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        // Coil decodes the GIFs on its own threads: give them a moment, then draw.
        Thread.sleep(600)
        rule.mainClock.advanceTimeBy(100)
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "$name.png"))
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

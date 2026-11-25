package com.myself.app.treino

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
import com.myself.app.platform.filesPath
import com.myself.app.ui.theme.HealthSyncTheme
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
 * Screenshots of "Criar o meu plano": the library section, the editor, the catalogue picker with
 * its thumbnails, an exercise's detail (animation, and offline), a plan of yours and its player.
 * Images land in shared/build/outputs/roborazzi.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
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
    @Config(sdk = [33], qualifiers = "w390dp-h1500dp-xhdpi", application = android.app.Application::class)
    fun planosVazio() {
        CustomPlanFixtures.installGifs(app, online = true)
        shot("meus-planos-vazio") { PlanLibrary(activeId = GYM_PLAN_ID, onOpen = {}, onBack = {}) }
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1500dp-xhdpi", application = android.app.Application::class)
    fun planosComOMeu() {
        CustomPlanFixtures.installGifs(app, online = true)
        val plan = saved()
        shot("meus-planos", thumbs = 1) { PlanLibrary(activeId = plan.id, onOpen = {}, onBack = {}) }
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1600dp-xhdpi", application = android.app.Application::class)
    fun editor() {
        CustomPlanFixtures.installGifs(app, online = false)
        val plan = saved()
        val model = PlanBuilderViewModel(app)
        model.edit(plan.id)
        model.setName("Força 3 dias")
        shot("meu-plano-editor", thumbs = 3) {
            PlanEditor(model, activeId = GYM_PLAN_ID, onClose = {}, onStart = { _, _ -> }, onSaved = {}, onDeleted = {})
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
        model.edit(plan.id)
        rule.setContent {
            HealthSyncTheme {
                PlanEditor(model, activeId = GYM_PLAN_ID, onClose = {}, onStart = { _, _ -> }, onSaved = {}, onDeleted = {})
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("plan-editor").performScrollToNode(hasContentDescription("Opções de Treino B"))
        rule.onNodeWithContentDescription("Opções de Treino B").performClick()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        rule.onNodeWithTag("day-menu").assertExists()
        rule.onNodeWithText("Duplicar treino").assertExists()
        rule.onNodeWithText("Subir").assertExists()
        rule.onNodeWithText("Descer").assertExists()
        captureScreenRoboImage(File(dir, "meu-plano-editor-menu.png"))
    }

    /** The workout's name is a field on its card: typed there, it is the new name. */
    @Test
    fun renameWorkoutOnItsCard() {
        CustomPlanFixtures.installGifs(app, online = false)
        val plan = saved()
        val model = PlanBuilderViewModel(app)
        model.edit(plan.id)
        rule.setContent {
            HealthSyncTheme {
                PlanEditor(model, activeId = GYM_PLAN_ID, onClose = {}, onStart = { _, _ -> }, onSaved = {}, onDeleted = {})
            }
        }
        rule.waitForIdle()
        val day = plan.days[1]
        rule.onNodeWithTag("plan-editor").performScrollToNode(hasTestTag("day-name-${day.id}"))
        rule.onNodeWithTag("day-name-${day.id}").performTextReplacement("Pernas")
        rule.waitForIdle()
        val draft = model.ui.value.draft!!
        assertEquals("Pernas", draft.days[1].label)
        assertEquals(day.id, draft.days[1].id)
        assertEquals(plan.days.size, draft.days.size)
        assertTrue(model.ui.value.dirty)
        rule.onNodeWithContentDescription("Opções de Pernas").assertExists()
        assertTrue(model.save())
        assertEquals("Pernas", CustomPlanStore(app.filesPath).find(plan.id)!!.days[1].label)
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1000dp-xhdpi", application = android.app.Application::class)
    fun editorNovo() {
        CustomPlanFixtures.installGifs(app, online = false)
        val model = PlanBuilderViewModel(app)
        model.newPlan()
        model.setName("Pernas e core")
        model.addDay()
        model.save()
        shot("meu-plano-editor-novo") {
            PlanEditor(model, activeId = GYM_PLAN_ID, onClose = {}, onStart = { _, _ -> }, onSaved = {}, onDeleted = {})
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1100dp-xhdpi", application = android.app.Application::class)
    fun catalogo() {
        CustomPlanFixtures.installGifs(app, online = false)
        val plan = saved()
        val model = PlanBuilderViewModel(app)
        model.edit(plan.id)
        model.openPicker(plan.days[0].id)
        model.setBodyPart("Peito")
        model.setEquipment("Halteres")
        val results = catalog.search(CatalogFilter(bodyPart = "Peito", equipment = "Halteres"))
        model.toggleSelected(results[1].id)
        model.toggleSelected(results[3].id)
        shot("catalogo-filtros", thumbs = 8) {
            PlanEditor(model, activeId = GYM_PLAN_ID, onClose = {}, onStart = { _, _ -> }, onSaved = {}, onDeleted = {})
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1100dp-xhdpi", application = android.app.Application::class)
    fun catalogoPesquisa() {
        CustomPlanFixtures.installGifs(app, online = false)
        val plan = saved()
        val model = PlanBuilderViewModel(app)
        model.edit(plan.id)
        model.openPicker(plan.days[1].id)
        model.setQuery("agachamento")
        shot("catalogo-pesquisa", thumbs = 6) {
            PlanEditor(model, activeId = GYM_PLAN_ID, onClose = {}, onStart = { _, _ -> }, onSaved = {}, onDeleted = {})
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1300dp-xhdpi", application = android.app.Application::class)
    fun exercicio() {
        CustomPlanFixtures.installGifs(app, online = true)
        shot("catalogo-exercicio") {
            CatalogExerciseDetail(catalog.byId("0047")!!, dayLabel = "Treino A", inDay = false, onAdd = {}, onClose = {})
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1300dp-xhdpi", application = android.app.Application::class)
    fun exercicioSemRede() {
        CustomPlanFixtures.installGifs(app, online = false)
        val exercise = catalog.byId("0534")!!
        shot("catalogo-exercicio-sem-rede", thumbs = 1, waitFor = "gif-offline") {
            CatalogExerciseDetail(exercise, dayLabel = "Treino B", inDay = false, onAdd = {}, onClose = {})
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1500dp-xhdpi", application = android.app.Application::class)
    fun planoMeu() {
        val cache = CustomPlanFixtures.installGifs(app, online = true)
        val plan = saved()
        runBlocking { cache.prefetch(plan.id, plan.gifs()) }
        shot("meu-plano-detalhe", thumbs = 0) {
            PlanDetail(program = programById(plan.id), active = false, onBack = {}, onStart = {}, onEdit = {})
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = android.app.Application::class)
    fun playerMeuPlano() {
        val cache = CustomPlanFixtures.installGifs(app, online = true)
        val plan = saved()
        runBlocking { cache.prefetch(plan.id, plan.gifs()) }
        val program = programById(plan.id)
        val start = LocalDate.parse("2026-11-16")
        val session = blankSession(start, 1, "Uforca1", false, program).copy(startedAt = "2026-11-16T18:00:00Z")
        shot("meu-plano-player") {
            TreinoScreen(
                state = TreinoUi(
                    week = 1, day = "Uforca1", planId = program.id, planName = program.name, startDate = start, date = start,
                    phaseName = phaseFor(program, 1).name, session = session, page = "sessao", exerciseIndex = 0,
                ),
                onStart = {}, onFocus = {}, onToggle = { _, _ -> }, onBumpKg = { _, _, _ -> }, onBumpReps = { _, _, _ -> },
                onLight = {}, onStopRest = {}, onFinish = {}, onBackToList = {},
            )
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = android.app.Application::class)
    fun listaMeuPlano() {
        CustomPlanFixtures.installGifs(app, online = true)
        val plan = saved()
        val program = programById(plan.id)
        val start = LocalDate.parse("2026-11-16")
        shot("meu-plano-lista", thumbs = 0) {
            TreinoScreen(
                state = TreinoUi(
                    week = 1, day = "Uforca2", planId = program.id, planName = program.name, startDate = start, date = start,
                    phaseName = phaseFor(program, 1).name, session = blankSession(start, 1, "Uforca2", false, program), page = "lista",
                ),
                onStart = {}, onFocus = {}, onToggle = { _, _ -> }, onBumpKg = { _, _, _ -> }, onBumpReps = { _, _, _ -> },
                onLight = {}, onStopRest = {}, onFinish = {}, onBackToList = {},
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

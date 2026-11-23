package com.myself.app.treino

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import com.myself.app.platform.filesPath
import com.myself.app.ui.theme.HealthSyncTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * "Criar o meu plano" from the plan library to the first workout: create, pick exercises with the
 * filters and the search, set sets, reps, time and rest, save, start it, train and finish.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h900dp-xhdpi", application = android.app.Application::class)
class CustomPlanFlowTest {
    @get:Rule
    val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Before
    fun setUp() {
        CustomPlanFixtures.catalog()
        CustomPlanFixtures.installGifs(app, online = true)
    }

    @After
    fun tearDown() {
        ExerciseGifs.install(null)
        CustomPlanRegistry.clear()
    }

    /** The editor's model: the same instance TreinoScreen gets from the activity's ViewModelStore. */
    private var builder: PlanBuilderViewModel? = null

    @Composable
    private fun Host(model: TreinoViewModel) {
        val ui by model.ui.collectAsState()
        val context = app
        builder = viewModel { PlanBuilderViewModel(context) }
        HealthSyncTheme {
            TreinoScreen(
                state = ui,
                onStart = model::comecar,
                onFocus = model::focar,
                onToggle = model::toggleSet,
                onBumpKg = model::bumpKg,
                onBumpReps = model::bumpReps,
                onLight = model::setLight,
                onStopRest = model::stopRest,
                onFinish = model::finish,
                onBackToList = model::voltarLista,
                onOpenPlans = model::mostrarPlanos,
                onOpenDetail = model::abrirPlano,
                onStartPlan = model::comecarPlano,
                onPickWorkout = model::escolherTreino,
                onOpenEditor = model::abrirEditor,
                onPlansChanged = model::refreshPlan,
            )
        }
    }

    private fun settle() {
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
    }

    private fun SemanticsNodeInteraction.tap() {
        performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    @Test
    fun createPickSaveStartAndTrain() {
        val model = TreinoViewModel(app)
        rule.setContent { Host(model) }
        model.mostrarPlanos()
        settle()

        // Library → "Criar plano".
        rule.onNodeWithTag("create-plan").tap()
        assertEquals("editor", model.ui.value.page)
        rule.onNodeWithText("Novo plano").assertExists()

        // A name, and a second workout next to the "Treino A" a new plan starts with.
        rule.onNodeWithTag("plan-name").performTextInput("Força 2 dias")
        rule.onNodeWithText("Treino A").assertExists()
        rule.onNodeWithTag("plan-editor").performScrollToNode(hasTestTag("add-day"))
        rule.onNodeWithTag("add-day").tap()
        rule.onNodeWithTag("plan-editor").performScrollToNode(hasText("Treino B"))
        rule.onNodeWithText("Treino B").assertExists()

        // Treino A: chest exercises with a barbell, two ticked and added together.
        rule.onNodeWithTag("plan-editor").performScrollToNode(hasTestTag("add-to-Treino A"))
        rule.onNodeWithTag("add-to-Treino A").tap()
        rule.onNodeWithTag("exercise-picker").assertExists()
        rule.onNodeWithTag("filter-zona").performScrollToNode(hasText("Peito"))
        rule.onNodeWithText("Peito").tap()
        rule.onNodeWithTag("filter-material").performScrollToNode(hasText("Barra"))
        rule.onNodeWithText("Barra").tap()
        val chestWithBar = Catalog.peek()!!.search(CatalogFilter(bodyPart = "Peito", equipment = "Barra"))
        rule.onNodeWithText("${chestWithBar.size} de 1 324 exercícios").assertExists()
        rule.onNodeWithTag("catalog-search").performTextInput("bench press")
        settle()
        rule.onNodeWithContentDescription("Escolher Barbell bench press").tap()
        rule.onNodeWithTag("catalog-list").performScrollToNode(hasContentDescription("Escolher Barbell incline bench press"))
        rule.onNodeWithContentDescription("Escolher Barbell incline bench press").tap()
        rule.onNodeWithText("Adicionar 2 ao Treino A").assertExists()
        rule.onNodeWithTag("add-selected").tap()
        val draft = { builder!!.ui.value.draft!! }
        assertEquals(listOf("0025", "0047"), draft().days[0].items.map { it.exerciseId })

        // Sets, reps and rest of the bench press.
        rule.onNodeWithTag("item-0025").tap()
        rule.onNodeWithTag("item-sheet").assertExists()
        rule.onNodeWithContentDescription("Mais uma série").tap()
        rule.onNodeWithTag("item-reps").performTextReplacement("6-8")
        rule.onNodeWithText("2 min").tap()
        rule.onNodeWithTag("item-note").performTextInput("Pausa no peito")
        settle()
        // The time it takes follows the dose: 4 × 6–8 with 2 min rests.
        rule.onNodeWithTag("item-preview").assertExists()
        rule.onNodeWithText("4 × 6–8 · descanso 2 min").assertExists()
        rule.onNodeWithTag("item-ok").tap()
        val bench = draft().days[0].items.first()
        assertEquals(4, bench.sets)
        assertEquals("6–8", bench.reps)
        assertEquals("2 min", bench.rest)
        assertEquals("Pausa no peito", bench.note)

        // Treino B: a plank from the search, through its detail, done against the clock.
        rule.onNodeWithTag("plan-editor").performScrollToNode(hasTestTag("add-to-Treino B"))
        rule.onNodeWithTag("add-to-Treino B").tap()
        rule.onNodeWithTag("catalog-search").performTextInput("weighted front plank")
        settle()
        rule.onNodeWithTag("catalog-2135").tap()
        rule.onNodeWithTag("catalog-detail").assertExists()
        rule.onNodeWithText("Adicionar ao Treino B").assertExists()
        rule.onNodeWithTag("detail-add").tap()
        rule.onNodeWithContentDescription("Weighted front plank: já está no Treino B").assertExists()
        rule.onNodeWithContentDescription("Fechar").tap()
        rule.onNodeWithTag("plan-editor").performScrollToNode(hasTestTag("item-2135"))
        rule.onNodeWithTag("item-2135").tap()
        rule.onNodeWithTag("item-reps").performTextReplacement("30s por lado")
        rule.onNodeWithTag("item-ok").tap()
        val plank = draft().days[1].items.single()
        assertEquals("30 s por lado", plank.reps)
        assertTrue(plank.toPlanExercise().timed)

        // Save, then start it today.
        rule.onNodeWithTag("plan-save").tap()
        val saved = CustomPlanStore(app.filesPath).live().single()
        assertEquals("Força 2 dias", saved.name)
        assertEquals(listOf("Treino A", "Treino B"), saved.days.map { it.label })
        rule.onNodeWithTag("plan-start").tap()
        rule.onNodeWithText("Começar").tap()
        val ui = model.ui.value
        assertEquals(saved.id, ui.planId)
        assertEquals("Força 2 dias", ui.planName)
        assertEquals("lista", ui.page)
        assertEquals(saved.id, TreinoStore(app.filesPath).readActive()?.planId)
        assertTrue(ui.session.exercises.isNotEmpty())
        // Nothing done yet: the first workout is suggested, and any other is one tap away.
        assertEquals(saved.days[0].id, ui.day)

        // The workout: the Treino list reads the plan of yours.
        rule.onNodeWithText("Força 2 dias").assertExists()
        rule.onNodeWithTag("treino-escolha").assertExists()
        rule.onNodeWithText("Treino B").tap()
        assertEquals(saved.days[1].id, model.ui.value.day)
        assertEquals("lista", model.ui.value.page)
        assertEquals(listOf("2135"), model.ui.value.session.exercises.map { it.id })
        model.comecar()
        settle()
        assertEquals("sessao", model.ui.value.page)
        val session = model.ui.value.session
        assertEquals(saved.id, session.planId)
        val day = saved.days.first { it.id == session.day }
        assertEquals(day.items.map { it.exerciseId }, session.exercises.map { it.id })
        assertEquals(day.items.map { it.sets }, session.exercises.map { it.sets.size })
        session.exercises.forEachIndexed { index, exercise -> exercise.sets.indices.forEach { model.toggleSet(index, it) } }
        model.finish(false)
        settle()
        val stored = TreinoStore(app.filesPath).list().single { it.finishedAt != null }
        assertEquals(saved.id, stored.planId)
        assertEquals("Força 2 dias", stored.planName)
        // A timed set saves its seconds, both sides together.
        assertEquals(saved.days[1].id, day.id)
        assertEquals(60, stored.exercises.single().sets.first().seconds)
        assertNotNull(stored.finishedAt)

        // The animations of the plan were fetched for training without internet.
        rule.waitUntil(5_000) { ExerciseGifs.cache(app).readiness(saved.gifs()).complete }
    }
}

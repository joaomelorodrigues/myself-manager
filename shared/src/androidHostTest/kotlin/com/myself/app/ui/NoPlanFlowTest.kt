package com.myself.app.ui

import android.app.AlarmManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.export.LisbonTime
import com.myself.app.notify.ReminderScheduler
import com.myself.app.notify.nextTrainingReminder
import com.myself.app.nutri.activeGymDays
import com.myself.app.platform.filesPath
import com.myself.app.treino.ActivePlan
import com.myself.app.treino.CustomPlanFixtures
import com.myself.app.treino.CustomPlanRegistry
import com.myself.app.treino.CustomPlanStore
import com.myself.app.treino.ExerciseGifs
import com.myself.app.treino.GYM_PLAN_ID
import com.myself.app.treino.HOME_PLAN_ID
import com.myself.app.treino.PlanBuilderViewModel
import com.myself.app.treino.TreinoSession
import com.myself.app.treino.TreinoStore
import com.myself.app.treino.TreinoViewModel
import com.myself.app.treino.hasPlan
import com.myself.app.ui.theme.HealthSyncTheme
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A fresh install has no plan: Treino suggests making it ("Criar plano", the editor); no workout
 * reminder, no gym days. Once saved there is one plan, always the one trained, edited from the top
 * of Treino. There are no ready-made plans. The real AppShell is drawn, as after onboarding; the
 * images land in shared/build/outputs/roborazzi.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class NoPlanFlowTest {
    @get:Rule
    val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    /** The editor's model: the same instance AppShell and TreinoScreen get from the activity. */
    private var builder: PlanBuilderViewModel? = null

    @Before
    fun setUp() {
        CustomPlanFixtures.catalog()
        CustomPlanFixtures.installGifs(app, online = false)
    }

    @After
    fun tearDown() {
        ExerciseGifs.install(null)
        CustomPlanRegistry.clear()
    }

    @Composable
    private fun Shell(model: TreinoViewModel) {
        val ui by model.ui.collectAsState()
        val context = app
        builder = viewModel { PlanBuilderViewModel(context) }
        HealthSyncTheme {
            AppShell(
                health = UiState(),
                treino = ui,
                onStartWorkout = model::comecar,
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
                onFocus = model::focar,
                onToggle = model::toggleSet,
                onBumpKg = model::bumpKg,
                onBumpReps = model::bumpReps,
                onLight = model::setLight,
                onStopRest = model::stopRest,
                onPauseRest = model::pauseRest,
                onFinish = model::finish,
                onBackToList = model::voltarLista,
                onPickWorkout = model::escolherTreino,
                onClearTreinoBanner = model::clearBanner,
                onOpenEditor = model::abrirEditor,
                onPlansChanged = model::refreshPlan,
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

    @Test
    fun aFreshInstallStartsWithNoPlanAndTreinoSuggestsMakingOne() {
        val model = TreinoViewModel(app)
        assertFalse(model.ui.value.hasPlan)
        assertNull(TreinoStore(app.filesPath).readActive())
        rule.setContent { Shell(model) }
        settle()
        // Hoje has no workout card: the workout lives in Treino.
        rule.onNodeWithTag("no-plan").assertDoesNotExist()
        rule.onNodeWithContentDescription("Começar treino").assertDoesNotExist()
        shot("app-hoje-sem-plano")

        rule.onNodeWithContentDescription("Treino").tap()
        rule.onNodeWithTag("treino-no-plan").assertExists()
        rule.onNodeWithText("Cria o teu plano de treino").assertExists()
        rule.onNodeWithContentDescription("Começar treino").assertDoesNotExist()
        // Only "Criar plano": there are no ready-made plans to offer, nor a list of plans.
        rule.onNodeWithTag("no-plan-library").assertDoesNotExist()
        shot("app-treino-sem-plano")

        // "Criar plano": the editor, on a new plan.
        rule.onNodeWithTag("no-plan-create").tap()
        assertEquals("editor", model.ui.value.page)
        val draft = builder!!.ui.value.draft
        assertNotNull(draft)
        assertFalse(builder!!.ui.value.stored)
        rule.onNodeWithText("O teu plano").assertExists()
        shot("app-treino-criar-plano")
    }

    @Test
    fun yourPlanIsAlwaysTheOneTrained() {
        val plan = CustomPlanFixtures.plan().also { CustomPlanStore(app.filesPath).save(it) }
        // An old phone that still names a ready-made plan (or none): your plan takes its place.
        TreinoStore(app.filesPath).writeActive(ActivePlan(GYM_PLAN_ID, LisbonTime.today().toString()))
        val model = TreinoViewModel(app)
        assertEquals(plan.id, model.ui.value.planId)
        assertEquals(plan.id, TreinoStore(app.filesPath).readActive()?.planId)
        rule.setContent { Shell(model) }
        settle()
        rule.onNodeWithContentDescription("Treino").tap()
        rule.onNodeWithTag("treino-no-plan").assertDoesNotExist()
        rule.onNodeWithContentDescription("Começar treino").assertExists()
        // No plan to see, change or start: only "Editar plano".
        rule.onNodeWithContentDescription("Ver plano").assertDoesNotExist()
        rule.onNodeWithContentDescription("Mudar de plano").assertDoesNotExist()
        rule.onNodeWithTag("treino-editar").assertExists()
        // The suggested workout is the first, as nothing was done yet.
        assertEquals(plan.days.first().id, model.ui.value.day)
        // Nothing trained this week: no gym days for nutrition yet.
        assertTrue(activeGymDays(app).isEmpty())
        shot("app-treino-o-teu-plano")
    }

    @Test
    fun editarPlanoOpensYourPlanAndSavingGoesBackToTreino() {
        val plan = CustomPlanFixtures.plan().also { CustomPlanStore(app.filesPath).save(it) }
        val model = TreinoViewModel(app)
        rule.setContent { Shell(model) }
        settle()
        rule.onNodeWithContentDescription("Treino").tap()
        rule.onNodeWithTag("treino-editar").tap()
        assertEquals("editor", model.ui.value.page)
        assertEquals(plan.id, builder!!.ui.value.draft?.id)
        assertTrue(builder!!.ui.value.stored)
        // Unchanged: nothing to save, the X goes back.
        rule.onNodeWithTag("plan-save").assertDoesNotExist()
        rule.onNodeWithContentDescription("Fechar").tap()
        assertEquals("lista", model.ui.value.page)

        // A changed name for a workout: "Guardar" saves it and Treino shows it at once.
        rule.onNodeWithTag("treino-editar").tap()
        builder!!.updateDay(plan.days[0].id, "Peito", easy = false)
        settle()
        rule.onNodeWithTag("plan-save").tap()
        assertEquals("lista", model.ui.value.page)
        assertEquals("Peito", CustomPlanStore(app.filesPath).find(plan.id)!!.days[0].label)
        // On the workout's chip and on its card.
        assertEquals(2, rule.onAllNodesWithText("Peito").fetchSemanticsNodes().size)
        assertEquals(plan.id, model.ui.value.planId)
    }

    @Test
    fun aWorkoutAskedForWithoutAPlanShowsTheChoice() {
        // A reminder tapped, or "Criar plano" in Progresso.
        val model = TreinoViewModel(app)
        model.comecar()
        assertEquals("lista", model.ui.value.page)
        assertNull(model.ui.value.planId)
        assertTrue(model.ui.value.session.exercises.isEmpty())
    }

    @Test
    fun noPlanMeansNoWorkoutRemindersAndNoGymDays() {
        TreinoViewModel(app)
        assertTrue(activeGymDays(app).isEmpty())
        val now = LocalDateTime(LisbonTime.today(), LocalTime(9, 0))
        assertNull(nextTrainingReminder(TreinoStore(app.filesPath).readActive(), now, 18, 0))
        assertFalse(ReminderScheduler.stillWanted(app, ReminderScheduler.ACTION_TRAIN))
        assertFalse(ReminderScheduler.stillWanted(app, ReminderScheduler.ACTION_MORNING))
        ReminderScheduler.reschedule(app)
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
            .mapNotNull { shadowOf(it.operation).savedIntent.action }
        assertFalse(alarms.toString(), ReminderScheduler.ACTION_TRAIN in alarms || ReminderScheduler.ACTION_MORNING in alarms)
        // A ready-made plan brings none; a plan of yours does.
        TreinoStore(app.filesPath).writeActive(ActivePlan(GYM_PLAN_ID, LisbonTime.today().toString()))
        assertNull(nextTrainingReminder(TreinoStore(app.filesPath).readActive(), now, 18, 0))
        CustomPlanFixtures.activate(app, CustomPlanFixtures.plan(), LisbonTime.today())
        assertNotNull(nextTrainingReminder(TreinoStore(app.filesPath).readActive(), now, 18, 0))
    }

    @Test
    fun anUpdatedPhoneWithWorkoutsKeepsItsPlanOfYours() {
        // Saved by the app before "no plan" existed: workouts on the phone, no active-plan file.
        val plan = CustomPlanFixtures.plan().also { CustomPlanStore(app.filesPath).save(it) }
        val store = TreinoStore(app.filesPath)
        store.save(TreinoSession(date = "2026-11-09", week = 1, day = "Uforca1", planId = plan.id, planName = plan.name, finishedAt = "2026-11-09T19:00:00Z"))
        val model = TreinoViewModel(app)
        assertEquals(plan.id, model.ui.value.planId)
        assertEquals(plan.id, store.readActive()?.planId)
        // The next workout is suggested: after Treino A comes Treino B (unless one was started today).
        assertEquals("Uforca2", model.ui.value.day)
    }

    @Test
    fun anUpdatedPhoneThatTrainedAReadyMadePlanHasNoPlan() {
        val store = TreinoStore(app.filesPath)
        store.save(TreinoSession(date = "2026-11-09", week = 1, day = "EA", planId = HOME_PLAN_ID, planName = "Casa", finishedAt = "2026-11-09T19:00:00Z"))
        val model = TreinoViewModel(app)
        assertNull(model.ui.value.planId)
        // Its workouts stay in the history.
        assertEquals(1, model.ui.value.history.size)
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

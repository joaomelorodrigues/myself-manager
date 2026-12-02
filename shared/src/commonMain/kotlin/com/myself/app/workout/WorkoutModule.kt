package com.myself.app.workout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myself.app.export.LisbonTime
import com.myself.app.modules.AppModule
import com.myself.app.modules.ModuleController
import com.myself.app.notify.ReminderScheduler
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.appContext
import com.myself.app.resources.Res
import com.myself.app.resources.ic_fitness
import com.myself.app.ui.DayRow
import com.myself.app.ui.WeekMarks
import com.myself.app.ui.theme.Lime

/**
 * Workout as a module: the plan, the sessions and Progress, with the week's trained days on Home,
 * the workout in "Your day" and its reminders (training day, next workout, end of rest).
 *
 * The sessions, the active plan and your plans stay in the backup's own fields (their restore
 * depends on the file's version), so this module has no [backup] of its own; they are kept with
 * it off all the same. The watch goes on with its copy of the plan, and a workout done on it is
 * still saved on the phone.
 */
object WorkoutModule : AppModule {
    override val id = "workout"
    override val title = "Workout"
    override val summary = "Your plan, sessions and progress"
    override val icon = Res.drawable.ic_fitness
    override val tint = Lime
    override val hidesNavBar = false
    override val takesShares = false
    override val backup = null
    override val reminders = setOf(ReminderScheduler.ACTION_TRAIN, ReminderScheduler.ACTION_MORNING, ReminderScheduler.ACTION_REST)

    @Composable
    override fun controller(): ModuleController = workoutModel()

    @Composable
    override fun moreNote(): String? = null

    @Composable
    override fun Screen(onClose: () -> Unit) = WorkoutTab()

    /** The week's trained days: with a plan, or once something was trained this week. */
    @Composable
    override fun HomeCard(open: () -> Unit) {
        val state by workoutModel().ui.collectAsStateWithLifecycle()
        val week = weekOnHome(state)
        if (week.isNotEmpty()) WeekMarks(week)
    }

    /** The workout, once one was started or done today. */
    @Composable
    override fun todayRows(): List<DayRow> {
        val state by workoutModel().ui.collectAsStateWithLifecycle()
        return workoutToday(state, LisbonTime.today().toString())
    }
}

/** The Workout model: one for the whole app, so Home, Workout, Progress and the reminders see the same session. */
@Composable
fun workoutModel(): WorkoutViewModel {
    val context = LocalPlatformContext.current.appContext
    return viewModel { WorkoutViewModel(context) }
}

/** Without a plan the week shows only once something was trained this week. */
internal fun weekOnHome(state: WorkoutUi): List<WeekDot> {
    val hasPlan = state.planId?.let { findProgram(it) } != null
    return weekStrip(LisbonTime.today(), state.history, hasPlan = hasPlan)
        .takeIf { dots -> hasPlan || dots.any { it.state == "done" } }
        .orEmpty()
}

/** No weekday is a training day: the workout joins the day when you start one. */
internal fun workoutToday(state: WorkoutUi, day: String): List<DayRow> {
    if (state.planId?.let { findProgram(it) } == null) return emptyList()
    val done = state.history.any { it.finishedAt != null && it.date == day } ||
        (state.session.finishedAt != null && state.session.date == day)
    val started = state.session.startedAt != null && state.session.date == day
    return if (done || started) listOf(DayRow("Workout", done)) else emptyList()
}

/** The Workout page: the plan's workouts, the session, the summary and the plan editor. */
@Composable
fun WorkoutTab() {
    val model = workoutModel()
    val state by model.ui.collectAsStateWithLifecycle()
    WorkoutScreen(
        state = state,
        onStart = model::startWorkout,
        onFocus = model::focusExercise,
        onToggle = model::toggleSet,
        onBumpKg = model::bumpKg,
        onBumpReps = model::bumpReps,
        onLight = model::setLight,
        onStopRest = model::stopRest,
        onPauseRest = model::pauseRest,
        onFinish = model::finish,
        onCancel = model::cancelWorkout,
        onResume = model::resumeWorkout,
        onAddSet = model::addSet,
        onSkip = model::skipExercise,
        onAddRest = model::addRest,
        onNotes = model::setNotes,
        onStartWork = model::startWork,
        onPauseWork = model::pauseWork,
        onStopWork = model::stopWork,
        onBackToList = model::backToList,
        onPickWorkout = model::chooseWorkout,
        onOpenEditor = model::openEditor,
        onPlansChanged = model::refreshPlan,
    )
}

/** Progress: what was trained, against the plan. [onStarted] follows a workout started from here. */
@Composable
fun ProgressTab(onStarted: () -> Unit) {
    val model = workoutModel()
    val state by model.ui.collectAsStateWithLifecycle()
    ProgressScreen(
        history = state.history,
        program = state.planId?.let { findProgram(it) },
        start = state.startDate,
        onStart = {
            model.startWorkout()
            onStarted()
        },
    )
}

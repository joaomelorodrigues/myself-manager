package com.myself.app.workout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myself.app.export.LisbonTime
import com.myself.app.modules.AppModule
import com.myself.app.modules.ModuleController
import com.myself.app.modules.moduleSwitches
import com.myself.app.modules.nasProblem
import com.myself.app.notify.ReminderScheduler
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.PlatformBackHandler
import com.myself.app.platform.appContext
import com.myself.app.resources.Res
import com.myself.app.resources.ic_fitness
import com.myself.app.ui.AppEvents
import com.myself.app.ui.DayRow
import com.myself.app.ui.theme.HomeIcon
import com.myself.app.ui.theme.HomeItem
import com.myself.app.ui.theme.Lime

/**
 * Workout as a module: the plan, the sessions and Progress (opened from Workout's page), with its
 * card and the week's trained days on Home, the workout in "Your day", its notes ("plan changed"),
 * its reminders (training day, next workout, end of rest) and its folder on the NAS ([WorkoutNas]).
 *
 * The sessions, the active plan and your plans stay in the backup's own fields (their restore
 * depends on the file's version), so this module has no [backup] of its own; they are kept with
 * it off all the same. The watch goes on with its copy of the plan, and a workout done on it is
 * still saved on the phone; it goes to the NAS once Workout is back on.
 */
object WorkoutModule : AppModule {
    override val id = "workout"
    override val title = "Workout"
    override val summary = "Your plan, sessions and progress"
    override val icon = Res.drawable.ic_fitness
    override val tint = Lime
    override val takesShares = false
    override val backup = WorkoutBackupSection
    override val reminders = WorkoutReminders.all
    override val nas = WorkoutNas
    override val hasSettings = true

    @Composable
    override fun controller(): ModuleController = workoutModel()

    /** Workout, or Progress over it; Progress goes back to Workout, Workout back Home. */
    @Composable
    override fun Screen(onClose: () -> Unit, onSettings: () -> Unit) {
        val state by workoutModel().ui.collectAsStateWithLifecycle()
        var progress by rememberSaveable { mutableStateOf(false) }
        // A workout started meanwhile (a reminder tapped) shows over Progress.
        LaunchedEffect(state.page) { if (state.page == "session") progress = false }
        if (progress) {
            PlatformBackHandler { progress = false }
            ProgressTab(onStarted = { progress = false }, onClose = { progress = false })
        } else {
            WorkoutTab(onClose = onClose, onProgress = { progress = true }, onSettings = onSettings)
        }
    }

    @Composable
    override fun Settings() = WorkoutSettings()

    /**
     * The next workout, the one under way or the one done today, and what kept sessions off the
     * NAS; below it, the week's trained days.
     */
    @Composable
    override fun HomeCard(open: () -> Unit) {
        val state by workoutModel().ui.collectAsStateWithLifecycle()
        val card = workoutCard(state, LisbonTime.today().toString())
        HomeItem(
            label = card.label,
            title = card.title,
            detail = card.detail,
            onClick = open,
            modifier = Modifier.testTag("home-workout"),
            leading = { HomeIcon(icon, tint) },
            problem = nasProblem(this),
        )
        val week = weekOnHome(state)
        if (week.isNotEmpty()) WeekMarks(week)
    }

    /** The workout, once one was started or done today. */
    @Composable
    override fun todayRows(): List<DayRow> {
        val state by workoutModel().ui.collectAsStateWithLifecycle()
        return workoutToday(state, LisbonTime.today().toString())
    }

    /** The workout's notes (lighter session, plan changed, NAS restore), not over a session or its summary. */
    @Composable
    override fun note(): String? {
        val state by workoutModel().ui.collectAsStateWithLifecycle()
        return state.banner?.takeIf { state.page != "summary" && state.page != "session" && !state.showSummary }
    }

    /** A workout done on the watch shows on its page; a workout reminder tapped starts or resumes it. */
    @Composable
    override fun AppEffects(open: () -> Unit) {
        val context = LocalPlatformContext.current
        val workout = workoutModel()
        LaunchedEffect(workout) {
            AppEvents.workoutFromWatch.collect { (date, day) -> workout.fromWatch(date, day) }
        }
        LaunchedEffect(workout) {
            AppEvents.openWorkout.collect {
                // A reminder from before Workout was turned off opens nothing.
                if (!context.moduleSwitches().isOn(id)) return@collect
                if (canResume(workout.ui.value.session)) workout.resumeWorkout() else workout.startWorkout()
                open()
            }
        }
    }
}

/** Workout's card on Home. */
internal data class WorkoutCard(val label: String, val title: String, val detail: String)

/** The workout under way or done on [day] (ISO), else the next one; a way to make the plan without one. */
internal fun workoutCard(state: WorkoutUi, day: String): WorkoutCard {
    val program = state.planId?.let { findProgram(it) }
        ?: return WorkoutCard("Workout", "No plan yet", "Create your plan and train it here")
    fun label(id: String) = program.days.firstOrNull { it.id == id }?.label ?: program.name
    val session = state.session
    val doneToday = state.history.lastOrNull { it.finishedAt != null && it.date == day }
        ?: session.takeIf { it.finishedAt != null && it.date == day }
    return when {
        session.startedAt != null && session.finishedAt == null && session.date == day ->
            WorkoutCard("Workout · under way", label(session.day), "Tap to carry on")
        doneToday != null -> WorkoutCard("Workout · done today", label(doneToday.day), program.name)
        else -> WorkoutCard("Workout · next", label(state.day), program.name)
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

/**
 * The Workout page: the plan's workouts, the session, the summary and the plan editor. [onProgress]
 * opens Progress, [onSettings] Workout's settings and [onClose] leaves, all from beside its title.
 */
@Composable
fun WorkoutTab(onClose: (() -> Unit)? = null, onProgress: (() -> Unit)? = null, onSettings: (() -> Unit)? = null) {
    val model = workoutModel()
    val state by model.ui.collectAsStateWithLifecycle()
    // The summary goes back to the plan's workouts.
    PlatformBackHandler(enabled = state.page == "summary") { model.backToList() }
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
        onProgress = onProgress,
        onSettings = onSettings,
        onClose = onClose,
    )
}

/**
 * Progress: what was trained, against the plan. [onStarted] follows a workout started from here;
 * [onClose] goes back to Workout.
 */
@Composable
fun ProgressTab(onStarted: () -> Unit, onClose: (() -> Unit)? = null) {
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
        onClose = onClose,
    )
}

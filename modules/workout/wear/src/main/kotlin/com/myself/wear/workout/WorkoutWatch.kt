package com.myself.wear.workout

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.wear.compose.navigation.composable
import com.myself.app.wearlink.WearPlan
import com.myself.wear.core.Lisbon
import com.myself.wear.core.WatchModule
import com.myself.wear.core.WatchStatus
import com.myself.wear.core.watchViewModel
import com.myself.wear.workout.ui.DayScreen
import com.myself.wear.workout.ui.ExerciseScreen
import com.myself.wear.workout.ui.ExercisesScreen
import com.myself.wear.workout.ui.HomeScreen
import com.myself.wear.workout.ui.SessionActions
import com.myself.wear.workout.ui.SessionScreen
import com.myself.wear.workout.ui.SummaryScreen

/**
 * Workout on the watch. Its first screen lists the plan's workouts; then a workout (→ an exercise)
 * → the workout: its exercises as a checklist ⇄ the one you picked → the summary. Swiping right goes back;
 * leaving the workout screen keeps the workout running (its first screen offers to continue it).
 */
object WorkoutWatch : WatchModule {
    override val id = "workout"
    override val title = "Workout"
    override val icon = R.drawable.ic_nav_workout
    override val route = HOME

    /** Its first screen. A constant: inside [screens], `route` would be the graph builder's. */
    private const val HOME = "workout"
    private const val SESSION = "workout/session"
    private const val LIST = "workout/exercises"
    private const val SUMMARY = "workout/summary"
    private const val HOW = "workout/how"

    override fun init(context: Context) {
        WorkoutEngine.init(context)
        WatchGifs.init(context)
    }

    @Composable
    override fun status(): WatchStatus? {
        val vm = watchViewModel<WorkoutViewModel>()
        val home by vm.home.collectAsStateWithLifecycle()
        val workout by vm.workout.collectAsStateWithLifecycle()
        val finished by vm.finished.collectAsStateWithLifecycle()
        val now by vm.now.collectAsStateWithLifecycle()
        return workoutStatus(home.plan, workout, finished, Lisbon.today(now))
    }

    /**
     * Asks once to show notifications (the workout's icon on the watch face is one), goes
     * straight back into a workout left running (the app was closed or restarted), and keeps the
     * screen on while a workout is under way.
     */
    @Composable
    override fun AppEffects(nav: NavHostController) {
        val running by WorkoutEngine.workout.collectAsStateWithLifecycle()
        KeepScreenOnWhile(running != null)
        val context = LocalContext.current
        var asked by rememberSaveable { mutableStateOf(false) }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            WorkoutService.refresh(context)
        }
        LaunchedEffect(Unit) {
            if (!asked && Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                asked = true
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (WorkoutEngine.workout.value != null) {
                nav.navigate(HOME)
                nav.navigate(SESSION)
            }
        }
    }

    override fun NavGraphBuilder.screens(nav: NavHostController) {
        composable(HOME) {
            val vm = watchViewModel<WorkoutViewModel>()
            val home by vm.home.collectAsStateWithLifecycle()
            val workout by vm.workout.collectAsStateWithLifecycle()
            val finished by vm.finished.collectAsStateWithLifecycle()
            val now by vm.now.collectAsStateWithLifecycle()
            val today = Lisbon.today(now)
            val rows = remember(home.plan, finished, today) { home.plan?.let { dayRows(it, finished, today) }.orEmpty() }
            HomeScreen(
                state = home,
                rows = rows,
                workout = workout,
                finished = finished,
                today = today,
                onContinue = { nav.navigate(SESSION) },
                onDay = { id -> if (workout?.dayId == id) nav.navigate(SESSION) else nav.navigate("workout/day/${Uri.encode(id)}") },
                onRefresh = vm::refresh,
            )
        }
        composable("workout/day/{id}") { entry ->
            val vm = watchViewModel<WorkoutViewModel>()
            val home by vm.home.collectAsStateWithLifecycle()
            val workout by vm.workout.collectAsStateWithLifecycle()
            val day = home.plan?.days?.firstOrNull { it.id == entry.arguments?.getString("id") }
            if (day == null) {
                LaunchedEffect(Unit) { nav.popBackStack() }
                return@composable
            }
            DayScreen(
                day = day,
                otherInProgress = workout != null && workout?.dayId != day.id,
                onStart = {
                    if (workout == null) vm.start(day)
                    nav.navigate(SESSION) { popUpTo(HOME) }
                },
                onExercise = { exercise -> nav.navigate("workout/exercise/${Uri.encode(day.id)}/${Uri.encode(exercise.id)}") },
            )
        }
        composable("workout/exercise/{day}/{id}") { entry ->
            val vm = watchViewModel<WorkoutViewModel>()
            val home by vm.home.collectAsStateWithLifecycle()
            val exercise = home.plan?.days
                ?.firstOrNull { it.id == entry.arguments?.getString("day") }
                ?.exercises?.firstOrNull { it.id == entry.arguments?.getString("id") }
            if (exercise == null) {
                LaunchedEffect(Unit) { nav.popBackStack() }
                return@composable
            }
            ExerciseScreen(exercise)
        }
        composable(HOW) {
            val vm = watchViewModel<WorkoutViewModel>()
            val workout by vm.workout.collectAsStateWithLifecycle()
            val exercise = workout?.exercise
            if (exercise == null) {
                LaunchedEffect(Unit) { nav.popBackStack() }
                return@composable
            }
            ExerciseScreen(exercise.info, onList = { nav.navigate(LIST) { popUpTo(SESSION) } })
        }
        composable(SESSION) {
            val vm = watchViewModel<WorkoutViewModel>()
            val workout by vm.workout.collectAsStateWithLifecycle()
            val now by vm.now.collectAsStateWithLifecycle()
            val current = workout
            if (current == null) {
                LaunchedEffect(Unit) { nav.popBackStack(HOME, inclusive = false) }
                return@composable
            }
            SessionScreen(
                workout = current,
                now = now,
                actions = SessionActions(
                    onDone = vm::completeSet,
                    onKg = vm::adjustKg,
                    onReps = vm::adjustReps,
                    onSkipRest = vm::skipRest,
                    onAddRest = vm::addRest,
                    onStartTimer = vm::startTimer,
                    onToggleTimer = vm::toggleTimer,
                    onOpenList = { nav.navigate(LIST) },
                    onOpenExercise = { nav.navigate(HOW) },
                    onCancelExercise = vm::cancelExercise,
                    onFocus = vm::focus,
                    onCheck = vm::checkExercise,
                    onUncheck = vm::uncheckExercise,
                    onAddSet = vm::addSet,
                    onUndo = vm::undo,
                    onUndoSet = vm::undoSet,
                    onFinish = {
                        vm.finish()
                        nav.navigate(SUMMARY) { popUpTo(HOME) }
                    },
                    onDiscard = {
                        vm.discard()
                        nav.popBackStack(HOME, inclusive = false)
                    },
                ),
            )
        }
        composable(LIST) {
            val vm = watchViewModel<WorkoutViewModel>()
            val workout by vm.workout.collectAsStateWithLifecycle()
            val now by vm.now.collectAsStateWithLifecycle()
            val current = workout
            if (current == null) {
                LaunchedEffect(Unit) { nav.popBackStack(HOME, inclusive = false) }
                return@composable
            }
            ExercisesScreen(
                workout = current,
                onFocus = { index ->
                    vm.focus(index)
                    nav.popBackStack()
                },
                onAddSet = {
                    vm.addSet()
                    nav.popBackStack()
                },
                onUndo = {
                    vm.undo()
                    nav.popBackStack()
                },
                onFinish = {
                    vm.finish()
                    nav.navigate(SUMMARY) { popUpTo(HOME) }
                },
                onDiscard = {
                    vm.discard()
                    nav.popBackStack(HOME, inclusive = false)
                },
                now = now,
                onSkipRest = vm::skipRest,
                onCheck = vm::checkExercise,
                onUncheck = vm::uncheckExercise,
            )
        }
        composable(SUMMARY) {
            val vm = watchViewModel<WorkoutViewModel>()
            val finished by vm.finished.collectAsStateWithLifecycle()
            SummaryScreen(item = finished.firstOrNull(), onClose = { nav.popBackStack(HOME, inclusive = false) })
        }
    }
}

/**
 * Keeps the screen on while [on] and the app is in front: during a workout the watch shows the set,
 * the rest and the next exercise without dimming to the watch face.
 */
@Composable
fun KeepScreenOnWhile(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

/**
 * Workout's line on the main list: the workout under way (in orange), else what is done today or
 * next, else why there is nothing to train.
 */
fun workoutStatus(plan: WearPlan?, workout: Workout?, finished: List<Finished>, today: String): WatchStatus {
    if (workout != null) {
        return WatchStatus("${workout.dayLabel} · ${workout.doneSets} of ${setsText(workout.doneSets + workout.openSets)}", now = true)
    }
    if (plan == null) return WatchStatus("No plan from the phone yet")
    if (plan.planId == null) return WatchStatus("No plan yet")
    val rows = dayRows(plan, finished, today)
    val done = rows.filter { it.doneToday }
    val next = rows.firstOrNull { it.suggested && !it.doneToday }
    return when {
        done.isNotEmpty() -> WatchStatus("${done.joinToString(", ") { it.day.label }} done today")
        next != null -> WatchStatus("Next: ${next.day.label}")
        else -> WatchStatus(plan.planName.ifBlank { "Workout" })
    }
}

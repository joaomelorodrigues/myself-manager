package com.myself.wear.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.myself.wear.Lisbon
import com.myself.wear.WatchViewModel
import com.myself.wear.dayRows

private const val HOME = "home"
private const val SESSION = "session"
private const val LIST = "exercises"
private const val SUMMARY = "summary"
private const val HOW = "how"

/**
 * Home ("Início") → a workout (→ an exercise) → the workout ⇄ the exercise in focus → the
 * exercise list → the summary. Swiping right goes back;
 * leaving the workout screen keeps the workout running (home offers to continue it).
 */
@Composable
fun WatchApp(vm: WatchViewModel = viewModel()) {
    val nav = rememberSwipeDismissableNavController()
    val home by vm.home.collectAsStateWithLifecycle()
    val workout by vm.workout.collectAsStateWithLifecycle()
    val finished by vm.finished.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val today = Lisbon.today(now)

    // A workout left running (the app was closed or restarted): straight back into it.
    LaunchedEffect(Unit) {
        if (vm.workout.value != null) nav.navigate(SESSION)
    }

    AppScaffold {
        SwipeDismissableNavHost(navController = nav, startDestination = HOME) {
            composable(HOME) {
                val rows = remember(home.plan, finished, today) { home.plan?.let { dayRows(it, finished, today) }.orEmpty() }
                HomeScreen(
                    state = home,
                    rows = rows,
                    workout = workout,
                    finished = finished,
                    today = today,
                    onContinue = { nav.navigate(SESSION) },
                    onDay = { id -> if (workout?.dayId == id) nav.navigate(SESSION) else nav.navigate("dia/$id") },
                    onRefresh = vm::refresh,
                )
            }
            composable("dia/{id}") { entry ->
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
                    onExercise = { exercise -> nav.navigate("exercicio/${Uri.encode(day.id)}/${Uri.encode(exercise.id)}") },
                )
            }
            composable("exercicio/{day}/{id}") { entry ->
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
                val exercise = workout?.exercise
                if (exercise == null) {
                    LaunchedEffect(Unit) { nav.popBackStack() }
                    return@composable
                }
                ExerciseScreen(exercise.info, onList = { nav.navigate(LIST) { popUpTo(SESSION) } })
            }
            composable(SESSION) {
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
                        onNextExercise = vm::nextExercise,
                        onAddSet = vm::addSet,
                        onUndo = vm::undo,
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
                )
            }
            composable(SUMMARY) {
                SummaryScreen(item = finished.firstOrNull(), onClose = { nav.popBackStack(HOME, inclusive = false) })
            }
        }
    }
}

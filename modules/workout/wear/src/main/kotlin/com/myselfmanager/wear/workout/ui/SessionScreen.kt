package com.myselfmanager.wear.workout.ui

import com.myselfmanager.wear.core.ui.NoHaptics

import android.view.ViewConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ProgressIndicatorDefaults
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.Text
import com.myselfmanager.wear.workout.R
import com.myselfmanager.wear.workout.Workout
import com.myselfmanager.wear.workout.WorkoutExercise
import com.myselfmanager.wear.workout.canUndoSet
import com.myselfmanager.wear.workout.clockText
import com.myselfmanager.wear.workout.focusOver
import com.myselfmanager.wear.workout.formatKg
import com.myselfmanager.wear.workout.restLeft
import com.myselfmanager.wear.workout.setsText
import com.myselfmanager.wear.workout.timerLeft
import com.myselfmanager.wear.workout.underWay
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.launch

/** Which value the bezel moves. */
enum class Field { KG, REPS }

const val KG_STEP = 2.5

/** What the workout screen can do. */
class SessionActions(
    val onDone: () -> Unit = {},
    val onKg: (Double) -> Unit = {},
    val onReps: (Int) -> Unit = {},
    val onSkipRest: () -> Unit = {},
    val onAddRest: (Int) -> Unit = {},
    val onStartTimer: () -> Unit = {},
    val onToggleTimer: () -> Unit = {},
    val onOpenList: () -> Unit = {},
    /** How the exercise in focus is done (its animation and steps). */
    val onOpenExercise: () -> Unit = {},
    /** Leaves the exercise in focus out of the workout. */
    val onCancelExercise: () -> Unit = {},
    /** Opens exercise [Int] of the workout, done or not. */
    val onFocus: (Int) -> Unit = {},
    /** Ticks exercise [Int] as done, from the list. */
    val onCheck: (Int) -> Unit = {},
    /** Unticks exercise [Int], from the list. */
    val onUncheck: (Int) -> Unit = {},
    val onAddSet: () -> Unit = {},
    val onUndo: () -> Unit = {},
    /** Takes back the last set done of the exercise in focus, from its own screen. */
    val onUndoSet: () -> Unit = {},
    val onFinish: () -> Unit = {},
    val onDiscard: () -> Unit = {},
)

private const val LIST_PAGE = 0
private const val WORKOUT_PAGE = 1

/**
 * The workout on the wrist, in the order you choose. It opens on the list of exercises, a
 * checklist: tap one to do it, or tick it there. The exercise opened shows its animation large,
 * its next set (kg and reps from last time, moved with the bezel or a vertical swipe on the value)
 * and "Done"; then the rest, counting down around the edge, and the bezel still moves the next set.
 * When its last set is done (or it is left out) the list comes back, to pick the next one. Tap the
 * exercise's name for how it is done; swipe right for the list, and right again for the home screen.
 *
 * [startOnList]: where it opens. On the exercise in focus while it is under way (a set done, others
 * left), else on the list.
 */
@Composable
fun SessionScreen(
    workout: Workout,
    now: Long,
    actions: SessionActions,
    startOnList: Boolean = !workout.underWay && !workout.allDone,
) {
    val pager = rememberPagerState(initialPage = if (startOnList) LIST_PAGE else WORKOUT_PAGE) { 2 }
    // Kept here, not on the list's page, so the list is where you left it when you come back.
    val list = rememberScalingLazyListState(initialCenterItemIndex = exerciseItem(workout, workout.current))
    val scope = rememberCoroutineScope()
    val back: () -> Unit = { scope.launch { pager.animateScrollToPage(WORKOUT_PAGE) } }
    val toList: () -> Unit = { scope.launch { pager.animateScrollToPage(LIST_PAGE) } }
    // Done with the exercise in focus (its last set, or left out): back to the list, to pick the
    // next one. Not when that was the workout's last: "Finish" is on the workout page.
    val over = workout.focusOver
    var seen by remember { mutableStateOf(workout.current to over) }
    LaunchedEffect(workout.current, over) {
        val (wasCurrent, wasOver) = seen
        seen = workout.current to over
        if (over && !wasOver && wasCurrent == workout.current && !workout.allDone) pager.animateScrollToPage(LIST_PAGE)
    }
    HorizontalPager(
        state = pager,
        modifier = Modifier.fillMaxSize(),
        // The bezel moves kg and reps, not the pages.
        rotaryScrollableBehavior = null,
    ) { page ->
        if (page == LIST_PAGE) {
            ExercisesScreen(
                workout = workout,
                onFocus = { index -> actions.onFocus(index); back() },
                onUndo = { actions.onUndo(); back() },
                onFinish = actions.onFinish,
                onDiscard = actions.onDiscard,
                now = now,
                onSkipRest = actions.onSkipRest,
                onCheck = actions.onCheck,
                onUncheck = actions.onUncheck,
                list = list,
            )
        } else {
            WorkoutPage(workout, now, actions, toList)
        }
    }
}

/** The exercise in focus: its set, its rest or its timer; or, when you are done with it, the way back to the list. */
@Composable
private fun WorkoutPage(workout: Workout, now: Long, actions: SessionActions, toList: () -> Unit) {
    val exercise = workout.exercise ?: return
    var field by remember(workout.current) { mutableStateOf(Field.REPS) }
    val selected = if (exercise.info.load) field else Field.REPS
    val step: (Int) -> Unit = { delta ->
        when {
            exercise.timed -> Unit
            selected == Field.KG -> actions.onKg(KG_STEP * delta)
            else -> actions.onReps(delta)
        }
    }
    var confirmCancel by remember { mutableStateOf(false) }
    val cancel = { confirmCancel = true }
    Box(
        Modifier
            .fillMaxSize()
            .rotarySteps(step)
            // The bezel goes to what has focus. In the swipe-to-dismiss navigation only this asks
            // for it in a way that lasts: it is given again whenever this screen is back on top.
            .requestFocusOnHierarchyActive()
            .focusable(),
    ) {
        when {
            workout.allDone -> AllDone(workout, actions.onFinish)
            exercise.done || exercise.cancelled -> OverView(workout.current, exercise, actions, toList)
            workout.rest != null -> RestView(workout, exercise, now, selected, actions, cancel)
            exercise.timed -> TimedView(workout, exercise, now, actions, cancel)
            else -> SetView(exercise, selected, onSelect = { field = it }, actions = actions, onCancel = cancel, canUndo = workout.canUndoSet)
        }
    }
    val left = exercise.sets.count { !it.done }
    AlertDialog(
        visible = confirmCancel,
        onDismissRequest = { confirmCancel = false },
        title = { Text("Cancel exercise?") },
        text = {
            NoHaptics()
            Text(
                "${exercise.info.name}: " + if (left == 1) "the set left stays undone." else "the $left sets left stay undone.",
                textAlign = TextAlign.Center,
            )
        },
        confirmButton = { AlertDialogDefaults.ConfirmButton(onClick = { confirmCancel = false; actions.onCancelExercise() }) },
    )
}

/**
 * One step per click of the bezel; clockwise adds. A finer bezel or crown makes a step for every
 * click's worth of turning (half of it is enough), and turning back starts afresh.
 */
@Composable
private fun Modifier.rotarySteps(onStep: (Int) -> Unit): Modifier {
    val context = LocalContext.current
    val click = remember { ViewConfiguration.get(context).scaledVerticalScrollFactor }
    var pending by remember { mutableFloatStateOf(0f) }
    val step by rememberUpdatedState(onStep)
    return onRotaryScrollEvent { event ->
        val pixels = event.verticalScrollPixels
        if (pending * pixels < 0f) pending = 0f
        pending += pixels
        if (abs(pending) >= click / 2) {
            val steps = (pending / click).roundToInt()
            step(if (steps != 0) steps else sign(pending).toInt())
            pending = 0f
        }
        true
    }
}

/** The animation's size on the screen of an exercise you are done with. */
private val GIF_SIZE = 84.dp

/** The animation's size on a set's screen: the middle is its. */
private val ACTION_GIF_SIZE = 96.dp

/** Within a ring (the rest's, a timed set's), a little smaller and lower: what is beside it stays inside. */
private val RING_GIF_SIZE = 84.dp

/** "Set 2/3". */
private fun setLabel(exercise: WorkoutExercise): String {
    val set = (exercise.nextSet ?: exercise.sets.lastIndex) + 1
    return "Set $set/${exercise.sets.size}"
}

/**
 * The screen of the exercise in focus while there is something to do (a set, its rest, a timed
 * set): its [name] on top, its animation large with [side] beside it ([label], in the soft accent,
 * on top of that), and [main] (Done, Skip, Start) at the bottom. Under the screen, a swipe up away
 * (the bezel moves the set), what is seldom wanted: Undo (the exercise's last set, back one set each
 * time; the screen comes back up) and Cancel (the exercise). [inRing]: laid out inside the ring
 * around the edge (the rest's, a timed set's); [indicator]: the scroll's mark on the edge, where no
 * ring is. The name and the animation open how the exercise is done.
 */
@Composable
private fun ActionFrame(
    name: String,
    gif: String?,
    label: String?,
    onOpen: () -> Unit,
    onCancel: () -> Unit,
    onUndo: () -> Unit,
    canUndo: Boolean,
    indicator: Boolean,
    inRing: Boolean = false,
    main: @Composable () -> Unit,
    side: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screen = maxHeight
        Column(Modifier.fillMaxSize().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(screen)) {
                Text(
                    name,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 14.dp, start = 40.dp, end = 40.dp)
                        .clickable(onClick = onOpen),
                )
                // Between the name and the main button.
                Row(
                    Modifier.align(Alignment.TopCenter).padding(top = if (inRing) 40.dp else 34.dp).height(if (inRing) 104.dp else 108.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ExerciseGif(gif, if (inRing) RING_GIF_SIZE else ACTION_GIF_SIZE, Modifier.clickable(onClick = onOpen))
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        label?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, maxLines = 1) }
                        side()
                    }
                }
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)) { main() }
            }
            FilledTonalButton(
                onClick = {
                    onUndo()
                    scope.launch { scroll.animateScrollTo(0) }
                },
                enabled = canUndo,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                icon = { Icon(painterResource(R.drawable.ic_undo), contentDescription = null) },
                label = { Text("Undo last set", maxLines = 1) },
            )
            Spacer(Modifier.height(6.dp))
            FilledTonalButton(
                onClick = onCancel,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                icon = { Icon(painterResource(R.drawable.ic_close), contentDescription = null) },
                label = { Text("Cancel exercise", maxLines = 1) },
            )
            // Room under them, to bring them to the middle, where the round screen is widest.
            Spacer(Modifier.height(screen / 4))
        }
        if (indicator) ScrollIndicator(state = scroll, modifier = Modifier.align(Alignment.CenterEnd))
    }
}

/** The screen's main button, at the bottom. */
@Composable
private fun MainButton(text: String, icon: Int?, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.width(120.dp).height(46.dp),
        icon = icon?.let { { Icon(painterResource(it), contentDescription = null, modifier = Modifier.size(20.dp)) } },
        label = { Text(text, maxLines = 1) },
    )
}

/**
 * An exercise you are done with: [label] and [name] on top, then its animation with [side] beside
 * it. The name and the animation open how the exercise is done.
 */
@Composable
private fun ExerciseFrame(
    label: String,
    name: String,
    gif: String?,
    onOpen: () -> Unit,
    side: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(top = 16.dp, bottom = 52.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 36.dp),
        )
        Text(
            name,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.clickable(onClick = onOpen).padding(horizontal = 26.dp),
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExerciseGif(gif, GIF_SIZE, Modifier.clickable(onClick = onOpen))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                content = side,
            )
        }
    }
}

/** A set to do: "Set 2/3" and its values beside the animation, and Done. */
@Composable
private fun SetView(
    exercise: WorkoutExercise,
    selected: Field,
    onSelect: (Field) -> Unit,
    actions: SessionActions,
    onCancel: () -> Unit,
    canUndo: Boolean,
) {
    val set = exercise.sets.getOrNull(exercise.nextSet ?: return) ?: return
    ActionFrame(
        name = exercise.info.name,
        gif = exercise.info.gif,
        label = setLabel(exercise),
        onOpen = actions.onOpenExercise,
        onCancel = onCancel,
        onUndo = actions.onUndoSet,
        canUndo = canUndo,
        indicator = true,
        main = { MainButton("Done", R.drawable.ic_check, actions.onDone) },
    ) {
        if (exercise.info.load) {
            ValueBox(
                value = set.kg?.let(::formatKg) ?: "—",
                unit = "kg",
                selected = selected == Field.KG,
                onSelect = { onSelect(Field.KG) },
                onStep = { onSelect(Field.KG); actions.onKg(KG_STEP * it) },
            )
        }
        ValueBox(
            value = set.reps?.toString() ?: "—",
            unit = "reps",
            selected = selected == Field.REPS,
            onSelect = { onSelect(Field.REPS) },
            onStep = { onSelect(Field.REPS); actions.onReps(it) },
        )
    }
}

/** A value the bezel or a vertical swipe moves ("62.5 kg"); tap to make it the bezel's. */
@Composable
private fun ValueBox(value: String, unit: String, selected: Boolean, onSelect: () -> Unit, onStep: (Int) -> Unit) {
    val density = LocalDensity.current
    val stepPx = with(density) { 22.dp.toPx() }
    var dragged by remember { mutableFloatStateOf(0f) }
    val shape = RoundedCornerShape(18.dp)
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .width(74.dp)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainer, shape)
            .border(2.dp, if (selected) colors.primary else Color.Transparent, shape)
            .clickable(onClick = onSelect)
            .pointerInput(Unit) {
                detectVerticalDragGestures(onDragEnd = { dragged = 0f }) { change, amount ->
                    change.consume()
                    dragged -= amount
                    while (dragged >= stepPx) {
                        onStep(1)
                        dragged -= stepPx
                    }
                    while (dragged <= -stepPx) {
                        onStep(-1)
                        dragged += stepPx
                    }
                }
            }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(value, style = MaterialTheme.typography.numeralExtraSmall, color = if (selected) colors.onPrimaryContainer else colors.onSurface, maxLines = 1)
        Text(unit, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 2.dp, bottom = 2.dp))
    }
}

/** "62.5 kg × 10": the next set, with the value the bezel moves in orange. */
@Composable
private fun nextSetText(exercise: WorkoutExercise, selected: Field) = buildAnnotatedString {
    val set = exercise.sets.getOrNull(exercise.nextSet ?: return@buildAnnotatedString) ?: return@buildAnnotatedString
    val orange = SpanStyle(color = MaterialTheme.colorScheme.primary)
    if (exercise.timed) {
        append(exercise.info.reps)
        return@buildAnnotatedString
    }
    if (exercise.info.load) {
        val kg = "${set.kg?.let(::formatKg) ?: "—"} kg"
        if (selected == Field.KG) withStyle(orange) { append(kg) } else append(kg)
        append(" × ")
        val reps = "${set.reps ?: "—"}"
        if (selected == Field.REPS) withStyle(orange) { append(reps) } else append(reps)
    } else {
        val reps = "${set.reps ?: "—"} reps"
        if (selected == Field.REPS) withStyle(orange) { append(reps) } else append(reps)
    }
}

/** The rest after a set: what is left of it beside the next set's animation, the ring around the edge, and Skip. */
@Composable
private fun RestView(workout: Workout, exercise: WorkoutExercise, now: Long, selected: Field, actions: SessionActions, onCancel: () -> Unit) {
    val rest = workout.rest ?: return
    val left = workout.restLeft(now) ?: 0
    CircularProgressIndicator(
        progress = { if (rest.total <= 0) 0f else left.toFloat() / rest.total },
        modifier = Modifier.fillMaxSize().padding(3.dp),
        strokeWidth = 6.dp,
        colors = ProgressIndicatorDefaults.colors(indicatorColor = MaterialTheme.colorScheme.secondary),
    )
    // The ring in the soft accent and the countdown say it is the rest; under them, the next set.
    // Undo takes back the set just done, and the rest with it.
    ActionFrame(
        name = exercise.info.name,
        gif = exercise.info.gif,
        label = null,
        onOpen = actions.onOpenExercise,
        onCancel = onCancel,
        onUndo = actions.onUndoSet,
        canUndo = workout.canUndoSet,
        // The ring has the edge.
        indicator = false,
        inRing = true,
        main = { MainButton("Skip", R.drawable.ic_skip, actions.onSkipRest) },
    ) {
        Text(clockText(left), style = MaterialTheme.typography.numeralSmall, maxLines = 1)
        Text(nextSetText(exercise, selected), style = MaterialTheme.typography.labelMedium, maxLines = 1)
        CompactButton(onClick = { actions.onAddRest(30) }, label = { Text("+30 s") })
    }
}

/** A set against the clock: "Start", then the countdown beside the animation (which side, on two-sided sets). */
@Composable
private fun TimedView(workout: Workout, exercise: WorkoutExercise, now: Long, actions: SessionActions, onCancel: () -> Unit) {
    val total = exercise.info.timedSeconds ?: return
    val timer = workout.timer?.takeIf { it.exercise == workout.current }
    val left = if (timer != null) workout.timerLeft(now) ?: total else total
    if (timer != null) {
        CircularProgressIndicator(
            progress = { if (total <= 0) 0f else left.toFloat() / total },
            modifier = Modifier.fillMaxSize().padding(3.dp),
            strokeWidth = 6.dp,
        )
    }
    ActionFrame(
        name = exercise.info.name,
        gif = exercise.info.gif,
        label = setLabel(exercise),
        onOpen = actions.onOpenExercise,
        onCancel = onCancel,
        onUndo = actions.onUndoSet,
        canUndo = workout.canUndoSet,
        // The ring has the edge while it counts.
        indicator = timer == null,
        inRing = true,
        main = {
            when {
                timer == null -> MainButton("Start", R.drawable.ic_play, actions.onStartTimer)
                timer.pausedLeft == null -> MainButton("Pause", R.drawable.ic_pause, actions.onToggleTimer)
                else -> MainButton("Continue", null, actions.onToggleTimer)
            }
        },
    ) {
        Text(clockText(left), style = MaterialTheme.typography.numeralSmall, maxLines = 1)
        val side = when {
            exercise.info.sides < 2 -> null
            timer == null -> "per side"
            left > total / 2 -> "1st side"
            else -> "2nd side"
        }
        side?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary) }
    }
}

/**
 * An exercise you are done with: all its sets done (one more set?) or left out (resume it?).
 * "Exercises" goes back to the list, to pick the next one.
 */
@Composable
private fun OverView(index: Int, exercise: WorkoutExercise, actions: SessionActions, toList: () -> Unit) {
    val done = exercise.sets.count { it.done }
    ExerciseFrame(
        label = if (exercise.cancelled) "Left out · $done of ${setsText(exercise.sets.size)}" else "Done · ${setsText(done)}",
        name = exercise.info.name,
        gif = exercise.info.gif,
        onOpen = actions.onOpenExercise,
    ) {
        if (exercise.cancelled) {
            Icon(painterResource(R.drawable.ic_close), contentDescription = "Left out", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
            CompactButton(onClick = { actions.onFocus(index) }, label = { Text("Resume") })
        } else {
            Icon(painterResource(R.drawable.ic_check), contentDescription = "Done", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
            CompactButton(
                onClick = actions.onAddSet,
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("1 set") },
            )
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        EdgeButton(onClick = toList, buttonSize = EdgeButtonSize.ExtraSmall) {
            // No icon: the word alone fills the small button.
            Text("Exercises")
        }
    }
}

@Composable
private fun AllDone(workout: Workout, onFinish: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(top = 30.dp, bottom = 56.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
        Text("All sets done", style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        Text(workout.dayLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        EdgeButton(onClick = onFinish, buttonSize = EdgeButtonSize.Medium) { Text("Finish") }
    }
}

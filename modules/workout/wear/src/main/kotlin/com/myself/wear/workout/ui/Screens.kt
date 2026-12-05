package com.myself.wear.workout.ui

import com.myself.wear.core.ui.NoHaptics
import com.myself.wear.core.ui.note
import com.myself.wear.core.ui.quietBezel

import androidx.compose.foundation.background
import com.myself.wear.workout.WorkoutExercise
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.ProgressIndicatorDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.Text
import com.myself.app.wearlink.WearDay
import com.myself.app.wearlink.WearExercise
import com.myself.wear.workout.DayRow
import com.myself.wear.workout.Finished
import com.myself.wear.workout.HomeState
import com.myself.wear.core.Lisbon
import com.myself.wear.workout.R
import com.myself.wear.workout.Workout
import com.myself.wear.workout.clockText
import com.myself.wear.workout.daySummary
import com.myself.wear.workout.doneSets
import com.myself.wear.workout.doseLine
import com.myself.wear.workout.restLeft
import com.myself.wear.workout.setsText
import com.myself.wear.workout.statusText
import com.myself.wear.workout.volumeKg

/**
 * The start screen: the workout in progress, then the plan's workouts (the suggested one first in
 * lime), then where the last workouts are and when the plan came from the phone.
 */
@Composable
fun HomeScreen(
    state: HomeState,
    rows: List<DayRow>,
    workout: Workout?,
    finished: List<Finished>,
    today: String,
    onContinue: () -> Unit,
    onDay: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    val list = rememberScalingLazyListState()
    ScreenScaffold(scrollState = list) { padding ->
        ScalingLazyColumn(state = list, contentPadding = padding, modifier = Modifier.fillMaxWidth(), rotaryScrollableBehavior = quietBezel(list)) {
            item { ListHeader { Text("Workout") } }
            val plan = state.plan
            if (workout != null) {
                item {
                    Button(
                        onClick = onContinue,
                        modifier = Modifier.fillMaxWidth(),
                        icon = { Icon(painterResource(R.drawable.ic_play), contentDescription = null) },
                        secondaryLabel = { Text("${workout.doneSets} of ${setsText(workout.doneSets + workout.openSets)}") },
                        label = { Text("Continue ${workout.dayLabel}", maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
            when {
                plan == null && state.asking -> {
                    item { CircularProgressIndicator(modifier = Modifier.size(32.dp)) }
                    note("Asking the phone for the plan…")
                }
                plan == null -> {
                    note("Open Myself on your phone, with the watch nearby.")
                    item { FilledTonalButton(onClick = onRefresh, label = { Text("Try again") }) }
                }
                plan.planId == null -> {
                    note("No plan yet. Create one in Workout on your phone.")
                    item { FilledTonalButton(onClick = onRefresh, label = { Text("Refresh") }) }
                }
                else -> {
                    rows.sortedByDescending { it.suggested }.forEach { row ->
                        item(key = row.day.id) { DayButton(row, enabled = workout == null || workout.dayId == row.day.id, onClick = { onDay(row.day.id) }) }
                    }
                }
            }
            val waiting = finished.count { it.status != Finished.ARRIVED }
            if (waiting > 0) {
                note(if (waiting == 1) "1 workout waiting for the phone." else "$waiting workouts waiting for the phone.")
            }
            if (plan != null) {
                val at = Lisbon.clock(plan.generatedAt)
                val label = when {
                    at == null -> null
                    plan.date == today -> "Plan updated at $at"
                    else -> "Plan from ${plan.date.drop(8)}/${plan.date.drop(5).take(2)}"
                }
                label?.let { note(it) }
                item {
                    CompactButton(
                        onClick = onRefresh,
                        enabled = !state.asking,
                        label = { Text(if (state.asking) "Refreshing…" else "Refresh") },
                        colors = ButtonDefaults.filledTonalButtonColors(),
                    )
                }
                if (state.phoneInReach == false) note("Phone out of reach: using the last copy.")
            }
        }
    }
}

@Composable
private fun DayButton(row: DayRow, enabled: Boolean, onClick: () -> Unit) {
    val colors = if (row.suggested && !row.doneToday) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors()
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = colors,
        modifier = Modifier.fillMaxWidth(),
        icon = if (row.doneToday) {
            { Icon(painterResource(R.drawable.ic_check), contentDescription = "Done today") }
        } else {
            null
        },
        secondaryLabel = {
            val tag = when {
                row.doneToday -> "Done today"
                row.suggested -> "Suggested"
                else -> null
            }
            Text(listOfNotNull(tag, daySummary(row.day)).joinToString(" · "), maxLines = 2)
        },
        label = { Text(row.day.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    )
}

/** One workout before it starts: "Start" first, then its exercises (tap one to see how it is done). */
@Composable
fun DayScreen(day: WearDay, otherInProgress: Boolean, onStart: () -> Unit, onExercise: (WearExercise) -> Unit = {}) {
    val list = rememberScalingLazyListState()
    ScreenScaffold(scrollState = list) { padding ->
        ScalingLazyColumn(state = list, contentPadding = padding, modifier = Modifier.fillMaxWidth(), rotaryScrollableBehavior = quietBezel(list)) {
            item { ListHeader { Text(day.label, maxLines = 2, textAlign = TextAlign.Center) } }
            item {
                Button(
                    onClick = onStart,
                    enabled = !otherInProgress,
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(painterResource(R.drawable.ic_play), contentDescription = null) },
                    label = { Text(if (otherInProgress) "Another in progress" else "Start") },
                )
            }
            note(daySummary(day))
            day.exercises.forEach { exercise ->
                item {
                    val shape = RoundedCornerShape(26.dp)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainer, shape)
                            .clickable { onExercise(exercise) }
                            .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ExerciseGif(exercise.gif, 40.dp)
                        Column {
                            Text(exercise.name, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(doseLine(exercise), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/**
 * How an exercise is done: its animation, the muscles it works, your note and the steps. During the
 * workout, "Exercises" leads on to the list (and to "Finish workout").
 */
@Composable
fun ExerciseScreen(exercise: WearExercise, onList: (() -> Unit)? = null) {
    val list = rememberScalingLazyListState()
    if (onList != null) {
        ScreenScaffold(
            scrollState = list,
            edgeButton = { EdgeButton(onClick = onList, buttonSize = EdgeButtonSize.Small) { Text("Exercises") } },
        ) { padding -> ExerciseDetails(exercise, list, padding) }
    } else {
        ScreenScaffold(scrollState = list) { padding -> ExerciseDetails(exercise, list, padding) }
    }
}

@Composable
private fun ExerciseDetails(exercise: WearExercise, list: ScalingLazyListState, padding: PaddingValues) {
    ScalingLazyColumn(state = list, contentPadding = padding, modifier = Modifier.fillMaxWidth(), rotaryScrollableBehavior = quietBezel(list)) {
        item { ExerciseGif(exercise.gif, 104.dp) }
        item {
            Text(
                exercise.name,
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, start = 8.dp, end = 8.dp),
            )
        }
        note(doseLine(exercise))
        exercise.muscles?.let { note(it) }
        exercise.note?.let { note(it, secondary = false) }
        exercise.steps.forEachIndexed { index, step ->
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${index + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(14.dp))
                    Text(step, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** Where exercise [index] is in [ExercisesScreen]: after the header, the rest (while resting) and "Finish workout". */
fun exerciseItem(workout: Workout, index: Int): Int = (if (workout.rest != null) 3 else 2) + index

/**
 * The workout's exercises, a checklist in no set order: tap one to do it (done or not), or tick it
 * here as done with the kg and reps it shows (tick it again to undo, after asking). While a rest
 * runs it counts down around the edge and on top (tap to skip). "Finish workout" on top; one more
 * set, undo and "Discard workout" at the end. Opens centred on the exercise in focus.
 */
@Composable
fun ExercisesScreen(
    workout: Workout,
    onFocus: (Int) -> Unit,
    onAddSet: () -> Unit,
    onUndo: () -> Unit,
    onFinish: () -> Unit,
    onDiscard: () -> Unit,
    now: Long = 0L,
    onSkipRest: () -> Unit = {},
    onCheck: (Int) -> Unit = {},
    onUncheck: (Int) -> Unit = {},
    list: ScalingLazyListState = rememberScalingLazyListState(initialCenterItemIndex = exerciseItem(workout, workout.current)),
) {
    var confirmFinish by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var unchecking by remember { mutableStateOf<Int?>(null) }
    val rest = workout.rest
    val restLeft = workout.restLeft(now)
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize()) {
        ScreenScaffold(
            scrollState = list,
            // The rest's ring takes the edge while it counts.
            scrollIndicator = if (rest != null) null else ({ ScrollIndicator(list, Modifier.align(Alignment.CenterEnd)) }),
        ) { padding ->
            ScalingLazyColumn(state = list, contentPadding = padding, modifier = Modifier.fillMaxWidth(), rotaryScrollableBehavior = quietBezel(list)) {
                item(key = "header") { ListHeader { Text(workout.dayLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
                if (restLeft != null) {
                    item(key = "rest") {
                        Button(
                            onClick = onSkipRest,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.secondary,
                                contentColor = colors.onSecondary,
                                secondaryContentColor = colors.onSecondary,
                                iconColor = colors.onSecondary,
                            ),
                            icon = { Icon(painterResource(R.drawable.ic_skip), contentDescription = null) },
                            label = { Text("Rest ${clockText(restLeft)}") },
                            secondaryLabel = { Text("Tap to skip") },
                        )
                    }
                }
                item(key = "finish") {
                    Button(
                        onClick = { if (workout.openSets > 0) confirmFinish = true else onFinish() },
                        modifier = Modifier.fillMaxWidth(),
                        // Lime once everything is done; until then it stays out of the way.
                        colors = if (workout.allDone) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                        icon = { Icon(painterResource(R.drawable.ic_check), contentDescription = null) },
                        label = { Text("Finish workout") },
                        secondaryLabel = { Text("${workout.doneSets} of ${setsText(workout.doneSets + workout.openSets)}") },
                    )
                }
                workout.exercises.forEachIndexed { index, exercise ->
                    item(key = "exercise-$index") {
                        ExerciseRow(
                            exercise,
                            underWay = index == workout.current && !exercise.done && !exercise.cancelled && exercise.sets.any { it.done },
                            onClick = { onFocus(index) },
                            onCheck = { if (exercise.done && !exercise.cancelled) unchecking = index else onCheck(index) },
                        )
                    }
                }
                item(key = "add-set") {
                    FilledTonalButton(
                        onClick = onAddSet,
                        modifier = Modifier.fillMaxWidth(),
                        icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                        label = { Text("One more set") },
                        secondaryLabel = workout.exercise?.let { { Text(it.info.name, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                    )
                }
                if (workout.lastDone != null) {
                    item(key = "undo") {
                        FilledTonalButton(onClick = onUndo, modifier = Modifier.fillMaxWidth(), label = { Text("Undo last set") })
                    }
                }
                item(key = "discard") {
                    OutlinedButton(
                        onClick = { confirmDiscard = true },
                        modifier = Modifier.fillMaxWidth(),
                        icon = { Icon(painterResource(R.drawable.ic_close), contentDescription = null, tint = colors.error) },
                        label = { Text("Discard workout", color = colors.error) },
                    )
                }
            }
        }
        if (rest != null && restLeft != null) {
            CircularProgressIndicator(
                progress = { if (rest.total <= 0) 0f else restLeft.toFloat() / rest.total },
                modifier = Modifier.fillMaxSize().padding(3.dp),
                strokeWidth = 6.dp,
                colors = ProgressIndicatorDefaults.colors(indicatorColor = colors.secondary),
            )
        }
    }
    val leaving = unchecking?.let { workout.exercises.getOrNull(it) }
    AlertDialog(
        visible = leaving != null,
        onDismissRequest = { unchecking = null },
        title = { Text("Untick?") },
        text = {
            NoHaptics()
            leaving?.let {
                val done = it.sets.count { set -> set.done }
                Text("${it.info.name}: " + if (done == 1) "its set goes back to not done." else "its $done sets go back to not done.", textAlign = TextAlign.Center)
            }
        },
        confirmButton = {
            AlertDialogDefaults.ConfirmButton(onClick = {
                unchecking?.let(onUncheck)
                unchecking = null
            })
        },
    )
    EndDialogs(
        workout = workout,
        finishing = confirmFinish,
        discarding = confirmDiscard,
        onDismiss = { confirmFinish = false; confirmDiscard = false },
        onFinish = onFinish,
        onDiscard = onDiscard,
    )
}

/**
 * One exercise in the list: its animation (✕ when left out), name and sets, and its tick on the
 * right (lime when done). The one under way in lime.
 */
@Composable
private fun ExerciseRow(exercise: WorkoutExercise, underWay: Boolean, onClick: () -> Unit, onCheck: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(26.dp)
    val done = exercise.sets.count { it.done }
    val complete = exercise.done && !exercise.cancelled
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (exercise.cancelled) 0.6f else 1f)
            .background(if (underWay) colors.primaryContainer else colors.surfaceContainer, shape)
            .border(2.dp, if (underWay) colors.primary else Color.Transparent, shape)
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box {
            ExerciseGif(exercise.info.gif, 40.dp)
            if (exercise.cancelled) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 4.dp, y = 2.dp)
                        .size(18.dp)
                        .background(colors.surfaceContainerHigh, CircleShape)
                        .border(1.5.dp, Color.Black, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = null, tint = colors.onSurface, modifier = Modifier.size(12.dp))
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                exercise.info.name,
                style = MaterialTheme.typography.labelMedium,
                color = if (underWay) colors.onPrimaryContainer else colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                when {
                    exercise.cancelled -> "Left out"
                    // The tick says it is done.
                    complete -> setsText(done)
                    else -> "$done of ${setsText(exercise.sets.size)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // The tick: a target of its own, as large as a finger needs.
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable(onClickLabel = if (complete) "Untick" else "Tick as done", onClick = onCheck)
                .semantics { contentDescription = if (complete) "${exercise.info.name} done" else "Tick ${exercise.info.name}" },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(28.dp)
                    .background(if (complete) colors.primary else Color.Transparent, CircleShape)
                    .border(2.dp, if (complete) colors.primary else colors.outline, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (complete) Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** "Finish?" with the sets still to do, and "Discard workout?". */
@Composable
private fun EndDialogs(
    workout: Workout,
    finishing: Boolean,
    discarding: Boolean,
    onDismiss: () -> Unit,
    onFinish: () -> Unit,
    onDiscard: () -> Unit,
) {
    AlertDialog(
        visible = finishing,
        onDismissRequest = onDismiss,
        title = { Text("Finish?") },
        text = {
            NoHaptics()
            Text(
                "${setsText(workout.openSets)} left. What you did is saved.",
                textAlign = TextAlign.Center,
            )
        },
        confirmButton = { AlertDialogDefaults.ConfirmButton(onClick = { onDismiss(); onFinish() }) },
    )
    AlertDialog(
        visible = discarding,
        onDismissRequest = onDismiss,
        title = { Text("Discard workout?") },
        text = {
            NoHaptics()
            Text("The sets done won't be saved.", textAlign = TextAlign.Center)
        },
        confirmButton = { AlertDialogDefaults.ConfirmButton(onClick = { onDismiss(); onDiscard() }) },
    )
}

/** After "Finish": how it went and where it is (on its way to the phone, or there). */
@Composable
fun SummaryScreen(item: Finished?, onClose: () -> Unit) {
    val list = rememberScalingLazyListState()
    ScreenScaffold(
        scrollState = list,
        edgeButton = { EdgeButton(onClick = onClose, buttonSize = EdgeButtonSize.Medium) { Text("Close") } },
    ) { padding ->
        ScalingLazyColumn(state = list, contentPadding = padding, modifier = Modifier.fillMaxWidth(), rotaryScrollableBehavior = quietBezel(list)) {
            item { ListHeader { Text("Workout finished") } }
            if (item == null) return@ScalingLazyColumn
            val session = item.session
            note(item.label, secondary = false)
            val minutes = Lisbon.minutes(session.startedAt, session.finishedAt)
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        listOfNotNull(minutes?.let { "$it min" }, setsText(session.doneSets())).joinToString(" · "),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    val volume = session.volumeKg()
                    if (volume > 0) Text("${java.text.NumberFormat.getIntegerInstance(java.util.Locale.UK).format(volume)} kg lifted", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
                    Text(
                        statusText(item),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (item.status == Finished.ARRIVED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

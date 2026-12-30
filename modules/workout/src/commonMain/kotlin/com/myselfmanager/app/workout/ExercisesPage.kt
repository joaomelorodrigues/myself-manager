package com.myselfmanager.app.workout

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.platform.PlatformBackHandler
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_check
import com.myselfmanager.app.resources.ic_close
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.DismissDialog
import com.myselfmanager.app.ui.theme.GlowButton
import com.myselfmanager.app.ui.theme.HeartStart
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.ui.theme.Muted
import com.myselfmanager.app.ui.theme.SurfaceHigh
import org.jetbrains.compose.resources.painterResource

/** What the rest bar can do: pause or resume it, add 15 s, skip it. */
internal class RestActions(
    val onPause: () -> Unit,
    val onAdd: (Int) -> Unit,
    val onSkip: () -> Unit,
)

/**
 * The workout under way, as a checklist: its exercises, done in the order you choose. Tap one to do
 * it; tick it here as done with the kg and reps it shows, or untick it (after asking). A rest and a
 * timed set count down on top. "Finish workout" and "Cancel workout" at the bottom; the X (or back)
 * leaves the workout, to resume later.
 */
@Composable
internal fun ExercisesPage(
    state: WorkoutUi,
    onFocus: (Int) -> Unit,
    onCheck: (Int) -> Unit,
    onUncheck: (Int) -> Unit,
    onFinish: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onLeave: () -> Unit,
    rest: RestActions,
    work: WorkActions,
) {
    val exercises = state.session.exercises
    val program = programById(state.planId ?: state.session.planId)
    val title = program.days.firstOrNull { it.id == state.day }?.label ?: state.session.planName
    val finished = exercises.count(::exerciseDone)
    val open = openSets(state.session)
    var confirmCancel by rememberSaveable { mutableStateOf(false) }
    var confirmFinish by rememberSaveable { mutableStateOf(false) }
    var unchecking by rememberSaveable { mutableStateOf<Int?>(null) }
    PlatformBackHandler {
        when {
            confirmCancel -> confirmCancel = false
            confirmFinish -> confirmFinish = false
            unchecking != null -> unchecking = null
            else -> onLeave()
        }
    }
    Column(Modifier.fillMaxSize().background(Color.Transparent).testTag("workout-exercises")) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$finished of ${exercises.size} exercises done", color = Muted, style = MaterialTheme.typography.labelLarge)
                LinearProgressIndicator(
                    progress = { finished / exercises.size.toFloat() },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = Accent,
                    trackColor = SurfaceHigh,
                    drawStopIndicator = {},
                )
            }
            Spacer(Modifier.width(8.dp))
            CloseButton(onClick = onLeave)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            state.work?.let { running ->
                WorkBar(running, exercises.getOrNull(running.exercise)?.name, onPause = work.onPause, onStop = work.onStop)
            }
            state.restLeft?.let { left -> RestBar(left, state.restPaused, rest.onPause, { rest.onAdd(15) }, rest.onSkip) }
            exercises.forEachIndexed { index, exercise ->
                ExerciseItem(
                    index = index,
                    exercise = exercise,
                    gif = remember(state.session.planId, state.session.day, exercise.id) { sessionExercise(state.session, exercise)?.gif },
                    underWay = index == state.exerciseIndex && exerciseUnderWay(exercise),
                    onOpen = { onFocus(index) },
                    onTick = { if (exerciseDone(exercise)) unchecking = index else onCheck(index) },
                )
            }
            GifCreditLine(Modifier.padding(horizontal = 4.dp))
        }
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlowButton(
                onClick = { if (open > 0) confirmFinish = true else onFinish(false) },
                enabled = !state.busy && state.session.finishedAt == null,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { Text(if (state.busy) "Saving…" else "Finish workout", style = MaterialTheme.typography.titleMedium) }
            if (state.session.finishedAt == null) {
                // The X keeps the session to resume later; this throws it away (after asking).
                TextButton(
                    onClick = { confirmCancel = true },
                    enabled = !state.busy,
                    modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 40.dp).testTag("cancel-workout"),
                ) { Text("Cancel workout", color = HeartStart, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
    unchecking?.let { index -> exercises.getOrNull(index) }?.let { exercise ->
        val done = exercise.sets.count { it.done }
        DismissDialog(
            onDismiss = { unchecking = null },
            title = "Untick ${exercise.name}?",
            confirm = {
                TextButton(onClick = {
                    unchecking?.let(onUncheck)
                    unchecking = null
                }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Untick") }
            },
            dismiss = {
                TextButton(onClick = { unchecking = null }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Keep") }
            },
        ) { Text(if (done == 1) "Its set goes back to not done." else "Its $done sets go back to not done.") }
    }
    if (confirmCancel) {
        DismissDialog(
            onDismiss = { confirmCancel = false },
            title = "Cancel workout?",
            confirm = {
                TextButton(onClick = {
                    confirmCancel = false
                    rest.onSkip()
                    onCancel()
                }, modifier = Modifier.testTag("cancel-workout-confirm")) { Text("Cancel workout", color = HeartStart) }
            },
            dismiss = {
                TextButton(onClick = { confirmCancel = false }) { Text("Continue") }
            },
        ) { Text("This workout's progress won't be saved.") }
    }
    if (confirmFinish) {
        DismissDialog(
            onDismiss = { confirmFinish = false },
            title = "Finish workout?",
            confirm = {
                TextButton(onClick = {
                    confirmFinish = false
                    onFinish(false)
                }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Finish") }
            },
            dismiss = {
                TextButton(onClick = { confirmFinish = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Continue") }
            },
        ) {
            Text(if (open == 1) "1 set left. What you've ticked is saved." else "$open sets left. What you've ticked is saved.")
        }
    }
}

/**
 * One exercise of the checklist: its animation, name and sets so far, and its tick. Done ones are
 * tinted; the one under way has an edge in the accent; one left out is dimmed, with an ✕ on its
 * animation (open it to bring it back, or tick it).
 */
@Composable
private fun ExerciseItem(index: Int, exercise: LoggedExercise, gif: String?, underWay: Boolean, onOpen: () -> Unit, onTick: () -> Unit) {
    val done = exerciseDone(exercise)
    val setsDone = exercise.sets.count { it.done }
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(20.dp),
        color = if (done) Accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
        border = if (underWay) BorderStroke(2.dp, Accent) else null,
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).alpha(if (exercise.leftOut) 0.6f else 1f).testTag("exercise-$index"),
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box {
                RowGif(gif, exercise.name)
                if (exercise.leftOut) {
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 4.dp, y = 2.dp)
                            .size(20.dp)
                            .background(SurfaceHigh, CircleShape)
                            .border(1.5.dp, MaterialTheme.colorScheme.surfaceContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(Res.drawable.ic_close), contentDescription = null, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(12.dp))
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    exercise.name,
                    color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    when {
                        exercise.leftOut -> "Left out · $setsDone of ${setsLabel(exercise.sets.size)}"
                        done -> "Done · ${setsLabel(setsDone)}"
                        else -> "$setsDone of ${setsLabel(exercise.sets.size)}"
                    },
                    color = if (underWay) Accent else Muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                )
            }
            ExerciseCheck(exercise.name, done, onTick)
        }
    }
}

/** The round tick at the end of an exercise: ticks it whole, or unticks it. */
@Composable
private fun ExerciseCheck(name: String, done: Boolean, onToggle: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onToggle)
            .semantics {
                contentDescription = if (done) "$name done" else "Tick $name"
                onClick(if (done) "Untick exercise" else "Tick exercise") {
                    onToggle()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (done) Accent else Color.Transparent)
                .border(2.dp, if (done) Accent else Muted, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(painterResource(Res.drawable.ic_check), contentDescription = null, tint = Ink, modifier = Modifier.size(20.dp))
        }
    }
}

private fun setsLabel(count: Int): String = if (count == 1) "1 set" else "$count sets"

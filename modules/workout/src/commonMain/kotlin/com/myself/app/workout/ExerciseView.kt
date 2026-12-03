package com.myself.app.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.myself.app.platform.PlatformBackHandler
import com.myself.app.resources.Res
import com.myself.app.resources.ic_fitness
import com.myself.app.resources.ic_layers
import com.myself.app.resources.ic_level
import com.myself.app.ui.theme.Background
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.Ink
import com.myself.app.ui.theme.Lilac
import com.myself.app.ui.theme.Lime
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.SurfaceHigh
import com.myself.app.ui.theme.TextSecondary
import com.myself.app.workout.resources.Res as WorkoutRes
import com.myself.app.workout.resources.ic_timer

/**
 * How to do one exercise: dose, rest, effort and equipment, then every step.
 * The workout's "More" sheet and the read-only exercise view both show this block.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseInfo(
    cue: ExerciseCue,
    dose: Prescription?,
    modifier: Modifier = Modifier,
    chipColor: Color = MaterialTheme.colorScheme.surfaceContainer,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val hasFacts = dose != null || cue.equip.isNotBlank()
        if (hasFacts) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (dose != null) {
                    MetaChip(Res.drawable.ic_layers, "${dose.sets} × ${dose.reps}", chipColor)
                    MetaChip(WorkoutRes.drawable.ic_timer, durationLabel(exerciseSeconds(dose)), chipColor)
                    if (restSeconds(dose.rest) != null) MetaChip(WorkoutRes.drawable.ic_timer, "Rest ${dose.rest}", chipColor)
                    effortTextOrNull(dose.rpe)?.let { MetaChip(Res.drawable.ic_level, it, chipColor) }
                }
                if (cue.equip.isNotBlank()) MetaChip(Res.drawable.ic_fitness, cue.equip, chipColor)
            }
        }
        cue.note?.let { note ->
            Text(note, color = Lilac, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("exercise-note"))
        }
        if (cue.steps.isNotEmpty()) {
            Text("How to do it", color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleSmall)
            cue.steps.forEachIndexed { index, step ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(SurfaceHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${index + 1}", color = Lime, style = MaterialTheme.typography.labelMedium)
                    }
                    Text(
                        step,
                        color = MaterialTheme.colorScheme.onBackground,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f).padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

/**
 * One numbered pill per exercise. It sits in a fixed bar at the bottom of the screen,
 * so it stays put whether an exercise has two sets or five.
 */
@Composable
fun ExercisePager(
    names: List<String>,
    current: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    complete: (Int) -> Boolean = { false },
) {
    Box(modifier.fillMaxWidth().testTag("exercise-pager"), contentAlignment = Alignment.Center) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            names.forEachIndexed { index, name ->
                val done = complete(index)
                Surface(
                    onClick = { onSelect(index) },
                    shape = RoundedCornerShape(50),
                    color = when {
                        index == current -> Lilac
                        done -> Lime.copy(alpha = 0.18f)
                        else -> com.myself.app.ui.theme.Surface
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .widthIn(min = 48.dp)
                        .semantics { contentDescription = "Go to $name" },
                ) {
                    Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "${index + 1}",
                            color = if (index == current) Ink else if (done) Lime else TextSecondary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

/** The animation over the whole screen, on white like the GIFs. Back or the X closes it. */
@Composable
fun GifZoom(fileName: String?, name: String, cues: List<String>, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.White)) {
            WorkoutGif(fileName, name, cues, Modifier.fillMaxSize())
            if (hasExerciseMedia(fileName)) GifCreditOverlay(Modifier.align(Alignment.BottomEnd))
            CloseButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(CircleShape).background(Ink.copy(alpha = 0.6f)),
                tint = Color.White,
            )
        }
    }
}

/**
 * A session's exercises, one at a time, without starting the workout: the animation,
 * muscles, the dose for this plan and every step. Nothing is logged here.
 * The pills move between exercises; the X or system back closes the view.
 */
@Composable
fun ExercisePreview(
    title: String,
    exercises: List<PlanExercise>,
    doses: List<Prescription>,
    index: Int,
    onIndex: (Int) -> Unit,
    onClose: () -> Unit,
) {
    if (exercises.isEmpty()) return
    val current = index.coerceIn(0, exercises.lastIndex)
    val exercise = exercises[current]
    val cue = cueOf(exercise)
    var enlarged by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    LaunchedEffect(current) { scroll.scrollTo(0) }
    PlatformBackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().background(Background).testTag("exercise-preview")) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Exercise ${current + 1} of ${exercises.size}",
                    color = Muted,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            CloseButton(onClick = onClose)
        }
        Column(
            Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.White),
            ) {
                WorkoutGif(
                    fileName = cue.gif,
                    name = exercise.title,
                    cues = cue.steps,
                    modifier = Modifier.fillMaxSize(),
                    onClick = { enlarged = true },
                )
                if (hasExerciseMedia(cue.gif)) GifCreditOverlay(Modifier.align(Alignment.BottomEnd))
            }
            Column {
                Text(
                    exercise.title,
                    color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.headlineSmall,
                )
                if (cue.muscles.isNotBlank()) {
                    Text(cue.muscles, color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            ExerciseInfo(cue, doses.getOrNull(current))
        }
        if (exercises.size > 1) {
            ExercisePager(
                names = exercises.map { it.title },
                current = current,
                onSelect = onIndex,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
    if (enlarged) GifZoom(cue.gif, exercise.title, cue.steps) { enlarged = false }
}

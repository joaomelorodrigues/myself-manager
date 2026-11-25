package com.myself.wear.ui

import androidx.compose.foundation.background
import com.myself.wear.WorkoutExercise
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
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.myself.app.wearlink.WearDay
import com.myself.app.wearlink.WearExercise
import com.myself.wear.DayRow
import com.myself.wear.Finished
import com.myself.wear.HomeState
import com.myself.wear.Lisbon
import com.myself.wear.R
import com.myself.wear.Workout
import com.myself.wear.daySummary
import com.myself.wear.doneSets
import com.myself.wear.doseLine
import com.myself.wear.statusText
import com.myself.wear.volumeKg

/** A line of plain text in a list, centred. */
private fun ScalingLazyListScope.note(text: String, secondary: Boolean = true) {
    item {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = if (secondary) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        )
    }
}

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
            item { ListHeader { Text("Treino") } }
            val plan = state.plan
            if (workout != null) {
                item {
                    Button(
                        onClick = onContinue,
                        modifier = Modifier.fillMaxWidth(),
                        icon = { Icon(painterResource(R.drawable.ic_play), contentDescription = null) },
                        secondaryLabel = { Text("${workout.doneSets} de ${workout.doneSets + workout.openSets} séries") },
                        label = { Text("Continuar ${workout.dayLabel}", maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
            when {
                plan == null && state.asking -> {
                    item { CircularProgressIndicator(modifier = Modifier.size(32.dp)) }
                    note("A pedir o plano ao telemóvel…")
                }
                plan == null -> {
                    note("Abre a Myself no telemóvel, com o relógio por perto.")
                    item { FilledTonalButton(onClick = onRefresh, label = { Text("Tentar de novo") }) }
                }
                plan.planId == null -> {
                    note("Sem plano ativo. Cria um em Treino, no telemóvel.")
                    item { FilledTonalButton(onClick = onRefresh, label = { Text("Atualizar") }) }
                }
                else -> {
                    note(listOf(plan.planName, "semana ${plan.week}").filter { it.isNotBlank() }.joinToString(" · "))
                    rows.sortedByDescending { it.suggested }.forEach { row ->
                        item(key = row.day.id) { DayButton(row, enabled = workout == null || workout.dayId == row.day.id, onClick = { onDay(row.day.id) }) }
                    }
                }
            }
            val waiting = finished.count { it.status != Finished.ARRIVED }
            if (waiting > 0) {
                note(if (waiting == 1) "1 treino à espera do telemóvel." else "$waiting treinos à espera do telemóvel.")
            }
            if (plan != null) {
                val at = Lisbon.clock(plan.generatedAt)
                val label = when {
                    at == null -> null
                    plan.date == today -> "Plano atualizado às $at"
                    else -> "Plano de ${plan.date.drop(8)}/${plan.date.drop(5).take(2)}"
                }
                label?.let { note(it) }
                item {
                    CompactButton(
                        onClick = onRefresh,
                        enabled = !state.asking,
                        label = { Text(if (state.asking) "A atualizar…" else "Atualizar") },
                        colors = ButtonDefaults.filledTonalButtonColors(),
                    )
                }
                if (state.phoneInReach == false) note("Telemóvel fora de alcance: usa a última cópia.")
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
            { Icon(painterResource(R.drawable.ic_check), contentDescription = "Feito hoje") }
        } else {
            null
        },
        secondaryLabel = {
            val tag = when {
                row.doneToday -> "Feito hoje"
                row.suggested -> "Sugerido"
                else -> null
            }
            Text(listOfNotNull(tag, daySummary(row.day)).joinToString(" · "), maxLines = 2)
        },
        label = { Text(row.day.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    )
}

/** One workout before it starts: Começar first, then its exercises (tap one to see how it is done). */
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
                    label = { Text(if (otherInProgress) "Outro em curso" else "Começar") },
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
 * workout, Exercícios leads on to the list (and to Terminar).
 */
@Composable
fun ExerciseScreen(exercise: WearExercise, onList: (() -> Unit)? = null) {
    val list = rememberScalingLazyListState()
    if (onList != null) {
        ScreenScaffold(
            scrollState = list,
            edgeButton = { EdgeButton(onClick = onList, buttonSize = EdgeButtonSize.Small) { Text("Exercícios") } },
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

/**
 * The workout's exercises, as the list on the phone: any one can be opened, done or not. Terminar
 * on top; one more set, undo and Descartar at the end. Opens centred on the exercise in focus.
 */
@Composable
fun ExercisesScreen(
    workout: Workout,
    onFocus: (Int) -> Unit,
    onAddSet: () -> Unit,
    onUndo: () -> Unit,
    onFinish: () -> Unit,
    onDiscard: () -> Unit,
) {
    // Items: the header, Terminar, then the exercises.
    val list = rememberScalingLazyListState(initialCenterItemIndex = 2 + workout.current)
    var confirmFinish by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    ScreenScaffold(scrollState = list) { padding ->
        ScalingLazyColumn(state = list, contentPadding = padding, modifier = Modifier.fillMaxWidth(), rotaryScrollableBehavior = quietBezel(list)) {
            item { ListHeader { Text(workout.dayLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
            item {
                Button(
                    onClick = { if (workout.openSets > 0) confirmFinish = true else onFinish() },
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(painterResource(R.drawable.ic_check), contentDescription = null) },
                    label = { Text("Terminar treino") },
                    secondaryLabel = { Text("${workout.doneSets} de ${workout.doneSets + workout.openSets} séries") },
                )
            }
            workout.exercises.forEachIndexed { index, exercise ->
                item(key = "exercicio-$index") {
                    ExerciseRow(exercise, inFocus = index == workout.current, onClick = { onFocus(index) })
                }
            }
            item {
                FilledTonalButton(
                    onClick = onAddSet,
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                    label = { Text("Mais uma série") },
                    secondaryLabel = workout.exercise?.let { { Text(it.info.name, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                )
            }
            if (workout.lastDone != null) {
                item {
                    FilledTonalButton(onClick = onUndo, modifier = Modifier.fillMaxWidth(), label = { Text("Desfazer última série") })
                }
            }
            item {
                OutlinedButton(
                    onClick = { confirmDiscard = true },
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(painterResource(R.drawable.ic_close), contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    label = { Text("Descartar treino", color = MaterialTheme.colorScheme.error) },
                )
            }
        }
    }
    EndDialogs(
        workout = workout,
        finishing = confirmFinish,
        discarding = confirmDiscard,
        onDismiss = { confirmFinish = false; confirmDiscard = false },
        onFinish = onFinish,
        onDiscard = onDiscard,
    )
}

/** One exercise in the list: its animation (✓ when done, ✕ when cancelled), name and sets. The one in focus in lime. */
@Composable
private fun ExerciseRow(exercise: WorkoutExercise, inFocus: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(26.dp)
    val done = exercise.sets.count { it.done }
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (exercise.cancelled) 0.6f else 1f)
            .background(if (inFocus) colors.primaryContainer else colors.surfaceContainer, shape)
            .border(2.dp, if (inFocus) colors.primary else Color.Transparent, shape)
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box {
            ExerciseGif(exercise.info.gif, 40.dp)
            val mark = when {
                exercise.cancelled -> R.drawable.ic_close
                exercise.done -> R.drawable.ic_check
                else -> null
            }
            mark?.let {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 4.dp, y = 2.dp)
                        .size(18.dp)
                        .background(if (exercise.done) colors.primary else colors.surfaceContainerHigh, CircleShape)
                        .border(1.5.dp, Color.Black, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(it), contentDescription = null, tint = if (exercise.done) colors.onPrimary else colors.onSurface, modifier = Modifier.size(12.dp))
                }
            }
        }
        Column {
            Text(
                exercise.info.name,
                style = MaterialTheme.typography.labelMedium,
                color = if (inFocus) colors.onPrimaryContainer else colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                when {
                    exercise.cancelled -> "Cancelado · toca para retomar"
                    exercise.done -> "Feito · $done séries"
                    else -> "$done de ${exercise.sets.size} séries"
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** "Terminar?" with the sets still to do, and "Descartar o treino?". */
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
        title = { Text("Terminar?") },
        text = {
            NoHaptics()
            Text(
                (if (workout.openSets == 1) "Falta 1 série." else "Faltam ${workout.openSets} séries.") + " O que fizeste fica guardado.",
                textAlign = TextAlign.Center,
            )
        },
        confirmButton = { AlertDialogDefaults.ConfirmButton(onClick = { onDismiss(); onFinish() }) },
    )
    AlertDialog(
        visible = discarding,
        onDismissRequest = onDismiss,
        title = { Text("Descartar o treino?") },
        text = {
            NoHaptics()
            Text("As séries feitas não ficam guardadas.", textAlign = TextAlign.Center)
        },
        confirmButton = { AlertDialogDefaults.ConfirmButton(onClick = { onDismiss(); onDiscard() }) },
    )
}

/** After Terminar: how it went and where it is (on its way to the phone, or there). */
@Composable
fun SummaryScreen(item: Finished?, onClose: () -> Unit) {
    val list = rememberScalingLazyListState()
    ScreenScaffold(
        scrollState = list,
        edgeButton = { EdgeButton(onClick = onClose, buttonSize = EdgeButtonSize.Medium) { Text("Fechar") } },
    ) { padding ->
        ScalingLazyColumn(state = list, contentPadding = padding, modifier = Modifier.fillMaxWidth(), rotaryScrollableBehavior = quietBezel(list)) {
            item { ListHeader { Text("Treino terminado") } }
            if (item == null) return@ScalingLazyColumn
            val session = item.session
            note(item.label, secondary = false)
            val minutes = Lisbon.minutes(session.startedAt, session.finishedAt)
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        listOfNotNull(minutes?.let { "$it min" }, "${session.doneSets()} séries").joinToString(" · "),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    val volume = session.volumeKg()
                    if (volume > 0) Text("${java.text.NumberFormat.getIntegerInstance(java.util.Locale.forLanguageTag("pt-PT")).format(volume)} kg levantados", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

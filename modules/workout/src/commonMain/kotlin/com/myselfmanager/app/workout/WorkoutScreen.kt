package com.myselfmanager.app.workout

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.PlatformBackHandler
import com.myselfmanager.app.platform.appContext
import com.myselfmanager.app.platform.pad2
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_arrow_back
import com.myselfmanager.app.resources.ic_check
import com.myselfmanager.app.resources.ic_close
import com.myselfmanager.app.resources.ic_add
import com.myselfmanager.app.resources.ic_more
import com.myselfmanager.app.resources.ic_pause
import com.myselfmanager.app.resources.ic_play
import com.myselfmanager.app.resources.ic_skip
import com.myselfmanager.app.ui.theme.AppCard
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.GlowButton
import com.myselfmanager.app.ui.theme.HeartStart
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.ui.theme.AccentSoft
import com.myselfmanager.app.ui.theme.Muted
import com.myselfmanager.app.workout.resources.Res as WorkoutRes
import com.myselfmanager.app.workout.resources.ic_nav_chart
import com.myselfmanager.app.workout.resources.ic_undo
import org.jetbrains.compose.resources.painterResource

@Composable
fun WorkoutScreen(
    state: WorkoutUi,
    onStart: () -> Unit,
    onFocus: (Int) -> Unit,
    onToggle: (Int, Int) -> Unit,
    onBumpKg: (Int, Int, Double) -> Unit,
    onBumpReps: (Int, Int, Int) -> Unit,
    onStopRest: () -> Unit,
    onPauseRest: () -> Unit = {},
    onFinish: (Boolean) -> Unit,
    onBackToList: () -> Unit,
    /** Picks which of the plan's workouts to do now. */
    onPickWorkout: (String) -> Unit = {},
    onCancel: () -> Unit = {},
    onAddSet: (Int) -> Unit = {},
    /** Back from an exercise to the workout's list of exercises. */
    onExercises: () -> Unit = {},
    /** Ticks exercise [Int] whole, from the list. */
    onCheck: (Int) -> Unit = {},
    /** Unticks exercise [Int], from the list. */
    onUncheck: (Int) -> Unit = {},
    onResume: () -> Unit = {},
    onAddRest: (Int) -> Unit = {},
    onNotes: (String) -> Unit = {},
    onStartWork: (Int, Int) -> Unit = { _, _ -> },
    onPauseWork: () -> Unit = {},
    onStopWork: () -> Unit = {},
    /** Takes back the last set done of the exercise open, from its page. */
    onUndoSet: () -> Unit = {},
    /** Leaves the exercise open out of the workout ("Cancel exercise"). */
    onLeaveOut: () -> Unit = {},
    /** Opens the editor page for the plan the builder holds. */
    onOpenEditor: () -> Unit = {},
    /** The plan was saved: Workout trains it from now on. */
    onPlansChanged: () -> Unit = {},
    /** Opens Progress (the chart beside the title). */
    onProgress: (() -> Unit)? = null,
    /** Opens Workout's settings (the gear beside the title). */
    onSettings: (() -> Unit)? = null,
    /** Leaves Workout (the X beside the title). */
    onClose: (() -> Unit)? = null,
) {
    val pageKey = if (state.showSummary) "summary" else state.page
    AnimatedContent(
        targetState = pageKey,
        // Fade through: the old page leaves before the new one comes in, so the two never show
        // through each other.
        transitionSpec = { fadeIn(tween(200, delayMillis = 80)) togetherWith fadeOut(tween(80)) },
        label = "page",
    ) { page ->
        // Each side draws its own page: the leaving one keeps showing what it was, not the page
        // the state has already moved to.
        val builder = planBuilder()
        val editPlan = {
            builder.editPlan(state.day)
            onOpenEditor()
        }
        when {
            page == "editor" -> PlanEditor(
                model = builder,
                onClose = {
                    builder.close()
                    onBackToList()
                },
                onSaved = {
                    builder.close()
                    onPlansChanged()
                    onBackToList()
                },
            )
            // No plan yet: in place of today's session, make it.
            !state.hasPlan -> NoPlan(history = state.history.size, onCreate = editPlan, onProgress = onProgress, onSettings = onSettings, onClose = onClose)
            page == "summary" -> SummaryPage(state, onBackToList)
            page == "exercises" && state.session.exercises.isNotEmpty() -> ExercisesPage(
                state = state,
                onFocus = onFocus,
                onCheck = onCheck,
                onUncheck = onUncheck,
                onFinish = onFinish,
                onCancel = onCancel,
                onLeave = onBackToList,
                rest = RestActions(onPauseRest, onAddRest, onStopRest),
                work = WorkActions(onStartWork, onPauseWork, onStopWork),
            )
            page == "session" && state.session.exercises.isNotEmpty() -> SessionPage(
                state, onToggle, onBumpKg, onBumpReps, onStopRest, onPauseRest, onAddSet, onExercises,
                onAddRest, onNotes, WorkActions(onStartWork, onPauseWork, onStopWork),
                onUndoSet = onUndoSet,
                onLeaveOut = onLeaveOut,
                onFocus = onFocus,
            )
            else -> UserList(
                state = state,
                onStart = onStart,
                onFinish = onFinish,
                onResume = onResume,
                onPickWorkout = onPickWorkout,
                onEditPlan = editPlan,
                onProgress = onProgress,
                onSettings = onSettings,
                onClose = onClose,
            )
        }
    }
}

/** The editor's model, shared by the plan pages and kept while the app runs. */
@Composable
internal fun planBuilder(): PlanBuilderViewModel {
    val context = LocalPlatformContext.current
    return viewModel { PlanBuilderViewModel(context.appContext) }
}

/** Workout before there is a plan: a card to make it, under the tab's title. */
@Composable
private fun NoPlan(history: Int, onCreate: () -> Unit, onProgress: (() -> Unit)?, onSettings: (() -> Unit)?, onClose: (() -> Unit)?) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("workout-no-plan"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Workout", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
            WorkoutExits(onProgress, onSettings, onClose)
        }
        NoPlanCard(onCreate = onCreate)
        if (history > 0) {
            Text(
                "Workouts you've done stay in Progress.",
                style = MaterialTheme.typography.bodyMedium,
                color = Muted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun UserList(
    state: WorkoutUi,
    onStart: () -> Unit,
    onFinish: (Boolean) -> Unit,
    onResume: () -> Unit,
    onPickWorkout: (String) -> Unit = {},
    onEditPlan: () -> Unit = {},
    onProgress: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
) {
    val program = programById(state.planId ?: return)
    val planDay = program.days.firstOrNull { it.id == state.day } ?: return
    // This week's exercises: later phases of some plans swap in harder versions.
    val dayExercises = planDay.exercisesAt(program.stageFor(state.week))
    // Exercise open in the read-only view, as an index into today's session. Null when closed.
    var preview by rememberSaveable { mutableStateOf<Int?>(null) }
    val scroll = rememberScrollState()
    val resume = canResume(state.session)
    val done = state.session.finishedAt != null
    preview?.let { index ->
        ExercisePreview(
            title = planDay.label,
            exercises = dayExercises,
            doses = dayExercises.map { prescriptionFor(program, state.week, it) },
            index = index,
            onIndex = { preview = it },
            onClose = { preview = null },
        )
        return
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Workout",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            WorkoutExits(onProgress, onSettings, onClose)
        }
        // Any of the plan's workouts, whichever you feel like: the suggestion is only where it starts.
        if (program.days.size > 1) {
            WorkoutChips(program.days, selected = state.day, onPick = onPickWorkout)
        }
        com.myselfmanager.app.ui.theme.AccentCard(color = Accent, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(planDay.label, color = Ink, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${dayExercises.size} ${if (dayExercises.size == 1) "exercise" else "exercises"} · ${durationLabel(sessionSeconds(program, state.week, dayExercises))}",
                        color = Ink.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                heroGif(dayExercises)?.let { gif ->
                    Box(Modifier.size(96.dp).clip(RoundedCornerShape(22.dp)).background(Color.White)) {
                        HeroGif(gif, planDay.label, Modifier.fillMaxSize())
                    }
                }
            }
            val label = when {
                resume -> "Resume workout"
                done -> "View summary"
                state.readiness.suggestWalk -> "Log a walk"
                else -> "Start"
            }
            Surface(
                onClick = {
                    when {
                        resume -> onResume()
                        state.readiness.suggestWalk && !done -> onFinish(true)
                        else -> onStart()
                    }
                },
                shape = RoundedCornerShape(28.dp),
                color = Ink,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .semantics { contentDescription = if (resume) "Resume workout" else "Start workout" },
            ) {
                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(Res.drawable.ic_play), contentDescription = null, tint = Accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(label, color = Accent, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (state.readiness.suggestWalk) {
            com.myselfmanager.app.ui.theme.AccentCard(color = AccentSoft, modifier = Modifier.fillMaxWidth()) {
                Text("Two signs of tiredness", style = MaterialTheme.typography.titleSmall)
                Text("A walk does more for you today.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Exercises",
                color = com.myselfmanager.app.ui.theme.TextTertiary,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            TextButton(
                onClick = onEditPlan,
                modifier = Modifier.heightIn(min = 48.dp).testTag("workout-edit").semantics { contentDescription = "Edit plan" },
            ) { Text("Edit", color = AccentSoft) }
        }
        com.myselfmanager.app.ui.theme.AppCard(modifier = Modifier.fillMaxWidth()) {
            dayExercises.forEachIndexed { index, exercise ->
                val rx = prescriptionFor(program, state.week, exercise)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClickLabel = "View exercise") { preview = index }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RowGif(exercise.gif, exercise.title)
                    Text(
                        exercise.title,
                        color = MaterialTheme.colorScheme.onBackground,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${rx.sets} × ${if (program.home) compactReps(rx.reps) else rx.reps}", color = Muted, style = MaterialTheme.typography.labelMedium)
                        Text(durationLabel(exerciseSeconds(rx)), color = com.myselfmanager.app.ui.theme.TextTertiary, style = MaterialTheme.typography.labelSmall)
                    }
                    Text("›", color = com.myselfmanager.app.ui.theme.TextTertiary, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        GifCreditLine(Modifier.padding(horizontal = 4.dp))
        // Says so only when animations are missing for a workout without internet.
        CustomPlanRegistry.definition(program.id)?.let { plan ->
            val context = LocalPlatformContext.current
            OfflineReadiness(plan, onRetry = { ExerciseGifs.cache(context).prefetchInBackground(plan.id, plan.gifs()) })
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** One chip per workout of the plan; the one picked for now is filled. */
@Composable
private fun WorkoutChips(days: List<ProgramDay>, selected: String, onPick: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("workout-choice"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        days.forEach { day ->
            androidx.compose.material3.FilterChip(
                selected = day.id == selected,
                onClick = { onPick(day.id) },
                label = { Text(day.label, maxLines = 1) },
                shape = RoundedCornerShape(20.dp),
                colors = chipColors(),
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}

/** Beside Workout's title: Progress, its settings, then the X. */
@Composable
private fun WorkoutExits(onProgress: (() -> Unit)?, onSettings: (() -> Unit)?, onClose: (() -> Unit)?) {
    if (onProgress != null) {
        androidx.compose.material3.IconButton(onClick = onProgress, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(WorkoutRes.drawable.ic_nav_chart), contentDescription = "Progress", tint = MaterialTheme.colorScheme.onBackground)
        }
    }
    if (onSettings != null) com.myselfmanager.app.ui.theme.SettingsButton(onClick = onSettings, contentDescription = "Workout settings")
    if (onClose != null) com.myselfmanager.app.ui.theme.CloseButton(onClick = onClose)
}

/**
 * One exercise of the workout under way, as on the watch: its animation, then one set at a time.
 * "Set 2 of 3" with its kg and reps, and Done; then the rest counting down, and Skip rest; a timed
 * set counts down with Start, Pause and Continue. Under the main button, once a set is done,
 * Undo last set (one set back each time, as far as the first). In More, how to do it, one more set,
 * the notes and Cancel exercise (left out, after asking). When its last set is
 * done, or it is left out, the workout goes back to its list of exercises; so do the arrow and back,
 * to pick another.
 */
@Composable
private fun SessionPage(
    state: WorkoutUi,
    onToggle: (Int, Int) -> Unit,
    onBumpKg: (Int, Int, Double) -> Unit,
    onBumpReps: (Int, Int, Int) -> Unit,
    onStopRest: () -> Unit,
    onPauseRest: () -> Unit,
    onAddSet: (Int) -> Unit,
    onExercises: () -> Unit,
    onAddRest: (Int) -> Unit,
    onNotes: (String) -> Unit,
    work: WorkActions,
    onUndoSet: () -> Unit,
    onLeaveOut: () -> Unit,
    onFocus: (Int) -> Unit,
) {
    val exercises = state.session.exercises
    val current = state.exerciseIndex.coerceIn(0, exercises.lastIndex)
    val header = exercises[current]
    val program = programById(state.planId ?: state.session.planId)
    val cue = sessionCue(state.session, header)
    val plan = planFor(program, state.day, header, state.week)
    val dose = plan?.let { prescriptionFor(program, state.week, it) }
    // A set against the clock ("30 s") shows its seconds and a countdown instead of kg and reps.
    val timed = dose?.let { timedWork(it.reps) }
    // Nothing to load at home, nor in a body-weight exercise at the gym.
    val showKg = !program.home && plan?.equip != "Body weight"
    val over = exerciseOver(header)
    val next = nextSet(header)
    val running = state.work?.takeIf { it.exercise == current }
    val finishedExercises = exercises.count(::exerciseDone)
    var enlarged by rememberSaveable { mutableStateOf(false) }
    var moreActions by rememberSaveable { mutableStateOf(false) }
    var confirmLeaveOut by rememberSaveable { mutableStateOf(false) }
    PlatformBackHandler {
        when {
            confirmLeaveOut -> confirmLeaveOut = false
            moreActions -> moreActions = false
            enlarged -> enlarged = false
            else -> onExercises()
        }
    }
    Column(Modifier.fillMaxSize().background(Color.Transparent)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onExercises, modifier = Modifier.size(48.dp).testTag("to-exercises")) {
                Icon(painterResource(Res.drawable.ic_arrow_back), contentDescription = "Exercises", tint = MaterialTheme.colorScheme.onBackground)
            }
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Exercise ${current + 1} of ${exercises.size} · $finishedExercises done",
                    color = Muted,
                    style = MaterialTheme.typography.labelLarge,
                )
                LinearProgressIndicator(
                    progress = { finishedExercises / exercises.size.toFloat() },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = Accent,
                    trackColor = com.myselfmanager.app.ui.theme.SurfaceHigh,
                    drawStopIndicator = {},
                )
            }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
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
                    name = header.name,
                    cues = cue.steps,
                    modifier = Modifier.fillMaxSize(),
                    onClick = { enlarged = true },
                )
                if (hasExerciseMedia(cue.gif)) GifCreditOverlay(Modifier.align(Alignment.BottomEnd))
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        header.name,
                        color = MaterialTheme.colorScheme.onBackground,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (cue.muscles.isNotBlank()) {
                        Text(cue.muscles, color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    // Without loads to read, the target is the dose itself. A plan of yours shows the dose you wrote.
                    if ((program.home || program.custom) && dose != null) {
                        Text(
                            dose.doseLine(),
                            color = AccentSoft,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    plan?.note?.takeIf { it.isNotBlank() && program.custom }?.let { note ->
                        Text(note, color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                Surface(
                    onClick = { moreActions = true },
                    shape = RoundedCornerShape(50),
                    color = com.myselfmanager.app.ui.theme.Surface,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(painterResource(Res.drawable.ic_more), contentDescription = null, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(18.dp))
                        Text("More", color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            // A timed set of another exercise, still counting.
            state.work?.takeIf { it.exercise != current }?.let { other ->
                WorkBar(work = other, exerciseName = exercises.getOrNull(other.exercise)?.name, onPause = work.onPause, onStop = work.onStop)
            }
            val restLeft = state.restLeft
            when {
                over -> {
                    // Done with it while the rest counts: the rest still shows, with its own Skip.
                    restLeft?.let { RestBar(it, state.restPaused, onPauseRest, { onAddRest(15) }, onStopRest) }
                    OverCard(header, onAddSet = { onAddSet(current) }, onResume = { onFocus(current) })
                }
                restLeft != null -> RestCard(
                    left = restLeft,
                    total = state.restLabel?.let(::restSeconds) ?: restLeft,
                    paused = state.restPaused,
                    next = "Next · ${setLabel(header)} · ${setText(header, next, timed, showKg)}",
                    onPause = onPauseRest,
                    onAdd = { onAddRest(15) },
                )
                timed != null -> TimedCard(header, timed, running, onStop = work.onStop)
                next != null -> SetCard(
                    exercise = header,
                    set = header.sets[next],
                    showKg = showKg,
                    onKg = { delta -> onBumpKg(current, next, delta) },
                    onReps = { delta -> onBumpReps(current, next, delta) },
                )
            }
        }
        // Fixed at the bottom, as on the watch: the main button, and under it Undo.
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when {
                over -> MainAction("Exercises", null, onExercises)
                state.restLeft != null -> MainAction("Skip rest", Res.drawable.ic_skip, onStopRest)
                timed != null && next != null -> when {
                    running == null -> MainAction("Start", Res.drawable.ic_play) { work.onStart(current, next) }
                    running.paused -> MainAction("Continue", Res.drawable.ic_play, work.onPause)
                    else -> MainAction("Pause", Res.drawable.ic_pause, work.onPause)
                }
                next != null -> MainAction("Done", Res.drawable.ic_check) { onToggle(current, next) }
            }
            // With no set to undo it is not seen, but keeps its place: the main button never moves.
            val canUndo = header.sets.any { it.done } && state.session.finishedAt == null
            SecondaryAction(
                text = "Undo last set",
                icon = WorkoutRes.drawable.ic_undo,
                enabled = canUndo,
                onClick = onUndoSet,
                modifier = Modifier.fillMaxWidth().then(if (canUndo) Modifier else Modifier.alpha(0f).clearAndSetSemantics {}),
            )
        }
        if (moreActions) {
            com.myselfmanager.app.ui.theme.DismissDialog(onDismiss = { moreActions = false }, title = header.name) {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ExerciseInfo(cue, dose)
                    Spacer(Modifier.height(8.dp))
                    ActionRow("Add set") { onAddSet(current) }
                    var notes by rememberSaveable { mutableStateOf(state.session.notes) }
                    androidx.compose.material3.OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it; onNotes(it) },
                        label = { Text("Workout notes") },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    )
                    if (!over) {
                        ActionRow("Cancel exercise", color = HeartStart) {
                            moreActions = false
                            confirmLeaveOut = true
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
        if (confirmLeaveOut) {
            val left = header.sets.count { !it.done }
            com.myselfmanager.app.ui.theme.DismissDialog(
                onDismiss = { confirmLeaveOut = false },
                title = "Cancel exercise?",
                confirm = {
                    TextButton(onClick = {
                        confirmLeaveOut = false
                        onLeaveOut()
                    }, modifier = Modifier.heightIn(min = 48.dp).testTag("cancel-exercise-confirm")) { Text("Cancel exercise", color = HeartStart) }
                },
                dismiss = {
                    TextButton(onClick = { confirmLeaveOut = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Continue") }
                },
            ) {
                Text("${header.name}: " + if (left == 1) "the set left stays undone." else "the $left sets left stay undone.")
            }
        }
        if (enlarged) GifZoom(cue.gif, header.name, cue.steps) { enlarged = false }
    }
}

/** "62.5 kg × 8", "8 reps" or "30 s per side": set [index] of [exercise] as it will be done. */
private fun setText(exercise: LoggedExercise, index: Int?, timed: TimedWork?, showKg: Boolean): String {
    if (timed != null) return timedLabel(timed) + if (timed.sides == 2) " per side" else ""
    val set = index?.let { exercise.sets.getOrNull(it) } ?: return ""
    val reps = set.reps?.toString() ?: "—"
    return if (showKg) "${set.kg?.let { formatKg(it) } ?: "—"} kg × $reps" else "$reps reps"
}

/** The card under the exercise's name: what there is to do now. */
@Composable
private fun ActionCard(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/** A set to do: "Set 2 of 3" and its kg and reps, moved with − and +. Done is the main button. */
@Composable
private fun SetCard(exercise: LoggedExercise, set: LoggedSet, showKg: Boolean, onKg: (Double) -> Unit, onReps: (Int) -> Unit) {
    ActionCard(Modifier.testTag("set-card")) {
        Text(setLabel(exercise), color = AccentSoft, style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (showKg) ValueStepper("kg", set.kg?.let { formatKg(it) } ?: "—", { onKg(-2.5) }, { onKg(2.5) }, Modifier.weight(1f))
            ValueStepper("reps", set.reps?.toString() ?: "—", { onReps(-1) }, { onReps(1) }, Modifier.weight(1f))
        }
    }
}

/** A value of the set, large, between − and +. */
@Composable
private fun ValueStepper(label: String, value: String, minus: () -> Unit, plus: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(com.myselfmanager.app.ui.theme.SurfaceHigh)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = minus, modifier = Modifier.size(48.dp).semantics { contentDescription = "Decrease $label" }) {
                Text("−", fontSize = 26.sp, color = MaterialTheme.colorScheme.onBackground)
            }
            Text(
                value,
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = plus, modifier = Modifier.size(48.dp).semantics { contentDescription = "Increase $label" }) {
                Text("+", fontSize = 26.sp, color = MaterialTheme.colorScheme.onBackground)
            }
        }
        Text(label, color = Muted, style = MaterialTheme.typography.labelMedium)
    }
}

/** The rest after a set: what is left of it, large, with pause and +15 s, and the set that comes next. Skip is the main button. */
@Composable
private fun RestCard(left: Int, total: Int, paused: Boolean, next: String, onPause: () -> Unit, onAdd: () -> Unit) {
    ActionCard(
        Modifier
            .testTag("rest-card")
            .semantics(mergeDescendants = false) { contentDescription = "Rest ${formatClock(left)}" + if (paused) ", paused" else "" },
    ) {
        Text(if (paused) "Rest paused" else "Rest", color = AccentSoft, style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPause, modifier = Modifier.size(48.dp)) {
                Icon(
                    painterResource(if (paused) Res.drawable.ic_play else Res.drawable.ic_pause),
                    contentDescription = if (paused) "Resume rest" else "Pause rest",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                formatClock(left),
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.displayMedium,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            TextButton(onClick = onAdd, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "15 more seconds" }) {
                Text("+15 s", color = AccentSoft, style = MaterialTheme.typography.labelLarge)
            }
        }
        LinearProgressIndicator(
            progress = { if (total <= 0) 0f else (left.toFloat() / total).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = AccentSoft,
            trackColor = com.myselfmanager.app.ui.theme.SurfaceHigh,
            drawStopIndicator = {},
        )
        Text(next, color = Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * A set against the clock: "Set 2 of 3" and its seconds; once started, the countdown (which side,
 * on two-sided sets) and a bar for the whole set. Start, Pause and Continue are the main button.
 */
@Composable
private fun TimedCard(exercise: LoggedExercise, work: TimedWork, running: WorkTimer?, onStop: () -> Unit) {
    ActionCard(
        Modifier
            .testTag("timed-card")
            .semantics(mergeDescendants = false) {
                contentDescription = if (running == null) "${setLabel(exercise)}, ${timedSpoken(work)}" else "${formatClock(running.sideLeft)} left"
            },
    ) {
        Text(setLabel(exercise), color = AccentSoft, style = MaterialTheme.typography.titleSmall)
        Text(
            if (running == null) timedLabel(work) else formatClock(running.sideLeft),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.displayMedium,
        )
        val side = when {
            work.sides < 2 -> if (running?.paused == true) "Paused" else null
            running == null -> "per side"
            else -> (if (running.side == 1) "1st side" else "2nd side") + if (running.paused) " · paused" else ""
        }
        side?.let { Text(it, color = Muted, style = MaterialTheme.typography.labelLarge) }
        if (running != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(
                    progress = { running.progress },
                    modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = Accent,
                    trackColor = com.myselfmanager.app.ui.theme.SurfaceHigh,
                    drawStopIndicator = {},
                )
                TextButton(onClick = onStop, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Stop", color = AccentSoft, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/**
 * An exercise you are done with: every set done (one more set?) or left out (resume it?). The main
 * button goes back to the list, to pick the next one.
 */
@Composable
private fun OverCard(exercise: LoggedExercise, onAddSet: () -> Unit, onResume: () -> Unit) {
    val done = exercise.sets.count { it.done }
    ActionCard(Modifier.testTag("over-card")) {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (exercise.leftOut) com.myselfmanager.app.ui.theme.SurfaceHigh else Accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (exercise.leftOut) Res.drawable.ic_close else Res.drawable.ic_check),
                contentDescription = null,
                tint = if (exercise.leftOut) MaterialTheme.colorScheme.onBackground else Ink,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            if (exercise.leftOut) "Left out · $done of ${setsText(exercise.sets.size)}" else "Done · ${setsText(done)}",
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.titleMedium,
        )
        if (exercise.leftOut) {
            SecondaryAction("Resume", Res.drawable.ic_play, onClick = onResume)
        } else {
            SecondaryAction("1 set", Res.drawable.ic_add, onClick = onAddSet)
        }
    }
}

private fun setsText(count: Int): String = if (count == 1) "1 set" else "$count sets"

/** The page's main button, at the bottom: Done, Skip rest, Start, Pause, Continue or Exercises. */
@Composable
private fun MainAction(text: String, icon: org.jetbrains.compose.resources.DrawableResource?, onClick: () -> Unit) {
    GlowButton(onClick = onClick, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("main-action")) {
        icon?.let {
            Icon(painterResource(it), contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

/** A button under the main one: Undo last set; and in the card, Resume and 1 set. */
@Composable
private fun SecondaryAction(
    text: String,
    icon: org.jetbrains.compose.resources.DrawableResource,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val tint = if (enabled) MaterialTheme.colorScheme.onBackground else Muted.copy(alpha = 0.6f)
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(24.dp),
        color = com.myselfmanager.app.ui.theme.SurfaceHigh,
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(text, color = tint, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun ActionRow(label: String, color: Color = MaterialTheme.colorScheme.onBackground, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = com.myselfmanager.app.ui.theme.SurfaceHigh,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
            Text(label, color = color, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
internal fun RestBar(left: Int, paused: Boolean, onPause: () -> Unit, onAdd: () -> Unit, onSkip: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(AccentSoft)
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .semantics(mergeDescendants = false) { contentDescription = "Rest ${formatClock(left)}" + if (paused) ", paused" else "" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(if (paused) "Rest paused" else "Rest", color = Ink.copy(alpha = 0.72f), style = MaterialTheme.typography.labelMedium)
            Text(formatClock(left), color = Ink, style = MaterialTheme.typography.headlineSmall)
        }
        IconButton(onClick = onPause, modifier = Modifier.size(48.dp)) {
            Icon(
                painterResource(if (paused) Res.drawable.ic_play else Res.drawable.ic_pause),
                contentDescription = if (paused) "Resume rest" else "Pause rest",
                tint = Ink,
            )
        }
        TextButton(onClick = onAdd, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "15 more seconds" }) {
            Text("+15 s", color = Ink, style = MaterialTheme.typography.labelLarge)
        }
        IconButton(onClick = onSkip, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(Res.drawable.ic_skip), contentDescription = "Skip rest", tint = Ink)
        }
    }
}

/** What the player can do with a timed set: start its countdown, pause or resume it, stop it. */
internal class WorkActions(
    val onStart: (Int, Int) -> Unit,
    val onPause: () -> Unit,
    val onStop: () -> Unit,
)

/**
 * The countdown of a timed set: seconds left on the current side, a bar for the whole set,
 * pause and stop. [exerciseName] is shown when the set belongs to another exercise than the one on screen.
 */
@Composable
internal fun WorkBar(work: WorkTimer, exerciseName: String?, onPause: () -> Unit, onStop: () -> Unit) {
    val label = buildString {
        append("Set ${work.set + 1}")
        if (work.sides == 2) append(" · side ${work.side}")
        if (exerciseName != null) append(" · $exerciseName")
        if (work.paused) append(" · paused")
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Accent)
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 12.dp)
            .testTag("work-bar")
            .semantics(mergeDescendants = false) { contentDescription = "$label, ${formatClock(work.sideLeft)} left" },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, color = Ink.copy(alpha = 0.72f), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(formatClock(work.sideLeft), color = Ink, style = MaterialTheme.typography.headlineMedium)
            }
            IconButton(onClick = onPause, modifier = Modifier.size(48.dp)) {
                Icon(
                    painterResource(if (work.paused) Res.drawable.ic_play else Res.drawable.ic_pause),
                    contentDescription = if (work.paused) "Resume set" else "Pause set",
                    tint = Ink,
                )
            }
            TextButton(onClick = onStop, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Stop", color = Ink, style = MaterialTheme.typography.labelLarge)
            }
        }
        LinearProgressIndicator(
            progress = { work.progress },
            modifier = Modifier.fillMaxWidth().padding(end = 12.dp, top = 4.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = Ink,
            trackColor = Ink.copy(alpha = 0.16f),
            drawStopIndicator = {},
        )
    }
}

private fun timedSpoken(work: TimedWork): String {
    val amount = if (work.seconds >= 60 && work.seconds % 60 == 0) {
        val minutes = work.seconds / 60
        if (minutes == 1) "1 minute" else "$minutes minutes"
    } else {
        if (work.seconds == 1) "1 second" else "${work.seconds} seconds"
    }
    return if (work.sides == 2) "$amount per side" else amount
}

@Composable
private fun SummaryPage(state: WorkoutUi, onBack: () -> Unit) {
    val earlier = state.history.filter { it.date != state.session.date || it.day != state.session.day }
    val summary = recap(state.session, earlier)
    // At home there is no load: the tiles count reps (or time) and the records are the best reps.
    // The session's own plan decides, also for a session saved with a plan that has since been replaced.
    val sessionPlan = programById(state.session.planId)
    val homeSummary = if (sessionPlan.home) homeRecap(state.session, earlier) else null
    val records = homeSummary?.records ?: summary.prs
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Summary", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
            com.myselfmanager.app.ui.theme.CloseButton(onClick = onBack)
        }
        com.myselfmanager.app.ui.theme.AccentCard(color = Accent, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Ink), contentAlignment = Alignment.Center) {
                Icon(painterResource(Res.drawable.ic_check), contentDescription = null, tint = Accent, modifier = Modifier.size(24.dp))
            }
            Text("Workout done", style = MaterialTheme.typography.headlineSmall, color = Ink)
            Text(
                listOfNotNull(
                    sessionPlan.days.firstOrNull { it.id == state.session.day }?.label,
                    state.session.durationMinutes?.let { "$it min" },
                ).joinToString(" · "),
                color = Ink.copy(alpha = 0.72f),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                homeSummary == null -> StatTile(formatKg(summary.volumeKg), "kg volume", Modifier.weight(1f))
                homeSummary.reps > 0 -> StatTile("${homeSummary.reps}", if (homeSummary.reps == 1) "rep" else "reps", Modifier.weight(1f))
                else -> StatTile(formatClock(homeSummary.seconds), "of work", Modifier.weight(1f))
            }
            StatTile("${summary.setsDone}/${summary.setsPlanned}", "sets", Modifier.weight(1f))
            if (records.isNotEmpty()) StatTile("${records.size}", if (records.size == 1) "record" else "records", Modifier.weight(1f))
        }
        if (records.isNotEmpty()) {
            var all by rememberSaveable { mutableStateOf(false) }
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Text("Records", style = MaterialTheme.typography.titleMedium)
                records.take(TOP_RECORDS).forEach { RecordRow(it) }
                val more = records.drop(TOP_RECORDS)
                if (more.isNotEmpty()) {
                    com.myselfmanager.app.ui.theme.FoldRow("and ${more.size} more", all, { all = !all }, tag = "more-records")
                    if (all) more.forEach { RecordRow(it) }
                }
            }
        }
        state.banner?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodySmall) }
        GlowButton(onClick = onBack, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Back to workout") }
    }
}

/** Records the summary shows before "and 7 more". */
private const val TOP_RECORDS = 3

@Composable
private fun RecordRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(AccentSoft))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 16.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Text(label, color = Muted, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

private fun formatClock(seconds: Int): String = "${seconds / 60}:${pad2(seconds % 60)}"

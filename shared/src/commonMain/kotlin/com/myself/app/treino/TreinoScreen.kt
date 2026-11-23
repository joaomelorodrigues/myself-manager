package com.myself.app.treino

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.PlatformBackHandler
import com.myself.app.platform.appContext
import com.myself.app.platform.pad2
import com.myself.app.resources.Res
import com.myself.app.resources.ic_info
import com.myself.app.resources.ic_edit
import com.myself.app.resources.ic_check
import com.myself.app.resources.ic_layers
import com.myself.app.resources.ic_more
import com.myself.app.resources.ic_pause
import com.myself.app.resources.ic_play
import com.myself.app.resources.ic_skip
import com.myself.app.resources.ic_tune
import com.myself.app.ui.theme.AppCard
import com.myself.app.ui.theme.Blue
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.Hairline
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.Navy
import com.myself.app.ui.theme.Primary
import com.myself.app.ui.theme.TextSecondary
import com.myself.app.ui.theme.Ink
import com.myself.app.ui.theme.Lilac
import com.myself.app.ui.theme.Lime
import androidx.compose.foundation.layout.heightIn
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource

@Composable
fun TreinoScreen(
    state: TreinoUi,
    onStart: () -> Unit,
    onFocus: (Int) -> Unit,
    onToggle: (Int, Int) -> Unit,
    onBumpKg: (Int, Int, Double) -> Unit,
    onBumpReps: (Int, Int, Int) -> Unit,
    onLight: (Boolean) -> Unit,
    onStopRest: () -> Unit,
    onPauseRest: () -> Unit = {},
    onFinish: (Boolean) -> Unit,
    onBackToList: () -> Unit,
    onOpenPlans: () -> Unit = {},
    onOpenDetail: (String) -> Unit = {},
    onStartPlan: (String, LocalDate) -> Unit = { _, _ -> },
    /** Picks which of the plan's workouts to do now. */
    onPickWorkout: (String) -> Unit = {},
    onCancel: () -> Unit = {},
    onAddSet: (Int) -> Unit = {},
    onSkip: () -> Unit = {},
    onResume: () -> Unit = {},
    onAddRest: (Int) -> Unit = {},
    onNotes: (String) -> Unit = {},
    onStartWork: (Int, Int) -> Unit = { _, _ -> },
    onPauseWork: () -> Unit = {},
    onStopWork: () -> Unit = {},
    /** Opens "Criar o meu plano" (the editor page) for the plan the builder holds. */
    onOpenEditor: () -> Unit = {},
    /** A plan of yours was saved or deleted: the active plan may have changed. */
    onPlansChanged: () -> Unit = {},
) {
    val pageKey = if (state.showSummary) "resumo" else state.page
    AnimatedContent(
        targetState = pageKey,
        // Fade through: the old page leaves before the new one comes in, so the two never show
        // through each other.
        transitionSpec = { fadeIn(tween(200, delayMillis = 80)) togetherWith fadeOut(tween(80)) },
        label = "pagina",
    ) { page ->
        // Each side draws its own page: the leaving one keeps showing what it was, not the page
        // the state has already moved to.
        when {
            page == "planos" -> {
                val builder = planBuilder()
                PlanLibrary(
                    activeId = state.planId,
                    onOpen = onOpenDetail,
                    onBack = onBackToList,
                    onCreate = {
                        builder.newPlan()
                        onOpenEditor()
                    },
                )
            }
            page == "detalhe" && (state.detailPlanId ?: state.planId) != null -> {
                val viewed = state.detailPlanId ?: state.planId ?: return@AnimatedContent
                val program = programById(viewed)
                val builder = planBuilder()
                PlanDetail(
                    program = program,
                    active = viewed == state.planId,
                    // Back to where it was opened: today's list ("Ver plano") or the library.
                    onBack = if (state.detailFrom == "planos") onOpenPlans else onBackToList,
                    onStart = { date -> onStartPlan(viewed, date) },
                    onEdit = if (program.custom) {
                        {
                            builder.edit(program.id)
                            onOpenEditor()
                        }
                    } else {
                        null
                    },
                )
            }
            page == "editor" -> {
                val builder = planBuilder()
                PlanEditor(
                    model = builder,
                    activeId = state.planId,
                    onClose = { savedId ->
                        builder.close()
                        if (savedId != null) onOpenDetail(savedId) else onOpenPlans()
                    },
                    onStart = { id, date ->
                        builder.close()
                        onStartPlan(id, date)
                    },
                    onSaved = onPlansChanged,
                    onDeleted = {
                        onPlansChanged()
                        onOpenPlans()
                    },
                )
            }
            // No plan: in place of today's session, make one or pick a ready one.
            !state.hasPlan -> {
                val builder = planBuilder()
                NoPlan(
                    history = state.history.size,
                    onCreate = {
                        builder.newPlan()
                        onOpenEditor()
                    },
                    onLibrary = onOpenPlans,
                )
            }
            page == "resumo" -> Resumo(state, onBackToList)
            page == "sessao" && state.session.exercises.isNotEmpty() -> Sessao(
                state, onFocus, onToggle, onBumpKg, onBumpReps, onStopRest, onPauseRest, onFinish, onCancel, onAddSet, onSkip, onBackToList,
                onAddRest, onNotes, WorkActions(onStartWork, onPauseWork, onStopWork),
            )
            else -> {
                val builder = planBuilder()
                val planId = state.planId
                Lista(
                    state = state,
                    onStart = onStart,
                    onLight = onLight,
                    onFinish = onFinish,
                    onOpenPlans = onOpenPlans,
                    onResume = onResume,
                    onPickWorkout = onPickWorkout,
                    onViewPlan = { planId?.let(onOpenDetail) },
                    onEditPlan = if (planId != null && programById(planId).custom) {
                        {
                            builder.edit(planId)
                            onOpenEditor()
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

/** The editor's model, shared by the plan pages (and Hoje's "Criar plano") and kept while the app runs. */
@Composable
internal fun planBuilder(): PlanBuilderViewModel {
    val context = LocalPlatformContext.current
    return viewModel { PlanBuilderViewModel(context.appContext) }
}

/** Treino without a plan: the same card as on Hoje, under the tab's title. */
@Composable
private fun NoPlan(history: Int, onCreate: () -> Unit, onLibrary: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("treino-no-plan"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Treino", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        NoPlanCard(onCreate = onCreate, onLibrary = onLibrary)
        if (history > 0) {
            Text(
                "Os treinos já feitos continuam em Progresso.",
                style = MaterialTheme.typography.bodyMedium,
                color = Muted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun Lista(
    state: TreinoUi,
    onStart: () -> Unit,
    onLight: (Boolean) -> Unit,
    onFinish: (Boolean) -> Unit,
    onOpenPlans: () -> Unit,
    onResume: () -> Unit,
    onPickWorkout: (String) -> Unit = {},
    onViewPlan: () -> Unit = {},
    onEditPlan: (() -> Unit)? = null,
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
            title = "${planDay.label} · Semana ${state.week}",
            exercises = dayExercises,
            doses = dayExercises.map { prescriptionFor(program, state.week, it, state.light) },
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
        Text("Treino", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        PlanSummaryCard(
            program = program,
            week = state.week,
            phaseName = state.phaseName,
            onView = onViewPlan,
            onChange = onOpenPlans,
            onEdit = onEditPlan,
        )
        com.myself.app.ui.theme.SectionLabel("Hoje")
        // Any of the plan's workouts, whichever you feel like: the suggestion is only where it starts.
        if (program.days.size > 1) {
            WorkoutChips(program.days, selected = state.day, onPick = onPickWorkout)
        }
        com.myself.app.ui.theme.AccentCard(color = Lime, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        listOf("Semana ${state.week}", state.phaseName.substringBefore(" · ")).filter { it.isNotBlank() }.joinToString(" · "),
                        color = Ink.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(planDay.label, color = Ink, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${dayExercises.size} exercícios · ${durationLabel(sessionSeconds(program, state.week, dayExercises, state.light))}" +
                            if (state.light) " · leve" else "",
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
                resume -> "Retomar treino"
                done -> "Ver resumo"
                state.readiness.suggestWalk -> "Registar caminhada"
                else -> "Começar"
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
                    .semantics { contentDescription = if (resume) "Retomar treino" else "Começar treino" },
            ) {
                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(Res.drawable.ic_play), contentDescription = null, tint = Lime, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(label, color = Lime, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (!done) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Esforço de hoje", color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (state.light) "Menos uma série e menos esforço." else "Como o plano manda.",
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                com.myself.app.ui.theme.SegmentedTabs(
                    items = listOf("Normal", "Leve"),
                    selected = if (state.light) 1 else 0,
                    onSelect = { onLight(it == 1) },
                    modifier = Modifier.width(180.dp),
                )
            }
        }
        if (state.readiness.suggestWalk) {
            com.myself.app.ui.theme.AccentCard(color = Lilac, modifier = Modifier.fillMaxWidth()) {
                Text("Dois sinais de cansaço", style = MaterialTheme.typography.titleSmall)
                Text("Hoje uma caminhada rende mais. Se treinares, escolhe o esforço Leve.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            com.myself.app.ui.theme.SectionLabel("Exercícios", Modifier.weight(1f).alignByBaseline())
            TextButton(onClick = { preview = 0 }, modifier = Modifier.heightIn(min = 48.dp).alignByBaseline()) {
                Text("Ver exercícios", color = Lilac, style = MaterialTheme.typography.labelLarge)
            }
        }
        com.myself.app.ui.theme.AppCard(modifier = Modifier.fillMaxWidth()) {
            dayExercises.forEachIndexed { index, exercise ->
                val rx = prescriptionFor(program, state.week, exercise, state.light)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClickLabel = "Ver exercício") { preview = index },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(com.myself.app.ui.theme.SurfaceHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${index + 1}", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
                    }
                    Text(
                        exercise.pt,
                        color = MaterialTheme.colorScheme.onBackground,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${rx.sets} × ${if (program.home) compactReps(rx.reps) else rx.reps}", color = Muted, style = MaterialTheme.typography.labelMedium)
                        Text(durationLabel(exerciseSeconds(rx)), color = com.myself.app.ui.theme.TextTertiary, style = MaterialTheme.typography.labelSmall)
                    }
                    Text("›", color = com.myself.app.ui.theme.TextTertiary, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** One chip per workout of the plan; the one picked for now is filled. */
@Composable
private fun WorkoutChips(days: List<ProgramDay>, selected: String, onPick: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("treino-escolha"),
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

/** The active plan: where you are in it, and what you can do with it, in one place. */
@Composable
private fun PlanSummaryCard(
    program: TrainingProgram,
    week: Int,
    phaseName: String,
    onView: () -> Unit,
    onChange: () -> Unit,
    onEdit: (() -> Unit)?,
) {
    val endless = program.weeks >= ENDLESS_WEEKS
    com.myself.app.ui.theme.AppCard(onClick = onView, modifier = Modifier.fillMaxWidth().testTag("treino-plano")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(Lilac.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(Res.drawable.ic_layers), contentDescription = null, tint = Lilac, modifier = Modifier.size(26.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("O teu plano", color = Muted, style = MaterialTheme.typography.labelMedium)
                Text(program.name, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(
                        if (endless) "Semana $week" else "Semana $week de ${program.weeks}",
                        phaseName.substringAfter(" · ", phaseName).takeIf { it.isNotBlank() && !program.custom },
                    ).filterNotNull().joinToString(" · "),
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!endless) {
            LinearProgressIndicator(
                progress = { (week.toFloat() / program.weeks).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = Lilac,
                trackColor = com.myself.app.ui.theme.SurfaceHigh,
                drawStopIndicator = {},
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlanAction("Ver plano", Res.drawable.ic_info, onView, Modifier.weight(1f))
            PlanAction("Mudar", Res.drawable.ic_layers, onChange, Modifier.weight(1f))
            if (onEdit != null) PlanAction("Editar", Res.drawable.ic_edit, onEdit, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PlanAction(label: String, icon: org.jetbrains.compose.resources.DrawableResource, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = com.myself.app.ui.theme.SurfaceHigh,
        modifier = modifier.heightIn(min = 44.dp).semantics { contentDescription = if (label == "Mudar") "Mudar de plano" else label },
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = Lilac, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun Sessao(
    state: TreinoUi,
    onFocus: (Int) -> Unit,
    onToggle: (Int, Int) -> Unit,
    onBumpKg: (Int, Int, Double) -> Unit,
    onBumpReps: (Int, Int, Int) -> Unit,
    onStopRest: () -> Unit,
    onPauseRest: () -> Unit,
    onFinish: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onAddSet: (Int) -> Unit,
    onSkip: () -> Unit,
    onLeave: () -> Unit,
    onAddRest: (Int) -> Unit,
    onNotes: (String) -> Unit,
    work: WorkActions,
) {
    val exercises = state.session.exercises
    val current = state.exerciseIndex.coerceIn(0, exercises.lastIndex)
    val header = exercises[current]
    val program = programById(state.planId ?: state.session.planId)
    val cue = sessionCue(state.session, header)
    val plan = planFor(program, state.day, header, state.week)
    val dose = plan?.let { prescriptionFor(program, state.week, it, state.light) }
    // A set against the clock ("30 s") shows its seconds and a countdown instead of kg and reps.
    val timed = dose?.let { timedWork(it.reps) }
    val exerciseDone = header.sets.isNotEmpty() && header.sets.all { it.done }
    val finishedExercises = exercises.count { it.sets.isNotEmpty() && it.sets.all { set -> set.done } }
    var confirmCancel by rememberSaveable { mutableStateOf(false) }
    var confirmFinish by rememberSaveable { mutableStateOf(false) }
    var enlarged by rememberSaveable { mutableStateOf(false) }
    var maisAcoes by rememberSaveable { mutableStateOf(false) }
    val open = openSets(state.session)
    PlatformBackHandler {
        when {
            confirmCancel -> confirmCancel = false
            confirmFinish -> confirmFinish = false
            maisAcoes -> maisAcoes = false
            enlarged -> enlarged = false
            else -> onLeave()
        }
    }
    Column(Modifier.fillMaxSize().background(Color.Transparent)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Exercício ${current + 1} de ${exercises.size}",
                    color = Muted,
                    style = MaterialTheme.typography.labelLarge,
                )
                LinearProgressIndicator(
                    progress = { finishedExercises / exercises.size.toFloat() },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = Lime,
                    trackColor = com.myself.app.ui.theme.SurfaceHigh,
                    drawStopIndicator = {},
                )
            }
            Spacer(Modifier.width(8.dp))
            com.myself.app.ui.theme.CloseButton(onClick = onLeave)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(220.dp)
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
                    val meta = listOfNotNull(cue.muscles.takeIf { it.isNotBlank() }, if (exerciseDone) "feito" else null).joinToString(" · ")
                    if (meta.isNotBlank()) Text(meta, color = if (exerciseDone) Lime else Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // Without loads to read, the target is the dose itself. A plan of yours shows the dose you wrote.
                    if ((program.home || program.custom) && dose != null) {
                        Text(
                            listOfNotNull("${dose.sets} × ${dose.reps}", restSeconds(dose.rest)?.let { "descanso ${dose.rest}" }).joinToString(" · "),
                            color = Lilac,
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
                    onClick = { maisAcoes = true },
                    shape = RoundedCornerShape(50),
                    color = com.myself.app.ui.theme.Surface,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(painterResource(Res.drawable.ic_more), contentDescription = null, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(18.dp))
                        Text("Mais", color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            state.work?.let { running ->
                WorkBar(
                    work = running,
                    exerciseName = exercises.getOrNull(running.exercise)?.name.takeIf { running.exercise != current },
                    onPause = work.onPause,
                    onStop = work.onStop,
                )
            }
            state.restLeft?.let { left ->
                RestBar(left, state.restPaused, onPauseRest, { onAddRest(15) }, onStopRest)
            }
            header.sets.forEachIndexed { setIndex, set ->
                if (timed != null) {
                    TimedSetRow(
                        index = setIndex,
                        work = timed,
                        done = set.done,
                        running = state.work?.let { it.exercise == current && it.set == setIndex } == true,
                        onStart = { work.onStart(current, setIndex) },
                        onToggle = { onToggle(current, setIndex) },
                    )
                } else {
                    SetRow(
                        index = setIndex,
                        kg = set.kg,
                        reps = set.reps,
                        done = set.done,
                        onToggle = { onToggle(current, setIndex) },
                        onKg = { delta -> onBumpKg(current, setIndex, delta) },
                        onReps = { delta -> onBumpReps(current, setIndex, delta) },
                        // Nothing to load at home, nor in a body-weight exercise at the gym.
                        showKg = !program.home && plan?.equip != "Peso corporal",
                    )
                }
            }
        }
        // Fixed bottom bar: the exercise pills sit just above Terminar, so they stay in the same
        // place whatever the number of sets.
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (exercises.size > 1) {
                ExercisePager(
                    names = exercises.map { it.name },
                    current = current,
                    onSelect = onFocus,
                    complete = { index -> exercises[index].sets.let { sets -> sets.isNotEmpty() && sets.all { it.done } } },
                )
            }
            GlowButton(
                onClick = { if (open > 0) confirmFinish = true else onFinish(false) },
                enabled = !state.busy && state.session.finishedAt == null,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { Text(if (state.busy) "A guardar…" else "Terminar treino", style = MaterialTheme.typography.titleMedium) }
            if (state.session.finishedAt == null) {
                // The X keeps the session to resume later; this throws it away (after asking).
                TextButton(
                    onClick = { confirmCancel = true },
                    enabled = !state.busy,
                    modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 40.dp).testTag("cancel-workout"),
                ) { Text("Cancelar treino", color = com.myself.app.ui.theme.HeartStart, style = MaterialTheme.typography.labelLarge) }
            }
        }
        if (maisAcoes) {
            com.myself.app.ui.theme.DismissDialog(onDismiss = { maisAcoes = false }, title = header.name) {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ExerciseInfo(cue, dose, chipColor = com.myself.app.ui.theme.SurfaceHigh)
                    Spacer(Modifier.height(8.dp))
                    ActionRow("Adicionar série") { onAddSet(current) }
                    if (current < exercises.lastIndex) ActionRow("Saltar") { maisAcoes = false; onSkip() }
                    var notes by rememberSaveable { mutableStateOf(state.session.notes) }
                    androidx.compose.material3.OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it; onNotes(it) },
                        label = { Text("Notas do treino") },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    )
                }
            }
        }
        if (enlarged) GifZoom(cue.gif, header.name, cue.steps) { enlarged = false }
        if (confirmCancel) {
            com.myself.app.ui.theme.DismissDialog(
                onDismiss = { confirmCancel = false },
                title = "Cancelar treino?",
                confirm = {
                    TextButton(onClick = {
                        confirmCancel = false
                        onStopRest()
                        onCancel()
                    }, modifier = Modifier.testTag("cancel-workout-confirm")) { Text("Cancelar treino", color = com.myself.app.ui.theme.HeartStart) }
                },
                dismiss = {
                    TextButton(onClick = { confirmCancel = false }) { Text("Continuar") }
                },
            ) { Text("O progresso deste treino não será guardado.") }
        }
        if (confirmFinish) {
            com.myself.app.ui.theme.DismissDialog(
                onDismiss = { confirmFinish = false },
                title = "Terminar treino?",
                confirm = {
                    TextButton(onClick = {
                        confirmFinish = false
                        onFinish(false)
                    }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Terminar") }
                },
                dismiss = {
                    TextButton(onClick = { confirmFinish = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Continuar") }
                },
            ) {
                Text(
                    if (open == 1) "Falta 1 série. Fica guardado o que já marcaste." else "Faltam $open séries. Fica guardado o que já marcaste.",
                )
            }
        }
    }
}

@Composable
private fun ActionRow(label: String, danger: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = com.myself.app.ui.theme.SurfaceHigh,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
            Text(label, color = if (danger) com.myself.app.ui.theme.HeartStart else MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun RestBar(left: Int, paused: Boolean, onPause: () -> Unit, onAdd: () -> Unit, onSkip: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Lilac)
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .semantics(mergeDescendants = false) { contentDescription = "Descanso ${formatClock(left)}" + if (paused) ", em pausa" else "" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(if (paused) "Descanso em pausa" else "Descanso", color = Ink.copy(alpha = 0.72f), style = MaterialTheme.typography.labelMedium)
            Text(formatClock(left), color = Ink, style = MaterialTheme.typography.headlineSmall)
        }
        IconButton(onClick = onPause, modifier = Modifier.size(48.dp)) {
            Icon(
                painterResource(if (paused) Res.drawable.ic_play else Res.drawable.ic_pause),
                contentDescription = if (paused) "Retomar descanso" else "Pausar descanso",
                tint = Ink,
            )
        }
        TextButton(onClick = onAdd, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Mais 15 segundos" }) {
            Text("+15 s", color = Ink, style = MaterialTheme.typography.labelLarge)
        }
        IconButton(onClick = onSkip, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(Res.drawable.ic_skip), contentDescription = "Saltar descanso", tint = Ink)
        }
    }
}

/** What the player can do with a timed set: start its countdown, pause or resume it, stop it. */
private class WorkActions(
    val onStart: (Int, Int) -> Unit,
    val onPause: () -> Unit,
    val onStop: () -> Unit,
)

/**
 * The countdown of a timed set: seconds left on the current side, a bar for the whole set,
 * pause and stop. [exerciseName] is shown when the set belongs to another exercise than the one on screen.
 */
@Composable
private fun WorkBar(work: WorkTimer, exerciseName: String?, onPause: () -> Unit, onStop: () -> Unit) {
    val label = buildString {
        append("Série ${work.set + 1}")
        if (work.sides == 2) append(" · lado ${work.side}")
        if (exerciseName != null) append(" · $exerciseName")
        if (work.paused) append(" · em pausa")
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Lime)
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 12.dp)
            .testTag("work-bar")
            .semantics(mergeDescendants = false) { contentDescription = "$label, faltam ${formatClock(work.sideLeft)}" },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, color = Ink.copy(alpha = 0.72f), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(formatClock(work.sideLeft), color = Ink, style = MaterialTheme.typography.headlineMedium)
            }
            IconButton(onClick = onPause, modifier = Modifier.size(48.dp)) {
                Icon(
                    painterResource(if (work.paused) Res.drawable.ic_play else Res.drawable.ic_pause),
                    contentDescription = if (work.paused) "Retomar série" else "Pausar série",
                    tint = Ink,
                )
            }
            TextButton(onClick = onStop, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Parar", color = Ink, style = MaterialTheme.typography.labelLarge)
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

/** A set against the clock: its seconds, a button that starts the countdown, and the tick. */
@Composable
private fun TimedSetRow(
    index: Int,
    work: TimedWork,
    done: Boolean,
    running: Boolean,
    onStart: () -> Unit,
    onToggle: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (done) Lime.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("timed-set-$index"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${index + 1}",
            modifier = Modifier.width(24.dp),
            color = if (done) Blue else MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
        )
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(timedLabel(work), color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Text(if (work.sides == 2) "por lado" else "contra o relógio", color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        Surface(
            onClick = onStart,
            enabled = !done && !running,
            shape = RoundedCornerShape(50),
            color = when {
                running -> Lime.copy(alpha = 0.24f)
                done -> Color.Transparent
                else -> Lilac
            },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "Começar série ${index + 1}, ${timedSpoken(work)}" },
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!done) {
                    Icon(painterResource(Res.drawable.ic_play), contentDescription = null, tint = if (running) Lime else Ink, modifier = Modifier.size(16.dp))
                }
                Text(
                    when {
                        running -> "A contar"
                        done -> "Feita"
                        else -> "Começar"
                    },
                    color = if (running || done) Lime else Ink,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        SetCheck(index, done, onToggle)
    }
}

private fun timedSpoken(work: TimedWork): String {
    val amount = if (work.seconds >= 60 && work.seconds % 60 == 0) "${work.seconds / 60} minutos" else "${work.seconds} segundos"
    return if (work.sides == 2) "$amount por lado" else amount
}

@Composable
private fun SetRow(
    index: Int,
    kg: Double?,
    reps: Int?,
    done: Boolean,
    onToggle: () -> Unit,
    onKg: (Double) -> Unit,
    onReps: (Int) -> Unit,
    /** Off at home, where there is no load to log: the reps take the whole row. */
    showKg: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (done) Lime.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${index + 1}",
            modifier = Modifier.width(24.dp),
            color = if (done) Blue else MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
        )
        if (showKg) SetStepper("kg", kg?.let { formatKg(it) } ?: "—", { onKg(-2.5) }, { onKg(2.5) }, Modifier.weight(1.15f))
        SetStepper("reps", reps?.toString() ?: "—", { onReps(-1) }, { onReps(1) }, Modifier.weight(1f))
        SetCheck(index, done, onToggle)
    }
}

/** The round tick at the end of a set row. */
@Composable
private fun SetCheck(index: Int, done: Boolean, onToggle: () -> Unit) {
    val mark = if (done) Blue else Color.Transparent
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(mark)
            .border(2.dp, if (done) Blue else Muted, CircleShape)
            .clickable(onClick = onToggle)
            .semantics {
                contentDescription = if (done) "Série ${index + 1} feita" else "Marcar série ${index + 1}"
                onClick(if (done) "Desmarcar série" else "Marcar série") {
                    onToggle()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (done) {
            Icon(painterResource(Res.drawable.ic_check), contentDescription = null, tint = com.myself.app.ui.theme.Ink, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun SetStepper(label: String, value: String, minus: () -> Unit, plus: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        IconButton(onClick = minus, modifier = Modifier.size(48.dp).semantics { contentDescription = "Menos $label" }) {
            Text("−", fontSize = 22.sp, color = MaterialTheme.colorScheme.onBackground)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(40.dp)) {
            Text(value, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Text(label, color = Muted, style = MaterialTheme.typography.labelSmall)
        }
        IconButton(onClick = plus, modifier = Modifier.size(48.dp).semantics { contentDescription = "Mais $label" }) {
            Text("+", fontSize = 22.sp, color = MaterialTheme.colorScheme.onBackground)
        }
    }
}


@Composable
private fun Resumo(state: TreinoUi, onBack: () -> Unit) {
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
            Text("Resumo", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
            com.myself.app.ui.theme.CloseButton(onClick = onBack)
        }
        com.myself.app.ui.theme.AccentCard(color = Lime, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Ink), contentAlignment = Alignment.Center) {
                Icon(painterResource(Res.drawable.ic_check), contentDescription = null, tint = Lime, modifier = Modifier.size(24.dp))
            }
            Text("Treino feito", style = MaterialTheme.typography.headlineSmall, color = Ink)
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
                homeSummary == null -> StatTile(formatKg(summary.volumeKg), "kg de volume", Modifier.weight(1f))
                homeSummary.reps > 0 -> StatTile("${homeSummary.reps}", "repetições", Modifier.weight(1f))
                else -> StatTile(formatClock(homeSummary.seconds), "de trabalho", Modifier.weight(1f))
            }
            StatTile("${summary.setsDone}/${summary.setsPlanned}", "séries", Modifier.weight(1f))
            StatTile("${records.size}", if (records.size == 1) "recorde" else "recordes", Modifier.weight(1f))
        }
        AppCard(modifier = Modifier.fillMaxWidth()) {
            Text("Recordes", style = MaterialTheme.typography.titleMedium)
            if (records.isEmpty()) {
                Text("Sem recordes novos. A consistência conta mais.", color = Muted)
            } else {
                records.forEach { pr ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Lilac))
                        Text(pr, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        state.banner?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodySmall) }
        GlowButton(onClick = onBack, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Voltar ao treino") }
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

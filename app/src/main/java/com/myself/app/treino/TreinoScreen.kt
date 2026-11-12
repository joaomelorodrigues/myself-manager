package com.myself.app.treino

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.rememberAsyncImagePainter
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import com.myself.app.R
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

@Composable
fun TreinoScreen(
    state: TreinoUi,
    onStart: () -> Unit,
    onFocus: (Int) -> Unit,
    onToggle: (Int, Int) -> Unit,
    onBumpKg: (Int, Int, Double) -> Unit,
    onBumpReps: (Int, Int, Int) -> Unit,
    onSwap: (Int) -> Unit,
    onLight: (Boolean) -> Unit,
    onStopRest: () -> Unit,
    onPauseRest: () -> Unit = {},
    onFinish: (Boolean) -> Unit,
    onBackToList: () -> Unit,
    onOpenPlans: () -> Unit = {},
    onOpenDetail: (String) -> Unit = {},
    onStartPlan: (String, java.time.LocalDate) -> Unit = { _, _ -> },
    onTennis: (Set<java.time.DayOfWeek>) -> Unit = {},
    onCancel: () -> Unit = {},
    onAddSet: (Int) -> Unit = {},
    onSkip: () -> Unit = {},
    onResume: () -> Unit = {},
    onAddRest: (Int) -> Unit = {},
    onNotes: (String) -> Unit = {},
) {
    val pageKey = if (state.showSummary) "resumo" else state.page
    AnimatedContent(
        targetState = pageKey,
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
        label = "pagina",
    ) {
        when {
            state.page == "planos" -> PlanLibrary(state.planId, onOpenDetail, onBackToList)
            state.page == "detalhe" -> {
                val viewed = state.detailPlanId ?: state.planId
                PlanDetail(
                    program = programById(viewed),
                    active = viewed == state.planId,
                    onBack = onOpenPlans,
                    onStart = { date -> onStartPlan(viewed, date) },
                )
            }
            state.showSummary || state.page == "resumo" -> Resumo(state, onBackToList)
            state.page == "sessao" && state.session.exercises.isNotEmpty() -> Sessao(
                state, onFocus, onToggle, onBumpKg, onBumpReps, onSwap, onStopRest, onPauseRest, onFinish, onCancel, onAddSet, onSkip, onBackToList,
                onAddRest, onNotes,
            )
            else -> Lista(state, onStart, onLight, onFinish, onOpenPlans, onTennis, onResume)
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
    onTennis: (Set<java.time.DayOfWeek>) -> Unit,
    onResume: () -> Unit,
) {
    val program = programById(state.planId)
    val planDay = program.days.first { it.id == state.day }
    var ajustes by rememberSaveable { mutableStateOf(false) }
    val resume = canResume(state.session)
    val done = state.session.finishedAt != null
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Treino", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
            IconButton(
                onClick = { ajustes = true },
                modifier = Modifier.size(48.dp).clip(CircleShape).background(com.myself.app.ui.theme.Surface),
            ) {
                Icon(painterResource(R.drawable.ic_tune), contentDescription = "Ajustes", tint = MaterialTheme.colorScheme.onBackground)
            }
        }
        Surface(
            onClick = onOpenPlans,
            shape = RoundedCornerShape(50),
            color = com.myself.app.ui.theme.Surface,
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Plano ${program.name}. Ver planos" },
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(R.drawable.ic_layers), contentDescription = null, tint = Lilac, modifier = Modifier.size(18.dp))
                Text(program.name, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Mudar", color = Lilac, style = MaterialTheme.typography.labelLarge)
            }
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
                        "${planDay.exercises.size} exercícios · ${program.sessionMinutes} min" + if (state.light) " · leve" else "",
                        color = Ink.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                planDay.exercises.firstOrNull()?.gif?.let { gif ->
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
                    Icon(painterResource(R.drawable.ic_play), contentDescription = null, tint = Lime, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(label, color = Lime, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (state.readiness.suggestWalk) {
            com.myself.app.ui.theme.AccentCard(color = Lilac, modifier = Modifier.fillMaxWidth()) {
                Text("Dois sinais de cansaço", style = MaterialTheme.typography.titleSmall)
                Text("Hoje uma caminhada rende mais. Podes treinar na mesma em Ajustes, escolhendo Leve.", style = MaterialTheme.typography.bodySmall)
            }
        }
        com.myself.app.ui.theme.SectionLabel("Exercícios")
        com.myself.app.ui.theme.AppCard(modifier = Modifier.fillMaxWidth()) {
            planDay.exercises.forEachIndexed { index, exercise ->
                val rx = prescriptionFor(program, state.week, exercise, state.light)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    Text("${rx.sets} × ${rx.reps}", color = Muted, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (ajustes) {
            com.myself.app.ui.theme.DismissDialog(
                onDismiss = { ajustes = false },
                title = "Ajustes",
            ) {
                Text("Esforço de hoje", color = Muted, style = MaterialTheme.typography.labelLarge)
                Row(Modifier.padding(top = 8.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EffortChoice("Normal", selected = !state.light) { onLight(false) }
                    EffortChoice("Leve", selected = state.light) { onLight(true) }
                }
                TennisCard(program, state.tennis, onTennis)
                TextButton(onClick = { ajustes = false; onOpenPlans() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Ver planos") }
            }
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
    onSwap: (Int) -> Unit,
    onStopRest: () -> Unit,
    onPauseRest: () -> Unit,
    onFinish: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onAddSet: (Int) -> Unit,
    onSkip: () -> Unit,
    onLeave: () -> Unit,
    onAddRest: (Int) -> Unit,
    onNotes: (String) -> Unit,
) {
    val exercises = state.session.exercises
    val current = state.exerciseIndex.coerceIn(0, exercises.lastIndex)
    val header = exercises[current]
    val cue = cueFor(programById(state.planId), state.day, header)
    val exerciseDone = header.sets.isNotEmpty() && header.sets.all { it.done }
    val finishedExercises = exercises.count { it.sets.isNotEmpty() && it.sets.all { set -> set.done } }
    var confirmCancel by rememberSaveable { mutableStateOf(false) }
    var confirmFinish by rememberSaveable { mutableStateOf(false) }
    var enlarged by rememberSaveable { mutableStateOf(false) }
    var maisAcoes by rememberSaveable { mutableStateOf(false) }
    val open = openSets(state.session)
    BackHandler {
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
                }
                Surface(
                    onClick = { maisAcoes = true },
                    shape = RoundedCornerShape(50),
                    color = com.myself.app.ui.theme.Surface,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(painterResource(R.drawable.ic_more), contentDescription = null, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(18.dp))
                        Text("Mais", color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            state.restLeft?.let { left ->
                RestBar(left, state.restPaused, onPauseRest, { onAddRest(15) }, onStopRest)
            }
            header.sets.forEachIndexed { setIndex, set ->
                SetRow(
                    index = setIndex,
                    kg = set.kg,
                    reps = set.reps,
                    done = set.done,
                    onToggle = { onToggle(current, setIndex) },
                    onKg = { delta -> onBumpKg(current, setIndex, delta) },
                    onReps = { delta -> onBumpReps(current, setIndex, delta) },
                )
            }
            if (exercises.size > 1) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    exercises.forEachIndexed { index, logged ->
                        val complete = logged.sets.isNotEmpty() && logged.sets.all { it.done }
                        Surface(
                            onClick = { onFocus(index) },
                            shape = RoundedCornerShape(50),
                            color = when {
                                index == current -> Lilac
                                complete -> Lime.copy(alpha = 0.18f)
                                else -> com.myself.app.ui.theme.Surface
                            },
                            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Ir para ${logged.name}" },
                        ) {
                            Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    "${index + 1}",
                                    color = if (index == current) Ink else if (complete) Lime else TextSecondary,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }
        }
        GlowButton(
            onClick = { if (open > 0) confirmFinish = true else onFinish(false) },
            enabled = !state.busy && state.session.finishedAt == null,
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp),
        ) { Text(if (state.busy) "A guardar…" else "Terminar treino", style = MaterialTheme.typography.titleMedium) }
        if (maisAcoes) {
            com.myself.app.ui.theme.DismissDialog(onDismiss = { maisAcoes = false }, title = header.name) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    cue.steps.forEach { step ->
                        Text("· $step", color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    ActionRow("Adicionar série") { onAddSet(current) }
                    if (current < exercises.lastIndex) ActionRow("Saltar") { maisAcoes = false; onSkip() }
                    ActionRow("Trocar exercício") { onSwap(current) }
                    var notes by rememberSaveable { mutableStateOf(state.session.notes) }
                    androidx.compose.material3.OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it; onNotes(it) },
                        label = { Text("Notas do treino") },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    )
                    ActionRow("Cancelar treino", danger = true) { maisAcoes = false; confirmCancel = true }
                }
            }
        }
        if (enlarged) {
            Dialog(
                onDismissRequest = { enlarged = false },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    WorkoutGif(cue.gif, header.name, cue.steps, Modifier.fillMaxSize())
                    com.myself.app.ui.theme.CloseButton(
                        onClick = { enlarged = false },
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(CircleShape).background(Ink.copy(alpha = 0.6f)),
                        tint = Color.White,
                    )
                }
            }
        }
        if (confirmCancel) {
            com.myself.app.ui.theme.DismissDialog(
                onDismiss = { confirmCancel = false },
                title = "Cancelar treino?",
                confirm = {
                    TextButton(onClick = {
                        confirmCancel = false
                        onStopRest()
                        onCancel()
                    }) { Text("Cancelar treino", color = com.myself.app.ui.theme.HeartStart) }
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
                painterResource(if (paused) R.drawable.ic_play else R.drawable.ic_pause),
                contentDescription = if (paused) "Retomar descanso" else "Pausar descanso",
                tint = Ink,
            )
        }
        TextButton(onClick = onAdd, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Mais 15 segundos" }) {
            Text("+15 s", color = Ink, style = MaterialTheme.typography.labelLarge)
        }
        IconButton(onClick = onSkip, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(R.drawable.ic_skip), contentDescription = "Saltar descanso", tint = Ink)
        }
    }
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
        SetStepper("kg", kg?.let { formatKg(it) } ?: "—", { onKg(-2.5) }, { onKg(2.5) }, Modifier.weight(1.15f))
        SetStepper("reps", reps?.toString() ?: "—", { onReps(-1) }, { onReps(1) }, Modifier.weight(1f))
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
                Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = com.myself.app.ui.theme.Ink, modifier = Modifier.size(22.dp))
            }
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
private fun RowScope.EffortChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.weight(1f).height(48.dp),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) Primary else Color.Transparent,
        border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, Hairline),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                label,
                color = if (selected) com.myself.app.ui.theme.Ink else TextSecondary,
                style = MaterialTheme.typography.titleSmall,
            )
        }
    }
}

@Composable
private fun Resumo(state: TreinoUi, onBack: () -> Unit) {
    val earlier = state.history.filter { it.date != state.session.date || it.day != state.session.day }
    val summary = recap(state.session, earlier)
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
                Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = Lime, modifier = Modifier.size(24.dp))
            }
            Text("Treino feito", style = MaterialTheme.typography.headlineSmall, color = Ink)
            Text(
                listOfNotNull(
                    programById(state.planId).days.firstOrNull { it.id == state.session.day }?.label,
                    state.session.durationMinutes?.let { "$it min" },
                ).joinToString(" · "),
                color = Ink.copy(alpha = 0.72f),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(formatKg(summary.volumeKg), "kg de volume", Modifier.weight(1f))
            StatTile("${summary.setsDone}/${summary.setsPlanned}", "séries", Modifier.weight(1f))
            StatTile("${summary.prs.size}", if (summary.prs.size == 1) "recorde" else "recordes", Modifier.weight(1f))
        }
        AppCard(modifier = Modifier.fillMaxWidth()) {
            Text("Recordes", style = MaterialTheme.typography.titleMedium)
            if (summary.prs.isEmpty()) {
                Text("Sem recordes novos. A consistência conta mais.", color = Muted)
            } else {
                summary.prs.forEach { pr ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Lilac))
                        Text(pr, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        Text(state.banner ?: "Guardado neste telemóvel.", color = Muted, style = MaterialTheme.typography.bodySmall)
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

private fun formatClock(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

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
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Treino", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
            TextButton(onClick = { ajustes = true }) { Text("Ajustes") }
        }
        Box(
            Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(28.dp)).background(Navy),
        ) {
            planDay.exercises.firstOrNull()?.gif?.let { HeroGif(it, planDay.label, Modifier.fillMaxSize()) }
            Text(
                planDay.label,
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
            )
        }
        planDay.exercises.forEach { exercise ->
            val rx = prescriptionFor(program, state.week, exercise, state.light)
            Text(exercise.pt, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${rx.sets} × ${rx.reps}", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        if (state.readiness.suggestWalk) {
            Text("Dois sinais de cansaço. Uma caminhada chega melhor.", color = Muted)
        }
        val resume = canResume(state.session)
        if (resume) {
            Surface(
                onClick = onResume,
                shape = RoundedCornerShape(28.dp),
                color = Primary,
                modifier = Modifier.fillMaxWidth().height(56.dp).semantics { contentDescription = "Retomar treino" },
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Retomar treino", color = com.myself.app.ui.theme.Ink, style = MaterialTheme.typography.titleMedium)
                }
            }
        } else {
            GlowButton(
                onClick = { if (state.readiness.suggestWalk) onFinish(true) else onStart() },
                modifier = Modifier.fillMaxWidth().height(56.dp).semantics { contentDescription = "Começar treino" },
            ) {
                Text(if (state.readiness.suggestWalk) "Registar caminhada" else "Começar", style = MaterialTheme.typography.titleMedium)
            }
        }
        if (ajustes) {
            com.myself.app.ui.theme.DismissDialog(
                onDismiss = { ajustes = false },
                title = "Ajustes",
            ) {
                TennisCard(program, state.tennis, onTennis)
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EffortChoice("Normal", selected = !state.light) { onLight(false) }
                    EffortChoice("Leve", selected = state.light) { onLight(true) }
                }
                TextButton(onClick = { ajustes = false; onOpenPlans() }) { Text("Ver planos") }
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
) {
    val exercises = state.session.exercises
    val current = state.exerciseIndex.coerceIn(0, exercises.lastIndex)
    val header = exercises[current]
    val cue = cueFor(programById(state.planId), state.day, header)
    val exerciseDone = header.sets.isNotEmpty() && header.sets.all { it.done }
    val finishedExercises = exercises.count { it.sets.isNotEmpty() && it.sets.all { set -> set.done } }
    var confirmCancel by rememberSaveable { mutableStateOf(false) }
    var enlarged by rememberSaveable { mutableStateOf(false) }
    var maisAcoes by rememberSaveable { mutableStateOf(false) }
    BackHandler {
        when {
            confirmCancel -> confirmCancel = false
            maisAcoes -> maisAcoes = false
            enlarged -> enlarged = false
            else -> onLeave()
        }
    }
    Column(Modifier.fillMaxSize().background(Color.Transparent)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(240.dp)
                .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                .background(Navy),
        ) {
            WorkoutGif(
                fileName = cue.gif,
                name = header.name,
                cues = cue.steps,
                modifier = Modifier.fillMaxSize(),
                onClick = { enlarged = true },
            )
            Surface(
                onClick = onPauseRest,
                shape = RoundedCornerShape(20.dp),
                color = Color(0xCC10110E),
                modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 12.dp),
            ) {
                Text(
                    if (state.restLeft != null) "Pausa ${formatClock(state.restLeft)}" else "Descanso",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            com.myself.app.ui.theme.CloseButton(
                onClick = { maisAcoes = true },
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                tint = Color.White,
            )
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        header.name,
                        color = if (exerciseDone) Blue else MaterialTheme.colorScheme.onBackground,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text("$finishedExercises / ${exercises.size}", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { maisAcoes = true }) { Text("Mais") }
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
        }
        GlowButton(
            onClick = { onFinish(false) },
            enabled = !state.busy && state.session.finishedAt == null,
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp),
        ) { Text("Terminar treino", style = MaterialTheme.typography.titleMedium) }
        if (maisAcoes) {
            com.myself.app.ui.theme.DismissDialog(onDismiss = { maisAcoes = false }, title = header.name) {
                cue.steps.forEach { step ->
                    Text("· $step", color = MaterialTheme.colorScheme.onBackground)
                }
                if (cue.muscles.isNotBlank()) Text(cue.muscles, color = Muted)
                TextButton(onClick = { onAddSet(current) }) { Text("Adicionar série") }
                if (current < exercises.lastIndex) TextButton(onClick = { maisAcoes = false; onSkip() }) { Text("Saltar") }
                TextButton(onClick = { onSwap(current) }) { Text("Trocar exercício") }
                exercises.forEachIndexed { index, logged ->
                    if (index != current) {
                        TextButton(onClick = { maisAcoes = false; onFocus(index) }) { Text(logged.name) }
                    }
                }
                TextButton(onClick = { maisAcoes = false; confirmCancel = true }) { Text("Cancelar treino") }
            }
        }
        if (enlarged) {
            Dialog(
                onDismissRequest = { enlarged = false },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                Box(Modifier.fillMaxSize().background(com.myself.app.ui.theme.Background)) {
                    WorkoutGif(cue.gif, header.name, cue.steps, Modifier.fillMaxSize())
                    com.myself.app.ui.theme.CloseButton(
                        onClick = { enlarged = false },
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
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
            .background(if (done) Blue.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Série ${index + 1}",
            modifier = Modifier.width(72.dp),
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
        TextButton(onClick = minus, modifier = Modifier.size(40.dp).semantics { contentDescription = "Menos $label" }) {
            Text("−", fontSize = 20.sp, color = MaterialTheme.colorScheme.onBackground)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(44.dp)) {
            Text(value, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Text(label, color = Muted, style = MaterialTheme.typography.labelSmall)
        }
        TextButton(onClick = plus, modifier = Modifier.size(40.dp).semantics { contentDescription = "Mais $label" }) {
            Text("+", fontSize = 20.sp, color = MaterialTheme.colorScheme.onBackground)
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
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Sessão fechada", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        Text(state.banner ?: "Guardada neste telemóvel.", color = Muted)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(Modifier.weight(1f), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(16.dp)) {
                    Text(formatKg(summary.volumeKg), style = MaterialTheme.typography.headlineSmall)
                    Text("volume kg", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            Surface(Modifier.weight(1f), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(16.dp)) {
                    Text("${summary.setsDone}/${summary.setsPlanned}", style = MaterialTheme.typography.headlineSmall)
                    Text("séries", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        state.session.durationMinutes?.let { Text("$it min", style = MaterialTheme.typography.titleMedium) }
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Recordes", style = MaterialTheme.typography.titleMedium)
                if (summary.prs.isEmpty()) {
                    Text("Sem recordes novos nesta sessão.", color = Muted)
                } else {
                    summary.prs.forEach { Text(it) }
                }
            }
        }
        Button(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Blue, contentColor = com.myself.app.ui.theme.Ink),
        ) { Text("Voltar à lista") }
    }
}

private fun formatClock(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

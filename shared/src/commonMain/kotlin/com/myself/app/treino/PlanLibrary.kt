package com.myself.app.treino

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myself.app.R
import com.myself.app.ui.theme.Blue
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.Navy
import java.time.LocalDate

@Composable
fun PlanLibrary(activeId: String, onOpen: (String) -> Unit, onBack: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Planos", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                Text("Um de cada vez.", style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
            CloseButton(onClick = onBack)
        }
        PROGRAMS.forEach { program ->
            PlanPoster(
                program = program,
                active = program.id == activeId,
                onClick = { onOpen(program.id) },
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanPoster(program: TrainingProgram, active: Boolean, onClick: () -> Unit) {
    val gif = program.days.firstOrNull()?.exercises?.firstOrNull()?.gif
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = Navy,
        modifier = Modifier.fillMaxWidth().height(156.dp),
    ) {
        Box(Modifier.fillMaxSize()) {
            if (gif != null) HeroGif(gif, program.name, Modifier.fillMaxSize(), darken = true)
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Navy.copy(alpha = 0.75f), Navy.copy(alpha = 0.92f))),
                ),
            )
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (program.recommended) {
                        Badge("Para ti", filled = true)
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    if (active) Badge("Ativo", filled = false, check = true)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        program.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniChip(program.rhythm())
                        MiniChip(program.level)
                        MiniChip("${program.sessionMinutes} min")
                    }
                }
            }
        }
    }
}

@Composable
private fun Badge(text: String, filled: Boolean, check: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (filled) Blue else Color.White.copy(alpha = 0.16f),
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (check) {
                Icon(
                    painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = if (filled) com.myself.app.ui.theme.Ink else Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(text, style = MaterialTheme.typography.labelSmall, color = if (filled) com.myself.app.ui.theme.Ink else Color.White)
        }
    }
}

@Composable
private fun MiniChip(text: String) {
    Surface(shape = RoundedCornerShape(12.dp), color = Color.White.copy(alpha = 0.14f)) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PlanDetail(
    program: TrainingProgram,
    active: Boolean,
    onBack: () -> Unit,
    onStart: (LocalDate) -> Unit,
) {
    val context = LocalContext.current
    var dayIndex by rememberSaveable { mutableIntStateOf(0) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    val day = program.days[dayIndex.coerceIn(0, program.days.lastIndex)]
    val hero = day.exercises.firstOrNull()?.gif ?: program.days.first().exercises.firstOrNull()?.gif
    if (confirm) {
        com.myself.app.ui.theme.DismissDialog(
            onDismiss = { confirm = false },
            title = "Mudar de plano?",
            confirm = {
                androidx.compose.material3.Button(onClick = {
                    confirm = false
                    onStart(com.myself.app.export.LisbonTime.today())
                }) { Text("Começar hoje") }
            },
            dismiss = {
                androidx.compose.material3.TextButton(onClick = {
                    confirm = false
                    val now = LocalDate.now()
                    DatePickerDialog(context, { _, year, month, picked ->
                        onStart(LocalDate.of(year, month + 1, picked))
                    }, now.year, now.monthValue - 1, now.dayOfMonth).show()
                }) { Text("Outro dia") }
            },
        ) {
            Text("${program.name} passa a ser o plano ativo. Os treinos já feitos ficam no histórico.")
        }
    }
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            Surface(color = Color.Transparent) {
                GlowButton(
                    onClick = { if (active) onBack() else confirm = true },
                    modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp),
                ) {
                    if (active) {
                        Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Plano ativo", style = MaterialTheme.typography.titleMedium)
                    } else {
                        Text("Começar este plano", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Navy),
            ) {
                if (hero != null) HeroGif(hero, program.name, Modifier.fillMaxSize(), darken = true)
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(listOf(Navy.copy(alpha = 0.3f), Navy.copy(alpha = 0.95f))),
                    ),
                )
                CloseButton(
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                    tint = Color.White,
                )
                Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                    if (program.recommended) {
                        Text("Para ti", style = MaterialTheme.typography.labelMedium, color = Blue)
                    }
                    Text(program.name, style = MaterialTheme.typography.headlineSmall, color = Color.White)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MetaChip(R.drawable.ic_target, program.goal)
                MetaChip(R.drawable.ic_level, program.level)
                MetaChip(R.drawable.ic_event, program.rhythm())
                MetaChip(R.drawable.ic_layers, "${program.weeks} sem.")
                MetaChip(R.drawable.ic_timer, "${program.sessionMinutes} min")
            }
            Text(
                program.summary,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text("Semana tipo", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                program.days.forEachIndexed { index, item ->
                    FilterChip(
                        selected = index == dayIndex,
                        onClick = { dayIndex = index },
                        label = { Text(sessionChipLabel(program, item.id, TennisPrefs.days(context))) },
                        shape = RoundedCornerShape(20.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Blue,
                            selectedLabelColor = com.myself.app.ui.theme.Ink,
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            labelColor = Color.White,
                        ),
                    )
                }
            }
            day.exercises.forEach { exercise ->
                val dose = doseLine(program, exercise)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        ) {
                            HeroGif(exercise.gif, exercise.pt, Modifier.fillMaxSize(), darken = true)
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(exercise.pt, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(exercise.target, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1)
                        }
                        Text(dose, style = MaterialTheme.typography.titleSmall, color = Color.White)
                    }
                }
            }
            Text(
                program.phases.joinToString("  ·  ") { it.name },
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** A fact about the plan. Not a button: nothing happens on tap, so it is not announced as one. */
@Composable
private fun MetaChip(icon: Int, label: String) {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = Blue, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White)
        }
    }
}

private fun doseLine(program: TrainingProgram, exercise: PlanExercise): String {
    val rx = prescriptionFor(program, week = 1, exercise = exercise, light = false)
    return "${rx.sets} × ${rx.reps}"
}

private fun shortDay(name: String): String = when (name) {
    "Segunda" -> "Seg"
    "Terça" -> "Ter"
    "Quarta" -> "Qua"
    "Quinta" -> "Qui"
    "Sexta" -> "Sex"
    "Sábado" -> "Sáb"
    "Domingo" -> "Dom"
    else -> name.take(3)
}

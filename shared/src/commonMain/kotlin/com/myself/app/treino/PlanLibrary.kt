package com.myself.app.treino

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myself.app.export.LisbonTime
import com.myself.app.platform.localDateNow
import com.myself.app.resources.Res
import com.myself.app.resources.ic_check
import com.myself.app.resources.ic_event
import com.myself.app.resources.ic_fitness
import com.myself.app.resources.ic_layers
import com.myself.app.resources.ic_level
import com.myself.app.resources.ic_target
import com.myself.app.resources.ic_timer
import com.myself.app.ui.theme.Blue
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.Hairline
import com.myself.app.ui.theme.Lilac
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.Navy
import com.myself.app.ui.theme.TextTertiary
import kotlinx.coroutines.flow.drop
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import kotlin.time.Instant

/** Library filter: every plan, the gym plans or the at-home ones. */
enum class PlanPlace(val label: String) { TODOS("Todos"), GINASIO("Ginásio"), CASA("Em casa") }

const val HOME_SECTION_TITLE = "Em casa · sem máquinas"

@Composable
fun PlanLibrary(
    activeId: String,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    initialPlace: PlanPlace = PlanPlace.TODOS,
) {
    var place by rememberSaveable { mutableStateOf(initialPlace) }
    val gym = PROGRAMS.filter { !it.home }
    val home = PROGRAMS.filter { it.home }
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlanPlace.entries.forEach { option ->
                FilterChip(
                    selected = option == place,
                    onClick = { place = option },
                    label = { Text(option.label) },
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
        if (place != PlanPlace.CASA) {
            if (place == PlanPlace.TODOS) LibrarySection("No ginásio", "Máquinas, barras e halteres.")
            gym.forEach { program ->
                PlanPoster(program = program, active = program.id == activeId, onClick = { onOpen(program.id) })
            }
        }
        if (place != PlanPlace.GINASIO) {
            LibrarySection(
                HOME_SECTION_TITLE,
                "Só o peso do corpo. No máximo uma cadeira, uma parede, um degrau ou uma toalha. ${distinctHomeExercises().size} exercícios diferentes.",
                Modifier.testTag("home-plans"),
            )
            home.forEach { program ->
                PlanPoster(program = program, active = program.id == activeId, onClick = { onOpen(program.id) })
            }
        }
        GifCreditLine(Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun LibrarySection(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}

/** Every exercise the at-home plans use, in any phase, once each. */
fun distinctHomeExercises(): List<PlanExercise> =
    PROGRAMS.filter { it.home }.flatMap { it.days }.flatMap { it.allExercises() }.distinctBy { it.id }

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
                    when {
                        program.recommended -> Badge("Para ti", filled = true)
                        program.home -> Badge("Em casa", filled = false)
                        else -> Spacer(Modifier.width(1.dp))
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
                        MiniChip(durationLabel(programSessionSeconds(program)))
                        if (program.home) MiniChip("${program.weeks} sem.")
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
                    painterResource(Res.drawable.ic_check),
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PlanDetail(
    program: TrainingProgram,
    active: Boolean,
    onBack: () -> Unit,
    onStart: (LocalDate) -> Unit,
) {
    var dayIndex by rememberSaveable { mutableIntStateOf(0) }
    // Which group of weeks to show, for plans whose later phases swap in harder exercises.
    var stageIndex by rememberSaveable { mutableIntStateOf(0) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    var pickDay by rememberSaveable { mutableStateOf(false) }
    // Exercise open in the read-only view, as an index into the selected day. Null when closed.
    var preview by rememberSaveable { mutableStateOf<Int?>(null) }
    val listState = rememberLazyListState()
    // With the chips pinned, a new day starts from its first exercise, right under the chips.
    LaunchedEffect(listState) {
        snapshotFlow { dayIndex }.drop(1).collect {
            if (listState.firstVisibleItemIndex >= DAYS_HEADER_INDEX) listState.scrollToItem(DAYS_HEADER_INDEX)
        }
    }
    val day = program.days[dayIndex.coerceIn(0, program.days.lastIndex)]
    val stages = remember(program.id) { if (program.staged) stageWeeks(program) else emptyList() }
    val shownWeeks = stages.getOrNull(stageIndex.coerceIn(0, maxOf(0, stages.lastIndex)))?.second
    // Doses and exercises shown for the first week of the chosen group (week 1 without groups).
    val week = shownWeeks?.first ?: 1
    val exercises = day.exercisesAt(program.stageFor(week))
    val hero = exercises.firstOrNull()?.gif ?: program.days.first().exercises.firstOrNull()?.gif
    preview?.let { index ->
        ExercisePreview(
            title = "${program.name} · ${day.label}",
            exercises = exercises,
            doses = exercises.map { prescriptionFor(program, week = week, exercise = it, light = false) },
            index = index,
            onIndex = { preview = it },
            onClose = { preview = null },
        )
        return
    }
    if (confirm) {
        com.myself.app.ui.theme.DismissDialog(
            onDismiss = { confirm = false },
            title = "Mudar de plano?",
            confirm = {
                androidx.compose.material3.Button(onClick = {
                    confirm = false
                    onStart(LisbonTime.today())
                }) { Text("Começar hoje") }
            },
            dismiss = {
                androidx.compose.material3.TextButton(onClick = {
                    confirm = false
                    pickDay = true
                }) { Text("Outro dia") }
            },
        ) {
            Text("${program.name} passa a ser o plano ativo. Os treinos já feitos ficam no histórico.")
        }
    }
    if (pickDay) {
        StartDayPicker(
            initial = localDateNow(),
            onPick = { date ->
                pickDay = false
                onStart(date)
            },
            onDismiss = { pickDay = false },
        )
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
                        Icon(painterResource(Res.drawable.ic_check), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Plano ativo", style = MaterialTheme.typography.titleMedium)
                    } else {
                        Text("Começar este plano", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        },
    ) { padding ->
        // Pinned in the sticky header below, so another day is one tap away at any scroll position.
        val dayChips: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Semana tipo", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
                Text(
                    "${day.label} · ${durationLabel(sessionSeconds(program, week, exercises, light = false))}",
                    style = MaterialTheme.typography.labelLarge,
                    color = Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                program.days.forEachIndexed { index, item ->
                    FilterChip(
                        selected = index == dayIndex,
                        onClick = { dayIndex = index },
                        label = { Text(sessionChipLabel(program, item.id)) },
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
            if (stages.size > 1) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).testTag("plan-stages"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    stages.forEachIndexed { index, (_, weeks) ->
                        FilterChip(
                            selected = index == stageIndex,
                            onClick = { stageIndex = index },
                            label = { Text(weeksLabel(weeks)) },
                            shape = RoundedCornerShape(20.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Lilac,
                                selectedLabelColor = com.myself.app.ui.theme.Ink,
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                labelColor = Color.White,
                            ),
                        )
                    }
                }
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding).testTag("plan-detail-list"),
            contentPadding = PaddingValues(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "hero") {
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
            }
            item(key = "factos") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (program.home) MetaChip(Res.drawable.ic_fitness, HOME_SECTION_TITLE)
                    MetaChip(Res.drawable.ic_target, program.goal)
                    MetaChip(Res.drawable.ic_level, program.level)
                    MetaChip(Res.drawable.ic_event, program.rhythm())
                    MetaChip(Res.drawable.ic_layers, "${program.weeks} sem.")
                    MetaChip(Res.drawable.ic_timer, "${durationLabel(programSessionSeconds(program))} por treino")
                }
            }
            item(key = "resumo") {
                Text(
                    program.summary,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Opaque, so the exercises scroll under the chips instead of showing through them.
            stickyHeader(key = "dias") {
                val pinned by remember { derivedStateOf { listState.firstVisibleItemIndex >= DAYS_HEADER_INDEX } }
                Column(
                    Modifier
                        .testTag("plan-days")
                        .fillMaxWidth()
                        .background(Navy)
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    dayChips()
                    Box(Modifier.fillMaxWidth().height(1.dp).background(if (pinned) Hairline else Color.Transparent))
                }
            }
            itemsIndexed(exercises, key = { index, exercise -> "${day.id}-$week-$index-${exercise.id}" }) { index, exercise ->
                val dose = doseLine(program, week, exercise)
                Surface(
                    onClick = { preview = index },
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
                        if (program.home) {
                            // Longer doses ("6–10/lado"): the time goes underneath so the name keeps its room.
                            val rx = prescriptionFor(program, week = week, exercise = exercise, light = false)
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${rx.sets} × ${compactReps(rx.reps)}", style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1)
                                Text(durationLabel(exerciseSeconds(rx)), style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 1)
                            }
                        } else {
                            Text(dose, style = MaterialTheme.typography.titleSmall, color = Color.White)
                        }
                        Text("›", modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleLarge, color = TextTertiary)
                    }
                }
            }
            item(key = "fases") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        program.phases.joinToString("  ·  ") { it.name },
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                    )
                    GifCreditLine()
                }
            }
            item(key = "fim") { Spacer(Modifier.height(8.dp)) }
        }
    }
}

/** Hero, facts and summary come first; the pinned day chips are the fourth item. */
private const val DAYS_HEADER_INDEX = 3

/** Calendar for "Outro dia". The picker works in UTC millis, so the day is read back in UTC. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartDayPicker(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val millis = state.selectedDateMillis
                if (millis == null) {
                    onDismiss()
                } else {
                    onPick(Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC).date)
                }
            }) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    ) {
        DatePicker(state = state)
    }
}

/** A fact about the plan or an exercise. Not a button: nothing happens on tap, so it is not announced as one. */
@Composable
internal fun MetaChip(
    icon: DrawableResource,
    label: String,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
) {
    Surface(shape = RoundedCornerShape(50), color = color) {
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

private fun doseLine(program: TrainingProgram, week: Int, exercise: PlanExercise): String {
    val rx = prescriptionFor(program, week = week, exercise = exercise, light = false)
    val reps = if (program.home) compactReps(rx.reps) else rx.reps
    return "${rx.sets} × $reps · ${durationLabel(exerciseSeconds(rx))}"
}

/** "8–12 por perna" fits a row as "8–12/perna"; "30 s por lado" as "30 s/lado". Other doses stay as they are. */
internal fun compactReps(reps: String): String =
    reps.replace(" por perna", "/perna").replace(" por lado", "/lado")

/** "Sem. 1–3", or "Sem. 8" for a single week. */
internal fun weeksLabel(weeks: IntRange): String =
    if (weeks.first == weeks.last) "Sem. ${weeks.first}" else "Sem. ${weeks.first}–${weeks.last}"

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

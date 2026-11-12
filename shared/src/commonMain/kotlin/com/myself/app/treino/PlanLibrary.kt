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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import com.myself.app.resources.ic_add
import com.myself.app.resources.ic_check
import com.myself.app.resources.ic_copy
import com.myself.app.resources.ic_edit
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

const val HOME_SECTION_TITLE = "Em casa · sem máquinas"

/**
 * The two plans: the gym one (recommended) and the one for home. Each has its own section with
 * what it needs and how many different exercises it uses over the twelve weeks.
 */
@Composable
fun PlanLibrary(
    activeId: String?,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    onCreate: () -> Unit = {},
    onDuplicate: (String) -> Unit = {},
) {
    val gym = PROGRAMS.filter { !it.home }
    val home = PROGRAMS.filter { it.home }
    // Your plans follow saves, deletes and imports.
    val stored by CustomPlanRegistry.plans.collectAsState()
    val mine = remember(stored) { CustomPlanRegistry.livePrograms() }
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
                Text("Dois planos de 12 semanas, ou um feito por ti.", style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
            CloseButton(onClick = onBack)
        }
        gym.forEach { program ->
            LibrarySection("No ginásio", "Máquinas, barras e halteres. ${distinctExercises(program).size} exercícios diferentes.")
            PlanPoster(program = program, active = program.id == activeId, onClick = { onOpen(program.id) })
        }
        home.forEach { program ->
            LibrarySection(
                HOME_SECTION_TITLE,
                "Só o peso do corpo. No máximo uma cadeira, uma parede, um degrau ou uma toalha. ${distinctExercises(program).size} exercícios diferentes.",
                Modifier.testTag("home-plans"),
            )
            PlanPoster(program = program, active = program.id == activeId, onClick = { onOpen(program.id) })
        }
        MyPlans(mine, activeId, onOpen, onCreate, onDuplicate)
        GifCreditLine(Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(8.dp))
    }
}

/** "Os meus planos": create one from the catalogue, or copy a library plan; then your plans' cards. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MyPlans(
    plans: List<TrainingProgram>,
    activeId: String?,
    onOpen: (String) -> Unit,
    onCreate: () -> Unit,
    onDuplicate: (String) -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).testTag("my-plans"), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Os meus planos", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            Text(
                if (plans.isEmpty()) "Escolhe os dias e os exercícios, entre os mais de 1 300 do catálogo." else "Feitos por ti, com os exercícios do catálogo.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
            )
        }
    }
    plans.forEach { program ->
        PlanPoster(program = program, active = program.id == activeId, onClick = { onOpen(program.id) })
    }
    if (plans.isEmpty()) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Ainda não tens planos teus", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
                Text(
                    "Cria um de raiz, ou parte de um dos planos acima e muda o que quiseres: dias, exercícios, séries e descansos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PROGRAMS.forEach { program ->
                        OutlinedButton(onClick = { onDuplicate(program.id) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(painterResource(Res.drawable.ic_copy), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (program.home) "Copiar o de casa" else "Copiar o do ginásio")
                        }
                    }
                }
            }
        }
    }
    GlowButton(onClick = onCreate, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("create-plan")) {
        Icon(painterResource(Res.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Criar plano", style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun LibrarySection(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}

/** Every exercise [program] uses, in any phase, once each. */
fun distinctExercises(program: TrainingProgram): List<PlanExercise> =
    program.days.flatMap { it.allExercises() }.distinctBy { it.id }

/** Every exercise the at-home plan uses, in any phase, once each. */
fun distinctHomeExercises(): List<PlanExercise> =
    PROGRAMS.filter { it.home }.flatMap { distinctExercises(it) }.distinctBy { it.id }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanPoster(program: TrainingProgram, active: Boolean, onClick: () -> Unit) {
    // The first main lift, not the warm-up: it says more about the plan.
    val gif = heroGif(program.days.firstOrNull()?.exercises.orEmpty())
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = Navy,
        modifier = Modifier.fillMaxWidth().height(196.dp),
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
                        program.custom -> Badge(if (program.home) "Feito por ti · sem cargas" else "Feito por ti", filled = false)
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        program.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniChip(program.rhythm())
                        MiniChip(durationLabel(programSessionSeconds(program)))
                        MiniChip(program.weeksChip())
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
    /** A plan of yours: opens the editor. */
    onEdit: (() -> Unit)? = null,
    /** A library plan: a copy to edit, with the exercises and doses of the week given (the phase shown). */
    onDuplicate: ((Int) -> Unit)? = null,
) {
    var dayIndex by rememberSaveable { mutableIntStateOf(0) }
    // Which phase to show: its weeks, exercises and doses.
    var phaseIndex by rememberSaveable { mutableIntStateOf(0) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    val context = com.myself.app.platform.LocalPlatformContext.current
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
    val phases = remember(program.id) { phaseWeeks(program) }
    val shownPhase = phases.getOrNull(phaseIndex.coerceIn(0, maxOf(0, phases.lastIndex)))
    // Doses and exercises shown for the first week of the chosen phase.
    val week = shownPhase?.second?.first ?: 1
    val exercises = day.exercisesAt(program.stageFor(week))
    // The first real exercise, not the warm-up.
    val hero = heroGif(exercises)
        ?: program.days.first().exercises.firstOrNull()?.gif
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
    StartPlanDialogs(program.name, confirm, onDismiss = { confirm = false }, onStart = onStart)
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
            if (phases.size > 1) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).testTag("plan-phases"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    phases.forEachIndexed { index, (band, weeks) ->
                        FilterChip(
                            selected = index == phaseIndex,
                            onClick = { phaseIndex = index },
                            label = { Text(phaseChipLabel(band, weeks)) },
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
                    if (program.home && !program.custom) MetaChip(Res.drawable.ic_fitness, HOME_SECTION_TITLE)
                    if (program.home && program.custom) MetaChip(Res.drawable.ic_fitness, "Sem cargas")
                    MetaChip(Res.drawable.ic_target, program.goal)
                    MetaChip(Res.drawable.ic_level, program.level)
                    MetaChip(Res.drawable.ic_event, program.rhythm())
                    MetaChip(Res.drawable.ic_layers, program.weeksChip())
                    MetaChip(Res.drawable.ic_timer, "${durationLabel(programSessionSeconds(program))} por treino")
                }
            }
            item(key = "resumo") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        program.summary,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (onEdit != null) {
                        OutlinedButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp).testTag("plan-edit")) {
                            Icon(painterResource(Res.drawable.ic_edit), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Editar plano")
                        }
                    }
                    if (onDuplicate != null) {
                        OutlinedButton(onClick = { onDuplicate(week) }, modifier = Modifier.heightIn(min = 48.dp).testTag("plan-duplicate")) {
                            Icon(painterResource(Res.drawable.ic_copy), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (phases.size > 1) "Duplicar e editar (${weeksLabel(shownPhase!!.second)})" else "Duplicar e editar")
                        }
                    }
                    if (program.custom) {
                        CustomPlanRegistry.definition(program.id)?.let { plan ->
                            OfflineReadiness(plan, onRetry = { ExerciseGifs.cache(context).prefetchInBackground(plan.id, plan.gifs()) })
                        }
                    }
                }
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
            shownPhase?.first?.takeIf { it.about.isNotBlank() }?.let { band ->
                item(key = "fase-$week") {
                    Column(Modifier.testTag("plan-phase-about"), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(band.name, style = MaterialTheme.typography.titleSmall, color = Lilac)
                        Text(band.about, style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                }
            }
            itemsIndexed(exercises, key = { index, exercise -> "${day.id}-$week-$index-${exercise.id}" }) { index, exercise ->
                val rx = prescriptionFor(program, week = week, exercise = exercise, light = false)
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
                            Text(exercise.target, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        // The time goes under the dose ("4 × 6–10/lado") so the name keeps its room.
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${rx.sets} × ${compactReps(rx.reps)}", style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1)
                            Text(durationLabel(exerciseSeconds(rx)), style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 1)
                        }
                        Text("›", modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleLarge, color = TextTertiary)
                    }
                }
            }
            item(key = "creditos") { GifCreditLine() }
            item(key = "fim") { Spacer(Modifier.height(8.dp)) }
        }
    }
}

/** Hero, facts and summary come first; the pinned day chips are the fourth item. */
private const val DAYS_HEADER_INDEX = 3

/**
 * "Mudar de plano?" with "Começar hoje" and "Outro dia" (a calendar): the same start for every
 * plan, from its page or from the editor. [open] shows the first dialog.
 */
@Composable
internal fun StartPlanDialogs(name: String, open: Boolean, onDismiss: () -> Unit, onStart: (LocalDate) -> Unit) {
    var pickDay by rememberSaveable { mutableStateOf(false) }
    if (open) {
        com.myself.app.ui.theme.DismissDialog(
            onDismiss = onDismiss,
            title = "Mudar de plano?",
            confirm = {
                androidx.compose.material3.Button(onClick = {
                    onDismiss()
                    onStart(LisbonTime.today())
                }) { Text("Começar hoje") }
            },
            dismiss = {
                androidx.compose.material3.TextButton(onClick = {
                    onDismiss()
                    pickDay = true
                }) { Text("Outro dia") }
            },
        ) {
            Text("$name passa a ser o plano ativo. Os treinos já feitos ficam no histórico.")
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
}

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

/** "8–12 por perna" fits a row as "8–12/perna"; "30 s por lado" as "30 s/lado". Other doses stay as they are. */
internal fun compactReps(reps: String): String =
    reps.replace(" por perna", "/perna").replace(" por lado", "/lado")

/** "Sem. 1–3", or "Sem. 8" for a single week. */
internal fun weeksLabel(weeks: IntRange): String =
    if (weeks.first == weeks.last) "Sem. ${weeks.first}" else "Sem. ${weeks.first}–${weeks.last}"

/** "Sem. 1–3 · Base e técnica": the weeks and the phase name without its number. */
internal fun phaseChipLabel(band: PhaseBand, weeks: IntRange): String =
    "${weeksLabel(weeks)} · ${band.name.substringAfter(" · ")}"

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

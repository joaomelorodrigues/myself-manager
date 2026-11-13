package com.myself.app.treino

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.PlatformBackHandler
import com.myself.app.resources.Res
import com.myself.app.resources.ic_add
import com.myself.app.resources.ic_arrow_down
import com.myself.app.resources.ic_arrow_up
import com.myself.app.resources.ic_check
import com.myself.app.resources.ic_copy
import com.myself.app.resources.ic_delete
import com.myself.app.resources.ic_edit
import com.myself.app.resources.ic_more
import com.myself.app.ui.theme.AppMenu
import com.myself.app.ui.theme.AppMenuDivider
import com.myself.app.ui.theme.AppMenuItem
import com.myself.app.ui.theme.Blue
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.DismissDialog
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.HeartStart
import com.myself.app.ui.theme.Ink
import com.myself.app.ui.theme.Lilac
import com.myself.app.ui.theme.Lime
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.SurfaceHigh
import com.myself.app.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource

/**
 * "Criar o meu plano": the plan's name, length and weekdays, each day's exercises with their dose,
 * the catalogue picker and the exercise detail. Back closes the innermost layer first; leaving with
 * unsaved changes asks first.
 *
 * [onClose] gets the saved plan's id (to show its page), or null for a plan never saved.
 */
@Composable
fun PlanEditor(
    model: PlanBuilderViewModel,
    activeId: String?,
    onClose: (String?) -> Unit,
    onStart: (String, LocalDate) -> Unit,
    onSaved: () -> Unit,
    onDeleted: (Boolean) -> Unit,
) {
    val ui by model.ui.collectAsState()
    val catalog by model.catalog.collectAsState()
    val draft = ui.draft ?: return
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    val leave = { if (ui.dirty) confirmLeave = true else onClose(draft.id.takeIf { ui.stored }) }
    val picker = ui.picker
    // Only one layer is drawn at a time (the plan, the catalogue or an exercise's page). The ones
    // underneath leave the screen, so their scroll positions are kept here for when they come back.
    val layers = rememberSaveableStateHolder()
    PlatformBackHandler {
        when {
            picker?.detailId != null -> model.closeDetail()
            picker != null -> model.closePicker()
            else -> leave()
        }
    }
    if (picker != null) {
        val day = draft.days.firstOrNull { it.id == picker.dayId }
        if (day == null) {
            // The day left the plan while its picker was open.
            LaunchedEffect(picker.dayId) { model.closePicker() }
            return
        }
        val detail = picker.detailId?.let { id -> catalog?.byId(id) }
        if (detail != null) {
            CatalogExerciseDetail(
                exercise = detail,
                dayLabel = day.label,
                inDay = day.items.any { it.exerciseId == detail.id },
                onAdd = { model.addFromDetail(detail.id) },
                onClose = model::closeDetail,
            )
        } else {
            layers.SaveableStateProvider(PICKER_LAYER) {
                ExercisePicker(model = model, picker = picker, catalog = catalog, day = day)
            }
        }
        return
    }
    // The catalogue was closed, not just covered: the next time it opens at the top.
    LaunchedEffect(Unit) { layers.removeState(PICKER_LAYER) }
    if (confirmLeave) {
        DismissDialog(
            onDismiss = { confirmLeave = false },
            title = "Sair sem guardar?",
            confirm = {
                TextButton(onClick = {
                    confirmLeave = false
                    onClose(draft.id.takeIf { ui.stored })
                }) { Text("Sair") }
            },
            dismiss = {
                TextButton(onClick = {
                    confirmLeave = false
                    // Saved: leave to the plan's page. Something missing: stay, with the list of what.
                    if (model.save()) {
                        onSaved()
                        onClose(draft.id)
                    }
                }) { Text("Guardar") }
            },
        ) {
            Text(if (ui.stored) "As mudanças a este plano perdem-se." else "Este plano ainda não foi guardado.")
        }
    }
    layers.SaveableStateProvider(EDITOR_LAYER) {
        EditorBody(
            model = model,
            ui = ui,
            draft = draft,
            isActivePlan = ui.stored && draft.id == activeId,
            onLeave = leave,
            onStart = { date -> onStart(draft.id, date) },
            onSaved = onSaved,
            onDeleted = onDeleted,
        )
    }
}

private const val EDITOR_LAYER = "editor"
private const val PICKER_LAYER = "catalogo"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorBody(
    model: PlanBuilderViewModel,
    ui: BuilderUi,
    draft: CustomPlan,
    isActivePlan: Boolean,
    onLeave: () -> Unit,
    onStart: (LocalDate) -> Unit,
    onSaved: () -> Unit,
    onDeleted: (Boolean) -> Unit,
) {
    val active = isActivePlan && !ui.dirty
    val program = remember(draft) { draft.toProgram() }
    // Kept above the layers, so closing an exercise brings you back to where it was in the list.
    val listState = rememberLazyListState()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var startFlow by rememberSaveable { mutableStateOf(false) }
    // Weekday whose day (with exercises) is about to leave the plan.
    var dropWeekday by rememberSaveable { mutableStateOf<Int?>(null) }
    var editItem by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var editDay by remember { mutableStateOf<String?>(null) }
    StartPlanDialogs(program.name, startFlow, onDismiss = { startFlow = false }, onStart = onStart)
    if (confirmDelete) {
        DismissDialog(
            onDismiss = { confirmDelete = false },
            title = "Apagar este plano?",
            confirm = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDeleted(model.delete())
                }) { Text("Apagar", color = HeartStart) }
            },
            dismiss = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        ) {
            Text(
                "${draft.name.ifBlank { "O plano" }} sai de Os meus planos. Os treinos já feitos ficam no histórico." +
                    if (isActivePlan) " Como é o plano ativo, ficas sem plano até criares ou escolheres outro." else "",
            )
        }
    }
    dropWeekday?.let { weekday ->
        val day = draft.days.firstOrNull { it.weekday == weekday }
        if (day == null) {
            dropWeekday = null
        } else {
            DismissDialog(
                onDismiss = { dropWeekday = null },
                title = "Tirar ${day.label}?",
                confirm = {
                    TextButton(onClick = {
                        dropWeekday = null
                        model.toggleWeekday(weekday)
                    }) { Text("Tirar", color = HeartStart) }
                },
                dismiss = { TextButton(onClick = { dropWeekday = null }) { Text("Cancelar") } },
            ) {
                Text("Os ${day.items.size} exercícios de ${weekdayName(weekday).lowercase()} saem do plano.")
            }
        }
    }
    // One exercise or one day open on its own layer; the plan stays underneath.
    editItem?.let { (dayId, index) ->
        val day = draft.days.firstOrNull { it.id == dayId }
        val item = day?.items?.getOrNull(index)
        if (item == null) {
            editItem = null
        } else {
            ItemSheet(
                item = item,
                dayLabel = day.label,
                onDismiss = { editItem = null },
                onSave = { changed ->
                    model.updateItem(dayId, index, changed)
                    editItem = null
                },
                onRemove = {
                    model.removeItem(dayId, index)
                    editItem = null
                },
            )
            return
        }
    }
    editDay?.let { dayId ->
        val day = draft.days.firstOrNull { it.id == dayId }
        if (day == null) {
            editDay = null
        } else {
            DaySheet(
                day = day,
                onDismiss = { editDay = null },
                onSave = { label, weekday, easy ->
                    model.updateDay(dayId, label, weekday, easy)
                    editDay = null
                },
            )
            return
        }
    }
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            EditorBottomBar(
                ui = ui,
                draft = draft,
                active = active,
                onSave = { if (model.save()) onSaved() },
                onStart = { startFlow = true },
                onActiveDone = onLeave,
                onRetry = { model.prefetch(draft) },
            )
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding).testTag("plan-editor"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "topo") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (ui.stored) "Editar plano" else "Novo plano",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            when {
                                ui.dirty && ui.stored -> "Mudanças por guardar"
                                ui.dirty -> "Por guardar"
                                else -> "Guardado"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (ui.dirty) Lilac else Muted,
                        )
                    }
                    if (ui.stored) {
                        IconButton(onClick = { confirmDelete = true }, modifier = Modifier.size(48.dp)) {
                            Icon(painterResource(Res.drawable.ic_delete), contentDescription = "Apagar plano", tint = MaterialTheme.colorScheme.onBackground)
                        }
                    }
                    CloseButton(onClick = onLeave)
                }
            }
            item(key = "nome") {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = model::setName,
                    label = { Text("Nome do plano") },
                    placeholder = { Text("Ex.: Força em 3 dias") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().testTag("plan-name"),
                )
            }
            item(key = "semanas") { WeeksRow(draft.weeks, model::setWeeks) }
            item(key = "dias") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Dias de treino", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                    WeekdayToggles(
                        days = draft.days,
                        onToggle = { weekday ->
                            val day = draft.days.firstOrNull { it.weekday == weekday }
                            if (day != null && day.items.isNotEmpty()) dropWeekday = weekday else model.toggleWeekday(weekday)
                        },
                    )
                    Text(
                        if (draft.days.isEmpty()) {
                            "Toca nos dias em que vais treinar. Cada dia tem os seus exercícios."
                        } else {
                            planLine(program)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                    )
                }
            }
            draft.days.sortedBy { it.weekday }.forEach { day ->
                item(key = "dia-${day.id}") {
                    val exercises = program.days.firstOrNull { it.id == day.id }?.exercises.orEmpty()
                    DayCard(
                        day = day,
                        seconds = sessionSeconds(program, 1, exercises, light = false),
                        duplicateTo = nextFreeWeekday(draft, day.weekday),
                        onAdd = { model.openPicker(day.id) },
                        onEditItem = { index -> editItem = day.id to index },
                        onMove = { index, delta -> model.moveItem(day.id, index, delta) },
                        onEditDay = { editDay = day.id },
                        onDuplicate = { model.duplicateDay(day.id) },
                        onRemove = { if (day.items.isNotEmpty()) dropWeekday = day.weekday else model.removeDay(day.id) },
                    )
                }
            }
            item(key = "credito") { GifCreditLine(Modifier.padding(top = 4.dp)) }
            item(key = "fim") { Spacer(Modifier.height(8.dp)) }
        }
    }
}

/** "3 dias · ≈ 58 min por treino · 12 semanas". */
private fun planLine(program: TrainingProgram): String {
    val days = program.days.size
    val parts = listOfNotNull(
        "$days ${if (days == 1) "dia" else "dias"}",
        programSessionSeconds(program).takeIf { it > 0 }?.let { "${durationLabel(it)} por treino" },
        if (program.weeks >= ENDLESS_WEEKS) "sem fim" else "${program.weeks} semanas",
    )
    return parts.joinToString(" · ")
}

@Composable
private fun WeeksRow(weeks: Int?, onWeeks: (Int?) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Duração", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            Text(
                if (weeks == null) "Sem fim" else "$weeks ${if (weeks == 1) "semana" else "semanas"}",
                style = MaterialTheme.typography.bodyMedium,
                color = Muted,
                modifier = Modifier.testTag("plan-weeks"),
            )
        }
        StepButton("−", "Menos uma semana", enabled = weeks != null && weeks > 1) { onWeeks((weeks ?: 12) - 1) }
        StepButton("+", "Mais uma semana", enabled = weeks != null && weeks < MAX_PLAN_WEEKS) { onWeeks((weeks ?: 12) + 1) }
        FilterChip(
            selected = weeks == null,
            onClick = { onWeeks(if (weeks == null) 12 else null) },
            label = { Text("Sem fim") },
            shape = RoundedCornerShape(20.dp),
            colors = chipColors(),
            modifier = Modifier.heightIn(min = 48.dp),
        )
    }
}

@Composable
internal fun StepButton(symbol: String, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = SurfaceHigh,
        modifier = Modifier.size(48.dp).semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                symbol,
                style = MaterialTheme.typography.titleLarge,
                color = if (enabled) MaterialTheme.colorScheme.onBackground else TextTertiary,
            )
        }
    }
}

@Composable
internal fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = Blue,
    selectedLabelColor = Ink,
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    labelColor = Color.White,
)

@Composable
private fun WeekdayToggles(days: List<CustomDay>, onToggle: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..7).forEach { weekday ->
            val on = days.any { it.weekday == weekday }
            Surface(
                onClick = { onToggle(weekday) },
                shape = CircleShape,
                color = if (on) Lime else MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .semantics { contentDescription = "${weekdayName(weekday)}${if (on) ", no plano" else ""}" },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        weekdayShort(weekday),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (on) Ink else MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }
    }
}

@Composable
private fun DayCard(
    day: CustomDay,
    seconds: Int,
    /** The weekday "Duplicar dia" copies the day to; null when every weekday has a day. */
    duplicateTo: Int?,
    onAdd: () -> Unit,
    onEditItem: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onEditDay: () -> Unit,
    onDuplicate: () -> Unit,
    onRemove: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag("day-${day.label}"),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(onClickLabel = "Mudar nome e dia", onClick = onEditDay).padding(vertical = 4.dp)) {
                    Text(
                        listOfNotNull(weekdayName(day.weekday), if (day.easy) "cardio leve" else null).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = Lilac,
                    )
                    Text(day.label.ifBlank { "Sem nome" }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                }
                if (day.items.isNotEmpty()) {
                    Text(durationLabel(seconds), style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.testTag("day-duration-${day.label}"))
                }
                Box {
                    IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                        Icon(painterResource(Res.drawable.ic_more), contentDescription = "Opções de ${day.label}", tint = MaterialTheme.colorScheme.onBackground)
                    }
                    AppMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.testTag("day-menu")) {
                        AppMenuItem(
                            "Mudar nome e dia",
                            icon = Res.drawable.ic_edit,
                            onClick = { menu = false; onEditDay() },
                        )
                        AppMenuItem(
                            "Duplicar dia",
                            icon = Res.drawable.ic_copy,
                            detail = if (duplicateTo != null) "Para ${weekdayName(duplicateTo).lowercase()}" else "Sem dias livres na semana",
                            enabled = duplicateTo != null,
                            onClick = { menu = false; onDuplicate() },
                        )
                        AppMenuDivider()
                        // A day with exercises only leaves after "Tirar Treino A?"; an empty one goes at once.
                        AppMenuItem(
                            "Tirar do plano",
                            icon = Res.drawable.ic_delete,
                            destructive = true,
                            onClick = { menu = false; onRemove() },
                        )
                    }
                }
            }
            if (day.items.isEmpty()) {
                Text(
                    "Ainda sem exercícios. Junta-os do catálogo: procura por nome ou filtra por zona, material e músculo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    modifier = Modifier.padding(end = 12.dp),
                )
            }
            day.items.forEachIndexed { index, item ->
                ItemRow(
                    item = item,
                    first = index == 0,
                    last = index == day.items.lastIndex,
                    onClick = { onEditItem(index) },
                    onUp = { onMove(index, -1) },
                    onDown = { onMove(index, 1) },
                )
            }
            OutlinedButton(
                onClick = onAdd,
                modifier = Modifier.padding(end = 12.dp).fillMaxWidth().heightIn(min = 48.dp).testTag("add-to-${day.label}"),
            ) {
                Icon(painterResource(Res.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Adicionar exercícios")
            }
        }
    }
}

@Composable
private fun ItemRow(item: CustomItem, first: Boolean, last: Boolean, onClick: () -> Unit, onUp: () -> Unit, onDown: () -> Unit) {
    val dose = item.dose()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClickLabel = "Mudar séries e repetições", onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag("item-${item.exerciseId}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(Color.White)) {
            WorkoutGif(item.gif, item.name, emptyList(), Modifier.fillMaxSize(), quiet = true)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull("${dose.sets} × ${compactReps(dose.reps)}", restSeconds(dose.rest)?.let { "descanso ${dose.rest}" }).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(durationLabel(exerciseSeconds(dose)), style = MaterialTheme.typography.labelSmall, color = TextTertiary)
            if (item.note.isNotBlank()) {
                Text(item.note, style = MaterialTheme.typography.bodySmall, color = Lilac, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        IconButton(onClick = onUp, enabled = !first, modifier = Modifier.size(44.dp)) {
            Icon(painterResource(Res.drawable.ic_arrow_up), contentDescription = "Subir ${item.name}", tint = if (first) TextTertiary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.onBackground)
        }
        IconButton(onClick = onDown, enabled = !last, modifier = Modifier.size(44.dp)) {
            Icon(painterResource(Res.drawable.ic_arrow_down), contentDescription = "Descer ${item.name}", tint = if (last) TextTertiary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.onBackground)
        }
    }
}

private val REPS_CHOICES = listOf("5", "8–10", "10–12", "12–15", "8/lado", "30 s", "45 s", "30 s por lado", "1 min", "10 min")
private val REST_CHOICES = listOf("—", "30 s", "45 s", "60 s", "90 s", "2 min", "3 min")

/** A layer over the editor with a title, a close button, a scrolling body and a fixed bottom row. */
@Composable
private fun EditorLayer(
    title: String,
    subtitle: String?,
    tag: String,
    onClose: () -> Unit,
    bottom: @Composable () -> Unit,
    body: @Composable () -> Unit,
) {
    PlatformBackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag(tag)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis)
                subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            CloseButton(onClick = onClose)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { body() }
        Box(Modifier.fillMaxWidth().padding(16.dp)) { bottom() }
    }
}

/** Sets, reps or time, rest and a note for one exercise, with the time it takes as you change them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemSheet(item: CustomItem, dayLabel: String, onDismiss: () -> Unit, onSave: (CustomItem) -> Unit, onRemove: () -> Unit) {
    var sets by rememberSaveable(item.exerciseId) { mutableIntStateOf(item.sets) }
    var reps by rememberSaveable(item.exerciseId) { mutableStateOf(item.reps) }
    var rest by rememberSaveable(item.exerciseId) { mutableStateOf(item.rest) }
    var note by rememberSaveable(item.exerciseId) { mutableStateOf(item.note) }
    val preview = Prescription(sets.coerceAtLeast(1), normalizeReps(reps), item.rpe, normalizeRest(rest))
    val repsOk = validReps(reps)
    EditorLayer(
        title = item.name,
        subtitle = listOf(dayLabel, item.target, item.equip).filter { it.isNotBlank() }.joinToString(" · "),
        tag = "item-sheet",
        onClose = onDismiss,
        bottom = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onRemove, modifier = Modifier.height(56.dp).testTag("item-remove")) {
                    Icon(painterResource(Res.drawable.ic_delete), contentDescription = null, modifier = Modifier.size(18.dp), tint = HeartStart)
                    Spacer(Modifier.width(6.dp))
                    Text("Tirar", color = HeartStart)
                }
                GlowButton(
                    onClick = { onSave(item.copy(sets = sets, reps = normalizeReps(reps), rest = normalizeRest(rest), note = note.trim())) },
                    enabled = repsOk,
                    modifier = Modifier.weight(1f).height(56.dp).testTag("item-ok"),
                ) { Text("Guardar", style = MaterialTheme.typography.titleMedium) }
            }
        },
    ) {
        Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(24.dp)).background(Color.White)) {
            WorkoutGif(item.gif, item.name, item.steps, Modifier.fillMaxSize())
            if (hasExerciseMedia(item.gif)) GifCreditOverlay(Modifier.align(Alignment.BottomEnd))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Séries", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            StepButton("−", "Menos uma série", enabled = sets > 1) { sets = (sets - 1).coerceAtLeast(1) }
            Text("$sets", style = MaterialTheme.typography.titleLarge, modifier = Modifier.width(36.dp).testTag("item-sets"), textAlign = TextAlign.Center)
            StepButton("+", "Mais uma série", enabled = sets < 20) { sets = (sets + 1).coerceAtMost(20) }
        }
        Text("Repetições ou tempo", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = reps,
            onValueChange = { reps = it },
            placeholder = { Text("8–10, 12, 30 s, 30 s por lado") },
            isError = !repsOk,
            supportingText = {
                Text(
                    if (repsOk) "Segundos (30 s) ou minutos (5 min) contam no cronómetro." else "Escreve um número de repetições, segundos (30 s) ou minutos (5 min).",
                )
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("item-reps"),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            REPS_CHOICES.forEach { choice ->
                FilterChip(selected = normalizeReps(reps) == choice, onClick = { reps = choice }, label = { Text(choice) }, shape = RoundedCornerShape(20.dp), colors = chipColors())
            }
        }
        Text("Descanso entre séries", style = MaterialTheme.typography.titleMedium)
        FlowRow(Modifier.testTag("item-rest"), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            REST_CHOICES.forEach { choice ->
                FilterChip(
                    selected = normalizeRest(rest) == choice,
                    onClick = { rest = choice },
                    label = { Text(if (choice == "—") "Sem descanso" else choice) },
                    shape = RoundedCornerShape(20.dp),
                    colors = chipColors(),
                )
            }
        }
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Nota (opcional)") },
            placeholder = { Text("Ex.: pega larga, banco a 30°") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().testTag("item-note"),
        )
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOfNotNull("${preview.sets} × ${preview.reps}", restSeconds(preview.rest)?.let { "descanso ${preview.rest}" }).joinToString(" · "),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(durationLabel(exerciseSeconds(preview)), style = MaterialTheme.typography.titleSmall, color = Lime, modifier = Modifier.testTag("item-preview"))
            }
        }
    }
}

/** Name, weekday and kind of one day. */
@Composable
private fun DaySheet(day: CustomDay, onDismiss: () -> Unit, onSave: (String, Int, Boolean) -> Unit) {
    var label by rememberSaveable(day.id) { mutableStateOf(day.label) }
    var weekday by rememberSaveable(day.id) { mutableIntStateOf(day.weekday) }
    var easy by rememberSaveable(day.id) { mutableStateOf(day.easy) }
    EditorLayer(
        title = "Dia de treino",
        subtitle = "${day.items.size} ${if (day.items.size == 1) "exercício" else "exercícios"}",
        tag = "day-sheet",
        onClose = onDismiss,
        bottom = {
            GlowButton(onClick = { onSave(label.trim(), weekday, easy) }, enabled = label.isNotBlank(), modifier = Modifier.fillMaxWidth().height(56.dp).testTag("day-ok")) {
                Text("Guardar", style = MaterialTheme.typography.titleMedium)
            }
        },
    ) {
        OutlinedTextField(
            value = label,
            onValueChange = { label = it },
            label = { Text("Nome do dia") },
            placeholder = { Text("Ex.: Treino A, Pernas") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().testTag("day-label"),
        )
        Text("Dia da semana", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..7).forEach { option ->
                FilterChip(selected = weekday == option, onClick = { weekday = option }, label = { Text(weekdayShort(option)) }, shape = RoundedCornerShape(20.dp), colors = chipColors())
            }
        }
        Text("Se outro dia do plano já estiver nesse dia da semana, trocam.", style = MaterialTheme.typography.bodySmall, color = Muted)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Cardio leve", style = MaterialTheme.typography.titleMedium)
                Text("Não conta como dia de ginásio na nutrição nem na duração média dos treinos.", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            Switch(easy, { easy = it }, modifier = Modifier.semantics { contentDescription = "Cardio leve" })
        }
    }
}

@Composable
private fun EditorBottomBar(
    ui: BuilderUi,
    draft: CustomPlan,
    active: Boolean,
    onSave: () -> Unit,
    onStart: () -> Unit,
    onActiveDone: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (ui.problems.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(16.dp), color = HeartStart.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth().testTag("plan-problems")) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Falta pouco", style = MaterialTheme.typography.titleSmall, color = HeartStart)
                    ui.problems.take(4).forEach { Text("· $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onBackground) }
                    if (ui.problems.size > 4) Text("· e mais ${ui.problems.size - 4}.", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
        }
        if (ui.stored && !ui.dirty) {
            OfflineReadiness(draft, onRetry)
        } else {
            ui.message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
        }
        when {
            ui.dirty || !ui.stored -> GlowButton(onClick = onSave, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("plan-save")) {
                Text("Guardar plano", style = MaterialTheme.typography.titleMedium)
            }
            active -> GlowButton(onClick = onActiveDone, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Icon(painterResource(Res.drawable.ic_check), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Plano ativo", style = MaterialTheme.typography.titleMedium)
            }
            else -> GlowButton(onClick = onStart, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("plan-start")) {
                Text("Começar este plano", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/**
 * Whether every animation of the plan is on the phone: a progress line while they download,
 * "Pronto para treinar sem internet" when done, and a calm note (with "Tentar de novo") offline.
 */
@Composable
internal fun OfflineReadiness(plan: CustomPlan, onRetry: () -> Unit) {
    val context = LocalPlatformContext.current
    val cache = remember(context) { ExerciseGifs.cache(context) }
    val gifs = remember(plan) { plan.gifs() }
    val running by cache.plans.collectAsState()
    val checked by produceState<GifPrefetch?>(null, gifs, running[plan.id]) {
        value = withContext(Dispatchers.IO) { cache.readiness(gifs) }
    }
    // Only a download that is really under way shows progress; otherwise what is on the phone now.
    val live = running[plan.id]
    val downloading = live?.running == true
    val status = (if (downloading) live else checked) ?: return
    if (status.total == 0) return
    val failed = live != null && !live.running && live.failed > 0 && !status.complete
    Column(Modifier.fillMaxWidth().testTag("offline-ready"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when {
            status.complete -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(Res.drawable.ic_check), contentDescription = null, tint = Lime, modifier = Modifier.size(16.dp))
                Text("Pronto para treinar sem internet", style = MaterialTheme.typography.labelLarge, color = Lime)
            }
            downloading -> {
                Text("A preparar as animações: ${status.ready} de ${status.total}", style = MaterialTheme.typography.labelLarge, color = Muted)
                LinearProgressIndicator(
                    progress = { status.ready / status.total.toFloat() },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = Lime,
                    trackColor = SurfaceHigh,
                    drawStopIndicator = {},
                )
            }
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (failed) {
                        "Sem ligação: faltam ${status.total - status.ready} animações. Ficam prontas quando houver internet."
                    } else {
                        "Faltam ${status.total - status.ready} animações para treinar sem internet."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (failed) "Tentar de novo" else "Descarregar") }
            }
        }
    }
}

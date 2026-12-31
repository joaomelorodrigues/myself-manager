package com.myselfmanager.app.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.PlatformBackHandler
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_add
import com.myselfmanager.app.resources.ic_arrow_down
import com.myselfmanager.app.resources.ic_arrow_up
import com.myselfmanager.app.resources.ic_check
import com.myselfmanager.app.resources.ic_delete
import com.myselfmanager.app.resources.ic_drag_handle
import com.myselfmanager.app.resources.ic_more
import com.myselfmanager.app.ui.theme.AppMenu
import com.myselfmanager.app.ui.theme.AppMenuDivider
import com.myselfmanager.app.ui.theme.AppMenuItem
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.DismissDialog
import com.myselfmanager.app.ui.theme.GlowButton
import com.myselfmanager.app.ui.theme.HeartStart
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.ui.theme.AccentSoft
import com.myselfmanager.app.ui.theme.Muted
import com.myselfmanager.app.ui.theme.ReorderableColumn
import com.myselfmanager.app.ui.theme.SurfaceHigh
import com.myselfmanager.app.ui.theme.TextTertiary
import com.myselfmanager.app.workout.resources.Res as WorkoutRes
import com.myselfmanager.app.workout.resources.ic_copy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource

/**
 * Your plan: its workouts, each workout's exercises with their dose, the catalogue picker and the
 * exercise detail. Back closes the innermost layer first; leaving with unsaved changes asks first.
 * "Save" saves it as the plan Workout trains and calls [onSaved]; [onClose] leaves without saving.
 */
@Composable
fun PlanEditor(
    model: PlanBuilderViewModel,
    onClose: () -> Unit,
    onSaved: () -> Unit,
) {
    val ui by model.ui.collectAsState()
    val catalog by model.catalog.collectAsState()
    val draft = ui.draft ?: return
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    val leave = { if (ui.dirty) confirmLeave = true else onClose() }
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
            title = "Leave without saving?",
            confirm = {
                TextButton(onClick = {
                    confirmLeave = false
                    onClose()
                }) { Text("Leave") }
            },
            dismiss = {
                TextButton(onClick = {
                    confirmLeave = false
                    // Saved: back to Workout. Something missing: stay, with the list of what.
                    if (model.save()) onSaved()
                }) { Text("Save") }
            },
        ) {
            Text(if (ui.stored) "Your changes to the plan will be lost." else "The plan hasn't been saved yet.")
        }
    }
    layers.SaveableStateProvider(EDITOR_LAYER) {
        EditorBody(
            model = model,
            ui = ui,
            draft = draft,
            onLeave = leave,
            onSaved = onSaved,
        )
    }
}

private const val EDITOR_LAYER = "editor"
private const val PICKER_LAYER = "catalog"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorBody(
    model: PlanBuilderViewModel,
    ui: BuilderUi,
    draft: CustomPlan,
    onLeave: () -> Unit,
    onSaved: () -> Unit,
) {
    val program = remember(draft) { draft.toProgram() }
    // Kept above the layers, so closing an exercise brings you back to where it was in the list.
    val listState = rememberLazyListState(draft.days.indexOfFirst { it.id == ui.openAt }.coerceAtLeast(0))
    // Workout (with exercises) about to leave the plan.
    var dropDay by rememberSaveable { mutableStateOf<String?>(null) }
    var editItem by remember { mutableStateOf<Pair<String, Int>?>(null) }
    dropDay?.let { dayId ->
        val day = draft.days.firstOrNull { it.id == dayId }
        if (day == null) {
            dropDay = null
        } else {
            DismissDialog(
                onDismiss = { dropDay = null },
                title = "Remove ${day.label.ifBlank { "this workout" }}?",
                confirm = {
                    TextButton(onClick = {
                        dropDay = null
                        model.removeDay(dayId)
                    }) { Text("Remove", color = HeartStart) }
                },
                dismiss = { TextButton(onClick = { dropDay = null }) { Text("Cancel") } },
            ) {
                Text(if (day.items.size == 1) "Its exercise leaves the plan." else "Its ${day.items.size} exercises leave the plan.")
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
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        // Always there, whichever workout it opens on.
        topBar = {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Your plan",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    if (ui.dirty && ui.stored) {
                        Text("Unsaved changes", style = MaterialTheme.typography.bodyMedium, color = AccentSoft)
                    } else if (draft.days.all { it.items.isEmpty() }) {
                        Text("Add your workouts and pick one when it's time.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                    }
                }
                CloseButton(onClick = onLeave)
            }
        },
        bottomBar = {
            EditorBottomBar(ui = ui, onSave = { if (model.save()) onSaved() })
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding).testTag("plan-editor"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            draft.days.forEachIndexed { position, day ->
                item(key = "day-${day.id}") {
                    val exercises = program.days.firstOrNull { it.id == day.id }?.exercises.orEmpty()
                    DayCard(
                        day = day,
                        seconds = sessionSeconds(program, 1, exercises),
                        first = position == 0,
                        last = position == draft.days.lastIndex,
                        onAdd = { model.openPicker(day.id) },
                        onEditItem = { index -> editItem = day.id to index },
                        onMove = { index, delta -> model.moveItem(day.id, index, delta) },
                        onRename = { label -> model.renameDay(day.id, label) },
                        onMoveDay = { delta -> model.moveDay(day.id, delta) },
                        onDuplicate = { model.duplicateDay(day.id) },
                        onRemove = { if (day.items.isNotEmpty()) dropDay = day.id else model.removeDay(day.id) },
                    )
                }
            }
            item(key = "new-workout") {
                OutlinedButton(
                    onClick = { model.addDay() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("add-day"),
                ) {
                    Icon(painterResource(Res.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add workout")
                }
            }
            item(key = "credit") { GifCreditLine(Modifier.padding(top = 4.dp)) }
            item(key = "end") { Spacer(Modifier.height(8.dp)) }
        }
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
    selectedContainerColor = Accent,
    selectedLabelColor = Ink,
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    labelColor = Color.White,
)

@Composable
private fun DayCard(
    day: CustomDay,
    seconds: Int,
    /** First and last in the plan's order: the menu leaves out the move it cannot make. */
    first: Boolean,
    last: Boolean,
    onAdd: () -> Unit,
    onEditItem: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    /** The name as it is typed, in place on the card. */
    onRename: (String) -> Unit,
    onMoveDay: (Int) -> Unit,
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
                // The name is the card's title, written right here.
                val style = MaterialTheme.typography.titleLarge
                BasicTextField(
                    value = day.label,
                    onValueChange = onRename,
                    singleLine = true,
                    textStyle = style.copy(color = MaterialTheme.colorScheme.onBackground),
                    cursorBrush = SolidColor(Accent),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    modifier = Modifier.weight(1f).semantics { contentDescription = "Workout name" }.testTag("day-name-${day.id}"),
                    decorationBox = { field ->
                        Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                            if (day.label.isEmpty()) Text("Workout name", color = TextTertiary, style = style, maxLines = 1)
                            field()
                        }
                    },
                )
                if (day.items.isNotEmpty()) {
                    Text(
                        durationLabel(seconds),
                        style = MaterialTheme.typography.labelLarge,
                        color = Muted,
                        modifier = Modifier.padding(start = 12.dp).testTag("day-duration-${day.label}"),
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                        Icon(painterResource(Res.drawable.ic_more), contentDescription = "Options for ${day.label}", tint = MaterialTheme.colorScheme.onBackground)
                    }
                    AppMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.testTag("day-menu")) {
                        AppMenuItem(
                            "Duplicate workout",
                            icon = WorkoutRes.drawable.ic_copy,
                            onClick = { menu = false; onDuplicate() },
                        )
                        if (!first) {
                            AppMenuItem("Move up", icon = Res.drawable.ic_arrow_up, onClick = { menu = false; onMoveDay(-1) })
                        }
                        if (!last) {
                            AppMenuItem("Move down", icon = Res.drawable.ic_arrow_down, onClick = { menu = false; onMoveDay(1) })
                        }
                        AppMenuDivider()
                        // A workout with exercises only leaves after "Remove Workout A?"; an empty one goes at once.
                        AppMenuItem(
                            "Remove from plan",
                            icon = Res.drawable.ic_delete,
                            destructive = true,
                            onClick = { menu = false; onRemove() },
                        )
                    }
                }
            }
            if (day.items.isNotEmpty()) {
                // Hold an exercise, or take it by its handle, and drag it into place.
                ReorderableColumn(
                    items = day.items,
                    key = { it.exerciseId },
                    label = { it.name },
                    onMove = { from, to -> onMove(from, to - from) },
                ) { item, _, handle ->
                    ItemRow(
                        item = item,
                        handle = handle,
                        onClick = { onEditItem(day.items.indexOfFirst { it.exerciseId == item.exerciseId }) },
                    )
                }
            }
            // The + stands under the exercises' pictures, the words under their names.
            Row(
                Modifier
                    .padding(end = 12.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button, onClick = onAdd)
                    .testTag("add-to-${day.label}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(if (day.items.isEmpty()) 20.dp else 56.dp), contentAlignment = Alignment.Center) {
                    Icon(painterResource(Res.drawable.ic_add), contentDescription = null, tint = AccentSoft, modifier = Modifier.size(20.dp))
                }
                Text("Add exercises", color = AccentSoft, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}

@Composable
private fun ItemRow(item: CustomItem, handle: Modifier, onClick: () -> Unit) {
    val dose = item.dose()
    Row(
        Modifier
            .padding(vertical = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClickLabel = "Change sets and reps", onClick = onClick)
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
                dose.doseLine(compactReps(dose.reps)),
                style = MaterialTheme.typography.labelMedium,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.note.isNotBlank()) {
                Text(item.note, style = MaterialTheme.typography.bodySmall, color = AccentSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        // The handle: pressed, it lifts the exercise at once, without waiting for a hold.
        Box(handle.size(48.dp).testTag("handle-${item.exerciseId}"), contentAlignment = Alignment.Center) {
            Icon(painterResource(Res.drawable.ic_drag_handle), contentDescription = null, tint = TextTertiary)
        }
    }
}

private val REPS_CHOICES = listOf("5", "8–10", "10–12", "12–15", "8/side", "30 s", "45 s", "30 s per side", "1 min", "10 min")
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
                    Text("Remove", color = HeartStart)
                }
                GlowButton(
                    onClick = { onSave(item.copy(sets = sets, reps = normalizeReps(reps), rest = normalizeRest(rest), note = note.trim())) },
                    enabled = repsOk,
                    modifier = Modifier.weight(1f).height(56.dp).testTag("item-ok"),
                ) { Text("Save", style = MaterialTheme.typography.titleMedium) }
            }
        },
    ) {
        Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(24.dp)).background(Color.White)) {
            WorkoutGif(item.gif, item.name, item.steps, Modifier.fillMaxSize())
            if (hasExerciseMedia(item.gif)) GifCreditOverlay(Modifier.align(Alignment.BottomEnd))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Sets", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            StepButton("−", "One set fewer", enabled = sets > 1) { sets = (sets - 1).coerceAtLeast(1) }
            Text("$sets", style = MaterialTheme.typography.titleLarge, modifier = Modifier.width(36.dp).testTag("item-sets"), textAlign = TextAlign.Center)
            StepButton("+", "One more set", enabled = sets < 20) { sets = (sets + 1).coerceAtMost(20) }
        }
        Text("Reps or time", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = reps,
            onValueChange = { reps = it },
            placeholder = { Text("8–10, 12, 30 s, 30 s per side") },
            isError = !repsOk,
            supportingText = {
                Text(
                    if (repsOk) "Seconds (30 s) or minutes (5 min) run on the timer." else "Write a number of reps, seconds (30 s) or minutes (5 min).",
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
        Text("Rest between sets", style = MaterialTheme.typography.titleMedium)
        FlowRow(Modifier.testTag("item-rest"), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            REST_CHOICES.forEach { choice ->
                FilterChip(
                    selected = normalizeRest(rest) == choice,
                    onClick = { rest = choice },
                    label = { Text(if (choice == "—") "No rest" else choice) },
                    shape = RoundedCornerShape(20.dp),
                    colors = chipColors(),
                )
            }
        }
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Note (optional)") },
            placeholder = { Text("E.g. wide grip, bench at 30°") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().testTag("item-note"),
        )
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    preview.doseLine(),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(durationLabel(exerciseSeconds(preview)), style = MaterialTheme.typography.titleSmall, color = Accent, modifier = Modifier.testTag("item-preview"))
            }
        }
    }
}

/** What is missing, and "Save" while there is something to save. Saved and unchanged, nothing. */
@Composable
private fun EditorBottomBar(ui: BuilderUi, onSave: () -> Unit) {
    if (!ui.dirty && ui.stored && ui.problems.isEmpty()) return
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (ui.problems.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(16.dp), color = HeartStart.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth().testTag("plan-problems")) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Almost there", style = MaterialTheme.typography.titleSmall, color = HeartStart)
                    ui.problems.take(4).forEach { Text("· $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onBackground) }
                    if (ui.problems.size > 4) Text("· and ${ui.problems.size - 4} more.", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
        }
        ui.message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
        GlowButton(onClick = onSave, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("plan-save")) {
            Icon(painterResource(Res.drawable.ic_check), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Save", style = MaterialTheme.typography.titleMedium)
        }
    }
}

/**
 * Speaks up only when animations of the plan are missing from the phone and nothing is fetching
 * them (offline, or never downloaded), with "Try again" or "Download". Ready, or still
 * downloading in the background, it shows nothing.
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
    val live = running[plan.id]
    if (live?.running == true) return
    val status = checked ?: return
    if (status.total == 0 || status.complete) return
    val failed = live != null && live.failed > 0
    Row(Modifier.fillMaxWidth().testTag("offline-ready"), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (failed) {
                "No connection: ${animations(status.total - status.ready)} missing. They'll be ready once you're online."
            } else {
                "${animations(status.total - status.ready)} missing to train offline."
            },
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (failed) "Try again" else "Download") }
    }
}

/** "1 animation", "3 animations". */
private fun animations(count: Int): String = if (count == 1) "1 animation" else "$count animations"

package com.myselfmanager.app.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.platform.PlatformBackHandler
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_check
import com.myselfmanager.app.resources.ic_close
import com.myselfmanager.app.resources.ic_fitness
import com.myselfmanager.app.resources.ic_layers
import com.myselfmanager.app.resources.ic_search
import com.myselfmanager.app.resources.ic_target
import com.myselfmanager.app.ui.theme.AppMenu
import com.myselfmanager.app.ui.theme.AppMenuItem
import com.myselfmanager.app.ui.theme.Background
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.GlowButton
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.ui.theme.AccentSoft
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.Muted
import com.myselfmanager.app.ui.theme.PickChip
import com.myselfmanager.app.ui.theme.TextTertiary
import org.jetbrains.compose.resources.painterResource

/**
 * The whole catalogue, to add exercises to [day]: a search box (names, body parts, equipment and
 * muscles), one row of filters (area, equipment, muscle) and a lazy list with each exercise's
 * thumbnail. Tick several and add them at once, or open one to see it move.
 */
@Composable
fun ExercisePicker(
    model: PlanBuilderViewModel,
    picker: PickerUi,
    catalog: ExerciseCatalog?,
    day: CustomDay,
) {
    val results = remember(catalog, picker.filter) { catalog?.search(picker.filter).orEmpty() }
    val inDay = remember(day) { day.items.map { it.exerciseId }.toSet() }
    // A new search or filter starts at the top. With the same filter the place is kept, so the
    // list is where it was after looking at an exercise's page.
    val listState = rememberSaveable(picker.filter, saver = LazyListState.Saver) { LazyListState() }
    Column(Modifier.fillMaxSize().background(Background).testTag("exercise-picker")) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Add to ${day.label}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (catalog == null) "Opening the catalogue…" else "${groupThousands(results.size)} of ${groupThousands(catalog.size)} exercises",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    modifier = Modifier.testTag("picker-count"),
                )
            }
            CloseButton(onClick = model::closePicker)
        }
        OutlinedTextField(
            value = picker.filter.query,
            onValueChange = model::setQuery,
            placeholder = { Text("Search: squat, chest, dumbbells…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(painterResource(Res.drawable.ic_search), contentDescription = null) },
            trailingIcon = {
                if (picker.filter.query.isNotEmpty()) {
                    IconButton(onClick = { model.setQuery("") }) {
                        Icon(painterResource(Res.drawable.ic_close), contentDescription = "Clear search", modifier = Modifier.size(20.dp))
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).testTag("catalog-search"),
        )
        if (catalog != null) {
            // Each filter offers only what the other choices leave, so no choice leads to an empty list.
            val bodies = remember(catalog, picker.filter) { catalog.bodyPartOptions(picker.filter) }
            val equipment = remember(catalog, picker.filter) { catalog.equipmentOptions(picker.filter) }
            val targets = remember(catalog, picker.filter) { catalog.targetOptions(picker.filter) }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterPick("Area", bodies, picker.filter.bodyPart, model::setBodyPart, "filter-body")
                FilterPick("Equipment", equipment, picker.filter.equipment, model::setEquipment, "filter-equipment")
                FilterPick("Muscle", targets, picker.filter.target, model::setTarget, "filter-muscle")
                if (listOfNotNull(picker.filter.bodyPart, picker.filter.equipment, picker.filter.target).size > 1) {
                    TextButton(
                        onClick = {
                            model.setBodyPart(null)
                            model.setEquipment(null)
                            model.setTarget(null)
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("filter-clear"),
                    ) { Text("Clear", color = AccentSoft) }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                catalog == null -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Accent)
                results.isEmpty() -> Column(
                    Modifier.align(Alignment.Center).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Nothing found", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                    Text("Try another word, or remove a filter.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                    TextButton(onClick = model::clearFilters, modifier = Modifier.heightIn(min = 48.dp)) { Text("Clear filters") }
                }
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().testTag("catalog-list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(results, key = { it.id }) { exercise ->
                        PickerRow(
                            exercise = exercise,
                            selected = exercise.id in picker.selected,
                            already = exercise.id in inDay,
                            dayLabel = day.label,
                            onOpen = { model.openDetail(exercise.id) },
                            onToggle = { model.toggleSelected(exercise.id) },
                        )
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GifCreditLine(Modifier.testTag("picker-credit"))
            val count = picker.selected.size
            GlowButton(onClick = model::addSelected, enabled = count > 0, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("add-selected")) {
                Text(
                    if (count == 0) "None picked yet" else "Add $count to ${day.label}",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One filter: a tap opens its choices, "Any" among them once one is picked. */
@Composable
private fun FilterPick(title: String, options: List<FilterOption>, selected: String?, onSelect: (String?) -> Unit, tag: String) {
    var open by remember { mutableStateOf(false) }
    Box {
        PickChip(
            text = selected ?: title,
            active = selected != null,
            onClick = { open = true },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(tag)
                .semantics { contentDescription = if (selected == null) "Filter by ${title.lowercase()}" else "$title: $selected. Change filter" },
        )
        AppMenu(expanded = open, onDismissRequest = { open = false }, offset = DpOffset(0.dp, 4.dp)) {
            if (selected != null) AppMenuItem("Any ${title.lowercase()}", onClick = { open = false; onSelect(null) })
            options.forEach { option ->
                AppMenuItem(option.label, icon = if (option.label == selected) Res.drawable.ic_check else null, onClick = { open = false; onSelect(option.label) })
            }
        }
    }
}

@Composable
private fun PickerRow(
    exercise: CatalogExercise,
    selected: Boolean,
    already: Boolean,
    dayLabel: String,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) Accent.copy(alpha = 0.10f) else Color.Transparent)
            .clickable(onClickLabel = "View exercise", onClick = onOpen)
            .padding(6.dp)
            .testTag("catalog-${exercise.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CatalogThumb(exercise.media, null, Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(exercise.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(exercise.subtitle(), style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (already) Text("Already in $dayLabel", style = MaterialTheme.typography.labelSmall, color = AccentSoft)
        }
        Box(
            Modifier
                .size(48.dp)
                .toggleable(value = selected || already, enabled = !already, role = Role.Checkbox, onValueChange = { onToggle() })
                .semantics { contentDescription = if (already) "${exercise.title}: already in $dayLabel" else "Select ${exercise.title}" },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            selected -> Accent
                            already -> AccentSoft.copy(alpha = 0.28f)
                            else -> Color.Transparent
                        },
                    )
                    .then(if (!selected && !already) Modifier.border(2.dp, TextTertiary, CircleShape) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                if (selected || already) {
                    Icon(painterResource(Res.drawable.ic_check), contentDescription = null, tint = if (selected) Ink else AccentSoft, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/**
 * One catalogue exercise: its animation (downloaded the first time, the thumbnail meanwhile),
 * body part, equipment, target and other muscles, and the dataset's steps.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatalogExerciseDetail(
    exercise: CatalogExercise,
    dayLabel: String,
    inDay: Boolean,
    onAdd: () -> Unit,
    onClose: () -> Unit,
) {
    PlatformBackHandler(onBack = onClose)
    var enlarged by rememberSaveable(exercise.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Background).testTag("catalog-detail")) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            // The name is the big title below; the body part is its first chip.
            Spacer(Modifier.weight(1f))
            CloseButton(onClick = onClose)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.White),
            ) {
                WorkoutGif(exercise.gif, exercise.title, exercise.steps, Modifier.fillMaxSize(), onClick = { enlarged = true })
                GifCreditOverlay(Modifier.align(Alignment.BottomEnd))
            }
            Text(exercise.title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MetaChip(Res.drawable.ic_layers, bodyPartLabel(exercise.bodyPart))
                MetaChip(Res.drawable.ic_fitness, equipmentLabel(exercise.equipment))
                MetaChip(Res.drawable.ic_target, targetLabel(exercise.target))
            }
            if (exercise.secondary.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Also works", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
                    Text(exercise.secondaryLabel().replaceFirstChar { it.uppercaseChar() }, style = MaterialTheme.typography.bodyMedium, color = Muted)
                }
            }
            ExerciseInfo(ExerciseCue(exercise.gif, "", exercise.steps), dose = null)
            Spacer(Modifier.height(4.dp))
        }
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            GlowButton(onClick = onAdd, enabled = !inDay, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("detail-add")) {
                if (inDay) {
                    Icon(painterResource(Res.drawable.ic_check), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Already in $dayLabel", style = MaterialTheme.typography.titleMedium)
                } else {
                    Text("Add to $dayLabel", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
    if (enlarged) GifZoom(exercise.gif, exercise.title, exercise.steps) { enlarged = false }
}

package com.myselfmanager.app.meals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.CheckCircle
import com.myselfmanager.app.ui.theme.DismissDialog
import com.myselfmanager.app.ui.theme.FoldRow
import com.myselfmanager.app.ui.theme.HeartStart
import com.myselfmanager.app.ui.theme.PickChip
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
import com.myselfmanager.app.ui.theme.TextTertiary
import com.myselfmanager.app.ui.weekdayName
import kotlinx.datetime.LocalDate

/** "Add recipe": the address of a recipe page, or "Type it in". */
@Composable
internal fun ImportDialog(state: ImportUi, on: MealsActions) {
    DismissDialog(
        onDismiss = on::cancelImport,
        title = "Add recipe",
        confirm = {
            TextButton(onClick = on::runImport, enabled = state.url.isNotBlank() && !state.loading, modifier = Modifier.testTag("import-go")) { Text("Add") }
        },
        dismiss = { TextButton(onClick = on::newRecipe, modifier = Modifier.testTag("type-recipe")) { Text("Type it in") } },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Paste the address of a recipe page. Its ingredients, steps, times and photo come by themselves.",
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedTextField(
                value = state.url,
                onValueChange = on::importText,
                placeholder = { Text("https://…") },
                singleLine = true,
                enabled = !state.loading,
                isError = state.error != null,
                shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, capitalization = KeyboardCapitalization.None),
                keyboardActions = KeyboardActions(onGo = { on.runImport() }),
                modifier = Modifier.fillMaxWidth().testTag("import-url"),
            )
            when {
                state.loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Accent)
                    Text("Reading the page…", color = TextSecondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 10.dp))
                }
                state.error != null -> Text(state.error, color = HeartStart, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("import-error"))
            }
        }
    }
}

/**
 * "Add to Groceries": the ingredients on their way, each ticked or not. What is in the pantry, and
 * water, salt and pepper, start unticked.
 */
@Composable
internal fun PicksDialog(picks: List<GroceryPick>, on: MealsActions) {
    val count = picks.count { it.selected }
    val several = picks.map { it.recipe }.distinct().size > 1
    DismissDialog(
        onDismiss = on::cancelPicks,
        title = "Add to Groceries",
        confirm = {
            TextButton(onClick = on::confirmPicks, enabled = count > 0, modifier = Modifier.testTag("picks-add")) {
                Text(if (count == 1) "Add 1" else "Add $count")
            }
        },
        dismiss = { TextButton(onClick = on::cancelPicks) { Text("Cancel") } },
    ) {
        Column {
            Text("What's at home is left unticked.", color = TextTertiary, style = MaterialTheme.typography.bodySmall)
            LazyColumn(Modifier.heightIn(max = 420.dp).padding(top = 8.dp).testTag("picks")) {
                itemsIndexed(picks) { index, pick ->
                    if (several && (index == 0 || picks[index - 1].recipe != pick.recipe)) {
                        Text(
                            pick.recipe + if (pick.scale != 1.0) " · ${formatQuantity(pick.scale)}×" else "",
                            color = Accent,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(top = if (index == 0) 0.dp else 12.dp, bottom = 2.dp),
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CheckCircle(done = pick.selected, label = pick.line, onToggle = { on.togglePick(index) }, size = 22.dp)
                        Text(
                            scaleLine(pick.line, pick.scale),
                            color = if (pick.selected) TextPrimary else TextTertiary,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * "Add to plan". From a recipe: which day, which meal and how much. From a day: which meal, and a
 * recipe from the box or a few words ("Leftovers").
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlanDialog(request: PlanRequest, state: MealsUi, on: MealsActions) {
    val recipe = state.file.recipe(request.recipeId)
    var day by rememberSaveable { mutableStateOf((request.day ?: state.today).toString()) }
    var slot by rememberSaveable { mutableStateOf(request.slot.key) }
    var scale by rememberSaveable { mutableDoubleStateOf(request.scale) }
    var amounts by rememberSaveable { mutableStateOf(request.scale != 1.0) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var text by rememberSaveable { mutableStateOf("") }
    val picked = recipe ?: state.file.recipe(chosen)
    val date = LocalDate.parse(day)
    DismissDialog(
        onDismiss = on::cancelPlanning,
        title = if (request.day != null) "Plan ${weekdayName(request.day)} ${request.day.day}" else "Add to plan",
        confirm = {
            TextButton(
                onClick = { on.addMeal(date, MealSlot.of(slot), picked?.id, text, scale) },
                enabled = picked != null || text.isNotBlank(),
                modifier = Modifier.testTag("plan-add"),
            ) { Text("Add") }
        },
        dismiss = { TextButton(onClick = on::cancelPlanning) { Text("Cancel") } },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (recipe != null) {
                Text(recipe.name, color = TextPrimary, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Label("Day")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    dayChoices(state.today, state.today).forEach { choice ->
                        PickChip(dayChip(choice, state.today), onClick = { day = choice.toString() }, active = choice == date)
                    }
                }
            }
            Label("Meal")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MealSlot.entries.forEach { choice ->
                    PickChip(choice.label, onClick = { slot = choice.key }, active = choice.key == slot, modifier = Modifier.testTag("slot-${choice.key}"))
                }
            }
            if (picked != null) {
                FoldRow(if (scale == 1.0) "How much" else "How much · ${formatQuantity(scale)}×", amounts, onToggle = { amounts = !amounts }, tag = "plan-amounts")
                if (amounts) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SCALES.forEach { (factor, label) -> PickChip(label, onClick = { scale = factor }, active = scale == factor) }
                }
            }
            if (recipe == null) {
                RecipeChooser(state.file.recipes, chosen, onChoose = { chosen = if (chosen == it) null else it })
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(if (chosen == null) "Or just a few words" else "A note instead") },
                    placeholder = { Text("Leftovers, out with friends…") },
                    singleLine = true,
                    enabled = chosen == null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().testTag("plan-text"),
                )
            }
        }
    }
}

/** The recipes to plan from, searched by name. */
@Composable
private fun RecipeChooser(recipes: List<Recipe>, chosen: String?, onChoose: (String) -> Unit) {
    if (recipes.isEmpty()) return
    var query by rememberSaveable { mutableStateOf("") }
    val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
    val shown = recipes
        .filter { recipe -> words.all { it in recipe.name.lowercase() } }
        .sortedWith(compareByDescending<Recipe> { it.favourite }.thenBy { it.name.lowercase() })
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (recipes.size > 6) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Find a recipe") },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        LazyColumn(Modifier.heightIn(max = 240.dp).testTag("plan-recipes")) {
            items(shown, key = { it.id }) { recipe ->
                val on = recipe.id == chosen
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.RadioButton) { onChoose(recipe.id) }
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RecipePhoto(recipe.image, Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)), iconSize = 16.dp)
                    Text(
                        recipe.name,
                        color = if (on) Accent else TextPrimary,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 10.dp),
                    )
                    if (on) Text("✓", color = Accent, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(end = 8.dp))
                }
            }
        }
    }
}

package com.myselfmanager.app.meals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.FoldRow
import com.myselfmanager.app.ui.theme.GlowButton
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextTertiary

/**
 * A recipe to type in or change: its name, the ingredients one per line and the steps one per
 * line; the rest is under Details. A line ending in ":" heads the ones under it. Nothing is kept until Save.
 */
@Composable
internal fun RecipeEditor(start: Recipe?, isNew: Boolean, on: MealsActions) {
    val from = start ?: Recipe(id = "", name = "")
    val key = from.id.ifEmpty { "new:" + from.sourceUrl.orEmpty() + from.name }
    var name by rememberSaveable(key) { mutableStateOf(from.name) }
    var ingredients by rememberSaveable(key) { mutableStateOf(from.ingredients.joinToString("\n")) }
    var directions by rememberSaveable(key) { mutableStateOf(from.directions.joinToString("\n")) }
    var servings by rememberSaveable(key) { mutableStateOf(from.servings) }
    var prep by rememberSaveable(key) { mutableStateOf(from.prepMinutes?.toString().orEmpty()) }
    var cook by rememberSaveable(key) { mutableStateOf(from.cookMinutes?.toString().orEmpty()) }
    var total by rememberSaveable(key) { mutableStateOf(from.totalMinutes?.toString().orEmpty()) }
    var categories by rememberSaveable(key) { mutableStateOf(from.categories.joinToString(", ")) }
    var description by rememberSaveable(key) { mutableStateOf(from.description) }
    var notes by rememberSaveable(key) { mutableStateOf(from.notes) }
    var nutrition by rememberSaveable(key) { mutableStateOf(from.nutrition) }
    var source by rememberSaveable(key) { mutableStateOf(from.source) }
    var sourceUrl by rememberSaveable(key) { mutableStateOf(from.sourceUrl.orEmpty()) }
    var image by rememberSaveable(key) { mutableStateOf(from.image.orEmpty()) }
    var details by rememberSaveable(key) {
        mutableStateOf(listOf(servings, prep, cook, total, categories, description, notes, nutrition, source, sourceUrl, image).any { it.isNotBlank() })
    }

    val save = {
        on.save(
            from.copy(
                name = name,
                ingredients = ingredients.lines(),
                directions = directions.lines(),
                servings = servings.trim(),
                prepMinutes = minutesOf(prep),
                cookMinutes = minutesOf(cook),
                totalMinutes = minutesOf(total),
                categories = categories.split(','),
                description = description.trim(),
                notes = notes.trim(),
                nutrition = nutrition.trim(),
                source = source.trim(),
                sourceUrl = sourceUrl.trim().takeIf { it.isNotEmpty() }?.let(::asUrl),
                image = image.trim().takeIf { it.isNotEmpty() }?.let(::asUrl),
            ),
        )
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp).testTag("recipe-editor"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (isNew) "New recipe" else "Edit recipe", color = TextPrimary, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = save, enabled = name.isNotBlank(), modifier = Modifier.testTag("save-recipe")) { Text("Save") }
            CloseButton(onClick = on::back)
        }
        Field(name, { name = it }, "Name", Modifier.testTag("edit-name"), single = true)
        Label("One per line. End a line with “:” to head the lines under it.")
        Field(ingredients, { ingredients = it }, "Ingredients", Modifier.testTag("edit-ingredients"), lines = 6, hint = "2 cups flour\n1 tsp salt")
        Field(directions, { directions = it }, "Directions", Modifier.testTag("edit-directions"), lines = 6, hint = "One step per line")
        FoldRow("Details", details, onToggle = { details = !details }, tag = "edit-details")
        if (details) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(prep, { prep = it.filter(Char::isDigit).take(4) }, "Prep (min)", Modifier.weight(1f), single = true, number = true)
                Field(cook, { cook = it.filter(Char::isDigit).take(4) }, "Cook (min)", Modifier.weight(1f), single = true, number = true)
                Field(total, { total = it.filter(Char::isDigit).take(4) }, "Total (min)", Modifier.weight(1f), single = true, number = true)
            }
            Field(servings, { servings = it }, "Makes", single = true, hint = "4 servings")
            Field(categories, { categories = it }, "Categories", single = true, hint = "Dinner, Italian, Quick")
            Field(description, { description = it }, "Description", lines = 2)
            Field(notes, { notes = it }, "Notes", lines = 2, hint = "What you'd change next time")
            Field(nutrition, { nutrition = it }, "Nutrition per serving", lines = 2, hint = "Calories: 420 kcal")
            Field(source, { source = it }, "Source", single = true, hint = "Site or book")
            Field(sourceUrl, { sourceUrl = it }, "Source address", single = true, url = true)
            Field(image, { image = it }, "Photo address", single = true, url = true)
        }
        GlowButton(onClick = save, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            Text("Save", color = Ink, style = MaterialTheme.typography.labelLarge)
        }
        if (!isNew && from.added.isNotEmpty()) {
            Text("Added on ${from.added}.", color = TextTertiary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun minutesOf(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it > 0 }

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    single: Boolean = false,
    lines: Int = 1,
    hint: String? = null,
    number: Boolean = false,
    url: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = hint?.let { { Text(it, color = TextTertiary) } },
        singleLine = single,
        minLines = if (single) 1 else lines,
        shape = RoundedCornerShape(20.dp),
        keyboardOptions = KeyboardOptions(
            capitalization = if (number || url) KeyboardCapitalization.None else KeyboardCapitalization.Sentences,
            keyboardType = when {
                number -> KeyboardType.Number
                url -> KeyboardType.Uri
                else -> KeyboardType.Text
            },
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

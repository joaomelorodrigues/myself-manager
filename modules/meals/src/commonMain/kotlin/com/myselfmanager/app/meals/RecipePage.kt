package com.myselfmanager.app.meals

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.meals.resources.Res as MealsRes
import com.myselfmanager.app.meals.resources.ic_cart
import com.myselfmanager.app.meals.resources.ic_heart
import com.myselfmanager.app.meals.resources.ic_heart_outline
import com.myselfmanager.app.meals.resources.ic_link
import com.myselfmanager.app.meals.resources.ic_open
import com.myselfmanager.app.meals.resources.ic_star
import com.myselfmanager.app.meals.resources.ic_star_outline
import com.myselfmanager.app.meals.resources.ic_timer
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.openUri
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_delete
import com.myselfmanager.app.resources.ic_edit
import com.myselfmanager.app.resources.ic_event
import com.myselfmanager.app.resources.ic_more
import com.myselfmanager.app.resources.ic_pause
import com.myselfmanager.app.resources.ic_play
import com.myselfmanager.app.ui.theme.AppCard
import com.myselfmanager.app.ui.theme.AppMenu
import com.myselfmanager.app.ui.theme.AppMenuDivider
import com.myselfmanager.app.ui.theme.AppMenuItem
import com.myselfmanager.app.ui.theme.CheckCircle
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.DeleteDialog
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.ui.theme.PickChip
import com.myselfmanager.app.ui.theme.Surface as CardColor
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
import com.myselfmanager.app.ui.theme.TextTertiary
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** The amounts a recipe can be scaled to. */
private val SCALES = listOf(0.5 to "½×", 1.0 to "1×", 1.5 to "1½×", 2.0 to "2×", 3.0 to "3×")

/**
 * One recipe: its photo, your stars, its times, its ingredients (scaled, ticked off as they go in)
 * and its steps (the one being cooked lit, the times in it as timers). Cooking keeps the screen on.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecipePage(state: MealsUi, recipe: Recipe?, on: MealsActions) {
    if (recipe == null) {
        NotFound("Recipe not found.", on::back)
        return
    }
    val context = LocalPlatformContext.current
    var menu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val cooking = state.cooking
    Column(
        Modifier
            .fillMaxSize()
            .then(if (cooking) Modifier.keepScreenOn() else Modifier)
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 160.dp)
            .testTag("recipe-page"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                recipe.categories.firstOrNull() ?: "Recipe",
                color = TextSecondary,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(Res.drawable.ic_more), contentDescription = "Recipe options", tint = TextPrimary)
                }
                AppMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    AppMenuItem("Edit", icon = Res.drawable.ic_edit, onClick = {
                        menu = false
                        on.edit(recipe.id)
                    })
                    recipe.sourceUrl?.let { url ->
                        AppMenuItem("Open the page", icon = MealsRes.drawable.ic_open, detail = hostOf(url), onClick = {
                            menu = false
                            openUri(context, url)
                        })
                    }
                    AppMenuDivider()
                    AppMenuItem("Delete", icon = Res.drawable.ic_delete, destructive = true, onClick = {
                        menu = false
                        deleting = true
                    })
                }
            }
            CloseButton(onClick = on::back)
        }
        if (recipe.image != null) {
            RecipePhoto(recipe.image, Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(28.dp)), iconSize = 48.dp)
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(recipe.name, color = TextPrimary, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag("recipe-name"))
            if (recipe.source.isNotBlank()) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .then(if (recipe.sourceUrl != null) Modifier.clickable(role = Role.Button, onClickLabel = "Open the page") { openUri(context, recipe.sourceUrl) } else Modifier)
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(MealsRes.drawable.ic_link), contentDescription = null, tint = MealsTint, modifier = Modifier.size(16.dp))
                    Text(recipe.source, color = MealsTint, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Stars(recipe.rating) { on.rate(recipe.id, it) }
            Box(Modifier.weight(1f))
            IconButton(onClick = { on.favourite(recipe.id) }, modifier = Modifier.size(48.dp).testTag("favourite")) {
                Icon(
                    painterResource(if (recipe.favourite) MealsRes.drawable.ic_heart else MealsRes.drawable.ic_heart_outline),
                    contentDescription = if (recipe.favourite) "Remove from favourites" else "Add to favourites",
                    tint = if (recipe.favourite) MealsTint else TextSecondary,
                )
            }
        }
        val facts = listOfNotNull(
            minutesText(recipe.prepMinutes)?.let { "Prep" to it },
            minutesText(recipe.cookMinutes)?.let { "Cook" to it },
            minutesText(recipe.minutes)?.takeIf { recipe.totalMinutes != null || (recipe.prepMinutes != null && recipe.cookMinutes != null) }
                ?.let { "Total" to it },
            recipe.servings.takeIf { it.isNotBlank() }?.let { "Makes" to it },
        )
        if (facts.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                facts.forEach { (label, value) -> Fact(label, value) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action("Plan", Res.drawable.ic_event, Modifier.weight(1f).testTag("plan-recipe")) { on.planRecipe(recipe.id) }
            Action("Groceries", MealsRes.drawable.ic_cart, Modifier.weight(1f).testTag("recipe-groceries")) { on.groceriesFor(recipe.id) }
            Action(
                if (cooking) "Cooking" else "Cook",
                if (cooking) Res.drawable.ic_pause else Res.drawable.ic_play,
                Modifier.weight(1f).testTag("cook"),
                lit = cooking,
            ) { on.cook(!cooking) }
        }
        if (cooking) {
            Text(
                "The screen stays on. Tick what's in, tap the step you're on, and tap a time to start a timer.",
                color = TextTertiary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (recipe.description.isNotBlank() && !cooking) {
            Text(recipe.description, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
        }
        if (recipe.ingredients.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Ingredients", color = TextPrimary, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                    SCALES.forEach { (factor, label) ->
                        PickChip(label, onClick = { on.scale(factor) }, active = state.scale == factor, modifier = Modifier.testTag("scale-$label"))
                    }
                }
                recipe.ingredients.forEachIndexed { index, line ->
                    if (isHeading(line)) {
                        Text(line.trimEnd(':'), color = MealsTint, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
                    } else {
                        val done = index in state.ticked
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 44.dp)) {
                            CheckCircle(done = done, label = line, onToggle = { on.tick(index) }, size = 22.dp)
                            Text(
                                scaleLine(line, state.scale),
                                color = if (done) TextTertiary else TextPrimary,
                                style = if (cooking) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                                textDecoration = if (done) TextDecoration.LineThrough else null,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
        if (recipe.directions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Directions", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                var number = 0
                recipe.directions.forEachIndexed { index, line ->
                    if (isHeading(line)) {
                        Text(line.trimEnd(':'), color = MealsTint, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
                    } else {
                        number += 1
                        Step(number, line, lit = state.step == index, large = cooking, onClick = { on.step(index) }, onTimer = { time ->
                            on.startTimer("Step $number · ${time.label}", time.seconds)
                        })
                    }
                }
            }
        }
        if (recipe.notes.isNotBlank()) {
            AppCard(accent = MealsTint, modifier = Modifier.fillMaxWidth()) {
                Text("Notes", color = MealsTint, style = MaterialTheme.typography.labelLarge)
                Text(recipe.notes, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (recipe.nutrition.isNotBlank()) {
            AppCard(accent = MealsTint, modifier = Modifier.fillMaxWidth()) {
                Text("Nutrition per serving", color = MealsTint, style = MaterialTheme.typography.labelLarge)
                recipe.nutrition.lines().filter { it.isNotBlank() }.forEach { line ->
                    Row {
                        Text(line.substringBefore(':'), color = TextSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(line.substringAfter(':', "").trim(), color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        if (recipe.cooked.isNotEmpty()) {
            val last = recipe.cooked.last()
            Text(
                if (recipe.cooked.size == 1) "Cooked once, on $last." else "Cooked ${recipe.cooked.size} times, last on $last.",
                color = TextTertiary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    if (deleting) {
        DeleteDialog(
            title = "Delete “${recipe.name}”?",
            body = "The recipe goes. Meals planned with it stay on the plan, as its name.",
            onDismiss = { deleting = false },
            onConfirm = {
                deleting = false
                on.deleteRecipe(recipe.id)
            },
        )
    }
}

/** Five stars; the one tapped again clears the rating. */
@Composable
internal fun Stars(rating: Int, onRate: (Int) -> Unit) {
    Row {
        (1..5).forEach { star ->
            IconButton(onClick = { onRate(star) }, modifier = Modifier.size(40.dp).testTag("star-$star")) {
                Icon(
                    painterResource(if (star <= rating) MealsRes.drawable.ic_star else MealsRes.drawable.ic_star_outline),
                    contentDescription = if (star == 1) "1 star" else "$star stars",
                    tint = if (star <= rating) MealsTint else TextTertiary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Column(
        Modifier.clip(RoundedCornerShape(18.dp)).background(CardColor).padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(label, color = TextTertiary, style = MaterialTheme.typography.labelSmall)
        Text(value, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun Action(text: String, icon: DrawableResource, modifier: Modifier = Modifier, lit: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (lit) MealsTint else CardColor,
        modifier = modifier.heightIn(min = 56.dp),
    ) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(icon), contentDescription = null, tint = if (lit) Ink else MealsTint, modifier = Modifier.size(20.dp))
            Text(text, color = if (lit) Ink else TextPrimary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** One step: its number, its words and, under them, the times in it as timers to start. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Step(number: Int, text: String, lit: Boolean, large: Boolean, onClick: () -> Unit, onTimer: (StepTime) -> Unit) {
    val times = remember(text) { durationsIn(text).distinctBy { it.seconds } }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (lit) MealsTint.copy(alpha = 0.14f) else CardColor,
        border = if (lit) BorderStroke(1.dp, MealsTint.copy(alpha = 0.6f)) else null,
        modifier = Modifier.fillMaxWidth().testTag("step-$number"),
    ) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(if (lit) MealsTint else MealsTint.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Text("$number", color = if (lit) Ink else MealsTint, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text,
                    color = TextPrimary,
                    style = if (large) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                )
                if (times.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        times.forEach { time ->
                            PickChip(
                                time.label,
                                onClick = { onTimer(time) },
                                icon = MealsRes.drawable.ic_timer,
                                modifier = Modifier.semantics { contentDescription = "Start a ${time.label} timer" },
                            )
                        }
                    }
                }
            }
        }
    }
}

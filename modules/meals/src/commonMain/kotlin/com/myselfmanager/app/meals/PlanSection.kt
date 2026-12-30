package com.myselfmanager.app.meals

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.meals.resources.Res as MealsRes
import com.myselfmanager.app.meals.resources.ic_cart
import com.myselfmanager.app.platform.isoDateOrNull
import com.myselfmanager.app.platform.plusDays
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_add
import com.myselfmanager.app.resources.ic_arrow_back
import com.myselfmanager.app.resources.ic_delete
import com.myselfmanager.app.resources.ic_event
import com.myselfmanager.app.resources.ic_more
import com.myselfmanager.app.ui.monthTitle
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.AppMenu
import com.myselfmanager.app.ui.theme.AppMenuItem
import com.myselfmanager.app.ui.theme.CheckCircle
import com.myselfmanager.app.ui.theme.DismissDialog
import com.myselfmanager.app.ui.theme.FoldRow
import com.myselfmanager.app.ui.theme.Hairline
import com.myselfmanager.app.ui.theme.PickChip
import com.myselfmanager.app.ui.theme.Surface as CardColor
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
import com.myselfmanager.app.ui.theme.TextTertiary
import com.myselfmanager.app.ui.weekdayName
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource

/**
 * The week: today first, then the days to come; the ones gone by are folded under them. A day with
 * meals is a card, each meal ticked once cooked; one without is a line. A day's + plans a recipe or
 * just a few words; the week's recipes go to Groceries at once.
 */
@Composable
internal fun PlanSection(state: MealsUi, on: MealsActions) {
    var moving by remember { mutableStateOf<PlannedMeal?>(null) }
    var showEarlier by rememberSaveable { mutableStateOf(false) }
    // Only this week has days gone by to fold: another week shows whole.
    val (earlier, days) = (0 until 7).map { state.week.plusDays(it) }
        .partition { state.week == weekStart(state.today) && it < state.today }
    val toShop = (earlier + days).any { day -> state.file.mealsOn(day).any { !it.done && state.file.recipe(it.recipeId) != null } }
    LazyColumn(
        Modifier.fillMaxSize().testTag("plan"),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { WeekHeader(state, on) }
        items(days, key = { it.toString() }) { day -> DayCard(day, state, on, onMove = { moving = it }) }
        if (earlier.isNotEmpty()) {
            item(key = "earlier") {
                val meals = earlier.sumOf { state.file.mealsOn(it).size }
                val count = when (meals) {
                    0 -> ""
                    1 -> " · 1 meal"
                    else -> " · $meals meals"
                }
                FoldRow("Earlier this week$count", showEarlier, onToggle = { showEarlier = !showEarlier }, Modifier.padding(horizontal = 16.dp), tag = "earlier-days")
            }
            if (showEarlier) items(earlier, key = { it.toString() }) { day -> DayCard(day, state, on, onMove = { moving = it }) }
        }
        if (toShop) item {
            Surface(
                onClick = on::groceriesForWeek,
                shape = RoundedCornerShape(24.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, Accent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("week-groceries"),
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Icon(painterResource(MealsRes.drawable.ic_cart), contentDescription = null, tint = Accent, modifier = Modifier.size(20.dp))
                    Text("The week's ingredients to Groceries", color = TextPrimary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 10.dp))
                }
            }
        }
    }
    moving?.let { meal -> MoveDialog(meal, state, onDismiss = { moving = null }, onMove = { day -> moving = null; on.moveMeal(meal.id, day) }) }
}

@Composable
private fun WeekHeader(state: MealsUi, on: MealsActions) {
    val end = state.week.plusDays(6)
    val thisWeek = state.week == weekStart(state.today)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { on.week(-1) }, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(Res.drawable.ic_arrow_back), contentDescription = "Week before", tint = TextPrimary)
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(weekText(state.week, end), color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            Text(
                when {
                    thisWeek -> "This week"
                    state.week == weekStart(state.today).plusDays(7) -> "Next week"
                    state.week == weekStart(state.today).plusDays(-7) -> "Last week"
                    else -> monthTitle(state.week)
                },
                color = TextTertiary,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        IconButton(onClick = { on.week(1) }, modifier = Modifier.size(48.dp)) {
            Icon(
                painterResource(Res.drawable.ic_arrow_back),
                contentDescription = "Week after",
                tint = TextPrimary,
                modifier = Modifier.rotate(180f),
            )
        }
    }
    if (!thisWeek) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = on::thisWeek) { Text("Back to this week") }
        }
    }
}

private val SHORT_MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** "1–7 Dec", "29 Dec – 4 Jan". */
internal fun weekText(start: LocalDate, end: LocalDate): String =
    if (start.month == end.month) {
        "${start.day}–${end.day} ${SHORT_MONTHS[end.month.ordinal]}"
    } else {
        "${start.day} ${SHORT_MONTHS[start.month.ordinal]} – ${end.day} ${SHORT_MONTHS[end.month.ordinal]}"
    }

/** "Mon 8": a day in a few letters. */
internal fun shortDay(day: LocalDate): String = "${weekdayName(day).take(3)} ${day.day}"

/** A day of the plan: a card with its meals, or only its name and + with none. Today is always a card, and lit. */
@Composable
private fun DayCard(day: LocalDate, state: MealsUi, on: MealsActions, onMove: (PlannedMeal) -> Unit) {
    val meals = state.file.mealsOn(day)
    val today = day == state.today
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (today || meals.isNotEmpty()) CardColor else Color.Transparent,
        border = if (today) BorderStroke(1.dp, Accent.copy(alpha = 0.5f)) else null,
        modifier = Modifier.fillMaxWidth().testTag("day-$day"),
    ) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = if (today || meals.isNotEmpty()) 6.dp else 0.dp)) {
            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
                    Text(
                        if (today) "Today" else weekdayName(day),
                        color = if (today) Accent else if (meals.isEmpty()) TextSecondary else TextPrimary,
                        style = if (today) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        (if (today) "  ${weekdayName(day)}" else "") + "  ${day.day} ${SHORT_MONTHS[day.month.ordinal]}",
                        color = TextTertiary,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                IconButton(onClick = { on.planDay(day) }, modifier = Modifier.size(48.dp).testTag("plan-$day")) {
                    Icon(painterResource(Res.drawable.ic_add), contentDescription = "Plan a meal on ${weekdayName(day)}", tint = Accent)
                }
            }
            meals.forEachIndexed { index, meal ->
                if (index > 0) Box(Modifier.fillMaxWidth().padding(start = 52.dp, end = 12.dp).height(1.dp).background(Hairline))
                MealRow(meal, state, on, onMove)
            }
        }
    }
}

@Composable
private fun MealRow(meal: PlannedMeal, state: MealsUi, on: MealsActions, onMove: (PlannedMeal) -> Unit) {
    val recipe = state.file.recipe(meal.recipeId)
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(if (recipe != null) Modifier.clickable(role = Role.Button, onClickLabel = "Open the recipe") { on.open(recipe.id) } else Modifier)
            .heightIn(min = 56.dp)
            .testTag("meal-${meal.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckCircle(done = meal.done, label = if (meal.done) "Not cooked yet" else "Cooked", onToggle = { on.toggleMeal(meal.id) }, size = 22.dp)
        if (recipe != null) {
            RecipePhoto(recipe.image, Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)), iconSize = 18.dp)
        }
        Column(Modifier.weight(1f).padding(start = if (recipe != null) 10.dp else 0.dp)) {
            Text(
                MealSlot.of(meal.slot).label + if (meal.scale != 1.0) " · ${formatQuantity(meal.scale)}×" else "",
                color = TextTertiary,
                style = MaterialTheme.typography.labelSmall,
            )
            Text(
                state.file.mealTitle(meal),
                color = if (meal.done) TextTertiary else TextPrimary,
                style = MaterialTheme.typography.bodyMedium,
                textDecoration = if (meal.done) TextDecoration.LineThrough else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                Icon(painterResource(Res.drawable.ic_more), contentDescription = "Meal options", tint = TextSecondary)
            }
            AppMenu(expanded = menu, onDismissRequest = { menu = false }) {
                AppMenuItem("Move to another day", icon = Res.drawable.ic_event, onClick = {
                    menu = false
                    onMove(meal)
                })
                AppMenuItem("Remove", icon = Res.drawable.ic_delete, destructive = true, onClick = {
                    menu = false
                    on.removeMeal(meal.id)
                })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoveDialog(meal: PlannedMeal, state: MealsUi, onDismiss: () -> Unit, onMove: (LocalDate) -> Unit) {
    val from = isoDateOrNull(meal.day) ?: state.today
    DismissDialog(onDismiss = onDismiss, title = "Move to", dismiss = { TextButton(onClick = onDismiss) { Text("Cancel") } }) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            dayChoices(state.today, state.week).filter { it != from }.forEach { day ->
                PickChip(dayChip(day, state.today), onClick = { onMove(day) })
            }
        }
    }
}

/** The days a meal can go on: from the earlier of today and the week shown, two weeks of them. */
internal fun dayChoices(today: LocalDate, week: LocalDate): List<LocalDate> {
    val first = if (week < today) week else today
    return (0 until 14).map { first.plusDays(it) }
}

/** "Today", "Tomorrow", "Mon 8". */
internal fun dayChip(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "Today"
    today.plusDays(1) -> "Tomorrow"
    else -> shortDay(day)
}

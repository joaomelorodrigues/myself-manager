package com.myself.app.nutri

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.PlatformBackHandler
import com.myself.app.platform.appContext
import com.myself.app.platform.formatFixed
import com.myself.app.platform.hhmm
import com.myself.app.platform.localTimeNow
import com.myself.app.platform.readBundledBytes
import com.myself.app.resources.Res
import com.myself.app.resources.ic_check
import com.myself.app.resources.ic_nutri
import com.myself.app.ui.theme.AppCard
import com.myself.app.ui.theme.AccentCard
import com.myself.app.ui.theme.EmptyState
import com.myself.app.ui.theme.Ink
import com.myself.app.ui.theme.Lilac
import com.myself.app.ui.theme.Lime
import com.myself.app.ui.theme.LoadingCard
import com.myself.app.ui.theme.SectionLabel
import com.myself.app.ui.theme.SegmentedTabs
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.FoodEnd
import com.myself.app.ui.theme.FoodStart
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.SurfaceHigh
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.painterResource
import kotlin.math.roundToInt

/** The [NutriViewModel] of the current screen, built with the application context. */
@Composable
fun nutriViewModel(): NutriViewModel {
    val app = LocalPlatformContext.current.appContext
    return viewModel { NutriViewModel(app) }
}

/** Nutrition's page. [onExit] leaves it (its X), when it has a way out; [onSettings] opens its settings (the gear). */
@Composable
fun NutriTab(model: NutriViewModel = nutriViewModel(), onExit: (() -> Unit)? = null, onSettings: (() -> Unit)? = null) {
    val state by model.ui.collectAsStateWithLifecycle()
    PlatformBackHandler(enabled = state.recipeId != null || state.section != "plan") {
        if (state.recipeId != null) model.closeRecipe() else model.section("plan")
    }
    NutriScreen(
        state = state,
        onSection = model::section,
        onDay = model::selectDay,
        onOpen = model::openRecipe,
        onClose = model::closeRecipe,
        onServings = model::setServings,
        onSearch = model::search,
        onTag = model::tag,
        onEaten = model::toggleEaten,
        onShop = model::toggleShop,
        onCheck = model::toggleCheck,
        onMode = model::setMode,
        onEditWindow = model::editWindow,
        onShiftWindow = model::nudgeWindow,
        onExit = onExit,
        onSettings = onSettings,
    )
}

private val SECTIONS = listOf("plan" to "Plan", "recipes" to "Recipes", "shopping" to "Shopping", "tips" to "Tips")

@Composable
fun NutriScreen(
    state: NutriUi,
    onSection: (String) -> Unit,
    onDay: (String) -> Unit,
    onOpen: (String, Double) -> Unit,
    onClose: () -> Unit,
    onServings: (Double) -> Unit,
    onSearch: (String) -> Unit,
    onTag: (String?) -> Unit,
    onEaten: (String) -> Unit,
    onShop: (String) -> Unit,
    onCheck: (String) -> Unit,
    onMode: (String) -> Unit = {},
    onEditWindow: (Boolean) -> Unit = {},
    onShiftWindow: (Int) -> Unit = {},
    /** Leaves Nutrition (the X beside its title); none when null. */
    onExit: (() -> Unit)? = null,
    /** Opens Nutrition's settings (the gear beside its title); none when null. */
    onSettings: (() -> Unit)? = null,
) {
    val plan = state.plan
    Column(
        Modifier.fillMaxSize().background(Color.Transparent).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.recipeId != null && plan != null) {
            val recipe = plan.recipe(state.recipeId)
            if (recipe != null) {
                RecipeDetail(recipe, state.servings, state.checks, onClose, onServings, onCheck)
                return@Column
            }
        }
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Nutrition", style = MaterialTheme.typography.headlineMedium, color = TextPrimary, modifier = Modifier.weight(1f))
            if (onSettings != null) com.myself.app.ui.theme.SettingsButton(onClick = onSettings, contentDescription = "Nutrition settings")
            if (onExit != null) CloseButton(onClick = onExit)
        }
        SegmentedTabs(
            items = SECTIONS.map { it.second },
            selected = SECTIONS.indexOfFirst { it.first == state.section }.coerceAtLeast(0),
            onSelect = { onSection(SECTIONS[it].first) },
        )
        if (plan == null) {
            if (state.loading) {
                LoadingCard()
                LoadingCard()
            } else {
                EmptyState("Plan unavailable", "Couldn't read the nutrition plan. Try again later.", icon = Res.drawable.ic_nutri)
            }
            return@Column
        }
        when (state.section) {
            "recipes" -> RecipeGrid(plan, state.query, state.tag, onSearch, onTag) { onOpen(it, 1.0) }
            "shopping" -> Shopping(plan, state.shop, onShop)
            "tips" -> Tips(plan)
            else -> DayPlan(plan, state, onDay, onOpen, onEaten, onMode, onEditWindow, onShiftWindow)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun DayPlan(
    plan: NutriPlan,
    state: NutriUi,
    onDay: (String) -> Unit,
    onOpen: (String, Double) -> Unit,
    onEaten: (String) -> Unit,
    onMode: (String) -> Unit,
    onEditWindow: (Boolean) -> Unit,
    onShiftWindow: (Int) -> Unit,
) {
    val choice = DayChoice(state.mode, state.windowStart, state.windowEnd)
    val fastMode = plan.fasting.mode(state.mode)
    val targetType = if (state.mode == FREE_MODE) plan.day(state.day)?.targetType else fastMode?.mealSchedules?.firstOrNull { it.day == state.day }?.targetType
    val target = if (targetType == "trainingDay") plan.targets.trainingDay else plan.targets.restDay
    val totals = dayTotalsFor(plan, state.selectedDate, choice)
    val today = state.isToday
    val eatenKcal = state.food?.kcal?.toDouble()
    val showEaten = today && eatenKcal != null
    val items = agenda(plan, state.selectedDate, choice)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        plan.weekPlan.forEach { item ->
            val on = item.day == state.day
            val gym = item.day in state.gymDays
            Column(
                Modifier
                    .size(width = 46.dp, height = 60.dp)
                    .clip(RoundedCornerShape(23.dp))
                    .background(if (on) Lime else com.myself.app.ui.theme.Surface)
                    .clickable { onDay(item.day) }
                    .semantics { contentDescription = dayCodeLabel(item.day) + if (gym) ", workout day" else "" },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(dayCodeLabel(item.day), color = if (on) Ink else TextPrimary, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                Box(Modifier.size(6.dp).clip(CircleShape).background(if (gym) (if (on) Ink else Lilac) else Color.Transparent))
            }
        }
    }
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val consumed = if (showEaten) eatenKcal!! else totals.kcal
            val progress = if (target.kcal <= 0) 0f else (consumed / target.kcal).toFloat().coerceIn(0f, 1f)
            Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val stroke = androidx.compose.ui.graphics.drawscope.Stroke(8.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    drawArc(Color.White.copy(alpha = 0.08f), 0f, 360f, false, style = stroke)
                    drawArc(Brush.sweepGradient(listOf(FoodStart, FoodEnd, FoodStart)), -90f, 360f * progress, false, style = stroke)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${consumed.roundToInt()}", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                    Text("kcal", color = Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    (if (targetType == "trainingDay") "Workout day" else "Rest day") + " · target ${target.kcal} kcal",
                    color = FoodEnd,
                    style = MaterialTheme.typography.labelLarge,
                )
                // What the ring counts: today what was eaten; otherwise the plan, which needs no label.
                if (showEaten) Text("Eaten today", color = Muted, style = MaterialTheme.typography.bodySmall)
                MacroBar("Protein", totals.protein_g, target.protein_g.toDouble())
            }
        }
    }
    // One card for the eating window. The mode (off, 14:10, 16:8) and the times live behind "Adjust".
    val window = fastMode?.let { windowOf(it, choice) }
    AccentCard(color = Lilac, onClick = { onEditWindow(!state.editingWindow) }, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (window != null) "Eating window · ${fastMode?.id}" else "Fasting",
                    style = MaterialTheme.typography.labelLarge,
                    color = Ink.copy(alpha = 0.72f),
                )
                Text(
                    if (window != null) "${fmt(window.first)}–${fmt(window.second)}" else "Off",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Ink,
                )
            }
            Text(if (state.editingWindow) "Done" else "Adjust", style = MaterialTheme.typography.labelLarge, color = Ink)
        }
        // Only today says where the window is; the meal times are in the list below.
        if (window != null && today) {
            Text(fastingLabel(state.now, window.first, window.second), style = MaterialTheme.typography.bodyMedium, color = Ink)
        }
        if (state.editingWindow) {
            SegmentedTabs(
                items = listOf("Off", "14:10", "16:8"),
                selected = listOf(FREE_MODE, "14:10", "16:8").indexOf(state.mode).coerceAtLeast(0),
                onSelect = { onMode(listOf(FREE_MODE, "14:10", "16:8")[it]) },
                accent = Ink,
                track = Ink.copy(alpha = 0.08f),
                selectedText = Lilac,
                text = Ink,
            )
            if (fastMode != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(-15 to "−15 min", 15 to "+15 min").forEach { (delta, label) ->
                        androidx.compose.material3.Surface(
                            onClick = { onShiftWindow(delta) },
                            shape = RoundedCornerShape(50),
                            color = Ink,
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) { Text(label, color = Lilac, style = MaterialTheme.typography.labelLarge) }
                        }
                    }
                }
            }
        }
    }
    SectionLabel(if (today) "Today's meals" else "Meals")
    if (items.isEmpty()) {
        EmptyState("No meals", "This day has no meals in the plan.")
    }
    items.forEach { item ->
        val recipe = plan.recipe(item.recipeId)
        val macros = recipe?.let { scaled(it, item.servings) }
        val done = item.key in state.eaten
        AppCard(onClick = { onOpen(item.recipeId, item.servings) }, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RecipePhoto(recipe?.imageFile, recipe?.name.orEmpty(), Modifier.size(72.dp).clip(RoundedCornerShape(18.dp)))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "${fmt(item.time)} · ${item.title.ifBlank { item.slot }}",
                        color = FoodEnd,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                    Text(item.recipeName, color = if (done) Muted else TextPrimary, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${macros?.kcal?.roundToInt() ?: "—"} kcal · ${macros?.protein_g?.roundToInt() ?: "—"} g protein",
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { onEaten(item.key) }
                        .semantics { contentDescription = if (done) "Eaten: ${item.recipeName}" else "Mark eaten: ${item.recipeName}" },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (done) Lime else Color.Transparent)
                            .border(2.dp, if (done) Lime else TextTertiary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (done) Icon(painterResource(Res.drawable.ic_check), contentDescription = null, tint = Ink, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

private fun fmt(time: LocalTime): String = time.hhmm()

@Composable
private fun MacroBar(label: String, value: Double, target: Double) {
    val fraction = if (target <= 0) 0f else (value / target).toFloat().coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextTertiary, style = MaterialTheme.typography.labelMedium)
            Text("${value.roundToInt()} / ${target.roundToInt()} g", color = TextPrimary, style = MaterialTheme.typography.labelMedium)
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)).background(SurfaceHigh)) {
            Box(Modifier.fillMaxWidth(fraction).height(8.dp).background(Brush.horizontalGradient(listOf(FoodStart, FoodEnd))))
        }
    }
}

@Composable
private fun RecipeGrid(
    plan: NutriPlan,
    query: String,
    tag: String?,
    onSearch: (String) -> Unit,
    onTag: (String?) -> Unit,
    onOpen: (String) -> Unit,
) {
    // Tag as the plan document writes it (matched in the recipes' tags) to the label shown.
    val tags = listOf("<15min" to "<15min", "batch" to "batch", "forno" to "oven", "bowl" to "bowl")
    OutlinedTextField(
        query,
        onSearch,
        label = { Text("Search recipes") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(24.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        trailingIcon = if (query.isNotEmpty()) {
            { CloseButton(onClick = { onSearch("") }) }
        } else {
            null
        },
    )
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = tag == null, onClick = { onTag(null) }, label = { Text("All") })
        tags.forEach { (item, label) -> FilterChip(selected = tag == item, onClick = { onTag(item) }, label = { Text(label) }) }
    }
    val shown = plan.recipes.filter { recipe ->
        (tag == null || recipe.tags.any { it.equals(tag, true) || it.contains(tag, true) }) &&
            (query.isBlank() || recipe.name.contains(query, true))
    }
    if (shown.isEmpty()) {
        EmptyState("Nothing found", "Try another word or remove the filter.", action = "Clear", onAction = { onSearch(""); onTag(null) })
    }
    shown.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { recipe ->
                AppCard(onClick = { onOpen(recipe.id) }, accent = FoodStart, modifier = Modifier.weight(1f)) {
                    RecipePhoto(recipe.imageFile, recipe.name, Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(18.dp)))
                    Text(recipe.name, color = TextPrimary, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.height(40.dp))
                    Text("${recipe.perServing.kcal.roundToInt()} kcal · ${recipe.perServing.protein_g.roundToInt()} g P", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Shopping(plan: NutriPlan, checked: Set<String>, onShop: (String) -> Unit) {
    val keys = plan.shoppingList.flatMap { section -> section.items.map { "${section.section}|${it.item}" } }
    val got = keys.count { it in checked }
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text("$got of ${keys.size} in the basket", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)).background(SurfaceHigh)) {
            Box(
                Modifier
                    .fillMaxWidth(if (keys.isEmpty()) 0f else got / keys.size.toFloat())
                    .height(8.dp)
                    .background(Brush.horizontalGradient(listOf(Lime, Lilac))),
            )
        }
    }
    plan.shoppingList.forEach { section ->
        SectionLabel(section.section)
        AppCard(accent = FoodStart, modifier = Modifier.fillMaxWidth()) {
            section.items.forEach { item ->
                val key = "${section.section}|${item.item}"
                Row(Modifier.fillMaxWidth().clickable { onShop(key) }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = key in checked, onCheckedChange = { onShop(key) })
                    Text(
                        item.item,
                        color = if (key in checked) Muted else TextPrimary,
                        modifier = Modifier.weight(1f),
                        textDecoration = if (key in checked) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                    )
                    Text(qtyText(item.qty, item.unit), color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun Tips(plan: NutriPlan) {
    Text(plan.disclaimer, color = FoodEnd, style = MaterialTheme.typography.bodyMedium)
    if (plan.fasting.guidance.isNotEmpty()) {
        Text("Intermittent fasting", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        Text(
            "With the same calories and protein, fasting is no better for building muscle. It only sets when you eat.",
            color = TextPrimary,
            style = MaterialTheme.typography.bodyMedium,
        )
        plan.fasting.guidance.forEach { line ->
            Text("· $line", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        plan.fasting.caveats.forEach { item ->
            AppCard(accent = FoodStart, modifier = Modifier.fillMaxWidth()) {
                Text(item.title, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                Text(item.text, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    Text("Principles", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
    plan.principles.forEach { item ->
        AppCard(accent = FoodStart, modifier = Modifier.fillMaxWidth()) {
            Text(item.title, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
            Text(item.text, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
    Text("Supplements", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
    plan.supplements.forEach { item ->
        AppCard(accent = FoodStart, modifier = Modifier.fillMaxWidth()) {
            Text(item.name, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
            Text("${item.dose} · ${item.`when`}", color = FoodEnd, style = MaterialTheme.typography.labelMedium)
            Text(item.why, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
    Text("Sunday prep · ${plan.batchCookSunday.durationMin} min", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
    plan.batchCookSunday.steps.forEach { step ->
        Text("${step.order}. ${step.task}", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
    }
    plan.batchCookSunday.midweek.forEach { task ->
        Text("${task.day}: ${task.task}", color = Muted, style = MaterialTheme.typography.bodySmall)
    }
    Text("Sources", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
    plan.sources.forEach { source ->
        Text(source.citation, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
    if (plan.imageLicenseNote.isNotBlank()) Text(plan.imageLicenseNote, color = TextTertiary, style = MaterialTheme.typography.labelSmall)
}

@Composable
private fun RecipeDetail(
    recipe: NutriRecipe,
    servings: Double,
    checks: Set<String>,
    onClose: () -> Unit,
    onServings: (Double) -> Unit,
    onCheck: (String) -> Unit,
) {
    val macros = scaled(recipe, servings)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(recipe.name, color = TextPrimary, style = MaterialTheme.typography.titleLarge, maxLines = 2, modifier = Modifier.weight(1f))
        CloseButton(onClick = onClose)
    }
    Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(28.dp))) {
        RecipePhoto(recipe.imageFile, recipe.name, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE60B0F17)))))
        Text(
            recipe.imageCredit,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
        )
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            "${macros.kcal.roundToInt()}" to "kcal",
            "${macros.protein_g.roundToInt()} g" to "protein",
            "${macros.carbs_g.roundToInt()} g" to "carbs",
            "${macros.fat_g.roundToInt()} g" to "fat",
        ).forEachIndexed { index, (value, label) ->
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (index == 0) FoodStart else com.myself.app.ui.theme.Surface)
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(value, color = if (index == 0) Ink else TextPrimary, style = MaterialTheme.typography.titleSmall)
                Text(label, color = if (index == 0) Ink.copy(alpha = 0.72f) else Muted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(com.myself.app.ui.theme.Surface).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Servings", color = TextPrimary, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        IconButton(onClick = { onServings(servings - 0.25) }, modifier = Modifier.size(48.dp)) {
            Text("−", color = TextPrimary, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { contentDescription = "Fewer servings" })
        }
        Text(
            if (servings % 1.0 == 0.0) servings.toInt().toString() else formatFixed(servings, 2),
            color = TextPrimary,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.width(44.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        IconButton(onClick = { onServings(servings + 0.25) }, modifier = Modifier.size(48.dp)) {
            Text("+", color = TextPrimary, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { contentDescription = "More servings" })
        }
    }
    SectionLabel("Ingredients")
    recipe.ingredients.forEach { ingredient ->
        val key = "${recipe.id}|${ingredient.item}"
        val amount = ingredient.qty?.let { it * servings }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = key in checks, onCheckedChange = { onCheck(key) })
            Text("${ingredient.item} · ${qtyText(amount, ingredient.unit)}", color = TextPrimary)
        }
    }
    SectionLabel("Steps")
    recipe.steps.forEachIndexed { index, step ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(FoodStart.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Text("${index + 1}", color = FoodEnd, style = MaterialTheme.typography.labelMedium)
            }
            Text(step, color = TextPrimary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
    }
    if (recipe.mealPrepTip.isNotBlank()) {
        AppCard(accent = FoodStart, modifier = Modifier.fillMaxWidth()) {
            Text("Meal prep", color = FoodEnd, style = MaterialTheme.typography.labelLarge)
            Text(recipe.mealPrepTip, color = TextPrimary)
        }
    }
}

/** Recipe photo bundled under `composeResources/files/nutri/img/`; a plain tile while it loads or when it is missing. */
@OptIn(ExperimentalResourceApi::class)
@Composable
fun RecipePhoto(file: String?, name: String, modifier: Modifier = Modifier) {
    val path = file?.substringAfterLast("/").orEmpty()
    // Keyed on the path so a new recipe never shows the previous photo while its own loads.
    var bitmap by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path) {
        if (path.isBlank()) return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) {
            runCatching { readBundledBytes("files/nutri/img/$path").decodeToImageBitmap() }.getOrNull()
        }
    }
    Box(modifier.background(SurfaceHigh)) {
        bitmap?.let { image ->
            Image(image, contentDescription = name, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
fun rememberNextMeal(): TimedMeal? {
    val context = LocalPlatformContext.current
    return remember {
        runCatching {
            val plan = loadNutriPlan(context)
            nextMeal(plan, com.myself.app.export.LisbonTime.today(), localTimeNow())
        }.getOrNull()
    }
}

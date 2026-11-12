package com.myself.app.nutri

import android.graphics.BitmapFactory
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myself.app.R
import com.myself.app.ui.theme.AppCard
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.FoodEnd
import com.myself.app.ui.theme.FoodStart
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.SurfaceHigh
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextTertiary
import kotlin.math.roundToInt

@Composable
fun NutriTab() {
    val model: NutriViewModel = viewModel()
    val state by model.ui.collectAsStateWithLifecycle()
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
    )
}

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
) {
    val plan = state.plan
    Column(
        Modifier.fillMaxSize().background(Color.Transparent).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.recipeId != null && plan != null) {
            val recipe = plan.recipe(state.recipeId)
            if (recipe != null) {
                RecipeDetail(recipe, state.servings, state.checks, onClose, onServings, onCheck)
                return@Column
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (state.section) {
                    "receitas" -> "Receitas"
                    "compras" -> "Compras"
                    "dicas" -> "Dicas"
                    else -> "Nutrição"
                },
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
                modifier = Modifier.weight(1f),
            )
            var menu by remember { mutableStateOf(false) }
            Box {
                TextButton(onClick = { menu = true }) { Text("Mais") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    listOf("plano" to "Plano", "receitas" to "Receitas", "compras" to "Compras", "dicas" to "Dicas").forEach { (id, label) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; onSection(id) })
                    }
                }
            }
        }
        if (plan == null) {
            Text(if (state.loading) "A abrir o plano…" else "Não consegui ler o plano.", color = Muted)
            return@Column
        }
        when (state.section) {
            "receitas" -> RecipeGrid(plan, state.query, state.tag, onSearch, onTag) { onOpen(it, 1.0) }
            "compras" -> Shopping(plan, state.shop, onShop)
            "dicas" -> Tips(plan)
            else -> DayPlan(plan, state, onDay, onOpen, onEaten, onMode, onEditWindow, onShiftWindow)
        }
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
    val targetType = if (state.mode == "livre") plan.day(state.day)?.targetType else fastMode?.mealSchedules?.firstOrNull { it.day == state.day }?.targetType
    val target = if (targetType == "trainingDay") plan.targets.trainingDay else plan.targets.restDay
    val totals = dayTotalsFor(plan, state.selectedDate, choice)
    val eatenKcal = state.food?.kcal?.toDouble()
    val showEaten = state.selectedDate == com.myself.app.export.LisbonTime.today() && eatenKcal != null
    val items = agenda(plan, state.selectedDate, choice)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        plan.weekPlan.forEach { item ->
            val on = item.day == state.day
            FilterChip(
                selected = on,
                onClick = { onDay(item.day) },
                label = { Text(item.day) },
                leadingIcon = if (item.day in state.gymDays) {
                    { Icon(painterResource(R.drawable.ic_fitness), contentDescription = "Treino", modifier = Modifier.size(14.dp)) }
                } else {
                    null
                },
            )
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("livre" to "Livre", "14:10" to "14:10", "16:8" to "16:8").forEach { (id, label) ->
            FilterChip(selected = state.mode == id, onClick = { onMode(id) }, label = { Text(label) })
        }
    }
    if (fastMode != null) {
        val window = windowOf(fastMode, choice)
        val next = items.firstOrNull { !it.time.isBefore(state.now) }
        AppCard(onClick = { onEditWindow(true) }, accent = FoodStart, modifier = Modifier.fillMaxWidth()) {
            Text("${fmt(window.first)}–${fmt(window.second)}", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
            Text(fastingLabel(state.now, window.first, window.second), color = FoodEnd, style = MaterialTheme.typography.bodyMedium)
            Text(
                if (next != null) "Próxima refeição às ${fmt(next.time)}" else "Sem mais refeições nesta janela",
                color = Muted,
            )
        }
    }
    if (state.editingWindow && fastMode != null) {
        AppCard(accent = FoodStart, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(end = 48.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Janela deste dia", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                    Text("Mantém ${fastMode.eatHours} h. O fim acompanha o início.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = false, onClick = { onShiftWindow(-15) }, label = { Text("−15 min") })
                        FilterChip(selected = false, onClick = { onShiftWindow(15) }, label = { Text("+15 min") })
                    }
                }
                CloseButton(onClick = { onEditWindow(false) }, modifier = Modifier.align(Alignment.TopEnd))
            }
        }
    }
    AppCard(accent = FoodStart, modifier = Modifier.fillMaxWidth()) {
        Text(if (targetType == "trainingDay") "Dia de treino" else "Dia de descanso", color = FoodEnd, style = MaterialTheme.typography.labelLarge)
        Text("${target.kcal} kcal", color = TextPrimary, style = MaterialTheme.typography.headlineSmall)
        Text(
            if (showEaten) "Comido ${state.food?.kcal} kcal" else "${totals.kcal.roundToInt()} kcal",
            color = Muted,
        )
    }
    items.forEach { item ->
        val recipe = plan.recipe(item.recipeId)
        val macros = recipe?.let { scaled(it, item.servings) }
        val done = item.key in state.eaten
        AppCard(onClick = { onOpen(item.recipeId, item.servings) }, accent = FoodStart, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RecipePhoto(recipe?.imageFile, recipe?.name.orEmpty(), Modifier.size(84.dp).clip(RoundedCornerShape(16.dp)))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(item.recipeName, color = TextPrimary, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${fmt(item.time)} · ${macros?.kcal?.roundToInt() ?: "—"} kcal",
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Checkbox(checked = done, onCheckedChange = { onEaten(item.key) })
            }
        }
    }
}

private fun fmt(time: java.time.LocalTime): String = "%02d:%02d".format(time.hour, time.minute)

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
    val tags = listOf("<15min", "batch", "forno", "bowl")
    OutlinedTextField(query, onSearch, label = { Text("Procurar") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = tag == null, onClick = { onTag(null) }, label = { Text("Tudo") })
        tags.forEach { item -> FilterChip(selected = tag == item, onClick = { onTag(item) }, label = { Text(item) }) }
    }
    val shown = plan.recipes.filter { recipe ->
        (tag == null || recipe.tags.any { it.equals(tag, true) || it.contains(tag, true) }) &&
            (query.isBlank() || recipe.name.contains(query, true))
    }
    shown.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { recipe ->
                AppCard(onClick = { onOpen(recipe.id) }, accent = FoodStart, modifier = Modifier.weight(1f)) {
                    RecipePhoto(recipe.imageFile, recipe.name, Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(16.dp)))
                    Text(recipe.name, color = TextPrimary, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${recipe.perServing.kcal.roundToInt()} kcal", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Shopping(plan: NutriPlan, checked: Set<String>, onShop: (String) -> Unit) {
    if (plan.shoppingNote.isNotBlank()) Text(plan.shoppingNote, color = Muted, style = MaterialTheme.typography.bodySmall)
    plan.shoppingList.forEach { section ->
        Text(section.section, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        AppCard(accent = FoodStart, modifier = Modifier.fillMaxWidth()) {
            section.items.forEach { item ->
                val key = "${section.section}|${item.item}"
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = key in checked, onCheckedChange = { onShop(key) })
                    Text(item.item, color = TextPrimary, modifier = Modifier.weight(1f))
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
        Text("Jejum intermitente", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        Text(
            "Com as mesmas calorias e a mesma proteína, o jejum não é superior para ganhar músculo. Serve para escolher o horário.",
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
    Text("Princípios", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
    plan.principles.forEach { item ->
        AppCard(accent = FoodStart, modifier = Modifier.fillMaxWidth()) {
            Text(item.title, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
            Text(item.text, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
    Text("Suplementos", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
    plan.supplements.forEach { item ->
        AppCard(accent = FoodStart, modifier = Modifier.fillMaxWidth()) {
            Text(item.name, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
            Text("${item.dose} · ${item.`when`}", color = FoodEnd, style = MaterialTheme.typography.labelMedium)
            Text(item.why, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
    Text("Domingo de preparação · ${plan.batchCookSunday.durationMin} min", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
    plan.batchCookSunday.steps.forEach { step ->
        Text("${step.order}. ${step.task}", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
    }
    plan.batchCookSunday.midweek.forEach { task ->
        Text("${task.day}: ${task.task}", color = Muted, style = MaterialTheme.typography.bodySmall)
    }
    Text("Fontes", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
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
    Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(24.dp))) {
        RecipePhoto(recipe.imageFile, recipe.name, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE60B0F17)))))
        Text(
            recipe.imageCredit,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
        )
    }
    Text("${macros.kcal.roundToInt()} kcal", color = TextPrimary, style = MaterialTheme.typography.headlineSmall)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("P ${macros.protein_g.roundToInt()} g", "H ${macros.carbs_g.roundToInt()} g", "G ${macros.fat_g.roundToInt()} g", "F ${macros.fiber_g.roundToInt()} g").forEach { chip ->
            Text(
                chip,
                color = FoodEnd,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(FoodStart.copy(alpha = 0.15f)).padding(horizontal = 10.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Doses", color = TextPrimary)
        IconButton(onClick = { onServings(servings - 0.25) }) { Text("−", color = TextPrimary) }
        Text(if (servings % 1.0 == 0.0) servings.toInt().toString() else "%.2f".format(servings).replace('.', ','), color = TextPrimary)
        IconButton(onClick = { onServings(servings + 0.25) }) { Text("+", color = TextPrimary) }
    }
    Text("Ingredientes", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
    recipe.ingredients.forEach { ingredient ->
        val key = "${recipe.id}|${ingredient.item}"
        val amount = ingredient.qty?.let { it * servings }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = key in checks, onCheckedChange = { onCheck(key) })
            Text("${ingredient.item} · ${qtyText(amount, ingredient.unit)}", color = TextPrimary)
        }
    }
    Text("Passos", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
    recipe.steps.forEachIndexed { index, step ->
        Text("${index + 1}. $step", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
    }
    if (recipe.mealPrepTip.isNotBlank()) {
        AppCard(accent = FoodStart, modifier = Modifier.fillMaxWidth()) {
            Text("Preparação", color = FoodEnd, style = MaterialTheme.typography.labelLarge)
            Text(recipe.mealPrepTip, color = TextPrimary)
        }
    }
}

@Composable
fun RecipePhoto(file: String?, name: String, modifier: Modifier = Modifier) {
    val path = file?.substringAfterLast("/").orEmpty()
    val context = LocalContext.current
    val bitmap = remember(path) {
        if (path.isBlank()) null
        else runCatching { context.assets.open("nutri/img/$path").use { BitmapFactory.decodeStream(it) } }.getOrNull()
    }
    Box(modifier.background(SurfaceHigh)) {
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), contentDescription = name, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
fun rememberNextMeal(): TimedMeal? {
    val context = LocalContext.current
    return remember {
        runCatching {
            val plan = loadNutriPlan(context)
            nextMeal(plan, com.myself.app.export.LisbonTime.today(), java.time.LocalTime.now())
        }.getOrNull()
    }
}

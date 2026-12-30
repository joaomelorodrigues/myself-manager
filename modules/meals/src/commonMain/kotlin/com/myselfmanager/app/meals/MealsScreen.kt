package com.myselfmanager.app.meals

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myselfmanager.app.meals.resources.Res as MealsRes
import com.myselfmanager.app.meals.resources.ic_heart
import com.myselfmanager.app.meals.resources.ic_link
import com.myselfmanager.app.meals.resources.ic_meals
import com.myselfmanager.app.meals.resources.ic_star
import com.myselfmanager.app.meals.resources.ic_timer
import com.myselfmanager.app.platform.PlatformBackHandler
import com.myselfmanager.app.platform.currentTimeMillis
import com.myselfmanager.app.server.JoinCodeDialog
import com.myselfmanager.app.server.SharePage
import com.myselfmanager.app.server.SharedBadge
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_check
import com.myselfmanager.app.resources.ic_close
import com.myselfmanager.app.resources.ic_group
import com.myselfmanager.app.resources.ic_more
import com.myselfmanager.app.resources.ic_search
import com.myselfmanager.app.resources.ic_settings
import com.myselfmanager.app.resources.ic_tune
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.AddFab
import com.myselfmanager.app.ui.theme.AppMenu
import com.myselfmanager.app.ui.theme.AppMenuDivider
import com.myselfmanager.app.ui.theme.AppMenuItem
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.DismissDialog
import com.myselfmanager.app.ui.theme.EmptyState
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.ui.theme.PickChip
import com.myselfmanager.app.ui.theme.SegmentedTabs
import com.myselfmanager.app.ui.theme.Surface as CardColor
import com.myselfmanager.app.ui.theme.SurfaceHigh
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
import com.myselfmanager.app.ui.theme.TextTertiary
import com.myselfmanager.app.ui.theme.Toast
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource

/** Meal Planner, as its card opens it. [onClose] goes back Home; [onSettings] opens its settings. */
@Composable
fun MealsTab(model: MealsViewModel, onClose: () -> Unit, onSettings: () -> Unit) {
    val state by model.ui.collectAsStateWithLifecycle()
    val open = state.stack.isNotEmpty() || state.importing != null || state.picking != null || state.planning != null
    PlatformBackHandler(enabled = open) { model.goBack() }
    MealsScreen(state = state, on = model, onClose = onClose, onSettings = onSettings)
}

/**
 * The three tabs (Recipes, Plan, Groceries with what is at home) with a recipe or the editor open above
 * them. One page is drawn at a time; the ones underneath keep their scroll positions.
 */
@Composable
fun MealsScreen(state: MealsUi, on: MealsActions, onClose: (() -> Unit)? = null, onSettings: (() -> Unit)? = null) {
    val pages = rememberSaveableStateHolder()
    val open = listOf(SECTIONS_PAGE) + state.stack.map { it.key }
    var known by remember { mutableStateOf(open) }
    LaunchedEffect(open) {
        (known - open.toSet()).forEach { pages.removeState(it) }
        known = open
    }
    Box(Modifier.fillMaxSize().testTag("meals")) {
        val page = state.page
        pages.SaveableStateProvider(page?.key ?: SECTIONS_PAGE) {
            when (page) {
                is MealsPage.OpenRecipe -> RecipePage(state, state.file.recipe(page.id), on)
                is MealsPage.EditRecipe -> RecipeEditor(page.id?.let { state.file.recipe(it) } ?: state.draft, isNew = page.id == null, on = on)
                MealsPage.Household -> {
                    val household = state.household
                    if (household == null) {
                        NotFound("Not in a household.", on::back)
                    } else {
                        SharePage(
                            MealsModule,
                            household.spaceId,
                            onClose = on::back,
                            onLeft = on::leftHousehold,
                            copyLabel = "Keep a copy of the recipes",
                        )
                    }
                }
                null -> Sections(state, on, onClose, onSettings)
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp, start = 16.dp, end = 16.dp)) {
            TimerBar(state.timers, on)
            Toast(state.note, onDismiss = on::clearNote, autoHideMillis = 3000)
        }
    }
    state.importing?.let { ImportDialog(it, on) }
    state.picking?.let { PicksDialog(it, on) }
    state.planning?.let { PlanDialog(it, state, on) }
}

private const val SECTIONS_PAGE = "sections"

@Composable
private fun Sections(state: MealsUi, on: MealsActions, onClose: (() -> Unit)?, onSettings: (() -> Unit)?) {
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Meal Planner", color = TextPrimary, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            HeaderMenu(state, on, onSettings)
            if (onClose != null) CloseButton(onClick = onClose)
        }
        state.household?.let { household ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = on::openHousehold).padding(vertical = 4.dp).testTag("meals-household"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SharedBadge(household.role)
                Text(
                    household.title.ifBlank { "Household" },
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        SegmentedTabs(
            items = TABS.map { it.label },
            selected = TABS.indexOf(if (state.section == MealsSection.PANTRY) MealsSection.GROCERIES else state.section),
            onSelect = { on.section(TABS[it]) },
            modifier = Modifier.padding(top = 4.dp).testTag("meals-sections"),
        )
        Box(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp)) {
            when (state.section) {
                MealsSection.RECIPES -> RecipesSection(state, on)
                MealsSection.PLAN -> PlanSection(state, on)
                MealsSection.GROCERIES, MealsSection.PANTRY -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GroceryHalves(state, on)
                    if (state.section == MealsSection.GROCERIES) GroceriesSection(state, on) else PantrySection(state, on)
                }
            }
        }
    }
}

private val TABS = MealsSection.entries - MealsSection.PANTRY

/** The two halves of Groceries: what is to buy and what is at home, each with how many. */
@Composable
private fun GroceryHalves(state: MealsUi, on: MealsActions) {
    @Composable
    fun half(label: String, count: Int, section: MealsSection) = PickChip(
        if (count > 0) "$label $count" else label,
        onClick = { on.section(section) },
        active = state.section == section,
        modifier = Modifier.semantics { selected = state.section == section }.testTag("half-${section.name.lowercase()}"),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        half("To buy", state.file.groceries.count { !it.done }, MealsSection.GROCERIES)
        half("At home", state.file.pantry.size, MealsSection.PANTRY)
    }
}

// ---------------------------------------------------------------- Recipes

@Composable
private fun RecipesSection(state: MealsUi, on: MealsActions) {
    Box(Modifier.fillMaxSize()) {
        if (state.file.recipes.isEmpty()) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                EmptyState(
                    "No recipes yet",
                    "Paste the address of any recipe page: its ingredients, steps, times and photo come by themselves. " +
                        "On Android, share a page from the browser to Myself Manager.",
                    icon = MealsRes.drawable.ic_meals,
                    action = "Add recipe",
                    onAction = on::startImport,
                )
            }
            return@Box
        }
        val shown = state.shownRecipes
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize().testTag("recipes-grid"),
            contentPadding = PaddingValues(bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { SearchRow(state, on) }
            item(span = { GridItemSpan(maxLineSpan) }) { FilterRow(state, on) }
            items(shown, key = { it.id }) { recipe -> RecipeCard(recipe, onClick = { on.open(recipe.id) }) }
            if (shown.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        if (state.filter == FAVOURITES && state.query.isBlank()) "No favourites yet: tap the heart on a recipe." else "No recipe matches.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 24.dp, horizontal = 4.dp),
                    )
                }
            }
        }
        if (state.canEdit) {
            AddFab(
                label = "Add recipe",
                onClick = on::startImport,
                modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 16.dp).testTag("add-recipe"),
            )
        }
    }
}

// ---------------------------------------------------------------- The header's menu

/**
 * Sharing Meal Planner with the people one cooks and shops with: made a household's, or joined;
 * in one, who is in it and the person's own recipes brought in. Under it, the settings.
 */
@Composable
private fun HeaderMenu(state: MealsUi, on: MealsActions, onSettings: (() -> Unit)?) {
    var menu by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var joining by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp).testTag("meals-household-menu")) {
            Icon(painterResource(Res.drawable.ic_more), contentDescription = "Meal Planner settings", tint = TextPrimary)
        }
        AppMenu(expanded = menu, onDismissRequest = { menu = false }) {
            val household = state.household
            if (household == null) {
                AppMenuItem(
                    "Share Meal Planner…",
                    icon = Res.drawable.ic_group,
                    detail = "With the people you cook and shop with",
                    onClick = {
                        menu = false
                        naming = true
                    },
                    modifier = Modifier.testTag("meals-share"),
                )
                AppMenuItem(
                    "Join a household",
                    icon = MealsRes.drawable.ic_link,
                    detail = "With the link or code you were sent",
                    onClick = {
                        menu = false
                        joining = true
                    },
                    modifier = Modifier.testTag("meals-join"),
                )
            } else {
                AppMenuItem(
                    household.title.ifBlank { "Household" },
                    icon = Res.drawable.ic_group,
                    detail = "Who's in it, invites, leaving",
                    onClick = {
                        menu = false
                        on.openHousehold()
                    },
                    modifier = Modifier.testTag("meals-household-open"),
                )
                if (state.bringable > 0) {
                    AppMenuItem(
                        "Bring my recipes",
                        icon = MealsRes.drawable.ic_meals,
                        detail = if (state.bringable == 1) "1 of yours isn't in it yet" else "${state.bringable} of yours aren't in it yet",
                        onClick = {
                            menu = false
                            on.bringRecipes()
                        },
                        modifier = Modifier.testTag("meals-bring"),
                    )
                }
            }
            if (onSettings != null) {
                AppMenuDivider()
                AppMenuItem(
                    "Settings",
                    icon = Res.drawable.ic_settings,
                    onClick = {
                        menu = false
                        onSettings()
                    },
                    modifier = Modifier.testTag("meals-settings"),
                )
            }
        }
    }
    if (naming) {
        ShareDialog(
            busy = state.sharing,
            onShare = { name ->
                naming = false
                on.shareHousehold(name)
            },
            onDismiss = { naming = false },
        )
    }
    if (joining) JoinCodeDialog(MealsModule, onDismiss = { joining = false })
}

/** "Share Meal Planner": what the household is called. */
@Composable
private fun ShareDialog(busy: Boolean, onShare: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("Home") }
    DismissDialog(
        onDismiss = onDismiss,
        title = "Share Meal Planner",
        confirm = {
            TextButton(onClick = { onShare(name) }, enabled = !busy, modifier = Modifier.testTag("meals-share-go")) { Text("Share") }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Your recipes, plan, groceries and what's at home become a household's. The people you invite " +
                    "see and change them with you; your own come back if you stop sharing.",
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Household") },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onShare(name) }),
                modifier = Modifier.fillMaxWidth().testTag("meals-share-name"),
            )
        }
    }
}

@Composable
private fun SearchRow(state: MealsUi, on: MealsActions) {
    var menu by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = state.query,
            onValueChange = on::search,
            placeholder = { Text("Recipes or ingredients", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(painterResource(Res.drawable.ic_search), contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp)) },
            trailingIcon = if (state.query.isNotEmpty()) {
                {
                    IconButton(onClick = { on.search("") }) {
                        Icon(painterResource(Res.drawable.ic_close), contentDescription = "Clear", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            } else {
                null
            },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Search),
            modifier = Modifier.weight(1f).testTag("recipe-search"),
        )
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                Icon(painterResource(Res.drawable.ic_tune), contentDescription = "Sort recipes", tint = TextPrimary)
            }
            AppMenu(expanded = menu, onDismissRequest = { menu = false }) {
                RecipeSort.entries.forEach { sort ->
                    AppMenuItem(
                        sort.label,
                        icon = if (state.sort == sort) Res.drawable.ic_check else null,
                        onClick = {
                            menu = false
                            on.sort(sort)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterRow(state: MealsUi, on: MealsActions) {
    val categories = state.file.categories()
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PickChip("All", onClick = { on.filter(null) }, active = state.filter == null)
        if (state.file.recipes.any { it.favourite } || state.filter == FAVOURITES) {
            PickChip("Favourites", onClick = { on.filter(if (state.filter == FAVOURITES) null else FAVOURITES) }, active = state.filter == FAVOURITES, icon = MealsRes.drawable.ic_heart)
        }
        categories.forEach { category ->
            val active = state.filter.equals(category, ignoreCase = true)
            PickChip(category, onClick = { on.filter(if (active) null else category) }, active = active)
        }
    }
}

/** A recipe in the grid: its photo, name, your stars and its time. */
@Composable
private fun RecipeCard(recipe: Recipe, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = CardColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
        modifier = Modifier.fillMaxWidth().testTag("recipe-${recipe.id}"),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f)) {
                RecipePhoto(recipe.image, Modifier.fillMaxSize())
                if (recipe.favourite) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(8.dp).size(28.dp).clip(CircleShape).background(Ink.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(MealsRes.drawable.ic_heart), contentDescription = "Favourite", tint = MealsTint, modifier = Modifier.size(16.dp))
                    }
                }
            }
            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(recipe.name, color = TextPrimary, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val meta = listOfNotNull(minutesText(recipe.minutes), recipe.source.takeIf { it.isNotBlank() })
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    if (recipe.rating > 0) {
                        Icon(painterResource(MealsRes.drawable.ic_star), contentDescription = null, tint = MealsTint, modifier = Modifier.size(14.dp))
                        Text(
                            "${recipe.rating}",
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(start = 2.dp, end = 6.dp),
                        )
                    }
                    Text(meta.joinToString(" · "), color = TextTertiary, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Timers

/** The timers running, each counting down, with its X. */
@Composable
private fun TimerBar(timers: List<CookTimer>, on: MealsActions) {
    if (timers.isEmpty()) return
    var now by remember { mutableLongStateOf(currentTimeMillis()) }
    LaunchedEffect(timers) {
        while (true) {
            now = currentTimeMillis()
            delay(250)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
        timers.forEach { timer ->
            val left = ((timer.endsAt - now + 999) / 1000).coerceAtLeast(0)
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = SurfaceHigh,
                border = BorderStroke(1.dp, Accent.copy(alpha = 0.4f)),
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth().testTag("timer-${timer.id}"),
            ) {
                Row(Modifier.padding(start = 16.dp, end = 4.dp).height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(MealsRes.drawable.ic_timer), contentDescription = null, tint = Accent, modifier = Modifier.size(20.dp))
                    Text(
                        timer.label,
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 10.dp).weight(1f),
                    )
                    Text(countdownText(left), color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { on.stopTimer(timer.id) }, modifier = Modifier.size(48.dp)) {
                        Icon(painterResource(Res.drawable.ic_close), contentDescription = "Stop timer", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

/** A small label over a group of fields or rows. */
@Composable
internal fun Label(text: String, modifier: Modifier = Modifier) {
    Text(text, color = TextTertiary, style = MaterialTheme.typography.labelLarge, modifier = modifier.padding(start = 4.dp))
}

/** A page's own "not found", with a way back. */
@Composable
internal fun NotFound(text: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { CloseButton(onClick = onBack) }
        Spacer(Modifier.weight(1f))
        EmptyState(text, "It may have been deleted.", icon = MealsRes.drawable.ic_meals)
        Spacer(Modifier.weight(1f))
    }
}

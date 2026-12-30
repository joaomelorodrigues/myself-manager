package com.myselfmanager.app.meals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.modules.ModuleController
import com.myselfmanager.app.modules.ModuleData
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.currentTimeMillis
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.plainHttpClient
import com.myselfmanager.app.platform.plusDays
import com.myselfmanager.app.platform.randomUuid
import com.myselfmanager.app.server.ServerException
import com.myselfmanager.app.server.ServerSyncs
import com.myselfmanager.app.server.serverClient
import com.myselfmanager.app.sharelink.NewSpace
import com.myselfmanager.app.sharelink.Role
import com.myselfmanager.app.web.NoConnection
import com.myselfmanager.app.web.NotPublic
import com.myselfmanager.app.web.PublicWebOnly
import com.myselfmanager.app.web.SiteFailed
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** A page above the sections. */
sealed interface MealsPage {
    /** Names the page's saved scroll position. */
    val key: String

    data class OpenRecipe(val id: String) : MealsPage {
        override val key get() = "recipe-$id"
    }

    /** The editor: a recipe being changed, or a new one ([id] null) starting from [MealsUi.draft]. */
    data class EditRecipe(val id: String?) : MealsPage {
        override val key get() = "edit-${id ?: "new"}"
    }

    /** The household: who is in it, the invites, leaving. */
    data object Household : MealsPage {
        override val key get() = "household"
    }
}

/** How the recipes are ordered. */
enum class RecipeSort(val label: String) { NAME("Name"), RATING("Rating"), NEWEST("Newest"), QUICKEST("Quickest") }

/** Shows only the favourites, in place of a category. */
const val FAVOURITES = "\u0000favourites"

/** "Add recipe": the address typed or pasted, and how reading it went. */
data class ImportUi(val url: String = "", val loading: Boolean = false, val error: String? = null)

/** "Add to plan", from a recipe ([recipeId], at the [scale] it shows) or from a day of the plan ([day]); [slot] is the meal picked at first. */
data class PlanRequest(val day: LocalDate? = null, val recipeId: String? = null, val slot: MealSlot = MealSlot.DINNER, val scale: Double = 1.0)

data class MealsUi(
    val file: MealsFile = MealsFile(),
    val today: LocalDate = LocalDate(2026, 1, 1),
    val section: MealsSection = MealsSection.RECIPES,
    /** The pages open above the sections; the last one shows. */
    val stack: List<MealsPage> = emptyList(),
    val query: String = "",
    /** A category, [FAVOURITES], or null for every recipe. */
    val filter: String? = null,
    val sort: RecipeSort = RecipeSort.NAME,
    /** The Monday of the week the plan shows. */
    val week: LocalDate = weekStart(today),
    /** "Add recipe" is open. */
    val importing: ImportUi? = null,
    /** What a new recipe's editor starts from: a page without a recipe, or text shared from another app. */
    val draft: Recipe? = null,
    /** The open recipe's amounts, times its own. */
    val scale: Double = 1.0,
    /** The open recipe's ingredient lines ticked off. */
    val ticked: Set<Int> = emptySet(),
    /** The open recipe's step being cooked. */
    val step: Int? = null,
    /** Cooking: the screen stays on. */
    val cooking: Boolean = false,
    val timers: List<CookTimer> = emptyList(),
    /** "Add to Groceries": the ingredients on their way, each ticked or not. */
    val picking: List<GroceryPick>? = null,
    val planning: PlanRequest? = null,
    /** A short confirmation ("“Lasagne” added."). */
    val note: String? = null,
    /** A timer that ended, for the toast wherever the app is. */
    val alarm: String? = null,
    /** The household the Meal Planner is in; null when it is the person's own. */
    val household: Household? = null,
    /** How many of the person's own recipes the household hasn't yet ("Bring my recipes"). */
    val bringable: Int = 0,
    /** The household is being made on the server. */
    val sharing: Boolean = false,
) {
    val page: MealsPage? get() = stack.lastOrNull()

    /** Whether the person may change it: always their own; a household's unless they only view it. */
    val canEdit: Boolean get() = household?.role?.canEdit != false

    /** The recipes the Recipes section shows: searched, filtered and sorted. */
    val shownRecipes: List<Recipe>
        get() {
            val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
            return file.recipes
                .filter { recipe ->
                    when (filter) {
                        null -> true
                        FAVOURITES -> recipe.favourite
                        else -> recipe.categories.any { it.equals(filter, ignoreCase = true) }
                    }
                }
                .filter { recipe ->
                    if (words.isEmpty()) return@filter true
                    val haystack = (listOf(recipe.name, recipe.source) + recipe.categories + recipe.ingredients).joinToString(" ").lowercase()
                    words.all { it in haystack }
                }
                .let { list ->
                    when (sort) {
                        RecipeSort.NAME -> list.sortedBy { it.name.lowercase() }
                        RecipeSort.RATING -> list.sortedWith(compareByDescending<Recipe> { it.rating }.thenBy { it.name.lowercase() })
                        RecipeSort.NEWEST -> list.sortedWith(compareByDescending<Recipe> { it.added }.thenBy { it.name.lowercase() })
                        RecipeSort.QUICKEST -> list.sortedWith(compareBy<Recipe> { it.minutes ?: Int.MAX_VALUE }.thenBy { it.name.lowercase() })
                    }
                }
        }
}

/**
 * What the Meal Planner screens can do. Every action defaults to nothing, so a screenshot passes
 * `object : MealsActions {}`; [MealsViewModel] does them for real.
 */
interface MealsActions {
    fun section(section: MealsSection) {}
    fun open(recipeId: String) {}
    fun back() {}
    fun clearNote() {}

    fun search(text: String) {}
    fun filter(filter: String?) {}
    fun sort(sort: RecipeSort) {}

    fun startImport() {}
    fun importText(text: String) {}
    fun runImport() {}
    fun cancelImport() {}
    fun newRecipe() {}
    fun edit(id: String) {}
    fun save(recipe: Recipe) {}
    fun deleteRecipe(id: String) {}
    fun rate(id: String, stars: Int) {}
    fun favourite(id: String) {}

    fun scale(factor: Double) {}
    fun tick(index: Int) {}
    fun step(index: Int) {}
    fun cook(on: Boolean) {}
    fun startTimer(label: String, seconds: Int) {}
    fun stopTimer(id: String) {}

    fun planRecipe(recipeId: String) {}
    fun planDay(day: LocalDate) {}
    fun addMeal(day: LocalDate, slot: MealSlot, recipeId: String?, text: String, scale: Double) {}
    fun cancelPlanning() {}
    fun toggleMeal(id: String) {}
    fun moveMeal(id: String, day: LocalDate) {}
    fun removeMeal(id: String) {}
    fun week(by: Int) {}
    fun thisWeek() {}

    fun groceriesFor(recipeId: String) {}
    fun groceriesForWeek() {}
    fun togglePick(index: Int) {}
    fun confirmPicks() {}
    fun cancelPicks() {}

    fun addGrocery(text: String) {}
    fun toggleGrocery(id: String) {}
    fun editGrocery(id: String, name: String, amount: String, aisle: Aisle) {}
    fun deleteGrocery(id: String) {}
    fun clearBought() {}
    fun boughtToPantry() {}
    fun clearGroceries() {}

    fun addPantry(text: String) {}
    fun editPantry(id: String, name: String, aisle: Aisle, expires: String?) {}
    fun deletePantry(id: String) {}
    fun pantryToGroceries(id: String) {}

    fun shareHousehold(name: String) {}
    fun openHousehold() {}
    fun leftHousehold(stopped: Boolean, keepCopy: Boolean) {}
    fun bringRecipes() {}
}

/**
 * Keeps Meal Planner's file and where the person is in it. Changes are saved at once. A recipe
 * page is read in the background; the recipe opens when it is in.
 *
 * The file is the person's own, or their household's while they are in one ([MealsStore.active]).
 * A sync may change it at any time (someone in the household ticked a grocery): a save puts only
 * what changed on this page onto the file as it is then ([withChanges]), so neither is lost. Someone
 * who can only view the household's changes nothing; cooking (the scale, the ticks, the timers)
 * stays on the phone and is anyone's.
 */
class MealsViewModel(
    private val app: PlatformContext,
    reader: RecipeReader? = null,
    private val today: () -> LocalDate = { LisbonTime.today() },
    private val newId: () -> String = { randomUuid() },
    private val now: () -> Long = ::currentTimeMillis,
    private val ring: (PlatformContext) -> Unit = ::ringTimer,
) : ViewModel(), MealsActions, ModuleController {
    private val store = MealsStore(app.filesPath)
    private val reader: RecipeReader = reader ?: RecipeReader(
        plainHttpClient {
            expectSuccess = false
            install(PublicWebOnly)
            install(HttpTimeout) {
                requestTimeoutMillis = 20_000
                connectTimeoutMillis = 10_000
            }
        },
    )
    /** The file as this page last read or saved it: what it changed since is what [change] puts on the file. */
    private var base = store.read()
    private val _ui = MutableStateFlow(
        today().let { day ->
            val household = store.household()
            MealsUi(file = base, today = day, week = weekStart(day), household = household, bringable = bringable(household, base))
        },
    )
    val ui: StateFlow<MealsUi> = _ui.asStateFlow()

    private var reading: Job? = null

    init {
        // Taken from the server (changed on another phone, or by someone in the household): the page reads it again, where it is.
        viewModelScope.launch {
            ModuleData.changes.collect { id -> if (id == MealsModule.id) takeFile() }
        }
        viewModelScope.launch { MealsHouseholds.joined.collect { openJoined() } }
        viewModelScope.launch {
            MealsHouseholds.notice.collect { text ->
                if (text != null) {
                    MealsHouseholds.notice.value = null
                    note(text)
                }
            }
        }
    }

    /** The file again, as a sync left it. Into or out of a household, the page starts again from its sections. */
    private fun takeFile() {
        val household = store.household()
        val file = store.read()
        base = file
        val moved = household?.spaceId != _ui.value.household?.spaceId
        _ui.update { state ->
            val stack = if (moved) {
                emptyList()
            } else {
                state.stack.filter { page ->
                    when (page) {
                        is MealsPage.OpenRecipe -> file.recipe(page.id) != null
                        is MealsPage.EditRecipe -> page.id == null || file.recipe(page.id) != null
                        MealsPage.Household -> household != null
                    }
                }
            }
            state.copy(
                file = file,
                household = household,
                bringable = bringable(household, file),
                stack = stack,
                filter = if (moved) null else state.filter,
                picking = if (moved) null else state.picking,
                planning = if (moved) null else state.planning,
                cooking = state.cooking && stack.isNotEmpty(),
            )
        }
        openJoined()
    }

    /** A household just joined: once its first sync brought it, the page says so. */
    private fun openJoined() {
        val spaceId = MealsHouseholds.joined.value ?: return
        val household = _ui.value.household?.takeIf { it.spaceId == spaceId } ?: return
        MealsHouseholds.joined.value = null
        _ui.update {
            it.copy(
                stack = emptyList(),
                section = MealsSection.RECIPES,
                note = "You're in ‘${household.title}’. Meal Planner is the household's now.",
            )
        }
    }

    private fun bringable(household: Household?, file: MealsFile): Int =
        if (household == null || !household.role.canEdit) 0 else file.missingFrom(store.own.read())

    /** Whether the person may change it; if not, the page says why. */
    private fun editable(): Boolean {
        if (_ui.value.canEdit) return true
        note(VIEW_ONLY)
        return false
    }

    /** [block] made to what the page shows, and saved: only what it changed goes onto the file as it is now. */
    private fun change(block: (MealsFile) -> MealsFile) {
        val before = _ui.value.file
        val after = block(before)
        if (after == before) return
        if (!editable()) return
        if (store.household()?.spaceId != _ui.value.household?.spaceId) {
            // Into or out of a household meanwhile: what the page showed isn't the file any more.
            takeFile()
            return
        }
        val saved = store.update { now -> now.withChanges(base, after) }
        base = saved
        _ui.update { it.copy(file = saved, bringable = bringable(it.household, saved)) }
        ServerSyncs.saved(app, MealsModule.id)
    }

    private fun note(text: String) = _ui.update { it.copy(note = text) }

    override fun clearNote() = _ui.update { it.copy(note = null) }

    /** Re-reads the file, for example after a backup import. */
    override fun reload() {
        reading?.cancel()
        val household = store.household()
        val file = store.read()
        base = file
        _ui.update {
            it.copy(
                file = file,
                household = household,
                bringable = bringable(household, file),
                stack = emptyList(),
                importing = null,
                picking = null,
                planning = null,
                draft = null,
            )
        }
    }

    /** The day, again: after midnight, "today" on the plan and on Home moves on. */
    fun refresh() {
        val day = today()
        if (day != _ui.value.today) _ui.update { it.copy(today = day, week = if (it.week == weekStart(it.today)) weekStart(day) else it.week) }
    }

    // ------------------------------------------------------------------ Where the person is

    /** Opened from its card on Home: the section that was last shown, nothing left open above it. */
    fun openStart(section: MealsSection? = null) {
        refresh()
        _ui.update { it.copy(stack = emptyList(), section = section ?: it.section, importing = null, picking = null, planning = null) }
    }

    override fun section(section: MealsSection) = _ui.update { it.copy(section = section) }

    override fun open(recipeId: String) {
        if (_ui.value.file.recipe(recipeId) == null) return
        _ui.update { state ->
            val same = state.page == MealsPage.OpenRecipe(recipeId)
            state.copy(
                stack = state.stack.filterNot { it is MealsPage.OpenRecipe && it.id == recipeId } + MealsPage.OpenRecipe(recipeId),
                scale = if (same) state.scale else 1.0,
                ticked = if (same) state.ticked else emptySet(),
                step = if (same) state.step else null,
                cooking = same && state.cooking,
            )
        }
    }

    /** Closes a dialog, else the page on top. False when there was nothing to close. */
    fun goBack(): Boolean {
        val state = _ui.value
        when {
            state.picking != null -> cancelPicks()
            state.planning != null -> cancelPlanning()
            state.importing != null -> cancelImport()
            state.stack.isNotEmpty() -> _ui.update { it.copy(stack = it.stack.dropLast(1), cooking = false, draft = null) }
            else -> return false
        }
        return true
    }

    override fun back() {
        goBack()
    }

    /** What the module's toast says: a timer that ended. */
    fun dismissAlarm() = _ui.update { it.copy(alarm = null) }

    override fun dismissNote() = dismissAlarm()

    // ------------------------------------------------------------------ Recipes

    override fun search(text: String) = _ui.update { it.copy(query = text) }

    override fun filter(filter: String?) = _ui.update { it.copy(filter = filter) }

    override fun sort(sort: RecipeSort) = _ui.update { it.copy(sort = sort) }

    override fun startImport() {
        if (editable()) _ui.update { it.copy(importing = ImportUi()) }
    }

    override fun importText(text: String) = _ui.update { state -> state.copy(importing = (state.importing ?: ImportUi()).copy(url = text, error = null)) }

    override fun cancelImport() {
        reading?.cancel()
        _ui.update { it.copy(importing = null) }
    }

    /** Reads the page typed in "Add recipe". The same page twice opens the recipe already kept. */
    override fun runImport() {
        val typed = _ui.value.importing?.url?.trim().orEmpty()
        if (typed.isEmpty() || !editable()) return
        if (!isLink(typed) && firstUrl(typed) == null) {
            _ui.update { it.copy(importing = it.importing?.copy(error = "That isn't a web address.")) }
            return
        }
        val url = asUrl(typed)
        _ui.value.file.recipes.firstOrNull { it.sourceUrl != null && sameAddress(it.sourceUrl, url) }?.let { known ->
            _ui.update { it.copy(importing = null, section = MealsSection.RECIPES, note = "“${known.name}” is already in your recipes.") }
            open(known.id)
            return
        }
        _ui.update { it.copy(importing = ImportUi(url = typed, loading = true)) }
        reading?.cancel()
        reading = viewModelScope.launch {
            val outcome = try {
                Result.success(reader.read(url))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Result.failure(e)
            }
            val draft = outcome.getOrNull()
            if (draft == null) {
                _ui.update { it.copy(importing = it.importing?.copy(loading = false, error = importError(outcome.exceptionOrNull()))) }
                return@launch
            }
            if (draft.complete) {
                val recipe = draft.recipe.copy(id = newId(), added = today().toString())
                change { it.copy(recipes = it.recipes + recipe) }
                _ui.update { it.copy(importing = null, section = MealsSection.RECIPES, note = "“${recipe.name}” added.") }
                open(recipe.id)
            } else {
                _ui.update {
                    it.copy(
                        importing = null,
                        section = MealsSection.RECIPES,
                        draft = draft.recipe,
                        stack = it.stack + MealsPage.EditRecipe(null),
                        note = "No recipe found on that page: the rest is yours to fill in.",
                    )
                }
            }
        }
    }

    private fun importError(error: Throwable?): String = when (error) {
        is NoConnection -> "No connection: try again when you're online."
        is NotPublic -> error.message.orEmpty()
        is SiteFailed -> if (error.status == 403 || error.status == 401) "The site refused the app. Type the recipe in instead." else "The site didn't answer (${error.status}). Try again shortly."
        is NotAPage -> "That address isn't a web page."
        else -> "Couldn't read that page."
    }

    override fun newRecipe() {
        if (!editable()) return
        _ui.update { it.copy(importing = null, draft = null, section = MealsSection.RECIPES, stack = it.stack + MealsPage.EditRecipe(null)) }
    }

    override fun edit(id: String) {
        if (_ui.value.file.recipe(id) == null || !editable()) return
        _ui.update { it.copy(stack = it.stack + MealsPage.EditRecipe(id)) }
    }

    /** The editor's Save: a new recipe opens in place of the editor; a changed one goes back to its page. */
    override fun save(recipe: Recipe) {
        if (!editable()) return
        val clean = recipe.copy(
            name = recipe.name.trim().ifEmpty { "Untitled recipe" },
            ingredients = recipe.ingredients.map { it.trim() }.filter { it.isNotEmpty() },
            directions = recipe.directions.map { it.trim() }.filter { it.isNotEmpty() },
            categories = recipe.categories.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() },
        )
        val existing = _ui.value.file.recipe(recipe.id)
        if (existing != null) {
            change { file -> file.updateRecipe(recipe.id) { clean } }
            _ui.update { it.copy(stack = it.stack.dropLast(1), draft = null, note = "Saved.") }
        } else {
            val added = clean.copy(id = newId(), added = today().toString())
            change { it.copy(recipes = it.recipes + added) }
            _ui.update { it.copy(stack = it.stack.dropLast(1), draft = null, note = "“${added.name}” added.") }
            open(added.id)
        }
    }

    override fun deleteRecipe(id: String) {
        val name = _ui.value.file.recipe(id)?.name ?: return
        change { it.deleteRecipe(id) }
        _ui.update { state ->
            state.copy(
                stack = state.stack.filterNot { (it is MealsPage.OpenRecipe && it.id == id) || (it is MealsPage.EditRecipe && it.id == id) },
                note = "“$name” deleted.",
            )
        }
    }

    override fun rate(id: String, stars: Int) = change { file ->
        file.updateRecipe(id) { it.copy(rating = if (it.rating == stars) 0 else stars.coerceIn(0, 5)) }
    }

    override fun favourite(id: String) = change { file -> file.updateRecipe(id) { it.copy(favourite = !it.favourite) } }

    // ------------------------------------------------------------------ Cooking

    override fun scale(factor: Double) = _ui.update { it.copy(scale = factor.coerceIn(0.25, 12.0)) }

    override fun tick(index: Int) = _ui.update { it.copy(ticked = if (index in it.ticked) it.ticked - index else it.ticked + index) }

    override fun step(index: Int) = _ui.update { it.copy(step = if (it.step == index) null else index) }

    override fun cook(on: Boolean) = _ui.update { it.copy(cooking = on, step = if (on) it.step ?: 0 else it.step) }

    override fun startTimer(label: String, seconds: Int) {
        val timer = CookTimer(newId(), label, now() + seconds * 1000L, seconds)
        _ui.update { it.copy(timers = it.timers + timer) }
    }

    override fun stopTimer(id: String) = _ui.update { state -> state.copy(timers = state.timers.filterNot { it.id == id }) }

    /** Rings and drops the timers that have ended; called every second or so while one runs. */
    fun checkTimers() {
        val at = now()
        val ended = _ui.value.timers.filter { it.endsAt <= at }
        if (ended.isEmpty()) return
        _ui.update { state -> state.copy(timers = state.timers - ended.toSet(), alarm = "Time's up: ${ended.joinToString(", ") { it.label }}") }
        ring(app)
    }

    // ------------------------------------------------------------------ The plan

    override fun planRecipe(recipeId: String) {
        if (editable()) _ui.update { it.copy(planning = PlanRequest(recipeId = recipeId, slot = slotNow(), scale = it.scale)) }
    }

    override fun planDay(day: LocalDate) {
        if (editable()) _ui.update { it.copy(planning = PlanRequest(day = day, slot = slotNow())) }
    }

    private fun slotNow(): MealSlot = MealSlot.at(Instant.fromEpochMilliseconds(now()).toLocalDateTime(LisbonTime.zone).hour)

    override fun cancelPlanning() = _ui.update { it.copy(planning = null) }

    override fun addMeal(day: LocalDate, slot: MealSlot, recipeId: String?, text: String, scale: Double) {
        val recipe = _ui.value.file.recipe(recipeId)
        if ((recipe == null && text.isBlank()) || !editable()) return
        val meal = PlannedMeal(newId(), day.toString(), slot.key, recipe?.id, if (recipe == null) text.trim() else "", scale)
        change { it.copy(plan = it.plan + meal) }
        _ui.update { it.copy(planning = null, note = "${slot.label} on ${dayLabel(day, it.today)}: ${recipe?.name ?: meal.text}.") }
    }

    override fun toggleMeal(id: String) = change { it.toggleMeal(id) }

    override fun moveMeal(id: String, day: LocalDate) {
        if (!editable()) return
        change { file -> file.updateMeal(id) { it.copy(day = day.toString()) } }
        note("Moved to ${dayLabel(day, _ui.value.today)}.")
    }

    override fun removeMeal(id: String) = change { file -> file.copy(plan = file.plan.filterNot { it.id == id }) }

    override fun week(by: Int) = _ui.update { it.copy(week = it.week.plusDays(7 * by)) }

    override fun thisWeek() = _ui.update { it.copy(week = weekStart(it.today)) }

    // ------------------------------------------------------------------ To Groceries

    /** The open recipe's ingredients, at its scale, ready to tick for Groceries. */
    override fun groceriesFor(recipeId: String) {
        val state = _ui.value
        val recipe = state.file.recipe(recipeId) ?: return
        if (!editable()) return
        val scale = if (state.page == MealsPage.OpenRecipe(recipeId)) state.scale else 1.0
        _ui.update { it.copy(picking = picks(recipe, scale, state.file)) }
    }

    /** Every recipe planned in the week shown and not yet cooked, ready to tick for Groceries. */
    override fun groceriesForWeek() {
        if (!editable()) return
        val state = _ui.value
        val days = (0 until 7).map { state.week.plusDays(it).toString() }.toSet()
        val meals = state.file.plan.filter { it.day in days && !it.done && it.recipeId != null }.sortedBy { it.day }
        val all = meals.flatMap { meal -> state.file.recipe(meal.recipeId)?.let { picks(it, meal.scale, state.file) }.orEmpty() }
        if (all.isEmpty()) {
            note("No recipes planned this week.")
            return
        }
        _ui.update { it.copy(picking = all) }
    }

    private fun picks(recipe: Recipe, scale: Double, file: MealsFile): List<GroceryPick> =
        recipe.ingredients.filterNot { isHeading(it) }.map { line ->
            val ingredient = parseIngredient(line)
            GroceryPick(line, recipe.name, scale, selected = !isStaple(ingredient) && !inPantry(ingredient.name, file.pantry))
        }

    override fun togglePick(index: Int) = _ui.update { state ->
        state.copy(picking = state.picking?.mapIndexed { i, pick -> if (i == index) pick.copy(selected = !pick.selected) else pick })
    }

    override fun cancelPicks() = _ui.update { it.copy(picking = null) }

    override fun confirmPicks() {
        val chosen = _ui.value.picking?.filter { it.selected }.orEmpty()
        if (!editable()) return
        change { it.addGroceries(chosen, newId) }
        _ui.update {
            it.copy(
                picking = null,
                note = when (chosen.size) {
                    0 -> "Nothing added."
                    1 -> "1 item added to Groceries."
                    else -> "${chosen.size} items added to Groceries."
                },
            )
        }
    }

    // ------------------------------------------------------------------ Groceries

    override fun addGrocery(text: String) {
        if (text.isBlank()) return
        change { it.addTypedGrocery(text, newId) }
    }

    override fun toggleGrocery(id: String) = change { file -> file.updateGrocery(id) { it.copy(done = !it.done) } }

    override fun editGrocery(id: String, name: String, amount: String, aisle: Aisle) {
        val (quantity, unit) = parseAmount(amount)
        change { file ->
            val clean = name.trim().ifEmpty { file.groceries.firstOrNull { it.id == id }?.name.orEmpty() }
            file.updateGrocery(id) { it.copy(name = clean, quantity = quantity, unit = unit, aisle = aisle.key) }
                .rememberAisle(clean, aisle)
        }
    }

    override fun deleteGrocery(id: String) = change { file -> file.copy(groceries = file.groceries.filterNot { it.id == id }) }

    override fun clearBought() = change { file -> file.copy(groceries = file.groceries.filterNot { it.done }) }

    override fun boughtToPantry() {
        val count = _ui.value.file.groceries.count { it.done }
        if (count == 0 || !editable()) return
        change { it.boughtToPantry(newId) }
        note(if (count == 1) "1 item is now under At home." else "$count items are now under At home.")
    }

    override fun clearGroceries() = change { it.copy(groceries = emptyList()) }

    // ------------------------------------------------------------------ Pantry

    override fun addPantry(text: String) {
        val name = text.trim()
        if (name.isEmpty() || !editable()) return
        val file = _ui.value.file
        if (file.pantry.any { matchKey(it.name) == matchKey(name) }) {
            note("“$name” is already at home.")
            return
        }
        change { it.copy(pantry = it.pantry + PantryItem(newId(), name.replaceFirstChar { ch -> ch.uppercase() }, it.aisleFor(name).key)) }
    }

    override fun editPantry(id: String, name: String, aisle: Aisle, expires: String?) = change { file ->
        val clean = name.trim().ifEmpty { file.pantry.firstOrNull { it.id == id }?.name.orEmpty() }
        file.updatePantry(id) { it.copy(name = clean, aisle = aisle.key, expires = expires?.takeIf { day -> day.isNotBlank() }) }
            .rememberAisle(clean, aisle)
    }

    override fun deletePantry(id: String) = change { file -> file.copy(pantry = file.pantry.filterNot { it.id == id }) }

    /** Running low: onto the grocery list (once). */
    override fun pantryToGroceries(id: String) {
        val item = _ui.value.file.pantry.firstOrNull { it.id == id } ?: return
        if (!editable()) return
        if (_ui.value.file.groceries.any { !it.done && matchKey(it.name) == matchKey(item.name) }) {
            note("“${item.name}” is already on the list.")
            return
        }
        change { it.copy(groceries = it.groceries + GroceryItem(newId(), item.name, aisle = item.aisle)) }
        note("“${item.name}” added to Groceries.")
    }

    // ------------------------------------------------------------------ The household

    /**
     * Meal Planner becomes a household's, called [name]: what the person has goes into it, and the
     * people they invite cook and shop from it with them. Their own stays as it is, set aside.
     */
    override fun shareHousehold(name: String) {
        if (_ui.value.household != null) {
            openHousehold()
            return
        }
        val client = app.serverClient(MealsModule)
        if (client == null) {
            note("To share Meal Planner, sign in to the server in its settings.")
            return
        }
        if (_ui.value.sharing) return
        _ui.update { it.copy(sharing = true) }
        viewModelScope.launch {
            try {
                val space = client.createSpace(NewSpace(MealsModule.id, KIND_HOUSEHOLD, name.trim().ifEmpty { "Home" }))
                store.householdData(space.id).write(store.own.read())
                store.setHousehold(Household(space.id, space.title, Role.OWNER))
                takeFile()
                _ui.update { it.copy(stack = listOf(MealsPage.Household)) }
                ServerSyncs.saved(app, MealsModule.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ServerException) {
                note(e.message ?: "Meal Planner couldn't be shared. Try again shortly.")
            } finally {
                _ui.update { it.copy(sharing = false) }
            }
        }
    }

    override fun openHousehold() {
        if (_ui.value.household == null) return
        _ui.update { state -> if (state.page == MealsPage.Household) state else state.copy(stack = state.stack + MealsPage.Household) }
    }

    /**
     * Out of the household: [stopped] by its owner, who keeps what it has as their own; else they
     * left, and their own Meal Planner is back, with the household's recipes too if they [keepCopy].
     */
    override fun leftHousehold(stopped: Boolean, keepCopy: Boolean) {
        val household = store.household() ?: return
        val data = store.householdData(household.spaceId)
        val theirs = data.read()
        when {
            stopped -> store.own.write(theirs)
            keepCopy -> store.own.update { it.bringing(theirs) }
        }
        store.setHousehold(null)
        data.delete()
        takeFile()
        note(
            when {
                stopped -> "‘${household.title}’ is no longer shared. Its recipes, plan and lists are yours."
                keepCopy -> "You left ‘${household.title}’. Your Meal Planner is back, with its recipes."
                else -> "You left ‘${household.title}’. Your own Meal Planner is back."
            },
        )
        ServerSyncs.saved(app, MealsModule.id)
    }

    /** The person's own recipes into the household's, those it hasn't yet. */
    override fun bringRecipes() {
        if (_ui.value.household == null || !editable()) return
        val count = _ui.value.bringable
        change { it.bringing(store.own.read()) }
        note(if (count == 1) "1 recipe brought in." else "$count recipes brought in.")
    }

    // ------------------------------------------------------------------ Shared from another app

    /** One line of words with no link, from Home's "+" or a share: a grocery. Null for anything else, or when only viewing. */
    override fun keep(text: String): String? {
        val line = text.trim()
        if (line.isEmpty() || line.lines().size > 1 || firstUrl(line) != null || isLink(line) || !_ui.value.canEdit) return null
        addGrocery(line)
        return "“$line” added to Groceries."
    }

    /** A recipe page shared from the browser is read at once; one line of words ("2 lemons") is a grocery; longer text starts a new recipe. */
    override fun receiveShared(text: String) {
        if (text.isBlank()) return
        if (!_ui.value.canEdit) {
            _ui.update { it.copy(section = MealsSection.RECIPES, stack = emptyList(), note = VIEW_ONLY) }
            return
        }
        val url = firstUrl(text) ?: text.trim().takeIf { isLink(it) }
        _ui.update { it.copy(section = MealsSection.RECIPES, stack = emptyList(), picking = null, planning = null) }
        if (url != null) {
            _ui.update { it.copy(importing = ImportUi(url = url)) }
            runImport()
        } else {
            keep(text)?.let { said ->
                _ui.update { it.copy(section = MealsSection.GROCERIES, importing = null, note = said) }
                return
            }
            val lines = text.trim().lines().map { it.trim() }.filter { it.isNotEmpty() }
            _ui.update {
                it.copy(
                    importing = null,
                    draft = Recipe(id = "", name = lines.first().take(80), directions = lines.drop(1)),
                    stack = listOf(MealsPage.EditRecipe(null)),
                )
            }
        }
    }
}

private const val VIEW_ONLY = "You can only view this household's Meal Planner."

/** The same page, give or take its scheme, "www." and a last slash. */
internal fun sameAddress(a: String, b: String): Boolean {
    fun clean(url: String) = url.trim().substringAfter("://").removePrefix("www.").substringBefore('#').trimEnd('/').lowercase()
    return clean(a) == clean(b)
}

/** An amount typed for a grocery ("2 cups", "400g", "a bunch"): its number and unit; words without a number as the unit. */
internal fun parseAmount(text: String): Pair<Double?, String> {
    val clean = text.trim()
    if (clean.isEmpty()) return null to ""
    val read = parseIngredient("$clean ·")
    return if (read.quantity == null) null to clean else read.quantity to read.unit
}

/** The aisle chosen for [name], kept for the next time it is added. */
private fun MealsFile.rememberAisle(name: String, aisle: Aisle): MealsFile {
    val key = matchKey(name)
    if (key.isEmpty()) return this
    return if (aisle == guessAisle(name)) copy(aisles = aisles - key) else copy(aisles = aisles + (key to aisle.key))
}

/** "today", "tomorrow", or "Friday 12". */
fun dayLabel(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "today"
    today.plusDays(1) -> "tomorrow"
    else -> "${com.myselfmanager.app.ui.weekdayName(day)} ${day.day}"
}

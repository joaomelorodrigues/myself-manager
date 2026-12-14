package com.myself.app.meals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myself.app.export.LisbonTime
import com.myself.app.modules.ModuleController
import com.myself.app.modules.ModuleData
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.currentTimeMillis
import com.myself.app.platform.filesPath
import com.myself.app.platform.plainHttpClient
import com.myself.app.platform.plusDays
import com.myself.app.platform.randomUuid
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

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
}

/** How the recipes are ordered. */
enum class RecipeSort(val label: String) { NAME("Name"), RATING("Rating"), NEWEST("Newest"), QUICKEST("Quickest") }

/** Shows only the favourites, in place of a category. */
const val FAVOURITES = "\u0000favourites"

/** "Add recipe": the address typed or pasted, and how reading it went. */
data class ImportUi(val url: String = "", val loading: Boolean = false, val error: String? = null)

/** "Add to plan", from a recipe ([recipeId]) or from a day of the plan ([day]). */
data class PlanRequest(val day: LocalDate? = null, val recipeId: String? = null)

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
) {
    val page: MealsPage? get() = stack.lastOrNull()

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
}

/**
 * Keeps Meal Planner's file and where the person is in it. Changes are saved at once. A recipe
 * page is read in the background; the recipe opens when it is in.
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
            install(HttpTimeout) {
                requestTimeoutMillis = 20_000
                connectTimeoutMillis = 10_000
            }
        },
    )
    private val _ui = MutableStateFlow(today().let { day -> MealsUi(file = store.read(), today = day, week = weekStart(day)) })
    val ui: StateFlow<MealsUi> = _ui.asStateFlow()

    private var reading: Job? = null

    init {
        // Taken from the NAS (changed there by hand or by an assistant): the page reads it again, where it is.
        viewModelScope.launch {
            ModuleData.changes.collect { id -> if (id == MealsModule.id) _ui.update { it.copy(file = store.read()) } }
        }
    }

    private fun change(block: (MealsFile) -> MealsFile) {
        val before = _ui.value.file
        val after = block(before)
        if (after == before) return
        _ui.update { it.copy(file = after) }
        store.write(after)
    }

    private fun note(text: String) = _ui.update { it.copy(note = text) }

    override fun clearNote() = _ui.update { it.copy(note = null) }

    /** Re-reads the file, for example after a backup import. */
    override fun reload() {
        reading?.cancel()
        _ui.update { it.copy(file = store.read(), stack = emptyList(), importing = null, picking = null, planning = null, draft = null) }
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

    override fun startImport() = _ui.update { it.copy(importing = ImportUi()) }

    override fun importText(text: String) = _ui.update { state -> state.copy(importing = (state.importing ?: ImportUi()).copy(url = text, error = null)) }

    override fun cancelImport() {
        reading?.cancel()
        _ui.update { it.copy(importing = null) }
    }

    /** Reads the page typed in "Add recipe". The same page twice opens the recipe already kept. */
    override fun runImport() {
        val typed = _ui.value.importing?.url?.trim().orEmpty()
        if (typed.isEmpty()) return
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
        is SiteRefused -> if (error.status == 403 || error.status == 401) "The site refused the app. Type the recipe in instead." else "The site didn't answer (${error.status}). Try again shortly."
        is NotAPage -> "That address isn't a web page."
        else -> "Couldn't read that page."
    }

    override fun newRecipe() = _ui.update {
        it.copy(importing = null, draft = null, section = MealsSection.RECIPES, stack = it.stack + MealsPage.EditRecipe(null))
    }

    override fun edit(id: String) {
        if (_ui.value.file.recipe(id) == null) return
        _ui.update { it.copy(stack = it.stack + MealsPage.EditRecipe(id)) }
    }

    /** The editor's Save: a new recipe opens in place of the editor; a changed one goes back to its page. */
    override fun save(recipe: Recipe) {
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

    override fun planRecipe(recipeId: String) = _ui.update { it.copy(planning = PlanRequest(recipeId = recipeId)) }

    override fun planDay(day: LocalDate) = _ui.update { it.copy(planning = PlanRequest(day = day)) }

    override fun cancelPlanning() = _ui.update { it.copy(planning = null) }

    override fun addMeal(day: LocalDate, slot: MealSlot, recipeId: String?, text: String, scale: Double) {
        val recipe = _ui.value.file.recipe(recipeId)
        if (recipe == null && text.isBlank()) return
        val meal = PlannedMeal(newId(), day.toString(), slot.key, recipe?.id, if (recipe == null) text.trim() else "", scale)
        change { it.copy(plan = it.plan + meal) }
        _ui.update { it.copy(planning = null, note = "${slot.label} on ${dayLabel(day, it.today)}: ${recipe?.name ?: meal.text}.") }
    }

    override fun toggleMeal(id: String) = change { it.toggleMeal(id) }

    override fun moveMeal(id: String, day: LocalDate) {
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
        val scale = if (state.page == MealsPage.OpenRecipe(recipeId)) state.scale else 1.0
        _ui.update { it.copy(picking = picks(recipe, scale, state.file)) }
    }

    /** Every recipe planned in the week shown and not yet cooked, ready to tick for Groceries. */
    override fun groceriesForWeek() {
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
        if (count == 0) return
        change { it.boughtToPantry(newId) }
        note(if (count == 1) "1 item moved to the pantry." else "$count items moved to the pantry.")
    }

    override fun clearGroceries() = change { it.copy(groceries = emptyList()) }

    // ------------------------------------------------------------------ Pantry

    override fun addPantry(text: String) {
        val name = text.trim()
        if (name.isEmpty()) return
        val file = _ui.value.file
        if (file.pantry.any { matchKey(it.name) == matchKey(name) }) {
            note("“$name” is already in the pantry.")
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
        if (_ui.value.file.groceries.any { !it.done && matchKey(it.name) == matchKey(item.name) }) {
            note("“${item.name}” is already on the list.")
            return
        }
        change { it.copy(groceries = it.groceries + GroceryItem(newId(), item.name, aisle = item.aisle)) }
        note("“${item.name}” added to Groceries.")
    }

    // ------------------------------------------------------------------ Shared from another app

    /** A recipe page shared from the browser is read at once; other text starts a new recipe. */
    override fun receiveShared(text: String) {
        if (text.isBlank()) return
        val url = firstUrl(text) ?: text.trim().takeIf { isLink(it) }
        _ui.update { it.copy(section = MealsSection.RECIPES, stack = emptyList(), picking = null, planning = null) }
        if (url != null) {
            _ui.update { it.copy(importing = ImportUi(url = url)) }
            runImport()
        } else {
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
    else -> "${com.myself.app.ui.weekdayName(day)} ${day.day}"
}

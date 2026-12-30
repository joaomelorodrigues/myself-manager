package com.myselfmanager.app.meals

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.DateTimeUnit
import kotlinx.serialization.Serializable

/*
 * What Meal Planner keeps: the recipes, the meals planned on each day, the groceries to buy and
 * what is already in the pantry. All of it is one file on the phone (`meals/meals.json`), in the
 * backup, and on the Myself Manager Server.
 */

@Serializable
data class MealsFile(
    val version: Int = 1,
    val recipes: List<Recipe> = emptyList(),
    val plan: List<PlannedMeal> = emptyList(),
    val groceries: List<GroceryItem> = emptyList(),
    val pantry: List<PantryItem> = emptyList(),
    /** The aisle chosen by hand for a grocery or pantry name (its [matchKey]), over the guessed one. */
    val aisles: Map<String, String> = emptyMap(),
)

/**
 * One recipe. [ingredients] and [directions] are lines as the page or the person wrote them; a
 * line ending in ":" ("For the sauce:") is a heading. Times are in minutes.
 */
@Serializable
data class Recipe(
    val id: String,
    val name: String,
    val description: String = "",
    val ingredients: List<String> = emptyList(),
    val directions: List<String> = emptyList(),
    /** What it makes, as the page says it ("4 servings", "Makes 12"). */
    val servings: String = "",
    val prepMinutes: Int? = null,
    val cookMinutes: Int? = null,
    val totalMinutes: Int? = null,
    val categories: List<String> = emptyList(),
    /** Your stars, 1–5; 0 when not rated. */
    val rating: Int = 0,
    val favourite: Boolean = false,
    val notes: String = "",
    /** Per serving, as the page gives it: one "Calories: 420 kcal" per line. */
    val nutrition: String = "",
    /** The site or book it came from. */
    val source: String = "",
    val sourceUrl: String? = null,
    /** The address of its photo. */
    val image: String? = null,
    /** ISO day it was added. */
    val added: String = "",
    /** ISO days it was cooked (ticked on the plan), newest last. */
    val cooked: List<String> = emptyList(),
) {
    /** Its total time: the page's, else preparation and cooking together. */
    val minutes: Int?
        get() = totalMinutes ?: listOfNotNull(prepMinutes, cookMinutes).takeIf { it.isNotEmpty() }?.sum()
}

/** The parts of a day a meal is planned for, in the day's order. */
enum class MealSlot(val key: String, val label: String) {
    BREAKFAST("breakfast", "Breakfast"),
    LUNCH("lunch", "Lunch"),
    DINNER("dinner", "Dinner"),
    SNACK("snack", "Snack");

    companion object {
        fun of(key: String): MealSlot = entries.firstOrNull { it.key == key } ?: DINNER

        /** The meal one is likely planning at [hour] of the day. */
        fun at(hour: Int): MealSlot = when {
            hour < 11 -> BREAKFAST
            hour < 16 -> LUNCH
            else -> DINNER
        }
    }
}

/** A meal on a day: a recipe (at [scale] times its amounts), or just words ("Leftovers", "Out with Rita"). */
@Serializable
data class PlannedMeal(
    val id: String,
    /** ISO day. */
    val day: String,
    val slot: String = MealSlot.DINNER.key,
    val recipeId: String? = null,
    val text: String = "",
    val scale: Double = 1.0,
    val done: Boolean = false,
)

/** Something to buy. [quantity] and [unit] are kept apart so the same thing from two recipes adds up. */
@Serializable
data class GroceryItem(
    val id: String,
    val name: String,
    val quantity: Double? = null,
    val unit: String = "",
    /** Anything else about it ("(400 g)", "finely chopped"). */
    val note: String = "",
    val aisle: String = Aisle.OTHER.key,
    /** The recipes it is for. */
    val recipes: List<String> = emptyList(),
    val done: Boolean = false,
)

/** Something at home. Its ingredients are left unticked when a recipe goes to Groceries. */
@Serializable
data class PantryItem(
    val id: String,
    val name: String,
    val aisle: String = Aisle.OTHER.key,
    /** ISO day it goes off, when known. */
    val expires: String? = null,
)

/** The page sections of Meal Planner, each a tab but PANTRY: what is at home is the other half of Groceries. */
enum class MealsSection(val label: String) { RECIPES("Recipes"), PLAN("Plan"), GROCERIES("Groceries"), PANTRY("At home") }

// ---------------------------------------------------------------- Changes to the file

fun MealsFile.recipe(id: String?): Recipe? = id?.let { wanted -> recipes.firstOrNull { it.id == wanted } }

fun MealsFile.updateRecipe(id: String, change: (Recipe) -> Recipe): MealsFile =
    copy(recipes = recipes.map { if (it.id == id) change(it) else it })

/** The recipe and its place on the plan: a meal planned with it stays, as its name. */
fun MealsFile.deleteRecipe(id: String): MealsFile {
    val name = recipe(id)?.name.orEmpty()
    return copy(
        recipes = recipes.filterNot { it.id == id },
        plan = plan.map { if (it.recipeId == id) it.copy(recipeId = null, text = it.text.ifBlank { name }) else it },
    )
}

fun MealsFile.updateMeal(id: String, change: (PlannedMeal) -> PlannedMeal): MealsFile =
    copy(plan = plan.map { if (it.id == id) change(it) else it })

/** A meal ticked or unticked; its recipe remembers the day it was cooked. */
fun MealsFile.toggleMeal(id: String): MealsFile {
    val meal = plan.firstOrNull { it.id == id } ?: return this
    val done = !meal.done
    val withMeal = updateMeal(id) { it.copy(done = done) }
    val recipeId = meal.recipeId ?: return withMeal
    return withMeal.updateRecipe(recipeId) { recipe ->
        val cooked = if (done) (recipe.cooked - meal.day + meal.day).sorted() else recipe.cooked - meal.day
        recipe.copy(cooked = cooked)
    }
}

/** The meals of [day], in the order of the day's slots. */
fun MealsFile.mealsOn(day: LocalDate): List<PlannedMeal> {
    val key = day.toString()
    return plan.filter { it.day == key }.sortedBy { MealSlot.of(it.slot).ordinal }
}

/** What a planned meal is called: its recipe's name, or its words. */
fun MealsFile.mealTitle(meal: PlannedMeal): String =
    recipe(meal.recipeId)?.name ?: meal.text.ifBlank { "Meal" }

fun MealsFile.updateGrocery(id: String, change: (GroceryItem) -> GroceryItem): MealsFile =
    copy(groceries = groceries.map { if (it.id == id) change(it) else it })

fun MealsFile.updatePantry(id: String, change: (PantryItem) -> PantryItem): MealsFile =
    copy(pantry = pantry.map { if (it.id == id) change(it) else it })

/** The aisle for [name]: the one chosen for it by hand, else the guessed one. */
fun MealsFile.aisleFor(name: String): Aisle =
    aisles[matchKey(name)]?.let { Aisle.of(it) } ?: guessAisle(name)

/** The Monday of [day]'s week. */
fun weekStart(day: LocalDate): LocalDate = day.minus(day.dayOfWeek.ordinal - DayOfWeek.MONDAY.ordinal, DateTimeUnit.DAY)

/** Every category the recipes have, in alphabetical order. */
fun MealsFile.categories(): List<String> =
    recipes.flatMap { it.categories }.map { it.trim() }.filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
        .sortedBy { it.lowercase() }

/** "1 h 30 min", "45 min"; null without a time. */
fun minutesText(minutes: Int?): String? {
    if (minutes == null || minutes <= 0) return null
    val hours = minutes / 60
    val rest = minutes % 60
    return when {
        hours == 0 -> "$rest min"
        rest == 0 -> "$hours h"
        else -> "$hours h $rest min"
    }
}

/** "15 min prep · 40 min cook · 4 servings": what is known, without a total that is only the sum. */
fun factsText(recipe: Recipe): String {
    val total = recipe.totalMinutes?.takeIf { it != (recipe.prepMinutes ?: 0) + (recipe.cookMinutes ?: 0) }
    val makes = recipe.servings.trim()
    return listOfNotNull(
        minutesText(recipe.prepMinutes)?.let { "$it prep" },
        minutesText(recipe.cookMinutes)?.let { "$it cook" },
        minutesText(total)?.let { "$it total" },
        when {
            makes.isEmpty() -> null
            makes == "1" -> "1 serving"
            makes.all { it.isDigit() } -> "$makes servings"
            else -> makes
        },
    ).joinToString(" · ")
}

/** "1 recipe", "12 recipes"; null with none. */
fun recipeCount(count: Int): String? = when (count) {
    0 -> null
    1 -> "1 recipe"
    else -> "$count recipes"
}

/** A line of ingredients or directions that heads the lines under it ("For the sauce:"). */
fun isHeading(line: String): Boolean {
    val trimmed = line.trim()
    return trimmed.length in 2..60 && trimmed.endsWith(":") && trimmed.first().isLetter()
}

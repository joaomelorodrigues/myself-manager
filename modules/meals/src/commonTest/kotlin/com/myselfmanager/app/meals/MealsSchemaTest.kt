package com.myselfmanager.app.meals

import com.myselfmanager.app.sharelink.EntrySchemas
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

/** What an assistant writes to Meal Planner is checked against what it writes itself: every field, and no other. */
class MealsSchemaTest {
    @Test
    fun theSchemasAreMealPlannersOwnEntries() {
        val recipe = Recipe(
            id = "r1", name = "Soup", description = "Warm", ingredients = listOf("2 leeks"), directions = listOf("Boil."), servings = "4 servings",
            prepMinutes = 10, cookMinutes = 30, totalMinutes = 40, categories = listOf("Soups"), rating = 4, favourite = true, notes = "More salt",
            nutrition = "Calories: 120 kcal", source = "BBC Good Food", sourceUrl = "https://example.com/soup", image = "https://example.com/soup.jpg",
            added = "2026-12-01", cooked = listOf("2026-12-10"),
        )
        val file = MealsFile(
            recipes = listOf(recipe),
            plan = listOf(PlannedMeal("m1", "2026-12-14", MealSlot.LUNCH.key, "r1", "Soup", 1.5, done = true)),
            groceries = listOf(GroceryItem("g1", "Leeks", 2.0, "kg", "fresh", Aisle.PRODUCE.key, listOf("r1"), done = true)),
            pantry = listOf(PantryItem("p1", "Rice", Aisle.PANTRY.key, "2027-01-01")),
            aisles = mapOf("oat milk" to Aisle.DAIRY.key),
        )
        val entries = file.entries()
        assertEquals(setOf(ENTRY_RECIPE, ENTRY_MEAL, ENTRY_GROCERY, ENTRY_PANTRY, ENTRY_AISLE), entries.keys.map { it.collection }.toSet())
        for ((key, data) in entries) {
            assertEquals(emptyList(), EntrySchemas.check("meals", key.collection, key.id, data), key.toString())
            assertEquals(EntrySchemas.fields("meals", key.collection), data.jsonObject.keys, key.toString())
        }
    }
}

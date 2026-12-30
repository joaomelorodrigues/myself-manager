package com.myselfmanager.app.meals

import com.myselfmanager.app.server.EntryKey
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Meal Planner's file as entries on the Myself Manager Server, and changes from the page and from a sync put together. */
class MealsEntriesTest {
    private val curry = Recipe("curry", "Chicken Curry", sourceUrl = "https://kitchen.test/curry")
    private val file = MealsFile(
        recipes = listOf(curry),
        plan = listOf(PlannedMeal("m1", "2026-12-14", recipeId = "curry")),
        groceries = listOf(GroceryItem("milk", "Milk"), GroceryItem("eggs", "Eggs")),
        pantry = listOf(PantryItem("rice", "Rice", Aisle.PANTRY.key)),
        aisles = mapOf("oat milk" to Aisle.DAIRY.key),
    )

    @Test
    fun everyPartIsAnEntryAndComesBackTheSame() {
        val entries = file.entries()
        assertEquals(
            setOf("recipe/curry", "meal/m1", "grocery/milk", "grocery/eggs", "pantry/rice", "aisle/oat milk"),
            entries.keys.map { it.toString() }.toSet(),
        )
        assertEquals(file, MealsFile().taking(entries))
    }

    @Test
    fun aChangeIsTakenInPlaceANewOneAfterADeletedOneGoes() {
        val changes = mapOf(
            EntryKey(ENTRY_GROCERY, "milk") to MealsFile(groceries = listOf(GroceryItem("milk", "Milk", done = true))).entries().values.single(),
            EntryKey(ENTRY_GROCERY, "bread") to MealsFile(groceries = listOf(GroceryItem("bread", "Bread"))).entries().values.single(),
            EntryKey(ENTRY_GROCERY, "eggs") to null,
            EntryKey(ENTRY_AISLE, "oat milk") to null,
            EntryKey(ENTRY_AISLE, "tofu") to kotlinx.serialization.json.JsonObject(mapOf("aisle" to JsonPrimitive(Aisle.PRODUCE.key))),
            // Not something it can read: left out.
            EntryKey(ENTRY_RECIPE, "odd") to JsonPrimitive("not a recipe"),
        )
        val taken = file.taking(changes)
        assertEquals(listOf(GroceryItem("milk", "Milk", done = true), GroceryItem("bread", "Bread")), taken.groceries)
        assertEquals(mapOf("tofu" to Aisle.PRODUCE.key), taken.aisles)
        assertEquals(listOf(curry), taken.recipes)
    }

    @Test
    fun anIdTheServerWouldRefuseStaysOnThePhone() {
        val long = "x".repeat(201)
        val odd = file.copy(groceries = file.groceries + GroceryItem(long, "Long"), aisles = file.aisles + (long to Aisle.OTHER.key))
        assertEquals(file.entries().keys, odd.entries().keys)
    }

    @Test
    fun thePagesChangesGoOntoTheFileAsASyncLeftIt() {
        // The page ticked the milk and chose an aisle; meanwhile Sam's eggs were ticked and a meal planned.
        val mine = file.copy(groceries = listOf(GroceryItem("milk", "Milk", done = true), GroceryItem("eggs", "Eggs")), aisles = file.aisles + ("tofu" to Aisle.PRODUCE.key))
        val synced = file.copy(
            groceries = listOf(GroceryItem("milk", "Milk"), GroceryItem("eggs", "Eggs", done = true)),
            plan = file.plan + PlannedMeal("m2", "2026-12-15", text = "Pizza"),
        )
        val saved = synced.withChanges(file, mine)
        assertEquals(listOf(true, true), saved.groceries.map { it.done })
        assertEquals(2, saved.plan.size)
        assertEquals(mapOf("oat milk" to Aisle.DAIRY.key, "tofu" to Aisle.PRODUCE.key), saved.aisles)

        // An aisle put back to its guess on the page goes, even when the sync kept it.
        assertEquals(emptyMap(), synced.withChanges(file, file.copy(aisles = emptyMap())).aisles)

        // Nothing changed on the page: the file as it is.
        assertSame(synced, synced.withChanges(file, file))
    }

    @Test
    fun theOwnRecipesBroughtInAreOnlyThoseTheHouseholdHasnt() {
        val household = MealsFile(recipes = listOf(Recipe("h1", "chicken curry ")), aisles = mapOf("oat milk" to Aisle.OTHER.key))
        val own = MealsFile(
            recipes = listOf(
                curry,
                Recipe("soup", "Soup", sourceUrl = "https://kitchen.test/soup"),
                Recipe("pie", "Pie"),
            ),
            aisles = mapOf("oat milk" to Aisle.DAIRY.key, "tofu" to Aisle.PRODUCE.key),
        )
        assertEquals(2, household.missingFrom(own))
        val brought = household.bringing(own)
        assertEquals(listOf("h1", "soup", "pie"), brought.recipes.map { it.id })
        // The household's aisles stay; the person's fill in the others.
        assertEquals(mapOf("oat milk" to Aisle.OTHER.key, "tofu" to Aisle.PRODUCE.key), brought.aisles)
        assertEquals(0, brought.missingFrom(own))
        assertTrue(brought.bringing(own) === brought)
    }
}

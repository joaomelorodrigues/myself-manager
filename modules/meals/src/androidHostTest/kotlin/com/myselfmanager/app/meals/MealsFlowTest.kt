package com.myselfmanager.app.meals

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.myselfmanager.app.platform.deleteRecursively
import com.myselfmanager.app.platform.filesPath
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Meal Planner through its model: a page read, planned, its ingredients to Groceries, a timer rung. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class)
class MealsFlowTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    private val today = LocalDate(2026, 12, 5)

    private val curry = """<html><head><script type="application/ld+json">
        {"@type":"Recipe","name":"Chicken Curry","recipeYield":"4 servings","totalTime":"PT45M",
         "image":"https://kitchen.test/curry.jpg",
         "recipeIngredient":["2 tbsp vegetable oil","2 onions, sliced","500 g chicken thighs","Salt to taste"],
         "recipeInstructions":[{"@type":"HowToStep","text":"Fry the onions for 10 minutes."},{"@type":"HowToStep","text":"Add the chicken."}]}
        </script></head></html>"""

    private val blog = """<html><head><meta property="og:title" content="Sunday at Gran's"></head></html>"""

    private var clock = 1_000_000L
    private var rung = 0

    /** The page's models, cleared after the test: one left running would answer the next test's syncs too. */
    private val models = ViewModelStore()

    @Before
    fun setUp() {
        (app.filesPath / "meals").deleteRecursively()
    }

    @After
    fun tearDown() = models.clear()

    private fun model(): MealsViewModel {
        val reader = RecipeReader(
            HttpClient(
                MockEngine { request ->
                    val page = if ("blog" in request.url.host) blog else curry
                    respond(page, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/html; charset=utf-8"))
                },
            ) { expectSuccess = false },
        )
        var next = 0
        return models.mealsModel { MealsViewModel(app, reader, today = { today }, newId = { "id${next++}" }, now = { clock }, ring = { rung++ }) }
    }

    @Test
    fun aPageReadPlannedAndBought() {
        val model = model()
        model.startImport()
        model.importText("kitchen.test/curry")
        model.runImport()
        waitUntil { model.ui.value.importing == null }
        val recipe = model.ui.value.file.recipes.single()
        assertEquals("Chicken Curry", recipe.name)
        assertEquals("2026-12-05", recipe.added)
        assertEquals(MealsPage.OpenRecipe(recipe.id), model.ui.value.page)
        assertEquals("“Chicken Curry” added.", model.ui.value.note)
        assertEquals("Chicken Curry", MealsStore(app.filesPath).read().recipes.single().name)

        // The same page again opens the recipe already kept.
        model.startImport()
        model.importText("https://www.kitchen.test/curry/")
        model.runImport()
        assertEquals(1, model.ui.value.file.recipes.size)
        assertEquals("“Chicken Curry” is already in your recipes.", model.ui.value.note)

        // Twice the recipe for Saturday's dinner; the oil is at home, salt is never bought.
        model.planRecipe(recipe.id)
        model.addMeal(today, MealSlot.DINNER, recipe.id, "", 2.0)
        assertNull(model.ui.value.planning)
        assertEquals(1, model.ui.value.file.mealsOn(today).size)
        model.addPantry("vegetable oil")
        model.groceriesForWeek()
        val picks = model.ui.value.picking!!
        assertEquals(listOf(false, true, true, false), picks.map { it.selected })
        model.confirmPicks()
        val groceries = model.ui.value.file.groceries
        assertEquals(listOf("Onions", "Chicken thighs"), groceries.map { it.name })
        assertEquals(4.0, groceries[0].quantity!!, 0.0)
        assertEquals(1000.0, groceries[1].quantity!!, 0.0)
        assertEquals(listOf("Chicken Curry"), groceries[0].recipes)

        // Cooked: ticked on the plan and remembered on the recipe; a cooked week has nothing left to buy.
        val meal = model.ui.value.file.plan.single()
        model.toggleMeal(meal.id)
        assertEquals(listOf("2026-12-05"), model.ui.value.file.recipe(recipe.id)?.cooked)
        model.groceriesForWeek()
        assertNull(model.ui.value.picking)
        assertEquals("No recipes planned this week.", model.ui.value.note)

        // Bought: into the pantry, off the list.
        groceries.forEach { model.toggleGrocery(it.id) }
        model.boughtToPantry()
        assertTrue(model.ui.value.file.groceries.isEmpty())
        assertEquals(listOf("vegetable oil", "Onions", "Chicken thighs").map { it.lowercase() }, model.ui.value.file.pantry.map { it.name.lowercase() })
    }

    @Test
    fun aPageWithoutARecipeOpensTheEditor() {
        val model = model()
        model.receiveShared("Look: https://blog.test/sunday")
        waitUntil { model.ui.value.importing == null }
        assertEquals(MealsPage.EditRecipe(null), model.ui.value.page)
        assertEquals("Sunday at Gran's", model.ui.value.draft?.name)
        assertTrue(model.ui.value.file.recipes.isEmpty())
        model.save(model.ui.value.draft!!.copy(ingredients = listOf("1 chicken"), directions = listOf("Roast it.")))
        val saved = model.ui.value.file.recipes.single()
        assertEquals("https://blog.test/sunday", saved.sourceUrl)
        assertEquals(MealsPage.OpenRecipe(saved.id), model.ui.value.page)
    }

    @Test
    fun sharedTextWithoutALinkStartsARecipe() {
        val model = model()
        model.receiveShared("Gran's soup\nBoil the stock.\nAdd the greens.")
        assertEquals(MealsPage.EditRecipe(null), model.ui.value.page)
        assertEquals("Gran's soup", model.ui.value.draft?.name)
        assertEquals(listOf("Boil the stock.", "Add the greens."), model.ui.value.draft?.directions)
    }

    @Test
    fun oneSharedLineIsAGrocery() {
        val model = model()
        model.receiveShared(" 2 lemons\n")
        assertEquals(MealsSection.GROCERIES, model.ui.value.section)
        assertNull(model.ui.value.page)
        assertEquals("“2 lemons” added to Groceries.", model.ui.value.note)
        val item = model.ui.value.file.groceries.single()
        assertEquals("Lemons", item.name)
        assertEquals(2.0, item.quantity!!, 0.0)
        assertTrue(model.ui.value.file.recipes.isEmpty())
    }

    @Test
    fun aPlannedRecipeStartsAtTheTimeOfDayAndTheAmountsShown() {
        val model = model()
        model.save(Recipe("", "Soup"))
        model.scale(2.0)
        // 5 December 2026, 13:00 in Lisbon.
        clock = 1_796_475_600_000L
        val recipe = model.ui.value.file.recipes.single()
        model.planRecipe(recipe.id)
        assertEquals(PlanRequest(recipeId = recipe.id, slot = MealSlot.LUNCH, scale = 2.0), model.ui.value.planning)
    }

    @Test
    fun aTimerRingsWhenItEnds() {
        val model = model()
        model.startTimer("Step 1 · 1 min", 60)
        model.checkTimers()
        assertEquals(0, rung)
        clock += 61_000
        model.checkTimers()
        assertEquals(1, rung)
        assertTrue(model.ui.value.timers.isEmpty())
        assertEquals("Time's up: Step 1 · 1 min", model.ui.value.alarm)
        model.dismissNote()
        assertNull(model.ui.value.alarm)
    }

    @Test
    fun backClosesADialogThenAPage() {
        val model = model()
        model.newRecipe()
        model.startImport()
        assertTrue(model.goBack())
        assertNull(model.ui.value.importing)
        assertTrue(model.goBack())
        assertNull(model.ui.value.page)
        assertFalse(model.goBack())
    }

    /** Lets the model's coroutines run on the main looper until [done], or fails after ~4 s. */
    private fun waitUntil(done: () -> Boolean) {
        repeat(400) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(10)
        }
        fail("the model never finished")
    }
}

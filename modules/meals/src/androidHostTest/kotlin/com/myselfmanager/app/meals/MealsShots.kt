package com.myselfmanager.app.meals

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import com.myselfmanager.app.web.LocalWebImages
import com.myselfmanager.app.web.WebImages
import kotlinx.datetime.LocalDate
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Photos for screenshots: a warm gradient per address, drawn here instead of downloaded. */
internal object FakePhotos : WebImages {
    private val cache = mutableMapOf<String, ImageBitmap>()
    private val palette = listOf(
        Color(0xFFB5462F) to Color(0xFFF2A65A),
        Color(0xFF5C7F3A) to Color(0xFFD9C27A),
        Color(0xFF8C3B5E) to Color(0xFFE8A0A0),
        Color(0xFF2F6F73) to Color(0xFFA7D7C5),
        Color(0xFF9C6B30) to Color(0xFFF4D58D),
    )

    override fun peek(url: String): ImageBitmap = cache.getOrPut(url) { draw(url) }

    override suspend fun load(url: String, alt: String?): ImageBitmap = peek(url)

    private fun draw(url: String): ImageBitmap {
        val (a, b) = palette[(url.hashCode() and 0x7fffffff) % palette.size]
        val image = ImageBitmap(400, 300)
        val canvas = Canvas(image)
        canvas.drawRect(Rect(0f, 0f, 400f, 300f), Paint().apply { shader = LinearGradientShader(Offset.Zero, Offset(400f, 300f), listOf(a, b)) })
        canvas.drawCircle(Offset(200f, 160f), 105f, Paint().apply { color = Color.White.copy(alpha = 0.85f) })
        canvas.drawCircle(Offset(200f, 160f), 80f, Paint().apply { color = a.copy(alpha = 0.7f) })
        return image
    }
}

private fun photo(name: String) = "https://photos.test/$name.jpg"

private val today = LocalDate(2026, 12, 5)

internal fun sampleFile(): MealsFile {
    val curry = Recipe(
        "curry", "Chicken tikka masala", description = "A weeknight curry with a creamy, spiced tomato sauce.",
        ingredients = listOf(
            "For the chicken:", "500 g chicken thighs, diced", "150 g natural yoghurt", "1 tbsp garam masala",
            "For the sauce:", "2 tbsp vegetable oil", "1 large onion, finely chopped", "3 cloves garlic, minced",
            "1 (400 g) can chopped tomatoes", "100 ml double cream", "Salt to taste",
        ),
        directions = listOf(
            "Mix the chicken with the yoghurt and half the garam masala; leave for 30 minutes.",
            "Heat the oil and fry the onion for 10 minutes, until soft and golden.",
            "Add the garlic and the rest of the spices, then the tomatoes. Simmer for 15–20 minutes.",
            "Stir in the chicken and the cream and cook for 10 minutes more.",
        ),
        servings = "4 servings", prepMinutes = 15, cookMinutes = 40, totalMinutes = 55,
        categories = listOf("Dinner", "Indian"), rating = 5, favourite = true,
        notes = "Thighs, not breast. A squeeze of lime at the end.", nutrition = "Calories: 520 kcal\nProtein: 38 g\nFat: 28 g",
        source = "Kitchen Notes", sourceUrl = "https://kitchen.test/tikka", image = photo("curry"), added = "2026-11-20",
        cooked = listOf("2026-11-22", "2026-11-29"),
    )
    val recipes = listOf(
        curry,
        Recipe("bras", "Bacalhau à Brás", ingredients = listOf("400 g de bacalhau", "6 ovos"), totalMinutes = 40, categories = listOf("Fish", "Portuguese"), rating = 4, source = "Receitas da Avó", image = photo("bras"), added = "2026-11-25"),
        Recipe("oats", "Overnight oats with berries", ingredients = listOf("50 g oats"), totalMinutes = 5, categories = listOf("Breakfast"), source = "BBC Good Food", image = photo("oats"), added = "2026-11-28"),
        Recipe("soup", "Caldo verde", ingredients = listOf("1 chouriço"), totalMinutes = 35, categories = listOf("Portuguese", "Soup"), rating = 4, favourite = true, image = photo("soup"), added = "2026-12-01"),
        Recipe("pie", "Apple and blackberry crumble", ingredients = listOf("4 apples"), totalMinutes = 60, categories = listOf("Dessert"), rating = 3, source = "Mum", added = "2026-12-02"),
        Recipe("salad", "Chickpea, feta and herb salad", ingredients = listOf("1 can chickpeas"), totalMinutes = 15, categories = listOf("Lunch"), image = photo("salad"), added = "2026-12-03"),
    )
    val week = weekStart(today)
    fun day(offset: Int) = week.plusDaysTest(offset).toString()
    return MealsFile(
        recipes = recipes,
        plan = listOf(
            PlannedMeal("m1", day(0), MealSlot.DINNER.key, "curry", done = true),
            PlannedMeal("m2", day(1), MealSlot.LUNCH.key, "salad", done = true),
            PlannedMeal("m3", day(2), MealSlot.DINNER.key, text = "Out with Rita", done = true),
            PlannedMeal("m4", day(5), MealSlot.BREAKFAST.key, "oats"),
            PlannedMeal("m5", day(5), MealSlot.DINNER.key, "bras", scale = 2.0),
            PlannedMeal("m6", day(6), MealSlot.LUNCH.key, "soup"),
        ),
        groceries = listOf(
            GroceryItem("g1", "Onions", 3.0, aisle = Aisle.PRODUCE.key, recipes = listOf("Chicken tikka masala", "Caldo verde")),
            GroceryItem("g2", "Garlic", 3.0, "clove", "minced", Aisle.PRODUCE.key, listOf("Chicken tikka masala")),
            GroceryItem("g3", "Chicken thighs", 500.0, "g", aisle = Aisle.MEAT.key, recipes = listOf("Chicken tikka masala")),
            GroceryItem("g4", "Natural yoghurt", 150.0, "g", aisle = Aisle.DAIRY.key),
            GroceryItem("g5", "Eggs", 6.0, aisle = Aisle.DAIRY.key, recipes = listOf("Bacalhau à Brás")),
            GroceryItem("g6", "Chopped tomatoes", 1.0, "can", "(400 g)", Aisle.PANTRY.key),
            GroceryItem("g7", "Lemons", 2.0, aisle = Aisle.PRODUCE.key, done = true),
        ),
        pantry = listOf(
            PantryItem("p1", "Olive oil", Aisle.PANTRY.key),
            PantryItem("p2", "Basmati rice", Aisle.PANTRY.key),
            PantryItem("p3", "Garam masala", Aisle.SPICES.key),
            PantryItem("p4", "Milk", Aisle.DAIRY.key, expires = "2026-12-06"),
            PantryItem("p5", "Parmesan", Aisle.DAIRY.key, expires = "2026-12-20"),
        ),
    )
}

private fun LocalDate.plusDaysTest(days: Int): LocalDate = LocalDate.fromEpochDays(toEpochDays() + days)

private fun sampleUi(section: MealsSection = MealsSection.RECIPES) = MealsUi(file = sampleFile(), today = today, week = weekStart(today), section = section)

/**
 * Screenshots of Meal Planner. Images land in modules/meals/build/outputs/roborazzi. The dialogs
 * with a text field ("Add recipe", a day's "Add to plan") are left out: under Robolectric a text
 * field in a dialog's window never lets the app go idle.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
class MealsShots {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun empty() = shot("meals-empty", MealsUi(today = today))

    @Test
    fun recipes() = shot("meals-recipes", sampleUi())

    @Test
    fun recipesFiltered() = shot("meals-recipes-portuguese", sampleUi().copy(filter = "Portuguese"))

    @Test
    fun recipe() = shot("meals-recipe", sampleUi().copy(stack = listOf(MealsPage.OpenRecipe("curry"))))

    @Test
    fun recipeCooking() = shot(
        "meals-recipe-cooking",
        sampleUi().copy(
            stack = listOf(MealsPage.OpenRecipe("curry")),
            cooking = true,
            scale = 2.0,
            ticked = setOf(1, 2),
            step = 1,
        ),
        scrollTo = "step-2",
    )

    @Test
    fun editor() = shot("meals-editor", sampleUi().copy(stack = listOf(MealsPage.OpenRecipe("curry"), MealsPage.EditRecipe("curry"))))

    @Test
    fun plan() = shot("meals-plan", sampleUi(MealsSection.PLAN))

    @Test
    fun planWithEmptyDays() = shot("meals-plan-empty-days", sampleUi(MealsSection.PLAN).copy(today = LocalDate(2026, 12, 3)), tap = "earlier-days")

    @Test
    fun planOfAnotherWeek() = shot("meals-plan-next-week", sampleUi(MealsSection.PLAN).copy(week = LocalDate(2026, 12, 7)))

    @Test
    fun headerMenu() {
        rule.setContent { Screen(sampleUi()) }
        rule.onNodeWithTag("meals-household-menu").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("meals-settings").assertExists()
        rule.onNode(isPopup()).captureRoboImage(File(dir, "meals-menu.png"))
    }

    @Test
    fun groceriesEmpty() = shot("meals-groceries-empty", MealsUi(today = today, section = MealsSection.GROCERIES))

    @Test
    fun editorNew() = shot("meals-editor-new", sampleUi().copy(stack = listOf(MealsPage.EditRecipe(null))))

    @Test
    fun planTwiceTheRecipe() =
        shot("meals-plan-recipe-2x", sampleUi().copy(stack = listOf(MealsPage.OpenRecipe("curry")), planning = PlanRequest(recipeId = "curry", slot = MealSlot.LUNCH, scale = 2.0)))

    @Test
    fun groceries() = shot("meals-groceries", sampleUi(MealsSection.GROCERIES))

    @Test
    fun pantry() = shot("meals-pantry", sampleUi(MealsSection.PANTRY))

    @Test
    fun picks() {
        val file = sampleFile()
        val curry = file.recipe("curry")!!
        val picks = curry.ingredients.filterNot { isHeading(it) }.map { line ->
            val ingredient = parseIngredient(line)
            GroceryPick(line, curry.name, 2.0, selected = !isStaple(ingredient) && !inPantry(ingredient.name, file.pantry))
        }
        shot("meals-picks", sampleUi().copy(stack = listOf(MealsPage.OpenRecipe("curry")), picking = picks))
    }

    @Test
    fun planFromRecipe() = shot("meals-plan-recipe", sampleUi().copy(stack = listOf(MealsPage.OpenRecipe("curry")), planning = PlanRequest(recipeId = "curry")))

    private fun shot(name: String, state: MealsUi, scrollTo: String? = null, tap: String? = null) {
        rule.setContent { Screen(state) }
        rule.waitForIdle()
        if (scrollTo != null) {
            rule.onNode(hasTestTag(scrollTo)).performScrollTo()
            rule.waitForIdle()
        }
        if (tap != null) {
            rule.onNodeWithTag(tap).performClick()
            rule.waitForIdle()
        }
        // A dialog is a window of its own: it is taken alone.
        val dialog = state.importing != null || state.picking != null || state.planning != null
        (if (dialog) rule.onNode(isDialog()) else rule.onRoot()).captureRoboImage(File(dir, "$name.png"))
    }

    @Composable
    private fun Screen(state: MealsUi) {
        HealthSyncTheme {
            CompositionLocalProvider(LocalWebImages provides FakePhotos) {
                MealsScreen(state = state, on = object : MealsActions {}, onClose = {}, onSettings = {})
            }
        }
    }

    companion object {
        private val dir = File("build/outputs/roborazzi")

        @JvmStatic
        @BeforeClass
        fun prepare() {
            dir.mkdirs()
        }
    }
}

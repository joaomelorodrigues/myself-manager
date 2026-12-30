package com.myselfmanager.app.meals

import com.myselfmanager.app.testing.restoreFileSystem
import com.myselfmanager.app.testing.useFakeFileSystem
import com.myselfmanager.app.web.NoConnection
import com.myselfmanager.app.web.SiteFailed
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime
import kotlin.time.measureTimedValue
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MealsTest {
    @AfterTest
    fun tearDown() = restoreFileSystem()

    // ---------------------------------------------------------------- Recipe pages

    /** A WordPress recipe plugin's page: the recipe inside `@graph`, sections, times and nutrition. */
    private val wordpressPage = """
        <!DOCTYPE html><html><head>
        <title>Easy Chicken Curry | Kitchen Notes</title>
        <meta property="og:site_name" content="Kitchen Notes">
        <meta property="og:image" content="https://kitchen.test/og.jpg">
        <script type="application/ld+json">
        {"@context":"https://schema.org","@graph":[
          {"@type":"WebSite","name":"Kitchen Notes"},
          {"@type":"Article","headline":"Easy Chicken Curry"},
          {"@type":"Recipe","name":"Easy Chicken Curry &amp; Rice",
           "description":"<p>A weeknight curry.</p>",
           "image":["https://kitchen.test/curry-1x1.jpg","https://kitchen.test/curry-4x3.jpg"],
           "recipeYield":["4","4 servings"],
           "prepTime":"PT15M","cookTime":"PT30M","totalTime":"PT45M",
           "recipeCategory":"Dinner","recipeCuisine":["Indian"],
           "recipeIngredient":["2 tbsp vegetable oil","1 large onion, finely chopped","500g chicken thighs","1 (400 g) can chopped tomatoes","1½ tsp garam masala","Salt to taste"],
           "recipeInstructions":[
             {"@type":"HowToSection","name":"For the curry","itemListElement":[
               {"@type":"HowToStep","text":"Heat the oil and fry the onion for 10 minutes."},
               {"@type":"HowToStep","text":"Add the chicken and brown it."}]},
             {"@type":"HowToSection","name":"To finish","itemListElement":[
               {"@type":"HowToStep","text":"Add the tomatoes and simmer for 20–25 minutes."}]}],
           "nutrition":{"@type":"NutritionInformation","calories":"420 kcal","proteinContent":"32 g"},
           "publisher":{"@type":"Organization","name":"Kitchen Notes"}}
        ]}
        </script></head><body></body></html>
    """.trimIndent()

    @Test
    fun aRecipePluginPageGivesTheWholeRecipe() {
        val draft = parseRecipePage(wordpressPage, "https://kitchen.test/curry/")
        val recipe = draft.recipe
        assertTrue(draft.complete)
        assertEquals("Easy Chicken Curry & Rice", recipe.name)
        assertEquals("A weeknight curry.", recipe.description)
        assertEquals("https://kitchen.test/curry-1x1.jpg", recipe.image)
        assertEquals("4 servings", recipe.servings)
        assertEquals(15, recipe.prepMinutes)
        assertEquals(30, recipe.cookMinutes)
        assertEquals(45, recipe.minutes)
        assertEquals(listOf("Dinner", "Indian"), recipe.categories)
        assertEquals(6, recipe.ingredients.size)
        assertEquals(
            listOf(
                "For the curry:",
                "Heat the oil and fry the onion for 10 minutes.",
                "Add the chicken and brown it.",
                "To finish:",
                "Add the tomatoes and simmer for 20–25 minutes.",
            ),
            recipe.directions,
        )
        assertEquals("Calories: 420 kcal\nProtein: 32 g", recipe.nutrition)
        assertEquals("Kitchen Notes", recipe.source)
        assertEquals("https://kitchen.test/curry/", recipe.sourceUrl)
    }

    /** A Portuguese page: the directions one text with line breaks, the type a list, the yield a number. */
    @Test
    fun aPortuguesePageWithTextDirections() {
        val page = """
            <html><head><meta property="og:site_name" content="Receitas da Avó">
            <script type='application/ld+json'>
            [{"@type":["Recipe","NewsArticle"],"name":"Bacalhau à Brás","recipeYield":4,
              "totalTime":"PT1H","image":{"@type":"ImageObject","url":"/img/bras.jpg"},
              "recipeIngredient":["400 g de bacalhau demolhado","300 g de batata palha","6 ovos","2 cebolas","3 dentes de alho","Azeite q.b."],
              "recipeInstructions":"Desfie o bacalhau.
            Aloure a cebola e o alho em azeite durante 5 minutos.
            Junte os ovos batidos e mexa."}]
            </script></head></html>
        """.trimIndent()
        val recipe = parseRecipePage(page, "https://receitas.test/bras").recipe
        assertEquals("Bacalhau à Brás", recipe.name)
        assertEquals("4 servings", recipe.servings)
        assertEquals(60, recipe.minutes)
        assertEquals("https://receitas.test/img/bras.jpg", recipe.image)
        assertEquals("Receitas da Avó", recipe.source)
        assertEquals(3, recipe.directions.size)
        assertEquals("Junte os ovos batidos e mexa.", recipe.directions.last())
    }

    @Test
    fun anOldPageWithMicrodata() {
        val page = """
            <html><head><title>Pancakes</title></head><body>
            <div itemscope itemtype="http://schema.org/Recipe">
              <h1 itemprop="name">Fluffy Pancakes</h1>
              <meta itemprop="totalTime" content="PT20M">
              <ul><li itemprop="recipeIngredient">2 cups flour</li><li itemprop="ingredients">2 eggs</li></ul>
              <ol itemprop="recipeInstructions"><li>Whisk everything.</li><li>Fry for 2 minutes a side.</li></ol>
            </div></body></html>
        """.trimIndent()
        val draft = parseRecipePage(page, "https://www.old.test/pancakes")
        assertTrue(draft.complete)
        assertEquals("Fluffy Pancakes", draft.recipe.name)
        assertEquals(listOf("2 cups flour", "2 eggs"), draft.recipe.ingredients)
        assertEquals(listOf("Whisk everything.", "Fry for 2 minutes a side."), draft.recipe.directions)
        assertEquals(20, draft.recipe.totalMinutes)
        assertEquals("old.test", draft.recipe.source)
    }

    @Test
    fun microdataWithBlocksInsideKeepsEveryStepAndTheRecipesName() {
        val page = """
            <div itemscope itemtype="http://schema.org/Recipe">
              <span itemprop="author"><span itemprop="name">Jane Cook</span></span>
              <h1 itemprop="name">Apple Pie</h1>
              <div itemprop="ingredients"><div>2 apples</div></div>
              <div itemprop="recipeInstructions"><div>Mix flour.</div><div>Bake 20 min.</div></div>
              <div>Share this</div>
            </div>
        """.trimIndent()
        val recipe = parseRecipePage(page, "https://www.old.test/pie").recipe
        assertEquals("Apple Pie", recipe.name)
        assertEquals(listOf("2 apples"), recipe.ingredients)
        assertEquals(listOf("Mix flour.", "Bake 20 min."), recipe.directions)
    }

    @Test
    fun microdataNamesTheRecipeNotItsAuthorNorAnother() {
        fun name(inside: String) = parseRecipePage("""<div itemscope itemtype="http://schema.org/Recipe">$inside<p itemprop="ingredients">1 egg</p></div>""", "https://www.old.test/pie").recipe.name
        val author = """<div itemprop="author"><h3 itemprop="name">Jane Cook</h3></div>"""
        assertEquals("Apple Pie", name("""<span itemprop="name">Apple Pie</span>$author"""))
        assertEquals("Apple Pie", name("""$author<span itemprop="name">Apple Pie</span>"""))
        assertEquals("Apple Pie", name("""<div itemprop="name">Apple Pie</div><aside><h2 itemprop="name">Cherry Tart</h2></aside>"""))
        val crumbs = """<ol><li itemprop="itemListElement"><span itemprop="name">Home</span></li></ol><div itemprop="publisher"><span itemprop="name">My Site</span></div>"""
        assertEquals("Apple Pie", name("""$crumbs<h1 itemprop="name">Apple Pie</h1>$author"""))
        assertEquals("Apple Pie", name("""$crumbs<h1><span itemprop="name">Apple Pie</span></h1>$author"""))
        assertEquals("Apple Pie", name("""$crumbs<h2 itemprop="name">Apple Pie</h2>"""))
        // An author who is only text, and in the recipe's name.
        assertEquals("Jane's Pie", name("""<span itemprop="author">Jane</span><h1 itemprop="name">Jane's Pie</h1>"""))
    }

    @Test
    fun microdataKeepsAnIngredientsPartsApart() {
        val page = """<div itemprop="recipeIngredient"><div>200 g</div><div>flour</div></div><p itemprop="recipeIngredient" data-max="<5">2 <b>eggs</b></p><table><tr itemprop="recipeIngredient"><td>1 tsp</td><td>salt</td></tr></table>"""
        assertEquals(listOf("200 g flour", "2 eggs", "1 tsp salt"), parseRecipePage(page, "https://www.old.test/pie").recipe.ingredients)
    }

    @Test
    fun aLongBadlyNestedPageIsReadInOneGo() {
        val page = "<p itemprop=\"ingredients\">a<p>b</p>".repeat(8_000)
        val (recipe, took) = measureTimedValue { parseRecipePage(page, "https://www.old.test/pie").recipe }
        assertTrue(recipe.ingredients.isNotEmpty())
        // Nor does one with a thousand comments take long.
        val comments = "<p itemprop=\"ingredients\">a</p>" + "<i itemprop=\"author\"><b itemprop=\"name\">Jo</b></i>${"x".repeat(900)}".repeat(1_000)
        assertTrue(measureTime { parseRecipePage(comments, "https://www.old.test/pie") } < 10.seconds)
        // It was 9 s on a Mac, and minutes on an iPhone's engine, when each ingredient read the page to its end.
        assertTrue(took < 10.seconds, "$took")
    }

    @Test
    fun aPageWithoutARecipeGivesItsTitleAndPhoto() {
        val page = """<html><head><meta property="og:title" content="My trip to Porto"><meta property="og:image" content="//cdn.test/porto.jpg"></head></html>"""
        val draft = parseRecipePage(page, "https://blog.test/porto")
        assertFalse(draft.complete)
        assertEquals("My trip to Porto", draft.recipe.name)
        assertEquals("https://cdn.test/porto.jpg", draft.recipe.image)
    }

    @Test
    fun durationsAsIsoOrWords() {
        assertEquals(90, durationMinutes("PT1H30M"))
        assertEquals(45, durationMinutes("P0DT0H45M"))
        assertEquals(90, durationMinutes("PT90M"))
        assertEquals(75, durationMinutes("1 hour 15 mins"))
        assertNull(durationMinutes("PT0S"))
        assertNull(durationMinutes(""))
    }

    @Test
    fun theReaderTellsAFailedSiteFromAnOfflinePhone() = runTest {
        val refused = RecipeReader(HttpClient(MockEngine { respond("no", HttpStatusCode.Forbidden) }) { expectSuccess = false })
        assertEquals(403, assertFailsWith<SiteFailed> { refused.read("site.test/x") }.status)
        val offline = RecipeReader(HttpClient(MockEngine { throw kotlinx.io.IOException("offline") }) { expectSuccess = false })
        assertFailsWith<NoConnection> { offline.read("https://site.test/x") }
        val pdf = RecipeReader(
            HttpClient(MockEngine { respond("%PDF", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/pdf")) }) { expectSuccess = false },
        )
        assertFailsWith<NotAPage> { pdf.read("https://site.test/x.pdf") }
    }

    @Test
    fun addressesInSharedText() {
        assertEquals("https://kitchen.test/curry/", firstUrl("Look at this! https://kitchen.test/curry/."))
        assertTrue(isLink("bbcgoodfood.com/recipes/x"))
        assertFalse(isLink("chicken curry"))
        assertEquals("https://bbcgoodfood.com/recipes/x", asUrl("bbcgoodfood.com/recipes/x"))
        assertTrue(sameAddress("https://www.kitchen.test/curry/", "http://kitchen.test/curry"))
    }

    // ---------------------------------------------------------------- Ingredients

    @Test
    fun ingredientLinesInEnglish() {
        assertEquals(Ingredient(1.5, null, "cup", "flour", "sifted"), parseIngredient("1 1/2 cups flour, sifted"))
        assertEquals(Ingredient(1.5, null, "tsp", "garam masala"), parseIngredient("1½ tsp garam masala"))
        assertEquals(Ingredient(500.0, null, "g", "chicken thighs"), parseIngredient("500g chicken thighs"))
        assertEquals(Ingredient(2.0, 3.0, "clove", "garlic", "minced"), parseIngredient("2-3 cloves garlic, minced"))
        assertEquals(Ingredient(1.0, null, "can", "chopped tomatoes", "(400 g)"), parseIngredient("1 (400 g) can chopped tomatoes"))
        assertEquals(Ingredient(2.0, null, "cup", "milk"), parseIngredient("2 cups of milk"))
        assertEquals(Ingredient(3.0, null, "", "large eggs"), parseIngredient("3 large eggs"))
        assertEquals(Ingredient(null, null, "", "Salt to taste"), parseIngredient("Salt to taste"))
    }

    @Test
    fun ingredientLinesInPortuguese() {
        assertEquals(Ingredient(400.0, null, "g", "bacalhau demolhado"), parseIngredient("400 g de bacalhau demolhado"))
        assertEquals(Ingredient(2.0, null, "tbsp", "azeite"), parseIngredient("2 colheres de sopa de azeite"))
        assertEquals(Ingredient(1.0, null, "tsp", "sal"), parseIngredient("1 colher de chá de sal"))
        assertEquals(Ingredient(3.0, null, "clove", "alho"), parseIngredient("3 dentes de alho"))
        assertEquals(Ingredient(1.5, null, "dl", "leite"), parseIngredient("1,5 dl de leite"))
        assertEquals(Ingredient(2.0, 3.0, "", "batatas"), parseIngredient("2 a 3 batatas"))
    }

    @Test
    fun scaledLinesReadLikeACooks() {
        assertEquals("3 cups flour, sifted", scaleLine("1 1/2 cups flour, sifted", 2.0))
        assertEquals("¾ tsp salt", scaleLine("1½ tsp salt", 0.5))
        assertEquals("1000g chicken", scaleLine("500g chicken", 2.0))
        assertEquals("4–6 cloves garlic", scaleLine("2-3 cloves garlic", 2.0))
        assertEquals("Salt to taste", scaleLine("Salt to taste", 3.0))
        assertEquals("For the sauce:", scaleLine("For the sauce:", 2.0))
        assertEquals("2 onions", scaleLine("2 onions", 1.0))
    }

    @Test
    fun quantities() {
        assertEquals("1½", formatQuantity(1.5))
        assertEquals("⅓", formatQuantity(1.0 / 3))
        assertEquals("2", formatQuantity(1.99))
        assertEquals("1.5", formatQuantity(1.5, metric = true))
        assertEquals("250", formatQuantity(250.4, metric = true))
        assertEquals("1.1", formatQuantity(1.1))
        assertEquals("400 g", amountText(400.0, "g"))
        assertEquals("3", amountText(3.0, ""))
        assertEquals("3 cloves", amountText(3.0, "clove"))
        assertEquals("1 can", amountText(1.0, "can"))
    }

    @Test
    fun namesMatchWhateverIsDoneToThem() {
        assertEquals(matchKey("tomato"), matchKey("Fresh Tomatoes"))
        assertEquals(matchKey("cebola"), matchKey("Cebolas picadas"))
        val pantry = listOf(PantryItem("1", "Olive oil"), PantryItem("2", "Rice"))
        assertTrue(inPantry("extra virgin olive oil", pantry))
        assertTrue(inPantry("basmati rice", pantry))
        assertFalse(inPantry("rice vinegar wine", listOf(PantryItem("3", "white wine vinegar"))))
        assertTrue(isStaple(parseIngredient("Salt and pepper to taste")))
        assertTrue(isStaple(parseIngredient("200 ml water")))
        assertFalse(isStaple(parseIngredient("1 tsp salt")))
    }

    @Test
    fun aislesInEnglishAndPortuguese() {
        assertEquals(Aisle.PRODUCE, guessAisle("Red onions"))
        assertEquals(Aisle.PRODUCE, guessAisle("cebola"))
        assertEquals(Aisle.PANTRY, guessAisle("chopped tomatoes"))
        assertEquals(Aisle.FROZEN, guessAisle("Frozen peas"))
        assertEquals(Aisle.MEAT, guessAisle("bacalhau demolhado"))
        assertEquals(Aisle.DAIRY, guessAisle("eggs"))
        assertEquals(Aisle.SPICES, guessAisle("garam masala"))
        assertEquals(Aisle.PANTRY, guessAisle("coconut milk"))
        assertEquals(Aisle.OTHER, guessAisle("something odd"))
    }

    // ---------------------------------------------------------------- Groceries

    @Test
    fun theSameThingFromTwoRecipesAddsUp() {
        var next = 0
        val id = { "g${next++}" }
        val file = MealsFile().addGroceries(
            listOf(
                GroceryPick("2 onions", "Curry"),
                GroceryPick("200 g rice", "Curry", scale = 2.0),
                GroceryPick("1 onion, sliced", "Salad"),
                GroceryPick("For the dressing:", "Salad"),
                GroceryPick("2-3 cloves garlic", "Salad"),
            ),
            id,
        )
        assertEquals(3, file.groceries.size)
        val onions = file.groceries.first { it.name == "Onions" }
        assertEquals(3.0, onions.quantity)
        assertEquals(listOf("Curry", "Salad"), onions.recipes)
        assertEquals(Aisle.PRODUCE.key, onions.aisle)
        assertEquals(400.0, file.groceries.first { it.name == "Rice" }.quantity)
        // A range is bought at its top.
        assertEquals(3.0, file.groceries.first { it.name == "Garlic" }.quantity)
    }

    @Test
    fun anAisleChosenByHandIsKept() {
        var next = 0
        val file = MealsFile(aisles = mapOf(matchKey("oat milk") to Aisle.DRINKS.key)).addTypedGrocery("1 l oat milk") { "g${next++}" }
        assertEquals(Aisle.DRINKS.key, file.groceries.single().aisle)
        assertEquals(1.0, file.groceries.single().quantity)
        assertEquals("l", file.groceries.single().unit)
    }

    @Test
    fun boughtGroceriesGoIntoThePantryOnce() {
        val file = MealsFile(
            groceries = listOf(GroceryItem("1", "Rice", done = true), GroceryItem("2", "Milk", done = true), GroceryItem("3", "Eggs")),
            pantry = listOf(PantryItem("p", "rice")),
        ).boughtToPantry { "new" }
        assertEquals(listOf("3"), file.groceries.map { it.id })
        assertEquals(listOf("rice", "Milk"), file.pantry.map { it.name })
    }

    @Test
    fun amountsTypedForAGrocery() {
        assertEquals(2.0 to "cup", parseAmount("2 cups"))
        assertEquals(400.0 to "g", parseAmount("400g"))
        assertEquals(null to "a bunch", parseAmount("a bunch"))
        assertEquals(null to "", parseAmount(" "))
    }

    // ---------------------------------------------------------------- The plan and cooking

    @Test
    fun aCookedMealIsRememberedOnItsRecipe() {
        val file = MealsFile(
            recipes = listOf(Recipe("r", "Curry")),
            plan = listOf(PlannedMeal("m", "2026-12-05", recipeId = "r")),
        )
        val cooked = file.toggleMeal("m")
        assertTrue(cooked.plan.single().done)
        assertEquals(listOf("2026-12-05"), cooked.recipe("r")?.cooked)
        assertEquals(emptyList<String>(), cooked.toggleMeal("m").recipe("r")?.cooked)
    }

    @Test
    fun aDeletedRecipeStaysOnThePlanAsItsName() {
        val file = MealsFile(recipes = listOf(Recipe("r", "Curry")), plan = listOf(PlannedMeal("m", "2026-12-05", recipeId = "r")))
        val after = file.deleteRecipe("r")
        assertTrue(after.recipes.isEmpty())
        assertEquals("Curry", after.mealTitle(after.plan.single()))
    }

    @Test
    fun theDaysMealsInTheirOrder() {
        val file = MealsFile(
            plan = listOf(
                PlannedMeal("d", "2026-12-05", MealSlot.DINNER.key, text = "Soup"),
                PlannedMeal("b", "2026-12-05", MealSlot.BREAKFAST.key, text = "Oats"),
                PlannedMeal("x", "2026-12-06", MealSlot.LUNCH.key, text = "Out"),
            ),
        )
        assertEquals(listOf("b", "d"), file.mealsOn(LocalDate(2026, 12, 5)).map { it.id })
    }

    @Test
    fun aRecipesFactsInOneLine() {
        val recipe = Recipe("r", "Pie", prepMinutes = 15, cookMinutes = 40, totalMinutes = 55, servings = "4 servings")
        assertEquals("15 min prep · 40 min cook · 4 servings", factsText(recipe))
        assertEquals("15 min prep · 40 min cook · 2 h total · Makes 12", factsText(recipe.copy(totalMinutes = 120, servings = "Makes 12")))
        assertEquals("30 min total · 4 servings", factsText(Recipe("r", "Pie", totalMinutes = 30, servings = "4")))
        assertEquals("", factsText(Recipe("r", "Pie")))
    }

    @Test
    fun theMealOfTheHour() {
        assertEquals(listOf(MealSlot.BREAKFAST, MealSlot.LUNCH, MealSlot.LUNCH, MealSlot.DINNER), listOf(10, 11, 15, 16).map { MealSlot.at(it) })
    }

    @Test
    fun weeksStartOnMonday() {
        assertEquals(LocalDate(2026, 11, 30), weekStart(LocalDate(2026, 12, 5)))
        assertEquals(LocalDate(2026, 11, 30), weekStart(LocalDate(2026, 11, 30)))
        assertEquals("30 Nov – 6 Dec", weekText(LocalDate(2026, 11, 30), LocalDate(2026, 12, 6)))
        assertEquals("7–13 Dec", weekText(LocalDate(2026, 12, 7), LocalDate(2026, 12, 13)))
    }

    @Test
    fun timesWrittenInSteps() {
        assertEquals(listOf(600), durationsIn("Fry the onion for 10 minutes.").map { it.seconds })
        assertEquals(listOf(1200), durationsIn("Simmer for 20–25 minutes, stirring.").map { it.seconds })
        assertEquals(listOf(3600, 1800), durationsIn("Bake for 1 hour 30 mins.").map { it.seconds })
        assertEquals(listOf(300), durationsIn("Aloure durante 5 minutos.").map { it.seconds })
        assertEquals(listOf(5400), durationsIn("Deixe levedar 1,5 horas.").map { it.seconds })
        assertEquals("25 min", durationsIn("bake 25 min").single().label)
        assertTrue(durationsIn("Preheat the oven to 200C.").isEmpty())
        assertEquals("4:05", countdownText(245))
        assertEquals("1:02:30", countdownText(3750))
    }

    @Test
    fun theFileOnThePhoneRoundTrips() {
        val root = useFakeFileSystem()
        val store = MealsStore(root)
        assertEquals(MealsFile(), store.read())
        val file = MealsFile(recipes = listOf(Recipe("r", "Curry", ingredients = listOf("2 onions"))), pantry = listOf(PantryItem("p", "Rice")))
        store.write(file)
        assertEquals(file, MealsStore(root).read())
    }

    @Test
    fun theRecipesShownAreSearchedFilteredAndSorted() {
        val recipes = listOf(
            Recipe("a", "Bacalhau à Brás", categories = listOf("Fish"), rating = 4, totalMinutes = 40, added = "2026-12-01"),
            Recipe("b", "Apple pie", categories = listOf("Dessert"), rating = 5, favourite = true, totalMinutes = 90, added = "2026-11-01"),
            Recipe("c", "Chicken curry", ingredients = listOf("2 onions"), totalMinutes = 30, added = "2026-12-03"),
        )
        val ui = MealsUi(file = MealsFile(recipes = recipes))
        assertEquals(listOf("b", "a", "c"), ui.shownRecipes.map { it.id })
        assertEquals(listOf("c"), ui.copy(query = "onion").shownRecipes.map { it.id })
        assertEquals(listOf("b"), ui.copy(filter = FAVOURITES).shownRecipes.map { it.id })
        assertEquals(listOf("a"), ui.copy(filter = "fish").shownRecipes.map { it.id })
        assertEquals(listOf("c", "a", "b"), ui.copy(sort = RecipeSort.QUICKEST).shownRecipes.map { it.id })
        assertEquals(listOf("c", "a", "b"), ui.copy(sort = RecipeSort.NEWEST).shownRecipes.map { it.id })
        assertEquals(listOf("b", "a", "c"), ui.copy(sort = RecipeSort.RATING).shownRecipes.map { it.id })
    }
}

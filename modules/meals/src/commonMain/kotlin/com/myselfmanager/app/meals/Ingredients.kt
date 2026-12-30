package com.myselfmanager.app.meals

import com.myselfmanager.app.platform.formatFixed
import com.myselfmanager.app.platform.stripAccents
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/*
 * Ingredient lines, as recipe pages write them in English or Portuguese: "1 1/2 cups flour",
 * "1½ tbsp olive oil", "200g de farinha", "2-3 cloves garlic, minced", "Salt to taste". A line is
 * read into its quantity, unit, name and the rest, so a recipe can be scaled and its ingredients
 * added up on the grocery list.
 */

/** One ingredient line, read. [quantity] is null for "salt to taste"; [quantityMax] is the top of a range ("2-3"). */
data class Ingredient(
    val quantity: Double?,
    val quantityMax: Double? = null,
    val unit: String = "",
    val name: String,
    val note: String = "",
)

private val UNICODE_FRACTIONS = mapOf(
    '½' to "1/2", '⅓' to "1/3", '⅔' to "2/3", '¼' to "1/4", '¾' to "3/4", '⅕' to "1/5", '⅖' to "2/5",
    '⅗' to "3/5", '⅘' to "4/5", '⅙' to "1/6", '⅚' to "5/6", '⅛' to "1/8", '⅜' to "3/8", '⅝' to "5/8", '⅞' to "7/8",
)

/** "1½" → "1 1/2", "½" → "1/2"; the fraction slash as a slash. */
internal fun plainFractions(text: String): String {
    val out = StringBuilder()
    text.replace('⁄', '/').forEach { ch ->
        val fraction = UNICODE_FRACTIONS[ch]
        if (fraction == null) {
            out.append(ch)
        } else {
            if (out.isNotEmpty() && out.last().isDigit()) out.append(' ')
            out.append(fraction)
        }
    }
    return out.toString()
}

private const val NUMBER = """(?:\d+\s+\d+/\d+|\d+/\d+|\d+(?:[.,]\d+)?)"""

/** A quantity at the start of a line, with the top of a range: "1 1/2", "2-3", "2 to 3", "2 a 3". */
private val LEADING_QUANTITY = Regex("""^($NUMBER)(?:\s*(?:-|–|to|a|ou|or)\s*($NUMBER)(?=\s|[a-zA-Z]|$))?""")

/**
 * Units, singular and plural, English and Portuguese, longest first so "colheres de sopa" wins
 * over "colher". Each maps to how it is written back.
 */
private val UNITS: List<Pair<Regex, String>> = listOf(
    "colheres de sopa|colher de sopa|colheres \\(sopa\\)|colher \\(sopa\\)|c\\. de sopa|c\\. sopa|cs" to "tbsp",
    "colheres de sobremesa|colher de sobremesa|c\\. sobremesa" to "dsp",
    "colheres de chá|colher de chá|colheres \\(chá\\)|colher \\(chá\\)|c\\. de chá|c\\. chá|cc" to "tsp",
    "chávenas|chávena|chavenas|chavena|copos|copo" to "cup",
    "tablespoons|tablespoon|tbsps|tbsp|tbs|tbl" to "tbsp",
    "teaspoons|teaspoon|tsps|tsp" to "tsp",
    "dessertspoons|dessertspoon|dsp" to "dsp",
    "cups|cup" to "cup",
    "kilograms|kilogram|kilos|kilo|kgs|kg" to "kg",
    "grams|gram|gramas|grama|grs|gr|g" to "g",
    "milligrams|milligram|mg" to "mg",
    "millilitres|millilitre|milliliters|milliliter|mililitros|mililitro|mls|ml" to "ml",
    "centilitres|centilitre|cl" to "cl",
    "decilitres|decilitre|decilitros|decilitro|dl" to "dl",
    "litres|litre|liters|liter|litros|litro|lt|l" to "l",
    "fluid ounces|fluid ounce|fl\\. oz|fl oz" to "fl oz",
    "ounces|ounce|oz" to "oz",
    "pounds|pound|lbs|lb" to "lb",
    "pints|pint|pt" to "pint",
    "quarts|quart|qt" to "quart",
    "gallons|gallon" to "gallon",
    "pinches|pinch|pitadas|pitada" to "pinch",
    "dashes|dash" to "dash",
    "handfuls|handful|mãos-cheias|mão-cheia|punhados|punhado" to "handful",
    "cloves|clove|dentes|dente" to "clove",
    "cans|can|tins|tin|latas|lata" to "can",
    "jars|jar|frascos|frasco" to "jar",
    "packets|packet|packages|package|pacotes|pacote|embalagens|embalagem" to "packet",
    "slices|slice|fatias|fatia" to "slice",
    "sprigs|sprig|raminhos|raminho|ramos|ramo" to "sprig",
    "bunches|bunch|molhos|molho" to "bunch",
    "sticks|stick" to "stick",
    "heads|head" to "head",
    "pieces|piece|pedaços|pedaço" to "piece",
    "stalks|stalk|talos|talo" to "stalk",
    "unidades|unidade|un\\.|un" to "",
).map { (words, unit) -> Regex("""^(?:$words)(?![A-Za-zÀ-ÿ])\.?""", RegexOption.IGNORE_CASE) to unit }

private val METRIC = setOf("g", "kg", "mg", "ml", "cl", "dl", "l")

/** "of" and "de" between the unit and the name ("2 cups of flour", "200 g de farinha"). */
private val JOINER = Regex("""^(?:of|de|do|da|dos|das)\s+""", RegexOption.IGNORE_CASE)

private val WHITESPACE = Regex("""\s+""")
private val LEADING_BRACKET = Regex("""^\(([^)]*)\)\s*""")
private val BRACKETED = Regex("""\([^)]*\)""")

/** What lies between the words of a name, once it is in lower case without accents. */
internal val NOT_A_WORD = Regex("""[^a-z0-9]+""")

/** Reads one ingredient line. A heading or a blank line has no quantity and its words as the name. */
fun parseIngredient(line: String): Ingredient {
    val text = plainFractions(line.trim()).replace(WHITESPACE, " ")
    val match = LEADING_QUANTITY.find(text)
    var rest = if (match != null) text.substring(match.range.last + 1) else text
    val quantity = match?.groupValues?.get(1)?.let(::numberOf)
    val quantityMax = match?.groupValues?.get(2)?.takeIf { it.isNotEmpty() }?.let(::numberOf)
    var unit = ""
    if (quantity != null) {
        rest = rest.trimStart()
        unitAt(rest)?.let { (length, name) ->
            unit = name
            rest = rest.substring(length).trimStart()
        }
        rest = JOINER.replace(rest, "")
    }
    // "(400 g) can tomatoes": the bracket stays in the note.
    var note = ""
    val bracket = LEADING_BRACKET.find(rest)
    if (bracket != null) {
        note = bracket.value.trim()
        rest = rest.substring(bracket.range.last + 1)
        if (unit.isEmpty() && quantity != null) {
            unitAt(rest)?.let { (length, name) ->
                unit = name
                rest = JOINER.replace(rest.substring(length).trimStart(), "")
            }
        }
    }
    val comma = rest.indexOf(',')
    val name = (if (comma > 0) rest.substring(0, comma) else rest).trim()
    val tail = if (comma > 0) rest.substring(comma + 1).trim() else ""
    note = listOf(note, tail).filter { it.isNotEmpty() }.joinToString(" ")
    return Ingredient(quantity, quantityMax, unit, name.ifEmpty { text }, note)
}

/** The unit at the start of [text]: how long it is written there, and its short name. */
private fun unitAt(text: String): Pair<Int, String>? =
    UNITS.firstNotNullOfOrNull { (pattern, name) -> pattern.find(text)?.let { it.value.length to name } }

/** "1 1/2" → 1.5, "1,5" → 1.5, "3/4" → 0.75. */
internal fun numberOf(text: String): Double? {
    var sum = 0.0
    for (part in text.trim().replace(',', '.').split(WHITESPACE)) {
        sum += if ('/' in part) {
            val top = part.substringBefore('/').toDoubleOrNull() ?: return null
            val bottom = part.substringAfter('/').toDoubleOrNull()?.takeIf { it != 0.0 } ?: return null
            top / bottom
        } else {
            part.toDoubleOrNull() ?: return null
        }
    }
    return sum
}

/**
 * [line] with its amount times [factor]: "1 1/2 cups flour" × 2 → "3 cups flour". A line without
 * an amount, or a heading, is left as it is.
 */
fun scaleLine(line: String, factor: Double): String {
    if (factor == 1.0 || isHeading(line)) return line
    val text = plainFractions(line.trim()).replace(WHITESPACE, " ")
    val match = LEADING_QUANTITY.find(text) ?: return line
    val from = numberOf(match.groupValues[1]) ?: return line
    val to = match.groupValues[2].takeIf { it.isNotEmpty() }?.let(::numberOf)
    val metric = parseIngredient(text).unit in METRIC
    val amount = formatQuantity(from * factor, metric) + (to?.let { "–" + formatQuantity(it * factor, metric) } ?: "")
    return amount + text.substring(match.range.last + 1)
}

private val FRACTIONS = listOf(
    0.0 to "", 0.125 to "⅛", 0.25 to "¼", 1.0 / 3 to "⅓", 0.5 to "½", 2.0 / 3 to "⅔", 0.75 to "¾", 1.0 to "",
)

/**
 * An amount as a cook reads it: "1½", "⅓", "2"; grams and millilitres as whole numbers once
 * there are ten of them; anything else with up to two decimals.
 */
fun formatQuantity(value: Double, metric: Boolean = false): String {
    if (value <= 0.0) return "0"
    if (value >= 10 && (metric || value >= 100)) return value.roundToInt().toString()
    if (!metric) {
        val whole = floor(value)
        val part = value - whole
        val (near, glyph) = FRACTIONS.minBy { abs(it.first - part) }
        val count = whole.toInt() + if (near == 1.0) 1 else 0
        if (abs(near - part) < 0.02 && (count > 0 || glyph.isNotEmpty())) {
            return if (glyph.isEmpty()) count.toString() else if (count == 0) glyph else "$count$glyph"
        }
    }
    return formatFixed(value, if (value >= 10) 1 else 2).trimEnd('0').trimEnd('.')
}

/** Units counted in ones, and how more than one is written. */
private val PLURAL_UNITS = mapOf(
    "cup" to "cups", "clove" to "cloves", "can" to "cans", "jar" to "jars", "packet" to "packets", "slice" to "slices",
    "sprig" to "sprigs", "bunch" to "bunches", "stick" to "sticks", "head" to "heads", "piece" to "pieces",
    "stalk" to "stalks", "pinch" to "pinches", "handful" to "handfuls", "dash" to "dashes", "pint" to "pints",
    "quart" to "quarts", "gallon" to "gallons",
)

/** The amount of a grocery item: "1½ cups", "400 g", "3 cloves", "3"; empty without one. */
fun amountText(quantity: Double?, unit: String): String {
    if (quantity == null) return unit
    val amount = formatQuantity(quantity, unit in METRIC)
    val shown = if (quantity > 1.0) PLURAL_UNITS[unit] ?: unit else unit
    return if (shown.isEmpty()) amount else "$amount $shown"
}

/**
 * The words of a name that matter for matching, singular, without accents or what is done to it:
 * "Fresh Tomatoes" and "tomato" both give "tomato".
 */
fun matchKey(name: String): String =
    stripAccents(name.lowercase())
        .replace(BRACKETED, " ")
        .split(NOT_A_WORD)
        .map(::singular)
        .filter { it.isNotEmpty() && it !in FILLER }
        .joinToString(" ")

private val FILLER = setOf(
    "fresh", "freshly", "large", "small", "medium", "big", "ripe", "chopped", "diced", "sliced", "minced", "grated",
    "peeled", "finely", "roughly", "thinly", "about", "approx", "optional", "extra", "good", "quality", "organic",
    "fresco", "fresca", "frescos", "frescas", "grande", "grandes", "pequeno", "pequena", "medio", "media",
    "picado", "picada", "ralado", "ralada", "q", "b", "qb", "a", "gosto",
)

private fun singular(word: String): String = when {
    word.length <= 3 -> word
    word.endsWith("ies") -> word.dropLast(3) + "y"
    word.endsWith("oes") -> word.dropLast(2)
    word.endsWith("ches") || word.endsWith("shes") || word.endsWith("xes") -> word.dropLast(2)
    word.endsWith("ss") -> word
    word.endsWith("s") -> word.dropLast(1)
    else -> word
}

/** [ingredient] is in the pantry: every word of a pantry item's name is in the ingredient's ("olive oil" in "extra virgin olive oil"). */
fun inPantry(ingredient: String, pantry: List<PantryItem>): Boolean {
    val words = matchKey(ingredient).split(' ').toSet()
    if (words.isEmpty() || words == setOf("")) return false
    return pantry.any { item ->
        val need = matchKey(item.name).split(' ').filter { it.isNotEmpty() }
        need.isNotEmpty() && words.containsAll(need)
    }
}

/** What nobody buys: water, and salt and pepper to taste. Never ticked for Groceries. */
fun isStaple(ingredient: Ingredient): Boolean {
    val key = (" " + matchKey(ingredient.name) + " ").replace(" to taste ", " ").replace(" and ", " ").replace(" e ", " ").trim()
    if (key in setOf("water", "agua", "ice", "gelo", "cold water", "warm water", "agua fria", "agua morna")) return true
    return ingredient.quantity == null && key in setOf("salt", "pepper", "salt pepper", "black pepper", "salt black pepper", "sal", "pimenta", "sal pimenta", "pimenta preta")
}

// ---------------------------------------------------------------- Groceries

/** One ingredient on its way to Groceries: the recipe it is from, and whether it is ticked. */
data class GroceryPick(
    val line: String,
    val recipe: String,
    val scale: Double = 1.0,
    val selected: Boolean = true,
)

/**
 * [picks] added to the groceries: the same thing in the same unit (from another recipe, or still
 * on the list) adds up; anything new goes into its aisle.
 */
fun MealsFile.addGroceries(picks: List<GroceryPick>, newId: () -> String): MealsFile {
    var list = groceries
    for (pick in picks) {
        if (isHeading(pick.line) || pick.line.isBlank()) continue
        val ingredient = parseIngredient(pick.line)
        val quantity = ingredient.quantity?.let { (ingredient.quantityMax ?: it) * pick.scale }
        val key = matchKey(ingredient.name)
        val same = list.indexOfFirst { !it.done && matchKey(it.name) == key && it.unit == ingredient.unit }
        list = if (same >= 0) {
            val old = list[same]
            val sum = when {
                old.quantity != null && quantity != null -> old.quantity + quantity
                else -> old.quantity ?: quantity
            }
            list.toMutableList().also {
                it[same] = old.copy(
                    quantity = sum,
                    recipes = (old.recipes + pick.recipe).filter { name -> name.isNotEmpty() }.distinct(),
                )
            }
        } else {
            list + GroceryItem(
                id = newId(),
                name = ingredient.name.replaceFirstChar { it.uppercase() },
                quantity = quantity,
                unit = ingredient.unit,
                note = ingredient.note,
                aisle = aisleFor(ingredient.name).key,
                recipes = listOf(pick.recipe).filter { it.isNotEmpty() },
            )
        }
    }
    return copy(groceries = list)
}

/** A grocery typed in ("2 lemons", "milk"): read like an ingredient line. */
fun MealsFile.addTypedGrocery(text: String, newId: () -> String): MealsFile =
    addGroceries(listOf(GroceryPick(text.trim(), recipe = "")), newId)

/** The ticked groceries, gone from the list and into the pantry (once each). */
fun MealsFile.boughtToPantry(newId: () -> String): MealsFile {
    val bought = groceries.filter { it.done }
    val known = pantry.map { matchKey(it.name) }.toMutableSet()
    val added = bought.mapNotNull { item ->
        val key = matchKey(item.name)
        if (key.isEmpty() || !known.add(key)) null else PantryItem(newId(), item.name, item.aisle)
    }
    return copy(groceries = groceries.filterNot { it.done }, pantry = pantry + added)
}

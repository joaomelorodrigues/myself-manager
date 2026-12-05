package com.myself.app.meals

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.request
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.roundToInt

/*
 * A recipe from its web page. Almost every recipe site describes its recipe for search engines in
 * schema.org JSON-LD (WordPress's recipe plugins, the BBC, NYT Cooking, Portuguese sites alike):
 * that is read first. Older pages mark their HTML up with microdata (`itemprop="recipeIngredient"`)
 * instead. A page with neither still gives its title, photo and description, for the person to
 * fill in the rest.
 *
 * Every page is parsed by plain functions below, tested with saved pages.
 */

/** What a page gave: the recipe (without its id), and whether it had ingredients or directions at all. */
data class RecipeDraft(val recipe: Recipe, val complete: Boolean)

/** The page could not be reached (no connection, or it timed out). */
class NoConnection(cause: Throwable?) : Exception("No connection.", cause)

/** The site answered with an error (often a site that refuses apps). */
class SiteRefused(val status: Int) : Exception("The site answered $status.")

/** The address is not a web page (a PDF, a picture). */
class NotAPage : Exception("Not a web page.")

/** Web pages answer a phone's browser; some refuse anything else. */
const val BROWSER_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Mobile Safari/537.36"

/** Reads recipe pages with [http]. */
class RecipeReader(private val http: HttpClient) {
    /** The recipe at [raw] (an address, with or without `https://`). Throws [NoConnection], [SiteRefused] or [NotAPage]. */
    suspend fun read(raw: String): RecipeDraft {
        val url = asUrl(raw)
        val response = try {
            http.get(url) {
                header(HttpHeaders.UserAgent, BROWSER_USER_AGENT)
                header(HttpHeaders.Accept, "text/html,application/xhtml+xml,*/*;q=0.8")
                header(HttpHeaders.AcceptLanguage, "en-GB,en;q=0.9,pt-PT;q=0.8,pt;q=0.7")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw NoConnection(e)
        }
        if (!response.status.isSuccess()) throw SiteRefused(response.status.value)
        val type = response.headers[HttpHeaders.ContentType].orEmpty()
        if (type.isNotEmpty() && !type.contains("html", ignoreCase = true)) throw NotAPage()
        val finalUrl = response.request.url.toString().ifBlank { url }
        return parseRecipePage(response.bodyAsText(), finalUrl)
    }
}

// ---------------------------------------------------------------- The page

private val LD_SCRIPT = Regex("""<script[^>]*type\s*=\s*["']?application/ld\+json["']?[^>]*>([\s\S]*?)</script>""", RegexOption.IGNORE_CASE)
private val META_TAG = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
private val ATTRIBUTE = Regex("""([a-zA-Z_:.-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+))""")
private val TITLE_TAG = Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)

/** The recipe on a page from its HTML. Never fails: a page without one gives what it has, [RecipeDraft.complete] false. */
fun parseRecipePage(html: String, pageUrl: String): RecipeDraft {
    val text = if (html.length > 3_000_000) html.substring(0, 3_000_000) else html
    val metas = metaTags(text)
    fun meta(vararg keys: String): String? = keys.firstNotNullOfOrNull { metas[it] }?.let(::decodeEntities)?.trim()?.takeIf { it.isNotEmpty() }
    val site = meta("og:site_name", "application-name") ?: hostOf(pageUrl)
    val fromLd = recipeLd(text)?.let { recipeFromLd(it, pageUrl, site) }
    val recipe = fromLd ?: recipeFromMicrodata(text, pageUrl, site)
    val pageTitle = meta("og:title", "twitter:title")
        ?: TITLE_TAG.find(text)?.groupValues?.get(1)?.let(::decodeEntities)?.let(::oneLine)?.takeIf { it.isNotEmpty() }
    val base = recipe ?: Recipe(id = "", name = "")
    val filled = base.copy(
        name = base.name.ifBlank { pageTitle ?: hostOf(pageUrl) },
        image = base.image ?: meta("og:image", "og:image:url", "og:image:secure_url", "twitter:image")?.let { absoluteUrl(it, pageUrl) },
        description = base.description.ifBlank { meta("og:description", "description", "twitter:description")?.let { stripHtml(it) }.orEmpty() },
        source = base.source.ifBlank { site },
        sourceUrl = base.sourceUrl ?: pageUrl,
    )
    return RecipeDraft(filled, complete = filled.ingredients.isNotEmpty() || filled.directions.isNotEmpty())
}

/** Every `<meta>` with a property, name or itemprop: its key in lower case to its first content. */
internal fun metaTags(html: String): Map<String, String> {
    val found = linkedMapOf<String, String>()
    META_TAG.findAll(html).forEach { tag ->
        val attributes = ATTRIBUTE.findAll(tag.value).associate { m ->
            m.groupValues[1].lowercase() to (m.groups[2]?.value ?: m.groups[3]?.value ?: m.groups[4]?.value.orEmpty())
        }
        val key = (attributes["property"] ?: attributes["name"] ?: attributes["itemprop"])?.lowercase() ?: return@forEach
        val content = attributes["content"] ?: return@forEach
        if (key !in found && content.isNotBlank()) found[key] = content
    }
    return found
}

// ---------------------------------------------------------------- JSON-LD

/** The page's schema.org Recipe, looked for in lists, `@graph` and a page's `mainEntity`. */
internal fun recipeLd(html: String): JsonObject? =
    LD_SCRIPT.findAll(html).flatMap { script ->
        val body = script.groupValues[1]
            .replace("<!--", "").replace("-->", "")
            .replace("/* <![CDATA[ */", "").replace("/* ]]> */", "")
            .replace("<![CDATA[", "").replace("]]>", "")
            .trim()
        flatten(parseJson(body) ?: parseJson(escapeControls(body)))
    }.firstOrNull { isRecipe(it) }

/**
 * [json] with the raw line breaks and tabs inside its strings escaped: many pages write a recipe's
 * steps with real line breaks, which JSON does not allow there. Outside strings they stay.
 */
internal fun escapeControls(json: String): String {
    val out = StringBuilder(json.length + 16)
    var inString = false
    var escaped = false
    for (ch in json) {
        when {
            escaped -> {
                out.append(ch)
                escaped = false
            }
            inString && ch == '\\' -> {
                out.append(ch)
                escaped = true
            }
            ch == '"' -> {
                out.append(ch)
                inString = !inString
            }
            inString && ch == '\n' -> out.append("\\n")
            inString && ch == '\r' -> Unit
            inString && ch == '\t' -> out.append(' ')
            else -> out.append(ch)
        }
    }
    return out.toString()
}

private fun flatten(element: JsonElement?, depth: Int = 0): List<JsonObject> {
    if (depth > 6) return emptyList()
    return when (element) {
        is JsonArray -> element.flatMap { flatten(it, depth + 1) }
        is JsonObject -> listOf(element) +
            flatten(element["@graph"], depth + 1) +
            flatten(element["mainEntity"], depth + 1) +
            (element["mainEntityOfPage"] as? JsonObject).let { flatten(it, depth + 1) }
        else -> emptyList()
    }
}

/** Its `@type` is Recipe, alone or among others ("schema:Recipe", ["Recipe", "NewsArticle"]). */
private fun isRecipe(ld: JsonObject): Boolean {
    val types = when (val type = ld["@type"]) {
        is JsonArray -> type.mapNotNull { it.str }
        else -> listOfNotNull(type.str)
    }
    return types.any { it.lowercase().substringAfterLast('/').substringAfterLast(':') == "recipe" }
}

private fun recipeFromLd(ld: JsonObject, pageUrl: String, site: String): Recipe {
    val prep = durationMinutes(ld["prepTime"].str)
    val cook = durationMinutes(ld["cookTime"].str)
    val total = durationMinutes(ld["totalTime"].str)
    return Recipe(
        id = "",
        name = ld["name"].str?.let(::decodeEntities)?.let(::oneLine).orEmpty(),
        description = stripHtml(ld["description"].str).orEmpty(),
        ingredients = ingredientLines(ld["recipeIngredient"] ?: ld["ingredients"]),
        directions = instructionLines(ld["recipeInstructions"]),
        servings = yieldText(ld["recipeYield"] ?: ld["yield"]),
        prepMinutes = prep,
        cookMinutes = cook,
        totalMinutes = total,
        categories = (strings(ld["recipeCategory"]) + strings(ld["recipeCuisine"]))
            .flatMap { it.split(',') }
            .map { decodeEntities(it).trim().replaceFirstChar { ch -> ch.uppercase() } }
            .filter { it.length in 2..30 }
            .distinctBy { it.lowercase() }
            .take(6),
        nutrition = nutritionText(ld["nutrition"]),
        source = (ld["publisher"]["name"].str ?: ld["publisher"].arr?.firstOrNull()["name"].str)?.let(::decodeEntities) ?: site,
        sourceUrl = pageUrl,
        image = imageOf(ld["image"])?.let { absoluteUrl(it, pageUrl) },
    )
}

/** The ingredients: a list of lines, or one text with a line each. */
internal fun ingredientLines(element: JsonElement?): List<String> {
    val raw = when (element) {
        is JsonArray -> element.flatMap { item ->
            when (item) {
                is JsonObject -> listOfNotNull(item["text"].str ?: item["name"].str)
                else -> listOfNotNull(item.str)
            }
        }
        else -> element.str?.split('\n').orEmpty()
    }
    return raw.mapNotNull { stripHtml(it)?.let(::oneLine) }.filter { it.isNotEmpty() }.dedupeAdjacent()
}

private val NUMBERED_STEP = Regex("""(?:^|\s)(?:step\s*)?\d{1,2}[.)]\s+""", RegexOption.IGNORE_CASE)

/**
 * The directions as steps: plain text (with `<li>`s or line breaks), a list of texts, HowToSteps,
 * and HowToSections, each section's name as a heading ("For the sauce:") before its steps.
 */
internal fun instructionLines(element: JsonElement?): List<String> = when (element) {
    null, is JsonNull -> emptyList()
    is JsonPrimitive -> textSteps(element.str.orEmpty())
    is JsonArray -> element.flatMap { instructionLines(it) }
    is JsonObject -> {
        val type = (element["@type"].arr?.firstOrNull() ?: element["@type"]).str.orEmpty().lowercase()
        val children = element["itemListElement"]
        when {
            type.endsWith("howtosection") || (children != null && type != "howtostep") -> {
                val heading = element["name"].str?.let(::decodeEntities)?.let(::oneLine)?.trimEnd(':')?.takeIf { it.isNotEmpty() }
                listOfNotNull(heading?.let { "$it:" }) + instructionLines(children)
            }
            else -> textSteps(element["text"].str ?: element["name"].str ?: element["description"].str.orEmpty())
        }
    }
}

/** One text of directions as steps: its `<li>`s, its paragraphs, else its numbered steps ("1. … 2. …"). */
private fun textSteps(text: String): List<String> {
    if (text.isBlank()) return emptyList()
    val items = Regex("""<li[^>]*>([\s\S]*?)</li>""", RegexOption.IGNORE_CASE).findAll(text).map { it.groupValues[1] }.toList()
    val parts = items.ifEmpty { stripHtml(text)?.split('\n').orEmpty() }
    val lines = parts.mapNotNull { stripHtml(it)?.let(::oneLine) }.filter { it.isNotEmpty() }
    if (lines.size == 1 && NUMBERED_STEP.findAll(lines[0]).count() >= 2) {
        return lines[0].split(NUMBERED_STEP).map { it.trim() }.filter { it.isNotEmpty() }
    }
    return lines.dedupeAdjacent()
}

/** "4 servings", "Makes 12 cookies": the most telling of the page's yields; a bare number as servings. */
internal fun yieldText(element: JsonElement?): String {
    val all = when (element) {
        is JsonArray -> element.mapNotNull { it.str }
        else -> listOfNotNull(element.str)
    }.map { oneLine(decodeEntities(it)) }.filter { it.isNotEmpty() }
    val best = all.firstOrNull { text -> text.any { it.isLetter() } } ?: all.firstOrNull() ?: return ""
    return if (best.all { it.isDigit() }) "$best servings" else best
}

private val NUTRIENTS = listOf(
    "calories" to "Calories",
    "proteinContent" to "Protein",
    "carbohydrateContent" to "Carbohydrates",
    "sugarContent" to "Sugar",
    "fatContent" to "Fat",
    "saturatedFatContent" to "Saturated fat",
    "fiberContent" to "Fibre",
    "sodiumContent" to "Sodium",
    "servingSize" to "Serving",
)

/** The page's nutrition, one "Calories: 420 kcal" per line. */
internal fun nutritionText(element: JsonElement?): String {
    val obj = (element as? JsonObject) ?: (element as? JsonArray)?.firstOrNull() as? JsonObject ?: return ""
    return NUTRIENTS.mapNotNull { (key, label) -> obj[key].str?.let { "$label: ${oneLine(decodeEntities(it))}" } }.joinToString("\n")
}

/** `image` as a string, a list, or an ImageObject with a `url`. */
private fun imageOf(element: JsonElement?): String? = when (element) {
    is JsonPrimitive -> element.str
    is JsonArray -> element.firstNotNullOfOrNull { imageOf(it) }
    is JsonObject -> element["url"].str ?: element["contentUrl"].str
    else -> null
}

private fun strings(element: JsonElement?): List<String> = when (element) {
    is JsonArray -> element.mapNotNull { it.str }
    else -> listOfNotNull(element.str)
}

private val ISO_DURATION = Regex(
    """^P(?:(\d+(?:\.\d+)?)D)?(?:T(?:(\d+(?:\.\d+)?)H)?(?:(\d+(?:\.\d+)?)M)?(?:(\d+(?:\.\d+)?)S)?)?$""",
    RegexOption.IGNORE_CASE,
)

/** An ISO 8601 duration ("PT1H30M", "P0DT0H45M") or plain words ("1 hour 30 mins") in minutes; null for none or zero. */
internal fun durationMinutes(text: String?): Int? {
    val clean = text?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val iso = ISO_DURATION.find(clean.replace(" ", ""))
    val minutes = if (iso != null) {
        val (days, hours, mins, secs) = (1..4).map { iso.groupValues[it].toDoubleOrNull() ?: 0.0 }
        days * 24 * 60 + hours * 60 + mins + secs / 60
    } else {
        durationsIn(clean).sumOf { it.seconds } / 60.0
    }
    return minutes.roundToInt().takeIf { it > 0 }
}

// ---------------------------------------------------------------- Microdata

private val ITEMPROP = """itemprop\s*=\s*["'](?:%s)["']"""

/** The text of each element marked `itemprop` [names] (`recipeIngredient|ingredients`). */
private fun itemprops(html: String, names: String): List<String> =
    Regex("""<(\w+)[^>]*${ITEMPROP.replace("%s", names)}[^>]*>([\s\S]*?)</\1>""", RegexOption.IGNORE_CASE)
        .findAll(html).map { it.groupValues[2] }.toList()

/** A page marked up with microdata: its ingredients and directions, or null when it has neither. */
private fun recipeFromMicrodata(html: String, pageUrl: String, site: String): Recipe? {
    val ingredients = itemprops(html, "recipeIngredient|ingredients").mapNotNull { stripHtml(it)?.let(::oneLine) }.filter { it.isNotEmpty() }
    val directions = itemprops(html, "recipeInstructions").flatMap { textSteps(it) }
    if (ingredients.isEmpty() && directions.isEmpty()) return null
    val metas = metaTags(html)
    val name = itemprops(html, "name").firstNotNullOfOrNull { stripHtml(it)?.let(::oneLine)?.takeIf { text -> text.isNotEmpty() } }
    return Recipe(
        id = "",
        name = name.orEmpty(),
        ingredients = ingredients.dedupeAdjacent(),
        directions = directions,
        servings = (metas["recipeyield"] ?: itemprops(html, "recipeYield").firstOrNull()?.let { stripHtml(it) })?.let(::oneLine).orEmpty(),
        prepMinutes = durationMinutes(metas["preptime"]),
        cookMinutes = durationMinutes(metas["cooktime"]),
        totalMinutes = durationMinutes(metas["totaltime"]),
        source = site,
        sourceUrl = pageUrl,
    )
}

// ---------------------------------------------------------------- Text and addresses

private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

internal fun parseJson(text: String): JsonElement? = runCatching { lenientJson.parseToJsonElement(text) }.getOrNull()

internal operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)

internal val JsonElement?.arr: JsonArray? get() = this as? JsonArray

/** A non-blank string (a number is taken as its digits). */
internal val JsonElement?.str: String?
    get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.trim()?.takeIf { it.isNotEmpty() }

private fun List<String>.dedupeAdjacent(): List<String> = filterIndexed { index, line -> index == 0 || this[index - 1] != line }

/** Spaces and line breaks as single spaces. */
internal fun oneLine(text: String): String = text.replace(Regex("""\s+"""), " ").trim()

/** Plain text from a bit of HTML: line breaks kept, tags dropped, entities read, spaces tidied. */
internal fun stripHtml(text: String?): String? {
    if (text.isNullOrBlank()) return null
    val plain = text
        .replace(Regex("""<br\s*/?>\r?\n?|</p>\s*<p[^>]*>|</li>\s*<li[^>]*>""", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("""<(script|style)[^>]*>[\s\S]*?</\1>""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""<[^>]+>"""), "")
    // Some pages encode twice ("&amp;#39;").
    return decodeEntities(decodeEntities(plain))
        .replace('\u00A0', ' ')
        .lines()
        .joinToString("\n") { it.replace(Regex("""[ \t]+"""), " ").trim() }
        .replace(Regex("""\n{3,}"""), "\n\n")
        .trim()
        .takeIf { it.isNotEmpty() }
}

private val ENTITY = Regex("""&(#x[0-9a-fA-F]+|#\d+|[a-zA-Z]+);""")
private val NAMED = mapOf(
    "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
    "hellip" to "…", "mdash" to "—", "ndash" to "–", "rsquo" to "’", "lsquo" to "‘", "rdquo" to "”", "ldquo" to "“",
    "eacute" to "é", "aacute" to "á", "iacute" to "í", "oacute" to "ó", "uacute" to "ú", "ccedil" to "ç",
    "atilde" to "ã", "otilde" to "õ", "acirc" to "â", "ecirc" to "ê", "ocirc" to "ô", "agrave" to "à",
    "Eacute" to "É", "Aacute" to "Á", "Ccedil" to "Ç", "Atilde" to "Ã", "Otilde" to "Õ",
    "deg" to "°", "frac12" to "½", "frac14" to "¼", "frac34" to "¾", "times" to "×", "middot" to "·",
    "copy" to "©", "reg" to "®", "trade" to "™", "egrave" to "è", "uuml" to "ü", "ouml" to "ö", "auml" to "ä",
)

/** `&amp;`, `&#39;`, `&#x27;` and the common named entities as the characters they stand for. */
internal fun decodeEntities(text: String): String = ENTITY.replace(text) { match ->
    val name = match.groupValues[1]
    when {
        name.startsWith("#x") || name.startsWith("#X") -> name.drop(2).toIntOrNull(16)?.let(::codePointString)
        name.startsWith("#") -> name.drop(1).toIntOrNull()?.let(::codePointString)
        else -> NAMED[name] ?: NAMED[name.lowercase()]
    } ?: match.value
}

private fun codePointString(code: Int): String? = when {
    code < 0 || code > 0x10FFFF -> null
    code < 0x10000 -> code.toChar().toString()
    else -> {
        val v = code - 0x10000
        charArrayOf((0xD800 + (v shr 10)).toChar(), (0xDC00 + (v and 0x3FF)).toChar()).concatToString()
    }
}

/** "//cdn/x.jpg" and "/x.jpg" made whole against the page's address. */
internal fun absoluteUrl(src: String, pageUrl: String): String {
    val clean = decodeEntities(src.trim())
    val scheme = pageUrl.substringBefore("://", "https")
    return when {
        clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true) -> clean
        clean.startsWith("//") -> "$scheme:$clean"
        clean.startsWith("/") -> "$scheme://${pageUrl.substringAfter("://").substringBefore('/')}$clean"
        else -> pageUrl.substringBeforeLast('/') + "/" + clean
    }
}

private val URL_IN_TEXT = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
private val BARE_DOMAIN = Regex("""^(?:www\.)?[a-z0-9-]+(?:\.[a-z0-9-]+)+(?:/\S*)?$""", RegexOption.IGNORE_CASE)

/** The first address in shared or pasted text ("Look at this! https://…"). */
fun firstUrl(text: String): String? = URL_IN_TEXT.find(text)?.value?.trimEnd('.', ',', ')', '!', '?')

/** Text that is an address: with its scheme, or a bare domain ("bbcgoodfood.com/recipes/…"). */
fun isLink(text: String): Boolean {
    val clean = text.trim()
    return firstUrl(clean) == clean || (' ' !in clean && BARE_DOMAIN.matches(clean))
}

/** [raw] as an address with its scheme. */
fun asUrl(raw: String): String {
    val clean = firstUrl(raw) ?: raw.trim()
    return if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) clean else "https://$clean"
}

/** "www.bbcgoodfood.com" → "bbcgoodfood.com". */
fun hostOf(url: String): String = url.substringAfter("://").substringBefore('/').substringBefore('?').removePrefix("www.")

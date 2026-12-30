package com.myselfmanager.app.lists

import com.myselfmanager.app.web.COMMON_ENTITIES
import com.myselfmanager.app.web.absoluteUrl
import com.myselfmanager.app.web.arr
import com.myselfmanager.app.web.decodeEntities
import com.myselfmanager.app.web.get
import com.myselfmanager.app.web.jsonLdScripts
import com.myselfmanager.app.web.metaTags
import com.myselfmanager.app.web.oneLine
import com.myselfmanager.app.web.parseJson
import com.myselfmanager.app.web.str
import com.myselfmanager.app.web.stripHtml
import com.myselfmanager.app.web.titleTag
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/*
 * A link preview from any web page, like a chat app makes one: the schema.org JSON-LD that film,
 * book and shop pages carry first (it names the director or author and has the tall poster), then
 * the Open Graph and Twitter tags, then the page's <title>.
 */

private val YEAR_AT_END = Regex("""^(.*\S)\s*\((\d{4})\)$""")

/** The schema.org types worth a card, before any other thing a page describes about itself. */
private val MEDIA_TYPES = mapOf(
    "movie" to ListKind.FILMS,
    "tvseries" to ListKind.SERIES,
    "tvseason" to ListKind.SERIES,
    "book" to ListKind.BOOKS,
    "videogame" to ListKind.GAMES,
    "musicalbum" to ListKind.MUSIC,
    "musicrecording" to ListKind.MUSIC,
)

/** Things a page says about the site itself, never about what the link is. */
private val SITE_TYPES = setOf("website", "organization", "breadcrumblist", "webpage", "searchaction", "person", "imageobject", "sitenavigationelement")

private val OG_TYPES = mapOf(
    "video.movie" to ListKind.FILMS,
    "video.tv_show" to ListKind.SERIES,
    "video.episode" to ListKind.SERIES,
    "books.book" to ListKind.BOOKS,
    "book" to ListKind.BOOKS,
    "music.album" to ListKind.MUSIC,
    "game" to ListKind.GAMES,
)

/** The preview of the page at [pageUrl] from its HTML. Null when it has no title at all. */
internal fun parsePage(html: String, pageUrl: String): Hit? {
    val text = if (html.length > 2_000_000) html.substring(0, 2_000_000) else html
    val metas = metaTags(text)
    val ld = jsonLd(text)
    fun meta(vararg keys: String): String? = keys.firstNotNullOfOrNull { metas[it] }?.let(::decode)?.trim()?.takeIf { it.isNotEmpty() }

    var title = ld["name"].str?.let(::decode)
        ?: meta("og:title", "twitter:title")
        ?: titleTag(text)?.let(::decode)?.trim()?.takeIf { it.isNotEmpty() }
        ?: return null
    var year = ldYear(ld) ?: yearIn(meta("video:release_date", "music:release_date", "book:release_date", "og:release_date"))
    // Letterboxd and many others: "Dune: Part Two (2024)".
    YEAR_AT_END.find(title)?.let { match ->
        title = match.groupValues[1]
        if (year == null) year = match.groupValues[2].toInt()
    }
    val image = ldImage(ld) ?: meta("og:image", "og:image:url", "og:image:secure_url", "twitter:image", "twitter:image:src")
    val type = ldType(ld)
    val kind = type?.let { MEDIA_TYPES[it] } ?: meta("og:type")?.lowercase()?.let { OG_TYPES[it] }
    return Hit(
        oneLine(title),
        SiteRecord(
            source = SOURCE_LINK,
            url = pageUrl,
            image = image?.let { absoluteUrl(it, pageUrl, COMMON_ENTITIES) },
            year = year,
            subtitle = ldPeople(ld) ?: meta("og:site_name") ?: hostOf(pageUrl),
            synopsis = (ld["description"].str?.let(::decode) ?: meta("og:description", "twitter:description", "description"))
                ?.let { plainText(it) },
            genres = ldStrings(ld["genre"]).take(4),
        ),
        kind,
    )
}

/**
 * The JSON-LD object about the page's subject: a film, series, book, game or album first, else the
 * first thing with a name that is not the site itself. Looks inside lists and `@graph`; in a page's
 * `mainEntity` only for the former, since it is as often a question or a person.
 */
internal fun jsonLd(html: String): JsonObject? {
    val candidates = jsonLdScripts(html).flatMap { flatten(parseJson(it)) }.toList()
    return candidates.flatMap { listOf(it) + flatten(it["mainEntity"]) }.firstOrNull { ldType(it) in MEDIA_TYPES }
        ?: candidates.firstOrNull { ldType(it)?.let { type -> type in SITE_TYPES } != true && it["name"].str != null }
}

private fun flatten(element: JsonElement?): List<JsonObject> = when (element) {
    is JsonArray -> element.flatMap { flatten(it) }
    is JsonObject -> listOf(element) + flatten(element["@graph"])
    else -> emptyList()
}

/** The first `@type`, in lower case and without its vocabulary ("https://schema.org/Movie" is "movie"). */
private fun ldType(ld: JsonElement?): String? =
    (ld["@type"].arr?.firstOrNull() ?: ld["@type"]).str?.lowercase()?.substringAfterLast('/')?.substringAfterLast(':')

private fun ldYear(ld: JsonElement?): Int? =
    listOf("datePublished", "dateCreated", "startDate", "copyrightYear", "uploadDate").firstNotNullOfOrNull { yearIn(ld[it].str) }
        ?: yearIn(ld["releasedEvent"].arr?.firstOrNull()["startDate"].str)

/** `image` as a string, a list, or an object with a `url`. */
private fun ldImage(ld: JsonElement?): String? {
    fun pick(element: JsonElement?): String? = when (element) {
        is JsonPrimitive -> element.str
        is JsonArray -> element.firstNotNullOfOrNull { pick(it) }
        is JsonObject -> element["url"].str ?: element["contentUrl"].str
        else -> null
    }
    return pick(ld["image"])
}

/** The director, author or artist: up to two names. */
private fun ldPeople(ld: JsonElement?): String? {
    for (field in listOf("director", "author", "byArtist", "creator")) {
        val names = when (val value = ld[field]) {
            is JsonArray -> value.mapNotNull { it["name"].str ?: it.str }
            is JsonObject -> listOfNotNull(value["name"].str)
            is JsonPrimitive -> listOfNotNull(value.str)
            else -> emptyList()
        }
        if (names.isNotEmpty()) return names.take(2).joinToString(", ") { decode(it) }
    }
    return null
}

private fun ldStrings(element: JsonElement?): List<String> = when (element) {
    is JsonArray -> element.mapNotNull { it.str }
    is JsonPrimitive -> listOfNotNull(element.str)
    else -> emptyList()
}

/** Entities as Lists has always read them: the common named ones only. */
private fun decode(text: String): String = decodeEntities(text, COMMON_ENTITIES)

/**
 * Plain text from a site's bit of HTML (a synopsis) as Lists has always read it: the common named
 * entities only, and without [stripHtml]'s thorough reading of a whole page.
 */
internal fun plainText(html: String?): String? = stripHtml(html, COMMON_ENTITIES, thorough = false)

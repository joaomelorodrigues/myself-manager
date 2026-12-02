package com.myself.app.lists

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/*
 * A link preview from any web page, like a chat app makes one: the schema.org JSON-LD that film,
 * book and shop pages carry first (it names the director or author and has the tall poster), then
 * the Open Graph and Twitter tags, then the page's <title>.
 */

private val META_TAG = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
private val ATTRIBUTE = Regex("""([a-zA-Z_:.-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+))""")
private val LD_SCRIPT = Regex("""<script[^>]*type\s*=\s*["']?application/ld\+json["']?[^>]*>([\s\S]*?)</script>""", RegexOption.IGNORE_CASE)
private val TITLE_TAG = Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)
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
    fun meta(vararg keys: String): String? = keys.firstNotNullOfOrNull { metas[it] }?.let(::decodeEntities)?.trim()?.takeIf { it.isNotEmpty() }

    var title = ld["name"].str?.let(::decodeEntities)
        ?: meta("og:title", "twitter:title")
        ?: TITLE_TAG.find(text)?.groupValues?.get(1)?.let(::decodeEntities)?.trim()?.takeIf { it.isNotEmpty() }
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
        title.replace(Regex("""\s+"""), " ").trim(),
        SiteRecord(
            source = SOURCE_LINK,
            url = pageUrl,
            image = image?.let { absoluteUrl(it, pageUrl) },
            year = year,
            subtitle = ldPeople(ld) ?: meta("og:site_name") ?: hostOf(pageUrl),
            synopsis = (ld["description"].str?.let(::decodeEntities) ?: meta("og:description", "twitter:description", "description"))
                ?.let { stripHtml(it) },
            genres = ldStrings(ld["genre"]).take(4),
        ),
        kind,
    )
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

/**
 * The JSON-LD object about the page's subject: a film, series, book, game or album first, else the
 * first thing with a name that is not the site itself. Looks inside lists and `@graph`.
 */
internal fun jsonLd(html: String): JsonObject? {
    val candidates = LD_SCRIPT.findAll(html).flatMap { script ->
        val body = script.groupValues[1]
            .replace("/* <![CDATA[ */", "").replace("/* ]]> */", "")
            .replace("<![CDATA[", "").replace("]]>", "")
            .trim()
        flatten(parseJson(body))
    }.toList()
    return candidates.firstOrNull { ldType(it)?.let { type -> type in MEDIA_TYPES } == true }
        ?: candidates.firstOrNull { ldType(it)?.let { type -> type in SITE_TYPES } != true && it["name"].str != null }
}

private fun flatten(element: JsonElement?): List<JsonObject> = when (element) {
    is JsonArray -> element.flatMap { flatten(it) }
    is JsonObject -> listOf(element) + flatten(element["@graph"])
    else -> emptyList()
}

/** The first `@type`, in lower case ("movie"). */
private fun ldType(ld: JsonElement?): String? = (ld["@type"].arr?.firstOrNull() ?: ld["@type"]).str?.lowercase()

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
        if (names.isNotEmpty()) return names.take(2).joinToString(", ") { decodeEntities(it) }
    }
    return null
}

private fun ldStrings(element: JsonElement?): List<String> = when (element) {
    is JsonArray -> element.mapNotNull { it.str }
    is JsonPrimitive -> listOfNotNull(element.str)
    else -> emptyList()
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

private val ENTITY = Regex("""&(#x[0-9a-fA-F]+|#\d+|[a-zA-Z]+);""")
private val NAMED = mapOf(
    "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
    "hellip" to "…", "mdash" to "—", "ndash" to "–", "rsquo" to "’", "lsquo" to "‘", "rdquo" to "”", "ldquo" to "“",
    "eacute" to "é", "aacute" to "á", "iacute" to "í", "oacute" to "ó", "uacute" to "ú", "ccedil" to "ç",
    "atilde" to "ã", "otilde" to "õ", "acirc" to "â", "ecirc" to "ê", "ocirc" to "ô", "agrave" to "à",
    "copy" to "©", "reg" to "®", "middot" to "·",
)

/** `&amp;`, `&#39;`, `&#x27;` and the common named entities as the characters they stand for. */
internal fun decodeEntities(text: String): String = ENTITY.replace(text) { match ->
    val name = match.groupValues[1]
    when {
        name.startsWith("#x") || name.startsWith("#X") -> name.drop(2).toIntOrNull(16)?.let(::codePointString)
        name.startsWith("#") -> name.drop(1).toIntOrNull()?.let(::codePointString)
        else -> NAMED[name.lowercase()]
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

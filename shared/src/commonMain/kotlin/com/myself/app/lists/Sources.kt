package com.myself.app.lists

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.decodeURLPart
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/*
 * The public sites a collection searches, and what a pasted link turns into. None of them needs an
 * account: AniList (anime), TVmaze (series), Wikipedia (films, games, anything), Open Library
 * (books), Deezer (albums) and the Steam store (games). A TMDB key, when the person pastes one,
 * replaces TVmaze and Wikipedia for films and series, with Portuguese titles. Any other link is
 * read like a link preview: its JSON-LD and Open Graph tags (see LinkMeta.kt).
 *
 * Every answer is parsed by a plain function below, tested with saved answers of each site.
 */

/** A search result or an opened link: what it is called, what its site says and, for a link, the kind it looks like. */
data class Hit(val title: String, val record: SiteRecord, val kind: ListKind? = null)

/** No site could be reached (no connection, or it timed out). */
class NoConnection(cause: Throwable?) : Exception("Sem ligação.", cause)

/** The site answered with an error. */
class SourceFailed(val status: Int) : Exception("O site respondeu $status.")

/** What the APIs see. Wikipedia asks for a name that says what the client is; nothing personal. */
const val API_USER_AGENT = "Myself/1.0 (app pessoal; listas)"

/** Web pages and image hosts answer a phone's browser; some refuse anything else. */
const val BROWSER_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Mobile Safari/537.36"

private const val MAX_RESULTS = 12

class Sources(
    private val http: HttpClient,
    private val tmdbKey: () -> String? = { null },
) {
    /** What [kind]'s sites find for [query]. Throws [NoConnection] when none of them answered. */
    suspend fun search(kind: ListKind, query: String): List<Hit> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val key = tmdbKey()
        return when (kind) {
            ListKind.FILMS -> if (key != null) tmdbSearch(key, q, tv = false) else merge(fill = true, { wiki("pt", q, "Info/Filme") }, { wiki("en", q, "Infobox film") })
            ListKind.SERIES -> if (key != null) tmdbSearch(key, q, tv = true) else tvmazeSearch(q)
            ListKind.ANIME -> anilistSearch(q)
            ListKind.BOOKS -> openLibrarySearch(q)
            ListKind.GAMES -> merge(fill = false, { wiki("en", q, "Infobox video game") }, { steamSearch(q) })
            ListKind.MUSIC -> deezerSearch(q)
            ListKind.OTHER -> merge(fill = true, { wiki("pt", q, null) }, { wiki("en", q, null) })
        }.take(MAX_RESULTS)
    }

    /**
     * What a link is. Addresses of the known sites go to their API (an IMDb film through Wikidata or
     * TMDB, since IMDb refuses apps); any other page is read for its preview tags. Null when the page
     * could not be read.
     */
    suspend fun link(raw: String): Hit? {
        val url = asUrl(raw)
        val known = runCatching { knownSite(url) }.getOrElse { if (it is CancellationException) throw it else null }
        if (known != null) return known.copy(kind = known.kind ?: kindOfLink(url))
        val page = getResponse(url, browser = true)
        if (!page.status.isSuccess()) return null
        val type = page.headers[HttpHeaders.ContentType].orEmpty()
        if (type.isNotEmpty() && !type.contains("html", ignoreCase = true)) return null
        return parsePage(page.bodyAsText(), url)?.let { it.copy(kind = it.kind ?: kindOfLink(url)) }
    }

    /** Fills in what a search result leaves out (the synopsis, the year, the episodes) once it is added. */
    suspend fun complete(hit: Hit): Hit {
        val record = hit.record
        val more: SiteRecord? = when (record.source) {
            SOURCE_TVMAZE -> parseTvmazeShow(getText("https://api.tvmaze.com/shows/${record.sourceId}?embed=episodes"))?.record
            SOURCE_TMDB_MOVIE, SOURCE_TMDB_SERIES -> tmdbKey()?.let { tmdbDetails(it, record.sourceId, record.source == SOURCE_TMDB_SERIES) }?.record
            SOURCE_OPENLIBRARY -> parseOpenLibraryWork(getText("https://openlibrary.org/works/${record.sourceId}.json"))
            SOURCE_DEEZER -> parseDeezerAlbum(getText("https://api.deezer.com/album/${record.sourceId}"))?.record
            SOURCE_STEAM -> steamDetails(record.sourceId)?.record
            else -> null
        }
        return if (more == null) hit else hit.copy(record = record.mergedWith(more))
    }

    /** The record again, from its site, for "Atualizar ficha". Null when the site no longer has it. */
    suspend fun refetch(record: SiteRecord): Hit? {
        val found = when (record.source) {
            SOURCE_ANILIST -> anilistById(record.sourceId.toIntOrNull() ?: return null, mal = false)
            SOURCE_TVMAZE -> parseTvmazeShow(getText("https://api.tvmaze.com/shows/${record.sourceId}?embed=episodes"))
            SOURCE_TMDB_MOVIE, SOURCE_TMDB_SERIES -> tmdbKey()?.let { tmdbDetails(it, record.sourceId, record.source == SOURCE_TMDB_SERIES) }
            SOURCE_WIKIPEDIA -> wikiPage(record.sourceId.substringBefore(':'), pageId = record.sourceId.substringAfter(':'))
            SOURCE_STEAM -> steamDetails(record.sourceId)
            SOURCE_DEEZER -> parseDeezerAlbum(getText("https://api.deezer.com/album/${record.sourceId}"))
            SOURCE_OPENLIBRARY -> parseOpenLibraryWorkFull(getText("https://openlibrary.org/works/${record.sourceId}.json"), record.sourceId)
            else -> record.url?.let { link(it) }
        } ?: return null
        return complete(found)
    }

    // ------------------------------------------------------------ Known addresses

    private suspend fun knownSite(url: String): Hit? {
        val host = hostOf(url)
        fun match(pattern: String): MatchResult? = Regex(pattern, RegexOption.IGNORE_CASE).find(url)
        return when {
            host.endsWith("anilist.co") -> match("""anilist\.co/anime/(\d+)""")?.let { anilistById(it.groupValues[1].toInt(), mal = false) }
            host.endsWith("myanimelist.net") -> match("""myanimelist\.net/anime/(\d+)""")?.let { anilistById(it.groupValues[1].toInt(), mal = true) }
            host.endsWith("tvmaze.com") -> match("""tvmaze\.com/shows/(\d+)""")?.let {
                parseTvmazeShow(getText("https://api.tvmaze.com/shows/${it.groupValues[1]}?embed=episodes"))
            }
            host.endsWith("themoviedb.org") -> {
                val key = tmdbKey() ?: return null
                match("""themoviedb\.org/(movie|tv)/(\d+)""")?.let { tmdbDetails(key, it.groupValues[2], tv = it.groupValues[1] == "tv") }
            }
            host.endsWith("imdb.com") -> match("""imdb\.com/(?:[a-z-]+/)?title/(tt\d+)""")?.let { imdb(it.groupValues[1]) }
            host.endsWith("wikipedia.org") -> match("""([a-z-]+)(?:\.m)?\.wikipedia\.org/wiki/([^?#]+)""")?.let {
                wikiPage(it.groupValues[1], title = it.groupValues[2].decodeURLPart().replace('_', ' '))
            }
            host.endsWith("steampowered.com") -> match("""/app/(\d+)""")?.let { steamDetails(it.groupValues[1]) }
            host.endsWith("deezer.com") -> match("""deezer\.com/(?:[a-z]{2}/)?album/(\d+)""")?.let {
                parseDeezerAlbum(getText("https://api.deezer.com/album/${it.groupValues[1]}"))
            }
            host.endsWith("openlibrary.org") -> match("""/works/(OL\d+W)""")?.let { work ->
                val id = work.groupValues[1]
                val text = getText("https://openlibrary.org/works/$id.json")
                parseOpenLibraryWorkFull(text, id)
            }
            else -> null
        }
    }

    /** An IMDb title: through TMDB with a key, otherwise through Wikidata to its Wikipedia page. */
    private suspend fun imdb(id: String): Hit? {
        tmdbKey()?.let { key ->
            val text = getText("https://api.themoviedb.org/3/find/$id") {
                tmdbAuth(key)
                parameter("external_source", "imdb_id")
                parameter("language", "pt-PT")
            }
            return parseTmdbFind(text)
        }
        val search = getText("https://www.wikidata.org/w/api.php") {
            parameter("action", "query")
            parameter("list", "search")
            parameter("srsearch", "haswbstatement:P345=$id")
            parameter("srlimit", 1)
            parameter("format", "json")
        }
        val qid = parseJson(search)["query"]["search"].arr?.firstOrNull()["title"].str ?: return null
        val links = getText("https://www.wikidata.org/w/api.php") {
            parameter("action", "wbgetentities")
            parameter("ids", qid)
            parameter("props", "sitelinks")
            parameter("sitefilter", "ptwiki|enwiki")
            parameter("format", "json")
        }
        val sitelinks = parseJson(links)["entities"][qid]["sitelinks"]
        val pt = sitelinks["ptwiki"]["title"].str
        val en = sitelinks["enwiki"]["title"].str
        return when {
            pt != null -> wikiPage("pt", title = pt)
            en != null -> wikiPage("en", title = en)
            else -> null
        }?.let { it.copy(record = it.record.copy(url = "https://www.imdb.com/title/$id/")) }
    }

    // ------------------------------------------------------------ Sites

    private suspend fun wiki(lang: String, q: String, template: String?): List<Hit> {
        val text = getText("https://$lang.wikipedia.org/w/api.php") {
            parameter("generator", "search")
            parameter("gsrsearch", if (template != null) "$q hastemplate:\"$template\"" else q)
            parameter("gsrnamespace", 0)
            parameter("gsrlimit", 8)
            wikiProps()
        }
        return parseWikipedia(text, lang)
    }

    private suspend fun wikiPage(lang: String, title: String? = null, pageId: String? = null): Hit? {
        val text = getText("https://$lang.wikipedia.org/w/api.php") {
            if (pageId != null) parameter("pageids", pageId) else parameter("titles", title)
            parameter("redirects", 1)
            wikiProps()
        }
        return parseWikipedia(text, lang).firstOrNull()
    }

    private fun HttpRequestBuilder.wikiProps() {
        parameter("action", "query")
        parameter("prop", "pageimages|description|info|extracts")
        parameter("piprop", "thumbnail")
        parameter("pithumbsize", 500)
        // Film posters and game covers are not free images: without this Wikipedia leaves them out.
        parameter("pilicense", "any")
        parameter("inprop", "url")
        parameter("exintro", 1)
        parameter("explaintext", 1)
        parameter("exsentences", 3)
        parameter("exlimit", "max")
        parameter("format", "json")
        parameter("formatversion", 2)
    }

    private suspend fun anilistSearch(q: String): List<Hit> =
        parseAniList(anilist("query (\$q: String) { Page(perPage: 10) { media(search: \$q, type: ANIME, isAdult: false, sort: SEARCH_MATCH) { $ANILIST_FIELDS } } }") { put("q", q) })

    private suspend fun anilistById(id: Int, mal: Boolean): Hit? {
        val field = if (mal) "idMal" else "id"
        return parseAniList(anilist("query (\$id: Int) { Media($field: \$id, type: ANIME) { $ANILIST_FIELDS } }") { put("id", id) }).firstOrNull()
    }

    private suspend fun anilist(query: String, variables: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): String {
        val body = buildJsonObject {
            put("query", query)
            putJsonObject("variables", variables)
        }.toString()
        val response = request {
            http.post("https://graphql.anilist.co") {
                header(HttpHeaders.UserAgent, API_USER_AGENT)
                header(HttpHeaders.Accept, "application/json")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }
        if (!response.status.isSuccess()) throw SourceFailed(response.status.value)
        return response.bodyAsText()
    }

    private suspend fun tvmazeSearch(q: String): List<Hit> =
        parseTvmazeSearch(getText("https://api.tvmaze.com/search/shows") { parameter("q", q) })

    private fun HttpRequestBuilder.tmdbAuth(key: String) {
        // A "read access token" (long, starts with eyJ) goes in the header; an API key on the address.
        if (key.startsWith("eyJ")) header(HttpHeaders.Authorization, "Bearer $key") else parameter("api_key", key)
    }

    private suspend fun tmdbSearch(key: String, q: String, tv: Boolean): List<Hit> {
        val text = getText("https://api.themoviedb.org/3/search/${if (tv) "tv" else "movie"}") {
            tmdbAuth(key)
            parameter("query", q)
            parameter("language", "pt-PT")
            parameter("include_adult", false)
        }
        return parseTmdbSearch(text, tv)
    }

    private suspend fun tmdbDetails(key: String, id: String, tv: Boolean): Hit? {
        val text = getText("https://api.themoviedb.org/3/${if (tv) "tv" else "movie"}/$id") {
            tmdbAuth(key)
            parameter("language", "pt-PT")
            if (!tv) parameter("append_to_response", "credits")
        }
        return parseTmdbDetails(text, tv)
    }

    private suspend fun openLibrarySearch(q: String): List<Hit> =
        parseOpenLibrary(
            getText("https://openlibrary.org/search.json") {
                parameter("q", q)
                parameter("limit", 10)
                parameter("fields", "key,title,author_name,first_publish_year,cover_i,number_of_pages_median")
            },
        )

    private suspend fun deezerSearch(q: String): List<Hit> =
        parseDeezerSearch(getText("https://api.deezer.com/search/album") {
            parameter("q", q)
            parameter("limit", 10)
        })

    private suspend fun steamSearch(q: String): List<Hit> =
        parseSteamSearch(getText("https://store.steampowered.com/api/storesearch/") {
            parameter("term", q)
            parameter("l", "portuguese")
            parameter("cc", "PT")
        })

    private suspend fun steamDetails(id: String): Hit? =
        parseSteamDetails(
            getText("https://store.steampowered.com/api/appdetails") {
                parameter("appids", id)
                parameter("l", "portuguese")
            },
            id,
        )

    // ------------------------------------------------------------ HTTP

    /**
     * Runs every search at once. With [fill], the later ones only add to a first that found little
     * (Wikipedia in English when the Portuguese one has few films); otherwise everything is joined.
     * A result whose title (and year) is already there is left out. Throws when every one failed.
     */
    private suspend fun merge(fill: Boolean, vararg searches: suspend () -> List<Hit>): List<Hit> = coroutineScope {
        val running = searches.map { search -> async { runCatching { search() } } }
        val outcomes = running.map { it.await() }
        outcomes.forEach { outcome -> outcome.exceptionOrNull()?.let { if (it is CancellationException) throw it } }
        if (outcomes.all { it.isFailure }) throw outcomes.first().exceptionOrNull()!!
        val lists = outcomes.map { it.getOrDefault(emptyList()) }
        val result = lists.first().toMutableList()
        for (more in lists.drop(1)) {
            if (fill && result.size >= 4) break
            more.forEach { candidate ->
                val key = normalizeTitle(candidate.title)
                val dupe = result.any { normalizeTitle(it.title) == key && (it.record.year == null || candidate.record.year == null || it.record.year == candidate.record.year) }
                if (!dupe) result += candidate
            }
        }
        result
    }

    private suspend fun getText(url: String, block: HttpRequestBuilder.() -> Unit = {}): String {
        val response = getResponse(url, browser = false, block)
        if (!response.status.isSuccess()) throw SourceFailed(response.status.value)
        return response.bodyAsText()
    }

    private suspend fun getResponse(url: String, browser: Boolean, block: HttpRequestBuilder.() -> Unit = {}): HttpResponse = request {
        http.get(url) {
            header(HttpHeaders.UserAgent, if (browser) BROWSER_USER_AGENT else API_USER_AGENT)
            header(HttpHeaders.Accept, if (browser) "text/html,application/xhtml+xml,*/*;q=0.8" else "application/json")
            if (browser) header(HttpHeaders.AcceptLanguage, "pt-PT,pt;q=0.9,en;q=0.8")
            block()
        }
    }

    private suspend fun request(send: suspend () -> HttpResponse): HttpResponse =
        try {
            send()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw NoConnection(e)
        }
}

// ---------------------------------------------------------------- JSON helpers

private val lenientJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; isLenient = true }

internal fun parseJson(text: String): JsonElement? = runCatching { lenientJson.parseToJsonElement(text) }.getOrNull()

internal operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)

internal val JsonElement?.arr: JsonArray? get() = this as? JsonArray

/** A non-blank string (a number is taken as its digits). */
internal val JsonElement?.str: String?
    get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.trim()?.takeIf { it.isNotEmpty() }

internal val JsonElement?.int: Int?
    get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let { it.intOrNull ?: it.content.toDoubleOrNull()?.toInt() }

private val YEAR = Regex("""\b(1[89]\d\d|20\d\d)\b""")

/** The first year (1800–2099) in [text]. */
internal fun yearIn(text: String?): Int? = text?.let { YEAR.find(it)?.value?.toInt() }

/** Plain text from a bit of HTML: line breaks kept, tags dropped, entities read, spaces tidied. */
internal fun stripHtml(text: String?): String? {
    if (text.isNullOrBlank()) return null
    val plain = text
        // A <br> already followed by a line break is one break, not two.
        .replace(Regex("""<br\s*/?>\r?\n?|</p>\s*<p[^>]*>""", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("""<[^>]+>"""), "")
    return decodeEntities(plain)
        .lines()
        .joinToString("\n") { it.replace(Regex("""[ \t]+"""), " ").trim() }
        .replace(Regex("""\n{3,}"""), "\n\n")
        .trim()
        .takeIf { it.isNotEmpty() }
}

// ---------------------------------------------------------------- AniList

internal const val ANILIST_FIELDS =
    "id idMal siteUrl title { romaji english native } format episodes seasonYear startDate { year } " +
        "coverImage { extraLarge large } genres description(asHtml: false) studios(isMain: true) { nodes { name } }"

private val ANILIST_FORMATS = mapOf(
    "TV" to "Série",
    "TV_SHORT" to "Série curta",
    "MOVIE" to "Filme",
    "SPECIAL" to "Especial",
    "OVA" to "OVA",
    "ONA" to "ONA",
    "MUSIC" to "Vídeo musical",
)

/** A search (`data.Page.media`) or one title (`data.Media`). The English title first, as most people know it. */
internal fun parseAniList(text: String): List<Hit> {
    val data = parseJson(text)["data"]
    val media = data["Page"]["media"].arr?.toList() ?: listOfNotNull(data["Media"]?.takeIf { it is JsonObject })
    return media.mapNotNull { m ->
        val romaji = m["title"]["romaji"].str
        val title = m["title"]["english"].str ?: romaji ?: return@mapNotNull null
        val studio = m["studios"]["nodes"].arr?.firstOrNull()["name"].str
        val synopsis = stripHtml(m["description"].str)
            ?.lines()?.filterNot { it.startsWith("(Source:", ignoreCase = true) || it.startsWith("Note:", ignoreCase = true) }
            ?.joinToString("\n")?.trim()
        Hit(
            title,
            SiteRecord(
                source = SOURCE_ANILIST,
                sourceId = m["id"].str ?: return@mapNotNull null,
                url = m["siteUrl"].str,
                image = m["coverImage"]["extraLarge"].str ?: m["coverImage"]["large"].str,
                year = m["seasonYear"].int ?: m["startDate"]["year"].int,
                subtitle = listOfNotNull(ANILIST_FORMATS[m["format"].str], studio).joinToString(" · ").ifBlank { null },
                originalTitle = romaji?.takeIf { it != title },
                synopsis = synopsis?.ifBlank { null },
                genres = m["genres"].arr?.mapNotNull { it.str }.orEmpty(),
                total = m["episodes"].int,
            ),
            ListKind.ANIME,
        )
    }
}

// ---------------------------------------------------------------- TVmaze

internal fun parseTvmazeSearch(text: String): List<Hit> =
    parseJson(text).arr?.mapNotNull { tvmazeShow(it["show"]) }.orEmpty()

/** One show; with `?embed=episodes` its episodes are counted. */
internal fun parseTvmazeShow(text: String): Hit? = tvmazeShow(parseJson(text))

private fun tvmazeShow(show: JsonElement?): Hit? {
    val name = show["name"].str ?: return null
    val episodes = show["_embedded"]["episodes"].arr?.size?.takeIf { it > 0 }
    return Hit(
        name,
        SiteRecord(
            source = SOURCE_TVMAZE,
            sourceId = show["id"].str ?: return null,
            url = show["url"].str,
            image = show["image"]["original"].str ?: show["image"]["medium"].str,
            imageAlt = show["image"]["medium"].str,
            year = yearIn(show["premiered"].str),
            subtitle = show["network"]["name"].str ?: show["webChannel"]["name"].str,
            synopsis = stripHtml(show["summary"].str),
            genres = show["genres"].arr?.mapNotNull { it.str }.orEmpty(),
            total = episodes,
        ),
        ListKind.SERIES,
    )
}

// ---------------------------------------------------------------- TMDB

private const val TMDB_IMAGES = "https://image.tmdb.org/t/p/w500"

internal fun parseTmdbSearch(text: String, tv: Boolean): List<Hit> =
    parseJson(text)["results"].arr?.mapNotNull { tmdbItem(it, tv) }.orEmpty()

/** `/find/{imdb id}`: a film first, a series otherwise. */
internal fun parseTmdbFind(text: String): Hit? {
    val root = parseJson(text)
    return root["movie_results"].arr?.firstNotNullOfOrNull { tmdbItem(it, tv = false) }
        ?: root["tv_results"].arr?.firstNotNullOfOrNull { tmdbItem(it, tv = true) }
}

/** `/movie/{id}?append_to_response=credits` or `/tv/{id}`: the director or creator, the genres, the episodes. */
internal fun parseTmdbDetails(text: String, tv: Boolean): Hit? {
    val root = parseJson(text) ?: return null
    val base = tmdbItem(root, tv) ?: return null
    val director = root["credits"]["crew"].arr?.firstOrNull { it["job"].str == "Director" }["name"].str
    val creator = root["created_by"].arr?.firstOrNull()["name"].str ?: root["networks"].arr?.firstOrNull()["name"].str
    return base.copy(
        record = base.record.copy(
            subtitle = if (tv) creator else director,
            genres = root["genres"].arr?.mapNotNull { it["name"].str }.orEmpty(),
            total = if (tv) root["number_of_episodes"].int else null,
        ),
    )
}

private fun tmdbItem(m: JsonElement?, tv: Boolean): Hit? {
    val title = (if (tv) m["name"].str else m["title"].str) ?: return null
    val original = if (tv) m["original_name"].str else m["original_title"].str
    return Hit(
        title,
        SiteRecord(
            source = if (tv) SOURCE_TMDB_SERIES else SOURCE_TMDB_MOVIE,
            sourceId = m["id"].str ?: return null,
            url = "https://www.themoviedb.org/${if (tv) "tv" else "movie"}/${m["id"].str}",
            image = m["poster_path"].str?.let { TMDB_IMAGES + it },
            year = yearIn(if (tv) m["first_air_date"].str else m["release_date"].str),
            originalTitle = original?.takeIf { it != title },
            synopsis = m["overview"].str,
        ),
        if (tv) ListKind.SERIES else ListKind.FILMS,
    )
}

// ---------------------------------------------------------------- Wikipedia

private val TRAILING_PARENS = Regex("""\s*\(([^()]*)\)\s*$""")
/** "… de 2014 de Christopher Nolan", "álbum de 2013 de Daft Punk": the name after the year. */
private val AFTER_YEAR = Regex("""\b(?:1[89]\d\d|20\d\d)\s+(?:de|by|from)\s+(\p{Lu}.*)$""")
/** The Portuguese title in the first lines of a Portuguese Wikipedia page: "(bra: Duna; prt: Dune – Duna)". */
private val PT_TITLE = Regex("""\bprt:\s*([^;)\]]+)""")
/** That bracket, left out of the synopsis. */
private val RELEASE_TITLES = Regex("""\s*\((?:[^()]*\b(?:bra|prt|no Brasil|em Portugal)\b[^()]*)\)""")
private val MADE_BY = Regex("""(?:^|\s)(?:directed |dirigido |realizado |criado |created |written |escrito )?(?:by|por) (.+)$""", RegexOption.IGNORE_CASE)
private val GENERIC_KINDS = setOf(
    "film", "filme", "video game", "jogo eletrônico", "jogo eletrónico", "jogo de vídeo", "videojogo", "jogo",
    "television series", "série de televisão", "tv series", "album", "álbum", "studio album", "álbum de estúdio", "novel", "romance", "livro", "book",
)

/** "Dune (2021 film)" → "Dune" and 2021: the part in brackets only tells pages apart. */
internal fun wikiTitle(title: String): Pair<String, Int?> {
    val match = TRAILING_PARENS.find(title) ?: return title to null
    val clean = title.substring(0, match.range.first).trim()
    return (clean.ifBlank { title }) to yearIn(match.groupValues[1])
}

/**
 * What a Wikipedia description adds next to the year: the director or author when it names one
 * ("filme de 1972 dirigido por Francis Ford Coppola" → "Francis Ford Coppola"), nothing when it only
 * says what it is ("2017 video game"), otherwise the description itself.
 */
internal fun wikiSubtitle(description: String?): String? {
    val text = description?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    MADE_BY.find(text)?.let { return it.groupValues[1].trim().trimEnd('.') }
    AFTER_YEAR.find(text)?.let { return it.groupValues[1].trim().trimEnd('.') }
    val rest = Regex("""(?:\s+de)?\s*\b(?:1[89]\d\d|20\d\d)\b""").replace(text, "")
        .replace(Regex("""\s+"""), " ").trim().trim(',', '-', '–').trim()
    val kind = rest.lowercase().removePrefix("de ").removeSuffix(" de").trim()
    if (rest.isEmpty() || kind in GENERIC_KINDS) return null
    return rest.replaceFirstChar { it.uppercase() }
}

internal fun parseWikipedia(text: String, lang: String): List<Hit> {
    val pages = parseJson(text)["query"]["pages"].arr ?: return emptyList()
    return pages
        .filter { it["missing"] == null && it["invalid"] == null }
        .sortedBy { it["index"].int ?: 0 }
        .mapNotNull { page ->
            val raw = page["title"].str ?: return@mapNotNull null
            val (pageTitle, yearInTitle) = wikiTitle(raw)
            val description = page["description"].str
            val extract = page["extract"].str
            // Portuguese Wikipedia keeps many films under their original name; the title shown in Portugal is in the first line.
            val portugal = if (lang == "pt") extract?.let { PT_TITLE.find(it) }?.groupValues?.get(1)?.trim()?.trimEnd(':', ',', ' ')?.takeIf { it.isNotEmpty() } else null
            val title = portugal ?: pageTitle
            Hit(
                title,
                SiteRecord(
                    source = SOURCE_WIKIPEDIA,
                    sourceId = "$lang:${page["pageid"].str ?: return@mapNotNull null}",
                    url = page["fullurl"].str ?: page["canonicalurl"].str,
                    image = page["thumbnail"]["source"].str,
                    year = yearInTitle ?: yearIn(description),
                    subtitle = wikiSubtitle(description),
                    originalTitle = pageTitle.takeIf { normalizeTitle(it) != normalizeTitle(title) },
                    synopsis = extract?.let { RELEASE_TITLES.replace(it, "").replace(Regex("""\s{2,}"""), " ").trim() },
                ),
            )
        }
}

// ---------------------------------------------------------------- Open Library

internal fun parseOpenLibrary(text: String): List<Hit> =
    parseJson(text)["docs"].arr?.mapNotNull { doc ->
        val title = doc["title"].str ?: return@mapNotNull null
        val key = doc["key"].str ?: return@mapNotNull null
        val id = key.substringAfterLast('/')
        Hit(
            title,
            SiteRecord(
                source = SOURCE_OPENLIBRARY,
                sourceId = id,
                url = "https://openlibrary.org$key",
                image = doc["cover_i"].int?.takeIf { it > 0 }?.let { "https://covers.openlibrary.org/b/id/$it-L.jpg" },
                year = doc["first_publish_year"].int,
                subtitle = doc["author_name"].arr?.mapNotNull { it.str }?.take(2)?.joinToString(", ")?.ifBlank { null },
                total = doc["number_of_pages_median"].int,
            ),
            ListKind.BOOKS,
        )
    }.orEmpty()

/** A work's page (`/works/OL…W.json`): its description, plain text or `{ "value": … }`, without Markdown marks. */
internal fun parseOpenLibraryWork(text: String): SiteRecord? {
    val root = parseJson(text) ?: return null
    val description = (root["description"]["value"].str ?: root["description"].str)
        ?.replace(Regex("""\*{1,3}"""), "")
        ?.substringBefore("\n----")
        ?.substringBefore("([source]")
        ?.trim()
    return SiteRecord(source = SOURCE_OPENLIBRARY, synopsis = description?.ifBlank { null })
}

/** A work's page as a result of its own: the title, the first cover and the description. */
internal fun parseOpenLibraryWorkFull(text: String, id: String): Hit? {
    val root = parseJson(text) ?: return null
    val title = root["title"].str ?: return null
    val cover = root["covers"].arr?.firstNotNullOfOrNull { it.int?.takeIf { n -> n > 0 } }
    val record = SiteRecord(
        source = SOURCE_OPENLIBRARY,
        sourceId = id,
        url = "https://openlibrary.org/works/$id",
        image = cover?.let { "https://covers.openlibrary.org/b/id/$it-L.jpg" },
    )
    val more = parseOpenLibraryWork(text)
    return Hit(title, if (more == null) record else record.mergedWith(more), ListKind.BOOKS)
}

// ---------------------------------------------------------------- Deezer

internal fun parseDeezerSearch(text: String): List<Hit> =
    parseJson(text)["data"].arr?.mapNotNull { deezerAlbum(it) }.orEmpty()

/** One album (`/album/{id}`): with its release date and genres. */
internal fun parseDeezerAlbum(text: String): Hit? = deezerAlbum(parseJson(text))

private fun deezerAlbum(a: JsonElement?): Hit? {
    val title = a["title"].str ?: return null
    return Hit(
        title,
        SiteRecord(
            source = SOURCE_DEEZER,
            sourceId = a["id"].str ?: return null,
            url = a["link"].str,
            image = a["cover_xl"].str ?: a["cover_big"].str ?: a["cover_medium"].str,
            imageAlt = a["cover_medium"].str,
            year = yearIn(a["release_date"].str),
            subtitle = a["artist"]["name"].str,
            genres = a["genres"]["data"].arr?.mapNotNull { it["name"].str }.orEmpty(),
            total = a["nb_tracks"].int,
        ),
        ListKind.MUSIC,
    )
}

// ---------------------------------------------------------------- Steam

private const val STEAM_ASSETS = "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps"

internal fun parseSteamSearch(text: String): List<Hit> =
    parseJson(text)["items"].arr?.mapNotNull { item ->
        if (item["type"].str != null && item["type"].str != "app") return@mapNotNull null
        val id = item["id"].str ?: return@mapNotNull null
        Hit(
            item["name"].str ?: return@mapNotNull null,
            steamRecord(id),
            ListKind.GAMES,
        )
    }.orEmpty()

/** `appdetails`: the developer, the release year, the genres and the short description. */
internal fun parseSteamDetails(text: String, id: String): Hit? {
    val entry = parseJson(text)[id]
    if (entry["success"].str == "false") return null
    val data = entry["data"]
    val name = data["name"].str ?: return null
    return Hit(
        name,
        steamRecord(id).copy(
            year = yearIn(data["release_date"]["date"].str),
            subtitle = data["developers"].arr?.firstOrNull().str,
            synopsis = stripHtml(data["short_description"].str),
            genres = data["genres"].arr?.mapNotNull { it["description"].str }.orEmpty(),
        ),
        ListKind.GAMES,
    )
}

/** The tall library cover, with the wide store banner when a game has no tall one. */
private fun steamRecord(id: String) = SiteRecord(
    source = SOURCE_STEAM,
    sourceId = id,
    url = "https://store.steampowered.com/app/$id/",
    image = "$STEAM_ASSETS/$id/library_600x900.jpg",
    imageAlt = "$STEAM_ASSETS/$id/header.jpg",
)

package com.myself.app.lists

import com.myself.app.platform.stripAccents
import com.myself.app.migration.LegacyListFields
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/*
 * Lists: simple lists to tick off (like a note with checkboxes) and collections (films, series,
 * anime, books, games, albums, anything) whose items carry a record found on a public site: the
 * cover, the year, who made it and a synopsis. The data and every change to it are plain functions
 * here, tested on their own; the view model only keeps the state and saves it.
 */

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class UserList(
    val id: String,
    val name: String,
    /** A [ListKind] key. Null: a simple list of things to tick off. */
    @JsonNames(LegacyListFields.KIND)
    val kind: String? = null,
    /** Index into the list colours; any number is taken (it wraps around). */
    val color: Int = 0,
    /** The state a new item of a collection gets: the last one picked when adding. */
    val addAs: String? = null,
    /** A [SORTS] key. Null: the most recently added first. */
    val sort: String? = null,
    val createdOn: String = "",
)

/** What a public site says about an item. Every field but [source] may be missing. */
@Serializable
data class SiteRecord(
    /** Where it came from: one of the `SOURCE_` keys. */
    val source: String,
    /** Its id there ("154587"); empty for a plain link. */
    val sourceId: String = "",
    /** Its page on that site. */
    val url: String? = null,
    val image: String? = null,
    /** Tried when [image] does not load. */
    val imageAlt: String? = null,
    val year: Int? = null,
    /** Who made it or what it is: "Denis Villeneuve", "Daft Punk", "Série · MADHOUSE". */
    val subtitle: String? = null,
    /** The title in its own language, when the shown one is a translation. */
    val originalTitle: String? = null,
    val synopsis: String? = null,
    val genres: List<String> = emptyList(),
    /** Episodes, pages or tracks, when the source knows. */
    val total: Int? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Item(
    val id: String,
    val listId: String,
    val title: String,
    /** Simple lists: ticked off. */
    val done: Boolean = false,
    /** Collections: a key of the list's [ListKind.states]. */
    val status: String? = null,
    /** 1 to 5 stars. */
    val rating: Int? = null,
    val note: String = "",
    /** The episode, page or track reached. */
    val progress: Int? = null,
    /** ISO day. */
    val addedOn: String = "",
    /** The day it was ticked off or reached [STATE_DONE], ISO. */
    val doneOn: String? = null,
    @JsonNames(LegacyListFields.RECORD)
    val record: SiteRecord? = null,
)

/** `lists/lists.json`, and `lists` in the backup. Items are kept in the order they were added. */
@Serializable
data class ListsFile(
    val lists: List<UserList> = emptyList(),
    val items: List<Item> = emptyList(),
)

const val SOURCE_ANILIST = "anilist"
const val SOURCE_TVMAZE = "tvmaze"
const val SOURCE_TMDB_MOVIE = "tmdb-movie"
const val SOURCE_TMDB_SERIES = "tmdb-series"
const val SOURCE_WIKIPEDIA = "wikipedia"
const val SOURCE_OPENLIBRARY = "openlibrary"
const val SOURCE_DEEZER = "deezer"
const val SOURCE_STEAM = "steam"
const val SOURCE_LINK = "link"

/** The site's name, for "Abrir no …" and the line at the bottom of an item. */
fun sourceLabel(source: String): String = when (source) {
    SOURCE_ANILIST -> "AniList"
    SOURCE_TVMAZE -> "TVmaze"
    SOURCE_TMDB_MOVIE, SOURCE_TMDB_SERIES -> "TMDB"
    SOURCE_WIKIPEDIA -> "Wikipédia"
    SOURCE_OPENLIBRARY -> "Open Library"
    SOURCE_DEEZER -> "Deezer"
    SOURCE_STEAM -> "Steam"
    else -> "site"
}

// ---------------------------------------------------------------- Kinds

const val STATE_WANTED = "wanted"
const val STATE_ONGOING = "ongoing"
const val STATE_DONE = "done"
const val STATE_DROPPED = "dropped"

data class ItemState(val key: String, val label: String)

/**
 * What a collection holds. It decides where a search looks, the words of its states ("Quero ver",
 * "Lido") and what its progress counts.
 */
enum class ListKind(
    val key: String,
    val label: String,
    /** "Procurar um filme…": the hint of the search field. */
    val hint: String,
    /** One line for the "Nova lista" sheet. */
    val about: String,
    val states: List<ItemState>,
    /** What [Item.progress] counts ("Episódio"), or null when there is no progress. */
    val unit: String? = null,
    /** "vistos": how a count of finished items reads (plural; the singular drops the last s). */
    val doneLabel: String,
    /** "por ver": how a count of wanted items reads. */
    val pendingLabel: String,
) {
    FILMS(
        "movies", "Filmes", "Procurar um filme ou colar um link",
        "Procura pelo nome: capa, ano, realizador e sinopse.",
        listOf(ItemState(STATE_WANTED, "Quero ver"), ItemState(STATE_DONE, "Visto")),
        doneLabel = "vistos", pendingLabel = "por ver",
    ),
    SERIES(
        "series", "Séries", "Procurar uma série ou colar um link",
        "Capa, ano, canal e o episódio em que vais.",
        listOf(ItemState(STATE_WANTED, "Quero ver"), ItemState(STATE_ONGOING, "A ver"), ItemState(STATE_DONE, "Vista"), ItemState(STATE_DROPPED, "Desisti")),
        unit = "Episódio", doneLabel = "vistas", pendingLabel = "por ver",
    ),
    ANIME(
        "anime", "Anime", "Procurar um anime ou colar um link",
        "Do AniList e do MyAnimeList, com os episódios.",
        listOf(ItemState(STATE_WANTED, "Quero ver"), ItemState(STATE_ONGOING, "A ver"), ItemState(STATE_DONE, "Visto"), ItemState(STATE_DROPPED, "Desisti")),
        unit = "Episódio", doneLabel = "vistos", pendingLabel = "por ver",
    ),
    BOOKS(
        "books", "Livros", "Procurar um livro ou colar um link",
        "Capa, autor, ano e a página em que vais.",
        listOf(ItemState(STATE_WANTED, "Quero ler"), ItemState(STATE_ONGOING, "A ler"), ItemState(STATE_DONE, "Lido"), ItemState(STATE_DROPPED, "Desisti")),
        unit = "Página", doneLabel = "lidos", pendingLabel = "por ler",
    ),
    GAMES(
        "games", "Jogos", "Procurar um jogo ou colar um link",
        "Da Wikipédia e da Steam, com capa e ano.",
        listOf(ItemState(STATE_WANTED, "Quero jogar"), ItemState(STATE_ONGOING, "A jogar"), ItemState(STATE_DONE, "Jogado"), ItemState(STATE_DROPPED, "Desisti")),
        doneLabel = "jogados", pendingLabel = "por jogar",
    ),
    MUSIC(
        "music", "Álbuns", "Procurar um álbum ou colar um link",
        "Do Deezer: capa, artista e faixas.",
        listOf(ItemState(STATE_WANTED, "Quero ouvir"), ItemState(STATE_DONE, "Ouvido")),
        doneLabel = "ouvidos", pendingLabel = "por ouvir",
    ),
    OTHER(
        "other", "Outro", "Procurar na Wikipédia ou colar um link",
        "Qualquer coisa: procura na Wikipédia ou cola um link.",
        listOf(ItemState(STATE_WANTED, "Quero"), ItemState(STATE_ONGOING, "Em curso"), ItemState(STATE_DONE, "Feito")),
        doneLabel = "feitos", pendingLabel = "por fazer",
    ),
    ;

    fun itemState(key: String?): ItemState? = states.firstOrNull { it.key == key }

    companion object {
        fun of(key: String?): ListKind? = entries.firstOrNull { it.key == key }
    }
}

val UserList.listKind: ListKind? get() = ListKind.of(kind)

/** The state a new item of [list] gets. */
fun UserList.newItemState(): String {
    val kind = listKind ?: return STATE_WANTED
    return kind.itemState(addAs)?.key ?: kind.states.first().key
}

/** How a collection can be ordered: key to label. */
val SORTS: List<Pair<String, String>> = listOf(
    "recent" to "Mais recentes",
    "title" to "Título",
    "year" to "Ano",
    "rating" to "A tua nota",
)

// ---------------------------------------------------------------- Changes

/** A new list. A collection without a name takes its kind's ("Filmes"); a simple one is "Lista". */
fun newList(id: String, name: String, kind: ListKind?, color: Int, today: String): UserList =
    UserList(
        id = id,
        name = name.trim().ifBlank { kind?.label ?: "Lista" },
        kind = kind?.key,
        color = color,
        createdOn = today,
    )

/** A new item of [list]: ticked off nowhere, in the list's state for new items when it is a collection. */
fun newItem(id: String, list: UserList, title: String, record: SiteRecord?, today: String): Item {
    val status = if (list.listKind != null) list.newItemState() else null
    return Item(
        id = id,
        listId = list.id,
        title = title.trim(),
        status = status,
        addedOn = today,
        doneOn = if (status == STATE_DONE) today else null,
        record = record,
    )
}

fun ListsFile.updateItem(id: String, change: (Item) -> Item): ListsFile =
    copy(items = items.map { if (it.id == id) change(it) else it })

fun ListsFile.updateList(id: String, change: (UserList) -> UserList): ListsFile =
    copy(lists = lists.map { if (it.id == id) change(it) else it })

/** Ticks a simple item off or back on. */
fun Item.toggled(today: String): Item =
    if (done) copy(done = false, doneOn = null) else copy(done = true, doneOn = today)

/**
 * Moves an item to [status]. Reaching [STATE_DONE] keeps the day it happened (and fills the
 * progress, when the total is known); leaving it forgets the day.
 */
fun Item.withStatus(status: String, today: String): Item = when {
    status == this.status -> this
    status == STATE_DONE -> copy(
        status = status,
        doneOn = doneOn ?: today,
        progress = record?.total ?: progress,
    )
    else -> copy(status = status, doneOn = null)
}

/**
 * The episode or page reached, never below 0 nor past the total. Reaching the total finishes it;
 * starting something that was only wanted moves it to "A ver" / "A ler".
 */
fun Item.withProgress(value: Int, list: UserList, today: String): Item {
    val total = record?.total
    val clamped = value.coerceAtLeast(0).let { if (total != null && total > 0) it.coerceAtMost(total) else it }
    val kind = list.listKind
    val moved = copy(progress = clamped)
    return when {
        total != null && total > 0 && clamped >= total -> moved.withStatus(STATE_DONE, today)
        clamped > 0 && status == STATE_WANTED && kind?.itemState(STATE_ONGOING) != null -> moved.withStatus(STATE_ONGOING, today)
        else -> moved
    }
}

/**
 * Moves an item to another list. Into a collection it takes that list's state for new items (or
 * its finished state when it was ticked off); into a simple list it is ticked off when it was finished.
 */
fun Item.movedTo(target: UserList, today: String): Item {
    val finished = done || status == STATE_DONE
    return if (target.listKind == null) {
        copy(listId = target.id, status = null, done = finished, doneOn = if (finished) doneOn ?: today else null)
    } else {
        val kind = target.listKind!!
        val status = when {
            finished -> STATE_DONE
            kind.itemState(status) != null -> status!!
            else -> target.newItemState()
        }
        copy(listId = target.id, status = status, done = false, doneOn = if (status == STATE_DONE) doneOn ?: today else null)
    }
}

/** Fills what the new record knows and the old one did not. The person's own fields stay. */
fun SiteRecord.mergedWith(more: SiteRecord): SiteRecord = copy(
    url = url ?: more.url,
    image = image ?: more.image,
    imageAlt = imageAlt ?: more.imageAlt,
    year = year ?: more.year,
    subtitle = subtitle ?: more.subtitle,
    originalTitle = originalTitle ?: more.originalTitle,
    synopsis = synopsis?.takeIf { it.isNotBlank() } ?: more.synopsis,
    genres = genres.ifEmpty { more.genres },
    total = total ?: more.total,
)

fun ListsFile.deleteList(id: String): ListsFile =
    copy(lists = lists.filterNot { it.id == id }, items = items.filterNot { it.listId == id })

// ---------------------------------------------------------------- Reading

fun ListsFile.itemsOf(listId: String): List<Item> = items.filter { it.listId == listId }

/**
 * A collection's items as the grid shows them: of one state ([filter], null for all) and in the
 * list's order. The newest first is the default; titles compare without accents or case.
 */
fun collection(items: List<Item>, list: UserList, filter: String?): List<Item> {
    val shown = items.filter { it.listId == list.id && (filter == null || it.status == filter) }
    val indexed = shown.withIndex()
    val sorted = when (list.sort) {
        "title" -> indexed.sortedBy { normalizeTitle(it.value.title) }
        "year" -> indexed.sortedWith(compareByDescending<IndexedValue<Item>> { it.value.record?.year ?: Int.MIN_VALUE }.thenByDescending { it.index })
        "rating" -> indexed.sortedWith(compareByDescending<IndexedValue<Item>> { it.value.rating ?: 0 }.thenByDescending { it.index })
        else -> indexed.sortedWith(compareByDescending<IndexedValue<Item>> { it.value.addedOn }.thenByDescending { it.index })
    }
    return sorted.map { it.value }
}

/** A simple list: what is still open, in the order it was added, then what was ticked off (latest first). */
fun simpleList(items: List<Item>, listId: String): Pair<List<Item>, List<Item>> {
    val mine = items.filter { it.listId == listId }
    val open = mine.filterNot { it.done }
    val done = mine.withIndex().filter { it.value.done }
        .sortedWith(compareByDescending<IndexedValue<Item>> { it.value.doneOn.orEmpty() }.thenByDescending { it.index })
        .map { it.value }
    return open to done
}

/** "1 visto" / "12 vistos": a count with the word of [kind], singular for one. */
fun countLabel(n: Int, plural: String): String = if (n == 1) "1 ${plural.removeSuffix("s")}" else "$n $plural"

/** The line under a list's name: "12 vistos · 4 por ver", "3 por fazer · 2 feitos", or "Vazia". */
fun listSummary(list: UserList, items: List<Item>): String {
    val mine = items.filter { it.listId == list.id }
    if (mine.isEmpty()) return "Vazia"
    val kind = list.listKind
    if (kind == null) {
        val open = mine.count { !it.done }
        val done = mine.size - open
        return listOfNotNull(
            if (open > 0) "$open por fazer" else "Tudo feito",
            if (done > 0) countLabel(done, "feitos") else null,
        ).joinToString(" · ")
    }
    val doneLabel = mine.count { it.status == STATE_DONE }
    val ongoing = mine.count { it.status == STATE_ONGOING }
    val wanted = mine.count { it.status == STATE_WANTED }
    return listOfNotNull(
        if (doneLabel > 0) countLabel(doneLabel, kind.doneLabel) else null,
        if (ongoing > 0) "$ongoing ${kind.itemState(STATE_ONGOING)?.label?.lowercase()}" else null,
        if (wanted > 0) "$wanted ${kind.pendingLabel}" else null,
    ).joinToString(" · ").ifBlank { countLabel(mine.size, "itens") }
}

/** Lower case, no accents, letters and digits only: "Dune: Part Two" and "dune part two" match. */
fun normalizeTitle(text: String): String =
    stripAccents(text).lowercase().filter { it.isLetterOrDigit() }

/** An item already kept, with its list: shown next to a search result so it is not added twice. */
data class Duplicate(val item: Item, val list: UserList)

/**
 * The item that is already [record] (same site and id) or, failing that, has the same title (and
 * year, when both have one) in a list of the same kind. Items of [listId] come first.
 */
fun findDuplicate(file: ListsFile, listId: String, title: String, record: SiteRecord?): Duplicate? {
    val lists = file.lists.associateBy { it.id }
    val kind = lists[listId]?.kind
    val key = normalizeTitle(title)
    val matches = file.items.filter { item ->
        val list = lists[item.listId] ?: return@filter false
        val sameRecord = record != null && record.sourceId.isNotBlank() &&
            item.record?.source == record.source && item.record?.sourceId == record.sourceId
        val sameTitle = key.isNotEmpty() && list.kind == kind && normalizeTitle(item.title) == key &&
            (record?.year == null || item.record?.year == null || record.year == item.record?.year)
        sameRecord || sameTitle
    }
    val item = matches.firstOrNull { it.listId == listId } ?: matches.firstOrNull() ?: return null
    return Duplicate(item, lists.getValue(item.listId))
}

// ---------------------------------------------------------------- Links

private val URL_IN_TEXT = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

/** The first web address in [text] (a share from another app often adds a title before it). */
fun firstUrl(text: String): String? = URL_IN_TEXT.find(text)?.value?.trimEnd('.', ',', ')', ']', ';')

/** True when [text] is only a web address. */
fun isLink(text: String): Boolean {
    val trimmed = text.trim()
    return !trimmed.contains(' ') && (firstUrl(trimmed) == trimmed || trimmed.startsWith("www.", ignoreCase = true))
}

/** "www.x.pt/…" works as "https://www.x.pt/…". */
fun asUrl(text: String): String {
    val trimmed = text.trim()
    return if (trimmed.startsWith("www.", ignoreCase = true)) "https://$trimmed" else trimmed
}

/** The site's name for a link: "letterboxd.com". */
fun hostOf(url: String): String =
    url.substringAfter("://").substringBefore('/').substringBefore('?').removePrefix("www.").lowercase()

/**
 * The kind of collection a shared link belongs in, from its address: Letterboxd and IMDb films go to
 * Filmes, MyAnimeList to Anime… Null when the address does not say.
 */
fun kindOfLink(url: String): ListKind? {
    val host = hostOf(url)
    val path = url.substringAfter(host, "").lowercase()
    return when {
        host.endsWith("anilist.co") || host.endsWith("myanimelist.net") || host.endsWith("crunchyroll.com") -> ListKind.ANIME
        host.endsWith("letterboxd.com") -> ListKind.FILMS
        host.endsWith("themoviedb.org") && path.startsWith("/tv") -> ListKind.SERIES
        host.endsWith("themoviedb.org") -> ListKind.FILMS
        host.endsWith("tvmaze.com") || host.endsWith("serializd.com") -> ListKind.SERIES
        host.endsWith("imdb.com") -> ListKind.FILMS
        host.endsWith("goodreads.com") || host.endsWith("openlibrary.org") || host.endsWith("bertrand.pt") || host.endsWith("wook.pt") -> ListKind.BOOKS
        host.endsWith("steampowered.com") || host.endsWith("backloggd.com") || host.endsWith("nintendo.com") || host.endsWith("playstation.com") -> ListKind.GAMES
        host.endsWith("deezer.com") || host.endsWith("spotify.com") || host.endsWith("music.apple.com") || host.endsWith("bandcamp.com") -> ListKind.MUSIC
        else -> null
    }
}

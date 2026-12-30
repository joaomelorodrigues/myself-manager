package com.myselfmanager.app.lists

import com.myselfmanager.app.platform.stripAccents
import com.myselfmanager.app.migration.LegacyListFields
import com.myselfmanager.app.sharelink.Role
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
    /**
     * The space it is shared in, on the Myself Manager Server; null for the person's own. Kept only on the
     * phone, like [role]: the server knows where its entries are.
     */
    val spaceId: String? = null,
    /** What the person may do in it when it is shared; null for their own. */
    val role: Role? = null,
)

/** It is shared with others (or by the person). */
val UserList.shared: Boolean get() = spaceId != null

/** The person may change it and its items: theirs, or shared with them as an editor or owner. */
val UserList.canEdit: Boolean get() = role?.canEdit ?: true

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
    /** Who made it or what it is: "Denis Villeneuve", "Daft Punk", "Series · MADHOUSE". */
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
    /**
     * Its place in its list: the items are in this order ([ranked]). A drag changes only the dragged
     * item's, so two people reordering different items of a shared list keep both. Null in older files.
     */
    val pos: Double? = null,
)

/**
 * `lists/lists.json`, and `lists` in the backup: the person's own lists and those shared with them.
 * Items are kept in the order they were added, or dragged to ([Item.pos]).
 */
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

/** The site's name, for "Open on …" and the line at the bottom of an item. */
fun sourceLabel(source: String): String = when (source) {
    SOURCE_ANILIST -> "AniList"
    SOURCE_TVMAZE -> "TVmaze"
    SOURCE_TMDB_MOVIE, SOURCE_TMDB_SERIES -> "TMDB"
    SOURCE_WIKIPEDIA -> "Wikipedia"
    SOURCE_OPENLIBRARY -> "Open Library"
    SOURCE_DEEZER -> "Deezer"
    SOURCE_STEAM -> "Steam"
    else -> "the site"
}

// ---------------------------------------------------------------- Kinds

const val STATE_WANTED = "wanted"
const val STATE_ONGOING = "ongoing"
const val STATE_DONE = "done"
const val STATE_DROPPED = "dropped"

data class ItemState(val key: String, val label: String)

/**
 * What a collection holds. It decides where a search looks, the words of its states ("Want to watch",
 * "Read") and what its progress counts.
 */
enum class ListKind(
    val key: String,
    val label: String,
    /** "Search for a film…": the hint of the search field. */
    val hint: String,
    /** One line for the "New list" sheet. */
    val about: String,
    val states: List<ItemState>,
    /** What [Item.progress] counts ("Episode"), or null when there is no progress. */
    val unit: String? = null,
    /** "watched": how a count of finished items reads ("12 watched"). */
    val doneLabel: String,
    /** "to watch": how a count of wanted items reads. */
    val pendingLabel: String,
) {
    FILMS(
        "movies", "Films", "Search for a film or paste a link",
        "Search by name: cover, year, director and synopsis.",
        listOf(ItemState(STATE_WANTED, "Want to watch"), ItemState(STATE_DONE, "Watched")),
        doneLabel = "watched", pendingLabel = "to watch",
    ),
    SERIES(
        "series", "Series", "Search for a series or paste a link",
        "Cover, year, channel and the episode you're on.",
        listOf(ItemState(STATE_WANTED, "Want to watch"), ItemState(STATE_ONGOING, "Watching"), ItemState(STATE_DONE, "Watched"), ItemState(STATE_DROPPED, "Dropped")),
        unit = "Episode", doneLabel = "watched", pendingLabel = "to watch",
    ),
    ANIME(
        "anime", "Anime", "Search for an anime or paste a link",
        "From AniList and MyAnimeList, with the episodes.",
        listOf(ItemState(STATE_WANTED, "Want to watch"), ItemState(STATE_ONGOING, "Watching"), ItemState(STATE_DONE, "Watched"), ItemState(STATE_DROPPED, "Dropped")),
        unit = "Episode", doneLabel = "watched", pendingLabel = "to watch",
    ),
    BOOKS(
        "books", "Books", "Search for a book or paste a link",
        "Cover, author, year and the page you're on.",
        listOf(ItemState(STATE_WANTED, "Want to read"), ItemState(STATE_ONGOING, "Reading"), ItemState(STATE_DONE, "Read"), ItemState(STATE_DROPPED, "Dropped")),
        unit = "Page", doneLabel = "read", pendingLabel = "to read",
    ),
    GAMES(
        "games", "Games", "Search for a game or paste a link",
        "From Wikipedia and Steam, with cover and year.",
        listOf(ItemState(STATE_WANTED, "Want to play"), ItemState(STATE_ONGOING, "Playing"), ItemState(STATE_DONE, "Played"), ItemState(STATE_DROPPED, "Dropped")),
        doneLabel = "played", pendingLabel = "to play",
    ),
    MUSIC(
        "music", "Albums", "Search for an album or paste a link",
        "From Deezer: cover, artist and tracks.",
        listOf(ItemState(STATE_WANTED, "Want to listen"), ItemState(STATE_DONE, "Listened")),
        doneLabel = "listened", pendingLabel = "to listen to",
    ),
    OTHER(
        "other", "Other", "Search Wikipedia or paste a link",
        "Anything: search Wikipedia or paste a link.",
        listOf(ItemState(STATE_WANTED, "Want"), ItemState(STATE_ONGOING, "In progress"), ItemState(STATE_DONE, "Done")),
        doneLabel = "done", pendingLabel = "to do",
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
    "recent" to "Newest",
    "title" to "Title",
    "year" to "Year",
    "rating" to "Your rating",
)

// ---------------------------------------------------------------- Changes

/** A new list. A collection without a name takes its kind's ("Films"); a simple one is "List". */
fun newList(id: String, name: String, kind: ListKind?, color: Int, today: String): UserList =
    UserList(
        id = id,
        name = name.trim().ifBlank { kind?.label ?: "List" },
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

/**
 * An item dragged onto another of its list: it takes [targetId]'s place, and the items between
 * step one place toward where it was. Nothing changes across lists.
 */
fun ListsFile.reorder(id: String, targetId: String): ListsFile {
    val from = items.indexOfFirst { it.id == id }
    val to = items.indexOfFirst { it.id == targetId }
    if (from < 0 || to < 0 || from == to || items[from].listId != items[to].listId) return this
    return copy(items = items.toMutableList().apply { add(to, removeAt(from)) })
}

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
 * starting something that was only wanted moves it to "Watching" / "Reading".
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

/** A simple list: what is still open, in its order (as added, or dragged), then what was ticked off (latest first). */
fun simpleList(items: List<Item>, listId: String): Pair<List<Item>, List<Item>> {
    val mine = items.filter { it.listId == listId }
    val open = mine.filterNot { it.done }
    val done = mine.withIndex().filter { it.value.done }
        .sortedWith(compareByDescending<IndexedValue<Item>> { it.value.doneOn.orEmpty() }.thenByDescending { it.index })
        .map { it.value }
    return open to done
}

/** "1 item" / "12 items". */
fun itemCount(n: Int): String = if (n == 1) "1 item" else "$n items"

/** The line under a list's name: "12 watched · 4 to watch", "3 to do · 2 done", or "Empty". */
fun listSummary(list: UserList, items: List<Item>): String {
    val mine = items.filter { it.listId == list.id }
    if (mine.isEmpty()) return "Empty"
    val kind = list.listKind
    if (kind == null) {
        val open = mine.count { !it.done }
        val done = mine.size - open
        return listOfNotNull(
            if (open > 0) "$open to do" else "All done",
            if (done > 0) "$done done" else null,
        ).joinToString(" · ")
    }
    val doneLabel = mine.count { it.status == STATE_DONE }
    val ongoing = mine.count { it.status == STATE_ONGOING }
    val wanted = mine.count { it.status == STATE_WANTED }
    return listOfNotNull(
        if (doneLabel > 0) "$doneLabel ${kind.doneLabel}" else null,
        if (ongoing > 0) "$ongoing ${kind.itemState(STATE_ONGOING)?.label?.lowercase()}" else null,
        if (wanted > 0) "$wanted ${kind.pendingLabel}" else null,
    ).joinToString(" · ").ifBlank { itemCount(mine.size) }
}

/** Lower case, no accents, letters and digits only: "Dune: Part Two" and "dune part two" match. */
fun normalizeTitle(text: String): String =
    stripAccents(text).lowercase().filter { it.isLetterOrDigit() }

/**
 * The items of a collection whose title, or title in its own language, has [query] in it, whatever
 * the accents, case or punctuation. Those that start with it come first.
 */
fun findInList(items: List<Item>, listId: String, query: String): List<Item> {
    val key = normalizeTitle(query)
    if (key.isEmpty()) return emptyList()
    fun titles(item: Item) = listOfNotNull(item.title, item.record?.originalTitle).map(::normalizeTitle)
    return items.filter { it.listId == listId && titles(it).any { title -> key in title } }
        .sortedByDescending { titles(it).any { title -> title.startsWith(key) } }
}

/**
 * The lists something shared may go into: those of the kind it looks like ([guess]) first, then the
 * last used (the latest day something was added or finished in them, or they were made).
 */
fun shareTargets(file: ListsFile, guess: ListKind?): List<UserList> {
    val used = file.items.groupBy { it.listId }.mapValues { (_, items) -> items.maxOf { maxOf(it.addedOn, it.doneOn.orEmpty()) } }
    return file.lists.filter { it.canEdit }.sortedWith(
        compareByDescending<UserList> { guess != null && it.listKind == guess }
            .thenByDescending { maxOf(used[it.id].orEmpty(), it.createdOn) },
    )
}

/** An item already kept, with its list: shown next to a search result. Only one in the same list stops it being added. */
data class Duplicate(val item: Item, val list: UserList)

/**
 * The item that is already [record] (same site and id) or, failing that, has the same title (and
 * year, when both have one) in a list of the same kind. One in [listId] always wins over one in
 * another list, where the same thing may be kept too.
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

/** "www.x.com/…" works as "https://www.x.com/…". */
fun asUrl(text: String): String {
    val trimmed = text.trim()
    return if (trimmed.startsWith("www.", ignoreCase = true)) "https://$trimmed" else trimmed
}

/** The site's name for a link: "letterboxd.com". */
fun hostOf(url: String): String =
    url.substringAfter("://").substringBefore('/').substringBefore('?').removePrefix("www.").lowercase()

/** This host is [site] or one of its own ("store.steampowered.com"), not a look-alike ("notimdb.com"). */
internal fun String.isOf(site: String): Boolean = this == site || endsWith(".$site")

/**
 * The kind of collection a shared link belongs in, from its address: Letterboxd and IMDb films go to
 * Films, MyAnimeList to Anime… Null when the address does not say.
 */
fun kindOfLink(url: String): ListKind? {
    val host = hostOf(url)
    val path = url.substringAfter(host, "").lowercase()
    return when {
        host.isOf("anilist.co") || host.isOf("myanimelist.net") || host.isOf("crunchyroll.com") -> ListKind.ANIME
        host.isOf("letterboxd.com") -> ListKind.FILMS
        host.isOf("themoviedb.org") && path.startsWith("/tv") -> ListKind.SERIES
        host.isOf("themoviedb.org") -> ListKind.FILMS
        host.isOf("tvmaze.com") || host.isOf("serializd.com") -> ListKind.SERIES
        host.isOf("imdb.com") -> ListKind.FILMS
        host.isOf("goodreads.com") || host.isOf("openlibrary.org") || host.isOf("bertrand.pt") || host.isOf("wook.pt") -> ListKind.BOOKS
        host.isOf("steampowered.com") || host.isOf("backloggd.com") || host.isOf("nintendo.com") || host.isOf("playstation.com") -> ListKind.GAMES
        host.isOf("deezer.com") || host.isOf("spotify.com") || host.isOf("music.apple.com") || host.isOf("bandcamp.com") -> ListKind.MUSIC
        else -> null
    }
}

package com.myself.app.listas

import com.myself.app.platform.stripAccents
import kotlinx.serialization.Serializable

/*
 * Listas: simple lists to tick off (like a note with checkboxes) and collections (films, series,
 * anime, books, games, albums, anything) whose items carry a record found on a public site: the
 * cover, the year, who made it and a synopsis. The data and every change to it are plain functions
 * here, tested on their own; the view model only keeps the state and saves it.
 */

@Serializable
data class Lista(
    val id: String,
    val name: String,
    /** A [Modelo] key. Null: a simple list of things to tick off. */
    val modelo: String? = null,
    /** Index into the list colours; any number is taken (it wraps around). */
    val color: Int = 0,
    /** The state a new item of a collection gets: the last one picked when adding. */
    val addAs: String? = null,
    /** A [ORDENS] key. Null: the most recently added first. */
    val sort: String? = null,
    val createdOn: String = "",
)

/** What a public site says about an item. Every field but [source] may be missing. */
@Serializable
data class Ficha(
    /** Where it came from: one of the `FONTE_` keys. */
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

@Serializable
data class Item(
    val id: String,
    val listId: String,
    val title: String,
    /** Simple lists: ticked off. */
    val done: Boolean = false,
    /** Collections: a key of the list's [Modelo.estados]. */
    val status: String? = null,
    /** 1 to 5 stars. */
    val rating: Int? = null,
    val note: String = "",
    /** The episode, page or track reached. */
    val progress: Int? = null,
    /** ISO day. */
    val addedOn: String = "",
    /** The day it was ticked off or reached [ESTADO_FEITO], ISO. */
    val doneOn: String? = null,
    val ficha: Ficha? = null,
)

/** `listas/listas.json`, and `listas` in the backup. Items are kept in the order they were added. */
@Serializable
data class ListasFile(
    val lists: List<Lista> = emptyList(),
    val items: List<Item> = emptyList(),
)

const val FONTE_ANILIST = "anilist"
const val FONTE_TVMAZE = "tvmaze"
const val FONTE_TMDB_FILME = "tmdb-filme"
const val FONTE_TMDB_SERIE = "tmdb-serie"
const val FONTE_WIKIPEDIA = "wikipedia"
const val FONTE_OPENLIBRARY = "openlibrary"
const val FONTE_DEEZER = "deezer"
const val FONTE_STEAM = "steam"
const val FONTE_LINK = "link"

/** The site's name, for "Abrir no …" and the line at the bottom of an item. */
fun fonteLabel(source: String): String = when (source) {
    FONTE_ANILIST -> "AniList"
    FONTE_TVMAZE -> "TVmaze"
    FONTE_TMDB_FILME, FONTE_TMDB_SERIE -> "TMDB"
    FONTE_WIKIPEDIA -> "Wikipédia"
    FONTE_OPENLIBRARY -> "Open Library"
    FONTE_DEEZER -> "Deezer"
    FONTE_STEAM -> "Steam"
    else -> "site"
}

// ---------------------------------------------------------------- Modelos

const val ESTADO_QUERO = "quero"
const val ESTADO_AGORA = "agora"
const val ESTADO_FEITO = "feito"
const val ESTADO_PAREI = "parei"

data class Estado(val key: String, val label: String)

/**
 * What a collection holds. It decides where a search looks, the words of its states ("Quero ver",
 * "Lido") and what its progress counts.
 */
enum class Modelo(
    val key: String,
    val label: String,
    /** "Procurar um filme…": the hint of the search field. */
    val hint: String,
    /** One line for the "Nova lista" sheet. */
    val about: String,
    val estados: List<Estado>,
    /** What [Item.progress] counts ("Episódio"), or null when there is no progress. */
    val unidade: String? = null,
    /** "vistos": how a count of finished items reads (plural; the singular drops the last s). */
    val feitos: String,
    /** "por ver": how a count of wanted items reads. */
    val porFazer: String,
) {
    FILMES(
        "filmes", "Filmes", "Procurar um filme ou colar um link",
        "Procura pelo nome: capa, ano, realizador e sinopse.",
        listOf(Estado(ESTADO_QUERO, "Quero ver"), Estado(ESTADO_FEITO, "Visto")),
        feitos = "vistos", porFazer = "por ver",
    ),
    SERIES(
        "series", "Séries", "Procurar uma série ou colar um link",
        "Capa, ano, canal e o episódio em que vais.",
        listOf(Estado(ESTADO_QUERO, "Quero ver"), Estado(ESTADO_AGORA, "A ver"), Estado(ESTADO_FEITO, "Vista"), Estado(ESTADO_PAREI, "Desisti")),
        unidade = "Episódio", feitos = "vistas", porFazer = "por ver",
    ),
    ANIME(
        "anime", "Anime", "Procurar um anime ou colar um link",
        "Do AniList e do MyAnimeList, com os episódios.",
        listOf(Estado(ESTADO_QUERO, "Quero ver"), Estado(ESTADO_AGORA, "A ver"), Estado(ESTADO_FEITO, "Visto"), Estado(ESTADO_PAREI, "Desisti")),
        unidade = "Episódio", feitos = "vistos", porFazer = "por ver",
    ),
    LIVROS(
        "livros", "Livros", "Procurar um livro ou colar um link",
        "Capa, autor, ano e a página em que vais.",
        listOf(Estado(ESTADO_QUERO, "Quero ler"), Estado(ESTADO_AGORA, "A ler"), Estado(ESTADO_FEITO, "Lido"), Estado(ESTADO_PAREI, "Desisti")),
        unidade = "Página", feitos = "lidos", porFazer = "por ler",
    ),
    JOGOS(
        "jogos", "Jogos", "Procurar um jogo ou colar um link",
        "Da Wikipédia e da Steam, com capa e ano.",
        listOf(Estado(ESTADO_QUERO, "Quero jogar"), Estado(ESTADO_AGORA, "A jogar"), Estado(ESTADO_FEITO, "Jogado"), Estado(ESTADO_PAREI, "Desisti")),
        feitos = "jogados", porFazer = "por jogar",
    ),
    MUSICA(
        "musica", "Álbuns", "Procurar um álbum ou colar um link",
        "Do Deezer: capa, artista e faixas.",
        listOf(Estado(ESTADO_QUERO, "Quero ouvir"), Estado(ESTADO_FEITO, "Ouvido")),
        feitos = "ouvidos", porFazer = "por ouvir",
    ),
    OUTRO(
        "outro", "Outro", "Procurar na Wikipédia ou colar um link",
        "Qualquer coisa: procura na Wikipédia ou cola um link.",
        listOf(Estado(ESTADO_QUERO, "Quero"), Estado(ESTADO_AGORA, "Em curso"), Estado(ESTADO_FEITO, "Feito")),
        feitos = "feitos", porFazer = "por fazer",
    ),
    ;

    fun estado(key: String?): Estado? = estados.firstOrNull { it.key == key }

    companion object {
        fun of(key: String?): Modelo? = entries.firstOrNull { it.key == key }
    }
}

val Lista.tipo: Modelo? get() = Modelo.of(modelo)

/** The state a new item of [list] gets. */
fun Lista.novoEstado(): String {
    val modelo = tipo ?: return ESTADO_QUERO
    return modelo.estado(addAs)?.key ?: modelo.estados.first().key
}

/** How a collection can be ordered: key to label. */
val ORDENS: List<Pair<String, String>> = listOf(
    "recentes" to "Mais recentes",
    "titulo" to "Título",
    "ano" to "Ano",
    "nota" to "A tua nota",
)

// ---------------------------------------------------------------- Changes

/** A new list. A collection without a name takes its kind's ("Filmes"); a simple one is "Lista". */
fun novaLista(id: String, name: String, modelo: Modelo?, color: Int, today: String): Lista =
    Lista(
        id = id,
        name = name.trim().ifBlank { modelo?.label ?: "Lista" },
        modelo = modelo?.key,
        color = color,
        createdOn = today,
    )

/** A new item of [list]: ticked off nowhere, in the list's state for new items when it is a collection. */
fun novoItem(id: String, list: Lista, title: String, ficha: Ficha?, today: String): Item {
    val status = if (list.tipo != null) list.novoEstado() else null
    return Item(
        id = id,
        listId = list.id,
        title = title.trim(),
        status = status,
        addedOn = today,
        doneOn = if (status == ESTADO_FEITO) today else null,
        ficha = ficha,
    )
}

fun ListasFile.updateItem(id: String, change: (Item) -> Item): ListasFile =
    copy(items = items.map { if (it.id == id) change(it) else it })

fun ListasFile.updateList(id: String, change: (Lista) -> Lista): ListasFile =
    copy(lists = lists.map { if (it.id == id) change(it) else it })

/** Ticks a simple item off or back on. */
fun Item.toggled(today: String): Item =
    if (done) copy(done = false, doneOn = null) else copy(done = true, doneOn = today)

/**
 * Moves an item to [status]. Reaching [ESTADO_FEITO] keeps the day it happened (and fills the
 * progress, when the total is known); leaving it forgets the day.
 */
fun Item.withStatus(status: String, today: String): Item = when {
    status == this.status -> this
    status == ESTADO_FEITO -> copy(
        status = status,
        doneOn = doneOn ?: today,
        progress = ficha?.total ?: progress,
    )
    else -> copy(status = status, doneOn = null)
}

/**
 * The episode or page reached, never below 0 nor past the total. Reaching the total finishes it;
 * starting something that was only wanted moves it to "A ver" / "A ler".
 */
fun Item.withProgress(value: Int, list: Lista, today: String): Item {
    val total = ficha?.total
    val clamped = value.coerceAtLeast(0).let { if (total != null && total > 0) it.coerceAtMost(total) else it }
    val modelo = list.tipo
    val moved = copy(progress = clamped)
    return when {
        total != null && total > 0 && clamped >= total -> moved.withStatus(ESTADO_FEITO, today)
        clamped > 0 && status == ESTADO_QUERO && modelo?.estado(ESTADO_AGORA) != null -> moved.withStatus(ESTADO_AGORA, today)
        else -> moved
    }
}

/**
 * Moves an item to another list. Into a collection it takes that list's state for new items (or
 * its finished state when it was ticked off); into a simple list it is ticked off when it was finished.
 */
fun Item.movedTo(target: Lista, today: String): Item {
    val finished = done || status == ESTADO_FEITO
    return if (target.tipo == null) {
        copy(listId = target.id, status = null, done = finished, doneOn = if (finished) doneOn ?: today else null)
    } else {
        val modelo = target.tipo!!
        val status = when {
            finished -> ESTADO_FEITO
            modelo.estado(status) != null -> status!!
            else -> target.novoEstado()
        }
        copy(listId = target.id, status = status, done = false, doneOn = if (status == ESTADO_FEITO) doneOn ?: today else null)
    }
}

/** Fills what the new record knows and the old one did not. The person's own fields stay. */
fun Ficha.mergedWith(more: Ficha): Ficha = copy(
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

fun ListasFile.deleteList(id: String): ListasFile =
    copy(lists = lists.filterNot { it.id == id }, items = items.filterNot { it.listId == id })

// ---------------------------------------------------------------- Reading

fun ListasFile.itemsOf(listId: String): List<Item> = items.filter { it.listId == listId }

/**
 * A collection's items as the grid shows them: of one state ([filter], null for all) and in the
 * list's order. The newest first is the default; titles compare without accents or case.
 */
fun colecao(items: List<Item>, list: Lista, filter: String?): List<Item> {
    val shown = items.filter { it.listId == list.id && (filter == null || it.status == filter) }
    val indexed = shown.withIndex()
    val sorted = when (list.sort) {
        "titulo" -> indexed.sortedBy { normalizeTitle(it.value.title) }
        "ano" -> indexed.sortedWith(compareByDescending<IndexedValue<Item>> { it.value.ficha?.year ?: Int.MIN_VALUE }.thenByDescending { it.index })
        "nota" -> indexed.sortedWith(compareByDescending<IndexedValue<Item>> { it.value.rating ?: 0 }.thenByDescending { it.index })
        else -> indexed.sortedWith(compareByDescending<IndexedValue<Item>> { it.value.addedOn }.thenByDescending { it.index })
    }
    return sorted.map { it.value }
}

/** A simple list: what is still open, in the order it was added, then what was ticked off (latest first). */
fun simples(items: List<Item>, listId: String): Pair<List<Item>, List<Item>> {
    val mine = items.filter { it.listId == listId }
    val open = mine.filterNot { it.done }
    val done = mine.withIndex().filter { it.value.done }
        .sortedWith(compareByDescending<IndexedValue<Item>> { it.value.doneOn.orEmpty() }.thenByDescending { it.index })
        .map { it.value }
    return open to done
}

/** "1 visto" / "12 vistos": a count with the word of [modelo], singular for one. */
fun contagem(n: Int, plural: String): String = if (n == 1) "1 ${plural.removeSuffix("s")}" else "$n $plural"

/** The line under a list's name: "12 vistos · 4 por ver", "3 por fazer · 2 feitos", or "Vazia". */
fun resumo(list: Lista, items: List<Item>): String {
    val mine = items.filter { it.listId == list.id }
    if (mine.isEmpty()) return "Vazia"
    val modelo = list.tipo
    if (modelo == null) {
        val open = mine.count { !it.done }
        val done = mine.size - open
        return listOfNotNull(
            if (open > 0) "$open por fazer" else "Tudo feito",
            if (done > 0) contagem(done, "feitos") else null,
        ).joinToString(" · ")
    }
    val feitos = mine.count { it.status == ESTADO_FEITO }
    val agora = mine.count { it.status == ESTADO_AGORA }
    val quero = mine.count { it.status == ESTADO_QUERO }
    return listOfNotNull(
        if (feitos > 0) contagem(feitos, modelo.feitos) else null,
        if (agora > 0) "$agora ${modelo.estado(ESTADO_AGORA)?.label?.lowercase()}" else null,
        if (quero > 0) "$quero ${modelo.porFazer}" else null,
    ).joinToString(" · ").ifBlank { contagem(mine.size, "itens") }
}

/** Lower case, no accents, letters and digits only: "Dune: Part Two" and "dune part two" match. */
fun normalizeTitle(text: String): String =
    stripAccents(text).lowercase().filter { it.isLetterOrDigit() }

/** An item already kept, with its list: shown next to a search result so it is not added twice. */
data class JaTem(val item: Item, val list: Lista)

/**
 * The item that is already [ficha] (same site and id) or, failing that, has the same title (and
 * year, when both have one) in a list of the same kind. Items of [listId] come first.
 */
fun jaTem(file: ListasFile, listId: String, title: String, ficha: Ficha?): JaTem? {
    val lists = file.lists.associateBy { it.id }
    val kind = lists[listId]?.modelo
    val key = normalizeTitle(title)
    val matches = file.items.filter { item ->
        val list = lists[item.listId] ?: return@filter false
        val sameRecord = ficha != null && ficha.sourceId.isNotBlank() &&
            item.ficha?.source == ficha.source && item.ficha?.sourceId == ficha.sourceId
        val sameTitle = key.isNotEmpty() && list.modelo == kind && normalizeTitle(item.title) == key &&
            (ficha?.year == null || item.ficha?.year == null || ficha.year == item.ficha?.year)
        sameRecord || sameTitle
    }
    val item = matches.firstOrNull { it.listId == listId } ?: matches.firstOrNull() ?: return null
    return JaTem(item, lists.getValue(item.listId))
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
fun modeloDoLink(url: String): Modelo? {
    val host = hostOf(url)
    val path = url.substringAfter(host, "").lowercase()
    return when {
        host.endsWith("anilist.co") || host.endsWith("myanimelist.net") || host.endsWith("crunchyroll.com") -> Modelo.ANIME
        host.endsWith("letterboxd.com") -> Modelo.FILMES
        host.endsWith("themoviedb.org") && path.startsWith("/tv") -> Modelo.SERIES
        host.endsWith("themoviedb.org") -> Modelo.FILMES
        host.endsWith("tvmaze.com") || host.endsWith("serializd.com") -> Modelo.SERIES
        host.endsWith("imdb.com") -> Modelo.FILMES
        host.endsWith("goodreads.com") || host.endsWith("openlibrary.org") || host.endsWith("bertrand.pt") || host.endsWith("wook.pt") -> Modelo.LIVROS
        host.endsWith("steampowered.com") || host.endsWith("backloggd.com") || host.endsWith("nintendo.com") || host.endsWith("playstation.com") -> Modelo.JOGOS
        host.endsWith("deezer.com") || host.endsWith("spotify.com") || host.endsWith("music.apple.com") || host.endsWith("bandcamp.com") -> Modelo.MUSICA
        else -> null
    }
}

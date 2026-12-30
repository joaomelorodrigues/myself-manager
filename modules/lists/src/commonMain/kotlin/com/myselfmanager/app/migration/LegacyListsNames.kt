package com.myselfmanager.app.migration

import com.myselfmanager.app.lists.ListsFile
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.preferences

/*
 * Lists' names as an older version saved them, in Portuguese until December 2026: the kinds,
 * states, sorts and sources in lists.json and backups, two field names, and the TMDB key's
 * preferences file. The names the whole app shares are in core's LegacyNames.kt.
 */

private val LIST_KINDS = mapOf(
    "filmes" to "movies",
    "livros" to "books",
    "jogos" to "games",
    "musica" to "music",
    "outro" to "other",
)

private val LIST_STATES = mapOf(
    "quero" to "wanted",
    "agora" to "ongoing",
    "feito" to "done",
    "parei" to "dropped",
)

private val LIST_SORTS = mapOf(
    "recentes" to "recent",
    "titulo" to "title",
    "ano" to "year",
    "nota" to "rating",
)

private val LIST_SOURCES = mapOf(
    "tmdb-filme" to "tmdb-movie",
    "tmdb-serie" to "tmdb-series",
)

fun ListsFile.inEnglish(): ListsFile = copy(
    lists = lists.map { list ->
        list.copy(
            kind = list.kind?.let { LIST_KINDS[it] ?: it },
            addAs = list.addAs?.let { LIST_STATES[it] ?: it },
            sort = list.sort?.let { LIST_SORTS[it] ?: it },
        )
    },
    items = items.map { item ->
        item.copy(
            status = item.status?.let { LIST_STATES[it] ?: it },
            record = item.record?.let { it.copy(source = LIST_SOURCES[it.source] ?: it.source) },
        )
    },
)

/** Fields of a list and of an item as an older version named them, in saved lists and backups. */
object LegacyListFields {
    const val KIND = "modelo"
    const val RECORD = "ficha"
}

/** The TMDB key moved from the "listas" preferences file to [file]. */
fun migrateListsPrefs(context: PlatformContext, file: String, key: String) {
    val old = context.preferences("listas")
    if (!old.contains(key)) return
    val new = context.preferences(file)
    if (!new.contains(key)) new.edit().putString(key, old.getString(key, null)).commit()
    old.edit().remove(key).commit()
}

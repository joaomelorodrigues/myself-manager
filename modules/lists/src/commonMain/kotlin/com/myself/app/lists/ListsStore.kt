package com.myself.app.lists

import com.myself.app.migration.inEnglish
import com.myself.app.migration.migrateLegacyFiles
import com.myself.app.migration.migrateListsPrefs
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.delete
import com.myself.app.platform.isFile
import com.myself.app.platform.lastModified
import com.myself.app.platform.mkdirs
import com.myself.app.platform.preferences
import com.myself.app.platform.readText
import com.myself.app.platform.renameTo
import com.myself.app.platform.writeText
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.Path
import kotlin.time.Instant

/**
 * Lists and items in filesDir (`lists/lists.json`): the person's own and those shared with them,
 * kept the same as the Myself Server's by [ListsServer]. The page and a sync both change it, each
 * through [update], one at a time.
 */
class ListsStore(root: Path) {
    init {
        migrateLegacyFiles(root)
    }

    private val folder = root / "lists"
    private val file = folder / "lists.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** The file, its items in their order with a place each ([ranked]; an older file has none yet). */
    fun read(): ListsFile = synchronized(lock) { load() }

    /** When it last changed; null when there is none. */
    fun changedAt(): Instant? = file.lastModified().takeIf { file.isFile && it > 0 }?.let(Instant::fromEpochMilliseconds)

    fun write(data: ListsFile): Unit = synchronized(lock) { save(data) }

    /** [change] made to the file as it is now, with nothing else writing it meanwhile; what it is after. */
    fun update(change: (ListsFile) -> ListsFile): ListsFile = synchronized(lock) {
        val before = load()
        val after = change(before)
        if (after != before) save(after)
        after
    }

    private fun load(): ListsFile {
        if (!file.isFile) return ListsFile()
        return runCatching { json.decodeFromString<ListsFile>(file.readText()).inEnglish().ranked() }.getOrDefault(ListsFile())
    }

    private fun save(data: ListsFile) {
        folder.mkdirs()
        val text = json.encodeToString(data)
        val tmp = folder / (file.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
    }

    private companion object {
        // One for every store: the page's and a sync's are different objects on the same file.
        val lock = SynchronizedObject()
    }
}

/**
 * The TMDB key, when the person pasted one: films and series are then searched there. It stays on
 * the phone and out of the backup.
 */
object ListsPrefs {
    private const val FILE = "lists"
    private const val TMDB = "tmdb"

    fun tmdbKey(context: PlatformContext): String? =
        prefs(context).getString(TMDB, null)?.trim()?.takeIf { it.isNotEmpty() }

    fun setTmdbKey(context: PlatformContext, key: String?) {
        val clean = key?.trim().orEmpty()
        val editor = prefs(context).edit()
        if (clean.isEmpty()) editor.remove(TMDB) else editor.putString(TMDB, clean)
        editor.apply()
    }

    private fun prefs(context: PlatformContext) = context.preferences(FILE).also { migrateListsPrefs(context, FILE, TMDB) }
}

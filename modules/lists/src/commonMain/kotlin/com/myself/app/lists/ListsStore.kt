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

/** Lists and items in filesDir (`lists/lists.json`), kept the same on the NAS by [ListsNas]. */
class ListsStore(root: Path) {
    init {
        migrateLegacyFiles(root)
    }

    private val folder = root / "lists"
    private val file = folder / "lists.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = SynchronizedObject()

    fun read(): ListsFile = synchronized(lock) {
        if (!file.isFile) return@synchronized ListsFile()
        runCatching { json.decodeFromString<ListsFile>(file.readText()).inEnglish() }.getOrDefault(ListsFile())
    }

    /** When it last changed; null when there is none. */
    fun changedAt(): Instant? = file.lastModified().takeIf { file.isFile && it > 0 }?.let(Instant::fromEpochMilliseconds)

    fun write(data: ListsFile): Unit = synchronized(lock) {
        folder.mkdirs()
        val text = json.encodeToString(data)
        val tmp = folder / (file.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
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

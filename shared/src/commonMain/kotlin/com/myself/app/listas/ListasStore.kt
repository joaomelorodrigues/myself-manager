package com.myself.app.listas

import com.myself.app.platform.PlatformContext
import com.myself.app.platform.delete
import com.myself.app.platform.isFile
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

/** Lists and items stay in filesDir (`listas/listas.json`). They are not uploaded. */
class ListasStore(root: Path) {
    private val folder = root / "listas"
    private val file = folder / "listas.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = SynchronizedObject()

    fun read(): ListasFile = synchronized(lock) {
        if (!file.isFile) return@synchronized ListasFile()
        runCatching { json.decodeFromString<ListasFile>(file.readText()) }.getOrDefault(ListasFile())
    }

    fun write(data: ListasFile): Unit = synchronized(lock) {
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
 * The TMDB key, when the person pasted one: films and series are then searched there, with
 * Portuguese titles. It stays on the phone and out of the backup.
 */
object ListasPrefs {
    private const val FILE = "listas"
    private const val TMDB = "tmdb"

    fun tmdbKey(context: PlatformContext): String? =
        context.preferences(FILE).getString(TMDB, null)?.trim()?.takeIf { it.isNotEmpty() }

    fun setTmdbKey(context: PlatformContext, key: String?) {
        val clean = key?.trim().orEmpty()
        val editor = context.preferences(FILE).edit()
        if (clean.isEmpty()) editor.remove(TMDB) else editor.putString(TMDB, clean)
        editor.apply()
    }
}

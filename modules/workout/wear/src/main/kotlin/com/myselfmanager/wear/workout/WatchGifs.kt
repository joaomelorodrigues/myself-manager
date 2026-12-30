package com.myselfmanager.wear.workout

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The exercise animations the phone sent, kept in filesDir/gifs so the workout shows them with
 * the phone away and no internet. [have] lets the screens follow as they arrive.
 */
object WatchGifs {
    private val safeName = Regex("^[A-Za-z0-9_-]+\\.gif$")
    private var dir: File? = null
    private val _have = MutableStateFlow<Set<String>>(emptySet())

    val have: StateFlow<Set<String>> = _have.asStateFlow()

    fun init(context: Context) {
        val folder = File(context.filesDir, "gifs")
        if (dir == folder) return
        dir = folder
        _have.value = folder.list()?.filter { safeName.matches(it) }?.toSet().orEmpty()
    }

    fun has(name: String): Boolean = name in _have.value

    /** The file for [name] when it is on the watch. */
    fun file(name: String?): File? {
        val folder = dir ?: return null
        return name?.takeIf { it in _have.value }?.let { File(folder, it) }
    }

    /** Keeps [bytes] as [name]; a name that is not a plain GIF file name is refused. */
    suspend fun save(name: String, bytes: ByteArray) {
        val folder = dir ?: return
        if (!safeName.matches(name) || bytes.isEmpty()) return
        withContext(Dispatchers.IO) {
            folder.mkdirs()
            val tmp = File(folder, "$name.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(File(folder, name))) tmp.delete()
        }
        _have.value = _have.value + name
    }
}

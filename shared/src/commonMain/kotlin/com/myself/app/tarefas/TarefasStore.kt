package com.myself.app.tarefas

import com.myself.app.platform.delete
import com.myself.app.platform.isFile
import com.myself.app.platform.mkdirs
import com.myself.app.platform.readText
import com.myself.app.platform.renameTo
import com.myself.app.platform.writeText
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.Path

/** Projects and tasks stay in filesDir (`tarefas/tarefas.json`). They are not uploaded. */
class TarefasStore(root: Path) {
    private val folder = root / "tarefas"
    private val file = folder / "tarefas.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = SynchronizedObject()

    fun read(): TarefasFile = synchronized(lock) {
        if (!file.isFile) return@synchronized TarefasFile()
        runCatching { json.decodeFromString<TarefasFile>(file.readText()) }.getOrDefault(TarefasFile())
    }

    fun write(data: TarefasFile): Unit = synchronized(lock) {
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

package com.myself.app.tasks

import com.myself.app.migration.inEnglish
import com.myself.app.migration.migrateLegacyFiles
import com.myself.app.platform.delete
import com.myself.app.platform.isFile
import com.myself.app.platform.lastModified
import com.myself.app.platform.mkdirs
import com.myself.app.platform.readText
import com.myself.app.platform.renameTo
import com.myself.app.platform.writeText
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.Path
import kotlin.time.Instant

/** Projects and tasks in filesDir (`tasks/tasks.json`), kept the same on the NAS by [TasksNas]. */
class TasksStore(root: Path) {
    init {
        migrateLegacyFiles(root)
    }

    private val folder = root / "tasks"
    private val file = folder / "tasks.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = SynchronizedObject()

    fun read(): TasksFile = synchronized(lock) {
        if (!file.isFile) return@synchronized TasksFile()
        runCatching { json.decodeFromString<TasksFile>(file.readText()).inEnglish() }.getOrDefault(TasksFile())
    }

    /** When it last changed; null when there is none. */
    fun changedAt(): Instant? = file.lastModified().takeIf { file.isFile && it > 0 }?.let(Instant::fromEpochMilliseconds)

    fun write(data: TasksFile): Unit = synchronized(lock) {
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

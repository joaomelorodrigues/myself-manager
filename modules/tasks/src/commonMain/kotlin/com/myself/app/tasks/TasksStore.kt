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

/**
 * Projects and tasks in filesDir (`tasks/tasks.json`), kept the same as the Myself Server's by
 * [TasksServer]. The page and a sync both change it, each through [update], one at a time.
 */
class TasksStore(root: Path) {
    init {
        migrateLegacyFiles(root)
    }

    private val folder = root / "tasks"
    private val file = folder / "tasks.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** The file, its tasks in their order with a place each ([ranked]; an older file has none yet). */
    fun read(): TasksFile = synchronized(lock) { load() }

    /** When it last changed; null when there is none. */
    fun changedAt(): Instant? = file.lastModified().takeIf { file.isFile && it > 0 }?.let(Instant::fromEpochMilliseconds)

    fun write(data: TasksFile): Unit = synchronized(lock) { save(data) }

    /** [change] made to the file as it is now, with nothing else writing it meanwhile; what it is after. */
    fun update(change: (TasksFile) -> TasksFile): TasksFile = synchronized(lock) {
        val before = load()
        val after = change(before)
        if (after != before) save(after)
        after
    }

    private fun load(): TasksFile {
        if (!file.isFile) return TasksFile()
        return runCatching { json.decodeFromString<TasksFile>(file.readText()).inEnglish().ranked() }.getOrDefault(TasksFile())
    }

    private fun save(data: TasksFile) {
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

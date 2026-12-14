package com.myself.app.tasks

import com.myself.app.migration.NasToServer
import com.myself.app.platform.filesPath
import com.myself.app.server.DocumentServer
import com.myself.app.server.EntryKey
import com.myself.app.server.EntrySource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement

/** Tasks' entries on the Myself Server: a project (with its sections), and a task. */
const val ENTRY_PROJECT = "project"
const val ENTRY_TASK = "task"

/**
 * Tasks on the Myself Server, in the person's own space: each project and each task is an entry,
 * so two phones changing different tasks never undo each other. Before its first sync it takes
 * its last copy on the NAS ([NasToServer]).
 */
val TasksServer = DocumentServer(
    module = { TasksModule },
    personal = { TasksEntries(TasksStore(it.filesPath)) },
    before = { NasToServer.move(it, TasksModule, TasksNas) },
)

/** The projects and tasks of the phone, as entries. */
internal class TasksEntries(private val store: TasksStore) : EntrySource {
    override val collections = setOf(ENTRY_PROJECT, ENTRY_TASK)

    override fun read(): Map<EntryKey, JsonElement> = store.read().entries()

    override fun write(changes: Map<EntryKey, JsonElement?>) {
        store.update { it.taking(changes) }
    }
}

private val entryJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

internal fun TasksFile.entries(): Map<EntryKey, JsonElement> = buildMap {
    projects.forEach { put(EntryKey(ENTRY_PROJECT, it.id), entryJson.encodeToJsonElement(it)) }
    tasks.forEach { put(EntryKey(ENTRY_TASK, it.id), entryJson.encodeToJsonElement(it)) }
}

/**
 * What the server sent kept in the file: each project or task in its place, a new one after the
 * others, a deleted one gone. An entry the phone can't read is left out.
 */
internal fun TasksFile.taking(changes: Map<EntryKey, JsonElement?>): TasksFile {
    val projects = projects.toMutableList()
    val tasks = tasks.toMutableList()
    for ((key, value) in changes) {
        when (key.collection) {
            ENTRY_PROJECT -> {
                val at = projects.indexOfFirst { it.id == key.id }
                val project = value?.let { runCatching { entryJson.decodeFromJsonElement<Project>(it) }.getOrNull()?.takeIf { it.id == key.id } ?: continue }
                when {
                    project == null -> if (at >= 0) projects.removeAt(at)
                    at >= 0 -> projects[at] = project
                    else -> projects += project
                }
            }
            ENTRY_TASK -> {
                val at = tasks.indexOfFirst { it.id == key.id }
                val task = value?.let { runCatching { entryJson.decodeFromJsonElement<Task>(it) }.getOrNull()?.takeIf { it.id == key.id } ?: continue }
                when {
                    task == null -> if (at >= 0) tasks.removeAt(at)
                    at >= 0 -> tasks[at] = task
                    else -> tasks += task
                }
            }
        }
    }
    return TasksFile(projects, tasks).inPlaceOrder().ranked()
}

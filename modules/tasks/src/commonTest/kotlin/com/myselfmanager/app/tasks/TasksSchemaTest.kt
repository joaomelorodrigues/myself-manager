package com.myselfmanager.app.tasks

import com.myselfmanager.app.sharelink.EntrySchemas
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

/** What an assistant writes to Tasks is checked against what Tasks itself writes: every field, and no other. */
class TasksSchemaTest {
    @Test
    fun theSchemasAreTasksOwnEntries() {
        val project = Project("p1", "Home", color = 3, sections = listOf(TaskSection("s1", "To do")))
        val task = Task(
            id = "t1", name = "Call Ana", notes = "About Sunday", done = true, completedOn = "2026-12-14", due = "2026-12-14",
            repeat = "weekly", priority = "high", projectId = "p1", sectionId = "s1", subtasks = listOf(Subtask("st", "Number", true)),
            createdOn = "2026-12-01", nextId = "t2", pos = 1.5,
        )
        for ((key, data) in TasksFile(listOf(project), listOf(task)).entries()) {
            assertEquals(emptyList(), EntrySchemas.check("tasks", key.collection, key.id, data), key.toString())
            assertEquals(EntrySchemas.fields("tasks", key.collection), data.jsonObject.keys, key.toString())
        }
    }
}

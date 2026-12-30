package com.myselfmanager.app.migration

import com.myselfmanager.app.tasks.TasksFile

/*
 * Tasks' names as an older version saved them, in Portuguese until December 2026: how a task
 * repeats and its priority, in tasks.json and backups. The names the whole app shares are in
 * core's LegacyNames.kt.
 */

private val TASK_REPEATS = mapOf(
    "dia" to "daily",
    "semana" to "weekly",
    "mes" to "monthly",
    "ano" to "yearly",
)

private val TASK_PRIORITIES = mapOf(
    "alta" to "high",
    "media" to "medium",
    "baixa" to "low",
)

fun TasksFile.inEnglish(): TasksFile = copy(
    tasks = tasks.map { task ->
        task.copy(
            repeat = task.repeat?.let { TASK_REPEATS[it] ?: it },
            priority = task.priority?.let { TASK_PRIORITIES[it] ?: it },
        )
    },
)

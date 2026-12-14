package com.myself.app.tasks

import com.myself.app.modules.NasJsonFile
import com.myself.app.platform.filesPath

/** Tasks' folder on the NAS, below the base folder. */
const val TASKS_FOLDER = "Tasks"

/** The file it keeps there: the projects and the tasks, as on the phone. */
const val TASKS_NAS_FILE = "tasks.json"

/**
 * Tasks on the NAS: its whole file, kept the same on both sides. A change on the phone goes up;
 * one made on the NAS (by hand, or by an assistant) comes down ([NasJsonFile]).
 */
val TasksNas = NasJsonFile(
    module = { TasksModule },
    folder = TASKS_FOLDER,
    name = TASKS_NAS_FILE,
    serializer = TasksFile.serializer(),
    read = { TasksStore(it.filesPath).read() },
    write = { context, data -> TasksStore(context.filesPath).write(data) },
    changedAt = { TasksStore(it.filesPath).changedAt() },
    isEmpty = { it.projects.isEmpty() && it.tasks.isEmpty() },
    describe = { file ->
        val projects = file.projects.size.let { if (it == 1) "1 project" else "$it projects" }
        val tasks = file.tasks.size.let { if (it == 1) "1 task" else "$it tasks" }
        "$projects, $tasks"
    },
)

package com.myselfmanager.app.tasks

import com.myselfmanager.app.server.inPlaceOrder
import com.myselfmanager.app.server.mergeById
import com.myselfmanager.app.server.ranked

/*
 * The order of the tasks, kept as a place each ([Task.pos]) rather than by where they are in the
 * file, and the page's changes put onto a file that a sync changed meanwhile, so that two phones
 * changing Tasks never undo each other.
 */

/** Where a task's place counts: its project's section, or among the tasks of no project. */
private fun Task.placeGroup(): Pair<String?, String?> = projectId to sectionId

/** Every task with a place that agrees with the order it is in, section by section ([ranked]). */
fun TasksFile.ranked(): TasksFile {
    val ranked = tasks.ranked({ it.placeGroup() }, { it.pos }) { task, pos -> task.copy(pos = pos) }
    return if (ranked === tasks) this else copy(tasks = ranked)
}

/** The tasks of each section in the order of their places, the same on every phone. */
fun TasksFile.inPlaceOrder(): TasksFile {
    val sorted = tasks.inPlaceOrder({ it.placeGroup() }, { it.pos }, { it.id })
    return if (sorted === tasks) this else copy(tasks = sorted)
}

/**
 * What the page changed from [base] to [mine], put onto [this] (the file as a sync may have left
 * it): each project and task changed on the page is the page's, every other is as the file has it.
 */
fun TasksFile.withChanges(base: TasksFile, mine: TasksFile): TasksFile {
    val projects = mergeById(projects, base.projects, mine.projects) { it.id }
    val tasks = mergeById(tasks, base.tasks, mine.tasks) { it.id }
    if (projects === this.projects && tasks === this.tasks) return this
    return TasksFile(projects, tasks).inPlaceOrder().ranked()
}

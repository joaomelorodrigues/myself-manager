package com.myself.app.tasks

import com.myself.app.platform.plusDays
import com.myself.app.platform.plusMonths
import com.myself.app.platform.plusWeeks
import com.myself.app.platform.plusYears
import com.myself.app.platform.stripAccents
import com.myself.app.ui.shortDate
import com.myself.app.ui.weekdayName
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.serialization.Serializable

/*
 * Tasks: projects with sections, tasks with a due day, subtasks and a description. One person
 * uses it, so there is no assignee: every task is "mine". The data and every change to it are
 * plain functions here, tested on their own; the view model only keeps the state and saves it.
 */

@Serializable
data class TaskSection(val id: String, val name: String)

@Serializable
data class Project(
    val id: String,
    val name: String,
    /** Index into the project colours; any number is taken (it wraps around). */
    val color: Int = 0,
    /** The columns of the board and the groups of the list, in order. Never empty. */
    val sections: List<TaskSection> = emptyList(),
)

@Serializable
data class Subtask(val id: String, val name: String, val done: Boolean = false)

@Serializable
data class Task(
    val id: String,
    val name: String,
    /** The description. */
    val notes: String = "",
    val done: Boolean = false,
    /** The day it was completed, ISO (`2026-11-20`). */
    val completedOn: String? = null,
    /** The due day, ISO. */
    val due: String? = null,
    /** A [REPEATS] key. With a due day, completing the task makes the next one. */
    val repeat: String? = null,
    /** A [PRIORITIES] key. */
    val priority: String? = null,
    val projectId: String? = null,
    val sectionId: String? = null,
    val subtasks: List<Subtask> = emptyList(),
    val createdOn: String = "",
    /** The next occurrence, made when this repeating task was completed. */
    val nextId: String? = null,
    /**
     * Its place in its section (or among the tasks of no project): the tasks are in this order
     * ([ranked]). A drag changes only the dragged task's. Null in older files.
     */
    val pos: Double? = null,
)

/** `tasks/tasks.json`, and `tasks` in the backup. Tasks are kept in the order they show ([Task.pos]). */
@Serializable
data class TasksFile(
    val projects: List<Project> = emptyList(),
    val tasks: List<Task> = emptyList(),
)

/** How often a task comes back: key to label. */
val REPEATS: List<Pair<String, String>> = listOf(
    "daily" to "Every day",
    "weekly" to "Every week",
    "monthly" to "Every month",
    "yearly" to "Every year",
)

/** Key to label, highest first. */
val PRIORITIES: List<Pair<String, String>> = listOf(
    "high" to "High",
    "medium" to "Medium",
    "low" to "Low",
)

/** The sections a new project starts with: enough for a board. */
val DEFAULT_SECTIONS: List<String> = listOf("To do", "In progress", "Done")

fun repeatLabel(key: String?): String = REPEATS.firstOrNull { it.first == key }?.second ?: "Never"

fun priorityLabel(key: String?): String? = PRIORITIES.firstOrNull { it.first == key }?.second

/** A day as the file keeps it (ISO, `2026-11-20`); null when there is none or it doesn't read. */
internal fun isoDay(text: String?): LocalDate? = text?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

fun Task.dueDate(): LocalDate? = isoDay(due)

// ---------------------------------------------------------------- Due days

/** How a due day reads next to a task: late in coral, today and tomorrow in green, the rest plain. */
enum class DueTone { LATE, SOON, LATER }

fun dueTone(due: LocalDate, today: LocalDate): DueTone = when {
    due < today -> DueTone.LATE
    due <= today.plusDays(1) -> DueTone.SOON
    else -> DueTone.LATER
}

/** "Today", "Tomorrow", "Yesterday", the weekday within the next six days, else "14 Nov" (with the year when it is another one). */
fun dueLabel(due: LocalDate, today: LocalDate): String = when (today.daysUntil(due)) {
    0 -> "Today"
    1 -> "Tomorrow"
    -1 -> "Yesterday"
    in 2..6 -> weekdayName(due)
    else -> if (due.year == today.year) shortDate(due).removeSuffix(" ${due.year}") else shortDate(due)
}

/**
 * The due day of the next occurrence: one period after [due], and after [today] when the task was
 * completed late (a daily task done two days late comes back tomorrow, not yesterday).
 */
fun nextDue(due: LocalDate, repeat: String, today: LocalDate): LocalDate? {
    fun step(date: LocalDate): LocalDate? = when (repeat) {
        "daily" -> date.plusDays(1)
        "weekly" -> date.plusWeeks(1)
        "monthly" -> date.plusMonths(1)
        "yearly" -> date.plusYears(1)
        else -> null
    }
    if (repeat == "daily") return maxOf(due, today).plusDays(1)
    var next = step(due) ?: return null
    while (next <= today) next = step(next) ?: return null
    return next
}

// ---------------------------------------------------------------- My tasks

/** The groups of "My tasks", by due day. */
enum class Bucket(val title: String) {
    TODAY("Do today"),
    WEEK("Do this week"),
    LATER("Do later"),
    NO_DATE("No due date"),
    DONE("Completed"),
}

/** Late tasks stay under "Do today" (their day shows in coral); "this week" is the next seven days. */
fun bucketOf(due: LocalDate?, today: LocalDate): Bucket = when {
    due == null -> Bucket.NO_DATE
    due <= today -> Bucket.TODAY
    due <= today.plusDays(7) -> Bucket.WEEK
    else -> Bucket.LATER
}

data class TaskGroup(val bucket: Bucket, val tasks: List<Task>)

/**
 * Open tasks grouped by due day, earliest first, and in their own order within a day. Empty groups
 * are left out. [keep] are tasks completed a moment ago on this screen: they stay in place, ticked,
 * so the tick can be seen (and undone). [showDone] adds "Completed", latest first.
 */
fun myTasks(tasks: List<Task>, today: LocalDate, showDone: Boolean = false, keep: Set<String> = emptySet()): List<TaskGroup> {
    // Each due day read once, not again for every comparison of the sort.
    val shown = tasks.filter { !it.done || it.id in keep }.map { it to it.dueDate() }
    val groups = shown.groupBy { (_, due) -> bucketOf(due, today) }
        .mapValues { (_, list) -> list.sortedBy { (_, due) -> due ?: LocalDate(9999, 12, 31) }.map { (task, _) -> task } }
    val open = listOf(Bucket.TODAY, Bucket.WEEK, Bucket.LATER, Bucket.NO_DATE)
        .mapNotNull { bucket -> groups[bucket]?.let { TaskGroup(bucket, it) } }
    if (!showDone) return open
    val done = tasks.filter { it.done && it.id !in keep }.sortedByDescending { it.completedOn.orEmpty() }.take(DONE_SHOWN)
    return if (done.isEmpty()) open else open + TaskGroup(Bucket.DONE, done)
}

/** "Completed" in "My tasks" shows the latest ones; the rest stay in their projects and in the search. */
const val DONE_SHOWN = 100

/** A task on the home screen: due today or late. */
data class TodayTask(val id: String, val name: String, val late: Boolean)

/** Open tasks due today or earlier, the oldest first. */
fun tasksForToday(tasks: List<Task>, today: LocalDate): List<TodayTask> =
    tasks.filter { !it.done }
        .mapNotNull { task -> task.dueDate()?.takeIf { it <= today }?.let { due -> due to task } }
        .sortedBy { it.first }
        .map { (due, task) -> TodayTask(task.id, task.name, late = due < today) }

// ---------------------------------------------------------------- Projects

/** The section a task shows under: its own, or the project's first when that one is gone. */
fun sectionOf(task: Task, project: Project): String? =
    project.sections.firstOrNull { it.id == task.sectionId }?.id ?: project.sections.firstOrNull()?.id

/**
 * A section and its tasks: [open] (with those just completed here), in the order a finger sets,
 * then the [done] ones.
 */
data class SectionTasks(val section: TaskSection, val open: List<Task>, val done: List<Task> = emptyList()) {
    val tasks: List<Task> get() = open + done
}

/**
 * A project's sections with their tasks, in the tasks' own order: the open ones (and those in
 * [keep], just completed here), then the completed ones when [showDone].
 */
fun projectSections(tasks: List<Task>, project: Project, showDone: Boolean = false, keep: Set<String> = emptySet()): List<SectionTasks> {
    val mine = tasks.filter { it.projectId == project.id }.groupBy { sectionOf(it, project) }
    return project.sections.map { section ->
        val all = mine[section.id].orEmpty()
        val open = all.filter { !it.done || it.id in keep }
        val done = if (showDone) all.filter { it.done && it.id !in keep } else emptyList()
        SectionTasks(section, open, done)
    }
}

fun openCount(tasks: List<Task>, projectId: String): Int = tasks.count { it.projectId == projectId && !it.done }

fun doneCount(tasks: List<Task>, projectId: String): Int = tasks.count { it.projectId == projectId && it.done }

/** "3 to do · 12 completed", for a project's row. */
fun projectSummary(tasks: List<Task>, projectId: String): String {
    val open = openCount(tasks, projectId)
    val done = doneCount(tasks, projectId)
    val left = when (open) {
        0 -> if (done == 0) "No tasks" else "All done"
        else -> "$open to do"
    }
    return if (done == 0) left else "$left · $done completed"
}

// ---------------------------------------------------------------- Search

private fun fold(text: String): String = stripAccents(text).lowercase()

/** Every word of [query] is somewhere in the task's name, description or subtasks; accents and case don't matter. */
fun matchesTask(task: Task, query: String): Boolean {
    val words = fold(query).split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return false
    val text = fold((listOf(task.name, task.notes) + task.subtasks.map { it.name }).joinToString(" "))
    return words.all { it in text }
}

/** Matching tasks, the open ones first. Nothing for a blank query. */
fun searchTasks(tasks: List<Task>, query: String): List<Task> =
    tasks.filter { matchesTask(it, query) }.sortedBy { it.done }

// ---------------------------------------------------------------- Changes

/** Every change to the file. Each returns the same file when there is nothing to change. */
object TaskEdits {
    fun add(file: TasksFile, task: Task): TasksFile = file.copy(tasks = file.tasks + task)

    fun update(file: TasksFile, id: String, block: (Task) -> Task): TasksFile =
        file.copy(tasks = file.tasks.map { if (it.id == id) block(it) else it })

    fun delete(file: TasksFile, id: String): TasksFile = file.copy(tasks = file.tasks.filterNot { it.id == id })

    /** Completes an open task, or reopens a completed one. [newId] names the next occurrence of a repeating task. */
    fun toggle(file: TasksFile, id: String, today: LocalDate, newId: () -> String): TasksFile {
        val task = file.tasks.firstOrNull { it.id == id } ?: return file
        return if (task.done) reopen(file, task) else complete(file, task, today, newId)
    }

    /** A repeating task with a due day leaves its next occurrence right after it, subtasks unticked. */
    private fun complete(file: TasksFile, task: Task, today: LocalDate, newId: () -> String): TasksFile {
        val nextDay = task.dueDate()?.let { due -> task.repeat?.let { nextDue(due, it, today) } }
        val next = nextDay?.let { day ->
            task.copy(
                id = newId(),
                due = day.toString(),
                createdOn = today.toString(),
                subtasks = task.subtasks.map { it.copy(done = false) },
                nextId = null,
            )
        }
        val done = task.copy(done = true, completedOn = today.toString(), nextId = next?.id)
        return file.copy(tasks = file.tasks.flatMap { if (it.id == task.id) listOfNotNull(done, next) else listOf(it) })
    }

    /** Reopening takes back the next occurrence the completion made, unless that one was already worked on. */
    private fun reopen(file: TasksFile, task: Task): TasksFile {
        val made = file.tasks.firstOrNull { it.id == task.nextId }
        val drop = made?.takeIf { !it.done && it.subtasks.none { sub -> sub.done } }?.id
        return file.copy(
            tasks = file.tasks.filterNot { it.id == drop }.map {
                if (it.id == task.id) it.copy(done = false, completedOn = null, nextId = null) else it
            },
        )
    }

    /** Into a project (its first section) or out of every project. */
    fun setProject(file: TasksFile, id: String, projectId: String?): TasksFile {
        val project = file.projects.firstOrNull { it.id == projectId }
        return update(file, id) { task ->
            if (task.projectId == project?.id) task else task.copy(projectId = project?.id, sectionId = project?.sections?.firstOrNull()?.id)
        }
    }

    /** To another section of its project, at the end of that section. */
    fun setSection(file: TasksFile, id: String, sectionId: String): TasksFile {
        val task = file.tasks.firstOrNull { it.id == id } ?: return file
        val project = file.projects.firstOrNull { it.id == task.projectId } ?: return file
        if (project.sections.none { it.id == sectionId } || sectionOf(task, project) == sectionId) return file
        return file.copy(tasks = file.tasks.filterNot { it.id == id } + task.copy(sectionId = sectionId))
    }

    /**
     * A task dragged onto another of its section: it takes [targetId]'s place, and the tasks
     * between step one place toward where it was. Nothing changes across projects or sections.
     */
    fun moveTo(file: TasksFile, id: String, targetId: String): TasksFile {
        val from = file.tasks.indexOfFirst { it.id == id }
        val to = file.tasks.indexOfFirst { it.id == targetId }
        if (from < 0 || to < 0 || from == to) return file
        val task = file.tasks[from]
        val target = file.tasks[to]
        val project = file.projects.firstOrNull { it.id == task.projectId } ?: return file
        if (target.projectId != task.projectId || sectionOf(target, project) != sectionOf(task, project)) return file
        val tasks = file.tasks.toMutableList()
        tasks.add(to, tasks.removeAt(from))
        return file.copy(tasks = tasks)
    }

    // ---- Subtasks

    fun addSubtask(file: TasksFile, id: String, subtask: Subtask): TasksFile =
        if (subtask.name.isBlank()) file else update(file, id) { it.copy(subtasks = it.subtasks + subtask.copy(name = subtask.name.trim())) }

    fun updateSubtask(file: TasksFile, id: String, subId: String, block: (Subtask) -> Subtask): TasksFile =
        update(file, id) { task -> task.copy(subtasks = task.subtasks.map { if (it.id == subId) block(it) else it }) }

    fun deleteSubtask(file: TasksFile, id: String, subId: String): TasksFile =
        update(file, id) { task -> task.copy(subtasks = task.subtasks.filterNot { it.id == subId }) }

    // ---- Projects and sections

    /** A project with the [DEFAULT_SECTIONS]. [newId] is asked once for the project and once per section. */
    fun addProject(file: TasksFile, name: String, color: Int, newId: () -> String): TasksFile {
        if (name.isBlank()) return file
        val project = Project(newId(), name.trim(), color, DEFAULT_SECTIONS.map { TaskSection(newId(), it) })
        return file.copy(projects = file.projects + project)
    }

    fun updateProject(file: TasksFile, id: String, block: (Project) -> Project): TasksFile =
        file.copy(projects = file.projects.map { if (it.id == id) block(it) else it })

    /** The project goes with its tasks. */
    fun deleteProject(file: TasksFile, id: String): TasksFile =
        file.copy(projects = file.projects.filterNot { it.id == id }, tasks = file.tasks.filterNot { it.projectId == id })

    fun addSection(file: TasksFile, projectId: String, section: TaskSection): TasksFile =
        if (section.name.isBlank()) file else updateProject(file, projectId) { it.copy(sections = it.sections + section.copy(name = section.name.trim())) }

    fun renameSection(file: TasksFile, projectId: String, sectionId: String, name: String): TasksFile =
        if (name.isBlank()) file else updateProject(file, projectId) { project ->
            project.copy(sections = project.sections.map { if (it.id == sectionId) it.copy(name = name.trim()) else it })
        }

    fun moveSection(file: TasksFile, projectId: String, sectionId: String, delta: Int): TasksFile =
        updateProject(file, projectId) { project ->
            val at = project.sections.indexOfFirst { it.id == sectionId }
            val to = at + delta
            if (at < 0 || to !in project.sections.indices) return@updateProject project
            val sections = project.sections.toMutableList()
            sections.add(to, sections.removeAt(at))
            project.copy(sections = sections)
        }

    /** The section goes and its tasks pass to the first one left. A project keeps at least one section. */
    fun deleteSection(file: TasksFile, projectId: String, sectionId: String): TasksFile {
        val project = file.projects.firstOrNull { it.id == projectId } ?: return file
        if (project.sections.size < 2 || project.sections.none { it.id == sectionId }) return file
        val left = project.sections.filterNot { it.id == sectionId }
        val tasks = file.tasks.map { task ->
            if (task.projectId == projectId && sectionOf(task, project) == sectionId) task.copy(sectionId = left.first().id) else task
        }
        return updateProject(file.copy(tasks = tasks), projectId) { it.copy(sections = left) }
    }
}

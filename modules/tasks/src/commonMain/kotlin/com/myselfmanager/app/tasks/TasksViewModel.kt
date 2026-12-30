package com.myselfmanager.app.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myselfmanager.app.platform.isoDateOrNull
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.randomUuid
import com.myselfmanager.app.modules.ModuleController
import com.myselfmanager.app.modules.ModuleData
import com.myselfmanager.app.server.ServerSyncs
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** A page above the start page ("My tasks" and "Projects"). */
sealed interface TasksPage {
    /** Names the page's saved scroll positions. */
    val key: String

    data class OpenProject(val id: String) : TasksPage {
        override val key get() = "project-$id"
    }

    data class OpenTask(val id: String) : TasksPage {
        override val key get() = "task-$id"
    }

    data object Search : TasksPage {
        override val key get() = "search"
    }
}

/** The "New task" sheet. */
data class QuickAdd(
    val name: String = "",
    val due: String? = null,
    val projectId: String? = null,
    val sectionId: String? = null,
    /** The description, when it came with something shared from another app. */
    val notes: String = "",
    /** Words that say a day ("tomorrow") the person asked to keep in the name. */
    val keptWords: String? = null,
    /** The name the sheet opened with. */
    val start: String = name,
) {
    /** The due day said by the name's last words, unless a day was picked or the words are to stay. */
    fun said(today: LocalDate): DueWords? = if (due != null) null else dueWords(name, today)?.takeIf { it.words != keptWords }
}

data class TasksUi(
    val projects: List<Project> = emptyList(),
    val tasks: List<Task> = emptyList(),
    /** 0: my tasks, 1: projects. */
    val tab: Int = 0,
    /** The pages open above the start page; the last one shows. */
    val stack: List<TasksPage> = emptyList(),
    /** 0: list, 1: board. */
    val projectView: Int = 0,
    val showDone: Boolean = false,
    /** Groups and sections folded shut, by their key. */
    val collapsed: Set<String> = emptySet(),
    val query: String = "",
    val quickAdd: QuickAdd? = null,
    /** A short confirmation ("Task created."). */
    val note: String? = null,
    /** The open task came from Today: closing it goes back there. */
    val fromHome: Boolean = false,
) {
    val page: TasksPage? get() = stack.lastOrNull()
    val file: TasksFile get() = TasksFile(projects, tasks)
}

/**
 * What the Tasks screens can do. Every action defaults to nothing, so a screenshot or a preview
 * passes `object : TasksActions {}`; [TasksViewModel] does them for real.
 */
interface TasksActions {
    fun tab(index: Int) {}
    fun openProject(id: String) {}
    fun openTask(id: String) {}
    fun openSearch() {}
    fun search(query: String) {}
    fun toggleGroup(key: String) {}
    fun showDone(value: Boolean) {}
    fun projectView(index: Int) {}
    fun clearNote() {}

    fun startAdd(projectId: String? = null, sectionId: String? = null) {}
    fun editAdd(draft: QuickAdd) {}
    fun cancelAdd() {}
    fun confirmAdd() {}

    fun toggle(id: String) {}
    fun rename(id: String, name: String) {}
    fun notes(id: String, notes: String) {}
    fun due(id: String, date: LocalDate?) {}
    fun repeat(id: String, repeat: String?) {}
    fun priority(id: String, priority: String?) {}
    fun project(id: String, projectId: String?) {}
    fun section(id: String, sectionId: String) {}
    /** [id] dragged into [targetId]'s place, in its section. */
    fun moveTo(id: String, targetId: String) {}
    fun delete(id: String) {}
    fun addSubtask(id: String, name: String) {}
    fun toggleSubtask(id: String, subId: String) {}
    fun renameSubtask(id: String, subId: String, name: String) {}
    fun deleteSubtask(id: String, subId: String) {}

    fun createProject(name: String, color: Int) {}
    fun editProject(id: String, name: String, color: Int) {}
    fun deleteProject(id: String) {}
    fun addSection(projectId: String, name: String) {}
    fun renameSection(projectId: String, sectionId: String, name: String) {}
    fun moveSection(projectId: String, sectionId: String, delta: Int) {}
    fun deleteSection(projectId: String, sectionId: String) {}
}

/**
 * Keeps the projects, the tasks and where the person is in Tasks. Changes are saved at once;
 * typing (a name, the description) is saved when it pauses, so a file isn't written per letter.
 * A sync may change the file at any time (another phone's change): a save puts only what changed
 * on this page onto the file as it is then ([withChanges]), so neither is lost.
 */
class TasksViewModel(
    private val app: PlatformContext,
    private val today: () -> LocalDate = { LisbonTime.today() },
) : ViewModel(), TasksActions, ModuleController {
    private val store = TasksStore(app.filesPath)

    /** The file as this page last read or saved it: what it changed since is what [save] puts on the file. */
    private var base = store.read()
    private val _ui = MutableStateFlow(TasksUi(projects = base.projects, tasks = base.tasks))
    val ui: StateFlow<TasksUi> = _ui.asStateFlow()

    /** A save waiting for the typing to pause. */
    private var pending: Job? = null

    init {
        // Taken from the server (changed on another phone): the page reads it again, where it is.
        viewModelScope.launch {
            ModuleData.changes.collect { id -> if (id == TasksModule.id) takeFile() }
        }
    }

    /** The file again, as a sync left it; what is being typed stays. */
    private fun takeFile() {
        val file = store.read()
        val shown = if (pending?.isActive == true) file.withChanges(base, _ui.value.file) else file
        base = file
        _ui.update { it.copy(projects = shown.projects, tasks = shown.tasks) }
    }

    private fun change(typing: Boolean = false, block: (TasksFile) -> TasksFile) {
        val before = _ui.value.file
        val after = block(before).ranked()
        if (after == before) return
        _ui.update { it.copy(projects = after.projects, tasks = after.tasks) }
        pending?.cancel()
        if (typing) {
            pending = viewModelScope.launch {
                delay(TYPING_SAVE_MS)
                save()
            }
        } else {
            save()
        }
    }

    /** What this page changed, put onto the file as a sync may have left it; then the server hears of it. */
    private fun save() {
        pending = null
        val mine = _ui.value.file
        val saved = store.update { now -> now.withChanges(base, mine) }
        base = saved
        if (saved != mine) _ui.update { it.copy(projects = saved.projects, tasks = saved.tasks) }
        ServerSyncs.saved(app, TasksModule.id)
    }

    override fun onCleared() {
        if (pending?.isActive == true) save()
    }

    /** Re-reads the file, for example after a backup import. */
    override fun reload() {
        pending?.cancel()
        pending = null
        val file = store.read()
        base = file
        _ui.update { it.copy(projects = file.projects, tasks = file.tasks, stack = emptyList(), quickAdd = null, fromHome = false) }
    }

    // ------------------------------------------------------------------ Where the person is

    /** Opened from its card on Home: the start page, nothing left open from last time. */
    fun openStart() = _ui.update { it.copy(stack = emptyList(), quickAdd = null, query = "", fromHome = false) }

    /** A task tapped on Today: it opens alone, and closing it goes back to Today. */
    fun openFromHome(id: String) = _ui.update {
        it.copy(stack = listOf(TasksPage.OpenTask(id)), quickAdd = null, query = "", fromHome = true)
    }

    /** Closes the sheet, or else the page on top. False when there was nothing to close. */
    fun back(): Boolean {
        val state = _ui.value
        if (state.quickAdd == null && state.stack.isEmpty()) return false
        _ui.update {
            when {
                it.quickAdd != null -> it.copy(quickAdd = null)
                else -> it.copy(stack = it.stack.dropLast(1), fromHome = it.fromHome && it.stack.size > 1)
            }
        }
        return true
    }

    private fun push(page: TasksPage) = _ui.update { it.copy(stack = it.stack.filterNot { open -> open == page } + page) }

    override fun tab(index: Int) = _ui.update { it.copy(tab = index) }

    override fun openProject(id: String) = push(TasksPage.OpenProject(id))

    override fun openTask(id: String) = push(TasksPage.OpenTask(id))

    override fun openSearch() {
        _ui.update { it.copy(query = "") }
        push(TasksPage.Search)
    }

    override fun search(query: String) = _ui.update { it.copy(query = query) }

    override fun toggleGroup(key: String) = _ui.update {
        it.copy(collapsed = if (key in it.collapsed) it.collapsed - key else it.collapsed + key)
    }

    override fun showDone(value: Boolean) = _ui.update { it.copy(showDone = value) }

    override fun projectView(index: Int) = _ui.update { it.copy(projectView = index) }

    override fun clearNote() = _ui.update { it.copy(note = null) }

    // ------------------------------------------------------------------ New task

    override fun startAdd(projectId: String?, sectionId: String?) = _ui.update {
        it.copy(quickAdd = QuickAdd(projectId = projectId, sectionId = sectionId), note = null)
    }

    override fun editAdd(draft: QuickAdd) = _ui.update { state ->
        if (state.quickAdd == null) return@update state
        // Another project: the section named for the old one no longer applies.
        val sameProject = draft.projectId == state.quickAdd.projectId
        state.copy(quickAdd = if (sameProject) draft else draft.copy(sectionId = null))
    }

    override fun cancelAdd() = _ui.update { it.copy(quickAdd = null) }

    override fun confirmAdd() {
        val draft = _ui.value.quickAdd ?: return
        if (draft.name.isBlank()) return
        create(draft)
        _ui.update { it.copy(quickAdd = null, note = "Task created.") }
    }

    private fun create(draft: QuickAdd): Task {
        val project = _ui.value.projects.firstOrNull { it.id == draft.projectId }
        val section = project?.sections?.firstOrNull { it.id == draft.sectionId } ?: project?.sections?.firstOrNull()
        val said = draft.said(today())
        val task = Task(
            id = randomUuid(),
            name = said?.name ?: draft.name.trim(),
            notes = draft.notes,
            due = said?.due?.toString() ?: draft.due,
            projectId = project?.id,
            sectionId = section?.id,
            createdOn = today().toString(),
        )
        change { TaskEdits.add(it, task) }
        return task
    }

    /** Written in Home's "+": a task at once, on the day its last words say. A link alone still needs a name. */
    override fun keep(text: String): String? {
        val draft = sharedTask(text)
        if (draft.name.isBlank()) return null
        val task = create(draft)
        return listOfNotNull("Task added: ${task.name}", isoDateOrNull(task.due)?.let { dueLabel(it, today()) }).joinToString(" · ")
    }

    /** Text or a link shared from another app: the "New task" sheet, filled in. */
    override fun receiveShared(text: String) {
        if (text.isBlank()) return
        openStart()
        _ui.update { it.copy(quickAdd = sharedTask(text), note = null) }
    }

    // ------------------------------------------------------------------ Tasks

    override fun toggle(id: String) = change { TaskEdits.toggle(it, id, today()) { randomUuid() } }

    override fun rename(id: String, name: String) = change(typing = true) { file -> TaskEdits.update(file, id) { it.copy(name = name) } }

    override fun notes(id: String, notes: String) = change(typing = true) { file -> TaskEdits.update(file, id) { it.copy(notes = notes) } }

    /** Without a due day there is nothing to repeat from. */
    override fun due(id: String, date: LocalDate?) = change { file ->
        TaskEdits.update(file, id) { it.copy(due = date?.toString(), repeat = if (date == null) null else it.repeat) }
    }

    override fun repeat(id: String, repeat: String?) = change { file -> TaskEdits.update(file, id) { it.copy(repeat = repeat) } }

    override fun priority(id: String, priority: String?) = change { file -> TaskEdits.update(file, id) { it.copy(priority = priority) } }

    override fun project(id: String, projectId: String?) = change { TaskEdits.setProject(it, id, projectId) }

    override fun section(id: String, sectionId: String) = change { TaskEdits.setSection(it, id, sectionId) }

    override fun moveTo(id: String, targetId: String) = change { TaskEdits.moveTo(it, id, targetId) }

    override fun delete(id: String) {
        change { TaskEdits.delete(it, id) }
        _ui.update { it.copy(note = "Task deleted.") }
    }

    override fun addSubtask(id: String, name: String) = change { TaskEdits.addSubtask(it, id, Subtask(randomUuid(), name)) }

    override fun toggleSubtask(id: String, subId: String) = change { file -> TaskEdits.updateSubtask(file, id, subId) { it.copy(done = !it.done) } }

    override fun renameSubtask(id: String, subId: String, name: String) =
        change(typing = true) { file -> TaskEdits.updateSubtask(file, id, subId) { it.copy(name = name) } }

    override fun deleteSubtask(id: String, subId: String) = change { TaskEdits.deleteSubtask(it, id, subId) }

    // ------------------------------------------------------------------ Projects

    /** The new project opens straight away, ready for its first task. */
    override fun createProject(name: String, color: Int) {
        if (name.isBlank()) return
        change { TaskEdits.addProject(it, name, color) { randomUuid() } }
        _ui.value.projects.lastOrNull()?.let { openProject(it.id) }
    }

    override fun editProject(id: String, name: String, color: Int) {
        if (name.isBlank()) return
        change { file -> TaskEdits.updateProject(file, id) { it.copy(name = name.trim(), color = color) } }
    }

    override fun deleteProject(id: String) {
        change { TaskEdits.deleteProject(it, id) }
        _ui.update { state ->
            // Its page, and any of its tasks' pages, go with it.
            val gone = state.stack.filter { page ->
                page == TasksPage.OpenProject(id) || (page is TasksPage.OpenTask && state.tasks.none { it.id == page.id })
            }
            state.copy(stack = state.stack - gone.toSet(), note = "Project deleted.")
        }
    }

    override fun addSection(projectId: String, name: String) = change { TaskEdits.addSection(it, projectId, TaskSection(randomUuid(), name)) }

    override fun renameSection(projectId: String, sectionId: String, name: String) =
        change { TaskEdits.renameSection(it, projectId, sectionId, name) }

    override fun moveSection(projectId: String, sectionId: String, delta: Int) = change { TaskEdits.moveSection(it, projectId, sectionId, delta) }

    override fun deleteSection(projectId: String, sectionId: String) = change { TaskEdits.deleteSection(it, projectId, sectionId) }

    private companion object {
        const val TYPING_SAVE_MS = 500L
    }
}

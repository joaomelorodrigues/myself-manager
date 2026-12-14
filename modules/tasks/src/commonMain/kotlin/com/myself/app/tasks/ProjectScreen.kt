package com.myself.app.tasks

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.myself.app.resources.Res
import com.myself.app.resources.ic_add
import com.myself.app.resources.ic_arrow_down
import com.myself.app.resources.ic_arrow_up
import com.myself.app.resources.ic_check
import com.myself.app.resources.ic_delete
import com.myself.app.resources.ic_edit
import com.myself.app.resources.ic_more
import com.myself.app.ui.theme.AppMenu
import com.myself.app.ui.theme.AppMenuDivider
import com.myself.app.ui.theme.AppMenuItem
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.Hairline
import com.myself.app.ui.theme.Lilac
import com.myself.app.ui.theme.SegmentedTabs
import com.myself.app.ui.theme.Surface as CardColor
import com.myself.app.ui.theme.SurfaceLow
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import com.myself.app.ui.theme.TextTertiary
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource
import com.myself.app.ui.theme.LingerEffects
import com.myself.app.ui.theme.CheckCircle
import com.myself.app.ui.theme.GroupSlice
import com.myself.app.ui.theme.ReorderableColumn
import com.myself.app.ui.theme.groupShape
import com.myself.app.ui.theme.GroupHeader
import com.myself.app.ui.theme.AddFab
import com.myself.app.ui.theme.NameColorDialog
import com.myself.app.ui.theme.DeleteDialog

/** What the list and the board ask of the page: a tick, and the dialogs it owns. */
private class ProjectAsks(
    val toggle: (Task) -> Unit,
    val renameSection: (TaskSection) -> Unit,
    val deleteSection: (TaskSection) -> Unit,
    val deleteTask: (Task) -> Unit,
    val newSection: () -> Unit,
)

/**
 * One project: its sections as a list ("List") or as columns side by side ("Board"). A task is
 * added to a section from the row under it; holding a task moves it up, down or to another section.
 */
@Composable
internal fun ProjectPage(state: TasksUi, project: Project?, today: LocalDate, on: TasksActions, onBack: () -> Unit) {
    if (project == null) {
        NotFound("Project not found.", onBack)
        return
    }
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var newSection by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<TaskSection?>(null) }
    var droppingSection by remember { mutableStateOf<TaskSection?>(null) }
    var droppingTask by remember { mutableStateOf<Task?>(null) }
    val kept = remember { mutableStateListOf<String>() }
    LingerEffects(kept)
    val sections = projectSections(state.tasks, project, state.showDone, kept.toSet())
    val done = doneCount(state.tasks, project.id)
    val asks = ProjectAsks(
        toggle = { task ->
            if (task.done) kept.remove(task.id) else kept.add(task.id)
            on.toggle(task.id)
        },
        renameSection = { renaming = it },
        deleteSection = { droppingSection = it },
        deleteTask = { droppingTask = it },
        newSection = { newSection = true },
    )
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 8.dp).testTag("project-page")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ProjectTile(project.color, size = 44.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(project.name, color = TextPrimary, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(projectSummary(state.tasks, project.id), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(Res.drawable.ic_more), contentDescription = "Project options", tint = TextPrimary)
                }
                AppMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.testTag("project-menu")) {
                    AppMenuItem("Edit project", icon = Res.drawable.ic_edit, detail = "Name and colour", onClick = {
                        menu = false
                        editing = true
                    })
                    AppMenuItem("New section", icon = Res.drawable.ic_add, onClick = {
                        menu = false
                        newSection = true
                    })
                    AppMenuItem(
                        if (state.showDone) "Hide completed" else "Show completed",
                        icon = Res.drawable.ic_check,
                        detail = if (done == 0) "None yet" else null,
                        enabled = done > 0 || state.showDone,
                        onClick = {
                            menu = false
                            on.showDone(!state.showDone)
                        },
                    )
                    AppMenuDivider()
                    AppMenuItem("Delete project", icon = Res.drawable.ic_delete, destructive = true, onClick = {
                        menu = false
                        deleting = true
                    })
                }
            }
            CloseButton(onClick = onBack)
        }
        SegmentedTabs(
            items = listOf("List", "Board"),
            selected = state.projectView,
            onSelect = on::projectView,
            modifier = Modifier.padding(top = 12.dp),
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.projectView == 1) {
                ProjectBoard(state, project, sections, today, on, asks)
            } else {
                ProjectList(state, project, sections, today, on, asks)
                AddFab(
                    label = "New task",
                    onClick = { on.startAdd(project.id, project.sections.firstOrNull()?.id) },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 16.dp).testTag("add-fab"),
                )
            }
        }
    }
    if (editing) {
        NameColorDialog(
            title = "Edit project",
            label = "Project name",
            confirm = "Save",
            initialName = project.name,
            initialColor = project.color,
            onDismiss = { editing = false },
            onConfirm = { name, color ->
                editing = false
                on.editProject(project.id, name, color)
            },
        )
    }
    if (newSection) {
        NameDialog(
            title = "New section",
            label = "Section name",
            confirm = "Create",
            onDismiss = { newSection = false },
            onConfirm = { name ->
                newSection = false
                on.addSection(project.id, name)
            },
        )
    }
    renaming?.let { section ->
        NameDialog(
            title = "Rename",
            label = "Section name",
            confirm = "Save",
            initial = section.name,
            onDismiss = { renaming = null },
            onConfirm = { name ->
                renaming = null
                on.renameSection(project.id, section.id, name)
            },
        )
    }
    droppingSection?.let { section ->
        val count = state.tasks.count { it.projectId == project.id && sectionOf(it, project) == section.id }
        val heir = project.sections.firstOrNull { it.id != section.id }?.name.orEmpty()
        DeleteDialog(
            title = "Delete ${section.name}?",
            body = when (count) {
                0 -> "The section is empty."
                1 -> "Its task moves to $heir."
                else -> "Its $count tasks move to $heir."
            },
            onDismiss = { droppingSection = null },
            onConfirm = {
                droppingSection = null
                on.deleteSection(project.id, section.id)
            },
        )
    }
    droppingTask?.let { task ->
        DeleteDialog(
            title = "Delete this task?",
            body = "${task.name.ifBlank { "The task" }} is removed from this phone.",
            onDismiss = { droppingTask = null },
            onConfirm = {
                droppingTask = null
                on.delete(task.id)
            },
        )
    }
    if (deleting) {
        val count = state.tasks.count { it.projectId == project.id }
        DeleteDialog(
            title = "Delete this project?",
            body = when (count) {
                0 -> "${project.name} is removed from this phone."
                1 -> "${project.name} and its task are removed from this phone."
                else -> "${project.name} and its $count tasks are removed from this phone."
            },
            onDismiss = { deleting = false },
            onConfirm = {
                deleting = false
                on.deleteProject(project.id)
            },
        )
    }
}

@Composable
private fun ProjectList(
    state: TasksUi,
    project: Project,
    sections: List<SectionTasks>,
    today: LocalDate,
    on: TasksActions,
    asks: ProjectAsks,
) {
    val done = doneCount(state.tasks, project.id)
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("project-list"),
        contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
    ) {
        sections.forEachIndexed { sectionIndex, group ->
            val section = group.section
            val key = "section-${section.id}"
            val open = key !in state.collapsed
            item(key = "title-$key") {
                GroupHeader(section.name, group.tasks.count { !it.done }, open, { on.toggleGroup(key) }, Modifier.padding(top = 4.dp)) {
                    SectionMenu(project, section, sectionIndex, before = "Move up", after = "Move down", on = on, asks = asks)
                }
            }
            if (open) {
                item(key = "tasks-$key") {
                    SectionCard(group, today, project, on, asks, Modifier.animateItem())
                }
            }
        }
        item(key = "new-section") {
            OutlinedButton(
                onClick = asks.newSection,
                modifier = Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = 48.dp).testTag("new-section"),
            ) {
                Icon(painterResource(Res.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("New section")
            }
        }
        if (done > 0) {
            item(key = "done") {
                TextButton(onClick = { on.showDone(!state.showDone) }, modifier = Modifier.padding(top = 4.dp).heightIn(min = 48.dp)) {
                    Text(if (state.showDone) "Hide completed" else "Show completed ($done)", color = Lilac)
                }
            }
        }
        if (sections.any { it.tasks.isNotEmpty() }) {
            item(key = "tip") {
                Text(
                    "Hold a task to drag it into place, or let go for more.",
                    color = TextTertiary,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                )
            }
        }
    }
}

/**
 * A section's card in the list: its open tasks, held and dragged into their order (let go where
 * it was, a task opens its menu), then the completed ones and "Add task".
 */
@Composable
private fun SectionCard(
    group: SectionTasks,
    today: LocalDate,
    project: Project,
    on: TasksActions,
    asks: ProjectAsks,
    modifier: Modifier = Modifier,
) {
    var menuFor by remember { mutableStateOf<String?>(null) }
    // The last row of the card is "Add task".
    val rows = group.tasks.size + 1
    Column(modifier) {
        ReorderableColumn(
            items = group.open,
            key = { it.id },
            label = { it.name.ifBlank { "Untitled" } },
            onMove = { from, to -> on.moveTo(group.open[from].id, group.open[to].id) },
            liftedShape = groupShape(0, 1),
            onHold = { menuFor = it.id },
            holdLabel = "Move or delete",
        ) { task, lifted, _ ->
            // Lifted, the row is a card of its own.
            val index = group.open.indexOfFirst { it.id == task.id }
            GroupSlice(if (lifted) 0 else index, if (lifted) 1 else rows) {
                TaskRow(task, today, project = null, onOpen = { on.openTask(task.id) }, onToggle = { asks.toggle(task) })
                TaskMenu(menuFor == task.id, { menuFor = null }, task, project, on) { asks.deleteTask(task) }
            }
        }
        group.done.forEachIndexed { at, task ->
            key(task.id) {
                GroupSlice(group.open.size + at, rows) {
                    TaskRow(
                        task, today, project = null,
                        onOpen = { on.openTask(task.id) },
                        onToggle = { asks.toggle(task) },
                        onLongClick = { menuFor = task.id },
                    )
                    TaskMenu(menuFor == task.id, { menuFor = null }, task, project, on) { asks.deleteTask(task) }
                }
            }
        }
        GroupSlice(rows - 1, rows) {
            AddTaskRow(Modifier.testTag("add-to-${group.section.name}")) { on.startAdd(project.id, group.section.id) }
        }
    }
}

/** The sections as columns, side by side. Each column scrolls on its own; the board scrolls sideways. */
@Composable
private fun ProjectBoard(
    state: TasksUi,
    project: Project,
    sections: List<SectionTasks>,
    today: LocalDate,
    on: TasksActions,
    asks: ProjectAsks,
) {
    val columnShape = RoundedCornerShape(24.dp)
    Row(
        Modifier
            .fillMaxSize()
            .padding(top = 12.dp, bottom = 16.dp)
            .horizontalScroll(rememberScrollState())
            .testTag("project-board"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        sections.forEachIndexed { sectionIndex, group ->
            val section = group.section
            key(section.id) {
                Column(
                    Modifier
                        .width(284.dp)
                        .fillMaxHeight()
                        .clip(columnShape)
                        .background(SurfaceLow)
                        .border(1.dp, Hairline, columnShape)
                        .padding(8.dp)
                        .testTag("column-${section.name}"),
                ) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            section.name,
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 8.dp).weight(1f, fill = false),
                        )
                        Text(
                            group.tasks.count { !it.done }.toString(),
                            color = TextTertiary,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                        Spacer(Modifier.weight(1f))
                        SectionMenu(project, section, sectionIndex, before = "Move left", after = "Move right", on = on, asks = asks)
                    }
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        var menuFor by remember { mutableStateOf<String?>(null) }
                        // Held, a card lifts and goes where it is dragged; let go where it was, its menu opens.
                        ReorderableColumn(
                            items = group.open,
                            key = { it.id },
                            label = { it.name.ifBlank { "Untitled" } },
                            onMove = { from, to -> on.moveTo(group.open[from].id, group.open[to].id) },
                            liftedShape = RoundedCornerShape(18.dp),
                            spacing = 8.dp,
                            onHold = { menuFor = it.id },
                            holdLabel = "Move or delete",
                        ) { task, _, _ ->
                            BoardCard(task, today, onOpen = { on.openTask(task.id) }, onToggle = { asks.toggle(task) }) {
                                TaskMenu(menuFor == task.id, { menuFor = null }, task, project, on) { asks.deleteTask(task) }
                            }
                        }
                        // The completed ones stay below, in the order they were done.
                        group.done.forEach { task ->
                            key(task.id) {
                                BoardCard(
                                    task, today,
                                    onOpen = { on.openTask(task.id) },
                                    onToggle = { asks.toggle(task) },
                                    modifier = Modifier.padding(top = 8.dp),
                                    onLongClick = { menuFor = task.id },
                                ) {
                                    TaskMenu(menuFor == task.id, { menuFor = null }, task, project, on) { asks.deleteTask(task) }
                                }
                            }
                        }
                    }
                    AddTaskRow(Modifier.padding(top = 4.dp).clip(RoundedCornerShape(18.dp)).testTag("add-to-${section.name}")) {
                        on.startAdd(project.id, section.id)
                    }
                }
            }
        }
        OutlinedButton(
            onClick = asks.newSection,
            modifier = Modifier.width(200.dp).heightIn(min = 48.dp).testTag("new-section"),
        ) {
            Icon(painterResource(Res.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("New section")
        }
    }
}

/**
 * A task on the board: the tick, the name, and under it the due day and the small line.
 * [onLongClick], where there is one, opens its [menu].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoardCard(
    task: Task,
    today: LocalDate,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    menu: @Composable () -> Unit,
) {
    Surface(shape = RoundedCornerShape(18.dp), color = CardColor, modifier = modifier.fillMaxWidth()) {
        Box {
            Row(
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClickLabel = "Open task",
                        onLongClickLabel = if (onLongClick != null) "Move or delete" else null,
                        onLongClick = onLongClick,
                        onClick = onOpen,
                    )
                    .padding(end = 12.dp)
                    .testTag("task-${task.id}"),
            ) {
                CheckCircle(task.done, tickLabel(task), onToggle, Modifier.padding(top = 2.dp))
                Column(Modifier.weight(1f).padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        task.name.ifBlank { "Untitled" },
                        color = if (task.done) TextTertiary else TextPrimary,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    task.dueDate()?.let { due ->
                        Text(dueLabel(due, today), color = dueColor(due, today, task.done), style = MaterialTheme.typography.labelMedium)
                    }
                    TaskMeta(task, project = null)
                }
            }
            menu()
        }
    }
}

/** Held on a task of a project, and let go: to another section, or gone. Its place in the section is dragged. */
@Composable
private fun TaskMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    task: Task,
    project: Project,
    on: TasksActions,
    onDelete: () -> Unit,
) {
    AppMenu(expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.testTag("task-menu"), offset = DpOffset(48.dp, (-8).dp)) {
        val current = sectionOf(task, project)
        val others = project.sections.filter { it.id != current }
        others.forEach { section ->
            AppMenuItem("Move to ${section.name}", onClick = {
                onDismiss()
                on.section(task.id, section.id)
            })
        }
        if (others.isNotEmpty()) AppMenuDivider()
        AppMenuItem("Delete", icon = Res.drawable.ic_delete, destructive = true, onClick = {
            onDismiss()
            onDelete()
        })
    }
}

/** The "⋯" of a section. [before] and [after] name the two directions: up and down in the list, left and right on the board. */
@Composable
private fun SectionMenu(
    project: Project,
    section: TaskSection,
    index: Int,
    before: String,
    after: String,
    on: TasksActions,
    asks: ProjectAsks,
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(Res.drawable.ic_more), contentDescription = "${section.name} options", tint = TextSecondary)
        }
        AppMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.testTag("section-menu")) {
            AppMenuItem("Rename", icon = Res.drawable.ic_edit, onClick = {
                menu = false
                asks.renameSection(section)
            })
            AppMenuItem(before, icon = Res.drawable.ic_arrow_up, enabled = index > 0, onClick = {
                menu = false
                on.moveSection(project.id, section.id, -1)
            })
            AppMenuItem(after, icon = Res.drawable.ic_arrow_down, enabled = index < project.sections.lastIndex, onClick = {
                menu = false
                on.moveSection(project.id, section.id, 1)
            })
            AppMenuDivider()
            val only = project.sections.size < 2
            AppMenuItem(
                "Delete section",
                icon = Res.drawable.ic_delete,
                detail = if (only) "A project needs one section" else null,
                enabled = !only,
                destructive = true,
                onClick = {
                    menu = false
                    asks.deleteSection(section)
                },
            )
        }
    }
}

/** "Add task", under the tasks of a section. */
@Composable
private fun AddTaskRow(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 18.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(Res.drawable.ic_add), contentDescription = null, tint = TextTertiary, modifier = Modifier.size(20.dp))
        Text("Add task", color = TextSecondary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 14.dp))
    }
}

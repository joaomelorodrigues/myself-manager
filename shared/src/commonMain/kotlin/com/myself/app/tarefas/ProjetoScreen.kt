package com.myself.app.tarefas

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
import androidx.compose.foundation.lazy.itemsIndexed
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

/** What the list and the board ask of the page: a tick, and the dialogs it owns. */
private class ProjectAsks(
    val toggle: (Task) -> Unit,
    val renameSection: (TaskSection) -> Unit,
    val deleteSection: (TaskSection) -> Unit,
    val deleteTask: (Task) -> Unit,
    val newSection: () -> Unit,
)

/**
 * One project: its sections as a list ("Lista") or as columns side by side ("Quadro"). A task is
 * added to a section from the row under it; holding a task moves it up, down or to another section.
 */
@Composable
internal fun ProjectPage(state: TarefasUi, project: Project?, today: LocalDate, on: TarefasActions, onBack: () -> Unit) {
    if (project == null) {
        NotFound("Projeto não encontrado.", onBack)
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
                    Icon(painterResource(Res.drawable.ic_more), contentDescription = "Opções do projeto", tint = TextPrimary)
                }
                AppMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.testTag("project-menu")) {
                    AppMenuItem("Editar projeto", icon = Res.drawable.ic_edit, detail = "Nome e cor", onClick = {
                        menu = false
                        editing = true
                    })
                    AppMenuItem("Nova secção", icon = Res.drawable.ic_add, onClick = {
                        menu = false
                        newSection = true
                    })
                    AppMenuItem(
                        if (state.showDone) "Esconder concluídas" else "Mostrar concluídas",
                        icon = Res.drawable.ic_check,
                        detail = if (done == 0) "Ainda nenhuma" else null,
                        enabled = done > 0 || state.showDone,
                        onClick = {
                            menu = false
                            on.showDone(!state.showDone)
                        },
                    )
                    AppMenuDivider()
                    AppMenuItem("Apagar projeto", icon = Res.drawable.ic_delete, destructive = true, onClick = {
                        menu = false
                        deleting = true
                    })
                }
            }
            CloseButton(onClick = onBack)
        }
        SegmentedTabs(
            items = listOf("Lista", "Quadro"),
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
                    label = "Nova tarefa",
                    onClick = { on.startAdd(project.id, project.sections.firstOrNull()?.id) },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 16.dp).testTag("add-fab"),
                )
            }
        }
    }
    if (editing) {
        ProjectDialog(
            title = "Editar projeto",
            confirm = "Guardar",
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
            title = "Nova secção",
            label = "Nome da secção",
            confirm = "Criar",
            onDismiss = { newSection = false },
            onConfirm = { name ->
                newSection = false
                on.addSection(project.id, name)
            },
        )
    }
    renaming?.let { section ->
        NameDialog(
            title = "Mudar nome",
            label = "Nome da secção",
            confirm = "Guardar",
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
            title = "Apagar ${section.name}?",
            body = when (count) {
                0 -> "A secção está vazia."
                1 -> "A tarefa desta secção passa para $heir."
                else -> "As $count tarefas desta secção passam para $heir."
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
            title = "Apagar esta tarefa?",
            body = "${task.name.ifBlank { "A tarefa" }} sai deste telemóvel.",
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
            title = "Apagar este projeto?",
            body = when (count) {
                0 -> "${project.name} sai deste telemóvel."
                1 -> "${project.name} e a sua tarefa saem deste telemóvel."
                else -> "${project.name} e as suas $count tarefas saem deste telemóvel."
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
    state: TarefasUi,
    project: Project,
    sections: List<SectionTasks>,
    today: LocalDate,
    on: TarefasActions,
    asks: ProjectAsks,
) {
    val done = doneCount(state.tasks, project.id)
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("project-list"),
        contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
    ) {
        sections.forEachIndexed { sectionIndex, group ->
            val section = group.section
            val key = "seccao-${section.id}"
            val open = key !in state.collapsed
            item(key = "titulo-$key") {
                GroupHeader(section.name, group.tasks.count { !it.done }, open, { on.toggleGroup(key) }, Modifier.padding(top = 4.dp)) {
                    SectionMenu(project, section, sectionIndex, before = "Mover para cima", after = "Mover para baixo", on = on, asks = asks)
                }
            }
            if (open) {
                // The last row of the card is "Adicionar tarefa".
                val rows = group.tasks.size + 1
                itemsIndexed(group.tasks, key = { _, task -> "$key-${task.id}" }) { index, task ->
                    GroupSlice(index, rows, Modifier.animateItem()) {
                        var menu by remember { mutableStateOf(false) }
                        TaskRow(
                            task = task,
                            today = today,
                            project = null,
                            onOpen = { on.openTask(task.id) },
                            onToggle = { asks.toggle(task) },
                            onLongClick = { menu = true },
                        )
                        TaskMenu(menu, { menu = false }, task, project, state.file, on) { asks.deleteTask(task) }
                    }
                }
                item(key = "juntar-$key") {
                    GroupSlice(rows - 1, rows) {
                        AddTaskRow(Modifier.testTag("add-to-${section.name}")) { on.startAdd(project.id, section.id) }
                    }
                }
            }
        }
        item(key = "nova-seccao") {
            OutlinedButton(
                onClick = asks.newSection,
                modifier = Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = 48.dp).testTag("new-section"),
            ) {
                Icon(painterResource(Res.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Nova secção")
            }
        }
        if (done > 0) {
            item(key = "concluidas") {
                TextButton(onClick = { on.showDone(!state.showDone) }, modifier = Modifier.padding(top = 4.dp).heightIn(min = 48.dp)) {
                    Text(if (state.showDone) "Esconder concluídas" else "Mostrar concluídas ($done)", color = Lilac)
                }
            }
        }
        if (sections.any { it.tasks.isNotEmpty() }) {
            item(key = "dica") {
                Text(
                    "Mantém o dedo numa tarefa para a mover ou apagar.",
                    color = TextTertiary,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                )
            }
        }
    }
}

/** The sections as columns, side by side. Each column scrolls on its own; the board scrolls sideways. */
@Composable
private fun ProjectBoard(
    state: TarefasUi,
    project: Project,
    sections: List<SectionTasks>,
    today: LocalDate,
    on: TarefasActions,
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
                        SectionMenu(project, section, sectionIndex, before = "Mover para a esquerda", after = "Mover para a direita", on = on, asks = asks)
                    }
                    Column(
                        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        group.tasks.forEach { task ->
                            key(task.id) {
                                BoardCard(task, today, onOpen = { on.openTask(task.id) }, onToggle = { asks.toggle(task) }) { close, open ->
                                    TaskMenu(open, close, task, project, state.file, on) { asks.deleteTask(task) }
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
            Text("Nova secção")
        }
    }
}

/** A task on the board: the tick, the name, and under it the due day and the small line. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoardCard(
    task: Task,
    today: LocalDate,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    menu: @Composable (close: () -> Unit, open: Boolean) -> Unit,
) {
    var held by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(18.dp), color = CardColor, modifier = Modifier.fillMaxWidth()) {
        Box {
            Row(
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClickLabel = "Abrir tarefa",
                        onLongClickLabel = "Mover ou apagar",
                        onLongClick = { held = true },
                        onClick = onOpen,
                    )
                    .padding(end = 12.dp)
                    .testTag("task-${task.id}"),
            ) {
                CheckCircle(task.done, tickLabel(task), onToggle, Modifier.padding(top = 2.dp))
                Column(Modifier.weight(1f).padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        task.name.ifBlank { "Sem nome" },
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
            menu({ held = false }, held)
        }
    }
}

/** Held on a task of a project: one place up or down, to another section, or gone. */
@Composable
private fun TaskMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    task: Task,
    project: Project,
    file: TarefasFile,
    on: TarefasActions,
    onDelete: () -> Unit,
) {
    AppMenu(expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.testTag("task-menu"), offset = DpOffset(48.dp, (-8).dp)) {
        AppMenuItem("Mover para cima", icon = Res.drawable.ic_arrow_up, enabled = TaskEdits.canMove(file, task.id, -1), onClick = {
            onDismiss()
            on.move(task.id, -1)
        })
        AppMenuItem("Mover para baixo", icon = Res.drawable.ic_arrow_down, enabled = TaskEdits.canMove(file, task.id, 1), onClick = {
            onDismiss()
            on.move(task.id, 1)
        })
        val current = sectionOf(task, project)
        val others = project.sections.filter { it.id != current }
        if (others.isNotEmpty()) AppMenuDivider()
        others.forEach { section ->
            AppMenuItem("Passar para ${section.name}", onClick = {
                onDismiss()
                on.section(task.id, section.id)
            })
        }
        AppMenuDivider()
        AppMenuItem("Apagar", icon = Res.drawable.ic_delete, destructive = true, onClick = {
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
    on: TarefasActions,
    asks: ProjectAsks,
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(Res.drawable.ic_more), contentDescription = "Opções de ${section.name}", tint = TextSecondary)
        }
        AppMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.testTag("section-menu")) {
            AppMenuItem("Mudar nome", icon = Res.drawable.ic_edit, onClick = {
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
                "Apagar secção",
                icon = Res.drawable.ic_delete,
                detail = if (only) "Um projeto precisa de uma secção" else null,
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

/** "Adicionar tarefa", under the tasks of a section. */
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
        Text("Adicionar tarefa", color = TextSecondary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 14.dp))
    }
}

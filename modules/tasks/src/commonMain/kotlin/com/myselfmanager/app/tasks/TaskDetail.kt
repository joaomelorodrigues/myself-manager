package com.myselfmanager.app.tasks

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_add
import com.myselfmanager.app.resources.ic_check
import com.myselfmanager.app.resources.ic_close
import com.myselfmanager.app.resources.ic_delete
import com.myselfmanager.app.resources.ic_more
import com.myselfmanager.app.ui.shortDate
import com.myselfmanager.app.ui.theme.AppMenu
import com.myselfmanager.app.ui.theme.AppMenuItem
import com.myselfmanager.app.ui.theme.ChipShape
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.DateDialog
import com.myselfmanager.app.ui.theme.Hairline
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.Surface as CardColor
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
import com.myselfmanager.app.ui.theme.TextTertiary
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource
import com.myselfmanager.app.ui.theme.swatchColor
import com.myselfmanager.app.ui.theme.CheckCircle
import com.myselfmanager.app.ui.theme.PickChip
import com.myselfmanager.app.platform.isoDateOrNull

@Composable
internal fun NotFound(message: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(message, color = TextPrimary, modifier = Modifier.weight(1f))
        CloseButton(onClick = onBack)
    }
}

/**
 * One task: "Mark as complete" at the top, the name, then what is set on it ([TaskFields]), the
 * description and the subtasks. There is no "Save": every change is kept as it is made.
 */
@Composable
internal fun TaskDetail(state: TasksUi, task: Task?, today: LocalDate, on: TasksActions, onBack: () -> Unit) {
    if (task == null) {
        NotFound("Task not found.", onBack)
        return
    }
    // The fields show what is typed at once; the model follows.
    var name by remember(task.id) { mutableStateOf(task.name) }
    var notes by remember(task.id) { mutableStateOf(task.notes) }
    var picking by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val due = task.dueDate()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp).testTag("task-detail"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CompleteButton(task.done) { on.toggle(task.id) }
            Spacer(Modifier.weight(1f))
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(Res.drawable.ic_more), contentDescription = "Task options", tint = TextPrimary)
                }
                AppMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    AppMenuItem("Delete task", icon = Res.drawable.ic_delete, destructive = true, onClick = {
                        menu = false
                        deleting = true
                    })
                }
            }
            CloseButton(onClick = onBack)
        }
        PlainField(
            value = name,
            onValueChange = {
                name = it
                on.rename(task.id, it)
            },
            placeholder = "Task name",
            style = MaterialTheme.typography.headlineSmall,
            color = if (task.done) TextSecondary else TextPrimary,
            modifier = Modifier.fillMaxWidth().testTag("task-name"),
        )
        TaskFields(task, state.projects, today, on, onDue = { picking = true })
        PlainField(
            value = notes,
            onValueChange = {
                notes = it
                on.notes(task.id, it)
            },
            placeholder = "Description",
            style = MaterialTheme.typography.bodyLarge,
            color = if (task.done) TextSecondary else TextPrimary,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 4.dp).testTag("task-notes"),
        )
        Subtasks(task, on)
        Text(
            listOfNotNull(
                isoDateOrNull(task.createdOn)?.let { "Created on ${shortDate(it)}" },
                isoDateOrNull(task.completedOn)?.let { "Completed on ${shortDate(it)}" },
            ).joinToString(" · "),
            color = TextTertiary,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
    if (picking) {
        DateDialog(
            initial = due,
            title = "Due date",
            onPick = { on.due(task.id, it) },
            onDismiss = { picking = false },
            shownMonth = today,
            onClear = if (due != null) ({ on.due(task.id, null) }) else null,
        )
    }
    if (deleting) {
        DeleteTaskDialog(task, onDismiss = { deleting = false }) {
            deleting = false
            on.delete(task.id)
            onBack()
        }
    }
}

/**
 * What is set on the task, a row each: its due day, how it repeats, its project and section, its
 * priority. What is not set is offered by a chip under them, with the same choices.
 */
@Composable
private fun TaskFields(task: Task, projects: List<Project>, today: LocalDate, on: TasksActions, onDue: () -> Unit) {
    val due = task.dueDate()
    val project = projects.firstOrNull { it.id == task.projectId }
    val priority = priorityLabel(task.priority)
    val repeats: @Composable (close: () -> Unit) -> Unit = { close -> MenuChoices("Never", REPEATS, close) { on.repeat(task.id, it) } }
    val projectChoices: @Composable (close: () -> Unit) -> Unit = { close ->
        MenuChoices("No project", projects.map { it.id to it.name }, close) { on.project(task.id, it) }
    }
    val priorities: @Composable (close: () -> Unit) -> Unit = { close -> MenuChoices("None", PRIORITIES, close) { on.priority(task.id, it) } }
    val rows = buildList<@Composable () -> Unit> {
        if (due != null) {
            add { FieldRow("Due", dueLabel(due, today), valueColor = dueColor(due, today, task.done), onClick = onDue) }
            if (task.repeat != null) add { FieldRow("Repeat", repeatLabel(task.repeat), menu = repeats) }
        }
        if (project != null) {
            add { FieldRow("Project", project.name, dot = swatchColor(project.color), menu = projectChoices) }
            add {
                val current = sectionOf(task, project)
                FieldRow("Section", project.sections.firstOrNull { it.id == current }?.name.orEmpty()) { close ->
                    project.sections.forEach { section ->
                        AppMenuItem(section.name, onClick = {
                            close()
                            on.section(task.id, section.id)
                        })
                    }
                }
            }
        }
        if (priority != null) add { FieldRow("Priority", priority, valueColor = priorityColor(task.priority), menu = priorities) }
    }
    if (rows.isNotEmpty()) {
        Surface(shape = RoundedCornerShape(24.dp), color = CardColor, modifier = Modifier.fillMaxWidth()) {
            Column {
                rows.forEachIndexed { index, row ->
                    if (index > 0) FieldLine()
                    row()
                }
            }
        }
    }
    // A task repeats from its due day, and a project is offered once there is one.
    val canRepeat = due != null && task.repeat == null
    val canJoin = project == null && projects.isNotEmpty()
    if (due == null || canRepeat || canJoin || priority == null) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (due == null) AddChip("Due date", onClick = onDue)
            if (canRepeat) AddChip("Repeat", menu = repeats)
            if (canJoin) AddChip("Project", menu = projectChoices)
            if (priority == null) AddChip("Priority", menu = priorities)
        }
    }
}

/** Something not set yet: a tap runs [onClick] or, when [menu] is given, opens those choices. */
@Composable
private fun AddChip(label: String, onClick: () -> Unit = {}, menu: (@Composable (close: () -> Unit) -> Unit)? = null) {
    var open by remember { mutableStateOf(false) }
    Box {
        PickChip(
            label,
            onClick = { if (menu != null) open = true else onClick() },
            icon = Res.drawable.ic_add,
            modifier = Modifier.testTag("add-${label.lowercase()}"),
        )
        if (menu != null) {
            AppMenu(expanded = open, onDismissRequest = { open = false }, offset = DpOffset(0.dp, 4.dp)) { menu { open = false } }
        }
    }
}

/** An outline that asks, a orange pill once done. A tap on the pill reopens the task. */
@Composable
private fun CompleteButton(done: Boolean, onToggle: () -> Unit) {
    Surface(
        onClick = onToggle,
        shape = ChipShape,
        color = if (done) Accent else Color.Transparent,
        border = if (done) null else BorderStroke(1.dp, TextTertiary),
        modifier = Modifier.heightIn(min = 44.dp).testTag("task-complete"),
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(painterResource(Res.drawable.ic_check), contentDescription = null, tint = if (done) Ink else TextSecondary, modifier = Modifier.size(18.dp))
            Text(
                if (done) "Completed" else "Mark as complete",
                color = if (done) Ink else TextPrimary,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun Subtasks(task: Task, on: TasksActions) {
    var draft by remember(task.id) { mutableStateOf("") }
    Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Subtasks", color = TextPrimary, style = MaterialTheme.typography.titleSmall)
        if (task.subtasks.isNotEmpty()) {
            Text(
                "${task.subtasks.count { it.done }}/${task.subtasks.size}",
                color = TextTertiary,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
    Surface(shape = RoundedCornerShape(24.dp), color = CardColor, modifier = Modifier.fillMaxWidth().testTag("subtasks")) {
        Column {
            task.subtasks.forEach { sub ->
                key(sub.id) {
                    var text by remember { mutableStateOf(sub.name) }
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        CheckCircle(
                            done = sub.done,
                            label = if (sub.done) "Reopen ${sub.name}" else "Complete ${sub.name}",
                            onToggle = { on.toggleSubtask(task.id, sub.id) },
                            size = 22.dp,
                        )
                        PlainField(
                            value = text,
                            onValueChange = {
                                text = it
                                on.renameSubtask(task.id, sub.id, it)
                            },
                            placeholder = "Subtask",
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (sub.done) TextTertiary else TextPrimary,
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { on.deleteSubtask(task.id, sub.id) }, modifier = Modifier.size(48.dp)) {
                            Icon(
                                painterResource(Res.drawable.ic_close),
                                contentDescription = "Remove ${sub.name}",
                                tint = TextTertiary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    FieldLine(start = 52.dp)
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(painterResource(Res.drawable.ic_add), contentDescription = null, tint = TextTertiary, modifier = Modifier.size(20.dp))
                }
                // "Done" on the keyboard keeps it open, ready for the next subtask.
                PlainField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = "Add subtask",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                    singleLine = true,
                    onDone = {
                        on.addSubtask(task.id, draft)
                        draft = ""
                    },
                    modifier = Modifier.weight(1f).testTag("subtask-new"),
                )
            }
        }
    }
}

/** A text field with no box around it: the text sits in the page, with a hint while it is empty. */
@Composable
private fun PlainField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    onDone: (() -> Unit)? = null,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = style.copy(color = color),
        cursorBrush = SolidColor(Accent),
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = if (onDone != null) ImeAction.Done else ImeAction.Default,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        modifier = modifier.semantics { contentDescription = placeholder },
        decorationBox = { inner ->
            Box(Modifier.padding(vertical = 4.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(placeholder, color = TextTertiary, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                inner()
            }
        },
    )
}

/**
 * One line of the task's card: what it is on the left, its value on the right. A tap runs [onClick]
 * or, when [menu] is given, opens those choices.
 */
@Composable
private fun FieldRow(
    label: String,
    value: String,
    valueColor: Color = TextPrimary,
    dot: Color? = null,
    onClick: (() -> Unit)? = null,
    menu: (@Composable (close: () -> Unit) -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable(onClickLabel = "Change ${label.lowercase()}", role = Role.Button) {
                if (menu != null) open = true else onClick?.invoke()
            }
            .padding(horizontal = 16.dp)
            .testTag("field-${label.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = TextSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(96.dp))
        if (dot != null) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            value,
            color = valueColor,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box {
            Text("›", color = TextTertiary, style = MaterialTheme.typography.titleMedium)
            if (menu != null) {
                AppMenu(expanded = open, onDismissRequest = { open = false }) { menu { open = false } }
            }
        }
    }
}

@Composable
private fun FieldLine(start: androidx.compose.ui.unit.Dp = 16.dp) {
    Box(Modifier.padding(start = start).fillMaxWidth().height(1.dp).background(Hairline))
}

package com.myself.app.tasks

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.myself.app.resources.Res
import com.myself.app.resources.ic_add
import com.myself.app.resources.ic_check
import com.myself.app.resources.ic_close
import com.myself.app.resources.ic_delete
import com.myself.app.resources.ic_more
import com.myself.app.ui.shortDate
import com.myself.app.ui.theme.AppMenu
import com.myself.app.ui.theme.AppMenuItem
import com.myself.app.ui.theme.ChipShape
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.DateDialog
import com.myself.app.ui.theme.Hairline
import com.myself.app.ui.theme.Ink
import com.myself.app.ui.theme.Lime
import com.myself.app.ui.theme.Surface as CardColor
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import com.myself.app.ui.theme.TextTertiary
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource
import com.myself.app.ui.theme.swatchColor
import com.myself.app.ui.theme.CheckCircle
import com.myself.app.ui.theme.DeleteDialog

@Composable
internal fun NotFound(message: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(message, color = TextPrimary, modifier = Modifier.weight(1f))
        CloseButton(onClick = onBack)
    }
}

/**
 * One task: "Mark as complete" at the top, the name, then its due day, project, section and
 * priority, the description and the subtasks. There is no "Save": every change is kept as it is made.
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
    val project = state.projects.firstOrNull { it.id == task.projectId }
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
        Surface(shape = RoundedCornerShape(24.dp), color = CardColor, modifier = Modifier.fillMaxWidth()) {
            Column {
                FieldRow(
                    label = "Due",
                    value = due?.let { dueLabel(it, today) } ?: "No due date",
                    valueColor = due?.let { dueColor(it, today, task.done) } ?: TextTertiary,
                    onClick = { picking = true },
                )
                if (due != null) {
                    FieldLine()
                    FieldRow(label = "Repeat", value = repeatLabel(task.repeat), valueColor = if (task.repeat == null) TextTertiary else TextPrimary) { close ->
                        AppMenuItem("Never", onClick = {
                            close()
                            on.repeat(task.id, null)
                        })
                        REPEATS.forEach { (key, label) ->
                            AppMenuItem(label, onClick = {
                                close()
                                on.repeat(task.id, key)
                            })
                        }
                    }
                }
                FieldLine()
                FieldRow(
                    label = "Project",
                    value = project?.name ?: "No project",
                    valueColor = if (project == null) TextTertiary else TextPrimary,
                    dot = project?.let { swatchColor(it.color) },
                ) { close ->
                    AppMenuItem("No project", onClick = {
                        close()
                        on.project(task.id, null)
                    })
                    state.projects.forEach { option ->
                        AppMenuItem(option.name, onClick = {
                            close()
                            on.project(task.id, option.id)
                        })
                    }
                }
                if (project != null) {
                    val current = sectionOf(task, project)
                    FieldLine()
                    FieldRow(label = "Section", value = project.sections.firstOrNull { it.id == current }?.name.orEmpty()) { close ->
                        project.sections.forEach { section ->
                            AppMenuItem(section.name, onClick = {
                                close()
                                on.section(task.id, section.id)
                            })
                        }
                    }
                }
                FieldLine()
                FieldRow(
                    label = "Priority",
                    value = priorityLabel(task.priority) ?: "None",
                    valueColor = if (task.priority == null) TextTertiary else priorityColor(task.priority),
                ) { close ->
                    AppMenuItem("None", onClick = {
                        close()
                        on.priority(task.id, null)
                    })
                    PRIORITIES.forEach { (key, label) ->
                        AppMenuItem(label, onClick = {
                            close()
                            on.priority(task.id, key)
                        })
                    }
                }
            }
        }
        OutlinedTextField(
            value = notes,
            onValueChange = {
                notes = it
                on.notes(task.id, it)
            },
            label = { Text("Description") },
            minLines = 3,
            shape = RoundedCornerShape(20.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().testTag("task-notes"),
        )
        Subtasks(task, on)
        Text(
            listOfNotNull(
                runCatching { LocalDate.parse(task.createdOn) }.getOrNull()?.let { "Created on ${shortDate(it)}" },
                task.completedOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.let { "Completed on ${shortDate(it)}" },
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
        DeleteDialog(
            title = "Delete this task?",
            body = "${task.name.ifBlank { "The task" }} is removed from this phone.",
            onDismiss = { deleting = false },
            onConfirm = {
                deleting = false
                on.delete(task.id)
                onBack()
            },
        )
    }
}

/** An outline that asks, a lime pill once done. A tap on the pill reopens the task. */
@Composable
private fun CompleteButton(done: Boolean, onToggle: () -> Unit) {
    Surface(
        onClick = onToggle,
        shape = ChipShape,
        color = if (done) Lime else Color.Transparent,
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
        cursorBrush = SolidColor(Lime),
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = if (onDone != null) ImeAction.Done else ImeAction.Default,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        modifier = modifier.semantics { contentDescription = placeholder },
        decorationBox = { inner ->
            Box(Modifier.padding(vertical = 4.dp)) {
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
    menu: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,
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

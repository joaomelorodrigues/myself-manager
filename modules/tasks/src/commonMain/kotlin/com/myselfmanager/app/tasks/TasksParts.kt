package com.myselfmanager.app.tasks

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.platform.plusDays
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_close
import com.myselfmanager.app.resources.ic_event
import com.myselfmanager.app.resources.ic_layers
import com.myselfmanager.app.ui.theme.AppMenu
import com.myselfmanager.app.ui.theme.AppMenuItem
import com.myselfmanager.app.ui.theme.BodyStart
import com.myselfmanager.app.ui.theme.ChipShape
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.DateDialog
import com.myselfmanager.app.ui.theme.DeleteDialog
import com.myselfmanager.app.ui.theme.DismissDialog
import com.myselfmanager.app.ui.theme.FoodStart
import com.myselfmanager.app.ui.theme.GlowButton
import com.myselfmanager.app.ui.theme.HeartStart
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.ui.theme.AccentSoft
import com.myselfmanager.app.ui.theme.SurfaceHigh
import com.myselfmanager.app.ui.theme.TaskStart
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
import com.myselfmanager.app.ui.theme.TextTertiary
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource
import com.myselfmanager.app.ui.theme.swatchColor
import com.myselfmanager.app.ui.theme.CheckCircle
import com.myselfmanager.app.ui.theme.PickChip
import com.myselfmanager.app.platform.isoDateOrNull

internal fun tickLabel(task: Task): String =
    if (task.done) "Reopen ${task.name.ifBlank { "task" }}" else "Complete ${task.name.ifBlank { "task" }}"

@Composable
internal fun dueColor(due: LocalDate, today: LocalDate, done: Boolean): Color = when {
    done -> TextTertiary
    else -> when (dueTone(due, today)) {
        DueTone.LATE -> HeartStart
        DueTone.SOON -> BodyStart
        DueTone.LATER -> TextSecondary
    }
}

internal fun priorityColor(key: String?): Color = when (key) {
    "high" -> HeartStart
    "medium" -> FoodStart
    else -> TaskStart
}

/** The small line under a task's name: its project, how many subtasks are done, its priority. */
@Composable
internal fun TaskMeta(task: Task, project: Project?, modifier: Modifier = Modifier) {
    val priority = priorityLabel(task.priority)
    if (project == null && task.subtasks.isEmpty() && priority == null && task.repeat == null) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (project != null) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(swatchColor(project.color)))
            Text(
                project.name,
                color = TextSecondary,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        if (task.subtasks.isNotEmpty()) {
            Text(
                "${task.subtasks.count { it.done }}/${task.subtasks.size} subtasks",
                color = TextTertiary,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        }
        if (task.repeat != null) Text("Repeats", color = TextTertiary, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        if (priority != null) {
            val color = priorityColor(task.priority)
            Text(
                priority,
                color = color,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                modifier = Modifier.clip(ChipShape).background(color.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

/**
 * One task in a list: the tick, the name with its small line, and the due day on the right.
 * A tap opens it; [onLongClick], where there is one, opens its menu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TaskRow(
    task: Task,
    today: LocalDate,
    project: Project?,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .combinedClickable(
                onClickLabel = "Open task",
                onLongClickLabel = if (onLongClick != null) "Move or delete" else null,
                onLongClick = onLongClick,
                onClick = onOpen,
            )
            .padding(start = 4.dp, end = 16.dp)
            .testTag("task-${task.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckCircle(task.done, tickLabel(task), onToggle)
        Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                task.name.ifBlank { "Untitled" },
                color = if (task.done) TextTertiary else TextPrimary,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            TaskMeta(task, project)
        }
        task.dueDate()?.let { due ->
            Text(
                dueLabel(due, today),
                color = dueColor(due, today, task.done),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
    }
}

/** The project's coloured square. */
@Composable
internal fun ProjectTile(color: Int, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(swatchColor(color)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(Res.drawable.ic_layers), contentDescription = null, tint = Ink, modifier = Modifier.size(size * 0.5f))
    }
}

/**
 * "New task": a sheet over the list with the name, the due day and the project. It is drawn in
 * the screen itself (not a window of its own), above the keyboard.
 */
@Composable
internal fun QuickAddSheet(draft: QuickAdd, projects: List<Project>, today: LocalDate, on: TasksActions) {
    // The field shows what is typed at once; the model follows.
    // Something shared while the sheet is open starts it again.
    var name by remember(draft.start, draft.notes) { mutableStateOf(TextFieldValue(draft.name, TextRange(draft.name.length))) }
    var picking by remember { mutableStateOf(false) }
    var projectMenu by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val typed = draft.copy(name = name.text)
    val due = isoDateOrNull(draft.due)
    val said = typed.said(today)
    val project = projects.firstOrNull { it.id == draft.projectId }
    val section = project?.sections?.firstOrNull { it.id == draft.sectionId }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Close",
                    onClick = on::cancelAdd,
                ),
        )
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = SurfaceHigh,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().testTag("quick-add"),
        ) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("New task", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                        if (project != null) {
                            Text(
                                listOfNotNull(project.name, section?.name).joinToString(" · "),
                                color = TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    CloseButton(onClick = on::cancelAdd)
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        on.editAdd(draft.copy(name = it.text))
                    },
                    placeholder = { Text("What needs doing?") },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { on.confirmAdd() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("quick-add-name"),
                )
                if (draft.notes.isNotEmpty()) {
                    Text(
                        draft.notes,
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp).testTag("quick-add-notes"),
                    )
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (said != null) {
                        // Read from the name: a tap leaves the words there and the day out.
                        PickChip(
                            text = dueLabel(said.due, today),
                            onClick = { on.editAdd(typed.copy(keptWords = said.words)) },
                            active = true,
                            icon = Res.drawable.ic_close,
                            modifier = Modifier.testTag("quick-add-said").semantics {
                                onClick(label = "Keep \"${said.words}\" in the name", action = null)
                            },
                        )
                    } else {
                        PickChip(
                            text = due?.let { dueLabel(it, today) } ?: "Due date",
                            onClick = { picking = true },
                            active = due != null,
                            icon = Res.drawable.ic_event,
                            modifier = Modifier.testTag("quick-add-due"),
                        )
                        if (due == null) {
                            PickChip("Today", onClick = { on.editAdd(typed.copy(due = today.toString())) })
                            PickChip("Tomorrow", onClick = { on.editAdd(typed.copy(due = today.plusDays(1).toString())) })
                        }
                    }
                    Box {
                        PickChip(
                            text = project?.name ?: "Project",
                            onClick = { projectMenu = true },
                            active = project != null,
                            dot = project?.let { swatchColor(it.color) },
                            icon = if (project == null) Res.drawable.ic_layers else null,
                            modifier = Modifier.testTag("quick-add-project"),
                        )
                        AppMenu(expanded = projectMenu, onDismissRequest = { projectMenu = false }, offset = DpOffset(0.dp, 4.dp)) {
                            MenuChoices("No project", projects.map { it.id to it.name }, close = { projectMenu = false }) {
                                on.editAdd(typed.copy(projectId = it))
                            }
                        }
                    }
                }
                GlowButton(
                    onClick = on::confirmAdd,
                    enabled = name.text.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("quick-add-create"),
                ) {
                    Text("Create task", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
    if (picking) {
        DateDialog(
            initial = due,
            title = "Due date",
            onPick = { on.editAdd(typed.copy(due = it.toString())) },
            onDismiss = { picking = false },
            shownMonth = today,
            onClear = if (due != null) ({ on.editAdd(typed.copy(due = null)) }) else null,
        )
    }
}

/** One line of text to name something (a section). */
@Composable
internal fun NameDialog(
    title: String,
    label: String,
    confirm: String,
    initial: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    DismissDialog(
        onDismiss = onDismiss,
        title = title,
        confirm = { TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text(confirm) } },
        dismiss = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(label) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onConfirm(name) }),
            modifier = Modifier.fillMaxWidth().testTag("name-field"),
        )
    }
}

/** The choices of a menu: [none] first, then each of [options] (key to label). A tap closes the menu and picks the key, null for [none]. */
@Composable
internal fun MenuChoices(none: String, options: List<Pair<String, String>>, close: () -> Unit, pick: (String?) -> Unit) {
    AppMenuItem(none, onClick = {
        close()
        pick(null)
    })
    options.forEach { (key, label) ->
        AppMenuItem(label, onClick = {
            close()
            pick(key)
        })
    }
}

/** "Delete this task?", with its name. */
@Composable
internal fun DeleteTaskDialog(task: Task, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    DeleteDialog(
        title = "Delete this task?",
        body = "${task.name.ifBlank { "The task" }} is removed from this phone.",
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
}

/** Under a list of tasks: shows the [count] completed ones, or hides them again. */
@Composable
internal fun ShowDoneButton(showDone: Boolean, count: Int, on: TasksActions) {
    TextButton(onClick = { on.showDone(!showDone) }, modifier = Modifier.padding(top = 4.dp).heightIn(min = 48.dp)) {
        Text(if (showDone) "Hide completed" else "Show completed ($count)", color = AccentSoft)
    }
}

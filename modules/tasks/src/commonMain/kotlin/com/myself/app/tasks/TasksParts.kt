package com.myself.app.tasks

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.myself.app.platform.plusDays
import com.myself.app.resources.Res
import com.myself.app.resources.ic_add
import com.myself.app.resources.ic_check
import com.myself.app.resources.ic_event
import com.myself.app.resources.ic_layers
import com.myself.app.ui.theme.AppMenu
import com.myself.app.ui.theme.AppMenuItem
import com.myself.app.ui.theme.BodyStart
import com.myself.app.ui.theme.ChipShape
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.DateDialog
import com.myself.app.ui.theme.DismissDialog
import com.myself.app.ui.theme.FoodStart
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.Hairline
import com.myself.app.ui.theme.HeartStart
import com.myself.app.ui.theme.Ink
import com.myself.app.ui.theme.Lilac
import com.myself.app.ui.theme.Lime
import com.myself.app.ui.theme.Surface as CardColor
import com.myself.app.ui.theme.SurfaceHigh
import com.myself.app.ui.theme.TaskStart
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import com.myself.app.ui.theme.TextTertiary
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import com.myself.app.ui.theme.swatchColor
import com.myself.app.ui.theme.CheckCircle
import com.myself.app.ui.theme.PickChip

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
 * A tap opens it; [onLongClick], where there is one, opens the menu that moves it.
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
    var name by remember { mutableStateOf(draft.name) }
    var picking by remember { mutableStateOf(false) }
    var projectMenu by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val due = draft.due?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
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
                        on.editAdd(draft.copy(name = it))
                    },
                    placeholder = { Text("What needs doing?") },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { on.confirmAdd() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("quick-add-name"),
                )
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PickChip(
                        text = due?.let { dueLabel(it, today) } ?: "Due date",
                        onClick = { picking = true },
                        active = due != null,
                        icon = Res.drawable.ic_event,
                        modifier = Modifier.testTag("quick-add-due"),
                    )
                    if (due == null) {
                        PickChip("Today", onClick = { on.editAdd(draft.copy(name = name, due = today.toString())) })
                        PickChip("Tomorrow", onClick = { on.editAdd(draft.copy(name = name, due = today.plusDays(1).toString())) })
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
                            AppMenuItem("No project", onClick = {
                                projectMenu = false
                                on.editAdd(draft.copy(name = name, projectId = null))
                            })
                            projects.forEach { option ->
                                AppMenuItem(option.name, onClick = {
                                    projectMenu = false
                                    on.editAdd(draft.copy(name = name, projectId = option.id))
                                })
                            }
                        }
                    }
                }
                GlowButton(
                    onClick = on::confirmAdd,
                    enabled = name.isNotBlank(),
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
            onPick = { on.editAdd(draft.copy(name = name, due = it.toString())) },
            onDismiss = { picking = false },
            shownMonth = today,
            onClear = if (due != null) ({ on.editAdd(draft.copy(name = name, due = null)) }) else null,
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

@Composable
internal fun Gap(height: Dp) {
    Spacer(Modifier.height(height))
}

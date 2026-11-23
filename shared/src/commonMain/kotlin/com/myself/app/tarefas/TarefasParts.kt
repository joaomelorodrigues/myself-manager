package com.myself.app.tarefas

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

/** What a project can be coloured with. A project stores the index. */
val PROJECT_COLORS: List<Color> = listOf(
    TaskStart,
    Lime,
    Lilac,
    BodyStart,
    FoodStart,
    HeartStart,
    Color(0xFFF2A0C8),
    Color(0xFFFFAE70),
)

fun projectColor(index: Int): Color = PROJECT_COLORS[index.mod(PROJECT_COLORS.size)]

/** How long a task just ticked stays in its list before it leaves for "Concluídas". */
private const val LINGER_MS = 1100L

/** Drops each id from [ids] a moment after it was added: the tick shows, then the task leaves the list. */
@Composable
internal fun LingerEffects(ids: SnapshotStateList<String>) {
    ids.toList().forEach { id ->
        key(id) {
            LaunchedEffect(id) {
                delay(LINGER_MS)
                ids.remove(id)
            }
        }
    }
}

/**
 * The round tick of a task: an outline with a faint check while open, filled in lime once done.
 * The touch target is 48dp whatever the [size] of the circle.
 */
@Composable
internal fun CheckCircle(
    done: Boolean,
    label: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
) {
    val fill by animateColorAsState(if (done) Lime else Color.Transparent, tween(160), label = "tick")
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .toggleable(value = done, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(fill)
                .then(if (done) Modifier else Modifier.border(2.dp, TextTertiary, CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(Res.drawable.ic_check),
                contentDescription = null,
                tint = if (done) Ink else TextTertiary,
                modifier = Modifier.size(size * 0.58f),
            )
        }
    }
}

internal fun tickLabel(task: Task): String =
    if (task.done) "Reabrir ${task.name.ifBlank { "tarefa" }}" else "Concluir ${task.name.ifBlank { "tarefa" }}"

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
    "alta" -> HeartStart
    "media" -> FoodStart
    else -> TaskStart
}

/** The small line under a task's name: its project, how many subtasks are done, its priority. */
@Composable
internal fun TaskMeta(task: Task, project: Project?, modifier: Modifier = Modifier) {
    val priority = priorityLabel(task.priority)
    if (project == null && task.subtasks.isEmpty() && priority == null && task.repeat == null) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (project != null) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(projectColor(project.color)))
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
                "${task.subtasks.count { it.done }}/${task.subtasks.size} subtarefas",
                color = TextTertiary,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        }
        if (task.repeat != null) Text("Repete", color = TextTertiary, style = MaterialTheme.typography.labelMedium, maxLines = 1)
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
                onClickLabel = "Abrir tarefa",
                onLongClickLabel = if (onLongClick != null) "Mover ou apagar" else null,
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
                task.name.ifBlank { "Sem nome" },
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

/** Rows of one group share a card: the first and last rows carry its rounded corners. */
internal fun groupShape(index: Int, count: Int): Shape = when {
    count <= 1 -> RoundedCornerShape(22.dp)
    index == 0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    index == count - 1 -> RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp)
    else -> RectangleShape
}

/** A row's slice of its group's card, with a hairline under every row but the last. */
@Composable
internal fun GroupSlice(index: Int, count: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().clip(groupShape(index, count)).background(CardColor)) {
        content()
        if (index < count - 1) {
            Box(Modifier.align(Alignment.BottomStart).padding(start = 52.dp).fillMaxWidth().height(1.dp).background(Hairline))
        }
    }
}

/** The title of a group or section: a caret, the name and how many tasks. A tap folds it. */
@Composable
internal fun GroupHeader(
    title: String,
    count: Int,
    open: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClickLabel = if (open) "Fechar $title" else "Abrir $title", role = Role.Button, onClick = onToggle)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "›",
                color = TextTertiary,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(20.dp).rotate(if (open) 90f else 0f),
            )
            Text(
                title,
                color = TextPrimary,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp).weight(1f, fill = false),
            )
            Text(count.toString(), color = TextTertiary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 8.dp))
        }
        trailing?.invoke()
    }
}

/** The lime pill that adds something, bottom-right of a list. */
@Composable
internal fun AddFab(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = Lime,
        shadowElevation = 8.dp,
        modifier = modifier.height(56.dp),
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(painterResource(Res.drawable.ic_add), contentDescription = null, tint = Ink, modifier = Modifier.size(20.dp))
            Text(label, color = Ink, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** The project's coloured square. */
@Composable
internal fun ProjectTile(color: Int, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(projectColor(color)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(Res.drawable.ic_layers), contentDescription = null, tint = Ink, modifier = Modifier.size(size * 0.5f))
    }
}

/** A choice in the "Nova tarefa" sheet: lit once something is chosen. */
@Composable
internal fun PickChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    icon: DrawableResource? = null,
    dot: Color? = null,
) {
    Surface(
        onClick = onClick,
        shape = ChipShape,
        color = if (active) Lime.copy(alpha = 0.16f) else Color.Transparent,
        border = BorderStroke(1.dp, if (active) Lime.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.14f)),
        modifier = modifier.heightIn(min = 44.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (dot != null) Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
            if (icon != null) {
                Icon(painterResource(icon), contentDescription = null, tint = if (active) Lime else TextSecondary, modifier = Modifier.size(18.dp))
            }
            Text(text, color = if (active) Lime else TextSecondary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/**
 * "Nova tarefa": a sheet over the list with the name, the due day and the project. It is drawn in
 * the screen itself (not a window of its own), above the keyboard.
 */
@Composable
internal fun QuickAddSheet(draft: QuickAdd, projects: List<Project>, today: LocalDate, on: TarefasActions) {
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
                    onClickLabel = "Fechar",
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
                        Text("Nova tarefa", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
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
                    placeholder = { Text("O que há para fazer?") },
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
                        text = due?.let { dueLabel(it, today) } ?: "Prazo",
                        onClick = { picking = true },
                        active = due != null,
                        icon = Res.drawable.ic_event,
                        modifier = Modifier.testTag("quick-add-due"),
                    )
                    if (due == null) {
                        PickChip("Hoje", onClick = { on.editAdd(draft.copy(name = name, due = today.toString())) })
                        PickChip("Amanhã", onClick = { on.editAdd(draft.copy(name = name, due = today.plusDays(1).toString())) })
                    }
                    Box {
                        PickChip(
                            text = project?.name ?: "Projeto",
                            onClick = { projectMenu = true },
                            active = project != null,
                            dot = project?.let { projectColor(it.color) },
                            icon = if (project == null) Res.drawable.ic_layers else null,
                            modifier = Modifier.testTag("quick-add-project"),
                        )
                        AppMenu(expanded = projectMenu, onDismissRequest = { projectMenu = false }, offset = DpOffset(0.dp, 4.dp)) {
                            AppMenuItem("Sem projeto", onClick = {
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
                    Text("Criar tarefa", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
    if (picking) {
        DateDialog(
            initial = due,
            title = "Prazo",
            onPick = { on.editAdd(draft.copy(name = name, due = it.toString())) },
            onDismiss = { picking = false },
            shownMonth = today,
            onClear = if (due != null) ({ on.editAdd(draft.copy(name = name, due = null)) }) else null,
        )
    }
}

/** A name and a colour, for a new project or to change one. */
@Composable
internal fun ProjectDialog(
    title: String,
    confirm: String,
    initialName: String = "",
    initialColor: Int = 0,
    onDismiss: () -> Unit,
    onConfirm: (String, Int) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var color by remember { mutableStateOf(initialColor) }
    DismissDialog(
        onDismiss = onDismiss,
        title = title,
        confirm = {
            TextButton(onClick = { onConfirm(name, color) }, enabled = name.isNotBlank()) { Text(confirm) }
        },
        dismiss = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nome do projeto") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().testTag("project-name"),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                PROJECT_COLORS.forEachIndexed { index, swatch ->
                    val on = index == color.mod(PROJECT_COLORS.size)
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .then(if (on) Modifier.border(2.dp, TextPrimary, CircleShape) else Modifier)
                            .padding(4.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .toggleable(value = on, role = Role.RadioButton, onValueChange = { color = index })
                            .semantics { contentDescription = "Cor ${index + 1}" },
                    )
                }
            }
        }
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
        dismiss = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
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

/** "Apagar…?" with what goes, a coral confirm and "Cancelar". */
@Composable
internal fun DeleteDialog(title: String, body: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    DismissDialog(
        onDismiss = onDismiss,
        title = title,
        confirm = { TextButton(onClick = onConfirm) { Text("Apagar", color = HeartStart) } },
        dismiss = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    ) {
        Text(body, color = TextSecondary)
    }
}

@Composable
internal fun Gap(height: Dp) {
    Spacer(Modifier.height(height))
}

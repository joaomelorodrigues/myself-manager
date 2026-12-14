package com.myself.app.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.PlatformBackHandler
import com.myself.app.platform.appContext
import com.myself.app.platform.localDateNow
import com.myself.app.resources.Res
import com.myself.app.resources.ic_search
import com.myself.app.tasks.resources.Res as TasksRes
import com.myself.app.tasks.resources.ic_tasks
import com.myself.app.ui.theme.AddFab
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.EmptyState
import com.myself.app.ui.theme.GroupHeader
import com.myself.app.ui.theme.GroupSlice
import com.myself.app.ui.theme.Lilac
import com.myself.app.ui.theme.LingerEffects
import com.myself.app.ui.theme.NameColorDialog
import com.myself.app.ui.theme.SegmentedTabs
import com.myself.app.ui.theme.SettingsButton
import com.myself.app.ui.theme.Surface as CardColor
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import com.myself.app.ui.theme.TextTertiary
import com.myself.app.ui.theme.Toast
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource

/** The Tasks model: one for the whole app, so Today and Tasks show the same tasks. */
@Composable
fun tasksModel(): TasksViewModel {
    val context = LocalPlatformContext.current.appContext
    return viewModel { TasksViewModel(context) }
}

/**
 * Tasks, as opened from More or from Today. [onClose] leaves the section; [onReturnHome] is where
 * a task opened from the home card goes back to when it is closed.
 */
@Composable
fun TasksTab(onClose: (() -> Unit)? = null, onReturnHome: () -> Unit = {}, onSettings: (() -> Unit)? = null) {
    val model = tasksModel()
    val state by model.ui.collectAsStateWithLifecycle()
    val goBack = {
        val toHome = state.fromHome && state.quickAdd == null && state.stack.size == 1
        model.back()
        if (toHome) onReturnHome()
    }
    PlatformBackHandler(enabled = state.stack.isNotEmpty() || state.quickAdd != null, onBack = goBack)
    TasksScreen(state = state, on = model, onBack = goBack, onClose = onClose, onSettings = onSettings)
}

/**
 * The start page ("My tasks" and "Projects") with, above it, a project, a task or the
 * search. One page is drawn at a time; the ones underneath keep their scroll positions for when
 * they come back.
 */
@Composable
fun TasksScreen(
    state: TasksUi,
    on: TasksActions,
    onBack: () -> Unit,
    onClose: (() -> Unit)? = null,
    today: LocalDate = localDateNow(),
    onSettings: (() -> Unit)? = null,
) {
    val pages = rememberSaveableStateHolder()
    val open = listOf(START_PAGE) + state.stack.map { it.key }
    var known by remember { mutableStateOf(open) }
    // A page that was closed forgets its place: the next time it opens at the top.
    LaunchedEffect(open) {
        (known - open.toSet()).forEach { pages.removeState(it) }
        known = open
    }
    Box(Modifier.fillMaxSize().testTag("tasks")) {
        val page = state.page
        pages.SaveableStateProvider(page?.key ?: START_PAGE) {
            when (page) {
                is TasksPage.OpenTask -> TaskDetail(state, state.tasks.firstOrNull { it.id == page.id }, today, on, onBack)
                is TasksPage.OpenProject -> ProjectPage(state, state.projects.firstOrNull { it.id == page.id }, today, on, onBack)
                TasksPage.Search -> SearchPage(state, today, on, onBack)
                null -> StartPage(state, today, on, onClose, onSettings)
            }
        }
        state.quickAdd?.let { draft -> QuickAddSheet(draft, state.projects, today, on) }
        if (state.quickAdd == null) {
            Toast(
                state.note,
                onDismiss = on::clearNote,
                autoHideMillis = 3000,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp),
            )
        }
    }
}

private const val START_PAGE = "start"

@Composable
private fun StartPage(state: TasksUi, today: LocalDate, on: TasksActions, onClose: (() -> Unit)?, onSettings: (() -> Unit)?) {
    val tabs = rememberSaveableStateHolder()
    var newProject by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Tasks", color = TextPrimary, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = on::openSearch, modifier = Modifier.size(48.dp)) {
                Icon(painterResource(Res.drawable.ic_search), contentDescription = "Search tasks", tint = TextPrimary)
            }
            if (onSettings != null) SettingsButton(onClick = onSettings, contentDescription = "Tasks settings")
            if (onClose != null) CloseButton(onClick = onClose)
        }
        SegmentedTabs(
            items = listOf("My tasks", "Projects"),
            selected = state.tab,
            onSelect = on::tab,
            modifier = Modifier.padding(top = 8.dp),
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            tabs.SaveableStateProvider(state.tab) {
                if (state.tab == 0) MyTasks(state, today, on) else Projects(state, on) { newProject = true }
            }
            val empty = if (state.tab == 0) state.tasks.isEmpty() else state.projects.isEmpty()
            // An empty list offers its first step in the middle; the pill comes with the first item.
            if (!empty) {
                AddFab(
                    label = if (state.tab == 0) "New task" else "New project",
                    onClick = { if (state.tab == 0) on.startAdd() else newProject = true },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 16.dp).testTag("add-fab"),
                )
            }
        }
    }
    if (newProject) {
        NameColorDialog(
            title = "New project",
            label = "Project name",
            confirm = "Create",
            initialColor = state.projects.size,
            onDismiss = { newProject = false },
            onConfirm = { name, color ->
                newProject = false
                on.createProject(name, color)
            },
        )
    }
}

/** Every open task, whatever its project, grouped by when it is due. */
@Composable
private fun MyTasks(state: TasksUi, today: LocalDate, on: TasksActions) {
    val kept = remember { mutableStateListOf<String>() }
    LingerEffects(kept)
    val groups = myTasks(state.tasks, today, state.showDone, kept.toSet())
    val projects = remember(state.projects) { state.projects.associateBy { it.id } }
    val doneTotal = state.tasks.count { it.done }
    if (state.tasks.isEmpty()) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            EmptyState(
                "Nothing to do",
                "Add your first task: a name is enough, the due date and project can come later. It stays on this phone.",
                icon = TasksRes.drawable.ic_tasks,
                action = "New task",
                onAction = { on.startAdd() },
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("my-tasks"),
        contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
    ) {
        if (groups.isEmpty()) {
            item(key = "all-done") {
                EmptyState("All done", "No tasks left to finish.", icon = TasksRes.drawable.ic_tasks)
            }
        }
        groups.forEach { group ->
            val key = "mine-${group.bucket.name}"
            val open = key !in state.collapsed
            item(key = "title-$key") {
                GroupHeader(group.bucket.title, group.tasks.size, open, { on.toggleGroup(key) }, Modifier.padding(top = 4.dp))
            }
            if (open) {
                itemsIndexed(group.tasks, key = { _, task -> "$key-${task.id}" }) { index, task ->
                    GroupSlice(index, group.tasks.size, Modifier.animateItem()) {
                        TaskRow(
                            task = task,
                            today = today,
                            project = projects[task.projectId],
                            onOpen = { on.openTask(task.id) },
                            onToggle = {
                                if (task.done) kept.remove(task.id) else kept.add(task.id)
                                on.toggle(task.id)
                            },
                        )
                    }
                }
            }
        }
        if (doneTotal > 0) {
            item(key = "done") {
                TextButton(onClick = { on.showDone(!state.showDone) }, modifier = Modifier.padding(top = 4.dp).heightIn(min = 48.dp)) {
                    Text(if (state.showDone) "Hide completed" else "Show completed ($doneTotal)", color = Lilac)
                }
            }
        }
    }
}

@Composable
private fun Projects(state: TasksUi, on: TasksActions, onNew: () -> Unit) {
    if (state.projects.isEmpty()) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            EmptyState(
                "No projects yet",
                "A project groups tasks into sections, shown as a list or a board.",
                icon = TasksRes.drawable.ic_tasks,
                action = "New project",
                onAction = onNew,
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("projects"),
        contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(state.projects, key = { it.id }) { project ->
            Surface(
                onClick = { on.openProject(project.id) },
                shape = RoundedCornerShape(24.dp),
                color = CardColor,
                modifier = Modifier.fillMaxWidth().testTag("project-${project.id}"),
            ) {
                Row(
                    Modifier.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ProjectTile(project.color)
                    Column(Modifier.weight(1f)) {
                        Text(project.name, color = TextPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(projectSummary(state.tasks, project.id), color = TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                    Text("›", color = TextTertiary, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}

/** Looks through every task, open or completed, by name, description and subtasks. */
@Composable
private fun SearchPage(state: TasksUi, today: LocalDate, on: TasksActions, onBack: () -> Unit) {
    // The field shows what is typed at once; the model follows.
    var query by remember { mutableStateOf(state.query) }
    val focus = remember { FocusRequester() }
    val results = remember(state.tasks, state.query) { searchTasks(state.tasks, state.query) }
    val projects = remember(state.projects) { state.projects.associateBy { it.id } }
    LaunchedEffect(Unit) { if (state.query.isEmpty()) runCatching { focus.requestFocus() } }
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    on.search(it)
                },
                placeholder = { Text("Search tasks") },
                leadingIcon = { Icon(painterResource(Res.drawable.ic_search), contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.weight(1f).focusRequester(focus).testTag("task-search"),
            )
            CloseButton(onClick = onBack)
        }
        when {
            state.query.isBlank() -> EmptyState("Search", "Type part of a name, description or subtask. Completed tasks show up too.")
            results.isEmpty() -> EmptyState("Nothing found", "Try another word.")
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().testTag("search-results"),
                contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
            ) {
                itemsIndexed(results, key = { _, task -> task.id }) { index, task ->
                    GroupSlice(index, results.size) {
                        TaskRow(
                            task = task,
                            today = today,
                            project = projects[task.projectId],
                            onOpen = { on.openTask(task.id) },
                            onToggle = { on.toggle(task.id) },
                        )
                    }
                }
            }
        }
    }
}

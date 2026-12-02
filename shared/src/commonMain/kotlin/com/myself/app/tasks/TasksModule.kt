package com.myself.app.tasks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myself.app.migration.LegacyBackupFields
import com.myself.app.migration.inEnglish
import com.myself.app.modules.AppModule
import com.myself.app.modules.ModuleController
import com.myself.app.platform.filesPath
import com.myself.app.platform.localDateNow
import com.myself.app.resources.Res
import com.myself.app.resources.ic_tasks
import com.myself.app.settings.BackupSection
import com.myself.app.ui.theme.HomeIcon
import com.myself.app.ui.theme.HomeItem
import com.myself.app.ui.theme.HomeTick
import com.myself.app.ui.theme.TaskStart

/** Tasks as a module: its card on Home, its row in More, its page and its field in the backup. */
object TasksModule : AppModule {
    override val id = "tasks"
    override val title = "Tasks"
    override val summary = "Projects, deadlines and what's to do"
    override val icon = Res.drawable.ic_tasks
    override val tint = TaskStart
    override val hidesNavBar = true
    override val takesShares = false
    override val backup = TasksBackup

    @Composable
    override fun controller(): ModuleController = tasksModel()

    @Composable
    override fun moreNote(): String? {
        val state by tasksModel().ui.collectAsStateWithLifecycle()
        return toDo(state.tasks.count { !it.done })
    }

    /** A task opened from Home closes straight back to Home. */
    @Composable
    override fun Screen(onClose: () -> Unit) = TasksTab(onClose = onClose, onReturnHome = onClose)

    /** Once there is something to do: the first task due, ticked off right there. */
    @Composable
    override fun HomeCard(open: () -> Unit) {
        val model = tasksModel()
        val state by model.ui.collectAsStateWithLifecycle()
        val openCount = state.tasks.count { !it.done }
        if (openCount == 0) return
        TasksHomeCard(
            TasksCard(tasksForToday(state.tasks, localDateNow()), openCount),
            onTasks = {
                model.openStart()
                open()
            },
            onTask = { id ->
                model.openFromHome(id)
                open()
            },
            onDone = model::toggle,
        )
    }
}

/** `tasks` in the backup (`tarefas` in older files). A file without it leaves the phone's tasks alone. */
internal val TasksBackup = BackupSection(
    key = "tasks",
    serializer = TasksFile.serializer(),
    oldKeys = setOf(LegacyBackupFields.TASKS),
    read = { context -> TasksStore(context.filesPath).read() },
    write = { context, file -> TasksStore(context.filesPath).write(file) },
    upgrade = { it.inEnglish() },
    describe = { file -> file.tasks.size.takeIf { it > 0 }?.let { if (it == 1) "1 task" else "$it tasks" } },
)

/** "1 task to do", "3 tasks to do"; null with none. */
private fun toDo(count: Int): String? = when (count) {
    0 -> null
    1 -> "1 task to do"
    else -> "$count tasks to do"
}

/**
 * Tasks on the home screen: what is [due] today or late (the oldest first) and how many tasks are
 * [open] in all.
 */
data class TasksCard(val due: List<TodayTask>, val open: Int)

/** The first task due, with a tick to complete it there; a tap opens it, or Tasks when nothing is due. */
@Composable
fun TasksHomeCard(card: TasksCard, onTasks: () -> Unit, onTask: (String) -> Unit, onDone: (String) -> Unit) {
    val first = card.due.firstOrNull()
    val others = card.due.size - 1
    HomeItem(
        label = when {
            first == null -> "Tasks"
            first.late -> "Tasks · overdue"
            else -> "Tasks · for today"
        },
        title = first?.let { it.name.ifBlank { "Untitled" } } ?: "Nothing for today",
        detail = when {
            first != null && others > 0 -> "$others more for today"
            card.open == 1 -> "1 task to do"
            else -> "${card.open} tasks to do"
        },
        onClick = { if (first != null) onTask(first.id) else onTasks() },
        modifier = Modifier.testTag("home-tasks"),
        leading = { HomeIcon(Res.drawable.ic_tasks, TaskStart) },
        trailing = first?.let { task -> { HomeTick("Complete ${task.name}", TaskStart) { onDone(task.id) } } },
    )
}

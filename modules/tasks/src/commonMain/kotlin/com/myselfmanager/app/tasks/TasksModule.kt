package com.myselfmanager.app.tasks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.migration.LegacyBackupFields
import com.myselfmanager.app.migration.inEnglish
import com.myselfmanager.app.modules.AppModule
import com.myselfmanager.app.modules.ModuleController
import com.myselfmanager.app.server.ModuleServerSettings
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.settings.BackupSection
import com.myselfmanager.app.tasks.resources.Res
import com.myselfmanager.app.tasks.resources.ic_tasks
import com.myselfmanager.app.ui.theme.HomeIcon
import com.myselfmanager.app.ui.theme.HomeItem
import com.myselfmanager.app.ui.theme.HomeTick
import com.myselfmanager.app.ui.theme.TaskStart

/** Tasks as a module: its card on Home, its page, its field in the backup and its tasks on the Myself Manager Server ([TasksServer]). */
object TasksModule : AppModule {
    override val id = "tasks"
    override val title = "Tasks"
    override val summary = "Projects, deadlines and what's to do"
    override val icon = Res.drawable.ic_tasks
    override val tint = TaskStart
    override val takesShares = false
    override val backup = TasksBackup
    override val server = TasksServer
    override val hasSettings = true

    @Composable
    override fun controller(): ModuleController = tasksModel()

    /** A task opened from Home closes straight back to Home. */
    @Composable
    override fun Screen(onClose: () -> Unit, onSettings: () -> Unit) = TasksTab(onClose = onClose, onReturnHome = onClose, onSettings = onSettings)

    @Composable
    override fun Settings() = ModuleServerSettings(this)

    /** The first task due, ticked off right there; how many are to do; or nothing to do. */
    @Composable
    override fun HomeCard(open: () -> Unit) {
        val model = tasksModel()
        val state by model.ui.collectAsStateWithLifecycle()
        val openCount = state.tasks.count { !it.done }
        TasksHomeCard(
            TasksCard(tasksForToday(state.tasks, LisbonTime.today()), openCount),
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
val TasksBackup = BackupSection(
    key = "tasks",
    serializer = TasksFile.serializer(),
    oldKeys = setOf(LegacyBackupFields.TASKS),
    read = { context -> TasksStore(context.filesPath).read() },
    write = { context, file -> TasksStore(context.filesPath).write(file) },
    upgrade = { it.inEnglish() },
    describe = { file -> file.tasks.size.takeIf { it > 0 }?.let { if (it == 1) "1 task" else "$it tasks" } },
)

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
        title = first?.let { it.name.ifBlank { "Untitled" } } ?: if (card.open == 0) "Nothing to do" else "Nothing for today",
        detail = when {
            first != null && others > 0 -> "$others more for today"
            card.open == 0 -> TasksModule.summary
            card.open == 1 -> "1 task to do"
            else -> "${card.open} tasks to do"
        },
        onClick = { if (first != null) onTask(first.id) else onTasks() },
        modifier = Modifier.testTag("home-tasks"),
        leading = { HomeIcon(Res.drawable.ic_tasks, TaskStart) },
        trailing = first?.let { task -> { HomeTick("Complete ${task.name}", TaskStart) { onDone(task.id) } } },
    )
}

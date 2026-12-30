package com.myselfmanager.app.tasks

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import kotlinx.datetime.LocalDate
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** A Friday: "today" for every Tasks screenshot and flow test. */
internal val TASKS_TODAY: LocalDate = LocalDate(2026, 11, 13)

/** Two projects and a dozen tasks: late, for today, for the week, later, with no day, and completed. */
internal fun sampleTasks(): TasksFile {
    val home = Project("home", "New home", 0, listOf(TaskSection("c1", "To do"), TaskSection("c2", "In progress"), TaskSection("c3", "Done")))
    val site = Project("site", "Shop website", 2, listOf(TaskSection("w1", "Ideas"), TaskSection("w2", "Doing"), TaskSection("w3", "In review")))
    val holidays = Project("holidays", "Summer holidays", 4, listOf(TaskSection("f1", "To do")))
    return TasksFile(
        projects = listOf(home, site, holidays),
        tasks = listOf(
            Task("t1", "Send the signed contract", due = "2026-11-11", projectId = "home", sectionId = "c2", priority = "high", createdOn = "2026-11-02"),
            Task(
                "t2", "Choose the living room paint", due = "2026-11-13", projectId = "home", sectionId = "c1", createdOn = "2026-11-05",
                notes = "Warm white on the walls, a lighter ceiling.",
                subtasks = listOf(Subtask("a", "Ask for samples", true), Subtask("b", "Try them by the window"), Subtask("c", "Buy rollers and tape")),
            ),
            Task("t3", "Pay the electricity bill", due = "2026-11-13", repeat = "monthly", createdOn = "2026-10-13"),
            Task("t4", "Review the home page copy", due = "2026-11-14", projectId = "site", sectionId = "w2", priority = "medium", createdOn = "2026-11-10"),
            Task("t5", "Book the gas inspection", due = "2026-11-17", projectId = "home", sectionId = "c1", createdOn = "2026-11-10"),
            Task("t6", "Photos of the new products", due = "2026-11-19", projectId = "site", sectionId = "w1", createdOn = "2026-11-10"),
            Task("t7", "Buy plane tickets", due = "2026-12-05", projectId = "holidays", sectionId = "f1", priority = "low", createdOn = "2026-11-10"),
            Task("t8", "Call the plumber", projectId = "home", sectionId = "c1", createdOn = "2026-11-12"),
            Task("t9", "Read the book Marta lent me", createdOn = "2026-11-12"),
            Task("t10", "Measure the kitchen", done = true, completedOn = "2026-11-12", projectId = "home", sectionId = "c3", createdOn = "2026-11-01"),
            Task("t11", "Register the domain", done = true, completedOn = "2026-11-09", projectId = "site", sectionId = "w3", createdOn = "2026-11-01"),
        ),
    )
}

internal fun sampleUi(file: TasksFile = sampleTasks()) = TasksUi(projects = file.projects, tasks = file.tasks)

/** Screenshots of Tasks. Images land in modules/tasks/build/outputs/roborazzi. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
class TasksShots {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun empty() = shot("tasks-empty", TasksUi())

    @Test
    fun mine() = shot("tasks-mine", sampleUi())

    @Test
    fun mineWithDone() = shot("tasks-mine-done", sampleUi().copy(showDone = true, collapsed = setOf("mine-WEEK")))

    @Test
    fun projectsTab() = shot("tasks-projects", sampleUi().copy(tab = 1))

    @Test
    fun projectsEmpty() = shot("tasks-projects-empty", TasksUi(tab = 1))

    @Test
    fun projectList() = shot("tasks-project-list", sampleUi().copy(stack = listOf(TasksPage.OpenProject("home")), showDone = true))

    @Test
    fun projectBoard() = shot("tasks-project-board", sampleUi().copy(stack = listOf(TasksPage.OpenProject("home")), projectView = 1))

    @Test
    fun taskDetail() = shot("tasks-detail", sampleUi().copy(stack = listOf(TasksPage.OpenTask("t2"))))

    @Test
    fun taskDetailDone() = shot("tasks-detail-done", sampleUi().copy(stack = listOf(TasksPage.OpenTask("t10"))))

    @Test
    fun quickAdd() = shot("tasks-new", sampleUi().copy(quickAdd = QuickAdd(name = "Buy paint", due = "2026-11-14", projectId = "home", sectionId = "c1")))

    @Test
    fun quickAddEmpty() = shot("tasks-new-empty", sampleUi().copy(quickAdd = QuickAdd()))

    /** The day read from the name's last words, and a description that came with something shared. */
    @Test
    fun quickAddSaid() = shot("tasks-new-said", sampleUi().copy(quickAdd = sharedTask("Buy paint tomorrow\nWarm white, 5 litres\nhttps://paint.test/warm-white")))

    /** Nothing set but its name. */
    @Test
    fun taskDetailBare() = shot("tasks-detail-bare", sampleUi().copy(stack = listOf(TasksPage.OpenTask("t9"))))

    /** Everything set. */
    @Test
    fun taskDetailFull() {
        val file = sampleTasks().let { file -> TaskEdits.update(file, "t2") { it.copy(repeat = "weekly", priority = "high") } }
        shot("tasks-detail-full", sampleUi(file).copy(stack = listOf(TasksPage.OpenTask("t2"))))
    }

    @Test
    fun search() = shot("tasks-search", sampleUi().copy(stack = listOf(TasksPage.Search), query = "a"))

    /** Its settings page, with its Sync group. */
    @Test
    fun settings() {
        rule.setContent {
            HealthSyncTheme { Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) { TasksModule.Settings() } }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "tasks-settings.png"))
    }

    private fun shot(name: String, state: TasksUi) {
        rule.setContent { Screen(state) }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "$name.png"))
    }

    @Composable
    private fun Screen(state: TasksUi) {
        HealthSyncTheme {
            TasksScreen(state = state, on = object : TasksActions {}, onBack = {}, onClose = {}, today = TASKS_TODAY)
        }
    }

    companion object {
        private val dir = File("build/outputs/roborazzi")

        @JvmStatic
        @BeforeClass
        fun prepare() {
            dir.mkdirs()
        }
    }
}

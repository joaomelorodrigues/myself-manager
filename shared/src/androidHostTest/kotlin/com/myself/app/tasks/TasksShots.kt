package com.myself.app.tasks

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.ui.theme.HealthSyncTheme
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
    val home = Project("casa", "Casa nova", 0, listOf(TaskSection("c1", "Por fazer"), TaskSection("c2", "Em curso"), TaskSection("c3", "Feito")))
    val site = Project("site", "Site da loja", 2, listOf(TaskSection("w1", "Ideias"), TaskSection("w2", "A fazer"), TaskSection("w3", "Em revisão")))
    val holidays = Project("ferias", "Férias de verão", 4, listOf(TaskSection("f1", "Por fazer")))
    return TasksFile(
        projects = listOf(home, site, holidays),
        tasks = listOf(
            Task("t1", "Enviar o contrato assinado", due = "2026-11-11", projectId = "casa", sectionId = "c2", priority = "high", createdOn = "2026-11-02"),
            Task(
                "t2", "Escolher a tinta da sala", due = "2026-11-13", projectId = "casa", sectionId = "c1", createdOn = "2026-11-05",
                notes = "Branco quente nas paredes, teto mais claro.",
                subtasks = listOf(Subtask("a", "Pedir amostras", true), Subtask("b", "Testar junto à janela"), Subtask("c", "Comprar rolos e fita")),
            ),
            Task("t3", "Pagar a conta da luz", due = "2026-11-13", repeat = "monthly", createdOn = "2026-10-13"),
            Task("t4", "Rever os textos da página inicial", due = "2026-11-14", projectId = "site", sectionId = "w2", priority = "medium", createdOn = "2026-11-10"),
            Task("t5", "Marcar a vistoria do gás", due = "2026-11-17", projectId = "casa", sectionId = "c1", createdOn = "2026-11-10"),
            Task("t6", "Fotografias dos produtos novos", due = "2026-11-19", projectId = "site", sectionId = "w1", createdOn = "2026-11-10"),
            Task("t7", "Comprar bilhetes de avião", due = "2026-12-05", projectId = "ferias", sectionId = "f1", priority = "low", createdOn = "2026-11-10"),
            Task("t8", "Ligar ao canalizador", projectId = "casa", sectionId = "c1", createdOn = "2026-11-12"),
            Task("t9", "Ler o livro que a Marta emprestou", createdOn = "2026-11-12"),
            Task("t10", "Medir a cozinha", done = true, completedOn = "2026-11-12", projectId = "casa", sectionId = "c3", createdOn = "2026-11-01"),
            Task("t11", "Registar o domínio", done = true, completedOn = "2026-11-09", projectId = "site", sectionId = "w3", createdOn = "2026-11-01"),
        ),
    )
}

internal fun sampleUi(file: TasksFile = sampleTasks()) = TasksUi(projects = file.projects, tasks = file.tasks)

/** Screenshots of Tasks. Images land in shared/build/outputs/roborazzi. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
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
    fun projectList() = shot("tasks-project-list", sampleUi().copy(stack = listOf(TasksPage.OpenProject("casa")), showDone = true))

    @Test
    fun projectBoard() = shot("tasks-project-board", sampleUi().copy(stack = listOf(TasksPage.OpenProject("casa")), projectView = 1))

    @Test
    fun taskDetail() = shot("tasks-detail", sampleUi().copy(stack = listOf(TasksPage.OpenTask("t2"))))

    @Test
    fun taskDetailDone() = shot("tasks-detail-done", sampleUi().copy(stack = listOf(TasksPage.OpenTask("t10"))))

    @Test
    fun quickAdd() = shot("tasks-new", sampleUi().copy(quickAdd = QuickAdd(name = "Comprar tinta", due = "2026-11-14", projectId = "casa", sectionId = "c1")))

    @Test
    fun quickAddEmpty() = shot("tasks-new-empty", sampleUi().copy(quickAdd = QuickAdd()))

    @Test
    fun search() = shot("tasks-search", sampleUi().copy(stack = listOf(TasksPage.Search), query = "a"))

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

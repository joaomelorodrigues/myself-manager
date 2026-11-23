package com.myself.app.tarefas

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

/** A Friday: "today" for every Tarefas screenshot and flow test. */
internal val TAREFAS_TODAY: LocalDate = LocalDate(2026, 11, 13)

/** Two projects and a dozen tasks: late, for today, for the week, later, with no day, and completed. */
internal fun sampleTarefas(): TarefasFile {
    val casa = Project("casa", "Casa nova", 0, listOf(TaskSection("c1", "Por fazer"), TaskSection("c2", "Em curso"), TaskSection("c3", "Feito")))
    val site = Project("site", "Site da loja", 2, listOf(TaskSection("w1", "Ideias"), TaskSection("w2", "A fazer"), TaskSection("w3", "Em revisão")))
    val ferias = Project("ferias", "Férias de verão", 4, listOf(TaskSection("f1", "Por fazer")))
    return TarefasFile(
        projects = listOf(casa, site, ferias),
        tasks = listOf(
            Task("t1", "Enviar o contrato assinado", due = "2026-11-11", projectId = "casa", sectionId = "c2", priority = "alta", createdOn = "2026-11-02"),
            Task(
                "t2", "Escolher a tinta da sala", due = "2026-11-13", projectId = "casa", sectionId = "c1", createdOn = "2026-11-05",
                notes = "Branco quente nas paredes, teto mais claro.",
                subtasks = listOf(Subtask("a", "Pedir amostras", true), Subtask("b", "Testar junto à janela"), Subtask("c", "Comprar rolos e fita")),
            ),
            Task("t3", "Pagar a conta da luz", due = "2026-11-13", repeat = "mes", createdOn = "2026-10-13"),
            Task("t4", "Rever os textos da página inicial", due = "2026-11-14", projectId = "site", sectionId = "w2", priority = "media", createdOn = "2026-11-10"),
            Task("t5", "Marcar a vistoria do gás", due = "2026-11-17", projectId = "casa", sectionId = "c1", createdOn = "2026-11-10"),
            Task("t6", "Fotografias dos produtos novos", due = "2026-11-19", projectId = "site", sectionId = "w1", createdOn = "2026-11-10"),
            Task("t7", "Comprar bilhetes de avião", due = "2026-12-05", projectId = "ferias", sectionId = "f1", priority = "baixa", createdOn = "2026-11-10"),
            Task("t8", "Ligar ao canalizador", projectId = "casa", sectionId = "c1", createdOn = "2026-11-12"),
            Task("t9", "Ler o livro que a Marta emprestou", createdOn = "2026-11-12"),
            Task("t10", "Medir a cozinha", done = true, completedOn = "2026-11-12", projectId = "casa", sectionId = "c3", createdOn = "2026-11-01"),
            Task("t11", "Registar o domínio", done = true, completedOn = "2026-11-09", projectId = "site", sectionId = "w3", createdOn = "2026-11-01"),
        ),
    )
}

internal fun sampleUi(file: TarefasFile = sampleTarefas()) = TarefasUi(projects = file.projects, tasks = file.tasks)

/** Screenshots of Tarefas. Images land in shared/build/outputs/roborazzi. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class TarefasShots {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun vazio() = shot("tarefas-vazio", TarefasUi())

    @Test
    fun minhas() = shot("tarefas-minhas", sampleUi())

    @Test
    fun minhasComConcluidas() = shot("tarefas-minhas-concluidas", sampleUi().copy(showDone = true, collapsed = setOf("minhas-SEMANA")))

    @Test
    fun projetos() = shot("tarefas-projetos", sampleUi().copy(tab = 1))

    @Test
    fun projetosVazio() = shot("tarefas-projetos-vazio", TarefasUi(tab = 1))

    @Test
    fun projetoLista() = shot("tarefas-projeto-lista", sampleUi().copy(stack = listOf(TarefasPage.Projeto("casa")), showDone = true))

    @Test
    fun projetoQuadro() = shot("tarefas-projeto-quadro", sampleUi().copy(stack = listOf(TarefasPage.Projeto("casa")), projectView = 1))

    @Test
    fun ficha() = shot("tarefas-ficha", sampleUi().copy(stack = listOf(TarefasPage.Tarefa("t2"))))

    @Test
    fun fichaConcluida() = shot("tarefas-ficha-concluida", sampleUi().copy(stack = listOf(TarefasPage.Tarefa("t10"))))

    @Test
    fun nova() = shot("tarefas-nova", sampleUi().copy(quickAdd = QuickAdd(name = "Comprar tinta", due = "2026-11-14", projectId = "casa", sectionId = "c1")))

    @Test
    fun novaVazia() = shot("tarefas-nova-vazia", sampleUi().copy(quickAdd = QuickAdd()))

    @Test
    fun procurar() = shot("tarefas-procurar", sampleUi().copy(stack = listOf(TarefasPage.Procurar), query = "a"))

    private fun shot(name: String, state: TarefasUi) {
        rule.setContent { Screen(state) }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "$name.png"))
    }

    @Composable
    private fun Screen(state: TarefasUi) {
        HealthSyncTheme {
            TarefasScreen(state = state, on = object : TarefasActions {}, onBack = {}, onClose = {}, today = TAREFAS_TODAY)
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

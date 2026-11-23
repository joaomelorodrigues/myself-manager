package com.myself.app.tarefas

import com.myself.app.platform.exists
import com.myself.app.platform.readText
import com.myself.app.settings.BackupFile
import com.myself.app.settings.encodeBackup
import com.myself.app.settings.importSummary
import com.myself.app.settings.parseBackup
import com.myself.app.testing.restoreFileSystem
import com.myself.app.testing.useFakeFileSystem
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TarefasTest {
    @AfterTest
    fun tearDown() = restoreFileSystem()

    /** A Friday. */
    private val today = LocalDate(2026, 11, 13)

    private fun task(id: String, due: String? = null, done: Boolean = false, project: String? = null, section: String? = null) =
        Task(id = id, name = "Tarefa $id", due = due, done = done, projectId = project, sectionId = section, completedOn = if (done) "2026-11-12" else null)

    private val project = Project("p1", "Casa", 2, listOf(TaskSection("s1", "Por fazer"), TaskSection("s2", "Em curso"), TaskSection("s3", "Feito")))

    private var ids = 0
    private fun nextId(): String = "novo-${++ids}"

    // ---------------------------------------------------------------- Due days

    @Test
    fun dueDaysReadTheWayTheyAreSaid() {
        assertEquals("Hoje", dueLabel(today, today))
        assertEquals("Amanhã", dueLabel(LocalDate(2026, 11, 14), today))
        assertEquals("Ontem", dueLabel(LocalDate(2026, 11, 12), today))
        assertEquals("Segunda", dueLabel(LocalDate(2026, 11, 16), today))
        assertEquals("Quinta", dueLabel(LocalDate(2026, 11, 19), today))
        assertEquals("20 nov", dueLabel(LocalDate(2026, 11, 20), today))
        assertEquals("2 nov", dueLabel(LocalDate(2026, 11, 2), today))
        assertEquals("5 jan 2027", dueLabel(LocalDate(2027, 1, 5), today))
    }

    @Test
    fun lateIsCoralTodayAndTomorrowAreGreen() {
        assertEquals(DueTone.LATE, dueTone(LocalDate(2026, 11, 12), today))
        assertEquals(DueTone.SOON, dueTone(today, today))
        assertEquals(DueTone.SOON, dueTone(LocalDate(2026, 11, 14), today))
        assertEquals(DueTone.LATER, dueTone(LocalDate(2026, 11, 15), today))
    }

    @Test
    fun theNextOccurrenceIsOnePeriodOnAndNeverInThePast() {
        val due = LocalDate(2026, 11, 13)
        assertEquals(LocalDate(2026, 11, 14), nextDue(due, "dia", today))
        assertEquals(LocalDate(2026, 11, 20), nextDue(due, "semana", today))
        assertEquals(LocalDate(2026, 12, 13), nextDue(due, "mes", today))
        assertEquals(LocalDate(2027, 11, 13), nextDue(due, "ano", today))
        // Completed early: still one period after its own day.
        assertEquals(LocalDate(2026, 11, 27), nextDue(LocalDate(2026, 11, 20), "semana", today))
        // Completed late: the first one after today, on the same weekday or day of the month.
        assertEquals(LocalDate(2026, 11, 14), nextDue(LocalDate(2026, 11, 2), "dia", today))
        assertEquals(LocalDate(2026, 11, 16), nextDue(LocalDate(2026, 10, 26), "semana", today))
        assertEquals(LocalDate(2026, 12, 1), nextDue(LocalDate(2026, 9, 1), "mes", today))
        assertEquals(LocalDate(2026, 2, 28), nextDue(LocalDate(2026, 1, 31), "mes", LocalDate(2026, 1, 31)))
        assertNull(nextDue(due, "nunca", today))
    }

    // ---------------------------------------------------------------- As minhas tarefas

    @Test
    fun myTasksAreGroupedByWhenTheyAreDue() {
        val tasks = listOf(
            task("sem"),
            task("depois", due = "2026-12-24"),
            task("semana2", due = "2026-11-20"),
            task("hoje", due = "2026-11-13"),
            task("semana1", due = "2026-11-14"),
            task("atrasada", due = "2026-11-10"),
            task("feita", due = "2026-11-13", done = true),
        )
        val groups = myTasks(tasks, today)
        assertEquals(listOf(Bucket.HOJE, Bucket.SEMANA, Bucket.DEPOIS, Bucket.SEM_DATA), groups.map { it.bucket })
        // Late tasks stay under "Fazer hoje", before today's.
        assertEquals(listOf("atrasada", "hoje"), groups[0].tasks.map { it.id })
        assertEquals(listOf("semana1", "semana2"), groups[1].tasks.map { it.id })
        assertEquals(listOf("depois"), groups[2].tasks.map { it.id })
        assertEquals(listOf("sem"), groups[3].tasks.map { it.id })
    }

    @Test
    fun emptyGroupsAreLeftOutAndCompletedOnesShowOnRequest() {
        val tasks = listOf(task("a"), task("b", done = true), task("c", due = "2026-11-13", done = true).copy(completedOn = "2026-11-13"))
        assertEquals(listOf(Bucket.SEM_DATA), myTasks(tasks, today).map { it.bucket })
        val withDone = myTasks(tasks, today, showDone = true)
        assertEquals(listOf(Bucket.SEM_DATA, Bucket.FEITAS), withDone.map { it.bucket })
        // The latest completed first.
        assertEquals(listOf("c", "b"), withDone.last().tasks.map { it.id })
    }

    @Test
    fun aTaskJustTickedStaysWhereItWasForAMoment() {
        val tasks = listOf(task("a", due = "2026-11-13"), task("b", due = "2026-11-13", done = true))
        assertEquals(listOf("a"), myTasks(tasks, today).single().tasks.map { it.id })
        assertEquals(listOf("a", "b"), myTasks(tasks, today, keep = setOf("b")).single().tasks.map { it.id })
        // And it isn't shown twice when the completed ones are on too.
        assertEquals(listOf(Bucket.HOJE), myTasks(tasks, today, showDone = true, keep = setOf("b")).map { it.bucket })
    }

    @Test
    fun theHomeCardListsWhatIsDueTodayOrLateOldestFirst() {
        val tasks = listOf(
            task("amanha", due = "2026-11-14"),
            task("hoje", due = "2026-11-13"),
            task("atrasada", due = "2026-11-01"),
            task("feita", due = "2026-11-13", done = true),
            task("sem"),
        )
        val due = tarefasParaHoje(tasks, today)
        assertEquals(listOf("atrasada", "hoje"), due.map { it.id })
        assertEquals(listOf(true, false), due.map { it.late })
    }

    // ---------------------------------------------------------------- Completing

    @Test
    fun completingAndReopeningATask() {
        val file = TarefasFile(tasks = listOf(task("a"), task("b")))
        val done = TaskEdits.toggle(file, "a", today, ::nextId)
        assertTrue(done.tasks.first().done)
        assertEquals("2026-11-13", done.tasks.first().completedOn)
        assertEquals(2, done.tasks.size)
        assertEquals(file, TaskEdits.toggle(done, "a", today, ::nextId))
        assertSame(file, TaskEdits.toggle(file, "nenhuma", today, ::nextId))
    }

    @Test
    fun aRepeatingTaskLeavesItsNextOccurrenceRightAfterIt() {
        val weekly = task("lixo", due = "2026-11-13").copy(
            repeat = "semana",
            notes = "Vidro e papel",
            priority = "media",
            subtasks = listOf(Subtask("s1", "Vidro", done = true), Subtask("s2", "Papel")),
        )
        val file = TarefasFile(tasks = listOf(weekly, task("outra")))
        val after = TaskEdits.toggle(file, "lixo", today, ::nextId)
        assertEquals(listOf("lixo", "novo-1", "outra"), after.tasks.map { it.id })
        val (done, next) = after.tasks
        assertTrue(done.done)
        assertEquals("novo-1", done.nextId)
        assertFalse(next.done)
        assertEquals("2026-11-20", next.due)
        assertEquals("semana", next.repeat)
        assertEquals("Vidro e papel", next.notes)
        assertEquals("media", next.priority)
        assertEquals(listOf(false, false), next.subtasks.map { it.done })
        assertNull(next.completedOn)
        // Ticked by mistake: reopening takes the next one back.
        assertEquals(file, TaskEdits.toggle(after, "lixo", today, ::nextId))
    }

    @Test
    fun reopeningKeepsANextOccurrenceThatWasAlreadyWorkedOn() {
        val daily = task("agua", due = "2026-11-13").copy(repeat = "dia", subtasks = listOf(Subtask("s1", "Manhã")))
        val once = TaskEdits.toggle(TarefasFile(tasks = listOf(daily)), "agua", today, ::nextId)
        val worked = TaskEdits.updateSubtask(once, "novo-1", "s1") { it.copy(done = true) }
        val reopened = TaskEdits.toggle(worked, "agua", today, ::nextId)
        assertEquals(listOf("agua", "novo-1"), reopened.tasks.map { it.id })
        assertFalse(reopened.tasks.first().done)
        assertNull(reopened.tasks.first().nextId)
    }

    @Test
    fun aRepeatWithoutADueDayJustCompletes() {
        val file = TarefasFile(tasks = listOf(task("a").copy(repeat = "dia")))
        val after = TaskEdits.toggle(file, "a", today, ::nextId)
        assertEquals(1, after.tasks.size)
        assertNull(after.tasks.single().nextId)
    }

    // ---------------------------------------------------------------- Projects and sections

    @Test
    fun aNewProjectStartsWithThreeSectionsForABoard() {
        val file = TaskEdits.addProject(TarefasFile(), "  Casa  ", 3, ::nextId)
        val made = file.projects.single()
        assertEquals("Casa", made.name)
        assertEquals(3, made.color)
        assertEquals(DEFAULT_SECTIONS, made.sections.map { it.name })
        assertEquals(4, (made.sections.map { it.id } + made.id).toSet().size)
        assertSame(file, TaskEdits.addProject(file, "   ", 0, ::nextId))
    }

    @Test
    fun aProjectShowsItsTasksUnderTheirSections() {
        val tasks = listOf(
            task("a", project = "p1", section = "s1"),
            task("b", project = "p1", section = "s2"),
            task("c", project = "p1", section = "s1"),
            task("d", project = "p1", section = "s1", done = true),
            // A section that is gone: the task falls to the first one.
            task("e", project = "p1", section = "apagada"),
            task("f", project = "outro", section = "s1"),
            task("g"),
        )
        val open = projectSections(tasks, project)
        assertEquals(listOf("Por fazer", "Em curso", "Feito"), open.map { it.section.name })
        assertEquals(listOf("a", "c", "e"), open[0].tasks.map { it.id })
        assertEquals(listOf("b"), open[1].tasks.map { it.id })
        assertTrue(open[2].tasks.isEmpty())
        // Completed ones go after the open ones.
        assertEquals(listOf("a", "c", "e", "d"), projectSections(tasks, project, showDone = true)[0].tasks.map { it.id })
        // One just ticked keeps its place.
        assertEquals(listOf("a", "c", "d", "e"), projectSections(tasks, project, keep = setOf("d"))[0].tasks.map { it.id })
        assertEquals(4, openCount(tasks, "p1"))
        assertEquals(1, doneCount(tasks, "p1"))
        assertEquals("4 por fazer · 1 concluída", projectSummary(tasks, "p1"))
        assertEquals("Sem tarefas", projectSummary(tasks, "vazio"))
        assertEquals("Tudo feito · 1 concluída", projectSummary(listOf(task("x", project = "p1", done = true)), "p1"))
    }

    @Test
    fun aTaskGoesIntoAProjectsFirstSectionAndBackOut() {
        val file = TarefasFile(projects = listOf(project), tasks = listOf(task("a")))
        val inside = TaskEdits.setProject(file, "a", "p1")
        assertEquals("p1", inside.tasks.single().projectId)
        assertEquals("s1", inside.tasks.single().sectionId)
        // The same project again changes nothing (the section it was moved to is kept).
        val moved = TaskEdits.setSection(inside, "a", "s2")
        assertEquals(moved, TaskEdits.setProject(moved, "a", "p1"))
        val out = TaskEdits.setProject(moved, "a", null)
        assertNull(out.tasks.single().projectId)
        assertNull(out.tasks.single().sectionId)
        // A project that doesn't exist is no project.
        assertNull(TaskEdits.setProject(inside, "a", "nenhum").tasks.single().projectId)
    }

    @Test
    fun movingATaskToAnotherSectionPutsItAtTheEndOfIt() {
        val file = TarefasFile(
            projects = listOf(project),
            tasks = listOf(task("a", project = "p1", section = "s1"), task("b", project = "p1", section = "s2"), task("c", project = "p1", section = "s2")),
        )
        val moved = TaskEdits.setSection(file, "a", "s2")
        assertEquals(listOf("b", "c", "a"), projectSections(moved.tasks, project)[1].tasks.map { it.id })
        assertSame(file, TaskEdits.setSection(file, "a", "s1"))
        assertSame(file, TaskEdits.setSection(file, "a", "de-outro-projeto"))
    }

    @Test
    fun aTaskMovesUpAndDownWithinItsSectionOnly() {
        val file = TarefasFile(
            projects = listOf(project),
            tasks = listOf(
                task("a", project = "p1", section = "s1"),
                task("x", project = "p1", section = "s2"),
                task("b", project = "p1", section = "s1"),
                task("feita", project = "p1", section = "s1", done = true),
                task("c", project = "p1", section = "s1"),
            ),
        )
        fun first(f: TarefasFile) = projectSections(f.tasks, project)[0].tasks.map { it.id }
        assertEquals(listOf("a", "b", "c"), first(file))
        val down = TaskEdits.move(file, "a", 1)
        assertEquals(listOf("b", "a", "c"), first(down))
        assertEquals(listOf("b", "c", "a"), first(TaskEdits.move(down, "a", 1)))
        assertEquals(listOf("a", "c", "b"), first(TaskEdits.move(file, "c", -1)))
        // The other section's task did not move.
        assertEquals(listOf("x"), projectSections(down.tasks, project)[1].tasks.map { it.id })
        assertFalse(TaskEdits.canMove(file, "a", -1))
        assertTrue(TaskEdits.canMove(file, "a", 1))
        assertFalse(TaskEdits.canMove(file, "c", 1))
        assertFalse(TaskEdits.canMove(file, "x", 1))
    }

    @Test
    fun sectionsCanBeAddedRenamedMovedAndDeleted() {
        val file = TarefasFile(
            projects = listOf(project),
            tasks = listOf(task("a", project = "p1", section = "s1"), task("b", project = "p1", section = "s2"), task("c", project = "p1", section = "s2", done = true)),
        )
        val added = TaskEdits.addSection(file, "p1", TaskSection("s4", " Mais tarde "))
        assertEquals(listOf("Por fazer", "Em curso", "Feito", "Mais tarde"), added.projects.single().sections.map { it.name })
        assertSame(file, TaskEdits.addSection(file, "p1", TaskSection("s5", " ")))
        assertEquals("A fazer", TaskEdits.renameSection(file, "p1", "s1", "A fazer").projects.single().sections.first().name)
        assertEquals(listOf("s2", "s1", "s3"), TaskEdits.moveSection(file, "p1", "s1", 1).projects.single().sections.map { it.id })
        assertEquals(file, TaskEdits.moveSection(file, "p1", "s1", -1))
        assertEquals(file, TaskEdits.moveSection(file, "p1", "s3", 1))

        // Deleting a section passes its tasks, completed ones too, to the first one left.
        val without = TaskEdits.deleteSection(file, "p1", "s2")
        assertEquals(listOf("s1", "s3"), without.projects.single().sections.map { it.id })
        assertEquals(listOf("s1", "s1", "s1"), without.tasks.map { it.sectionId })
        // Deleting the first one passes them to the next.
        assertEquals(listOf("s2", "s2", "s2"), TaskEdits.deleteSection(file, "p1", "s1").tasks.map { it.sectionId })
        // The last section stays.
        val single = TarefasFile(projects = listOf(project.copy(sections = project.sections.take(1))))
        assertSame(single, TaskEdits.deleteSection(single, "p1", "s1"))
    }

    @Test
    fun deletingAProjectTakesItsTasksAndLeavesTheOthers() {
        val file = TarefasFile(
            projects = listOf(project, Project("p2", "Trabalho")),
            tasks = listOf(task("a", project = "p1", section = "s1"), task("b", project = "p2"), task("c")),
        )
        val after = TaskEdits.deleteProject(file, "p1")
        assertEquals(listOf("p2"), after.projects.map { it.id })
        assertEquals(listOf("b", "c"), after.tasks.map { it.id })
    }

    @Test
    fun subtasksAreAddedTickedRenamedAndRemoved() {
        var file = TarefasFile(tasks = listOf(task("a")))
        file = TaskEdits.addSubtask(file, "a", Subtask("s1", "  Comprar tinta "))
        file = TaskEdits.addSubtask(file, "a", Subtask("s2", "Pintar"))
        assertSame(file, TaskEdits.addSubtask(file, "a", Subtask("s3", "  ")))
        assertEquals(listOf("Comprar tinta", "Pintar"), file.tasks.single().subtasks.map { it.name })
        file = TaskEdits.updateSubtask(file, "a", "s1") { it.copy(done = true) }
        file = TaskEdits.updateSubtask(file, "a", "s2") { it.copy(name = "Pintar a sala") }
        assertEquals(listOf(Subtask("s1", "Comprar tinta", true), Subtask("s2", "Pintar a sala")), file.tasks.single().subtasks)
        assertEquals(listOf("s2"), TaskEdits.deleteSubtask(file, "a", "s1").tasks.single().subtasks.map { it.id })
    }

    // ---------------------------------------------------------------- Search

    @Test
    fun theSearchLooksAtNamesDescriptionsAndSubtasksWithoutAccents() {
        val tasks = listOf(
            Task("1", "Marcar reunião com o João"),
            Task("2", "Pagar a luz", notes = "Referência na fatura de novembro", done = true),
            Task("3", "Mudança", subtasks = listOf(Subtask("s", "Caixas de cartão"))),
            Task("4", "Reunião de condomínio", done = true),
        )
        assertEquals(listOf("1", "4"), searchTasks(tasks, "reuniao").map { it.id })
        assertEquals(listOf("1"), searchTasks(tasks, "JOAO reuniao").map { it.id })
        assertEquals(listOf("2"), searchTasks(tasks, "fatura").map { it.id })
        assertEquals(listOf("3"), searchTasks(tasks, "cartao").map { it.id })
        assertTrue(searchTasks(tasks, "   ").isEmpty())
        assertTrue(searchTasks(tasks, "nada disto").isEmpty())
    }

    // ---------------------------------------------------------------- File and backup

    @Test
    fun theFileRoundTrips() {
        val root = useFakeFileSystem()
        val store = TarefasStore(root)
        assertEquals(TarefasFile(), store.read())
        val data = TarefasFile(
            projects = listOf(project),
            tasks = listOf(
                Task(
                    id = "t1", name = "Pintar a sala", notes = "Branco", due = "2026-11-20", repeat = "ano", priority = "alta",
                    projectId = "p1", sectionId = "s2", subtasks = listOf(Subtask("s", "Tinta", true)), createdOn = "2026-11-13",
                ),
                task("t2", done = true),
            ),
        )
        store.write(data)
        assertEquals(data, TarefasStore(root).read())
        assertTrue((root / "tarefas" / "tarefas.json").readText().contains("\"name\":\"Pintar a sala\""))
        assertFalse((root / "tarefas" / "tarefas.json.tmp").exists())
    }

    @Test
    fun tasksGoIntoTheBackupAndAnOldBackupLeavesThemAlone() {
        val data = TarefasFile(projects = listOf(project), tasks = listOf(task("a", project = "p1", section = "s1"), task("b")))
        val parsed = parseBackup(encodeBackup(BackupFile(tarefas = data)))
        assertEquals(data, parsed.tarefas)
        assertTrue(importSummary(parsed, needsPassword = false).contains("2 tarefas"))
        assertTrue(importSummary(BackupFile(tarefas = TarefasFile(tasks = listOf(task("a")))), needsPassword = false).contains("1 tarefa."))
        // A file from before Tarefas: nothing to restore, and nothing said about tasks.
        val old = parseBackup("""{"version": 2, "treinos": [], "rede": []}""")
        assertNull(old.tarefas)
        assertFalse(importSummary(old, needsPassword = false).contains("tarefa"))
        // A file with nothing but tasks is a backup too.
        assertEquals(1, parseBackup("""{"version": 2, "tarefas": {"tasks": [{"id": "x", "name": "Uma"}]}}""").tarefas?.tasks?.size)
    }
}

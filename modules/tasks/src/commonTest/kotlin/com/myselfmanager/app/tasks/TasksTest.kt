package com.myselfmanager.app.tasks

import com.myselfmanager.app.modules.Modules
import com.myselfmanager.app.platform.exists
import com.myselfmanager.app.platform.readText
import com.myselfmanager.app.settings.BackupFile
import com.myselfmanager.app.settings.BackupPart
import com.myselfmanager.app.settings.encodeBackup
import com.myselfmanager.app.settings.importSummary
import com.myselfmanager.app.settings.parseBackup
import com.myselfmanager.app.testing.FakeModule
import com.myselfmanager.app.testing.restoreFileSystem
import com.myselfmanager.app.testing.standInBackup
import com.myselfmanager.app.testing.useFakeFileSystem
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class TasksTest {
    // The app installs its modules as it starts; a test without the app installs Tasks here, and a
    // stand-in for Workout, whose part ("workouts") an older backup below holds.
    init {
        Modules.install(listOf(TasksModule, FakeModule("workout", standInBackup("workouts"))))
    }

    @AfterTest
    fun tearDown() = restoreFileSystem()

    /** A Friday. */
    private val today = LocalDate(2026, 11, 13)

    private fun task(id: String, due: String? = null, done: Boolean = false, project: String? = null, section: String? = null) =
        Task(id = id, name = "Task $id", due = due, done = done, projectId = project, sectionId = section, completedOn = if (done) "2026-11-12" else null)

    private val project = Project("p1", "Home", 2, listOf(TaskSection("s1", "To do"), TaskSection("s2", "In progress"), TaskSection("s3", "Done")))

    private var ids = 0
    private fun nextId(): String = "new-${++ids}"

    // ---------------------------------------------------------------- Due days

    @Test
    fun dueDaysReadTheWayTheyAreSaid() {
        assertEquals("Today", dueLabel(today, today))
        assertEquals("Tomorrow", dueLabel(LocalDate(2026, 11, 14), today))
        assertEquals("Yesterday", dueLabel(LocalDate(2026, 11, 12), today))
        assertEquals("Monday", dueLabel(LocalDate(2026, 11, 16), today))
        assertEquals("Thursday", dueLabel(LocalDate(2026, 11, 19), today))
        assertEquals("20 Nov", dueLabel(LocalDate(2026, 11, 20), today))
        assertEquals("2 Nov", dueLabel(LocalDate(2026, 11, 2), today))
        assertEquals("5 Jan 2027", dueLabel(LocalDate(2027, 1, 5), today))
    }

    @Test
    fun lateIsRedTodayAndTomorrowAreGreen() {
        assertEquals(DueTone.LATE, dueTone(LocalDate(2026, 11, 12), today))
        assertEquals(DueTone.SOON, dueTone(today, today))
        assertEquals(DueTone.SOON, dueTone(LocalDate(2026, 11, 14), today))
        assertEquals(DueTone.LATER, dueTone(LocalDate(2026, 11, 15), today))
    }

    @Test
    fun theNextOccurrenceIsOnePeriodOnAndNeverInThePast() {
        val due = LocalDate(2026, 11, 13)
        assertEquals(LocalDate(2026, 11, 14), nextDue(due, "daily", today))
        assertEquals(LocalDate(2026, 11, 20), nextDue(due, "weekly", today))
        assertEquals(LocalDate(2026, 12, 13), nextDue(due, "monthly", today))
        assertEquals(LocalDate(2027, 11, 13), nextDue(due, "yearly", today))
        // Completed early: still one period after its own day.
        assertEquals(LocalDate(2026, 11, 27), nextDue(LocalDate(2026, 11, 20), "weekly", today))
        // Completed late: the first one after today, on the same weekday or day of the month.
        assertEquals(LocalDate(2026, 11, 14), nextDue(LocalDate(2026, 11, 2), "daily", today))
        assertEquals(LocalDate(2026, 11, 16), nextDue(LocalDate(2026, 10, 26), "weekly", today))
        assertEquals(LocalDate(2026, 12, 1), nextDue(LocalDate(2026, 9, 1), "monthly", today))
        assertEquals(LocalDate(2026, 2, 28), nextDue(LocalDate(2026, 1, 31), "monthly", LocalDate(2026, 1, 31)))
        assertNull(nextDue(due, "never", today))
    }

    // ---------------------------------------------------------------- My tasks

    @Test
    fun myTasksAreGroupedByWhenTheyAreDue() {
        val tasks = listOf(
            task("undated"),
            task("later", due = "2026-12-24"),
            task("week2", due = "2026-11-20"),
            task("today", due = "2026-11-13"),
            task("week1", due = "2026-11-14"),
            task("late", due = "2026-11-10"),
            task("done", due = "2026-11-13", done = true),
        )
        val groups = myTasks(tasks, today)
        assertEquals(listOf(Bucket.TODAY, Bucket.WEEK, Bucket.LATER, Bucket.NO_DATE), groups.map { it.bucket })
        // Late tasks stay under "Do today", before today's.
        assertEquals(listOf("late", "today"), groups[0].tasks.map { it.id })
        assertEquals(listOf("week1", "week2"), groups[1].tasks.map { it.id })
        assertEquals(listOf("later"), groups[2].tasks.map { it.id })
        assertEquals(listOf("undated"), groups[3].tasks.map { it.id })
    }

    @Test
    fun emptyGroupsAreLeftOutAndCompletedOnesShowOnRequest() {
        val tasks = listOf(task("a"), task("b", done = true), task("c", due = "2026-11-13", done = true).copy(completedOn = "2026-11-13"))
        assertEquals(listOf(Bucket.NO_DATE), myTasks(tasks, today).map { it.bucket })
        val withDone = myTasks(tasks, today, showDone = true)
        assertEquals(listOf(Bucket.NO_DATE, Bucket.DONE), withDone.map { it.bucket })
        // The latest completed first.
        assertEquals(listOf("c", "b"), withDone.last().tasks.map { it.id })
    }

    @Test
    fun aTaskJustTickedStaysWhereItWasForAMoment() {
        val tasks = listOf(task("a", due = "2026-11-13"), task("b", due = "2026-11-13", done = true))
        assertEquals(listOf("a"), myTasks(tasks, today).single().tasks.map { it.id })
        assertEquals(listOf("a", "b"), myTasks(tasks, today, keep = setOf("b")).single().tasks.map { it.id })
        // And it isn't shown twice when the completed ones are on too.
        assertEquals(listOf(Bucket.TODAY), myTasks(tasks, today, showDone = true, keep = setOf("b")).map { it.bucket })
    }

    @Test
    fun theHomeCardListsWhatIsDueTodayOrLateOldestFirst() {
        val tasks = listOf(
            task("tomorrow", due = "2026-11-14"),
            task("today", due = "2026-11-13"),
            task("late", due = "2026-11-01"),
            task("done", due = "2026-11-13", done = true),
            task("undated"),
        )
        val due = tasksForToday(tasks, today)
        assertEquals(listOf("late", "today"), due.map { it.id })
        assertEquals(listOf(true, false), due.map { it.late })
    }

    // ---------------------------------------------------------------- Completing

    @Test
    fun completingAndReopeningATask() {
        val file = TasksFile(tasks = listOf(task("a"), task("b")))
        val done = TaskEdits.toggle(file, "a", today, ::nextId)
        assertTrue(done.tasks.first().done)
        assertEquals("2026-11-13", done.tasks.first().completedOn)
        assertEquals(2, done.tasks.size)
        assertEquals(file, TaskEdits.toggle(done, "a", today, ::nextId))
        assertSame(file, TaskEdits.toggle(file, "missing", today, ::nextId))
    }

    @Test
    fun aRepeatingTaskLeavesItsNextOccurrenceRightAfterIt() {
        val weekly = task("bins", due = "2026-11-13").copy(
            repeat = "weekly",
            notes = "Glass and paper",
            priority = "medium",
            subtasks = listOf(Subtask("s1", "Glass", done = true), Subtask("s2", "Paper")),
        )
        val file = TasksFile(tasks = listOf(weekly, task("other")))
        val after = TaskEdits.toggle(file, "bins", today, ::nextId)
        assertEquals(listOf("bins", "new-1", "other"), after.tasks.map { it.id })
        val (done, next) = after.tasks
        assertTrue(done.done)
        assertEquals("new-1", done.nextId)
        assertFalse(next.done)
        assertEquals("2026-11-20", next.due)
        assertEquals("weekly", next.repeat)
        assertEquals("Glass and paper", next.notes)
        assertEquals("medium", next.priority)
        assertEquals(listOf(false, false), next.subtasks.map { it.done })
        assertNull(next.completedOn)
        // Ticked by mistake: reopening takes the next one back.
        assertEquals(file, TaskEdits.toggle(after, "bins", today, ::nextId))
    }

    @Test
    fun reopeningKeepsANextOccurrenceThatWasAlreadyWorkedOn() {
        val daily = task("water", due = "2026-11-13").copy(repeat = "daily", subtasks = listOf(Subtask("s1", "Morning")))
        val once = TaskEdits.toggle(TasksFile(tasks = listOf(daily)), "water", today, ::nextId)
        val worked = TaskEdits.updateSubtask(once, "new-1", "s1") { it.copy(done = true) }
        val reopened = TaskEdits.toggle(worked, "water", today, ::nextId)
        assertEquals(listOf("water", "new-1"), reopened.tasks.map { it.id })
        assertFalse(reopened.tasks.first().done)
        assertNull(reopened.tasks.first().nextId)
    }

    @Test
    fun aRepeatWithoutADueDayJustCompletes() {
        val file = TasksFile(tasks = listOf(task("a").copy(repeat = "daily")))
        val after = TaskEdits.toggle(file, "a", today, ::nextId)
        assertEquals(1, after.tasks.size)
        assertNull(after.tasks.single().nextId)
    }

    // ---------------------------------------------------------------- Projects and sections

    @Test
    fun aNewProjectStartsWithThreeSectionsForABoard() {
        val file = TaskEdits.addProject(TasksFile(), "  Home  ", 3, ::nextId)
        val made = file.projects.single()
        assertEquals("Home", made.name)
        assertEquals(listOf("To do", "In progress", "Done"), DEFAULT_SECTIONS)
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
            task("e", project = "p1", section = "deleted"),
            task("f", project = "other", section = "s1"),
            task("g"),
        )
        val open = projectSections(tasks, project)
        assertEquals(listOf("To do", "In progress", "Done"), open.map { it.section.name })
        assertEquals(listOf("a", "c", "e"), open[0].tasks.map { it.id })
        assertEquals(listOf("b"), open[1].tasks.map { it.id })
        assertTrue(open[2].tasks.isEmpty())
        // Completed ones go after the open ones.
        assertEquals(listOf("a", "c", "e", "d"), projectSections(tasks, project, showDone = true)[0].tasks.map { it.id })
        // One just ticked keeps its place.
        assertEquals(listOf("a", "c", "d", "e"), projectSections(tasks, project, keep = setOf("d"))[0].tasks.map { it.id })
        assertEquals(4, openCount(tasks, "p1"))
        assertEquals(1, doneCount(tasks, "p1"))
        assertEquals("4 to do · 1 completed", projectSummary(tasks, "p1"))
        assertEquals("No tasks", projectSummary(tasks, "empty"))
        assertEquals("All done · 1 completed", projectSummary(listOf(task("x", project = "p1", done = true)), "p1"))
    }

    @Test
    fun aTaskGoesIntoAProjectsFirstSectionAndBackOut() {
        val file = TasksFile(projects = listOf(project), tasks = listOf(task("a")))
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
        assertNull(TaskEdits.setProject(inside, "a", "missing").tasks.single().projectId)
    }

    @Test
    fun movingATaskToAnotherSectionPutsItAtTheEndOfIt() {
        val file = TasksFile(
            projects = listOf(project),
            tasks = listOf(task("a", project = "p1", section = "s1"), task("b", project = "p1", section = "s2"), task("c", project = "p1", section = "s2")),
        )
        val moved = TaskEdits.setSection(file, "a", "s2")
        assertEquals(listOf("b", "c", "a"), projectSections(moved.tasks, project)[1].tasks.map { it.id })
        assertSame(file, TaskEdits.setSection(file, "a", "s1"))
        assertSame(file, TaskEdits.setSection(file, "a", "of-another-project"))
    }

    @Test
    fun aDraggedTaskTakesAnothersPlaceWithinItsSectionOnly() {
        val file = TasksFile(
            projects = listOf(project),
            tasks = listOf(
                task("a", project = "p1", section = "s1"),
                task("x", project = "p1", section = "s2"),
                task("b", project = "p1", section = "s1"),
                task("done", project = "p1", section = "s1", done = true),
                task("c", project = "p1", section = "s1"),
            ),
        )
        fun first(f: TasksFile) = projectSections(f.tasks, project)[0].tasks.map { it.id }
        assertEquals(listOf("a", "b", "c"), first(file))
        // Down onto the next: they swap.
        val down = TaskEdits.moveTo(file, "a", "b")
        assertEquals(listOf("b", "a", "c"), first(down))
        // Down past two: it lands after the last, the others step up.
        assertEquals(listOf("b", "c", "a"), first(TaskEdits.moveTo(file, "a", "c")))
        // Up past two: it lands before the first.
        val up = TaskEdits.moveTo(file, "c", "a")
        assertEquals(listOf("c", "a", "b"), first(up))
        // The other section's task and the completed one kept their places among their own.
        assertEquals(listOf("x"), projectSections(up.tasks, project)[1].tasks.map { it.id })
        assertEquals(listOf("c", "a", "b", "done"), projectSections(up.tasks, project, showDone = true)[0].tasks.map { it.id })
        // Not onto another section, itself, or a task that is not there.
        assertSame(file, TaskEdits.moveTo(file, "a", "x"))
        assertSame(file, TaskEdits.moveTo(file, "a", "a"))
        assertSame(file, TaskEdits.moveTo(file, "a", "gone"))
    }

    @Test
    fun sectionsCanBeAddedRenamedMovedAndDeleted() {
        val file = TasksFile(
            projects = listOf(project),
            tasks = listOf(task("a", project = "p1", section = "s1"), task("b", project = "p1", section = "s2"), task("c", project = "p1", section = "s2", done = true)),
        )
        val added = TaskEdits.addSection(file, "p1", TaskSection("s4", " Later "))
        assertEquals(listOf("To do", "In progress", "Done", "Later"), added.projects.single().sections.map { it.name })
        assertSame(file, TaskEdits.addSection(file, "p1", TaskSection("s5", " ")))
        assertEquals("Next", TaskEdits.renameSection(file, "p1", "s1", "Next").projects.single().sections.first().name)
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
        val single = TasksFile(projects = listOf(project.copy(sections = project.sections.take(1))))
        assertSame(single, TaskEdits.deleteSection(single, "p1", "s1"))
    }

    @Test
    fun deletingAProjectTakesItsTasksAndLeavesTheOthers() {
        val file = TasksFile(
            projects = listOf(project, Project("p2", "Work")),
            tasks = listOf(task("a", project = "p1", section = "s1"), task("b", project = "p2"), task("c")),
        )
        val after = TaskEdits.deleteProject(file, "p1")
        assertEquals(listOf("p2"), after.projects.map { it.id })
        assertEquals(listOf("b", "c"), after.tasks.map { it.id })
    }

    @Test
    fun subtasksAreAddedTickedRenamedAndRemoved() {
        var file = TasksFile(tasks = listOf(task("a")))
        file = TaskEdits.addSubtask(file, "a", Subtask("s1", "  Buy paint "))
        file = TaskEdits.addSubtask(file, "a", Subtask("s2", "Paint"))
        assertSame(file, TaskEdits.addSubtask(file, "a", Subtask("s3", "  ")))
        assertEquals(listOf("Buy paint", "Paint"), file.tasks.single().subtasks.map { it.name })
        file = TaskEdits.updateSubtask(file, "a", "s1") { it.copy(done = true) }
        file = TaskEdits.updateSubtask(file, "a", "s2") { it.copy(name = "Paint the living room") }
        assertEquals(listOf(Subtask("s1", "Buy paint", true), Subtask("s2", "Paint the living room")), file.tasks.single().subtasks)
        assertEquals(listOf("s2"), TaskEdits.deleteSubtask(file, "a", "s1").tasks.single().subtasks.map { it.id })
    }

    // ---------------------------------------------------------------- Search

    @Test
    fun theSearchLooksAtNamesDescriptionsAndSubtasksWithoutAccents() {
        val tasks = listOf(
            Task("1", "Book a café meeting with João"),
            Task("2", "Pay the electricity", notes = "Reference on the November bill", done = true),
            Task("3", "Moving house", subtasks = listOf(Subtask("s", "Cardboard boxes for the piano"))),
            Task("4", "Café meeting with the residents", done = true),
        )
        assertEquals(listOf("1", "4"), searchTasks(tasks, "cafe meeting").map { it.id })
        assertEquals(listOf("1"), searchTasks(tasks, "JOAO cafe").map { it.id })
        assertEquals(listOf("2"), searchTasks(tasks, "bill").map { it.id })
        assertEquals(listOf("3"), searchTasks(tasks, "piano").map { it.id })
        assertTrue(searchTasks(tasks, "   ").isEmpty())
        assertTrue(searchTasks(tasks, "none of this").isEmpty())
    }

    // ---------------------------------------------------------------- File and backup

    @Test
    fun theFileRoundTrips() {
        val root = useFakeFileSystem()
        val store = TasksStore(root)
        assertEquals(TasksFile(), store.read())
        val data = TasksFile(
            projects = listOf(project),
            tasks = listOf(
                Task(
                    id = "t1", name = "Paint the living room", notes = "White", due = "2026-11-20", repeat = "yearly", priority = "high",
                    projectId = "p1", sectionId = "s2", subtasks = listOf(Subtask("s", "Paint", true)), createdOn = "2026-11-13",
                ),
                task("t2", done = true),
            ),
        )
        store.write(data)
        // Read back with each task's place in its section, which an older file has none of.
        assertEquals(data.ranked(), TasksStore(root).read())
        assertEquals(listOf(1.0, 1.0), TasksStore(root).read().tasks.map { it.pos })
        assertTrue((root / "tasks" / "tasks.json").readText().contains("\"name\":\"Paint the living room\""))
        assertFalse((root / "tasks" / "tasks.json.tmp").exists())
    }

    @Test
    fun tasksGoIntoTheBackupAndAnOldBackupLeavesThemAlone() {
        val data = TasksFile(projects = listOf(project), tasks = listOf(task("a", project = "p1", section = "s1"), task("b")))
        val parsed = parseBackup(encodeBackup(BackupFile(parts = listOf(BackupPart(TasksBackup, data)))))
        assertEquals(data, parsed.valueOf(TasksBackup))
        assertTrue(importSummary(parsed).contains("2 tasks"))
        assertTrue(importSummary(BackupFile(parts = listOf(BackupPart(TasksBackup, TasksFile(tasks = listOf(task("a"))))))).contains("1 task."))
        // A file from before Tasks: nothing to restore, and nothing said about tasks.
        val old = parseBackup("""{"version": 2, "workouts": [], "network": []}""")
        assertNull(old.valueOf(TasksBackup))
        assertFalse(importSummary(old).contains("task"))
        // A file with nothing but tasks is a backup too.
        assertEquals(1, parseBackup("""{"version": 2, "tarefas": {"tasks": [{"id": "x", "name": "One"}]}}""").valueOf(TasksBackup)?.tasks?.size)
    }
}

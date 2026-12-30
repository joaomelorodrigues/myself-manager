package com.myselfmanager.app.tasks

import android.os.Looper
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.modules.moduleProblems
import com.myselfmanager.app.platform.MemoryPrefs
import com.myselfmanager.app.platform.deleteRecursively
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.plusDays
import com.myselfmanager.app.server.ServerAccounts
import com.myselfmanager.app.server.ServerSettings
import com.myselfmanager.app.server.ServerWiring
import com.myselfmanager.app.server.SignInProvider
import com.myselfmanager.app.server.Tokens
import com.myselfmanager.app.server.serverSettings
import com.myselfmanager.app.sharelink.AuthConfig
import com.myselfmanager.app.sharelink.EntryChange
import com.myselfmanager.app.testing.FAKE_SERVER_URL
import com.myselfmanager.app.testing.FakeServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * Tasks on the Myself Manager Server, end to end through the page's model: the phone's tasks go up,
 * another phone's change comes down to the open page, a drag sends one change, and what is being
 * typed survives a sync that changed something else.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class)
class TasksServerTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val server = FakeServer()
    private val accounts = ServerAccounts(MemoryPrefs(), object : SignInProvider {
        override suspend fun signIn(config: AuthConfig, create: Boolean) = Tokens("alex", "refresh", null, 300)
        override suspend fun refresh(config: AuthConfig, refreshToken: String) = Tokens("alex", "refresh", null, 300)
        override suspend fun signOut(config: AuthConfig, refreshToken: String) {}
    }, http = { _ -> server.http() })

    /** The page's model, cleared after the test: one left running would answer the next test's syncs too. */
    private val models = ViewModelStore()

    private fun model(): TasksViewModel = ViewModelProvider(models, object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = TasksViewModel(app) as T
    })[TasksViewModel::class.java]

    private fun sync() = runBlocking { TasksServer.syncNow(app) }

    private fun store() = TasksStore(app.filesPath)

    private fun own() = server.personal("alex", TasksModule.id)

    /** A task as another phone sends it. */
    private fun entry(task: Task) = EntryChange(ENTRY_TASK, task.id, TasksFile(tasks = listOf(task)).entries().values.single())

    private val home = Project("home", "Home", sections = listOf(TaskSection("todo", "To do")))

    private fun task(id: String, pos: Double? = null) = Task(id, id.replaceFirstChar { it.uppercase() }, projectId = "home", sectionId = "todo", pos = pos)

    @Before
    fun setUp() {
        (app.filesPath / "tasks").deleteRecursively()
        (app.filesPath / "server").deleteRecursively()
        server.user("alex", "Alex")
        ServerWiring.http = { _ -> server.http() }
        ServerWiring.accounts = { accounts }
        ServerWiring.syncAfterSaves = false
        app.serverSettings().save(TasksModule.id, ServerSettings(FAKE_SERVER_URL))
        runBlocking { accounts.signIn(FAKE_SERVER_URL) }
        store().write(TasksFile(listOf(home), listOf(task("paint"), task("shelves"), task("lamp"))))
    }

    @After
    fun tearDown() {
        models.clear()
        ServerWiring.reset()
        app.serverSettings().save(TasksModule.id, ServerSettings())
        app.moduleProblems().clear(TasksModule.id)
    }

    @Test
    fun thePhonesTasksGoUpAndAnotherPhonesChangeComesDownToThePage() {
        val model = model()
        assertEquals("Tasks: 4 changes sent.", sync()?.message)
        assertEquals(setOf("project/home", "task/paint", "task/shelves", "task/lamp"), server.content(own()).keys)

        // Another phone completes the lamp.
        server.put(own(), "alex", entry(task("lamp", pos = 3.0).copy(done = true, completedOn = "2026-12-14")))
        assertEquals("Tasks: 1 taken from the server.", sync()?.message)
        waitUntil { model.ui.value.tasks.first { it.id == "lamp" }.done }
        assertNull(sync())
    }

    @Test
    fun aDragSendsOneChange() {
        val model = model()
        sync()
        model.moveTo("lamp", "paint")
        assertEquals(listOf("lamp", "paint", "shelves"), store().read().tasks.map { it.id })
        assertEquals("Tasks: 1 change sent.", sync()?.message)
        assertEquals("0.0", server.content(own()).getValue("task/lamp").jsonObject["pos"].toString())
    }

    @Test
    fun whatIsBeingTypedSurvivesASyncThatChangedSomethingElse() {
        val model = model()
        sync()
        // Typing a name (saved when the typing pauses) while another phone renames another task.
        model.rename("paint", "Paint the hall")
        server.put(own(), "alex", entry(task("shelves", pos = 2.0).copy(name = "Shelves for books")))
        sync()
        waitUntil { model.ui.value.tasks.first { it.id == "shelves" }.name == "Shelves for books" }
        assertEquals("Paint the hall", model.ui.value.tasks.first { it.id == "paint" }.name)

        // The typing pauses: both are in the file, and the name goes up.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        waitUntil { store().read().tasks.first { it.id == "paint" }.name == "Paint the hall" }
        assertEquals("Shelves for books", store().read().tasks.first { it.id == "shelves" }.name)
        assertEquals("Tasks: 1 change sent.", sync()?.message)
    }

    @Test
    fun aDaySaidInTheNameIsTheDueDayUnlessTheWordsAreKept() {
        val model = model()
        val tomorrow = LisbonTime.today().plusDays(1)
        model.openTask("lamp")
        model.receiveShared("Buy paint tomorrow\nWarm white\nhttps://paint.test/1")
        assertEquals(emptyList<TasksPage>(), model.ui.value.stack)
        model.confirmAdd()
        val bought = store().read().tasks.last()
        assertEquals(listOf("Buy paint", tomorrow.toString(), "Warm white\nhttps://paint.test/1"), listOf(bought.name, bought.due, bought.notes))

        model.startAdd()
        model.editAdd(QuickAdd(name = "Watch the film Tomorrow", keptWords = "Tomorrow"))
        model.confirmAdd()
        val kept = store().read().tasks.last()
        assertEquals("Watch the film Tomorrow", kept.name)
        assertNull(kept.due)
    }

    /** Lets the model's coroutines run on the main looper until [done], or fails after ~4 s. */
    private fun waitUntil(done: () -> Boolean) {
        repeat(400) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(10)
        }
        fail("the model never caught up")
    }
}

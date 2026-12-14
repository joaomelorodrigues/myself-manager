package com.myself.app.lists

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.myself.app.migration.NasToServer
import com.myself.app.modules.nasProblems
import com.myself.app.platform.MemoryPrefs
import com.myself.app.platform.deleteRecursively
import com.myself.app.platform.filesPath
import com.myself.app.server.EntryKey
import com.myself.app.server.ServerAccounts
import com.myself.app.server.ServerSettings
import com.myself.app.server.ServerWiring
import com.myself.app.server.SignInProvider
import com.myself.app.server.Tokens
import com.myself.app.server.serverSettings
import com.myself.app.sharelink.AuthConfig
import com.myself.app.sharelink.EntryChange
import com.myself.app.sharelink.Role
import com.myself.app.testing.FAKE_SERVER_URL
import com.myself.app.testing.FakeServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Lists on the Myself Server, end to end through the page's model: the person's own lists in
 * their space, a list shared with someone (their changes come down to the open page), one shared
 * with the person to view only, and the ways out.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myself.app.TestApp::class)
class ListsServerTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val server = FakeServer()
    private val accounts = ServerAccounts(MemoryPrefs(), object : SignInProvider {
        override suspend fun signIn(config: AuthConfig, trustSelfSigned: Boolean) = Tokens("alex", "refresh", null, 300)
        override suspend fun refresh(config: AuthConfig, refreshToken: String, trustSelfSigned: Boolean) = Tokens("alex", "refresh", null, 300)
        override suspend fun signOut(config: AuthConfig, refreshToken: String, trustSelfSigned: Boolean) {}
    }, http = { _, _ -> server.http() })
    private var ids = 0

    private fun sync() = runBlocking { ListsServer.syncNow(app) }

    private fun store() = ListsStore(app.filesPath)

    /** An item as another phone (or Sam) sends it. */
    private fun entry(item: Item): EntryChange {
        val data = ListsFile(listOf(UserList(item.listId, "")), listOf(item)).entriesOf(null).getValue(EntryKey(ENTRY_ITEM, item.id))
        return EntryChange(ENTRY_ITEM, item.id, data)
    }

    /** The page's model, cleared after the test: one left running would answer the next test's syncs too. */
    private val models = ViewModelStore()

    private fun model(): ListsViewModel = models.listsModel { ListsViewModel(app, today = { "2026-12-14" }, newId = { "n${++ids}" }) }

    @Before
    fun setUp() {
        (app.filesPath / "lists").deleteRecursively()
        (app.filesPath / "server").deleteRecursively()
        server.user("alex", "Alex")
        server.user("sam", "Sam")
        ServerWiring.http = { _, _ -> server.http() }
        ServerWiring.accounts = { accounts }
        ServerWiring.syncAfterSaves = false
        NasToServer.skip(app, ListsModule.id)
        app.serverSettings().save(ListsModule.id, ServerSettings(FAKE_SERVER_URL))
        runBlocking { accounts.signIn(FAKE_SERVER_URL, false) }
        store().write(ListsFile(lists = listOf(UserList("shopping", "Shopping")), items = listOf(Item("milk", "shopping", "Milk"))))
    }

    @After
    fun tearDown() {
        models.clear()
        ServerWiring.reset()
        app.serverSettings().save(ListsModule.id, ServerSettings())
        app.nasProblems().clear(ListsModule.id)
        ListsSharing.joined.value = null
        ListsSharing.notice.value = null
    }

    @Test
    fun theOwnListsGoUpAndAnotherPhonesChangeComesDownToTheOpenPage() {
        val model = model()
        model.open("shopping")

        assertEquals("Lists: 2 changes sent.", sync()?.message)
        val own = server.personal("alex", ListsModule.id)
        assertEquals(setOf("list/shopping", "item/milk"), server.content(own).keys)
        assertEquals(JsonPrimitive(1.0), server.content(own).getValue("item/milk").jsonObject["pos"])

        // Another phone adds coffee after the milk.
        server.put(own, "alex", entry(Item("coffee", "shopping", "Coffee beans", pos = 2.0)))
        assertEquals("Lists: 1 taken from the server.", sync()?.message)
        waitUntil { model.ui.value.items.size == 2 }
        assertEquals(listOf("Milk", "Coffee beans"), model.ui.value.items.map { it.title })
        assertEquals(listOf(ListsPage.OpenList("shopping")), model.ui.value.stack)

        // Nothing new on either side: nothing to say.
        assertNull(sync())

        // The page's next change goes up, and only it.
        model.addText("Eggs")
        assertEquals("Lists: 1 change sent.", sync()?.message)
        assertEquals(3.0, server.content(own).getValue("item/n1").jsonObject["pos"].toString().toDouble(), 0.0)
    }

    @Test
    fun aListSharedWithSamGoesToItsOwnSpaceAndSamsChangesComeBack() {
        val model = model()
        model.open("shopping")
        model.share("shopping")
        waitUntil { model.ui.value.page == ListsPage.Share("shopping") }
        val list = store().read().lists.single()
        assertEquals(Role.OWNER, list.role)
        val shared = server.spaces.getValue(list.spaceId!!)
        assertEquals("Shopping", shared.title)

        sync()
        // Out of the person's own space, into the list's.
        assertTrue(server.content(server.personal("alex", ListsModule.id)).isEmpty())
        assertEquals(setOf("list/shopping", "item/milk"), server.content(shared).keys)

        // Sam joins, and adds bread.
        shared.members["sam"] = Role.EDITOR
        server.put(shared, "sam", entry(Item("bread", "shopping", "Bread", pos = 2.0)))
        sync()
        waitUntil { model.ui.value.items.any { it.title == "Bread" } }

        // Renamed here: the space's title follows, for the invites.
        model.editList("shopping", "Groceries", 0)
        sync()
        assertEquals("Groceries", shared.title)

        // A shared list isn't deleted from its menu: it opens who it's shared with.
        model.back()
        model.deleteList("shopping")
        assertEquals(ListsPage.Share("shopping"), model.ui.value.page)
        assertEquals(1, store().read().lists.size)
    }

    @Test
    fun aListSharedToViewOnlyCantBeChangedAndGoesWhenThePersonIsRemoved() {
        val films = server.space("sam", title = "Films", members = listOf("alex" to Role.VIEWER))
        val list = UserList("films", "Films", kind = ListKind.FILMS.key)
        val data = ListsFile(listOf(list), listOf(Item("dune", "films", "Dune", status = STATE_WANTED, pos = 1.0))).entriesOf(null)
        server.put(films, "sam", *data.map { (key, value) -> EntryChange(key.collection, key.id, value) }.toTypedArray())
        val model = model()

        sync()
        waitUntil { model.ui.value.lists.size == 2 }
        val kept = model.ui.value.lists.first { it.id == "films" }
        assertEquals(films.id, kept.spaceId)
        assertFalse(kept.canEdit)

        model.status("dune", STATE_DONE)
        assertEquals("You can only view this list.", model.ui.value.note)
        assertEquals(STATE_WANTED, store().read().items.first { it.id == "dune" }.status)

        // Made an editor: it can be changed now.
        films.members["alex"] = Role.EDITOR
        sync()
        waitUntil { model.ui.value.lists.first { it.id == "films" }.canEdit }

        // Removed: it goes from the phone, and the page says why.
        films.members.remove("alex")
        sync()
        waitUntil { model.ui.value.lists.none { it.id == "films" } && model.ui.value.note == "“Films” is no longer shared with you." }
        assertTrue(store().read().items.none { it.listId == "films" })
    }

    @Test
    fun leavingWithACopyKeepsItAsThePersonsOwnAndStoppingSharingKeepsTheOwners() {
        val films = server.space("sam", title = "Films", members = listOf("alex" to Role.EDITOR))
        server.put(films, "sam", entry(Item("dune", "films", "Dune", pos = 1.0)))
        server.put(films, "sam", EntryChange(ENTRY_LIST, "films", ListsFile(listOf(UserList("films", "Films"))).entriesOf(null).values.single()))
        val model = model()
        sync()
        waitUntil { model.ui.value.lists.size == 2 }

        // Left (as the share page does), keeping a copy.
        films.members.remove("alex")
        model.leftShare("films", stopped = false, keepCopy = true)
        assertEquals("You left “Films”. Your copy stays here.", model.ui.value.note)
        sync()
        val own = server.personal("alex", ListsModule.id)
        val copy = store().read().lists.single { it.name == "Films" }
        assertNull(copy.spaceId)
        assertTrue("list/${copy.id}" in server.content(own))
        assertEquals("Films", server.content(films).getValue("list/films").jsonObject["name"]?.toString()?.trim('"'))

        // Alex's own list, shared then no longer: it stays, as theirs, from any phone.
        model.share("shopping")
        waitUntil { store().read().lists.first { it.id == "shopping" }.shared }
        sync()
        val shopping = store().read().lists.first { it.id == "shopping" }.spaceId!!
        server.spaces.remove(shopping)
        sync()
        waitUntil { model.ui.value.lists.first { it.id == "shopping" }.spaceId == null }
        assertTrue("list/shopping" in server.content(own))
    }

    @Test
    fun aJoinedListOpensOnceItsFirstSyncBringsIt() {
        val trip = server.space("sam", title = "Trip", members = listOf("alex" to Role.EDITOR))
        server.put(trip, "sam", EntryChange(ENTRY_LIST, "trip", ListsFile(listOf(UserList("trip", "Trip"))).entriesOf(null).values.single()))
        val model = model()
        ListsSharing.open(trip.id)
        sync()
        waitUntil { model.ui.value.page == ListsPage.OpenList("trip") }
        assertNull(ListsSharing.joined.value)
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

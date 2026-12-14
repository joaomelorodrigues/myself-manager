package com.myself.app.meals

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.myself.app.migration.NasToServer
import com.myself.app.modules.nasProblems
import com.myself.app.platform.MemoryPrefs
import com.myself.app.platform.deleteRecursively
import com.myself.app.platform.filesPath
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
import com.myself.app.testing.FakeServer.FakeSpace
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
 * Meal Planner on the Myself Server, end to end through the page's model: the person's own in
 * their space, made a household's and shared with Sam, a household joined (and left), one only to
 * view, and one household at a time.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myself.app.TestApp::class)
class MealsServerTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val server = FakeServer()
    private val accounts = ServerAccounts(MemoryPrefs(), object : SignInProvider {
        override suspend fun signIn(config: AuthConfig, trustSelfSigned: Boolean) = Tokens("alex", "refresh", null, 300)
        override suspend fun refresh(config: AuthConfig, refreshToken: String, trustSelfSigned: Boolean) = Tokens("alex", "refresh", null, 300)
        override suspend fun signOut(config: AuthConfig, refreshToken: String, trustSelfSigned: Boolean) {}
    }, http = { _, _ -> server.http() })
    private var ids = 0

    private val curry = Recipe("curry", "Chicken Curry", sourceUrl = "https://kitchen.test/curry")
    private val lasagne = Recipe("lasagne", "Lasagne")

    private fun sync() = runBlocking { MealsServer.syncNow(app) }

    private fun store() = MealsStore(app.filesPath)

    /** What another phone (or Sam) sends. */
    private fun entries(file: MealsFile): Array<EntryChange> =
        file.entries().map { (key, value) -> EntryChange(key.collection, key.id, value) }.toTypedArray()

    /** Sam's household, [title], with Alex in it as [role] and [file] in it. */
    private fun samsHousehold(title: String, role: Role, file: MealsFile): FakeSpace {
        val space = server.space("sam", module = MealsModule.id, kind = KIND_HOUSEHOLD, title = title, members = listOf("alex" to role))
        server.put(space, "sam", *entries(file))
        return space
    }

    /** The page's model, cleared after the test: one left running would answer the next test's syncs too. */
    private val models = ViewModelStore()

    private fun model(): MealsViewModel = models.mealsModel { MealsViewModel(app, today = { LocalDate(2026, 12, 14) }, newId = { "n${++ids}" }) }

    @Before
    fun setUp() {
        (app.filesPath / "meals").deleteRecursively()
        (app.filesPath / "server").deleteRecursively()
        server.user("alex", "Alex")
        server.user("sam", "Sam")
        ServerWiring.http = { _, _ -> server.http() }
        ServerWiring.accounts = { accounts }
        ServerWiring.syncAfterSaves = false
        NasToServer.skip(app, MealsModule.id)
        app.serverSettings().save(MealsModule.id, ServerSettings(FAKE_SERVER_URL))
        runBlocking { accounts.signIn(FAKE_SERVER_URL, false) }
        store().own.write(MealsFile(recipes = listOf(curry), groceries = listOf(GroceryItem("milk", "Milk")), aisles = mapOf("oat milk" to Aisle.DAIRY.key)))
    }

    @After
    fun tearDown() {
        models.clear()
        ServerWiring.reset()
        app.serverSettings().save(MealsModule.id, ServerSettings())
        app.nasProblems().clear(MealsModule.id)
        MealsHouseholds.joined.value = null
        MealsHouseholds.notice.value = null
    }

    @Test
    fun theOwnGoesUpThenSharedItIsTheHouseholdsAndSamsTicksComeBack() {
        val model = model()
        assertEquals("Meal Planner: 3 changes sent.", sync()?.message)
        val own = server.personal("alex", MealsModule.id)
        assertEquals(setOf("recipe/curry", "grocery/milk", "aisle/oat milk"), server.content(own).keys)

        model.shareHousehold("Home")
        waitUntil { model.ui.value.page == MealsPage.Household }
        val household = store().household()!!
        assertEquals(Household(household.spaceId, "Home", Role.OWNER), household)
        assertEquals(household, model.ui.value.household)
        val home = server.spaces.getValue(household.spaceId)
        assertEquals(KIND_HOUSEHOLD, home.kind)

        sync()
        // What Alex had is the household's now; their own stays in their space, set aside.
        assertEquals(setOf("recipe/curry", "grocery/milk", "aisle/oat milk"), server.content(home).keys)
        assertEquals(3, server.content(own).size)

        // Sam joins and ticks the milk.
        home.members["sam"] = Role.EDITOR
        server.put(home, "sam", *entries(MealsFile(groceries = listOf(GroceryItem("milk", "Milk", done = true)))))
        sync()
        waitUntil { model.ui.value.file.groceries.single().done }

        // Alex's next grocery goes to the household, not their own.
        model.addGrocery("Eggs")
        assertEquals(2, store().read().groceries.size)
        assertEquals(1, store().own.read().groceries.size)
        sync()
        assertEquals(JsonPrimitive("Eggs"), server.content(home).getValue("grocery/n1").jsonObject["name"])
        assertTrue("grocery/n1" !in server.content(own))
    }

    @Test
    fun aJoinedHouseholdSetsTheOwnAsideAndLeavingWithACopyBringsItBack() {
        val home = samsHousehold("Sam's", Role.EDITOR, MealsFile(recipes = listOf(lasagne)))
        val model = model()
        MealsHouseholds.open(home.id)
        sync()
        waitUntil { model.ui.value.household?.spaceId == home.id }
        assertEquals("You're in ‘Sam's’. Meal Planner is the household's now.", model.ui.value.note)
        assertEquals(listOf("Lasagne"), model.ui.value.file.recipes.map { it.name })
        assertNull(MealsHouseholds.joined.value)
        assertEquals("Meal Planner is in ‘Sam's’. Leave it first: it is in one household at a time.", MealsHouseholds.cantJoin(app))

        // Alex's own recipes into the household.
        assertEquals(1, model.ui.value.bringable)
        model.bringRecipes()
        assertEquals("1 recipe brought in.", model.ui.value.note)
        assertEquals(0, model.ui.value.bringable)
        sync()
        assertTrue("recipe/curry" in server.content(home))

        // Left (as the share page does), keeping a copy of its recipes.
        home.members.remove("alex")
        model.leftHousehold(stopped = false, keepCopy = true)
        assertNull(model.ui.value.household)
        assertEquals("You left ‘Sam's’. Your Meal Planner is back, with its recipes.", model.ui.value.note)
        assertEquals(setOf("Chicken Curry", "Lasagne"), model.ui.value.file.recipes.map { it.name }.toSet())
        assertEquals(listOf(GroceryItem("milk", "Milk")), model.ui.value.file.groceries)
        sync()
        assertTrue("recipe/lasagne" in server.content(server.personal("alex", MealsModule.id)))
        assertNull(MealsHouseholds.cantJoin(app))
    }

    @Test
    fun aViewerChangesNothingAndRemovedGetsTheirOwnBack() {
        val home = samsHousehold("Sam's", Role.VIEWER, MealsFile(recipes = listOf(lasagne), groceries = listOf(GroceryItem("bread", "Bread"))))
        val model = model()
        sync()
        waitUntil { model.ui.value.household?.role == Role.VIEWER }
        assertEquals(0, model.ui.value.bringable)

        model.toggleGrocery("bread")
        assertEquals("You can only view this household's Meal Planner.", model.ui.value.note)
        model.clearNote()
        model.startImport()
        assertNull(model.ui.value.importing)
        assertEquals("You can only view this household's Meal Planner.", model.ui.value.note)
        assertTrue(store().read().groceries.none { it.done })

        // Cooking is anyone's: it stays on the phone.
        model.open("lasagne")
        model.tick(0)
        assertEquals(setOf(0), model.ui.value.ticked)

        // Removed: the household goes from the phone, and the page says why.
        home.members.remove("alex")
        sync()
        waitUntil { model.ui.value.household == null && model.ui.value.note == "You're no longer in ‘Sam's’. Your own Meal Planner is back." }
        assertEquals(listOf("Chicken Curry"), model.ui.value.file.recipes.map { it.name })
        assertTrue(model.ui.value.stack.isEmpty())
        assertNull(store().household())
    }

    @Test
    fun oneHouseholdAtATimeAndTheOtherIsLeftWhole() {
        val first = samsHousehold("Sam's", Role.EDITOR, MealsFile(recipes = listOf(lasagne)))
        sync()
        assertEquals(first.id, store().household()?.spaceId)

        // In another one too (joined on another phone): it is left alone, and never emptied.
        val second = server.space("jo", module = MealsModule.id, kind = KIND_HOUSEHOLD, title = "Jo's", members = listOf("alex" to Role.EDITOR))
        server.user("jo", "Jo")
        server.put(second, "jo", *entries(MealsFile(recipes = listOf(Recipe("soup", "Soup")))))
        sync()
        sync()
        assertEquals(first.id, store().household()?.spaceId)
        assertEquals(setOf("recipe/soup"), server.content(second).keys)
        assertEquals(listOf("Lasagne"), store().read().recipes.map { it.name })

        // Out of the first: the next sync takes the second, whole.
        first.members.remove("alex")
        sync()
        sync()
        assertEquals(second.id, store().household()?.spaceId)
        assertEquals(listOf("Soup"), store().read().recipes.map { it.name })
        assertEquals(setOf("recipe/soup"), server.content(second).keys)
    }

    @Test
    fun stoppingSharingLeavesTheOwnerWithWhatTheHouseholdHad() {
        val model = model()
        model.shareHousehold("Home")
        waitUntil { store().household() != null }
        sync()
        val home = server.spaces.getValue(store().household()!!.spaceId)
        home.members["sam"] = Role.EDITOR
        server.put(home, "sam", *entries(MealsFile(recipes = listOf(lasagne))))
        sync()

        // Stopped on another phone: the household goes, and what it had is the owner's own.
        server.spaces.remove(home.id)
        sync()
        waitUntil { model.ui.value.household == null }
        assertEquals(setOf("Chicken Curry", "Lasagne"), model.ui.value.file.recipes.map { it.name }.toSet())
        assertEquals(setOf("Chicken Curry", "Lasagne"), store().own.read().recipes.map { it.name }.toSet())
        assertNotNull(server.content(server.personal("alex", MealsModule.id))["recipe/lasagne"])
        assertNull(model.ui.value.note)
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

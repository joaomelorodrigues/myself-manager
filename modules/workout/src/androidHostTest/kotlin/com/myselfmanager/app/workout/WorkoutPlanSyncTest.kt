package com.myselfmanager.app.workout

import androidx.test.core.app.ApplicationProvider
import com.myselfmanager.app.modules.moduleProblems
import com.myselfmanager.app.platform.deleteRecursively
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.writeTextAtomically
import com.myselfmanager.app.sharelink.AuthConfig
import com.myselfmanager.app.platform.MemoryPrefs
import com.myselfmanager.app.server.ServerAccounts
import com.myselfmanager.app.server.ServerSettings
import com.myselfmanager.app.server.ServerWiring
import com.myselfmanager.app.server.SignInProvider
import com.myselfmanager.app.server.Tokens
import com.myselfmanager.app.server.serverSettings
import com.myselfmanager.app.sharelink.EntryChange
import com.myselfmanager.app.testing.FAKE_SERVER_URL
import com.myselfmanager.app.testing.FakeServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The plan on the server: whole the first time, then workout by workout, here, on another phone or by an assistant. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class)
class WorkoutPlanSyncTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val server = FakeServer()
    private val accounts = ServerAccounts(MemoryPrefs(), object : SignInProvider {
        override suspend fun signIn(config: AuthConfig, create: Boolean) = Tokens("alex", "refresh", null, 300)
        override suspend fun refresh(config: AuthConfig, refreshToken: String) = Tokens("alex", "refresh", null, 300)
        override suspend fun signOut(config: AuthConfig, refreshToken: String) {}
    }, http = { _ -> server.http() })

    private val own get() = server.personal("alex", WorkoutModule.id)
    private val plans get() = CustomPlanStore(app.filesPath)
    private fun sync() = runBlocking { WorkoutServer.syncNow(app) }
    private fun labels() = plans.live().single().days.map { it.label }

    /** A phone with nothing on it, signed in to the same account. */
    private fun newPhone() {
        listOf("workouts", "server").forEach { (app.filesPath / it).deleteRecursively() }
        listOf("workout-active.json", CustomPlanStore.FILE_NAME).forEach { java.io.File(app.filesDir, it).delete() }
        CustomPlanRegistry.clear()
        CustomPlanRegistry.reload(app.filesPath)
    }

    private fun trains(plan: CustomPlan) {
        plans.save(plan)
        WorkoutStore(app.filesPath).writeActive(ActivePlan(plan.id, "2026-11-23"))
    }

    /** What the server's MCP writes: no steps, no animation. */
    private fun assistantAdds(id: String, planId: String, label: String, pos: Double) = server.put(
        own, "alex",
        EntryChange(
            "workout", id,
            Json.parseToJsonElement(
                """{"id":"$id","planId":"$planId","label":"$label","pos":$pos,"items":[{"exerciseId":"0025","name":"Barbell bench press","sets":4,"reps":"8-10","rest":"90"}]}""",
            ),
        ),
    )

    @Before
    fun setUp() {
        newPhone()
        server.user("alex", "Alex")
        ServerWiring.http = { _ -> server.http() }
        ServerWiring.accounts = { accounts }
        ServerWiring.syncAfterSaves = false
        app.serverSettings().save(WorkoutModule.id, ServerSettings(FAKE_SERVER_URL))
        runBlocking { accounts.signIn(FAKE_SERVER_URL) }
    }

    @After
    fun tearDown() {
        ServerWiring.reset()
        app.serverSettings().save(WorkoutModule.id, ServerSettings())
        app.moduleProblems().clear(WorkoutModule.id)
        newPhone()
    }

    @Test
    fun aPlanMadeBeforeGoesUpWholeAndANewPhoneGetsItBackTheSame() {
        // As in a file of today: no places, an older plan beside it, and a deleted one kept for its workouts.
        val plan = CustomPlanFixtures.plan()
        val older = plan.copy(id = "my-older", days = plan.days.take(1).map { it.copy(id = "Uolder") })
        val gone = plan.copy(id = "my-gone", days = plan.days.take(1).map { it.copy(id = "Ugone") }, deleted = true)
        plans.save(older)
        plans.save(gone)
        trains(plan)
        val before = plans.all()
        sync()
        assertEquals(before, plans.all().map { plan -> plan.copy(days = plan.days.map { it.copy(pos = null) }) })
        assertEquals(
            setOf("plan/my-older", "plan/my-gone", "plan/${plan.id}", "active/plan", "workout/Uolder", "workout/Ugone") + plan.days.map { "workout/${it.id}" },
            server.content(own).keys,
        )
        assertNull(sync())

        newPhone()
        assertTrue(plans.all().isEmpty())
        sync()
        val back = plans.find(plan.id)!!
        assertEquals(plan.days, back.days.map { it.copy(pos = null) })
        assertEquals(ActivePlan(plan.id, "2026-11-23"), WorkoutStore(app.filesPath).readActive())
        assertTrue(plans.find("my-gone")!!.deleted)
        assertNull(sync())
    }

    @Test
    fun aWorkoutAnAssistantAddsComesWithWhatTheCatalogueKnows() {
        val plan = CustomPlanFixtures.plan()
        trains(plan)
        sync()
        assistantAdds("Uhome1", plan.id, "Home", 1.5)
        assertEquals("Workout: plan: 1 taken from the server.", sync()?.message)
        assertEquals(listOf("Workout A", "Home", "Workout B", "Workout C"), labels())
        val item = plans.find(plan.id)!!.days[1].items.single()
        assertEquals("8–10" to "90 s", item.reps to item.rest)
        assertEquals(4, item.sets)
        assertTrue(item.gif.isNotBlank() && item.steps.isNotEmpty())
        // The others are as they were, and nothing goes back up.
        assertEquals(plan.days, plans.find(plan.id)!!.days.filter { it.id != "Uhome1" }.map { it.copy(pos = null) })
        assertNull(sync())

        server.put(own, "alex", EntryChange("workout", "Uhome1", deleted = true))
        sync()
        assertEquals(listOf("Workout A", "Workout B", "Workout C"), labels())
    }

    @Test
    fun aWorkoutPutThereBeforeThePlanEverWentUpJoinsIt() {
        val plan = CustomPlanFixtures.plan()
        trains(plan)
        assistantAdds("Uhome1", plan.id, "Home", 100.0)
        sync()
        assertEquals(listOf("Workout A", "Workout B", "Workout C", "Home"), labels())
        assertEquals(plan.days, plans.find(plan.id)!!.days.dropLast(1).map { it.copy(pos = null) })
        assertEquals(4, server.content(own).keys.count { it.startsWith("workout/") })
        assertNull(sync())
    }

    @Test
    fun savingTheEditorKeepsAWorkoutThatCameWhileItWasOpen() {
        val plan = CustomPlanFixtures.plan()
        trains(plan)
        sync()
        val editor = PlanBuilderViewModel(app)
        editor.editPlan()
        editor.renameDay(plan.days[0].id, "Push")
        editor.removeDay(plan.days[2].id)
        assistantAdds("Uhome1", plan.id, "Home", 4.0)
        sync()
        assertTrue(editor.save())
        assertEquals(listOf("Push", "Workout B", "Home"), labels())
        assertTrue(WorkoutServer.hasChanges(app))
        assertEquals("Workout: plan: 2 changes sent.", sync()?.message)
        assertFalse(WorkoutServer.hasChanges(app))
        assertFalse("workout/${plan.days[2].id}" in server.content(own))
    }

    @Test
    fun movingAWorkoutSendsOnlyThatOne() {
        trains(CustomPlanFixtures.plan())
        sync()
        val editor = PlanBuilderViewModel(app)
        editor.editPlan()
        editor.moveDay(CustomPlanFixtures.plan().days[2].id, -2)
        assertTrue(editor.save())
        assertEquals(listOf("Workout C", "Workout A", "Workout B"), labels())
        assertEquals("Workout: plan: 1 change sent.", sync()?.message)
    }

    @Test
    fun aPhoneWithItsOwnPlanJoinsTheAccountsWithoutLosingAWorkout() {
        val first = CustomPlanFixtures.plan()
        trains(first)
        sync()
        newPhone()
        // The same workout made on both, and one only here.
        val here = first.copy(id = "my-here", days = listOf(first.days[0].copy(id = "Usame"), first.days[1].copy(id = "Uonly", label = "Only here")))
        trains(here)
        sync()
        assertEquals(first.id, WorkoutStore(app.filesPath).readActive()?.planId)
        assertEquals(listOf("Workout A", "Workout B", "Workout C", "Only here"), labels())
        assertTrue(plans.find("my-here")!!.deleted)
        assertNull(sync())
        // And it is up for the first phone too.
        newPhone()
        sync()
        assertEquals(listOf("Workout A", "Workout B", "Workout C", "Only here"), labels())
    }

    @Test
    fun aDamagedPlanFileIsMendedFromTheServerAndEmptiesNothingThere() {
        val plan = CustomPlanFixtures.plan()
        trains(plan)
        sync()
        val there = server.content(own).keys
        (app.filesPath / CustomPlanStore.FILE_NAME).writeTextAtomically("{ half a fi")
        CustomPlanRegistry.reload(app.filesPath)
        sync()
        assertEquals(there, server.content(own).keys)
        assertEquals(listOf("Workout A", "Workout B", "Workout C"), labels())
    }

    @Test
    fun whatThePhoneCantKeepIsLeftOut() {
        val plan = CustomPlanFixtures.plan()
        trains(plan)
        sync()
        assistantAdds("../../evil", plan.id, "Evil", 9.0)
        assistantAdds("Uodd", "my-unknown", "Nowhere", 9.0)
        server.put(own, "alex", EntryChange("workout", "Ubad", JsonObject(mapOf("id" to JsonPrimitive("Ubad")))))
        sync()
        assertEquals(listOf("Workout A", "Workout B", "Workout C"), labels())
        // Left alone on the server.
        assertTrue("workout/Uodd" in server.content(own))
        assertEquals("Evil", server.content(own).getValue("workout/../../evil").jsonObject["label"]?.let { (it as JsonPrimitive).content })
    }
}

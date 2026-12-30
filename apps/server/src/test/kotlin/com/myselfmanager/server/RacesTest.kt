package com.myselfmanager.server

import com.myselfmanager.app.sharelink.NewSpace
import com.myselfmanager.app.sharelink.Role
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletableFuture.supplyAsync
import java.util.concurrent.TimeUnit
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Two people at the same time, on a real PostgreSQL. */
class RacesTest {
    private val store = Store(TestServer.db)

    @BeforeTest
    fun setUp() {
        TestServer.reset()
        listOf("ana", "rui").forEach { store.upsertUser(it, it, it) }
    }

    /** Ana's list, with Rui in it as [role]. */
    private fun shared(role: Role): String {
        val id = store.createSpace("ana", NewSpace("lists", "list", "Groceries")).id
        store.acceptInvite("rui", store.createInvite("ana", id, Role.EDITOR, "http://x").code)
        store.setRole("ana", id, "rui", role)
        return id
    }

    private fun <T> CompletableFuture<T>.outcome(): Result<T> =
        runCatching { get(20, TimeUnit.SECONDS) }.recoverCatching { throw it.cause ?: it }

    @Test
    fun twoOwnersLeavingAtOnceLeaveOneBehind() = repeat(20) {
        val id = shared(Role.OWNER)
        val left = listOf("ana", "rui").map { who -> supplyAsync { store.removeMember(who, id, who) } }.map { it.outcome() }
        assertEquals(1, left.count { it.isSuccess })
        assertIs<ApiException>(left.single { it.isFailure }.exceptionOrNull())
    }

    @Test
    fun twoOwnersSteppingDownAtOnceLeaveOneBehind() = repeat(20) {
        val id = shared(Role.OWNER)
        val down = listOf("ana", "rui").map { who -> supplyAsync { store.setRole(who, id, who, Role.EDITOR) } }.map { it.outcome() }
        assertEquals(1, down.count { it.isSuccess })
        assertIs<ApiException>(down.single { it.isFailure }.exceptionOrNull())
    }

    @Test
    fun acceptingAnInviteWhileTheSpaceGoesOrTheOwnerAddsYouNeverDeadlocks() = repeat(40) {
        val id = store.createSpace("ana", NewSpace("lists", "list", "Groceries")).id
        val code = store.createInvite("ana", id, Role.EDITOR, "http://x").code
        // They share another, so that Ana may add Rui to this one.
        val shared = if (it % 2 == 0) shared(Role.EDITOR) else null
        val both = listOf(
            supplyAsync { store.acceptInvite("rui", code) },
            supplyAsync { if (shared == null) store.deleteSpace("ana", id) else store.addMember("ana", id, "rui", Role.VIEWER) },
        ).map { run -> run.outcome() }
        both.mapNotNull { run -> run.exceptionOrNull() }.forEach { e -> assertIs<ApiException>(e) }
    }

    @Test
    fun someoneNoLongerAnOwnerDoesNothingAsOne() {
        val asOwner = listOf<(String) -> Any>(
            { store.deleteSpace("rui", it) },
            { store.renameSpace("rui", it, "Mine") },
            { store.createInvite("rui", it, Role.EDITOR, "http://x") },
            { store.addMember("rui", it, "ana", Role.VIEWER) },
        )
        asOwner.forEachIndexed { index, act ->
            val id = shared(Role.OWNER)
            lateinit var acted: CompletableFuture<*>
            TestServer.db.tx {
                one("select id from spaces where id = ? for update", id) { true }
                update("update members set role = 'viewer' where space_id = ? and user_id = 'rui'", id)
                acted = supplyAsync { act(id) }
                Thread.sleep(300)
            }
            assertEquals(403, (acted.outcome().exceptionOrNull() as? ApiException)?.status?.value, "action $index")
        }
    }

    @Test
    fun someoneMadeAViewerMeanwhileDoesNotWrite() {
        val id = shared(Role.EDITOR)
        lateinit var push: CompletableFuture<*>
        // As setRole does it, held open while Rui's push comes in.
        TestServer.db.tx {
            one("select id from spaces where id = ? for update", id) { true }
            update("update members set role = 'viewer' where space_id = ? and user_id = 'rui'", id)
            push = supplyAsync { store.push("rui", id, listOf(item("1", "Milk"))) }
            Thread.sleep(500)
        }
        assertIs<ApiException>(push.outcome().exceptionOrNull())
        assertFailsWith<ApiException> { store.recordMedia("rui", id, "image/png", 1, Store.sha256("x")) }
    }

    @Test
    fun aPullNeverMissesAnEntryBeingWritten() {
        val id = shared(Role.EDITOR)
        store.push("ana", id, listOf(item("1", "Milk")))
        val writes = supplyAsync { repeat(400) { store.push("ana", id, listOf(item("1", "Milk $it"))) } }
        var pulls = 0
        while (!writes.isDone) {
            assertEquals(listOf("1"), store.pull("rui", id, 0).entries.map { it.id })
            pulls++
        }
        assertTrue(writes.outcome().isSuccess && pulls > 0)
    }
}

package com.myselfmanager.server

import com.myselfmanager.app.sharelink.KIND_PERSONAL
import com.myselfmanager.app.sharelink.Member
import com.myselfmanager.app.sharelink.Role
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.delay
import java.nio.file.Files
import kotlin.io.path.isRegularFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Someone deletes their account: theirs goes, what they shared stays with the others, and no one can tell it was them. */
class DeleteAccountTest {
    private suspend fun ServerTestScope.deleteMe(user: String) = client.delete("/me") { signedInAs(user) }.status

    private suspend fun ServerTestScope.members(user: String, space: String): Map<String, Role> =
        client.get("/spaces/$space/members") { signedInAs(user) }.body<List<Member>>().associate { it.userId to it.role }

    private fun count(sql: String, vararg args: Any?): Int = TestServer.db.tx { one(sql, *args) { it.getInt(1) }!! }

    @Test
    fun whatOnlyTheyHadGoesWithItsFiles() {
        val asked = mutableListOf<String>()
        val folder = Files.createTempDirectory("media")
        serverTest(media = folder, accounts = { asked += it }) {
            val own = newSpace("ana", kind = KIND_PERSONAL)
            push("ana", own.id, item("1", "Secret"))
            val file = client.post("/spaces/${own.id}/media") {
                signedInAs("ana")
                contentType(ContentType.Image.PNG)
                setBody(byteArrayOf(1, 2, 3))
            }
            assertEquals(HttpStatusCode.Created, file.status)

            assertEquals(HttpStatusCode.NoContent, deleteMe("ana"))

            assertEquals(listOf("ana"), asked)
            assertEquals(0, count("select count(*) from spaces"))
            assertEquals(0, count("select count(*) from entries"))
            assertEquals(0, count("select count(*) from users where id = 'ana'"))
            repeat(50) { if (Files.walk(folder).use { all -> all.anyMatch { it.isRegularFile() } }) delay(20) }
            assertTrue(Files.walk(folder).use { all -> all.noneMatch { it.isRegularFile() } }, "The file is still there")
        }
    }

    @Test
    fun theTokenTheyStillHaveMakesNothingAgain() = serverTest {
        newSpace("ana")
        deleteMe("ana")
        assertEquals(HttpStatusCode.Unauthorized, client.get("/me") { signedInAs("ana") }.status)
        assertEquals(0, count("select count(*) from users where id = 'ana'"))
    }

    @Test
    fun whatTheySharedGoesToAnEditorBeforeAViewer() = serverTest {
        val space = sharedSpace("ana", "vera" to Role.VIEWER, "edu" to Role.EDITOR)
        push("ana", space.id, item("1", "Milk"))
        invite("ana", space.id)

        assertEquals(HttpStatusCode.NoContent, deleteMe("ana"))

        assertEquals(mapOf("vera" to Role.VIEWER, "edu" to Role.OWNER), members("edu", space.id))
        val milk = pull("vera", space.id).entries.single()
        assertEquals("1", milk.id)
        assertTrue(milk.by != "ana")
        assertEquals(0, count("select count(*) from invites where used_at is null"), "Their open invites go")
    }

    @Test
    fun aSpaceWithAnotherOwnerKeepsItsRoles() = serverTest {
        val space = sharedSpace("ana", "edu" to Role.EDITOR)
        deleteMe("edu")
        assertEquals(mapOf("ana" to Role.OWNER), members("ana", space.id))
    }

    @Test
    fun whenTheSignInCantBeDeletedNothingIsLost() = serverTest(accounts = { error("Keycloak is down") }) {
        val own = newSpace("ana", kind = KIND_PERSONAL)
        push("ana", own.id, item("1", "Secret"))
        assertEquals(HttpStatusCode.InternalServerError, deleteMe("ana"))
        assertEquals(1, pull("ana", own.id).entries.size)
    }
}

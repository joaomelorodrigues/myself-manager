package com.myselfmanager.server

import com.myselfmanager.app.sharelink.EntryChange
import com.myselfmanager.app.sharelink.Invite
import com.myselfmanager.app.sharelink.NewInvite
import com.myselfmanager.app.sharelink.NewSpace
import com.myselfmanager.app.sharelink.PullResult
import com.myselfmanager.app.sharelink.PushRequest
import com.myselfmanager.app.sharelink.PushResult
import com.myselfmanager.app.sharelink.Role
import com.myselfmanager.app.sharelink.Space
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.test.assertEquals

/** The calls the tests make, as the app would. */

suspend fun ServerTestScope.newSpace(user: String, module: String = "lists", kind: String = "list", title: String = "Groceries"): Space {
    val response = client.post("/spaces") {
        signedInAs(user)
        contentType(ContentType.Application.Json)
        setBody(NewSpace(module, kind, title))
    }
    assertEquals(HttpStatusCode.Created, response.status)
    return response.body()
}

suspend fun ServerTestScope.invite(user: String, spaceId: String, role: Role = Role.EDITOR): Invite {
    val response = client.post("/spaces/$spaceId/invites") {
        signedInAs(user)
        contentType(ContentType.Application.Json)
        setBody(NewInvite(role))
    }
    assertEquals(HttpStatusCode.Created, response.status)
    return response.body()
}

suspend fun ServerTestScope.accept(user: String, code: String): HttpResponse =
    client.post("/invites/$code/accept") { signedInAs(user) }

/** [owner]'s new shared space, with [others] in it as [Role]s. */
suspend fun ServerTestScope.sharedSpace(owner: String, vararg others: Pair<String, Role>): Space {
    val space = newSpace(owner)
    others.forEach { (user, role) ->
        assertEquals(HttpStatusCode.OK, accept(user, invite(owner, space.id, role).code).status)
    }
    return space
}

suspend fun ServerTestScope.pushRaw(user: String, spaceId: String, vararg changes: EntryChange): HttpResponse =
    client.post("/spaces/$spaceId/entries") {
        signedInAs(user)
        contentType(ContentType.Application.Json)
        setBody(PushRequest(changes.toList()))
    }

suspend fun ServerTestScope.push(user: String, spaceId: String, vararg changes: EntryChange): PushResult {
    val response = pushRaw(user, spaceId, *changes)
    assertEquals(HttpStatusCode.OK, response.status)
    return response.body()
}

suspend fun ServerTestScope.pull(user: String, spaceId: String, since: Long = 0, limit: Int? = null, collections: List<String> = emptyList()): PullResult {
    val only = collections.joinToString("") { "&collection=$it" }
    val response = client.get("/spaces/$spaceId/entries?since=$since${limit?.let { "&limit=$it" }.orEmpty()}$only") { signedInAs(user) }
    assertEquals(HttpStatusCode.OK, response.status)
    return response.body()
}

fun item(id: String, title: String, done: Boolean = false): EntryChange =
    EntryChange("item", id, data(title, done))

fun data(title: String, done: Boolean = false): JsonElement = buildJsonObject {
    put("title", JsonPrimitive(title))
    put("done", JsonPrimitive(done))
}

fun deleted(id: String): EntryChange = EntryChange("item", id, deleted = true)

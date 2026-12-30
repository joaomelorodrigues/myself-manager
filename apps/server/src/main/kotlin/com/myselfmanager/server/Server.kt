package com.myselfmanager.server

import com.auth0.jwk.JwkProvider
import com.myselfmanager.app.sharelink.AddMember
import com.myselfmanager.app.sharelink.ApiError
import com.myselfmanager.app.sharelink.AuthConfig
import com.myselfmanager.app.sharelink.MediaRef
import com.myselfmanager.app.sharelink.NewInvite
import com.myselfmanager.app.sharelink.NewSpace
import com.myselfmanager.app.sharelink.PushRequest
import com.myselfmanager.app.sharelink.RoleChange
import com.myselfmanager.app.sharelink.SpaceUpdate
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.authenticate
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.contentType
import io.ktor.server.request.path
import io.ktor.server.request.receive
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondOutputStream
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.server.sse.SSE
import io.ktor.server.sse.ServerSSESession
import io.ktor.server.sse.sse
import io.ktor.sse.ServerSentEvent
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray
import kotlinx.serialization.json.Json
import org.slf4j.event.Level
import kotlin.time.Duration.Companion.seconds

/** What the server runs with: built in `main`, or by a test with fakes. */
class Services(
    val config: Config,
    val store: Store,
    val media: MediaStore,
    val hub: EventHub,
    val keys: JwkProvider,
    val accounts: Accounts,
)

val wire = Json {
    encodeDefaults = true
    explicitNulls = false
    ignoreUnknownKeys = true
}

/** The Myself Manager Server's HTTP side. */
fun Application.myselfManagerServer(services: Services) {
    val config = services.config
    val store = services.store
    val hub = services.hub

    install(ContentNegotiation) { json(wire) }
    install(SSE)
    install(CallLogging) {
        level = Level.INFO
        filter { it.request.path() != "/health" }
    }
    install(StatusPages) {
        exception<ApiException> { call, e -> call.respond(e.status, ApiError(e.code, e.message.orEmpty())) }
        exception<BadRequestException> { call, _ -> call.respond(HttpStatusCode.BadRequest, ApiError("bad_request", "The request couldn't be read.")) }
        exception<Throwable> { call, e ->
            call.application.environment.log.error("Failed: ${call.request.path()}", e)
            call.respond(HttpStatusCode.InternalServerError, ApiError("server", "Something went wrong on the server."))
        }
    }
    install(Authentication) { oidc(config, services.keys, store) }

    routing {
        get("/health") {
            io { store.ping() }
            call.respond(mapOf("status" to "ok"))
        }
        get("/auth/config") {
            call.respond(AuthConfig(config.oidcIssuer, config.oidcClientId, config.oidcScopes))
        }
        get("/join/{code}") {
            call.respondText(joinPage(config.publicUrl, call.parameters["code"].orEmpty()), ContentType.Text.Html)
        }
        mcpPublic(config)

        authenticate(AUTH) { mcp(services) }
        authenticate(APP) {
            get("/me") { call.respond(io { store.me(call.caller.id) }) }
            // The account and everything only they had. The sign-in goes first: if it can't, nothing is lost.
            delete("/me") {
                val me = call.caller.id
                io { services.accounts.delete(me) }
                val left = io { store.deleteUser(me) }
                left.spaces.forEach { call.deleteFiles(services, it) }
                hub.spacesChanged(left.told)
                call.respond(HttpStatusCode.NoContent)
            }
            get("/people") { call.respond(io { store.people(call.caller.id) }) }

            route("/spaces") {
                get { call.respond(io { store.spaces(call.caller.id, call.request.queryParameters["module"]) }) }
                post {
                    val new = call.receive<NewSpace>()
                    call.respond(HttpStatusCode.Created, io { store.createSpace(call.caller.id, new) })
                }
                route("/{id}") { spaceRoutes(services) }
            }

            route("/invites/{code}") {
                get { call.respond(io { store.previewInvite(call.caller.id, call.code) }) }
                post("/accept") {
                    val (space, told) = io { store.acceptInvite(call.caller.id, call.code) }
                    hub.spacesChanged(told + call.caller.id, space.id)
                    call.respond(space)
                }
            }

            get("/media/{id}") {
                val media = io { store.media(call.caller.id, call.parameters["id"].orEmpty()) }
                val file = io { services.media.open(MediaKey(media.module, media.spaceId, media.sha256)) } ?: notFound("The file is gone.")
                call.response.header(HttpHeaders.CacheControl, "private, max-age=31536000, immutable")
                call.respondOutputStream(ContentType.parse(media.contentType), HttpStatusCode.OK, file.size) {
                    file.open().use { it.copyTo(this) }
                }
            }

            route("/events") {
                // An nginx in front (Nginx Proxy Manager) holds back what it passes on unless told not to.
                intercept(ApplicationCallPipeline.Plugins) {
                    if (context.response.headers["X-Accel-Buffering"] == null) context.response.header("X-Accel-Buffering", "no")
                }
                sse { events(hub) }
            }
        }
    }
}

/** What happened in the caller's spaces, as it happens, with a ping now and then so the line stays open. */
private suspend fun ServerSSESession.events(hub: EventHub) {
    val me = call.caller.id
    send(ServerSentEvent(comments = "listening"))
    val events = hub.deliveries
        .filter { me in it.to }
        .map { ServerSentEvent(data = it.json, event = it.event.type) }
    val pings = flow {
        while (true) {
            delay(25.seconds)
            emit(ServerSentEvent(comments = "ping"))
        }
    }
    merge(events, pings).collect { send(it) }
}

private fun Route.spaceRoutes(services: Services) {
    val store = services.store
    val hub = services.hub

    get { call.respond(io { store.space(call.caller.id, call.spaceId) }) }
    patch {
        val update = call.receive<SpaceUpdate>()
        val (space, told) = io { store.renameSpace(call.caller.id, call.spaceId, update.title) }
        hub.spacesChanged(told, space.id)
        call.respond(space)
    }
    delete {
        val deleted = io { store.deleteSpace(call.caller.id, call.spaceId) }
        hub.spacesChanged(deleted.members, deleted.id)
        call.deleteFiles(services, deleted)
        call.respond(HttpStatusCode.NoContent)
    }

    route("/members") {
        get { call.respond(io { store.members(call.caller.id, call.spaceId) }) }
        post {
            val add = call.receive<AddMember>()
            val members = io { store.addMember(call.caller.id, call.spaceId, add.userId, add.role) }
            hub.spacesChanged(members.map { it.userId }, call.spaceId)
            call.respond(members)
        }
        patch("/{user}") {
            val change = call.receive<RoleChange>()
            val members = io { store.setRole(call.caller.id, call.spaceId, call.parameters["user"].orEmpty(), change.role) }
            hub.spacesChanged(members.map { it.userId }, call.spaceId)
            call.respond(members)
        }
        delete("/{user}") {
            val told = io { store.removeMember(call.caller.id, call.spaceId, call.parameters["user"].orEmpty()) }
            hub.spacesChanged(told, call.spaceId)
            call.respond(HttpStatusCode.NoContent)
        }
    }

    route("/invites") {
        get { call.respond(io { store.invites(call.caller.id, call.spaceId) }) }
        post {
            val new = call.receive<NewInvite>()
            call.respond(HttpStatusCode.Created, io { store.createInvite(call.caller.id, call.spaceId, new.role, services.config.publicUrl) })
        }
        delete("/{invite}") {
            io { store.revokeInvite(call.caller.id, call.spaceId, call.parameters["invite"].orEmpty()) }
            call.respond(HttpStatusCode.NoContent)
        }
    }

    route("/entries") {
        get {
            val since = call.request.queryParameters["since"]?.toLongOrNull() ?: 0L
            val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: com.myselfmanager.app.sharelink.MAX_BATCH
            // Only these collections (`collection=food&collection=day`): a phone that sends one and reads another.
            val collections = call.request.queryParameters.getAll("collection")?.filter { it.isNotBlank() }?.toSet()?.takeIf { it.isNotEmpty() }
            call.respond(io { store.pull(call.caller.id, call.spaceId, since, limit, collections = collections) })
        }
        get("/{collection}/{entry}") {
            val entry = io { store.entry(call.caller.id, call.spaceId, call.parameters["collection"].orEmpty(), call.parameters["entry"].orEmpty()) }
            call.respond(entry ?: noEntry())
        }
        post {
            val push = call.receive<PushRequest>()
            val (result, told) = io { store.push(call.caller.id, call.spaceId, push.changes) }
            if (result.applied.isNotEmpty()) hub.spaceChanged(call.spaceId, result.seq, told)
            call.respond(result)
        }
    }

    post("/media") {
        val type = call.request.contentType().withoutParameters().toString()
        if (type !in MediaRules.TYPES) badRequest("Only photos and PDFs can be kept.")
        val space = io { store.spaceToEdit(call.caller.id, call.spaceId) }
        val bytes = call.receiveChannel().readRemaining(MediaRules.MAX_BYTES + 1L).readByteArray()
        if (bytes.size > MediaRules.MAX_BYTES) tooLarge("A file can have at most ${MediaRules.MAX_BYTES / 1024 / 1024} MB.")
        if (bytes.isEmpty()) badRequest("The file is empty.")
        val sha = Store.sha256(bytes)
        io { services.media.put(MediaKey(space.module, space.id, sha), bytes) }
        val row = io { store.recordMedia(call.caller.id, space.id, type, bytes.size.toLong(), sha) }
        call.respond(HttpStatusCode.Created, MediaRef(row.id, row.contentType, row.size, row.sha256))
    }
}

/** The space is gone whatever happens to its files, which no one can open any more: no one waits for them. */
private fun ApplicationCall.deleteFiles(services: Services, deleted: Store.DeletedSpace) {
    // shortcut: files that couldn't be deleted stay, in the nightly copy too; once the app uploads
    // files, keep what is to be deleted in the database and try again.
    application.launch(fileDeletes) {
        runCatching { services.media.deleteSpace(deleted.module, deleted.id) }
            .onFailure { application.environment.log.error("Files left behind: ${deleted.module}/${deleted.id}", it) }
    }
}

/** One at a time, so that an object store that hangs doesn't hold the threads everything else runs on. */
private val fileDeletes = Dispatchers.IO.limitedParallelism(1)

private val ApplicationCall.spaceId: String get() = parameters["id"].orEmpty()

private val ApplicationCall.code: String get() = parameters["code"].orEmpty()

/** [block] on the IO threads: the database and the files block. */
suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

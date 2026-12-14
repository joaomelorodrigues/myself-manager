package com.myself.server

import com.myself.app.sharelink.Entry
import com.myself.app.sharelink.EntryChange
import com.myself.app.sharelink.EntrySchemas
import com.myself.app.sharelink.KIND_PERSONAL
import com.myself.app.sharelink.MAX_BATCH
import com.myself.app.sharelink.NewSpace
import com.myself.app.sharelink.Space
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.header
import io.ktor.server.request.receiveText
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.slf4j.LoggerFactory
import java.net.URI
import java.time.LocalDate
import kotlin.math.roundToLong

/**
 * The Myself MCP: an assistant (Claude Code) reads and changes the person's Myself as them, with
 * their roles. It is the Model Context Protocol's Streamable HTTP, without a stream: each POST to
 * `/mcp` is one JSON-RPC message, answered in JSON. Signing in is OAuth at the identity provider,
 * found through `/.well-known/oauth-protected-resource`.
 *
 * What it writes is checked against the module's own shape ([EntrySchemas]); a workout, a day of
 * Mind or of health is the phone's, and is only read.
 */
object Mcp {
    /** The protocol versions it speaks, newest first. */
    val VERSIONS = listOf("2025-11-25", "2025-06-18", "2025-03-26", "2024-11-05")

    const val PATH = "/mcp"

    const val METADATA = "/.well-known/oauth-protected-resource"

    /** What a 401 says, so an MCP client finds where to sign in. */
    fun challenge(config: Config): String =
        "Bearer resource_metadata=\"${config.publicUrl}$METADATA\", scope=\"${config.oidcScopes.joinToString(" ")}\""

    /** RFC 9728: what this resource is and who signs people in for it. */
    fun metadata(config: Config): JsonObject = buildJsonObject {
        put("resource", "${config.publicUrl}$PATH")
        putJsonArray("authorization_servers") { add(JsonPrimitive(config.oidcIssuer)) }
        putJsonArray("scopes_supported") { config.oidcScopes.forEach { add(JsonPrimitive(it)) } }
        putJsonArray("bearer_methods_supported") { add(JsonPrimitive("header")) }
        put("resource_name", "Myself")
    }
}

/** What anyone may ask: where to sign in, and that `/mcp` has no stream to open. */
fun Route.mcpPublic(config: Config) {
    get(Mcp.METADATA) { call.respond(Mcp.metadata(config)) }
    get("${Mcp.METADATA}${Mcp.PATH}") { call.respond(Mcp.metadata(config)) }
    get(Mcp.PATH) {
        call.response.header(HttpHeaders.Allow, "POST")
        call.respond(HttpStatusCode.MethodNotAllowed)
    }
    delete(Mcp.PATH) {
        call.response.header(HttpHeaders.Allow, "POST")
        call.respond(HttpStatusCode.MethodNotAllowed)
    }
}

/** `POST /mcp`, signed in. */
fun Route.mcp(services: Services) {
    post(Mcp.PATH) {
        // A page in a browser can't talk to it in the person's name.
        call.request.header(HttpHeaders.Origin)?.let { origin ->
            if (!sameOrigin(origin, services.config.publicUrl)) forbidden("Not from this origin.")
        }
        val message = runCatching { mcpJson.parseToJsonElement(call.receiveText()) }.getOrNull()
        val reply = McpCall(services, call.caller).answer(message)
        if (reply == null) {
            call.respond(HttpStatusCode.Accepted)
        } else {
            call.respondText(mcpJson.encodeToString(JsonObject.serializer(), reply), ContentType.Application.Json)
        }
    }
}

private val mcpJson = Json { encodeDefaults = true; explicitNulls = false; ignoreUnknownKeys = true }

private fun sameOrigin(origin: String, publicUrl: String): Boolean = runCatching {
    val a = URI(origin)
    val b = URI(publicUrl)
    a.scheme == b.scheme && a.host == b.host && a.port == b.port
}.getOrDefault(false)

/** A tool asked for something it can't do: said back to the assistant, not as a failure of the call. */
private class ToolError(message: String) : Exception(message)

private class Tool(val name: String, val description: String, val input: JsonObject, val run: suspend (JsonObject) -> String)

/** One message from the assistant, answered as the person who signed in. */
private class McpCall(private val services: Services, private val caller: Caller) {
    private val store = services.store
    private val me = caller.id

    suspend fun answer(message: JsonElement?): JsonObject? {
        if (message == null) return failure(JsonNull, -32700, "That isn't JSON.")
        val request = message as? JsonObject ?: return failure(JsonNull, -32600, "One JSON-RPC message at a time.")
        val id = request["id"]
        val method = (request["method"] as? JsonPrimitive)?.contentOrNull
        // A reply to a request (this server sends none), or a notification: taken, not answered.
        if (method == null && ("result" in request || "error" in request)) return null
        if (method == null) return failure(id ?: JsonNull, -32600, "No method.")
        if (id == null) return null
        val params = request["params"] as? JsonObject ?: JsonObject(emptyMap())
        return when (method) {
            "initialize" -> result(id, initialize(params))
            "ping" -> result(id, JsonObject(emptyMap()))
            "tools/list" -> result(id, buildJsonObject { put("tools", JsonArray(tools.map(::describe))) })
            "tools/call" -> {
                val name = (params["name"] as? JsonPrimitive)?.contentOrNull
                val tool = tools.firstOrNull { it.name == name } ?: return failure(id, -32602, "No tool called ${name ?: "(none)"}.")
                result(id, call(tool, params["arguments"] as? JsonObject ?: JsonObject(emptyMap())))
            }
            else -> failure(id, -32601, "$method isn't something this server does.")
        }
    }

    private fun initialize(params: JsonObject): JsonObject {
        val asked = (params["protocolVersion"] as? JsonPrimitive)?.contentOrNull
        return buildJsonObject {
            put("protocolVersion", asked?.takeIf { it in Mcp.VERSIONS } ?: Mcp.VERSIONS.first())
            putJsonObject("capabilities") { putJsonObject("tools") { put("listChanged", false) } }
            putJsonObject("serverInfo") {
                put("name", "myself")
                put("title", "Myself")
                put("version", "1")
            }
            put("instructions", "$INSTRUCTIONS Days are ISO (2026-12-14), in ${services.config.zone.id}.")
        }
    }

    private suspend fun call(tool: Tool, arguments: JsonObject): JsonObject {
        val (text, failed) = try {
            tool.run(arguments) to false
        } catch (e: ToolError) {
            e.message.orEmpty() to true
        } catch (e: ApiException) {
            e.message.orEmpty() to true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.error("MCP ${tool.name} failed", e)
            "Something went wrong on the server." to true
        }
        return buildJsonObject {
            putJsonArray("content") {
                add(buildJsonObject {
                    put("type", "text")
                    put("text", text)
                })
            }
            put("isError", failed)
        }
    }

    private fun describe(tool: Tool) = buildJsonObject {
        put("name", tool.name)
        put("description", tool.description)
        put("inputSchema", tool.input)
    }

    private fun result(id: JsonElement, value: JsonObject) = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", id)
        put("result", value)
    }

    private fun failure(id: JsonElement, code: Int, message: String) = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", id)
        putJsonObject("error") {
            put("code", code)
            put("message", message)
        }
    }

    // ------------------------------------------------------------------ Tools

    private val tools = listOf(
        Tool(
            "list_spaces",
            "The person's spaces in Myself: their own space of each module (kind \"personal\") and those shared with them " +
                "(a list, a household's Meal Planner), with their role in each. Modules: tasks, lists, meals (Meal Planner), " +
                "vitals (Health), workout, mind.",
            input(optional = mapOf("module" to prop("string", "Only this module's spaces."))),
        ) { args -> spaces(args.text("module")) },
        Tool(
            "get_entries",
            "A space's entries, oldest change first, a page at a time: give `since` the `seq` the last page ended at for the next. " +
                "Collections: tasks project/task; lists list/item; meals recipe/meal/grocery/pantry/aisle; vitals day/food; " +
                "workout session; mind day.",
            input(
                required = mapOf("space_id" to prop("string", "From list_spaces.")),
                optional = mapOf(
                    "collection" to prop("string", "Only this collection."),
                    "since" to prop("integer", "Where the last page ended (its seq); 0 for the start."),
                    "limit" to prop("integer", "At most this many (1 to 500, 100 if not given)."),
                ),
            ),
        ) { args -> entries(args.need("space_id"), args.text("collection"), args.long("since") ?: 0L, args.int("limit") ?: 100) },
        Tool(
            "get_entry",
            "One entry of a space, as it is now.",
            input(required = mapOf("space_id" to prop("string"), "collection" to prop("string"), "id" to prop("string"))),
        ) { args -> entry(args.need("space_id"), args.need("collection"), args.need("id")) },
        Tool(
            "search",
            "Entries in any of the person's spaces with this text in them (a task, a list item, a recipe, a day's food), newest change first.",
            input(
                required = mapOf("query" to prop("string", "Some of the words, as written.")),
                optional = mapOf("module" to prop("string", "Only this module.")),
            ),
        ) { args -> search(args.need("query"), args.text("module")) },
        Tool(
            "put_entry",
            "Writes an entry, new or changed, whole: its data must have the module's shape (a task, a list item, a recipe…). " +
                "Read it first (get_entry) to change one, and keep the fields you don't change. Workouts, Mind's days and " +
                "Health's days are the phone's and can't be written.",
            input(
                required = mapOf(
                    "space_id" to prop("string"),
                    "collection" to prop("string"),
                    "id" to prop("string", "The entry's id; for a new one, a new random id. Where the data has an id, the same."),
                    "data" to prop("object", "The entry's JSON."),
                ),
            ),
        ) { args -> putEntry(args.need("space_id"), args.need("collection"), args.need("id"), args["data"] as? JsonObject ?: throw ToolError("data must be a JSON object.")) },
        Tool(
            "delete_entry",
            "Deletes an entry (a task, a list item, a recipe…). The phone's records can't be deleted from here.",
            input(required = mapOf("space_id" to prop("string"), "collection" to prop("string"), "id" to prop("string"))),
        ) { args -> deleteEntry(args.need("space_id"), args.need("collection"), args.need("id")) },
        Tool(
            "add_task",
            "Adds a task to the person's own Tasks.",
            input(
                required = mapOf("name" to prop("string")),
                optional = mapOf(
                    "notes" to prop("string"),
                    "due" to prop("string", "The day it is due, as 2026-12-14."),
                    "priority" to prop("string", "high, medium or low.", enum = listOf("high", "medium", "low")),
                    "project" to prop("string", "A project's name or id; it goes in its first section."),
                ),
            ),
        ) { args -> addTask(args) },
        Tool(
            "add_to_list",
            "Adds something to one of the person's lists (their own, or one shared with them they can change), by the list's name.",
            input(
                required = mapOf("list" to prop("string", "The list's name, or its id."), "title" to prop("string")),
                optional = mapOf("note" to prop("string")),
            ),
        ) { args -> addToList(args.need("list"), args.need("title"), args.text("note").orEmpty()) },
        Tool(
            "log_food",
            "Logs a meal on a day in Health: what was eaten and, when known, its calories and macros. The day's totals are " +
                "added up again. Health's page shows it.",
            input(
                required = mapOf(
                    "date" to prop("string", "The day, as 2026-12-14 (${services.config.zone.id})."),
                    "meal" to prop("string", "breakfast, lunch, dinner, snack, or another name."),
                    "description" to prop("string", "What was eaten."),
                ),
                optional = mapOf(
                    "time" to prop("string", "As 13:00."),
                    "kcal" to prop("number"),
                    "protein_g" to prop("number"),
                    "carbs_g" to prop("number"),
                    "fat_g" to prop("number"),
                    "fiber_g" to prop("number"),
                ),
            ),
        ) { args -> logFood(args) },
        Tool(
            "add_recipe",
            "Adds a recipe to the Meal Planner the person uses (their household's when they are in one). Read the recipe " +
                "page yourself and give its parts: ingredient and direction lines as written (a line ending in \":\" is a heading).",
            input(
                required = mapOf("name" to prop("string"), "ingredients" to array("string"), "directions" to array("string")),
                optional = mapOf(
                    "description" to prop("string"),
                    "servings" to prop("string", "As the page says it: \"4 servings\"."),
                    "prepMinutes" to prop("integer"),
                    "cookMinutes" to prop("integer"),
                    "totalMinutes" to prop("integer"),
                    "categories" to array("string"),
                    "nutrition" to prop("string", "Per serving, one \"Calories: 420 kcal\" per line."),
                    "source" to prop("string", "The site or book."),
                    "sourceUrl" to prop("string"),
                    "image" to prop("string", "The address of its photo."),
                    "notes" to prop("string"),
                ),
            ),
        ) { args -> addRecipe(args) },
    )

    private suspend fun spaces(module: String?): String {
        val spaces = io { store.spaces(me, module) }
        return pretty(JsonArray(spaces.map { space ->
            buildJsonObject {
                put("id", space.id)
                put("module", space.module)
                put("kind", space.kind)
                put("title", space.title)
                put("role", space.role.key)
                put("people", space.members)
            }
        }))
    }

    private suspend fun entries(spaceId: String, collection: String?, since: Long, limit: Int): String {
        val page = io { store.pull(me, spaceId, since, limit.coerceIn(1, MAX_BATCH), budget = PAGE_BUDGET, collections = collection?.let { setOf(it) }) }
        return pretty(buildJsonObject {
            put("seq", page.seq)
            put("more", page.more)
            put("entries", JsonArray(page.entries.filter { !it.deleted }.map(::shown)))
        })
    }

    private suspend fun entry(spaceId: String, collection: String, id: String): String {
        val entry = io { store.entry(me, spaceId, collection, id) }?.takeIf { !it.deleted } ?: throw ToolError("There is no $collection/$id there.")
        return pretty(shown(entry))
    }

    private suspend fun search(query: String, module: String?): String {
        if (query.isBlank()) throw ToolError("Say what to look for.")
        val found = io { store.search(me, query.trim(), module) }
        if (found.isEmpty()) return "Nothing with \"$query\" in it."
        return pretty(JsonArray(found.map { (space, entry) ->
            JsonObject(shown(entry) + mapOf("space_id" to JsonPrimitive(space.id), "module" to JsonPrimitive(space.module), "space" to JsonPrimitive(space.title)))
        }))
    }

    private suspend fun putEntry(spaceId: String, collection: String, id: String, data: JsonObject): String {
        val space = io { store.space(me, spaceId) }
        write(space, EntryChange(collection, id, data))
        return "Saved $collection/$id in ${space.module}'s ‘${space.title}’."
    }

    private suspend fun deleteEntry(spaceId: String, collection: String, id: String): String {
        val space = io { store.space(me, spaceId) }
        if (EntrySchemas.of(space.module, collection) == null) throw ToolError("${space.module}'s $collection entries are the phone's: they can't be deleted from here.")
        io { store.entry(me, spaceId, collection, id) }?.takeIf { !it.deleted } ?: throw ToolError("There is no $collection/$id there.")
        write(space, EntryChange(collection, id, deleted = true))
        return "Deleted $collection/$id from ${space.module}'s ‘${space.title}’."
    }

    private suspend fun addTask(args: JsonObject): String {
        val space = own("tasks")
        val project = args.text("project")?.let { wanted ->
            val projects = all(space, "project")
            projects.firstOrNull { it.id == wanted }
                ?: projects.firstOrNull { it.data.string("name").equals(wanted.trim(), ignoreCase = true) }
                ?: throw ToolError("No project called ‘$wanted’. Projects: ${projects.joinToString { it.data.string("name").orEmpty() }.ifEmpty { "none" }}.")
        }
        val id = Store.newId()
        val name = args.need("name")
        write(space, EntryChange("task", id, buildJsonObject {
            put("id", id)
            put("name", name.trim())
            put("notes", args.text("notes").orEmpty())
            args.text("due")?.let { put("due", it) }
            args.text("priority")?.let { put("priority", it) }
            project?.let { p ->
                put("projectId", p.id)
                (p.data["sections"] as? JsonArray)?.firstOrNull()?.jsonObject?.string("id")?.let { put("sectionId", it) }
            }
            put("createdOn", today().toString())
        }))
        return "Added ‘${name.trim()}’ to Tasks${project?.let { " in ${it.data.string("name")}" }.orEmpty()} (task/$id)."
    }

    private suspend fun addToList(wanted: String, title: String, note: String): String {
        val lists = io { store.spaces(me, "lists") }.flatMap { space -> all(space, "list").map { space to it } }
        val matches = lists.filter { (_, list) -> list.id == wanted }.ifEmpty {
            lists.filter { (_, list) -> list.data.string("name").equals(wanted.trim(), ignoreCase = true) }
        }
        val (space, list) = when (matches.size) {
            1 -> matches.single()
            0 -> throw ToolError("No list called ‘$wanted’. Lists: ${lists.joinToString { it.second.data.string("name").orEmpty() }.ifEmpty { "none" }}.")
            else -> throw ToolError("More than one list is called ‘$wanted’: give its id (${matches.joinToString { it.second.id }}).")
        }
        if (!space.role.canEdit) throw ToolError("‘${list.data.string("name")}’ is shared with you to view only.")
        val id = Store.newId()
        val kind = list.data.string("kind")
        write(space, EntryChange("item", id, buildJsonObject {
            put("id", id)
            put("listId", list.id)
            put("title", title.trim())
            put("note", note)
            // A collection's new item gets the state the list adds with.
            if (kind != null) put("status", list.data.string("addAs") ?: "wanted")
            put("addedOn", today().toString())
        }))
        return "Added ‘${title.trim()}’ to ${list.data.string("name")} (item/$id)."
    }

    private suspend fun logFood(args: JsonObject): String {
        val date = args.need("date").let { runCatching { LocalDate.parse(it.trim()) }.getOrNull() ?: throw ToolError("date should be a day, as 2026-12-14.") }
        val space = own("vitals")
        val before = io { store.entry(me, space.id, "food", date.toString()) }?.takeIf { !it.deleted }?.data as? JsonObject
        val meals = (before?.get("meals") as? JsonArray).orEmpty() + buildJsonObject {
            put("meal", args.need("meal").trim())
            args.text("time")?.let { put("time", it) }
            put("description", args.need("description").trim())
            val totals = buildJsonObject { MACROS.forEach { key -> args.number(key)?.let { put(key, plain(it)) } } }
            if (totals.isNotEmpty()) put("totals", totals)
        }
        val day = JsonObject(
            (before ?: JsonObject(emptyMap())) + mapOf(
                "date" to JsonPrimitive(date.toString()),
                "meals" to JsonArray(meals),
                "day_totals" to totals(meals),
            ),
        )
        write(space, EntryChange("food", date.toString(), day))
        val sums = day.getValue("day_totals").jsonObject
        val said = listOfNotNull(
            sums.number("kcal")?.let { "${it.roundToLong()} kcal" },
            sums.number("protein_g")?.let { "${it.roundToLong()} g protein" },
        )
        return "Logged ${args.need("meal").trim()} on $date." + if (said.isEmpty()) "" else " The day so far: ${said.joinToString(", ")}."
    }

    private suspend fun addRecipe(args: JsonObject): String {
        val spaces = io { store.spaces(me, "meals") }
        // The Meal Planner they use: their household's when they are in one.
        val space = spaces.firstOrNull { it.kind == "household" } ?: own("meals")
        if (!space.role.canEdit) throw ToolError("‘${space.title}’ is shared with you to view only.")
        val id = Store.newId()
        val name = args.need("name").trim()
        write(space, EntryChange("recipe", id, buildJsonObject {
            put("id", id)
            put("name", name)
            put("ingredients", args["ingredients"] ?: JsonArray(emptyList()))
            put("directions", args["directions"] ?: JsonArray(emptyList()))
            listOf("description", "servings", "nutrition", "source", "sourceUrl", "image", "notes").forEach { key -> args.text(key)?.let { put(key, it) } }
            listOf("prepMinutes", "cookMinutes", "totalMinutes").forEach { key -> args.int(key)?.let { put(key, it) } }
            args["categories"]?.let { put("categories", it) }
            put("added", today().toString())
        }))
        return "Added ‘$name’ to ${if (space.kind == KIND_PERSONAL) "Meal Planner" else "‘${space.title}’"} (recipe/$id)."
    }

    // ------------------------------------------------------------------ Helpers

    /** Checked against the module's shape, then written as the person, and the phones told. */
    private suspend fun write(space: Space, change: EntryChange) {
        change.data?.let { data ->
            val problems = EntrySchemas.check(space.module, change.collection, change.id, data)
            if (problems.isNotEmpty()) throw ToolError(problems.joinToString(" "))
        }
        val (result, told) = io { store.push(me, space.id, listOf(change)) }
        if (result.applied.isNotEmpty()) services.hub.spaceChanged(space.id, result.seq, told)
    }

    /** The person's own space of [module], made if they have none yet. */
    private suspend fun own(module: String): Space = io { store.createSpace(me, NewSpace(module, KIND_PERSONAL, "")) }

    private class Kept(val id: String, val data: JsonObject)

    /** Every [collection] entry of [space] there is now. */
    private suspend fun all(space: Space, collection: String): List<Kept> {
        val kept = mutableListOf<Kept>()
        var since = 0L
        while (true) {
            val page = io { store.pull(me, space.id, since, collections = setOf(collection)) }
            page.entries.forEach { entry ->
                val data = entry.data as? JsonObject
                if (!entry.deleted && data != null) kept += Kept(entry.id, data)
            }
            since = page.seq
            if (!page.more) return kept
        }
    }

    private fun today(): LocalDate = LocalDate.now(services.config.zone)

    private fun shown(entry: Entry) = buildJsonObject {
        put("collection", entry.collection)
        put("id", entry.id)
        put("data", entry.data ?: JsonNull)
        put("seq", entry.seq)
        entry.at?.let { put("changed", it) }
    }

    private fun pretty(value: JsonElement) = prettyJson.encodeToString(JsonElement.serializer(), value)

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    companion object {
        /** About this much data in one page for the assistant. */
        const val PAGE_BUDGET = 200_000

        val MACROS = listOf("kcal", "protein_g", "carbs_g", "fat_g", "fiber_g")

        private val prettyJson = Json { prettyPrint = true }

        private val log = LoggerFactory.getLogger(Mcp::class.java)

        const val INSTRUCTIONS =
            "Myself is one person's app: Tasks, Lists, Meal Planner, Health, Workout and Mind, each module with the person's " +
                "own space and the spaces shared with them. You act as the person, with their role in each space. Use the " +
                "add_ tools and log_food for everyday things; list_spaces, get_entries and search to read; put_entry to change " +
                "an entry whole (read it first)."

        /** 300, not 300.0. */
        fun plain(value: Double): JsonPrimitive = if (value % 1.0 == 0.0) JsonPrimitive(value.toLong()) else JsonPrimitive(value)

        /** Each macro, added up over the day's meals; a total no meal has is left out. */
        fun totals(meals: List<JsonElement>): JsonObject = buildJsonObject {
            MACROS.forEach { key ->
                val values = meals.mapNotNull { ((it as? JsonObject)?.get("totals") as? JsonObject)?.number(key) }
                if (values.isNotEmpty()) put(key, plain(values.sum()))
            }
        }
    }
}

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

private fun JsonObject.need(key: String): String = text(key) ?: throw ToolError("$key is missing.")

private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull

private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

private fun JsonObject.number(key: String): Double? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull

private fun prop(type: String, description: String? = null, enum: List<String>? = null) = buildJsonObject {
    put("type", type)
    description?.let { put("description", it) }
    enum?.let { values -> putJsonArray("enum") { values.forEach { add(JsonPrimitive(it)) } } }
}

private fun array(items: String) = buildJsonObject {
    put("type", "array")
    putJsonObject("items") { put("type", items) }
}

private fun input(required: Map<String, JsonObject> = emptyMap(), optional: Map<String, JsonObject> = emptyMap()) = buildJsonObject {
    put("type", "object")
    put("properties", JsonObject(required + optional))
    if (required.isNotEmpty()) putJsonArray("required") { required.keys.forEach { add(JsonPrimitive(it)) } }
}

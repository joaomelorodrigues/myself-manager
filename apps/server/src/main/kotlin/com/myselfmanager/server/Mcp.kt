package com.myselfmanager.server

import com.myselfmanager.app.sharelink.Entry
import com.myselfmanager.app.sharelink.EntryChange
import com.myselfmanager.app.sharelink.EntrySchemas
import com.myselfmanager.app.sharelink.ExerciseDose
import com.myselfmanager.app.sharelink.JsonSchema
import com.myselfmanager.app.sharelink.JsonSchema.array
import com.myselfmanager.app.sharelink.JsonSchema.integer
import com.myselfmanager.app.sharelink.JsonSchema.number
import com.myselfmanager.app.sharelink.JsonSchema.string
import com.myselfmanager.app.sharelink.KIND_PERSONAL
import com.myselfmanager.app.sharelink.NewSpace
import com.myselfmanager.app.sharelink.PushResult
import com.myselfmanager.app.sharelink.Space
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.header
import io.ktor.server.request.receiveText
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingHandler
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.slf4j.LoggerFactory
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlin.math.roundToLong

/**
 * The Myself Manager MCP: an assistant (Claude Code) reads and changes the person's Myself Manager as them, with
 * their roles. It is the Model Context Protocol's Streamable HTTP, without a stream: each POST to
 * `/mcp` is one JSON-RPC message, answered in JSON. Signing in is OAuth at the identity provider,
 * found through `/.well-known/oauth-protected-resource`.
 *
 * What it writes is checked against the module's own shape ([EntrySchemas]); a day of Mind or of
 * health is the phone's, and is only read. A finished workout may be written, and the workouts of the plan.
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
        put("resource_name", "Myself Manager")
    }
}

/** What anyone may ask: where to sign in, and that `/mcp` has no stream to open. */
fun Route.mcpPublic(config: Config) {
    listOf(Mcp.METADATA, "${Mcp.METADATA}${Mcp.PATH}").forEach { path -> get(path) { call.respond(Mcp.metadata(config)) } }
    val noStream: RoutingHandler = {
        call.response.header(HttpHeaders.Allow, "POST")
        call.respond(HttpStatusCode.MethodNotAllowed)
    }
    get(Mcp.PATH, noStream)
    delete(Mcp.PATH, noStream)
}

/** `POST /mcp`, signed in. */
fun Route.mcp(services: Services) {
    post(Mcp.PATH) {
        // A page in a browser can't talk to it in the person's name.
        call.request.header(HttpHeaders.Origin)?.let { origin ->
            if (!sameOrigin(origin, services.config.publicUrl)) forbidden("Not from this origin.")
        }
        val message = runCatching { wire.parseToJsonElement(call.receiveText()) }.getOrNull()
        val reply = McpCall(services, call.caller).answer(message)
        if (reply == null) {
            call.respond(HttpStatusCode.Accepted)
        } else {
            call.respondText(wire.encodeToString(JsonObject.serializer(), reply), ContentType.Application.Json)
        }
    }
}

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
                put("name", "myself-manager")
                put("title", "Myself Manager")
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
            "The person's spaces in Myself Manager: their own space of each module (kind \"personal\") and those shared with them " +
                "(a list, a household's Meal Planner), with their role in each. Modules: tasks, lists, meals (Meal Planner), " +
                "vitals (Health), workout, mind.",
            input(optional = mapOf("module" to string("Only this module's spaces."))),
        ) { args -> spaces(args.text("module")) },
        Tool(
            "get_entries",
            "A space's entries, oldest change first, a page at a time: give `since` the `seq` the last page ended at for the next. " +
                "Collections: tasks project/task; lists list/item; meals recipe/meal/grocery/pantry/aisle; vitals day/food; " +
                "workout session (done), workout (in the plan, to do), plan, active; mind day.",
            input(
                required = mapOf("space_id" to string("From list_spaces.")),
                optional = mapOf(
                    "collection" to string("Only this collection."),
                    "since" to integer("Where the last page ended (its seq); 0 for the start."),
                    "limit" to integer("At most this many (1 to 500, 100 if not given)."),
                ),
            ),
        ) { args -> entries(args.need("space_id"), args.text("collection"), args.long("since") ?: 0L, args.int("limit") ?: 100) },
        Tool(
            "get_entry",
            "One entry of a space, as it is now.",
            input(required = mapOf("space_id" to string(), "collection" to string(), "id" to string())),
        ) { args -> entry(args.need("space_id"), args.need("collection"), args.need("id")) },
        Tool(
            "search",
            "Entries in any of the person's spaces with this text in them (a task, a list item, a recipe, a day's food), newest change first.",
            input(
                required = mapOf("query" to string("Some of the words, as written.")),
                optional = mapOf("module" to string("Only this module.")),
            ),
        ) { args -> search(args.need("query"), args.text("module")) },
        Tool(
            "put_entry",
            "Writes an entry, new or changed, whole: its data must have the module's shape (a task, a list item, a recipe…). " +
                "Read it first (get_entry) to change one, and keep the fields you don't change. A workout session and a workout of " +
                "the plan may be written; Mind's days and Health's days are the phone's and can't.",
            input(
                required = mapOf(
                    "space_id" to string(),
                    "collection" to string(),
                    "id" to string("The entry's id; for a new one, a new random id. Where the data has an id, the same."),
                    "data" to JsonSchema.value(listOf("object"), "The entry's JSON."),
                ),
            ),
        ) { args -> putEntry(args.need("space_id"), args.need("collection"), args.need("id"), args["data"] as? JsonObject ?: throw ToolError("data must be a JSON object.")) },
        Tool(
            "delete_entry",
            "Deletes an entry (a task, a list item, a recipe, a workout…). Mind's days and Health's days can't be deleted from here.",
            input(required = mapOf("space_id" to string(), "collection" to string(), "id" to string())),
        ) { args -> deleteEntry(args.need("space_id"), args.need("collection"), args.need("id")) },
        Tool(
            "add_task",
            "Adds a task to the person's own Tasks.",
            input(
                required = mapOf("name" to string()),
                optional = mapOf(
                    "notes" to string(),
                    "due" to string("The day it is due, as 2026-12-14."),
                    "priority" to string("high, medium or low.", enum = EntrySchemas.PRIORITIES),
                    "project" to string("A project's name or id; it goes in its first section."),
                ),
            ),
        ) { args -> addTask(args) },
        Tool(
            "add_to_list",
            "Adds something to one of the person's lists (their own, or one shared with them they can change), by the list's name.",
            input(
                required = mapOf("list" to string("The list's name, or its id."), "title" to string()),
                optional = mapOf("note" to string()),
            ),
        ) { args -> addToList(args.need("list"), args.need("title"), args.text("note").orEmpty()) },
        Tool(
            "log_food",
            "Logs a meal on a day in Health: what was eaten and, when known, its calories and macros. The day's totals are " +
                "added up again. Health's page shows it.",
            input(
                required = mapOf(
                    "date" to string("The day, as 2026-12-14 (${services.config.zone.id})."),
                    "meal" to string("breakfast, lunch, dinner, snack, or another name."),
                    "description" to string("What was eaten."),
                ),
                optional = mapOf("time" to string("As 13:00.")) + EntrySchemas.MACROS.associateWith { number() },
            ),
        ) { args -> logFood(args) },
        Tool(
            "log_workout",
            "Logs a workout the person has done in their own Workout (for one to do, add_workout). The phone brings it down on the next sync. " +
                "Without a plan it is a home session (home-12). The id is <date>_<day>.",
            input(
                required = mapOf("exercises" to array(workoutExerciseSchema())),
                optional = mapOf(
                    "date" to string("The day, as 2026-12-14 (${services.config.zone.id}). Today if left out."),
                    "day" to string("The day's id in the plan, or home. home if left out."),
                    "week" to integer("Week of the plan, 1 if left out.", minimum = 1),
                    "plan" to string("home, gym, or a plan id. home if left out."),
                    "planName" to string("Shown in history when plan is a custom id."),
                    "durationMinutes" to integer("How long it took.", minimum = 0),
                    "notes" to string(),
                    "startedAt" to string("When it started, ISO."),
                    "finishedAt" to string("When it finished, ISO. Now if left out."),
                    "replace" to JsonSchema.boolean(),
                ),
            ),
        ) { args -> logWorkout(args) },
        Tool(
            "get_workout_plan",
            "The person's workout plan: its workouts in order, each with its exercises, sets, reps and rest. These are workouts to do; " +
                "the ones done are Workout's session entries.",
            input(),
        ) { workoutPlan() },
        Tool(
            "find_exercises",
            "Exercises of the app's catalogue (${Exercises.all.size}), to put in a workout: their ids, names, equipment and muscles. " +
                "Give words, or any of the filters.",
            input(
                optional = mapOf(
                    "query" to string("Words, in English: \"push-up\", \"dumbbell row\"."),
                    "body_part" to string(enum = Exercises.bodyParts),
                    "equipment" to string("\"body weight\" needs none.", enum = Exercises.equipment),
                    "muscle" to string("The main one.", enum = Exercises.muscles),
                    "limit" to integer("At most this many (1 to 100, 25 if not given).", minimum = 1, maximum = 100),
                ),
            ),
        ) { args -> findExercises(args) },
        Tool(
            "add_workout",
            "Adds a workout to do to the person's plan, which the phone and the watch then have. Find the exercises first (find_exercises). " +
                "It makes the plan if they have none.",
            input(
                required = mapOf("name" to string("As the app shows it: \"Home\", \"Legs\"."), "exercises" to array(plannedExerciseSchema())),
                optional = mapOf("position" to integer("Its place in the plan, from 1. Last if left out.", minimum = 1)),
            ),
        ) { args -> addWorkout(args) },
        Tool(
            "edit_workout",
            "Changes a workout of the person's plan: its name, its exercises or its place. What is left out stays as it is.",
            input(
                required = mapOf("workout" to string("Its name or its id, from get_workout_plan.")),
                optional = mapOf(
                    "name" to string("Its new name."),
                    "exercises" to array(plannedExerciseSchema()),
                    "position" to integer("Its place in the plan, from 1.", minimum = 1),
                ),
            ),
        ) { args -> editWorkout(args) },
        Tool(
            "remove_workout",
            "Takes a workout out of the person's plan. The times it was done stay in the history.",
            input(required = mapOf("workout" to string("Its name or its id, from get_workout_plan."))),
        ) { args -> removeWorkout(args.need("workout")) },
        Tool(
            "add_recipe",
            "Adds a recipe to the Meal Planner the person uses (their household's when they are in one). Read the recipe " +
                "page yourself and give its parts: ingredient and direction lines as written (a line ending in \":\" is a heading).",
            input(
                required = mapOf("name" to string(), "ingredients" to array(string()), "directions" to array(string())),
                optional = mapOf(
                    "description" to string(),
                    "servings" to string("As the page says it: \"4 servings\"."),
                    "prepMinutes" to integer(),
                    "cookMinutes" to integer(),
                    "totalMinutes" to integer(),
                    "categories" to array(string()),
                    "nutrition" to string("Per serving, one \"Calories: 420 kcal\" per line."),
                    "source" to string("The site or book."),
                    "sourceUrl" to string(),
                    "image" to string("The address of its photo."),
                    "notes" to string(),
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
        val page = io { store.pull(me, spaceId, since, limit, budget = PAGE_BUDGET, collections = collection?.let { setOf(it) }) }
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
        val meal = buildJsonObject {
            put("meal", args.need("meal").trim())
            args.text("time")?.let { put("time", it) }
            put("description", args.need("description").trim())
            val totals = buildJsonObject { EntrySchemas.MACROS.forEach { key -> args.number(key)?.let { put(key, plain(it)) } } }
            if (totals.isNotEmpty()) put("totals", totals)
        }
        var sums = JsonObject(emptyMap())
        // The day is added to as it is then: two meals logged at once are both kept.
        val written = io {
            store.edit(me, space.id, "food", date.toString()) { now ->
                val before = now as? JsonObject ?: JsonObject(emptyMap())
                val meals = (before["meals"] as? JsonArray).orEmpty() + meal
                sums = totals(meals)
                JsonObject(before + mapOf("date" to JsonPrimitive(date.toString()), "meals" to JsonArray(meals), "day_totals" to sums))
                    .also { check(space, EntryChange("food", date.toString(), it)) }
            }
        }
        tell(space, written)
        val said = listOfNotNull(
            sums.number("kcal")?.let { "${it.roundToLong()} kcal" },
            sums.number("protein_g")?.let { "${it.roundToLong()} g protein" },
        )
        return "Logged ${args.need("meal").trim()} on $date." + if (said.isEmpty()) "" else " The day so far: ${said.joinToString(", ")}."
    }

    private suspend fun logWorkout(args: JsonObject): String {
        val date = (args.text("date") ?: today().toString()).let {
            runCatching { LocalDate.parse(it.trim()) }.getOrNull() ?: throw ToolError("date should be a day, as 2026-12-14.")
        }
        val day = (args.text("day") ?: "home").trim()
        if (day.isEmpty()) throw ToolError("day is missing.")
        val id = "${date}_$day"
        val space = own("workout")
        val already = io { store.entry(me, space.id, "session", id) }?.takeIf { !it.deleted }
        val replace = (args["replace"] as? JsonPrimitive)?.booleanOrNull == true
        if (already != null && !replace) throw ToolError("There is already a workout $id. Pass replace to overwrite it.")
        val exercises = (args["exercises"] as? JsonArray)?.mapIndexed { index, element ->
            val item = element as? JsonObject ?: throw ToolError("exercises[$index] should be an object.")
            val exerciseId = item.text("id") ?: throw ToolError("exercises[$index].id is missing.")
            val name = item.text("name") ?: throw ToolError("exercises[$index].name is missing.")
            buildJsonObject {
                put("id", exerciseId)
                put("name", name)
                put("datasetName", item.text("datasetName") ?: name)
                put("substitute", false)
                putJsonArray("sets") {
                    (item["sets"] as? JsonArray).orEmpty().forEachIndexed { setIndex, setElement ->
                        val set = setElement as? JsonObject ?: throw ToolError("exercises[$index].sets[$setIndex] should be an object.")
                        add(buildJsonObject {
                            set.number("kg")?.let { put("kg", plain(it)) }
                            set.int("reps")?.let { put("reps", it) }
                            set.int("seconds")?.let { put("seconds", it) }
                            put("done", (set["done"] as? JsonPrimitive)?.booleanOrNull ?: true)
                        })
                    }
                }
            }
        } ?: throw ToolError("exercises is missing.")
        if (exercises.isEmpty()) throw ToolError("Give at least one exercise.")
        val plan = (args.text("plan") ?: "home").trim()
        val (planId, planName) = when (plan.lowercase()) {
            "home", "home-12" -> "home-12" to (args.text("planName") ?: "Full body at home")
            "gym", "gym-12" -> "gym-12" to (args.text("planName") ?: "Full body at the gym")
            else -> plan to (args.text("planName") ?: plan)
        }
        val finishedAt = args.text("finishedAt") ?: Instant.now().toString()
        write(space, EntryChange("session", id, buildJsonObject {
            put("date", date.toString())
            put("week", args.int("week") ?: 1)
            put("day", day)
            put("walkInstead", false)
            args.text("startedAt")?.let { put("startedAt", it) }
            put("finishedAt", finishedAt)
            args.int("durationMinutes")?.let { put("durationMinutes", it) }
            put("notes", args.text("notes").orEmpty())
            put("exercises", JsonArray(exercises))
            put("planId", planId)
            put("planName", planName)
        }))
        return "Logged workout $id (${exercises.size} exercises) in Workout."
    }

    /** The person's plan: which one, and its workouts in order. */
    private class Plan(val space: Space, val id: String?, val workouts: List<Kept>)

    private suspend fun plan(): Plan {
        val space = own("workout")
        val plans = all(space, "plan").filter { (it.data["deleted"] as? JsonPrimitive)?.booleanOrNull != true }
        val active = all(space, "active").firstOrNull()?.data?.string("planId")
        val id = plans.firstOrNull { it.id == active }?.id ?: plans.firstOrNull()?.id
        val workouts = all(space, "workout").filter { it.data.string("planId") == id }
            .sortedWith(compareBy<Kept, Double?>(nullsLast()) { it.data.number("pos") }.thenBy { it.id })
        return Plan(space, id, if (id == null) emptyList() else workouts)
    }

    private fun Plan.workout(wanted: String): Kept {
        val matches = workouts.filter { it.id == wanted.trim() }.ifEmpty { workouts.filter { it.data.string("label").equals(wanted.trim(), ignoreCase = true) } }
        return when (matches.size) {
            1 -> matches.single()
            0 -> throw ToolError("No workout called ‘$wanted’ in the plan. Workouts: ${workouts.joinToString { it.data.string("label").orEmpty() }.ifEmpty { "none" }}.")
            else -> throw ToolError("More than one workout is called ‘$wanted’: give its id (${matches.joinToString { it.id }}).")
        }
    }

    private suspend fun workoutPlan(): String {
        val plan = plan()
        if (plan.id == null) return if (planOnPhoneOnly(plan.space)) PLAN_ON_PHONE else "They have no workout plan yet. add_workout makes one."
        return pretty(buildJsonObject {
            put("planId", plan.id)
            put("workouts", JsonArray(plan.workouts.map { workout ->
                buildJsonObject {
                    put("id", workout.id)
                    put("name", workout.data.string("label").orEmpty())
                    put("exercises", JsonArray((workout.data["items"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.map { item ->
                        buildJsonObject {
                            put("exercise", item.string("exerciseId").orEmpty())
                            listOf("name", "sets", "reps", "rest", "note").forEach { key -> item[key]?.takeIf { it != JsonPrimitive("") }?.let { put(key, it) } }
                        }
                    }))
                }
            }))
        })
    }

    /** They train a plan of their own (a workout done with it says so), but no phone has sent it yet. */
    private suspend fun planOnPhoneOnly(space: Space): Boolean = all(space, "session").any { it.data.string("planId").orEmpty().startsWith("my-") }

    private fun findExercises(args: JsonObject): String {
        val found = Exercises.search(args.text("query").orEmpty(), args.text("body_part"), args.text("equipment"), args.text("muscle"))
        if (found.isEmpty()) return "No exercise like that. Try fewer words, or only a filter."
        val shown = found.take((args.int("limit") ?: 25).coerceIn(1, 100))
        return "${found.size} found${if (shown.size < found.size) ", the first ${shown.size}" else ""} (id | name | equipment | main muscle | others):\n" +
            shown.joinToString("\n") { "${it.id} | ${it.title} | ${it.equipment} | ${it.target} | ${it.secondary.joinToString(", ")}" }
    }

    /** [args]' exercises as the plan keeps them; one it [had] keeps what isn't said again. */
    private fun items(args: JsonObject, had: List<JsonObject> = emptyList()): JsonArray {
        val wanted = (args["exercises"] as? JsonArray).orEmpty()
        if (wanted.isEmpty()) throw ToolError("Give at least one exercise.")
        val items = wanted.mapIndexed { index, element ->
            val item = element as? JsonObject ?: throw ToolError("exercises[$index] should be an object.")
            val asked = item.need("exercise")
            val before = had.firstOrNull { it.string("exerciseId") == asked.trim() || it.string("name").equals(asked.trim(), ignoreCase = true) }
            val exercise = (before?.string("exerciseId")?.let(Exercises::byId) ?: Exercises.find(asked)) ?: throw ToolError(
                "No exercise ‘$asked’ in the catalogue." +
                    Exercises.search(asked).take(5).joinToString { "${it.title} (${it.id})" }.let { if (it.isEmpty()) " Look with find_exercises." else " Like it: $it." },
            )
            val dose = ExerciseDose.of(exercise.bodyPart, exercise.name)
            val reps = item.text("reps") ?: before?.string("reps") ?: dose.reps
            if (reps.none(Char::isDigit)) throw ToolError("exercises[$index].reps should have a number: \"8-10\", \"10/side\", \"30 s\".")
            JsonObject(before.orEmpty() + buildJsonObject {
                put("exerciseId", exercise.id)
                put("name", before?.string("name") ?: exercise.title)
                put("sets", item.int("sets") ?: before?.int("sets") ?: dose.sets)
                put("reps", reps)
                put("rest", item.text("rest") ?: before?.string("rest") ?: dose.rest)
                (item.string("note") ?: before?.string("note"))?.let { put("note", it) }
            })
        }
        items.groupBy { it.string("exerciseId") }.values.firstOrNull { it.size > 1 }?.let { throw ToolError("${it.first().string("name")} is there twice: give it once, with all its sets.") }
        return JsonArray(items)
    }

    /** A place for the [position]th workout among [others], between its neighbours; the last without one. */
    private fun place(others: List<Kept>, position: Int?): Double {
        val places = others.mapIndexed { index, it -> it.data.number("pos") ?: (index + 1.0) }
        val at = ((position ?: Int.MAX_VALUE) - 1).coerceIn(0, places.size)
        val before = places.getOrNull(at - 1)
        val after = places.getOrNull(at)
        return when {
            before != null && after != null -> (before + after) / 2
            before != null -> before + 1
            after != null -> after - 1
            else -> 1.0
        }
    }

    private suspend fun addWorkout(args: JsonObject): String {
        val name = args.need("name").trim()
        val items = items(args)
        val plan = plan()
        if (plan.id == null && planOnPhoneOnly(plan.space)) throw ToolError(PLAN_ON_PHONE)
        if (plan.workouts.any { it.data.string("label").equals(name, ignoreCase = true) }) {
            throw ToolError("There is already a workout called ‘$name’: give another name, or change it with edit_workout.")
        }
        val planId = plan.id ?: "my-${newKey(8)}"
        val id = "U${newKey(6)}"
        val workout = EntryChange("workout", id, buildJsonObject {
            put("id", id)
            put("planId", planId)
            put("label", name)
            put("items", items)
            put("pos", place(plan.workouts, args.int("position")))
        })
        check(plan.space, workout)
        // The first one comes with its plan, which only the phone and this write.
        val first = if (plan.id != null) emptyList() else listOf(
            EntryChange("plan", planId, buildJsonObject {
                put("id", planId)
                put("name", "My plan")
            }),
            EntryChange("active", "plan", buildJsonObject {
                put("planId", planId)
                put("start", today().toString())
            }),
        )
        tell(plan.space, io { store.push(me, plan.space.id, first + workout) })
        return "Added ‘$name’ to the workout plan, with ${items.size} ${if (items.size == 1) "exercise" else "exercises"} (workout/$id). The phone has it on its next sync."
    }

    private suspend fun editWorkout(args: JsonObject): String {
        val plan = plan()
        val found = plan.workout(args.need("workout"))
        val written = io {
            store.edit(me, plan.space.id, "workout", found.id) { now ->
                val before = now as? JsonObject ?: throw ToolError("That workout is no longer in the plan.")
                JsonObject(before + buildJsonObject {
                    args.text("name")?.let { put("label", it.trim()) }
                    if ("exercises" in args) put("items", items(args, (before["items"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }))
                    args.int("position")?.let { put("pos", place(plan.workouts - found, it)) }
                }).also { check(plan.space, EntryChange("workout", found.id, it)) }
            }
        }
        tell(plan.space, written)
        return "Changed ‘${args.text("name")?.trim() ?: found.data.string("label")}’ in the workout plan (workout/${found.id})."
    }

    private suspend fun removeWorkout(wanted: String): String {
        val plan = plan()
        val found = plan.workout(wanted)
        write(plan.space, EntryChange("workout", found.id, deleted = true))
        return "Took ‘${found.data.string("label")}’ out of the workout plan."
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
        check(space, change)
        tell(space, io { store.push(me, space.id, listOf(change)) })
    }

    private fun check(space: Space, change: EntryChange) {
        val problems = change.data?.let { EntrySchemas.check(space.module, change.collection, change.id, it) }.orEmpty()
        if (problems.isNotEmpty()) throw ToolError(problems.joinToString(" "))
        if (space.module == "workout" && change.collection == "workout") (change.data as? JsonObject)?.let { checkWorkout(change.id, it) }
    }

    /** What its shape can't say: exercises the app has, and an id the phone can keep it under. */
    private fun checkWorkout(id: String, workout: JsonObject) {
        if (!Regex("[A-Za-z0-9-]{1,40}").matches(id)) throw ToolError("A workout's id has only letters, digits and hyphens.")
        val items = (workout["items"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        if (items.isEmpty()) throw ToolError("A workout needs at least one exercise.")
        items.firstOrNull { Exercises.byId(it.string("exerciseId").orEmpty()) == null }?.let {
            throw ToolError("No exercise ${it.string("exerciseId")} in the catalogue: look with find_exercises.")
        }
        items.firstOrNull { item -> item.string("reps")?.none(Char::isDigit) == true }?.let { throw ToolError("${it.string("name")}'s reps should have a number.") }
    }

    private fun tell(space: Space, written: Pair<PushResult, List<String>>) {
        val (result, told) = written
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

    companion object {
        /** About this much data in one page for the assistant. */
        const val PAGE_BUDGET = 200_000

        const val PLAN_ON_PHONE = "Their workout plan is still only on the phone: once they open the latest version of the app there, signed in, it comes up and can be changed here."

        /** As the phone names its plans and workouts: short, and safe in a file's name. */
        fun newKey(length: Int): String = UUID.randomUUID().toString().replace("-", "").take(length)

        private val prettyJson = Json { prettyPrint = true }

        private val log = LoggerFactory.getLogger(Mcp::class.java)

        const val INSTRUCTIONS =
            "Myself Manager is one person's app: Tasks, Lists, Meal Planner, Health, Workout and Mind, each module with the person's " +
                "own space and the spaces shared with them. You act as the person, with their role in each space. Use the " +
                "add_ tools, log_food and log_workout for everyday things (add_workout for a workout to do, log_workout for one done); " +
                "list_spaces, get_entries, get_workout_plan and search to read; put_entry to change an entry whole (read it first)."

        /** 300, not 300.0. */
        fun plain(value: Double): JsonPrimitive = if (value % 1.0 == 0.0) JsonPrimitive(value.toLong()) else JsonPrimitive(value)

        /** Each macro, added up over the day's meals; a total no meal has is left out. */
        fun totals(meals: List<JsonElement>): JsonObject = buildJsonObject {
            EntrySchemas.MACROS.forEach { key ->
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

private fun input(required: Map<String, JsonObject> = emptyMap(), optional: Map<String, JsonObject> = emptyMap()) =
    JsonSchema.obj(required.keys.toList(), *(required + optional).toList().toTypedArray(), open = null)

private fun plannedExerciseSchema() = JsonSchema.obj(
    required = listOf("exercise"),
    "exercise" to string("Its id from find_exercises, or its exact name."),
    "sets" to integer(minimum = 1, maximum = 20),
    "reps" to string("\"8-10\", \"10/side\", or a time: \"30 s\", \"5 min\"."),
    "rest" to string("Between sets: \"60 s\", \"2 min\"."),
    "note" to string(),
)

private fun workoutExerciseSchema() = JsonSchema.obj(
    required = listOf("id", "name"),
    "id" to string("Catalogue id, as 0662."),
    "name" to string(),
    "datasetName" to string("Catalogue name; the shown name if left out."),
    "sets" to array(
        JsonSchema.obj(
            required = emptyList(),
            "kg" to number(),
            "reps" to integer(),
            "seconds" to integer("Work seconds, for a timed set."),
            "done" to JsonSchema.boolean(),
        ),
    ),
)

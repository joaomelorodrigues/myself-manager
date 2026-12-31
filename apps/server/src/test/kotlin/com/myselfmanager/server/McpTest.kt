package com.myselfmanager.server

import com.myselfmanager.app.sharelink.EntryChange
import com.myselfmanager.app.sharelink.KIND_PERSONAL
import com.myselfmanager.app.sharelink.Role
import com.myselfmanager.app.sharelink.Space
import io.ktor.http.contentType
import io.ktor.client.request.delete
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class McpTest {
    @Test
    fun anAssistantFindsWhereToSignIn() = serverTest {
        val refused = rpc(null, "initialize")
        assertEquals(HttpStatusCode.Unauthorized, refused.status)
        val challenge = assertNotNull(refused.headers[HttpHeaders.WWWAuthenticate])
        assertTrue("resource_metadata=\"${TestServer.PUBLIC_URL}/.well-known/oauth-protected-resource\"" in challenge, challenge)

        listOf("/.well-known/oauth-protected-resource", "/.well-known/oauth-protected-resource/mcp").forEach { path ->
            val metadata = json(client.get(path).bodyAsText())
            assertEquals("${TestServer.PUBLIC_URL}/mcp", metadata.text("resource"))
            assertEquals(listOf(TestServer.ISSUER), metadata.getValue("authorization_servers").jsonArray.map { it.jsonPrimitive.content })
            assertTrue("offline_access" in metadata.getValue("scopes_supported").jsonArray.map { it.jsonPrimitive.content })
        }
        // There is no stream to open: every answer comes back with its question.
        assertEquals(HttpStatusCode.MethodNotAllowed, client.get("/mcp") { signedInAs("ana") }.status)
    }

    @Test
    fun anAssistantsTokenOpensOnlyTheMcp() = serverTest {
        val token = TestServer.token("ana", client = "some-assistant")
        val started = client.post("/mcp") {
            bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody("""{"jsonrpc":"2.0","id":1,"method":"ping"}""")
        }
        assertEquals(HttpStatusCode.OK, started.status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/me") { bearerAuth(token) }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.delete("/me") { bearerAuth(token) }.status)
    }

    @Test
    fun itStartsAndSaysWhatItCanDo() = serverTest {
        val started = answer(rpc("ana", "initialize", buildJsonObject { put("protocolVersion", "2025-06-18") }))
        assertEquals("2025-06-18", started.result.text("protocolVersion"))
        assertEquals("myself-manager", started.result.getValue("serverInfo").jsonObject.text("name"))
        assertNotNull(started.result.getValue("capabilities").jsonObject["tools"])
        // A version it doesn't know: it says the one it speaks.
        assertEquals(Mcp.VERSIONS.first(), answer(rpc("ana", "initialize", buildJsonObject { put("protocolVersion", "1999-01-01") })).result.text("protocolVersion"))

        assertEquals(HttpStatusCode.Accepted, rpc("ana", "notifications/initialized", id = null).status)
        assertTrue(answer(rpc("ana", "ping")).result.isEmpty())

        val tools = answer(rpc("ana", "tools/list")).result.getValue("tools").jsonArray.map { it.jsonObject }
        assertEquals(
            listOf("list_spaces", "get_entries", "get_entry", "search", "put_entry", "delete_entry", "add_task", "add_to_list", "log_food", "log_workout", "get_workout_plan", "find_exercises", "add_workout", "edit_workout", "remove_workout", "add_recipe"),
            tools.map { it.text("name") },
        )
        tools.forEach { tool -> assertEquals("object", tool.getValue("inputSchema").jsonObject.text("type")) }

        assertEquals(-32601, answer(rpc("ana", "resources/list")).error.getValue("code").jsonPrimitive.int)
        assertEquals(-32602, answer(rpc("ana", "tools/call", buildJsonObject { put("name", "fly") })).error.getValue("code").jsonPrimitive.int)
    }

    @Test
    fun aPageElsewhereCantUseItInThePersonsName() = serverTest {
        val response = client.post("/mcp") {
            signedInAs("ana")
            header(HttpHeaders.Origin, "http://evil.test")
            setBody(TextContent(message("ping").toString(), ContentType.Application.Json))
        }
        assertEquals(HttpStatusCode.Forbidden, response.status)
    }

    @Test
    fun aTaskAddedByTheAssistantIsInThePersonsTasks() = serverTest {
        val added = tool("ana", "add_task", "name" to "  Call the plumber ", "due" to "2026-12-20", "priority" to "high")
        assertFalse(added.failed, added.text)
        val tasks = own("ana", "tasks")
        val task = pull("ana", tasks.id).entries.single()
        assertEquals("task", task.collection)
        val data = task.data!!.jsonObject
        assertEquals(task.id, data.text("id"))
        assertEquals("Call the plumber", data.text("name"))
        assertEquals("2026-12-20", data.text("due"))
        assertEquals("high", data.text("priority"))
        assertEquals(today().toString(), data.text("createdOn"))
        assertTrue("task/${task.id}" in added.text, added.text)

        // In a project, by its name: in its first section.
        push(
            "ana", tasks.id,
            EntryChange(
                "project", "p1",
                buildJsonObject {
                    put("id", "p1")
                    put("name", "Home")
                    put("sections", buildJsonArray { add(buildJsonObject { put("id", "s1"); put("name", "Repairs") }) })
                },
            ),
        )
        assertFalse(tool("ana", "add_task", "name" to "Fix the tap", "project" to "home").failed)
        val fix = pull("ana", tasks.id).entries.last().data!!.jsonObject
        assertEquals("p1", fix.text("projectId"))
        assertEquals("s1", fix.text("sectionId"))

        val nowhere = tool("ana", "add_task", "name" to "Paint", "project" to "Garden")
        assertTrue(nowhere.failed)
        assertEquals("No project called ‘Garden’. Projects: Home.", nowhere.text)
        assertTrue(tool("ana", "add_task", "name" to "Paint", "due" to "tomorrow").failed)
    }

    @Test
    fun whatDoesntFitTheModuleIsRefused() = serverTest {
        val tasks = own("ana", "tasks")
        val wrong = tool(
            "ana", "put_entry",
            "space_id" to tasks.id, "collection" to "task", "id" to "t1",
            "data" to buildJsonObject {
                put("id", "t1")
                put("title", "Call")
            },
        )
        assertTrue(wrong.failed)
        assertTrue("task.name is missing." in wrong.text, wrong.text)
        assertTrue("task.title isn't one of its fields" in wrong.text, wrong.text)
        assertTrue(pull("ana", tasks.id).entries.isEmpty())

        // A day of Mind is the phone's record.
        val mind = own("ana", "mind")
        val record = tool("ana", "put_entry", "space_id" to mind.id, "collection" to "day", "id" to "2026-12-14", "data" to buildJsonObject { put("date", "2026-12-14") })
        assertTrue(record.failed)
        assertEquals("mind's day entries are written by the phone only.", record.text)
        push("ana", mind.id, EntryChange("day", "2026-12-14", buildJsonObject { put("date", "2026-12-14") }))
        assertTrue(tool("ana", "delete_entry", "space_id" to mind.id, "collection" to "day", "id" to "2026-12-14").failed)
        assertFalse(pull("ana", mind.id).entries.single().deleted)

        // A finished workout may be written, then deleted.
        val workout = own("ana", "workout")
        val session = buildJsonObject {
            put("date", "2026-12-14")
            put("week", 1)
            put("day", "home")
            put("finishedAt", "2026-12-14T19:00:00Z")
            put("planId", "home-12")
            put("planName", "Full body at home")
        }
        assertFalse(tool("ana", "put_entry", "space_id" to workout.id, "collection" to "session", "id" to "2026-12-14_home", "data" to session).failed)
        assertFalse(tool("ana", "delete_entry", "space_id" to workout.id, "collection" to "session", "id" to "2026-12-14_home").failed)
        assertTrue(pull("ana", workout.id).entries.single().deleted)

        // A good one, changed and deleted.
        val task = buildJsonObject {
            put("id", "t1")
            put("name", "Call")
        }
        assertFalse(tool("ana", "put_entry", "space_id" to tasks.id, "collection" to "task", "id" to "t1", "data" to task).failed)
        val read = tool("ana", "get_entry", "space_id" to tasks.id, "collection" to "task", "id" to "t1")
        assertEquals(task, json(read.text).getValue("data"))
        assertFalse(tool("ana", "delete_entry", "space_id" to tasks.id, "collection" to "task", "id" to "t1").failed)
        assertTrue(pull("ana", tasks.id).entries.single().deleted)
        assertTrue(tool("ana", "get_entry", "space_id" to tasks.id, "collection" to "task", "id" to "t1").failed)
    }

    @Test
    fun theAssistantHasThePersonsRoles() = serverTest {
        val groceries = groceries("ana", "bob" to Role.EDITOR, "rui" to Role.VIEWER)

        val added = tool("bob", "add_to_list", "list" to "groceries", "title" to "Oat milk")
        assertFalse(added.failed, added.text)
        val item = pull("ana", groceries.id).entries.last()
        assertEquals("item", item.collection)
        assertEquals("L1", item.data!!.jsonObject.text("listId"))
        assertEquals("Oat milk", item.data!!.jsonObject.text("title"))

        val viewer = tool("rui", "add_to_list", "list" to "Groceries", "title" to "Bread")
        assertTrue(viewer.failed)
        assertEquals("‘Groceries’ is shared with you to view only.", viewer.text)
        val put = tool("rui", "put_entry", "space_id" to groceries.id, "collection" to "item", "id" to item.id, "data" to item.data!!)
        assertTrue(put.failed)
        assertEquals("You can only view this.", put.text)
        // But reads it.
        val read = json(tool("rui", "get_entries", "space_id" to groceries.id, "collection" to "item").text)
        assertEquals(listOf("Oat milk"), read.getValue("entries").jsonArray.map { it.jsonObject.getValue("data").jsonObject.text("title") })

        // Someone not in it: there is no such space.
        assertEquals("No such space.", tool("eve", "get_entries", "space_id" to groceries.id).text)
        val spaces = json("{\"s\":" + tool("rui", "list_spaces", "module" to "lists").text + "}").getValue("s").jsonArray.map { it.jsonObject }
        assertEquals(listOf("viewer"), spaces.map { it.text("role") })
    }

    @Test
    fun aCollectionsNewItemGetsTheStateTheListAddsWith() = serverTest {
        val lists = own("ana", "lists")
        push(
            "ana", lists.id,
            EntryChange(
                "list", "films",
                buildJsonObject {
                    put("id", "films")
                    put("name", "Films")
                    put("kind", "films")
                    put("addAs", "watching")
                },
            ),
        )
        assertFalse(tool("ana", "add_to_list", "list" to "Films", "title" to "Arrival", "note" to "From Rui").failed)
        val item = pull("ana", lists.id).entries.last().data!!.jsonObject
        assertEquals("watching", item.text("status"))
        assertEquals("From Rui", item.text("note"))
        assertEquals("No list called ‘Books’. Lists: Films.", tool("ana", "add_to_list", "list" to "Books", "title" to "Dune").text)
    }

    @Test
    fun foodIsLoggedAndTheDayAddedUp() = serverTest {
        val first = tool("ana", "log_food", "date" to "2026-12-14", "meal" to "lunch", "time" to "13:00", "description" to "Lentil soup", "kcal" to 300, "protein_g" to 12.5)
        assertFalse(first.failed, first.text)
        val second = tool("ana", "log_food", "date" to "2026-12-14", "meal" to "snack", "description" to "An apple", "kcal" to 95)
        assertEquals("Logged snack on 2026-12-14. The day so far: 395 kcal, 13 g protein.", second.text)

        val vitals = own("ana", "vitals")
        val day = pull("ana", vitals.id).entries.single { !it.deleted }
        assertEquals("food" to "2026-12-14", day.collection to day.id)
        val data = day.data!!.jsonObject
        assertEquals(listOf("lunch", "snack"), data.getValue("meals").jsonArray.map { it.jsonObject.text("meal") })
        assertEquals(
            buildJsonObject {
                put("kcal", 395)
                put("protein_g", 12.5)
            },
            data.getValue("day_totals"),
        )
        assertTrue(tool("ana", "log_food", "date" to "Monday", "meal" to "lunch", "description" to "Soup").failed)
    }

    @Test
    fun mealsLoggedAtOnceAreAllKept() = serverTest {
        coroutineScope {
            (1..8).map { async(Dispatchers.IO) { tool("ana", "log_food", "date" to "2026-12-14", "meal" to "snack $it", "description" to "Nuts", "kcal" to 100) } }.awaitAll()
        }.forEach { assertFalse(it.failed, it.text) }
        val day = pull("ana", own("ana", "vitals").id).entries.single().data!!.jsonObject
        assertEquals(8, day.getValue("meals").jsonArray.size)
        assertEquals(800, day.getValue("day_totals").jsonObject.getValue("kcal").jsonPrimitive.int)
    }

    @Test
    fun aHomeWorkoutIsLoggedAndThePhoneCanReadIt() = serverTest {
        val added = tool(
            "ana", "log_workout",
            "date" to "2026-12-14",
            "durationMinutes" to 40,
            "notes" to "At home",
            "exercises" to buildJsonArray {
                add(buildJsonObject {
                    put("id", "0662")
                    put("name", "Push-up")
                    put("sets", buildJsonArray {
                        add(buildJsonObject { put("reps", 10) })
                        add(buildJsonObject { put("reps", 8) })
                    })
                })
            },
        )
        assertFalse(added.failed, added.text)
        assertEquals("Logged workout 2026-12-14_home (1 exercises) in Workout.", added.text)
        val workout = own("ana", "workout")
        val data = pull("ana", workout.id).entries.single { !it.deleted }.data!!.jsonObject
        assertEquals("home-12", data.text("planId"))
        assertEquals("Full body at home", data.text("planName"))
        assertEquals("At home", data.text("notes"))
        assertEquals(40, data.getValue("durationMinutes").jsonPrimitive.int)
        assertEquals("Push-up", data.getValue("exercises").jsonArray.single().jsonObject.text("name"))
        assertEquals(2, data.getValue("exercises").jsonArray.single().jsonObject.getValue("sets").jsonArray.size)
        assertTrue(tool("ana", "log_workout", "date" to "2026-12-14", "exercises" to buildJsonArray {
            add(buildJsonObject { put("id", "0662"); put("name", "Push-up") })
        }).failed)
        assertFalse(tool("ana", "log_workout", "date" to "2026-12-14", "replace" to true, "exercises" to buildJsonArray {
            add(buildJsonObject { put("id", "0662"); put("name", "Push-up") })
        }).failed)
        assertTrue(tool("ana", "log_workout", "exercises" to JsonArray(emptyList())).failed)
    }

    private fun exercises(vararg wanted: Map<String, Any>) = JsonArray(wanted.map { one -> JsonObject(one.mapValues { (_, value) -> value.toJson() }) })

    private suspend fun ServerTestScope.workouts(user: String): List<JsonObject> =
        json(tool(user, "get_workout_plan").text).getValue("workouts").jsonArray.map { it.jsonObject }

    @Test
    fun aWorkoutToDoGoesIntoThePlan() = serverTest {
        // The first one makes the plan.
        val added = tool("ana", "add_workout", "name" to "Home", "exercises" to exercises(mapOf("exercise" to "0662", "reps" to "8-12"), mapOf("exercise" to "Mountain Climber", "sets" to 4, "reps" to "30 s", "rest" to "45 s")))
        assertFalse(added.failed, added.text)
        val space = own("ana", "workout")
        val kept = pull("ana", space.id).entries.associateBy { it.collection }
        val planId = kept.getValue("plan").id
        assertTrue(planId.startsWith("my-"))
        assertEquals(planId, kept.getValue("active").data!!.jsonObject.text("planId"))
        val data = kept.getValue("workout").data!!.jsonObject
        assertEquals(planId, data.text("planId"))
        val items = data.getValue("items").jsonArray.map { it.jsonObject }
        assertEquals(listOf("0662" to "Push-up", "0630" to "Mountain climber"), items.map { it.text("exerciseId") to it.text("name") })
        assertEquals(listOf("3" to "60 s", "4" to "45 s"), items.map { it.text("sets") to it.text("rest") })

        // Another goes in the same plan, where it is asked for.
        assertFalse(tool("ana", "add_workout", "name" to "Legs", "position" to 1, "exercises" to exercises(mapOf("exercise" to "0043"))).failed)
        assertEquals(listOf("Legs", "Home"), workouts("ana").map { it.text("name") })
        assertEquals(1, pull("ana", space.id).entries.count { it.collection == "plan" })
        assertTrue(tool("ana", "add_workout", "name" to "home", "exercises" to exercises(mapOf("exercise" to "0043"))).failed)

        // Nobody else's.
        assertTrue("no workout plan" in tool("bob", "get_workout_plan").text)
    }

    @Test
    fun aWorkoutOfThePlanIsChangedAndTakenOut() = serverTest {
        // As the phone sent it, with what only it knows.
        val space = own("ana", "workout")
        fun day(id: String, label: String, pos: Int) = EntryChange("workout", id, json("""{"id":"$id","planId":"my-1","label":"$label","pos":$pos,"items":[{"exerciseId":"0662","name":"Push-up","gif":"0662-x.gif","sets":3,"reps":"10–12","rest":"60 s","note":"Slow"}]}"""))
        push("ana", space.id, EntryChange("plan", "my-1", json("""{"id":"my-1","name":"My plan"}""")), EntryChange("active", "plan", json("""{"planId":"my-1","start":"2026-11-23"}""")), day("Ua", "Push", 1), day("Ub", "Pull", 2))

        val changed = tool("ana", "edit_workout", "workout" to "push", "name" to "Chest", "position" to 2, "exercises" to exercises(mapOf("exercise" to "0662", "sets" to 5), mapOf("exercise" to "0025")))
        assertFalse(changed.failed, changed.text)
        assertEquals(listOf("Pull", "Chest"), workouts("ana").map { it.text("name") })
        val items = pull("ana", space.id).entries.last { it.id == "Ua" }.data!!.jsonObject.getValue("items").jsonArray.map { it.jsonObject }
        // The one it had keeps what wasn't said again.
        assertEquals(listOf("5", "10–12", "Slow", "0662-x.gif"), listOf("sets", "reps", "note", "gif").map { items[0].text(it) })
        assertEquals("0025", items[1].text("exerciseId"))

        assertFalse(tool("ana", "remove_workout", "workout" to "Pull").failed)
        assertEquals(listOf("Chest"), workouts("ana").map { it.text("name") })
        assertTrue(tool("ana", "remove_workout", "workout" to "Pull").failed)
    }

    @Test
    fun aWorkoutThePhoneCouldntTrainIsRefused() = serverTest {
        val unknown = tool("ana", "add_workout", "name" to "Home", "exercises" to exercises(mapOf("exercise" to "push up on the moon")))
        assertTrue(unknown.failed && "find_exercises" in unknown.text, unknown.text)
        val near = tool("ana", "add_workout", "name" to "Home", "exercises" to exercises(mapOf("exercise" to "goblet squat")))
        assertTrue(near.failed && "goblet squat" in near.text, near.text)
        assertTrue(tool("ana", "add_workout", "name" to "Home", "exercises" to JsonArray(emptyList())).failed)
        assertTrue(tool("ana", "add_workout", "name" to "Home", "exercises" to exercises(mapOf("exercise" to "0662", "reps" to "many"))).failed)
        assertTrue(tool("ana", "add_workout", "name" to "Home", "exercises" to exercises(mapOf("exercise" to "0662"), mapOf("exercise" to "push-up"))).failed)
        // Nor whole, through put_entry; and the plan itself is the phone's.
        val space = own("ana", "workout")
        fun put(id: String, exercise: String) = arrayOf("space_id" to space.id, "collection" to "workout", "id" to id, "data" to json("""{"id":"$id","planId":"my-1","label":"Home","items":[{"exerciseId":"$exercise","name":"X"}]}"""))
        assertTrue(tool("ana", "put_entry", *put("Ua", "9999")).failed)
        assertTrue(tool("ana", "put_entry", *put("../a", "0662")).failed)
        assertFalse(tool("ana", "put_entry", *put("Ua", "0662")).failed)
        assertTrue(tool("ana", "put_entry", "space_id" to space.id, "collection" to "plan", "id" to "my-1", "data" to json("""{"id":"my-1","name":"X"}""")).failed)
    }

    @Test
    fun aPlanStillOnThePhoneIsNotDoubled() = serverTest {
        // Workouts done with a plan of theirs, from an app that didn't send the plan yet.
        push("ana", own("ana", "workout").id, EntryChange("session", "2026-12-20_Ua", json("""{"date":"2026-12-20","week":4,"day":"Ua","planId":"my-1","planName":"My plan","exercises":[]}""")))
        val added = tool("ana", "add_workout", "name" to "Home", "exercises" to exercises(mapOf("exercise" to "0662")))
        assertTrue(added.failed && "latest version" in added.text, added.text)
        assertTrue("only on the phone" in tool("ana", "get_workout_plan").text)
    }

    @Test
    fun exercisesAreFoundByWordsAndFilters() = serverTest {
        val pushUps = tool("ana", "find_exercises", "query" to "push up", "equipment" to "body weight", "limit" to 5)
        assertEquals("0662 | Push-up | body weight | pectorals | triceps, deltoids, core", pushUps.text.lines()[1])
        assertEquals(6, pushUps.text.lines().size)
        assertTrue(tool("ana", "find_exercises", "muscle" to "glutes", "equipment" to "body weight").text.lines().drop(1).all { "| body weight | glutes |" in it })
        assertTrue("No exercise" in tool("ana", "find_exercises", "query" to "teleport").text)
    }

    @Test
    fun aRecipeGoesToTheHouseholdsMealPlanner() = serverTest {
        val home = newSpace("ana", module = "meals", kind = "household", title = "Home")
        val added = tool(
            "ana", "add_recipe",
            "name" to "Shakshuka",
            "ingredients" to buildJsonArray { add(JsonPrimitive("6 eggs")); add(JsonPrimitive("Sauce:")); add(JsonPrimitive("1 tin tomatoes")) },
            "directions" to buildJsonArray { add(JsonPrimitive("Simmer the sauce.")) },
            "servings" to "4 servings",
            "totalMinutes" to 30,
            "sourceUrl" to "https://example.com/shakshuka",
        )
        assertFalse(added.failed, added.text)
        assertTrue("‘Home’" in added.text, added.text)
        val recipe = pull("ana", home.id).entries.single().data!!.jsonObject
        assertEquals("Shakshuka", recipe.text("name"))
        assertEquals(3, recipe.getValue("ingredients").jsonArray.size)
        assertEquals(30, recipe.getValue("totalMinutes").jsonPrimitive.int)
        assertEquals(today().toString(), recipe.text("added"))

        // Someone in no household: their own.
        assertFalse(tool("bob", "add_recipe", "name" to "Toast", "ingredients" to JsonArray(emptyList()), "directions" to JsonArray(emptyList())).failed)
        assertEquals(1, pull("bob", own("bob", "meals").id).entries.size)
    }

    @Test
    fun searchLooksInThePersonsSpacesOnly() = serverTest {
        val groceries = groceries("ana")
        push("ana", groceries.id, EntryChange("item", "i1", item("i1", "Oat milk")))
        push("bob", own("bob", "lists").id, EntryChange("item", "i2", item("i2", "Oat biscuits")))

        val found = tool("ana", "search", "query" to "OAT")
        assertFalse(found.failed, found.text)
        val hits = json("{\"s\":" + found.text + "}").getValue("s").jsonArray.map { it.jsonObject }
        assertEquals(listOf("i1"), hits.map { it.text("id") })
        assertEquals(groceries.id, hits.single().text("space_id"))
        assertEquals("Groceries", hits.single().text("space"))

        // Taken as written, not as a pattern.
        assertEquals("Nothing with \"%\" in it.", tool("ana", "search", "query" to "%").text)
        assertEquals("Nothing with \"oat\" in it.", tool("ana", "search", "query" to "oat", "module" to "tasks").text)
    }

    // ------------------------------------------------------------------ Helpers

    private class Answer(val result: JsonObject, val error: JsonObject)

    private class ToolResult(val text: String, val failed: Boolean)

    private fun message(method: String, params: JsonObject? = null, id: Int? = 1) = buildJsonObject {
        put("jsonrpc", "2.0")
        id?.let { put("id", it) }
        put("method", method)
        params?.let { put("params", it) }
    }

    private suspend fun ServerTestScope.rpc(user: String?, method: String, params: JsonObject? = null, id: Int? = 1): HttpResponse =
        client.post("/mcp") {
            user?.let { signedInAs(it) }
            header(HttpHeaders.Accept, "application/json, text/event-stream")
            setBody(TextContent(message(method, params, id).toString(), ContentType.Application.Json))
        }

    private suspend fun answer(response: HttpResponse): Answer {
        assertEquals(HttpStatusCode.OK, response.status)
        val body = json(response.bodyAsText())
        assertEquals("2.0", body.text("jsonrpc"))
        val empty = JsonObject(emptyMap())
        return Answer(body["result"]?.jsonObject ?: empty, body["error"]?.jsonObject ?: empty)
    }

    private suspend fun ServerTestScope.tool(user: String, name: String, vararg arguments: Pair<String, Any>): ToolResult {
        val result = answer(
            rpc(
                user, "tools/call",
                buildJsonObject {
                    put("name", name)
                    put("arguments", JsonObject(arguments.associate { (key, value) -> key to value.toJson() }))
                },
            ),
        ).result
        val content = result.getValue("content").jsonArray.single().jsonObject
        assertEquals("text", content.text("type"))
        return ToolResult(content.text("text")!!, result.getValue("isError").jsonPrimitive.boolean)
    }

    /** [user]'s own space of [module]. */
    private fun ServerTestScope.own(user: String, module: String): Space {
        store.upsertUser(user, user, user)
        return store.createSpace(user, com.myselfmanager.app.sharelink.NewSpace(module, KIND_PERSONAL, ""))
    }

    /** [owner]'s shared list "Groceries" (list/L1), with [others] in it. */
    private suspend fun ServerTestScope.groceries(owner: String, vararg others: Pair<String, Role>): Space {
        val space = sharedSpace(owner, *others)
        push(
            owner, space.id,
            EntryChange(
                "list", "L1",
                buildJsonObject {
                    put("id", "L1")
                    put("name", "Groceries")
                },
            ),
        )
        return space
    }

    private fun item(id: String, title: String) = buildJsonObject {
        put("id", id)
        put("listId", "L1")
        put("title", title)
    }

    private fun today() = LocalDate.now(ZoneId.of("Europe/Lisbon"))

    private fun json(text: String) = Json.parseToJsonElement(text).jsonObject

    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.content

    private fun Any.toJson(): JsonElement = when (this) {
        is JsonElement -> this
        is String -> JsonPrimitive(this)
        is Number -> JsonPrimitive(this)
        is Boolean -> JsonPrimitive(this)
        else -> error("Not JSON: $this")
    }
}

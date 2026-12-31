package com.myselfmanager.app.sharelink

import com.myselfmanager.app.sharelink.JsonSchema.array
import com.myselfmanager.app.sharelink.JsonSchema.boolean
import com.myselfmanager.app.sharelink.JsonSchema.integer
import com.myselfmanager.app.sharelink.JsonSchema.number
import com.myselfmanager.app.sharelink.JsonSchema.obj
import com.myselfmanager.app.sharelink.JsonSchema.string
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * What an entry written from outside the app (an assistant, through the server's MCP) must look
 * like: a JSON Schema per module and collection, as the module writes it. Each module has a test
 * that its own entries pass, with every field it writes and no other.
 *
 * Only what a person edits is here: Tasks, Lists, Meal Planner, Health's food, and Workout's
 * sessions and the workouts of its plan. A day of Mind or of health is the phone's record, and is only read from outside.
 */
object EntrySchemas {
    /** A task's priorities. */
    val PRIORITIES = listOf("high", "medium", "low")

    /** What a meal's and a day's food totals may have, in this order. */
    val MACROS = listOf("kcal", "protein_g", "carbs_g", "fat_g", "fiber_g")

    private val day = string(pattern = DAY)
    private val maybeDay = nullable("string", pattern = DAY)

    private val project = obj(
        required = listOf("id", "name"),
        "id" to string(minLength = 1),
        "name" to string(minLength = 1),
        "color" to integer(),
        "sections" to array(obj(listOf("id", "name"), "id" to string(minLength = 1), "name" to string())),
    )

    private val task = obj(
        required = listOf("id", "name"),
        "id" to string(minLength = 1),
        "name" to string(minLength = 1),
        "notes" to string(),
        "done" to boolean(),
        "completedOn" to maybeDay,
        "due" to maybeDay,
        "repeat" to nullable("string", enum = listOf("daily", "weekly", "monthly", "yearly")),
        "priority" to nullable("string", enum = PRIORITIES),
        "projectId" to nullable("string"),
        "sectionId" to nullable("string"),
        "subtasks" to array(obj(listOf("id", "name"), "id" to string(minLength = 1), "name" to string(), "done" to boolean())),
        "createdOn" to string(),
        "nextId" to nullable("string"),
        "pos" to nullable("number"),
    )

    private val list = obj(
        required = listOf("id", "name"),
        "id" to string(minLength = 1),
        "name" to string(minLength = 1),
        "kind" to nullable("string"),
        "color" to integer(),
        "addAs" to nullable("string"),
        "sort" to nullable("string"),
        "createdOn" to string(),
    )

    private val siteRecord = obj(
        required = listOf("source"),
        "source" to string(minLength = 1),
        "sourceId" to string(),
        "url" to nullable("string"),
        "image" to nullable("string"),
        "imageAlt" to nullable("string"),
        "year" to nullable("integer"),
        "subtitle" to nullable("string"),
        "originalTitle" to nullable("string"),
        "synopsis" to nullable("string"),
        "genres" to array(string()),
        "total" to nullable("integer"),
    )

    private val item = obj(
        required = listOf("id", "listId", "title"),
        "id" to string(minLength = 1),
        "listId" to string(minLength = 1),
        "title" to string(minLength = 1),
        "done" to boolean(),
        "status" to nullable("string"),
        "rating" to nullable("integer", minimum = 1, maximum = 5),
        "note" to string(),
        "progress" to nullable("integer", minimum = 0),
        "addedOn" to string(),
        "doneOn" to maybeDay,
        "record" to nullableObject(siteRecord),
        "pos" to nullable("number"),
    )

    private val recipe = obj(
        required = listOf("id", "name"),
        "id" to string(minLength = 1),
        "name" to string(minLength = 1),
        "description" to string(),
        "ingredients" to array(string()),
        "directions" to array(string()),
        "servings" to string(),
        "prepMinutes" to nullable("integer", minimum = 0),
        "cookMinutes" to nullable("integer", minimum = 0),
        "totalMinutes" to nullable("integer", minimum = 0),
        "categories" to array(string()),
        "rating" to integer(minimum = 0, maximum = 5),
        "favourite" to boolean(),
        "notes" to string(),
        "nutrition" to string(),
        "source" to string(),
        "sourceUrl" to nullable("string"),
        "image" to nullable("string"),
        "added" to string(),
        "cooked" to array(day),
    )

    private val meal = obj(
        required = listOf("id", "day"),
        "id" to string(minLength = 1),
        "day" to day,
        "slot" to string(enum = listOf("breakfast", "lunch", "dinner", "snack")),
        "recipeId" to nullable("string"),
        "text" to string(),
        "scale" to number(),
        "done" to boolean(),
    )

    private val grocery = obj(
        required = listOf("id", "name"),
        "id" to string(minLength = 1),
        "name" to string(minLength = 1),
        "quantity" to nullable("number"),
        "unit" to string(),
        "note" to string(),
        "aisle" to string(),
        "recipes" to array(string()),
        "done" to boolean(),
    )

    private val pantry = obj(
        required = listOf("id", "name"),
        "id" to string(minLength = 1),
        "name" to string(minLength = 1),
        "aisle" to string(),
        "expires" to maybeDay,
    )

    private val aisle = obj(listOf("aisle"), "aisle" to string(minLength = 1))

    private val totals = obj(required = emptyList(), *MACROS.map { it to nullable("number", minimum = 0) }.toTypedArray(), open = true)

    /** A day's food, as an assistant logs it: its meals, each with what it had, and the day's totals. */
    private val food = obj(
        required = listOf("meals"),
        "date" to day,
        "meals" to array(
            obj(
                required = listOf("meal"),
                "meal" to string(minLength = 1),
                "time" to nullable("string"),
                "description" to nullable("string"),
                "totals" to nullableObject(totals),
                open = true,
            ),
        ),
        "day_totals" to nullableObject(totals),
        open = true,
    )

    private val loggedSet = obj(
        required = emptyList(),
        "kg" to nullable("number", minimum = 0),
        "reps" to nullable("integer", minimum = 0),
        "done" to boolean(),
        "seconds" to nullable("integer", minimum = 0),
    )

    private val loggedExercise = obj(
        required = listOf("id", "name", "datasetName"),
        "id" to string(minLength = 1),
        "name" to string(minLength = 1),
        "datasetName" to string(minLength = 1),
        "substitute" to boolean(),
        "sets" to array(loggedSet),
        "leftOut" to boolean(),
    )

    private val planned = obj(
        required = listOf("exerciseId", "name"),
        "exerciseId" to string(minLength = 1),
        "name" to string(minLength = 1),
        "datasetName" to string(),
        "target" to string(),
        "secondary" to string(),
        "equip" to string(),
        "steps" to array(string()),
        "gif" to string(),
        "legs" to boolean(),
        "sets" to integer(minimum = 1, maximum = 20),
        "reps" to string(minLength = 1),
        "rest" to string(),
        "rpe" to string(),
        "note" to string(),
    )

    /** A workout of the plan, to do. The phone fills in what the catalogue knows of an exercise. */
    private val workout = obj(
        required = listOf("id", "planId", "label", "items"),
        "id" to string(minLength = 1),
        "planId" to string(minLength = 1),
        "label" to string(minLength = 1),
        "items" to array(planned),
        "pos" to nullable("number"),
    )

    /** A finished workout, as the phone writes it (without `uploaded`). */
    private val session = obj(
        required = listOf("date", "week", "day", "finishedAt"),
        "date" to day,
        "week" to integer(minimum = 1),
        "day" to string(minLength = 1),
        "walkInstead" to boolean(),
        "startedAt" to nullable("string"),
        "finishedAt" to string(minLength = 1),
        "durationMinutes" to nullable("integer", minimum = 0),
        "notes" to string(),
        "sleepHours" to nullable("number", minimum = 0),
        "hrvMs" to nullable("number", minimum = 0),
        "restingHr" to nullable("integer", minimum = 0),
        "exercises" to array(loggedExercise),
        "planId" to string(minLength = 1),
        "planName" to string(minLength = 1),
    )

    /** The schema of each (module, collection) that may be written from outside. */
    val all: Map<Pair<String, String>, JsonObject> = mapOf(
        ("tasks" to "project") to project,
        ("tasks" to "task") to task,
        ("lists" to "list") to list,
        ("lists" to "item") to item,
        ("meals" to "recipe") to recipe,
        ("meals" to "meal") to meal,
        ("meals" to "grocery") to grocery,
        ("meals" to "pantry") to pantry,
        ("meals" to "aisle") to aisle,
        ("vitals" to "food") to food,
        ("workout" to "session") to session,
        ("workout" to "workout") to workout,
    )

    fun of(module: String, collection: String): JsonObject? = all[module to collection]

    /** The fields an entry of [module]'s [collection] may have; empty for one only the phone writes. */
    fun fields(module: String, collection: String): Set<String> =
        of(module, collection)?.get("properties")?.jsonObject?.keys.orEmpty()

    /**
     * What is wrong with [data] as [module]'s [collection] entry [id], in plain words; empty when
     * nothing is. An entry with an `id` field must have its own id there.
     */
    fun check(module: String, collection: String, id: String, data: JsonElement): List<String> {
        val schema = of(module, collection) ?: return listOf("$module's $collection entries are written by the phone only.")
        val problems = mutableListOf<String>()
        validate(schema, data, collection, problems)
        if ("id" in fields(module, collection)) {
            val own = (data as? JsonObject)?.get("id")?.let { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
            if (own != null && own != id) problems += "$collection.id is \"$own\", but the entry is \"$id\"."
        }
        if (module == "workout" && collection == "session") {
            val body = data as? JsonObject
            val date = body?.get("date")?.let { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
            val day = body?.get("day")?.let { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
            if (date != null && day != null && id != "${date}_$day") {
                problems += "session id should be ${date}_$day."
            }
        }
        return problems
    }

    /** The subset of JSON Schema the schemas above use. */
    private fun validate(schema: JsonObject, value: JsonElement, at: String, problems: MutableList<String>) {
        val types = when (val type = schema["type"]) {
            is JsonPrimitive -> listOf(type.content)
            is JsonArray -> type.map { it.jsonPrimitive.content }
            else -> emptyList()
        }
        val actual = typeOf(value)
        if (types.isNotEmpty() && types.none { it == actual || (it == "number" && actual == "integer") }) {
            problems += "$at should be ${types.joinToString(" or ")}, not $actual."
            return
        }
        if (value is JsonNull) return
        schema["enum"]?.jsonArray?.let { allowed ->
            if (value !in allowed) problems += "$at should be one of ${allowed.joinToString { it.jsonPrimitive.content }}."
        }
        if (value is JsonPrimitive) {
            if (value.isString) {
                schema["minLength"]?.jsonPrimitive?.longOrNull?.let { if (value.content.length < it) problems += "$at can't be empty." }
                schema["pattern"]?.jsonPrimitive?.content?.let { if (!Regex(it).matches(value.content)) problems += "$at should be a day, as 2026-12-14." }
            } else {
                val number = value.doubleOrNull
                schema["minimum"]?.jsonPrimitive?.doubleOrNull?.let { if (number != null && number < it) problems += "$at should be at least ${it.plain()}." }
                schema["maximum"]?.jsonPrimitive?.doubleOrNull?.let { if (number != null && number > it) problems += "$at should be at most ${it.plain()}." }
            }
        }
        if (value is JsonArray) {
            val items = schema["items"]?.jsonObject ?: return
            value.forEachIndexed { index, element -> validate(items, element, "$at[$index]", problems) }
        }
        if (value is JsonObject) {
            val properties = schema["properties"]?.jsonObject ?: JsonObject(emptyMap())
            schema["required"]?.jsonArray?.forEach { name ->
                val key = name.jsonPrimitive.content
                if (key !in value) problems += "$at.$key is missing."
            }
            val open = schema["additionalProperties"]?.jsonPrimitive?.booleanOrNull ?: true
            for ((key, element) in value) {
                val property = properties[key]?.jsonObject
                when {
                    property != null -> validate(property, element, "$at.$key", problems)
                    !open -> problems += "$at.$key isn't one of its fields (${properties.keys.joinToString()})."
                }
            }
        }
    }

    private fun typeOf(value: JsonElement): String = when (value) {
        is JsonNull -> "null"
        is JsonObject -> "object"
        is JsonArray -> "array"
        is JsonPrimitive -> when {
            value.isString -> "string"
            value.booleanOrNull != null -> "boolean"
            value.longOrNull != null && !value.content.contains('.') && !value.content.contains('e', ignoreCase = true) -> "integer"
            else -> "number"
        }
    }

    private fun Double.plain(): String = if (this % 1.0 == 0.0) toLong().toString() else toString()
}

/** An ISO day. */
private const val DAY = """\d{4}-\d{2}-\d{2}"""

/** [type], or null (which [enum], when given, takes too). */
private fun nullable(type: String, pattern: String? = null, enum: List<String>? = null, minimum: Number? = null, maximum: Number? = null): JsonObject {
    val schema = JsonSchema.value(listOf(type, "null"), pattern = pattern, minimum = minimum, maximum = maximum)
    if (enum == null) return schema
    return JsonObject(schema + ("enum" to buildJsonArray { enum.forEach { add(JsonPrimitive(it)) }; add(JsonNull) }))
}

private fun nullableObject(schema: JsonObject): JsonObject =
    JsonObject(schema + ("type" to buildJsonArray { add(JsonPrimitive("object")); add(JsonPrimitive("null")) }))

/**
 * The parts of JSON Schema that [EntrySchemas] is written with, and the server's MCP tools too. A
 * `description` says what a value is for, to whoever fills it in.
 */
object JsonSchema {
    /** An object with [properties], [required] among them. Others may be there when [open]; null leaves that unsaid. */
    fun obj(required: List<String>, vararg properties: Pair<String, JsonObject>, open: Boolean? = false): JsonObject = buildJsonObject {
        put("type", "object")
        put("properties", JsonObject(properties.toMap()))
        if (required.isNotEmpty()) put("required", strings(required))
        open?.let { put("additionalProperties", it) }
    }

    /** A value of one of [types] ("string", "integer", "object", "null"…), with what else it must be. */
    fun value(
        types: List<String>,
        description: String? = null,
        minLength: Int? = null,
        pattern: String? = null,
        enum: List<String>? = null,
        minimum: Number? = null,
        maximum: Number? = null,
    ): JsonObject = buildJsonObject {
        put("type", if (types.size == 1) JsonPrimitive(types.single()) else strings(types))
        description?.let { put("description", it) }
        minLength?.let { put("minLength", it) }
        pattern?.let { put("pattern", it) }
        enum?.let { put("enum", strings(it)) }
        minimum?.let { put("minimum", it) }
        maximum?.let { put("maximum", it) }
    }

    fun string(description: String? = null, minLength: Int? = null, pattern: String? = null, enum: List<String>? = null) =
        value(listOf("string"), description, minLength = minLength, pattern = pattern, enum = enum)

    fun integer(description: String? = null, minimum: Number? = null, maximum: Number? = null) =
        value(listOf("integer"), description, minimum = minimum, maximum = maximum)

    fun number() = value(listOf("number"))

    fun boolean() = value(listOf("boolean"))

    /** A list of [items]. */
    fun array(items: JsonObject): JsonObject = buildJsonObject {
        put("type", "array")
        put("items", items)
    }

    private fun strings(values: List<String>) = buildJsonArray { values.forEach { add(JsonPrimitive(it)) } }
}

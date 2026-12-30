package com.myselfmanager.app.web

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/*
 * JSON from a site, read without a model of it: what an API answers, or a page's JSON-LD. Every
 * step may be missing, so each one takes and gives a nullable element.
 */

private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

/** [text] read leniently as JSON; null when it is not JSON at all. */
fun parseJson(text: String): JsonElement? = runCatching { lenientJson.parseToJsonElement(text) }.getOrNull()

/** The [key] of an object; null for anything else. */
operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)

/** The element as an array; null for anything else. */
val JsonElement?.arr: JsonArray? get() = this as? JsonArray

/** A non-blank string (a number is taken as its digits). */
val JsonElement?.str: String?
    get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.trim()?.takeIf { it.isNotEmpty() }

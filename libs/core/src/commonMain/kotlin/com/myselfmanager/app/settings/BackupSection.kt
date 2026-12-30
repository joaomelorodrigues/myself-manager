package com.myselfmanager.app.settings

import com.myselfmanager.app.platform.PlatformContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * A module's part of the backup: one top-level field of the file (or a few, [alsoKeys]), which the
 * module reads and writes itself. The backup knows nothing else about it, so a module can join or
 * leave the app without changing the rest of the file.
 */
class BackupSection<T : Any>(
    /** The field in the file. */
    val key: String,
    private val serializer: KSerializer<T>,
    /** Names an older version gave the field. */
    val oldKeys: Set<String> = emptySet(),
    /** What is on the phone now. */
    private val read: (PlatformContext) -> T,
    /** Replaces what is on the phone. */
    private val write: (PlatformContext, T) -> Unit,
    /** The value from a file, with the ids an older version used renamed. */
    private val upgrade: (T) -> T = { it },
    /** What it holds, for the line after an import ("2 lists"); null when there is nothing to say. */
    private val describe: (T) -> String? = { null },
    /**
     * More top-level fields it owns beside [key], for a part spread over the file's own fields
     * (Workout's `workouts`, `activePlan` and `customPlans`, there since the first backups). Its
     * value is then read from the whole file (its `version` too) and written as just those fields.
     */
    val alsoKeys: Set<String> = emptySet(),
) {
    /** Every top-level field that is its, older names included. */
    val keys: Set<String> get() = setOf(key) + alsoKeys + oldKeys

    fun export(context: PlatformContext): BackupPart<T> = BackupPart(this, read(context))

    /**
     * Its field in [root], or null when the file has none (made before the module, or by a
     * build without it). Throws when the field is there but damaged.
     */
    internal fun parse(json: Json, root: JsonObject): BackupPart<T>? {
        if (alsoKeys.isNotEmpty()) {
            if (root.keys.none { it in keys }) return null
            return BackupPart(this, upgrade(json.decodeFromJsonElement(serializer, root)))
        }
        val element = (sequenceOf(key) + oldKeys).firstNotNullOfOrNull { root[it]?.takeIf { value -> value != JsonNull } }
            ?: return null
        return BackupPart(this, upgrade(json.decodeFromJsonElement(serializer, element)))
    }

    /** Its fields in the file: [key] with its value, or, spread, each of its own. */
    internal fun encode(json: Json, value: T): List<Pair<String, JsonElement>> {
        val element = json.encodeToJsonElement(serializer, value)
        if (alsoKeys.isEmpty()) return listOf(key to element)
        val own = setOf(key) + alsoKeys
        return element.jsonObject.filterKeys { it in own }.toList()
    }

    internal fun restore(context: PlatformContext, value: T) = write(context, value)

    internal fun summary(value: T): String? = describe(value)
}

/** One module's value in a backup. */
data class BackupPart<T : Any>(val section: BackupSection<T>, val value: T) {
    internal fun encode(json: Json): List<Pair<String, JsonElement>> = section.encode(json, value)

    internal fun restore(context: PlatformContext) = section.restore(context, value)

    internal fun summary(): String? = section.summary(value)
}

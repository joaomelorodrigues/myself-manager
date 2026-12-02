package com.myself.app.settings

import com.myself.app.platform.PlatformContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/**
 * A module's part of the backup: one top-level field of the file, which the module reads and
 * writes itself. The backup knows nothing else about it, so a module can join or leave the app
 * without changing the rest of the file.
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
) {
    fun export(context: PlatformContext): BackupPart<T> = BackupPart(this, read(context))

    /**
     * Its field in [root], or null when the file has none (made before the module, or by a
     * build without it). Throws when the field is there but damaged.
     */
    internal fun parse(json: Json, root: JsonObject): BackupPart<T>? {
        val element = (sequenceOf(key) + oldKeys).firstNotNullOfOrNull { root[it]?.takeIf { value -> value != JsonNull } }
            ?: return null
        return BackupPart(this, upgrade(json.decodeFromJsonElement(serializer, element)))
    }

    internal fun encode(json: Json, value: T): JsonElement = json.encodeToJsonElement(serializer, value)

    internal fun restore(context: PlatformContext, value: T) = write(context, value)

    internal fun summary(value: T): String? = describe(value)
}

/** One module's value in a backup. */
data class BackupPart<T : Any>(val section: BackupSection<T>, val value: T) {
    internal fun encode(json: Json): Pair<String, JsonElement> = section.key to section.encode(json, value)

    internal fun restore(context: PlatformContext) = section.restore(context, value)

    internal fun summary(): String? = section.summary(value)
}

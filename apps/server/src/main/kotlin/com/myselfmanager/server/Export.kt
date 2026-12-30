package com.myselfmanager.server

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.io.path.extension
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name

/**
 * The daily read-only copy of every space, as JSON a person (or an assistant) can read:
 * `<dir>/<module>/<file>.json`, one per space. A space that is gone loses its file. Changes go
 * through the app or the MCP, never through these files.
 */
class Exporter(private val store: Store, private val dir: Path, private val clock: () -> Instant = Instant::now) {
    private val log = LoggerFactory.getLogger(Exporter::class.java)

    /** Writes every space's file now: how many. */
    fun exportNow(): Int {
        val written = HashSet<Path>()
        store.forEachSpace { exported ->
            val space = exported.space
            val folder = dir.resolve(fileSafe(space.module))
            Files.createDirectories(folder)
            val target = folder.resolve(fileName(exported))
            writeWhole(target, pretty.encodeToString(JsonObject.serializer(), document(exported)).byteInputStream())
            written.add(target)
        }
        // Spaces that are gone.
        if (Files.isDirectory(dir)) {
            dir.listDirectoryEntries().filter { it.isDirectory() && !it.name.startsWith('.') }.forEach { folder ->
                folder.listDirectoryEntries().filter { it.extension == "json" && it !in written }.forEach(Files::delete)
            }
        }
        return written.size
    }

    /** Runs [exportNow] every day at [at] in [zone]. */
    fun schedule(scope: CoroutineScope, at: LocalTime, zone: ZoneId) = scope.daily(at, zone, clock) {
        runCatching { exportNow() }
            .onSuccess { log.info("Exported {} spaces to {}", it, dir) }
            .onFailure { log.error("The daily export failed", it) }
    }

    private fun document(exported: Store.ExportedSpace): JsonObject {
        val space = exported.space
        return buildJsonObject {
            putJsonObject("space") {
                put("id", space.id)
                put("module", space.module)
                put("kind", space.kind)
                put("title", space.title)
                put("seq", space.seq)
                put("createdAt", space.createdAt.toString())
            }
            put("members", buildJsonArray {
                exported.members.forEach { member ->
                    add(buildJsonObject {
                        put("username", member.username)
                        put("name", member.name)
                        put("role", member.role.key)
                    })
                }
            })
            put("exportedAt", clock().toString())
            putJsonObject("entries") {
                exported.entries.groupBy { it.first }.forEach { (collection, entries) ->
                    putJsonObject(collection) { entries.forEach { (_, id, data) -> put(id, data) } }
                }
            }
        }
    }

    private fun fileName(exported: Store.ExportedSpace): String {
        val space = exported.space
        val owner = exported.members.firstOrNull { it.userId == space.createdBy }?.username ?: space.createdBy
        return if (space.kind == "personal") {
            "personal - ${fileSafe(owner)}.json"
        } else {
            "${fileSafe(space.kind)} - ${fileSafe(space.title)} (${space.id.take(6)}).json"
        }
    }

    private fun fileSafe(text: String): String =
        text.map { if (it in "/\\:*?\"<>|" || it.isISOControl()) '_' else it }.joinToString("").trim().trimStart('.').ifEmpty { "_" }

    private companion object {
        @OptIn(ExperimentalSerializationApi::class)
        val pretty = Json { prettyPrint = true; prettyPrintIndent = "  " }
    }
}

/** Runs [block] every day at [at] in [zone], on the IO threads, while [this] is active. */
internal fun CoroutineScope.daily(at: LocalTime, zone: ZoneId, clock: () -> Instant, block: () -> Unit) = launch(Dispatchers.IO) {
    while (isActive) {
        val now = ZonedDateTime.ofInstant(clock(), zone)
        var next = now.with(at)
        if (!next.isAfter(now)) next = next.plusDays(1)
        delay(Duration.between(now, next).toMillis())
        block()
    }
}

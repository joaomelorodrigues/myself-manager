package com.myselfmanager.app.settings

import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.server.RecordServer
import com.myselfmanager.app.migration.LegacyBackupFields
import com.myselfmanager.app.modules.Modules
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

const val BACKUP_VERSION = 2

/**
 * One JSON file the person keeps. It is not uploaded.
 * The modules' fields ([Modules]: Workout's `workouts`, `activePlan` and `customPlans`, then
 * `mealPlanner`, `tasks`, `lists`, `network`, `mind`) are in [parts], each read and written by its
 * module; a file without one (made before that module, or by a build without it) leaves that
 * module's data on the phone alone. [version] is the file's: Workout reads it too.
 * Files from before December 2026 name some fields differently; [LegacyBackupFields] has those names.
 * Older files may still carry `tennisDays`, `nutri` from Nutrition (a module no longer in the
 * app) and the NAS (`nas`, `nasBaseUrl` and the like, from when modules kept a copy there); those
 * fields are ignored.
 */
@Serializable
data class BackupFile(
    val version: Int = BACKUP_VERSION,
    val app: String = BACKUP_APP,
    /** Null in a file without one: the phone keeps its own. */
    val profile: UserProfile? = null,
    /** The modules' fields, one part per module that has one, after the fields above. */
    @Transient
    val parts: List<BackupPart<*>> = emptyList(),
) {
    /** What [section]'s module has in this backup, or null when the file has nothing for it. */
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> valueOf(section: BackupSection<T>): T? = parts.firstOrNull { it.section === section }?.value as T?
}

private const val BACKUP_APP = "myself-manager"

private val backupJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

class BackupRejected(message: String) : IllegalArgumentException(message)

fun exportBackup(context: PlatformContext, sections: List<BackupSection<*>> = Modules.backupSections): String {
    val file = BackupFile(
        profile = ProfileStore(context.filesPath).read(),
        parts = sections.map { it.export(context) },
    )
    return encodeBackup(file)
}

fun encodeBackup(file: BackupFile): String {
    val core = backupJson.encodeToJsonElement(BackupFile.serializer(), file).jsonObject
    return backupJson.encodeToString(JsonObject.serializer(), JsonObject(core + file.parts.flatMap { it.encode(backupJson) }))
}

/**
 * Reads and checks a backup before anything on the phone is touched.
 * A file that is not a Myself Manager backup (no version, a newer version, or nothing inside) is refused.
 */
fun parseBackup(text: String, sections: List<BackupSection<*>> = Modules.backupSections): BackupFile {
    val root = runCatching { backupJson.parseToJsonElement(text) as? JsonObject }.getOrNull()
        ?: throw BackupRejected("This file is not a Myself Manager backup.")
    val version = root["version"]?.jsonPrimitive?.intOrNull
        ?: throw BackupRejected("This file is not a Myself Manager backup.")
    if (version < 1) throw BackupRejected("This file is not a Myself Manager backup.")
    if (version > BACKUP_VERSION) throw BackupRejected("Backup from a newer version of the app. Update the app first.")
    val known = setOf("profile") + LegacyBackupFields.ALL + sections.flatMap { it.keys }
    if (root.keys.none { it in known }) throw BackupRejected("The backup is empty. Nothing was changed.")
    return runCatching {
        val file = backupJson.decodeFromJsonElement(BackupFile.serializer(), root)
        file.copy(parts = sections.mapNotNull { it.parse(backupJson, root) })
    }.getOrElse { throw BackupRejected("The backup is damaged. Nothing was changed.") }
}

/** Returns what was restored, for the confirmation line. Throws [BackupRejected] and changes nothing on a bad file. */
fun importBackup(context: PlatformContext, text: String, sections: List<BackupSection<*>> = Modules.backupSections): BackupFile {
    val file = parseBackup(text, sections)
    val profiles = ProfileStore(context.filesPath)
    profiles.write((file.profile ?: profiles.read()).copy(onboarded = true))
    file.parts.forEach { it.restore(context) }
    RecordServer.lookAgain(context)
    return file
}

/** The confirmation line after an import: what each module restored. */
fun importSummary(file: BackupFile): String {
    val parts = file.parts.mapNotNull { it.summary() }
    return if (parts.isEmpty()) "Backup imported." else "Backup imported: ${parts.joinToString(", ")}."
}

/** "1 workout", "3 workouts": for a module's line after an import. */
fun counted(count: Int, one: String, many: String): String = "$count ${if (count == 1) one else many}"

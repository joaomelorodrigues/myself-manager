package com.myself.app.settings

import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.lists.ListsFile
import com.myself.app.migration.LegacyBackupFields
import com.myself.app.migration.inEnglish
import com.myself.app.lists.ListsStore
import com.myself.app.mind.MindFile
import com.myself.app.mind.MindStore
import com.myself.app.nutri.DayChoice
import com.myself.app.nutri.NutriPrefs
import com.myself.app.network.Person
import com.myself.app.network.NetworkStore
import com.myself.app.tasks.TasksFile
import com.myself.app.tasks.TasksStore
import com.myself.app.workout.ActivePlan
import com.myself.app.workout.CustomPlan
import com.myself.app.workout.CustomPlanStore
import com.myself.app.workout.WorkoutSession
import com.myself.app.workout.WorkoutStore
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import okio.Path

const val BACKUP_VERSION = 2

@Serializable
data class NutriBackup(
    val choices: Map<String, DayChoice> = emptyMap(),
    val eaten: List<String> = emptyList(),
    val shop: List<String> = emptyList(),
)

/**
 * One JSON file the person keeps. It is not uploaded.
 * The NAS password is left out; type it again after import.
 * Version 1 files have no active plan or nutrition; importing one keeps what the phone already has.
 * A version 2 file with no `activePlan` was made with no plan, and leaves no plan.
 * Files from before "Create my plan" have no `customPlans`; importing one keeps the plans on the phone.
 * Files from before Tasks have no `tasks`; importing one keeps the projects and tasks on the phone.
 * Files from before Lists have no `lists`; importing one keeps the lists on the phone.
 * Files from before December 2026 name some fields differently; [LegacyBackupFields] has those names.
 * Older files may still carry `tennisDays`; that field is ignored.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BackupFile(
    val version: Int = BACKUP_VERSION,
    val app: String = BACKUP_APP,
    val profile: UserProfile = UserProfile(),
    val nasBaseUrl: String = "",
    val nasUsername: String = "",
    val nasBaseFolder: String = NasSettings.DEFAULT_BASE_FOLDER,
    val nasDeviceName: String = NasSettings.DEFAULT_DEVICE_NAME,
    val nasTrustSelfSigned: Boolean = true,
    @JsonNames(LegacyBackupFields.WORKOUTS)
    val workouts: List<WorkoutSession> = emptyList(),
    @JsonNames(LegacyBackupFields.MIND)
    val mind: MindFile = MindFile(),
    @JsonNames(LegacyBackupFields.NETWORK)
    val network: List<Person> = emptyList(),
    val activePlan: ActivePlan? = null,
    val nutri: NutriBackup? = null,
    /** Your plans, deleted ones kept for their sessions included. Null in older files. */
    val customPlans: List<CustomPlan>? = null,
    /** Projects and tasks. Null in older files. */
    @JsonNames(LegacyBackupFields.TASKS)
    val tasks: TasksFile? = null,
    /** Lists and collections. Null in older files. */
    @JsonNames(LegacyBackupFields.LISTS)
    val lists: ListsFile? = null,
)

private const val BACKUP_APP = "myself"

private val backupJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

class BackupRejected(message: String) : IllegalArgumentException(message)

fun exportBackup(context: PlatformContext): String {
    val settings = SettingsRepository(context).get()
    val file = BackupFile(
        profile = ProfileStore(context.filesPath).read(),
        nasBaseUrl = settings.baseUrl,
        nasUsername = settings.username,
        nasBaseFolder = settings.baseFolder,
        nasDeviceName = settings.deviceName,
        nasTrustSelfSigned = settings.trustSelfSigned,
        workouts = WorkoutStore(context.filesPath).list(),
        mind = MindStore(context.filesPath).read(),
        network = NetworkStore(context.filesPath).list(),
        activePlan = WorkoutStore(context.filesPath).readActive(),
        customPlans = CustomPlanStore(context.filesPath).all(),
        tasks = TasksStore(context.filesPath).read(),
        lists = ListsStore(context.filesPath).read(),
        nutri = NutriBackup(
            choices = NutriPrefs.choices(context),
            eaten = NutriPrefs.eaten(context).sorted(),
            shop = NutriPrefs.shop(context).sorted(),
        ),
    )
    return encodeBackup(file)
}

internal fun encodeBackup(file: BackupFile): String = backupJson.encodeToString(file)

/**
 * Reads and checks a backup before anything on the phone is touched.
 * A file that is not a Myself backup (no version, a newer version, or nothing inside) is refused.
 */
fun parseBackup(text: String): BackupFile {
    val root = runCatching { backupJson.parseToJsonElement(text) as? JsonObject }.getOrNull()
        ?: throw BackupRejected("This file is not a Myself backup.")
    val version = root["version"]?.jsonPrimitive?.intOrNull
        ?: throw BackupRejected("This file is not a Myself backup.")
    if (version < 1) throw BackupRejected("This file is not a Myself backup.")
    if (version > BACKUP_VERSION) throw BackupRejected("Backup from a newer version of the app. Update the app first.")
    val known = setOf("profile", "workouts", "mind", "network", "activePlan", "nutri", "customPlans", "tasks", "lists") +
        LegacyBackupFields.ALL
    if (root.keys.none { it in known }) throw BackupRejected("The backup is empty. Nothing was changed.")
    return runCatching { backupJson.decodeFromJsonElement(BackupFile.serializer(), root).inEnglish() }
        .getOrElse { throw BackupRejected("The backup is damaged. Nothing was changed.") }
}

/** Returns what was restored, for the confirmation line. Throws [BackupRejected] and changes nothing on a bad file. */
fun importBackup(context: PlatformContext, text: String): BackupFile {
    val file = parseBackup(text)
    ProfileStore(context.filesPath).write(file.profile.copy(onboarded = true))
    val settings = SettingsRepository(context)
    settings.save(nasAfterImport(settings.get(), file))
    restoreWorkout(context.filesPath, file)
    MindStore(context.filesPath).write(file.mind)
    NetworkStore(context.filesPath).replaceAll(file.network)
    file.tasks?.let { TasksStore(context.filesPath).write(it) }
    file.lists?.let { ListsStore(context.filesPath).write(it) }
    file.nutri?.let { NutriPrefs.restore(context, it.eaten.toSet(), it.shop.toSet(), it.choices) }
    return file
}

/**
 * Sessions, your plans and the active plan from a backup. The plans go first, so an active plan of
 * yours is known when it is read back. A file without `customPlans` leaves the phone's plans alone.
 * A copy made with no plan (version 2, no `activePlan`) leaves no plan here either; a version 1
 * file never had one, so the phone keeps its own.
 */
internal fun restoreWorkout(root: Path, file: BackupFile) {
    file.customPlans?.let { CustomPlanStore(root).replaceAll(it) }
    val workouts = WorkoutStore(root)
    workouts.replaceAll(file.workouts)
    when {
        file.activePlan != null -> workouts.writeActive(file.activePlan)
        file.version >= 2 -> workouts.writeActive(null)
    }
}

/**
 * NAS settings after an import. A backup without a NAS leaves the phone's NAS alone.
 * The saved password and the trusted-phone id only stay for the same address and user;
 * for another account they would be wrong, so they are cleared and asked for again.
 */
internal fun nasAfterImport(current: NasSettings, file: BackupFile): NasSettings {
    if (file.nasBaseUrl.isBlank() && file.nasUsername.isBlank()) return current
    val same = sameAccount(current.baseUrl, current.username, file.nasBaseUrl, file.nasUsername)
    val folder = file.nasBaseFolder.ifBlank { NasSettings.DEFAULT_BASE_FOLDER }
    return current.copy(
        baseUrl = file.nasBaseUrl,
        username = file.nasUsername,
        password = if (same) current.password else "",
        deviceId = if (same) current.deviceId else null,
        otpNeeded = if (same) current.otpNeeded else false,
        baseFolder = folder,
        destinationFolder = folder,
        deviceName = file.nasDeviceName.ifBlank { NasSettings.DEFAULT_DEVICE_NAME },
        trustSelfSigned = file.nasTrustSelfSigned,
    )
}

private fun sameAccount(urlA: String, userA: String, urlB: String, userB: String): Boolean {
    fun norm(url: String) = runCatching { com.myself.app.nas.normalizeNasBaseUrl(url.trim()) }.getOrDefault(url.trim())
    return userA.trim().equals(userB.trim(), ignoreCase = true) && norm(urlA) == norm(urlB)
}

/** [needsPassword]: the NAS from the backup has no password on this phone yet. */
fun importSummary(file: BackupFile, needsPassword: Boolean): String {
    val plans = file.customPlans.orEmpty().count { !it.deleted }
    val tasks = file.tasks?.tasks.orEmpty().size
    val lists = file.lists?.lists.orEmpty().size
    val parts = listOfNotNull(
        counted(file.workouts.size, "workout", "workouts"),
        counted(file.mind.attempts.size, "Mind entry", "Mind entries"),
        counted(file.network.size, "contact", "contacts"),
        if (plans > 0) counted(plans, "plan of yours", "plans of yours") else null,
        if (tasks > 0) counted(tasks, "task", "tasks") else null,
        if (lists > 0) counted(lists, "list", "lists") else null,
    )
    val tail = if (needsPassword) " Enter the NAS password again in Settings." else ""
    return "Backup imported: ${parts.joinToString(", ")}.$tail"
}

private fun counted(count: Int, one: String, many: String): String = "$count ${if (count == 1) one else many}"

package com.myself.app.nutri

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.myself.app.migration.NasFolderMigration
import com.myself.app.migration.legacyNasFiles
import com.myself.app.migration.migrateLegacyFiles
import com.myself.app.migration.migrateNutriPrefs
import com.myself.app.settings.NasSettings
import com.myself.app.nas.NasHttp
import com.myself.app.nas.SynologyClient
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.isFile
import com.myself.app.platform.mkdirs
import com.myself.app.platform.preferences
import com.myself.app.platform.readBundledTextBlocking
import com.myself.app.platform.readText
import com.myself.app.platform.writeText
import com.myself.app.vitals.VitalsCache
import com.myself.app.vitals.foodFileName
import com.myself.app.vitals.parseFoodLog
import com.myself.app.settings.SettingsRepository
import com.myself.app.workout.WorkoutStore
import kotlinx.datetime.LocalDate

object NutriPrefs {
    private const val FILE = "myself_nutri"

    fun eaten(context: PlatformContext): Set<String> = prefs(context).getStringSet("eaten", emptySet()).orEmpty()
    fun shop(context: PlatformContext): Set<String> = prefs(context).getStringSet("shop", emptySet()).orEmpty()

    fun toggleEaten(context: PlatformContext, key: String) = toggle(context, "eaten", key)
    fun toggleShop(context: PlatformContext, key: String) = toggle(context, "shop", key)

    private val choicesJson = Json { ignoreUnknownKeys = true }

    fun choices(context: PlatformContext): Map<String, DayChoice> {
        val raw = prefs(context).getString("choices", null) ?: return emptyMap()
        return runCatching { choicesJson.decodeFromString<Map<String, DayChoice>>(raw) }.getOrDefault(emptyMap())
    }

    fun choice(context: PlatformContext, date: LocalDate): DayChoice =
        choices(context)[date.toString()] ?: DayChoice()

    /** Local only. Call [syncChoices] off the main thread to copy the choices to the NAS. */
    fun saveChoice(context: PlatformContext, date: LocalDate, choice: DayChoice) {
        val next = choices(context).toMutableMap()
        next[date.toString()] = choice
        prefs(context).edit().putString("choices", choicesJson.encodeToString(next)).commit()
    }

    /** Network call: never on the main thread. */
    suspend fun syncChoices(context: PlatformContext) {
        val body = choicesJson.encodeToString(choices(context))
        uploadChoices(context, """{"choices":$body}""")
    }

    fun restore(context: PlatformContext, eaten: Set<String>, shop: Set<String>, choices: Map<String, DayChoice>) {
        prefs(context).edit()
            .putStringSet("eaten", eaten)
            .putStringSet("shop", shop)
            .putString("choices", choicesJson.encodeToString(choices))
            .commit()
    }

    private fun toggle(context: PlatformContext, field: String, key: String) {
        val current = prefs(context).getStringSet(field, emptySet()).orEmpty().toMutableSet()
        if (!current.add(key)) current.remove(key)
        prefs(context).edit().putStringSet(field, current).apply()
    }

    private fun prefs(context: PlatformContext) = context.preferences(FILE).also { migrateNutriPrefs(it, "eaten", "choices") }
}

/** Bundled copy of the plan, under `composeResources/files/nutri/`. */
private const val BUNDLED_PLAN = "files/nutri/nutrition_plan.json"

/**
 * The newer of the bundled plan and the copy last downloaded from the NAS.
 * Synchronous (the reminder scheduler calls it); reads a bundled file, so keep it off busy UI paths.
 */
fun loadNutriPlan(context: PlatformContext): NutriPlan {
    migrateLegacyFiles(context.filesPath)
    val cached = context.filesPath / "nutri" / NUTRI_FILE
    val bundled = decodeNutriPlan(readBundledTextBlocking(BUNDLED_PLAN))
    val saved = cached.takeIf { it.isFile }?.let { runCatching { decodeNutriPlan(it.readText()) }.getOrNull() }
    return if (saved != null && saved.isNewerThan(bundled)) saved else bundled
}

suspend fun refreshNutriPlan(context: PlatformContext): NutriPlan {
    val current = loadNutriPlan(context)
    val settings = SettingsRepository(context).get()
    if (!settings.isComplete) return current
    return try {
        NasFolderMigration.ensure(context, settings)
        val base = normalizeNasBaseUrl(settings.baseUrl)
        val client = SynologyClient(base, NasHttp.client(base, settings.trustSelfSigned))
        // Opened at the base folder, so a plan still written under its old name or folder is found too.
        val session = client.openSession(settings.username, settings.password, settings.baseFolderPath(), settings.deviceId, deviceName = settings.deviceName)
        try {
            val paths = listOf("${NasSettings.NUTRI_FOLDER}/$NUTRI_FILE") + legacyNasFiles(session, NasSettings.NUTRI_FOLDER)
            var newest: Pair<String, NutriPlan>? = null
            for (path in paths) {
                val text = runCatching { session.download(path) }.getOrNull() ?: continue
                val plan = runCatching { decodeNutriPlan(text) }.getOrNull() ?: continue
                if (newest == null || plan.isNewerThan(newest.second)) newest = text to plan
            }
            val (text, remote) = newest ?: return current
            if (remote.isNewerThan(current) && remote.recipes.isNotEmpty()) {
                val file = context.filesPath / "nutri" / NUTRI_FILE
                file.parent?.mkdirs()
                file.writeText(text)
                remote
            } else {
                current
            }
        } finally {
            runCatching { session.close() }
        }
    } catch (_: Exception) {
        current
    }
}

fun foodLogFor(context: PlatformContext, date: LocalDate) =
    VitalsCache(context.filesPath).read(foodFileName(date))?.let { parseFoodLog(it) }?.takeIf { it.logged }

private suspend fun uploadChoices(context: PlatformContext, body: String) {
    val settings = SettingsRepository(context).get()
    if (!settings.isComplete) return
    NasFolderMigration.ensure(context, settings)
    val base = normalizeNasBaseUrl(settings.baseUrl)
    val client = SynologyClient(base, NasHttp.client(base, settings.trustSelfSigned))
    val session = client.openSession(settings.username, settings.password, settings.nutriFolder(), settings.deviceId, deviceName = settings.deviceName)
    try {
        session.upload(com.myself.app.nas.NamedBytes("fasting_choices.json", body.encodeToByteArray()))
    } finally {
        runCatching { session.close() }
    }
}

/** The weekdays of this week you trained at the gym, as plan day codes ([PLAN_DAY_CODES]). */
fun activeGymDays(context: PlatformContext): Set<String> =
    gymDayCodes(WorkoutStore(context.filesPath).list(), com.myself.app.export.LisbonTime.today())

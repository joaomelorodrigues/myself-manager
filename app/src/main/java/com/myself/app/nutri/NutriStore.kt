package com.myself.app.nutri

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.myself.app.nas.NasHttp
import com.myself.app.nas.SynologyClient
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.saude.SaudeCache
import com.myself.app.saude.foodFileName
import com.myself.app.saude.parseFoodLog
import com.myself.app.settings.SettingsRepository
import com.myself.app.treino.TreinoStore
import com.myself.app.treino.programById
import java.io.File

object NutriPrefs {
    private const val FILE = "myself_nutri"

    fun eaten(context: Context): Set<String> = prefs(context).getStringSet("eaten", emptySet()).orEmpty()
    fun shop(context: Context): Set<String> = prefs(context).getStringSet("shop", emptySet()).orEmpty()

    fun toggleEaten(context: Context, key: String) = toggle(context, "eaten", key)
    fun toggleShop(context: Context, key: String) = toggle(context, "shop", key)

    private val choicesJson = Json { ignoreUnknownKeys = true }

    fun choices(context: Context): Map<String, DayChoice> {
        val raw = prefs(context).getString("choices", null) ?: return emptyMap()
        return runCatching { choicesJson.decodeFromString<Map<String, DayChoice>>(raw) }.getOrDefault(emptyMap())
    }

    fun choice(context: Context, date: java.time.LocalDate): DayChoice =
        choices(context)[date.toString()] ?: DayChoice()

    /** Local only. Call [syncChoices] off the main thread to copy the choices to the NAS. */
    fun saveChoice(context: Context, date: java.time.LocalDate, choice: DayChoice) {
        val next = choices(context).toMutableMap()
        next[date.toString()] = choice
        prefs(context).edit().putString("choices", choicesJson.encodeToString(next)).commit()
    }

    /** Network call: never on the main thread. */
    fun syncChoices(context: Context) {
        val body = choicesJson.encodeToString(choices(context))
        uploadChoices(context, """{"choices":$body}""")
    }

    fun restore(context: Context, eaten: Set<String>, shop: Set<String>, choices: Map<String, DayChoice>) {
        prefs(context).edit()
            .putStringSet("eaten", eaten)
            .putStringSet("shop", shop)
            .putString("choices", choicesJson.encodeToString(choices))
            .commit()
    }

    private fun toggle(context: Context, field: String, key: String) {
        val current = prefs(context).getStringSet(field, emptySet()).orEmpty().toMutableSet()
        if (!current.add(key)) current.remove(key)
        prefs(context).edit().putStringSet(field, current).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}

fun loadNutriPlan(context: Context): NutriPlan {
    val cached = File(context.filesDir, "nutri/$NUTRI_FILE")
    val bundled = context.assets.open("nutri/$NUTRI_FILE").bufferedReader().use { decodeNutriPlan(it.readText()) }
    val saved = cached.takeIf { it.isFile }?.let { runCatching { decodeNutriPlan(it.readText()) }.getOrNull() }
    return if (saved != null && saved.isNewerThan(bundled)) saved else bundled
}

fun refreshNutriPlan(context: Context): NutriPlan {
    val current = loadNutriPlan(context)
    val settings = SettingsRepository(context).get()
    if (!settings.isComplete) return current
    return try {
        val base = normalizeNasBaseUrl(settings.baseUrl)
        val client = SynologyClient(base, NasHttp.client(base, settings.trustSelfSigned))
        val session = client.openSession(settings.username, settings.password, settings.nutriFolder(), settings.deviceId, deviceName = settings.deviceName)
        try {
            val text = session.download(NUTRI_FILE)
            val remote = decodeNutriPlan(text)
            if (remote.isNewerThan(current) && remote.recipes.isNotEmpty()) {
                val file = File(context.filesDir, "nutri/$NUTRI_FILE")
                file.parentFile?.mkdirs()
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

fun foodLogFor(context: Context, date: java.time.LocalDate) =
    SaudeCache(context.filesDir).read(foodFileName(date))?.let { parseFoodLog(it) }?.takeIf { it.logged }

private fun uploadChoices(context: Context, body: String) {
    val settings = SettingsRepository(context).get()
    if (!settings.isComplete) return
    val base = normalizeNasBaseUrl(settings.baseUrl)
    val client = SynologyClient(base, NasHttp.client(base, settings.trustSelfSigned))
    val session = client.openSession(settings.username, settings.password, settings.nutriFolder(), settings.deviceId, deviceName = settings.deviceName)
    try {
        session.upload(com.myself.app.nas.NamedBytes("fasting_choices.json", body.toByteArray()))
    } finally {
        runCatching { session.close() }
    }
}

fun activeGymDays(context: Context): Set<String> {
    val active = TreinoStore(context.filesDir).readActive()
    return gymDayCodes(programById(active.planId), com.myself.app.treino.TennisPrefs.days(context))
}

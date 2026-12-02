package com.myself.app.migration

import com.myself.app.nutri.DayChoice
import com.myself.app.nutri.FREE_MODE
import com.myself.app.nutri.NUTRI_FILE
import com.myself.app.nutri.NUTRI_FOLDER
import com.myself.app.platform.Prefs
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/*
 * Nutrition's names as an older version saved them, in Portuguese until December 2026: fasting
 * off ("livre") in day choices and in the meals ticked off, and Nutrition's folder and plan on
 * the NAS. The names the whole app shares are in core's LegacyNames.kt.
 */

/** Fasting off ("livre"): a day choice's mode, and the middle part of a meal's "eaten" key. */
private const val OLD_FREE_MODE = "livre"

fun englishFastingMode(mode: String): String = if (mode == OLD_FREE_MODE) FREE_MODE else mode

/** A meal's "eaten" key, `<date>|livre|<index>|<recipe>` before, `<date>|free|…` now. */
fun englishEatenKey(key: String): String = key.replace("|$OLD_FREE_MODE|", "|$FREE_MODE|")

fun DayChoice.inEnglish(): DayChoice = copy(mode = englishFastingMode(mode))

private val nutriJson = Json { ignoreUnknownKeys = true }

/** Meals ticked off on a day without fasting, and day choices, saved with "livre". */
fun migrateNutriPrefs(prefs: Prefs, eatenKey: String, choicesKey: String) {
    val eaten = prefs.getStringSet(eatenKey, null).orEmpty()
    val raw = prefs.getString(choicesKey, null)
    val oldEaten = eaten.any { "|$OLD_FREE_MODE|" in it }
    val oldChoices = raw != null && "\"$OLD_FREE_MODE\"" in raw
    if (!oldEaten && !oldChoices) return
    val editor = prefs.edit()
    if (oldEaten) editor.putStringSet(eatenKey, eaten.map(::englishEatenKey).toSet())
    if (oldChoices) {
        runCatching { nutriJson.decodeFromString<Map<String, DayChoice>>(raw.orEmpty()) }.getOrNull()?.let { choices ->
            editor.putString(choicesKey, nutriJson.encodeToString(choices.mapValues { it.value.inEnglish() }))
        }
    }
    editor.commit()
}

/** Nutrition's folder and plan, by their old names. */
internal val NUTRI_NAS_RENAME = NasFolderRename("Nutricao", NUTRI_FOLDER, mapOf("plano_nutricao.json" to NUTRI_FILE))

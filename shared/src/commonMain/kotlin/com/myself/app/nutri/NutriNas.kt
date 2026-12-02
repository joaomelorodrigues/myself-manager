package com.myself.app.nutri

import com.myself.app.migration.NUTRI_NAS_RENAME
import com.myself.app.migration.legacyNasFiles
import com.myself.app.modules.ModuleNas
import com.myself.app.modules.withModuleNas
import com.myself.app.nas.NamedBytes
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.mkdirs
import com.myself.app.platform.writeText
import kotlin.coroutines.cancellation.CancellationException

/** Nutrition's folder on the NAS, below the base folder: the meal plan and the day choices. */
const val NUTRI_FOLDER = "Nutrition"

/**
 * Nutrition on the NAS: a newer meal plan put there is taken when Nutrition opens, and the day
 * choices (fasting mode and window) go up when they change. Nothing for a sync to do.
 */
object NutriNas : ModuleNas {
    override val renames = listOf(NUTRI_NAS_RENAME)
}

/** The plan on the phone, or the NAS's when it is newer; kept for next time. The phone's while Nutrition is off. */
suspend fun refreshNutriPlan(context: PlatformContext): NutriPlan {
    val current = loadNutriPlan(context)
    return try {
        // At the base folder, so a plan still under its old name or folder is found too.
        val newest = withModuleNas(context, NutriModule, folder = null) { session ->
            val paths = listOf("$NUTRI_FOLDER/$NUTRI_FILE") + legacyNasFiles(session, NUTRI_NAS_RENAME)
            var newest: Pair<String, NutriPlan>? = null
            for (path in paths) {
                val text = runCatching { session.download(path) }.getOrNull() ?: continue
                val plan = runCatching { decodeNutriPlan(text) }.getOrNull() ?: continue
                if (newest == null || plan.isNewerThan(newest.second)) newest = text to plan
            }
            newest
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
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        current
    }
}

/** Sends the day choices as `fasting_choices.json`. Nothing while Nutrition is off. */
internal suspend fun uploadChoices(context: PlatformContext, body: String) {
    withModuleNas(context, NutriModule, NUTRI_FOLDER) { session ->
        session.upload(NamedBytes("fasting_choices.json", body.encodeToByteArray()))
    }
}

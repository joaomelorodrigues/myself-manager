package com.myself.app.meals

import com.myself.app.modules.ModuleNas
import com.myself.app.modules.nasProblemLine
import com.myself.app.modules.nasProblems
import com.myself.app.modules.withModuleNas
import com.myself.app.nas.NamedBytes
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.preferences
import com.myself.app.sync.SyncOutcome
import okio.ByteString.Companion.encodeUtf8

/** Meal Planner's folder on the NAS, below the base folder. */
const val MEALS_FOLDER = "Meal Planner"

/** The file it keeps there: the recipes, the plan, the groceries and the pantry, as on the phone. */
const val MEALS_NAS_FILE = "meal_planner.json"

/**
 * Meal Planner on the NAS: a copy of its whole file, sent by a sync when it changed since the last
 * one went up. "Send now" sends it whatever.
 */
object MealsNas : ModuleNas {
    override val folder = MEALS_FOLDER

    override suspend fun sync(context: PlatformContext, kind: String, backfillDays: Int?): SyncOutcome? =
        if (backfillDays != null) null else sendCopy(context, force = false)

    override suspend fun sendNow(context: PlatformContext): SyncOutcome? = sendCopy(context, force = true)
}

private const val PREFS = "meals"
private const val SENT = "nas_sent"

/** Sends the file unless it is empty, or unchanged since it last went up ([force] sends it anyway). Null when nothing went. */
internal suspend fun sendCopy(context: PlatformContext, force: Boolean): SyncOutcome? {
    val data = MealsStore(context.filesPath).read()
    if (data.recipes.isEmpty() && data.plan.isEmpty() && data.groceries.isEmpty() && data.pantry.isEmpty()) return null
    val body = MealsStore.encode(data)
    val hash = body.encodeUtf8().sha1().hex()
    val prefs = context.preferences(PREFS)
    if (!force && prefs.getString(SENT, null) == hash) return null
    val result = withModuleNas(context, MealsModule, MEALS_FOLDER) { session ->
        session.upload(NamedBytes(MEALS_NAS_FILE, body.encodeToByteArray()))
    } ?: return null
    if (!result.success) {
        context.nasProblems().set(MealsModule.id, "The copy isn't on the NAS yet. ${nasProblemLine(result.error)}")
        return SyncOutcome(success = false, retry = result.transient, message = "Meal Planner: ${result.error ?: "the NAS refused the file"}.")
    }
    prefs.edit().putString(SENT, hash).apply()
    val recipes = recipeCount(data.recipes.size) ?: "No recipes"
    return SyncOutcome(success = true, retry = false, message = "$recipes, the plan and the lists sent.")
}

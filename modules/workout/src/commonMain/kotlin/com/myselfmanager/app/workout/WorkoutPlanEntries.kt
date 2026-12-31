package com.myselfmanager.app.workout

import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.server.EntryKey
import com.myselfmanager.app.server.EntrySource
import com.myselfmanager.app.server.inPlaceOrder
import com.myselfmanager.app.watch.WatchLink
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject

/** The plan's entries on the Myself Manager Server: a plan, each workout in it, and which plan is trained. */
const val ENTRY_PLAN = "plan"
const val ENTRY_WORKOUT = "workout"
const val ENTRY_ACTIVE = "active"

private val ACTIVE_KEY = EntryKey(ENTRY_ACTIVE, "plan")

/**
 * Your plan in your own space, kept the same on every phone and open to an assistant. Each workout
 * is an entry of its own, so two changed in different places (here, on another phone, by an
 * assistant) never undo each other.
 *
 * A workout may come with only what an assistant knows of its exercises (id, name, sets, reps, rest):
 * the rest is filled in from the catalogue here.
 */
internal class WorkoutPlanEntries(private val context: PlatformContext) : EntrySource {
    private val root = context.filesPath
    private val plans = CustomPlanStore(root)
    private val workouts = WorkoutStore(root)

    override val collections = setOf(ENTRY_PLAN, ENTRY_WORKOUT, ENTRY_ACTIVE)

    override fun read(): Map<EntryKey, JsonElement> = buildMap {
        // Each workout's place is kept as it goes up: the next one moved is then the only one that changes.
        plans.update { all -> all.map { it.ranked() } }
        plans.all().forEach { plan ->
            put(EntryKey(ENTRY_PLAN, plan.id), JsonObject(entryJson.encodeToJsonElement(plan).jsonObject - PHONE_ONLY))
            plan.days.forEach { day -> put(EntryKey(ENTRY_WORKOUT, day.id), day.entry(plan.id)) }
        }
        workouts.readActive()?.let { put(ACTIVE_KEY, entryJson.encodeToJsonElement(it)) }
    }

    override fun write(changes: Map<EntryKey, JsonElement?>) {
        val before = workouts.peekActive()
        val catalog = Catalog.getBlocking()
        plans.update { it.taking(changes, catalog) }
        val active = changes[ACTIVE_KEY]?.let { runCatching { entryJson.decodeFromJsonElement<ActivePlan>(it) }.getOrNull() }
        if (active != null && CustomPlanRegistry.isLive(active.planId)) {
            if (before != null && before.planId != active.planId) plans.update { it.joining(before.planId, active.planId) }
            workouts.writeActive(active)
        }
        WatchLink.planChanged(context)
    }
}

private val entryJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

/** Not in a plan's entry: its workouts have their own, and its length is of files from before plans lost theirs. */
private val PHONE_ONLY = setOf("days", "weeks")

/** Also part of a session's file name, so only what is safe there. */
private val WORKOUT_ID = Regex("[A-Za-z0-9-]{1,40}")

internal fun CustomDay.entry(planId: String): JsonObject =
    JsonObject(entryJson.encodeToJsonElement(this).jsonObject + ("planId" to JsonPrimitive(planId)))

/** The plans with what the server sent: each plan and workout put, changed or taken out. One the phone can't read is left out. */
internal fun List<CustomPlan>.taking(changes: Map<EntryKey, JsonElement?>, catalog: ExerciseCatalog?): List<CustomPlan> {
    val plans = associateTo(linkedMapOf()) { it.id to it.ranked() }
    changes.filterKeys { it.collection == ENTRY_PLAN }.forEach { (key, value) ->
        if (value == null) {
            plans.remove(key.id)
        } else {
            val sent = runCatching { entryJson.decodeFromJsonElement<CustomPlan>(value) }.getOrNull()?.takeIf { it.id == key.id } ?: return@forEach
            val here = plans[key.id]
            plans[key.id] = sent.copy(weeks = here?.weeks, days = here?.days.orEmpty())
        }
    }
    changes.filterKeys { it.collection == ENTRY_WORKOUT }.forEach { (key, value) ->
        if (!WORKOUT_ID.matches(key.id)) return@forEach
        val day = value?.let { runCatching { entryJson.decodeFromJsonElement<CustomDay>(it) }.getOrNull()?.takeIf { day -> day.id == key.id } ?: return@forEach }
        val planId = ((value as? JsonObject)?.get("planId") as? JsonPrimitive)?.contentOrNull
        plans.keys.toList().forEach { id ->
            val plan = plans.getValue(id)
            val at = plan.days.indexOfFirst { it.id == key.id }
            val days = plan.days.toMutableList()
            when {
                day == null || id != planId -> if (at >= 0) days.removeAt(at)
                at >= 0 -> days[at] = day.filled(catalog)
                else -> days += day.filled(catalog)
            }
            plans[id] = plan.copy(days = days)
        }
    }
    return plans.values.map { plan -> plan.copy(days = plan.days.inPlaceOrder({ plan.id }, { it.pos }, { it.id })).ranked() }
}

/** With what the catalogue knows of each exercise that came without it, and its sets, reps and rest as the player reads them. */
private fun CustomDay.filled(catalog: ExerciseCatalog?): CustomDay = copy(
    items = items.map { item ->
        val known = if (item.gif.isBlank()) catalog?.byId(item.exerciseId)?.toCustomItem() else null
        val whole = known?.copy(
            name = item.name.ifBlank { known.name }, sets = item.sets, reps = item.reps, rest = item.rest, rpe = item.rpe, note = item.note,
        ) ?: item
        PlanEdits.cleaned(whole)
    },
)

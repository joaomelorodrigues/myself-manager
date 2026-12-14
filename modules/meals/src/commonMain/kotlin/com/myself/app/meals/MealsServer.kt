package com.myself.app.meals

import com.myself.app.migration.NasToServer
import com.myself.app.modules.ModuleData
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.server.DocumentServer
import com.myself.app.server.EntryKey
import com.myself.app.server.EntrySource
import com.myself.app.server.ModuleSharing
import com.myself.app.server.forgetSpace
import com.myself.app.server.mergeById
import com.myself.app.sharelink.Role
import com.myself.app.sharelink.Space
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The kind of space a household is, on the Myself Server. */
const val KIND_HOUSEHOLD = "household"

/** Meal Planner's entries there. */
const val ENTRY_RECIPE = "recipe"
const val ENTRY_MEAL = "meal"
const val ENTRY_GROCERY = "grocery"
const val ENTRY_PANTRY = "pantry"
const val ENTRY_AISLE = "aisle"

/**
 * Meal Planner on the Myself Server: the person's own in their own space, and, when they are in a
 * household (like a family in Paprika), the household's in its space, shared with the people who
 * cook and shop with them. Each recipe, meal, grocery, pantry item and aisle chosen by hand is an
 * entry, so two people ticking groceries never undo each other. Before its first sync it takes its
 * last copy on the NAS ([NasToServer]).
 */
val MealsServer = DocumentServer(
    module = { MealsModule },
    personal = { MealsEntries(MealsStore(it.filesPath).own) },
    sharing = MealsHouseholds,
    before = { NasToServer.move(it, MealsModule, MealsNas) },
)

/** How Meal Planner shares: all of it, as a household's, one household at a time. */
object MealsHouseholds : ModuleSharing {
    override val kind = KIND_HOUSEHOLD
    override val noun = "household"

    /** Why the page changed by itself ("no longer in the household"), for it to say once. */
    val notice = MutableStateFlow<String?>(null)

    /** A household just joined, for the page to say so once it is on the phone. */
    val joined = MutableStateFlow<String?>(null)

    override fun open(spaceId: String) {
        joined.value = spaceId
    }

    override fun kept(context: PlatformContext): Set<String> = setOfNotNull(MealsStore(context.filesPath).household()?.spaceId)

    /**
     * The household's entries. The first one the person is in (joined here or on another phone)
     * becomes theirs; while they are in one, another is left alone. Nothing of that one is agreed
     * on, so it is read whole once it becomes theirs, and an empty file here never deletes its
     * entries on the server.
     */
    override fun source(context: PlatformContext, space: Space): EntrySource {
        val store = MealsStore(context.filesPath)
        val now = store.household()
        val kept = Household(space.id, space.title, space.role)
        when {
            now == null -> {
                context.forgetSpace(MealsModule, space.id)
                store.setHousehold(kept)
                ModuleData.changed(MealsModule.id)
            }
            now.spaceId != space.id -> {
                context.forgetSpace(MealsModule, space.id)
                return Elsewhere
            }
            now != kept -> {
                store.setHousehold(kept)
                ModuleData.changed(MealsModule.id)
            }
        }
        return MealsEntries(store.householdData(space.id))
    }

    /**
     * The household is no longer there for the person. Its owner keeps what it had, as their own
     * (they stopped sharing it, here or on another phone); anyone else gets their own back.
     */
    override fun gone(context: PlatformContext, spaceId: String) {
        val store = MealsStore(context.filesPath)
        val household = store.household()?.takeIf { it.spaceId == spaceId } ?: return
        val data = store.householdData(spaceId)
        if (household.role == Role.OWNER) store.own.write(data.read())
        store.setHousehold(null)
        data.delete()
        ModuleData.changed(MealsModule.id)
        if (household.role != Role.OWNER) notice.value = "You're no longer in ‘${household.title}’. Your own Meal Planner is back."
    }

    override fun cantJoin(context: PlatformContext): String? =
        MealsStore(context.filesPath).household()?.let { "Meal Planner is in ‘${it.title}’. Leave it first: it is in one household at a time." }

    /** A space the person is in besides their household: nothing of it on the phone. */
    private object Elsewhere : EntrySource {
        override val collections = setOf(ENTRY_RECIPE, ENTRY_MEAL, ENTRY_GROCERY, ENTRY_PANTRY, ENTRY_AISLE)
        override fun read(): Map<EntryKey, JsonElement> = emptyMap()
        override fun write(changes: Map<EntryKey, JsonElement?>) {}
    }
}

/** One Meal Planner file as entries: the person's own, or their household's. */
internal class MealsEntries(private val file: MealsFileStore) : EntrySource {
    override val collections = setOf(ENTRY_RECIPE, ENTRY_MEAL, ENTRY_GROCERY, ENTRY_PANTRY, ENTRY_AISLE)

    override fun read(): Map<EntryKey, JsonElement> = file.read().entries()

    override fun write(changes: Map<EntryKey, JsonElement?>) {
        file.update { it.taking(changes) }
    }
}

private val entryJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

/** An id the server takes: 1 to 200 characters (an aisle chosen by hand is kept under its name's key). */
private fun fits(id: String) = id.isNotBlank() && id.length <= 200

internal fun MealsFile.entries(): Map<EntryKey, JsonElement> = buildMap {
    recipes.filter { fits(it.id) }.forEach { put(EntryKey(ENTRY_RECIPE, it.id), entryJson.encodeToJsonElement(it)) }
    plan.filter { fits(it.id) }.forEach { put(EntryKey(ENTRY_MEAL, it.id), entryJson.encodeToJsonElement(it)) }
    groceries.filter { fits(it.id) }.forEach { put(EntryKey(ENTRY_GROCERY, it.id), entryJson.encodeToJsonElement(it)) }
    pantry.filter { fits(it.id) }.forEach { put(EntryKey(ENTRY_PANTRY, it.id), entryJson.encodeToJsonElement(it)) }
    aisles.filterKeys(::fits).forEach { (key, aisle) -> put(EntryKey(ENTRY_AISLE, key), JsonObject(mapOf("aisle" to JsonPrimitive(aisle)))) }
}

/** What the server sent, kept in the file: each in its place, a new one after the others, a deleted one gone. */
internal fun MealsFile.taking(changes: Map<EntryKey, JsonElement?>): MealsFile {
    val recipes = recipes.toMutableList()
    val plan = plan.toMutableList()
    val groceries = groceries.toMutableList()
    val pantry = pantry.toMutableList()
    val aisles = aisles.toMutableMap()
    for ((key, value) in changes) {
        when (key.collection) {
            ENTRY_RECIPE -> recipes.take(key.id, value, { it.id }) { entryJson.decodeFromJsonElement<Recipe>(it) }
            ENTRY_MEAL -> plan.take(key.id, value, { it.id }) { entryJson.decodeFromJsonElement<PlannedMeal>(it) }
            ENTRY_GROCERY -> groceries.take(key.id, value, { it.id }) { entryJson.decodeFromJsonElement<GroceryItem>(it) }
            ENTRY_PANTRY -> pantry.take(key.id, value, { it.id }) { entryJson.decodeFromJsonElement<PantryItem>(it) }
            ENTRY_AISLE -> {
                if (value == null) {
                    aisles.remove(key.id)
                } else {
                    val aisle = runCatching { value.jsonObject["aisle"]?.jsonPrimitive?.content }.getOrNull() ?: continue
                    aisles[key.id] = aisle
                }
            }
        }
    }
    return MealsFile(version, recipes, plan, groceries, pantry, aisles)
}

/** [value] for [id] kept in this list: in its place, after the others when new, out when null. One it can't read is left out. */
private fun <T> MutableList<T>.take(id: String, value: JsonElement?, idOf: (T) -> String, decode: (JsonElement) -> T) {
    val at = indexOfFirst { idOf(it) == id }
    if (value == null) {
        if (at >= 0) removeAt(at)
        return
    }
    val one = runCatching { decode(value) }.getOrNull()?.takeIf { idOf(it) == id } ?: return
    if (at >= 0) this[at] = one else add(one)
}

/**
 * What the page changed from [base] to [mine], put onto [this] (the file as a sync may have left
 * it): each recipe, meal, grocery, pantry item and aisle changed on the page is the page's, every
 * other is as the file has it.
 */
fun MealsFile.withChanges(base: MealsFile, mine: MealsFile): MealsFile {
    val recipes = mergeById(recipes, base.recipes, mine.recipes) { it.id }
    val plan = mergeById(plan, base.plan, mine.plan) { it.id }
    val groceries = mergeById(groceries, base.groceries, mine.groceries) { it.id }
    val pantry = mergeById(pantry, base.pantry, mine.pantry) { it.id }
    val changed = (base.aisles.keys + mine.aisles.keys).filter { base.aisles[it] != mine.aisles[it] }
    val aisles = if (changed.isEmpty()) aisles else aisles.toMutableMap().apply {
        for (key in changed) {
            val aisle = mine.aisles[key]
            if (aisle == null) remove(key) else put(key, aisle)
        }
    }
    if (recipes === this.recipes && plan === this.plan && groceries === this.groceries && pantry === this.pantry && aisles === this.aisles) return this
    return MealsFile(version, recipes, plan, groceries, pantry, aisles)
}

/**
 * The person's own recipes brought into the household's: those it hasn't yet (the same id, or the
 * same page, or the same name), with the aisles they chose by hand where it has none.
 */
fun MealsFile.bringing(own: MealsFile): MealsFile {
    val missing = own.recipes.filter { mine -> recipes.none { it.sameRecipe(mine) } }
    if (missing.isEmpty()) return this
    return copy(recipes = recipes + missing, aisles = own.aisles + aisles)
}

/** How many of [own]'s recipes the household hasn't yet. */
fun MealsFile.missingFrom(own: MealsFile): Int = own.recipes.count { mine -> recipes.none { it.sameRecipe(mine) } }

private fun Recipe.sameRecipe(other: Recipe): Boolean =
    id == other.id || (sourceUrl != null && sourceUrl == other.sourceUrl) || name.trim().equals(other.name.trim(), ignoreCase = true)

package com.myselfmanager.app.meals

import com.myselfmanager.app.platform.delete
import com.myselfmanager.app.platform.isFile
import com.myselfmanager.app.platform.lastModified
import com.myselfmanager.app.platform.readText
import com.myselfmanager.app.platform.writeTextAtomically
import com.myselfmanager.app.sharelink.Role
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.Path
import kotlin.time.Instant

/**
 * The household the person's Meal Planner is in, shared on the Myself Manager Server (`meals/household.json`):
 * its space, what it is called and what they may do in it. One at a time.
 */
@Serializable
data class Household(val spaceId: String, val title: String = "", val role: Role = Role.EDITOR)

/**
 * Meal Planner's files in filesDir. The person's own (`meals/meals.json`) is theirs, also while they
 * are in a household, when it is set aside and the household's (`meals/household/<space>.json`) is
 * the one the pages show and change ([read], [update]). Every file is written whole, one change at
 * a time whoever makes it (the page, a sync).
 */
class MealsStore(root: Path) {
    private val folder = root / "meals"

    /** The person's own Meal Planner. */
    val own = MealsFileStore(folder / "meals.json")

    /** [spaceId]'s Meal Planner, as the phone keeps it. */
    fun householdData(spaceId: String) = MealsFileStore(folder / "household" / "${spaceId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }}.json")

    private val householdFile = folder / "household.json"

    /** The household the person is in; null when Meal Planner is their own. */
    fun household(): Household? = synchronized(lock) {
        if (!householdFile.isFile) return@synchronized null
        runCatching { mealsJson.decodeFromString(Household.serializer(), householdFile.readText()) }.getOrNull()
    }

    /** Into [household] (its data in its file), or out of every one ([household] null: their own is back). */
    fun setHousehold(household: Household?): Unit = synchronized(lock) {
        if (household == null) {
            householdFile.delete()
        } else {
            householdFile.writeTextAtomically(mealsJson.encodeToString(Household.serializer(), household))
        }
    }

    /** What the pages show and change: the household's when the person is in one, else their own. */
    fun active(): MealsFileStore = household()?.let { householdData(it.spaceId) } ?: own

    fun read(): MealsFile = active().read()

    fun write(data: MealsFile) = active().write(data)

    fun update(change: (MealsFile) -> MealsFile): MealsFile = active().update(change)

    companion object {
        /** The file as it is kept on the phone. */
        fun encode(data: MealsFile): String = mealsJson.encodeToString(MealsFile.serializer(), data)

        // One for every file and every store: the page's and a sync's are different objects on the same files.
        internal val lock = SynchronizedObject()
    }
}

/** One Meal Planner file: the person's own, or a household's. */
class MealsFileStore internal constructor(private val file: Path) {
    fun read(): MealsFile = synchronized(MealsStore.lock) { load() }

    /** When it last changed; null when there is none. */
    fun changedAt(): Instant? = file.lastModified().takeIf { file.isFile && it > 0 }?.let(Instant::fromEpochMilliseconds)

    fun write(data: MealsFile): Unit = synchronized(MealsStore.lock) { save(data) }

    /** [change] made to the file as it is now, with nothing else writing it meanwhile; what it is after. */
    fun update(change: (MealsFile) -> MealsFile): MealsFile = synchronized(MealsStore.lock) {
        val before = load()
        val after = change(before)
        if (after != before) save(after)
        after
    }

    /** The file goes (a household left). */
    fun delete(): Unit = synchronized(MealsStore.lock) { file.delete() }

    private fun load(): MealsFile {
        if (!file.isFile) return MealsFile()
        return runCatching { mealsJson.decodeFromString(MealsFile.serializer(), file.readText()) }.getOrDefault(MealsFile())
    }

    private fun save(data: MealsFile) = file.writeTextAtomically(MealsStore.encode(data))
}

private val mealsJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

package com.myself.app.meals

import com.myself.app.platform.delete
import com.myself.app.platform.isFile
import com.myself.app.platform.lastModified
import com.myself.app.platform.mkdirs
import com.myself.app.platform.readText
import com.myself.app.platform.renameTo
import com.myself.app.platform.writeText
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.json.Json
import okio.Path
import kotlin.time.Instant

/** Meal Planner's file in filesDir (`meals/meals.json`), written whole on every change. */
class MealsStore(root: Path) {
    private val folder = root / "meals"
    private val file = folder / "meals.json"
    private val lock = SynchronizedObject()

    fun read(): MealsFile = synchronized(lock) {
        if (!file.isFile) return@synchronized MealsFile()
        runCatching { mealsJson.decodeFromString(MealsFile.serializer(), file.readText()) }.getOrDefault(MealsFile())
    }

    /** When it last changed; null when there is none. */
    fun changedAt(): Instant? = file.lastModified().takeIf { file.isFile && it > 0 }?.let(Instant::fromEpochMilliseconds)

    fun write(data: MealsFile): Unit = synchronized(lock) {
        folder.mkdirs()
        val text = encode(data)
        val tmp = folder / (file.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
    }

    companion object {
        /** The file as it is kept on the phone. */
        fun encode(data: MealsFile): String = mealsJson.encodeToString(MealsFile.serializer(), data)
    }
}

private val mealsJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

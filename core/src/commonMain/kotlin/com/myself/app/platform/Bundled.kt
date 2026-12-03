package com.myself.app.platform

import kotlinx.coroutines.runBlocking

/**
 * The files one Gradle module ships under its `src/commonMain/composeResources/files/`, read
 * through that module's own `Res` (Workout's `WorkoutFiles`, Nutrition's `NutriFiles`). Paths are
 * relative to `composeResources`, e.g. `"files/nutri/nutrition_plan.json"`. Replaces Android
 * `context.assets.open(...)`.
 */
interface BundledFiles {
    suspend fun readBytes(path: String): ByteArray

    /** Where the file is, for an image loader (Coil on Android). */
    fun uri(path: String): String
}

/** Blocking variant for code paths that were synchronous on Android. Avoid on the main thread. */
fun BundledFiles.readBytesBlocking(path: String): ByteArray = runBlocking { readBytes(path) }

fun BundledFiles.readTextBlocking(path: String): String = readBytesBlocking(path).decodeToString()

/** True when the file ships with the app. */
fun BundledFiles.hasFile(path: String): Boolean = runCatching { readBytesBlocking(path) }.isSuccess

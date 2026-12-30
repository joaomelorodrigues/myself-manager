package com.myselfmanager.app.workout

import com.myselfmanager.app.platform.BundledFiles
import com.myselfmanager.app.workout.resources.Res
import org.jetbrains.compose.resources.ExperimentalResourceApi

/**
 * The files Workout ships, in its `composeResources/files/`: the exercise catalogue with its
 * thumbnails (`catalog/`, made by `tools/catalog/build_catalog.py`) and the bundled GIFs (`gifs/`).
 */
@OptIn(ExperimentalResourceApi::class)
internal object WorkoutFiles : BundledFiles {
    override suspend fun readBytes(path: String): ByteArray = Res.readBytes(path)

    override fun uri(path: String): String = Res.getUri(path)
}

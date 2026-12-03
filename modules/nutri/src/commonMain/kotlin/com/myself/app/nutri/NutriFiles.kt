package com.myself.app.nutri

import com.myself.app.nutri.resources.Res
import com.myself.app.platform.BundledFiles
import org.jetbrains.compose.resources.ExperimentalResourceApi

/** The files Nutrition ships, in its `composeResources/files/nutri/`: the meal plan and the recipes' photos. */
@OptIn(ExperimentalResourceApi::class)
internal object NutriFiles : BundledFiles {
    override suspend fun readBytes(path: String): ByteArray = Res.readBytes(path)

    override fun uri(path: String): String = Res.getUri(path)
}

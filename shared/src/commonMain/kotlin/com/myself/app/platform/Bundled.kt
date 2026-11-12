package com.myself.app.platform

import com.myself.app.resources.Res
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.ExperimentalResourceApi

/**
 * Files shipped with the app under `shared/src/commonMain/composeResources/files/`.
 * Paths are relative to `composeResources`, e.g. `"files/nutri/plano_nutricao.json"`.
 * Replaces Android `context.assets.open(...)`.
 */
@OptIn(ExperimentalResourceApi::class)
suspend fun readBundledBytes(path: String): ByteArray = Res.readBytes(path)

/** Blocking variant for code paths that were synchronous on Android. Avoid on the main thread. */
fun readBundledBytesBlocking(path: String): ByteArray = runBlocking { readBundledBytes(path) }

fun readBundledTextBlocking(path: String): String = readBundledBytesBlocking(path).decodeToString()

/** True when the bundled file exists. */
fun bundledFileExists(path: String): Boolean = runCatching { readBundledBytesBlocking(path) }.isSuccess

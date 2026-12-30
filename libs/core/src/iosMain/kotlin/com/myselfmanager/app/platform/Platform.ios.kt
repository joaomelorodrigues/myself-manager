package com.myselfmanager.app.platform

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.posix.CLOCK_MONOTONIC
import platform.posix.clock_gettime_nsec_np

/** iOS has one process-wide context; this is it. */
actual abstract class PlatformContext private constructor() {
    companion object INSTANCE : PlatformContext()
}

actual val LocalPlatformContext: ProvidableCompositionLocal<PlatformContext> =
    staticCompositionLocalOf { PlatformContext.INSTANCE }

actual val PlatformContext.appContext: PlatformContext
    get() = this

actual val PlatformContext.filesPath: Path
    get() = iosFilesRoot

private val iosFilesRoot: Path by lazy {
    val urls = NSFileManager.defaultManager.URLsForDirectory(NSApplicationSupportDirectory, NSUserDomainMask)
    val base = (urls.firstOrNull() as? NSURL)?.path ?: error("No Application Support directory")
    val root = "$base/Myself Manager".toPath()
    FileSystem.SYSTEM.createDirectories(root)
    root
}

actual val currentPlatform: PlatformKind = PlatformKind.IOS

actual val systemFileSystem: FileSystem = FileSystem.SYSTEM

/** Includes time asleep, like Android's `elapsedRealtime`. */
actual fun elapsedRealtimeMillis(): Long = (clock_gettime_nsec_np(CLOCK_MONOTONIC.toUInt()) / 1_000_000u).toLong()

actual fun uptimeMillis(): Long = (NSProcessInfo.processInfo.systemUptime * 1000.0).toLong()

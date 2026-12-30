package com.myselfmanager.app.platform

import androidx.compose.runtime.ProvidableCompositionLocal
import okio.Path

/**
 * What the Android code used to receive as `Context`.
 *
 * On Android this is `android.content.Context` itself, so existing call sites keep
 * passing the activity or application context. On iOS it is a single object
 * ([PlatformContext.INSTANCE] in iosMain): storage, preferences and system services
 * are process-wide there.
 */
expect abstract class PlatformContext

/** `LocalContext` on Android; a static local holding the singleton on iOS. */
expect val LocalPlatformContext: ProvidableCompositionLocal<PlatformContext>

/** Application-scoped context. Android: `applicationContext`. iOS: the singleton. */
expect val PlatformContext.appContext: PlatformContext

/**
 * Private app storage root. Android: `Context.filesDir` (so existing files keep
 * their paths after the update). iOS: `Application Support/Myself Manager`.
 */
expect val PlatformContext.filesPath: Path

enum class PlatformKind { ANDROID, IOS }

expect val currentPlatform: PlatformKind

val isIos: Boolean get() = currentPlatform == PlatformKind.IOS

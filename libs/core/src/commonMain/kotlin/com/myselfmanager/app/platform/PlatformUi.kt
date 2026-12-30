package com.myselfmanager.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale

/**
 * System back (Android back button / gesture, iOS edge swipe).
 * Replaces `androidx.activity.compose.BackHandler`.
 */
@Composable
expect fun PlatformBackHandler(enabled: Boolean = true, onBack: () -> Unit)

/** Save-a-file flow (Android "Create document", iOS export to Files). */
fun interface DocumentSaver {
    /** Asks where to save [suggestedName]; [content] is produced only once a place is chosen. */
    fun save(suggestedName: String, content: () -> ByteArray)
}

/**
 * [onResult] gets `null` when the person cancels, otherwise success or the write error.
 */
@Composable
expect fun rememberDocumentSaver(mimeType: String, onResult: (Result<Unit>?) -> Unit): DocumentSaver

/** Open-a-file flow (Android "Open document", iOS document picker). */
fun interface DocumentOpener {
    fun open()
}

/** [onResult] gets `null` when the person cancels, otherwise the bytes or the read error. */
@Composable
expect fun rememberDocumentOpener(mimeTypes: List<String>, onResult: (Result<ByteArray>?) -> Unit): DocumentOpener

/**
 * Asks for notification permission (Android 13+ runtime permission, iOS authorization).
 * Returns the launcher; [onResult] gets whether notifications are now allowed.
 */
@Composable
expect fun rememberNotificationPermissionRequest(onResult: (Boolean) -> Unit): () -> Unit

/**
 * Animated GIF that a module ships: [path] in its [files] (e.g. `"files/gifs/0017-kiJ4Z2K.gif"`).
 * Android decodes with Coil's animated decoder; iOS with Skia's codec.
 */
@Composable
expect fun AnimatedGif(
    files: BundledFiles,
    path: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
)

/**
 * Animated GIF from a file on the phone ([filePath] is absolute, e.g. a downloaded exercise
 * animation under the app's files folder). Same decoders as [AnimatedGif].
 */
@Composable
expect fun AnimatedGifFile(
    filePath: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
)

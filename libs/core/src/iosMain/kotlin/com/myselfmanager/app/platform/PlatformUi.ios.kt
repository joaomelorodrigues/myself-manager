package com.myselfmanager.app.platform

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okio.Path.Companion.toPath
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import platform.Foundation.NSData
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.writeToURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeData
import platform.UniformTypeIdentifiers.UTTypeJSON
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.NSObject
import platform.posix.memcpy

@OptIn(ExperimentalComposeUiApi::class)
@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

/** Top-most view controller, to present system sheets from Compose. */
internal fun topViewController(): UIViewController? {
    var top = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (top?.presentedViewController != null) top = top.presentedViewController
    return top
}

private class PickerDelegate(
    private val onPicked: (List<NSURL>) -> Unit,
    private val onCancel: () -> Unit,
) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        onPicked(didPickDocumentsAtURLs.mapNotNull { it as? NSURL })
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        onCancel()
    }
}

@Composable
actual fun rememberDocumentSaver(mimeType: String, onResult: (Result<Unit>?) -> Unit): DocumentSaver {
    val callback by rememberUpdatedState(onResult)
    val holder = remember { arrayOfNulls<PickerDelegate>(1) }
    return remember {
        DocumentSaver { name, content ->
            val written = runCatching {
                val url = NSURL.fileURLWithPath(NSTemporaryDirectory() + name)
                val bytes = content()
                val ok = bytes.toNSData().writeToURL(url, atomically = true)
                if (!ok) error("Couldn't prepare the file.")
                url
            }
            val url = written.getOrElse {
                callback(Result.failure(it))
                return@DocumentSaver
            }
            val delegate = PickerDelegate(
                onPicked = { callback(Result.success(Unit)); holder[0] = null },
                onCancel = { callback(null); holder[0] = null },
            )
            holder[0] = delegate
            val picker = UIDocumentPickerViewController(forExportingURLs = listOf(url), asCopy = true)
            picker.delegate = delegate
            topViewController()?.presentViewController(picker, animated = true, completion = null)
        }
    }
}

@Composable
actual fun rememberDocumentOpener(mimeTypes: List<String>, onResult: (Result<ByteArray>?) -> Unit): DocumentOpener {
    val callback by rememberUpdatedState(onResult)
    val holder = remember { arrayOfNulls<PickerDelegate>(1) }
    return remember(mimeTypes) {
        DocumentOpener {
            val types = mimeTypes.mapNotNull { mime ->
                if (mime == "application/json") UTTypeJSON else UTType.typeWithMIMEType(mime)
            }.ifEmpty { listOf(UTTypeData) }
            val delegate = PickerDelegate(
                onPicked = { urls ->
                    holder[0] = null
                    val url = urls.firstOrNull()
                    if (url == null) {
                        callback(null)
                    } else {
                        callback(
                            runCatching {
                                val access = url.startAccessingSecurityScopedResource()
                                try {
                                    NSData.dataWithContentsOfURL(url)?.toByteArray() ?: error("Couldn't read the file.")
                                } finally {
                                    if (access) url.stopAccessingSecurityScopedResource()
                                }
                            },
                        )
                    }
                },
                onCancel = { callback(null); holder[0] = null },
            )
            holder[0] = delegate
            val picker = UIDocumentPickerViewController(forOpeningContentTypes = types, asCopy = true)
            picker.delegate = delegate
            topViewController()?.presentViewController(picker, animated = true, completion = null)
        }
    }
}

@Composable
actual fun rememberNotificationPermissionRequest(onResult: (Boolean) -> Unit): () -> Unit {
    val callback by rememberUpdatedState(onResult)
    return remember {
        {
            UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
                UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge,
            ) { granted, _ ->
                refreshNotificationState()
                onMain { callback(granted) }
            }
        }
    }
}

private class GifFrames(val frames: List<ImageBitmap>, val durations: List<Long>)

private val gifCache = HashMap<String, GifFrames>()

private fun decodeGif(bytes: ByteArray): GifFrames {
    val codec = Codec.makeFromData(Data.makeFromBytes(bytes))
    val info = codec.imageInfo
    val count = codec.frameCount.coerceAtLeast(1)
    val durations = codec.framesInfo.map { it.duration.toLong() }
    val frames = ArrayList<ImageBitmap>(count)
    var previous: Bitmap? = null
    for (index in 0 until count) {
        val bitmap = Bitmap()
        bitmap.allocPixels(info)
        val prior = previous
        if (prior != null) {
            prior.readPixels()?.let { bitmap.installPixels(info, it, info.minRowBytes) }
            codec.readPixels(bitmap, index, index - 1)
        } else {
            codec.readPixels(bitmap, index)
        }
        bitmap.setImmutable()
        frames += bitmap.asComposeImageBitmap()
        previous = bitmap
    }
    return GifFrames(frames, List(count) { durations.getOrNull(it)?.takeIf { d -> d > 0 } ?: 100L })
}

@Composable
actual fun AnimatedGif(
    files: BundledFiles,
    path: String,
    contentDescription: String?,
    modifier: Modifier,
    contentScale: ContentScale,
) {
    val key = remember(files, path) { files.uri(path) }
    var gif by remember(key) { mutableStateOf(gifCache[key]) }
    LaunchedEffect(key) {
        if (gif == null) {
            gif = withContext(Dispatchers.Default) {
                runCatching { decodeGif(files.readBytes(path)) }.getOrNull()
            }?.also { gifCache[key] = it }
        }
    }
    GifFramesImage(gif, contentDescription, modifier, contentScale)
}

/** Downloaded GIFs: only the last few stay decoded, since any of the catalogue's 1,324 can be opened. */
private val fileGifCache = LinkedHashMap<String, GifFrames>()
private const val FILE_GIFS_KEPT = 6

@Composable
actual fun AnimatedGifFile(
    filePath: String,
    contentDescription: String?,
    modifier: Modifier,
    contentScale: ContentScale,
) {
    var gif by remember(filePath) { mutableStateOf(fileGifCache[filePath]) }
    LaunchedEffect(filePath) {
        if (gif == null) {
            gif = withContext(Dispatchers.Default) {
                runCatching { decodeGif(filePath.toPath().readBytes()) }.getOrNull()
            }?.also { decoded ->
                fileGifCache.remove(filePath)
                fileGifCache[filePath] = decoded
                while (fileGifCache.size > FILE_GIFS_KEPT) fileGifCache.remove(fileGifCache.keys.first())
            }
        }
    }
    GifFramesImage(gif, contentDescription, modifier, contentScale)
}

@Composable
private fun GifFramesImage(
    gif: GifFrames?,
    contentDescription: String?,
    modifier: Modifier,
    contentScale: ContentScale,
) {
    val current = gif
    if (current == null || current.frames.isEmpty()) {
        Box(modifier)
        return
    }
    var index by remember(current) { mutableIntStateOf(0) }
    if (current.frames.size > 1) {
        LaunchedEffect(current) {
            while (true) {
                delay(current.durations[index].coerceAtLeast(20L))
                index = (index + 1) % current.frames.size
            }
        }
    }
    Image(
        bitmap = current.frames[index],
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
    )
}

internal fun ByteArray.toNSData(): NSData {
    if (isEmpty()) return NSData()
    return usePinned { pinned -> NSData.create(bytes = pinned.addressOf(0), length = size.toULong()) }
}

internal fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    val bytes = ByteArray(size)
    if (size > 0) {
        bytes.usePinned { pinned -> memcpy(pinned.addressOf(0), this.bytes, length) }
    }
    return bytes
}

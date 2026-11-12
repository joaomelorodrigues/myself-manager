package com.myself.app.platform

import android.Manifest
import android.graphics.drawable.Animatable
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import com.myself.app.resources.Res
import org.jetbrains.compose.resources.ExperimentalResourceApi

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun rememberDocumentSaver(mimeType: String, onResult: (Result<Unit>?) -> Unit): DocumentSaver {
    val context = LocalContext.current
    val pending = remember { arrayOfNulls<() -> ByteArray>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mimeType)) { uri: Uri? ->
        val content = pending[0]
        pending[0] = null
        if (uri == null || content == null) {
            onResult(null)
            return@rememberLauncherForActivityResult
        }
        onResult(
            runCatching {
                val stream = context.contentResolver.openOutputStream(uri) ?: error("Não consegui abrir o ficheiro.")
                stream.use { it.write(content()) }
            },
        )
    }
    return remember(launcher) {
        DocumentSaver { name, content ->
            pending[0] = content
            launcher.launch(name)
        }
    }
}

@Composable
actual fun rememberDocumentOpener(mimeTypes: List<String>, onResult: (Result<ByteArray>?) -> Unit): DocumentOpener {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) {
            onResult(null)
            return@rememberLauncherForActivityResult
        }
        onResult(
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Não consegui ler o ficheiro.")
            },
        )
    }
    return remember(launcher) { DocumentOpener { launcher.launch(mimeTypes.toTypedArray()) } }
}

@Composable
actual fun rememberNotificationPermissionRequest(onResult: (Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onResult(granted)
    }
    return remember(launcher) {
        {
            if (Build.VERSION.SDK_INT >= 33) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                onResult(notificationsEnabled(context))
            }
        }
    }
}

/** ImageDecoder on API 28+, GifDecoder below. Hardware bitmaps freeze the first frame. */
private fun gifImageLoader(context: android.content.Context): ImageLoader =
    gifLoader ?: ImageLoader.Builder(context.applicationContext)
        .components {
            if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) else add(GifDecoder.Factory())
        }
        .build()
        .also { gifLoader = it }

private var gifLoader: ImageLoader? = null

@OptIn(ExperimentalResourceApi::class)
@Composable
actual fun AnimatedGif(
    resourcePath: String,
    contentDescription: String?,
    modifier: Modifier,
    contentScale: ContentScale,
) {
    val context = LocalContext.current
    val loader = remember(context) { gifImageLoader(context) }
    val request = remember(resourcePath) {
        ImageRequest.Builder(context)
            .data(Res.getUri(resourcePath))
            .allowHardware(false)
            .crossfade(false)
            .setParameter(GifDecoder.REPEAT_COUNT_KEY, -1)
            .build()
    }
    LoopingImage(request, loader, contentDescription, modifier, contentScale)
}

@Composable
actual fun AnimatedGifFile(
    filePath: String,
    contentDescription: String?,
    modifier: Modifier,
    contentScale: ContentScale,
) {
    val context = LocalContext.current
    val loader = remember(context) { gifImageLoader(context) }
    val request = remember(filePath) {
        ImageRequest.Builder(context)
            .data(java.io.File(filePath))
            .allowHardware(false)
            .crossfade(false)
            .setParameter(GifDecoder.REPEAT_COUNT_KEY, -1)
            .build()
    }
    LoopingImage(request, loader, contentDescription, modifier, contentScale)
}

@Composable
private fun LoopingImage(
    request: ImageRequest,
    loader: ImageLoader,
    contentDescription: String?,
    modifier: Modifier,
    contentScale: ContentScale,
) {
    AsyncImage(
        model = request,
        imageLoader = loader,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
        onSuccess = { state ->
            val drawable = state.result.drawable
            if (drawable is Animatable) drawable.start()
        },
    )
}

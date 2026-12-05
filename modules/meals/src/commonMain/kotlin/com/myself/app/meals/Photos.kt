package com.myself.app.meals

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.myself.app.meals.resources.Res
import com.myself.app.meals.resources.ic_meals
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.currentTimeMillis
import com.myself.app.platform.delete
import com.myself.app.platform.filesPath
import com.myself.app.platform.isFile
import com.myself.app.platform.mkdirs
import com.myself.app.platform.plainHttpClient
import com.myself.app.platform.readBytes
import com.myself.app.platform.renameTo
import com.myself.app.platform.writeBytes
import com.myself.app.ui.theme.Ink
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8
import okio.Path
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.painterResource
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * Recipe photos. Each is downloaded the first time it shows and kept in filesDir/meal-photos, so a
 * recipe looks the same without internet and after its site moves its pictures. In memory they are
 * held at most 900 px on the long side.
 */

/** Where the screens get photos: the phone's cache, or a fake in screenshots. */
interface PhotoLoader {
    /** The photo when it is already in memory, so a grid scrolled back does not blink. */
    fun peek(url: String): ImageBitmap?

    /** The photo from the phone or, the first time, from its site. Null when it does not load. */
    suspend fun load(url: String): ImageBitmap?
}

val LocalPhotos = staticCompositionLocalOf<PhotoLoader?> { null }

class PhotoCache(
    root: Path,
    private val client: HttpClient,
    private val maxSide: Int = 900,
    private val memorySize: Int = 32,
) : PhotoLoader {
    private val folder = root / "meal-photos"
    private val lock = SynchronizedObject()
    private val memory = LinkedHashMap<String, ImageBitmap>()

    /** Addresses that failed, and when: tried again after a while, since most failures are a dropped connection. */
    private val failed = mutableMapOf<String, Long>()

    override fun peek(url: String): ImageBitmap? = synchronized(lock) {
        memory.remove(url)?.also { memory[url] = it }
    }

    override suspend fun load(url: String): ImageBitmap? {
        peek(url)?.let { return it }
        val image = fetch(url) ?: return null
        synchronized(lock) {
            memory[url] = image
            while (memory.size > memorySize) memory.remove(memory.keys.first())
        }
        return image
    }

    private suspend fun fetch(url: String): ImageBitmap? = withContext(Dispatchers.IO) {
        val at = currentTimeMillis()
        if (synchronized(lock) { failed[url]?.let { at - it < RETRY_MS } == true }) return@withContext null
        val file = folder / (url.encodeUtf8().sha1().hex() + ".img")
        val cached = file.isFile
        val bytes = if (cached) {
            runCatching { file.readBytes() }.getOrNull()
        } else {
            download(url)?.also { saved ->
                folder.mkdirs()
                val tmp = folder / (file.name + ".tmp")
                runCatching {
                    tmp.writeBytes(saved)
                    tmp.renameTo(file)
                }
            }
        }
        val image = bytes?.let { runCatching { shrink(it.decodeToImageBitmap(), maxSide) }.getOrNull() }
        // A cached file that does not decode is downloaded again next time.
        if (image == null && cached) file.delete()
        synchronized(lock) { if (image == null) failed[url] = at else failed.remove(url) }
        image
    }

    private suspend fun download(url: String): ByteArray? = try {
        val response = client.get(url) {
            header(HttpHeaders.UserAgent, BROWSER_USER_AGENT)
            header(HttpHeaders.Accept, "image/webp,image/png,image/jpeg,image/*;q=0.8")
        }
        val type = response.headers[HttpHeaders.ContentType].orEmpty()
        if (response.status.isSuccess() && (type.isEmpty() || type.startsWith("image/", ignoreCase = true))) {
            response.bodyAsBytes().takeIf { it.size > 64 }
        } else {
            null
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        null
    }
}

/** How long a photo that failed waits before it is downloaded again. */
private const val RETRY_MS = 2 * 60 * 1000L

/** [image] scaled down so its long side is at most [maxSide] pixels; small ones as they are. */
private fun shrink(image: ImageBitmap, maxSide: Int): ImageBitmap {
    val long = max(image.width, image.height)
    if (long <= maxSide) return image
    val scale = maxSide.toFloat() / long
    val width = (image.width * scale).roundToInt().coerceAtLeast(1)
    val height = (image.height * scale).roundToInt().coerceAtLeast(1)
    val target = ImageBitmap(width, height)
    Canvas(target).drawImageRect(
        image = image,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(image.width, image.height),
        dstOffset = IntOffset.Zero,
        dstSize = IntSize(width, height),
        paint = Paint().apply { filterQuality = FilterQuality.Medium },
    )
    return target
}

private val cacheLock = SynchronizedObject()
private var sharedCache: PhotoCache? = null

/** One cache for the whole app, with its own HTTPS client. */
private fun appPhotos(root: Path): PhotoCache = synchronized(cacheLock) {
    sharedCache ?: PhotoCache(
        root,
        plainHttpClient {
            expectSuccess = false
            install(HttpTimeout) {
                requestTimeoutMillis = 20_000
                connectTimeoutMillis = 10_000
            }
        },
    ).also { sharedCache = it }
}

@Composable
private fun rememberPhotos(): PhotoLoader {
    LocalPhotos.current?.let { return it }
    val root = LocalPlatformContext.current.filesPath
    return remember(root) { appPhotos(root) }
}

/**
 * A recipe's photo, cropped to fill [modifier]'s box. Until it loads, or when there is none, a
 * warm tile with the module's knife and fork stands in.
 */
@Composable
fun RecipePhoto(url: String?, modifier: Modifier = Modifier, iconSize: Dp = 32.dp) {
    val loader = rememberPhotos()
    var image by remember(url) { mutableStateOf(url?.let { loader.peek(it) }) }
    LaunchedEffect(url) {
        if (url != null && image == null) image = loader.load(url)
    }
    Box(
        modifier.background(
            Brush.linearGradient(
                listOf(MealsTint.copy(alpha = 0.5f), MealsTint.copy(alpha = 0.18f)),
                start = Offset.Zero,
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
            ),
        ),
        contentAlignment = Alignment.Center,
    ) {
        val shown = image
        if (shown != null) {
            Image(shown, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(painterResource(Res.drawable.ic_meals), contentDescription = null, tint = Ink.copy(alpha = 0.55f), modifier = Modifier.size(iconSize))
        }
    }
}

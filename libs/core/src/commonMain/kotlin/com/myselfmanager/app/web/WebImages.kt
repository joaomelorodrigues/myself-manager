package com.myselfmanager.app.web

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.currentTimeMillis
import com.myselfmanager.app.platform.delete
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.isFile
import com.myselfmanager.app.platform.mkdirs
import com.myselfmanager.app.platform.plainHttpClient
import com.myselfmanager.app.platform.readBytes
import com.myselfmanager.app.platform.renameTo
import com.myselfmanager.app.platform.writeBytes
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
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * Pictures from the web: a collection's covers, a recipe's photo. Each is downloaded the first time
 * it shows and kept in a folder of the app's files, so a page looks the same without internet and
 * after the site moves its pictures. In memory they are held scaled down, the last few only.
 */

/** Where the screens get pictures: the phone's cache, or a fake in screenshots ([LocalWebImages]). */
interface WebImages {
    /** The picture when it is already in memory, so a grid scrolled back does not blink. */
    fun peek(url: String): ImageBitmap?

    /** The picture from the phone or, the first time, from its site; [alt] when [url] fails. Null when neither loads. */
    suspend fun load(url: String, alt: String? = null): ImageBitmap?
}

/** Pictures for every screen in place of the phone's caches, when set: a fake, in screenshots. */
val LocalWebImages = staticCompositionLocalOf<WebImages?> { null }

/**
 * The pictures kept in [folder], downloaded with [client]. In memory each is at most [maxSide] px on
 * its long side, and only the last [memorySize] used are held.
 */
class WebImageCache(
    private val folder: Path,
    private val client: HttpClient,
    private val maxSide: Int,
    private val memorySize: Int,
    private val now: () -> Long = ::currentTimeMillis,
) : WebImages {
    private val lock = SynchronizedObject()
    private val memory = LinkedHashMap<String, ImageBitmap>()

    /**
     * Addresses that failed, and when: not tried again on every scroll, but tried again after
     * [RETRY_MS], since most failures are a dropped connection rather than a missing image.
     */
    private val failed = mutableMapOf<String, Long>()

    override fun peek(url: String): ImageBitmap? = synchronized(lock) {
        memory.remove(url)?.also { memory[url] = it }
    }

    override suspend fun load(url: String, alt: String?): ImageBitmap? {
        peek(url)?.let { return it }
        val image = fetch(url) ?: alt?.let { fetch(it) }
        if (image != null) {
            synchronized(lock) {
                memory[url] = image
                while (memory.size > memorySize) memory.remove(memory.keys.first())
            }
        }
        return image
    }

    private suspend fun fetch(url: String): ImageBitmap? = withContext(Dispatchers.IO) {
        val at = now()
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

/** How long a picture that failed waits before it is downloaded again. */
private const val RETRY_MS = 2 * 60 * 1000L

/** [image] scaled down so its long side is at most [maxSide] pixels; small ones as they are. */
internal fun shrink(image: ImageBitmap, maxSide: Int): ImageBitmap {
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

private val cachesLock = SynchronizedObject()
private val caches = mutableMapOf<Path, WebImageCache>()

/**
 * The pictures kept in [folder] of the app's files ([WebImageCache]): one cache for the whole app,
 * with its own HTTPS client; [LocalWebImages] instead when it is set. [prepare] runs on the app's
 * files before the cache is first made (an older version's folder moved to [folder]).
 */
@Composable
fun rememberWebImages(folder: String, maxSide: Int, memorySize: Int, prepare: (Path) -> Unit = {}): WebImages {
    LocalWebImages.current?.let { return it }
    val root = LocalPlatformContext.current.filesPath
    return remember(root, folder) {
        synchronized(cachesLock) {
            caches.getOrPut(root / folder) {
                prepare(root)
                WebImageCache(
                    root / folder,
                    plainHttpClient {
                        expectSuccess = false
                        install(PublicWebOnly)
                        install(HttpTimeout) {
                            requestTimeoutMillis = 20_000
                            connectTimeoutMillis = 10_000
                        }
                    },
                    maxSide,
                    memorySize,
                )
            }
        }
    }
}

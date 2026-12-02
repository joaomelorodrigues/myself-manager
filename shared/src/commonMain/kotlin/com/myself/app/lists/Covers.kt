package com.myself.app.lists

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.myself.app.migration.migrateLegacyFiles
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
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * Covers. Each one is downloaded the first time it shows and kept in filesDir/list-covers, so a
 * collection looks the same without internet and after the site moves its pictures. In memory they
 * are held at most 600 px on the long side: a grid of posters stays light.
 */

/** Where the screens get covers: the phone's cache, or a fake in screenshots. */
interface CoverLoader {
    /** The cover when it is already in memory, so a grid scrolled back does not blink. */
    fun peek(url: String): ImageBitmap?

    /** The cover from the phone or, the first time, from the site; [alt] when [url] fails. Null when neither loads. */
    suspend fun load(url: String, alt: String?): ImageBitmap?
}

val LocalCovers = staticCompositionLocalOf<CoverLoader?> { null }

class CoverCache(
    root: Path,
    private val client: HttpClient,
    private val maxSide: Int = 600,
    private val memorySize: Int = 48,
    private val now: () -> Long = ::currentTimeMillis,
) : CoverLoader {
    init {
        migrateLegacyFiles(root)
    }

    private val folder = root / "list-covers"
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

/** [image] scaled down so its long side is at most [maxSide] pixels; small ones as they are. */
/** How long a cover that failed waits before it is downloaded again. */
private const val RETRY_MS = 2 * 60 * 1000L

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

private val cacheLock = SynchronizedObject()
private var sharedCache: CoverCache? = null

/** One cache for the whole app, with its own HTTPS client. */
private fun appCovers(root: Path): CoverCache = synchronized(cacheLock) {
    sharedCache ?: CoverCache(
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
private fun rememberCovers(): CoverLoader {
    LocalCovers.current?.let { return it }
    val root = LocalPlatformContext.current.filesPath
    return remember(root) { appCovers(root) }
}

/**
 * An item's cover, cropped to fill [modifier]'s box. Until it loads, or when there is none, a
 * tile in the list's [tint] with the title's initials stands in its place.
 */
@Composable
fun Cover(
    record: SiteRecord?,
    title: String,
    tint: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
    initials: Boolean = true,
) {
    val loader = rememberCovers()
    val url = record?.image
    var image by remember(url) { mutableStateOf(url?.let { loader.peek(it) }) }
    LaunchedEffect(url) {
        if (url != null && image == null) image = loader.load(url, record?.imageAlt)
    }
    Box(
        modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(tint.copy(alpha = 0.55f), tint.copy(alpha = 0.22f)),
                    start = Offset.Zero,
                    end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        val shown = image
        if (shown != null) {
            Image(shown, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else if (initials) {
            Text(
                initialsOf(title),
                color = Ink.copy(alpha = 0.75f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                modifier = Modifier.padding(4.dp),
            )
        }
    }
}

/** "Dune: Part Two" → "DP": the first letters of the first two words. */
internal fun initialsOf(title: String): String =
    title.split(' ', ':', '-', '–', '/')
        .filter { word -> word.firstOrNull()?.isLetterOrDigit() == true }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifEmpty { "·" }

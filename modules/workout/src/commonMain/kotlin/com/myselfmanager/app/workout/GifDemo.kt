package com.myselfmanager.app.workout

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.platform.AnimatedGif
import com.myselfmanager.app.platform.AnimatedGifFile
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.hasFile
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_fitness
import com.myselfmanager.app.ui.theme.Background
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.Muted
import com.myselfmanager.app.ui.theme.SurfaceHigh
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.painterResource

/** Bundled path of an exercise GIF, relative to `composeResources`. */
fun gifResourcePath(fileName: String): String = "files/gifs/$fileName"

private val bundledFiles = HashMap<String, Boolean>()
private val bundledFilesLock = SynchronizedObject()

/**
 * Whether the app ships the file at [path]. Checking reads the file once, so the answer is
 * kept per path for the life of the process.
 */
private fun isBundled(path: String): Boolean {
    synchronized(bundledFilesLock) { bundledFiles[path] }?.let { return it }
    val present = WorkoutFiles.hasFile(path)
    synchronized(bundledFilesLock) { bundledFiles[path] = present }
    return present
}

/** Whether the GIF ships with the app. */
fun hasGifAsset(fileName: String?): Boolean = !fileName.isNullOrBlank() && isBundled(gifResourcePath(fileName))

/** Whether the catalogue ships a thumbnail for this GIF (every dataset exercise has one). */
fun hasThumb(fileName: String?): Boolean = !fileName.isNullOrBlank() && isBundled(thumbResourcePath(mediaOfGif(fileName)))

/** A Gym visual animation or thumbnail is shown for this GIF name, so the credit goes with it. */
fun hasExerciseMedia(fileName: String?): Boolean = hasGifAsset(fileName) || hasThumb(fileName)

/**
 * The exercise's animation. A bundled GIF plays at once. Any other exercise of the catalogue plays
 * its downloaded copy; until there is one, it shows the thumbnail, downloads the GIF and, without
 * internet, says the animation comes when there is a connection.
 *
 * [quiet]: small or decorative places (posters, rows) show the thumbnail and never download.
 */
@Composable
fun WorkoutGif(
    fileName: String?,
    name: String,
    cues: List<String>,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    quiet: Boolean = false,
) {
    val present = remember(fileName) { hasGifAsset(fileName) }
    val clickable = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    if (present && fileName != null) {
        AnimatedGif(
            files = WorkoutFiles,
            path = gifResourcePath(fileName),
            contentDescription = "Animation of $name",
            modifier = modifier
                .testTag("workout-gif")
                .background(Color.White)
                .then(clickable),
            contentScale = ContentScale.Fit,
        )
        return
    }
    val thumb = remember(fileName) { hasThumb(fileName) }
    if (fileName == null || !thumb) {
        GifFallback(name, cues, modifier)
        return
    }
    DownloadedGif(fileName, name, modifier.then(clickable), quiet)
}

@Composable
private fun DownloadedGif(fileName: String, name: String, modifier: Modifier, quiet: Boolean) {
    val context = LocalPlatformContext.current
    val cache = remember(context) { ExerciseGifs.cache(context) }
    val state by remember(cache, fileName) { cache.state(fileName) }.collectAsState(initial = remember(cache, fileName) { cache.currentState(fileName) })
    LaunchedEffect(cache, fileName, quiet) {
        if (!quiet && cache.currentState(fileName) !is GifState.Ready) cache.fetch(fileName)
    }
    val current = state
    if (current is GifState.Ready) {
        // The still sits underneath until the first frame is decoded.
        Box(modifier.background(Color.White)) {
            CatalogThumb(mediaOfGif(fileName), null, Modifier.fillMaxSize())
            AnimatedGifFile(
                filePath = current.path.toString(),
                contentDescription = "Animation of $name",
                modifier = Modifier.fillMaxSize().testTag("workout-gif"),
                contentScale = ContentScale.Fit,
            )
        }
        return
    }
    Box(modifier.background(Color.White).testTag("workout-gif-thumb")) {
        CatalogThumb(mediaOfGif(fileName), "Picture of $name", Modifier.fillMaxSize())
        if (quiet) return@Box
        // A small pill in the top corner, so the credit stays readable in the bottom one.
        val pill = Modifier
            .align(Alignment.TopStart)
            .padding(10.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Ink.copy(alpha = 0.78f))
            .padding(horizontal = 10.dp, vertical = 6.dp)
        when (current) {
            is GifState.Failed -> Text(
                if (current.offline) GIF_OFFLINE_TEXT else GIF_UNAVAILABLE_TEXT,
                modifier = pill.testTag("gif-offline"),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
            )
            else -> Row(
                pill.testTag("gif-loading"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(Modifier.size(12.dp), color = Accent, strokeWidth = 2.dp, trackColor = Color.Transparent)
                Text("Loading the animation", color = Color.White, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** Thumbnails decoded lately, so a list scrolled back and forth does not decode them again. */
object ThumbCache {
    private const val KEPT = 160
    private val lock = SynchronizedObject()
    private val bitmaps = LinkedHashMap<String, ImageBitmap>()

    fun peek(media: String): ImageBitmap? = synchronized(lock) {
        bitmaps.remove(media)?.also { bitmaps[media] = it }
    }

    @OptIn(ExperimentalResourceApi::class)
    suspend fun load(media: String): ImageBitmap? {
        peek(media)?.let { return it }
        val bitmap = withContext(Dispatchers.IO) {
            runCatching { WorkoutFiles.readBytes(thumbResourcePath(media)).decodeToImageBitmap() }.getOrNull()
        } ?: return null
        synchronized(lock) {
            bitmaps[media] = bitmap
            while (bitmaps.size > KEPT) bitmaps.remove(bitmaps.keys.first())
        }
        return bitmap
    }
}

/** The 180×180 still of a catalogue exercise, on white like the GIFs. */
@Composable
fun CatalogThumb(media: String, contentDescription: String?, modifier: Modifier = Modifier) {
    val bitmap by produceState(ThumbCache.peek(media), media) {
        if (value == null) value = ThumbCache.load(media)
    }
    Box(modifier.background(Color.White)) {
        bitmap?.let {
            Image(it, contentDescription, Modifier.fillMaxSize().testTag("catalog-thumb"), contentScale = ContentScale.Fit)
        }
    }
}

@Composable
private fun GifFallback(name: String, cues: List<String>, modifier: Modifier) {
    Column(
        modifier
            .testTag("workout-gif-fallback")
            .background(Background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Box(
            Modifier.size(88.dp).clip(CircleShape).background(Accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(Res.drawable.ic_fitness), contentDescription = null, tint = Accent, modifier = Modifier.size(40.dp))
        }
        Text(name, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        Text("No video for this exercise.", color = Muted, style = MaterialTheme.typography.bodyMedium)
        cues.take(3).forEach { step ->
            Text("· $step", color = TextPrimary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun HeroGif(fileName: String, name: String, modifier: Modifier = Modifier.fillMaxSize()) {
    Box(modifier) {
        WorkoutGif(fileName, name, emptyList(), Modifier.fillMaxSize(), quiet = true)
    }
}

/**
 * An exercise's animation in a small circle at the start of its row in a list, as on the watch.
 * It plays when the animation is on the phone; a plan's own animations show their still until
 * downloaded. Without one, the Workout icon. Decorative: the row says the exercise's name.
 */
@Composable
fun RowGif(fileName: String?, name: String, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val known = remember(fileName) { hasGifAsset(fileName) || hasThumb(fileName) }
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (known) Color.White else SurfaceHigh)
            .clearAndSetSemantics {}
            .testTag("row-gif"),
        contentAlignment = Alignment.Center,
    ) {
        if (known) {
            WorkoutGif(fileName, name, emptyList(), Modifier.fillMaxSize(), quiet = true)
        } else {
            Icon(painterResource(Res.drawable.ic_fitness), contentDescription = null, tint = TextSecondary, modifier = Modifier.size(size * 0.45f))
        }
    }
}

/** Credit the animations' licence asks for wherever they are shown (exercises-dataset NOTICE). */
const val GIF_CREDIT = "Animations © Gym visual — gymvisual.com"

/** The credit on top of an animation, in a corner of its white box. */
@Composable
fun GifCreditOverlay(modifier: Modifier = Modifier) {
    Text(
        "© Gym visual",
        modifier = modifier.padding(horizontal = 12.dp, vertical = 8.dp).testTag("gif-credit"),
        color = Color.Black.copy(alpha = 0.45f),
        style = MaterialTheme.typography.labelSmall,
    )
}

/** The credit as a line of text, under lists of exercises with small animations. */
@Composable
fun GifCreditLine(modifier: Modifier = Modifier) {
    Text(
        GIF_CREDIT,
        modifier = modifier,
        color = Muted,
        style = MaterialTheme.typography.labelSmall,
    )
}

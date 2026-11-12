package com.myself.app.treino

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.myself.app.platform.AnimatedGif
import com.myself.app.platform.bundledFileExists
import com.myself.app.resources.Res
import com.myself.app.resources.ic_fitness
import com.myself.app.ui.theme.Background
import com.myself.app.ui.theme.Lime
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.TextPrimary
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import org.jetbrains.compose.resources.painterResource

/** Bundled path of an exercise GIF, relative to `composeResources`. */
fun gifResourcePath(fileName: String): String = "files/gifs/$fileName"

private val gifPresence = HashMap<String, Boolean>()
private val gifPresenceLock = SynchronizedObject()

/**
 * Whether the GIF ships with the app. Checking reads the file once, so the answer is
 * kept per file name for the life of the process.
 */
fun hasGifAsset(fileName: String?): Boolean {
    if (fileName.isNullOrBlank()) return false
    synchronized(gifPresenceLock) { gifPresence[fileName] }?.let { return it }
    val present = bundledFileExists(gifResourcePath(fileName))
    synchronized(gifPresenceLock) { gifPresence[fileName] = present }
    return present
}

@Composable
fun WorkoutGif(
    fileName: String?,
    name: String,
    cues: List<String>,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val present = remember(fileName) { hasGifAsset(fileName) }
    if (!present || fileName == null) {
        GifFallback(name, cues, modifier)
        return
    }
    AnimatedGif(
        resourcePath = gifResourcePath(fileName),
        contentDescription = "Animação de $name",
        modifier = modifier
            .testTag("workout-gif")
            .background(Color.White)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentScale = ContentScale.Fit,
    )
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
            Modifier.size(88.dp).clip(CircleShape).background(Lime.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(Res.drawable.ic_fitness), contentDescription = null, tint = Lime, modifier = Modifier.size(40.dp))
        }
        Text(name, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        Text("Sem vídeo deste exercício.", color = Muted, style = MaterialTheme.typography.bodyMedium)
        cues.take(3).forEach { step ->
            Text("· $step", color = TextPrimary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun HeroGif(fileName: String, name: String, modifier: Modifier = Modifier.fillMaxSize(), darken: Boolean = false) {
    Box(modifier) {
        WorkoutGif(fileName, name, emptyList(), Modifier.fillMaxSize())
        if (darken) {
            Box(Modifier.fillMaxSize().background(Background.copy(alpha = 0.28f)))
        }
    }
}

/** Credit the animations' licence asks for wherever they are shown (exercises-dataset NOTICE). */
const val GIF_CREDIT = "Animações © Gym visual — gymvisual.com"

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

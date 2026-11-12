package com.myself.app.treino

import android.content.Context
import android.graphics.drawable.Animatable
import android.os.Build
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import com.myself.app.R
import com.myself.app.ui.theme.Background
import com.myself.app.ui.theme.Lime
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.TextPrimary

fun gifAssetUri(fileName: String): String = "file:///android_asset/gifs/$fileName"

fun hasGifAsset(context: Context, fileName: String?): Boolean {
    if (fileName.isNullOrBlank()) return false
    return runCatching {
        context.assets.open("gifs/$fileName").close()
        true
    }.getOrDefault(false)
}

/** ImageDecoder on API 28+, GifDecoder below. Hardware bitmaps freeze the first frame. */
fun gifImageLoader(context: Context): ImageLoader {
    val sdk = Build.VERSION.SDK_INT
    val app = context.applicationContext
    return loaders.getOrPut(sdk) {
        ImageLoader.Builder(app)
            .components {
                if (sdk >= 28) add(ImageDecoderDecoder.Factory()) else add(GifDecoder.Factory())
            }
            .build()
    }
}

private val loaders = HashMap<Int, ImageLoader>()

fun gifRequest(context: Context, fileName: String): ImageRequest =
    ImageRequest.Builder(context)
        .data(gifAssetUri(fileName))
        .allowHardware(false)
        .crossfade(false)
        .setParameter(GifDecoder.REPEAT_COUNT_KEY, -1)
        .build()

@Composable
fun WorkoutGif(
    fileName: String?,
    name: String,
    cues: List<String>,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val present = remember(fileName) { hasGifAsset(context, fileName) }
    if (!present || fileName == null) {
        GifFallback(name, cues, modifier)
        return
    }
    val loader = remember(context) { gifImageLoader(context) }
    val request = remember(fileName) { gifRequest(context, fileName) }
    AsyncImage(
        model = request,
        imageLoader = loader,
        contentDescription = "Animação de $name",
        modifier = modifier
            .testTag("workout-gif")
            .background(androidx.compose.ui.graphics.Color.White)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentScale = ContentScale.Fit,
        onSuccess = { state ->
            val drawable = state.result.drawable
            if (drawable is Animatable) drawable.start()
        },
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
            Icon(painterResource(R.drawable.ic_fitness), contentDescription = null, tint = Lime, modifier = Modifier.size(40.dp))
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

package com.myselfmanager.wear.workout.ui

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import com.myselfmanager.wear.workout.R
import com.myselfmanager.wear.workout.WatchGifs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * The exercise's animation, on white as on the phone, decoded at the size it is shown. Before it
 * arrives from the phone (or for an exercise without one), the Workout icon.
 */
@Composable
fun ExerciseGif(name: String?, size: Dp, modifier: Modifier = Modifier, shape: Shape = CircleShape) {
    val have by WatchGifs.have.collectAsStateWithLifecycle()
    val file = remember(name, have) { WatchGifs.file(name) }
    val px = with(LocalDensity.current) { size.roundToPx() }
    val drawable by produceState<Drawable?>(null, file, px) { value = file?.let { decode(it, px) } }
    val image = drawable
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(if (image != null) Color.White else MaterialTheme.colorScheme.surfaceContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (image == null) {
            Icon(
                painterResource(R.drawable.ic_nav_workout),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size * 0.45f),
            )
        } else {
            val painter = remember(image) { DrawablePainter(image) }
            Image(painter, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            DisposableEffect(painter) {
                painter.animate(true)
                onDispose { painter.animate(false) }
            }
        }
    }
}

/**
 * Draws a drawable straight into Compose, with no Android view in between. An animated GIF drawn
 * on the hardware canvas is moved on by the render thread; the callback covers the other cases.
 */
private class DrawablePainter(private val drawable: Drawable) : Painter() {
    private var frame by mutableIntStateOf(0)
    private val handler = Handler(Looper.getMainLooper())
    private val callback = object : Drawable.Callback {
        override fun invalidateDrawable(who: Drawable) {
            frame++
        }

        override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
            handler.postAtTime(what, `when`)
        }

        override fun unscheduleDrawable(who: Drawable, what: Runnable) {
            handler.removeCallbacks(what)
        }
    }

    override val intrinsicSize: Size
        get() = if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
            Size(drawable.intrinsicWidth.toFloat(), drawable.intrinsicHeight.toFloat())
        } else {
            Size.Unspecified
        }

    fun animate(on: Boolean) {
        val animated = drawable as? AnimatedImageDrawable ?: return
        if (on) {
            drawable.callback = callback
            animated.start()
        } else {
            animated.stop()
            drawable.callback = null
        }
    }

    override fun DrawScope.onDraw() {
        frame // read, so an invalidation draws again
        drawIntoCanvas { canvas ->
            drawable.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
            drawable.draw(canvas.nativeCanvas)
        }
    }
}

/** [file] as a drawable no larger than [px] across (an animated one for a GIF), or null. */
private suspend fun decode(file: File, px: Int): Drawable? = withContext(Dispatchers.IO) {
    runCatching {
        ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
            val largest = maxOf(info.size.width, info.size.height)
            if (px in 1 until largest) {
                val scale = px.toFloat() / largest
                decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1), (info.size.height * scale).roundToInt().coerceAtLeast(1))
            }
        }
    }.getOrNull()
}

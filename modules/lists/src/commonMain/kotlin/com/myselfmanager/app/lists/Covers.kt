package com.myselfmanager.app.lists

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.migration.migrateLegacyFiles
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.web.rememberWebImages

/*
 * Covers. Each one is downloaded the first time it shows and kept in filesDir/list-covers, so a
 * collection looks the same without internet and after the site moves its pictures. In memory they
 * are held at most 600 px on the long side: a grid of posters stays light.
 */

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
    val loader = rememberWebImages("list-covers", maxSide = 600, memorySize = 48, prepare = ::migrateLegacyFiles)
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

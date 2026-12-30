package com.myselfmanager.app.meals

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.meals.resources.Res
import com.myselfmanager.app.meals.resources.ic_meals
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.web.rememberWebImages
import org.jetbrains.compose.resources.painterResource

/*
 * Recipe photos. Each is downloaded the first time it shows and kept in filesDir/meal-photos, so a
 * recipe looks the same without internet and after its site moves its pictures. In memory they are
 * held at most 900 px on the long side.
 */

/**
 * A recipe's photo, cropped to fill [modifier]'s box. Until it loads, or when there is none, a
 * warm tile with the module's knife and fork stands in.
 */
@Composable
fun RecipePhoto(url: String?, modifier: Modifier = Modifier, iconSize: Dp = 32.dp) {
    val loader = rememberWebImages("meal-photos", maxSide = 900, memorySize = 32)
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

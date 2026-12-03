package com.myself.wear.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.rotary.RotaryScrollableBehavior
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Typography
import com.myself.wear.core.R

/** The phone app's colours (lime and lilac on near-black), on the watch's black for the OLED screen. */
val Lime = Color(0xFFD7F25A)
val Lilac = Color(0xFFB9A7F5)
val Ink = Color(0xFF16180F)
val Coral = Color(0xFFFF8B7B)
val TextPrimary = Color(0xFFF7F8F2)
val TextSecondary = Color(0xFFC5C8B8)

private val WatchColors = ColorScheme(
    primary = Lime,
    primaryDim = Color(0xFFB9D24C),
    primaryContainer = Color(0xFF3B4416),
    onPrimary = Ink,
    onPrimaryContainer = Color(0xFFEAF8B0),
    secondary = Lilac,
    secondaryDim = Color(0xFF9D8DDB),
    secondaryContainer = Color(0xFF34305A),
    onSecondary = Ink,
    onSecondaryContainer = Color(0xFFE6DFFF),
    tertiary = Color(0xFF7EE0C6),
    tertiaryDim = Color(0xFF66C2AA),
    tertiaryContainer = Color(0xFF1F4A40),
    onTertiary = Ink,
    onTertiaryContainer = Color(0xFFB8F3E4),
    surfaceContainerLow = Color(0xFF161814),
    surfaceContainer = Color(0xFF22241C),
    surfaceContainerHigh = Color(0xFF2C2E24),
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary,
    outline = Color(0xFF8E927F),
    outlineVariant = Color(0xFF3A3D31),
    background = Color.Black,
    onBackground = TextPrimary,
    error = Coral,
    errorDim = Color(0xFFE0766A),
    errorContainer = Color(0xFF5A2620),
    onError = Ink,
    onErrorContainer = Color(0xFFFFDAD4),
)

private val Jakarta = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

@Composable
fun WatchTheme(content: @Composable () -> Unit) {
    NoHaptics()
    MaterialTheme(
        colorScheme = WatchColors,
        typography = Typography(defaultFontFamily = Jakarta),
        content = content,
    )
}

/**
 * The app never vibrates: this turns haptic feedback off for the window it is composed in (the
 * app's, or a dialog's). Wear Compose would otherwise tick on every step of the bezel.
 */
@Composable
fun NoHaptics() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.isHapticFeedbackEnabled = false
        onDispose {}
    }
}

/** A list's bezel scrolling without the tick on every step. */
@Composable
fun quietBezel(state: ScalingLazyListState): RotaryScrollableBehavior =
    RotaryScrollableDefaults.behavior(state, hapticFeedbackEnabled = false)

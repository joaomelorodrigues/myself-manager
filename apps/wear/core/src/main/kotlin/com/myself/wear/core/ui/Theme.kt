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

/** The phone app's colours (orange and apricot on near-black), on the watch's black for the OLED screen. */
val Orange = Color(0xFFFF7A1A)
val Apricot = Color(0xFFFFB178)
val Ink = Color(0xFF14110F)
val Red = Color(0xFFFF6B7D)
val TextPrimary = Color(0xFFF7F6F4)
val TextSecondary = Color(0xFFBDBAB6)

private val WatchColors = ColorScheme(
    primary = Orange,
    primaryDim = Color(0xFFE0650F),
    primaryContainer = Color(0xFF4A2408),
    onPrimary = Ink,
    onPrimaryContainer = Color(0xFFFFDCC2),
    secondary = Apricot,
    secondaryDim = Color(0xFFE0965F),
    secondaryContainer = Color(0xFF4A3020),
    onSecondary = Ink,
    onSecondaryContainer = Color(0xFFFFE3CF),
    tertiary = Color(0xFF7EE0C6),
    tertiaryDim = Color(0xFF66C2AA),
    tertiaryContainer = Color(0xFF1F4A40),
    onTertiary = Ink,
    onTertiaryContainer = Color(0xFFB8F3E4),
    surfaceContainerLow = Color(0xFF151514),
    surfaceContainer = Color(0xFF1F1E1D),
    surfaceContainerHigh = Color(0xFF2A2927),
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary,
    outline = Color(0xFF8C8984),
    outlineVariant = Color(0xFF3A3836),
    background = Color.Black,
    onBackground = TextPrimary,
    error = Red,
    errorDim = Color(0xFFE05A6B),
    errorContainer = Color(0xFF5A222B),
    onError = Ink,
    onErrorContainer = Color(0xFFFFD3D8),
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

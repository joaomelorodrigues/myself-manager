package com.myselfmanager.wear.core.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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
import com.myselfmanager.wear.core.R

/** The phone app's colours on the watch's black, for the OLED screen; the accent is the phone's pick. */
val Ink = Color(0xFF14110F)
val Red = Color(0xFFFF6B7D)
val TextPrimary = Color(0xFFF7F6F4)
val TextSecondary = Color(0xFFBDBAB6)
private val Card = Color(0xFF1F1E1D)

/**
 * The accents the phone offers (Settings → Colour), with the same [id]s and colours: each one's
 * [main] colour, its lighter [soft] side and a [deep] one for the containers.
 */
enum class WatchPalette(val id: String, val main: Color, val soft: Color, val deep: Color) {
    ORANGE("orange", Color(0xFFFF7A1A), Color(0xFFFFB178), Color(0xFFC2410C)),
    LIME("lime", Color(0xFFD7F25A), Color(0xFFEAF7AE), Color(0xFF5E7A0B)),
    TEAL("teal", Color(0xFF2DD4BF), Color(0xFF99EDE0), Color(0xFF0F766E)),
    BLUE("blue", Color(0xFF5B9BFF), Color(0xFFADCBFF), Color(0xFF1D4ED8)),
    VIOLET("violet", Color(0xFFA78BFA), Color(0xFFD4C7FF), Color(0xFF6D28D9)),
    ;

    companion object {
        /** The palette with [id]; orange for none, or for one this watch app doesn't know. */
        fun of(id: String?): WatchPalette = entries.firstOrNull { it.id == id } ?: ORANGE
    }
}

/**
 * The accent on the watch: what the phone says ([follow]), kept here so the app opens in it with
 * the phone away ([load], before the first frame). Compose reads it as state.
 */
object WatchAccent {
    private const val FILE = "appearance"
    private const val KEY = "accent"

    var palette: WatchPalette by mutableStateOf(WatchPalette.ORANGE)
        private set

    fun load(context: Context) {
        palette = WatchPalette.of(prefs(context).getString(KEY, null))
    }

    /** The phone's pick ([id]), shown at once and kept. */
    fun follow(context: Context, id: String) {
        val next = WatchPalette.of(id)
        if (next == palette) return
        palette = next
        prefs(context).edit().putString(KEY, next.id).apply()
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}

private fun watchColors(accent: WatchPalette) = ColorScheme(
    primary = accent.main,
    primaryDim = lerp(accent.main, Color.Black, 0.12f),
    primaryContainer = lerp(Color.Black, accent.deep, 0.38f),
    onPrimary = Ink,
    onPrimaryContainer = lerp(accent.soft, Color.White, 0.55f),
    secondary = accent.soft,
    secondaryDim = lerp(accent.soft, Color.Black, 0.12f),
    secondaryContainer = lerp(Card, accent.soft, 0.2f),
    onSecondary = Ink,
    onSecondaryContainer = lerp(accent.soft, Color.White, 0.65f),
    tertiary = Color(0xFF7EE0C6),
    tertiaryDim = Color(0xFF66C2AA),
    tertiaryContainer = Color(0xFF1F4A40),
    onTertiary = Ink,
    onTertiaryContainer = Color(0xFFB8F3E4),
    surfaceContainerLow = Color(0xFF151514),
    surfaceContainer = Card,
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
    val accent = WatchAccent.palette
    val colours = remember(accent) { watchColors(accent) }
    MaterialTheme(
        colorScheme = colours,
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

package com.myselfmanager.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.plus_jakarta_sans
import com.myselfmanager.app.settings.AccentChoice
import org.jetbrains.compose.resources.Font

/*
 * A near-black ground with a touch of warmth, flat cards with a fine edge, the accent for what you
 * act on and its lighter side for what goes with it. The accent is the person's pick
 * ([AccentPalette], Settings → Colour), orange until they pick another. The other colours are
 * for data (sleep, heart, food, body, tasks, a list's colour) and stay whatever the accent.
 */
val Background = Color(0xFF0D0D0C)
val SurfaceLow = Color(0xFF151514)
val Surface = Color(0xFF1C1B1A)
val SurfaceHigh = Color(0xFF262524)
val SurfaceTop = Color(0xFF302F2D)
val Ink = Color(0xFF14110F)
val TextPrimary = Color(0xFFF7F6F4)
val TextSecondary = Color(0xFFBDBAB6)
val TextTertiary = Color(0xFF8C8984)
val Hairline = Color.White.copy(alpha = 0.07f)

/**
 * The accents to pick from: each one's [main] colour, a lighter [soft] one beside it and a [deep]
 * one for glows. All are light enough for [Ink] on them and bright enough on [Background], and
 * none is the red of an error. [id] is what is saved.
 */
enum class AccentPalette(val id: String, val label: String, val main: Color, val soft: Color, val deep: Color) {
    ORANGE("orange", "Orange", Color(0xFFFF7A1A), Color(0xFFFFB178), Color(0xFFC2410C)),
    LIME("lime", "Lime", Color(0xFFD7F25A), Color(0xFFEAF7AE), Color(0xFF5E7A0B)),
    TEAL("teal", "Teal", Color(0xFF2DD4BF), Color(0xFF99EDE0), Color(0xFF0F766E)),
    BLUE("blue", "Blue", Color(0xFF5B9BFF), Color(0xFFADCBFF), Color(0xFF1D4ED8)),
    VIOLET("violet", "Violet", Color(0xFFA78BFA), Color(0xFFD4C7FF), Color(0xFF6D28D9)),
    ;

    companion object {
        /** The palette saved as [id]; orange for none, or for one this version doesn't know. */
        fun of(id: String?): AccentPalette = entries.firstOrNull { it.id == id } ?: ORANGE
    }
}

/**
 * The accent on screen. Compose reads it as state, so a new pick recolours the app at once.
 * [com.myselfmanager.app.settings.AccentChoice] loads what was saved as the theme starts, and saves a pick.
 */
object AppAccent {
    var palette: AccentPalette by mutableStateOf(AccentPalette.ORANGE)
}

/** What you act on: buttons, tabs, ticks, links, progress. */
val Accent: Color get() = AppAccent.palette.main

/** The accent's lighter side, for what goes with it. */
val AccentSoft: Color get() = AppAccent.palette.soft

/** Orange and apricot as data colours (steps, a list's colour, a game's): they stay with another accent. */
val Orange = AccentPalette.ORANGE.main
val Apricot = AccentPalette.ORANGE.soft

/** A cool colour beside the warm ones, for data: sleep, a list's colour, a game's. */
val Lavender = Color(0xFFB9A7F5)

val SleepStart = Color(0xFFA99BF0)
val SleepEnd = Lavender
val ActivityStart = Orange
val ActivityEnd = Apricot
val HeartStart = Color(0xFFFF6B7D)
val HeartEnd = Color(0xFFFFA3AE)
val FoodStart = Color(0xFFF6C445)
val FoodEnd = Color(0xFFFFE08A)
val BodyStart = Color(0xFF7EE0C6)
val BodyEnd = Color(0xFFB8F3E4)
val TaskStart = Color(0xFF8CC8FF)

val Muted = TextSecondary

/** The red of an error's box, under [HeartStart]'s text. */
val ErrorSurface = Color(0xFF3A1F24)
val OnErrorSurface = Color(0xFFFFD3D8)

val CardShape = RoundedCornerShape(28.dp)
val ChipShape = RoundedCornerShape(50)
val ButtonShape = RoundedCornerShape(28.dp)

private fun night(accent: AccentPalette) = darkColorScheme(
    primary = accent.main,
    onPrimary = Ink,
    primaryContainer = accent.main,
    onPrimaryContainer = Ink,
    secondary = accent.soft,
    onSecondary = Ink,
    secondaryContainer = accent.main,
    onSecondaryContainer = Ink,
    tertiary = BodyStart,
    onTertiary = Ink,
    background = Background,
    onBackground = TextPrimary,
    surface = SurfaceLow,
    onSurface = TextPrimary,
    surfaceVariant = Surface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = Background,
    surfaceContainerLow = SurfaceLow,
    surfaceContainer = Surface,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = SurfaceTop,
    outline = Color.White.copy(alpha = 0.10f),
    outlineVariant = Hairline,
    error = HeartStart,
    onError = Ink,
    errorContainer = ErrorSurface,
    onErrorContainer = OnErrorSurface,
)

@Composable
private fun jakarta() = FontFamily(
    Font(Res.font.plus_jakarta_sans, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(Res.font.plus_jakarta_sans, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(Res.font.plus_jakarta_sans, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(Res.font.plus_jakarta_sans, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

private fun style(family: FontFamily, size: Int, line: Int, weight: FontWeight) = TextStyle(
    color = Color.Unspecified,
    fontFamily = family,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
)

/** Compose resources load fonts in composition, so the typography is built there too. */
@Composable
private fun appTypography(): Typography {
    val family = jakarta()
    return remember(family) {
        Typography(
            displaySmall = style(family, 40, 44, FontWeight.Bold),
            headlineLarge = style(family, 32, 36, FontWeight.Bold),
            headlineMedium = style(family, 28, 32, FontWeight.Bold),
            headlineSmall = style(family, 24, 28, FontWeight.Bold),
            titleLarge = style(family, 22, 26, FontWeight.Bold),
            titleMedium = style(family, 16, 22, FontWeight.SemiBold),
            titleSmall = style(family, 14, 18, FontWeight.SemiBold),
            bodyLarge = style(family, 16, 22, FontWeight.Normal),
            bodyMedium = style(family, 14, 20, FontWeight.Normal),
            bodySmall = style(family, 12, 16, FontWeight.Normal),
            labelLarge = style(family, 14, 18, FontWeight.SemiBold),
            labelMedium = style(family, 12, 16, FontWeight.Medium),
            labelSmall = style(family, 11, 14, FontWeight.Medium),
        )
    }
}

private val Corners = Shapes(
    extraSmall = ChipShape,
    small = ButtonShape,
    medium = RoundedCornerShape(24.dp),
    large = CardShape,
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun HealthSyncTheme(content: @Composable () -> Unit) {
    // The saved accent, before anything reads it: the first frame is already in it.
    val context = LocalPlatformContext.current
    remember(context) { AccentChoice.load(context) }
    val accent = AppAccent.palette
    val colours = remember(accent) { night(accent) }
    MaterialTheme(colorScheme = colours, typography = appTypography(), shapes = Corners) {
        Box(Modifier.fillMaxSize().background(Background)) {
            CompositionLocalProvider(LocalContentColor provides TextPrimary, content = content)
        }
    }
}

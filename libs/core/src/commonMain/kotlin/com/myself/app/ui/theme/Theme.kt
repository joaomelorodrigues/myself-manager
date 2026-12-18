package com.myself.app.ui.theme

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myself.app.resources.Res
import com.myself.app.resources.plus_jakarta_sans
import org.jetbrains.compose.resources.Font

/*
 * Black and orange: a near-black ground with a touch of warmth, flat cards with a fine edge,
 * orange for what you act on and apricot, its lighter side, for what goes with it. The other
 * colours are for data (sleep, heart, food, body, tasks) and each module's own tint.
 */
val Background = Color(0xFF0D0D0C)
val SurfaceLow = Color(0xFF151514)
val Surface = Color(0xFF1C1B1A)
val SurfaceHigh = Color(0xFF262524)
val SurfaceTop = Color(0xFF302F2D)
val Orange = Color(0xFFFF7A1A)
val Apricot = Color(0xFFFFB178)
val Ink = Color(0xFF14110F)
val Primary = Orange
val TextPrimary = Color(0xFFF7F6F4)
val TextSecondary = Color(0xFFBDBAB6)
val TextTertiary = Color(0xFF8C8984)
val Hairline = Color.White.copy(alpha = 0.07f)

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

val Blue = Primary
val Muted = TextSecondary

/** The red of an error's box, under [HeartStart]'s text. */
val ErrorSurface = Color(0xFF3A1F24)
val OnErrorSurface = Color(0xFFFFD3D8)

val CardShape = RoundedCornerShape(28.dp)
val ChipShape = RoundedCornerShape(50)
val ButtonShape = RoundedCornerShape(28.dp)

private val Night = darkColorScheme(
    primary = Orange,
    onPrimary = Ink,
    primaryContainer = Orange,
    onPrimaryContainer = Ink,
    secondary = Apricot,
    onSecondary = Ink,
    secondaryContainer = Orange,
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
    MaterialTheme(colorScheme = Night, typography = appTypography(), shapes = Corners) {
        Box(Modifier.fillMaxSize().background(Background)) {
            CompositionLocalProvider(LocalContentColor provides TextPrimary, content = content)
        }
    }
}

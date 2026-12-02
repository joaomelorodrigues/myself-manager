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

val Background = Color(0xFF10110E)
val BackgroundLift = Color(0xFF161814)
val SurfaceLow = Color(0xFF1A1C16)
val Surface = Color(0xFF22241C)
val SurfaceHigh = Color(0xFF2C2E24)
val Lime = Color(0xFFD7F25A)
val Lilac = Color(0xFFB9A7F5)
val LilacDeep = Color(0xFFA99BF0)
val Ink = Color(0xFF16180F)
val Primary = Lime
val Violet = Lilac
val TextPrimary = Color(0xFFF7F8F2)
val TextSecondary = Color(0xFFC5C8B8)
val TextTertiary = Color(0xFF8E927F)
val Hairline = Color.White.copy(alpha = 0.06f)
val Highlight = Color.White.copy(alpha = 0.04f)

val SleepStart = LilacDeep
val SleepEnd = Lilac
val ActivityStart = Lime
val ActivityEnd = Color(0xFFE7F79A)
val HeartStart = Color(0xFFFF8B7B)
val HeartEnd = Color(0xFFFFB4A8)
val FoodStart = Color(0xFFF6C445)
val FoodEnd = Color(0xFFFFE08A)
val BodyStart = Color(0xFF7EE0C6)
val BodyEnd = Color(0xFFB8F3E4)
val TaskStart = Color(0xFF8CC8FF)
val TaskEnd = Color(0xFFC2E2FF)

val Navy = Background
val NavyCard = Surface
val Blue = Primary
val Muted = TextSecondary

val CardShape = RoundedCornerShape(28.dp)
val ChipShape = RoundedCornerShape(50)
val ButtonShape = RoundedCornerShape(28.dp)

private val Night = darkColorScheme(
    primary = Lime,
    onPrimary = Ink,
    primaryContainer = Lime,
    onPrimaryContainer = Ink,
    secondary = Lilac,
    onSecondary = Ink,
    secondaryContainer = Lime,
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
    surfaceContainerHighest = Color(0xFF34362C),
    outline = Color.White.copy(alpha = 0.08f),
    outlineVariant = Color.White.copy(alpha = 0.05f),
    error = HeartStart,
    onError = Ink,
    errorContainer = Color(0xFF3A2420),
    onErrorContainer = Color(0xFFFFD2C8),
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

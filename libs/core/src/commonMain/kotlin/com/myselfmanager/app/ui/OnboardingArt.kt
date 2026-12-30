package com.myselfmanager.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_fitness
import com.myselfmanager.app.resources.ic_health
import com.myselfmanager.app.resources.ic_mind
import com.myselfmanager.app.resources.ic_nutri
import com.myselfmanager.app.ui.theme.BodyStart
import com.myselfmanager.app.ui.theme.FoodStart
import com.myselfmanager.app.ui.theme.HeartStart
import com.myselfmanager.app.ui.theme.AccentSoft
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.SurfaceLow
import org.jetbrains.compose.resources.painterResource
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The welcome picture: three soft discs of light (orange, apricot and mint) that breathe
 * and turn slowly in the middle, with the four parts of the app (workout, meals,
 * mind, health) orbiting around them. Drawn, so it stays sharp and needs no image.
 */
@Composable
fun WelcomeArt(modifier: Modifier = Modifier) {
    val pillars = listOf(
        painterResource(Res.drawable.ic_fitness) to Accent,
        painterResource(Res.drawable.ic_nutri) to FoodStart,
        painterResource(Res.drawable.ic_mind) to AccentSoft,
        painterResource(Res.drawable.ic_health) to HeartStart,
    )
    val motion = rememberInfiniteTransition(label = "welcome")
    val orbit by motion.animateFloat(0f, 360f, infiniteRepeatable(tween(60_000, easing = LinearEasing)), label = "orbit")
    val spin by motion.animateFloat(0f, -360f, infiniteRepeatable(tween(36_000, easing = LinearEasing)), label = "spin")
    val breath by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(3_600), RepeatMode.Reverse), label = "breath")
    val twinkle by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(2_400), RepeatMode.Reverse), label = "twinkle")

    Canvas(modifier) {
        val s = min(size.width, size.height)
        val c = Offset(size.width / 2f, size.height / 2f)

        // Glow behind everything.
        drawCircle(Brush.radialGradient(listOf(Accent.copy(alpha = 0.16f), Color.Transparent), center = c, radius = s * 0.5f), s * 0.5f, c)
        drawCircle(
            Brush.radialGradient(listOf(AccentSoft.copy(alpha = 0.12f), Color.Transparent), center = c + Offset(s * 0.12f, s * 0.1f), radius = s * 0.42f),
            s * 0.42f,
            c + Offset(s * 0.12f, s * 0.1f),
        )

        // Orbits.
        val outer = s * 0.43f
        val inner = s * 0.3f
        drawCircle(Color.White.copy(alpha = 0.07f), outer, c, style = Stroke(1.dp.toPx()))
        drawCircle(
            Color.White.copy(alpha = 0.08f),
            inner,
            c,
            style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 7.dp.toPx()))),
        )

        // Small moons on the inner orbit.
        drawCircle(Accent, 3.5.dp.toPx(), c + polar(inner, -spin * 1.6f + 200f))
        drawCircle(AccentSoft, 2.5.dp.toPx(), c + polar(inner, -spin * 1.6f + 20f))

        // Three discs of light; where they overlap the colours add up towards white.
        val r = s * (0.145f + 0.008f * breath)
        val spread = s * (0.07f + 0.012f * breath)
        listOf(Accent, AccentSoft, BodyStart).forEachIndexed { k, colour ->
            val centre = c + polar(spread, spin + k * 120f - 90f)
            drawCircle(
                Brush.radialGradient(
                    listOf(colour.copy(alpha = 0.95f), colour.copy(alpha = 0.55f)),
                    center = centre,
                    radius = r,
                ),
                r,
                centre,
                blendMode = BlendMode.Screen,
            )
        }

        // The four parts of the app, upright on the outer orbit.
        val badge = 24.dp.toPx()
        val icon = 22.dp.toPx()
        pillars.forEachIndexed { k, (painter, tint) ->
            val at = c + polar(outer, orbit + k * 90f - 60f)
            drawCircle(SurfaceLow, badge, at)
            drawCircle(tint.copy(alpha = 0.14f), badge, at)
            drawCircle(tint.copy(alpha = 0.35f), badge, at, style = Stroke(1.dp.toPx()))
            drawIcon(painter, tint, at, icon)
        }

        // A few sparkles.
        sparkle(c + Offset(-s * 0.36f, -s * 0.06f), 5.dp.toPx(), Color.White.copy(alpha = 0.25f + 0.45f * twinkle))
        sparkle(c + Offset(s * 0.28f, -s * 0.33f), 4.dp.toPx(), Accent.copy(alpha = 0.7f - 0.45f * twinkle))
        sparkle(c + Offset(s * 0.2f, s * 0.37f), 3.5.dp.toPx(), AccentSoft.copy(alpha = 0.3f + 0.5f * twinkle))
    }
}

private fun polar(radius: Float, degrees: Float): Offset {
    val a = degrees * PI.toFloat() / 180f
    return Offset(cos(a) * radius, sin(a) * radius)
}

private fun DrawScope.drawIcon(painter: Painter, tint: Color, centre: Offset, side: Float) {
    translate(centre.x - side / 2f, centre.y - side / 2f) {
        with(painter) { draw(Size(side, side), colorFilter = ColorFilter.tint(tint)) }
    }
}

/** Four-pointed star. */
private fun DrawScope.sparkle(at: Offset, radius: Float, colour: Color) {
    val waist = radius * 0.28f
    val path = Path().apply {
        moveTo(at.x, at.y - radius)
        quadraticTo(at.x + waist, at.y - waist, at.x + radius, at.y)
        quadraticTo(at.x + waist, at.y + waist, at.x, at.y + radius)
        quadraticTo(at.x - waist, at.y + waist, at.x - radius, at.y)
        quadraticTo(at.x - waist, at.y - waist, at.x, at.y - radius)
        close()
    }
    drawPath(path, colour)
}

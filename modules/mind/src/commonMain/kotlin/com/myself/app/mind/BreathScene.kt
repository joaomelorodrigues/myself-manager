package com.myself.app.mind

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.myself.app.ui.theme.Lilac
import com.myself.app.ui.theme.LilacDeep
import com.myself.app.ui.theme.Lime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * The breathing scene: a glowing orb that fills and empties with the breath, inside a slow
 * nebula, with a cloud of particles orbiting it in 3D. Everything is drawn with Canvas in
 * common code, so it looks the same on Android and iOS.
 */

/** Seconds breathing in and out: about six breaths a minute. */
const val INHALE_SECONDS = 4f
const val EXHALE_SECONDS = 6f
const val BREATH_CYCLE_SECONDS = INHALE_SECONDS + EXHALE_SECONDS

private fun easeInOutSine(x: Float): Float = (-(cos(PI * x.coerceIn(0f, 1f)) - 1) / 2).toFloat()

/** How full the lungs are at [seconds] into the exercise, 0 (empty) to 1 (full), smooth at both ends. */
fun breathLevel(seconds: Float): Float {
    val t = ((seconds % BREATH_CYCLE_SECONDS) + BREATH_CYCLE_SECONDS) % BREATH_CYCLE_SECONDS
    return if (t < INHALE_SECONDS) easeInOutSine(t / INHALE_SECONDS) else 1f - easeInOutSine((t - INHALE_SECONDS) / EXHALE_SECONDS)
}

/** Breathing in or out at [seconds], and how far into that phase (0–1). */
data class BreathPhase(val inhale: Boolean, val progress: Float)

fun breathPhase(seconds: Float): BreathPhase {
    val t = ((seconds % BREATH_CYCLE_SECONDS) + BREATH_CYCLE_SECONDS) % BREATH_CYCLE_SECONDS
    return if (t < INHALE_SECONDS) BreathPhase(true, t / INHALE_SECONDS) else BreathPhase(false, (t - INHALE_SECONDS) / EXHALE_SECONDS)
}

private class Particle(
    val theta: Float,
    val phi: Float,
    val distance: Float,
    val speed: Float,
    val size: Float,
    val twinkle: Float,
    val warm: Boolean,
)

private val particles: List<Particle> = Random(7).let { random ->
    List(140) {
        Particle(
            theta = random.nextFloat() * 2f * PI.toFloat(),
            // Mostly around the equator so the cloud reads as a ring in perspective.
            phi = (PI / 2 + (random.nextFloat() - 0.5f) * PI * 0.9f).toFloat(),
            distance = 1.35f + random.nextFloat() * 1.35f,
            speed = 0.08f + random.nextFloat() * 0.16f,
            size = 0.6f + random.nextFloat() * 1.4f,
            twinkle = random.nextFloat() * 6.28f,
            warm = random.nextFloat() < 0.18f,
        )
    }
}

/**
 * Continuous clock for the scene, in seconds. Uses the infinite-animation frame clock, so UI
 * tests (which pause infinite animations) are not kept busy by it. A state, so only what reads it
 * follows every frame.
 */
@Composable
fun rememberSceneSeconds(animate: Boolean): FloatState {
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        var start = -1L
        val offset = seconds.floatValue
        while (true) {
            withInfiniteAnimationFrameNanos { now ->
                if (start < 0) start = now
                seconds.floatValue = offset + (now - start) / 1_000_000_000f
            }
        }
    }
    return seconds
}

/**
 * @param seconds scene clock (drifting atmosphere and orbiting particles).
 * @param level breath, 0 (empty) to 1 (full); before the exercise starts, a slow idle swell.
 * @param phaseProgress progress through the current in/out phase for the ring, or null to hide it.
 */
@Composable
fun BreathScene(seconds: Float, level: Float, phaseProgress: Float?, inhale: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val unit = min(size.width, size.height)
        val center = Offset(size.width / 2f, size.height / 2f)
        drawAtmosphere(center, unit, seconds, level)
        val orb = unit * (0.17f + 0.1f * level)
        drawHalos(center, orb, seconds, level)
        drawParticles(center, unit, orb, seconds, level, front = false)
        drawOrb(center, orb, seconds, level)
        drawParticles(center, unit, orb, seconds, level, front = true)
        if (phaseProgress != null) drawPhaseRing(center, orb, phaseProgress, inhale)
    }
}

private val DeepTop = Color(0xFF0B0A1A)
private val DeepBottom = Color(0xFF07070F)
private val Indigo = Color(0xFF5B4BD6)
private val Teal = Color(0xFF2FB9A3)

private fun DrawScope.drawAtmosphere(center: Offset, unit: Float, seconds: Float, level: Float) {
    drawRect(Brush.verticalGradient(listOf(DeepTop, DeepBottom)))
    // Deep glow behind the orb, brighter on a full breath.
    drawCircle(
        Brush.radialGradient(
            listOf(Indigo.copy(alpha = 0.30f + 0.20f * level), Indigo.copy(alpha = 0.06f), Color.Transparent),
            center = center,
            radius = unit * 0.8f,
        ),
        radius = unit * 0.8f,
        center = center,
    )
    // Two slow nebulae drifting on Lissajous paths.
    val a = Offset(
        center.x + cos(seconds * 0.07f) * unit * 0.34f,
        center.y + sin(seconds * 0.05f) * unit * 0.3f,
    )
    val b = Offset(
        center.x + sin(seconds * 0.045f + 1.7f) * unit * 0.38f,
        center.y + cos(seconds * 0.06f + 0.4f) * unit * 0.32f,
    )
    drawCircle(Brush.radialGradient(listOf(Teal.copy(alpha = 0.16f), Color.Transparent), center = a, radius = unit * 0.48f), radius = unit * 0.48f, center = a)
    drawCircle(Brush.radialGradient(listOf(Color(0xFF8E5BD6).copy(alpha = 0.18f), Color.Transparent), center = b, radius = unit * 0.52f), radius = unit * 0.52f, center = b)
    // Vignette.
    drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)), center = center, radius = unit * 0.95f))
}

private fun DrawScope.drawHalos(center: Offset, orb: Float, seconds: Float, level: Float) {
    // Three soft rings that ripple outwards and fade, a little stronger while breathing in.
    for (k in 0 until 3) {
        val wave = ((seconds * 0.18f + k / 3f) % 1f)
        val radius = orb * (1.15f + wave * 1.6f)
        val alpha = (1f - wave) * (1f - wave) * (0.07f + 0.08f * level)
        drawCircle(Lilac.copy(alpha = alpha), radius = radius, center = center, style = Stroke(width = orb * 0.02f))
    }
}

/** A particle's glow, white or lime fading out, at unit size: scaled into place, so a frame makes no new gradients. */
private val GlowWhite = Brush.radialGradient(listOf(Color.White, Color.Transparent), center = Offset.Zero, radius = 1f)
private val GlowLime = Brush.radialGradient(listOf(Lime, Color.Transparent), center = Offset.Zero, radius = 1f)

private fun DrawScope.drawParticles(center: Offset, unit: Float, orb: Float, seconds: Float, level: Float, front: Boolean) {
    val focal = unit * 1.6f
    for (p in particles) {
        // Breathing in gathers the cloud towards the orb; breathing out lets it drift away.
        val distance = orb * (p.distance + 0.9f - 0.75f * level) + unit * 0.02f
        val angle = p.theta + seconds * p.speed
        val x = distance * sin(p.phi) * cos(angle)
        val y = distance * cos(p.phi) * 0.75f + sin(seconds * 0.4f + p.twinkle) * unit * 0.006f
        val z = distance * sin(p.phi) * sin(angle)
        if ((z < 0f) != front) continue
        // Hidden behind the orb.
        val scale = focal / (focal + z)
        val screen = Offset(center.x + x * scale, center.y + y * scale)
        if (!front && (screen - center).getDistance() < orb * 0.96f) continue
        val depth = ((focal - z) / (2 * focal)).coerceIn(0f, 1f)
        val twinkle = 0.55f + 0.45f * sin(seconds * 1.7f + p.twinkle)
        val alpha = (0.18f + 0.62f * depth) * twinkle
        val radius = unit * 0.0045f * p.size * scale * (0.9f + 0.3f * level)
        val glow = radius * 3.5f
        withTransform({
            translate(screen.x, screen.y)
            scale(glow, glow, pivot = Offset.Zero)
        }) {
            drawCircle(if (p.warm) GlowLime else GlowWhite, radius = 1f, center = Offset.Zero, alpha = alpha * 0.55f)
        }
        drawCircle((if (p.warm) Lime else Color.White).copy(alpha = alpha), radius = radius, center = screen)
    }
}

private fun DrawScope.drawOrb(center: Offset, orb: Float, seconds: Float, level: Float) {
    // Outer glow.
    drawCircle(
        Brush.radialGradient(listOf(Lilac.copy(alpha = 0.40f + 0.25f * level), Indigo.copy(alpha = 0.12f), Color.Transparent), center = center, radius = orb * 2.2f),
        radius = orb * 2.2f,
        center = center,
    )
    // Body, lit from the top left so it reads as a sphere.
    val light = Offset(center.x - orb * 0.38f, center.y - orb * 0.42f)
    drawCircle(
        Brush.radialGradient(
            0f to Color.White.copy(alpha = 0.95f),
            0.18f to Color(0xFFE6DEFF),
            0.55f to Lilac,
            0.85f to LilacDeep.copy(red = LilacDeep.red * 0.55f, green = LilacDeep.green * 0.5f, blue = LilacDeep.blue * 0.85f),
            1f to Color(0xFF2A2350),
            center = light,
            radius = orb * 1.55f,
        ),
        radius = orb,
        center = center,
    )
    // Slow inner currents.
    for (k in 0 until 2) {
        val turn = seconds * (0.25f + 0.1f * k) + k * 2.1f
        drawArc(
            color = Color.White.copy(alpha = 0.10f + 0.06f * level),
            startAngle = turn * 57.3f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(center.x - orb * (0.62f - 0.12f * k), center.y - orb * (0.62f - 0.12f * k)),
            size = androidx.compose.ui.geometry.Size(orb * (1.24f - 0.24f * k), orb * (1.24f - 0.24f * k)),
            style = Stroke(width = orb * 0.05f, cap = StrokeCap.Round),
        )
    }
    // Rim light.
    drawCircle(Color.White.copy(alpha = 0.18f), radius = orb, center = center, style = Stroke(width = max(1f, orb * 0.02f)))
}

private fun DrawScope.drawPhaseRing(center: Offset, orb: Float, progress: Float, inhale: Boolean) {
    val radius = orb * 1.42f + 14f
    val stroke = max(3f, orb * 0.045f)
    drawCircle(Color.White.copy(alpha = 0.08f), radius = radius, center = center, style = Stroke(width = stroke))
    drawArc(
        color = if (inhale) Lime else Lilac,
        startAngle = -90f,
        sweepAngle = 360f * progress.coerceIn(0f, 1f),
        useCenter = false,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
        style = Stroke(width = stroke, cap = StrokeCap.Round),
    )
}

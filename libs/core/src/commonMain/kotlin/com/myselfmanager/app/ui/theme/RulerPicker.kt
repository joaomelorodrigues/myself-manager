package com.myselfmanager.app.ui.theme

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** Number of marks on a ruler from [min] to [max] every [step] (both ends included). */
fun rulerCount(min: Float, max: Float, step: Float): Int = ((max - min) / step).roundToInt() + 1

/** The mark closest to [value], clamped to the ruler. */
fun rulerIndex(value: Float, min: Float, max: Float, step: Float): Int =
    ((value - min) / step).roundToInt().coerceIn(0, rulerCount(min, max, step) - 1)

/** The value of mark [index]. Rounded so 30 + 0.5 × 89 is exactly 74.5. */
fun rulerValue(index: Int, min: Float, step: Float): Float =
    ((min + index * step) * 1000f).roundToInt() / 1000f

/** [value] snapped to the nearest mark and kept on the ruler. */
fun rulerSnap(value: Float, min: Float, max: Float, step: Float): Float =
    rulerValue(rulerIndex(value, min, max, step), min, step)

/** True when [value] falls on a multiple of [every] (a 1 kg or 5 kg mark). */
fun rulerOnMultiple(value: Float, every: Float): Boolean {
    val ratio = value / every
    return abs(ratio - ratio.roundToInt()) < 1e-3f
}

// Same as ExponentialDecay's friction, so a fling can be aimed at an exact mark.
private const val DECAY_FRICTION = 4.2f * 0.9f

/**
 * Horizontal ruler that you drag under a fixed orange needle. It flings, then always
 * lands on a mark. Long marks every [majorEvery] carry a label, medium marks every
 * [mediumEvery], short marks every [step].
 *
 * [onValueChange] fires live for each mark that reaches the needle, so the big value
 * above it follows the finger. For accessibility it is one adjustable control named
 * [label]; swiping up or down moves it one [step].
 */
@Composable
fun RulerPicker(
    value: Float,
    onValueChange: (Float) -> Unit,
    min: Float,
    max: Float,
    step: Float,
    label: String,
    valueText: (Float) -> String,
    modifier: Modifier = Modifier,
    majorEvery: Float = 5f,
    mediumEvery: Float = 1f,
    tickSpacing: Dp = 12.dp,
    height: Dp = 112.dp,
    accent: Color = Accent,
    labelText: (Float) -> String = { it.roundToInt().toString() },
) {
    val count = rulerCount(min, max, step)
    val last = (count - 1).toFloat()
    val spacingPx = with(LocalDensity.current) { tickSpacing.toPx() }
    val scope = rememberCoroutineScope()
    val change by rememberUpdatedState(onValueChange)
    var position by remember { mutableFloatStateOf(rulerIndex(value, min, max, step).toFloat()) }
    var reported by remember { mutableIntStateOf(rulerIndex(value, min, max, step)) }
    var dragging by remember { mutableStateOf(false) }
    var motion by remember { mutableStateOf<Job?>(null) }

    fun moveTo(p: Float) {
        position = p.coerceIn(0f, last)
        val index = position.roundToInt()
        if (index != reported) {
            reported = index
            change(rulerValue(index, min, step))
        }
    }

    // A value from outside (accessibility, a reset): glide there without echoing it back.
    LaunchedEffect(value) {
        val target = rulerIndex(value, min, max, step)
        if (!dragging && target != reported) {
            reported = target
            motion?.cancel()
            motion = scope.launch {
                animate(position, target.toFloat(), animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { p, _ -> position = p }
            }
        }
    }

    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelLarge
    val shown = rulerSnap(value, min, max, step)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .semantics {
                contentDescription = label
                stateDescription = valueText(shown)
                progressBarRangeInfo = ProgressBarRangeInfo(shown, min..max, steps = (count - 2).coerceAtLeast(0))
                setProgress { target ->
                    val snapped = rulerSnap(target, min, max, step)
                    if (snapped != shown) change(snapped)
                    true
                }
            }
            .draggable(
                state = rememberDraggableState { delta -> moveTo(position - delta / spacingPx) },
                orientation = Orientation.Horizontal,
                startDragImmediately = true,
                onDragStarted = {
                    motion?.cancel()
                    dragging = true
                },
                onDragStopped = { velocity ->
                    motion = scope.launch {
                        try {
                            // Aim the fling so it comes to rest exactly on a mark.
                            val speed = -velocity / spacingPx
                            val natural = position + speed / DECAY_FRICTION
                            val target = natural.roundToInt().coerceIn(0, count - 1).toFloat()
                            val aimed = (target - position) * DECAY_FRICTION
                            if (abs(aimed) > 2f) {
                                AnimationState(position, aimed).animateDecay(exponentialDecay(frictionMultiplier = 0.9f)) {
                                    moveTo(this.value)
                                    if (this.value <= 0f || this.value >= last) cancelAnimation()
                                }
                            }
                            animate(position, target, animationSpec = spring(stiffness = Spring.StiffnessMedium)) { p, _ -> moveTo(p) }
                        } finally {
                            dragging = false
                        }
                    }
                },
            ),
    ) {
        val centre = size.width / 2f
        val spacing = spacingPx
        val top = 8.dp.toPx()
        val long = 46.dp.toPx()
        val medium = 30.dp.toPx()
        val short = 18.dp.toPx()

        // Soft track behind the marks.
        drawRoundRect(
            Brush.horizontalGradient(
                0f to Color.Transparent,
                0.2f to Surface,
                0.8f to Surface,
                1f to Color.Transparent,
            ),
            topLeft = Offset(0f, 0f),
            size = Size(size.width, long + top * 2),
            cornerRadius = CornerRadius(20.dp.toPx()),
        )

        val from = floor(position - centre / spacing).toInt().coerceAtLeast(0)
        val to = ceil(position + centre / spacing).toInt().coerceAtMost(count - 1)
        for (i in from..to) {
            val x = centre + (i - position) * spacing
            val v = rulerValue(i, min, step)
            val major = rulerOnMultiple(v, majorEvery)
            val mid = !major && rulerOnMultiple(v, mediumEvery)
            val edge = (1f - abs(x - centre) / centre).coerceIn(0f, 1f)
            val fade = (edge * 1.6f).coerceIn(0f, 1f)
            val h = if (major) long else if (mid) medium else short
            val base = if (major) TextPrimary else TextTertiary
            drawLine(
                base.copy(alpha = fade * if (major) 0.9f else if (mid) 0.75f else 0.45f),
                Offset(x, top),
                Offset(x, top + h),
                strokeWidth = if (major) 2.dp.toPx() else 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            if (major) {
                val text = measurer.measure(labelText(v), labelStyle.copy(color = TextSecondary.copy(alpha = fade)))
                drawText(text, topLeft = Offset(x - text.size.width / 2f, top * 2 + long + 6.dp.toPx()))
            }
        }

        // The needle, a little longer than the long marks, with a round head.
        val needleTop = 2.dp.toPx()
        val needleBottom = top + long + 6.dp.toPx()
        drawLine(accent.copy(alpha = 0.25f), Offset(centre, needleTop), Offset(centre, needleBottom), strokeWidth = 9.dp.toPx(), cap = StrokeCap.Round)
        drawLine(accent, Offset(centre, needleTop), Offset(centre, needleBottom), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(accent, 5.dp.toPx(), Offset(centre, needleBottom))
    }
}

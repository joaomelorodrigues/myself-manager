package com.myselfmanager.app.vitals

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.ui.theme.AppCard
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
import com.myselfmanager.app.ui.theme.TextTertiary
import com.myselfmanager.app.ui.theme.rememberReveal
import com.myselfmanager.app.ui.weekdayName
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlin.math.roundToInt

/**
 * [series]' [values] as bars, the last one lit: it is the day the page's number is of. A tap lights
 * another day and says its value under them. The target is named beside the [title], clear of the bars.
 */
@Composable
internal fun BarsCard(
    title: String,
    series: List<VitalsDay>,
    values: List<Float>,
    start: Color,
    end: Color,
    target: Float? = null,
    targetLabel: String? = null,
    valueText: (Float) -> String,
) {
    val reveal = rememberReveal()
    var picked by remember(series) { mutableIntStateOf(series.lastIndex) }
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = TextPrimary, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (targetLabel != null) Text(targetLabel, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
        Canvas(
            Modifier.fillMaxWidth().height(132.dp).pointerInput(series) {
                detectTapGestures { picked = (it.x / size.width * series.size).toInt().coerceIn(0, series.lastIndex) }
            },
        ) {
            val peak = maxOf(values.max(), target ?: 0f, 1f)
            val cell = size.width / values.size
            val bar = cell * if (values.size > 10) 0.7f else 0.84f
            values.forEachIndexed { index, value ->
                val left = index * cell + (cell - bar) / 2
                val h = (size.height * (value / peak) * reveal).coerceAtLeast(4.dp.toPx())
                val radius = CornerRadius(minOf(10.dp.toPx(), bar / 2, h / 2))
                val at = Offset(left, size.height - h)
                when {
                    value <= 0f -> drawRoundRect(Color.White.copy(alpha = if (index == picked) 0.3f else 0.08f), at, Size(bar, h), radius)
                    index == picked -> drawRoundRect(Brush.verticalGradient(listOf(end, start), startY = at.y, endY = size.height), at, Size(bar, h), radius)
                    else -> drawRoundRect(start.copy(alpha = 0.32f), at, Size(bar, h), radius)
                }
            }
            if (target != null) {
                val y = size.height * (1 - target / peak)
                drawLine(TextSecondary, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
            }
        }
        DayLabels(series, picked)
        if (picked != series.lastIndex) {
            val day = series[picked].date
            Text(
                "${shortWeekday(day)} ${day.day}: ${if (values[picked] > 0f) valueText(values[picked]) else "no record"}",
                color = if (values[picked] > 0f) end else TextTertiary,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/** [topic]'s [values] as a line, for what barely moves seen from zero; 0 is a day without one. */
@Composable
internal fun TrendLine(topic: VitalsTopic, values: List<Float>, start: Color, end: Color, modifier: Modifier = Modifier) {
    val reveal = rememberReveal()
    Canvas(modifier) {
        val known = values.filter { it > 0f }
        if (known.size < 2) return@Canvas
        // Never stretched to fill the height: days that are about the same look it.
        val span = maxOf(known.max() - known.min(), (5 * topic.same).toFloat())
        val low = (known.max() + known.min() - span) / 2
        val edge = 5.dp.toPx()
        val cell = size.width / values.size
        val points = values.mapIndexedNotNull { index, value ->
            val t = (value - low) / span
            if (value > 0f) Offset((index + 0.5f) * cell, size.height - edge - (size.height - 2 * edge) * t * reveal) else null
        }
        val line = Path().apply {
            moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        val area = Path().apply {
            addPath(line)
            lineTo(points.last().x, size.height)
            lineTo(points.first().x, size.height)
            close()
        }
        drawPath(area, Brush.verticalGradient(listOf(end.copy(alpha = 0.25f), Color.Transparent)))
        drawPath(line, Brush.horizontalGradient(listOf(start, end)), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        // The dot is the day on screen: none when it has no value.
        if (values.last() > 0f) drawCircle(end, radius = 4.dp.toPx(), center = points.last())
    }
}

/** The days under a chart: every one of a week, the Mondays of a month. */
@Composable
internal fun DayLabels(series: List<VitalsDay>, picked: Int = series.lastIndex) {
    val month = series.size > 10
    Row(Modifier.fillMaxWidth()) {
        series.forEachIndexed { index, day ->
            val shown = !month || day.date.dayOfWeek.isoDayNumber == 1
            if (shown) {
                Text(
                    if (month) "${day.date.day}" else shortWeekday(day.date),
                    modifier = Modifier.weight(1f),
                    color = if (index == picked) TextPrimary else TextTertiary,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Visible,
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** "Mon". */
internal fun shortWeekday(date: LocalDate): String = weekdayName(date).take(3)

internal fun kcalText(value: Float): String = formatKcal(value.roundToInt())

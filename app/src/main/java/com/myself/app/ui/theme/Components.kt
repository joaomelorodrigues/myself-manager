package com.myself.app.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlin.math.roundToInt

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    accent: Color = Primary,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = CardShape
    val body: @Composable () -> Unit = {
        Box {
            Box(
                Modifier
                    .matchParentSize()
                    .background(Brush.verticalGradient(listOf(Highlight, Color.Transparent))),
            )
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
    val styled = modifier.shadow(10.dp, shape, clip = false, ambientColor = Color.Black.copy(0.35f), spotColor = Color.Black.copy(0.45f))
    if (onClick != null) {
        Surface(onClick = onClick, modifier = styled, shape = shape, color = Surface) { body() }
    } else {
        Surface(modifier = styled, shape = shape, color = Surface) { body() }
    }
}

@Composable
fun AccentCard(
    color: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = CardShape
    val onAccent = if (color == Lilac || color == LilacDeep) Ink else Ink
    val body: @Composable () -> Unit = {
        CompositionLocalProvider(LocalContentColor provides onAccent) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier, shape = shape, color = color) { body() }
    } else {
        Surface(modifier = modifier, shape = shape, color = color) { body() }
    }
}

@Composable
fun GlowButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier
            .clip(shape)
            .background(Lime)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val row = this
        CompositionLocalProvider(LocalContentColor provides Ink) { row.content() }
    }
}

/** Round X, top-right of the caller, at least 48dp. Content description stays "Fechar". */
@Composable
fun CloseButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = TextPrimary,
) {
    IconButton(onClick = onClick, modifier = modifier.size(48.dp)) {
        Icon(Icons.Rounded.Close, contentDescription = "Fechar", tint = tint)
    }
}

/** Dialog with the close control in the top-right. Confirm and dismiss stay text buttons. */
@Composable
fun DismissDialog(
    onDismiss: () -> Unit,
    title: String,
    confirm: (@Composable () -> Unit)? = null,
    dismiss: (@Composable () -> Unit)? = null,
    body: @Composable () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = Surface) {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(
                        title,
                        modifier = Modifier.align(Alignment.CenterStart).padding(start = 24.dp, end = 56.dp),
                        color = TextPrimary,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    CloseButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd))
                }
                Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) { body() }
                if (confirm != null || dismiss != null) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        dismiss?.invoke()
                        confirm?.invoke()
                    }
                }
            }
        }
    }
}

@Composable
fun NavBar(
    items: List<Pair<String, Int>>,
    selected: Int,
    onSelect: (Int) -> Unit,
    bottomInset: Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .padding(bottom = bottomInset)
            .shadow(16.dp, RoundedCornerShape(32.dp), clip = false, ambientColor = Color.Black.copy(0.45f), spotColor = Color.Black.copy(0.55f))
            .clip(RoundedCornerShape(32.dp))
            .background(Color(0xFF1A1C16))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, (label, icon) ->
            val on = index == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .clickable { onSelect(index) }
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(if (on) 44.dp else 36.dp)
                        .clip(CircleShape)
                        .background(if (on) Lime else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(icon),
                        contentDescription = label,
                        tint = if (on) Ink else TextTertiary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun AccentChip(text: String, color: Color, modifier: Modifier = Modifier) {
    val onAccent = if (color == Lime || color == Lilac || color == LilacDeep || color == FoodEnd) Ink else TextPrimary
    Text(
        text,
        modifier = modifier
            .clip(ChipShape)
            .background(color)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        color = onAccent,
        style = MaterialTheme.typography.labelMedium,
    )
}

@Composable
fun MetricRing(
    value: String,
    progress: Float,
    label: String,
    caption: String,
    start: Color,
    end: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reveal = rememberReveal()
    AppCard(modifier = modifier, onClick = onClick, accent = start) {
        Box(Modifier.fillMaxWidth().height(84.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                val stroke = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                drawArc(Color.White.copy(alpha = 0.08f), 0f, 360f, false, style = stroke)
                drawArc(
                    color = Lilac.copy(alpha = 0.35f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = stroke,
                )
                drawArc(
                    brush = Brush.sweepGradient(listOf(Lime, Lilac, Lime)),
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f) * reveal,
                    useCenter = false,
                    style = stroke,
                )
            }
            Text(value, color = TextPrimary, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        }
        Text(label, color = TextPrimary, style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Text(caption, color = TextTertiary, style = MaterialTheme.typography.labelSmall, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
}

@Composable
fun GradientBars(
    values: List<Float>,
    labels: List<String>,
    start: Color,
    end: Color,
    modifier: Modifier = Modifier,
    target: Float? = null,
    targetLabel: String? = null,
    valueText: (Float) -> String = { it.roundToInt().toString() },
) {
    val reveal = rememberReveal()
    var selected by remember(values) { mutableIntStateOf(values.indexOfLast { it > 0f }.coerceAtLeast(0)) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().height(132.dp)) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(values) {
                        detectTapGestures { offset ->
                            if (values.isEmpty()) return@detectTapGestures
                            val index = (offset.x / size.width * values.size).toInt().coerceIn(0, values.lastIndex)
                            selected = index
                        }
                    },
            ) {
                if (values.isEmpty()) return@Canvas
                val peak = maxOf(values.max(), target ?: 0f, 1f)
                val gap = 8.dp.toPx()
                val bar = ((size.width - gap * (values.size - 1)) / values.size).coerceAtLeast(3f)
                val plot = size.height - 8.dp.toPx()
                repeat(3) { row ->
                    val y = plot * (row + 1) / 4f
                    drawLine(Color.White.copy(alpha = 0.06f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                }
                values.forEachIndexed { index, value ->
                    val shown = value * reveal
                    if (shown <= 0f) return@forEachIndexed
                    val h = plot * (shown / peak)
                    val left = index * (bar + gap)
                    val alpha = if (index == selected) 1f else 0.4f
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(end.copy(alpha = alpha), start.copy(alpha = alpha))),
                        topLeft = Offset(left, plot - h),
                        size = Size(bar, h),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                    )
                }
                if (target != null && target > 0f) {
                    val y = plot - plot * (target / peak)
                    drawLine(
                        TextSecondary,
                        Offset(0f, y),
                        Offset(size.width, y),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                    )
                }
            }
            if (targetLabel != null) {
                Text(
                    targetLabel,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(ChipShape)
                        .background(SurfaceHigh)
                        .border(1.dp, Hairline, ChipShape)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    color = TextSecondary,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        if (selected in values.indices && values[selected] > 0f) {
            Text(valueText(values[selected]), color = end, style = MaterialTheme.typography.labelLarge)
        }
        if (labels.isNotEmpty()) {
            Row(Modifier.fillMaxWidth()) {
                labels.forEachIndexed { index, label ->
                    Text(
                        label,
                        modifier = Modifier.weight(1f),
                        color = if (index == selected) TextPrimary else TextTertiary,
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun AreaChart(
    values: List<Float>,
    labels: List<String>,
    start: Color,
    end: Color,
    modifier: Modifier = Modifier,
    valueText: (Float) -> String = { "%.1f".format(it).replace('.', ',') },
) {
    val reveal = rememberReveal()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.fillMaxWidth().height(132.dp)) {
            val positive = values.filter { it > 0f }
            if (positive.size < 2) return@Canvas
            val min = positive.min()
            val max = positive.max()
            val span = (max - min).coerceAtLeast(0.1f)
            val pad = span * 0.2f
            val low = min - pad
            val high = max + pad
            fun yOf(value: Float): Float {
                val t = ((value - low) / (high - low)).coerceIn(0f, 1f)
                return size.height - 8.dp.toPx() - (size.height - 16.dp.toPx()) * t * reveal
            }
            val step = size.width / (values.size - 1).coerceAtLeast(1)
            val points = values.mapIndexed { index, value -> Offset(index * step, yOf(value)) }
            val line = smooth(points)
            val area = Path().apply {
                addPath(line)
                lineTo(points.last().x, size.height)
                lineTo(points.first().x, size.height)
                close()
            }
            drawPath(area, Brush.verticalGradient(listOf(end.copy(alpha = 0.35f), Color.Transparent)))
            drawPath(line, Brush.horizontalGradient(listOf(start, end)), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(end, radius = 5.dp.toPx(), center = points.last())
            drawCircle(Color.White, radius = 2.5.dp.toPx(), center = points.last())
        }
        val last = values.lastOrNull { it > 0f }
        if (last != null) Text(valueText(last), color = end, style = MaterialTheme.typography.labelLarge)
        if (labels.isNotEmpty()) {
            Row(Modifier.fillMaxWidth()) {
                labels.forEach { label ->
                    Text(label, modifier = Modifier.weight(1f), color = TextTertiary, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun rememberReveal(): Float {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) { anim.animateTo(1f, tween(480)) }
    return anim.value
}

private fun smooth(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points.first().x, points.first().y)
    for (index in 1 until points.size) {
        val previous = points[index - 1]
        val current = points[index]
        val midX = (previous.x + current.x) / 2f
        path.cubicTo(midX, previous.y, midX, current.y, current.x, current.y)
    }
    return path
}

package com.myselfmanager.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.platform.monthLength
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.number
import kotlin.math.abs
import kotlin.math.roundToInt

/** "Jan" … "Dec", the short month names the date wheels use. */
val MONTHS_SHORT = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/**
 * The date for the three wheels: the day is clamped to the month's length (31 → 28 in
 * February) and the whole date to [earliest]..[latest] (no birth dates in the future).
 */
fun clampDate(year: Int, month: Int, day: Int, earliest: LocalDate, latest: LocalDate): LocalDate {
    val m = month.coerceIn(1, 12)
    val d = day.coerceIn(1, monthLength(year, Month(m)))
    return LocalDate(year, m, d).coerceIn(earliest, latest)
}

/**
 * Vertical wheel: the centred item is the value, the others shrink, tilt and fade
 * towards the edges. It snaps to an item after a fling and reports it with [onSelect]
 * once the wheel stops. A new [selectedIndex] from outside (a clamped day, a typed
 * value, an accessibility action) glides the wheel there without being reported back.
 *
 * For accessibility the wheel is one adjustable control named [label] whose value
 * is [valueText]; swiping up or down moves it one item.
 *
 * @param onTick called whenever the person moves another item past the centre, for a haptic tick.
 * @param onCentreTap called when the centred row is tapped (other rows scroll to the centre).
 * @param item draws one row; `focus()` is 1 for the centred row and falls to 0 one row away.
 */
@Composable
fun WheelPicker(
    count: Int,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    label: String,
    valueText: (Int) -> String,
    modifier: Modifier = Modifier,
    itemHeight: Dp = 52.dp,
    visibleItems: Int = 5,
    indicator: Boolean = true,
    onTick: () -> Unit = {},
    onCentreTap: (() -> Unit)? = null,
    item: @Composable (index: Int, focus: () -> Float) -> Unit,
) {
    val last = (count - 1).coerceAtLeast(0)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex.coerceIn(0, last))
    val fling = rememberSnapFlingBehavior(lazyListState = state, snapPosition = SnapPosition.Center)
    val scope = rememberCoroutineScope()
    val centre by remember(state) { derivedStateOf { state.centredIndex() } }
    val select by rememberUpdatedState(onSelect)
    val tick by rememberUpdatedState(onTick)
    val selected by rememberUpdatedState(selectedIndex)
    // Who moved the wheel last: true once the person drags it or taps a row (a drag and
    // its fling may stop more than once), false while it glides to a value from outside.
    // Stops of such a glide are not reported, so a glide cut short by the next typed or
    // clamped value is never echoed back half-way.
    var moved by remember { mutableStateOf(false) }

    LaunchedEffect(state) {
        state.interactionSource.interactions.collect { if (it is DragInteraction.Start) moved = true }
    }
    // Report the value once the wheel comes to rest, not on every row it passes.
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.filter { !it }.collect {
            val now = state.centredIndex()
            if (moved && now in 0..last && now != selected) select(now)
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { centre }.drop(1).collect { if (state.isScrollInProgress && moved) tick() }
    }
    // A value set from outside: move the wheel to it. It waits while the person is
    // still moving the wheel, but takes over an earlier glide that has not ended.
    LaunchedEffect(selectedIndex, count) {
        if (count > 0 && !(moved && state.isScrollInProgress) && selectedIndex in 0..last && state.centredIndex() != selectedIndex) {
            moved = false
            state.animateScrollToItem(selectedIndex)
        }
    }

    val pad = itemHeight * (visibleItems / 2)
    Box(
        modifier
            .height(itemHeight * visibleItems)
            .clearAndSetSemantics {
                contentDescription = label
                if (count > 0) {
                    val shown = selectedIndex.coerceIn(0, last)
                    stateDescription = valueText(shown)
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = shown.toFloat(),
                        range = 0f..last.toFloat().coerceAtLeast(1f),
                        steps = (count - 2).coerceAtLeast(0),
                    )
                    setProgress { target ->
                        val index = target.roundToInt().coerceIn(0, last)
                        if (index != selectedIndex) select(index)
                        true
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (indicator) WheelIndicator(itemHeight, Modifier.fillMaxWidth(0.72f).fillMaxSize())
        LazyColumn(
            state = state,
            flingBehavior = fling,
            contentPadding = PaddingValues(vertical = pad),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(count) { index ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .clickable(interactionSource = null, indication = null) {
                            if (index == state.centredIndex()) {
                                onCentreTap?.invoke()
                            } else {
                                moved = true
                                scope.launch { state.animateScrollToItem(index) }
                            }
                        }
                        .graphicsLayer {
                            val d = state.distanceFromCentre(index)
                            val a = abs(d)
                            alpha = (1f - a * 0.36f).coerceIn(0.06f, 1f)
                            val s = (1f - a * 0.15f).coerceIn(0.6f, 1f)
                            scaleX = s
                            scaleY = s
                            rotationX = (d * 16f).coerceIn(-70f, 70f)
                            cameraDistance = 14f * density
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    item(index) { (1f - abs(state.distanceFromCentre(index))).coerceIn(0f, 1f) }
                }
            }
        }
    }
}

/** Convenience wheel of text rows; [suffix] (e.g. "cm") shows only next to the centred row. */
@Composable
fun WheelPicker(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    suffix: String? = null,
    itemHeight: Dp = 56.dp,
    visibleItems: Int = 5,
    indicator: Boolean = true,
    textStyle: TextStyle = MaterialTheme.typography.headlineLarge,
    onTick: () -> Unit = {},
    onCentreTap: (() -> Unit)? = null,
) {
    WheelPicker(
        count = items.size,
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        label = label,
        valueText = { if (suffix == null) items[it] else "${items[it]} $suffix" },
        modifier = modifier,
        itemHeight = itemHeight,
        visibleItems = visibleItems,
        indicator = indicator,
        onTick = onTick,
        onCentreTap = onCentreTap,
    ) { index, focus ->
        WheelText(items[index], focus, textStyle, suffix)
    }
}

/** One wheel row: white text whose optional unit fades in as the row reaches the centre. */
@Composable
fun WheelText(text: String, focus: () -> Float, style: TextStyle, suffix: String? = null) {
    Row {
        Text(text, style = style, color = TextPrimary, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.alignByBaseline())
        if (suffix != null) {
            Text(
                " $suffix",
                style = MaterialTheme.typography.titleMedium,
                color = Accent,
                maxLines = 1,
                modifier = Modifier
                    .alignByBaseline()
                    .graphicsLayer { alpha = ((focus() - 0.5f) * 2f).coerceIn(0f, 1f) },
            )
        }
    }
}

/** Two thin orange lines around the centre row, fading out at both ends. */
@Composable
fun WheelIndicator(itemHeight: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val half = itemHeight.toPx() / 2f
        val brush = Brush.horizontalGradient(
            0f to Color.Transparent,
            0.18f to Accent.copy(alpha = 0.85f),
            0.82f to Accent.copy(alpha = 0.85f),
            1f to Color.Transparent,
        )
        val stroke = 1.5.dp.toPx()
        listOf(size.height / 2f - half, size.height / 2f + half).forEach { y ->
            drawLine(brush, Offset(0f, y), Offset(size.width, y), strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}

/**
 * Three wheels (day, month, year) for a date between [earliest] and [latest]. The day
 * wheel has as many days as the month; a day or date out of range is pulled back.
 */
@Composable
fun DateWheelPicker(
    date: LocalDate,
    onDateChange: (LocalDate) -> Unit,
    earliest: LocalDate,
    latest: LocalDate,
    modifier: Modifier = Modifier,
    itemHeight: Dp = 52.dp,
    onTick: () -> Unit = {},
) {
    val years = remember(earliest, latest) { (earliest.year..latest.year).toList() }
    val days = monthLength(date.year, date.month)
    val style = MaterialTheme.typography.headlineMedium
    Box(modifier.height(itemHeight * 5), contentAlignment = Alignment.Center) {
        WheelIndicator(itemHeight, Modifier.fillMaxSize())
        Row(Modifier.fillMaxSize()) {
            WheelPicker(
                count = days,
                selectedIndex = date.day - 1,
                onSelect = { onDateChange(clampDate(date.year, date.month.number, it + 1, earliest, latest)) },
                label = "Day",
                valueText = { "${it + 1}" },
                modifier = Modifier.weight(0.9f),
                itemHeight = itemHeight,
                indicator = false,
                onTick = onTick,
            ) { index, focus -> WheelText("${index + 1}", focus, style) }
            WheelPicker(
                count = 12,
                selectedIndex = date.month.number - 1,
                onSelect = { onDateChange(clampDate(date.year, it + 1, date.day, earliest, latest)) },
                label = "Month",
                valueText = { MONTHS_SHORT[it] },
                modifier = Modifier.weight(1.1f),
                itemHeight = itemHeight,
                indicator = false,
                onTick = onTick,
            ) { index, focus -> WheelText(MONTHS_SHORT[index], focus, style) }
            WheelPicker(
                count = years.size,
                selectedIndex = years.indexOf(date.year).coerceAtLeast(0),
                onSelect = { onDateChange(clampDate(years[it], date.month.number, date.day, earliest, latest)) },
                label = "Year",
                valueText = { "${years[it]}" },
                modifier = Modifier.weight(1.2f),
                itemHeight = itemHeight,
                indicator = false,
                onTick = onTick,
            ) { index, focus -> WheelText("${years[index]}", focus, style) }
        }
    }
}

/** Signed distance, in rows, from the row at [index] to the centre of the wheel. */
private fun LazyListState.distanceFromCentre(index: Int): Float {
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return 3f
    val centre = (info.viewportStartOffset + info.viewportEndOffset) / 2f
    return (item.offset + item.size / 2f - centre) / item.size.coerceAtLeast(1)
}

/** The row closest to the centre of the wheel. */
private fun LazyListState.centredIndex(): Int {
    val info = layoutInfo
    val centre = (info.viewportStartOffset + info.viewportEndOffset) / 2f
    return info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2f - centre) }?.index ?: firstVisibleItemIndex
}

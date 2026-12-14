package com.myself.app.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private val LiftedShape = RoundedCornerShape(16.dp)

/**
 * A column put in order with a finger, as in most apps: hold a row, or press its [handle][row]
 * at once, and it lifts; drag it up or down and the others make room; let go and it drops into
 * the gap. [onMove] then says where it came from and where it went. Each row also offers
 * "Move … up" and "Move … down" ([label] names it) to TalkBack and VoiceOver.
 *
 * [row] draws one item: whether it is [lifted][row], and the modifier for its handle.
 */
@Composable
fun <T> ReorderableColumn(
    items: List<T>,
    key: (T) -> Any,
    label: (T) -> String,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    row: @Composable (item: T, lifted: Boolean, handle: Modifier) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    // The order as dropped, shown until [items] comes back in it.
    var dropped by remember { mutableStateOf<List<T>?>(null) }
    LaunchedEffect(items) { dropped = null }
    val shown = dropped ?: items
    val heights = remember { mutableStateMapOf<Any, Int>() }
    var lifted by remember { mutableStateOf<Any?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf(false) }
    // Where a dropped row is going, while it settles there.
    var settleTo by remember { mutableIntStateOf(-1) }
    val current by rememberUpdatedState(shown)
    val move by rememberUpdatedState(onMove)

    fun heightsOf(list: List<T>) = list.map { heights[key(it)] ?: 0 }

    fun start(k: Any) {
        if (lifted != null || settling) return
        lifted = k
        offset = 0f
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun drag(by: Float) {
        val k = lifted ?: return
        if (settling) return
        val list = current
        val from = list.indexOfFirst { key(it) == k }
        if (from < 0) return
        val sizes = heightsOf(list)
        val before = targetIndex(sizes, from, offset)
        // Not past the first row's top or the last row's bottom.
        val top = -sizes.take(from).sum().toFloat()
        val bottom = sizes.drop(from + 1).sum().toFloat()
        offset = (offset + by).coerceIn(top, bottom)
        if (targetIndex(sizes, from, offset) != before) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    fun drop() {
        val k = lifted ?: return
        if (settling) return
        val list = current
        val from = list.indexOfFirst { key(it) == k }
        if (from < 0) {
            lifted = null
            offset = 0f
            return
        }
        val sizes = heightsOf(list)
        val to = targetIndex(sizes, from, offset)
        settleTo = to
        settling = true
        scope.launch {
            animate(offset, slotOffset(sizes, from, to), animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { value, _ ->
                offset = value
            }
            if (to != from) {
                dropped = list.toMutableList().apply { add(to, removeAt(from)) }
                move(from, to)
                haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
            }
            lifted = null
            offset = 0f
            settling = false
        }
    }

    fun step(k: Any, by: Int) {
        val list = current
        val from = list.indexOfFirst { key(it) == k }
        val to = from + by
        if (from < 0 || to !in list.indices || lifted != null) return
        dropped = list.toMutableList().apply { add(to, removeAt(from)) }
        move(from, to)
    }

    val from = lifted?.let { k -> shown.indexOfFirst { key(it) == k } } ?: -1
    val sizes = heightsOf(shown)
    val target = when {
        from < 0 -> -1
        settling -> settleTo
        else -> targetIndex(sizes, from, offset)
    }
    Column(modifier) {
        shown.forEachIndexed { index, item ->
            val k = key(item)
            key(k) {
                val isLifted = k == lifted
                val shift by animateFloatAsState(
                    targetValue = if (from >= 0 && !isLifted) shiftOf(index, from, target, sizes[from]) else 0f,
                    // Back to 0 at once on the drop: the row is in its new place by then.
                    animationSpec = if (from >= 0) spring(stiffness = Spring.StiffnessMediumLow) else snap(),
                    label = "shift",
                )
                val lift by animateFloatAsState(if (isLifted) 1f else 0f, label = "lift")
                val handle = Modifier.pointerInput(k) {
                    detectDragGestures(
                        onDragStart = { start(k) },
                        onDrag = { change, amount ->
                            change.consume()
                            drag(amount.y)
                        },
                        onDragEnd = { drop() },
                        onDragCancel = { drop() },
                    )
                }
                Box(
                    Modifier
                        .onSizeChanged { heights[k] = it.height }
                        .zIndex(if (isLifted) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (isLifted) offset else shift
                            val scale = 1f + 0.03f * lift
                            scaleX = scale
                            scaleY = scale
                            shadowElevation = 12.dp.toPx() * lift
                            shape = LiftedShape
                        }
                        .background(SurfaceHigh.copy(alpha = lift), LiftedShape)
                        .pointerInput(k) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { start(k) },
                                onDrag = { change, amount ->
                                    change.consume()
                                    drag(amount.y)
                                },
                                onDragEnd = { drop() },
                                onDragCancel = { drop() },
                            )
                        }
                        .semantics {
                            val name = label(item)
                            customActions = listOfNotNull(
                                CustomAccessibilityAction("Move $name up") { step(k, -1); true }.takeIf { index > 0 },
                                CustomAccessibilityAction("Move $name down") { step(k, 1); true }.takeIf { index < shown.lastIndex },
                            )
                        },
                ) {
                    row(item, isLifted, handle)
                }
            }
        }
    }
}

/**
 * Where the row at [from], moved [offset] px, would drop among rows of [heights]: once its edge
 * passes another row's middle (its bottom going down, its top going up), it takes that row's place.
 */
internal fun targetIndex(heights: List<Int>, from: Int, offset: Float): Int {
    val tops = heights.runningFold(0) { top, height -> top + height }
    val top = tops[from] + offset
    val bottom = top + heights[from]
    var to = from
    if (offset > 0) {
        while (to < heights.lastIndex && bottom > tops[to + 1] + heights[to + 1] / 2f) to++
    } else {
        while (to > 0 && top < tops[to - 1] + heights[to - 1] / 2f) to--
    }
    return to
}

/** How far the row at [from] travels to sit at [to]. */
internal fun slotOffset(heights: List<Int>, from: Int, to: Int): Float = when {
    to > from -> heights.subList(from + 1, to + 1).sum().toFloat()
    to < from -> -heights.subList(to, from).sum().toFloat()
    else -> 0f
}

/** How far the row at [index] steps aside while the row at [from], [height] tall, hovers over [to]. */
internal fun shiftOf(index: Int, from: Int, to: Int, height: Int): Float = when {
    index in (from + 1)..to -> -height.toFloat()
    index in to until from -> height.toFloat()
    else -> 0f
}

package com.myselfmanager.app.network

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.ui.theme.FoodEnd
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.AppAccent
import com.myselfmanager.app.ui.theme.Background
import com.myselfmanager.app.ui.theme.Orange
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.AccentSoft
import com.myselfmanager.app.ui.theme.Lavender
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class MapNode(
    val id: String?,
    val title: String,
    val caption: String,
    val kind: String,
    val x: Float,
    val y: Float,
    val color: Color,
)

/** [MapNode.kind]: you, in the middle, and the people around you. */
const val NODE_ME = "me"
const val NODE_PERSON = "person"

data class MapLink(val from: Int, val to: Int, val strong: Boolean)

data class NetworkLayout(val nodes: List<MapNode>, val links: List<MapLink>)

private val clusterColors = listOf(Lavender, FoodEnd, Color(0xFF22C55E), Color(0xFF06B6D4), Orange)

fun groupKey(person: Person): String = when {
    person.met.isNotBlank() -> person.met.trim()
    person.tags.isNotEmpty() -> person.tags.first()
    person.role.isNotBlank() -> person.role.trim()
    else -> "Other"
}

fun layoutNetwork(people: List<Person>): NetworkLayout {
    val nodes = mutableListOf(MapNode(null, "Me", "", NODE_ME, 0f, 0f, Accent))
    val links = mutableListOf<MapLink>()
    // Each person's node, with the person and their group, for the links across groups.
    val placed = mutableListOf<Triple<Int, Person, String>>()
    val groups = people.groupBy(::groupKey).entries.sortedBy { it.key.lowercase() }
    groups.forEachIndexed { groupIndex, (key, members) ->
        val color = clusterColors[groupIndex % clusterColors.size]
        val angle = if (groups.size == 1) -PI / 2 else (groupIndex.toDouble() / groups.size) * PI * 2 - PI / 2
        val sorted = members.sortedBy { it.name.lowercase() }
        val sector = if (groups.size <= 1) PI else (PI * 2 / groups.size) * 0.72
        val step = if (sorted.size <= 1) 0.0 else min(0.85, sector / (sorted.size - 1))
        val start = angle - step * (sorted.size - 1) / 2.0
        val firstPerson = nodes.size
        sorted.forEachIndexed { index, person ->
            val at = start + step * index
            nodes += MapNode(
                person.id,
                person.name,
                key,
                NODE_PERSON,
                (cos(at) * 0.78f).toFloat(),
                (sin(at) * 0.78f).toFloat(),
                color,
            )
            placed += Triple(nodes.lastIndex, person, key)
            links += MapLink(0, nodes.lastIndex, true)
        }
        for (index in firstPerson until nodes.lastIndex) links += MapLink(index, index + 1, true)
    }
    for (left in placed.indices) {
        for (right in left + 1 until placed.size) {
            val (from, a, groupA) = placed[left]
            val (to, b, groupB) = placed[right]
            val sharedTag = a.tags.intersect(b.tags.toSet()).isNotEmpty()
            val sameRole = a.role.isNotBlank() && a.role.equals(b.role, ignoreCase = true)
            if (groupA != groupB && (sharedTag || sameRole)) {
                links += MapLink(from, to, false)
            }
        }
    }
    return NetworkLayout(nodes, links)
}

@Composable
fun NetworkMap(people: List<Person>, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    // The accent too: "Me" is drawn in it.
    val layout = remember(people, AppAccent.palette) { layoutNetwork(people) }
    var scale by remember(people) { mutableFloatStateOf(1f) }
    var pan by remember(people) { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    Box(
        modifier
            .fillMaxSize()
            .testTag("network-map")
            .pointerInput(layout) {
                val slop = with(density) { 18.dp.toPx() }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var moved = false
                    var pinched = false
                    var traveled = 0f
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size >= 2) {
                            pinched = true
                            val now = (pressed[0].position - pressed[1].position).getDistance()
                            val before = (pressed[0].previousPosition - pressed[1].previousPosition).getDistance()
                            if (before > 1f) scale = (scale * now / before).coerceIn(0.6f, 3f)
                            pan += ((pressed[0].position + pressed[1].position) - (pressed[0].previousPosition + pressed[1].previousPosition)) / 2f
                            pressed.forEach { it.consume() }
                        } else if (pressed.size == 1) {
                            val delta = pressed[0].positionChange()
                            traveled += delta.getDistance()
                            if (traveled > slop) moved = true
                            if (moved || pinched) {
                                pan += delta
                                pressed[0].consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    if (!moved && !pinched) {
                        val size = this.size
                        val unit = min(size.width, size.height) * 0.42f * scale
                        val origin = Offset(size.width / 2f + pan.x, size.height / 2f + pan.y)
                        val hit = layout.nodes
                            .mapIndexedNotNull { index, node ->
                                if (node.kind != NODE_PERSON || node.id == null) return@mapIndexedNotNull null
                                val at = origin + Offset(node.x * unit, node.y * unit)
                                index to (at - down.position).getDistance()
                            }
                            .filter { it.second < with(density) { 36.dp.toPx() } }
                            .minByOrNull { it.second }
                        hit?.let { layout.nodes[it.first].id?.let(onOpen) }
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val unit = min(size.width, size.height) * 0.42f * scale
            val origin = Offset(size.width / 2f + pan.x, size.height / 2f + pan.y)
            fun at(node: MapNode) = origin + Offset(node.x * unit, node.y * unit)
            layout.links.forEach { link ->
                drawLine(
                    color = if (link.strong) Color.White.copy(alpha = 0.28f) else AccentSoft.copy(alpha = 0.45f),
                    start = at(layout.nodes[link.from]),
                    end = at(layout.nodes[link.to]),
                    strokeWidth = if (link.strong) 2.dp.toPx() else 1.dp.toPx(),
                )
            }
            layout.nodes.forEach { node ->
                val center = at(node)
                val radius = if (node.kind == NODE_ME) 28.dp.toPx() else 16.dp.toPx()
                drawCircle(node.color, radius, center)
                if (node.kind == NODE_ME) {
                    drawLabel(label(measurer, "Me", Color.White, 13.dp, behind = Color.Unspecified), center.x, center.y + 5.dp.toPx(), LabelAlign.CENTER)
                } else {
                    val name = label(measurer, node.title, TextPrimary, 13.dp)
                    val caption = label(measurer, node.caption, node.color, 11.dp)
                    val gap = radius + 8.dp.toPx()
                    val align = labelAlign(node.x, center.x, gap, maxOf(name.size.width, caption.size.width).toFloat(), size.width)
                    val above = align == LabelAlign.CENTER && node.y < 0f
                    val x = when (align) {
                        LabelAlign.LEFT -> center.x + gap
                        LabelAlign.CENTER -> center.x
                        LabelAlign.RIGHT -> center.x - gap
                    }
                    val y = when {
                        align != LabelAlign.CENTER -> center.y + 4.dp.toPx()
                        above -> center.y - gap - 4.dp.toPx()
                        else -> center.y + gap + 14.dp.toPx()
                    }
                    drawLabel(name, x, y, align)
                    drawLabel(caption, x, if (above) y - 14.dp.toPx() else y + 14.dp.toPx(), align)
                }
            }
        }
    }
}

internal enum class LabelAlign { LEFT, CENTER, RIGHT }

/**
 * Where a person's label goes: outside the circle ([nodeX] is the side they sit on), or over or
 * under it when there it would leave the [canvas]. Someone moved off the canvas keeps the side.
 */
internal fun labelAlign(nodeX: Float, centerX: Float, gap: Float, width: Float, canvas: Float): LabelAlign {
    val away = centerX !in 0f..canvas
    return when {
        nodeX > 0.18f && (away || centerX + gap + width <= canvas) -> LabelAlign.LEFT
        nodeX < -0.18f && (away || centerX - gap - width >= 0f) -> LabelAlign.RIGHT
        else -> LabelAlign.CENTER
    }
}

/** The left edge of a label centred on [centerX], moved inside the [canvas] while its person is there. */
internal fun centredLeft(centerX: Float, width: Float, canvas: Float): Float {
    val left = centerX - width / 2f
    return if (centerX in 0f..canvas) left.coerceIn(0f, (canvas - width).coerceAtLeast(0f)) else left
}

/** One short line, with the page's colour [behind] it so a link never runs through the text. [size] is in dp so the labels keep their size whatever the system font scale. */
private fun DrawScope.label(measurer: TextMeasurer, text: String, color: Color, size: Dp, behind: Color = Background): TextLayoutResult = measurer.measure(
    if (text.length > 18) text.take(17) + "…" else text,
    style = TextStyle(color = color, fontSize = size.toSp(), background = behind),
    softWrap = false,
    maxLines = 1,
)

/**
 * A line of text placed like `android.graphics.Paint.drawText`: [y] is the baseline and
 * [x] is the left edge, centre or right edge depending on [align].
 */
private fun DrawScope.drawLabel(text: TextLayoutResult, x: Float, y: Float, align: LabelAlign) {
    val width = text.size.width.toFloat()
    val left = when (align) {
        LabelAlign.LEFT -> x
        LabelAlign.CENTER -> centredLeft(x, width, size.width)
        LabelAlign.RIGHT -> x - width
    }
    drawText(text, topLeft = Offset(left, y - text.firstBaseline))
}

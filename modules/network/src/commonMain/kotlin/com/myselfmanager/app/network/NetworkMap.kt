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
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.ui.theme.FoodEnd
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.AppAccent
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
                    drawLabel(measurer, "Me", center.x, center.y + 5.dp.toPx(), LabelAlign.CENTER, Color.White, 13.dp)
                } else {
                    val label = if (node.title.length > 18) node.title.take(17) + "…" else node.title
                    val gap = radius + 8.dp.toPx()
                    val align: LabelAlign
                    val nameX: Float
                    val nameY: Float
                    when {
                        node.x > 0.18f -> {
                            align = LabelAlign.LEFT
                            nameX = center.x + gap
                            nameY = center.y + 4.dp.toPx()
                        }
                        node.x < -0.18f -> {
                            align = LabelAlign.RIGHT
                            nameX = center.x - gap
                            nameY = center.y + 4.dp.toPx()
                        }
                        node.y < 0f -> {
                            align = LabelAlign.CENTER
                            nameX = center.x
                            nameY = center.y - gap - 4.dp.toPx()
                        }
                        else -> {
                            align = LabelAlign.CENTER
                            nameX = center.x
                            nameY = center.y + gap + 14.dp.toPx()
                        }
                    }
                    drawLabel(measurer, label, nameX, nameY, align, TextPrimary, 13.dp)
                    if (node.caption.isNotBlank()) {
                        val captionY = if (node.y < 0f && node.x in -0.18f..0.18f) nameY - 14.dp.toPx() else nameY + 14.dp.toPx()
                        drawLabel(measurer, node.caption, nameX, captionY, align, node.color, 11.dp)
                    }
                }
            }
        }
    }
}

private enum class LabelAlign { LEFT, CENTER, RIGHT }

/**
 * One line of text placed like `android.graphics.Paint.drawText`: [y] is the baseline and
 * [x] is the left edge, centre or right edge depending on [align]. [size] is in dp so the
 * labels keep their size whatever the system font scale.
 */
private fun DrawScope.drawLabel(
    measurer: TextMeasurer,
    text: String,
    x: Float,
    y: Float,
    align: LabelAlign,
    color: Color,
    size: Dp,
) {
    val layout = measurer.measure(
        text,
        style = TextStyle(color = color, fontSize = size.toSp()),
        softWrap = false,
        maxLines = 1,
    )
    val left = when (align) {
        LabelAlign.LEFT -> x
        LabelAlign.CENTER -> x - layout.size.width / 2f
        LabelAlign.RIGHT -> x - layout.size.width
    }
    drawText(layout, topLeft = Offset(left, y - layout.firstBaseline))
}

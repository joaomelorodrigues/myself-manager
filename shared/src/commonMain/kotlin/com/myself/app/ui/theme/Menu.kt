package com.myself.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * The menu behind a "⋯" button. Material's default menu takes `surfaceContainer`, which here is
 * the colour of the cards it opens over, and the `extraSmall` shape, which here is a pill that
 * clips the first and last items: this one is a step lighter than the cards, with 20dp corners,
 * a hairline edge (shadows barely show on the dark background) and room for an icon per item.
 * It opens just under its button, its right edge a little inside the button's, clear of the card edge.
 */
@Composable
fun AppMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset((-8).dp, 4.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.widthIn(min = 224.dp, max = 296.dp),
        offset = offset,
        shape = MenuShape,
        containerColor = MenuColor,
        tonalElevation = 0.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, MenuEdge),
        content = content,
    )
}

/**
 * One line of an [AppMenu]: an icon, the action and, under it, an optional [detail] (why it is
 * off, or where it goes). [destructive] items are coral, like "Apagar" in the dialogs; a disabled
 * item keeps its detail readable, so the reason shows.
 */
@Composable
fun AppMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: DrawableResource? = null,
    detail: String? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val color = when {
        !enabled -> TextTertiary
        destructive -> HeartStart
        else -> TextPrimary
    }
    DropdownMenuItem(
        text = {
            Column(Modifier.padding(vertical = 2.dp)) {
                Text(text, color = color, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail != null) {
                    Text(
                        detail,
                        color = if (enabled) TextSecondary else TextTertiary,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        leadingIcon = icon?.let { resource ->
            { Icon(painterResource(resource), contentDescription = null, tint = color, modifier = Modifier.size(20.dp)) }
        },
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 16.dp),
    )
}

/** A hairline between groups of an [AppMenu], e.g. before a destructive item. */
@Composable
fun AppMenuDivider() {
    HorizontalDivider(Modifier.padding(vertical = 4.dp), thickness = 1.dp, color = MenuEdge)
}

private val MenuShape = RoundedCornerShape(20.dp)

/** One step above [SurfaceHigh]: clear of the cards (`Surface`) and of the chips on them. */
private val MenuColor = Color(0xFF34362C)

private val MenuEdge = Color.White.copy(alpha = 0.10f)

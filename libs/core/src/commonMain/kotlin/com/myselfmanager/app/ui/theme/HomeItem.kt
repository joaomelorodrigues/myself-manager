package com.myselfmanager.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_check
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/*
 * The cards of the home screen. Every module draws its card with these, so Home reads as one list.
 */

val HOME_ITEM_LEADING = 56.dp

/** Icon on a tinted rounded square, the same size and shape as a photo. */
@Composable
fun HomeIcon(icon: DrawableResource, tint: Color) {
    Box(Modifier.fillMaxSize().background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
    }
}

/**
 * The one kind of row the home list uses: a picture or icon on the left, a small label,
 * a title and one line of detail, and a chip, button or chevron on the right. A module's
 * [problem] with the server (from [com.myselfmanager.app.modules.moduleProblem]) shows under it, in red.
 */
@Composable
fun HomeItem(
    label: String,
    title: String,
    detail: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
    problem: String? = null,
) {
    AppCard(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = HOME_ITEM_LEADING),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(HOME_ITEM_LEADING).clip(RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) { leading() }
            Column(Modifier.weight(1f)) {
                Text(label, color = Muted, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                Text(title, color = TextPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail != null) {
                    Text(detail, color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (problem != null) {
                    Text(
                        problem,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("home-module-problem"),
                    )
                }
            }
            if (trailing != null) {
                trailing()
            } else {
                Text("›", color = TextTertiary, style = MaterialTheme.typography.titleLarge)
            }
        }
        below?.invoke()
    }
}

/** The round tick on the right of a card, to mark something done from Home. [label] is read aloud. */
@Composable
fun HomeTick(label: String, tint: Color, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = tint.copy(alpha = 0.18f),
        modifier = Modifier.size(44.dp).semantics { contentDescription = label },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(Res.drawable.ic_check), contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
    }
}

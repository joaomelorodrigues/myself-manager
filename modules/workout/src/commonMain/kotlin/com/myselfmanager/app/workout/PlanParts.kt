package com.myselfmanager.app.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.ui.theme.Accent
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** A fact about an exercise. Not a button: nothing happens on tap, so it is not announced as one. */
@Composable
internal fun MetaChip(icon: DrawableResource, label: String) {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = Accent, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White)
        }
    }
}

/** "3 × 8–12 · rest 90 s", without the rest when there is none. [reps] is how the place shows them. */
internal fun Prescription.doseLine(reps: String = this.reps): String =
    listOfNotNull("$sets × $reps", restSeconds(rest)?.let { "rest $rest" }).joinToString(" · ")

/** "Barbell · effort 6–7 of 10", with only what there is of the two; empty without either. */
internal fun kitLine(equip: String, rpe: String): String =
    listOfNotNull(equip.ifBlank { null }, rpe.trim().ifEmpty { null }?.let { "effort $it of 10" })
        .joinToString(" · ").replaceFirstChar { it.uppercaseChar() }

/** "8–12 per leg" fits a row as "8–12/leg"; "30 s per side" as "30 s/side". Other doses stay as they are. */
internal fun compactReps(reps: String): String =
    reps.replace(" per leg", "/leg").replace(" per side", "/side")

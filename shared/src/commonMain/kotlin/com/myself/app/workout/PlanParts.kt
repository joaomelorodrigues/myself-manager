package com.myself.app.workout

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
import com.myself.app.ui.theme.Blue
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** Every exercise [program] uses, in any phase, once each. */
fun distinctExercises(program: TrainingProgram): List<PlanExercise> =
    program.days.flatMap { it.allExercises() }.distinctBy { it.id }

/** Every exercise the at-home plan uses, in any phase, once each. */
fun distinctHomeExercises(): List<PlanExercise> =
    PROGRAMS.filter { it.home }.flatMap { distinctExercises(it) }.distinctBy { it.id }

/** A fact about an exercise. Not a button: nothing happens on tap, so it is not announced as one. */
@Composable
internal fun MetaChip(
    icon: DrawableResource,
    label: String,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
) {
    Surface(shape = RoundedCornerShape(50), color = color) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = Blue, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White)
        }
    }
}

/** "8–12 por perna" fits a row as "8–12/perna"; "30 s por lado" as "30 s/lado". Other doses stay as they are. */
internal fun compactReps(reps: String): String =
    reps.replace(" por perna", "/perna").replace(" por lado", "/lado")

/** "Sem. 1–3", or "Sem. 8" for a single week. */
internal fun weeksLabel(weeks: IntRange): String =
    if (weeks.first == weeks.last) "Sem. ${weeks.first}" else "Sem. ${weeks.first}–${weeks.last}"

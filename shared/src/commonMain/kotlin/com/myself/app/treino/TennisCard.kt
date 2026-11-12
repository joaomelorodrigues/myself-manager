package com.myself.app.treino

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.myself.app.ui.WeekMarks
import com.myself.app.ui.theme.Hairline
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.Primary
import com.myself.app.ui.theme.SurfaceHigh
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import kotlinx.datetime.DayOfWeek

private val CHIP_DAYS = listOf(
    DayOfWeek.MONDAY to "Seg",
    DayOfWeek.TUESDAY to "Ter",
    DayOfWeek.WEDNESDAY to "Qua",
    DayOfWeek.THURSDAY to "Qui",
    DayOfWeek.FRIDAY to "Sex",
    DayOfWeek.SATURDAY to "Sáb",
    DayOfWeek.SUNDAY to "Dom",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TennisCard(
    program: TrainingProgram,
    selected: Set<DayOfWeek>,
    onChange: (Set<DayOfWeek>) -> Unit,
) {
    val pattern = adaptPattern(program.pattern, selected.blockedIndices())
    val dropped = program.pattern.count { it >= 0 } - pattern.count { it >= 0 }
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Dias de ténis", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            Text(
                "O ginásio passa para os outros dias. As sessões mantêm a ordem.",
                color = Muted,
                style = MaterialTheme.typography.bodySmall,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CHIP_DAYS.forEach { (day, label) ->
                    val on = day in selected
                    Surface(
                        onClick = {
                            val next = selected.toMutableSet()
                            if (!next.add(day)) next.remove(day)
                            onChange(next)
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = if (on) Primary else SurfaceHigh,
                        border = if (on) null else androidx.compose.foundation.BorderStroke(1.dp, Hairline),
                    ) {
                        Text(
                            label,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            color = if (on) Color.White else TextSecondary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
            Text(gymDayLine(pattern), color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
            if (dropped > 0) {
                Text(
                    "Não cabem todas as sessões. Saem primeiro as que calhavam no ténis.",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            WeekMarks(previewWeek(program, selected))
            Text("Lima é ginásio, âmbar é ténis.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

fun previewWeek(program: TrainingProgram, tennis: Set<DayOfWeek>): List<WeekDot> {
    val labels = listOf("2ª", "3ª", "4ª", "5ª", "6ª", "Sá", "D")
    val pattern = adaptPattern(program.pattern, tennis.blockedIndices())
    return labels.mapIndexed { index, label ->
        val state = when {
            DayOfWeek(index + 1) in tennis -> "tenis"
            pattern[index] >= 0 -> "planeado"
            else -> "descanso"
        }
        WeekDot(label, state)
    }
}

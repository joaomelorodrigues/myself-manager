package com.myself.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp
import com.myself.app.treino.WeekDot
import com.myself.app.ui.theme.Blue
import com.myself.app.ui.theme.FoodEnd
import com.myself.app.ui.theme.Muted

@Composable
fun WeekMarks(dots: List<WeekDot>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        dots.forEach { dot ->
            val done = dot.state == "feito"
            val today = dot.state == "hoje" || dot.today
            val planned = dot.state == "planeado"
            val tennis = dot.state == "tenis"
            val fill = when {
                done || dot.state == "hoje" -> Blue
                tennis -> FoodEnd
                planned -> Color.Transparent
                else -> MaterialTheme.colorScheme.surfaceContainerLow
            }
            val borderColor = when {
                today && tennis -> Color.White
                planned -> Blue
                tennis -> FoodEnd
                dot.state == "hoje" -> Color.White
                else -> Color.Transparent
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(fill)
                        .border(if (borderColor == Color.Transparent) 0.dp else 1.5.dp, borderColor, CircleShape)
                        .semantics {
                            contentDescription = when {
                                tennis -> "${dot.label} ténis"
                                else -> "${dot.label} ${dot.state}"
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        dot.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            tennis || done || dot.state == "hoje" -> com.myself.app.ui.theme.Ink
                            planned -> Blue
                            else -> Muted
                        },
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

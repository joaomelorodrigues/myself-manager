package com.myself.app.treino

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.myself.app.resources.Res
import com.myself.app.resources.ic_add
import com.myself.app.resources.ic_fitness
import com.myself.app.resources.ic_layers
import com.myself.app.ui.theme.AccentCard
import com.myself.app.ui.theme.Ink
import com.myself.app.ui.theme.Lime
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import org.jetbrains.compose.resources.painterResource

/**
 * Where today's workout goes while there is no plan (a fresh install, or after the active plan
 * was deleted): an invitation to make your own, and your other plans one tap away when there are
 * some. The same card on Hoje and on Treino, in the place and colours of the workout card it
 * stands for.
 */
@Composable
fun NoPlanCard(onCreate: () -> Unit, onLibrary: () -> Unit, modifier: Modifier = Modifier) {
    val plans by CustomPlanRegistry.plans.collectAsState()
    val hasPlans = plans.any { !it.deleted }
    AccentCard(color = Lime, modifier = modifier.fillMaxWidth().testTag("no-plan")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Ainda sem plano", style = MaterialTheme.typography.labelLarge, color = Ink.copy(alpha = 0.72f))
                Text("Cria o teu plano de treino", style = MaterialTheme.typography.headlineSmall, color = Ink)
                Text(
                    "Junta os treinos e os exercícios. Na hora escolhes qual fazer.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink.copy(alpha = 0.72f),
                )
            }
            Box(
                Modifier.size(88.dp).clip(RoundedCornerShape(22.dp)).background(Ink.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(Res.drawable.ic_fitness), contentDescription = null, tint = Ink, modifier = Modifier.size(40.dp))
            }
        }
        Surface(
            onClick = onCreate,
            shape = RoundedCornerShape(28.dp),
            color = Ink,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("no-plan-create")
                .semantics { contentDescription = "Criar plano"; role = Role.Button },
        ) {
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(Res.drawable.ic_add), contentDescription = null, tint = Lime, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Criar plano", color = Lime, style = MaterialTheme.typography.titleMedium)
            }
        }
        if (hasPlans) Surface(
            onClick = onLibrary,
            shape = RoundedCornerShape(28.dp),
            color = Lime,
            border = BorderStroke(1.5.dp, Ink.copy(alpha = 0.32f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("no-plan-library")
                .semantics { contentDescription = "Os meus planos"; role = Role.Button },
        ) {
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(Res.drawable.ic_layers), contentDescription = null, tint = Ink, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Os meus planos", color = Ink, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

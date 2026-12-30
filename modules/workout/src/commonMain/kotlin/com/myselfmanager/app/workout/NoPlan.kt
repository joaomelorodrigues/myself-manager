package com.myselfmanager.app.workout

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
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_add
import com.myselfmanager.app.resources.ic_fitness
import com.myselfmanager.app.ui.theme.AccentCard
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.ui.theme.Accent
import org.jetbrains.compose.resources.painterResource

/**
 * Where today's workout goes before there is a plan (a fresh install): an invitation to make it.
 * Shown on Workout, in the place and colours of the workout it stands for.
 */
@Composable
fun NoPlanCard(onCreate: () -> Unit, modifier: Modifier = Modifier) {
    AccentCard(color = Accent, modifier = modifier.fillMaxWidth().testTag("no-plan")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("No plan yet", style = MaterialTheme.typography.labelLarge, color = Ink.copy(alpha = 0.72f))
                Text("Create your workout plan", style = MaterialTheme.typography.headlineSmall, color = Ink)
                Text(
                    "Add your workouts and exercises. Pick which one to do on the day.",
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
                .semantics { contentDescription = "Create plan"; role = Role.Button },
        ) {
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(Res.drawable.ic_add), contentDescription = null, tint = Accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Create plan", color = Accent, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

package com.myself.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.myself.app.modules.AppModule
import com.myself.app.resources.Res
import com.myself.app.resources.ic_add
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.IconPill
import com.myself.app.ui.theme.Surface
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import org.jetbrains.compose.resources.painterResource

/** Under the rows on Home while some modules are off: it opens [AddModulePage]. */
@Composable
internal fun AddModuleItem(onClick: () -> Unit) {
    Row(
        Modifier
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .testTag("home-add-module"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(painterResource(Res.drawable.ic_add), contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
        Text("Add module", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * The modules that are off ([off]), each with what it does and "Add", which turns it on and puts
 * its row on Home. Its X and back go Home; it closes by itself once there is nothing left to add.
 */
@Composable
internal fun AddModulePage(off: List<AppModule>, onAdd: (AppModule) -> Unit, onClose: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("add-module"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Add module",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            CloseButton(onClick = onClose)
        }
        Text(
            "What a module kept before it was turned off is still there. To turn one off again, go to Settings → Modules.",
            color = TextSecondary,
            style = MaterialTheme.typography.bodyMedium,
        )
        off.forEach { module -> ModuleToAdd(module, onAdd = { onAdd(module) }) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ModuleToAdd(module: AppModule, onAdd: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Surface)
            .heightIn(min = 72.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconPill(module.icon, module.tint, size = 44.dp)
        Column(Modifier.weight(1f)) {
            Text(module.title, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            Text(module.summary, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
        Button(
            onClick = onAdd,
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Add ${module.title}" },
        ) { Text("Add") }
    }
}

package com.myselfmanager.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import com.myselfmanager.app.modules.AppModule
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_add
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.HomeIcon
import com.myselfmanager.app.ui.theme.HomeItem
import com.myselfmanager.app.ui.theme.IconPill
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.Surface
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary

/** The last row on Home while some modules are off ([off]): it opens [AddModulePage]. */
@Composable
internal fun AddModuleItem(off: List<AppModule>, onClick: () -> Unit) {
    HomeItem(
        label = "Add module",
        title = off.joinToString(", ") { it.title },
        detail = null,
        onClick = onClick,
        modifier = Modifier.testTag("home-add-module"),
        leading = { HomeIcon(Res.drawable.ic_add, Accent) },
        quiet = true,
    )
}

/**
 * The modules that are off ([off]), each with what it does and "Add", which turns it on and puts
 * its card on Home. Its X and back go Home; it closes by itself once there is nothing left to add.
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

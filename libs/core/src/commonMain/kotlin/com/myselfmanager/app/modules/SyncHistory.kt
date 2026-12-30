package com.myselfmanager.app.modules

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.sync.simpleMessage
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.localDateNow
import com.myselfmanager.app.store.LocalHealthStore
import com.myselfmanager.app.store.SyncLogRow
import com.myselfmanager.app.store.SyncLogStatus
import com.myselfmanager.app.store.presentSyncLog
import com.myselfmanager.app.ui.theme.DismissDialog
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A module's history with the server, in its Server group: its lines of the sync log, newest first (what
 * it sent, what failed and why, a tap for the technical detail), closed until tapped. **Clear**
 * drops only its lines.
 */
@Composable
internal fun SyncHistory(module: AppModule) {
    val context = LocalPlatformContext.current
    val store = remember(context) { LocalHealthStore(context.filesPath) }
    val tick by LocalHealthStore.logChanges.collectAsState()
    val rows by produceState(emptyList<SyncLogRow>(), tick, module.title) {
        value = withContext(Dispatchers.IO) { presentSyncLog(store.log(module.title), localDateNow()) }
    }
    val scope = rememberCoroutineScope()
    var open by rememberSaveable(module.id) { mutableStateOf(false) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { open = !open }
                .semantics { contentDescription = "History" + if (open) ", open" else ", closed" }
                .testTag("sync-history"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("History", color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                Text(
                    when (rows.size) {
                        0 -> "Nothing yet"
                        1 -> "1 entry"
                        else -> "${rows.size} entries"
                    },
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (open && rows.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }, modifier = Modifier.height(48.dp)) { Text("Clear") }
            }
            Text(if (open) "−" else "+", color = TextSecondary, style = MaterialTheme.typography.titleLarge)
        }
        if (open) {
            if (rows.isEmpty()) Text("No attempts yet.", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
            rows.forEach { row -> HistoryRow(row) }
        }
    }
    if (confirmClear) {
        DismissDialog(
            onDismiss = { confirmClear = false },
            title = "Clear ${module.title}'s history?",
            confirm = {
                Button(onClick = {
                    confirmClear = false
                    scope.launch { withContext(Dispatchers.IO) { store.clearLog(module.title) } }
                }) { Text("Clear") }
            },
            dismiss = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        ) { Text("Only ${module.title}'s lines go. Its last sync and its problems stay.") }
    }
}

@Composable
private fun HistoryRow(row: SyncLogRow) {
    var detail by rememberSaveable(row.key) { mutableStateOf(false) }
    Surface(
        onClick = { if (row.detail != null) detail = !detail },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(row.timeLabel + if (row.count > 1) "  ×${row.count}" else "", color = TextPrimary)
            Text("${statusLabel(row.status)} · ${originLabel(row.trigger)}", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
            Text(simpleMessage(row.summary), color = TextPrimary)
            if (detail && row.detail != null) {
                Text("Technical detail", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                Text(row.detail, color = TextSecondary, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

private fun statusLabel(status: SyncLogStatus) = when (status) {
    SyncLogStatus.SUCCESS -> "Done"
    SyncLogStatus.FAILED -> "Failed"
    SyncLogStatus.PARTIAL -> "Partial"
}

private fun originLabel(trigger: String) = if (trigger == "Backfill") "Past days" else trigger

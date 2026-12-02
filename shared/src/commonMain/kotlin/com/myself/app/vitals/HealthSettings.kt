package com.myself.app.vitals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myself.app.modules.ModuleNasSettings
import com.myself.app.modules.rememberNasSettings
import com.myself.app.notify.ReminderPrefs
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.appContext
import com.myself.app.platform.isIos
import com.myself.app.platform.openHealthInstall
import com.myself.app.platform.openHealthSettings
import com.myself.app.settings.NasSettings
import com.myself.app.ui.HealthViewModel
import com.myself.app.ui.HistoryUi
import com.myself.app.ui.NoticeGroup
import com.myself.app.ui.NoticeRow
import com.myself.app.ui.ReminderNotices
import com.myself.app.ui.UiState
import com.myself.app.ui.historyAccessMessage
import com.myself.app.ui.rememberReminderAccess
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary

/**
 * Asks the platform for health read access (Health Connect's permission screens, the HealthKit
 * sheet), then sends [com.myself.app.ui.AppEvents.refresh]. The app provides it; a preview or a
 * test has none.
 */
val LocalRequestHealthAccess = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * Health's settings: the phone's health store (Health Connect or Apple Health) and its
 * permissions, its copy on the NAS (with past days and all history), and the bedtime reminder.
 */
@Composable
fun HealthSettings() {
    val context = LocalPlatformContext.current
    // The app's one health model, the same that runs "Sync now" and shows its status.
    val model: HealthViewModel = viewModel { HealthViewModel(context.appContext) }
    val state by model.ui.collectAsStateWithLifecycle()
    HealthSettingsContent(
        state = state,
        onRequestAccess = LocalRequestHealthAccess.current,
        onPastDays = model::backfill,
        onAllHistory = model::backfillAll,
    )
}

/**
 * [HealthSettings] for a given [state] and NAS ([nas]): [onPastDays] sends that many days,
 * [onAllHistory] everything.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HealthSettingsContent(
    state: UiState,
    onRequestAccess: () -> Unit,
    onPastDays: (Int) -> Unit,
    onAllHistory: () -> Unit,
    nas: NasSettings = rememberNasSettings(),
) {
    val context = LocalPlatformContext.current
    val access = rememberReminderAccess()
    var bed by rememberSaveable { mutableStateOf(ReminderPrefs.bedtimeEnabled(context)) }

    NoticeGroup(state.healthStore) {
        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(state.healthStatus, color = TextPrimary)
            Text(permissionsLabel(state.grantedCount, state.requiredCount), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            if (!state.healthAvailable) {
                // iOS has nothing to install: Health is part of the system.
                if (!isIos) {
                    Button(onClick = { openHealthInstall(context) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(if (state.healthNeedsUpdate) "Update Health Connect" else "Install Health Connect")
                    }
                }
            } else {
                Button(onClick = onRequestAccess, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Review permissions") }
                OutlinedButton(onClick = { openHealthSettings(context) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Open ${state.healthStore}")
                }
                if (!state.historyGranted || !state.historyFeatureAvailable) {
                    Text(historyAccessMessage(state.historyFeatureAvailable), color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = { openHealthSettings(context) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text("Allow past data")
                    }
                }
            }
        }
    }
    // Past days go to the NAS, so they are in its group, while Health keeps a copy there.
    ModuleNasSettings(VitalsModule, nas) {
        Text("Send past days. Days without data aren't sent.", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7, 30, 90, 365).forEach { days ->
                FilterChip(selected = false, onClick = { onPastDays(days) }, enabled = !state.syncRunning, label = { Text("$days days") })
            }
            FilterChip(selected = false, onClick = onAllHistory, enabled = !state.syncRunning, label = { Text("All") })
        }
        historyProgress(state.history)?.let { Text(it, color = TextPrimary) }
    }
    ReminderNotices(access)
    NoticeGroup("Reminders") {
        NoticeRow("Bedtime", "At 23:00", bed, {
            bed = it
            access.arm(it) { on -> ReminderPrefs.setBedtime(context, on) }
        })
    }
}

/** "3 of 7 permissions". */
internal fun permissionsLabel(granted: Int, required: Int) =
    "$granted of $required ${if (required == 1) "permission" else "permissions"}"

/** How far "All" (the whole history) has gone; null before it has started. */
internal fun historyProgress(history: HistoryUi): String? {
    if (!history.running && !history.paused && !history.finished) return null
    return buildString {
        if (history.running) append("History in progress. ")
        append("${history.done} of ${history.total}. ${history.uploaded} ${if (history.uploaded == 1) "file" else "files"}.")
        if (history.alreadyOnNas > 0) {
            append(" ${history.alreadyOnNas} ${if (history.alreadyOnNas == 1) "was" else "were"} already on the NAS.")
        }
    }
}

package com.myself.app.modules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.appContext
import com.myself.app.settings.NasSettings
import com.myself.app.settings.SettingsRepository
import com.myself.app.notify.ReminderPrefs
import com.myself.app.platform.batteryUnrestricted
import com.myself.app.platform.hasBatteryOptimization
import com.myself.app.platform.openBatteryOptimizationSettings
import com.myself.app.ui.rememberReminderAccess
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.myself.app.sync.NOTHING_NEW
import com.myself.app.sync.SyncRunner
import com.myself.app.ui.NoticeGroup
import com.myself.app.ui.NoticeRow
import com.myself.app.ui.formatWhen
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * A module's NAS group on its settings page: its own NAS ([NasConnection]: address, sign-in, base
 * folder, one-time code), whether it keeps a copy there, when it last synced or what is wrong (its
 * own problem or the connection's), "Send now" for it alone, its alerts and its history
 * ([NasHistory]). [more] goes above the alerts, while it keeps a copy (Health's past days).
 */
@Composable
fun ModuleNasSettings(
    module: AppModule,
    settings: NasSettings = rememberNasSettings(module),
    more: @Composable ColumnScope.() -> Unit = {},
) {
    val nas = module.nas ?: return
    val context = LocalPlatformContext.current
    val copies = remember(context) { context.nasCopies() }
    val off by copies.off.collectAsState()
    val keeps = module.id !in off
    val tick by NasProblems.changes.collectAsState()
    val problems = remember(context) { context.nasProblems() }
    val problem = remember(tick, module.id) { problems.of(module.id) }
    val synced = remember(tick, module.id) { problems.syncedAt(module.id) }
    val notes by ModuleSends.notes.collectAsState()
    val note = notes[module.id]
    val access = rememberReminderAccess()
    var alerts by remember(module.id) { mutableStateOf(ReminderPrefs.nasEnabled(context, module.id)) }
    var background by remember(context) { mutableStateOf(context.batteryUnrestricted()) }
    LifecycleResumeEffect(context) {
        // Back from the system's battery screen.
        background = context.batteryUnrestricted()
        onPauseOrDispose { }
    }
    // A file kept the same on both sides, rather than a copy that only goes up.
    val twoWay = nas as? NasJsonFile<*>
    NoticeGroup("NAS") {
        NasConnection(module, settings)
        if (!settings.isComplete) return@NoticeGroup
        val folder = nas.folder?.let(settings::folder) ?: settings.baseFolderPath()
        NoticeRow(
            if (twoWay != null) "Keep it in sync with the NAS" else "Keep a copy on the NAS",
            if (twoWay != null) "$folder/${twoWay.name}" else folder,
            keeps,
            { on ->
                copies.set(module.id, on)
                // Off, there is nothing to show until it is back on.
                if (!on) problems.clear(module.id)
            },
        )
        if (keeps) {
            Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (problem != null) {
                    Text(problem, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("module-nas-problem"))
                } else {
                    Text(synced?.let { "Last synced: ${formatWhen(it)}" } ?: "Not synced yet.", color = TextPrimary)
                }
                OutlinedButton(
                    onClick = { ModuleSends.send(context.appContext, module) },
                    enabled = note != ModuleSends.SENDING,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(
                        when {
                            note == ModuleSends.SENDING -> if (twoWay != null) "Syncing…" else "Sending…"
                            twoWay != null -> "Sync now"
                            else -> "Send now"
                        },
                    )
                }
                note?.takeIf { it != ModuleSends.SENDING }?.let {
                    Text(if (twoWay != null) ModuleSends.asSync(it) else it, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
                if (twoWay != null) {
                    Text(
                        "Changed on the NAS, by hand or by an assistant, it comes to the phone as the app opens; " +
                            "what changes here goes up as you leave it. Changed on both sides, the newer stays and the " +
                            "other is kept beside it on the NAS.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                // Its syncs every 6 hours and around 06:00 run in the background.
                if (hasBatteryOptimization && !background) {
                    OutlinedButton(
                        onClick = { openBatteryOptimizationSettings(context) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text("Allow in the background") }
                }
                more()
            }
            NoticeRow("NAS alerts", nas.alerts, alerts, { on ->
                alerts = on
                access.arm(on) { ReminderPrefs.setNas(context, module.id, it) }
            })
            Column(Modifier.padding(vertical = 12.dp)) { NasHistory(module) }
        }
    }
}

/**
 * The NAS the modules' NAS groups show, when one is given (a test or a preview, which have no
 * password store); the app gives none, so each reads its own as saved.
 */
val LocalNasSettings = staticCompositionLocalOf<NasSettings?> { null }

/** [module]'s NAS as saved (or as [LocalNasSettings] gives it), read again whenever a NAS changes. */
@Composable
fun rememberNasSettings(module: AppModule): NasSettings {
    val given = LocalNasSettings.current
    val context = LocalPlatformContext.current
    val tick by SettingsRepository.changes.collectAsState()
    return given ?: remember(context, module.id, tick) { SettingsRepository(context, module.id).get() }
}

/**
 * Each module's "Send now", run in the app's scope so leaving its settings does not stop it, and
 * what it last said (by module id): "Sending…" while it runs. Why it did not send is the module's
 * problem, shown above it.
 */
internal object ModuleSends {
    const val SENDING = "Sending…"

    /** What "Send now" said, for a file synced both ways. */
    fun asSync(line: String): String = when (line) {
        "Not sent." -> "Not synced."
        "Nothing new to send." -> "Already the same on both sides."
        "Sent." -> "Synced."
        else -> line
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _notes = MutableStateFlow<Map<String, String>>(emptyMap())
    val notes: StateFlow<Map<String, String>> = _notes.asStateFlow()

    fun send(context: PlatformContext, module: AppModule) {
        if (_notes.value[module.id] == SENDING) return
        _notes.update { it + (module.id to SENDING) }
        scope.launch {
            val line = try {
                val outcome = SyncRunner(context, only = module.id).run("manual", null)
                when {
                    !outcome.success -> "Not sent."
                    outcome.message == NOTHING_NEW -> "Nothing new to send."
                    else -> "Sent."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                "Not sent."
            }
            _notes.update { it + (module.id to line) }
        }
    }
}

package com.myselfmanager.app.network

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.migration.LegacyBackupFields
import com.myselfmanager.app.modules.AppModule
import com.myselfmanager.app.modules.ModuleController
import com.myselfmanager.app.network.resources.Res
import com.myselfmanager.app.network.resources.ic_network
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.appContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.settings.BackupSection
import com.myselfmanager.app.ui.theme.BodyStart
import com.myselfmanager.app.ui.theme.HomeIcon
import com.myselfmanager.app.ui.theme.HomeItem
import com.myselfmanager.app.ui.theme.HomeTick
import com.myselfmanager.app.ui.theme.AccentSoft
import kotlinx.serialization.builtins.ListSerializer

/** Network as a module: its card on Home, its page and its field in the backup. */
object NetworkModule : AppModule {
    override val id = "network"
    override val title = "Network"
    override val summary = "People and contacts"
    override val icon = Res.drawable.ic_network
    override val tint = BodyStart
    override val takesShares = false
    override val backup = NetworkBackup

    @Composable
    override fun controller(): ModuleController = networkModel()

    @Composable
    override fun Screen(onClose: () -> Unit, onSettings: () -> Unit) = NetworkTab(onClose = onClose)

    /** Who to get back in touch with, ticked off right there; no one yet before the first person. */
    @Composable
    override fun HomeCard(open: () -> Unit) {
        val model = networkModel()
        val state by model.ui.collectAsStateWithLifecycle()
        // People change in Network, in a backup or from this card: read again each time Home shows.
        LaunchedEffect(Unit) { model.reload() }
        val today = LisbonTime.today()
        val toList = {
            model.openStart()
            open()
        }
        if (state.people.isEmpty()) {
            HomeItem(
                label = title,
                title = "No one yet",
                detail = summary,
                onClick = toList,
                modifier = Modifier.testTag("home-network"),
                leading = { HomeIcon(icon, AccentSoft) },
                quiet = true,
            )
            return
        }
        NetworkHomeCard(
            due = followUps(state.people, today),
            onNetwork = toList,
            onPerson = { id ->
                model.open(id)
                open()
            },
            onContacted = { id -> model.markContacted(id, today) },
        )
    }
}

/** The Network model: one for the whole app, so Home and the Network page see the same people. */
@Composable
fun networkModel(): NetworkViewModel {
    val context = LocalPlatformContext.current.appContext
    return viewModel { NetworkViewModel(context) }
}

/** `network` in the backup (`rede` in older files). A file without it leaves the phone's people alone. */
val NetworkBackup = BackupSection(
    key = "network",
    serializer = ListSerializer(Person.serializer()),
    oldKeys = setOf(LegacyBackupFields.NETWORK),
    read = { context -> NetworkStore(context.filesPath).list() },
    write = { context, people -> NetworkStore(context.filesPath).replaceAll(people) },
    describe = { people -> if (people.size == 1) "1 contact" else "${people.size} contacts" },
)

/** Who to talk to again ([due], the longest silence first), with a tick for "talked today". */
@Composable
fun NetworkHomeCard(due: List<FollowUp>, onNetwork: () -> Unit, onPerson: (String) -> Unit, onContacted: (String) -> Unit) {
    val first = due.firstOrNull()
    val others = due.size - 1
    HomeItem(
        label = if (first != null) "Network · get back in touch" else "Network",
        title = first?.name ?: "Up to date with everyone",
        detail = first?.let {
            "Last contact ${sinceLabel(it.daysSince)}" + if (others > 0) " · +$others" else ""
        } ?: "No one left without news for over a month",
        onClick = { if (first != null) onPerson(first.personId) else onNetwork() },
        modifier = Modifier.testTag("home-network"),
        leading = { HomeIcon(Res.drawable.ic_network, AccentSoft) },
        quiet = first == null,
        trailing = first?.let { person -> { HomeTick("Talked to ${person.name} today", AccentSoft) { onContacted(person.personId) } } },
    )
}

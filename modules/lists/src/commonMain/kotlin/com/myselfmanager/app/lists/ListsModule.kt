package com.myselfmanager.app.lists

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myselfmanager.app.lists.resources.Res
import com.myselfmanager.app.lists.resources.ic_collections
import com.myselfmanager.app.migration.LegacyBackupFields
import com.myselfmanager.app.migration.inEnglish
import com.myselfmanager.app.modules.AppModule
import com.myselfmanager.app.modules.ModuleController
import com.myselfmanager.app.server.ModuleServerSettings
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.settings.BackupSection
import com.myselfmanager.app.ui.theme.HomeIcon
import com.myselfmanager.app.ui.theme.HomeItem

/**
 * Lists as a module: its card on Home, its page, the shares it takes, its field in the backup, and
 * its lists on the Myself Manager Server ([ListsServer]), where one can be shared with others.
 */
object ListsModule : AppModule {
    override val id = "lists"
    override val title = "Lists"
    override val summary = "Films, series, books and checklists"
    override val icon = Res.drawable.ic_collections
    override val tint = ListsTint
    override val takesShares = true
    override val backup = ListsBackup
    override val server = ListsServer
    override val hasSettings = true

    override fun keepsAs(text: String) = "List item"

    @Composable
    override fun controller(): ModuleController = listsModel()

    @Composable
    override fun Screen(onClose: () -> Unit, onSettings: () -> Unit) = ListsTab(onClose = onClose, onSettings = onSettings)

    @Composable
    override fun Settings() = ModuleServerSettings(this)

    /** How many lists there are; a tap opens the start page. */
    @Composable
    override fun HomeCard(open: () -> Unit) {
        val model = listsModel()
        val state by model.ui.collectAsStateWithLifecycle()
        HomeItem(
            label = title,
            title = listCount(state.lists.size) ?: "No lists yet",
            detail = summary,
            onClick = {
                model.openStart()
                open()
            },
            modifier = Modifier.testTag("home-lists"),
            leading = { HomeIcon(icon, tint) },
            // A way in, with nothing for a given day.
            quiet = true,
        )
    }
}

/**
 * `lists` in the backup (`listas` in older files). A file without it leaves the phone's lists alone;
 * restoring one leaves the shared lists as they are ([withOwn]).
 */
val ListsBackup = BackupSection(
    key = "lists",
    serializer = ListsFile.serializer(),
    oldKeys = setOf(LegacyBackupFields.LISTS),
    read = { context -> ListsStore(context.filesPath).read() },
    write = { context, file -> ListsStore(context.filesPath).update { it.withOwn(file) } },
    upgrade = { it.inEnglish() },
    describe = { listCount(it.lists.size) },
)

/** "1 list", "3 lists"; null with none. */
private fun listCount(count: Int): String? = when (count) {
    0 -> null
    1 -> "1 list"
    else -> "$count lists"
}

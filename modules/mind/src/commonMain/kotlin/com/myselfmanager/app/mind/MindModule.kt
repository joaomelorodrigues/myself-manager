package com.myselfmanager.app.mind

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.migration.LegacyBackupFields
import com.myselfmanager.app.migration.inEnglish
import com.myselfmanager.app.modules.AppModule
import com.myselfmanager.app.modules.ModuleController
import com.myselfmanager.app.modules.moduleProblem
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.appContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_mind
import com.myselfmanager.app.settings.BackupSection
import com.myselfmanager.app.ui.theme.HomeIcon
import com.myselfmanager.app.ui.theme.HomeItem
import com.myselfmanager.app.ui.theme.AccentSoft
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * Mind as a module: its card on Home, its page, its two reminders (the session and the evening
 * wellbeing), its field in the backup and its days on the Myself Manager Server ([MindServer]).
 */
object MindModule : AppModule {
    override val id = "mind"
    override val title = "Mind"
    override val summary = "Today's session and exercises"
    override val icon = Res.drawable.ic_mind
    override val tint get() = AccentSoft
    override val takesShares = false
    override val backup = MindBackup
    override val reminders = MindReminders.all
    override val server = MindServer
    override val hasSettings = true

    @Composable
    override fun controller(): ModuleController = mindModel()

    @Composable
    override fun Screen(onClose: () -> Unit, onSettings: () -> Unit) = MindScreen(onClose = onClose, onSettings = onSettings)

    @Composable
    override fun Settings() = MindSettings()

    @Composable
    override fun HomeCard(open: () -> Unit) {
        val ui by mindModel().ui.collectAsStateWithLifecycle()
        val today = LisbonTime.today()
        val done = remember(ui.file, today) { sessionDone(ui.file, today) }
        MindHomeCard(onClick = open, problem = moduleProblem(this), done = done)
    }
}

/** The Mind model: one for the whole app, so an import reaches the page Mind shows. */
@Composable
fun mindModel(): MindViewModel {
    val context = LocalPlatformContext.current.appContext
    return viewModel { MindViewModel(context) }
}

/** `mind` in the backup (`mente` in older files). A file without it leaves the phone's Mind log alone. */
val MindBackup = BackupSection(
    key = "mind",
    serializer = MindFile.serializer(),
    oldKeys = setOf(LegacyBackupFields.MIND),
    read = { context -> MindStore(context.filesPath).read() },
    write = { context, file -> MindStore(context.filesPath).write(file) },
    upgrade = { it.inEnglish() },
    describe = { file -> if (file.attempts.size == 1) "1 Mind entry" else "${file.attempts.size} Mind entries" },
)

/** Mind on Home, a small tile once today's session is [done]; [problem] is its last problem with the server (a day that didn't go up). */
@Composable
fun MindHomeCard(problem: String? = null, done: Boolean = false, onClick: () -> Unit) {
    HomeItem(
        label = "Mind",
        title = if (done) "Done today" else "Today's session",
        detail = if (done) null else "about 10 min",
        onClick = onClick,
        modifier = Modifier.testTag("home-mind"),
        leading = { HomeIcon(Res.drawable.ic_mind, AccentSoft) },
        problem = problem,
        quiet = done,
    )
}

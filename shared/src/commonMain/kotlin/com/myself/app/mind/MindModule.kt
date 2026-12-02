package com.myself.app.mind

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myself.app.migration.LegacyBackupFields
import com.myself.app.migration.inEnglish
import com.myself.app.modules.AppModule
import com.myself.app.modules.ModuleController
import com.myself.app.modules.nasProblem
import com.myself.app.notify.ReminderScheduler
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.appContext
import com.myself.app.platform.filesPath
import com.myself.app.resources.Res
import com.myself.app.resources.ic_mind
import com.myself.app.settings.BackupSection
import com.myself.app.ui.theme.HomeIcon
import com.myself.app.ui.theme.HomeItem
import com.myself.app.ui.theme.Lilac
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * Mind as a module: its card on Home, its page, its two reminders (the session and the evening
 * wellbeing), its field in the backup and its folder on the NAS ([MindNas]).
 */
object MindModule : AppModule {
    override val id = "mind"
    override val title = "Mind"
    override val summary = "Today's session and exercises"
    override val icon = Res.drawable.ic_mind
    override val tint = Lilac
    override val takesShares = false
    override val backup = MindBackup
    override val reminders = setOf(ReminderScheduler.ACTION_MIND, ReminderScheduler.ACTION_WELLBEING)
    override val nas = MindNas
    override val hasSettings = true

    @Composable
    override fun controller(): ModuleController = mindModel()

    @Composable
    override fun Screen(onClose: () -> Unit, onSettings: () -> Unit) = MindScreen(onClose = onClose, onSettings = onSettings)

    @Composable
    override fun Settings() = MindSettings()

    @Composable
    override fun HomeCard(open: () -> Unit) = MindHomeCard(onClick = open, problem = nasProblem(this))
}

/** The Mind model: one for the whole app, so an import reaches the page Mind shows. */
@Composable
fun mindModel(): MindViewModel {
    val context = LocalPlatformContext.current.appContext
    return viewModel { MindViewModel(context) }
}

/** `mind` in the backup (`mente` in older files). A file without it leaves the phone's Mind log alone. */
internal val MindBackup = BackupSection(
    key = "mind",
    serializer = MindFile.serializer(),
    oldKeys = setOf(LegacyBackupFields.MIND),
    read = { context -> MindStore(context.filesPath).read() },
    write = { context, file -> MindStore(context.filesPath).write(file) },
    upgrade = { it.inEnglish() },
    describe = { file -> if (file.attempts.size == 1) "1 Mind entry" else "${file.attempts.size} Mind entries" },
)

/** Mind on Home; [problem] is its last problem with the NAS (a day that didn't go up). */
@Composable
fun MindHomeCard(problem: String? = null, onClick: () -> Unit) {
    HomeItem(
        label = "Mind",
        title = "Today's session",
        detail = "about 10 min",
        onClick = onClick,
        modifier = Modifier.testTag("home-mind"),
        leading = { HomeIcon(Res.drawable.ic_mind, Lilac) },
        problem = problem,
    )
}

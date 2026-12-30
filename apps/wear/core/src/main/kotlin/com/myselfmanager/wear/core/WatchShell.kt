package com.myselfmanager.wear.core

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.myselfmanager.wear.core.ui.note
import com.myselfmanager.wear.core.ui.quietBezel

/** The main list's route. */
const val MAIN_ROUTE = "main"

/** The app's own [ViewModelStoreOwner] (the activity), not a screen's: see [watchViewModel]. */
val LocalWatchOwner = staticCompositionLocalOf<ViewModelStoreOwner> { error("No WatchShell above.") }

/**
 * A view model for the whole app rather than one screen: a module's, shared by its screens and its
 * row on the main list.
 */
@Composable
inline fun <reified T : ViewModel> watchViewModel(): T = viewModel(viewModelStoreOwner = LocalWatchOwner.current)

/**
 * The app: the main list of the modules that are on on the phone, each opening its own screens.
 * Swiping right goes back, from a module's first screen to the main list.
 */
@Composable
fun WatchShell(modules: List<WatchModule> = WatchModules.all) {
    val owner = checkNotNull(LocalViewModelStoreOwner.current) { "No ViewModelStoreOwner." }
    CompositionLocalProvider(LocalWatchOwner provides owner) {
        val shell = watchViewModel<ShellViewModel>()
        val on by shell.on.collectAsStateWithLifecycle()
        val nav = rememberSwipeDismissableNavController()
        modules.forEach { it.AppEffects(nav) }
        AppScaffold {
            SwipeDismissableNavHost(navController = nav, startDestination = MAIN_ROUTE) {
                composable(MAIN_ROUTE) {
                    MainScreen(shown = shownModules(modules, on), all = modules, onOpen = { nav.navigate(it.route) })
                }
                modules.forEach { module -> with(module) { screens(nav) } }
            }
        }
    }
}

/**
 * The main list: a row per module shown ([shown]), with its line; a word on where to turn them on
 * when none of [all] is on.
 */
@Composable
fun MainScreen(shown: List<WatchModule>, all: List<WatchModule>, onOpen: (WatchModule) -> Unit) {
    val list = rememberScalingLazyListState()
    ScreenScaffold(scrollState = list) { padding ->
        ScalingLazyColumn(state = list, contentPadding = padding, modifier = Modifier.fillMaxWidth(), rotaryScrollableBehavior = quietBezel(list)) {
            item { ListHeader { Text("Myself Manager") } }
            shown.forEach { module ->
                item(key = module.id) {
                    val status = module.status()
                    Button(
                        onClick = { onOpen(module) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = if (status?.now == true) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                        icon = { Icon(painterResource(module.icon), contentDescription = null) },
                        secondaryLabel = status?.let { { Text(it.line, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
                        label = { Text(module.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
            if (shown.isEmpty()) note(noneOnText(all))
        }
    }
}

/** "Turn on Workout in Settings → Modules on your phone.", naming every module the watch has. */
fun noneOnText(all: List<WatchModule>): String {
    val titles = all.map { it.title }
    val names = when (titles.size) {
        0 -> "a module"
        1 -> titles.single()
        else -> titles.dropLast(1).joinToString(", ") + " or " + titles.last()
    }
    return "Nothing for the watch is on. Turn on $names in Settings → Modules on your phone."
}

package com.myself.app.mind

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myself.app.export.LisbonTime
import com.myself.app.migration.englishMindDetail
import com.myself.app.migration.migrateGamesPrefs
import com.myself.app.mind.resources.Res as MindRes
import com.myself.app.mind.resources.ic_info
import com.myself.app.modules.ModuleController
import com.myself.app.modules.ModuleData
import com.myself.app.notify.ReminderScheduler
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.PlatformBackHandler
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.appContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.preferences
import com.myself.app.platform.randomUuid
import com.myself.app.resources.Res
import com.myself.app.resources.ic_fitness
import com.myself.app.resources.ic_health
import com.myself.app.resources.ic_layers
import com.myself.app.resources.ic_level
import com.myself.app.resources.ic_mind
import com.myself.app.resources.ic_target
import com.myself.app.ui.theme.AppCard
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.DismissDialog
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.GradientBars
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import com.myself.app.ui.theme.Violet
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

data class MindUi(
    val file: MindFile = MindFile(),
    val page: String = "hub",
    val exerciseId: String? = null,
    val queue: List<String> = emptyList(),
    val step: Int = 0,
    val breath: Int = 3,
    val engaged: Boolean = false,
    val confirmLeave: Boolean = false,
    val sound: Boolean = true,
)

class MindViewModel(app: PlatformContext) : ViewModel(), ModuleController {
    private val context = app
    private val store = MindStore(app.filesPath)
    private val today get() = LisbonTime.today()
    private val _ui = MutableStateFlow(
        MindUi(
            file = store.read(),
            breath = breathMinutes(today),
            sound = gamesSound(app),
        ),
    )
    val ui: StateFlow<MindUi> = _ui.asStateFlow()

    init {
        // Brought back from the server (a new phone): the hub shows them.
        viewModelScope.launch { ModuleData.changes.collect { id -> if (id == MindModule.id) reload() } }
    }

    /** Called when Mind opens: picks up a new day or an imported backup. */
    override fun reload() {
        if (_ui.value.page != "hub") return
        _ui.update { it.copy(file = store.read(), breath = breathMinutes(today)) }
    }

    fun info(id: String) = _ui.update { it.copy(page = "info", exerciseId = id, engaged = false, confirmLeave = false) }
    fun play(id: String) = _ui.update { it.copy(page = "play", exerciseId = id, queue = emptyList(), step = 0, engaged = false, confirmLeave = false) }
    fun engage() = _ui.update { it.copy(engaged = true) }


    fun playGame(id: String) = _ui.update {
        it.copy(page = "game", exerciseId = id, queue = emptyList(), step = 0, engaged = false, confirmLeave = false)
    }

    fun setSound(on: Boolean) {
        setGamesSound(context, on)
        _ui.update { it.copy(sound = on) }
    }

    /**
     * A finished game: saved as an attempt (so it goes to the server with the day, like any exercise)
     * and folded into the game's best. Ignored behind the leave dialog or for another game.
     */
    fun recordGame(outcome: GameOutcome) {
        val state = _ui.value
        if (state.page != "game" || state.confirmLeave || state.exerciseId != outcome.game) return
        val attempt = MindAttempt(outcome.game, Clock.System.now().toString(), outcome.points.toDouble(), gameDetail(outcome), outcome.level)
        val saved = state.file.copy(
            attempts = state.file.attempts + attempt,
            games = state.file.games + (outcome.game to state.file.games[outcome.game].updatedWith(outcome)),
        )
        store.write(saved)
        viewModelScope.launch(Dispatchers.IO) { runCatching { recordMindDay(context, saved, today) } }
        runCatching { ReminderScheduler.reschedule(context) }
        _ui.update { it.copy(file = saved, engaged = false, confirmLeave = false) }
    }
    fun back() = apply(mindBack(place()))

    fun confirmLeave() = apply(MindBack.Update(leaveExercise(place())))

    private fun place() = _ui.value.let {
        MindPlace(it.page, it.queue, it.step, it.exerciseId, it.engaged, it.confirmLeave)
    }

    private fun apply(result: MindBack) {
        when (result) {
            MindBack.Close -> Unit
            is MindBack.Update -> _ui.update {
                it.copy(
                    page = result.place.page,
                    queue = result.place.queue,
                    step = result.place.step,
                    exerciseId = result.place.exerciseId,
                    engaged = result.place.engaged,
                    confirmLeave = result.place.confirmLeave,
                )
            }
        }
    }

    fun startSession() {
        val plan = sessionPlan(today)
        _ui.update { it.copy(page = "play", queue = plan, step = 0, exerciseId = plan.first(), engaged = false, confirmLeave = false) }
    }

    fun savePlaces(places: List<String>) {
        val next = _ui.value.file.copy(places = places)
        store.write(next)
        _ui.update { it.copy(file = next) }
    }

    fun saveCards(cards: List<RecallCard>) {
        val next = _ui.value.file.copy(cards = cards)
        store.write(next)
        _ui.update { it.copy(file = next) }
    }

    fun saveNote(kind: String, body: String, before: Int, after: Int) {
        if (body.isBlank()) return
        val note = PrivateNote(randomUuid(), kind, Clock.System.now().toString(), body, before, after)
        val next = _ui.value.file.copy(notes = _ui.value.file.notes + note)
        store.write(next)
        _ui.update { it.copy(file = next) }
    }

    fun saveIntention(text: String) {
        if (text.isBlank()) return
        val item = Intention(randomUuid(), text.trim(), today.toString(), null)
        val next = _ui.value.file.copy(intentions = _ui.value.file.intentions + item)
        store.write(next)
        _ui.update { it.copy(file = next) }
    }

    /**
     * [playing] and [atStep] say which round the result belongs to. A second call from the same round
     * (two taps in one frame) would otherwise be saved under the next exercise in the session.
     */
    fun finish(playing: String?, atStep: Int, result: PlayResult) {
        val state = _ui.value
        if (state.page != "play" || state.confirmLeave) return
        if (playing != state.exerciseId || atStep != state.step) return
        finish(result)
    }

    fun finish(result: PlayResult) {
        if (_ui.value.page != "play") return
        val id = _ui.value.exerciseId ?: return
        val next = if (result.skipped) {
            _ui.value.file
        } else {
            val attempt = MindAttempt(id, Clock.System.now().toString(), result.score, result.detail, result.level)
            _ui.value.file.copy(attempts = _ui.value.file.attempts + attempt).also { saved ->
                store.write(saved)
                viewModelScope.launch(Dispatchers.IO) { runCatching { recordMindDay(context, saved, today) } }
                if (_ui.value.queue.isEmpty() || nextSessionStep(_ui.value.queue, _ui.value.step) == null) {
                    runCatching { ReminderScheduler.reschedule(context) }
                }
            }
        }
        val state = _ui.value
        val advanced = nextSessionStep(state.queue, state.step)
        if (advanced != null) {
            _ui.update { it.copy(file = next, step = advanced.first, exerciseId = advanced.second, engaged = false, confirmLeave = false) }
        } else {
            _ui.update { it.copy(file = next, page = "hub", exerciseId = null, queue = emptyList(), engaged = false, confirmLeave = false) }
        }
    }
}

@Composable
fun MindScreen(onClose: () -> Unit, onSettings: (() -> Unit)? = null) {
    val model = mindModel()
    val state by model.ui.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { model.reload() }
    // Game clocks stop behind the leave dialog and while the app is in the background.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val life by lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    val hidden = !life.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
    LaunchedEffect(state.page, state.confirmLeave, hidden) {
        MindPace.paused.value = (state.page == "play" || state.page == "game") && (state.confirmLeave || hidden)
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { MindPace.paused.value = false } }
    PlatformBackHandler {
        val result = mindBack(MindPlace(state.page, state.queue, state.step, state.exerciseId, state.engaged, state.confirmLeave))
        if (result is MindBack.Close) onClose() else model.back()
    }
    when (state.page) {
        "info" -> MindInfo(mindExercise(state.exerciseId ?: "visual-field"), state.file.attempts, model::back)
        // Breathing and open monitoring run for minutes with little touching: keep the screen awake while playing.
        "play" -> Column(Modifier.fillMaxSize().keepScreenOn()) {
            Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    buildString {
                        append(mindExercise(state.exerciseId ?: "breathe").title)
                        if (state.queue.isNotEmpty()) append(" · ${state.step + 1}/${state.queue.size}")
                    },
                    color = TextPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).padding(start = 16.dp),
                )
                CloseButton(onClick = model::back)
            }
            androidx.compose.runtime.key(state.exerciseId, state.step) {
                val playing = state.exerciseId
                val atStep = state.step
                MindGame(
                    id = state.exerciseId ?: "breathe",
                    startLevel = state.file.attempts.lastOrNull { it.exercise == state.exerciseId }?.level ?: 0,
                    places = state.file.places,
                    cards = state.file.cards,
                    breathMinutes = state.breath,
                    onPlaces = model::savePlaces,
                    onCards = model::saveCards,
                    onFinished = { result -> model.finish(playing, atStep, result) },
                    onNote = model::saveNote,
                    onEngage = model::engage,
                    onIntention = model::saveIntention,
                )
            }
        }
        "game" -> Box(Modifier.fillMaxSize().keepScreenOn()) {
            val id = state.exerciseId?.takeIf { isGame(it) } ?: GAMES.first().id
            androidx.compose.runtime.key(id) {
                GameScreen(
                    id = id,
                    best = state.file.games[id],
                    sound = state.sound,
                    onSound = model::setSound,
                    onEngage = model::engage,
                    onRecord = model::recordGame,
                    onClose = model::back,
                )
            }
        }
        else -> Unit
    }
    if (state.confirmLeave) {
        val game = state.page == "game"
        DismissDialog(
            onDismiss = model::back,
            title = if (game) "Leave the game?" else "Leave the exercise?",
            confirm = { TextButton(onClick = model::confirmLeave) { Text("Leave") } },
            dismiss = { TextButton(onClick = model::back) { Text("Continue") } },
        ) { Text(if (game) "This game won't be saved." else "This round won't be saved.", color = TextSecondary) }
    }
    if (state.page == "hub") {
        MindHub(
            attempts = state.file.attempts,
            onClose = onClose,
            onSettings = onSettings,
            onSession = model::startSession,
            onPlay = model::play,
            onInfo = model::info,
            games = state.file.games,
            sound = state.sound,
            onSound = model::setSound,
            onGame = model::playGame,
        )
    }
}

/** Which list filter each arcade game belongs to. */
private val GAME_GROUPS = mapOf(
    "game-tone" to "memory",
    "game-odd-one-out" to "attention",
    "game-rain" to "attention",
    "game-echo" to "memory",
    "game-clock-hand" to "memory",
)

private val HUB_FILTERS = listOf(
    "all" to "All",
    "essentials" to "Essentials",
    "attention" to "Attention",
    "memory" to "Memory",
    "reasoning" to "Reasoning",
    "coordination" to "Coordination",
    "wellbeing" to "Wellbeing",
)

/**
 * Mind: the daily session, then one list of games — the arcade games and the
 * research-based exercises side by side, with the same card.
 */
@Composable
fun MindHub(
    attempts: List<MindAttempt>,
    onClose: () -> Unit,
    onSession: () -> Unit,
    onPlay: (String) -> Unit,
    onInfo: (String) -> Unit,
    initialFilter: String = "all",
    games: Map<String, GameBest> = emptyMap(),
    sound: Boolean = true,
    onSound: (Boolean) -> Unit = {},
    onGame: (String) -> Unit = {},
    /** Opens Mind's settings (the gear beside its title). */
    onSettings: (() -> Unit)? = null,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Mind", color = TextPrimary, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            SoundButton(sound, onSound)
            if (onSettings != null) com.myself.app.ui.theme.SettingsButton(onClick = onSettings, contentDescription = "Mind settings")
            CloseButton(onClick = onClose)
        }
        var filter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initialFilter) }
        com.myself.app.ui.theme.AccentCard(color = Violet, modifier = Modifier.fillMaxWidth()) {
            androidx.compose.material3.Icon(
                painterResource(Res.drawable.ic_mind),
                contentDescription = null,
                modifier = Modifier.size(28.dp),
            )
            Text("Today's session", style = MaterialTheme.typography.headlineSmall)
            Text("About 10 min, one game at a time.", style = MaterialTheme.typography.bodyMedium)
            androidx.compose.material3.Surface(
                onClick = onSession,
                shape = RoundedCornerShape(28.dp),
                color = com.myself.app.ui.theme.Ink,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("Start", color = Violet, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HUB_FILTERS.forEach { (id, label) ->
                androidx.compose.material3.FilterChip(
                    selected = filter == id,
                    onClick = { filter = id },
                    label = { Text(label) },
                )
            }
        }
        if (filter == "wellbeing") {
            Text("Stays on this phone only.", color = TextSecondary)
        }
        GAMES.filter { filter == "all" || GAME_GROUPS[it.id] == filter }.forEach { game ->
            GameCard(game, games[game.id]) { onGame(game.id) }
        }
        MIND_EXERCISES.filter { exercise ->
            when (filter) {
                "all" -> true
                "essentials" -> exercise.essential
                else -> exercise.group == filter
            }
        }.forEach { exercise ->
            MindGameCard(exercise, attempts.lastOrNull { it.exercise == exercise.id }, { onPlay(exercise.id) }, { onInfo(exercise.id) })
        }
        val plays = games.values.sumOf { it.plays }
        if (plays > 0) {
            Text(
                "${plural(plays, "arcade game", "arcade games")} played. Records are kept in the backup.",
                color = Muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(MIND_FOOTER, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

private fun groupIcon(group: String) = when (group) {
    "attention" -> Res.drawable.ic_target
    "memory" -> Res.drawable.ic_layers
    "reasoning" -> Res.drawable.ic_level
    "coordination" -> Res.drawable.ic_fitness
    "wellbeing" -> Res.drawable.ic_health
    else -> Res.drawable.ic_mind
}

/** A research-based exercise, drawn like the arcade games' cards. */
@Composable
private fun MindGameCard(exercise: MindExercise, last: MindAttempt?, onPlay: () -> Unit, onInfo: () -> Unit) {
    androidx.compose.material3.Surface(
        onClick = onPlay,
        shape = com.myself.app.ui.theme.CardShape,
        color = com.myself.app.ui.theme.Surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(68.dp).clip(RoundedCornerShape(22.dp)).background(Violet.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Icon(painterResource(groupIcon(exercise.group)), contentDescription = null, tint = Violet, modifier = Modifier.size(30.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(exercise.title, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                // How strong the evidence is lives behind the "i".
                Text(exercise.minutes, color = TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                if (last != null) {
                    Text("Last: ${englishMindDetail(last.detail)}", color = Violet, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            androidx.compose.material3.IconButton(onClick = onInfo, modifier = Modifier.size(40.dp)) {
                androidx.compose.material3.Icon(painterResource(MindRes.drawable.ic_info), contentDescription = "About ${exercise.title}", tint = TextSecondary)
            }
        }
    }
}

@Composable
fun MindInfo(exercise: MindExercise, attempts: List<MindAttempt>, onBack: () -> Unit) {
    val mine = attempts.filter { it.exercise == exercise.id }.takeLast(8)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(exercise.title, color = TextPrimary, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            CloseButton(onClick = onBack)
        }
        Text(evidenceLabel(exercise.evidence), color = Violet, style = MaterialTheme.typography.titleMedium)
        Text(exercise.trains, color = TextPrimary)
        Text(exercise.honest, color = TextSecondary)
        if (mine.isEmpty()) {
            Text("No sessions of this exercise yet.", color = Muted)
        } else {
            Text(exercise.metric, color = TextSecondary, style = MaterialTheme.typography.labelLarge)
            val scores = mine.map { it.score.toFloat() }
            GradientBars(
                values = chartScores(scores),
                labels = mine.map { "" },
                start = com.myself.app.ui.theme.LilacDeep,
                end = Violet,
                modifier = Modifier.fillMaxWidth(),
                valueText = { chartScoreLabel(it, scores) },
            )
            if (exercise.lowerBetter) Text("On this chart, lower is better.", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        Text("References", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        exercise.citations.forEach { cite ->
            Text(cite.text, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
        androidx.compose.material3.Surface(shape = RoundedCornerShape(20.dp), color = com.myself.app.ui.theme.SurfaceLow) {
            Text(MIND_DISCLAIMER, color = TextSecondary, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
        }
    }
}

fun sampleAttempts(): List<MindAttempt> = listOf(
    MindAttempt("schulte", "2026-11-09T10:00:00Z", 48.0, "48 s", 1),
    MindAttempt("schulte", "2026-11-10T10:00:00Z", 41.0, "41 s", 1),
    MindAttempt("nback", "2026-11-10T10:05:00Z", 2.0, "N 2 · 80%", 2),
)

private const val GAMES_PREFS = "mind_games"
private const val SOUND = "sound"

/** "Sound" in Mind → Games: on unless switched off. */
fun gamesSound(context: PlatformContext): Boolean =
    runCatching { gamesPrefs(context).getBoolean(SOUND, true) }.getOrDefault(true)

fun setGamesSound(context: PlatformContext, on: Boolean) {
    runCatching { gamesPrefs(context).edit().putBoolean(SOUND, on).apply() }
}

private fun gamesPrefs(context: PlatformContext) = context.preferences(GAMES_PREFS).also { migrateGamesPrefs(context, GAMES_PREFS, SOUND) }

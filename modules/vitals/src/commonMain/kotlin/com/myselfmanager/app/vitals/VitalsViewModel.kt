package com.myselfmanager.app.vitals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.currentTimeMillis
import com.myselfmanager.app.platform.minusDays
import com.myselfmanager.app.modules.ModuleController
import kotlinx.datetime.LocalDate

data class VitalsUi(
    val days: List<VitalsDay> = emptyList(),
    /** Last night's sleep, across midnight: a day only has its own side of it. */
    val nightHours: Double? = null,
    val selected: LocalDate = LisbonTime.today(),
    val detail: VitalsTopic? = null,
    val range: Int = 7,
    val loading: Boolean = true,
    val note: String? = null,
    /** What the phone's health store still needs before its days can be read. */
    val step: HealthStep? = null,
)

class VitalsViewModel(private val app: PlatformContext) : ViewModel(), ModuleController {
    private val _ui = MutableStateFlow(VitalsUi())
    val ui: StateFlow<VitalsUi> = _ui.asStateFlow()

    private var readAt = 0L

    init {
        refresh()
    }

    /** Health is on screen (its page or its card): read again, unless that was just done. */
    fun shown() {
        if (currentTimeMillis() - readAt > FRESH_MS) refresh()
    }

    /** Reads the days again: the phone's health store, then the server for what is not on the phone. */
    fun refresh() {
        readAt = currentTimeMillis()
        viewModelScope.launch {
            val today = LisbonTime.today()
            val dates = (29 downTo 0).map { today.minusDays(it.toLong()) }
            _ui.update { it.copy(loading = true, selected = it.selected, days = it.days.ifEmpty { dates.map(VitalsDay::empty) }) }
            val loaded = withContext(Dispatchers.IO) {
                runCatching { loadVitals(app, dates) }.getOrElse { error ->
                    VitalsLoad(dates.map(VitalsDay::empty), error.message ?: "Couldn't read the history.")
                }
            }
            val night = withContext(Dispatchers.IO) { runCatching { HealthServer.gateway(app).readNightSleepHours(today) }.getOrNull() }
            val step = withContext(Dispatchers.IO) { runCatching { HealthServer.gateway(app).stepToRead() }.getOrNull() }
            _ui.update {
                it.copy(
                    step = step,
                    days = loaded.days,
                    nightHours = night,
                    loading = false,
                    note = loaded.note,
                    selected = selectedAfter(it.selected, it.days, loaded.days),
                )
            }
        }
    }

    /** A backup was imported: the food log and workouts may have changed. */
    override fun reload() = refresh()

    fun select(date: LocalDate) {
        _ui.update { it.copy(selected = date) }
    }

    fun open(topic: VitalsTopic) {
        _ui.update { it.copy(detail = topic, range = 7) }
    }

    fun close() {
        _ui.update { it.copy(detail = null) }
    }

    fun setRange(days: Int) {
        _ui.update { it.copy(range = days) }
    }

    private companion object {
        const val FRESH_MS = 60_000L
    }
}

/** The day [selected] among [before]'s once [now]'s are in: on the latest it stays on the latest, when another has begun. */
internal fun selectedAfter(selected: LocalDate, before: List<VitalsDay>, now: List<VitalsDay>): LocalDate =
    if (selected == before.lastOrNull()?.date || now.none { it.date == selected }) now.lastOrNull()?.date ?: selected else selected

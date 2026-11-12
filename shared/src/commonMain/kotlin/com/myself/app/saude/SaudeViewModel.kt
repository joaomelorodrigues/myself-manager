package com.myself.app.saude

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
import com.myself.app.export.LisbonTime
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.minusDays
import kotlinx.datetime.LocalDate

data class SaudeUi(
    val days: List<SaudeDay> = emptyList(),
    val selected: LocalDate = LisbonTime.today(),
    val detail: SaudeTopic? = null,
    val range: Int = 7,
    val loading: Boolean = true,
    val note: String? = null,
)

class SaudeViewModel(private val app: PlatformContext) : ViewModel() {
    private val _ui = MutableStateFlow(SaudeUi())
    val ui: StateFlow<SaudeUi> = _ui.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val today = LisbonTime.today()
            val dates = (29 downTo 0).map { today.minusDays(it.toLong()) }
            _ui.update { it.copy(loading = true, selected = it.selected, days = it.days.ifEmpty { dates.map(SaudeDay::empty) }) }
            val loaded = withContext(Dispatchers.IO) {
                runCatching { loadSaude(app, dates) }.getOrElse { error ->
                    SaudeLoad(dates.map(SaudeDay::empty), error.message ?: "Não consegui ler o histórico.")
                }
            }
            _ui.update {
                it.copy(
                    days = loaded.days,
                    loading = false,
                    note = loaded.note,
                    selected = it.selected.coerceInWindow(loaded.days),
                )
            }
        }
    }

    fun select(date: LocalDate) {
        _ui.update { it.copy(selected = date) }
    }

    fun open(topic: SaudeTopic) {
        _ui.update { it.copy(detail = topic, range = 7) }
    }

    fun close() {
        _ui.update { it.copy(detail = null) }
    }

    fun setRange(days: Int) {
        _ui.update { it.copy(range = days) }
    }

    private fun LocalDate.coerceInWindow(days: List<SaudeDay>): LocalDate {
        if (days.isEmpty()) return this
        if (days.any { it.date == this }) return this
        return days.last().date
    }
}

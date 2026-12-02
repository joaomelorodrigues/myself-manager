package com.myself.app.vitals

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

data class VitalsUi(
    val days: List<VitalsDay> = emptyList(),
    val selected: LocalDate = LisbonTime.today(),
    val detail: VitalsTopic? = null,
    val range: Int = 7,
    val loading: Boolean = true,
    val note: String? = null,
)

class VitalsViewModel(private val app: PlatformContext) : ViewModel() {
    private val _ui = MutableStateFlow(VitalsUi())
    val ui: StateFlow<VitalsUi> = _ui.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val today = LisbonTime.today()
            val dates = (29 downTo 0).map { today.minusDays(it.toLong()) }
            _ui.update { it.copy(loading = true, selected = it.selected, days = it.days.ifEmpty { dates.map(VitalsDay::empty) }) }
            val loaded = withContext(Dispatchers.IO) {
                runCatching { loadVitals(app, dates) }.getOrElse { error ->
                    VitalsLoad(dates.map(VitalsDay::empty), error.message ?: "Não consegui ler o histórico.")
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

    fun open(topic: VitalsTopic) {
        _ui.update { it.copy(detail = topic, range = 7) }
    }

    fun close() {
        _ui.update { it.copy(detail = null) }
    }

    fun setRange(days: Int) {
        _ui.update { it.copy(range = days) }
    }

    private fun LocalDate.coerceInWindow(days: List<VitalsDay>): LocalDate {
        if (days.isEmpty()) return this
        if (days.any { it.date == this }) return this
        return days.last().date
    }
}

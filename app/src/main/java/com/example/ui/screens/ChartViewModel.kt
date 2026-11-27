package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.PokeVaultRepository
import com.example.domain.model.ChartPoint
import com.example.domain.model.ChartRange
import com.example.domain.model.DisplayCurrency
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class ChartUiState(
    val selectedRange: ChartRange = ChartRange.D30,
    val points: List<ChartPoint> = emptyList(),
    val selectedPointIndex: Int? = null,
    val preferredCurrency: DisplayCurrency = DisplayCurrency.PLN
)

class ChartViewModel(
    private val repository: PokeVaultRepository
) : ViewModel() {

    private val rangeFlow = MutableStateFlow(ChartRange.D30)
    private val selectedIndexFlow = MutableStateFlow<Int?>(null)

    val uiState: StateFlow<ChartUiState> = combine(
        repository.observeChartPoints(),
        rangeFlow,
        selectedIndexFlow,
        repository.prefsFlow
    ) { allPoints, range, selectedIdx, prefs ->
        val filtered = filterByRange(allPoints, range)
        val clampedIdx = selectedIdx?.takeIf { it in filtered.indices } ?: filtered.lastIndex.takeIf { it >= 0 }
        ChartUiState(
            selectedRange = range,
            points = filtered,
            selectedPointIndex = clampedIdx,
            preferredCurrency = prefs.preferredCurrency
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ChartUiState()
    )

    fun selectRange(range: ChartRange) {
        rangeFlow.value = range
        selectedIndexFlow.value = null
    }

    fun selectPoint(index: Int?) {
        selectedIndexFlow.value = index
    }

    fun toggleCurrency() {
        viewModelScope.launch {
            val next = if (uiState.value.preferredCurrency == DisplayCurrency.PLN) {
                DisplayCurrency.EUR
            } else {
                DisplayCurrency.PLN
            }
            repository.setPreferredCurrency(next)
        }
    }

    private fun filterByRange(points: List<ChartPoint>, range: ChartRange): List<ChartPoint> {
        val days = range.days ?: return points
        if (points.isEmpty()) return points
        val cutoff = LocalDate.now().minusDays(days.toLong())
        val formatter = DateTimeFormatter.ISO_LOCAL_DATE
        val filtered = points.filter { point ->
            val date = runCatching { LocalDate.parse(point.dateKey, formatter) }.getOrNull()
            date == null || !date.isBefore(cutoff)
        }
        return if (filtered.isEmpty()) listOf(points.last()) else filtered
    }

    class Factory(private val repository: PokeVaultRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ChartViewModel(repository) as T
        }
    }
}

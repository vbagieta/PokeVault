package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.PokeVaultRepository
import com.example.domain.model.ChartPoint
import com.example.domain.model.ChartRange
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class ChartMetric(val label: String) {
    VALUE_PLN("Wartość"),
    CARD_COUNT("Liczba sztuk")
}

data class ChartUiState(
    val selectedRange: ChartRange = ChartRange.D30,
    val selectedMetric: ChartMetric = ChartMetric.VALUE_PLN,
    val points: List<ChartPoint> = emptyList(),
    val selectedPointIndex: Int? = null
)

class ChartViewModel(
    private val repository: PokeVaultRepository
) : ViewModel() {

    private val rangeFlow = MutableStateFlow(ChartRange.D30)
    private val metricFlow = MutableStateFlow(ChartMetric.VALUE_PLN)
    private val selectedIndexFlow = MutableStateFlow<Int?>(null)

    val uiState: StateFlow<ChartUiState> = combine(
        repository.observeChartPoints(),
        rangeFlow,
        metricFlow,
        selectedIndexFlow
    ) { allPoints, range, metric, selectedIdx ->
        val filtered = filterByRange(allPoints, range)
        val clampedIdx = selectedIdx?.takeIf { it in filtered.indices } ?: filtered.lastIndex.takeIf { it >= 0 }
        ChartUiState(
            selectedRange = range,
            selectedMetric = metric,
            points = filtered,
            selectedPointIndex = clampedIdx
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

    fun selectMetric(metric: ChartMetric) {
        metricFlow.value = metric
    }

    fun selectPoint(index: Int?) {
        selectedIndexFlow.value = index
    }

    fun deleteSnapshot(dateKey: String) {
        if (dateKey == LocalDate.now().toString()) return
        viewModelScope.launch {
            repository.deleteSnapshot(dateKey)
            selectedIndexFlow.value = null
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

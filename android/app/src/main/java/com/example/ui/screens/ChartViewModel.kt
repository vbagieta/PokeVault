package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.CardCatalogEntity
import com.example.data.local.SealedProductEntity
import com.example.data.repository.PokeVaultRepository
import com.example.domain.model.CardVariant
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.ChartPoint
import com.example.domain.model.ChartRange
import com.example.domain.model.GroupedCollectionCard
import com.example.domain.model.GroupedCollectionSealed
import com.example.domain.model.ItemPriceTrend
import com.example.domain.model.MarketPriceSource
import com.example.domain.model.effectiveUnitPricePln
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class ChartMetric(val label: String) {
    VALUE_PLN("Wartość"),
    CARD_COUNT("Liczba sztuk")
}

data class TopValuedCollectionItem(
    val key: String,
    val name: String,
    val pricePln: Double,
    val priceTrend: ItemPriceTrend?,
    val card: CardCatalogEntity? = null,
    val sealed: SealedProductEntity? = null
)

data class ChartUiState(
    val selectedRange: ChartRange = ChartRange.D30,
    val selectedMetric: ChartMetric = ChartMetric.VALUE_PLN,
    val points: List<ChartPoint> = emptyList(),
    val selectedPointIndex: Int? = null,
    val topExpensiveItems: List<TopValuedCollectionItem> = emptyList()
)

class ChartViewModel(
    private val repository: PokeVaultRepository
) : ViewModel() {

    private val rangeFlow = MutableStateFlow(ChartRange.D30)
    private val metricFlow = MutableStateFlow(ChartMetric.VALUE_PLN)
    private val selectedIndexFlow = MutableStateFlow<Int?>(null)

    private val topItemsFlow = combine(
        repository.observeGroupedCollection(),
        repository.observeGroupedSealedCollection(),
        repository.prefsFlow,
        repository.observeItemPriceTrends()
    ) { groupedCards, groupedSealed, prefs, trends ->
        val priceType = runCatching { CardmarketPriceType.valueOf(prefs.priceMetricMode) }
            .getOrDefault(CardmarketPriceType.AVG)
        val priceSource = MarketPriceSource.fromRaw(prefs.priceSourceMode)
        buildTopExpensiveItems(
            cards = groupedCards,
            sealedItems = groupedSealed,
            eurPlnRate = prefs.eurPlnRate,
            usdPlnRate = prefs.usdPlnRate,
            priceType = priceType,
            priceSource = priceSource,
            trends = trends
        )
    }

    val uiState: StateFlow<ChartUiState> = combine(
        repository.observeChartPoints(),
        rangeFlow,
        metricFlow,
        selectedIndexFlow,
        topItemsFlow
    ) { allPoints, range, metric, selectedIdx, topItems ->
        val filtered = filterByRange(allPoints, range)
        val clampedIdx = selectedIdx?.takeIf { it in filtered.indices } ?: filtered.lastIndex.takeIf { it >= 0 }
        ChartUiState(
            selectedRange = range,
            selectedMetric = metric,
            points = filtered,
            selectedPointIndex = clampedIdx,
            topExpensiveItems = topItems
        )
    }.flowOn(Dispatchers.Default).stateIn(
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

    fun deleteSnapshot(dateKey: String) {
        if (dateKey == LocalDate.now().toString()) return
        viewModelScope.launch {
            repository.deleteSnapshot(dateKey)
            selectedIndexFlow.value = null
        }
    }

    private fun buildTopExpensiveItems(
        cards: List<GroupedCollectionCard>,
        sealedItems: List<GroupedCollectionSealed>,
        eurPlnRate: Double,
        usdPlnRate: Double,
        priceType: CardmarketPriceType,
        priceSource: MarketPriceSource,
        trends: Map<String, ItemPriceTrend>
    ): List<TopValuedCollectionItem> {
        val combined = ArrayList<TopValuedCollectionItem>(cards.size + sealedItems.size)
        for (grouped in cards) {
            var bestPrice = 0.0
            var bestVariant = CardVariant.NORMAL
            for (entry in grouped.entries) {
                val variant = runCatching { CardVariant.valueOf(entry.item.variant) }
                    .getOrDefault(CardVariant.NORMAL)
                val unit = grouped.card.effectiveUnitPricePln(
                    variant = variant,
                    eurPlnRate = eurPlnRate,
                    priceType = priceType,
                    usdPlnRate = usdPlnRate,
                    priceSource = priceSource
                ) ?: 0.0
                if (unit > bestPrice) {
                    bestPrice = unit
                    bestVariant = variant
                }
            }
            if (bestPrice > 0.0) {
                val isHolo = bestVariant == CardVariant.HOLO ||
                    bestVariant == CardVariant.REVERSE_HOLO ||
                    bestVariant == CardVariant.FIRST_EDITION
                val trend = if (isHolo) {
                    trends[ItemPriceTrend.holoCardKey(grouped.card.cardId)]
                        ?: trends[ItemPriceTrend.key("card", grouped.card.cardId)]
                } else {
                    trends[ItemPriceTrend.key("card", grouped.card.cardId)]
                }
                combined.add(
                    TopValuedCollectionItem(
                        key = "card_${grouped.card.cardId}",
                        name = grouped.card.name,
                        pricePln = bestPrice,
                        priceTrend = trend,
                        card = grouped.card
                    )
                )
            }
        }
        for (grouped in sealedItems) {
            val unit = grouped.sealed.effectiveUnitPricePln(
                eurPlnRate = eurPlnRate,
                priceType = priceType,
                usdPlnRate = usdPlnRate,
                priceSource = priceSource
            ) ?: 0.0
            if (unit > 0.0) {
                combined.add(
                    TopValuedCollectionItem(
                        key = "sealed_${grouped.sealed.sealedId}",
                        name = grouped.sealed.name,
                        pricePln = unit,
                        priceTrend = trends[ItemPriceTrend.key("sealed", grouped.sealed.sealedId)],
                        sealed = grouped.sealed
                    )
                )
            }
        }
        return combined.sortedByDescending { it.pricePln }.take(10)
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

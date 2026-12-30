package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionItemEntity
import com.example.data.local.SealedCollectionItemEntity
import com.example.data.local.SealedProductEntity
import com.example.data.repository.PokeVaultRepository
import com.example.domain.model.CardCondition
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.CardVariant
import com.example.domain.model.GroupedCollectionCard
import com.example.domain.model.GroupedCollectionSealed
import com.example.domain.model.ItemPriceTrend
import com.example.domain.model.PortfolioSummary
import com.example.domain.model.cardLanguage
import com.example.domain.model.effectiveUnitPricePln
import com.example.domain.model.normalizedRarityBucket
import com.example.domain.model.rarityDisplayPriority
import com.example.ui.util.CardSortUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class CollectionLanguageFilter(val label: String) {
    ALL("Wszystkie"),
    EN("EN"),
    JA("JP"),
    ZH("ZH")
}

sealed interface CollectionCardsFilter {
    val label: String

    data object All : CollectionCardsFilter {
        override val label: String = "Wszystkie"
    }

    data class Rarity(val rarityName: String) : CollectionCardsFilter {
        override val label: String = rarityName
    }

    data object Duplicates : CollectionCardsFilter {
        override val label: String = "Duplikaty"
    }
}

enum class CollectionContentTab {
    CARDS,
    SEALED
}

enum class CollectionCardsSort(val label: String, val shortLabel: String) {
    DEFAULT("Ostatnio dodane", "Ostatnie"),
    PRICE_DESC("Cena ↓", "Cena ↓"),
    PRICE_ASC("Cena ↑", "Cena ↑"),
    TREND_DESC("Trend ↑", "Trend ↑"),
    TREND_ASC("Trend ↓", "Trend ↓"),
    RARITY_DESC("Rzadkość ↓", "Rzadkość ↓"),
    RARITY_ASC("Rzadkość ↑", "Rzadkość ↑"),
    NUMBER("Numer karty", "Numer")
}

enum class CollectionSealedSort(val label: String, val shortLabel: String) {
    DEFAULT("Ostatnio dodane", "Ostatnie"),
    PRICE_DESC("Cena ↓", "Cena ↓"),
    PRICE_ASC("Cena ↑", "Cena ↑"),
    TREND_DESC("Trend ↑", "Trend ↑"),
    TREND_ASC("Trend ↓", "Trend ↓")
}

data class CollectionUiState(
    val summary: PortfolioSummary = PortfolioSummary(),
    val selectedTab: CollectionContentTab = CollectionContentTab.CARDS,
    val cards: List<GroupedCollectionCard> = emptyList(),
    val allCards: List<GroupedCollectionCard> = emptyList(),
    val sealedItems: List<GroupedCollectionSealed> = emptyList(),
    val allSealedItems: List<GroupedCollectionSealed> = emptyList(),
    val availableLanguages: List<CardLanguage> = CardLanguage.entries,
    val languageFilter: CollectionLanguageFilter = CollectionLanguageFilter.ALL,
    val availableFilters: List<CollectionCardsFilter> = listOf(CollectionCardsFilter.All),
    val cardsFilter: CollectionCardsFilter = CollectionCardsFilter.All,
    val cardsSort: CollectionCardsSort = CollectionCardsSort.DEFAULT,
    val sealedSort: CollectionSealedSort = CollectionSealedSort.DEFAULT,
    val defaultCardsSort: CollectionCardsSort = CollectionCardsSort.DEFAULT,
    val defaultSealedSort: CollectionSealedSort = CollectionSealedSort.DEFAULT,
    val isSearchVisible: Boolean = false,
    val searchQuery: String = "",
    val selectedCardId: String? = null,
    val cardToAdd: CardCatalogEntity? = null,
    val editingEntry: CollectionItemEntity? = null,
    val selectedSealedId: String? = null,
    val sealedToAdd: SealedProductEntity? = null,
    val editingSealedEntry: SealedCollectionItemEntity? = null,
    val emptySpotlightCard: CardCatalogEntity? = null,
    val hasDatabaseData: Boolean = false,
    val isLoaded: Boolean = false,
    val customSets: List<com.example.data.local.CustomSetEntry> = emptyList(),
    val priceType: CardmarketPriceType = CardmarketPriceType.AVG,
    val usdPlnRate: Double = 4.10,
    val priceSource: com.example.domain.model.MarketPriceSource = com.example.domain.model.MarketPriceSource.CARDMARKET,
    val priceTrends: Map<String, ItemPriceTrend> = emptyMap(),
    val alternativeCollectionView: Boolean = false,
    val hideCardNumberInCollection: Boolean = true,
    val defaultGridColumns: Int = 2,
    val forceEmptyPreviewMode: String = "none"
) {
    val hasAnyCards: Boolean get() = allCards.isNotEmpty() || allSealedItems.isNotEmpty()
    val hasBothCardsAndSealed: Boolean get() = allCards.isNotEmpty() && allSealedItems.isNotEmpty()
}

class CollectionViewModel(
    private val repository: PokeVaultRepository
) : ViewModel() {

    private val selectedTabFlow = MutableStateFlow(CollectionContentTab.CARDS)
    private val selectedCardId = MutableStateFlow<String?>(null)
    private val cardToAddFlow = MutableStateFlow<CardCatalogEntity?>(null)
    private val editingEntry = MutableStateFlow<CollectionItemEntity?>(null)
    private val selectedSealedIdFlow = MutableStateFlow<String?>(null)
    private val sealedToAddFlow = MutableStateFlow<SealedProductEntity?>(null)
    private val editingSealedEntryFlow = MutableStateFlow<SealedCollectionItemEntity?>(null)
    private val languageFilterFlow = MutableStateFlow(CollectionLanguageFilter.ALL)
    private val cardsFilterFlow = MutableStateFlow<CollectionCardsFilter>(CollectionCardsFilter.All)
    private val cardsSortFlow = MutableStateFlow<CollectionCardsSort?>(null)
    private val sealedSortFlow = MutableStateFlow<CollectionSealedSort?>(null)
    private val searchVisibleFlow = MutableStateFlow(false)
    private val searchQueryFlow = MutableStateFlow("")

    private data class SealedCollectionSlice(
        val selectedTab: CollectionContentTab,
        val allSealed: List<GroupedCollectionSealed>,
        val selectedSealedId: String?,
        val sealedToAdd: SealedProductEntity?,
        val editingSealedEntry: SealedCollectionItemEntity?,
        val isSearchVisible: Boolean,
        val searchQuery: String,
        val priceTrends: Map<String, ItemPriceTrend>
    )

    private val sealedSliceFlow = combine(
        selectedTabFlow,
        repository.observeGroupedSealedCollection(),
        selectedSealedIdFlow,
        sealedToAddFlow,
        editingSealedEntryFlow,
        searchVisibleFlow,
        searchQueryFlow,
        repository.observeItemPriceTrends()
    ) { values ->
        val tab = values[0] as CollectionContentTab
        @Suppress("UNCHECKED_CAST")
        val allSealed = values[1] as List<GroupedCollectionSealed>
        val selSealedId = values[2] as String?
        val addSealed = values[3] as SealedProductEntity?
        val editSealed = values[4] as SealedCollectionItemEntity?
        val isSearchVisible = values[5] as Boolean
        val searchQuery = values[6] as String
        @Suppress("UNCHECKED_CAST")
        val trends = values[7] as Map<String, ItemPriceTrend>
        SealedCollectionSlice(
            selectedTab = tab,
            allSealed = allSealed,
            selectedSealedId = selSealedId,
            sealedToAdd = addSealed,
            editingSealedEntry = editSealed,
            isSearchVisible = isSearchVisible,
            searchQuery = searchQuery,
            priceTrends = trends
        )
    }

    init {
        viewModelScope.launch {
            repository.ensureEmptySpotlightCardPicked()
        }
        viewModelScope.launch {
            repository.prefsFlow.collect { prefs ->
                if (prefs.forceEmptyCollectionPreview == "empty_vault") {
                    repository.ensureEmptySpotlightCardPicked(forceEvenIfOwned = true)
                }
            }
        }
    }

    val uiState: StateFlow<CollectionUiState> = combine(
        repository.observePortfolioSummary(),
        repository.observeGroupedCollection(),
        repository.prefsFlow,
        selectedCardId,
        cardToAddFlow,
        editingEntry,
        repository.emptySpotlightCard,
        languageFilterFlow,
        cardsFilterFlow,
        cardsSortFlow,
        sealedSortFlow,
        sealedSliceFlow
    ) { values ->
        val summary = values[0] as PortfolioSummary
        @Suppress("UNCHECKED_CAST")
        val allCards = values[1] as List<GroupedCollectionCard>
        val prefs = values[2] as com.example.data.local.VaultPrefsSnapshot
        val selId = values[3] as String?
        val addCard = values[4] as CardCatalogEntity?
        val editItem = values[5] as CollectionItemEntity?
        val spotlight = values[6] as CardCatalogEntity?
        val langFilter = values[7] as CollectionLanguageFilter
        val filter = values[8] as CollectionCardsFilter
        val manualSort = values[9] as CollectionCardsSort?
        val defaultCardsSort = runCatching {
            CollectionCardsSort.valueOf(prefs.defaultCollectionSort)
        }.getOrDefault(CollectionCardsSort.DEFAULT)
        val sort = manualSort ?: defaultCardsSort
        val manualSealedSort = values[10] as CollectionSealedSort?
        val defaultSealedSort = runCatching {
            CollectionSealedSort.valueOf(prefs.defaultCollectionSealedSort)
        }.getOrDefault(CollectionSealedSort.DEFAULT)
        val sealedSort = manualSealedSort ?: defaultSealedSort
        val sealedSlice = values[11] as SealedCollectionSlice

        val effectiveTab = when {
            allCards.isEmpty() && sealedSlice.allSealed.isNotEmpty() -> CollectionContentTab.SEALED
            sealedSlice.allSealed.isEmpty() -> CollectionContentTab.CARDS
            else -> sealedSlice.selectedTab
        }

        val presentLanguagesSet = if (effectiveTab == CollectionContentTab.SEALED) {
            sealedSlice.allSealed.mapTo(mutableSetOf()) { it.sealed.cardLanguage() }
        } else {
            allCards.mapTo(mutableSetOf()) { it.card.cardLanguage() }
        }
        val availableLanguages = CardLanguage.entries.filter { it in presentLanguagesSet }
        val effectiveLanguageFilter = if (
            availableLanguages.size <= 1 || !isFilterAllowedForLanguages(langFilter, availableLanguages)
        ) {
            CollectionLanguageFilter.ALL
        } else {
            langFilter
        }

        val availableFilters = buildAvailableCollectionFilters(
            cards = allCards,
            languageFilter = effectiveLanguageFilter,
            customRarityOrder = prefs.customRarityOrder
        )
        val effectiveFilter = if (filter in availableFilters) filter else CollectionCardsFilter.All

        val priceType = runCatching { CardmarketPriceType.valueOf(prefs.priceMetricMode) }
            .getOrDefault(CardmarketPriceType.AVG)
        val priceSource = com.example.domain.model.MarketPriceSource.fromRaw(prefs.priceSourceMode)
        val usdPlnRate = prefs.usdPlnRate
        val filteredAndSorted = applyCollectionFilterAndSort(
            cards = allCards,
            filter = effectiveFilter,
            sort = sort,
            languageFilter = effectiveLanguageFilter,
            query = sealedSlice.searchQuery,
            eurPlnRate = summary.eurPlnRate,
            customRarityOrder = prefs.customRarityOrder,
            priceType = priceType,
            priceTrends = sealedSlice.priceTrends,
            usdPlnRate = usdPlnRate,
            priceSource = priceSource
        )

        val cleanQuery = sealedSlice.searchQuery.trim().lowercase()
        val filteredSealed = sealedSlice.allSealed.filter { grouped ->
            val matchesLang = when (effectiveLanguageFilter) {
                CollectionLanguageFilter.ALL -> true
                CollectionLanguageFilter.EN -> grouped.sealed.cardLanguage() == CardLanguage.ENGLISH
                CollectionLanguageFilter.JA -> grouped.sealed.cardLanguage() == CardLanguage.JAPANESE
                CollectionLanguageFilter.ZH -> grouped.sealed.cardLanguage() == CardLanguage.CHINESE
            }
            val matchesQuery = cleanQuery.isEmpty() ||
                grouped.sealed.name.lowercase().contains(cleanQuery) ||
                grouped.sealed.sealedId.lowercase().contains(cleanQuery) ||
                grouped.sealed.setCode.lowercase().contains(cleanQuery) ||
                grouped.sealed.setName.lowercase().contains(cleanQuery)
            matchesLang && matchesQuery
        }
        val sortedSealed = when (sealedSort) {
            CollectionSealedSort.DEFAULT -> filteredSealed.sortedBy {
                it.sealed.effectiveUnitPricePln(prefs.eurPlnRate, priceType, usdPlnRate, priceSource)?.takeIf { p -> p > 0.0 } == null
            }
            CollectionSealedSort.PRICE_DESC -> filteredSealed.sortedWith { a, b ->
                val pa = a.sealed.effectiveUnitPricePln(prefs.eurPlnRate, priceType, usdPlnRate, priceSource)?.takeIf { it > 0.0 }
                val pb = b.sealed.effectiveUnitPricePln(prefs.eurPlnRate, priceType, usdPlnRate, priceSource)?.takeIf { it > 0.0 }
                when {
                    pa == null && pb == null -> 0
                    pa == null -> 1
                    pb == null -> -1
                    else -> pb.compareTo(pa)
                }
            }
            CollectionSealedSort.PRICE_ASC -> filteredSealed.sortedWith { a, b ->
                val pa = a.sealed.effectiveUnitPricePln(prefs.eurPlnRate, priceType, usdPlnRate, priceSource)?.takeIf { it > 0.0 }
                val pb = b.sealed.effectiveUnitPricePln(prefs.eurPlnRate, priceType, usdPlnRate, priceSource)?.takeIf { it > 0.0 }
                when {
                    pa == null && pb == null -> 0
                    pa == null -> 1
                    pb == null -> -1
                    else -> pa.compareTo(pb)
                }
            }
            CollectionSealedSort.TREND_DESC -> filteredSealed.sortedWith { a, b ->
                val ta = sealedSlice.priceTrends[ItemPriceTrend.key("sealed", a.sealed.sealedId)]
                val tb = sealedSlice.priceTrends[ItemPriceTrend.key("sealed", b.sealed.sealedId)]
                CardSortUtils.compareByTrendDesc(ta, tb) { a.sealed.name.compareTo(b.sealed.name, ignoreCase = true) }
            }
            CollectionSealedSort.TREND_ASC -> filteredSealed.sortedWith { a, b ->
                val ta = sealedSlice.priceTrends[ItemPriceTrend.key("sealed", a.sealed.sealedId)]
                val tb = sealedSlice.priceTrends[ItemPriceTrend.key("sealed", b.sealed.sealedId)]
                CardSortUtils.compareByTrendAsc(ta, tb) { a.sealed.name.compareTo(b.sealed.name, ignoreCase = true) }
            }
        }

        CollectionUiState(
            summary = summary,
            selectedTab = effectiveTab,
            cards = filteredAndSorted,
            allCards = allCards,
            sealedItems = sortedSealed,
            allSealedItems = sealedSlice.allSealed,
            availableLanguages = availableLanguages,
            languageFilter = effectiveLanguageFilter,
            availableFilters = availableFilters,
            cardsFilter = effectiveFilter,
            cardsSort = sort,
            sealedSort = sealedSort,
            defaultCardsSort = defaultCardsSort,
            defaultSealedSort = defaultSealedSort,
            isSearchVisible = sealedSlice.isSearchVisible,
            searchQuery = sealedSlice.searchQuery,
            selectedCardId = selId,
            cardToAdd = addCard,
            editingEntry = editItem,
            selectedSealedId = sealedSlice.selectedSealedId,
            sealedToAdd = sealedSlice.sealedToAdd,
            editingSealedEntry = sealedSlice.editingSealedEntry,
            emptySpotlightCard = spotlight,
            hasDatabaseData = prefs.databaseImported || prefs.installedModules.isNotEmpty(),
            isLoaded = true,
            customSets = prefs.customSets,
            priceType = priceType,
            usdPlnRate = usdPlnRate,
            priceSource = priceSource,
            priceTrends = sealedSlice.priceTrends,
            alternativeCollectionView = prefs.alternativeCollectionView,
            hideCardNumberInCollection = prefs.hideCardNumberInCollection,
            defaultGridColumns = prefs.defaultGridColumns,
            forceEmptyPreviewMode = prefs.forceEmptyCollectionPreview
        )
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CollectionUiState()
    )

    fun selectTab(tab: CollectionContentTab) {
        selectedTabFlow.value = tab
    }

    fun setLanguageFilter(filter: CollectionLanguageFilter) {
        languageFilterFlow.value = filter
    }

    fun setCardsFilter(filter: CollectionCardsFilter) {
        cardsFilterFlow.value = filter
    }

    fun setCardsSort(sort: CollectionCardsSort) {
        cardsSortFlow.value = sort
    }

    fun setSealedSort(sort: CollectionSealedSort) {
        sealedSortFlow.value = sort
    }

    fun setDefaultGridColumns(columns: Int) {
        viewModelScope.launch {
            repository.setDefaultGridColumns(columns)
        }
    }

    fun setSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun resetFiltersAndSort() {
        languageFilterFlow.value = CollectionLanguageFilter.ALL
        cardsFilterFlow.value = CollectionCardsFilter.All
        cardsSortFlow.value = null
        sealedSortFlow.value = null
        searchVisibleFlow.value = false
        searchQueryFlow.value = ""
    }

    fun selectCard(cardId: String?) {
        selectedCardId.value = cardId
        if (cardId == null) {
            cardToAddFlow.value = null
            editingEntry.value = null
        } else {
            val card = uiState.value.allCards.firstOrNull { it.card.cardId == cardId }?.card
            if (card != null) {
                viewModelScope.launch {
                    repository.refreshPriceForCard(card, force = false)
                }
            }
        }
    }

    fun refreshCardPrice(card: CardCatalogEntity) {
        viewModelScope.launch {
            repository.refreshPriceForCard(card, force = true)
        }
    }

    fun setManualCardPrice(cardId: String, pricePln: Double?) {
        viewModelScope.launch {
            repository.setManualCardPricePln(cardId, pricePln)
        }
    }

    fun refreshSealedPrice(sealed: SealedProductEntity) {
        viewModelScope.launch {
            repository.refreshPriceForSealed(sealed, force = true)
        }
    }

    fun setManualSealedPrice(sealedId: String, pricePln: Double?) {
        viewModelScope.launch {
            repository.setManualSealedPricePln(sealedId, pricePln)
        }
    }

    fun startAddCard(card: CardCatalogEntity) {
        cardToAddFlow.value = card
    }

    fun dismissAddCard() {
        cardToAddFlow.value = null
    }

    fun confirmAddCard(
        card: CardCatalogEntity,
        variant: CardVariant,
        condition: CardCondition,
        quantity: Int,
        purchasePricePln: Double = 0.0
    ) {
        viewModelScope.launch {
            repository.addCardToCollection(
                card = card,
                variant = variant,
                condition = condition,
                quantity = quantity,
                purchasePricePln = purchasePricePln
            )
            cardToAddFlow.value = null
        }
    }

    fun startEditingEntry(entry: CollectionItemEntity?) {
        editingEntry.value = entry
    }

    fun updateEntry(
        entryId: Long,
        variant: CardVariant,
        condition: CardCondition,
        quantity: Int,
        purchasePricePln: Double? = null
    ) {
        viewModelScope.launch {
            repository.updateCollectionEntry(entryId, variant, condition, quantity, purchasePricePln)
            editingEntry.value = null
        }
    }

    fun deleteEntry(entryId: Long) {
        viewModelScope.launch {
            repository.deleteCollectionEntry(entryId)
            val remainingForSelected = uiState.value.allCards
                .firstOrNull { it.card.cardId == selectedCardId.value }
                ?.entries?.count { it.item.id != entryId } ?: 0
            if (remainingForSelected == 0) {
                selectedCardId.value = null
            }
        }
    }

    fun selectSealed(sealedId: String?) {
        selectedSealedIdFlow.value = sealedId
        if (sealedId == null) {
            sealedToAddFlow.value = null
            editingSealedEntryFlow.value = null
        }
    }

    fun startAddSealed(sealed: SealedProductEntity) {
        sealedToAddFlow.value = sealed
    }

    fun dismissAddSealed() {
        sealedToAddFlow.value = null
    }

    fun confirmAddSealed(
        sealed: SealedProductEntity,
        condition: CardCondition,
        quantity: Int,
        purchasePricePln: Double = 0.0
    ) {
        viewModelScope.launch {
            repository.addSealedToCollection(
                sealed = sealed,
                condition = condition,
                quantity = quantity,
                purchasePricePln = purchasePricePln
            )
            sealedToAddFlow.value = null
        }
    }

    fun startEditingSealedEntry(entry: SealedCollectionItemEntity?) {
        editingSealedEntryFlow.value = entry
    }

    fun updateSealedEntry(
        entryId: Long,
        condition: CardCondition,
        quantity: Int,
        purchasePricePln: Double? = null
    ) {
        viewModelScope.launch {
            repository.updateSealedCollectionEntry(entryId, condition, quantity, purchasePricePln)
            editingSealedEntryFlow.value = null
        }
    }

    fun deleteSealedEntry(entryId: Long) {
        viewModelScope.launch {
            repository.deleteSealedCollectionEntry(entryId)
            val remaining = uiState.value.allSealedItems
                .firstOrNull { it.sealed.sealedId == selectedSealedIdFlow.value }
                ?.entries?.count { it.id != entryId } ?: 0
            if (remaining == 0) {
                selectedSealedIdFlow.value = null
            }
        }
    }

    fun addCustomCard(
        context: Context,
        name: String,
        setName: String,
        number: String,
        imageUri: Uri?,
        cardmarketId: Long?,
        manualPricePln: Double?,
        purchasePricePln: Double?,
        language: String = "en",
        variant: CardVariant = CardVariant.NORMAL,
        rarity: String = "Custom",
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.addCustomCardToCollection(
                context = context,
                name = name,
                setName = setName,
                number = number,
                imageUri = imageUri,
                cardmarketId = cardmarketId,
                manualPricePln = manualPricePln,
                purchasePricePln = purchasePricePln,
                language = language,
                variant = variant,
                rarity = rarity
            )
            onComplete()
        }
    }

    fun addCustomProduct(
        context: Context,
        name: String,
        setName: String,
        imageUri: Uri?,
        cardmarketId: Long?,
        manualPricePln: Double?,
        purchasePricePln: Double?,
        language: String = "en",
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.addCustomProductToCollection(
                context = context,
                name = name,
                setName = setName,
                imageUri = imageUri,
                cardmarketId = cardmarketId,
                manualPricePln = manualPricePln,
                purchasePricePln = purchasePricePln,
                language = language
            )
            onComplete()
        }
    }

    fun updateCustomCard(
        context: Context,
        existingCard: CardCatalogEntity,
        name: String,
        setName: String,
        number: String,
        imageUri: Uri?,
        cardmarketId: Long?,
        manualPricePln: Double?,
        language: String,
        rarity: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.updateCustomCard(
                context = context,
                existingCard = existingCard,
                name = name,
                setName = setName,
                number = number,
                imageUri = imageUri,
                cardmarketId = cardmarketId,
                manualPricePln = manualPricePln,
                language = language,
                rarity = rarity
            )
            onComplete()
        }
    }

    fun updateCustomProduct(
        context: Context,
        existingSealed: SealedProductEntity,
        name: String,
        setName: String,
        imageUri: Uri?,
        cardmarketId: Long?,
        manualPricePln: Double?,
        language: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.updateCustomProduct(
                context = context,
                existingSealed = existingSealed,
                name = name,
                setName = setName,
                imageUri = imageUri,
                cardmarketId = cardmarketId,
                manualPricePln = manualPricePln,
                language = language
            )
            onComplete()
        }
    }

    private fun isFilterAllowedForLanguages(
        filter: CollectionLanguageFilter,
        enabled: List<CardLanguage>
    ): Boolean = when (filter) {
        CollectionLanguageFilter.ALL -> true
        CollectionLanguageFilter.EN -> CardLanguage.ENGLISH in enabled
        CollectionLanguageFilter.JA -> CardLanguage.JAPANESE in enabled
        CollectionLanguageFilter.ZH -> CardLanguage.CHINESE in enabled
    }

    class Factory(private val repository: PokeVaultRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CollectionViewModel(repository) as T
        }
    }
}

internal fun buildAvailableCollectionFilters(
    cards: List<GroupedCollectionCard>,
    languageFilter: CollectionLanguageFilter = CollectionLanguageFilter.ALL,
    customRarityOrder: List<String> = emptyList()
): List<CollectionCardsFilter> {
    val langScoped = cards.filter { grouped ->
        when (languageFilter) {
            CollectionLanguageFilter.ALL -> true
            CollectionLanguageFilter.EN -> grouped.card.cardLanguage() == CardLanguage.ENGLISH
            CollectionLanguageFilter.JA -> grouped.card.cardLanguage() == CardLanguage.JAPANESE
            CollectionLanguageFilter.ZH -> grouped.card.cardLanguage() == CardLanguage.CHINESE
        }
    }
    val rarities = langScoped
        .map { it.card.normalizedRarityBucket() }
        .distinct()
        .sortedWith(compareBy<String> { rarityDisplayPriority(it, customRarityOrder) }.thenBy { it })

    val hasDuplicates = langScoped.any { it.totalQuantity > 1 }
    return buildList {
        add(CollectionCardsFilter.All)
        rarities.forEach { add(CollectionCardsFilter.Rarity(it)) }
        if (hasDuplicates) add(CollectionCardsFilter.Duplicates)
    }
}

internal fun applyCollectionFilterAndSort(
    cards: List<GroupedCollectionCard>,
    filter: CollectionCardsFilter,
    sort: CollectionCardsSort,
    languageFilter: CollectionLanguageFilter = CollectionLanguageFilter.ALL,
    query: String = "",
    eurPlnRate: Double = 4.30,
    customRarityOrder: List<String> = emptyList(),
    priceType: CardmarketPriceType = CardmarketPriceType.AVG,
    priceTrends: Map<String, ItemPriceTrend> = emptyMap(),
    usdPlnRate: Double = 4.10,
    priceSource: com.example.domain.model.MarketPriceSource = com.example.domain.model.MarketPriceSource.CARDMARKET
): List<GroupedCollectionCard> {
    val cleanQuery = query.trim().lowercase()
    val filtered = cards.filter { grouped ->
        val matchesLanguage = when (languageFilter) {
            CollectionLanguageFilter.ALL -> true
            CollectionLanguageFilter.EN -> grouped.card.cardLanguage() == CardLanguage.ENGLISH
            CollectionLanguageFilter.JA -> grouped.card.cardLanguage() == CardLanguage.JAPANESE
            CollectionLanguageFilter.ZH -> grouped.card.cardLanguage() == CardLanguage.CHINESE
        }
        val matchesFilter = when (filter) {
            is CollectionCardsFilter.All -> true
            is CollectionCardsFilter.Rarity ->
                grouped.card.normalizedRarityBucket().equals(filter.rarityName, ignoreCase = true)
            is CollectionCardsFilter.Duplicates -> grouped.totalQuantity > 1
        }
        val matchesQuery = cleanQuery.isEmpty() ||
            grouped.card.name.lowercase().contains(cleanQuery) ||
            grouped.card.cardId.lowercase().contains(cleanQuery) ||
            grouped.card.apiCardId.lowercase().contains(cleanQuery) ||
            grouped.card.displayNumber.lowercase().contains(cleanQuery) ||
            grouped.card.localId.lowercase().contains(cleanQuery) ||
            grouped.card.setName.lowercase().contains(cleanQuery)
        matchesLanguage && matchesFilter && matchesQuery
    }
    return when (sort) {
        CollectionCardsSort.DEFAULT -> filtered
        CollectionCardsSort.PRICE_DESC -> filtered.sortedWith { a, b ->
            CardSortUtils.compareByPriceDesc(a.card, b.card, eurPlnRate, priceType = priceType, usdPlnRate = usdPlnRate, priceSource = priceSource)
        }
        CollectionCardsSort.PRICE_ASC -> filtered.sortedWith { a, b ->
            CardSortUtils.compareByPriceAsc(a.card, b.card, eurPlnRate, priceType = priceType, usdPlnRate = usdPlnRate, priceSource = priceSource)
        }
        CollectionCardsSort.TREND_DESC -> filtered.sortedWith { a, b ->
            val ta = priceTrends[ItemPriceTrend.key("card", a.card.cardId)]
            val tb = priceTrends[ItemPriceTrend.key("card", b.card.cardId)]
            CardSortUtils.compareByTrendDesc(ta, tb) { CardSortUtils.compareByNumber(a.card, b.card) }
        }
        CollectionCardsSort.TREND_ASC -> filtered.sortedWith { a, b ->
            val ta = priceTrends[ItemPriceTrend.key("card", a.card.cardId)]
            val tb = priceTrends[ItemPriceTrend.key("card", b.card.cardId)]
            CardSortUtils.compareByTrendAsc(ta, tb) { CardSortUtils.compareByNumber(a.card, b.card) }
        }
        CollectionCardsSort.NUMBER -> filtered.sortedWith { a, b ->
            CardSortUtils.compareByNumber(a.card, b.card)
        }
        CollectionCardsSort.RARITY_ASC -> filtered.sortedWith { a, b ->
            CardSortUtils.compareByRarityAsc(a.card, b.card, customRarityOrder)
        }
        CollectionCardsSort.RARITY_DESC -> filtered.sortedWith { a, b ->
            CardSortUtils.compareByRarityDesc(a.card, b.card, customRarityOrder)
        }
    }
}

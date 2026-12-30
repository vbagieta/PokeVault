package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionItemEntity
import com.example.data.local.SealedCollectionItemEntity
import com.example.data.local.SealedProductEntity
import com.example.data.local.SetCatalogCountTuple
import com.example.data.local.SetEntity
import com.example.data.local.SetOwnedCountTuple
import com.example.data.repository.PokeVaultRepository
import com.example.domain.model.CardCondition
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.effectiveUnitPricePln
import com.example.domain.model.CardVariant
import com.example.domain.model.GroupedCollectionCard
import com.example.domain.model.GroupedCollectionSealed
import com.example.domain.model.ItemPriceTrend
import com.example.domain.model.cardLanguage
import com.example.domain.model.cardNumberGroupKey
import com.example.domain.model.effectiveApiSetId
import com.example.domain.model.iconUrl
import com.example.domain.model.sortedPrintVariants
import com.example.ui.util.CardSortUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SetListFilter(val label: String) {
    ALL("Wszystkie"),
    STARTED("Rozpoczęte"),
    COMPLETED("Kompletne")
}

enum class SetListSort(val label: String, val shortLabel: String) {
    NEWEST("Od najnowszych", "Najnowsze"),
    OLDEST("Od najstarszych", "Najstarsze")
}

enum class SetDetailCategory {
    CARDS,
    SEALED
}

enum class SetCardsFilter(val label: String) {
    ALL("Wszystkie"),
    MISSING("Niezebrane"),
    COLLECTED("Zebrane")
}

enum class SetCardsSort(val label: String, val shortLabel: String) {
    NUMBER("Numer karty", "Numer"),
    PRICE_DESC("Cena ↓", "Cena ↓"),
    PRICE_ASC("Cena ↑", "Cena ↑"),
    TREND_DESC("Trend ↑", "Trend ↑"),
    TREND_ASC("Trend ↓", "Trend ↓"),
    RARITY_DESC("Rzadkość ↓", "Rzadkość ↓"),
    RARITY_ASC("Rzadkość ↑", "Rzadkość ↑")
}

enum class SetSealedSort(val label: String, val shortLabel: String) {
    DEFAULT("Domyślnie", "Sortuj"),
    PRICE_DESC("Cena ↓", "Cena ↓"),
    PRICE_ASC("Cena ↑", "Cena ↑"),
    TREND_DESC("Trend ↑", "Trend ↑"),
    TREND_ASC("Trend ↓", "Trend ↓")
}

enum class CardSearchSort(val label: String, val shortLabel: String) {
    DEFAULT("Domyślnie", "Sortuj"),
    PRICE_DESC("Cena ↓", "Cena ↓"),
    PRICE_ASC("Cena ↑", "Cena ↑"),
    TREND_DESC("Trend ↑", "Trend ↑"),
    TREND_ASC("Trend ↓", "Trend ↓"),
    RARITY_DESC("Rzadkość ↓", "Rzadkość ↓"),
    RARITY_ASC("Rzadkość ↑", "Rzadkość ↑")
}

data class SetProgressItem(
    val set: SetEntity,
    val ownedUniqueCount: Int,
    val totalCopies: Int,
    val targetCount: Int
) {
    val iconUrl: String?
        get() = set.iconUrl()

    val hasSymbolIcon: Boolean
        get() = !set.symbolUrl.isNullOrBlank()

    val progressFraction: Float
        get() = if (targetCount > 0) (ownedUniqueCount.toFloat() / targetCount).coerceIn(0f, 1f) else 0f

    val progressPercent: Int
        get() = (progressFraction * 100f).toInt().coerceIn(0, 100)

    val isCompleted: Boolean
        get() = targetCount > 0 && ownedUniqueCount >= targetCount
}

data class SetCardChecklistItem(
    val card: CardCatalogEntity,
    val variantCards: List<CardCatalogEntity> = listOf(card),
    val ownedGroup: GroupedCollectionCard?
) {
    val isOwned: Boolean get() = (ownedGroup?.totalQuantity ?: 0) > 0
    val ownedQuantity: Int get() = ownedGroup?.totalQuantity ?: 0
    val hasMultiplePrints: Boolean get() = variantCards.size > 1
}

data class SetsUiState(
    val availableLanguages: List<CardLanguage> = CardLanguage.entries,
    val languageFilter: CollectionLanguageFilter = CollectionLanguageFilter.ALL,
    val setsQuery: String = "",
    val setListFilter: SetListFilter = SetListFilter.ALL,
    val setListSort: SetListSort = SetListSort.NEWEST,
    val sets: List<SetProgressItem> = emptyList(),
    val cardSearchResults: List<CardCatalogEntity> = emptyList(),
    val cardSearchSort: CardSearchSort = CardSearchSort.DEFAULT,
    val sealedSearchResults: List<SealedProductEntity> = emptyList(),
    val searchStatusBanner: String? = null,
    val totalSetsCount: Int = 0,
    val startedSetsCount: Int = 0,
    val completedSetsCount: Int = 0,
    val selectedSet: SetProgressItem? = null,
    val selectedCategory: SetDetailCategory = SetDetailCategory.CARDS,
    val cardsFilter: SetCardsFilter = SetCardsFilter.ALL,
    val cardsSort: SetCardsSort = SetCardsSort.NUMBER,
    val sealedFilter: SetCardsFilter = SetCardsFilter.ALL,
    val sealedSort: SetSealedSort = SetSealedSort.DEFAULT,
    val defaultSetCardsSort: SetCardsSort = SetCardsSort.NUMBER,
    val defaultSetSealedSort: SetSealedSort = SetSealedSort.DEFAULT,
    val setCards: List<SetCardChecklistItem> = emptyList(),
    val setSealedProducts: List<SealedProductEntity> = emptyList(),
    val ownedSealedById: Map<String, GroupedCollectionSealed> = emptyMap(),
    val totalSetCardsLoaded: Int = 0,
    val totalSetSealedLoaded: Int = 0,
    val ownedInSelectedSet: Int = 0,
    val missingInSelectedSet: Int = 0,
    val inspectedCard: CardCatalogEntity? = null,
    val inspectedVariantCards: List<CardCatalogEntity> = emptyList(),
    val inspectedOwnedGroup: GroupedCollectionCard? = null,
    val inspectedSealed: SealedProductEntity? = null,
    val inspectedSealedOwnedGroup: GroupedCollectionSealed? = null,
    val cardToAdd: CardCatalogEntity? = null,
    val cardToAddVariants: List<CardCatalogEntity> = emptyList(),
    val editingEntry: CollectionItemEntity? = null,
    val sealedToAdd: SealedProductEntity? = null,
    val editingSealedEntry: SealedCollectionItemEntity? = null,
    val eurPlnRate: Double = 4.30,
    val usdPlnRate: Double = 4.10,
    val priceSource: com.example.domain.model.MarketPriceSource = com.example.domain.model.MarketPriceSource.CARDMARKET,
    val priceType: CardmarketPriceType = CardmarketPriceType.AVG,
    val priceTrends: Map<String, ItemPriceTrend> = emptyMap(),
    val defaultGridColumns: Int = 2
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SetsViewModel(
    private val repository: PokeVaultRepository
) : ViewModel() {

    private val languageFilterFlow = MutableStateFlow(CollectionLanguageFilter.ALL)
    private val setsQueryFlow = MutableStateFlow("")
    private val setListFilterFlow = MutableStateFlow(SetListFilter.ALL)
    private val setListSortFlow = MutableStateFlow(SetListSort.NEWEST)
    private val searchStatusBannerFlow = MutableStateFlow<String?>(null)
    private val selectedSetIdFlow = MutableStateFlow<String?>(null)
    private val selectedDetailCategoryFlow = MutableStateFlow(SetDetailCategory.CARDS)
    private val cardsFilterFlow = MutableStateFlow(SetCardsFilter.ALL)
    private val cardsSortFlow = MutableStateFlow<SetCardsSort?>(null)
    private val sealedFilterFlow = MutableStateFlow(SetCardsFilter.ALL)
    private val sealedSortFlow = MutableStateFlow<SetSealedSort?>(null)
    private val cardSearchSortFlow = MutableStateFlow(CardSearchSort.DEFAULT)
    private val inspectedCardIdFlow = MutableStateFlow<String?>(null)
    private val fallbackInspectedCardFlow = MutableStateFlow<CardCatalogEntity?>(null)
    private val fallbackInspectedVariantsFlow = MutableStateFlow<List<CardCatalogEntity>>(emptyList())
    private val inspectedSealedFlow = MutableStateFlow<SealedProductEntity?>(null)
    private val cardToAddFlow = MutableStateFlow<CardCatalogEntity?>(null)
    private val cardToAddVariantsFlow = MutableStateFlow<List<CardCatalogEntity>>(emptyList())
    private val editingEntryFlow = MutableStateFlow<CollectionItemEntity?>(null)
    private val sealedToAddFlow = MutableStateFlow<SealedProductEntity?>(null)
    private val editingSealedEntryFlow = MutableStateFlow<SealedCollectionItemEntity?>(null)

    private val enabledLanguagesFlow = repository.prefsFlow
        .map { it.orderedEnabledLanguages() }
        .distinctUntilChanged()

    private val cardSearchResultsFlow = combine(
        setsQueryFlow.map { it.trim() }.debounce(120L),
        languageFilterFlow,
        enabledLanguagesFlow
    ) { query, langFilter, enabled ->
        val effectiveLang: CardLanguage? = when {
            enabled.size == 1 -> enabled.first()
            langFilter == CollectionLanguageFilter.EN -> CardLanguage.ENGLISH
            langFilter == CollectionLanguageFilter.JA -> CardLanguage.JAPANESE
            else -> null
        }
        query to effectiveLang
    }
        .flatMapLatest { (query, language) ->
            if (query.isEmpty()) {
                flowOf(emptyList())
            } else {
                repository.searchLocalCatalog(query = query, setId = null, language = language)
            }
        }

    private val sealedSearchResultsFlow = combine(
        setsQueryFlow.map { it.trim() }.debounce(120L),
        languageFilterFlow,
        enabledLanguagesFlow
    ) { query, langFilter, enabled ->
        val effectiveLang: CardLanguage? = when {
            enabled.size == 1 -> enabled.first()
            langFilter == CollectionLanguageFilter.EN -> CardLanguage.ENGLISH
            langFilter == CollectionLanguageFilter.JA -> CardLanguage.JAPANESE
            else -> null
        }
        query to effectiveLang
    }
        .flatMapLatest { (query, language) ->
            if (query.isEmpty()) {
                flowOf(emptyList())
            } else {
                repository.searchLocalSealed(query = query, setId = null, language = language)
            }
        }

    private val selectedSetCardsFlow = selectedSetIdFlow.flatMapLatest { setId ->
        if (setId == null) flowOf(emptyList()) else repository.observeCardsInSet(setId)
    }

    private val selectedSetSealedFlow = selectedSetIdFlow.flatMapLatest { setId ->
        if (setId == null) flowOf(emptyList()) else repository.observeSealedInSet(setId)
    }

    private data class SealedDetailSlice(
        val selectedCategory: SetDetailCategory,
        val sealedProducts: List<SealedProductEntity>,
        val inspectedSealed: SealedProductEntity?,
        val sealedSearchResults: List<SealedProductEntity>,
        val groupedSealedCollection: List<GroupedCollectionSealed>,
        val sealedToAdd: SealedProductEntity?,
        val editingSealedEntry: SealedCollectionItemEntity?,
        val fallbackInspectedVariants: List<CardCatalogEntity>,
        val cardToAddVariants: List<CardCatalogEntity>,
        val eurPlnRate: Double,
        val priceTrends: Map<String, ItemPriceTrend>
    )

    private val sealedDetailSliceFlow = combine(
        selectedDetailCategoryFlow,
        selectedSetSealedFlow,
        inspectedSealedFlow,
        sealedSearchResultsFlow,
        repository.observeGroupedSealedCollection(),
        sealedToAddFlow,
        editingSealedEntryFlow,
        fallbackInspectedVariantsFlow,
        cardToAddVariantsFlow,
        repository.prefsFlow.map { it.eurPlnRate }.distinctUntilChanged(),
        repository.observeItemPriceTrends()
    ) { values ->
        val category = values[0] as SetDetailCategory
        @Suppress("UNCHECKED_CAST")
        val sealedProducts = values[1] as List<SealedProductEntity>
        val inspectedSealed = values[2] as SealedProductEntity?
        @Suppress("UNCHECKED_CAST")
        val sealedSearch = values[3] as List<SealedProductEntity>
        @Suppress("UNCHECKED_CAST")
        val groupedSealed = values[4] as List<GroupedCollectionSealed>
        val sealedToAdd = values[5] as SealedProductEntity?
        val editingSealedEntry = values[6] as SealedCollectionItemEntity?
        @Suppress("UNCHECKED_CAST")
        val fallbackVariants = values[7] as List<CardCatalogEntity>
        @Suppress("UNCHECKED_CAST")
        val addVariants = values[8] as List<CardCatalogEntity>
        val eurRate = values[9] as Double
        @Suppress("UNCHECKED_CAST")
        val trends = values[10] as Map<String, ItemPriceTrend>
        SealedDetailSlice(
            selectedCategory = category,
            sealedProducts = sealedProducts,
            inspectedSealed = inspectedSealed,
            sealedSearchResults = sealedSearch,
            groupedSealedCollection = groupedSealed,
            sealedToAdd = sealedToAdd,
            editingSealedEntry = editingSealedEntry,
            fallbackInspectedVariants = fallbackVariants,
            cardToAddVariants = addVariants,
            eurPlnRate = eurRate,
            priceTrends = trends
        )
    }

    init {
        viewModelScope.launch {
            enabledLanguagesFlow.collect { enabled ->
                val current = languageFilterFlow.value
                val valid = when (current) {
                    CollectionLanguageFilter.ALL -> true
                    CollectionLanguageFilter.EN -> CardLanguage.ENGLISH in enabled
                    CollectionLanguageFilter.JA -> CardLanguage.JAPANESE in enabled
                    CollectionLanguageFilter.ZH -> CardLanguage.CHINESE in enabled
                }
                if (!valid) {
                    languageFilterFlow.value = CollectionLanguageFilter.ALL
                    searchStatusBannerFlow.value = null
                }
            }
        }
    }

    private val hideUnmappedFlow = repository.prefsFlow
        .map { it.hideUnmappedSealed }
        .distinctUntilChanged()

    private val setOwnedCountsFlow = hideUnmappedFlow.flatMapLatest { hideUnmapped ->
        repository.observeSetOwnedCounts(hideUnmapped)
    }

    private val setCatalogCountsFlow = hideUnmappedFlow.flatMapLatest { hideUnmapped ->
        repository.observeSetCatalogCounts(hideUnmapped)
    }

    val uiState: StateFlow<SetsUiState> = combine(
        languageFilterFlow,
        setsQueryFlow,
        setListFilterFlow,
        repository.observeSets(),
        setOwnedCountsFlow,
        selectedSetIdFlow,
        selectedSetCardsFlow,
        repository.observeGroupedCollection(),
        cardsFilterFlow,
        cardsSortFlow,
        inspectedCardIdFlow,
        fallbackInspectedCardFlow,
        cardToAddFlow,
        editingEntryFlow,
        enabledLanguagesFlow,
        cardSearchResultsFlow,
        searchStatusBannerFlow,
        sealedDetailSliceFlow,
        repository.prefsFlow,
        sealedSortFlow,
        sealedFilterFlow,
        setListSortFlow,
        setCatalogCountsFlow,
        cardSearchSortFlow
    ) { values ->
        val languageFilter = values[0] as CollectionLanguageFilter
        val setsQuery = values[1] as String
        val setListFilter = values[2] as SetListFilter
        @Suppress("UNCHECKED_CAST")
        val allSets = values[3] as List<SetEntity>
        @Suppress("UNCHECKED_CAST")
        val ownedTuples = values[4] as List<SetOwnedCountTuple>
        val selectedSetId = values[5] as String?
        @Suppress("UNCHECKED_CAST")
        val rawSetCards = values[6] as List<CardCatalogEntity>
        @Suppress("UNCHECKED_CAST")
        val groupedCollection = values[7] as List<GroupedCollectionCard>
        val cardsFilter = values[8] as SetCardsFilter
        val cardsSortOverride = values[9] as SetCardsSort?
        val inspectedCardId = values[10] as String?
        val fallbackInspected = values[11] as CardCatalogEntity?
        val cardToAdd = values[12] as CardCatalogEntity?
        val editingEntry = values[13] as CollectionItemEntity?
        @Suppress("UNCHECKED_CAST")
        val availableLanguages = values[14] as List<CardLanguage>
        @Suppress("UNCHECKED_CAST")
        val rawCardSearchResults = values[15] as List<CardCatalogEntity>
        val searchStatusBanner = values[16] as String?
        val sealedSlice = values[17] as SealedDetailSlice
        val prefs = values[18] as com.example.data.local.VaultPrefsSnapshot
        val defaultSetCardsSort = runCatching {
            SetCardsSort.valueOf(prefs.defaultSetCardsSort)
        }.getOrDefault(SetCardsSort.NUMBER)
        val cardsSort = cardsSortOverride ?: defaultSetCardsSort
        val sealedSortOverride = values[19] as SetSealedSort?
        val defaultSetSealedSort = runCatching {
            SetSealedSort.valueOf(prefs.defaultSetSealedSort)
        }.getOrDefault(SetSealedSort.DEFAULT)
        val sealedSort = sealedSortOverride ?: defaultSetSealedSort
        val sealedFilter = values[20] as SetCardsFilter
        val setListSort = values[21] as SetListSort
        @Suppress("UNCHECKED_CAST")
        val catalogTuples = values[22] as List<SetCatalogCountTuple>
        val cardSearchSort = values[23] as CardSearchSort
        val hiddenSetIds = prefs.hiddenSetIds
        val customRarityOrder = prefs.customRarityOrder
        val eurPlnRate = prefs.eurPlnRate
        val priceType = runCatching { CardmarketPriceType.valueOf(prefs.priceMetricMode) }
            .getOrDefault(CardmarketPriceType.AVG)

        val effectiveLanguageFilter = when {
            availableLanguages.size == 1 -> if (availableLanguages.first() == CardLanguage.JAPANESE) {
                CollectionLanguageFilter.JA
            } else {
                CollectionLanguageFilter.EN
            }
            else -> languageFilter
        }

        val ownedCountMap = ownedTuples.associateBy { it.setId }
        val catalogCountMap = catalogTuples.associateBy { it.setId }
        val allProgressById = allSets.associate { set ->
            val owned = ownedCountMap[set.setId]
            val target = catalogCountMap[set.setId]?.totalCount ?: when {
                set.officialCount > 0 -> set.officialCount
                set.totalCount > 0 -> set.totalCount
                else -> 0
            }
            set.setId to SetProgressItem(
                set = set,
                ownedUniqueCount = owned?.uniqueOwnedCount ?: 0,
                totalCopies = owned?.totalCopies ?: 0,
                targetCount = target
            )
        }
        val progressItems = allSets
            .filter { set ->
                if (hiddenSetIds.contains(set.setId)) return@filter false
                when (effectiveLanguageFilter) {
                    CollectionLanguageFilter.ALL -> set.cardLanguage() in availableLanguages
                    CollectionLanguageFilter.EN -> set.cardLanguage() == CardLanguage.ENGLISH
                    CollectionLanguageFilter.JA -> set.cardLanguage() == CardLanguage.JAPANESE
                    CollectionLanguageFilter.ZH -> set.cardLanguage() == CardLanguage.CHINESE
                }
            }
            .mapNotNull { allProgressById[it.setId] }

        val startedCount = progressItems.count { it.ownedUniqueCount > 0 }
        val completedCount = progressItems.count { it.isCompleted }

        val cleanQuery = setsQuery.trim().lowercase()
        val filteredSets = progressItems.filter { item ->
            val matchesFilter = when (setListFilter) {
                SetListFilter.ALL -> true
                SetListFilter.STARTED -> item.ownedUniqueCount > 0
                SetListFilter.COMPLETED -> item.isCompleted
            }
            val matchesQuery = cleanQuery.isEmpty() ||
                item.set.name.lowercase().contains(cleanQuery) ||
                item.set.effectiveApiSetId().lowercase().contains(cleanQuery) ||
                item.set.setId.lowercase().contains(cleanQuery)
            matchesFilter && matchesQuery
        }
        val sortedSets = when (setListSort) {
            SetListSort.NEWEST -> filteredSets.sortedWith(
                compareByDescending<SetProgressItem> { it.set.releaseDate ?: "" }
                    .thenBy { it.set.name.lowercase() }
            )
            SetListSort.OLDEST -> filteredSets.sortedWith(
                compareBy<SetProgressItem> { it.set.releaseDate?.ifBlank { null } ?: "9999-99-99" }
                    .thenBy { it.set.name.lowercase() }
            )
        }

        val usdPlnRate = prefs.usdPlnRate
        val priceSource = com.example.domain.model.MarketPriceSource.fromRaw(prefs.priceSourceMode)
        val effectiveCardResults = if (cleanQuery.isEmpty()) {
            emptyList()
        } else {
            val filtered = rawCardSearchResults.filter {
                !prefs.hideUnmappedSealed ||
                    (it.cardmarketProductId != null && it.cardmarketProductId > 0L) ||
                    (it.tcgplayerProductId != null && it.tcgplayerProductId > 0L)
            }
            when (cardSearchSort) {
                CardSearchSort.DEFAULT -> filtered
                CardSearchSort.PRICE_DESC -> filtered.sortedWith { a, b ->
                    CardSortUtils.compareByPriceDesc(a, b, eurPlnRate, priceType = priceType, usdPlnRate = usdPlnRate, priceSource = priceSource)
                }
                CardSearchSort.PRICE_ASC -> filtered.sortedWith { a, b ->
                    CardSortUtils.compareByPriceAsc(a, b, eurPlnRate, priceType = priceType, usdPlnRate = usdPlnRate, priceSource = priceSource)
                }
                CardSearchSort.TREND_DESC -> filtered.sortedWith { a, b ->
                    val ta = sealedSlice.priceTrends[ItemPriceTrend.key("card", a.cardId)]
                    val tb = sealedSlice.priceTrends[ItemPriceTrend.key("card", b.cardId)]
                    CardSortUtils.compareByTrendDesc(ta, tb) { CardSortUtils.compareByNumber(a, b) }
                }
                CardSearchSort.TREND_ASC -> filtered.sortedWith { a, b ->
                    val ta = sealedSlice.priceTrends[ItemPriceTrend.key("card", a.cardId)]
                    val tb = sealedSlice.priceTrends[ItemPriceTrend.key("card", b.cardId)]
                    CardSortUtils.compareByTrendAsc(ta, tb) { CardSortUtils.compareByNumber(a, b) }
                }
                CardSearchSort.RARITY_DESC -> filtered.sortedWith { a, b ->
                    CardSortUtils.compareByRarityDesc(a, b, customRarityOrder)
                }
                CardSearchSort.RARITY_ASC -> filtered.sortedWith { a, b ->
                    CardSortUtils.compareByRarityAsc(a, b, customRarityOrder)
                }
            }
        }
        val effectiveSealedResults = if (cleanQuery.isEmpty()) {
            emptyList()
        } else {
            sealedSlice.sealedSearchResults
                .filter {
                    !prefs.hideUnmappedSealed ||
                        (it.cardmarketProductId != null && it.cardmarketProductId > 0L) ||
                        (it.tcgplayerProductId != null && it.tcgplayerProductId > 0L)
                }
                .sortedBy {
                    it.effectiveUnitPricePln(eurPlnRate, priceType, usdPlnRate, priceSource)?.takeIf { p -> p > 0.0 } == null
                }
        }
        val ownedSealedMap = sealedSlice.groupedSealedCollection.associateBy { it.sealed.sealedId }

        val effectiveCategory = when {
            rawSetCards.isEmpty() && sealedSlice.sealedProducts.isNotEmpty() -> SetDetailCategory.SEALED
            sealedSlice.sealedProducts.isEmpty() -> SetDetailCategory.CARDS
            else -> sealedSlice.selectedCategory
        }

        val visibleSetCards = rawSetCards.filter {
            !prefs.hideUnmappedSealed ||
                (it.cardmarketProductId != null && it.cardmarketProductId > 0L) ||
                (it.tcgplayerProductId != null && it.tcgplayerProductId > 0L)
        }
        val ownedGroupByCardId = groupedCollection.associateBy { it.card.cardId }
        val allChecklistItems = buildUnifiedSetChecklistItems(
            rawSetCards = visibleSetCards,
            ownedGroupByCardId = ownedGroupByCardId
        )
        val ownedInSet = allChecklistItems.count { it.isOwned }
        val missingInSet = (allChecklistItems.size - ownedInSet).coerceAtLeast(0)

        val selectedProgress = selectedSetId?.let { id ->
            val base = allProgressById[id]
            if (base != null && allChecklistItems.isNotEmpty()) {
                base.copy(
                    ownedUniqueCount = ownedInSet,
                    targetCount = allChecklistItems.size
                )
            } else {
                base
            }
        }

        val filteredCards = allChecklistItems.filter { item ->
            when (cardsFilter) {
                SetCardsFilter.ALL -> true
                SetCardsFilter.MISSING -> !item.isOwned
                SetCardsFilter.COLLECTED -> item.isOwned
            }
        }

        val sortedCards = when (cardsSort) {
            SetCardsSort.NUMBER -> filteredCards.sortedWith(cardNumberComparator)
            SetCardsSort.PRICE_DESC -> filteredCards.sortedWith { a, b ->
                CardSortUtils.compareByPriceDesc(a.card, b.card, eurPlnRate, a.variantCards, b.variantCards, priceType, usdPlnRate, priceSource)
            }
            SetCardsSort.PRICE_ASC -> filteredCards.sortedWith { a, b ->
                CardSortUtils.compareByPriceAsc(a.card, b.card, eurPlnRate, a.variantCards, b.variantCards, priceType, usdPlnRate, priceSource)
            }
            SetCardsSort.TREND_DESC -> filteredCards.sortedWith { a, b ->
                val ta = sealedSlice.priceTrends[ItemPriceTrend.key("card", a.card.cardId)]
                val tb = sealedSlice.priceTrends[ItemPriceTrend.key("card", b.card.cardId)]
                CardSortUtils.compareByTrendDesc(ta, tb) { CardSortUtils.compareByNumber(a.card, b.card) }
            }
            SetCardsSort.TREND_ASC -> filteredCards.sortedWith { a, b ->
                val ta = sealedSlice.priceTrends[ItemPriceTrend.key("card", a.card.cardId)]
                val tb = sealedSlice.priceTrends[ItemPriceTrend.key("card", b.card.cardId)]
                CardSortUtils.compareByTrendAsc(ta, tb) { CardSortUtils.compareByNumber(a.card, b.card) }
            }
            SetCardsSort.RARITY_ASC -> filteredCards.sortedWith { a, b ->
                CardSortUtils.compareByRarityAsc(a.card, b.card, customRarityOrder)
            }
            SetCardsSort.RARITY_DESC -> filteredCards.sortedWith { a, b ->
                CardSortUtils.compareByRarityDesc(a.card, b.card, customRarityOrder)
            }
        }

        val resolvedChecklistMatch = if (inspectedCardId != null) {
            allChecklistItems.firstOrNull { item ->
                item.card.cardId == inspectedCardId || item.variantCards.any { it.cardId == inspectedCardId }
            }
        } else {
            null
        }
        val resolvedInspectedCard = if (inspectedCardId != null) {
            resolvedChecklistMatch?.variantCards?.firstOrNull { it.cardId == inspectedCardId }
                ?: resolvedChecklistMatch?.card
                ?: rawSetCards.firstOrNull { it.cardId == inspectedCardId }
                ?: fallbackInspected
        } else {
            null
        }
        val resolvedInspectedVariants = when {
            resolvedChecklistMatch != null -> resolvedChecklistMatch.variantCards
            sealedSlice.fallbackInspectedVariants.isNotEmpty() -> sealedSlice.fallbackInspectedVariants
            resolvedInspectedCard != null -> listOf(resolvedInspectedCard)
            else -> emptyList()
        }
        val resolvedInspectedGroup = when {
            resolvedChecklistMatch != null -> resolvedChecklistMatch.ownedGroup
            resolvedInspectedVariants.size > 1 -> aggregateOwnedGroup(
                primaryCard = resolvedInspectedCard ?: resolvedInspectedVariants.first(),
                variantCards = resolvedInspectedVariants,
                ownedGroupByCardId = ownedGroupByCardId
            )
            inspectedCardId != null -> ownedGroupByCardId[inspectedCardId]
            else -> null
        }

        val resolvedAddVariants = if (cardToAdd != null) {
            val fromChecklist = allChecklistItems.firstOrNull { item ->
                item.card.cardId == cardToAdd.cardId || item.variantCards.any { it.cardId == cardToAdd.cardId }
            }?.variantCards
            when {
                !fromChecklist.isNullOrEmpty() -> fromChecklist
                sealedSlice.cardToAddVariants.isNotEmpty() -> sealedSlice.cardToAddVariants
                else -> listOf(cardToAdd)
            }
        } else {
            emptyList()
        }

        val visibleSetSealedProducts = sealedSlice.sealedProducts.filter { item ->
            !prefs.hideUnmappedSealed ||
                (item.cardmarketProductId != null && item.cardmarketProductId > 0L) ||
                (item.tcgplayerProductId != null && item.tcgplayerProductId > 0L)
        }

        val filteredSealedProducts = visibleSetSealedProducts.filter { item ->
            when (sealedFilter) {
                SetCardsFilter.ALL -> true
                SetCardsFilter.MISSING -> !ownedSealedMap.containsKey(item.sealedId)
                SetCardsFilter.COLLECTED -> ownedSealedMap.containsKey(item.sealedId)
            }
        }
        val sortedSealedProducts = when (sealedSort) {
            SetSealedSort.DEFAULT -> filteredSealedProducts.sortedBy {
                it.effectiveUnitPricePln(eurPlnRate, priceType, usdPlnRate, priceSource)?.takeIf { p -> p > 0.0 } == null
            }
            SetSealedSort.PRICE_DESC -> filteredSealedProducts.sortedWith { a, b ->
                val pa = a.effectiveUnitPricePln(eurPlnRate, priceType, usdPlnRate, priceSource)?.takeIf { it > 0.0 }
                val pb = b.effectiveUnitPricePln(eurPlnRate, priceType, usdPlnRate, priceSource)?.takeIf { it > 0.0 }
                when {
                    pa == null && pb == null -> 0
                    pa == null -> 1
                    pb == null -> -1
                    else -> pb.compareTo(pa)
                }
            }
            SetSealedSort.PRICE_ASC -> filteredSealedProducts.sortedWith { a, b ->
                val pa = a.effectiveUnitPricePln(eurPlnRate, priceType, usdPlnRate, priceSource)?.takeIf { it > 0.0 }
                val pb = b.effectiveUnitPricePln(eurPlnRate, priceType, usdPlnRate, priceSource)?.takeIf { it > 0.0 }
                when {
                    pa == null && pb == null -> 0
                    pa == null -> 1
                    pb == null -> -1
                    else -> pa.compareTo(pb)
                }
            }
            SetSealedSort.TREND_DESC -> filteredSealedProducts.sortedWith { a, b ->
                val ta = sealedSlice.priceTrends[ItemPriceTrend.key("sealed", a.sealedId)]
                val tb = sealedSlice.priceTrends[ItemPriceTrend.key("sealed", b.sealedId)]
                CardSortUtils.compareByTrendDesc(ta, tb) { a.name.compareTo(b.name, ignoreCase = true) }
            }
            SetSealedSort.TREND_ASC -> filteredSealedProducts.sortedWith { a, b ->
                val ta = sealedSlice.priceTrends[ItemPriceTrend.key("sealed", a.sealedId)]
                val tb = sealedSlice.priceTrends[ItemPriceTrend.key("sealed", b.sealedId)]
                CardSortUtils.compareByTrendAsc(ta, tb) { a.name.compareTo(b.name, ignoreCase = true) }
            }
        }

        SetsUiState(
            availableLanguages = availableLanguages,
            languageFilter = effectiveLanguageFilter,
            setsQuery = setsQuery,
            setListFilter = setListFilter,
            setListSort = setListSort,
            sets = sortedSets,
            cardSearchResults = effectiveCardResults,
            cardSearchSort = cardSearchSort,
            sealedSearchResults = effectiveSealedResults,
            searchStatusBanner = if (cleanQuery.isEmpty()) null else searchStatusBanner,
            totalSetsCount = progressItems.size,
            startedSetsCount = startedCount,
            completedSetsCount = completedCount,
            selectedSet = selectedProgress,
            selectedCategory = effectiveCategory,
            cardsFilter = cardsFilter,
            cardsSort = cardsSort,
            sealedFilter = sealedFilter,
            sealedSort = sealedSort,
            defaultSetCardsSort = defaultSetCardsSort,
            defaultSetSealedSort = defaultSetSealedSort,
            setCards = sortedCards,
            setSealedProducts = sortedSealedProducts,
            ownedSealedById = ownedSealedMap,
            totalSetCardsLoaded = allChecklistItems.size,
            totalSetSealedLoaded = visibleSetSealedProducts.size,
            ownedInSelectedSet = ownedInSet,
            missingInSelectedSet = missingInSet,
            inspectedCard = resolvedInspectedCard,
            inspectedVariantCards = resolvedInspectedVariants,
            inspectedOwnedGroup = resolvedInspectedGroup,
            inspectedSealed = sealedSlice.inspectedSealed,
            inspectedSealedOwnedGroup = sealedSlice.inspectedSealed?.sealedId?.let { ownedSealedMap[it] },
            cardToAdd = cardToAdd,
            cardToAddVariants = resolvedAddVariants,
            editingEntry = editingEntry,
            sealedToAdd = sealedSlice.sealedToAdd,
            editingSealedEntry = sealedSlice.editingSealedEntry,
            eurPlnRate = sealedSlice.eurPlnRate,
            usdPlnRate = usdPlnRate,
            priceSource = priceSource,
            priceType = priceType,
            priceTrends = sealedSlice.priceTrends,
            defaultGridColumns = prefs.defaultGridColumns
        )
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SetsUiState()
    )

    fun setLanguageFilter(filter: CollectionLanguageFilter) {
        if (languageFilterFlow.value == filter) return
        languageFilterFlow.value = filter
        searchStatusBannerFlow.value = null
    }

    fun setSetListSort(sort: SetListSort) {
        setListSortFlow.value = sort
    }

    fun setDefaultGridColumns(columns: Int) {
        viewModelScope.launch {
            repository.setDefaultGridColumns(columns)
        }
    }

    fun setCardSearchSort(sort: CardSearchSort) {
        cardSearchSortFlow.value = sort
    }

    fun updateSetsQuery(query: String) {
        setsQueryFlow.value = query
        searchStatusBannerFlow.value = null
    }

    fun submitSearch() {
        val currentQuery = setsQueryFlow.value.trim()
        if (currentQuery.isEmpty()) return
        val activeLang: CardLanguage? = when (uiState.value.languageFilter) {
            CollectionLanguageFilter.ALL -> null
            CollectionLanguageFilter.EN -> CardLanguage.ENGLISH
            CollectionLanguageFilter.JA -> CardLanguage.JAPANESE
            CollectionLanguageFilter.ZH -> CardLanguage.CHINESE
        }
        if (uiState.value.sets.isEmpty() &&
            uiState.value.cardSearchResults.isEmpty() &&
            uiState.value.sealedSearchResults.isEmpty()
        ) {
            val langScopeLabel = activeLang?.labelPl ?: "Wszystkie"
            searchStatusBannerFlow.value =
                "Nie znaleziono setów, kart ani produktów ($langScopeLabel) dla \"$currentQuery\" w lokalnej bazie."
        }
    }

    fun selectSetListFilter(filter: SetListFilter) {
        setListFilterFlow.value = filter
    }

    fun openSet(setId: String) {
        selectedSetIdFlow.value = setId
        selectedDetailCategoryFlow.value = SetDetailCategory.CARDS
        cardsFilterFlow.value = SetCardsFilter.ALL
        cardsSortFlow.value = null
        sealedSortFlow.value = null
        sealedFilterFlow.value = SetCardsFilter.ALL
        inspectedSealedFlow.value = null
        viewModelScope.launch {
            repository.syncTcgplayerPricesForSet(setId)
        }
    }

    fun openSetAndCard(card: CardCatalogEntity) {
        openSet(card.setId)
        openCardDetail(card)
    }

    fun closeSet() {
        selectedSetIdFlow.value = null
        inspectedSealedFlow.value = null
    }

    fun selectDetailCategory(category: SetDetailCategory) {
        selectedDetailCategoryFlow.value = category
    }

    fun setCardsFilter(filter: SetCardsFilter) {
        cardsFilterFlow.value = filter
    }

    fun setCardsSort(sort: SetCardsSort) {
        cardsSortFlow.value = sort
    }

    fun setSealedSort(sort: SetSealedSort) {
        sealedSortFlow.value = sort
    }

    fun setSealedFilter(filter: SetCardsFilter) {
        sealedFilterFlow.value = filter
    }

    fun openCardDetail(card: CardCatalogEntity) {
        inspectedCardIdFlow.value = card.cardId
        fallbackInspectedCardFlow.value = card
        fallbackInspectedVariantsFlow.value = listOf(card)
        viewModelScope.launch {
            val siblings = repository.getSiblingPrintVariants(card)
            if (inspectedCardIdFlow.value == card.cardId) {
                fallbackInspectedVariantsFlow.value = siblings
            }
            // Automatically check TCGdex price (ID + Name verified) if not yet fetched
            val refreshed = repository.refreshPriceForCard(card, force = false)
            if (inspectedCardIdFlow.value == card.cardId) {
                fallbackInspectedCardFlow.value = refreshed
                fallbackInspectedVariantsFlow.value = repository.getSiblingPrintVariants(refreshed)
            }
        }
    }

    fun refreshCardPrice(card: CardCatalogEntity) {
        viewModelScope.launch {
            val refreshed = repository.refreshPriceForCard(card, force = true)
            if (inspectedCardIdFlow.value == card.cardId) {
                fallbackInspectedCardFlow.value = refreshed
                fallbackInspectedVariantsFlow.value = repository.getSiblingPrintVariants(refreshed)
            }
        }
    }

    fun setManualCardPrice(cardId: String, pricePln: Double?) {
        viewModelScope.launch {
            repository.setManualCardPricePln(cardId, pricePln)
            val current = fallbackInspectedCardFlow.value
            if (current != null && current.cardId == cardId) {
                fallbackInspectedCardFlow.value = current.copy(manualPricePln = pricePln)
                fallbackInspectedVariantsFlow.value = repository.getSiblingPrintVariants(current)
            }
        }
    }

    fun refreshSealedPrice(sealed: SealedProductEntity) {
        viewModelScope.launch {
            val updated = repository.refreshPriceForSealed(sealed, force = true)
            val current = inspectedSealedFlow.value
            if (current != null && current.sealedId == updated.sealedId) {
                inspectedSealedFlow.value = updated
            }
        }
    }

    fun setManualSealedPrice(sealedId: String, pricePln: Double?) {
        viewModelScope.launch {
            repository.setManualSealedPricePln(sealedId, pricePln)
            val current = inspectedSealedFlow.value
            if (current != null && current.sealedId == sealedId) {
                inspectedSealedFlow.value = current.copy(manualPricePln = pricePln)
            }
        }
    }

    fun dismissCardDetail() {
        inspectedCardIdFlow.value = null
        fallbackInspectedCardFlow.value = null
        fallbackInspectedVariantsFlow.value = emptyList()
    }

    fun openSealedDetail(sealed: SealedProductEntity) {
        inspectedSealedFlow.value = sealed
    }

    fun dismissSealedDetail() {
        inspectedSealedFlow.value = null
    }

    fun startAddCard(card: CardCatalogEntity, preloadedVariants: List<CardCatalogEntity> = emptyList()) {
        cardToAddFlow.value = card
        if (preloadedVariants.isNotEmpty()) {
            cardToAddVariantsFlow.value = preloadedVariants
        } else {
            cardToAddVariantsFlow.value = listOf(card)
            viewModelScope.launch {
                val siblings = repository.getSiblingPrintVariants(card)
                if (cardToAddFlow.value?.cardId == card.cardId) {
                    cardToAddVariantsFlow.value = siblings
                }
            }
        }
    }

    fun dismissAddCard() {
        cardToAddFlow.value = null
        cardToAddVariantsFlow.value = emptyList()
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
            if (setsQueryFlow.value.isNotBlank() && selectedSetIdFlow.value == null) {
                searchStatusBannerFlow.value = "Dodano ${card.name} (${variant.labelPl}) ×${com.example.ui.util.Formatters.formatInt(quantity)} do kolekcji."
            }
        }
    }

    fun startEditingEntry(entry: CollectionItemEntity?) {
        editingEntryFlow.value = entry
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
            editingEntryFlow.value = null
        }
    }

    fun deleteEntry(entryId: Long) {
        viewModelScope.launch {
            repository.deleteCollectionEntry(entryId)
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
            if (setsQueryFlow.value.isNotBlank() && selectedSetIdFlow.value == null) {
                searchStatusBannerFlow.value = "Dodano produkt: ${sealed.name} ×${com.example.ui.util.Formatters.formatInt(quantity)} do kolekcji."
            }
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
        }
    }

    class Factory(private val repository: PokeVaultRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SetsViewModel(repository) as T
        }
    }
}

private val cardNumberComparator = Comparator<SetCardChecklistItem> { a, b ->
    CardSortUtils.compareByNumber(a.card, b.card)
}

private val cardRarityDescComparator = Comparator<SetCardChecklistItem> { a, b ->
    CardSortUtils.compareByRarityDesc(a.card, b.card)
}

private val cardRarityAscComparator = Comparator<SetCardChecklistItem> { a, b ->
    CardSortUtils.compareByRarityAsc(a.card, b.card)
}

internal fun buildUnifiedSetChecklistItems(
    rawSetCards: List<CardCatalogEntity>,
    ownedGroupByCardId: Map<String, GroupedCollectionCard>
): List<SetCardChecklistItem> {
    if (rawSetCards.isEmpty()) return emptyList()
    return rawSetCards
        .groupBy { it.cardNumberGroupKey() }
        .values
        .map { group ->
            val sortedVariants = group.sortedPrintVariants()
            val primaryCard = sortedVariants.first()
            val aggregatedOwned = aggregateOwnedGroup(
                primaryCard = primaryCard,
                variantCards = sortedVariants,
                ownedGroupByCardId = ownedGroupByCardId
            )
            SetCardChecklistItem(
                card = primaryCard,
                variantCards = sortedVariants,
                ownedGroup = aggregatedOwned
            )
        }
}

internal fun aggregateOwnedGroup(
    primaryCard: CardCatalogEntity,
    variantCards: List<CardCatalogEntity>,
    ownedGroupByCardId: Map<String, GroupedCollectionCard>
): GroupedCollectionCard? {
    val matchingGroups = variantCards.mapNotNull { ownedGroupByCardId[it.cardId] }
    if (matchingGroups.isEmpty()) return null
    val mergedEntries = matchingGroups
        .flatMap { it.entries }
        .sortedByDescending { it.item.addedAt }
    val totalQty = mergedEntries.sumOf { it.item.quantity.coerceAtLeast(1) }
    val latestAdded = mergedEntries.maxOfOrNull { it.item.addedAt } ?: 0L
    return GroupedCollectionCard(
        card = primaryCard,
        entries = mergedEntries,
        totalQuantity = totalQty,
        latestAddedAt = latestAdded
    )
}

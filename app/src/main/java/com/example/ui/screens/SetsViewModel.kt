package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionItemEntity
import com.example.data.local.SealedProductEntity
import com.example.data.local.SetEntity
import com.example.data.local.SetOwnedCountTuple
import com.example.data.repository.PokeVaultRepository
import com.example.domain.model.CardCondition
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardVariant
import com.example.domain.model.GroupedCollectionCard
import com.example.domain.model.cardLanguage
import com.example.domain.model.effectiveApiSetId
import com.example.domain.model.iconUrl
import com.example.ui.util.CardSortUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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
    NUMBER("Domyślnie (numer karty)", "Numer"),
    RARITY_ASC("Rzadkość rosnąco", "Rzadkość ↑"),
    RARITY_DESC("Rzadkość malejąco", "Rzadkość ↓")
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
    val ownedGroup: GroupedCollectionCard?
) {
    val isOwned: Boolean get() = (ownedGroup?.totalQuantity ?: 0) > 0
    val ownedQuantity: Int get() = ownedGroup?.totalQuantity ?: 0
}

data class SetsUiState(
    val availableLanguages: List<CardLanguage> = CardLanguage.entries,
    val selectedLanguage: CardLanguage = CardLanguage.ENGLISH,
    val setsQuery: String = "",
    val setListFilter: SetListFilter = SetListFilter.ALL,
    val sets: List<SetProgressItem> = emptyList(),
    val cardSearchResults: List<CardCatalogEntity> = emptyList(),
    val searchStatusBanner: String? = null,
    val totalSetsCount: Int = 0,
    val startedSetsCount: Int = 0,
    val completedSetsCount: Int = 0,
    val selectedSet: SetProgressItem? = null,
    val selectedCategory: SetDetailCategory = SetDetailCategory.CARDS,
    val cardsFilter: SetCardsFilter = SetCardsFilter.ALL,
    val cardsSort: SetCardsSort = SetCardsSort.NUMBER,
    val setCards: List<SetCardChecklistItem> = emptyList(),
    val setSealedProducts: List<SealedProductEntity> = emptyList(),
    val totalSetCardsLoaded: Int = 0,
    val ownedInSelectedSet: Int = 0,
    val missingInSelectedSet: Int = 0,
    val inspectedCard: CardCatalogEntity? = null,
    val inspectedOwnedGroup: GroupedCollectionCard? = null,
    val inspectedSealed: SealedProductEntity? = null,
    val cardToAdd: CardCatalogEntity? = null,
    val editingEntry: CollectionItemEntity? = null
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SetsViewModel(
    private val repository: PokeVaultRepository
) : ViewModel() {

    private val selectedLanguageFlow = MutableStateFlow(CardLanguage.ENGLISH)
    private val setsQueryFlow = MutableStateFlow("")
    private val setListFilterFlow = MutableStateFlow(SetListFilter.ALL)
    private val searchStatusBannerFlow = MutableStateFlow<String?>(null)
    private val selectedSetIdFlow = MutableStateFlow<String?>(null)
    private val selectedDetailCategoryFlow = MutableStateFlow(SetDetailCategory.CARDS)
    private val cardsFilterFlow = MutableStateFlow(SetCardsFilter.ALL)
    private val cardsSortFlow = MutableStateFlow(SetCardsSort.NUMBER)
    private val inspectedCardIdFlow = MutableStateFlow<String?>(null)
    private val fallbackInspectedCardFlow = MutableStateFlow<CardCatalogEntity?>(null)
    private val inspectedSealedFlow = MutableStateFlow<SealedProductEntity?>(null)
    private val cardToAddFlow = MutableStateFlow<CardCatalogEntity?>(null)
    private val editingEntryFlow = MutableStateFlow<CollectionItemEntity?>(null)

    private val enabledLanguagesFlow = repository.prefsFlow
        .map { it.orderedEnabledLanguages() }
        .distinctUntilChanged()

    private val cardSearchResultsFlow = combine(
        setsQueryFlow.map { it.trim() }.debounce(120L),
        selectedLanguageFlow,
        enabledLanguagesFlow
    ) { query, language, enabled ->
        val effectiveLang = if (language in enabled) language else enabled.first()
        query to effectiveLang
    }
        .flatMapLatest { (query, language) ->
            if (query.isEmpty()) {
                flowOf(emptyList())
            } else {
                repository.searchLocalCatalog(query = query, setId = null, language = language)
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
        val inspectedSealed: SealedProductEntity?
    )

    private val sealedDetailSliceFlow = combine(
        selectedDetailCategoryFlow,
        selectedSetSealedFlow,
        inspectedSealedFlow
    ) { category, sealedProducts, inspectedSealed ->
        SealedDetailSlice(
            selectedCategory = category,
            sealedProducts = sealedProducts,
            inspectedSealed = inspectedSealed
        )
    }

    init {
        viewModelScope.launch {
            enabledLanguagesFlow.collect { enabled ->
                if (selectedLanguageFlow.value !in enabled) {
                    selectedLanguageFlow.value = enabled.first()
                    searchStatusBannerFlow.value = null
                }
            }
        }
    }

    val uiState: StateFlow<SetsUiState> = combine(
        selectedLanguageFlow,
        setsQueryFlow,
        setListFilterFlow,
        repository.observeSets(),
        repository.observeSetOwnedCounts(),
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
        sealedDetailSliceFlow
    ) { values ->
        val selectedLanguage = values[0] as CardLanguage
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
        val cardsSort = values[9] as SetCardsSort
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

        val effectiveLanguage = if (selectedLanguage in availableLanguages) {
            selectedLanguage
        } else {
            availableLanguages.first()
        }

        val ownedCountMap = ownedTuples.associateBy { it.setId }
        val allProgressById = allSets.associate { set ->
            val owned = ownedCountMap[set.setId]
            val target = when {
                set.cardsSynced && set.totalCount > 0 -> set.totalCount
                set.totalCount > 0 -> set.totalCount
                else -> set.officialCount
            }
            set.setId to SetProgressItem(
                set = set,
                ownedUniqueCount = owned?.uniqueOwnedCount ?: 0,
                totalCopies = owned?.totalCopies ?: 0,
                targetCount = target
            )
        }
        val progressItems = allSets
            .filter { it.cardLanguage() == effectiveLanguage }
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

        val effectiveCardResults = if (cleanQuery.isEmpty()) emptyList() else rawCardSearchResults

        val selectedProgress = selectedSetId?.let { id ->
            val base = allProgressById[id]
            if (base != null && rawSetCards.isNotEmpty()) {
                base.copy(targetCount = rawSetCards.size)
            } else {
                base
            }
        }

        val ownedGroupByCardId = groupedCollection.associateBy { it.card.cardId }
        val allChecklistItems = rawSetCards.map { card ->
            SetCardChecklistItem(
                card = card,
                ownedGroup = ownedGroupByCardId[card.cardId]
            )
        }
        val ownedInSet = allChecklistItems.count { it.isOwned }
        val missingInSet = (allChecklistItems.size - ownedInSet).coerceAtLeast(0)

        val filteredCards = allChecklistItems.filter { item ->
            when (cardsFilter) {
                SetCardsFilter.ALL -> true
                SetCardsFilter.MISSING -> !item.isOwned
                SetCardsFilter.COLLECTED -> item.isOwned
            }
        }

        val sortedCards = when (cardsSort) {
            SetCardsSort.NUMBER -> filteredCards.sortedWith(cardNumberComparator)
            SetCardsSort.RARITY_ASC -> filteredCards.sortedWith(cardRarityAscComparator)
            SetCardsSort.RARITY_DESC -> filteredCards.sortedWith(cardRarityDescComparator)
        }

        val resolvedInspectedCard = if (inspectedCardId != null) {
            rawSetCards.firstOrNull { it.cardId == inspectedCardId } ?: fallbackInspected
        } else {
            null
        }
        val resolvedInspectedGroup = inspectedCardId?.let { ownedGroupByCardId[it] }

        SetsUiState(
            availableLanguages = availableLanguages,
            selectedLanguage = effectiveLanguage,
            setsQuery = setsQuery,
            setListFilter = setListFilter,
            sets = filteredSets,
            cardSearchResults = effectiveCardResults,
            searchStatusBanner = if (cleanQuery.isEmpty()) null else searchStatusBanner,
            totalSetsCount = progressItems.size,
            startedSetsCount = startedCount,
            completedSetsCount = completedCount,
            selectedSet = selectedProgress,
            selectedCategory = sealedSlice.selectedCategory,
            cardsFilter = cardsFilter,
            cardsSort = cardsSort,
            setCards = sortedCards,
            setSealedProducts = sealedSlice.sealedProducts,
            totalSetCardsLoaded = allChecklistItems.size,
            ownedInSelectedSet = ownedInSet,
            missingInSelectedSet = missingInSet,
            inspectedCard = resolvedInspectedCard,
            inspectedOwnedGroup = resolvedInspectedGroup,
            inspectedSealed = sealedSlice.inspectedSealed,
            cardToAdd = cardToAdd,
            editingEntry = editingEntry
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SetsUiState()
    )

    fun selectLanguage(language: CardLanguage) {
        if (language !in uiState.value.availableLanguages) return
        if (selectedLanguageFlow.value == language) return
        selectedLanguageFlow.value = language
        searchStatusBannerFlow.value = null
    }

    fun updateSetsQuery(query: String) {
        setsQueryFlow.value = query
        searchStatusBannerFlow.value = null
    }

    fun submitSearch() {
        val currentQuery = setsQueryFlow.value.trim()
        if (currentQuery.isEmpty()) return
        val activeLang = uiState.value.selectedLanguage
        if (uiState.value.sets.isEmpty() && uiState.value.cardSearchResults.isEmpty()) {
            searchStatusBannerFlow.value =
                "Nie znaleziono setów ani kart (${activeLang.labelPl}) dla \"$currentQuery\" w lokalnej bazie."
        }
    }

    fun selectSetListFilter(filter: SetListFilter) {
        setListFilterFlow.value = filter
    }

    fun openSet(setId: String) {
        selectedSetIdFlow.value = setId
        selectedDetailCategoryFlow.value = SetDetailCategory.CARDS
        cardsFilterFlow.value = SetCardsFilter.ALL
        cardsSortFlow.value = SetCardsSort.NUMBER
        inspectedSealedFlow.value = null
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

    fun openCardDetail(card: CardCatalogEntity) {
        inspectedCardIdFlow.value = card.cardId
        fallbackInspectedCardFlow.value = card
    }

    fun dismissCardDetail() {
        inspectedCardIdFlow.value = null
        fallbackInspectedCardFlow.value = null
    }

    fun openSealedDetail(sealed: SealedProductEntity) {
        inspectedSealedFlow.value = sealed
    }

    fun dismissSealedDetail() {
        inspectedSealedFlow.value = null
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
        quantity: Int
    ) {
        viewModelScope.launch {
            repository.addCardToCollection(
                card = card,
                variant = variant,
                condition = condition,
                quantity = quantity
            )
            cardToAddFlow.value = null
            if (setsQueryFlow.value.isNotBlank() && selectedSetIdFlow.value == null) {
                searchStatusBannerFlow.value = "Dodano ${card.name} (${variant.labelPl}) ×$quantity do kolekcji."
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
        quantity: Int
    ) {
        viewModelScope.launch {
            repository.updateCollectionEntry(entryId, variant, condition, quantity)
            editingEntryFlow.value = null
        }
    }

    fun deleteEntry(entryId: Long) {
        viewModelScope.launch {
            repository.deleteCollectionEntry(entryId)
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

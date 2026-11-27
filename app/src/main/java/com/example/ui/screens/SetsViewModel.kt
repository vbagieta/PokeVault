package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionItemEntity
import com.example.data.local.SetEntity
import com.example.data.local.SetOwnedCountTuple
import com.example.data.repository.PokeVaultRepository
import com.example.domain.model.CardCondition
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardVariant
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.DisplayCurrency
import com.example.domain.model.GroupedCollectionCard
import com.example.domain.model.cardLanguage
import com.example.domain.model.effectiveApiSetId
import com.example.domain.model.iconUrl
import com.example.domain.model.priceEurForVariant
import com.example.ui.util.CardSortUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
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

enum class SetCardsFilter(val label: String) {
    ALL("Wszystkie"),
    MISSING("Niezebrane"),
    COLLECTED("Zebrane")
}

enum class SetCardsSort(val label: String, val shortLabel: String) {
    NUMBER("Domyślnie (numer karty)", "Numer"),
    RARITY_ASC("Rzadkość rosnąco", "Rzadkość ↑"),
    RARITY_DESC("Rzadkość malejąco", "Rzadkość ↓"),
    PRICE_ASC("Cena rosnąco", "Cena ↑"),
    PRICE_DESC("Cena malejąco", "Cena ↓")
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
    val isLoadingSetsList: Boolean = false,
    val setsSyncError: String? = null,
    val setsQuery: String = "",
    val setListFilter: SetListFilter = SetListFilter.ALL,
    val sets: List<SetProgressItem> = emptyList(),
    val cardSearchResults: List<CardCatalogEntity> = emptyList(),
    val isRemoteCardSearching: Boolean = false,
    val searchStatusBanner: String? = null,
    val totalSetsCount: Int = 0,
    val startedSetsCount: Int = 0,
    val completedSetsCount: Int = 0,
    val selectedSet: SetProgressItem? = null,
    val cardsFilter: SetCardsFilter = SetCardsFilter.ALL,
    val cardsSort: SetCardsSort = SetCardsSort.NUMBER,
    val setCards: List<SetCardChecklistItem> = emptyList(),
    val totalSetCardsLoaded: Int = 0,
    val ownedInSelectedSet: Int = 0,
    val missingInSelectedSet: Int = 0,
    val isLoadingSetCards: Boolean = false,
    val hydrationStatus: String? = null,
    val inspectedCard: CardCatalogEntity? = null,
    val inspectedOwnedGroup: GroupedCollectionCard? = null,
    val cardToAdd: CardCatalogEntity? = null,
    val editingEntry: CollectionItemEntity? = null,
    val preferredCurrency: DisplayCurrency = DisplayCurrency.PLN,
    val eurPlnRate: Double = 4.30,
    val cardmarketPriceType: CardmarketPriceType = CardmarketPriceType.TREND
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SetsViewModel(
    private val repository: PokeVaultRepository
) : ViewModel() {

    private val selectedLanguageFlow = MutableStateFlow(CardLanguage.ENGLISH)
    private val isLoadingSetsListFlow = MutableStateFlow(false)
    private val setsSyncErrorFlow = MutableStateFlow<String?>(null)
    private val setsQueryFlow = MutableStateFlow("")
    private val setListFilterFlow = MutableStateFlow(SetListFilter.ALL)
    private val isRemoteCardSearchingFlow = MutableStateFlow(false)
    private val searchStatusBannerFlow = MutableStateFlow<String?>(null)
    private val selectedSetIdFlow = MutableStateFlow<String?>(null)
    private val cardsFilterFlow = MutableStateFlow(SetCardsFilter.ALL)
    private val cardsSortFlow = MutableStateFlow(SetCardsSort.NUMBER)
    private val isLoadingSetCardsFlow = MutableStateFlow(false)
    private val hydrationStatusFlow = MutableStateFlow<String?>(null)
    private val inspectedCardIdFlow = MutableStateFlow<String?>(null)
    private val fallbackInspectedCardFlow = MutableStateFlow<CardCatalogEntity?>(null)
    private val cardToAddFlow = MutableStateFlow<CardCatalogEntity?>(null)
    private val editingEntryFlow = MutableStateFlow<CollectionItemEntity?>(null)

    private var hydrationJob: Job? = null
    private var languageSyncJob: Job? = null
    private var autoCardSearchJob: Job? = null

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

    init {
        viewModelScope.launch {
            enabledLanguagesFlow.collect { enabled ->
                if (selectedLanguageFlow.value !in enabled) {
                    val fallback = enabled.first()
                    selectedLanguageFlow.value = fallback
                    setsSyncErrorFlow.value = null
                    searchStatusBannerFlow.value = null
                    autoCardSearchJob?.cancel()
                    syncLanguageSets(fallback, force = false)
                }
            }
        }
        viewModelScope.launch {
            cardSearchResultsFlow
                .debounce(180L)
                .collectLatest { results ->
                    if (selectedSetIdFlow.value == null && results.isNotEmpty()) {
                        val unpriced = results.take(30).filter { it.priceUpdatedAt == 0L }
                        if (unpriced.isNotEmpty()) {
                            repository.hydrateCardsMissingPrices(unpriced)
                        }
                    }
                }
        }
    }

    val uiState: StateFlow<SetsUiState> = combine(
        selectedLanguageFlow,
        isLoadingSetsListFlow,
        setsSyncErrorFlow,
        setsQueryFlow,
        setListFilterFlow,
        repository.observeSets(),
        repository.observeSetOwnedCounts(),
        selectedSetIdFlow,
        selectedSetCardsFlow,
        repository.observeGroupedCollection(),
        cardsFilterFlow,
        cardsSortFlow,
        isLoadingSetCardsFlow,
        hydrationStatusFlow,
        inspectedCardIdFlow,
        fallbackInspectedCardFlow,
        cardToAddFlow,
        editingEntryFlow,
        repository.prefsFlow,
        cardSearchResultsFlow,
        isRemoteCardSearchingFlow,
        searchStatusBannerFlow
    ) { values ->
        val selectedLanguage = values[0] as CardLanguage
        val isLoadingSetsList = values[1] as Boolean
        val setsSyncError = values[2] as String?
        val setsQuery = values[3] as String
        val setListFilter = values[4] as SetListFilter
        @Suppress("UNCHECKED_CAST")
        val allSets = values[5] as List<SetEntity>
        @Suppress("UNCHECKED_CAST")
        val ownedTuples = values[6] as List<SetOwnedCountTuple>
        val selectedSetId = values[7] as String?
        @Suppress("UNCHECKED_CAST")
        val rawSetCards = values[8] as List<CardCatalogEntity>
        @Suppress("UNCHECKED_CAST")
        val groupedCollection = values[9] as List<GroupedCollectionCard>
        val cardsFilter = values[10] as SetCardsFilter
        val cardsSort = values[11] as SetCardsSort
        val loadingCards = values[12] as Boolean
        val hydrationText = values[13] as String?
        val inspectedCardId = values[14] as String?
        val fallbackInspected = values[15] as CardCatalogEntity?
        val cardToAdd = values[16] as CardCatalogEntity?
        val editingEntry = values[17] as CollectionItemEntity?
        val prefs = values[18] as com.example.data.local.VaultPrefsSnapshot
        @Suppress("UNCHECKED_CAST")
        val rawCardSearchResults = values[19] as List<CardCatalogEntity>
        val isRemoteCardSearching = values[20] as Boolean
        val searchStatusBanner = values[21] as String?

        val availableLanguages = prefs.orderedEnabledLanguages()
        val effectiveLanguage = if (selectedLanguage in availableLanguages) {
            selectedLanguage
        } else {
            availableLanguages.first()
        }

        val ownedCountMap = ownedTuples.associateBy { it.setId }
        val allProgressById = allSets.associate { set ->
            val owned = ownedCountMap[set.setId]
            val target = maxOf(set.totalCount, set.officialCount)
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
                val effectiveTarget = maxOf(base.targetCount, rawSetCards.size)
                base.copy(targetCount = effectiveTarget)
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
            SetCardsSort.PRICE_ASC -> filteredCards.sortedWith(cardPriceAscComparator(prefs.cardmarketPriceType))
            SetCardsSort.PRICE_DESC -> filteredCards.sortedWith(cardPriceDescComparator(prefs.cardmarketPriceType))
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
            isLoadingSetsList = isLoadingSetsList,
            setsSyncError = setsSyncError,
            setsQuery = setsQuery,
            setListFilter = setListFilter,
            sets = filteredSets,
            cardSearchResults = effectiveCardResults,
            isRemoteCardSearching = isRemoteCardSearching,
            searchStatusBanner = if (cleanQuery.isEmpty()) null else searchStatusBanner,
            totalSetsCount = progressItems.size,
            startedSetsCount = startedCount,
            completedSetsCount = completedCount,
            selectedSet = selectedProgress,
            cardsFilter = cardsFilter,
            cardsSort = cardsSort,
            setCards = sortedCards,
            totalSetCardsLoaded = allChecklistItems.size,
            ownedInSelectedSet = ownedInSet,
            missingInSelectedSet = missingInSet,
            isLoadingSetCards = loadingCards,
            hydrationStatus = hydrationText,
            inspectedCard = resolvedInspectedCard,
            inspectedOwnedGroup = resolvedInspectedGroup,
            cardToAdd = cardToAdd,
            editingEntry = editingEntry,
            preferredCurrency = prefs.preferredCurrency,
            eurPlnRate = prefs.eurPlnRate,
            cardmarketPriceType = prefs.cardmarketPriceType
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
        setsSyncErrorFlow.value = null
        searchStatusBannerFlow.value = null
        autoCardSearchJob?.cancel()
        syncLanguageSets(language, force = false)
        val trimmed = setsQueryFlow.value.trim()
        if (trimmed.length >= 3) {
            autoCardSearchJob = viewModelScope.launch {
                delay(220L)
                if (uiState.value.cardSearchResults.size < 3 && !uiState.value.isRemoteCardSearching) {
                    isRemoteCardSearchingFlow.value = true
                    repository.searchRemoteCards(trimmed, language)
                    isRemoteCardSearchingFlow.value = false
                }
            }
        }
    }

    fun retrySyncLanguageSets() {
        syncLanguageSets(uiState.value.selectedLanguage, force = true)
    }

    private fun syncLanguageSets(language: CardLanguage, force: Boolean) {
        languageSyncJob?.cancel()
        languageSyncJob = viewModelScope.launch {
            isLoadingSetsListFlow.value = true
            setsSyncErrorFlow.value = null
            repository.syncSetsForLanguageIfNeeded(language, force = force)
                .onFailure {
                    setsSyncErrorFlow.value = "Nie udało się pobrać setów (${language.labelPl}). Sprawdź połączenie sieciowe."
                }
            isLoadingSetsListFlow.value = false
        }
    }

    fun updateSetsQuery(query: String) {
        setsQueryFlow.value = query
        searchStatusBannerFlow.value = null
        autoCardSearchJob?.cancel()
        val trimmed = query.trim()
        val activeLang = uiState.value.selectedLanguage
        if (trimmed.length >= 3) {
            autoCardSearchJob = viewModelScope.launch {
                delay(450L)
                if (uiState.value.cardSearchResults.size < 3 && !uiState.value.isRemoteCardSearching) {
                    isRemoteCardSearchingFlow.value = true
                    repository.searchRemoteCards(trimmed, activeLang)
                    isRemoteCardSearchingFlow.value = false
                }
            }
        }
    }

    fun submitSearch() {
        val currentQuery = setsQueryFlow.value.trim()
        if (currentQuery.isEmpty()) return
        autoCardSearchJob?.cancel()
        val canRemote = currentQuery.length >= 2 || (currentQuery.length == 1 && currentQuery[0].isDigit())
        if (!canRemote) return
        val activeLang = uiState.value.selectedLanguage
        viewModelScope.launch {
            isRemoteCardSearchingFlow.value = true
            searchStatusBannerFlow.value = null
            repository.searchRemoteCards(currentQuery, activeLang)
                .onSuccess { found ->
                    if (found.isEmpty() && uiState.value.sets.isEmpty() && uiState.value.cardSearchResults.isEmpty()) {
                        searchStatusBannerFlow.value = "Nie znaleziono setów ani kart (${activeLang.labelPl}) dla \"$currentQuery\"."
                    } else if (found.isNotEmpty() && uiState.value.cardSearchResults.isEmpty()) {
                        searchStatusBannerFlow.value = "Dodano ${found.size} kart (${activeLang.shortBadge}) do katalogu."
                    }
                }
                .onFailure {
                    searchStatusBannerFlow.value = "Brak sieci — wyświetlam wyniki wyłącznie z zapisanego katalogu."
                }
            isRemoteCardSearchingFlow.value = false
        }
    }

    fun selectSetListFilter(filter: SetListFilter) {
        setListFilterFlow.value = filter
    }

    fun openSet(setId: String) {
        selectedSetIdFlow.value = setId
        cardsFilterFlow.value = SetCardsFilter.ALL
        cardsSortFlow.value = SetCardsSort.NUMBER
        syncAndHydrateSet(setId, forceSync = false)
    }

    fun refreshSelectedSet() {
        val setId = selectedSetIdFlow.value ?: return
        syncAndHydrateSet(setId, forceSync = true)
    }

    private fun syncAndHydrateSet(setId: String, forceSync: Boolean) {
        hydrationJob?.cancel()
        hydrationJob = viewModelScope.launch {
            isLoadingSetCardsFlow.value = true
            hydrationStatusFlow.value = null
            val existingSet = uiState.value.selectedSet?.set
            if (forceSync || existingSet?.cardsSynced != true || uiState.value.totalSetCardsLoaded == 0) {
                repository.syncSetCardsById(setId)
            }
            isLoadingSetCardsFlow.value = false

            repository.hydrateSetCardDetails(setId, force = forceSync) { done, total ->
                hydrationStatusFlow.value = if (done < total) {
                    "Pobieranie rzadkości i cen: $done / $total…"
                } else {
                    null
                }
            }
            hydrationStatusFlow.value = null
        }
    }

    fun closeSet() {
        hydrationJob?.cancel()
        hydrationStatusFlow.value = null
        isLoadingSetCardsFlow.value = false
        selectedSetIdFlow.value = null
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
        viewModelScope.launch {
            val fresh = repository.fetchCardDetailAndCache(card.cardId)
            if (fresh != null && inspectedCardIdFlow.value == card.cardId) {
                fallbackInspectedCardFlow.value = fresh
            }
        }
    }

    fun dismissCardDetail() {
        inspectedCardIdFlow.value = null
        fallbackInspectedCardFlow.value = null
    }

    fun startAddCard(card: CardCatalogEntity) {
        cardToAddFlow.value = card
        viewModelScope.launch {
            val fresh = repository.fetchCardDetailAndCache(card.cardId)
            if (fresh != null && cardToAddFlow.value?.cardId == card.cardId) {
                cardToAddFlow.value = fresh
            }
        }
    }

    fun dismissAddCard() {
        cardToAddFlow.value = null
    }

    fun confirmAddCard(
        card: CardCatalogEntity,
        variant: CardVariant,
        condition: CardCondition,
        quantity: Int,
        purchasePricePln: Double
    ) {
        viewModelScope.launch {
            repository.addCardToCollection(
                card = card,
                variant = variant,
                condition = condition,
                quantity = quantity,
                purchasePricePln = purchasePricePln,
                queuePriceFetch = true
            )
            cardToAddFlow.value = null
            if (setsQueryFlow.value.isNotBlank() && selectedSetIdFlow.value == null) {
                searchStatusBannerFlow.value = "Dodano ${card.name} (${variant.labelPl}) ×$quantity i zakolejkowano wycenę Cardmarket."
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
        purchasePricePln: Double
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

    class Factory(private val repository: PokeVaultRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SetsViewModel(repository) as T
        }
    }
}

private fun cardDisplayPriceEur(
    card: CardCatalogEntity,
    priceType: CardmarketPriceType
): Double {
    val primary = if (card.hasNormal) CardVariant.NORMAL else CardVariant.HOLO
    return card.priceEurForVariant(primary, priceType)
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

private fun cardPriceAscComparator(priceType: CardmarketPriceType) = Comparator<SetCardChecklistItem> { a, b ->
    CardSortUtils.comparePositivePricesAsc(
        priceA = cardDisplayPriceEur(a.card, priceType),
        priceB = cardDisplayPriceEur(b.card, priceType),
        cardA = a.card,
        cardB = b.card
    )
}

private fun cardPriceDescComparator(priceType: CardmarketPriceType) = Comparator<SetCardChecklistItem> { a, b ->
    CardSortUtils.comparePositivePricesDesc(
        priceA = cardDisplayPriceEur(a.card, priceType),
        priceB = cardDisplayPriceEur(b.card, priceType),
        cardA = a.card,
        cardB = b.card
    )
}

package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionItemEntity
import com.example.data.repository.PokeVaultRepository
import com.example.domain.model.CardCondition
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardVariant
import com.example.domain.model.GroupedCollectionCard
import com.example.domain.model.PortfolioSummary
import com.example.domain.model.cardLanguage
import com.example.domain.model.isSpecialRarityBucket
import com.example.domain.model.normalizedRarityBucket
import com.example.ui.util.CardSortUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class CollectionLanguageFilter(val label: String) {
    ALL("Wszystkie"),
    EN("EN"),
    JA("JA")
}

enum class CollectionCardsFilter(val label: String) {
    ALL("Wszystkie"),
    SPECIAL("Specjalne"),
    HOLO("Holo"),
    REVERSE("Reverse"),
    DUPLICATES("Duplikaty")
}

enum class CollectionCardsSort(val label: String, val shortLabel: String) {
    DEFAULT("Domyślnie (ostatnio dodane)", "Ostatnie"),
    RARITY_ASC("Rzadkość rosnąco", "Rzadkość ↑"),
    RARITY_DESC("Rzadkość malejąco", "Rzadkość ↓"),
    NUMBER("Numer karty", "Numer")
}

data class CollectionUiState(
    val summary: PortfolioSummary = PortfolioSummary(),
    val cards: List<GroupedCollectionCard> = emptyList(),
    val allCards: List<GroupedCollectionCard> = emptyList(),
    val availableLanguages: List<CardLanguage> = CardLanguage.entries,
    val languageFilter: CollectionLanguageFilter = CollectionLanguageFilter.ALL,
    val cardsFilter: CollectionCardsFilter = CollectionCardsFilter.ALL,
    val cardsSort: CollectionCardsSort = CollectionCardsSort.DEFAULT,
    val selectedCardId: String? = null,
    val cardToAdd: CardCatalogEntity? = null,
    val editingEntry: CollectionItemEntity? = null,
    val emptySpotlightCard: CardCatalogEntity? = null
) {
    val hasAnyCards: Boolean get() = allCards.isNotEmpty()
}

class CollectionViewModel(
    private val repository: PokeVaultRepository
) : ViewModel() {

    private val selectedCardId = MutableStateFlow<String?>(null)
    private val cardToAddFlow = MutableStateFlow<CardCatalogEntity?>(null)
    private val editingEntry = MutableStateFlow<CollectionItemEntity?>(null)
    private val languageFilterFlow = MutableStateFlow(CollectionLanguageFilter.ALL)
    private val cardsFilterFlow = MutableStateFlow(CollectionCardsFilter.ALL)
    private val cardsSortFlow = MutableStateFlow(CollectionCardsSort.DEFAULT)

    init {
        viewModelScope.launch {
            repository.ensureEmptySpotlightCardPicked()
        }
        viewModelScope.launch {
            repository.prefsFlow
                .map { it.orderedEnabledLanguages() }
                .distinctUntilChanged()
                .collect { enabled ->
                    val current = languageFilterFlow.value
                    if (enabled.size <= 1 || !isFilterAllowedForLanguages(current, enabled)) {
                        languageFilterFlow.value = CollectionLanguageFilter.ALL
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
        cardsSortFlow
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
        val sort = values[9] as CollectionCardsSort

        val availableLanguages = prefs.orderedEnabledLanguages()
        val effectiveLanguageFilter = if (
            availableLanguages.size <= 1 || !isFilterAllowedForLanguages(langFilter, availableLanguages)
        ) {
            CollectionLanguageFilter.ALL
        } else {
            langFilter
        }

        val filteredAndSorted = applyCollectionFilterAndSort(
            cards = allCards,
            filter = filter,
            sort = sort,
            languageFilter = effectiveLanguageFilter
        )

        CollectionUiState(
            summary = summary,
            cards = filteredAndSorted,
            allCards = allCards,
            availableLanguages = availableLanguages,
            languageFilter = effectiveLanguageFilter,
            cardsFilter = filter,
            cardsSort = sort,
            selectedCardId = selId,
            cardToAdd = addCard,
            editingEntry = editItem,
            emptySpotlightCard = spotlight
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CollectionUiState()
    )

    fun setLanguageFilter(filter: CollectionLanguageFilter) {
        languageFilterFlow.value = filter
    }

    fun setCardsFilter(filter: CollectionCardsFilter) {
        cardsFilterFlow.value = filter
    }

    fun setCardsSort(sort: CollectionCardsSort) {
        cardsSortFlow.value = sort
    }

    fun selectCard(cardId: String?) {
        selectedCardId.value = cardId
        if (cardId == null) {
            cardToAddFlow.value = null
            editingEntry.value = null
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
        }
    }

    fun startEditingEntry(entry: CollectionItemEntity?) {
        editingEntry.value = entry
    }

    fun updateEntry(
        entryId: Long,
        variant: CardVariant,
        condition: CardCondition,
        quantity: Int
    ) {
        viewModelScope.launch {
            repository.updateCollectionEntry(entryId, variant, condition, quantity)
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

    private fun isFilterAllowedForLanguages(
        filter: CollectionLanguageFilter,
        enabled: List<CardLanguage>
    ): Boolean = when (filter) {
        CollectionLanguageFilter.ALL -> true
        CollectionLanguageFilter.EN -> CardLanguage.ENGLISH in enabled
        CollectionLanguageFilter.JA -> CardLanguage.JAPANESE in enabled
    }

    class Factory(private val repository: PokeVaultRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CollectionViewModel(repository) as T
        }
    }
}

internal fun applyCollectionFilterAndSort(
    cards: List<GroupedCollectionCard>,
    filter: CollectionCardsFilter,
    sort: CollectionCardsSort,
    languageFilter: CollectionLanguageFilter = CollectionLanguageFilter.ALL
): List<GroupedCollectionCard> {
    val filtered = cards.filter { grouped ->
        val matchesLanguage = when (languageFilter) {
            CollectionLanguageFilter.ALL -> true
            CollectionLanguageFilter.EN -> grouped.card.cardLanguage() == CardLanguage.ENGLISH
            CollectionLanguageFilter.JA -> grouped.card.cardLanguage() == CardLanguage.JAPANESE
        }
        val matchesVariantOrRarity = when (filter) {
            CollectionCardsFilter.ALL -> true
            CollectionCardsFilter.SPECIAL -> isSpecialRarityBucket(grouped.card.normalizedRarityBucket())
            CollectionCardsFilter.HOLO -> grouped.entries.any {
                it.item.variant == CardVariant.HOLO.name ||
                    it.item.variant == CardVariant.FIRST_EDITION.name
            }
            CollectionCardsFilter.REVERSE -> grouped.entries.any {
                it.item.variant == CardVariant.REVERSE_HOLO.name
            }
            CollectionCardsFilter.DUPLICATES -> grouped.totalQuantity > 1
        }
        matchesLanguage && matchesVariantOrRarity
    }
    return when (sort) {
        CollectionCardsSort.DEFAULT -> filtered
        CollectionCardsSort.NUMBER -> filtered.sortedWith { a, b ->
            CardSortUtils.compareByNumber(a.card, b.card)
        }
        CollectionCardsSort.RARITY_ASC -> filtered.sortedWith { a, b ->
            CardSortUtils.compareByRarityAsc(a.card, b.card)
        }
        CollectionCardsSort.RARITY_DESC -> filtered.sortedWith { a, b ->
            CardSortUtils.compareByRarityDesc(a.card, b.card)
        }
    }
}

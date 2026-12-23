package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.CardCatalogEntity
import com.example.data.repository.PokeVaultRepository
import com.example.domain.model.CardCondition
import com.example.domain.model.CardVariant
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.GroupedCollectionCard
import com.example.scanner.ScannerPhotoProcessor
import com.example.scanner.ScoredCardMatch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ScannerUiState(
    val isAnalyzing: Boolean = false,
    val indexingProgress: Pair<Int, Int>? = null,
    val topMatches: List<ScoredCardMatch> = emptyList(),
    val detectedNumber: String? = null,
    val detectedName: String? = null,
    val errorMessage: String? = null,
    val inspectedCard: CardCatalogEntity? = null,
    val inspectedOwnedGroup: GroupedCollectionCard? = null,
    val eurPlnRate: Double = 4.30,
    val priceType: CardmarketPriceType = CardmarketPriceType.AVG,
    val hasCatalogData: Boolean = true
)

class ScannerViewModel(
    private val repository: PokeVaultRepository
) : ViewModel() {

    private val isAnalyzingFlow = MutableStateFlow(false)
    private val indexingProgressFlow = MutableStateFlow<Pair<Int, Int>?>(null)
    private val topMatchesFlow = MutableStateFlow<List<ScoredCardMatch>>(emptyList())
    private val detectedInfoFlow = MutableStateFlow<Pair<String?, String?>>(null to null)
    private val errorMessageFlow = MutableStateFlow<String?>(null)
    private val inspectedCardFlow = MutableStateFlow<CardCatalogEntity?>(null)

    @Volatile
    private var cachedCards: List<CardCatalogEntity>? = null
    @Volatile
    private var cachedHashes: List<com.example.data.local.CardVisualHashEntity>? = null

    init {
        viewModelScope.launch {
            repository.ensureVisualHashesIndexed { done, total ->
                indexingProgressFlow.value = if (done < total) done to total else null
            }
            indexingProgressFlow.value = null
            // Preload catalog & visual hashes into memory for instant scanning
            cachedCards = repository.getCardsForScanner()
            cachedHashes = repository.getVisualHashesForScanner()
        }
    }

    val uiState: StateFlow<ScannerUiState> = combine(
        isAnalyzingFlow,
        indexingProgressFlow,
        topMatchesFlow,
        detectedInfoFlow,
        errorMessageFlow,
        inspectedCardFlow,
        repository.observeGroupedCollection(),
        repository.prefsFlow
    ) { values ->
        val isAnalyzing = values[0] as Boolean
        @Suppress("UNCHECKED_CAST")
        val indexingProgress = values[1] as Pair<Int, Int>?
        @Suppress("UNCHECKED_CAST")
        val topMatches = values[2] as List<ScoredCardMatch>
        @Suppress("UNCHECKED_CAST")
        val detectedInfo = values[3] as Pair<String?, String?>
        val errorMessage = values[4] as String?
        val inspectedCard = values[5] as CardCatalogEntity?
        @Suppress("UNCHECKED_CAST")
        val groupedCollection = values[6] as List<GroupedCollectionCard>
        val prefs = values[7] as com.example.data.local.VaultPrefsSnapshot

        val ownedGroup = inspectedCard?.let { card ->
            groupedCollection.firstOrNull { it.card.cardId == card.cardId }
        }
        val priceType = runCatching { CardmarketPriceType.valueOf(prefs.priceMetricMode) }
            .getOrDefault(CardmarketPriceType.AVG)

        ScannerUiState(
            isAnalyzing = isAnalyzing,
            indexingProgress = indexingProgress,
            topMatches = topMatches,
            detectedNumber = detectedInfo.first,
            detectedName = detectedInfo.second,
            errorMessage = errorMessage,
            inspectedCard = inspectedCard,
            inspectedOwnedGroup = ownedGroup,
            eurPlnRate = prefs.eurPlnRate,
            priceType = priceType,
            hasCatalogData = prefs.databaseCardsCount > 0 || prefs.installedModules.isNotEmpty()
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ScannerUiState()
    )

    fun analyzeViewportPhoto(viewportBitmap: Bitmap, frameNormalized: RectF? = null) {
        if (isAnalyzingFlow.value) return
        viewModelScope.launch {
            isAnalyzingFlow.value = true
            errorMessageFlow.value = null
            topMatchesFlow.value = emptyList()
            detectedInfoFlow.value = null to null
            var detectedCardBitmap: Bitmap? = null
            try {
                val cards = cachedCards?.takeIf { it.isNotEmpty() } ?: repository.getCardsForScanner().also {
                    cachedCards = it
                }
                if (cards.isEmpty()) {
                    errorMessageFlow.value = "Brak zaimportowanych kart w bazie. Zaimportuj moduły w Ustawieniach."
                    return@launch
                }
                val hashes = cachedHashes ?: repository.getVisualHashesForScanner().also {
                    cachedHashes = it
                }
                detectedCardBitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    ScannerPhotoProcessor.detectAndCropCard(viewportBitmap, frameNormalized)
                }
                val result = ScannerPhotoProcessor.analyzeCardBitmap(
                    cardBitmap = detectedCardBitmap,
                    catalogCards = cards,
                    visualHashes = hashes
                )
                detectedInfoFlow.value = result.detectedNumber to result.detectedName
                if (result.topMatches.isEmpty()) {
                    errorMessageFlow.value = "Nie udało się rozpoznać karty. Spróbuj ponownie przy lepszym świetle."
                } else if (result.isConfidentSingleMatch) {
                    inspectedCardFlow.value = result.topMatches.first().card
                } else {
                    topMatchesFlow.value = result.topMatches
                }
            } catch (t: Throwable) {
                errorMessageFlow.value = "Błąd analizy zdjęcia: ${t.localizedMessage ?: "nieznany błąd"}"
            } finally {
                detectedCardBitmap?.recycle()
                isAnalyzingFlow.value = false
            }
        }
    }

    fun selectCandidate(card: CardCatalogEntity) {
        topMatchesFlow.value = emptyList()
        inspectedCardFlow.value = card
    }

    fun dismissCandidates() {
        topMatchesFlow.value = emptyList()
        errorMessageFlow.value = null
    }

    fun dismissInspectedCard() {
        inspectedCardFlow.value = null
    }

    fun clearError() {
        errorMessageFlow.value = null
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
                purchasePricePln = purchasePricePln
            )
        }
    }

    fun updateEntry(
        entryId: Long,
        variant: CardVariant,
        condition: CardCondition,
        quantity: Int,
        purchasePricePln: Double
    ) {
        viewModelScope.launch {
            repository.updateCollectionEntry(
                entryId = entryId,
                variant = variant,
                condition = condition,
                quantity = quantity,
                purchasePricePln = purchasePricePln
            )
        }
    }

    fun deleteEntry(entryId: Long) {
        viewModelScope.launch {
            repository.deleteCollectionEntry(entryId)
        }
    }

    fun refreshCardPrice(card: CardCatalogEntity) {
        viewModelScope.launch {
            val updated = repository.refreshPriceForCard(card, force = true)
            if (inspectedCardFlow.value?.cardId == updated.cardId) {
                inspectedCardFlow.value = updated
            }
        }
    }

    fun setManualCardPrice(cardId: String, pricePln: Double?) {
        viewModelScope.launch {
            repository.setManualCardPricePln(cardId, pricePln)
            val current = inspectedCardFlow.value
            if (current != null && current.cardId == cardId) {
                inspectedCardFlow.value = current.copy(manualPricePln = pricePln)
            }
        }
    }

    class Factory(private val repository: PokeVaultRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ScannerViewModel(repository) as T
        }
    }
}

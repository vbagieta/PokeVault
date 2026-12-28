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
import com.example.domain.model.cardNumberGroupKey
import com.example.domain.model.sortedPrintVariants
import com.example.scanner.DetectedCardLanguage
import com.example.scanner.ScanMatchResult
import com.example.scanner.ScannerCardIndex
import com.example.scanner.ScannerPhotoProcessor
import com.example.scanner.ScoredCardMatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class ScannerUiState(
    val isAnalyzing: Boolean = false,
    val matches: List<ScoredCardMatch> = emptyList(),
    val detectedNumber: String? = null,
    val isPromoDetected: Boolean = false,
    val detectedSetCode: String? = null,
    val detectedJpRarity: String? = null,
    val detectedLanguage: DetectedCardLanguage? = null,
    val errorMessage: String? = null,
    val inspectedCard: CardCatalogEntity? = null,
    val inspectedVariantCards: List<CardCatalogEntity> = emptyList(),
    val inspectedOwnedGroup: GroupedCollectionCard? = null,
    val eurPlnRate: Double = 4.30,
    val priceType: CardmarketPriceType = CardmarketPriceType.AVG,
    val hasCatalogData: Boolean = true
)

private data class DetectedHintsSlice(
    val isPromo: Boolean = false,
    val setCode: String? = null,
    val jpRarity: String? = null,
    val language: DetectedCardLanguage? = null
)

class ScannerViewModel(
    private val repository: PokeVaultRepository
) : ViewModel() {

    private val isAnalyzingFlow = MutableStateFlow(false)
    private val matchesFlow = MutableStateFlow<List<ScoredCardMatch>>(emptyList())
    private val detectedNumberFlow = MutableStateFlow<String?>(null)
    private val detectedHintsFlow = MutableStateFlow(DetectedHintsSlice())
    private val errorMessageFlow = MutableStateFlow<String?>(null)
    private val inspectedCardFlow = MutableStateFlow<CardCatalogEntity?>(null)
    private val inspectedVariantsFlow = MutableStateFlow<List<CardCatalogEntity>>(emptyList())

    private val cacheMutex = Mutex()
    @Volatile
    private var cachedIndex: ScannerCardIndex? = null

    init {
        viewModelScope.launch {
            ensureIndexLoaded()
        }
    }

    private suspend fun ensureIndexLoaded(): ScannerCardIndex = cacheMutex.withLock {
        cachedIndex?.let { return@withLock it }
        val allCards = repository.getCardsForScanner()
        val allSets = repository.getSetsForScanner()
        withContext(Dispatchers.Default) {
            ScannerCardIndex(allCards, allSets)
        }.also { cachedIndex = it }
    }

    val uiState: StateFlow<ScannerUiState> = combine(
        isAnalyzingFlow,
        matchesFlow,
        detectedNumberFlow,
        detectedHintsFlow,
        errorMessageFlow,
        inspectedCardFlow,
        inspectedVariantsFlow,
        repository.observeGroupedCollection(),
        repository.prefsFlow
    ) { values ->
        val isAnalyzing = values[0] as Boolean
        @Suppress("UNCHECKED_CAST")
        val matches = values[1] as List<ScoredCardMatch>
        val detectedNumber = values[2] as String?
        val hints = values[3] as DetectedHintsSlice
        val errorMessage = values[4] as String?
        val inspected = values[5] as CardCatalogEntity?
        @Suppress("UNCHECKED_CAST")
        val inspectedVariantsRaw = values[6] as List<CardCatalogEntity>
        @Suppress("UNCHECKED_CAST")
        val grouped = values[7] as List<GroupedCollectionCard>
        val prefs = values[8] as com.example.data.local.VaultPrefsSnapshot

        val ownedMap = grouped.associateBy { it.card.cardId }
        val resolvedVariants = if (inspected != null) {
            val basePool = if (inspectedVariantsRaw.isNotEmpty()) inspectedVariantsRaw else listOf(inspected)
            basePool
                .map { ownedMap[it.cardId]?.card ?: it }
                .distinctBy { it.cardId }
                .sortedPrintVariants()
        } else {
            emptyList()
        }
        val resolvedCard = inspected?.let { target ->
            resolvedVariants.firstOrNull { it.cardId == target.cardId }
                ?: ownedMap[target.cardId]?.card
                ?: target
        }
        val resolvedOwnedGroup = resolvedCard?.let { primary ->
            aggregateOwnedGroup(
                primaryCard = primary,
                variantCards = resolvedVariants.ifEmpty { listOf(primary) },
                ownedGroupByCardId = ownedMap
            )
        }
        val priceType = runCatching { CardmarketPriceType.valueOf(prefs.priceMetricMode) }
            .getOrDefault(CardmarketPriceType.AVG)

        ScannerUiState(
            isAnalyzing = isAnalyzing,
            matches = matches,
            detectedNumber = detectedNumber,
            isPromoDetected = hints.isPromo,
            detectedSetCode = hints.setCode,
            detectedJpRarity = hints.jpRarity,
            detectedLanguage = hints.language,
            errorMessage = errorMessage,
            inspectedCard = resolvedCard,
            inspectedVariantCards = resolvedVariants,
            inspectedOwnedGroup = resolvedOwnedGroup,
            eurPlnRate = prefs.eurPlnRate,
            priceType = priceType,
            hasCatalogData = prefs.databaseCardsCount > 0 || prefs.installedModules.isNotEmpty()
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ScannerUiState()
    )

    /**
     * Primary fast path: analyzes a native-resolution corner strip decoded directly from the JPEG via BitmapRegionDecoder.
     * Ownership of [stripBitmap] is transferred here and recycled in finally.
     */
    fun analyzeNativeCornerStrip(stripBitmap: Bitmap) {
        if (isAnalyzingFlow.value) {
            stripBitmap.recycle()
            return
        }
        viewModelScope.launch {
            isAnalyzingFlow.value = true
            resetResults()
            try {
                val cardIndex = ensureIndexLoaded()
                if (cardIndex.catalogCards.isEmpty()) {
                    errorMessageFlow.value = "Brak zaimportowanych kart w bazie. Zaimportuj moduły w Ustawieniach."
                    return@launch
                }
                val result = ScannerPhotoProcessor.analyzeNumberStrip(
                    stripBitmap = stripBitmap,
                    cardIndex = cardIndex
                )
                applyScanResult(result)
            } catch (t: Throwable) {
                errorMessageFlow.value = "Błąd analizy zdjęcia: ${t.localizedMessage ?: "nieznany błąd"}"
            } finally {
                stripBitmap.recycle()
                isAnalyzingFlow.value = false
            }
        }
    }

    /**
     * Fallback path when CameraX ImageCapture fails and only PreviewView's snapshot bitmap is available.
     */
    fun analyzeViewportPhoto(viewportBitmap: Bitmap, frameNormalized: RectF? = null) {
        if (isAnalyzingFlow.value) return
        viewModelScope.launch {
            isAnalyzingFlow.value = true
            resetResults()
            var numberStripBitmap: Bitmap? = null
            try {
                val cardIndex = ensureIndexLoaded()
                if (cardIndex.catalogCards.isEmpty()) {
                    errorMessageFlow.value = "Brak zaimportowanych kart w bazie. Zaimportuj moduły w Ustawieniach."
                    return@launch
                }
                numberStripBitmap = withContext(Dispatchers.Default) {
                    ScannerPhotoProcessor.cropNumberStrip(viewportBitmap, frameNormalized)
                }
                val result = ScannerPhotoProcessor.analyzeNumberStrip(
                    stripBitmap = numberStripBitmap,
                    cardIndex = cardIndex
                )
                applyScanResult(result)
            } catch (t: Throwable) {
                errorMessageFlow.value = "Błąd analizy zdjęcia: ${t.localizedMessage ?: "nieznany błąd"}"
            } finally {
                numberStripBitmap?.recycle()
                isAnalyzingFlow.value = false
            }
        }
    }

    private fun resetResults() {
        errorMessageFlow.value = null
        matchesFlow.value = emptyList()
        detectedNumberFlow.value = null
        detectedHintsFlow.value = DetectedHintsSlice()
    }

    private fun findSiblingVariants(card: CardCatalogEntity, extraPool: List<CardCatalogEntity> = emptyList()): List<CardCatalogEntity> {
        val groupKey = card.cardNumberGroupKey()
        val fromIndex = cachedIndex?.catalogCards
            ?.filter { it.setId == card.setId && it.cardNumberGroupKey() == groupKey }
            .orEmpty()
        val fromExtra = extraPool.filter { it.setId == card.setId && it.cardNumberGroupKey() == groupKey }
        return (listOf(card) + fromExtra + fromIndex)
            .distinctBy { it.cardId }
            .sortedPrintVariants()
    }

    private fun applyScanResult(result: ScanMatchResult) {
        detectedNumberFlow.value = result.detectedNumber
        detectedHintsFlow.value = DetectedHintsSlice(
            isPromo = result.isPromoDetected,
            setCode = result.detectedSetCode,
            jpRarity = result.detectedJpRarity,
            language = result.detectedLanguage
        )
        if (result.matches.isEmpty()) {
            errorMessageFlow.value = if (result.detectedNumber != null) {
                "Nie znaleziono kart dla kodu ${result.detectedNumber}."
            } else {
                "Nie odczytano kodu z rogu karty. Zbliż obiektyw do numeru i spróbuj ponownie."
            }
            return
        }

        // Collapse print variants of the same card in the same set (e.g. Ascended Heroes Poké Ball / Master Ball / Normal)
        val groupedByCard = result.matches.groupBy { it.card.setId to it.card.cardNumberGroupKey() }
        if (groupedByCard.size == 1 || result.isConfidentSingleMatch) {
            val firstGroupCards = groupedByCard.values.first().map { it.card }
            val variants = findSiblingVariants(firstGroupCards.first(), firstGroupCards)
            inspectedVariantsFlow.value = variants
            inspectedCardFlow.value = variants.first()
        } else {
            // Keep one representative row per unique card (setId + number group) in the picker sheet
            matchesFlow.value = groupedByCard.values.map { group ->
                val best = group.maxByOrNull { it.score } ?: group.first()
                val primary = group.map { it.card }.sortedPrintVariants().first()
                best.copy(card = primary)
            }
        }
    }

    fun selectCandidate(card: CardCatalogEntity) {
        matchesFlow.value = emptyList()
        val variants = findSiblingVariants(card)
        inspectedVariantsFlow.value = variants
        inspectedCardFlow.value = variants.firstOrNull { it.cardId == card.cardId } ?: variants.first()
    }

    fun dismissCandidates() {
        matchesFlow.value = emptyList()
        detectedNumberFlow.value = null
        detectedHintsFlow.value = DetectedHintsSlice()
    }

    fun dismissInspectedCard() {
        inspectedCardFlow.value = null
        inspectedVariantsFlow.value = emptyList()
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
            repository.addCardToCollection(card, variant, condition, quantity, purchasePricePln)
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
            repository.updateCollectionEntry(entryId, variant, condition, quantity, purchasePricePln)
        }
    }

    fun deleteEntry(entryId: Long) {
        viewModelScope.launch {
            repository.deleteCollectionEntry(entryId)
        }
    }

    fun refreshCardPrice(card: CardCatalogEntity) {
        viewModelScope.launch {
            val refreshed = repository.refreshPriceForCard(card, force = true)
            if (inspectedCardFlow.value?.cardId == refreshed.cardId) {
                inspectedCardFlow.value = refreshed
            }
            if (inspectedVariantsFlow.value.any { it.cardId == refreshed.cardId }) {
                inspectedVariantsFlow.value = inspectedVariantsFlow.value.map {
                    if (it.cardId == refreshed.cardId) refreshed else it
                }
            }
        }
    }

    fun setManualCardPrice(cardId: String, pricePln: Double?) {
        viewModelScope.launch {
            repository.setManualCardPricePln(cardId, pricePln)
        }
    }

    class Factory(private val repository: PokeVaultRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ScannerViewModel(repository) as T
        }
    }
}

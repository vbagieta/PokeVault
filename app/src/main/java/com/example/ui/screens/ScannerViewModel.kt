package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.CardCatalogEntity
import com.example.data.repository.PokeVaultRepository
import com.example.domain.model.CardCondition
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardVariant
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.DisplayCurrency
import com.example.domain.model.OcrMatchCandidate
import com.example.domain.model.OcrMatchResolution
import com.example.domain.model.ScoredOcrCandidate
import com.example.domain.model.availableVariants
import com.example.domain.model.isBasicEnergy
import com.example.scanner.CardOcrParser
import com.example.scanner.OcrObservedLine
import com.example.scanner.OcrStabilizer
import com.example.scanner.OcrTitleScript
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

data class AutoAddedToastState(
    val entryId: Long,
    val card: CardCatalogEntity,
    val cardName: String,
    val displayNumber: String,
    val currentVariant: CardVariant,
    val availableVariants: List<CardVariant>,
    val variantLabel: String = currentVariant.labelPl
)

data class ScannerUiState(
    val autoAddMode: Boolean = false,
    val torchEnabled: Boolean = false,
    val liveDetectedNumber: String? = null,
    val liveDetectedTitle: String? = null,
    val isTitleZoneDetected: Boolean = false,
    val isNumberZoneDetected: Boolean = false,
    val detectedTitleScript: OcrTitleScript = OcrTitleScript.NONE,
    val matchedCandidate: OcrMatchCandidate? = null,
    val ambiguousCandidates: List<ScoredOcrCandidate> = emptyList(),
    val ambiguousReason: String? = null,
    val autoAddedBanner: AutoAddedToastState? = null,
    val hudStatus: String = "Tryb potwierdzania",
    val eurPlnRate: Double = 4.30,
    val cardmarketPriceType: CardmarketPriceType = CardmarketPriceType.TREND,
    val preferredCurrency: DisplayCurrency = DisplayCurrency.PLN,
    val enabledLanguages: Set<CardLanguage> = CardLanguage.entries.toSet()
)

class ScannerViewModel(
    private val repository: PokeVaultRepository
) : ViewModel() {

    private companion object {
        const val AUTO_ADD_COOLDOWN_MS = 2200L
    }

    private val stabilizer = OcrStabilizer(requiredConsistentFrames = 2, windowMillis = 1800L)

    private data class ZoneTelemetry(
        val detectedNumber: String? = null,
        val detectedTitle: String? = null,
        val isTitleZoneDetected: Boolean = false,
        val isNumberZoneDetected: Boolean = false,
        val detectedTitleScript: OcrTitleScript = OcrTitleScript.NONE
    )

    private val torchFlow = MutableStateFlow(false)
    private val zoneTelemetryFlow = MutableStateFlow(ZoneTelemetry())
    private val matchedCandidateFlow = MutableStateFlow<OcrMatchCandidate?>(null)
    private val ambiguousCandidatesFlow = MutableStateFlow<List<ScoredOcrCandidate>>(emptyList())
    private val ambiguousReasonFlow = MutableStateFlow<String?>(null)
    private val autoAddedBannerFlow = MutableStateFlow<AutoAddedToastState?>(null)
    private val hudStatusFlow = MutableStateFlow<String?>(null)

    private val isProcessingFrame = AtomicBoolean(false)
    private val isResolvingMatch = AtomicBoolean(false)
    private var undoHideJob: Job? = null

    @Volatile
    private var lastAutoAddedCardId: String? = null

    @Volatile
    private var lastAutoAddedAtMillis: Long = 0L

    @Volatile
    private var leftFrameSinceAutoAdd: Boolean = true

    @Volatile
    private var lastSeenNormalizedCode: String? = null

    init {
        viewModelScope.launch {
            repository.prefsFlow
                .map { it.enabledLanguages }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    stabilizer.reset()
                    leftFrameSinceAutoAdd = true
                    lastSeenNormalizedCode = null
                    zoneTelemetryFlow.value = ZoneTelemetry()
                }
        }
    }

    val uiState: StateFlow<ScannerUiState> = combine(
        repository.prefsFlow,
        torchFlow,
        zoneTelemetryFlow,
        matchedCandidateFlow,
        ambiguousCandidatesFlow,
        ambiguousReasonFlow,
        autoAddedBannerFlow,
        hudStatusFlow
    ) { values ->
        val prefs = values[0] as com.example.data.local.VaultPrefsSnapshot
        val torch = values[1] as Boolean
        val zoneTelemetry = values[2] as ZoneTelemetry
        val candidate = values[3] as OcrMatchCandidate?
        @Suppress("UNCHECKED_CAST")
        val ambiguous = values[4] as List<ScoredOcrCandidate>
        val ambiguousReason = values[5] as String?
        val autoBanner = values[6] as AutoAddedToastState?
        val rawStatus = values[7] as String?
        val modeStatus = if (prefs.scannerAutoAdd) "Auto-Add aktywny" else "Tryb potwierdzania"

        ScannerUiState(
            autoAddMode = prefs.scannerAutoAdd,
            torchEnabled = torch,
            liveDetectedNumber = zoneTelemetry.detectedNumber,
            liveDetectedTitle = zoneTelemetry.detectedTitle,
            isTitleZoneDetected = zoneTelemetry.isTitleZoneDetected,
            isNumberZoneDetected = zoneTelemetry.isNumberZoneDetected,
            detectedTitleScript = zoneTelemetry.detectedTitleScript,
            matchedCandidate = candidate,
            ambiguousCandidates = ambiguous,
            ambiguousReason = ambiguousReason,
            autoAddedBanner = autoBanner,
            hudStatus = rawStatus ?: modeStatus,
            eurPlnRate = prefs.eurPlnRate,
            cardmarketPriceType = prefs.cardmarketPriceType,
            preferredCurrency = prefs.preferredCurrency,
            enabledLanguages = prefs.enabledLanguages
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ScannerUiState()
    )

    fun toggleTorch() {
        torchFlow.value = !torchFlow.value
    }

    fun setTorch(enabled: Boolean) {
        torchFlow.value = enabled
    }

    fun setAutoAddMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.setScannerAutoAdd(enabled)
            stabilizer.reset()
            leftFrameSinceAutoAdd = true
            hudStatusFlow.value = null
        }
    }

    fun onOcrLines(orderedLines: List<String>) {
        onOcrObservedLines(orderedLines.map { OcrObservedLine(text = it) })
    }

    fun onOcrObservedLines(observedLines: List<OcrObservedLine>) {
        if (matchedCandidateFlow.value != null ||
            ambiguousCandidatesFlow.value.isNotEmpty() ||
            isResolvingMatch.get()
        ) {
            return
        }
        if (!isProcessingFrame.compareAndSet(false, true)) return

        viewModelScope.launch(Dispatchers.Default) {
            try {
                if (matchedCandidateFlow.value != null ||
                    ambiguousCandidatesFlow.value.isNotEmpty() ||
                    isResolvingMatch.get()
                ) {
                    return@launch
                }

                val parsed = CardOcrParser.parseObservedLines(observedLines)
                val detectedCode = parsed.fullNumber ?: parsed.localNumber
                val normalizedKey = parsed.normalizedFullNumber ?: parsed.normalizedLocalNumber
                val detectedTitle = parsed.nameCandidates.firstOrNull()

                if (detectedCode != null) {
                    if (lastSeenNormalizedCode != null && normalizedKey != lastSeenNormalizedCode) {
                        leftFrameSinceAutoAdd = true
                    }
                    lastSeenNormalizedCode = normalizedKey
                    val formattedCode = if (
                        parsed.setCodeHint != null &&
                        !detectedCode.startsWith(parsed.setCodeHint, ignoreCase = true)
                    ) {
                        "${parsed.setCodeHint} · $detectedCode"
                    } else {
                        detectedCode
                    }
                    zoneTelemetryFlow.value = ZoneTelemetry(
                        detectedNumber = formattedCode,
                        detectedTitle = detectedTitle,
                        isTitleZoneDetected = parsed.hasTitleZoneText,
                        isNumberZoneDetected = parsed.hasNumberZoneDetection,
                        detectedTitleScript = parsed.detectedTitleScript
                    )
                } else {
                    if (parsed.isLikelyBasicEnergyOcr) {
                        zoneTelemetryFlow.value = ZoneTelemetry(
                            detectedNumber = null,
                            detectedTitle = detectedTitle,
                            isTitleZoneDetected = parsed.hasTitleZoneText,
                            isNumberZoneDetected = false,
                            detectedTitleScript = parsed.detectedTitleScript
                        )
                        hudStatusFlow.value = "Pominięto Basic Energy — dodaj ręcznie w wyszukiwarce"
                    } else {
                        val disappeared = stabilizer.onNoCodeDetected()
                        if (disappeared) {
                            leftFrameSinceAutoAdd = true
                            lastSeenNormalizedCode = null
                            zoneTelemetryFlow.value = ZoneTelemetry(
                                detectedNumber = null,
                                detectedTitle = detectedTitle,
                                isTitleZoneDetected = parsed.hasTitleZoneText,
                                isNumberZoneDetected = false,
                                detectedTitleScript = parsed.detectedTitleScript
                            )
                            hudStatusFlow.value = null
                        } else if (parsed.hasTitleZoneText) {
                            zoneTelemetryFlow.value = zoneTelemetryFlow.value.copy(
                                detectedTitle = detectedTitle,
                                isTitleZoneDetected = true,
                                detectedTitleScript = parsed.detectedTitleScript
                            )
                        }
                    }
                }

                val stable = stabilizer.submit(parsed)
                if (stable == null) {
                    if (detectedCode != null) {
                        hudStatusFlow.value = "Stabilizowanie odczytu kodu…"
                    }
                    return@launch
                }

                isResolvingMatch.set(true)
                val codeLabel = stable.frame.fullNumber ?: stable.frame.localNumber
                hudStatusFlow.value = "Szukanie kodu ${codeLabel ?: "…"} w katalogu…"

                val resolution = withContext(Dispatchers.IO) {
                    repository.findCardForOcrResolution(stable.frame)
                }

                when (resolution) {
                    is OcrMatchResolution.FilteredBasicEnergy -> {
                        hudStatusFlow.value = "Pominięto Basic Energy — dodaj ręcznie w wyszukiwarce"
                    }

                    is OcrMatchResolution.NoMatch -> {
                        hudStatusFlow.value =
                            "Niepewny odczyt (${codeLabel ?: "brak kodu"}) — popraw kąt lub ogranicz odblaski"
                    }

                    is OcrMatchResolution.Ambiguous -> {
                        ambiguousCandidatesFlow.value = resolution.candidates
                        ambiguousReasonFlow.value = resolution.reason
                        hudStatusFlow.value = resolution.reason
                    }

                    is OcrMatchResolution.Confident -> {
                        val matched = resolution.candidate.card
                        val enriched = withContext(Dispatchers.IO) {
                            repository.fetchCardDetailAndCache(matched.cardId) ?: matched
                        }
                        if (enriched.isBasicEnergy()) {
                            hudStatusFlow.value = "Pominięto Basic Energy — dodaj ręcznie w wyszukiwarce"
                            return@launch
                        }

                        if (uiState.value.autoAddMode) {
                            val now = System.currentTimeMillis()
                            val sameCard = lastAutoAddedCardId == enriched.cardId
                            val cooldownDone = now - lastAutoAddedAtMillis >= AUTO_ADD_COOLDOWN_MS
                            if (sameCard && (!cooldownDone || !leftFrameSinceAutoAdd)) {
                                hudStatusFlow.value =
                                    "Karta ${enriched.name} już dodana — odsuń z kadru lub zmień kartę"
                            } else {
                                performAutoAdd(enriched)
                            }
                        } else {
                            matchedCandidateFlow.value = OcrMatchCandidate(
                                card = enriched,
                                detectedNumber = codeLabel,
                                detectedName = stable.frame.nameCandidates.firstOrNull()
                                    ?: stable.frame.setCodeHint,
                                confidenceFrames = stable.matchedFrames
                            )
                            hudStatusFlow.value = "Rozpoznano: ${enriched.name} (${enriched.displayNumber})"
                        }
                    }
                }
            } finally {
                isResolvingMatch.set(false)
                isProcessingFrame.set(false)
            }
        }
    }

    fun selectAmbiguousCandidate(candidate: ScoredOcrCandidate) {
        viewModelScope.launch {
            ambiguousCandidatesFlow.value = emptyList()
            ambiguousReasonFlow.value = null
            val enriched = withContext(Dispatchers.IO) {
                repository.fetchCardDetailAndCache(candidate.card.cardId) ?: candidate.card
            }
            if (enriched.isBasicEnergy()) {
                stabilizer.reset()
                hudStatusFlow.value = "Pominięto Basic Energy — dodaj ręcznie w wyszukiwarce"
                return@launch
            }
            if (uiState.value.autoAddMode) {
                performAutoAdd(enriched)
            } else {
                matchedCandidateFlow.value = OcrMatchCandidate(
                    card = enriched,
                    detectedNumber = enriched.displayNumber,
                    detectedName = enriched.name,
                    confidenceFrames = 1
                )
                hudStatusFlow.value = "Wybrano: ${enriched.name} (${enriched.displayNumber})"
            }
        }
    }

    fun dismissAmbiguousCandidates() {
        ambiguousCandidatesFlow.value = emptyList()
        ambiguousReasonFlow.value = null
        stabilizer.reset()
        zoneTelemetryFlow.value = ZoneTelemetry()
        hudStatusFlow.value = null
    }

    private suspend fun performAutoAdd(card: CardCatalogEntity) {
        val variants = card.availableVariants()
        val defaultVariant = variants.first()
        val insertedId = withContext(Dispatchers.IO) {
            repository.addCardToCollection(
                card = card,
                variant = defaultVariant,
                condition = CardCondition.NM,
                quantity = 1,
                purchasePricePln = 0.0,
                queuePriceFetch = true
            )
        }
        lastAutoAddedCardId = card.cardId
        lastAutoAddedAtMillis = System.currentTimeMillis()
        leftFrameSinceAutoAdd = false

        showAutoAddUndoBanner(
            AutoAddedToastState(
                entryId = insertedId,
                card = card,
                cardName = card.name,
                displayNumber = card.displayNumber,
                currentVariant = defaultVariant,
                availableVariants = variants
            )
        )
        hudStatusFlow.value = "Dodano +1: ${card.name} · kolejka Cardmarket"
    }

    fun changeLastAutoAddedVariant(newVariant: CardVariant) {
        val current = autoAddedBannerFlow.value ?: return
        if (current.currentVariant == newVariant) return
        val updated = current.copy(
            currentVariant = newVariant,
            variantLabel = newVariant.labelPl
        )
        showAutoAddUndoBanner(updated)
        viewModelScope.launch {
            repository.updateCollectionEntry(
                entryId = current.entryId,
                variant = newVariant,
                condition = CardCondition.NM,
                quantity = 1,
                purchasePricePln = 0.0
            )
            hudStatusFlow.value = "Zmieniono wariant na ${newVariant.labelPl}: ${current.cardName}"
        }
    }

    private fun showAutoAddUndoBanner(banner: AutoAddedToastState) {
        undoHideJob?.cancel()
        autoAddedBannerFlow.value = banner
        undoHideJob = viewModelScope.launch {
            delay(5500L)
            autoAddedBannerFlow.value = null
        }
    }

    fun undoLastAutoAdd() {
        val current = autoAddedBannerFlow.value ?: return
        undoHideJob?.cancel()
        autoAddedBannerFlow.value = null
        lastAutoAddedCardId = null
        lastAutoAddedAtMillis = 0L
        leftFrameSinceAutoAdd = true
        viewModelScope.launch {
            repository.deleteCollectionEntry(current.entryId)
            stabilizer.reset()
            zoneTelemetryFlow.value = ZoneTelemetry()
            hudStatusFlow.value = "Cofnięto dodanie: ${current.cardName}"
        }
    }

    fun confirmMatchedCard(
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
            matchedCandidateFlow.value = null
            stabilizer.reset()
            leftFrameSinceAutoAdd = true
            zoneTelemetryFlow.value = ZoneTelemetry()
            hudStatusFlow.value = "Dodano ${card.name} ×$quantity · kolejka Cardmarket"
        }
    }

    fun dismissMatch() {
        matchedCandidateFlow.value = null
        stabilizer.reset()
        leftFrameSinceAutoAdd = true
        zoneTelemetryFlow.value = ZoneTelemetry()
        hudStatusFlow.value = null
    }

    class Factory(private val repository: PokeVaultRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ScannerViewModel(repository) as T
        }
    }
}

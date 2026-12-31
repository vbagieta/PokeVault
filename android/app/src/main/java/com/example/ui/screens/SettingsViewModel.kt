package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.PortfolioSnapshotEntity
import com.example.data.local.SetEntity
import com.example.data.remote.RemoteCatalogManager
import com.example.data.remote.RemoteEraDto
import com.example.data.repository.PokeVaultRepository
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.PortfolioSummary
import com.example.domain.model.cardLanguage
import com.example.domain.model.rarityDisplayPriority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val isLoaded: Boolean = false,
    val summary: PortfolioSummary = PortfolioSummary(),
    val databaseSetsCount: Int = 0,
    val databaseCardsCount: Int = 0,
    val databaseSealedCount: Int = 0,
    val databaseImportedAtMillis: Long = 0L,
    val installedModules: List<com.example.data.local.InstalledModuleMeta> = emptyList(),
    val availableCatalogLanguages: List<CardLanguage> = emptyList(),
    val selectedCatalogLanguages: Set<CardLanguage> = CardLanguage.entries.toSet(),
    val allSets: List<SetEntity> = emptyList(),
    val hiddenSetIds: Set<String> = emptySet(),
    val rarityHierarchy: List<String> = emptyList(),
    val hasCustomRarityOrder: Boolean = false,
    val defaultCollectionSort: CollectionCardsSort = CollectionCardsSort.DEFAULT,
    val defaultCollectionSealedSort: CollectionSealedSort = CollectionSealedSort.DEFAULT,
    val defaultSetCardsSort: SetCardsSort = SetCardsSort.NUMBER,
    val defaultSetSealedSort: SetSealedSort = SetSealedSort.DEFAULT,
    val hideUnmappedSealed: Boolean = false,
    val customSets: List<com.example.data.local.CustomSetEntry> = emptyList(),
    val priceMetricMode: CardmarketPriceType = CardmarketPriceType.AVG,
    val priceSourceMode: com.example.domain.model.MarketPriceSource = com.example.domain.model.MarketPriceSource.CARDMARKET,
    val dailyPriceSnapshotsEnabled: Boolean = true,
    val eurPlnRate: Double = 4.30,
    val lastPriceSyncAtMillis: Long = 0L,
    val statusMessage: String? = null,
    val isBusy: Boolean = false,
    val remoteEras: List<RemoteEraDto> = emptyList(),
    val isLoadingRemoteCatalog: Boolean = false,
    val remoteCatalogError: String? = null,
    val downloadingEraId: String? = null,
    val queuedEraIds: Set<String> = emptySet(),
    val downloadProgress: Float = 0f,
    val downloadStatusText: String? = null,
    val developerModeEnabled: Boolean = false,
    val defaultGridColumns: Int = 2,
    val cardTrendRange: com.example.domain.model.ChartRange = com.example.domain.model.ChartRange.D7,
    val forceEmptyCollectionPreview: String = "none",
    val gyroCardTiltEnabled: Boolean = false,
    val displayCurrency: String = "PLN",
    val portfolioSnapshots: List<PortfolioSnapshotEntity> = emptyList(),
    val persistedStates: List<com.example.data.local.PersistedStateEntry> = emptyList()
)

private data class RemoteCatalogSlice(
    val eras: List<RemoteEraDto> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val downloadingEraId: String? = null,
    val queuedEraIds: Set<String> = emptySet(),
    val downloadProgress: Float = 0f,
    val downloadStatusText: String? = null,
    val developerModeEnabled: Boolean = false,
    val defaultGridColumns: Int = 2,
    val cardTrendRange: com.example.domain.model.ChartRange = com.example.domain.model.ChartRange.D7,
    val forceEmptyCollectionPreview: String = "none",
    val gyroCardTiltEnabled: Boolean = false,
    val displayCurrency: String = "PLN",
    val portfolioSnapshots: List<PortfolioSnapshotEntity> = emptyList(),
    val persistedStates: List<com.example.data.local.PersistedStateEntry> = emptyList()
)

class SettingsViewModel(
    private val repository: PokeVaultRepository,
    private val remoteCatalogManager: RemoteCatalogManager? = null
) : ViewModel() {

    private val statusMessageFlow = MutableStateFlow<String?>(null)
    private val busyFlow = MutableStateFlow(false)
    private val remoteSliceFlow = MutableStateFlow(RemoteCatalogSlice())

    init {
        viewModelScope.launch {
            repository.removeObsoletePreferences()
        }
        viewModelScope.launch {
            com.example.data.remote.ModuleInstallQueueManager.state.collect { q ->
                remoteSliceFlow.value = remoteSliceFlow.value.copy(
                    downloadingEraId = q.activeEraId,
                    queuedEraIds = q.queuedEraIds,
                    downloadProgress = q.progress,
                    downloadStatusText = q.statusText,
                    error = q.lastError ?: remoteSliceFlow.value.error
                )
            }
        }
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        repository.observePortfolioSummary(),
        repository.prefsFlow,
        repository.observeSets(),
        repository.observeDistinctRarities(),
        statusMessageFlow,
        busyFlow,
        remoteSliceFlow,
        repository.observePortfolioSnapshots(),
        repository.observeAllPersistedStates()
    ) { values ->
        val summary = values[0] as PortfolioSummary
        val prefs = values[1] as com.example.data.local.VaultPrefsSnapshot
        @Suppress("UNCHECKED_CAST")
        val allSets = values[2] as List<SetEntity>
        @Suppress("UNCHECKED_CAST")
        val dbRarities = values[3] as List<String>
        val statusMsg = values[4] as String?
        val isBusy = values[5] as Boolean
        val remoteSlice = values[6] as RemoteCatalogSlice
        @Suppress("UNCHECKED_CAST")
        val snapshots = values[7] as List<PortfolioSnapshotEntity>
        @Suppress("UNCHECKED_CAST")
        val persistedStates = values[8] as List<com.example.data.local.PersistedStateEntry>

        val orderedRarities = if (prefs.customRarityOrder.isNotEmpty()) {
            val customIndex = prefs.customRarityOrder.withIndex().associate { it.value.lowercase() to it.index }
            val combined = (prefs.customRarityOrder + dbRarities).distinctBy { it.lowercase() }
            combined.sortedBy { customIndex[it.lowercase()] ?: Int.MAX_VALUE }
        } else {
            dbRarities.sortedWith(compareBy({ rarityDisplayPriority(it) }, { it.lowercase() }))
        }

        val availableLanguages = CardLanguage.entries.filter { lang ->
            allSets.any { it.cardLanguage() == lang }
        }

        SettingsUiState(
            isLoaded = true,
            summary = summary,
            databaseSetsCount = prefs.databaseSetsCount,
            databaseCardsCount = prefs.databaseCardsCount,
            databaseSealedCount = prefs.databaseSealedCount,
            databaseImportedAtMillis = prefs.databaseImportedAtMillis,
            installedModules = prefs.installedModules,
            availableCatalogLanguages = availableLanguages,
            selectedCatalogLanguages = prefs.enabledLanguages,
            allSets = allSets.sortedWith(
                compareBy<SetEntity> { it.cardLanguage().ordinal }
                    .thenByDescending { it.releaseDate ?: "" }
                    .thenBy { it.name.lowercase() }
            ),
            hiddenSetIds = prefs.hiddenSetIds,
            rarityHierarchy = orderedRarities,
            hasCustomRarityOrder = prefs.customRarityOrder.isNotEmpty(),
            defaultCollectionSort = runCatching {
                CollectionCardsSort.valueOf(prefs.defaultCollectionSort)
            }.getOrDefault(CollectionCardsSort.DEFAULT),
            defaultCollectionSealedSort = runCatching {
                CollectionSealedSort.valueOf(prefs.defaultCollectionSealedSort)
            }.getOrDefault(CollectionSealedSort.DEFAULT),
            defaultSetCardsSort = runCatching {
                SetCardsSort.valueOf(prefs.defaultSetCardsSort)
            }.getOrDefault(SetCardsSort.NUMBER),
            defaultSetSealedSort = runCatching {
                SetSealedSort.valueOf(prefs.defaultSetSealedSort)
            }.getOrDefault(SetSealedSort.DEFAULT),
            hideUnmappedSealed = prefs.hideUnmappedSealed,
            customSets = prefs.customSets,
            priceMetricMode = runCatching {
                CardmarketPriceType.valueOf(prefs.priceMetricMode)
            }.getOrDefault(CardmarketPriceType.AVG),
            priceSourceMode = com.example.domain.model.MarketPriceSource.fromRaw(prefs.priceSourceMode),
            dailyPriceSnapshotsEnabled = prefs.dailyPriceSnapshotsEnabled,
            eurPlnRate = prefs.eurPlnRate,
            lastPriceSyncAtMillis = prefs.lastPriceSyncAtMillis,
            statusMessage = statusMsg,
            isBusy = isBusy,
            remoteEras = remoteSlice.eras,
            isLoadingRemoteCatalog = remoteSlice.isLoading,
            remoteCatalogError = remoteSlice.error,
            downloadingEraId = remoteSlice.downloadingEraId,
            queuedEraIds = remoteSlice.queuedEraIds,
            downloadProgress = remoteSlice.downloadProgress,
            downloadStatusText = remoteSlice.downloadStatusText,
            developerModeEnabled = prefs.developerModeEnabled,
            defaultGridColumns = prefs.defaultGridColumns,
            cardTrendRange = runCatching {
                com.example.domain.model.ChartRange.valueOf(prefs.cardTrendRange)
            }.getOrDefault(com.example.domain.model.ChartRange.D7),
            forceEmptyCollectionPreview = prefs.forceEmptyCollectionPreview,
            gyroCardTiltEnabled = prefs.gyroCardTiltEnabled,
            displayCurrency = prefs.displayCurrency,
            portfolioSnapshots = snapshots.sortedByDescending { it.dateKey },
            persistedStates = persistedStates
        )
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    fun setDailyPriceSnapshotsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDailyPriceSnapshotsEnabled(enabled)
        }
    }

    fun setDefaultGridColumns(columns: Int) {
        viewModelScope.launch {
            repository.setDefaultGridColumns(columns)
        }
    }

    fun setCardTrendRange(range: com.example.domain.model.ChartRange) {
        viewModelScope.launch {
            repository.setCardTrendRange(range)
        }
    }

    fun setForceEmptyCollectionPreview(mode: String) {
        viewModelScope.launch {
            repository.setForceEmptyCollectionPreview(mode)
        }
    }

    fun setGyroCardTiltEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setGyroCardTiltEnabled(enabled)
        }
    }

    fun setDisplayCurrency(currency: String) {
        viewModelScope.launch {
            repository.setDisplayCurrency(currency)
        }
    }

    fun downloadAppUpdate(context: Context) {
        viewModelScope.launch {
            val result = com.example.data.remote.AppUpdateManager.downloadAndLaunchInstaller(context)
            result.onFailure { err ->
                statusMessageFlow.value = "Błąd pobierania aktualizacji: ${err.localizedMessage ?: "nieznany błąd"}"
            }
        }
    }

    fun setDefaultCollectionSort(sort: CollectionCardsSort) {
        viewModelScope.launch {
            repository.setDefaultCollectionSort(sort.name)
        }
    }

    fun setDefaultCollectionSealedSort(sort: CollectionSealedSort) {
        viewModelScope.launch {
            repository.setDefaultCollectionSealedSort(sort.name)
        }
    }

    fun setDefaultSetCardsSort(sort: SetCardsSort) {
        viewModelScope.launch {
            repository.setDefaultSetCardsSort(sort.name)
        }
    }

    fun setDefaultSetSealedSort(sort: SetSealedSort) {
        viewModelScope.launch {
            repository.setDefaultSetSealedSort(sort.name)
        }
    }

    fun setHideUnmappedSealed(hide: Boolean) {
        viewModelScope.launch {
            repository.setHideUnmappedSealed(hide)
        }
    }

    fun addCustomSet(name: String, language: String = "en") {
        viewModelScope.launch {
            repository.addCustomSet(name, language)
        }
    }

    fun removeCustomSet(name: String) {
        viewModelScope.launch {
            repository.removeCustomSet(name)
        }
    }

    fun setPriceMetricMode(mode: CardmarketPriceType) {
        viewModelScope.launch {
            repository.setPriceMetricMode(mode.name)
        }
    }

    fun setPriceSourceMode(source: com.example.domain.model.MarketPriceSource) {
        viewModelScope.launch {
            busyFlow.value = true
            repository.setPriceSourceMode(source)
            busyFlow.value = false
        }
    }

    fun startCollectrImport(context: Context, rawUrl: String) {
        val res = com.example.data.remote.CollectrImportManager.startImportInBackground(
            context = context,
            rawUrl = rawUrl,
            repository = repository
        )
        res.onSuccess {
            statusMessageFlow.value = "Rozpoczęto import z Collectr w tle. Po zakończeniu otrzymasz powiadomienie."
        }.onFailure { err ->
            statusMessageFlow.value = err.localizedMessage ?: "Nieprawidłowy link Collectr."
        }
    }

    fun syncPricesNow(context: Context? = null) {
        viewModelScope.launch {
            busyFlow.value = true
            val result = repository.syncCollectionPricesAndRecordSnapshot(
                forceAll = true,
                context = context
            )
            statusMessageFlow.value = result.fold(
                onSuccess = {
                    "Zaktualizowano ceny kolekcji."
                },
                onFailure = { err ->
                    "Błąd aktualizacji cen: ${err.localizedMessage ?: "nieznany błąd"}"
                }
            )
            busyFlow.value = false
        }
    }

    fun saveRarityHierarchy(order: List<String>) {
        viewModelScope.launch {
            repository.setCustomRarityOrder(order)
        }
    }

    fun exportAllPriceHistory(context: Context, uri: Uri) {
        viewModelScope.launch {
            busyFlow.value = true
            repository.exportAllPriceHistoryToUri(context, uri)
                .onSuccess { (itemCount, portfolioCount) ->
                    statusMessageFlow.value = "Wyeksportowano historię cen: ${com.example.ui.util.Formatters.formatInt(itemCount)} wpisów kart/produktów i ${com.example.ui.util.Formatters.formatInt(portfolioCount)} snapshotów kolekcji."
                }
                .onFailure { err ->
                    statusMessageFlow.value = "Błąd eksportu historii cen: ${err.localizedMessage ?: "nieznany błąd"}"
                }
            busyFlow.value = false
        }
    }

    fun importAllPriceHistory(context: Context, uri: Uri, overwriteExistingPortfolioDays: Boolean) {
        viewModelScope.launch {
            busyFlow.value = true
            repository.importAllPriceHistoryFromUri(context, uri, overwriteExistingPortfolioDays)
                .onSuccess { stats ->
                    statusMessageFlow.value = "Zaimportowano ${com.example.ui.util.Formatters.formatInt(stats.importedItemSnapshots)} wpisów cen i wzbogacono główny wykres o ${com.example.ui.util.Formatters.formatInt(stats.updatedPortfolioDays)} dni."
                }
                .onFailure { err ->
                    statusMessageFlow.value = "Błąd importu historii cen: ${err.localizedMessage ?: "nieznany błąd"}"
                }
            busyFlow.value = false
        }
    }

    fun importModuleZip(context: Context, uri: Uri) {
        importModuleZips(context, listOf(uri))
    }

    fun importModuleZips(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            busyFlow.value = true
            if (uris.size == 1) {
                repository.importModuleZip(context, uris.first())
                    .onSuccess { stats ->
                        statusMessageFlow.value =
                            "Zaimportowano moduł ${stats.moduleId} (${stats.eraLabel}): ${com.example.ui.util.Formatters.formatInt(stats.setsCount)} setów, ${com.example.ui.util.Formatters.formatInt(stats.cardsCount)} kart."
                    }
                    .onFailure { err ->
                        statusMessageFlow.value = "Błąd importu modułu: ${err.localizedMessage ?: "nieznany błąd"}"
                    }
            } else {
                var successCount = 0
                var failureCount = 0
                var totalSets = 0
                var totalCards = 0
                var lastError: String? = null
                uris.forEachIndexed { index, uri ->
                    statusMessageFlow.value = "Importowanie modułu ${index + 1}/${uris.size}…"
                    repository.importModuleZip(context, uri)
                        .onSuccess { stats ->
                            successCount++
                            totalSets += stats.setsCount
                            totalCards += stats.cardsCount
                        }
                        .onFailure { err ->
                            failureCount++
                            if (lastError == null) {
                                lastError = err.localizedMessage ?: "nieznany błąd"
                            }
                        }
                }
                statusMessageFlow.value = when {
                    failureCount == 0 ->
                        "Zaimportowano ${com.example.ui.util.Formatters.formatInt(successCount)} modułów: ${com.example.ui.util.Formatters.formatInt(totalSets)} setów, ${com.example.ui.util.Formatters.formatInt(totalCards)} kart."
                    successCount == 0 ->
                        "Błąd importu modułów ($failureCount): ${lastError ?: "nieznany błąd"}"
                    else ->
                        "Zaimportowano ${com.example.ui.util.Formatters.formatInt(successCount)}/${com.example.ui.util.Formatters.formatInt(uris.size)} modułów (${com.example.ui.util.Formatters.formatInt(totalSets)} setów, ${com.example.ui.util.Formatters.formatInt(totalCards)} kart). Błędów: ${com.example.ui.util.Formatters.formatInt(failureCount)}."
                }
            }
            busyFlow.value = false
        }
    }

    fun deleteModule(context: Context, moduleId: String) {
        viewModelScope.launch {
            busyFlow.value = true
            repository.deleteModule(context, moduleId)
            statusMessageFlow.value = "Usunięto moduł $moduleId."
            busyFlow.value = false
        }
    }

    fun importDatabaseZip(context: Context, uri: Uri) {
        viewModelScope.launch {
            busyFlow.value = true
            repository.importDatabaseZip(context, uri)
                .onSuccess { stats ->
                    statusMessageFlow.value = "Zaktualizowano bazę: ${com.example.ui.util.Formatters.formatInt(stats.setsCount)} setów, ${com.example.ui.util.Formatters.formatInt(stats.cardsCount)} kart."
                }
                .onFailure { err ->
                    statusMessageFlow.value = "Błąd importu bazy: ${err.localizedMessage ?: "nieznany błąd"}"
                }
            busyFlow.value = false
        }
    }

    fun exportBackup(context: Context, uri: Uri) {
        viewModelScope.launch {
            busyFlow.value = true
            repository.exportBackupToUri(context, uri)
                .onSuccess { count ->
                    statusMessageFlow.value = "Wyeksportowano ${com.example.ui.util.Formatters.formatInt(count)} pozycji kolekcji do pliku JSON."
                }
                .onFailure { err ->
                    statusMessageFlow.value = "Błąd eksportu: ${err.localizedMessage ?: "nieznany błąd"}"
                }
            busyFlow.value = false
        }
    }

    fun importBackup(context: Context, uri: Uri, replaceExisting: Boolean) {
        viewModelScope.launch {
            busyFlow.value = true
            repository.importBackupFromUri(context, uri, replaceExisting)
                .onSuccess { count ->
                    statusMessageFlow.value = "Zaimportowano ${com.example.ui.util.Formatters.formatInt(count)} pozycji z lokalnego backupu JSON."
                }
                .onFailure { err ->
                    statusMessageFlow.value = "Błąd importu: ${err.localizedMessage ?: "nieznany błąd"}"
                }
            busyFlow.value = false
        }
    }

    fun toggleDeveloperMode() {
        viewModelScope.launch {
            val next = !repository.prefsFlow.first().developerModeEnabled
            repository.setDeveloperModeEnabled(next)
            statusMessageFlow.value = if (next) {
                "Ustawienia dewelopera włączone."
            } else {
                "Ustawienia dewelopera wyłączone."
            }
        }
    }

    fun resetHiddenStates(context: Context) {
        viewModelScope.launch {
            busyFlow.value = true
            repository.resetHiddenStates(context)
            statusMessageFlow.value = "Ukryte stany i podpowiedzi zostały zresetowane."
            busyFlow.value = false
        }
    }

    fun updatePersistedState(
        entry: com.example.data.local.PersistedStateEntry,
        newValue: String,
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.updatePersistedState(
                store = entry.store,
                key = entry.key,
                type = entry.type,
                rawValue = newValue
            )
            res.onFailure { err ->
                onError(err.localizedMessage ?: "Nieprawidłowa wartość")
            }
        }
    }

    fun resetPersistedState(entry: com.example.data.local.PersistedStateEntry) {
        viewModelScope.launch {
            repository.resetPersistedState(
                store = entry.store,
                key = entry.key,
                type = entry.type
            )
        }
    }

    fun resetAllPersistedStates() {
        viewModelScope.launch {
            busyFlow.value = true
            repository.resetAllPersistedStates(keepDeveloperMode = true)
            statusMessageFlow.value = "Wszystkie stany przywrócono do wartości domyślnych."
            busyFlow.value = false
        }
    }

    fun clearPriceHistory() {
        viewModelScope.launch {
            busyFlow.value = true
            repository.clearPriceHistory()
            val syncResult = repository.syncCollectionPricesAndRecordSnapshot(forceAll = true)
            statusMessageFlow.value = syncResult.fold(
                onSuccess = {
                    "Wyczyszczono historię i zapisano świeże ceny na dziś."
                },
                onFailure = {
                    // Fallback: recreate today's snapshot from currently cached prices even when offline
                    runCatching { repository.recordTodaySnapshot() }
                    "Wyczyszczono historię i odtworzono wykresy z lokalnych cen (brak synchronizacji online)."
                }
            )
            busyFlow.value = false
        }
    }

    fun clearCollection() {
        viewModelScope.launch {
            busyFlow.value = true
            repository.clearCollection()
            statusMessageFlow.value = "Lokalna kolekcja została wyczyszczona."
            busyFlow.value = false
        }
    }

    fun clearStatusMessage() {
        statusMessageFlow.value = null
    }

    fun exportCollectrDiagnosticsTxt(context: Context, uri: Uri) {
        viewModelScope.launch {
            busyFlow.value = true
            repository.exportCollectrDiagnosticsTxtToUri(context, uri)
                .onSuccess {
                    statusMessageFlow.value = "Zapisano diagnostykę Collectr (.txt)."
                }
                .onFailure { err ->
                    statusMessageFlow.value = "Błąd eksportu diagnostyki: ${err.localizedMessage ?: "nieznany błąd"}"
                }
            busyFlow.value = false
        }
    }

    fun updateCustomSet(oldName: String, newName: String, newLanguage: String) {
        viewModelScope.launch {
            repository.updateCustomSet(oldName, newName, newLanguage)
        }
    }

    fun loadRemoteCatalog() {
        val manager = remoteCatalogManager ?: return
        if (remoteSliceFlow.value.isLoading) return
        viewModelScope.launch {
            remoteSliceFlow.value = remoteSliceFlow.value.copy(isLoading = true, error = null)
            manager.fetchCatalog()
                .onSuccess { catalog ->
                    remoteSliceFlow.value = remoteSliceFlow.value.copy(
                        eras = catalog.eras,
                        isLoading = false,
                        error = null
                    )
                }
                .onFailure { err ->
                    remoteSliceFlow.value = remoteSliceFlow.value.copy(
                        isLoading = false,
                        error = err.localizedMessage ?: "Nie udało się pobrać katalogu z GitHub."
                    )
                }
        }
    }

    fun downloadAndInstallEra(context: Context, era: RemoteEraDto) {
        val manager = remoteCatalogManager ?: return
        val installedById = uiState.value.installedModules.associateBy { it.moduleId.uppercase() }
        val pendingParts = era.parts.filter { part ->
            val local = installedById[part.id.uppercase()]
            if (local == null) {
                true
            } else {
                local.sha256.isNotEmpty() &&
                    part.sha256.isNotEmpty() &&
                    !local.sha256.equals(part.sha256, ignoreCase = true)
            }
        }
        if (pendingParts.isEmpty()) return
        com.example.data.remote.ModuleInstallQueueManager.enqueue(
            context = context,
            repository = repository,
            catalogManager = manager,
            era = era,
            pendingParts = pendingParts
        )
    }

    fun deleteEra(context: Context, era: RemoteEraDto) {
        if (com.example.data.remote.ModuleInstallQueueManager.state.value.isBusy || busyFlow.value) return
        viewModelScope.launch {
            busyFlow.value = true
            val installedIds = uiState.value.installedModules.map { it.moduleId.uppercase() }.toSet()
            val toDelete = era.parts.filter { it.id.uppercase() in installedIds }
            toDelete.forEach { part ->
                repository.deleteModule(context, part.id)
            }
            statusMessageFlow.value = "Usunięto erę ${era.name}."
            busyFlow.value = false
        }
    }

    fun downloadHiResForCollection(context: Context) {
        if (com.example.data.remote.HiResImageManager.state.value.isDownloading) return
        viewModelScope.launch {
            val result = repository.downloadHiResForCollection(context)
            statusMessageFlow.value = result.fold(
                onSuccess = { summary ->
                    if (summary.totalCollectionItems == 0) {
                        "Kolekcja jest pusta — brak grafik do pobrania."
                    } else {
                        buildString {
                            append("Hi-res: pobrano ${summary.downloaded}")
                            if (summary.alreadyPresent > 0) append(", już było ${summary.alreadyPresent}")
                            if (summary.unmapped > 0) append(", brak ID ${summary.unmapped}")
                            if (summary.failed > 0) append(", błędy ${summary.failed}")
                            append(".")
                        }
                    }
                },
                onFailure = { err ->
                    "Błąd pobierania hi-res: ${err.localizedMessage ?: "nieznany błąd"}"
                }
            )
        }
    }

    fun deleteAllHiResImages(context: Context) {
        if (com.example.data.remote.HiResImageManager.state.value.isDownloading) return
        viewModelScope.launch {
            val removed = repository.deleteAllHiResImages(context)
            statusMessageFlow.value = if (removed > 0) {
                "Usunięto $removed grafik hi-res. Przywrócono domyślne grafiki z modułów."
            } else {
                "Brak pobranych grafik hi-res do usunięcia."
            }
        }
    }

    fun exportCustomImagesZip(context: Context, uri: Uri) {
        if (com.example.data.remote.HiResImageManager.state.value.isDownloading) return
        viewModelScope.launch {
            busyFlow.value = true
            com.example.data.remote.HiResImageManager.exportImagesZip(context, uri)
                .onSuccess { count ->
                    statusMessageFlow.value = if (count > 0) {
                        "Wyeksportowano ${com.example.ui.util.Formatters.formatInt(count)} obrazków do pliku ZIP."
                    } else {
                        "Brak lokalnych obrazków do eksportu."
                    }
                }
                .onFailure { err ->
                    statusMessageFlow.value = "Błąd eksportu obrazków: ${err.localizedMessage ?: "nieznany błąd"}"
                }
            busyFlow.value = false
        }
    }

    fun importCustomImagesZip(context: Context, uri: Uri) {
        if (com.example.data.remote.HiResImageManager.state.value.isDownloading) return
        viewModelScope.launch {
            busyFlow.value = true
            com.example.data.remote.HiResImageManager.importImagesZip(context, uri)
                .onSuccess { count ->
                    statusMessageFlow.value = if (count > 0) {
                        "Zaimportowano ${com.example.ui.util.Formatters.formatInt(count)} obrazków z pliku ZIP."
                    } else {
                        "Nie znaleziono obrazków do zaimportowania w archiwum ZIP."
                    }
                }
                .onFailure { err ->
                    statusMessageFlow.value = "Błąd importu obrazków: ${err.localizedMessage ?: "nieznany błąd"}"
                }
            busyFlow.value = false
        }
    }

    class Factory(
        private val repository: PokeVaultRepository,
        private val remoteCatalogManager: RemoteCatalogManager? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(repository, remoteCatalogManager) as T
        }
    }
}

package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.SetEntity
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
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
    val priceMetricMode: CardmarketPriceType = CardmarketPriceType.TREND,
    val dailyPriceSnapshotsEnabled: Boolean = true,
    val eurPlnRate: Double = 4.30,
    val lastPriceSyncAtMillis: Long = 0L,
    val statusMessage: String? = null,
    val isBusy: Boolean = false
)

class SettingsViewModel(
    private val repository: PokeVaultRepository
) : ViewModel() {

    private val statusMessageFlow = MutableStateFlow<String?>(null)
    private val busyFlow = MutableStateFlow(false)

    val uiState: StateFlow<SettingsUiState> = combine(
        repository.observePortfolioSummary(),
        repository.prefsFlow,
        repository.observeSets(),
        repository.observeDistinctRarities(),
        statusMessageFlow,
        busyFlow
    ) { values ->
        val summary = values[0] as PortfolioSummary
        val prefs = values[1] as com.example.data.local.VaultPrefsSnapshot
        @Suppress("UNCHECKED_CAST")
        val allSets = values[2] as List<SetEntity>
        @Suppress("UNCHECKED_CAST")
        val dbRarities = values[3] as List<String>
        val statusMsg = values[4] as String?
        val isBusy = values[5] as Boolean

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
            priceMetricMode = runCatching {
                CardmarketPriceType.valueOf(prefs.priceMetricMode)
            }.getOrDefault(CardmarketPriceType.TREND),
            dailyPriceSnapshotsEnabled = prefs.dailyPriceSnapshotsEnabled,
            eurPlnRate = prefs.eurPlnRate,
            lastPriceSyncAtMillis = prefs.lastPriceSyncAtMillis,
            statusMessage = statusMsg,
            isBusy = isBusy
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    fun setDailyPriceSnapshotsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDailyPriceSnapshotsEnabled(enabled)
        }
    }

    fun toggleCatalogLanguage(language: CardLanguage) {
        viewModelScope.launch {
            val current = uiState.value.selectedCatalogLanguages
            val updated = if (language in current) {
                if (current.size <= 1) return@launch
                current - language
            } else {
                current + language
            }
            repository.setEnabledLanguages(updated)
        }
    }

    fun toggleHiddenSet(setId: String) {
        viewModelScope.launch {
            val current = uiState.value.hiddenSetIds
            val updated = if (setId in current) current - setId else current + setId
            repository.setHiddenSetIds(updated)
        }
    }

    fun clearHiddenSets() {
        viewModelScope.launch {
            repository.setHiddenSetIds(emptySet())
        }
    }

    fun moveRarity(fromIndex: Int, toIndex: Int) {
        val current = uiState.value.rarityHierarchy.toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val item = current.removeAt(fromIndex)
        current.add(toIndex, item)
        saveRarityHierarchy(current)
    }

    fun setDefaultCollectionSort(sort: CollectionCardsSort) {
        viewModelScope.launch {
            repository.setDefaultCollectionSort(sort.name)
        }
    }

    fun setPriceMetricMode(mode: CardmarketPriceType) {
        viewModelScope.launch {
            repository.setPriceMetricMode(mode.name)
        }
    }

    fun syncPricesNow() {
        viewModelScope.launch {
            busyFlow.value = true
            val result = repository.syncCollectionPricesAndRecordSnapshot()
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

    fun resetRarityHierarchy() {
        viewModelScope.launch {
            repository.setCustomRarityOrder(emptyList())
        }
    }

    fun importModuleZip(context: Context, uri: Uri) {
        viewModelScope.launch {
            busyFlow.value = true
            repository.importModuleZip(context, uri)
                .onSuccess { stats ->
                    statusMessageFlow.value =
                        "Zaimportowano moduł ${stats.moduleId} (${stats.eraLabel}): ${stats.setsCount} setów, ${stats.cardsCount} kart."
                }
                .onFailure { err ->
                    statusMessageFlow.value = "Błąd importu modułu: ${err.localizedMessage ?: "nieznany błąd"}"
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
                    statusMessageFlow.value = "Zaktualizowano bazę: ${stats.setsCount} setów, ${stats.cardsCount} kart."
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
                    statusMessageFlow.value = "Wyeksportowano $count pozycji kolekcji do pliku JSON."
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
                    statusMessageFlow.value = "Zaimportowano $count pozycji z lokalnego backupu JSON."
                }
                .onFailure { err ->
                    statusMessageFlow.value = "Błąd importu: ${err.localizedMessage ?: "nieznany błąd"}"
                }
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

    fun deleteDatabase(context: Context) {
        viewModelScope.launch {
            busyFlow.value = true
            repository.deleteLocalDatabase(context)
            statusMessageFlow.value = "Baza danych została usunięta."
            busyFlow.value = false
        }
    }

    fun clearStatusMessage() {
        statusMessageFlow.value = null
    }

    class Factory(private val repository: PokeVaultRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(repository) as T
        }
    }
}

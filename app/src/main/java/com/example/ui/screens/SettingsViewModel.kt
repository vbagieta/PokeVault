package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.PokeVaultRepository
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.DisplayCurrency
import com.example.domain.model.PortfolioSummary
import com.example.domain.model.SyncStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SettingsSyncAction {
    NONE,
    PRICES,
    CATALOG
}

data class SettingsUiState(
    val summary: PortfolioSummary = PortfolioSummary(),
    val preferredCurrency: DisplayCurrency = DisplayCurrency.PLN,
    val cardmarketPriceType: CardmarketPriceType = CardmarketPriceType.TREND,
    val scannerAutoAdd: Boolean = false,
    val selectedCatalogLanguages: Set<CardLanguage> = CardLanguage.entries.toSet(),
    val activeSyncAction: SettingsSyncAction = SettingsSyncAction.NONE,
    val syncStatus: SyncStatus = SyncStatus(),
    val backupStatusMessage: String? = null,
    val isBusy: Boolean = false
)

class SettingsViewModel(
    private val repository: PokeVaultRepository
) : ViewModel() {

    private val backupStatusFlow = MutableStateFlow<String?>(null)
    private val busyFlow = MutableStateFlow(false)
    private val activeSyncActionFlow = MutableStateFlow(SettingsSyncAction.NONE)

    val uiState: StateFlow<SettingsUiState> = combine(
        repository.observePortfolioSummary(),
        repository.prefsFlow,
        repository.syncStatus,
        backupStatusFlow,
        busyFlow,
        activeSyncActionFlow
    ) { values ->
        val summary = values[0] as PortfolioSummary
        val prefs = values[1] as com.example.data.local.VaultPrefsSnapshot
        val syncStatus = values[2] as SyncStatus
        val backupMsg = values[3] as String?
        val isBusy = values[4] as Boolean
        val activeAction = values[5] as SettingsSyncAction

        SettingsUiState(
            summary = summary,
            preferredCurrency = prefs.preferredCurrency,
            cardmarketPriceType = prefs.cardmarketPriceType,
            scannerAutoAdd = prefs.scannerAutoAdd,
            selectedCatalogLanguages = prefs.enabledLanguages,
            activeSyncAction = activeAction,
            syncStatus = syncStatus,
            backupStatusMessage = backupMsg,
            isBusy = isBusy
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    fun setPreferredCurrency(currency: DisplayCurrency) {
        viewModelScope.launch {
            repository.setPreferredCurrency(currency)
        }
    }

    fun setCardmarketPriceType(priceType: CardmarketPriceType) {
        viewModelScope.launch {
            repository.setCardmarketPriceType(priceType)
        }
    }

    fun setScannerAutoAdd(enabled: Boolean) {
        viewModelScope.launch {
            repository.setScannerAutoAdd(enabled)
        }
    }

    fun toggleCatalogLanguage(language: CardLanguage) {
        val current = uiState.value.selectedCatalogLanguages
        val next = if (current.contains(language)) {
            if (current.size > 1) current - language else current
        } else {
            current + language
        }
        if (next == current) return
        viewModelScope.launch {
            repository.setEnabledLanguages(next)
        }
    }

    fun syncPricesNow() {
        viewModelScope.launch {
            busyFlow.value = true
            activeSyncActionFlow.value = SettingsSyncAction.PRICES
            try {
                repository.syncPricesAndRates(force = true)
            } finally {
                activeSyncActionFlow.value = SettingsSyncAction.NONE
                busyFlow.value = false
            }
        }
    }

    fun syncCatalogNow() {
        val selected = uiState.value.selectedCatalogLanguages
        viewModelScope.launch {
            busyFlow.value = true
            activeSyncActionFlow.value = SettingsSyncAction.CATALOG
            try {
                repository.syncCatalogs(languages = selected, maxSetsPerLanguage = 6)
            } finally {
                activeSyncActionFlow.value = SettingsSyncAction.NONE
                busyFlow.value = false
            }
        }
    }

    fun exportBackup(context: Context, uri: Uri) {
        viewModelScope.launch {
            busyFlow.value = true
            repository.exportBackupToUri(context, uri)
                .onSuccess { count ->
                    backupStatusFlow.value = "Wyeksportowano $count pozycji kolekcji do pliku JSON."
                }
                .onFailure { err ->
                    backupStatusFlow.value = "Błąd eksportu: ${err.localizedMessage ?: "nieznany błąd"}"
                }
            busyFlow.value = false
        }
    }

    fun importBackup(context: Context, uri: Uri, replaceExisting: Boolean) {
        viewModelScope.launch {
            busyFlow.value = true
            repository.importBackupFromUri(context, uri, replaceExisting)
                .onSuccess { count ->
                    backupStatusFlow.value = "Zaimportowano $count pozycji z lokalnego backupu JSON."
                }
                .onFailure { err ->
                    backupStatusFlow.value = "Błąd importu: ${err.localizedMessage ?: "nieprawidłowy plik"}"
                }
            busyFlow.value = false
        }
    }

    fun clearCollection() {
        viewModelScope.launch {
            busyFlow.value = true
            repository.clearCollection()
            backupStatusFlow.value = "Wyczyszczono lokalną kolekcję i historię."
            busyFlow.value = false
        }
    }

    class Factory(private val repository: PokeVaultRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(repository) as T
        }
    }
}

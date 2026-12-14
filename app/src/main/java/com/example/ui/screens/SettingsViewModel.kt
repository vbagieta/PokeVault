package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.PokeVaultRepository
import com.example.domain.model.CardLanguage
import com.example.domain.model.PortfolioSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val summary: PortfolioSummary = PortfolioSummary(),
    val databaseSetsCount: Int = 0,
    val databaseCardsCount: Int = 0,
    val databaseSealedCount: Int = 0,
    val databaseImportedAtMillis: Long = 0L,
    val scannerAutoAdd: Boolean = false,
    val selectedCatalogLanguages: Set<CardLanguage> = CardLanguage.entries.toSet(),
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
        statusMessageFlow,
        busyFlow
    ) { summary, prefs, statusMsg, isBusy ->
        SettingsUiState(
            summary = summary,
            databaseSetsCount = prefs.databaseSetsCount,
            databaseCardsCount = prefs.databaseCardsCount,
            databaseSealedCount = prefs.databaseSealedCount,
            databaseImportedAtMillis = prefs.databaseImportedAtMillis,
            scannerAutoAdd = prefs.scannerAutoAdd,
            selectedCatalogLanguages = prefs.enabledLanguages,
            statusMessage = statusMsg,
            isBusy = isBusy
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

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

    fun importDatabaseZip(context: Context, uri: Uri) {
        viewModelScope.launch {
            busyFlow.value = true
            repository.importDatabaseZip(context, uri)
                .onSuccess { stats ->
                    statusMessageFlow.value = buildString {
                        append("Zaimportowano bazę: ${stats.setsCount} setów, ${stats.cardsCount} kart")
                        if (stats.sealedCount > 0) {
                            append(", ${stats.sealedCount} sealed")
                        }
                        append(".")
                    }
                }
                .onFailure { err ->
                    statusMessageFlow.value = "Błąd importu bazy .zip: ${err.localizedMessage ?: "nieprawidłowe archiwum"}"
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
                    statusMessageFlow.value = "Błąd importu: ${err.localizedMessage ?: "nieprawidłowy plik"}"
                }
            busyFlow.value = false
        }
    }

    fun clearCollection() {
        viewModelScope.launch {
            busyFlow.value = true
            repository.clearCollection()
            statusMessageFlow.value = "Wyczyszczono lokalną kolekcję i historię."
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

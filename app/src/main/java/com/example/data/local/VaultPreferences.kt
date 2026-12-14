package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.CardLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.vaultDataStore: DataStore<Preferences> by preferencesDataStore(name = "pokevault_prefs")

data class VaultPrefsSnapshot(
    val scannerAutoAdd: Boolean = false,
    val enabledLanguages: Set<CardLanguage> = CardLanguage.entries.toSet(),
    val databaseImported: Boolean = false,
    val databaseImportedAtMillis: Long = 0L,
    val databaseSetsCount: Int = 0,
    val databaseCardsCount: Int = 0,
    val databaseSealedCount: Int = 0
) {
    fun orderedEnabledLanguages(): List<CardLanguage> =
        CardLanguage.entries.filter { enabledLanguages.contains(it) }.ifEmpty { listOf(CardLanguage.ENGLISH) }

    val singleEnabledLanguage: CardLanguage?
        get() = orderedEnabledLanguages().singleOrNull()

    val enabledApiLanguages: List<String>
        get() = orderedEnabledLanguages().flatMap { it.apiLanguages }
}

class VaultPreferences(private val context: Context) {

    private object Keys {
        val SCANNER_AUTO_ADD = booleanPreferencesKey("scanner_auto_add")
        val ENABLED_CARD_LANGUAGES = stringPreferencesKey("enabled_card_languages")
        val DATABASE_IMPORTED = booleanPreferencesKey("database_imported")
        val DATABASE_IMPORTED_AT_MILLIS = longPreferencesKey("database_imported_at_millis")
        val DATABASE_SETS_COUNT = intPreferencesKey("database_sets_count")
        val DATABASE_CARDS_COUNT = intPreferencesKey("database_cards_count")
        val DATABASE_SEALED_COUNT = intPreferencesKey("database_sealed_count")
    }

    val prefsFlow: Flow<VaultPrefsSnapshot> = context.vaultDataStore.data.map { prefs ->
        val rawLangs = prefs[Keys.ENABLED_CARD_LANGUAGES]
        val parsedLangs = rawLangs
            ?.split(',')
            ?.mapNotNull { token ->
                val clean = token.trim()
                if (clean.isEmpty()) null else runCatching { CardLanguage.valueOf(clean) }.getOrNull()
            }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }
            ?: CardLanguage.entries.toSet()
        VaultPrefsSnapshot(
            scannerAutoAdd = prefs[Keys.SCANNER_AUTO_ADD] ?: false,
            enabledLanguages = parsedLangs,
            databaseImported = prefs[Keys.DATABASE_IMPORTED] ?: false,
            databaseImportedAtMillis = prefs[Keys.DATABASE_IMPORTED_AT_MILLIS] ?: 0L,
            databaseSetsCount = prefs[Keys.DATABASE_SETS_COUNT] ?: 0,
            databaseCardsCount = prefs[Keys.DATABASE_CARDS_COUNT] ?: 0,
            databaseSealedCount = prefs[Keys.DATABASE_SEALED_COUNT] ?: 0
        )
    }

    suspend fun getSnapshot(): VaultPrefsSnapshot = prefsFlow.first()

    suspend fun markDatabaseImported(
        importedAtMillis: Long,
        setsCount: Int,
        cardsCount: Int,
        sealedCount: Int
    ) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.DATABASE_IMPORTED] = true
            prefs[Keys.DATABASE_IMPORTED_AT_MILLIS] = importedAtMillis
            prefs[Keys.DATABASE_SETS_COUNT] = setsCount
            prefs[Keys.DATABASE_CARDS_COUNT] = cardsCount
            prefs[Keys.DATABASE_SEALED_COUNT] = sealedCount
        }
    }

    suspend fun setScannerAutoAdd(enabled: Boolean) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.SCANNER_AUTO_ADD] = enabled
        }
    }

    suspend fun setEnabledLanguages(languages: Set<CardLanguage>) {
        val sanitized = CardLanguage.entries.filter { languages.contains(it) }
            .ifEmpty { listOf(CardLanguage.ENGLISH) }
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.ENABLED_CARD_LANGUAGES] = sanitized.joinToString(",") { it.name }
        }
    }
}

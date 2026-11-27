package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.DisplayCurrency
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.vaultDataStore: DataStore<Preferences> by preferencesDataStore(name = "pokevault_prefs")

data class VaultPrefsSnapshot(
    val eurPlnRate: Double = 4.30,
    val nbpEffectiveDate: String? = null,
    val lastPriceSyncMillis: Long = 0L,
    val lastCatalogSyncMillis: Long = 0L,
    val preferredCurrency: DisplayCurrency = DisplayCurrency.PLN,
    val scannerAutoAdd: Boolean = false,
    val cardmarketPriceType: CardmarketPriceType = CardmarketPriceType.TREND,
    val enabledLanguages: Set<CardLanguage> = CardLanguage.entries.toSet()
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
        val EUR_PLN_RATE = doublePreferencesKey("eur_pln_rate")
        val NBP_EFFECTIVE_DATE = stringPreferencesKey("nbp_effective_date")
        val LAST_PRICE_SYNC_MILLIS = longPreferencesKey("last_price_sync_millis")
        val LAST_CATALOG_SYNC_MILLIS = longPreferencesKey("last_catalog_sync_millis")
        val PREFERRED_CURRENCY = stringPreferencesKey("preferred_currency")
        val SCANNER_AUTO_ADD = booleanPreferencesKey("scanner_auto_add")
        val CARDMARKET_PRICE_TYPE = stringPreferencesKey("cardmarket_price_type")
        val ENABLED_CARD_LANGUAGES = stringPreferencesKey("enabled_card_languages")
    }

    val prefsFlow: Flow<VaultPrefsSnapshot> = context.vaultDataStore.data.map { prefs ->
        val currencyCode = prefs[Keys.PREFERRED_CURRENCY] ?: DisplayCurrency.PLN.name
        val currency = runCatching { DisplayCurrency.valueOf(currencyCode) }.getOrDefault(DisplayCurrency.PLN)
        val priceTypeCode = prefs[Keys.CARDMARKET_PRICE_TYPE] ?: CardmarketPriceType.TREND.name
        val priceType = runCatching { CardmarketPriceType.valueOf(priceTypeCode) }.getOrDefault(CardmarketPriceType.TREND)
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
            eurPlnRate = prefs[Keys.EUR_PLN_RATE] ?: 4.30,
            nbpEffectiveDate = prefs[Keys.NBP_EFFECTIVE_DATE],
            lastPriceSyncMillis = prefs[Keys.LAST_PRICE_SYNC_MILLIS] ?: 0L,
            lastCatalogSyncMillis = prefs[Keys.LAST_CATALOG_SYNC_MILLIS] ?: 0L,
            preferredCurrency = currency,
            scannerAutoAdd = prefs[Keys.SCANNER_AUTO_ADD] ?: false,
            cardmarketPriceType = priceType,
            enabledLanguages = parsedLangs
        )
    }

    suspend fun getSnapshot(): VaultPrefsSnapshot = prefsFlow.first()

    suspend fun updateNbpRate(rate: Double, effectiveDate: String?) {
        if (rate <= 0.0) return
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.EUR_PLN_RATE] = rate
            if (!effectiveDate.isNullOrBlank()) {
                prefs[Keys.NBP_EFFECTIVE_DATE] = effectiveDate
            }
        }
    }

    suspend fun updateLastPriceSync(timestampMillis: Long) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.LAST_PRICE_SYNC_MILLIS] = timestampMillis
        }
    }

    suspend fun updateLastCatalogSync(timestampMillis: Long) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.LAST_CATALOG_SYNC_MILLIS] = timestampMillis
        }
    }

    suspend fun setPreferredCurrency(currency: DisplayCurrency) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.PREFERRED_CURRENCY] = currency.name
        }
    }

    suspend fun setScannerAutoAdd(enabled: Boolean) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.SCANNER_AUTO_ADD] = enabled
        }
    }

    suspend fun setCardmarketPriceType(priceType: CardmarketPriceType) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.CARDMARKET_PRICE_TYPE] = priceType.name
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

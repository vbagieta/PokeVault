package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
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
    val enabledLanguages: Set<CardLanguage> = CardLanguage.entries.toSet(),
    val databaseImported: Boolean = false,
    val databaseImportedAtMillis: Long = 0L,
    val databaseSetsCount: Int = 0,
    val databaseCardsCount: Int = 0,
    val databaseSealedCount: Int = 0,
    val eurPlnRate: Double = 4.30,
    val lastPriceSyncAtMillis: Long = 0L,
    val lastPriceGuideTag: String = "",
    val dailyPriceSnapshotsEnabled: Boolean = true,
    val lastSnapshotDateKey: String = "",
    val hiddenSetIds: Set<String> = emptySet(),
    val customRarityOrder: List<String> = emptyList(),
    val defaultCollectionSort: String = "DEFAULT",
    val priceMetricMode: String = "TREND",
    val installedModules: List<InstalledModuleMeta> = emptyList()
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
        val ENABLED_CARD_LANGUAGES = stringPreferencesKey("enabled_card_languages")
        val DATABASE_IMPORTED = booleanPreferencesKey("database_imported")
        val DATABASE_IMPORTED_AT_MILLIS = longPreferencesKey("database_imported_at_millis")
        val DATABASE_SETS_COUNT = intPreferencesKey("database_sets_count")
        val DATABASE_CARDS_COUNT = intPreferencesKey("database_cards_count")
        val DATABASE_SEALED_COUNT = intPreferencesKey("database_sealed_count")
        val EUR_PLN_RATE = doublePreferencesKey("eur_pln_rate")
        val LAST_PRICE_SYNC_AT_MILLIS = longPreferencesKey("last_price_sync_at_millis")
        val LAST_PRICE_GUIDE_TAG = stringPreferencesKey("last_price_guide_tag")
        val DAILY_PRICE_SNAPSHOTS_ENABLED = booleanPreferencesKey("daily_price_snapshots_enabled")
        val LAST_SNAPSHOT_DATE_KEY = stringPreferencesKey("last_snapshot_date_key")
        val HIDDEN_SET_IDS = stringPreferencesKey("hidden_set_ids")
        val CUSTOM_RARITY_ORDER = stringPreferencesKey("custom_rarity_order")
        val DEFAULT_COLLECTION_SORT = stringPreferencesKey("default_collection_sort")
        val PRICE_METRIC_MODE = stringPreferencesKey("price_metric_mode")
        val INSTALLED_MODULES = stringPreferencesKey("installed_modules")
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
        val rawHiddenSets = prefs[Keys.HIDDEN_SET_IDS]
        val parsedHiddenSets = rawHiddenSets
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?: emptySet()
        val rawRarityOrder = prefs[Keys.CUSTOM_RARITY_ORDER]
        val parsedRarityOrder = rawRarityOrder
            ?.split('|')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
        VaultPrefsSnapshot(
            enabledLanguages = parsedLangs,
            databaseImported = prefs[Keys.DATABASE_IMPORTED] ?: false,
            databaseImportedAtMillis = prefs[Keys.DATABASE_IMPORTED_AT_MILLIS] ?: 0L,
            databaseSetsCount = prefs[Keys.DATABASE_SETS_COUNT] ?: 0,
            databaseCardsCount = prefs[Keys.DATABASE_CARDS_COUNT] ?: 0,
            databaseSealedCount = prefs[Keys.DATABASE_SEALED_COUNT] ?: 0,
            eurPlnRate = prefs[Keys.EUR_PLN_RATE] ?: 4.30,
            lastPriceSyncAtMillis = prefs[Keys.LAST_PRICE_SYNC_AT_MILLIS] ?: 0L,
            lastPriceGuideTag = prefs[Keys.LAST_PRICE_GUIDE_TAG].orEmpty(),
            dailyPriceSnapshotsEnabled = prefs[Keys.DAILY_PRICE_SNAPSHOTS_ENABLED] ?: true,
            lastSnapshotDateKey = prefs[Keys.LAST_SNAPSHOT_DATE_KEY].orEmpty(),
            hiddenSetIds = parsedHiddenSets,
            customRarityOrder = parsedRarityOrder,
            defaultCollectionSort = prefs[Keys.DEFAULT_COLLECTION_SORT] ?: "DEFAULT",
            priceMetricMode = prefs[Keys.PRICE_METRIC_MODE] ?: "TREND",
            installedModules = parseInstalledModules(prefs[Keys.INSTALLED_MODULES])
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

    suspend fun clearDatabaseImported() {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.DATABASE_IMPORTED] = false
            prefs[Keys.DATABASE_IMPORTED_AT_MILLIS] = 0L
            prefs[Keys.DATABASE_SETS_COUNT] = 0
            prefs[Keys.DATABASE_CARDS_COUNT] = 0
            prefs[Keys.DATABASE_SEALED_COUNT] = 0
            prefs.remove(Keys.INSTALLED_MODULES)
        }
    }

    suspend fun upsertInstalledModule(module: InstalledModuleMeta) {
        context.vaultDataStore.edit { prefs ->
            val current = parseInstalledModules(prefs[Keys.INSTALLED_MODULES])
                .filterNot { it.moduleId.equals(module.moduleId, ignoreCase = true) }
            val updated = (current + module).sortedBy { it.moduleId.lowercase() }
            prefs[Keys.INSTALLED_MODULES] = encodeInstalledModules(updated)
            prefs[Keys.DATABASE_IMPORTED] = updated.isNotEmpty()
            prefs[Keys.DATABASE_IMPORTED_AT_MILLIS] = module.importedAtMillis
            prefs[Keys.DATABASE_SETS_COUNT] = updated.sumOf { it.setsCount }
            prefs[Keys.DATABASE_CARDS_COUNT] = updated.sumOf { it.cardsCount }
            prefs[Keys.DATABASE_SEALED_COUNT] = updated.sumOf { it.sealedCount }
        }
    }

    suspend fun removeInstalledModule(moduleId: String) {
        context.vaultDataStore.edit { prefs ->
            val updated = parseInstalledModules(prefs[Keys.INSTALLED_MODULES])
                .filterNot { it.moduleId.equals(moduleId, ignoreCase = true) }
            prefs[Keys.INSTALLED_MODULES] = encodeInstalledModules(updated)
            prefs[Keys.DATABASE_IMPORTED] = updated.isNotEmpty()
            prefs[Keys.DATABASE_SETS_COUNT] = updated.sumOf { it.setsCount }
            prefs[Keys.DATABASE_CARDS_COUNT] = updated.sumOf { it.cardsCount }
            prefs[Keys.DATABASE_SEALED_COUNT] = updated.sumOf { it.sealedCount }
            if (updated.isEmpty()) {
                prefs[Keys.DATABASE_IMPORTED_AT_MILLIS] = 0L
            }
        }
    }

    suspend fun setEnabledLanguages(languages: Set<CardLanguage>) {
        val sanitized = CardLanguage.entries.filter { languages.contains(it) }
            .ifEmpty { listOf(CardLanguage.ENGLISH) }
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.ENABLED_CARD_LANGUAGES] = sanitized.joinToString(",") { it.name }
        }
    }

    suspend fun updatePriceSyncMeta(
        eurPlnRate: Double,
        syncedAtMillis: Long,
        snapshotDateKey: String? = null,
        priceGuideTag: String? = null
    ) {
        context.vaultDataStore.edit { prefs ->
            if (eurPlnRate in 2.5..8.0) {
                prefs[Keys.EUR_PLN_RATE] = eurPlnRate
            }
            if (syncedAtMillis > 0L) {
                prefs[Keys.LAST_PRICE_SYNC_AT_MILLIS] = syncedAtMillis
            }
            if (!snapshotDateKey.isNullOrBlank()) {
                prefs[Keys.LAST_SNAPSHOT_DATE_KEY] = snapshotDateKey
            }
            if (!priceGuideTag.isNullOrBlank()) {
                prefs[Keys.LAST_PRICE_GUIDE_TAG] = priceGuideTag
            }
        }
    }

    suspend fun setDailyPriceSnapshotsEnabled(enabled: Boolean) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.DAILY_PRICE_SNAPSHOTS_ENABLED] = enabled
        }
    }

    suspend fun setHiddenSetIds(setIds: Set<String>) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.HIDDEN_SET_IDS] = setIds
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .sorted()
                .joinToString(",")
        }
    }

    suspend fun setCustomRarityOrder(order: List<String>) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_RARITY_ORDER] = order
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
                .joinToString("|")
        }
    }

    suspend fun setDefaultCollectionSort(sortName: String) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_COLLECTION_SORT] = sortName.trim().ifEmpty { "DEFAULT" }
        }
    }

    suspend fun setPriceMetricMode(modeName: String) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.PRICE_METRIC_MODE] = modeName.trim().ifEmpty { "TREND" }
        }
    }

    private fun parseInstalledModules(raw: String?): List<InstalledModuleMeta> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = org.json.JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val moduleId = obj.optString("moduleId", "").trim()
                    if (moduleId.isEmpty()) continue
                    val setIdsJson = obj.optJSONArray("setIds")
                    val setIds = buildList {
                        if (setIdsJson != null) {
                            for (j in 0 until setIdsJson.length()) {
                                val sid = setIdsJson.optString(j, "").trim()
                                if (sid.isNotEmpty()) add(sid)
                            }
                        }
                    }
                    add(
                        InstalledModuleMeta(
                            moduleId = moduleId,
                            eraLabel = obj.optString("eraLabel", moduleId).ifBlank { moduleId },
                            builtAt = obj.optString("builtAt", ""),
                            schemaVersion = obj.optString("schemaVersion", "1.0.0"),
                            setsCount = obj.optInt("setsCount", setIds.size),
                            cardsCount = obj.optInt("cardsCount", 0),
                            sealedCount = obj.optInt("sealedCount", 0),
                            setIds = setIds,
                            importedAtMillis = obj.optLong("importedAtMillis", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeInstalledModules(modules: List<InstalledModuleMeta>): String {
        val array = org.json.JSONArray()
        modules.forEach { mod ->
            val setIdsArr = org.json.JSONArray()
            mod.setIds.forEach { setIdsArr.put(it) }
            val obj = org.json.JSONObject().apply {
                put("moduleId", mod.moduleId)
                put("eraLabel", mod.eraLabel)
                put("builtAt", mod.builtAt)
                put("schemaVersion", mod.schemaVersion)
                put("setsCount", mod.setsCount)
                put("cardsCount", mod.cardsCount)
                put("sealedCount", mod.sealedCount)
                put("setIds", setIdsArr)
                put("importedAtMillis", mod.importedAtMillis)
            }
            array.put(obj)
        }
        return array.toString()
    }
}

data class InstalledModuleMeta(
    val moduleId: String,
    val eraLabel: String,
    val builtAt: String,
    val schemaVersion: String,
    val setsCount: Int,
    val cardsCount: Int,
    val sealedCount: Int,
    val setIds: List<String>,
    val importedAtMillis: Long
)

package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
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
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.vaultDataStore: DataStore<Preferences> by preferencesDataStore(name = "pokevault_prefs")

enum class PersistedStateStore { HINTS, DATASTORE }

enum class PersistedStateType { BOOLEAN, INT, LONG, DOUBLE, STRING }

data class PersistedStateEntry(
    val store: PersistedStateStore,
    val key: String,
    val description: String,
    val type: PersistedStateType,
    val currentValue: String,
    val defaultValue: String,
    val isPersisted: Boolean,
    val isModified: Boolean
)

object VaultHintKeys {
    const val PREFS_NAME = "pokevault_hints"

    internal data class HintDescriptor(
        val key: String,
        val description: String,
        val type: PersistedStateType,
        val defaultValue: String
    )

    private val _descriptors = mutableListOf<HintDescriptor>()
    internal val descriptors: List<HintDescriptor> get() = _descriptors

    private fun regBoolean(key: String, default: Boolean, description: String): String {
        _descriptors += HintDescriptor(key, description, PersistedStateType.BOOLEAN, default.toString())
        return key
    }

    val SWIPE_DELETE_HINT_SHOWN = regBoolean(
        key = "swipe_delete_hint_shown",
        default = false,
        description = "Czy wyświetlono już animację podpowiedzi przesuwania w bok przy usuwaniu w „Twoje egzemplarze”."
    )

    val PINCH_GRID_HINT_SHOWN = regBoolean(
        key = "pinch_grid_hint_shown",
        default = false,
        description = "Czy wyświetlono już animację podpowiedzi zmiany układu kart 2×N / 3×N gestem uszczypnięcia w Kolekcji."
    )

    val HIRES_TAP_HINT_SHOWN = regBoolean(
        key = "hires_tap_hint_shown",
        default = false,
        description = "Czy wyświetlono już animację podpowiedzi kliknięcia grafiki hi-res, aby otworzyć podgląd pełnoekranowy."
    )

    val EDIT_ENTRY_HINT_SHOWN = regBoolean(
        key = "edit_entry_hint_shown",
        default = false,
        description = "Czy wyświetlono już animację podpowiedzi kliknięcia na egzemplarz, aby go edytować."
    )

    val NOTIFICATION_SETUP_BANNER_DISMISSED = regBoolean(
        key = "notification_setup_banner_dismissed",
        default = false,
        description = "Czy ukryto baner konfiguracji kategorii powiadomień na górze Ustawień."
    )
}

data class CustomSetEntry(
    val name: String,
    val language: String = "en"
) {
    val badge: String
        get() = when (language.lowercase()) {
            "ja", "jp" -> "JP"
            "zh", "cn" -> "ZH"
            else -> "EN"
        }
}

data class VaultPrefsSnapshot(
    val enabledLanguages: Set<CardLanguage> = CardLanguage.entries.toSet(),
    val databaseImported: Boolean = false,
    val databaseImportedAtMillis: Long = 0L,
    val databaseSetsCount: Int = 0,
    val databaseCardsCount: Int = 0,
    val databaseSealedCount: Int = 0,
    val eurPlnRate: Double = 4.30,
    val usdPlnRate: Double = 4.10,
    val lastPriceSyncAtMillis: Long = 0L,
    val lastPriceGuideTag: String = "",
    val lastPriceGuideUpdatedAtMillis: Long = 0L,
    val dailyPriceSnapshotsEnabled: Boolean = true,
    val lastSnapshotDateKey: String = "",
    val hiddenSetIds: Set<String> = emptySet(),
    val customRarityOrder: List<String> = emptyList(),
    val defaultCollectionSort: String = "DEFAULT",
    val defaultCollectionSealedSort: String = "DEFAULT",
    val defaultSetCardsSort: String = "NUMBER",
    val defaultSetSealedSort: String = "DEFAULT",
    val hideUnmappedSealed: Boolean = false,
    val recordAllCatalogPricesHistory: Boolean = true,
    val alternativeCollectionView: Boolean = false,
    val hideCardNumberInCollection: Boolean = true,
    val demoModeEnabled: Boolean = false,
    val defaultGridColumns: Int = 2,
    val cardTrendRange: String = "D7",
    val forceEmptyCollectionPreview: String = "none",
    val gyroCardTiltEnabled: Boolean = false,
    val displayCurrency: String = "PLN",
    val priceUpdateNotificationEnabled: Boolean = false,
    val customSets: List<CustomSetEntry> = emptyList(),
    val priceMetricMode: String = "AVG",
    val priceSourceMode: String = "CARDMARKET",
    val installedModules: List<InstalledModuleMeta> = emptyList(),
    val developerModeEnabled: Boolean = false
) {
    fun orderedEnabledLanguages(): List<CardLanguage> =
        CardLanguage.entries.filter { enabledLanguages.contains(it) }.ifEmpty { listOf(CardLanguage.ENGLISH) }

    val singleEnabledLanguage: CardLanguage?
        get() = orderedEnabledLanguages().singleOrNull()

    val enabledApiLanguages: List<String>
        get() = orderedEnabledLanguages().flatMap { it.apiLanguages }
}

class VaultPreferences(private val context: Context) {

    private data class KeyDescriptor(
        val key: Preferences.Key<*>,
        val description: String,
        val type: PersistedStateType,
        val defaultValue: String
    )

    private object Keys {
        private val _descriptors = mutableListOf<KeyDescriptor>()
        val descriptors: List<KeyDescriptor> get() = _descriptors

        private fun regString(name: String, default: String = "", description: String = ""): Preferences.Key<String> =
            stringPreferencesKey(name).also { _descriptors += KeyDescriptor(it, description, PersistedStateType.STRING, default) }

        private fun regBoolean(name: String, default: Boolean, description: String = ""): Preferences.Key<Boolean> =
            booleanPreferencesKey(name).also { _descriptors += KeyDescriptor(it, description, PersistedStateType.BOOLEAN, default.toString()) }

        private fun regInt(name: String, default: Int = 0, description: String = ""): Preferences.Key<Int> =
            intPreferencesKey(name).also { _descriptors += KeyDescriptor(it, description, PersistedStateType.INT, default.toString()) }

        private fun regLong(name: String, default: Long = 0L, description: String = ""): Preferences.Key<Long> =
            longPreferencesKey(name).also { _descriptors += KeyDescriptor(it, description, PersistedStateType.LONG, default.toString()) }

        private fun regDouble(name: String, default: Double = 0.0, description: String = ""): Preferences.Key<Double> =
            doublePreferencesKey(name).also { _descriptors += KeyDescriptor(it, description, PersistedStateType.DOUBLE, default.toString()) }

        val ENABLED_CARD_LANGUAGES = regString(
            "enabled_card_languages",
            CardLanguage.entries.joinToString(",") { it.name },
            "Aktywne języki katalogu kart (np. ENGLISH, JAPANESE, CHINESE)."
        )
        val DATABASE_IMPORTED = regBoolean(
            "database_imported",
            false,
            "Czy lokalna baza katalogu kart została już zaimportowana."
        )
        val DATABASE_IMPORTED_AT_MILLIS = regLong(
            "database_imported_at_millis",
            0L,
            "Znacznik czasu (ms) ostatniego importu bazy lub modułu."
        )
        val DATABASE_SETS_COUNT = regInt(
            "database_sets_count",
            0,
            "Łączna liczba zaimportowanych setów w lokalnej bazie."
        )
        val DATABASE_CARDS_COUNT = regInt(
            "database_cards_count",
            0,
            "Łączna liczba zaimportowanych kart w lokalnej bazie."
        )
        val DATABASE_SEALED_COUNT = regInt(
            "database_sealed_count",
            0,
            "Łączna liczba zaimportowanych produktów sealed w bazie."
        )
        val EUR_PLN_RATE = regDouble(
            "eur_pln_rate",
            4.30,
            "Zapisany kurs przeliczeniowy EUR → PLN używany do wyceny."
        )
        val USD_PLN_RATE = regDouble(
            "usd_pln_rate",
            4.10,
            "Zapisany kurs przeliczeniowy USD → PLN używany do wyceny TCGplayer."
        )
        val LAST_PRICE_SYNC_AT_MILLIS = regLong(
            "last_price_sync_at_millis",
            0L,
            "Znacznik czasu (ms) ostatniej synchronizacji cen z Cardmarket."
        )
        val LAST_PRICE_GUIDE_TAG = regString(
            "last_price_guide_tag",
            "",
            "Identyfikator ostatnio pobranego cennika Cardmarket."
        )
        val LAST_PRICE_GUIDE_UPDATED_AT_MILLIS = regLong(
            "last_price_guide_updated_at_millis",
            0L,
            "Data i godzina aktualizacji pliku cennika Cardmarket S3."
        )
        val DAILY_PRICE_SNAPSHOTS_ENABLED = regBoolean(
            "daily_price_snapshots_enabled",
            true,
            "Czy codziennie zapisywać snapshot wartości kolekcji do wykresu."
        )
        val LAST_SNAPSHOT_DATE_KEY = regString(
            "last_snapshot_date_key",
            "",
            "Data (YYYY-MM-DD) ostatnio zapisanego dziennego snapshota."
        )
        val HIDDEN_SET_IDS = regString(
            "hidden_set_ids",
            "",
            "Lista ID setów ukrytych przez użytkownika w katalogu."
        )
        val CUSTOM_RARITY_ORDER = regString(
            "custom_rarity_order",
            "",
            "Własna kolejność rzadkości kart ustawiona przez użytkownika."
        )
        val DEFAULT_COLLECTION_SORT = regString(
            "default_collection_sort",
            "DEFAULT",
            "Domyślne sortowanie kart w zakładce Kolekcja."
        )
        val DEFAULT_COLLECTION_SEALED_SORT = regString(
            "default_collection_sealed_sort",
            "DEFAULT",
            "Domyślne sortowanie produktów w zakładce Kolekcja."
        )
        val DEFAULT_SET_CARDS_SORT = regString(
            "default_set_cards_sort",
            "NUMBER",
            "Domyślne sortowanie kart wewnątrz widoku setu."
        )
        val DEFAULT_SET_SEALED_SORT = regString(
            "default_set_sealed_sort",
            "DEFAULT",
            "Domyślne sortowanie produktów wewnątrz widoku setu."
        )
        val HIDE_UNMAPPED_SEALED_AND_CARDS = regBoolean(
            "hide_unmapped_sealed_and_cards",
            false,
            "Ukrywa wszystkie karty oraz produkty sealed, które nie mają ceny ani przypisanego identyfikatora Cardmarket."
        )
        val RECORD_ALL_CATALOG_PRICES_HISTORY = regBoolean(
            "record_all_catalog_prices_history",
            true,
            "Codziennie zapisuje historię cen (AVG i LOW) dla wszystkich kart i produktów w katalogu (również spoza kolekcji). Wyłączenie ogranicza zapis tylko do posiadanych pozycji."
        )
        val ALTERNATIVE_COLLECTION_VIEW = regBoolean(
            "alternative_collection_view",
            false,
            "Przywraca poprzedni układ kart i produktów w głównej Kolekcji (bez szarego kafelka wokół pozycji)."
        )
        val HIDE_CARD_NUMBER_IN_COLLECTION = regBoolean(
            "hide_card_number_in_collection",
            true,
            "Ukrywa numer karty na kafelkach w głównej Kolekcji (dotyczy domyślnego widoku kafelkowego)."
        )
        val DEMO_MODE_ENABLED = regBoolean(
            "demo_mode_enabled",
            false,
            "Pokazuje losowe, łagodne wartości demonstracyjne (+/-) na wykresach oraz kafelkach do testowania układu UI."
        )
        val DEFAULT_GRID_COLUMNS = regInt(
            "default_grid_columns",
            2,
            "Domyślna liczba kolumn (2 lub 3) w siatkach kart w Kolekcji oraz widokach setów."
        )
        val CARD_TREND_RANGE = regString(
            "card_trend_range",
            "D7",
            "Okres używany do obliczania wzrostu/spadku (%) wyświetlanego przy kartach i produktach (D7, D30, D90, ALL)."
        )
        val FORCE_EMPTY_COLLECTION_PREVIEW = regString(
            "force_empty_collection_preview",
            "none",
            "Wymusza podgląd ekranu pustego skarbca lub braku zainstalowanych modułów (none, empty_vault, no_modules)."
        )
        val GYRO_CARD_TILT_ENABLED = regBoolean(
            "gyro_card_tilt_enabled",
            false,
            "Delikatnie przechyla powiększoną kartę w przestrzeni 3D wraz z ruchem telefonu oraz dodaje subtelny połysk światła i efekt holo."
        )
        val DISPLAY_CURRENCY = regString(
            "display_currency",
            "PLN",
            "Waluta wyświetlania cen (PLN, EUR)."
        )
        val PRICE_UPDATE_NOTIFICATION_ENABLED = regBoolean(
            "price_update_notification_enabled",
            false,
            "Wysyła ciche powiadomienie z wyceną kolekcji i dzienną zmianą po pobraniu nowego pliku cen z Cardmarket S3."
        )
        val CUSTOM_SETS = regString(
            "custom_sets",
            "",
            "Zapisane własne (custom) sety wraz z ich językiem."
        )
        val PRICE_METRIC_MODE = regString(
            "price_metric_mode",
            "AVG",
            "Wybrana metryka wyceny Cardmarket (AVG lub LOW)."
        )
        val PRICE_SOURCE_MODE = regString(
            "price_source_mode",
            "CARDMARKET",
            "Wybrane źródło cen rynkowych (CARDMARKET lub TCGPLAYER)."
        )
        val INSTALLED_MODULES = regString(
            "installed_modules",
            "",
            "Metadane zainstalowanych modułów er (JSON z sumami kontrolnymi)."
        )
        val DEVELOPER_MODE_ENABLED = regBoolean(
            "developer_mode_enabled",
            false,
            "Czy tryb dewelopera w Ustawieniach jest aktualnie włączony."
        )
    }

    private val obsoleteDataStoreKeys = setOf("widget_background", "hide_unmapped_sealed")

    private fun observeHintsFlow(): Flow<Map<String, Any?>> = callbackFlow {
        val sp = context.getSharedPreferences(VaultHintKeys.PREFS_NAME, Context.MODE_PRIVATE)
        trySend(sp.all.toMap())
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, _ ->
            trySend(prefs.all.toMap())
        }
        sp.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { sp.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    /**
     * Automatically exposes EVERY persisted state in both `pokevault_hints` (SharedPreferences)
     * and `pokevault_prefs` (DataStore), merging registered defaults with any dynamically stored keys.
     */
    val allPersistedStatesFlow: Flow<List<PersistedStateEntry>> = combine(
        observeHintsFlow(),
        context.vaultDataStore.data
    ) { hintsMap, dsPrefs ->
        val result = ArrayList<PersistedStateEntry>()

        // 1. Hints & tutorials (SharedPreferences: pokevault_hints)
        val seenHintKeys = HashSet<String>()
        for (desc in VaultHintKeys.descriptors) {
            seenHintKeys += desc.key
            val hasKey = hintsMap.containsKey(desc.key)
            val cur = if (hasKey) hintsMap[desc.key]?.toString().orEmpty() else desc.defaultValue
            result += PersistedStateEntry(
                store = PersistedStateStore.HINTS,
                key = desc.key,
                description = desc.description,
                type = desc.type,
                currentValue = cur,
                defaultValue = desc.defaultValue,
                isPersisted = hasKey,
                isModified = hasKey && cur != desc.defaultValue
            )
        }
        for ((k, v) in hintsMap.entries.sortedBy { it.key.lowercase() }) {
            if (k in seenHintKeys) continue
            val inferredType = when (v) {
                is Boolean -> PersistedStateType.BOOLEAN
                is Int -> PersistedStateType.INT
                is Long -> PersistedStateType.LONG
                is Float, is Double -> PersistedStateType.DOUBLE
                else -> PersistedStateType.STRING
            }
            val defaultVal = when (inferredType) {
                PersistedStateType.BOOLEAN -> "false"
                PersistedStateType.INT, PersistedStateType.LONG -> "0"
                PersistedStateType.DOUBLE -> "0.0"
                PersistedStateType.STRING -> ""
            }
            val cur = v?.toString().orEmpty()
            result += PersistedStateEntry(
                store = PersistedStateStore.HINTS,
                key = k,
                description = "Automatycznie wykryty stan podpowiedzi (SharedPreferences).",
                type = inferredType,
                currentValue = cur,
                defaultValue = defaultVal,
                isPersisted = true,
                isModified = cur != defaultVal
            )
        }

        // 2. DataStore preferences (pokevault_prefs)
        val dsMap = dsPrefs.asMap()
        val dsByName = dsMap.entries.associate { it.key.name to (it.key to it.value) }
        val seenDsKeys = HashSet<String>()
        for (desc in Keys.descriptors) {
            val name = desc.key.name
            seenDsKeys += name
            val pair = dsByName[name]
            val hasKey = pair != null
            val cur = if (hasKey) pair.second.toString() else desc.defaultValue
            result += PersistedStateEntry(
                store = PersistedStateStore.DATASTORE,
                key = name,
                description = desc.description,
                type = desc.type,
                currentValue = cur,
                defaultValue = desc.defaultValue,
                isPersisted = hasKey,
                isModified = hasKey && cur != desc.defaultValue
            )
        }
        for ((name, pair) in dsByName.entries.sortedBy { it.key.lowercase() }) {
            if (name in seenDsKeys || name in obsoleteDataStoreKeys) continue
            val value = pair.second
            val inferredType = when (value) {
                is Boolean -> PersistedStateType.BOOLEAN
                is Int -> PersistedStateType.INT
                is Long -> PersistedStateType.LONG
                is Double, is Float -> PersistedStateType.DOUBLE
                else -> PersistedStateType.STRING
            }
            val defaultVal = when (inferredType) {
                PersistedStateType.BOOLEAN -> "false"
                PersistedStateType.INT, PersistedStateType.LONG -> "0"
                PersistedStateType.DOUBLE -> "0.0"
                PersistedStateType.STRING -> ""
            }
            val cur = value.toString()
            result += PersistedStateEntry(
                store = PersistedStateStore.DATASTORE,
                key = name,
                description = "Automatycznie wykryty stan wewnętrzny (DataStore).",
                type = inferredType,
                currentValue = cur,
                defaultValue = defaultVal,
                isPersisted = true,
                isModified = cur != defaultVal
            )
        }

        result
    }

    suspend fun updatePersistedState(
        store: PersistedStateStore,
        key: String,
        type: PersistedStateType,
        rawValue: String
    ): Result<Unit> = runCatching {
        when (store) {
            PersistedStateStore.HINTS -> {
                val sp = context.getSharedPreferences(VaultHintKeys.PREFS_NAME, Context.MODE_PRIVATE)
                val editor = sp.edit()
                when (type) {
                    PersistedStateType.BOOLEAN -> {
                        val b = rawValue.trim().lowercase().toBooleanStrictOrNull()
                            ?: error("Wpisz true lub false")
                        editor.putBoolean(key, b)
                    }
                    PersistedStateType.INT -> {
                        val n = rawValue.trim().toIntOrNull() ?: error("Wpisz poprawną liczbę całkowitą")
                        editor.putInt(key, n)
                    }
                    PersistedStateType.LONG -> {
                        val n = rawValue.trim().toLongOrNull() ?: error("Wpisz poprawną liczbę całkowitą (Long)")
                        editor.putLong(key, n)
                    }
                    PersistedStateType.DOUBLE -> {
                        val d = rawValue.trim().replace(',', '.').toFloatOrNull()
                            ?: error("Wpisz poprawną liczbę zmiennoprzecinkową")
                        editor.putFloat(key, d)
                    }
                    PersistedStateType.STRING -> editor.putString(key, rawValue)
                }
                editor.apply()
            }
            PersistedStateStore.DATASTORE -> {
                context.vaultDataStore.edit { prefs ->
                    when (type) {
                        PersistedStateType.BOOLEAN -> {
                            val b = rawValue.trim().lowercase().toBooleanStrictOrNull()
                                ?: error("Wpisz true lub false")
                            prefs[booleanPreferencesKey(key)] = b
                        }
                        PersistedStateType.INT -> {
                            val n = rawValue.trim().toIntOrNull() ?: error("Wpisz poprawną liczbę całkowitą")
                            prefs[intPreferencesKey(key)] = n
                        }
                        PersistedStateType.LONG -> {
                            val n = rawValue.trim().toLongOrNull() ?: error("Wpisz poprawną liczbę całkowitą (Long)")
                            prefs[longPreferencesKey(key)] = n
                        }
                        PersistedStateType.DOUBLE -> {
                            val d = rawValue.trim().replace(',', '.').toDoubleOrNull()
                                ?: error("Wpisz poprawną liczbę zmiennoprzecinkową")
                            prefs[doublePreferencesKey(key)] = d
                        }
                        PersistedStateType.STRING -> {
                            prefs[stringPreferencesKey(key)] = rawValue
                        }
                    }
                }
            }
        }
    }

    suspend fun resetPersistedState(
        store: PersistedStateStore,
        key: String,
        type: PersistedStateType
    ) {
        when (store) {
            PersistedStateStore.HINTS -> {
                context.getSharedPreferences(VaultHintKeys.PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .remove(key)
                    .apply()
            }
            PersistedStateStore.DATASTORE -> {
                context.vaultDataStore.edit { prefs ->
                    when (type) {
                        PersistedStateType.BOOLEAN -> prefs.remove(booleanPreferencesKey(key))
                        PersistedStateType.INT -> prefs.remove(intPreferencesKey(key))
                        PersistedStateType.LONG -> prefs.remove(longPreferencesKey(key))
                        PersistedStateType.DOUBLE -> prefs.remove(doublePreferencesKey(key))
                        PersistedStateType.STRING -> prefs.remove(stringPreferencesKey(key))
                    }
                }
            }
        }
    }

    suspend fun removeObsoleteKeys() {
        context.vaultDataStore.edit { prefs ->
            for (key in obsoleteDataStoreKeys) {
                prefs.remove(stringPreferencesKey(key))
                prefs.remove(booleanPreferencesKey(key))
                prefs.remove(intPreferencesKey(key))
                prefs.remove(longPreferencesKey(key))
                prefs.remove(doublePreferencesKey(key))
            }
        }
    }

    suspend fun resetAllPersistedStates(keepDeveloperMode: Boolean = true) {
        context.getSharedPreferences(VaultHintKeys.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
        context.vaultDataStore.edit { prefs ->
            val wasDev = prefs[Keys.DEVELOPER_MODE_ENABLED] ?: false
            prefs.clear()
            if (keepDeveloperMode && wasDev) {
                prefs[Keys.DEVELOPER_MODE_ENABLED] = true
            }
        }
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
            usdPlnRate = prefs[Keys.USD_PLN_RATE] ?: 4.10,
            lastPriceSyncAtMillis = prefs[Keys.LAST_PRICE_SYNC_AT_MILLIS] ?: 0L,
            lastPriceGuideTag = prefs[Keys.LAST_PRICE_GUIDE_TAG].orEmpty(),
            lastPriceGuideUpdatedAtMillis = prefs[Keys.LAST_PRICE_GUIDE_UPDATED_AT_MILLIS] ?: 0L,
            dailyPriceSnapshotsEnabled = prefs[Keys.DAILY_PRICE_SNAPSHOTS_ENABLED] ?: true,
            lastSnapshotDateKey = prefs[Keys.LAST_SNAPSHOT_DATE_KEY].orEmpty(),
            hiddenSetIds = parsedHiddenSets,
            customRarityOrder = parsedRarityOrder,
            defaultCollectionSort = prefs[Keys.DEFAULT_COLLECTION_SORT] ?: "DEFAULT",
            defaultCollectionSealedSort = prefs[Keys.DEFAULT_COLLECTION_SEALED_SORT] ?: "DEFAULT",
            defaultSetCardsSort = prefs[Keys.DEFAULT_SET_CARDS_SORT] ?: "NUMBER",
            defaultSetSealedSort = prefs[Keys.DEFAULT_SET_SEALED_SORT] ?: "DEFAULT",
            hideUnmappedSealed = prefs[Keys.HIDE_UNMAPPED_SEALED_AND_CARDS] ?: false,
            recordAllCatalogPricesHistory = prefs[Keys.RECORD_ALL_CATALOG_PRICES_HISTORY] ?: true,
            alternativeCollectionView = prefs[Keys.ALTERNATIVE_COLLECTION_VIEW] ?: false,
            hideCardNumberInCollection = prefs[Keys.HIDE_CARD_NUMBER_IN_COLLECTION] ?: true,
            demoModeEnabled = prefs[Keys.DEMO_MODE_ENABLED] ?: false,
            defaultGridColumns = if ((prefs[Keys.DEFAULT_GRID_COLUMNS] ?: 2) == 3) 3 else 2,
            cardTrendRange = (prefs[Keys.CARD_TREND_RANGE] ?: "D7").ifBlank { "D7" },
            forceEmptyCollectionPreview = (prefs[Keys.FORCE_EMPTY_COLLECTION_PREVIEW] ?: "none").ifBlank { "none" },
            gyroCardTiltEnabled = prefs[Keys.GYRO_CARD_TILT_ENABLED] ?: false,
            displayCurrency = if ((prefs[Keys.DISPLAY_CURRENCY] ?: "PLN").equals("EUR", ignoreCase = true)) "EUR" else "PLN",
            priceUpdateNotificationEnabled = prefs[Keys.PRICE_UPDATE_NOTIFICATION_ENABLED] ?: false,
            customSets = parseCustomSets(prefs[Keys.CUSTOM_SETS]),
            priceMetricMode = "AVG",
            priceSourceMode = (prefs[Keys.PRICE_SOURCE_MODE] ?: "CARDMARKET").let {
                if (it.equals("TCGPLAYER", ignoreCase = true)) "TCGPLAYER" else "CARDMARKET"
            },
            installedModules = parseInstalledModules(prefs[Keys.INSTALLED_MODULES]),
            developerModeEnabled = prefs[Keys.DEVELOPER_MODE_ENABLED] ?: false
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
        priceGuideTag: String? = null,
        priceGuideUpdatedAtMillis: Long? = null,
        usdPlnRate: Double? = null
    ) {
        context.vaultDataStore.edit { prefs ->
            if (eurPlnRate in 2.5..8.0) {
                prefs[Keys.EUR_PLN_RATE] = eurPlnRate
            }
            if (usdPlnRate != null && usdPlnRate in 2.0..8.0) {
                prefs[Keys.USD_PLN_RATE] = usdPlnRate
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
            if (priceGuideUpdatedAtMillis != null && priceGuideUpdatedAtMillis > 0L) {
                prefs[Keys.LAST_PRICE_GUIDE_UPDATED_AT_MILLIS] = priceGuideUpdatedAtMillis
            }
        }
    }

    suspend fun setDailyPriceSnapshotsEnabled(enabled: Boolean) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.DAILY_PRICE_SNAPSHOTS_ENABLED] = enabled
        }
    }

    suspend fun setDeveloperModeEnabled(enabled: Boolean) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.DEVELOPER_MODE_ENABLED] = enabled
        }
    }

    suspend fun setDefaultGridColumns(columns: Int) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_GRID_COLUMNS] = if (columns == 3) 3 else 2
        }
    }

    suspend fun setCardTrendRange(rangeName: String) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.CARD_TREND_RANGE] = rangeName.trim().ifEmpty { "D7" }
        }
    }

    suspend fun setForceEmptyCollectionPreview(mode: String) {
        val normalized = when (mode.trim().lowercase()) {
            "empty_vault", "no_modules" -> mode.trim().lowercase()
            else -> "none"
        }
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.FORCE_EMPTY_COLLECTION_PREVIEW] = normalized
        }
    }

    suspend fun setGyroCardTiltEnabled(enabled: Boolean) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.GYRO_CARD_TILT_ENABLED] = enabled
        }
    }

    suspend fun setDisplayCurrency(currency: String) {
        val normalized = if (currency.equals("EUR", ignoreCase = true)) "EUR" else "PLN"
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.DISPLAY_CURRENCY] = normalized
        }
    }

    suspend fun resetHiddenStates() {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.LAST_PRICE_SYNC_AT_MILLIS] = 0L
            prefs[Keys.LAST_PRICE_GUIDE_TAG] = ""
            prefs[Keys.LAST_SNAPSHOT_DATE_KEY] = ""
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

    suspend fun setDefaultCollectionSealedSort(sortName: String) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_COLLECTION_SEALED_SORT] = sortName.trim().ifEmpty { "DEFAULT" }
        }
    }

    suspend fun setDefaultSetCardsSort(sortName: String) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_SET_CARDS_SORT] = sortName.trim().ifEmpty { "NUMBER" }
        }
    }

    suspend fun setDefaultSetSealedSort(sortName: String) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_SET_SEALED_SORT] = sortName.trim().ifEmpty { "DEFAULT" }
        }
    }

    suspend fun setHideUnmappedSealed(hide: Boolean) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.HIDE_UNMAPPED_SEALED_AND_CARDS] = hide
        }
    }

    private fun parseCustomSets(raw: String?): List<CustomSetEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split('|')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { token ->
                val parts = token.split("::", limit = 2)
                val name = parts[0].trim()
                val lang = parts.getOrNull(1)?.trim()?.lowercase().orEmpty().ifEmpty { "en" }
                CustomSetEntry(name = name, language = lang)
            }
            .filter { it.name.isNotEmpty() }
    }

    suspend fun addCustomSet(name: String, language: String = "en") {
        val clean = name.trim().replace("|", " ").replace("::", " ")
        if (clean.isEmpty()) return
        val cleanLang = when (language.trim().lowercase()) {
            "jp", "ja", "japanese" -> "ja"
            "zh", "cn", "chinese" -> "zh"
            else -> "en"
        }
        context.vaultDataStore.edit { prefs ->
            val current = parseCustomSets(prefs[Keys.CUSTOM_SETS])
            if (current.none { it.name.equals(clean, ignoreCase = true) }) {
                prefs[Keys.CUSTOM_SETS] = (current + CustomSetEntry(clean, cleanLang))
                    .joinToString("|") { "${it.name}::${it.language}" }
            }
        }
    }

    suspend fun removeCustomSet(name: String) {
        val clean = name.trim()
        context.vaultDataStore.edit { prefs ->
            val current = parseCustomSets(prefs[Keys.CUSTOM_SETS])
                .filterNot { it.name.equals(clean, ignoreCase = true) }
            prefs[Keys.CUSTOM_SETS] = current.joinToString("|") { "${it.name}::${it.language}" }
        }
    }

    suspend fun updateCustomSet(oldName: String, newName: String, newLanguage: String) {
        val cleanOld = oldName.trim()
        val cleanNew = newName.trim().replace("|", " ").replace("::", " ")
        if (cleanNew.isEmpty()) return
        val cleanLang = when (newLanguage.trim().lowercase()) {
            "jp", "ja", "japanese" -> "ja"
            "zh", "cn", "chinese" -> "zh"
            else -> "en"
        }
        context.vaultDataStore.edit { prefs ->
            val current = parseCustomSets(prefs[Keys.CUSTOM_SETS])
            val updated = current.map { entry ->
                if (entry.name.equals(cleanOld, ignoreCase = true)) {
                    CustomSetEntry(cleanNew, cleanLang)
                } else {
                    entry
                }
            }
            prefs[Keys.CUSTOM_SETS] = updated.joinToString("|") { "${it.name}::${it.language}" }
        }
    }

    suspend fun setPriceMetricMode(modeName: String) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.PRICE_METRIC_MODE] = "AVG"
        }
    }

    suspend fun setPriceSourceMode(sourceName: String) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.PRICE_SOURCE_MODE] =
                if (sourceName.trim().equals("TCGPLAYER", ignoreCase = true)) "TCGPLAYER" else "CARDMARKET"
        }
    }

    suspend fun restoreCustomSetsFromBackup(
        customSets: List<CustomSetEntry>,
        replaceExisting: Boolean
    ) {
        if (customSets.isEmpty() && !replaceExisting) return
        context.vaultDataStore.edit { prefs ->
            val merged = if (replaceExisting) {
                customSets
            } else {
                val existing = parseCustomSets(prefs[Keys.CUSTOM_SETS])
                (existing + customSets).distinctBy { it.name.lowercase() }
            }
            prefs[Keys.CUSTOM_SETS] = merged.joinToString("|") {
                "${it.name.trim().replace("|", " ").replace("::", " ")}::${it.language.lowercase()}"
            }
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
                            importedAtMillis = obj.optLong("importedAtMillis", 0L),
                            sha256 = obj.optString("sha256", "")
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
                put("sha256", mod.sha256)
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
    val importedAtMillis: Long,
    val sha256: String = ""
)

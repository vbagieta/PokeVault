package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.DisplayCurrency
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.LossCoral
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VaultBorder
import com.example.ui.theme.VaultIcons
import com.example.ui.theme.VaultSurface
import com.example.ui.theme.VaultSurfaceElevated
import com.example.ui.util.Formatters
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingImportReplaceMode by remember { mutableStateOf<Boolean?>(null) }
    var showImportChoiceDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackup(context, uri)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val replace = pendingImportReplaceMode ?: false
        pendingImportReplaceMode = null
        if (uri != null) {
            viewModel.importBackup(context, uri, replaceExisting = replace)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .background(VaultSurfaceElevated, CircleShape)
                    .testTag("settings_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Wróć",
                    tint = TextPrimary
                )
            }
            Text(
                text = "Ustawienia i Backup",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            state.backupStatusMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VaultSurfaceElevated,
                    border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // 1. Sync Cardmarket & NBP
            SettingsSectionCard(title = "Synchronizacja cen i kursu NBP") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianBg.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, VaultBorder.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SettingsInfoRow(
                            label = "Aktualny kurs NBP",
                            value = "1 EUR = ${Formatters.formatRate(state.summary.eurPlnRate)} zł" +
                                (state.summary.nbpEffectiveDate?.let { " · $it" } ?: " · lokalny"),
                            valueColor = CyanAccent
                        )
                        HorizontalDivider(color = VaultBorder.copy(alpha = 0.45f))
                        SettingsInfoRow(
                            label = "Ostatnia synchronizacja",
                            value = Formatters.formatTimestamp(state.summary.lastPriceSyncMillis),
                            valueColor = TextPrimary
                        )
                    }
                }

                Text(
                    text = "Ceny odświeżają się automatycznie w tle raz dziennie; przy błędzie API zachowujemy ostatnie dane.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )

                state.syncStatus.message?.takeIf { it.isNotBlank() }?.let { syncMsg ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = VaultSurfaceElevated,
                        border = BorderStroke(
                            1.dp,
                            if (state.syncStatus.isOfflineOrError) LossCoral.copy(alpha = 0.45f)
                            else CyanAccent.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = syncMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.syncStatus.isOfflineOrError) LossCoral else TextPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }

                Button(
                    onClick = viewModel::syncPricesNow,
                    enabled = !state.isBusy && !state.syncStatus.isSyncing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanAccent,
                        contentColor = ObsidianBg
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_sync_prices_button")
                ) {
                    if (state.activeSyncAction == SettingsSyncAction.PRICES ||
                        (state.syncStatus.isSyncing && state.activeSyncAction == SettingsSyncAction.NONE)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = ObsidianBg
                        )
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Odśwież ceny", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                HorizontalDivider(color = VaultBorder.copy(alpha = 0.55f))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Aktywne języki kart i katalogów (EN, JP, ZH)",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CardLanguage.entries.forEach { lang ->
                            SettingsOptionPill(
                                label = lang.shortBadge,
                                selected = state.selectedCatalogLanguages.contains(lang),
                                onClick = { viewModel.toggleCatalogLanguage(lang) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_catalog_lang_${lang.shortBadge.lowercase()}")
                            )
                        }
                    }

                    val selectedLangLabels = CardLanguage.entries
                        .filter { state.selectedCatalogLanguages.contains(it) }
                        .map { it.shortBadge }
                    val singleLang = CardLanguage.entries
                        .singleOrNull { state.selectedCatalogLanguages.contains(it) }
                    Text(
                        text = if (singleLang != null) {
                            "Aktywny tylko język ${singleLang.shortBadge} — pobieranie z API, skaner i widoki działają wyłącznie dla tego języka (bez przełączników języków)."
                        } else {
                            "Tylko zaznaczone języki są wczytywane z API TCGdex oraz dostępne w setach, wyszukiwarce, filtrach i skanerze."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )

                    val catalogButtonText = if (selectedLangLabels.size == CardLanguage.entries.size) {
                        "Załaduj katalogi (EN, JP, ZH)"
                    } else {
                        "Załaduj katalog (${selectedLangLabels.joinToString(", ")})"
                    }

                    OutlinedButton(
                        onClick = viewModel::syncCatalogNow,
                        enabled = !state.isBusy && !state.syncStatus.isSyncing,
                        border = BorderStroke(1.dp, VaultBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_sync_catalog_button")
                    ) {
                        if (state.activeSyncAction == SettingsSyncAction.CATALOG) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = CyanAccent
                            )
                        } else {
                            Icon(
                                VaultIcons.CloudDownload,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(catalogButtonText, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // 2. Display & Scanner Preferences
            SettingsSectionCard(title = "Preferencje portfela i skanera") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Domyślna waluta główna",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DisplayCurrency.entries.forEach { curr ->
                            SettingsOptionPill(
                                label = "${curr.code} (${curr.symbol})",
                                selected = state.preferredCurrency == curr,
                                onClick = { viewModel.setPreferredCurrency(curr) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Wycena Cardmarket do obliczeń i wyświetlania",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CardmarketPriceType.entries.forEach { priceType ->
                            SettingsOptionPill(
                                label = priceType.label,
                                selected = state.cardmarketPriceType == priceType,
                                onClick = { viewModel.setCardmarketPriceType(priceType) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_price_type_${priceType.name.lowercase()}")
                            )
                        }
                    }
                    Text(
                        text = "Wybrana stawka jest natychmiast stosowana do wartości kolekcji, zysku/straty i cen kart.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }

                HorizontalDivider(color = VaultBorder.copy(alpha = 0.55f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Domyślny tryb Auto-Add w skanerze",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = TextPrimary
                        )
                        Text(
                            text = "Natychmiastowe dodawanie +1 po stabilnym odczycie karty",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    Switch(
                        checked = state.scannerAutoAdd,
                        onCheckedChange = viewModel::setScannerAutoAdd,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianBg,
                            checkedTrackColor = ProfitEmerald,
                            uncheckedThumbColor = TextMuted,
                            uncheckedTrackColor = VaultSurfaceElevated,
                            uncheckedBorderColor = VaultBorder
                        )
                    )
                }
            }

            // 3. JSON Backup Export / Import
            SettingsSectionCard(title = "Lokalny backup kolekcji (JSON)") {
                Text(
                    text = "Eksportuj całą kolekcję (warianty, ceny zakupu, stany i historię portfela) do pliku JSON lub odtwórz kopię z pamięci urządzenia.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val date = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                            exportLauncher.launch("pokevault_backup_$date.json")
                        },
                        enabled = !state.isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VaultSurfaceElevated,
                            contentColor = CyanAccent
                        ),
                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("export_json_button")
                    ) {
                        Icon(VaultIcons.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_export_json))
                    }

                    OutlinedButton(
                        onClick = { showImportChoiceDialog = true },
                        enabled = !state.isBusy,
                        border = BorderStroke(1.dp, VaultBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("import_json_button")
                    ) {
                        Icon(VaultIcons.Download, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_import_json), color = TextPrimary)
                    }
                }
            }

            // 4. Local Collection Data Management
            SettingsSectionCard(title = "Zarządzanie kolekcją") {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = LossCoral.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, LossCoral.copy(alpha = 0.36f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !state.isBusy) { viewModel.clearCollection() }
                        .testTag("settings_clear_collection_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = null,
                            tint = LossCoral.copy(alpha = 0.90f),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Wyczyść lokalną kolekcję",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = LossCoral.copy(alpha = 0.92f)
                        )
                    }
                }
            }
        }
    }

    if (showImportChoiceDialog) {
        AlertDialog(
            onDismissRequest = { showImportChoiceDialog = false },
            containerColor = VaultSurface,
            title = {
                Text("Tryb importu JSON", color = TextPrimary)
            },
            text = {
                Text(
                    "Czy chcesz połączyć importowane karty z obecną kolekcją, czy zastąpić całą lokalną bazę?",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showImportChoiceDialog = false
                        pendingImportReplaceMode = true
                        importLauncher.launch(arrayOf("application/json", "text/plain"))
                    }
                ) {
                    Text("Zastąp kolekcję", color = LossCoral)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showImportChoiceDialog = false
                        pendingImportReplaceMode = false
                        importLauncher.launch(arrayOf("application/json", "text/plain"))
                    }
                ) {
                    Text("Połącz (Scal)", color = CyanAccent)
                }
            }
        )
    }
}

@Composable
private fun SettingsInfoRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = TabularNumberStyle.copy(
                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                fontWeight = FontWeight.SemiBold
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingsOptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) CyanAccent.copy(alpha = 0.16f) else ObsidianBg.copy(alpha = 0.55f),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) CyanAccent else VaultBorder
        ),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = CyanAccent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) CyanAccent else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = VaultSurface,
        border = BorderStroke(1.dp, VaultBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            content()
        }
    }
}

package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.local.SetEntity
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.displaySetCode
import com.example.domain.model.logoImageUrl
import com.example.ui.components.AmoledBlack
import com.example.ui.components.AmoledNeutralFallback
import com.example.ui.components.SetIconBadge
import com.example.ui.components.amoledTileGradient
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.LossCoral
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VaultBorder
import com.example.ui.theme.VaultBorderSubtle
import com.example.ui.theme.VaultIcons
import com.example.ui.theme.VaultSurface
import com.example.ui.theme.VaultSurfaceElevated
import com.example.ui.util.Formatters
import com.example.ui.util.SetImageColorExtractor
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SettingsHairlineBorder = Color.White.copy(alpha = 0.07f)
private val SettingsTonalBorder = Color.White.copy(alpha = 0.11f)
private val SettingsCardShape = RoundedCornerShape(18.dp)
private val SettingsInnerShape = RoundedCornerShape(10.dp)

private fun formatGroupedInt(value: Int): String {
    val symbols = DecimalFormatSymbols(Locale("pl", "PL")).apply {
        groupingSeparator = ' '
    }
    return DecimalFormat("#,###", symbols).format(value)
}

private fun formatRatePl(rate: Double): String {
    val symbols = DecimalFormatSymbols(Locale("pl", "PL")).apply {
        decimalSeparator = ','
    }
    return "${DecimalFormat("0.00", symbols).format(rate)} zł"
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var pendingImportReplaceMode by remember { mutableStateOf<Boolean?>(null) }
    var showImportChoiceDialog by remember { mutableStateOf(false) }
    var showClearCollectionDialog by remember { mutableStateOf(false) }
    var showDeleteDatabaseDialog by remember { mutableStateOf(false) }
    var moduleToDelete by remember { mutableStateOf<com.example.data.local.InstalledModuleMeta?>(null) }

    BackHandler {
        onBack()
    }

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

    val databaseZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importModuleZip(context, uri)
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
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(44.dp)
                    .background(VaultSurface, CircleShape)
                    .testTag("settings_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Wróć",
                    tint = TextPrimary
                )
            }

            Text(
                text = "Ustawienia",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
        }

        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            state.statusMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VaultSurfaceElevated,
                    border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            val showCatalogLanguages = state.availableCatalogLanguages.size > 1
            if (showCatalogLanguages) {
                // 1. Katalog
                SectionHeader(title = "Katalog", topPadding = 4.dp)
                SettingsCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Języki kart",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = TextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.availableCatalogLanguages.forEach { lang ->
                                SecondaryActionButton(
                                    text = lang.shortBadge,
                                    selected = state.selectedCatalogLanguages.contains(lang),
                                    onClick = { viewModel.toggleCatalogLanguage(lang) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_catalog_lang_${lang.shortBadge.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            // 2. Wycena
            SectionHeader(
                title = "Wycena",
                topPadding = if (showCatalogLanguages) 22.dp else 4.dp
            )
            SettingsCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Rodzaj ceny rynkowej",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CardmarketPriceType.entries.forEach { mode ->
                            SecondaryActionButton(
                                text = mode.label,
                                selected = state.priceMetricMode == mode,
                                onClick = { viewModel.setPriceMetricMode(mode) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_price_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    TonalActionButton(
                        text = "Aktualizuj ceny całej kolekcji",
                        icon = null,
                        isLoading = state.isBusy,
                        enabled = !state.isBusy,
                        onClick = viewModel::syncPricesNow,
                        modifier = Modifier.testTag("settings_sync_prices_button")
                    )
                    if (state.lastPriceSyncAtMillis > 0L) {
                        Text(
                            text = "Ostatnia synchronizacja: ${Formatters.formatTimestamp(state.lastPriceSyncAtMillis)}",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle).copy(
                                fontFamily = FontFamily.SansSerif
                            ),
                            color = TextMuted
                        )
                    }
                }
            }

            // 3. Dane i backup
            SectionHeader(title = "Dane i backup")
            SettingsCard {
                if (state.installedModules.isNotEmpty()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        state.installedModules.forEachIndexed { idx, mod ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = if (mod.eraLabel.equals(mod.moduleId, ignoreCase = true)) {
                                            mod.moduleId
                                        } else {
                                            "${mod.moduleId} · ${mod.eraLabel}"
                                        },
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = FontFamily.SansSerif
                                        ),
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sealedPart = if (mod.sealedCount > 0) {
                                        " · ${formatGroupedInt(mod.sealedCount)} sealed"
                                    } else {
                                        ""
                                    }
                                    Text(
                                        text = "${mod.setsCount} setów · ${formatGroupedInt(mod.cardsCount)} kart$sealedPart",
                                        style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle).copy(
                                            fontFamily = FontFamily.SansSerif
                                        ),
                                        color = TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(
                                    onClick = { moduleToDelete = mod },
                                    enabled = !state.isBusy,
                                    modifier = Modifier.testTag("settings_delete_module_${mod.moduleId.lowercase()}")
                                ) {
                                    Text(
                                        text = "Usuń",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = LossCoral
                                    )
                                }
                            }
                            if (idx < state.installedModules.lastIndex) {
                                SettingsDivider()
                            }
                        }
                    }
                    SettingsDivider()
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TonalActionButton(
                        text = "Importuj moduł",
                        icon = null,
                        isLoading = false,
                        enabled = !state.isBusy,
                        onClick = {
                            databaseZipLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                        },
                        modifier = Modifier.testTag("settings_update_database_button")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SecondaryActionButton(
                            text = "Eksport",
                            enabled = !state.isBusy,
                            onClick = {
                                val dateStamp = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                                exportLauncher.launch("pokevault_backup_$dateStamp.json")
                            },
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryActionButton(
                            text = "Import",
                            enabled = !state.isBusy,
                            onClick = { showImportChoiceDialog = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 5. Zarządzanie danymi
            SectionHeader(title = "Zarządzanie danymi")
            SettingsCard(
                containerColor = LossCoral.copy(alpha = 0.06f),
                borderColor = LossCoral.copy(alpha = 0.22f)
            ) {
                SettingsRow(
                    icon = null,
                    title = "Wyczyść lokalną kolekcję",
                    titleColor = LossCoral.copy(alpha = 0.95f),
                    onClick = { if (!state.isBusy) showClearCollectionDialog = true },
                    modifier = Modifier.testTag("settings_clear_collection_button")
                )

                HorizontalDivider(
                    color = LossCoral.copy(alpha = 0.14f),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                SettingsRow(
                    icon = null,
                    title = "Usuń bazę danych",
                    titleColor = LossCoral.copy(alpha = 0.95f),
                    onClick = { if (!state.isBusy) showDeleteDatabaseDialog = true },
                    modifier = Modifier.testTag("settings_delete_database_button")
                )
            }
        }

        Box(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)
        ) {
            Text(
                text = "v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                color = TextMuted,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .testTag("settings_app_version")
            )
        }
    }

    val pendingDeleteMod = moduleToDelete
    if (pendingDeleteMod != null) {
        AlertDialog(
            onDismissRequest = { moduleToDelete = null },
            containerColor = ObsidianBg,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Usunąć moduł ${pendingDeleteMod.moduleId}?") },
            text = {
                Text("Usunie sety, karty, produkty Sealed oraz zdjęcia z modułu ${pendingDeleteMod.eraLabel}. Karty zapisane w Twojej kolekcji zostaną zachowane.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        moduleToDelete = null
                        viewModel.deleteModule(context, pendingDeleteMod.moduleId)
                    },
                    border = BorderStroke(1.dp, LossCoral.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = com.example.ui.theme.LossCoralBg,
                        contentColor = LossCoral
                    )
                ) {
                    Text("Usuń")
                }
            },
            dismissButton = {
                TextButton(onClick = { moduleToDelete = null }) {
                    Text("Anuluj", color = TextSecondary)
                }
            }
        )
    }

    if (showClearCollectionDialog) {
        AlertDialog(
            onDismissRequest = { showClearCollectionDialog = false },
            containerColor = ObsidianBg,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Wyczyścić kolekcję?") },
            text = {
                Text("Usunie wszystkie zapisane karty, produkty Sealed oraz historię wykresu. Baza kart pozostanie na urządzeniu.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearCollectionDialog = false
                        viewModel.clearCollection()
                    },
                    border = BorderStroke(1.dp, LossCoral.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = com.example.ui.theme.LossCoralBg,
                        contentColor = LossCoral
                    )
                ) {
                    Text("Wyczyść")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCollectionDialog = false }) {
                    Text("Anuluj", color = TextSecondary)
                }
            }
        )
    }

    if (showDeleteDatabaseDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDatabaseDialog = false },
            containerColor = ObsidianBg,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Usunąć bazę danych?") },
            text = {
                Text("Usunie wszystkie sety, katalog kart, produkty Sealed oraz zdjęcia z urządzenia. Aplikacja zablokuje się do momentu załadowania nowej bazy.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDatabaseDialog = false
                        viewModel.deleteDatabase(context)
                    },
                    border = BorderStroke(1.dp, LossCoral.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = com.example.ui.theme.LossCoralBg,
                        contentColor = LossCoral
                    )
                ) {
                    Text("Usuń bazę")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDatabaseDialog = false }) {
                    Text("Anuluj", color = TextSecondary)
                }
            }
        )
    }

    if (showImportChoiceDialog) {
        AlertDialog(
            onDismissRequest = { showImportChoiceDialog = false },
            containerColor = ObsidianBg,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Import backupu") },
            text = { Text("Wybierz sposób zaimportowania kolekcji:") },
            confirmButton = {
                Button(
                    onClick = {
                        showImportChoiceDialog = false
                        pendingImportReplaceMode = false
                        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanAccent.copy(alpha = 0.14f),
                        contentColor = CyanAccent
                    )
                ) {
                    Text("Połącz")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { showImportChoiceDialog = false }) {
                        Text("Anuluj", color = TextMuted)
                    }
                    TextButton(
                        onClick = {
                            showImportChoiceDialog = false
                            pendingImportReplaceMode = true
                            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        }
                    ) {
                        Text("Zastąp", color = LossCoral)
                    }
                }
            }
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    topPadding: androidx.compose.ui.unit.Dp = 22.dp
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium.copy(
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.SansSerif
        ),
        color = TextSecondary,
        modifier = Modifier.padding(start = 4.dp, top = topPadding, bottom = 8.dp)
    )
}

@Composable
private fun SettingsCard(
    containerColor: Color = VaultSurface,
    borderColor: Color = SettingsHairlineBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = SettingsCardShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = SettingsHairlineBorder,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun SettingsRow(
    icon: ImageVector?,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleColor: Color = TextPrimary,
    subtitleColor: Color = TextMuted,
    iconTint: Color = TextSecondary,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val rowModifier = if (onClick != null) {
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    } else {
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.SansSerif
                ),
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.SansSerif),
                    color = subtitleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
private fun SettingsSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = ObsidianBg,
            checkedTrackColor = CyanAccent,
            uncheckedThumbColor = TextSecondary,
            uncheckedTrackColor = VaultSurfaceElevated,
            uncheckedBorderColor = SettingsHairlineBorder
        ),
        modifier = modifier
    )
}

@Composable
private fun TonalActionButton(
    text: String,
    icon: ImageVector?,
    isLoading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = SettingsInnerShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, SettingsTonalBorder),
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(SettingsInnerShape)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    color = TextPrimary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(17.dp)
                )
            } else {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.SansSerif
                    ),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }
    }
}

@Composable
private fun SecondaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false,
    showCheckWhenSelected: Boolean = false,
    enabled: Boolean = true
) {
    val bgColor = if (selected) TextPrimary else Color.Transparent
    val borderColor = when {
        selected -> TextPrimary
        else -> SettingsTonalBorder
    }
    val contentColor = if (selected) ObsidianBg else TextPrimary

    Surface(
        shape = SettingsInnerShape,
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .height(42.dp)
            .clip(SettingsInnerShape)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showCheckWhenSelected && selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    fontFamily = FontFamily.SansSerif
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}


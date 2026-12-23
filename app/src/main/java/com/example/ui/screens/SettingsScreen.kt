package com.example.ui.screens

import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import kotlin.coroutines.cancellation.CancellationException
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import com.example.ui.theme.ProfitEmerald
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
private val SettingsCardShape = RoundedCornerShape(16.dp)
private val SettingsInnerShape = RoundedCornerShape(10.dp)
private val SettingsButtonHeight = 44.dp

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
    onBack: () -> Unit,
    onOpenRemoteEras: () -> Unit = {},
    onBackProgressChanged: (Float) -> Unit = {}
) {
    val context = LocalContext.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var pendingImportReplaceMode by remember { mutableStateOf<Boolean?>(null) }
    var showImportChoiceDialog by remember { mutableStateOf(false) }
    var showClearCollectionDialog by remember { mutableStateOf(false) }
    var moduleToDelete by remember { mutableStateOf<List<com.example.data.local.InstalledModuleMeta>?>(null) }

    val predictiveBackProgress = remember { Animatable(0f) }
    LaunchedEffect(predictiveBackProgress.value) {
        onBackProgressChanged(predictiveBackProgress.value)
    }
    LaunchedEffect(Unit) {
        focusManager.clearFocus()
        keyboardController?.hide()
    }
    DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus()
            keyboardController?.hide()
            onBackProgressChanged(0f)
            viewModel.clearStatusMessage()
        }
    }
    PredictiveBackHandler { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                predictiveBackProgress.snapTo(backEvent.progress.coerceIn(0f, 1f))
            }
            predictiveBackProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 220,
                    easing = androidx.compose.animation.core.FastOutSlowInEasing
                )
            )
            viewModel.clearStatusMessage()
            onBackProgressChanged(0f)
            onBack()
        } catch (_: CancellationException) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                predictiveBackProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = 180,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing
                    )
                )
            }
        }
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
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importModuleZips(context, uris)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = predictiveBackProgress.value
                translationX = p * size.width
                shape = RoundedCornerShape((p * 24f).dp)
                clip = p > 0f
            }
            .background(ObsidianBg)
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Ustawienia",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
        }

        val scrollState = rememberScrollState()
        val density = androidx.compose.ui.platform.LocalDensity.current
        var viewportBottomY by remember { mutableFloatStateOf(0f) }
        var daneCardBottomY by remember { mutableFloatStateOf(0f) }
        val bottomMarginPx = with(density) { 16.dp.toPx() }
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .weight(1f)
                .onGloballyPositioned { coords ->
                    viewportBottomY = coords.positionInRoot().y + coords.size.height
                }
                .verticalScroll(scrollState)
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
            // 1. Katalog
            SectionHeader(title = "Katalog", topPadding = 4.dp)
            SettingsCard {
                if (showCatalogLanguages) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Języki kart",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = TextPrimary
                        )
                        Text(
                            text = "Wybierz języki kart widoczne w katalogu i wyszukiwarce.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    SettingsDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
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
                    SettingsDivider()
                }

                SettingsRow(
                    icon = null,
                    title = "Ukrywaj karty i produkty bez ceny",
                    titleFontWeight = FontWeight.Normal,
                    subtitle = "Ukrywa karty i produkty bez przypisanego identyfikatora Cardmarket.",
                    trailing = {
                        SettingsSwitch(
                            checked = state.hideUnmappedSealed,
                            onCheckedChange = viewModel::setHideUnmappedSealed,
                            modifier = Modifier.testTag("settings_hide_unmapped_sealed_switch")
                        )
                    },
                    onClick = { viewModel.setHideUnmappedSealed(!state.hideUnmappedSealed) },
                    modifier = Modifier.testTag("settings_hide_unmapped_sealed_row")
                )
            }

            // 2. Domyślne sortowanie
            var showCollectionSortMenu by remember { mutableStateOf(false) }
            var showCollectionSealedSortMenu by remember { mutableStateOf(false) }
            var showSetCardsSortMenu by remember { mutableStateOf(false) }
            var showSetSealedSortMenu by remember { mutableStateOf(false) }
            SectionHeader(
                title = "Domyślne sortowanie",
                topPadding = 22.dp
            )
            SettingsCard {
                Box(modifier = Modifier.fillMaxWidth()) {
                    SettingsRow(
                        icon = Icons.Filled.List,
                        title = "Karty w kolekcji",
                        subtitle = "Domyślna kolejność wyświetlania kart w Twojej kolekcji.",
                        onClick = { showCollectionSortMenu = true },
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = state.defaultCollectionSort.shortLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier.testTag("settings_default_collection_sort")
                    )
                    DropdownMenu(
                        expanded = showCollectionSortMenu,
                        onDismissRequest = { showCollectionSortMenu = false },
                        containerColor = VaultSurfaceElevated
                    ) {
                        CollectionCardsSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.label,
                                        color = if (state.defaultCollectionSort == option) TextPrimary else TextSecondary,
                                        fontWeight = if (state.defaultCollectionSort == option) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    showCollectionSortMenu = false
                                    viewModel.setDefaultCollectionSort(option)
                                },
                                trailingIcon = if (state.defaultCollectionSort == option) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = TextPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else null
                            )
                        }
                    }
                }

                SettingsDivider()

                Box(modifier = Modifier.fillMaxWidth()) {
                    SettingsRow(
                        icon = Icons.Filled.List,
                        title = "Karty w setach",
                        subtitle = "Domyślna kolejność wyświetlania kart wewnątrz wybranego setu.",
                        onClick = { showSetCardsSortMenu = true },
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = state.defaultSetCardsSort.shortLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier.testTag("settings_default_set_cards_sort")
                    )
                    DropdownMenu(
                        expanded = showSetCardsSortMenu,
                        onDismissRequest = { showSetCardsSortMenu = false },
                        containerColor = VaultSurfaceElevated
                    ) {
                        SetCardsSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.label,
                                        color = if (state.defaultSetCardsSort == option) TextPrimary else TextSecondary,
                                        fontWeight = if (state.defaultSetCardsSort == option) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    showSetCardsSortMenu = false
                                    viewModel.setDefaultSetCardsSort(option)
                                },
                                trailingIcon = if (state.defaultSetCardsSort == option) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = TextPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else null
                            )
                        }
                    }
                }

                SettingsDivider()

                Box(modifier = Modifier.fillMaxWidth()) {
                    SettingsRow(
                        icon = Icons.Filled.List,
                        title = "Produkty w kolekcji",
                        subtitle = "Domyślna kolejność wyświetlania produktów w Twojej kolekcji.",
                        onClick = { showCollectionSealedSortMenu = true },
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = state.defaultCollectionSealedSort.shortLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier.testTag("settings_default_collection_sealed_sort")
                    )
                    DropdownMenu(
                        expanded = showCollectionSealedSortMenu,
                        onDismissRequest = { showCollectionSealedSortMenu = false },
                        containerColor = VaultSurfaceElevated
                    ) {
                        CollectionSealedSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.label,
                                        color = if (state.defaultCollectionSealedSort == option) TextPrimary else TextSecondary,
                                        fontWeight = if (state.defaultCollectionSealedSort == option) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    showCollectionSealedSortMenu = false
                                    viewModel.setDefaultCollectionSealedSort(option)
                                },
                                trailingIcon = if (state.defaultCollectionSealedSort == option) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = TextPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else null
                            )
                        }
                    }
                }

                SettingsDivider()

                Box(modifier = Modifier.fillMaxWidth()) {
                    SettingsRow(
                        icon = Icons.Filled.List,
                        title = "Produkty w setach",
                        subtitle = "Domyślna kolejność wyświetlania produktów wewnątrz wybranego setu.",
                        onClick = { showSetSealedSortMenu = true },
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (state.defaultSetSealedSort == SetSealedSort.DEFAULT) {
                                        state.defaultSetSealedSort.label
                                    } else {
                                        state.defaultSetSealedSort.shortLabel
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier.testTag("settings_default_set_sealed_sort")
                    )
                    DropdownMenu(
                        expanded = showSetSealedSortMenu,
                        onDismissRequest = { showSetSealedSortMenu = false },
                        containerColor = VaultSurfaceElevated
                    ) {
                        SetSealedSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.label,
                                        color = if (state.defaultSetSealedSort == option) TextPrimary else TextSecondary,
                                        fontWeight = if (state.defaultSetSealedSort == option) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    showSetSealedSortMenu = false
                                    viewModel.setDefaultSetSealedSort(option)
                                },
                                trailingIcon = if (state.defaultSetSealedSort == option) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = TextPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else null
                            )
                        }
                    }
                }
            }

            // 3. Wycena
            SectionHeader(title = "Wycena")
            SettingsCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Rodzaj ceny rynkowej",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = TextPrimary
                        )
                        Text(
                            text = "Określa, która cena z Cardmarket jest używana do wyceny.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    IconButton(
                        onClick = viewModel::syncPricesNow,
                        enabled = !state.isBusy,
                        modifier = Modifier
                            .size(SettingsButtonHeight)
                            .background(Color.Transparent, CircleShape)
                            .border(1.dp, VaultBorder, CircleShape)
                            .testTag("settings_sync_prices_button")
                    ) {
                        if (state.isBusy) {
                            CircularProgressIndicator(
                                color = TextPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Aktualizuj ceny całej kolekcji",
                                tint = TextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                SettingsDivider()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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

            // 3. Dane (rozwijane menu obejmujące zainstalowane ery oraz Katalogi i import)
            SectionHeader(title = "Dane")
            SettingsCard(
                modifier = Modifier.onGloballyPositioned { coords ->
                    daneCardBottomY = coords.positionInRoot().y + coords.size.height
                }
            ) {
                val groupedModules = remember(state.installedModules) {
                    state.installedModules
                        .groupBy { it.eraLabel.trim().lowercase() }
                        .values
                        .toList()
                }
                var modulesExpanded by remember { mutableStateOf(false) }
                androidx.compose.runtime.LaunchedEffect(modulesExpanded) {
                    if (modulesExpanded) {
                        val startMs = android.os.SystemClock.uptimeMillis()
                        while (android.os.SystemClock.uptimeMillis() - startMs < 320L) {
                            androidx.compose.runtime.withFrameNanos { }
                            if (viewportBottomY > 0f && daneCardBottomY > 0f) {
                                val overflow = (daneCardBottomY + bottomMarginPx) - viewportBottomY
                                if (overflow > 0f) {
                                    val target = (scrollState.value + overflow).toInt()
                                        .coerceIn(0, scrollState.maxValue)
                                    scrollState.scrollTo(target)
                                }
                            }
                        }
                    }
                }
                SettingsRow(
                    icon = Icons.Filled.List,
                    title = "Zainstalowane ery",
                    subtitle = if (groupedModules.isEmpty()) {
                        "Rozwiń, aby zainstalować katalogi kart."
                    } else {
                        "Zainstalowane ery: ${groupedModules.size}"
                    },
                    onClick = { modulesExpanded = !modulesExpanded },
                    trailing = {
                        Icon(
                            imageVector = if (modulesExpanded) {
                                Icons.Filled.KeyboardArrowUp
                            } else {
                                Icons.Filled.KeyboardArrowDown
                            },
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    modifier = Modifier.testTag("settings_modules_toggle")
                )
                androidx.compose.animation.AnimatedVisibility(
                    visible = modulesExpanded,
                    enter = androidx.compose.animation.expandVertically(
                        expandFrom = Alignment.Top,
                        animationSpec = tween(
                            durationMillis = 280,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing
                        )
                    ) + androidx.compose.animation.fadeIn(animationSpec = tween(durationMillis = 220)),
                    exit = androidx.compose.animation.shrinkVertically(
                        shrinkTowards = Alignment.Top,
                        animationSpec = tween(
                            durationMillis = 220,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing
                        )
                    ) + androidx.compose.animation.fadeOut(animationSpec = tween(durationMillis = 160))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (groupedModules.isNotEmpty()) {
                            SettingsDivider()
                            groupedModules.forEachIndexed { idx, parts ->
                                val first = parts.first()
                                val totalSets = parts.sumOf { it.setsCount }
                                val totalCards = parts.sumOf { it.cardsCount }
                                val totalSealed = parts.sumOf { it.sealedCount }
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
                                            text = first.eraLabel,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontFamily = FontFamily.SansSerif
                                            ),
                                            color = TextPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sealedPart = if (totalSealed > 0) {
                                            " · ${formatGroupedInt(totalSealed)} produktów"
                                        } else {
                                            ""
                                        }
                                        Text(
                                            text = "$totalSets setów · ${formatGroupedInt(totalCards)} kart$sealedPart",
                                            style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle).copy(
                                                fontFamily = FontFamily.SansSerif
                                            ),
                                            color = TextMuted,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = { moduleToDelete = parts },
                                        enabled = !state.isBusy,
                                        modifier = Modifier.testTag("settings_delete_module_${first.moduleId.lowercase()}")
                                    ) {
                                        Text(
                                            text = "Usuń",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = LossCoral
                                        )
                                    }
                                }
                                if (idx < groupedModules.lastIndex) {
                                    SettingsDivider()
                                }
                            }
                        }

                        SettingsDivider()

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Katalogi i import",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = TextPrimary
                            )
                            Text(
                                text = "Dodaje jedną lub wiele er kart i produktów z katalogu online lub plików .zip.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                        SettingsDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onOpenRemoteEras,
                                enabled = !state.isBusy,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color.Black,
                                    disabledContainerColor = Color.White,
                                    disabledContentColor = Color.Black
                                ),
                                shape = SettingsInnerShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(SettingsButtonHeight)
                                    .testTag("settings_open_remote_eras_button")
                            ) {
                                Text(
                                    text = "Instaluj katalogi kart",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1
                                )
                            }
                            IconButton(
                                onClick = {
                                    databaseZipLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                                },
                                enabled = !state.isBusy,
                                modifier = Modifier
                                    .size(SettingsButtonHeight)
                                    .background(Color.Transparent, SettingsInnerShape)
                                    .border(1.dp, VaultBorder, SettingsInnerShape)
                                    .testTag("settings_update_database_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Importuj moduły z pliku",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 4. Backup (rozwijane menu)
            var backupExpanded by remember { mutableStateOf(false) }
            var backupCardBottomY by remember { mutableFloatStateOf(0f) }
            androidx.compose.runtime.LaunchedEffect(backupExpanded) {
                if (backupExpanded) {
                    val startMs = android.os.SystemClock.uptimeMillis()
                    while (android.os.SystemClock.uptimeMillis() - startMs < 320L) {
                        androidx.compose.runtime.withFrameNanos { }
                        if (viewportBottomY > 0f && backupCardBottomY > 0f) {
                            val overflow = (backupCardBottomY + bottomMarginPx) - viewportBottomY
                            if (overflow > 0f) {
                                val target = (scrollState.value + overflow).toInt()
                                    .coerceIn(0, scrollState.maxValue)
                                scrollState.scrollTo(target)
                            }
                        }
                    }
                }
            }
            SectionHeader(title = "Backup")
            SettingsCard(
                modifier = Modifier.onGloballyPositioned { coords ->
                    backupCardBottomY = coords.positionInRoot().y + coords.size.height
                }
            ) {
                SettingsRow(
                    icon = Icons.Filled.List,
                    title = "Kopia zapasowa",
                    subtitle = "Eksportuj kolekcję do pliku JSON lub przywróć ją z kopii zapasowej.",
                    onClick = { backupExpanded = !backupExpanded },
                    trailing = {
                        Icon(
                            imageVector = if (backupExpanded) {
                                Icons.Filled.KeyboardArrowUp
                            } else {
                                Icons.Filled.KeyboardArrowDown
                            },
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    modifier = Modifier.testTag("settings_backup_toggle")
                )
                androidx.compose.animation.AnimatedVisibility(
                    visible = backupExpanded,
                    enter = androidx.compose.animation.expandVertically(
                        expandFrom = Alignment.Top,
                        animationSpec = tween(
                            durationMillis = 280,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing
                        )
                    ) + androidx.compose.animation.fadeIn(animationSpec = tween(durationMillis = 220)),
                    exit = androidx.compose.animation.shrinkVertically(
                        shrinkTowards = Alignment.Top,
                        animationSpec = tween(
                            durationMillis = 220,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing
                        )
                    ) + androidx.compose.animation.fadeOut(animationSpec = tween(durationMillis = 160))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SecondaryActionButton(
                                text = "Eksport",
                                icon = Icons.Filled.KeyboardArrowUp,
                                enabled = !state.isBusy,
                                onClick = {
                                    val dateStamp = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                                    exportLauncher.launch("pokevault_backup_$dateStamp.json")
                                },
                                modifier = Modifier.weight(1f)
                            )
                            SecondaryActionButton(
                                text = "Import",
                                icon = Icons.Filled.KeyboardArrowDown,
                                enabled = !state.isBusy,
                                onClick = { showImportChoiceDialog = true },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 5. Custom sety (rozwijane menu)
            var customSetsExpanded by remember { mutableStateOf(false) }
            var newCustomSetInput by remember { mutableStateOf("") }
            var newCustomSetLang by remember { mutableStateOf("en") }
            val customLangOptions = listOf("EN" to "en", "JP" to "ja", "ZH" to "zh")

            androidx.compose.runtime.LaunchedEffect(customSetsExpanded) {
                if (customSetsExpanded) {
                    val startMs = android.os.SystemClock.uptimeMillis()
                    while (android.os.SystemClock.uptimeMillis() - startMs < 320L) {
                        androidx.compose.runtime.withFrameNanos { }
                        val target = scrollState.maxValue
                        if (scrollState.value < target) {
                            scrollState.scrollTo(target)
                        }
                    }
                } else {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                }
            }
            androidx.compose.runtime.LaunchedEffect(state.customSets.size) {
                if (customSetsExpanded) {
                    androidx.compose.runtime.withFrameNanos { }
                    scrollState.animateScrollTo(scrollState.maxValue)
                }
            }
            SectionHeader(title = "Custom sety")
            SettingsCard {
                SettingsRow(
                    icon = Icons.Filled.List,
                    title = "Twoje custom sety",
                    subtitle = if (state.customSets.isEmpty()) {
                        "Rozwiń, aby dodać sety do własnych kart."
                    } else {
                        "Zapisane sety: ${state.customSets.size}"
                    },
                    onClick = { customSetsExpanded = !customSetsExpanded },
                    trailing = {
                        Icon(
                            imageVector = if (customSetsExpanded) {
                                Icons.Filled.KeyboardArrowUp
                            } else {
                                Icons.Filled.KeyboardArrowDown
                            },
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    modifier = Modifier.testTag("settings_custom_sets_toggle")
                )

                androidx.compose.animation.AnimatedVisibility(
                    visible = customSetsExpanded,
                    enter = androidx.compose.animation.expandVertically(
                        expandFrom = Alignment.Top,
                        animationSpec = tween(
                            durationMillis = 280,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing
                        )
                    ) + androidx.compose.animation.fadeIn(animationSpec = tween(durationMillis = 220)),
                    exit = androidx.compose.animation.shrinkVertically(
                        shrinkTowards = Alignment.Top,
                        animationSpec = tween(
                            durationMillis = 220,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing
                        )
                    ) + androidx.compose.animation.fadeOut(animationSpec = tween(durationMillis = 160))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HorizontalDivider(color = SettingsHairlineBorder)

                        // Sleek input + "+" icon button row (matching SettingsButtonHeight)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = SettingsInnerShape,
                                color = ObsidianBg.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, SettingsTonalBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(SettingsButtonHeight)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (newCustomSetInput.isEmpty()) {
                                        Text(
                                            text = "Nazwa setu",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    androidx.compose.foundation.text.BasicTextField(
                                        value = newCustomSetInput,
                                        onValueChange = { newCustomSetInput = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                                        cursorBrush = androidx.compose.ui.graphics.SolidColor(TextPrimary),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("settings_custom_set_input")
                                    )
                                }
                            }

                            val canAddSet = newCustomSetInput.trim().isNotEmpty()
                            IconButton(
                                onClick = {
                                    val name = newCustomSetInput.trim()
                                    if (name.isNotEmpty()) {
                                        viewModel.addCustomSet(name, newCustomSetLang)
                                        newCustomSetInput = ""
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                    }
                                },
                                enabled = canAddSet,
                                modifier = Modifier
                                    .size(SettingsButtonHeight)
                                    .background(
                                        if (canAddSet) Color.White else Color.White.copy(alpha = 0.35f),
                                        SettingsInnerShape
                                    )
                                    .testTag("settings_add_custom_set_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Dodaj custom set",
                                    tint = Color.Black,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Language selector for the new custom set
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            customLangOptions.forEach { (label, code) ->
                                SecondaryActionButton(
                                    text = label,
                                    selected = newCustomSetLang == code,
                                    onClick = { newCustomSetLang = code },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_custom_set_lang_$code")
                                )
                            }
                        }

                        if (state.customSets.isNotEmpty()) {
                            var editingSet by remember { mutableStateOf<com.example.data.local.CustomSetEntry?>(null) }
                            var editSetName by remember { mutableStateOf("") }
                            var editSetLang by remember { mutableStateOf("en") }

                            editingSet?.let { target ->
                                AlertDialog(
                                    onDismissRequest = { editingSet = null },
                                    containerColor = VaultSurface,
                                    title = {
                                        Text(
                                            text = "Edytuj custom set",
                                            color = TextPrimary
                                        )
                                    },
                                    text = {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = editSetName,
                                                onValueChange = { editSetName = it },
                                                label = { Text("Nazwa setu") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                customLangOptions.forEach { (label, code) ->
                                                    SecondaryActionButton(
                                                        text = label,
                                                        selected = editSetLang == code,
                                                        onClick = { editSetLang = code },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    confirmButton = {
                                        TextButton(
                                            enabled = editSetName.trim().isNotEmpty(),
                                            onClick = {
                                                viewModel.updateCustomSet(
                                                    oldName = target.name,
                                                    newName = editSetName.trim(),
                                                    newLanguage = editSetLang
                                                )
                                                editingSet = null
                                            }
                                        ) {
                                            Text("Zapisz", color = ProfitEmerald)
                                        }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { editingSet = null }) {
                                            Text("Anuluj", color = TextSecondary)
                                        }
                                    }
                                )
                            }

                            HorizontalDivider(color = SettingsHairlineBorder)
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(0.dp)
                            ) {
                                state.customSets.forEachIndexed { idx, entry ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 38.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = entry.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = TextPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color.Transparent,
                                            border = BorderStroke(1.dp, SettingsTonalBorder)
                                        ) {
                                            Text(
                                                text = entry.badge,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = TextSecondary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                editSetName = entry.name
                                                editSetLang = entry.language.lowercase().let {
                                                    when {
                                                        it.startsWith("j") -> "ja"
                                                        it.startsWith("z") -> "zh"
                                                        else -> "en"
                                                    }
                                                }
                                                editingSet = entry
                                            },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                            modifier = Modifier.testTag("settings_edit_custom_set_$idx")
                                        ) {
                                            Text(
                                                text = "Edytuj",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = TextPrimary
                                            )
                                        }
                                        TextButton(
                                            onClick = { viewModel.removeCustomSet(entry.name) },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                            modifier = Modifier.testTag("settings_delete_custom_set_$idx")
                                        ) {
                                            Text(
                                                text = "Usuń",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = LossCoral
                                            )
                                        }
                                    }
                                    if (idx < state.customSets.lastIndex) {
                                        HorizontalDivider(color = SettingsHairlineBorder)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 6. Zarządzanie danymi (na samym dole)
            SectionHeader(title = "Zarządzanie danymi")
            SettingsCard(
                containerColor = LossCoral.copy(alpha = 0.06f),
                borderColor = LossCoral.copy(alpha = 0.22f)
            ) {
                SettingsRow(
                    icon = com.example.ui.theme.VaultIcons.DeleteOutlined,
                    iconTint = LossCoral.copy(alpha = 0.95f),
                    title = "Wyczyść lokalną kolekcję",
                    subtitle = "Usuwa wszystkie dodane karty i produkty z Twojej kolekcji.",
                    titleColor = LossCoral.copy(alpha = 0.95f),
                    onClick = { if (!state.isBusy) showClearCollectionDialog = true },
                    modifier = Modifier.testTag("settings_clear_collection_button")
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "PokéVault ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                color = TextMuted,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
                    .testTag("settings_app_version")
            )
        }
    }

    val pendingDeleteMods = moduleToDelete
    if (!pendingDeleteMods.isNullOrEmpty()) {
        val label = pendingDeleteMods.first().eraLabel
        AlertDialog(
            onDismissRequest = { moduleToDelete = null },
            containerColor = VaultSurface,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Usunąć $label?") },
            text = {
                Text("Usunie sety, karty, produkty oraz zdjęcia z modułu $label. Karty zapisane w Twojej kolekcji zostaną zachowane.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        moduleToDelete = null
                        pendingDeleteMods.forEach { part ->
                            viewModel.deleteModule(context, part.moduleId)
                        }
                    },
                    border = BorderStroke(1.dp, LossCoral.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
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
            containerColor = VaultSurface,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Wyczyścić kolekcję?") },
            text = {
                Text("Usunie wszystkie zapisane karty, produkty oraz historię wykresu. Baza kart pozostanie na urządzeniu.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearCollectionDialog = false
                        viewModel.clearCollection()
                    },
                    border = BorderStroke(1.dp, LossCoral.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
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

    if (showImportChoiceDialog) {
        AlertDialog(
            onDismissRequest = { showImportChoiceDialog = false },
            containerColor = VaultSurface,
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
                        containerColor = Color.Transparent,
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
                    Button(
                        onClick = {
                            showImportChoiceDialog = false
                            pendingImportReplaceMode = true
                            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        border = BorderStroke(1.dp, LossCoral.copy(alpha = 0.55f)),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            contentColor = LossCoral
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("Zastąp")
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
    modifier: Modifier = Modifier,
    containerColor: Color = VaultSurface,
    borderColor: Color = VaultBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = SettingsCardShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.fillMaxWidth()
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
    titleFontWeight: FontWeight = FontWeight.Medium,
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
                    fontWeight = titleFontWeight,
                    fontFamily = FontFamily.SansSerif
                ),
                color = titleColor,
                maxLines = 2,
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
            .height(SettingsButtonHeight)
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
                    maxLines = 2,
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
            .height(SettingsButtonHeight)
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
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}


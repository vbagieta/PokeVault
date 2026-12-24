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
import androidx.compose.material.icons.automirrored.filled.List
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.layout.onSizeChanged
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
import com.example.ui.components.FloatingLiquidHeader
import com.example.ui.components.HeaderScrollFade
import com.example.ui.components.LiquidDropdownMenu
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.LiquidGlassTintedButton
import com.example.ui.components.LiquidGlassWhiteButton
import com.example.ui.components.LiquidGlassWhiteIconButton
import com.example.ui.components.LiquidSegmentedControl
import com.example.ui.components.LiquidToggle
import com.example.ui.components.PolishPlurals
import com.example.ui.components.SetIconBadge
import com.example.ui.components.SoftPillChip
import com.example.ui.components.VaultDialogCancelButton
import com.example.ui.components.VaultDialogDestructiveButton
import com.example.ui.components.VaultDialogPrimaryButton
import com.example.ui.components.VaultDialogShape
import com.example.ui.components.VaultMenuBorder
import com.example.ui.components.VaultMenuDivider
import com.example.ui.components.VaultMenuShape
import com.example.ui.components.VaultSpringVisibility
import com.example.ui.components.VaultSurfaceStroke
import com.example.ui.components.amoledTileGradient
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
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
import com.example.ui.theme.VaultSeparator
import com.example.ui.theme.VaultSurface
import com.example.ui.theme.VaultSurfaceElevated
import com.example.ui.theme.VaultSurfaceHighest
import com.example.ui.util.Formatters
import com.example.ui.util.SetImageColorExtractor
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SettingsHairlineBorder = Color.White.copy(alpha = 0.08f)
private val SettingsTonalBorder = Color.White.copy(alpha = 0.10f)
private val SettingsCardShape = RoundedCornerShape(20.dp)
private val SettingsInnerShape = RoundedCornerShape(12.dp)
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

    val settingsBackdrop = rememberLayerBackdrop()
    val density = androidx.compose.ui.platform.LocalDensity.current
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerHeightDp = with(density) { headerHeightPx.toDp() }.coerceAtLeast(78.dp)

    Box(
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
            )
    ) {
        val scrollState = rememberScrollState()
        var viewportBottomY by remember { mutableFloatStateOf(0f) }
        var daneCardBottomY by remember { mutableFloatStateOf(0f) }
        val bottomMarginPx = with(density) { 16.dp.toPx() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(settingsBackdrop),
            contentAlignment = Alignment.TopCenter
        ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    viewportBottomY = coords.positionInRoot().y + coords.size.height
                }
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp)
                .padding(top = 0.dp, bottom = 24.dp)
        ) {
            FloatingLiquidHeader(
                backdrop = null,
                horizontalPadding = 0.dp,
                showStatusBarScrim = false
            ) {
                Text(
                    text = "Ustawienia",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        val isError = msg.contains("Błąd", ignoreCase = true) || msg.contains("Nie udało", ignoreCase = true)
        android.widget.Toast.makeText(
            context,
            msg,
            if (isError) android.widget.Toast.LENGTH_LONG else android.widget.Toast.LENGTH_SHORT
        ).show()
        if (!msg.startsWith("Importowanie modułu")) {
            viewModel.clearStatusMessage()
        }
    }

            val showCatalogLanguages = state.availableCatalogLanguages.size > 1
            // 1. Katalog
            SectionHeader(title = "Katalog", topPadding = 10.dp)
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
                            SoftPillChip(
                                label = lang.shortBadge,
                                selected = state.selectedCatalogLanguages.contains(lang),
                                onClick = { viewModel.toggleCatalogLanguage(lang) },
                                height = 38.dp,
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
                SettingsRow(
                    icon = Icons.AutoMirrored.Filled.List,
                    title = "Karty w kolekcji",
                    subtitle = "Domyślna kolejność wyświetlania kart w Twojej kolekcji.",
                    onClick = { showCollectionSortMenu = true },
                    trailing = {
                        Box {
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
                            LiquidDropdownMenu(
                                expanded = showCollectionSortMenu,
                                onDismissRequest = { showCollectionSortMenu = false }
                            ) {
                                CollectionCardsSort.entries.forEachIndexed { idx, option ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = option.label,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = if (state.defaultCollectionSort == option) FontWeight.SemiBold else FontWeight.Normal
                                                ),
                                                color = if (state.defaultCollectionSort == option) TextPrimary else TextSecondary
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
                                    if (idx < CollectionCardsSort.entries.lastIndex) VaultMenuDivider()
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("settings_default_collection_sort")
                )

                SettingsDivider(startPadding = 48.dp)

                SettingsRow(
                    icon = Icons.AutoMirrored.Filled.List,
                    title = "Karty w setach",
                    subtitle = "Domyślna kolejność wyświetlania kart wewnątrz wybranego setu.",
                    onClick = { showSetCardsSortMenu = true },
                    trailing = {
                        Box {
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
                            LiquidDropdownMenu(
                                expanded = showSetCardsSortMenu,
                                onDismissRequest = { showSetCardsSortMenu = false }
                            ) {
                                SetCardsSort.entries.forEachIndexed { idx, option ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = option.label,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = if (state.defaultSetCardsSort == option) FontWeight.SemiBold else FontWeight.Normal
                                                ),
                                                color = if (state.defaultSetCardsSort == option) TextPrimary else TextSecondary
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
                                    if (idx < SetCardsSort.entries.lastIndex) VaultMenuDivider()
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("settings_default_set_cards_sort")
                )

                SettingsDivider(startPadding = 48.dp)

                SettingsRow(
                    icon = Icons.AutoMirrored.Filled.List,
                    title = "Produkty w kolekcji",
                    subtitle = "Domyślna kolejność wyświetlania produktów w Twojej kolekcji.",
                    onClick = { showCollectionSealedSortMenu = true },
                    trailing = {
                        Box {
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
                            LiquidDropdownMenu(
                                expanded = showCollectionSealedSortMenu,
                                onDismissRequest = { showCollectionSealedSortMenu = false }
                            ) {
                                CollectionSealedSort.entries.forEachIndexed { idx, option ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = option.label,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = if (state.defaultCollectionSealedSort == option) FontWeight.SemiBold else FontWeight.Normal
                                                ),
                                                color = if (state.defaultCollectionSealedSort == option) TextPrimary else TextSecondary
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
                                    if (idx < CollectionSealedSort.entries.lastIndex) VaultMenuDivider()
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("settings_default_collection_sealed_sort")
                )

                SettingsDivider(startPadding = 48.dp)

                SettingsRow(
                    icon = Icons.AutoMirrored.Filled.List,
                    title = "Produkty w setach",
                    subtitle = "Domyślna kolejność wyświetlania produktów wewnątrz wybranego setu.",
                    onClick = { showSetSealedSortMenu = true },
                    trailing = {
                        Box {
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
                            LiquidDropdownMenu(
                                expanded = showSetSealedSortMenu,
                                onDismissRequest = { showSetSealedSortMenu = false }
                            ) {
                                SetSealedSort.entries.forEachIndexed { idx, option ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = option.label,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = if (state.defaultSetSealedSort == option) FontWeight.SemiBold else FontWeight.Normal
                                                ),
                                                color = if (state.defaultSetSealedSort == option) TextPrimary else TextSecondary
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
                                    if (idx < SetSealedSort.entries.lastIndex) VaultMenuDivider()
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("settings_default_set_sealed_sort")
                )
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
                    LiquidGlassIconButton(
                        icon = Icons.Filled.Refresh,
                        contentDescription = "Aktualizuj ceny całej kolekcji",
                        onClick = viewModel::syncPricesNow,
                        enabled = !state.isBusy,
                        isLoading = state.isBusy,
                        size = SettingsButtonHeight,
                        iconSize = 20.dp,
                        backdropFallbackColor = VaultSurface,
                        modifier = Modifier.testTag("settings_sync_prices_button")
                    )
                }

                SettingsDivider()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidSegmentedControl(
                        options = CardmarketPriceType.entries.map { it.label },
                        selectedIndex = CardmarketPriceType.entries.indexOf(state.priceMetricMode).coerceAtLeast(0),
                        onSelect = { idx -> viewModel.setPriceMetricMode(CardmarketPriceType.entries[idx]) },
                        optionTestTags = CardmarketPriceType.entries.map { "settings_price_mode_${it.name.lowercase()}" },
                        height = 38.dp
                    )

                    if (state.lastPriceSyncAtMillis > 0L) {
                        Text(
                            text = "Ostatnia synchronizacja: ${Formatters.formatTimestamp(state.lastPriceSyncAtMillis)}",
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle).copy(
                                fontFamily = com.example.ui.theme.InterFamily
                            ),
                            color = TextSecondary
                        )
                    }
                }
            }

            // 3. Dane (dropdown tylko dla zainstalowanych er; Katalogi i import zawsze widoczne)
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
                if (groupedModules.isNotEmpty()) {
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
                        icon = VaultIcons.Download,
                        title = "Zainstalowane ery",
                        subtitle = "Zainstalowane ery: ${groupedModules.size}",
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
                            animationSpec = VaultSpringVisibility
                        ) + androidx.compose.animation.fadeIn(animationSpec = tween(durationMillis = 160)),
                        exit = androidx.compose.animation.shrinkVertically(
                            shrinkTowards = Alignment.Top,
                            animationSpec = VaultSpringVisibility
                        ) + androidx.compose.animation.fadeOut(animationSpec = tween(durationMillis = 120))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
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
                                                fontFamily = com.example.ui.theme.InterFamily
                                            ),
                                            color = TextPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sealedPart = if (totalSealed > 0) {
                                            " · ${PolishPlurals.products(totalSealed)}"
                                        } else {
                                            ""
                                        }
                                        Text(
                                            text = "${PolishPlurals.sets(totalSets)} · ${PolishPlurals.cards(totalCards)}$sealedPart",
                                            style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle).copy(
                                                fontFamily = com.example.ui.theme.InterFamily
                                            ),
                                            color = TextSecondary,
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
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = LossCoral
                )
            }
                                }
                                if (idx < groupedModules.lastIndex) {
                                    SettingsDivider()
                                }
                            }
                        }
                    }
                    SettingsDivider()
                }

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
                    LiquidGlassWhiteButton(
                        onClick = onOpenRemoteEras,
                        enabled = !state.isBusy,
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(SettingsButtonHeight)
                            .testTag("settings_open_remote_eras_button")
                    ) {
                        Text(
                            text = "Instaluj katalogi kart",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.Black.copy(alpha = if (!state.isBusy) 0.92f else 0.45f),
                            maxLines = 1
                        )
                    }
                    LiquidGlassWhiteIconButton(
                        icon = Icons.Filled.Add,
                        contentDescription = "Importuj moduły z pliku",
                        onClick = {
                            databaseZipLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                        },
                        enabled = !state.isBusy,
                        size = SettingsButtonHeight,
                        iconSize = 22.dp,
                        modifier = Modifier.testTag("settings_update_database_button")
                    )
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
                    icon = VaultIcons.CloudBackup,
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
                        animationSpec = VaultSpringVisibility
                    ) + androidx.compose.animation.fadeIn(animationSpec = tween(durationMillis = 160)),
                    exit = androidx.compose.animation.shrinkVertically(
                        shrinkTowards = Alignment.Top,
                        animationSpec = VaultSpringVisibility
                    ) + androidx.compose.animation.fadeOut(animationSpec = tween(durationMillis = 120))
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

            // 6. Zarządzanie danymi (na samym dole)
            SectionHeader(title = "Zarządzanie danymi")
            SettingsCard(
                containerColor = LossCoral.copy(alpha = 0.08f),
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
    }

    val pendingDeleteMods = moduleToDelete
    if (!pendingDeleteMods.isNullOrEmpty()) {
        val label = pendingDeleteMods.first().eraLabel
        AlertDialog(
            onDismissRequest = { moduleToDelete = null },
            shape = VaultDialogShape,
            containerColor = VaultSurfaceElevated,
            tonalElevation = 0.dp,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Usunąć $label?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Usunie sety, karty, produkty oraz zdjęcia z modułu $label. Karty zapisane w Twojej kolekcji zostaną zachowane.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                VaultDialogDestructiveButton(
                    text = "Usuń",
                    onClick = {
                        moduleToDelete = null
                        pendingDeleteMods.forEach { part ->
                            viewModel.deleteModule(context, part.moduleId)
                        }
                    }
                )
            },
            dismissButton = {
                VaultDialogCancelButton(onClick = { moduleToDelete = null })
            }
        )
    }

    if (showClearCollectionDialog) {
        AlertDialog(
            onDismissRequest = { showClearCollectionDialog = false },
            shape = VaultDialogShape,
            containerColor = VaultSurfaceElevated,
            tonalElevation = 0.dp,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Wyczyścić kolekcję?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Usunie wszystkie zapisane karty, produkty oraz historię wykresu. Baza kart pozostanie na urządzeniu.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                VaultDialogDestructiveButton(
                    text = "Wyczyść",
                    onClick = {
                        showClearCollectionDialog = false
                        viewModel.clearCollection()
                    }
                )
            },
            dismissButton = {
                VaultDialogCancelButton(onClick = { showClearCollectionDialog = false })
            }
        )
    }

    if (showImportChoiceDialog) {
        AlertDialog(
            onDismissRequest = { showImportChoiceDialog = false },
            shape = VaultDialogShape,
            containerColor = VaultSurfaceElevated,
            tonalElevation = 0.dp,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Import backupu", style = MaterialTheme.typography.titleLarge) },
            text = { Text("Wybierz sposób zaimportowania kolekcji:", style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                VaultDialogPrimaryButton(
                    text = "Połącz",
                    onClick = {
                        showImportChoiceDialog = false
                        pendingImportReplaceMode = false
                        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                )
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VaultDialogCancelButton(onClick = { showImportChoiceDialog = false })
                    VaultDialogDestructiveButton(
                        text = "Zastąp",
                        onClick = {
                            showImportChoiceDialog = false
                            pendingImportReplaceMode = true
                            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        }
                    )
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
            fontFamily = com.example.ui.theme.InterFamily
        ),
        color = TextSecondary,
        modifier = Modifier.padding(start = 4.dp, top = topPadding, bottom = 8.dp)
    )
}

@Composable
private fun SettingsCard(
    modifier: Modifier = Modifier,
    containerColor: Color = VaultSurface,
    borderColor: Color = VaultBorderSubtle,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = SettingsCardShape,
        color = containerColor,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}

@Composable
private fun SettingsDivider(
    startPadding: androidx.compose.ui.unit.Dp = 16.dp
) {
    HorizontalDivider(
        color = VaultSeparator,
        thickness = 0.5.dp,
        modifier = Modifier.padding(start = startPadding, end = 16.dp)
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
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    } else {
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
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
                    fontFamily = com.example.ui.theme.InterFamily
                ),
                color = titleColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = com.example.ui.theme.InterFamily),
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
    // Provide clean VaultSurface canvas backdrop so Liquid Glass refraction/highlight renders smoothly
    // with zero recursive self-capture risk
    val switchBackdrop = rememberCanvasBackdrop {
        drawRect(VaultSurface)
    }
    LiquidToggle(
        checked = checked,
        onCheckedChange = onCheckedChange,
        backdrop = switchBackdrop,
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
    LiquidGlassTintedButton(
        onClick = onClick,
        enabled = enabled && !isLoading,
        shape = CircleShape,
        horizontalPadding = 14.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(SettingsButtonHeight)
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
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Medium,
                    fontFamily = com.example.ui.theme.InterFamily
                ),
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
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
    val contentColor = if (selected) ObsidianBg else TextPrimary
    if (selected) {
        com.example.ui.components.LiquidGlassWhiteButton(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            modifier = modifier.height(SettingsButtonHeight)
        ) {
            if (showCheckWhenSelected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp)
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = com.example.ui.theme.InterFamily
                ),
                color = contentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    } else {
        LiquidGlassTintedButton(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            horizontalPadding = 12.dp,
            modifier = modifier.height(SettingsButtonHeight)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Medium,
                    fontFamily = com.example.ui.theme.InterFamily
                ),
                color = contentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}


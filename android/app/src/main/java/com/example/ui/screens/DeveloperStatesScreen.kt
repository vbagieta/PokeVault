package com.example.ui.screens

import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.PersistedStateEntry
import com.example.data.local.PersistedStateStore
import com.example.data.local.PersistedStateType
import com.example.data.local.PortfolioSnapshotEntity
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.ChartRange
import com.example.ui.components.LiquidSegmentedControl
import com.example.ui.components.LiquidToggle
import com.example.ui.components.VaultDialogCancelButton
import com.example.ui.components.VaultDialogDestructiveButton
import com.example.ui.components.VaultDialogPrimaryButton
import com.example.ui.components.VaultDialogShape
import com.example.ui.components.VaultSurfaceStroke
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.LossCoral
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VaultSurfaceElevated
import com.example.ui.theme.VaultSurfaceHighest
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

private val DevStatesCardShape = RoundedCornerShape(20.dp)
private val DevStatesSeparator = Color.White.copy(alpha = 0.08f)

// Active DataStore keys hidden from Developer Settings UI (still actively used by app logic — NOT deleted from storage)
private val hiddenDeveloperKeys = setOf(
    "enabled_card_languages",
    "database_imported_at_millis",
    "last_price_sync_at_millis",
    "last_price_guide_tag",
    "last_price_guide_updated_at_millis",
    "last_snapshot_date_key",
    "hidden_set_ids",
    "custom_rarity_order",
    "default_collection_sort",
    "default_collection_sealed_sort",
    "default_set_cards_sort",
    "default_set_sealed_sort",
    "custom_sets",
    "price_metric_mode",
    "price_source_mode",
    "installed_modules",
    "database_imported",
    "daily_price_snapshots_enabled",
    "developer_mode_enabled",
    // Rendered as dedicated switch controls below
    "default_grid_columns",
    "card_trend_range",
    "force_empty_collection_preview",
    // Moved to main Settings or always-on when notification permission is granted
    "gyro_card_tilt_enabled",
    "price_update_notification_enabled",
    // Aggregated into the single read-only "Statystyki" tile below
    "database_sets_count",
    "database_cards_count",
    "database_sealed_count",
    "eur_pln_rate",
    "usd_pln_rate"
)

@Composable
fun DeveloperStatesScreen(
    states: List<PersistedStateEntry>,
    portfolioSnapshots: List<PortfolioSnapshotEntity> = emptyList(),
    priceMetricMode: CardmarketPriceType = CardmarketPriceType.AVG,
    defaultGridColumns: Int = 2,
    cardTrendRange: ChartRange = ChartRange.D7,
    forceEmptyCollectionPreview: String = "none",
    onSelectDefaultGridColumns: (Int) -> Unit = {},
    onSelectCardTrendRange: (ChartRange) -> Unit = {},
    onSelectForceEmptyCollectionPreview: (String) -> Unit = {},
    onClearPriceHistory: () -> Unit = {},
    onExportAllPriceHistory: (android.content.Context, android.net.Uri) -> Unit = { _, _ -> },
    onImportAllPriceHistory: (android.content.Context, android.net.Uri, Boolean) -> Unit = { _, _, _ -> },
    onDownloadHiResCollection: (android.content.Context) -> Unit = {},
    onDeleteHiResCollection: (android.content.Context) -> Unit = {},
    onUpdateState: (PersistedStateEntry, String, (String) -> Unit) -> Unit,
    onResetState: (PersistedStateEntry) -> Unit,
    onResetAll: () -> Unit,
    onBack: () -> Unit,
    onBackProgressChanged: (Float) -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val labsScope = androidx.compose.runtime.rememberCoroutineScope()
    var isCheckingAppUpdate by remember { mutableStateOf(false) }
    val toggleBackdrop = rememberCanvasBackdrop { drawRect(Color(0xFF141416)) }
    var showImportPriceHistoryChoiceDialog by remember { mutableStateOf(false) }
    var pendingImportOverwrite by remember { mutableStateOf(false) }
    val exportHistoryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            onExportAllPriceHistory(context, uri)
        }
    }
    val importHistoryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportAllPriceHistory(context, uri, pendingImportOverwrite)
        }
    }
    val exportModuleGuideLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(CUSTOM_MODULE_PACK_GUIDE_MD.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                android.widget.Toast.makeText(
                    context,
                    "Zapisano wytyczne tworzenia paczek kart (.md).",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }.onFailure { err ->
                android.widget.Toast.makeText(
                    context,
                    "Błąd zapisu pliku: ${err.localizedMessage ?: "nieznany błąd"}",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    val exportCollectrDiagLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val report = com.example.data.remote.CollectrImportManager.formatLastDiagnosticReportTxt()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(report.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                android.widget.Toast.makeText(
                    context,
                    "Zapisano diagnostykę Collectr (.txt).",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }.onFailure { err ->
                android.widget.Toast.makeText(
                    context,
                    "Błąd zapisu diagnostyki: ${err.localizedMessage ?: "nieznany błąd"}",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    var editingEntry by remember { mutableStateOf<PersistedStateEntry?>(null) }
    var showResetAllDialog by remember { mutableStateOf(false) }
    var showClearPriceHistoryDialog by remember { mutableStateOf(false) }

    val predictiveBackProgress = remember { Animatable(0f) }
    LaunchedEffect(predictiveBackProgress.value) {
        onBackProgressChanged(predictiveBackProgress.value)
    }
    DisposableEffect(Unit) {
        onDispose { onBackProgressChanged(0f) }
    }
    PredictiveBackHandler { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                predictiveBackProgress.snapTo(backEvent.progress.coerceIn(0f, 1f))
            }
            predictiveBackProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            )
            onBackProgressChanged(0f)
            onBack()
        } catch (_: CancellationException) {
            withContext(NonCancellable) {
                predictiveBackProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    val statesByKey = remember(states) { states.associateBy { it.key } }
    val statsSetsCount = remember(statesByKey) { statesByKey["database_sets_count"]?.currentValue?.toIntOrNull() ?: 0 }
    val statsCardsCount = remember(statesByKey) { statesByKey["database_cards_count"]?.currentValue?.toIntOrNull() ?: 0 }
    val statsSealedCount = remember(statesByKey) { statesByKey["database_sealed_count"]?.currentValue?.toIntOrNull() ?: 0 }
    val statsEurPlnRate = remember(statesByKey) { statesByKey["eur_pln_rate"]?.currentValue?.toDoubleOrNull() ?: 4.30 }
    val statsUsdPlnRate = remember(statesByKey) { statesByKey["usd_pln_rate"]?.currentValue?.toDoubleOrNull() ?: 4.10 }
    val statsLastNbpSyncMs = remember(statesByKey) { statesByKey["last_price_sync_at_millis"]?.currentValue?.toLongOrNull() ?: 0L }
    val statsS3UpdatedMs = remember(statesByKey) {
        val stored = statesByKey["last_price_guide_updated_at_millis"]?.currentValue?.toLongOrNull() ?: 0L
        if (stored > 0L) {
            stored
        } else {
            // Fallback: parse HTTP Last-Modified date embedded inside last_price_guide_tag for existing installs
            val tag = statesByKey["last_price_guide_tag"]?.currentValue.orEmpty()
            tag.split('|').firstNotNullOfOrNull { part ->
                runCatching {
                    java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", java.util.Locale.US)
                        .parse(part.trim())?.time
                }.getOrNull()
            } ?: 0L
        }
    }

    val isAltCollectionView = remember(statesByKey) {
        statesByKey["alternative_collection_view"]?.currentValue.equals("true", ignoreCase = true)
    }
    val visibleStates = remember(states, isAltCollectionView) {
        states.filterNot { entry ->
            entry.key in hiddenDeveloperKeys ||
                (entry.key == "hide_card_number_in_collection" && isAltCollectionView)
        }
    }
    val hintEntries = remember(visibleStates) { visibleStates.filter { it.store == PersistedStateStore.HINTS } }
    val datastoreEntries = remember(visibleStates) { visibleStates.filter { it.store == PersistedStateStore.DATASTORE } }
    val modifiedCount = remember(visibleStates) { visibleStates.count { it.isModified } }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = predictiveBackProgress.value
                translationX = p * size.width
            }
            .background(ObsidianBg)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = statusBarTop + 14.dp,
                bottom = navBarBottom + 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "header") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Labs",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary
                    )
                    Text(
                        text = "Funkcje eksperymentalne i narzędzia",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            item(key = "section_stats") {
                DevStatsTile(
                    setsCount = statsSetsCount,
                    cardsCount = statsCardsCount,
                    sealedCount = statsSealedCount,
                    eurPlnRate = statsEurPlnRate,
                    usdPlnRate = statsUsdPlnRate,
                    lastSyncMillis = statsLastNbpSyncMs,
                    s3UpdatedMillis = statsS3UpdatedMs
                )
            }

            item(key = "section_layout_and_trends") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Układ i trendy",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Surface(
                        shape = DevStatesCardShape,
                        color = VaultSurfaceElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Domyślna siatka",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "Domyślna liczba kolumn kart w Kolekcji oraz widokach setów.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                                LiquidSegmentedControl(
                                    options = listOf("2×", "3×"),
                                    selectedIndex = if (defaultGridColumns == 3) 1 else 0,
                                    onSelect = { idx ->
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectDefaultGridColumns(if (idx == 1) 3 else 2)
                                    },
                                    height = 34.dp
                                )
                            }

                            HorizontalDivider(thickness = 0.5.dp, color = DevStatesSeparator)

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Okres trendu przy kartach",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "Okres porównania wzrostu/spadku (%) wyświetlanego na kafelkach kart i produktów oraz w zwiniętym kafelku historii ceny.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                                val ranges = ChartRange.entries
                                LiquidSegmentedControl(
                                    options = ranges.map { it.label },
                                    selectedIndex = ranges.indexOf(cardTrendRange).coerceAtLeast(0),
                                    onSelect = { idx ->
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectCardTrendRange(ranges[idx])
                                    },
                                    height = 34.dp
                                )
                            }

                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = DevStatesSeparator
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Podgląd pustej kolekcji",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "Wymusza na ekranie Kolekcji podgląd pustego skarbca lub ekranu braku zainstalowanych modułów (do testów UI).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                                val previewModes = listOf(
                                    "none" to "Brak",
                                    "empty_vault" to "Pusty skarbiec",
                                    "no_modules" to "Brak modułów"
                                )
                                val selectedPreviewIdx = previewModes.indexOfFirst { it.first == forceEmptyCollectionPreview }
                                    .coerceAtLeast(0)
                                LiquidSegmentedControl(
                                    options = previewModes.map { it.second },
                                    selectedIndex = selectedPreviewIdx,
                                    onSelect = { idx ->
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectForceEmptyCollectionPreview(previewModes[idx].first)
                                    },
                                    height = 34.dp
                                )
                            }
                        }
                    }
                }
            }
                if (hintEntries.isNotEmpty()) {
                    item(key = "section_hints") {
                        DevStatesSection(
                            title = "Podpowiedzi",
                            entries = hintEntries,
                            toggleBackdrop = toggleBackdrop,
                            onToggleBoolean = { entry, checked ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdateState(entry, checked.toString()) { err ->
                                    android.widget.Toast.makeText(context, err, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                            onEditEntry = { editingEntry = it },
                            onResetEntry = { entry ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onResetState(entry)
                            }
                        )
                    }
                }

                if (datastoreEntries.isNotEmpty()) {
                    item(key = "section_datastore") {
                        DevStatesSection(
                            title = "Eksperymenty i opcje",
                            entries = datastoreEntries,
                            toggleBackdrop = toggleBackdrop,
                            onToggleBoolean = { entry, checked ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdateState(entry, checked.toString()) { err ->
                                    android.widget.Toast.makeText(context, err, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                            onEditEntry = { editingEntry = it },
                            onResetEntry = { entry ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onResetState(entry)
                            }
                        )
                    }
                }

                item(key = "section_tools") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Wykres i historia cen",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        Surface(
                            shape = DevStatesCardShape,
                            color = VaultSurfaceElevated,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = com.example.ui.theme.VaultIcons.ShowChart,
                                            contentDescription = null,
                                            tint = TextSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Historia cen (JSON)",
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                color = TextPrimary
                                            )
                                            Text(
                                                text = "Eksportuj lub importuj dzienne ceny wszystkich modułów.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = VaultSurfaceHighest,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(38.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable {
                                                    val dateStamp = java.time.LocalDate.now().toString()
                                                    exportHistoryLauncher.launch("pokevault_price_history_$dateStamp.json")
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxSize(),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = com.example.ui.theme.VaultIcons.Download,
                                                    contentDescription = null,
                                                    tint = TextPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.size(6.dp))
                                                Text(
                                                    text = "Eksport",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = TextPrimary
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = VaultSurfaceHighest,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(38.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { showImportPriceHistoryChoiceDialog = true }
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxSize(),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = com.example.ui.theme.VaultIcons.Upload,
                                                    contentDescription = null,
                                                    tint = TextPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.size(6.dp))
                                                Text(
                                                    text = "Import",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = TextPrimary
                                                )
                                            }
                                        }
                                    }
                                }
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 48.dp),
                                    thickness = 0.5.dp,
                                    color = DevStatesSeparator
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val dateStamp = java.time.LocalDate.now().toString()
                                            exportCollectrDiagLauncher.launch("pokevault_collectr_diag_$dateStamp.txt")
                                        }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = com.example.ui.theme.VaultIcons.Download,
                                        contentDescription = null,
                                        tint = TextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Diagnostyka Collectr (.txt)",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = "Eksportuj raport ostatniego importu z Collectr (wykryte, dopasowane, custom).",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                    Icon(
                                        imageVector = com.example.ui.theme.VaultIcons.Download,
                                        contentDescription = null,
                                        tint = TextMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 48.dp),
                                    thickness = 0.5.dp,
                                    color = DevStatesSeparator
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showClearPriceHistoryDialog = true }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = com.example.ui.theme.VaultIcons.DeleteOutlined,
                                        contentDescription = null,
                                        tint = LossCoral.copy(alpha = 0.95f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Wyczyść historię cen",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = LossCoral.copy(alpha = 0.95f)
                                        )
                                        Text(
                                            text = "Usuwa cały zapis wykresu kolekcji oraz historię cen kart i produktów.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "section_notification_tests") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Test powiadomień",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        Surface(
                            shape = DevStatesCardShape,
                            color = VaultSurfaceElevated,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Wyślij testowe powiadomienie z każdej kategorii, aby sprawdzić uprawnienia i dźwięki w systemie.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = VaultSurfaceHighest,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                com.example.data.remote.VaultNotifications.postPriceUpdateSilent(
                                                    context = context,
                                                    totalValuePln = 4825.50,
                                                    deltaPln = 142.30,
                                                    deltaPct = 3.04,
                                                    allowInForeground = true
                                                )
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                            Text(
                                                text = "Ceny (ciche)",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = TextPrimary
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = VaultSurfaceHighest,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                com.example.data.remote.VaultNotifications.postModuleProgressSilent(
                                                    context = context,
                                                    eraName = "Scarlet & Violet (EN)",
                                                    queuedRemaining = 1,
                                                    progress = 0.64f,
                                                    statusText = "Pobieranie (1/2)… 64%",
                                                    ongoing = false
                                                )
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                            Text(
                                                text = "Moduł %",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = TextPrimary
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = VaultSurfaceHighest,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                com.example.data.remote.VaultNotifications.postAppUpdateAvailable(
                                                    context = context,
                                                    versionName = "3.2.0"
                                                )
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                            Text(
                                                text = "Aktualizacja",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = TextPrimary
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = LossCoral.copy(alpha = 0.14f),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                com.example.data.remote.VaultNotifications.postError(
                                                    context = context,
                                                    title = "Testowy błąd",
                                                    message = "Przykładowe powiadomienie ze wspólnej kategorii Błędy.",
                                                    notificationId = com.example.data.remote.VaultNotifications.NOTIF_ID_TEST_ERROR
                                                )
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                            Text(
                                                text = "Błąd",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = LossCoral
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "section_custom_pack_guide") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Własne paczki kart",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        Surface(
                            shape = DevStatesCardShape,
                            color = VaultSurfaceElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(DevStatesCardShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    exportModuleGuideLauncher.launch("PokeVault_Wytyczne_Paczek_Kart.md")
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = com.example.ui.theme.VaultIcons.Download,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Pobierz wytyczne tworzenia paczek (.md)",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "Zapisuje instrukcję formatu ZIP (manifest.json, set_info.json, card_info.json, sealed_info.json, images/).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "section_labs_actions") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Aktualizacje i grafiki hi-res",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        Surface(
                            shape = DevStatesCardShape,
                            color = VaultSurfaceElevated,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !isCheckingAppUpdate) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            isCheckingAppUpdate = true
                                            labsScope.launch {
                                                val res = com.example.data.remote.AppUpdateManager.checkForUpdateIfDue(
                                                    context = context,
                                                    force = true,
                                                    notify = true
                                                )
                                                isCheckingAppUpdate = false
                                                val msg = res.fold(
                                                    onSuccess = { info ->
                                                        if (info != null) {
                                                            "Wykryto nową wersję v${info.versionName} — sprawdź górę Ustawień."
                                                        } else {
                                                            "Masz już najnowszą wersję (${com.example.BuildConfig.VERSION_NAME})."
                                                        }
                                                    },
                                                    onFailure = { err ->
                                                        "Błąd sprawdzania aktualizacji: ${err.localizedMessage ?: "brak połączenia"}"
                                                    }
                                                )
                                                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
                                            }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (isCheckingAppUpdate) {
                                        androidx.compose.material3.CircularProgressIndicator(
                                            color = CyanAccent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = null,
                                            tint = TextSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Wymuś sprawdzenie nowej wersji aplikacji",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = "Natychmiast odpytuje GitHub Releases i ignoruje 6-godzinny limit.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 48.dp),
                                    thickness = 0.5.dp,
                                    color = DevStatesSeparator
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            labsScope.launch {
                                                val cleared = com.example.data.remote.HiResImageManager.clearAllSha256(context)
                                                android.widget.Toast.makeText(
                                                    context,
                                                    if (cleared > 0) {
                                                        "Usunięto zapisane SHA dla grafik hi-res ($cleared)."
                                                    } else {
                                                        "Brak zapisanych SHA grafik hi-res do usunięcia."
                                                    },
                                                    android.widget.Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = com.example.ui.theme.VaultIcons.DeleteOutlined,
                                        contentDescription = null,
                                        tint = TextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Usuń zapisane SHA grafik hi-res",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = "Czyści sumy kontrolne SHA-256 (w tym ręcznie usuniętych grafik), aby można było pobrać je ponownie.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "reset_all_card") {
                    Surface(
                        shape = DevStatesCardShape,
                        color = LossCoral.copy(alpha = 0.10f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(DevStatesCardShape)
                            .clickable { showResetAllDialog = true }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                tint = LossCoral.copy(alpha = 0.95f),
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Resetuj wszystko do domyślnych ustawień",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = LossCoral.copy(alpha = 0.95f)
                                )
                                Text(
                                    text = "Przywraca domyślne ustawienia Labs.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
    }

    val activeEdit = editingEntry
    if (activeEdit != null) {
        EditPersistedStateDialog(
            entry = activeEdit,
            onDismiss = { editingEntry = null },
            onSave = { newVal, onErr ->
                onUpdateState(activeEdit, newVal) { err ->
                    onErr(err)
                }
            },
            onReset = {
                onResetState(activeEdit)
                editingEntry = null
            }
        )
    }

    if (showClearPriceHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearPriceHistoryDialog = false },
            shape = VaultDialogShape,
            containerColor = VaultSurfaceElevated,
            tonalElevation = 0.dp,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Wyczyścić historię cen?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Usunie wszystkie snapshoty wykresu kolekcji oraz zapisaną historię cen kart i produktów. Twoja kolekcja pozostanie nienaruszona.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                VaultDialogDestructiveButton(
                    text = "Wyczyść",
                    onClick = {
                        showClearPriceHistoryDialog = false
                        onClearPriceHistory()
                    }
                )
            },
            dismissButton = {
                VaultDialogCancelButton(onClick = { showClearPriceHistoryDialog = false })
            }
        )
    }

    if (showImportPriceHistoryChoiceDialog) {
        AlertDialog(
            onDismissRequest = { showImportPriceHistoryChoiceDialog = false },
            shape = VaultDialogShape,
            containerColor = VaultSurfaceElevated,
            tonalElevation = 0.dp,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Import historii cen", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Wybierz jak potraktować dni, które istnieją już na głównym wykresie wartości kolekcji. Historyczne ceny kart i produktów zostaną zaimportowane w obu trybach.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VaultDialogPrimaryButton(
                        text = "Dograj tylko brakujące dni",
                        onClick = {
                            showImportPriceHistoryChoiceDialog = false
                            pendingImportOverwrite = false
                            importHistoryLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    VaultDialogDestructiveButton(
                        text = "Nadpisz istniejące dni",
                        onClick = {
                            showImportPriceHistoryChoiceDialog = false
                            pendingImportOverwrite = true
                            importHistoryLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    VaultDialogCancelButton(
                        text = "Anuluj",
                        onClick = { showImportPriceHistoryChoiceDialog = false },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        )
    }

    if (showResetAllDialog) {
        AlertDialog(
            onDismissRequest = { showResetAllDialog = false },
            shape = VaultDialogShape,
            containerColor = VaultSurfaceElevated,
            tonalElevation = 0.dp,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Resetować wszystkie stany?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Przywróci domyślne wartości wszystkich opcji Labs i podpowiedzi. Twoja kolekcja kart pozostanie nienaruszona.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                VaultDialogDestructiveButton(
                    text = "Resetuj",
                    onClick = {
                        showResetAllDialog = false
                        onResetAll()
                    }
                )
            },
            dismissButton = {
                VaultDialogCancelButton(onClick = { showResetAllDialog = false })
            }
        )
    }
}

@Composable
private fun DevStatsTile(
    setsCount: Int,
    cardsCount: Int,
    sealedCount: Int,
    eurPlnRate: Double,
    usdPlnRate: Double = 4.10,
    lastSyncMillis: Long,
    s3UpdatedMillis: Long
) {
    val formattedRate = remember(eurPlnRate) {
        com.example.ui.util.Formatters.formatRate4Pln(eurPlnRate)
    }
    val formattedUsdRate = remember(usdPlnRate) {
        com.example.ui.util.Formatters.formatRate4Pln(usdPlnRate)
    }
    val lastSyncText = remember(lastSyncMillis) {
        com.example.ui.util.Formatters.formatTimestamp(lastSyncMillis)
    }
    val s3UpdatedText = remember(s3UpdatedMillis) {
        com.example.ui.util.Formatters.formatTimestamp(s3UpdatedMillis)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Statystyki",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = TextSecondary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            shape = DevStatesCardShape,
            color = VaultSurfaceElevated,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DevStatItem(
                        label = "Sety",
                        value = com.example.ui.util.Formatters.formatInt(setsCount),
                        modifier = Modifier.weight(1f)
                    )
                    DevStatItem(
                        label = "Karty",
                        value = com.example.ui.util.Formatters.formatInt(cardsCount),
                        modifier = Modifier.weight(1f)
                    )
                    DevStatItem(
                        label = "Produkty",
                        value = com.example.ui.util.Formatters.formatInt(sealedCount),
                        modifier = Modifier.weight(1f)
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = DevStatesSeparator)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Kurs EUR / PLN",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        text = formattedRate,
                        style = MaterialTheme.typography.bodyMedium.merge(TabularNumberStyle).copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = DevStatesSeparator)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Kurs USD / PLN",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        text = formattedUsdRate,
                        style = MaterialTheme.typography.bodyMedium.merge(TabularNumberStyle).copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = DevStatesSeparator)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Cardmarket S3",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        text = s3UpdatedText,
                        style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle).copy(fontWeight = FontWeight.Medium),
                        color = TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun DevStatItem(
    label: String,
    value: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle).copy(fontWeight = FontWeight.SemiBold),
            color = TextPrimary
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                color = TextMuted
            )
        }
    }
}

@Composable
private fun DevStatesSection(
    title: String,
    entries: List<PersistedStateEntry>,
    toggleBackdrop: com.kyant.backdrop.Backdrop,
    onToggleBoolean: (PersistedStateEntry, Boolean) -> Unit,
    onEditEntry: (PersistedStateEntry) -> Unit,
    onResetEntry: (PersistedStateEntry) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = TextSecondary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            shape = DevStatesCardShape,
            color = VaultSurfaceElevated,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                entries.forEachIndexed { idx, entry ->
                    DevStateRow(
                        entry = entry,
                        toggleBackdrop = toggleBackdrop,
                        onToggleBoolean = { checked -> onToggleBoolean(entry, checked) },
                        onClick = { onEditEntry(entry) },
                        onReset = { onResetEntry(entry) }
                    )
                    if (idx < entries.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 16.dp),
                            thickness = 0.5.dp,
                            color = DevStatesSeparator
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DevStateRow(
    entry: PersistedStateEntry,
    toggleBackdrop: com.kyant.backdrop.Backdrop,
    onToggleBoolean: (Boolean) -> Unit,
    onClick: () -> Unit,
    onReset: () -> Unit
) {
    val typeLabel = when (entry.type) {
        PersistedStateType.BOOLEAN -> "BOOL"
        PersistedStateType.INT -> "INT"
        PersistedStateType.LONG -> "LONG"
        PersistedStateType.DOUBLE -> "DOUBLE"
        PersistedStateType.STRING -> "STR"
    }
    val displayVal = entry.currentValue.ifEmpty { "(puste)" }
    val displayTitle = when (entry.key) {
        "gyro_card_tilt_enabled" -> "Efekt 3D kart (żyroskop)"
        "price_update_notification_enabled" -> "Powiadomienie o aktualizacji cen"
        "hide_unmapped_sealed_and_cards" -> "Ukrywaj pozycje bez ceny"
        "record_all_catalog_prices_history" -> "Historia cen całego katalogu"
        "alternative_collection_view" -> "Alternatywny widok kolekcji"
        "hide_card_number_in_collection" -> "Ukrywaj numer karty w kolekcji"
        "demo_mode_enabled" -> "Tryb demo"
        "daily_price_snapshots_enabled" -> "Dzienne snapshoty kolekcji"
        "swipe_delete_hint_shown" -> "Podpowiedź usuwania gestem"
        "pinch_grid_hint_shown" -> "Podpowiedź zmiany siatki"
        "database_imported" -> "Status importu bazy"
        "developer_mode_enabled" -> "Labs"
        else -> entry.key
    }
    val simpleDescription = when (entry.key) {
        "gyro_card_tilt_enabled" -> "Delikatnie przechyla powiększoną kartę w 3D wraz z ruchem telefonu i dodaje subtelny połysk światła oraz efekt holo."
        "price_update_notification_enabled" -> "Wysyła ciche powiadomienie z wyceną kolekcji i dzienną zmianą (zł i %), gdy pojawi się nowy plik cen z S3."
        "hide_unmapped_sealed_and_cards" -> "Ukrywa w widokach karty i produkty, które nie mają przypisanej ceny."
        "record_all_catalog_prices_history" -> "Zapisuje codzienne ceny dla wszystkich zainstalowanych modułów."
        "alternative_collection_view" -> "Przełącza układ kolekcji na poprzedni styl wyświetlania."
        "hide_card_number_in_collection" -> "Ukrywa numer karty na kafelkach w głównej kolekcji."
        "demo_mode_enabled" -> "Pokazuje przykładowe wykresy i trendy do testowania wyglądu."
        "swipe_delete_hint_shown" -> "Czy podpowiedź usuwania egzemplarza przesunięciem była już pokazana."
        "pinch_grid_hint_shown" -> "Czy animacja zmiany rozmiaru siatki była już pokazana."
        else -> entry.description
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = entry.type != PersistedStateType.BOOLEAN, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = TextPrimary
            )
            if (simpleDescription.isNotBlank()) {
                Text(
                    text = simpleDescription,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            if (entry.type != PersistedStateType.BOOLEAN) {
                Text(
                    text = displayVal,
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                    color = if (entry.currentValue.isEmpty()) TextMuted else TextPrimary.copy(alpha = 0.85f)
                )
            }
        }

        if (entry.isModified) {
            IconButton(
                onClick = onReset,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Przywróć domyślną dla ${entry.key}",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (entry.type == PersistedStateType.BOOLEAN) {
            val isChecked = entry.currentValue.equals("true", ignoreCase = true)
            Box(
                modifier = Modifier.graphicsLayer {
                    scaleX = 0.80f
                    scaleY = 0.80f
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)
                }
            ) {
                LiquidToggle(
                    checked = isChecked,
                    onCheckedChange = onToggleBoolean,
                    backdrop = toggleBackdrop
                )
            }
        }
    }
}

@Composable
private fun EditPersistedStateDialog(
    entry: PersistedStateEntry,
    onDismiss: () -> Unit,
    onSave: (String, (String) -> Unit) -> Unit,
    onReset: () -> Unit
) {
    var draft by remember(entry.key, entry.currentValue) { mutableStateOf(entry.currentValue) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val keyboardType = when (entry.type) {
        PersistedStateType.INT, PersistedStateType.LONG -> KeyboardType.Number
        PersistedStateType.DOUBLE -> KeyboardType.Decimal
        else -> KeyboardType.Text
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = VaultDialogShape,
        containerColor = VaultSurfaceElevated,
        tonalElevation = 0.dp,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Text(
                text = entry.key,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Wartość (${entry.type.name})",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        errorText = null
                    },
                    singleLine = entry.type != PersistedStateType.STRING,
                    maxLines = if (entry.type == PersistedStateType.STRING) 5 else 1,
                    isError = errorText != null,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    textStyle = MaterialTheme.typography.bodyMedium.merge(TabularNumberStyle),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.White.copy(alpha = 0.35f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                        errorBorderColor = LossCoral,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = LossCoral
                    )
                }
                Text(
                    text = "Domyślnie: ${entry.defaultValue.ifEmpty { "(puste)" }}",
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                    color = TextMuted
                )
                if (entry.isModified) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Przywróć wartość domyślną",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = LossCoral.copy(alpha = 0.95f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onReset)
                            .padding(vertical = 4.dp)
                    )
                }
            }
        },
        confirmButton = {
            VaultDialogPrimaryButton(
                text = "Zapisz",
                onClick = {
                    val trimmed = if (entry.type == PersistedStateType.STRING) draft else draft.trim()
                    val valid = when (entry.type) {
                        PersistedStateType.BOOLEAN -> trimmed.lowercase() == "true" || trimmed.lowercase() == "false"
                        PersistedStateType.INT -> trimmed.toIntOrNull() != null
                        PersistedStateType.LONG -> trimmed.toLongOrNull() != null
                        PersistedStateType.DOUBLE -> trimmed.replace(',', '.').toDoubleOrNull() != null
                        PersistedStateType.STRING -> true
                    }
                    if (!valid) {
                        errorText = "Nieprawidłowa wartość dla typu ${entry.type.name}"
                    } else {
                        onSave(trimmed) { err -> errorText = err }
                        onDismiss()
                    }
                }
            )
        },
        dismissButton = {
            VaultDialogCancelButton(onClick = onDismiss)
        }
    )
}

private val CUSTOM_MODULE_PACK_GUIDE_MD = """
# PokéVault — Kompletne wytyczne tworzenia i importu paczek kart (.zip)

Ten dokument opisuje pełną specyfikację paczek modułów `.zip` obsługiwanych przez **PokéVault**, wszystkie pola plików JSON (w tym `tcgplayerId` i `cardmarketId`), działanie grafik Hi-Res, wyceny Cardmarket/TCGplayer oraz dokładny sposób importowania i aktualizowania własnych modułów w aplikacji.

---

## 1. Jak zaimportować paczkę `.zip` w aplikacji PokéVault

1. Otwórz aplikację **PokéVault** i przejdź do **Ustawienia** (ikona koła zębatego w prawym górnym rogu).
2. Przewiń do sekcji **Dane** → **Katalogi i import**.
3. Obok dużego przycisku **„Instaluj katalogi kart”** (który służy do pobierania oficjalnych er online z GitHuba) znajduje się okrągły przycisk **`+`** po prawej stronie.
4. Kliknij przycisk **`+`** — otworzy się systemowy wybór plików Androida.
5. Wybierz jeden lub **kilka plików `.zip` naraz** z pamięci telefonu.
6. Aplikacja automatycznie zweryfikuje strukturę archiwum, wypakuje grafiki WebP/JPG/PNG i zapisze sety, karty oraz produkty sealed w lokalnej bazie danych:
   - **Aktualizacja istniejącej paczki:** Ponowny import pliku `.zip` z tym samym `moduleId` w `manifest.json` bezpiecznie zaktualizuje moduł, **zachowując** posiadane w kolekcji egzemplarze, ręcznie nadpisane ceny, wybrane źródło wyceny (Cardmarket / TCGplayer) oraz historię wykresów.
   - **Usuwanie paczki:** Zainstalowane moduły pojawiają się na rozwijanej liście **„Zainstalowane ery”** w sekcji **Dane** — możesz je w każdej chwili usunąć przyciskiem **Usuń** (pozycje dodane już do Twojej kolekcji nie zostaną utracone).

---

## 2. Struktura archiwum ZIP

Wszystkie pliki JSON muszą znajdować się bezpośrednio w głównym katalogu (root) archiwum `.zip`, a grafiki w podkatalogu `images/`:

```text
moj_modul.zip
├── manifest.json          # Metadane i statystyki modułu (wymagane)
├── set_info.json          # Lista setów w module (wymagane)
├── card_info.json         # Lista kart w module (wymagane; może być pustą tablicą [] dla paczki wyłącznie sealed)
├── sealed_info.json       # Lista produktów sealed (opcjonalne)
└── images/                # Lokalne grafiki (logo setów, miniatury kart i produktów)
    ├── MYSET_set_logo.webp
    ├── MYSET_card_001.webp
    └── MYSET_sealed_booster-box.webp
```

> **Ważne — pakuj zawartość, a nie folder nadrzędny:** Zaznacz pliki JSON i folder `images/` **w środku** katalogu roboczego i spakuj je razem do `.zip`, zamiast pakować cały folder `moj_modul/`. Wszystkie ścieżki w polach `imagePath` są względne względem korzenia archiwum ZIP i powinny zaczynać się od `images/` (np. `"images/MYSET_card_001.webp"`). Zalecany format grafik to `.webp` (obsługiwane są też `.jpg`, `.jpeg`, `.png`).

---

## 3. `manifest.json`

Plik opisujący identyfikator modułu i liczbę zawartych w nim pozycji:

```json
{
  "moduleId": "CUSTOM_MY_ERA",
  "builtAt": "2026-12-30T12:00:00Z",
  "schemaVersion": "1.0.0",
  "cmCacheUpdatedAt": "2026-12-30T08:00:00Z",
  "counts": {
    "sets": 1,
    "cardsTotal": 2,
    "cardsMapped": 1,
    "sealedTotal": 1,
    "sealedMapped": 1
  }
}
```

### Opis pól `manifest.json`:
- `moduleId` *(string, wymagane)* — unikalny identyfikator modułu (np. `"ME"`, `"SV_JP"`, `"CUSTOM_PROMOS"`). Służy jako klucz przy aktualizacji lub usuwaniu modułu.
- `builtAt` *(string, ISO-8601, wymagane)* — data i godzina zbudowania paczki.
- `schemaVersion` *(string, wymagane)* — wersja schematu modułu (`"1.0.0"`).
- `cmCacheUpdatedAt` *(string | null, opcjonalne)* — znacznik czasu katalogu Cardmarket użytego podczas mapowania.
- `counts` *(object, opcjonalne)* — podsumowanie statystyk paczki. Pole ma charakter **wyłącznie informacyjny** (importer nie odrzuca paczki, jeśli liczby różnią się od zawartości). `cardsMapped` i `sealedMapped` zliczają domyślnie pozycje posiadające `cardmarketId`.

---

## 4. `set_info.json`

Tablica JSON obiektów definiujących sety wchodzące w skład modułu:

```json
[
  {
    "id": "MYSET",
    "name": "My Custom Set",
    "era": "Custom Era",
    "language": "en",
    "code": "MYS",
    "releaseDate": "2026-12-30",
    "imagePath": "images/MYSET_set_logo.webp"
  }
]
```

### Opis pól `set_info.json`:
- `id` *(string, wymagane)* — unikalny identyfikator setu w obrębie modułu (np. `"ME01"`, `"M2A"`). Jeśli dwa różne moduły (np. angielski i japoński) użyją tego samego `id`, PokéVault automatycznie odseparuje je wewnętrznie bez utraty kodu setu.
- `name` *(string, wymagane)* — pełna nazwa setu wyświetlana na liście setów i kartach.
- `era` *(string | null, opcjonalne)* — nazwa ery, pod którą moduł jest grupowany w *Ustawienia → Zainstalowane ery* (np. `"Mega Evolution"`, `"Scarlet & Violet (JP)"`).
- `language` *(string, wymagane)* — język kart w secie: `"en"` (angielski) lub `"ja"` / `"jp"` (japoński). Sety chińskie (`"zh"`, `"cn"`, `"chinese"`) są pomijane przy imporcie, a **każdy inny kod** (np. `"pl"`, `"de"`, `"fr"`) importer normalizuje jako `"en"`.
- `code` *(string | null, opcjonalne)* — oficjalny skrót/kod setu drukowany w rogu karty (np. `"MEG"`, `"PRE"`, `"m2a"`). Wykorzystywany przez skaner aparatu (OCR) do zawężania wyników.
- `releaseDate` *(string | null, opcjonalne)* — data premiery w formacie `YYYY-MM-DD` (używana do sortowania setów od najnowszych / najstarszych).
- `imagePath` *(string | null, opcjonalne)* — ścieżka do logo setu wewnątrz ZIP (`"images/..."`).

---

## 5. `card_info.json`

Tablica JSON wszystkich kart należących do setów zdefiniowanych w `set_info.json`:

```json
[
  {
    "id": "MYSET-001",
    "setId": "MYSET",
    "name": "Pikachu ex",
    "number": "001/150",
    "rarity": "Double Rare",
    "printings": [
      "Holofoil"
    ],
    "tcgplayerId": 654342,
    "cardmarketId": 851074,
    "imagePath": "images/MYSET_card_001.webp"
  },
  {
    "id": "MYSET-002",
    "setId": "MYSET",
    "name": "Bulbasaur (Best Buy Exclusive)",
    "number": "002/150",
    "rarity": "Promo",
    "printings": [
      "Holofoil"
    ],
    "tcgplayerId": 654999,
    "cardmarketId": null,
    "imagePath": "images/MYSET_card_002.webp"
  }
]
```

### Opis pól `card_info.json`:
- `id` *(string, wymagane)* — unikalne ID karty **w obrębie modułu** (zalecany format: `<setId>-<numer>` lub `<setId>-<numer>-<wariant>`). Duplikaty tego samego `id` w jednym pliku są pomijane. **Uwaga:** zmiana `id` karty przy aktualizacji paczki może rozłączyć ją z już posiadanymi egzemplarzami w kolekcji.
- `setId` *(string, wymagane)* — musi dokładnie odpowiadać polu `id` jednego z setów w `set_info.json`.
- `name` *(string, wymagane)* — nazwa karty. Jeśli ta sama karta ma osobne wersje nadruku (np. `"Pikachu"`, `"Pikachu (Poke Ball)"`, `"Pikachu (Master Ball)"`), umieść nazwę wariantu w nawiasie `(...)` — aplikacja zgrupuje je pod jednym kafelkiem z przełącznikiem wersji, o ile mają **zgodne `setId` oraz `number`**.
- `number` *(string | null, opcjonalne)* — numer kolekcjonerski karty (np. `"001/150"`, `"228/193"`, `"SWSH284"`). Wykorzystywany przez wyszukiwarkę i skaner OCR.
- `rarity` *(string | null, opcjonalne)* — rzadkość karty (niewrażliwa na wielkość liter, np. `"Common"`, `"Uncommon"`, `"Rare"`, `"Holo Rare"`, `"Double Rare"`, `"Ultra Rare"`, `"Illustration Rare"`, `"Special Illustration Rare"`, `"Hyper Rare"`, `"Promo"`). Efekt Holo 3D jest aktywny dla wszystkich rzadkości **poza** `Common` (`C`) i `Uncommon` (`U`) — własne/niestandardowe nazwy rzadkości również otrzymają efekt Holo 3D.
- `printings` *(string[], opcjonalne)* — lista dostępnych wykończeń (niewrażliwa na wielkość liter):
  - `"Normal"` → odblokowuje wariant *Normal*
  - `"Holofoil"` / `"Holo"` → odblokowuje wariant *Holo*
  - `"Reverse Holofoil"` / `"Reverse Holo"` → odblokowuje wariant *Reverse Holo*
  - `"1st Edition"` → odblokowuje wariant *1st Edition*
  - Jeśli `printings` jest puste lub pominięte, aplikacja automatycznie dobiera warianty na podstawie `rarity` (domyślnie `Normal`).
- `tcgplayerId` *(number | null, opcjonalne — zalecane!)* — numeryczne ID produktu z URL na **TCGplayer** (np. z `tcgplayer.com/product/654342/...` bierzesz `654342`). Odpowiada za **4 funkcje**:
  1. **Grafiki Hi-Res (1000×1000):** pobieranie obrazków w wysokiej rozdzielczości (`https://tcgplayer-cdn.tcgplayer.com/product/{tcgplayerId}_in_1000x1000.jpg`) dla kart z kolekcji.
  2. **Wycena TCGplayer (USD → PLN):** wycena rynkowa (*Market*, w tym osobno *Normal* i *Foil/Holo*) po przełączeniu źródła cen na TCGplayer globalnie lub dla pojedynczej karty.
  3. **Automatyczny fallback cenowy:** jeśli karta nie posiada `cardmarketId` (`null`), aplikacja automatycznie wyświetli jej cenę z TCGplayer nawet wtedy, gdy domyślnym źródłem jest Cardmarket.
  4. **Import kolekcji z Collectr:** bezpośrednie dopasowanie po ID podczas automatycznego importu profilu Collectr Showcase.
- `cardmarketId` *(number | null, opcjonalne)* — numeryczne ID produktu (`idProduct`) z adresu/katalogu **Cardmarket**. Pozwala na codzienną aktualizację cen EUR → PLN (*Avg* oraz osobno *Holo*) oraz pobieranie historycznych cen.
- `imagePath` *(string, wymagane)* — względna ścieżka do miniatury karty w archiwum ZIP (`"images/..."`). Brakujący plik graficzny **nie przerywa** importu paczki — aplikacja wyświetli domyślny placeholder.

---

## 6. `sealed_info.json`

Tablica JSON produktów zamkniętych (Booster Box, Elite Trainer Box, Booster Bundle, Blister, Tin, UPC itp.):

```json
[
  {
    "id": "MYSET-etb",
    "setId": "MYSET",
    "name": "My Custom Set Elite Trainer Box",
    "tcgplayerId": 654213,
    "cardmarketId": 851900,
    "imagePath": "images/MYSET_sealed_etb.webp"
  }
]
```

### Opis pól `sealed_info.json`:
- `id` *(string, wymagane)* — unikalny identyfikator produktu sealed w obrębie modułu.
- `setId` *(string, wymagane)* — ID setu z `set_info.json`.
- `name` *(string, wymagane)* — pełna nazwa produktu.
- `tcgplayerId` *(number | null, opcjonalne — zalecane!)* — ID produktu na **TCGplayer** (z URL strony produktu). Umożliwia pobranie grafiki Hi-Res 1000×1000, wycenę z TCGplayer (oraz fallback, gdy `cardmarketId` wynosi `null`) i bezpośrednie dopasowanie po ID przy imporcie z Collectr.
- `cardmarketId` *(number | null, opcjonalne)* — ID produktu na **Cardmarket** (`idProduct`) do codziennej wyceny.
- `imagePath` *(string, wymagane)* — względna ścieżka do grafiki produktu w archiwum ZIP (`"images/..."`). Dla najlepszego efektu w *white boxach* stosuj grafiki na **czystym białym tle** (lub czarnym — aplikacja automatycznie wykrywa kolor narożników).

---

## 7. Dobre praktyki, bezpieczeństwo i najczęstsze błędy

1. **Optymalizacja grafik w ZIP:** Zapisuj miniatury w paczce jako **WebP** (szerokość ok. `360–480 px`, jakość `80–85%`). Brak pojedynczego obrazka nie przerywa importu (wyświetli się placeholder).
2. **Unikalność i stabilność ID:** Każde `id` musi być unikalne w obrębie pliku/modułu. Nie zmieniaj istniejących `id` przy aktualizacji paczki, aby nie rozłączyć posiadanych kart. Pola `tcgplayerId` i `cardmarketId` muszą być dodatnią liczbą całkowitą (`> 0`) lub `null`.
3. **Nazwy plików ASCII i ochrona przed ZIP slip:** W ścieżkach `images/...` używaj wyłącznie znaków ASCII (`A-Z`, `a-z`, `0-9`, `_`, `-`, `.`) i **nigdy** nie używaj `../` (importer odrzuca podejrzane ścieżki błędem `Nieprawidłowa ścieżka w archiwum ZIP`).
4. **Kodowanie i typowe błędy:** Zapisuj JSON w **UTF-8 bez BOM**. Importer nie narzuca sztywnego limitu rozmiaru archiwum, ale odrzuci plik, jeśli nie da się go otworzyć (`Nie udało się otworzyć wybranego pliku .zip`), brakuje `manifest.json` / `set_info.json` lub JSON ma błędy składniowe.

---

## 8. Gotowy prompt do wygenerowania paczki przez AI

Skopiuj poniższy prompt, uzupełnij pola w nawiasach `[...]` i wklej go razem z niniejszą specyfikacją do wybranego modelu AI:

```text
Na podstawie powyższej specyfikacji PokéVault wygeneruj kompletny skrypt (Python), który zbuduje poprawną paczkę modułu .zip gotową do importu w aplikacji.

Dane wejściowe:
- Nazwa ery / modułu (moduleId): [np. CUSTOM_PROMOS]
- Nazwa setu, kod i data premiery: [np. My Promo Set, MPR, 2026-12-30]
- Język setu: [en / ja]
- Źródło listy kart i produktów sealed: [wklej listę, CSV lub link]
- Folder z grafikami na dysku: [np. ./raw_images]

Wymagania:
1. Wygeneruj manifest.json, set_info.json, card_info.json oraz sealed_info.json w kodowaniu UTF-8 bez BOM.
2. Skonwertuj grafiki do .webp (szerokość 420 px, jakość 82%) w katalogu images/ o bezpiecznych nazwach ASCII.
3. Zachowaj stabilne, unikalne ID, poprawne tcgplayerId/cardmarketId (liczba > 0 lub null) oraz warianty w nawiasach przy zgodnym setId i number.
4. Spakuj zawartość bezpośrednio do root archiwum [moduleId].zip (bez folderu nadrzędnego i bez ścieżek "../").
```
""".trimIndent()


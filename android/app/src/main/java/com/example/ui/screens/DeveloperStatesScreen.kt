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
    "installed_modules",
    "database_imported",
    "daily_price_snapshots_enabled",
    "developer_mode_enabled",
    // Rendered as dedicated switch controls below
    "default_grid_columns",
    "card_trend_range",
    "force_empty_collection_preview",
    // Aggregated into the single read-only "Statystyki" tile below
    "database_sets_count",
    "database_cards_count",
    "database_sealed_count",
    "eur_pln_rate"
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
    onDeleteSnapshot: (String) -> Unit = {},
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

    var editingEntry by remember { mutableStateOf<PersistedStateEntry?>(null) }
    var showResetAllDialog by remember { mutableStateOf(false) }
    var showDeleteSnapshotsDialog by remember { mutableStateOf(false) }
    var showClearPriceHistoryDialog by remember { mutableStateOf(false) }
    var showDeleteHiResDialog by remember { mutableStateOf(false) }
    var showHiddenLabsTools by remember { mutableStateOf(false) }
    val hiResState by com.example.data.remote.HiResImageManager.state.collectAsState()

    // Shake-to-reveal hidden Labs sections ("Układ i trendy" + "Tryb demo")
    DisposableEffect(context) {
        val sensorManager = context.getSystemService(android.content.Context.SENSOR_SERVICE) as? android.hardware.SensorManager
        val accel = sensorManager?.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
        var lastShakeAtMs = 0L
        val listener = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(event: android.hardware.SensorEvent) {
                val x = event.values[0] / android.hardware.SensorManager.GRAVITY_EARTH
                val y = event.values[1] / android.hardware.SensorManager.GRAVITY_EARTH
                val z = event.values[2] / android.hardware.SensorManager.GRAVITY_EARTH
                val gForce = kotlin.math.sqrt((x * x + y * y + z * z).toDouble()).toFloat()
                val now = android.os.SystemClock.uptimeMillis()
                if (gForce > 2.35f && now - lastShakeAtMs > 900L) {
                    lastShakeAtMs = now
                    showHiddenLabsTools = !showHiddenLabsTools
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    android.widget.Toast.makeText(
                        context,
                        if (showHiddenLabsTools) "Odkryto ukryte opcje Labs" else "Ukryto zaawansowane opcje Labs",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
            override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) = Unit
        }
        if (accel != null) {
            sensorManager.registerListener(listener, accel, android.hardware.SensorManager.SENSOR_DELAY_UI)
        }
        onDispose {
            sensorManager?.unregisterListener(listener)
        }
    }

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
    val visibleStates = remember(states, isAltCollectionView, showHiddenLabsTools) {
        states.filterNot { entry ->
            entry.key in hiddenDeveloperKeys ||
                (entry.key == "hide_card_number_in_collection" && isAltCollectionView) ||
                (entry.key == "demo_mode_enabled" && !showHiddenLabsTools)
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
                    lastSyncMillis = statsLastNbpSyncMs,
                    s3UpdatedMillis = statsS3UpdatedMs
                )
            }

            if (showHiddenLabsTools) {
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
            }

                if (showHiddenLabsTools && hintEntries.isNotEmpty()) {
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
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showDeleteSnapshotsDialog = true }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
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
                                            text = "Usuń konkretne snapshoty wykresu",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = "Zapisanych snapshotów: ${com.example.ui.util.Formatters.formatInt(portfolioSnapshots.size)}",
                                            style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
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
                                            val dateStamp = java.time.LocalDate.now().toString()
                                            exportHistoryLauncher.launch("pokevault_price_history_$dateStamp.json")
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
                                            text = "Eksportuj historię cen (JSON)",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = "Eksportuje wszystkie zapisane dzienne ceny (AVG/LOW/Holo/własna) dla kart i produktów ze wszystkich modułów.",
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
                                        .clickable { showImportPriceHistoryChoiceDialog = true }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = com.example.ui.theme.VaultIcons.Upload,
                                        contentDescription = null,
                                        tint = TextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Importuj historię cen (JSON)",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = "Wczytuje zapisane ceny wszystkich modułów i wzbogaca wykresy kart, produktów oraz główny wykres kolekcji.",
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

                item(key = "hires_images_section") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Grafiki w wysokiej rozdzielczości",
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
                                val sizeMb = hiResState.totalBytes / (1024.0 * 1024.0)
                                val sizeLabel = String.format(java.util.Locale.US, "%.1f MB", sizeMb)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !hiResState.isDownloading) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onDownloadHiResCollection(context)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (hiResState.isDownloading) {
                                        androidx.compose.material3.CircularProgressIndicator(
                                            color = CyanAccent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = com.example.ui.theme.VaultIcons.Download,
                                            contentDescription = null,
                                            tint = TextSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Pobierz grafiki w wysokiej rozdzielczości",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = hiResState.progressMessage
                                                ?: if (hiResState.totalCount > 0) {
                                                    "Pobiera 1000×1000 tylko dla kart i produktów z kolekcji (zapisano: ${hiResState.totalCount} • $sizeLabel)."
                                                } else {
                                                    "Pobiera lokalne grafiki 1000×1000 tylko dla kart i produktów z kolekcji."
                                                },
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
                                        .clickable(enabled = !hiResState.isDownloading && hiResState.totalCount > 0) {
                                            showDeleteHiResDialog = true
                                        }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val deleteTint = if (hiResState.totalCount > 0 && !hiResState.isDownloading) {
                                        LossCoral.copy(alpha = 0.95f)
                                    } else {
                                        TextMuted
                                    }
                                    Icon(
                                        imageVector = com.example.ui.theme.VaultIcons.DeleteOutlined,
                                        contentDescription = null,
                                        tint = deleteTint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Usuń grafiki w wysokiej rozdzielczości",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = deleteTint
                                        )
                                        Text(
                                            text = if (hiResState.totalCount > 0) {
                                                "Usuwa ${hiResState.totalCount} lokalnych plików ($sizeLabel) i wraca do domyślnych grafik z modułów."
                                            } else {
                                                "Brak lokalnych grafik hi-res — aplikacja używa domyślnych grafik z modułów."
                                            },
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
                                    text = "Resetuj wszystko do domyślnych",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = LossCoral.copy(alpha = 0.95f)
                                )
                                Text(
                                    text = "Przywraca domyślne ustawienia Labs i podpowiedzi.",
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

    if (showDeleteSnapshotsDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteSnapshotsDialog = false },
            shape = VaultDialogShape,
            containerColor = VaultSurfaceElevated,
            tonalElevation = 0.dp,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Snapshoty wykresu", style = MaterialTheme.typography.titleLarge) },
            text = {
                if (portfolioSnapshots.isEmpty()) {
                    Text(
                        "Brak zapisanych snapshotów wykresu.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(
                            count = portfolioSnapshots.size,
                            key = { idx -> portfolioSnapshots[idx].dateKey }
                        ) { idx ->
                            val snap = portfolioSnapshots[idx]
                            val displayValue = if (priceMetricMode == CardmarketPriceType.LOW) {
                                snap.totalValueLowPln ?: snap.totalValuePln
                            } else {
                                snap.totalValuePln
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = com.example.ui.util.Formatters.formatDateKeyNatural(snap.dateKey),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = com.example.ui.util.Formatters.formatPln(displayValue),
                                        style = TabularNumberStyle.copy(fontSize = 12.sp),
                                        color = TextSecondary
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteSnapshot(snap.dateKey) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = com.example.ui.theme.VaultIcons.DeleteOutlined,
                                        contentDescription = "Usuń snapshot ${snap.dateKey}",
                                        tint = LossCoral.copy(alpha = 0.95f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (idx < portfolioSnapshots.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = DevStatesSeparator
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                VaultDialogCancelButton(
                    text = "Zamknij",
                    onClick = { showDeleteSnapshotsDialog = false }
                )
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

    if (showDeleteHiResDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteHiResDialog = false },
            shape = VaultDialogShape,
            containerColor = VaultSurfaceElevated,
            tonalElevation = 0.dp,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Usunąć grafiki hi-res?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Usunie wszystkie pobrane grafiki w wysokiej rozdzielczości (${hiResState.totalCount}) i przywróci domyślne obrazki z zainstalowanych modułów.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                VaultDialogDestructiveButton(
                    text = "Usuń",
                    onClick = {
                        showDeleteHiResDialog = false
                        onDeleteHiResCollection(context)
                    }
                )
            },
            dismissButton = {
                VaultDialogCancelButton(onClick = { showDeleteHiResDialog = false })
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
    lastSyncMillis: Long,
    s3UpdatedMillis: Long
) {
    val formattedRate = remember(eurPlnRate) {
        com.example.ui.util.Formatters.formatRate4Pln(eurPlnRate)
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
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                }
                HorizontalDivider(thickness = 0.5.dp, color = DevStatesSeparator)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DevStatItem(
                        label = "Sealed",
                        value = com.example.ui.util.Formatters.formatInt(sealedCount),
                        modifier = Modifier.weight(1f)
                    )
                    DevStatItem(
                        label = "Kurs EUR / PLN",
                        value = formattedRate,
                        subtitle = lastSyncText,
                        modifier = Modifier.weight(1f)
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = DevStatesSeparator)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Aktualizacja pliku Cardmarket S3",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    Text(
                        text = s3UpdatedText,
                        style = MaterialTheme.typography.bodyMedium.merge(TabularNumberStyle).copy(fontWeight = FontWeight.SemiBold),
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

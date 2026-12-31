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

private enum class SettingsSubPage(val title: String) {
    SORTING("Sortowanie"),
    PRICING("Wycena"),
    APPEARANCE("Wygląd"),
    DATA_BACKUP("Dane i backup")
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenRemoteEras: () -> Unit = {},
    onOpenDeveloperStates: () -> Unit = {},
    onBackProgressChanged: (Float) -> Unit = {}
) {
    val context = LocalContext.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var pendingImportReplaceMode by remember { mutableStateOf<Boolean?>(null) }
    var showImportChoiceDialog by remember { mutableStateOf(false) }
    var showCollectrImportDialog by remember { mutableStateOf(false) }
    var collectrUrlInput by remember { mutableStateOf("") }
    var showClearCollectionDialog by remember { mutableStateOf(false) }
    var showDeleteHiResDialog by remember { mutableStateOf(false) }
    var activeSubPage by remember { mutableStateOf<SettingsSubPage?>(null) }
    val appUpdateState by com.example.data.remote.AppUpdateManager.state.collectAsStateWithLifecycle()
    val hiResState by com.example.data.remote.HiResImageManager.state.collectAsStateWithLifecycle()
    val collectrState by com.example.data.remote.CollectrImportManager.state.collectAsStateWithLifecycle()
    val hintPrefs = remember(context) {
        context.getSharedPreferences(com.example.data.local.VaultHintKeys.PREFS_NAME, android.content.Context.MODE_PRIVATE)
    }
    var notificationBannerDismissed by remember {
        mutableStateOf(
            hintPrefs.getBoolean(com.example.data.local.VaultHintKeys.NOTIFICATION_SETUP_BANNER_DISMISSED, false)
        )
    }
    var versionTapCount by remember { mutableIntStateOf(0) }
    var lastVersionTapMs by remember { mutableStateOf(0L) }
    val devHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var moduleToDelete by remember { mutableStateOf<List<com.example.data.local.InstalledModuleMeta>?>(null) }

    val predictiveBackProgress = remember { Animatable(0f) }
    val subPageBackProgress = remember { Animatable(0f) }
    LaunchedEffect(predictiveBackProgress.value) {
        onBackProgressChanged(predictiveBackProgress.value)
    }
    LaunchedEffect(activeSubPage) {
        if (activeSubPage != null) {
            subPageBackProgress.snapTo(0f)
        }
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
    PredictiveBackHandler(enabled = activeSubPage == null) { progressFlow ->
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

    PredictiveBackHandler(enabled = activeSubPage != null) { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                subPageBackProgress.snapTo(backEvent.progress.coerceIn(0f, 1f))
            }
            subPageBackProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 210,
                    easing = androidx.compose.animation.core.FastOutSlowInEasing
                )
            )
            activeSubPage = null
            subPageBackProgress.snapTo(0f)
        } catch (_: CancellationException) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                subPageBackProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = 170,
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

    val exportImagesZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            viewModel.exportCustomImagesZip(context, uri)
        }
    }

    val importImagesZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importCustomImagesZip(context, uri)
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
        val settingsEdgeBackdrop = rememberLayerBackdrop()
        LaunchedEffect(activeSubPage) {
            scrollState.scrollTo(0)
        }
        var viewportBottomY by remember { mutableFloatStateOf(0f) }
        var daneCardBottomY by remember { mutableFloatStateOf(0f) }
        val bottomMarginPx = with(density) { 16.dp.toPx() }
        Box(
            modifier = Modifier
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
        if (activeSubPage != null) {
            val sp = subPageBackProgress.value
            // Lightweight main Settings preview behind the sub-page during predictive back
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = -((1f - sp) * 28.dp.toPx())
                        val scale = 0.96f + (0.04f * sp)
                        scaleX = scale
                        scaleY = scale
                        alpha = 0.65f + (0.35f * sp)
                    }
                    .background(ObsidianBg)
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
                val previewUpdate = appUpdateState.availableUpdate
                if (previewUpdate != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    SettingsCard(
                        containerColor = CyanAccent.copy(alpha = 0.12f),
                        borderColor = CyanAccent.copy(alpha = 0.30f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Wykryto nową wersję aplikacji v${previewUpdate.versionName}",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = com.example.ui.theme.InterFamily
                                    ),
                                    color = TextPrimary
                                )
                                Text(
                                    text = appUpdateState.statusText
                                        ?: "Pobierz najnowszą wersję z GitHub Releases, aby zaktualizować aplikację.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = com.example.ui.theme.InterFamily),
                                    color = TextSecondary
                                )
                            }
                            LiquidGlassWhiteButton(
                                onClick = {},
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(SettingsButtonHeight)
                            ) {
                                Text(
                                    text = if (appUpdateState.isDownloading) "Pobieranie…" else "Pobierz",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.Black.copy(alpha = 0.92f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
                if (!notificationBannerDismissed) {
                    Spacer(modifier = Modifier.height(6.dp))
                    SettingsCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Skonfiguruj wysyłane powiadomienia w ustawieniach powiadomień",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = com.example.ui.theme.InterFamily
                                        ),
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "Dostosuj kategorie powiadomień (aktualizacje kolekcji, moduły, błędy) w ustawieniach systemu.",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = com.example.ui.theme.InterFamily),
                                        color = TextMuted
                                    )
                                }
                                IconButton(
                                    onClick = {},
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Clear,
                                        contentDescription = null,
                                        tint = TextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            LiquidGlassWhiteButton(
                                onClick = {},
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(SettingsButtonHeight)
                            ) {
                                Text(
                                    text = "Ustawienia powiadomień",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.Black.copy(alpha = 0.92f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
                Spacer(modifier = Modifier.height(10.dp))
                SettingsCard {
                    SettingsRow(
                        icon = Icons.AutoMirrored.Filled.List,
                        title = "Sortowanie",
                        subtitle = "Domyślna kolejność kart i produktów.",
                        trailing = {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextMuted, modifier = Modifier.size(20.dp))
                        }
                    )
                    SettingsDivider(startPadding = 48.dp)
                    SettingsRow(
                        icon = Icons.Filled.Refresh,
                        title = "Wycena",
                        subtitle = "Źródło ceny rynkowej.",
                        trailing = {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextMuted, modifier = Modifier.size(20.dp))
                        }
                    )
                    SettingsDivider(startPadding = 48.dp)
                    SettingsRow(
                        icon = VaultIcons.Sparkle,
                        title = "Wygląd",
                        subtitle = "Efekt 3D kart i grafiki hi-res.",
                        trailing = {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextMuted, modifier = Modifier.size(20.dp))
                        }
                    )
                    SettingsDivider(startPadding = 48.dp)
                    SettingsRow(
                        icon = VaultIcons.CloudBackup,
                        title = "Dane i backup",
                        subtitle = "Moduły, kopia zapasowa i import z Collectr.",
                        trailing = {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextMuted, modifier = Modifier.size(20.dp))
                        }
                    )
                }
                if (state.developerModeEnabled) {
                    SectionHeader(title = "Ustawienia dewelopera")
                    SettingsCard {
                        SettingsRow(
                            icon = com.example.ui.theme.VaultIcons.Science,
                            iconTint = TextSecondary,
                            title = "Ustawienia dewelopera",
                            subtitle = "Podpowiedzi, statystyki bazy, wytyczne paczek i narzędzia.",
                            trailing = {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextMuted, modifier = Modifier.size(20.dp))
                            }
                        )
                    }
                }
            }
            Text(
                text = "PokéVault ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                color = TextMuted,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .graphicsLayer {
                        translationX = -((1f - sp) * 28.dp.toPx())
                        alpha = 0.65f + (0.35f * sp)
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .graphicsLayer {
                    if (activeSubPage != null) {
                        val sp = subPageBackProgress.value
                        translationX = sp * size.width
                        shape = RoundedCornerShape((sp * 24f).dp)
                        clip = sp > 0f
                    }
                }
                .background(ObsidianBg)
                .layerBackdrop(settingsEdgeBackdrop)
                .onGloballyPositioned { coords ->
                    viewportBottomY = coords.positionInRoot().y + coords.size.height
                }
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(top = 0.dp, bottom = 84.dp)
        ) {
            FloatingLiquidHeader(
                backdrop = null,
                horizontalPadding = 0.dp,
                showStatusBarScrim = false
            ) {
                Text(
                    text = activeSubPage?.title ?: "Ustawienia",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
    LaunchedEffect(collectrState.lastSummaryMessage, collectrState.lastError) {
        val summary = collectrState.lastSummaryMessage
        val err = collectrState.lastError
        val msg = err ?: summary ?: return@LaunchedEffect
        android.widget.Toast.makeText(
            context,
            msg,
            if (err != null) android.widget.Toast.LENGTH_LONG else android.widget.Toast.LENGTH_SHORT
        ).show()
        com.example.data.remote.CollectrImportManager.clearLastMessages()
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

            // 0a. Powiadomienie o dostępnej aktualizacji aplikacji (GitHub Releases)
            val availableUpdate = appUpdateState.availableUpdate
            if (activeSubPage == null && availableUpdate != null) {
                Spacer(modifier = Modifier.height(6.dp))
                SettingsCard(
                    containerColor = CyanAccent.copy(alpha = 0.12f),
                    borderColor = CyanAccent.copy(alpha = 0.30f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Wykryto nową wersję aplikacji v${availableUpdate.versionName}",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = com.example.ui.theme.InterFamily
                                ),
                                color = TextPrimary
                            )
                            Text(
                                text = appUpdateState.statusText
                                    ?: "Pobierz najnowszą wersję z GitHub Releases, aby zaktualizować aplikację.",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = com.example.ui.theme.InterFamily),
                                color = TextSecondary
                            )
                        }
                        if (appUpdateState.isDownloading) {
                            androidx.compose.material3.LinearProgressIndicator(
                                progress = { appUpdateState.downloadProgress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = CyanAccent,
                                trackColor = Color.White.copy(alpha = 0.12f)
                            )
                        }
                        LiquidGlassWhiteButton(
                            onClick = { viewModel.downloadAppUpdate(context) },
                            enabled = !appUpdateState.isDownloading,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(SettingsButtonHeight)
                                .testTag("settings_download_app_update_button")
                        ) {
                            if (appUpdateState.isDownloading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.Black.copy(alpha = 0.75f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = if (appUpdateState.isDownloading) "Pobieranie…" else "Pobierz",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.Black.copy(alpha = if (!appUpdateState.isDownloading) 0.92f else 0.55f),
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            // 0b. Baner konfiguracji powiadomień przy pierwszym uruchomieniu
            if (activeSubPage == null && !notificationBannerDismissed) {
                Spacer(modifier = Modifier.height(6.dp))
                SettingsCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Skonfiguruj wysyłane powiadomienia w ustawieniach powiadomień",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = com.example.ui.theme.InterFamily
                                    ),
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Dostosuj kategorie powiadomień (aktualizacje kolekcji, moduły, błędy) w ustawieniach systemu.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = com.example.ui.theme.InterFamily),
                                    color = TextMuted
                                )
                            }
                            IconButton(
                                onClick = {
                                    hintPrefs.edit()
                                        .putBoolean(com.example.data.local.VaultHintKeys.NOTIFICATION_SETUP_BANNER_DISMISSED, true)
                                        .apply()
                                    notificationBannerDismissed = true
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Clear,
                                    contentDescription = "Ukryj podpowiedź",
                                    tint = TextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        LiquidGlassWhiteButton(
                            onClick = {
                                hintPrefs.edit()
                                    .putBoolean(com.example.data.local.VaultHintKeys.NOTIFICATION_SETUP_BANNER_DISMISSED, true)
                                    .apply()
                                notificationBannerDismissed = true
                                val notifIntent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching { context.startActivity(notifIntent) }.onFailure {
                                    val fallback = android.content.Intent(
                                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        android.net.Uri.fromParts("package", context.packageName, null)
                                    ).apply {
                                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    runCatching { context.startActivity(fallback) }
                                }
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(SettingsButtonHeight)
                                .testTag("settings_open_notification_settings_button")
                        ) {
                            Text(
                                text = "Ustawienia powiadomień",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.Black.copy(alpha = 0.92f),
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (activeSubPage == null) {
                Spacer(modifier = Modifier.height(10.dp))
                SettingsCard {
                    SettingsRow(
                        icon = Icons.AutoMirrored.Filled.List,
                        title = "Sortowanie",
                        subtitle = "Domyślna kolejność kart i produktów.",
                        onClick = { activeSubPage = SettingsSubPage.SORTING },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        modifier = Modifier.testTag("settings_nav_sorting")
                    )
                    SettingsDivider(startPadding = 48.dp)
                    SettingsRow(
                        icon = Icons.Filled.Refresh,
                        title = "Wycena",
                        subtitle = "Źródło ceny rynkowej.",
                        onClick = { activeSubPage = SettingsSubPage.PRICING },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        modifier = Modifier.testTag("settings_nav_pricing")
                    )
                    SettingsDivider(startPadding = 48.dp)
                    SettingsRow(
                        icon = VaultIcons.Sparkle,
                        title = "Wygląd",
                        subtitle = "Efekt 3D kart i grafiki hi-res.",
                        onClick = { activeSubPage = SettingsSubPage.APPEARANCE },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        modifier = Modifier.testTag("settings_nav_appearance")
                    )
                    SettingsDivider(startPadding = 48.dp)
                    SettingsRow(
                        icon = VaultIcons.CloudBackup,
                        title = "Dane i backup",
                        subtitle = "Moduły, kopia zapasowa i import z Collectr.",
                        onClick = { activeSubPage = SettingsSubPage.DATA_BACKUP },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        modifier = Modifier.testTag("settings_nav_data_backup")
                    )
                }
            }

            // 1. Domyślne sortowanie
            var showCollectionSortMenu by remember { mutableStateOf(false) }
            var showCollectionSealedSortMenu by remember { mutableStateOf(false) }
            var showSetCardsSortMenu by remember { mutableStateOf(false) }
            var showSetSealedSortMenu by remember { mutableStateOf(false) }
            if (activeSubPage == SettingsSubPage.SORTING) {
            SectionHeader(
                title = "Domyślne sortowanie",
                topPadding = 10.dp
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
                                                color = if (state.defaultCollectionSort == option) TextPrimary else Color.White.copy(alpha = 0.86f)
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
                                                color = if (state.defaultSetCardsSort == option) TextPrimary else Color.White.copy(alpha = 0.86f)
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
                                                color = if (state.defaultCollectionSealedSort == option) TextPrimary else Color.White.copy(alpha = 0.86f)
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
                                                color = if (state.defaultSetSealedSort == option) TextPrimary else Color.White.copy(alpha = 0.86f)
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
            }

            // 3. Wycena
            if (activeSubPage == SettingsSubPage.PRICING) {
            SectionHeader(title = "Wycena", topPadding = 10.dp)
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
                            text = "Źródło ceny rynkowej",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = TextPrimary
                        )
                        Text(
                            text = if (state.priceSourceMode == com.example.domain.model.MarketPriceSource.TCGPLAYER) {
                                "Ceny z TCGplayer (USD → PLN)."
                            } else {
                                "Ceny z Cardmarket (EUR → PLN)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    LiquidGlassIconButton(
                        icon = Icons.Filled.Refresh,
                        contentDescription = "Aktualizuj ceny całej kolekcji",
                        onClick = { viewModel.syncPricesNow(context) },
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
                    val sources = com.example.domain.model.MarketPriceSource.entries
                    LiquidSegmentedControl(
                        options = sources.map { it.label },
                        selectedIndex = sources.indexOf(state.priceSourceMode).coerceAtLeast(0),
                        onSelect = { idx -> viewModel.setPriceSourceMode(sources[idx]) },
                        optionTestTags = sources.map { "settings_price_source_${it.name.lowercase()}" },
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

                SettingsDivider()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Waluta wyświetlania",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = TextPrimary
                        )
                        Text(
                            text = "Przełącz między cenami w PLN i EUR.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    val currencies = listOf("PLN", "EUR")
                    LiquidSegmentedControl(
                        options = currencies,
                        selectedIndex = if (state.displayCurrency == "EUR") 1 else 0,
                        onSelect = { idx -> viewModel.setDisplayCurrency(currencies[idx]) },
                        height = 38.dp
                    )
                }
            }
            }

            // 3b. Wygląd i grafiki (Efekt 3D kart + Hi-res)
            if (activeSubPage == SettingsSubPage.APPEARANCE) {
            SectionHeader(title = "Wygląd i grafiki", topPadding = 10.dp)
            SettingsCard {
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
                            text = "Efekt 3D kart",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Medium,
                                fontFamily = com.example.ui.theme.InterFamily
                            ),
                            color = TextPrimary
                        )
                        Text(
                            text = "Interaktywny podgląd 3D kart reagujący na ruch telefonu.",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = com.example.ui.theme.InterFamily),
                            color = TextMuted
                        )
                    }
                    val gyroToggleBackdrop = rememberCanvasBackdrop { drawRect(VaultSurface) }
                    val hasHiRes = hiResState.totalCount > 0
                    Box(
                        modifier = Modifier.graphicsLayer {
                            scaleX = 0.80f
                            scaleY = 0.80f
                            alpha = if (hasHiRes) 1f else 0.45f
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)
                        }
                    ) {
                        LiquidToggle(
                            checked = state.gyroCardTiltEnabled && hasHiRes,
                            onCheckedChange = { enable ->
                                if (hasHiRes) {
                                    viewModel.setGyroCardTiltEnabled(enable)
                                }
                            },
                            backdrop = gyroToggleBackdrop,
                            modifier = Modifier.testTag("settings_gyro_card_tilt_toggle")
                        )
                        if (!hasHiRes) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clickable(
                                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        android.widget.Toast.makeText(
                                            context,
                                            "Najpierw pobierz grafiki w wysokiej rozdzielczości.",
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }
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
                    val sizeMb = hiResState.totalBytes / (1024.0 * 1024.0)
                    val sizeLabel = String.format(java.util.Locale.US, "%.1f MB", sizeMb)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Grafiki w wysokiej rozdzielczości",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Medium,
                                fontFamily = com.example.ui.theme.InterFamily
                            ),
                            color = TextPrimary
                        )
                        Text(
                            text = hiResState.progressMessage
                                ?: if (hiResState.totalCount > 0) {
                                    "Pobrano: ${hiResState.totalCount} grafik ($sizeLabel)."
                                } else {
                                    "Lepsza jakość grafik dla kart i produktów w kolekcji."
                                },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = com.example.ui.theme.InterFamily),
                            color = TextMuted
                        )
                    }
                    if (hiResState.isDownloading) {
                        androidx.compose.material3.LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = CyanAccent,
                            trackColor = Color.White.copy(alpha = 0.12f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiquidGlassWhiteButton(
                            onClick = { viewModel.downloadHiResForCollection(context) },
                            enabled = !hiResState.isDownloading && !state.isBusy,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(SettingsButtonHeight)
                                .testTag("settings_hires_download_button")
                        ) {
                            Text(
                                text = if (hiResState.isDownloading) "Pobieranie…" else "Pobierz",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.Black.copy(alpha = if (!hiResState.isDownloading && !state.isBusy) 0.92f else 0.45f),
                                maxLines = 1
                            )
                        }
                        if (hiResState.totalCount > 0) {
                            SecondaryActionButton(
                                text = "Usuń",
                                enabled = !hiResState.isDownloading && !state.isBusy,
                                onClick = { showDeleteHiResDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_hires_delete_button")
                            )
                        }
                    }
                }
            }
            }

            // 3. Dane (dropdown tylko dla zainstalowanych er; Katalogi i import zawsze widoczne)
            if (activeSubPage == SettingsSubPage.DATA_BACKUP) {
            SectionHeader(title = "Dane", topPadding = 10.dp)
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
                        text = "Pobierz katalogi online lub dodaj własne pliki .zip.",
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

                SettingsDivider()

                var imagesBackupExpanded by remember { mutableStateOf(false) }
                SettingsRow(
                    icon = VaultIcons.CloudBackup,
                    title = "Własne obrazki (ZIP)",
                    subtitle = "Eksportuj lub przywróć lokalne zdjęcia kart i produktów.",
                    onClick = { imagesBackupExpanded = !imagesBackupExpanded },
                    trailing = {
                        Icon(
                            imageVector = if (imagesBackupExpanded) {
                                Icons.Filled.KeyboardArrowUp
                            } else {
                                Icons.Filled.KeyboardArrowDown
                            },
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    modifier = Modifier.testTag("settings_images_backup_toggle")
                )
                androidx.compose.animation.AnimatedVisibility(
                    visible = imagesBackupExpanded,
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
                                enabled = !state.isBusy && hiResState.totalCount > 0,
                                onClick = {
                                    val dateStamp = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                                    exportImagesZipLauncher.launch("pokevault_images_$dateStamp.zip")
                                },
                                modifier = Modifier.weight(1f)
                            )
                            SecondaryActionButton(
                                text = "Import",
                                icon = Icons.Filled.KeyboardArrowDown,
                                enabled = !state.isBusy,
                                onClick = {
                                    importImagesZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                SettingsDivider()

                SettingsRow(
                    icon = VaultIcons.Download,
                    title = "Import z Collectr",
                    subtitle = if (collectrState.isRunning) {
                        collectrState.statusText ?: "Importowanie z Collectr…"
                    } else {
                        "Zaimportuj kolekcję z publicznego linku profilu Collectr."
                    },
                    onClick = {
                        if (!collectrState.isRunning) {
                            showCollectrImportDialog = true
                        }
                    },
                    trailing = {
                        if (collectrState.isRunning) {
                            CircularProgressIndicator(
                                color = CyanAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    modifier = Modifier.testTag("settings_collectr_import_row")
                )
            }

            // Zarządzanie danymi (przeniesione do Dane i backup)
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
            }

            // 6. Ustawienia dewelopera (ukryte za 5× tapnięciem na numer wersji)
            if (activeSubPage == null && state.developerModeEnabled) {
                SectionHeader(title = "Ustawienia dewelopera")
                SettingsCard {
                    SettingsRow(
                        icon = com.example.ui.theme.VaultIcons.Science,
                        iconTint = TextSecondary,
                        title = "Ustawienia dewelopera",
                        subtitle = "Podpowiedzi, statystyki bazy, wytyczne paczek i narzędzia.",
                        onClick = { if (!state.isBusy) onOpenDeveloperStates() },
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        modifier = Modifier.testTag("settings_dev_reset_hidden_states")
                    )
                }
            }
        }
        com.example.ui.components.VaultEdgeOledScrims(
            showTop = scrollState.canScrollBackward,
            showBottom = scrollState.canScrollForward,
            backdrop = settingsEdgeBackdrop
        )
        if (activeSubPage == null) {
            Text(
                text = "PokéVault ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                color = TextMuted,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null
                    ) {
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastVersionTapMs > 1500L) {
                            versionTapCount = 1
                        } else {
                            versionTapCount++
                        }
                        lastVersionTapMs = now
                        if (versionTapCount >= 5) {
                            versionTapCount = 0
                            devHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.toggleDeveloperMode()
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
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
                    "Usunie wszystkie pobrane lokalnie grafiki w wysokiej rozdzielczości i przywróci domyślne grafiki z modułów.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                VaultDialogDestructiveButton(
                    text = "Usuń",
                    onClick = {
                        showDeleteHiResDialog = false
                        viewModel.deleteAllHiResImages(context)
                    }
                )
            },
            dismissButton = {
                VaultDialogCancelButton(onClick = { showDeleteHiResDialog = false })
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

    if (showCollectrImportDialog) {
        AlertDialog(
            onDismissRequest = { showCollectrImportDialog = false },
            shape = VaultDialogShape,
            containerColor = VaultSurfaceElevated,
            tonalElevation = 0.dp,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Import z Collectr", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Wklej publiczny link do profilu Collectr.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = collectrUrlInput,
                        onValueChange = { collectrUrlInput = it },
                        placeholder = {
                            Text(
                                text = "https://app.getcollectr.com/showcase/profile/…",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = VaultSurface,
                            unfocusedContainerColor = VaultSurface,
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = VaultBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                VaultDialogPrimaryButton(
                    text = "Importuj",
                    onClick = {
                        val trimmed = collectrUrlInput.trim()
                        if (trimmed.isNotEmpty()) {
                            showCollectrImportDialog = false
                            viewModel.startCollectrImport(context, trimmed)
                        }
                    }
                )
            },
            dismissButton = {
                VaultDialogCancelButton(onClick = { showCollectrImportDialog = false })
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


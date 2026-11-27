package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.view.MotionEvent
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import com.example.ui.theme.VaultIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.CardVariant
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.DisplayCurrency
import com.example.domain.model.ScoredOcrCandidate
import com.example.domain.model.availableVariants
import com.example.domain.model.priceEurForVariant
import com.example.scanner.CameraScannerAnalyzer
import com.example.scanner.CardOcrParser
import com.example.scanner.NormalizedCardFrame
import com.example.scanner.OcrObservedLine
import com.example.scanner.OcrTitleScript
import com.example.ui.components.AddOrEditCardSheet
import com.example.ui.components.CardArtwork
import com.example.ui.components.VaultTopHeader
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.ReverseHoloViolet
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VaultBorder
import com.example.ui.theme.VaultSurface
import com.example.ui.theme.VaultSurfaceElevated
import com.example.ui.util.Formatters
import java.util.concurrent.Executors
import kotlin.math.roundToInt

@Composable
fun ScannerScreen(
    viewModel: ScannerViewModel,
    onNavigateToSettings: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAskedPermission by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAskedPermission = true
        hasCameraPermission = granted
    }

    // Refresh permission state when returning from system Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val activity = context as? Activity
    val shouldShowRationale = activity?.let {
        ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA)
    } ?: false
    val permanentlyDenied = !hasCameraPermission && hasAskedPermission && !shouldShowRationale

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultTopHeader(
            title = "Skaner",
            subtitle = "Automatyczne skanowanie kart",
            extraAction = if (hasCameraPermission) {
                {
                    IconButton(
                        onClick = viewModel::toggleTorch,
                        modifier = Modifier
                            .size(48.dp)
                            .border(
                                1.dp,
                                if (state.torchEnabled) CyanAccent else VaultBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .background(
                                if (state.torchEnabled) CyanAccent.copy(alpha = 0.14f) else VaultSurface,
                                RoundedCornerShape(10.dp)
                            )
                            .testTag("scanner_torch_button")
                    ) {
                        Icon(
                            imageVector = if (state.torchEnabled) VaultIcons.FlashOn else VaultIcons.FlashOff,
                            contentDescription = "Latarka",
                            tint = if (state.torchEnabled) CyanAccent else TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
                null
            },
            onOpenSettings = onNavigateToSettings
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (!hasCameraPermission) {
                CameraPermissionView(
                    permanentlyDenied = permanentlyDenied,
                    onRequestPermission = {
                        hasAskedPermission = true
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onOpenAppSettings = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                        context.startActivity(intent)
                    }
                )
            } else {
                LiveCameraScannerBody(
                    state = state,
                    onSetAutoAdd = viewModel::setAutoAddMode,
                    onOcrObservedLines = viewModel::onOcrObservedLines,
                    onUndoAutoAdd = viewModel::undoLastAutoAdd,
                    onChangeAutoAddedVariant = viewModel::changeLastAutoAddedVariant
                )
            }
        }
    }

    if (state.ambiguousCandidates.isNotEmpty()) {
        AmbiguousOcrCandidatesSheet(
            candidates = state.ambiguousCandidates,
            reason = state.ambiguousReason,
            eurPlnRate = state.eurPlnRate,
            priceType = state.cardmarketPriceType,
            currency = state.preferredCurrency,
            onSelectCandidate = viewModel::selectAmbiguousCandidate,
            onDismiss = viewModel::dismissAmbiguousCandidates
        )
    }

    val candidate = state.matchedCandidate
    if (candidate != null) {
        AddOrEditCardSheet(
            card = candidate.card,
            eurPlnRate = state.eurPlnRate,
            priceType = state.cardmarketPriceType,
            title = "Potwierdź zeskanowaną kartę",
            showLanguageBadge = state.enabledLanguages.size > 1,
            onDismiss = viewModel::dismissMatch,
            onConfirm = { variant, condition, qty, pricePln ->
                viewModel.confirmMatchedCard(candidate.card, variant, condition, qty, pricePln)
            }
        )
    }
}

@Composable
private fun CameraPermissionView(
    permanentlyDenied: Boolean,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .padding(bottom = 100.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = VaultSurfaceElevated,
            border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.5f)),
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = VaultIcons.CameraAlt,
                    contentDescription = null,
                    tint = CyanAccent,
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = stringResource(R.string.scanner_permission_title),
            style = MaterialTheme.typography.headlineSmall,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = if (permanentlyDenied) {
                "Dostęp do aparatu został trwale zablokowany. Przejdź do ustawień systemowych aplikacji PokéVault i włącz uprawnienie Aparat."
            } else {
                stringResource(R.string.scanner_permission_rationale)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        if (permanentlyDenied) {
            Button(
                onClick = onOpenAppSettings,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanAccent,
                    contentColor = ObsidianBg
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("scanner_open_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.scanner_permission_settings))
            }
        } else {
            Button(
                onClick = onRequestPermission,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanAccent,
                    contentColor = ObsidianBg
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("scanner_grant_permission_button")
            ) {
                Text(stringResource(R.string.scanner_permission_grant))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveCameraScannerBody(
    state: ScannerUiState,
    onSetAutoAdd: (Boolean) -> Unit,
    onOcrObservedLines: (List<OcrObservedLine>) -> Unit,
    onUndoAutoAdd: () -> Unit,
    onChangeAutoAddedVariant: (CardVariant) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember(cameraExecutor, onOcrObservedLines) {
        CameraScannerAnalyzer(
            processingExecutor = cameraExecutor,
            onObservedLines = onOcrObservedLines
        )
    }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    LaunchedEffect(boundCamera) {
        previewView.setOnTouchListener { view, event ->
            if (event.action == MotionEvent.ACTION_UP) {
                val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                val action = FocusMeteringAction.Builder(point).build()
                boundCamera?.cameraControl?.startFocusAndMetering(action)
                view.performClick()
            }
            true
        }
    }

    LaunchedEffect(state.torchEnabled, boundCamera) {
        runCatching {
            if (boundCamera?.cameraInfo?.hasFlashUnit() == true) {
                boundCamera?.cameraControl?.enableTorch(state.torchEnabled)
            }
        }
    }

    LaunchedEffect(state.enabledLanguages, analyzer) {
        analyzer.updateEnabledLanguages(state.enabledLanguages)
    }

    DisposableEffect(lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            runCatching {
                val cameraProvider = cameraProviderFuture.get()
                val resolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            android.util.Size(1280, 720),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

                val preview = Preview.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                val imageAnalysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also {
                        it.setAnalyzer(cameraExecutor, analyzer)
                    }

                cameraProvider.unbindAll()
                boundCamera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageAnalysis
                )
            }.onFailure { err ->
                cameraError = err.localizedMessage ?: "Nie udało się uruchomić podglądu CameraX"
            }
        }
        cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))

        onDispose {
            runCatching {
                if (cameraProviderFuture.isDone) {
                    cameraProviderFuture.get().unbindAll()
                }
            }
            analyzer.close()
            cameraExecutor.shutdown()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (cameraError == null) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBg)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Podgląd kamery niedostępny na tym urządzeniu (${cameraError}).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Subtle 2.5 : 3.5 card reticle overlay with Title & Number ROI guides
        CardViewfinderOverlay(
            isLocked = state.matchedCandidate != null,
            isTitleDetected = state.isTitleZoneDetected,
            isNumberDetected = state.isNumberZoneDetected,
            showHint = state.autoAddedBanner == null,
            onFrameMeasured = analyzer::updateCardFrame,
            modifier = Modifier.fillMaxSize()
        )

        // Compact Auto-Add switch + aligned status pill directly underneath
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .width(IntrinsicSize.Max)
                .widthIn(max = 280.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val autoAddAccent = if (state.autoAddMode) ProfitEmerald else TextMuted
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ObsidianBg.copy(alpha = 0.78f),
                border = BorderStroke(
                    1.dp,
                    if (state.autoAddMode) ProfitEmerald.copy(alpha = 0.65f) else VaultBorder
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = VaultIcons.Bolt,
                        contentDescription = null,
                        tint = autoAddAccent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Auto-Add",
                        style = MaterialTheme.typography.labelLarge,
                        color = autoAddAccent,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Switch(
                        checked = state.autoAddMode,
                        onCheckedChange = onSetAutoAdd,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianBg,
                            checkedTrackColor = ProfitEmerald,
                            uncheckedThumbColor = TextMuted,
                            uncheckedTrackColor = VaultSurface,
                            uncheckedBorderColor = VaultBorder
                        ),
                        modifier = Modifier.testTag("scanner_autoadd_switch")
                    )
                }
            }

            val liveReadout = state.liveDetectedNumber.orEmpty()
            val scriptTag = when (state.detectedTitleScript) {
                OcrTitleScript.JAPANESE -> "JP"
                OcrTitleScript.CHINESE -> "ZH"
                OcrTitleScript.LATIN -> "EN"
                OcrTitleScript.NONE -> null
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ObsidianBg.copy(alpha = 0.74f),
                border = BorderStroke(
                    1.dp,
                    if (state.autoAddMode) ProfitEmerald.copy(alpha = 0.40f) else VaultBorder.copy(alpha = 0.75f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.hudStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.autoAddMode) ProfitEmerald.copy(alpha = 0.92f) else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (state.enabledLanguages.size > 1 && scriptTag != null && state.isTitleZoneDetected) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = CyanAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.42f))
                        ) {
                            Text(
                                text = scriptTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanAccent,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (liveReadout.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = liveReadout,
                            style = TabularNumberStyle.copy(
                                fontSize = MaterialTheme.typography.labelMedium.fontSize,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ProfitEmerald,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Floating Auto-Add COFNIJ + variant switcher banner above the floating navigation bar
        val autoAdded = state.autoAddedBanner
        if (autoAdded != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = VaultSurface.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, ProfitEmerald),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 104.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Dodano +1 · ${autoAdded.cardName}",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${autoAdded.displayNumber} · ${autoAdded.variantLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ProfitEmerald
                            )
                        }
                        TextButton(
                            onClick = onUndoAutoAdd,
                            modifier = Modifier.testTag("scanner_undo_button")
                        ) {
                            Text(
                                text = stringResource(R.string.scanner_undo),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = CyanAccent
                            )
                        }
                    }

                    if (autoAdded.availableVariants.size > 1) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            autoAdded.availableVariants.forEach { variant ->
                                val selected = variant == autoAdded.currentVariant
                                FilterChip(
                                    selected = selected,
                                    onClick = { onChangeAutoAddedVariant(variant) },
                                    label = {
                                        Text(
                                            text = variant.labelPl,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ProfitEmerald.copy(alpha = 0.18f),
                                        selectedLabelColor = ProfitEmerald,
                                        containerColor = VaultSurfaceElevated,
                                        labelColor = if (variant == CardVariant.REVERSE_HOLO) ReverseHoloViolet else TextSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = if (variant == CardVariant.REVERSE_HOLO) {
                                            ReverseHoloViolet.copy(alpha = 0.45f)
                                        } else {
                                            VaultBorder
                                        },
                                        selectedBorderColor = ProfitEmerald
                                    ),
                                    modifier = Modifier.testTag("scanner_autoadd_variant_${variant.name}")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AmbiguousOcrCandidatesSheet(
    candidates: List<ScoredOcrCandidate>,
    reason: String?,
    eurPlnRate: Double,
    priceType: CardmarketPriceType,
    currency: DisplayCurrency,
    onSelectCandidate: (ScoredOcrCandidate) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = VaultSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Wybierz zeskanowaną kartę",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    if (!reason.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("scanner_ambiguous_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Zamknij",
                        tint = TextSecondary
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                candidates.forEach { scored ->
                    val card = scored.card
                    val defaultVariant = card.availableVariants().first()
                    val priceEur = card.priceEurForVariant(defaultVariant, priceType)
                    val displayPrice = if (currency == DisplayCurrency.PLN) priceEur * eurPlnRate else priceEur

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = VaultSurfaceElevated,
                        border = BorderStroke(1.dp, VaultBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectCandidate(scored) }
                            .testTag("scanner_ambiguous_candidate_${card.cardId}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CardArtwork(
                                card = card,
                                modifier = Modifier.width(50.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = card.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${card.setName} · ${card.displayNumber}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (card.rarity.isNotBlank() && card.rarity != "Unknown") {
                                        Text(
                                            text = card.rarity,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (card.hasReverse) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = VaultSurface,
                                            border = BorderStroke(1.dp, ReverseHoloViolet.copy(alpha = 0.5f))
                                        ) {
                                            Text(
                                                text = "Reverse Holo",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ReverseHoloViolet,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (priceEur > 0.0) {
                                        Formatters.formatMoney(displayPrice, currency)
                                    } else {
                                        "—"
                                    },
                                    style = TabularNumberStyle.copy(
                                        fontSize = MaterialTheme.typography.labelLarge.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = if (priceEur > 0.0) CyanAccent else TextMuted
                                )
                                Text(
                                    text = priceType.shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardViewfinderOverlay(
    isLocked: Boolean,
    isTitleDetected: Boolean,
    isNumberDetected: Boolean,
    showHint: Boolean,
    onFrameMeasured: (NormalizedCardFrame) -> Unit,
    modifier: Modifier = Modifier
) {
    val frameLineAlpha by animateFloatAsState(
        targetValue = when {
            isLocked -> 0.78f
            isTitleDetected || isNumberDetected -> 0.56f
            else -> 0.42f
        },
        animationSpec = tween(durationMillis = 180),
        label = "frameLineAlpha"
    )

    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier) {
        val totalW = with(density) { maxWidth.toPx() }
        val totalH = with(density) { maxHeight.toPx() }
        val topSafePx = with(density) { 104.dp.toPx() }
        val bottomSafePx = with(density) { 108.dp.toPx() }
        val usableH = (totalH - topSafePx - bottomSafePx).coerceAtLeast(totalH * 0.5f)

        val maxCardWidth = totalW * 0.68f
        val maxCardHeight = usableH * 0.82f
        val cardAspect = 2.5f / 3.5f

        val frameW: Float
        val frameH: Float
        if (maxCardWidth / cardAspect <= maxCardHeight) {
            frameW = maxCardWidth
            frameH = maxCardWidth / cardAspect
        } else {
            frameH = maxCardHeight
            frameW = maxCardHeight * cardAspect
        }

        val left = (totalW - frameW) / 2f
        val top = topSafePx + ((usableH - frameH) / 2f).coerceAtLeast(0f)
        val right = left + frameW
        val bottom = top + frameH

        LaunchedEffect(left, top, right, bottom, totalW, totalH) {
            if (totalW > 0f && totalH > 0f) {
                onFrameMeasured(
                    NormalizedCardFrame(
                        left = (left / totalW).coerceIn(0f, 1f),
                        top = (top / totalH).coerceIn(0f, 1f),
                        right = (right / totalW).coerceIn(0f, 1f),
                        bottom = (bottom / totalH).coerceIn(0f, 1f),
                        viewportWidth = totalW,
                        viewportHeight = totalH
                    )
                )
            }
        }

        val cornerRadiusPx = with(density) { 14.dp.toPx() }
        val hudStrokePx = with(density) { 1.15.dp.toPx() }
        val hintGapPx = with(density) { 14.dp.toPx() }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        ) {
            // Subtle dim scrim outside the card area
            drawRect(color = Color.Black.copy(alpha = 0.42f))

            drawRoundRect(
                color = Color.Transparent,
                topLeft = Offset(left, top),
                size = Size(frameW, frameH),
                cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
                blendMode = BlendMode.Clear
            )

            // Main card outline only (OCR ROI regions stay invisible in HUD)
            drawRoundRect(
                color = Color.White.copy(alpha = frameLineAlpha),
                topLeft = Offset(left, top),
                size = Size(frameW, frameH),
                cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
                style = Stroke(
                    width = hudStrokePx,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }

        if (showHint && (bottom + hintGapPx + with(density) { 20.dp.toPx() }) < (totalH - bottomSafePx + with(density) { 16.dp.toPx() })) {
            Text(
                text = "Wyrównaj kartę w ramce i unikaj odblasków",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.74f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(0, (bottom + hintGapPx).roundToInt()) }
                    .padding(horizontal = 24.dp)
            )
        }
    }
}

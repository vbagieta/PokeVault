package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.RectF
import android.view.ViewGroup
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import java.util.concurrent.TimeUnit
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.scanner.ScannerPhotoProcessor
import com.example.scanner.ScoredCardMatch
import com.example.ui.components.CardArtwork
import com.example.ui.components.SetCardDetailSheet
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
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    viewModel: ScannerViewModel,
    onBack: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onBackProgressChanged: (Float) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var torchEnabled by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var frozenBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isCapturing by remember { mutableStateOf(false) }
    var isCameraStopped by remember { mutableStateOf(false) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var backFrozenBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val predictiveBackProgress = remember { Animatable(0f) }
    LaunchedEffect(predictiveBackProgress.value) {
        onBackProgressChanged(predictiveBackProgress.value)
    }
    DisposableEffect(Unit) {
        onDispose {
            onBackProgressChanged(0f)
            backFrozenBitmap?.recycle()
            backFrozenBitmap = null
        }
    }
    PredictiveBackHandler(enabled = state.inspectedCard == null) { progressFlow ->
        var capturedForBack: Bitmap? = null
        try {
            if (frozenBitmap == null && backFrozenBitmap == null) {
                capturedForBack = runCatching { previewViewRef?.bitmap }.getOrNull()
                if (capturedForBack != null) {
                    backFrozenBitmap = capturedForBack
                }
            }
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
                backFrozenBitmap = null
                capturedForBack?.recycle()
            }
        }
    }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    val lastFrameNormalizedRef = remember { AtomicReference<RectF?>(null) }

    LaunchedEffect(focusTapOffset) {
        if (focusTapOffset != null) {
            kotlinx.coroutines.delay(900L)
            focusTapOffset = null
        }
    }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val captureBgExecutor = remember { Executors.newSingleThreadExecutor() }

    val isAnalyzingVisual = isCapturing || state.isAnalyzing
    val isCameraPaused = isCameraStopped ||
        state.topMatches.isNotEmpty() ||
        state.inspectedCard != null

    fun resumeCamera(clearErrorMessage: Boolean = true) {
        val old = frozenBitmap
        frozenBitmap = null
        isCapturing = false
        isCameraStopped = false
        old?.recycle()
        if (clearErrorMessage) {
            viewModel.clearError()
        }
    }

    // Automatically resume camera right away when recognition fails, keeping the top error banner briefly
    LaunchedEffect(state.errorMessage, state.isAnalyzing) {
        if (!state.isAnalyzing && state.errorMessage != null && (frozenBitmap != null || isCameraStopped)) {
            resumeCamera(clearErrorMessage = false)
            kotlinx.coroutines.delay(3500L)
            viewModel.clearError()
        }
    }

    // Bind / unbind CameraX strictly based on isCameraPaused so camera stops immediately after capture
    LaunchedEffect(hasCameraPermission, isCameraPaused, previewViewRef) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            runCatching {
                val cameraProvider = cameraProviderFuture.get()
                if (!hasCameraPermission || isCameraPaused) {
                    cameraProvider.unbindAll()
                    boundCamera = null
                    return@addListener
                }
                val pv = previewViewRef ?: return@addListener
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = pv.surfaceProvider
                }
                cameraProvider.unbindAll()
                val viewPort = pv.viewPort
                val camera = if (viewPort != null) {
                    val useCaseGroup = UseCaseGroup.Builder()
                        .setViewPort(viewPort)
                        .addUseCase(preview)
                        .addUseCase(imageCapture)
                        .build()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        useCaseGroup
                    )
                } else {
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageCapture
                    )
                }
                boundCamera = camera
                camera.cameraControl.enableTorch(torchEnabled)
            }
        }, mainExecutor)
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                ProcessCameraProvider.getInstance(context).get().unbindAll()
            }
            captureBgExecutor.shutdown()
            frozenBitmap?.recycle()
            frozenBitmap = null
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
    ) {
        // Header matching the screenshot design
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(44.dp)
                    .border(1.dp, VaultBorder, RoundedCornerShape(10.dp))
                    .background(VaultSurface, RoundedCornerShape(10.dp))
                    .testTag("scanner_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Wróć",
                    tint = TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Skaner",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                Text(
                    text = "Skanowanie kart",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        torchEnabled = !torchEnabled
                        boundCamera?.cameraControl?.enableTorch(torchEnabled)
                    },
                    enabled = hasCameraPermission && !isCameraPaused,
                    modifier = Modifier
                        .size(48.dp)
                        .border(
                            1.dp,
                            if (torchEnabled) CyanAccent else VaultBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .background(
                            if (torchEnabled) CyanAccent.copy(alpha = 0.14f) else VaultSurface,
                            RoundedCornerShape(10.dp)
                        )
                        .testTag("scanner_torch_button")
                ) {
                    Icon(
                        imageVector = if (torchEnabled) VaultIcons.FlashOn else VaultIcons.FlashOff,
                        contentDescription = if (torchEnabled) "Wyłącz latarkę" else "Włącz latarkę",
                        tint = if (torchEnabled) CyanAccent else TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = onNavigateToSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .border(1.dp, VaultBorder, RoundedCornerShape(10.dp))
                        .background(VaultSurface, RoundedCornerShape(10.dp))
                        .testTag("scanner_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Ustawienia",
                        tint = TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Main camera / viewfinder area
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black)
                .pointerInput(hasCameraPermission, isCameraPaused) {
                    detectTapGestures { offset ->
                        val pv = previewViewRef ?: return@detectTapGestures
                        val cam = boundCamera ?: return@detectTapGestures
                        if (!hasCameraPermission || isCameraPaused) return@detectTapGestures
                        focusTapOffset = offset
                        runCatching {
                            val point = pv.meteringPointFactory.createPoint(offset.x, offset.y)
                            val action = FocusMeteringAction.Builder(
                                point,
                                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                            )
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            cam.cameraControl.startFocusAndMetering(action)
                        }
                    }
                }
        ) {
            if (hasCameraPermission) {
                // Live camera preview (stopped & unbound while frozen)
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            previewViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Frozen captured photo shown while camera is stopped or during predictive back
                val frozen = frozenBitmap ?: backFrozenBitmap
                if (frozen != null && !frozen.isRecycled) {
                    Image(
                        bitmap = frozen.asImageBitmap(),
                        contentDescription = "Zrobione zdjęcie karty",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Clean rounded-rectangle card outline + smooth flowing iridescent gradient animation
                ScannerViewfinderOverlay(
                    isAnalyzing = isAnalyzingVisual,
                    onFrameComputed = { rect -> lastFrameNormalizedRef.set(rect) },
                    modifier = Modifier.fillMaxSize()
                )

                // Tap-to-focus ring indicator
                val tapOffset = focusTapOffset
                if (tapOffset != null && !isCameraPaused) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.85f),
                            radius = 28.dp.toPx(),
                            center = tapOffset,
                            style = Stroke(width = 1.8.dp.toPx())
                        )
                    }
                }

                // Top status banners (error or background indexing)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val errorMsg = state.errorMessage
                    if (errorMsg != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = VaultSurface.copy(alpha = 0.94f),
                            border = BorderStroke(1.dp, LossCoral.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = errorMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }

                    if (state.indexingProgress != null) {
                        val (done, total) = state.indexingProgress!!
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Black.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 1.5.dp,
                                    color = CyanAccent
                                )
                                Text(
                                    text = "Indeksowanie grafik $done/$total",
                                    style = TabularNumberStyle.copy(fontSize = 11.sp),
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }

                // Bottom hint + Capture button (always ready immediately after failed scan)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = if (isAnalyzingVisual) {
                            "Analizowanie karty…"
                        } else {
                            "Wyrównaj kartę w ramce i unikaj odblasków"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )

                    // Minimalist circular shutter button (no camera icon)
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .border(3.dp, Color.White, CircleShape)
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(if (isAnalyzingVisual) TextMuted else Color.White)
                            .clickable(enabled = !isAnalyzingVisual && frozenBitmap == null) {
                                viewModel.clearError()
                                // Freeze preview instantly (0ms) and start scanning animation
                                isCapturing = true
                                previewViewRef?.bitmap?.let { instantShot ->
                                    frozenBitmap = instantShot
                                }
                                imageCapture.takePicture(
                                    captureBgExecutor,
                                    object : ImageCapture.OnImageCapturedCallback() {
                                        override fun onCaptureSuccess(image: ImageProxy) {
                                            // Decode & rotate JPEG completely off the Main Thread so animation stays 60-120fps
                                            val viewportBitmap = try {
                                                ScannerPhotoProcessor.imageProxyToViewportBitmap(image)
                                            } finally {
                                                image.close()
                                            }
                                            mainExecutor.execute {
                                                isCapturing = false
                                                isCameraStopped = true
                                                if (viewportBitmap != null) {
                                                    val prev = frozenBitmap
                                                    frozenBitmap = viewportBitmap
                                                    if (prev !== viewportBitmap) prev?.recycle()
                                                    viewModel.analyzeViewportPhoto(
                                                        viewportBitmap = viewportBitmap,
                                                        frameNormalized = lastFrameNormalizedRef.get()
                                                    )
                                                } else {
                                                    val fallback = frozenBitmap
                                                    if (fallback != null && !fallback.isRecycled) {
                                                        viewModel.analyzeViewportPhoto(
                                                            viewportBitmap = fallback,
                                                            frameNormalized = lastFrameNormalizedRef.get()
                                                        )
                                                    } else {
                                                        resumeCamera()
                                                    }
                                                }
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            mainExecutor.execute {
                                                isCapturing = false
                                                val fallback = frozenBitmap
                                                if (fallback != null && !fallback.isRecycled) {
                                                    isCameraStopped = true
                                                    viewModel.analyzeViewportPhoto(
                                                        viewportBitmap = fallback,
                                                        frameNormalized = lastFrameNormalizedRef.get()
                                                    )
                                                } else {
                                                    resumeCamera()
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                            .testTag("scanner_capture_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isAnalyzingVisual) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp,
                                color = ObsidianBg
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ObsidianBg)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = VaultIcons.Scanner,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Wymagany dostęp do aparatu",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Zezwól na dostęp do aparatu, aby skanować karty Pokémon i wyszukiwać je w lokalnej bazie.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TextPrimary,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Przyznaj uprawnienie")
                    }
                }
            }
        }
    }

    // Top 3 candidate picker sheet
    if (state.topMatches.isNotEmpty() && state.inspectedCard == null) {
        ScannerTopMatchesSheet(
            matches = state.topMatches,
            detectedNumber = state.detectedNumber,
            detectedName = state.detectedName,
            onSelectCard = viewModel::selectCandidate,
            onDismiss = {
                viewModel.dismissCandidates()
                resumeCamera()
            }
        )
    }

    // Card detail sheet (confident #1 match or picked from Top 3)
    val inspectedCard = state.inspectedCard
    if (inspectedCard != null) {
        SetCardDetailSheet(
            card = inspectedCard,
            variantCards = listOf(inspectedCard),
            ownedGroup = state.inspectedOwnedGroup,
            eurPlnRate = state.eurPlnRate,
            priceType = state.priceType,
            onDismiss = {
                viewModel.dismissInspectedCard()
                resumeCamera()
            },
            onConfirmAdd = { selectedCard, variant, condition, qty, purchasePrice ->
                viewModel.confirmAddCard(selectedCard, variant, condition, qty, purchasePrice)
            },
            onConfirmEdit = { entryId, variant, condition, qty, purchasePrice ->
                viewModel.updateEntry(entryId, variant, condition, qty, purchasePrice)
            },
            onRefreshPrice = viewModel::refreshCardPrice,
            onSetManualPrice = viewModel::setManualCardPrice,
            onDeleteEntry = viewModel::deleteEntry
        )
    }
}

@Composable
private fun ScannerViewfinderOverlay(
    isAnalyzing: Boolean,
    onFrameComputed: (RectF) -> Unit,
    modifier: Modifier = Modifier
) {
    // Continuous 0..2π phase with RepeatMode.Restart for seamless, stutter-free organic motion
    val phase = if (isAnalyzing) {
        val infiniteTransition = rememberInfiniteTransition(label = "scanner_aurora_wave")
        val animated by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "aurora_phase"
        )
        animated
    } else {
        0f
    }

    val borderColor = if (isAnalyzing) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.35f)
    Canvas(modifier = modifier) {
        val bottomReserved = 152.dp.toPx()
        val topReserved = 24.dp.toPx()
        val availableH = (size.height - bottomReserved - topReserved).coerceAtLeast(100f)

        val desiredW = size.width * ScannerPhotoProcessor.FRAME_WIDTH_FRACTION
        val rawH = desiredW / ScannerPhotoProcessor.CARD_ASPECT_RATIO
        val frameH = rawH.coerceAtMost(availableH * 0.92f)
        val frameW = frameH * ScannerPhotoProcessor.CARD_ASPECT_RATIO

        val left = (size.width - frameW) / 2f
        val top = topReserved + (availableH - frameH) / 2f
        val cornerRadius = 18.dp.toPx()

        if (size.width > 0f && size.height > 0f) {
            onFrameComputed(
                RectF(
                    left / size.width,
                    top / size.height,
                    (left + frameW) / size.width,
                    (top + frameH) / size.height
                )
            )
        }

        val cardPath = Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(Offset(left, top), Size(frameW, frameH)),
                    cornerRadius = CornerRadius(cornerRadius, cornerRadius)
                )
            )
        }

        // Pure dark scrim outside the rounded card frame
        clipPath(cardPath, clipOp = ClipOp.Difference) {
            drawRect(color = Color.Black.copy(alpha = 0.72f))
        }

        // Fluid iridescent dark-aurora gradient wave inside the card frame while analyzing
        if (isAnalyzing) {
            clipPath(cardPath, clipOp = ClipOp.Intersect) {
                val frameTopLeft = Offset(left, top)
                val frameSize = Size(frameW, frameH)

                // Deep translucent velvet base so the flowing iridescent wave blends organically
                drawRect(
                    color = Color(0xFF0A0B0F).copy(alpha = 0.62f),
                    topLeft = frameTopLeft,
                    size = frameSize
                )

                // Soft, wide-radius overlapping aurora ribbons (radii > frameH so no circular edges show)
                val cx1 = left + frameW * (0.50f + 0.52f * cos(phase))
                val cy1 = top + frameH * (0.38f + 0.36f * sin(phase))
                drawRect(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to Color(0xFFDCE4F2).copy(alpha = 0.24f),
                            0.30f to Color(0xFF99AECB).copy(alpha = 0.16f),
                            0.62f to Color(0xFF5D6D8A).copy(alpha = 0.07f),
                            1.00f to Color.Transparent
                        ),
                        center = Offset(cx1, cy1),
                        radius = frameH * 1.18f
                    ),
                    topLeft = frameTopLeft,
                    size = frameSize
                )

                val cx2 = left + frameW * (0.50f + 0.55f * cos(phase + 2.2f))
                val cy2 = top + frameH * (0.58f + 0.38f * sin(phase + 1.4f))
                drawRect(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to Color(0xFFA8A2DB).copy(alpha = 0.20f),
                            0.34f to Color(0xFF6B77A8).copy(alpha = 0.12f),
                            0.68f to Color(0xFF3E4A6E).copy(alpha = 0.05f),
                            1.00f to Color.Transparent
                        ),
                        center = Offset(cx2, cy2),
                        radius = frameH * 1.25f
                    ),
                    topLeft = frameTopLeft,
                    size = frameSize
                )

                val cx3 = left + frameW * (0.50f + 0.48f * sin(phase + 0.9f))
                val cy3 = top + frameH * (0.48f + 0.40f * cos(phase + 2.7f))
                drawRect(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to Color(0xFF9ECBC3).copy(alpha = 0.16f),
                            0.36f to Color(0xFF6C8B99).copy(alpha = 0.09f),
                            0.70f to Color(0xFF3F5566).copy(alpha = 0.04f),
                            1.00f to Color.Transparent
                        ),
                        center = Offset(cx3, cy3),
                        radius = frameH * 1.20f
                    ),
                    topLeft = frameTopLeft,
                    size = frameSize
                )

                // Subtle diagonal silk highlight undulating across the whole card
                val driftX = sin(phase) * frameW * 0.45f
                val driftY = cos(phase) * frameH * 0.22f
                drawRect(
                    brush = Brush.linearGradient(
                        colorStops = arrayOf(
                            0.00f to Color.Transparent,
                            0.34f to Color(0xFFC8D4E6).copy(alpha = 0.06f),
                            0.50f to Color(0xFFE6ECF7).copy(alpha = 0.12f),
                            0.66f to Color(0xFF9BAAC4).copy(alpha = 0.06f),
                            1.00f to Color.Transparent
                        ),
                        start = Offset(left + driftX - frameW * 0.35f, top + driftY),
                        end = Offset(left + frameW + driftX + frameW * 0.35f, top + frameH - driftY)
                    ),
                    topLeft = frameTopLeft,
                    size = frameSize
                )
            }
        }

        // Clean thin rounded rectangle border matching screenshot
        drawRoundRect(
            color = borderColor,
            topLeft = Offset(left, top),
            size = Size(frameW, frameH),
            cornerRadius = CornerRadius(cornerRadius, cornerRadius),
            style = Stroke(width = if (isAnalyzing) 2.dp.toPx() else 1.5.dp.toPx())
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScannerTopMatchesSheet(
    matches: List<ScoredCardMatch>,
    detectedNumber: String?,
    detectedName: String?,
    onSelectCard: (com.example.data.local.CardCatalogEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val predictiveBackProgress = remember { Animatable(0f) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = ObsidianBg,
        contentColor = TextPrimary,
        modifier = Modifier.graphicsLayer {
            translationY = predictiveBackProgress.value * size.height
        }
    ) {
        PredictiveBackHandler { progressFlow ->
            try {
                progressFlow.collect { backEvent ->
                    predictiveBackProgress.snapTo(backEvent.progress * 0.55f)
                }
                predictiveBackProgress.animateTo(1f, tween(130))
                onDismiss()
            } catch (_: CancellationException) {
                predictiveBackProgress.animateTo(0f, tween(130))
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Najlepsze dopasowania",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Zamknij",
                        tint = TextSecondary
                    )
                }
            }

            matches.forEachIndexed { index, match ->
                val card = match.card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = VaultSurface,
                    border = BorderStroke(1.dp, if (index == 0) CyanAccent.copy(alpha = 0.55f) else VaultBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectCard(card) }
                        .testTag("scanner_match_$index")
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
                            modifier = Modifier
                                .width(54.dp)
                                .aspectRatio(0.716f)
                                .clip(RoundedCornerShape(6.dp))
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = card.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = card.setName,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = card.displayNumber.ifBlank { card.localId },
                                style = TabularNumberStyle.copy(fontSize = 11.sp),
                                color = TextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

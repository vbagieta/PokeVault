package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import com.example.ui.components.FloatingVaultNavBar
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.screens.ChartScreen
import com.example.ui.screens.ChartViewModel
import com.example.ui.screens.CollectionScreen
import com.example.ui.screens.CollectionViewModel
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.ScannerViewModel
import com.example.ui.screens.SetsScreen
import com.example.ui.screens.SetsViewModel
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SettingsViewModel
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PokeVaultTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        val appContainer = (application as PokeVaultApp).container

        setContent {
            PokeVaultTheme {
                PokeVaultRoot(container = appContainer)
            }
        }
    }
}

@Composable
private fun PokeVaultRoot(container: AppContainer) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val notificationPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            val prefs = context.getSharedPreferences("pokevault_hints", android.content.Context.MODE_PRIVATE)
            val alreadyAsked = prefs.getBoolean("asked_post_notifications", false)
            val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!alreadyAsked && !granted) {
                prefs.edit().putBoolean("asked_post_notifications", true).apply()
                notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val collectionVm: CollectionViewModel = viewModel(
        factory = CollectionViewModel.Factory(container.repository)
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        PokeVaultUnlockedContent(container = container, collectionVm = collectionVm)
    }
}

@Composable
private fun PokeVaultUnlockedContent(
    container: AppContainer,
    collectionVm: CollectionViewModel
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    val navBackdrop = rememberLayerBackdrop()
    val scope = rememberCoroutineScope()
    var activePagerScrollJob by remember { mutableStateOf<Job?>(null) }
    var isNavbarDragging by remember { mutableStateOf(false) }
    var isFilterRowInteracting by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var setsResetTrigger by remember { mutableIntStateOf(0) }
    var setsCloseTrigger by remember { mutableIntStateOf(0) }
    var collectionResetTrigger by remember { mutableIntStateOf(0) }
    var openAddCustomTrigger by remember { mutableIntStateOf(0) }
    var isCustomItemEditorOpen by remember { mutableStateOf(false) }
    var isSetDetailOpen by remember { mutableStateOf(false) }
    var isBarCollapsed by remember { mutableStateOf(false) }
    var isSearchOpen by remember { mutableStateOf(false) }
    var pendingSetsSearchOpen by remember { mutableStateOf(false) }
    var searchDismissTouchGuard by remember { mutableStateOf(false) }
    var collectionSearchQuery by remember { mutableStateOf("") }
    var setsSearchQuery by remember { mutableStateOf("") }
    var isSettingsOpen by remember { mutableStateOf(false) }
    var settingsBackProgress by remember { mutableFloatStateOf(0f) }
    var isScannerOpen by remember { mutableStateOf(false) }
    var scannerBackProgress by remember { mutableFloatStateOf(0f) }
    var isRemoteErasOpen by remember { mutableStateOf(false) }
    var remoteErasBackProgress by remember { mutableFloatStateOf(0f) }
    var isDeveloperStatesOpen by remember { mutableStateOf(false) }
    var developerStatesBackProgress by remember { mutableFloatStateOf(0f) }

    val setsVm: SetsViewModel = viewModel(
        factory = SetsViewModel.Factory(container.repository)
    )
    val chartVm: ChartViewModel = viewModel(
        factory = ChartViewModel.Factory(container.repository)
    )

    val currentPage = pagerState.currentPage
    val activeSearchQuery = if (currentPage == 0) collectionSearchQuery else setsSearchQuery
    val activeSearchPlaceholder = when {
        currentPage == 0 -> "Szukaj w kolekcji…"
        isSetDetailOpen -> "Szukaj w tym secie…"
        else -> "Szukaj setu, karty lub produktu"
    }

    LaunchedEffect(isSetDetailOpen) {
        if (pendingSetsSearchOpen) return@LaunchedEffect
        if (setsSearchQuery.isNotEmpty()) {
            setsSearchQuery = ""
        }
        if (isSearchOpen) {
            isSearchOpen = false
        }
    }

    LaunchedEffect(currentPage) {
        isBarCollapsed = false
        if (currentPage == 1 && pendingSetsSearchOpen) {
            pendingSetsSearchOpen = false
        }
        if (currentPage == 2 && !pendingSetsSearchOpen && isSearchOpen) {
            isSearchOpen = false
        }
    }

    LaunchedEffect(pagerState.settledPage, pagerState.isScrollInProgress) {
        if (!pagerState.isScrollInProgress && !isNavbarDragging) {
            isFilterRowInteracting = false
            if (abs(pagerState.currentPageOffsetFraction) > 0.0005f) {
                pagerState.scrollToPage(pagerState.settledPage, 0f)
            }
        }
    }

    val selectTab: (Int) -> Unit = { idx ->
        isBarCollapsed = false
        isFilterRowInteracting = false
        isNavbarDragging = false
        if (idx == 1) {
            setsResetTrigger++
            setsSearchQuery = ""
        } else if (idx == 0 && currentPage == 0) {
            collectionResetTrigger++
            collectionSearchQuery = ""
        }
        if (isSearchOpen) {
            isSearchOpen = false
        }
        val distance = abs(pagerState.currentPage - idx)
        activePagerScrollJob?.cancel()
        activePagerScrollJob = scope.launch {
            if (distance >= 2) {
                // Deterministic tween prevents 2-page spring stalls / peeking Sets sliver
                pagerState.animateScrollToPage(
                    page = idx,
                    pageOffsetFraction = 0f,
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                )
            } else {
                pagerState.animateScrollToPage(
                    page = idx,
                    pageOffsetFraction = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = 440f
                    )
                )
            }
            if (pagerState.currentPage != idx || abs(pagerState.currentPageOffsetFraction) > 0.0001f) {
                pagerState.scrollToPage(idx, 0f)
            }
        }
    }

    val handleSearchToggle: () -> Unit = {
        if (isSearchOpen) {
            if (currentPage == 0) {
                collectionSearchQuery = ""
            } else {
                setsSearchQuery = ""
            }
            isSearchOpen = false
        } else {
            isBarCollapsed = false
            if (currentPage == 2) {
                pendingSetsSearchOpen = true
                isFilterRowInteracting = false
                isNavbarDragging = false
                setsCloseTrigger++
                setsSearchQuery = ""
                isSearchOpen = true
                activePagerScrollJob?.cancel()
                activePagerScrollJob = scope.launch {
                    pagerState.animateScrollToPage(
                        page = 1,
                        pageOffsetFraction = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = 440f
                        )
                    )
                    if (pagerState.currentPage != 1 || abs(pagerState.currentPageOffsetFraction) > 0.0001f) {
                        pagerState.scrollToPage(1, 0f)
                    }
                    pendingSetsSearchOpen = false
                }
            } else {
                isSearchOpen = true
            }
        }
    }

    val openSettings: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
        isSettingsOpen = true
    }

    val openRemoteEras: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
        isSettingsOpen = true
        isRemoteErasOpen = true
    }

    val openScanner: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
        isScannerOpen = true
    }

    val openSetWithCard: (com.example.data.local.CardCatalogEntity) -> Unit = { card ->
        isBarCollapsed = false
        isFilterRowInteracting = false
        isNavbarDragging = false
        if (isSearchOpen) {
            isSearchOpen = false
        }
        setsSearchQuery = ""
        setsVm.openSetAndCard(card)
        activePagerScrollJob?.cancel()
        activePagerScrollJob = scope.launch {
            pagerState.animateScrollToPage(
                page = 1,
                pageOffsetFraction = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 440f
                )
            )
            if (pagerState.currentPage != 1 || abs(pagerState.currentPageOffsetFraction) > 0.0001f) {
                pagerState.scrollToPage(1, 0f)
            }
        }
    }

    val isInnerOverlayOpen = isCustomItemEditorOpen || (isSetDetailOpen && currentPage == 1) || isSettingsOpen || isScannerOpen || isRemoteErasOpen || isDeveloperStatesOpen
    val isFullScreenOverlayOpen = isCustomItemEditorOpen || isSettingsOpen || isScannerOpen || isRemoteErasOpen || isDeveloperStatesOpen

    // Brief transparent touch shield whenever the keyboard/search closes so back-swipe never taps a random card
    val density = LocalDensity.current
    val imeInsets = androidx.compose.foundation.layout.WindowInsets.ime
    var wasImeOpen by remember { mutableStateOf(false) }
    LaunchedEffect(imeInsets, density) {
        androidx.compose.runtime.snapshotFlow {
            imeInsets.getBottom(density) > 0
        }.collect { isImeOpen ->
            if (wasImeOpen && !isImeOpen) {
                searchDismissTouchGuard = true
            }
            wasImeOpen = isImeOpen
        }
    }
    LaunchedEffect(searchDismissTouchGuard) {
        if (searchDismissTouchGuard) {
            delay(300L)
            searchDismissTouchGuard = false
        }
    }

    BackHandler(enabled = isSearchOpen && !isFullScreenOverlayOpen) {
        searchDismissTouchGuard = true
        isSearchOpen = false
    }

    LaunchedEffect(currentPage, isFullScreenOverlayOpen) {
        if (isFullScreenOverlayOpen || currentPage == 2) {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    var mainLayerCoords by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    val settingsBackdrop = com.kyant.backdrop.backdrops.rememberLayerBackdrop()
    var settingsLayerCoords by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    val mainScreenBackdropRef = remember(navBackdrop) {
        com.example.ui.components.ScreenBackdropRef(
            layerBackdrop = navBackdrop,
            rootCoordsProvider = { mainLayerCoords }
        )
    }
    val settingsScreenBackdropRef = remember(settingsBackdrop) {
        com.example.ui.components.ScreenBackdropRef(
            layerBackdrop = settingsBackdrop,
            rootCoordsProvider = { settingsLayerCoords }
        )
    }

    androidx.compose.runtime.CompositionLocalProvider(
        com.example.ui.components.LocalScreenBackdrop provides mainScreenBackdropRef
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 2,
            userScrollEnabled = false,
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .onGloballyPositioned { mainLayerCoords = it }
                .layerBackdrop(navBackdrop)
                .graphicsLayer {
                    when {
                        isScannerOpen && !isSettingsOpen -> {
                            val p = scannerBackProgress
                            translationX = -((1f - p) * 28.dp.toPx())
                            val scale = 0.96f + (0.04f * p)
                            scaleX = scale
                            scaleY = scale
                        }
                        isSettingsOpen && !isScannerOpen -> {
                            val p = settingsBackProgress
                            translationX = -((1f - p) * 28.dp.toPx())
                            val scale = 0.96f + (0.04f * p)
                            scaleX = scale
                            scaleY = scale
                        }
                    }
                }
        ) { page ->
            when (page) {
                0 -> CollectionScreen(
                    viewModel = collectionVm,
                    resetTrigger = collectionResetTrigger,
                    openAddCustomTrigger = openAddCustomTrigger,
                    externalSearchQuery = collectionSearchQuery,
                    isScreenVisible = pagerState.currentPage == 0 && !isSettingsOpen && !isDeveloperStatesOpen && !isCustomItemEditorOpen,
                    onScrollCollapsedChanged = { collapsed ->
                        if (pagerState.currentPage == 0) {
                            isBarCollapsed = collapsed
                        }
                    },
                    onNavigateToSearch = { selectTab(1) },
                    onOpenSpotlightCard = openSetWithCard,
                    onNavigateToSettings = openSettings,
                    onOpenRemoteEras = openRemoteEras,
                    onCustomItemEditorOpenChanged = { isCustomItemEditorOpen = it },
                    onFilterTouchActiveChanged = { isFilterRowInteracting = it }
                )

                1 -> SetsScreen(
                    viewModel = setsVm,
                    resetTrigger = setsResetTrigger,
                    closeSetTrigger = setsCloseTrigger,
                    externalSearchQuery = setsSearchQuery,
                    onScrollCollapsedChanged = { collapsed ->
                        if (pagerState.currentPage == 1) {
                            isBarCollapsed = collapsed
                        }
                    },
                    onSetDetailOpenChanged = { open -> isSetDetailOpen = open },
                    onFilterTouchActiveChanged = { isFilterRowInteracting = it },
                    onNavigateToScanner = openScanner,
                    onNavigateToSettings = openSettings
                )

                else -> ChartScreen(
                    viewModel = chartVm,
                    onNavigateToSettings = openSettings,
                    onOpenCard = { cardId ->
                        collectionVm.selectTab(com.example.ui.screens.CollectionContentTab.CARDS)
                        collectionVm.selectCard(cardId)
                        selectTab(0)
                    },
                    onOpenSealed = { sealedId ->
                        collectionVm.selectTab(com.example.ui.screens.CollectionContentTab.SEALED)
                        collectionVm.selectSealed(sealedId)
                        selectTab(0)
                    },
                    onScrollCollapsedChanged = { collapsed ->
                        if (pagerState.currentPage == 2) {
                            isBarCollapsed = collapsed
                        }
                    }
                )
            }
        }

        // Smooth OLED-black gradient scrims over top status bar and bottom Android gesture bar
        if (!isScannerOpen && !isSettingsOpen) {
            val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val navBarHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            if (statusBarHeight > 0.dp) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(statusBarHeight + 48.dp)
                        .background(
                            brush = Brush.verticalGradient(
                                0.00f to androidx.compose.ui.graphics.Color.Black,
                                0.30f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.88f),
                                0.55f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.52f),
                                0.78f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.18f),
                                0.92f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.04f),
                                1.00f to androidx.compose.ui.graphics.Color.Transparent
                            )
                        )
                )
            }
            if (navBarHeight > 0.dp) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(navBarHeight + 52.dp)
                        .background(
                            brush = Brush.verticalGradient(
                                0.00f to androidx.compose.ui.graphics.Color.Transparent,
                                0.08f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.04f),
                                0.22f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.18f),
                                0.45f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.52f),
                                0.70f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.88f),
                                1.00f to androidx.compose.ui.graphics.Color.Black
                            )
                        )
                )
            }
        }

        // Invisible touch shield absorbing stray taps while hiding the keyboard with the back gesture
        if (searchDismissTouchGuard && !isFullScreenOverlayOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    }
            )
        }

        val showBottomNavBar = !isCustomItemEditorOpen && !isSettingsOpen && !isScannerOpen
        AnimatedVisibility(
            visible = showBottomNavBar,
            enter = slideInVertically(
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                initialOffsetY = { it / 2 }
            ) + fadeIn(tween(durationMillis = 200, easing = FastOutSlowInEasing)),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                targetOffsetY = { it / 2 }
            ) + fadeOut(tween(durationMillis = 130)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            FloatingVaultNavBar(
                backdrop = navBackdrop,
                indicatorPositionProvider = {
                    (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 2f)
                },
                selectedIndex = currentPage,
                onSelectIndex = { idx ->
                    selectTab(idx)
                },
                onDragPosition = { pos ->
                    val clamped = pos.coerceIn(0f, 2f)
                    val basePage = clamped.roundToInt().coerceIn(0, 2)
                    val offset = (clamped - basePage).coerceIn(-0.5f, 0.5f)
                    val currentPos = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 2f)
                    activePagerScrollJob?.cancel()
                    activePagerScrollJob = scope.launch {
                        if (abs(clamped - currentPos) > 0.35f) {
                            pagerState.animateScrollToPage(
                                page = basePage,
                                pageOffsetFraction = offset,
                                animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
                            )
                        } else {
                            pagerState.scrollToPage(basePage, offset)
                        }
                    }
                },
                onDragActiveChanged = { dragging ->
                    isNavbarDragging = dragging
                },
                isCollapsed = isBarCollapsed,
                onExpandFromCollapse = { isBarCollapsed = false },
                isSearchOpen = isSearchOpen,
                allowSearchFocus = (currentPage == 0 || currentPage == 1) && !isFullScreenOverlayOpen,
                searchQuery = activeSearchQuery,
                searchPlaceholder = activeSearchPlaceholder,
                onSearchToggle = handleSearchToggle,
                onSearchAutoClose = {
                    searchDismissTouchGuard = true
                    isSearchOpen = false
                },
                onSearchQueryChange = { newQuery ->
                    if (currentPage == 0) {
                        collectionSearchQuery = newQuery
                    } else {
                        setsSearchQuery = newQuery
                    }
                },
                onSearchSubmit = {
                    if (currentPage == 1) {
                        setsVm.submitSearch()
                    }
                }
            )
        }

        if (isScannerOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = (1f - scannerBackProgress) * 0.35f
                    }
                    .background(androidx.compose.ui.graphics.Color.Black)
            )
            val scannerVm: ScannerViewModel = viewModel(
                factory = ScannerViewModel.Factory(container.repository)
            )
            ScannerScreen(
                viewModel = scannerVm,
                onBack = {
                    scannerBackProgress = 0f
                    isScannerOpen = false
                },
                onNavigateToSettings = openSettings,
                onBackProgressChanged = { scannerBackProgress = it }
            )
        }

        if (isSettingsOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = (1f - settingsBackProgress) * 0.35f
                    }
                    .background(androidx.compose.ui.graphics.Color.Black)
            )
            val settingsVm: SettingsViewModel = viewModel(
                factory = SettingsViewModel.Factory(container.repository, container.remoteCatalogManager)
            )
            val settingsState by settingsVm.uiState.collectAsStateWithLifecycle()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { settingsLayerCoords = it }
                    .layerBackdrop(settingsBackdrop)
                    .graphicsLayer {
                        if (isRemoteErasOpen || isDeveloperStatesOpen) {
                            val p = if (isDeveloperStatesOpen) developerStatesBackProgress else remoteErasBackProgress
                            translationX = -((1f - p) * 28.dp.toPx())
                            val scale = 0.96f + (0.04f * p)
                            scaleX = scale
                            scaleY = scale
                        }
                    }
            ) {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.example.ui.components.LocalScreenBackdrop provides settingsScreenBackdropRef
                ) {
                    SettingsScreen(
                        viewModel = settingsVm,
                        onBack = {
                            settingsBackProgress = 0f
                            isRemoteErasOpen = false
                            isDeveloperStatesOpen = false
                            isSettingsOpen = false
                        },
                        onOpenRemoteEras = { isRemoteErasOpen = true },
                        onOpenDeveloperStates = { isDeveloperStatesOpen = true },
                        onBackProgressChanged = { settingsBackProgress = it }
                    )
                }
            }

            if (isRemoteErasOpen) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = (1f - remoteErasBackProgress) * 0.35f
                        }
                        .background(androidx.compose.ui.graphics.Color.Black)
                )
                val ctx = androidx.compose.ui.platform.LocalContext.current
                com.example.ui.screens.RemoteErasScreen(
                    state = settingsState,
                    onLoadCatalog = settingsVm::loadRemoteCatalog,
                    onDownloadEra = { era -> settingsVm.downloadAndInstallEra(ctx, era) },
                    onDeleteEra = { era -> settingsVm.deleteEra(ctx, era) },
                    onBack = {
                        remoteErasBackProgress = 0f
                        isRemoteErasOpen = false
                    },
                    onBackProgressChanged = { remoteErasBackProgress = it }
                )
            }

            if (isDeveloperStatesOpen) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = (1f - developerStatesBackProgress) * 0.35f
                        }
                        .background(androidx.compose.ui.graphics.Color.Black)
                )
                com.example.ui.screens.DeveloperStatesScreen(
                    states = settingsState.persistedStates,
                    portfolioSnapshots = settingsState.portfolioSnapshots,
                    priceMetricMode = settingsState.priceMetricMode,
                    defaultGridColumns = settingsState.defaultGridColumns,
                    cardTrendRange = settingsState.cardTrendRange,
                    forceEmptyCollectionPreview = settingsState.forceEmptyCollectionPreview,
                    onSelectDefaultGridColumns = { cols -> settingsVm.setDefaultGridColumns(cols) },
                    onSelectCardTrendRange = { range -> settingsVm.setCardTrendRange(range) },
                    onSelectForceEmptyCollectionPreview = { mode -> settingsVm.setForceEmptyCollectionPreview(mode) },
                    onClearPriceHistory = settingsVm::clearPriceHistory,
                    onExportAllPriceHistory = { ctx, uri -> settingsVm.exportAllPriceHistory(ctx, uri) },
                    onImportAllPriceHistory = { ctx, uri, overwrite ->
                        settingsVm.importAllPriceHistory(ctx, uri, overwrite)
                    },
                    onDownloadHiResCollection = { ctx -> settingsVm.downloadHiResForCollection(ctx) },
                    onDeleteHiResCollection = { ctx -> settingsVm.deleteAllHiResImages(ctx) },
                    onUpdateState = { entry, newVal, onErr ->
                        settingsVm.updatePersistedState(entry, newVal, onErr)
                    },
                    onResetState = { entry -> settingsVm.resetPersistedState(entry) },
                    onResetAll = settingsVm::resetAllPersistedStates,
                    onBack = {
                        developerStatesBackProgress = 0f
                        isDeveloperStatesOpen = false
                    },
                    onBackProgressChanged = { developerStatesBackProgress = it }
                )
            }
        }
    }
    }
}

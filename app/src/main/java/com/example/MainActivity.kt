package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.components.FloatingVaultNavBar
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
    var showSplash by remember { mutableStateOf(true) }
    var minDelayDone by remember { mutableStateOf(false) }
    val collectionVm: CollectionViewModel = viewModel(
        factory = CollectionViewModel.Factory(container.repository)
    )
    val collectionState by collectionVm.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        delay(550L)
        minDelayDone = true
    }

    LaunchedEffect(minDelayDone, collectionState.isLoaded) {
        if (minDelayDone && collectionState.isLoaded) {
            showSplash = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        PokeVaultUnlockedContent(container = container, collectionVm = collectionVm)

        AnimatedVisibility(
            visible = showSplash,
            exit = fadeOut(animationSpec = tween(260))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBg),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Text(
                        text = "PokéVault",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp
                        ),
                        color = androidx.compose.ui.graphics.Color.White
                    )
                    CircularProgressIndicator(
                        color = androidx.compose.ui.graphics.Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PokeVaultUnlockedContent(
    container: AppContainer,
    collectionVm: CollectionViewModel
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    val scope = rememberCoroutineScope()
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
    var searchDismissTouchGuard by remember { mutableStateOf(false) }
    var collectionSearchQuery by remember { mutableStateOf("") }
    var setsSearchQuery by remember { mutableStateOf("") }
    var isSettingsOpen by remember { mutableStateOf(false) }
    var settingsBackProgress by remember { mutableFloatStateOf(0f) }
    var isScannerOpen by remember { mutableStateOf(false) }
    var scannerBackProgress by remember { mutableFloatStateOf(0f) }
    var isRemoteErasOpen by remember { mutableStateOf(false) }
    var remoteErasBackProgress by remember { mutableFloatStateOf(0f) }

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
        if (setsSearchQuery.isNotEmpty()) {
            setsSearchQuery = ""
        }
        if (isSearchOpen) {
            isSearchOpen = false
        }
    }

    LaunchedEffect(currentPage) {
        isBarCollapsed = false
        if (currentPage == 2 && isSearchOpen) {
            isSearchOpen = false
        }
    }

    val selectTab: (Int) -> Unit = { idx ->
        isBarCollapsed = false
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
        scope.launch {
            pagerState.animateScrollToPage(idx)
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
                isSearchOpen = true
                scope.launch { pagerState.animateScrollToPage(1) }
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

    val openScanner: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
        isScannerOpen = true
    }

    val isInnerOverlayOpen = isCustomItemEditorOpen || isSetDetailOpen || isSettingsOpen || isScannerOpen || isRemoteErasOpen
    val isFullScreenOverlayOpen = isCustomItemEditorOpen || isSettingsOpen || isScannerOpen || isRemoteErasOpen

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 2,
            userScrollEnabled = !isInnerOverlayOpen && !isSearchOpen,
            modifier = Modifier
                .fillMaxSize()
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
                    onScrollCollapsedChanged = { collapsed ->
                        if (pagerState.currentPage == 0) {
                            isBarCollapsed = collapsed
                        }
                    },
                    onNavigateToSearch = { selectTab(1) },
                    onNavigateToSettings = openSettings,
                    onCustomItemEditorOpenChanged = { isCustomItemEditorOpen = it }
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
                    onNavigateToScanner = openScanner,
                    onNavigateToSettings = openSettings
                )

                else -> ChartScreen(
                    viewModel = chartVm,
                    onNavigateToSettings = openSettings,
                    onScrollCollapsedChanged = { collapsed ->
                        if (pagerState.currentPage == 2) {
                            isBarCollapsed = collapsed
                        }
                    }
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

        if (!isCustomItemEditorOpen && !isSettingsOpen && !isScannerOpen) {
            FloatingVaultNavBar(
                indicatorPositionProvider = {
                    (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 2f)
                },
                selectedIndex = currentPage,
                onSelectIndex = selectTab,
                onDragPosition = { pos ->
                    val clamped = pos.coerceIn(0f, 2f)
                    val basePage = clamped.roundToInt().coerceIn(0, 2)
                    val offset = (clamped - basePage).coerceIn(-0.5f, 0.5f)
                    scope.launch {
                        pagerState.scrollToPage(basePage, offset)
                    }
                },
                isCollapsed = isBarCollapsed,
                onExpandFromCollapse = { isBarCollapsed = false },
                isSetDetailOpen = isSetDetailOpen,
                onAddCustomClick = { openAddCustomTrigger++ },
                onScannerClick = openScanner,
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
                    focusManager.clearFocus()
                    keyboardController?.hide()
                },
                modifier = Modifier.align(Alignment.BottomCenter)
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
                    .graphicsLayer {
                        if (isRemoteErasOpen) {
                            val p = remoteErasBackProgress
                            translationX = -((1f - p) * 28.dp.toPx())
                            val scale = 0.96f + (0.04f * p)
                            scaleX = scale
                            scaleY = scale
                        }
                    }
            ) {
                SettingsScreen(
                    viewModel = settingsVm,
                    onBack = {
                        settingsBackProgress = 0f
                        isRemoteErasOpen = false
                        isSettingsOpen = false
                    },
                    onOpenRemoteEras = { isRemoteErasOpen = true },
                    onBackProgressChanged = { settingsBackProgress = it }
                )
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
        }
    }
}

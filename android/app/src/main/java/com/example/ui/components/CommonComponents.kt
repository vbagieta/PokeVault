package com.example.ui.components

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionItemEntity
import com.example.data.local.SealedCollectionItemEntity
import com.example.data.local.SealedProductEntity
import com.example.data.local.SetEntity
import com.example.domain.model.CardCondition
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardVariant
import com.example.domain.model.availableVariants
import com.example.domain.model.cardLanguage
import com.example.domain.model.highResImageUrl
import com.example.domain.model.logoImageUrl
import com.example.domain.model.normalizedRarityBucket
import com.example.domain.model.printVariantLabel
import com.example.domain.model.sortedPrintVariants
import com.example.domain.model.symbolImageUrl
import com.example.domain.model.thumbnailImageUrl
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.LiquidGlassBase
import com.example.ui.theme.LiquidGlassRimBrush
import com.example.ui.theme.LiquidGlassSpecularBrush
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
import com.example.ui.theme.VaultSurfaceHighest
import com.example.ui.util.SetImageColorExtractor
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.util.fastCoerceIn
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.sign
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object Routes {
    const val COLLECTION = "collection"
    const val SETS = "sets"
    const val CHART = "chart"
    const val SETTINGS = "settings"
    const val SCANNER = "scanner"
}

data class NavBarItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

val mainNavItems = listOf(
    NavBarItem(
        route = Routes.COLLECTION,
        label = "Kolekcja",
        selectedIcon = VaultIcons.Collections,
        unselectedIcon = VaultIcons.Collections,
        testTag = "nav_collection"
    ),
    NavBarItem(
        route = Routes.SETS,
        label = "Sety",
        selectedIcon = VaultIcons.GridView,
        unselectedIcon = VaultIcons.GridView,
        testTag = "nav_sets"
    ),
    NavBarItem(
        route = Routes.CHART,
        label = "Wykres",
        selectedIcon = VaultIcons.ShowChart,
        unselectedIcon = VaultIcons.ShowChart,
        testTag = "nav_chart"
    )
)

@Composable
fun FloatingVaultNavBar(
    backdrop: LayerBackdrop,
    indicatorPositionProvider: () -> Float,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    onDragPosition: (Float) -> Unit = {},
    onDragActiveChanged: (Boolean) -> Unit = {},
    isCollapsed: Boolean = false,
    onExpandFromCollapse: () -> Unit = {},
    isSearchOpen: Boolean = false,
    allowSearchFocus: Boolean = true,
    searchQuery: String = "",
    searchPlaceholder: String = "Szukaj…",
    onSearchToggle: () -> Unit = {},
    onSearchAutoClose: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onSearchSubmit: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val latestOnSelect by rememberUpdatedState(onSelectIndex)
    val latestOnDrag by rememberUpdatedState(onDragPosition)
    val latestOnDragActiveChanged by rememberUpdatedState(onDragActiveChanged)
    val latestSelected by rememberUpdatedState(selectedIndex)
    val latestShowCollapsed by rememberUpdatedState(isCollapsed && !isSearchOpen)
    val latestIsSearchOpen by rememberUpdatedState(isSearchOpen)
    val latestOnSearchAutoClose by rememberUpdatedState(onSearchAutoClose)
    val latestIndicatorProvider by rememberUpdatedState(indicatorPositionProvider)
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val showCollapsed = isCollapsed && !isSearchOpen

    val innerPad = 4.5.dp
    val pillSize = 64.dp
    val pillGap = 10.dp
    val pillShape = CircleShape
    val pillSizePx = with(density) { pillSize.toPx() }
    val pillGapPx = with(density) { pillGap.toPx() }
    val innerPadPx = with(density) { innerPad.toPx() }
    val itemCount = mainNavItems.size

    val crispDecelerate = remember { androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f) }

    // Single Animatable read ONLY in layout/draw/graphicsLayer phases -> ZERO recompositions per frame!
    val collapseAnim = remember { Animatable(if (showCollapsed) 1f else 0f) }
    LaunchedEffect(showCollapsed) {
        collapseAnim.animateTo(
            targetValue = if (showCollapsed) 1f else 0f,
            animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing)
        )
    }

    val navInsets = WindowInsets.navigationBars
    val imeInsets = WindowInsets.ime

    // Keep BasicTextField mounted while closing so Android plays the smooth IME hide animation
    // without aborting InputConnection mid-flight (fixes keyboard stutter & rapid reopen jump!)
    var showSearchContent by remember { mutableStateOf(isSearchOpen) }
    var closedByIme by remember { mutableStateOf(false) }
    var keepSearchOpenWithoutIme by remember { mutableStateOf(false) }
    var sawImeCloseAfterKeepOpen by remember { mutableStateOf(false) }
    var cachedNavBottomPx by remember { mutableIntStateOf(0) }
    val searchAnim = remember { Animatable(if (isSearchOpen) 1f else 0f) }

    val dismissKeyboardKeepSearch: () -> Unit = {
        keepSearchOpenWithoutIme = true
        sawImeCloseAfterKeepOpen = false
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    // Start morphing back into the navbar the VERY MOMENT the keyboard begins sliding down,
    // while ignoring dying tails of a previous hide animation so fresh opens never get auto-closed!
    // When the user tapped the blue checkmark OR Gboard's search button, keepSearchOpenWithoutIme
    // stays true (never cleared mid-hide!) so the search bar stays visible and the right button
    // morphs into the red trash button.
    val minRealImePx = with(density) { 120.dp.toPx() }.toInt()
    val imeHideDeltaPx = with(density) { 72.dp.toPx() }.toInt()
    LaunchedEffect(isSearchOpen) {
        if (!isSearchOpen) {
            keepSearchOpenWithoutIme = false
            sawImeCloseAfterKeepOpen = false
            return@LaunchedEffect
        }
        val openedAtMs = android.os.SystemClock.uptimeMillis()
        var imeSeenFullyOpen = false
        var maxImeBottom = 0
        androidx.compose.runtime.snapshotFlow {
            imeInsets.getBottom(density)
        }.collect { imeBottom ->
            val elapsedMs = android.os.SystemClock.uptimeMillis() - openedAtMs
            val nowOpen = imeBottom >= minRealImePx
            if (keepSearchOpenWithoutIme) {
                if (imeBottom == 0) {
                    sawImeCloseAfterKeepOpen = true
                } else if (nowOpen && sawImeCloseAfterKeepOpen) {
                    // User tapped back into the search field and reopened the keyboard
                    keepSearchOpenWithoutIme = false
                    sawImeCloseAfterKeepOpen = false
                    imeSeenFullyOpen = true
                    maxImeBottom = imeBottom
                }
                return@collect
            }
            if (nowOpen && elapsedMs >= 80L) {
                imeSeenFullyOpen = true
                if (imeBottom > maxImeBottom) {
                    maxImeBottom = imeBottom
                }
            }
            if (imeSeenFullyOpen &&
                latestIsSearchOpen &&
                (imeBottom == 0 || (elapsedMs >= 200L && imeBottom < maxImeBottom - imeHideDeltaPx))
            ) {
                closedByIme = true
                latestOnSearchAutoClose()
            }
        }
    }

    LaunchedEffect(isSearchOpen, allowSearchFocus) {
        if (isSearchOpen) {
            closedByIme = false
            if (!showSearchContent) {
                searchAnim.snapTo(0f)
                showSearchContent = true
            }
            val animJob = launch {
                searchAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 160, easing = crispDecelerate)
                )
            }
            if (allowSearchFocus) {
                androidx.compose.runtime.withFrameNanos { }
                runCatching { focusRequester.requestFocus() }
                keyboardController?.show()
            }
            animJob.join()
        } else if (showSearchContent) {
            // If Android is NOT already hiding the keyboard, trigger hide once
            if (!closedByIme) {
                keyboardController?.hide()
            }
            closedByIme = false
            // Visually morph cleanly back into the navbar right away (in lockstep with IME)
            searchAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 150, easing = crispDecelerate)
            )
            // Keep BasicTextField silently mounted until Android finishes sliding the keyboard all the way down
            // so we NEVER abort the OS IME hide animation mid-flight!
            kotlinx.coroutines.withTimeoutOrNull(350L) {
                androidx.compose.runtime.snapshotFlow {
                    imeInsets.getBottom(density)
                }.first { it == 0 }
            }
            focusManager.clearFocus()
            showSearchContent = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            // GPU-only vertical offset above keyboard (static nav padding, zero parent re-layout on IME open/close)
            .windowInsetsPadding(navInsets)
            .graphicsLayer {
                val rawNav = navInsets.getBottom(this)
                if (rawNav > 0) cachedNavBottomPx = rawNav
                val navBottom = if (rawNav > 0) rawNav else cachedNavBottomPx
                val imeBottom = imeInsets.getBottom(this)
                val extraIme = (imeBottom - navBottom).coerceAtLeast(0)
                translationY = -extraIme.toFloat()
            }
            .padding(horizontal = 22.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 392.dp)
                .fillMaxWidth()
                .height(pillSize)
        ) {
            val totalWidthPx = with(density) { maxWidth.toPx() }

            val hasQueryText = searchQuery.isNotBlank()
            val showRightActionButton = !isSearchOpen || hasQueryText
            val rightButtonAnim = remember { Animatable(if (showRightActionButton) 1f else 0f) }
            LaunchedEffect(showRightActionButton) {
                rightButtonAnim.animateTo(
                    targetValue = if (showRightActionButton) 1f else 0f,
                    animationSpec = tween(durationMillis = 190, easing = crispDecelerate)
                )
            }

            // Smoothly morphs main pill width:
            // - Closed: [ Tabs Pill ] [ 10dp ] [ 🔍 ]
            // - Open (empty): [ Search Pill (full width) ]
            // - Open (with text): [ Search Pill ] [ 10dp ] [ ✓ blue / 🗑 red ]
            fun computeMainWidthPx(): Float {
                val sf = searchAnim.value
                val normalRightOccupied = pillSizePx + pillGapPx
                val normalWidth = (totalWidthPx - normalRightOccupied).coerceAtLeast(pillSizePx)
                val collapsedOrNormal = normalWidth + (pillSizePx - normalWidth) * collapseAnim.value
                val searchRightOccupied = normalRightOccupied * rightButtonAnim.value
                val searchTargetWidth = (totalWidthPx - searchRightOccupied).coerceAtLeast(pillSizePx)
                return collapsedOrNormal + (searchTargetWidth - collapsedOrNormal) * sf
            }

            // 1:1 iOS 26 Liquid Glass TabBar powered by Kyant0/AndroidLiquidGlass (backdrop 1.0.6):
            // - Resting: smoked dark glass pill + subtle frosted active capsule + iOS blue active icon/label + crisp white inactive tabs
            // - Dragging: unclipped chromatic liquid glass lens refracting BOTH the navbar pill edges (pillBackdrop)
            //   AND an all-blue duplicate of all tabs (tabsBackdrop), so everything inside the droplet bends & turns blue
            //   while everything outside stays crisp white!
            val glassTint = Color(0xFF1E1E21).copy(alpha = 0.78f)
            val navActiveBlue = Color(0xFF0A95FF)
            val pillBackdrop = rememberLayerBackdrop()
            val tabsBackdrop = rememberLayerBackdrop()
            val animScope = rememberCoroutineScope()
            val panelOffsetAnim = remember { Animatable(0f) }
            val panelOffsetPx = with(density) {
                val frac = (panelOffsetAnim.value / totalWidthPx.coerceAtLeast(1f)).fastCoerceIn(-1f, 1f)
                4f.dp.toPx() * frac.sign * androidx.compose.animation.core.EaseOut.transform(abs(frac))
            }
            var draggingActive by remember { mutableStateOf(false) }
            var didDragTab by remember { mutableStateOf(false) }
            var dragStartPos by remember { mutableStateOf(Offset.Zero) }
            var grabOffsetPx by remember { mutableStateOf(0f) }
            var smoothedPos by remember { mutableStateOf(selectedIndex.toFloat()) }
            val touchSlopPx = androidx.compose.ui.platform.LocalViewConfiguration.current.touchSlop

            val dampedDrag = remember(animScope, itemCount, touchSlopPx) {
                LiquidDampedDragAnimation(
                    animationScope = animScope,
                    initialValue = selectedIndex.toFloat(),
                    valueRange = 0f..(itemCount - 1).toFloat(),
                    visibilityThreshold = 0.001f,
                    initialScale = 1f,
                    pressedScale = 73f / 55f,
                    onDragStarted = { startPos ->
                        dragStartPos = startPos
                        didDragTab = false
                        smoothedPos = value.coerceIn(0f, (itemCount - 1).toFloat())
                        val innerW = (computeMainWidthPx() - innerPadPx * 2f).coerceAtLeast(1f)
                        val slotW = innerW / itemCount.toFloat()
                        val currentCenterX = (value + 0.5f) * slotW
                        // Keep natural grab offset when starting on the active thumb; otherwise glide to finger.
                        val distFromThumb = startPos.x - currentCenterX
                        grabOffsetPx = if (abs(distFromThumb) <= slotW * 0.55f) distFromThumb else 0f
                    },
                    onDragStopped = {
                        val innerW = (computeMainWidthPx() - innerPadPx * 2f).coerceAtLeast(1f)
                        val slotW = innerW / itemCount.toFloat()
                        val targetIndex = if (didDragTab) {
                            targetValue.roundToInt().coerceIn(0, itemCount - 1)
                        } else {
                            (dragStartPos.x / slotW).toInt().coerceIn(0, itemCount - 1)
                        }
                        if (!didDragTab) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            animateToValue(targetIndex.toFloat())
                        } else {
                            settleToValue(targetIndex.toFloat())
                        }
                        latestOnSelect(targetIndex)
                        didDragTab = false
                        draggingActive = false
                        latestOnDragActiveChanged(false)
                        animScope.launch {
                            panelOffsetAnim.animateTo(
                                0f,
                                androidx.compose.animation.core.spring(1f, 300f, 0.5f)
                            )
                        }
                    },
                    onDrag = { _, dragAmount ->
                        val totalDx = lastPointerPosition.x - dragStartPos.x
                        if (!didDragTab && abs(totalDx) >= touchSlopPx) {
                            didDragTab = true
                            draggingActive = true
                            latestOnDragActiveChanged(true)
                        }
                        if (didDragTab) {
                            val innerW = (computeMainWidthPx() - innerPadPx * 2f).coerceAtLeast(1f)
                            val slotW = innerW / itemCount.toFloat()
                            val desiredCenterX = (lastPointerPosition.x - grabOffsetPx)
                                .coerceIn(slotW * 0.5f, innerW - slotW * 0.5f)
                            val rawNext = (desiredCenterX / slotW - 0.5f).fastCoerceIn(0f, (itemCount - 1).toFloat())
                            val prevNearest = targetValue.roundToInt().coerceIn(0, itemCount - 1)
                            val delta = rawNext - smoothedPos
                            val absDelta = abs(delta)
                            // Light deadzone suppresses stationary finger tremor while keeping drags lively & responsive
                            val next = if (absDelta < 0.008f && abs(dragAmount.x) < 1.8f) {
                                smoothedPos
                            } else {
                                val alpha = (0.62f + (absDelta * 2.5f)).coerceIn(0.62f, 1.0f)
                                smoothedPos + delta * alpha
                            }
                            if (next != smoothedPos) {
                                smoothedPos = next
                                dragToValue(next)
                                latestOnDrag(next)
                                val nearestIdx = next.roundToInt().coerceIn(0, itemCount - 1)
                                if (nearestIdx != prevNearest) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                            if (abs(dragAmount.x) >= 2.0f) {
                                animScope.launch {
                                    panelOffsetAnim.snapTo(panelOffsetAnim.value + dragAmount.x)
                                }
                            }
                        }
                    }
                )
            }

            // Keep droplet synchronized with pager swipe & external tab selection
            LaunchedEffect(dampedDrag) {
                androidx.compose.runtime.snapshotFlow { latestIndicatorProvider() }
                    .collect { pos ->
                        if (!draggingActive) {
                            dampedDrag.snapValue(pos.coerceIn(0f, (itemCount - 1).toFloat()))
                        }
                    }
            }

            // Ensure droplet always settles cleanly onto integer selectedIndex when released / settled
            LaunchedEffect(selectedIndex, draggingActive) {
                if (!draggingActive) {
                    val p = latestIndicatorProvider()
                    if (abs(p - selectedIndex.toFloat()) < 0.02f) {
                        dampedDrag.settleToValue(selectedIndex.toFloat())
                    }
                }
            }

            val interactiveHighlight = remember(animScope) {
                LiquidInteractiveHighlight(
                    animationScope = animScope,
                    position = { size, _ ->
                        val slotW = (size.width - innerPadPx * 2f).coerceAtLeast(1f) / itemCount.toFloat()
                        Offset(
                            innerPadPx + (dampedDrag.value + 0.5f) * slotW + panelOffsetPx,
                            size.height / 2f
                        )
                    }
                )
            }

            // Main Liquid Glass pill anchored to the LEFT edge.
            // Outer shell is intentionally UNCLIPPED so the magnifying liquid droplet can protrude
            // cleanly above, below, and past the left/right edges of the navbar (Kyant0 LiquidBottomTabs).
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .zIndex(1f)
                    .layout { measurable, _ ->
                        val w = computeMainWidthPx().roundToInt().coerceAtLeast(pillSizePx.roundToInt())
                        val h = pillSizePx.roundToInt()
                        val placeable = measurable.measure(Constraints.fixed(w, h))
                        layout(w, h) {
                            placeable.placeRelative(0, 0)
                        }
                    }
                    .graphicsLayer {
                        if (!isSearchOpen && !showCollapsed) {
                            translationX = panelOffsetPx
                            val p = dampedDrag.pressProgress
                            val grow = 1f + (10f.dp.toPx() / size.width.coerceAtLeast(1f)) * p
                            scaleX = grow
                            scaleY = grow
                        }
                    }
            ) {
                // Clipped dark smoked glass bar surface + specular rim highlight + touch illumination.
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { pillShape },
                            effects = {
                                vibrancy()
                                blur(14f.dp.toPx())
                                lens(
                                    refractionHeight = 16f.dp.toPx(),
                                    refractionAmount = 20f.dp.toPx(),
                                    chromaticAberration = false
                                )
                            },
                            highlight = { Highlight.Default.copy(alpha = 0.72f) },
                            shadow = {
                                Shadow(
                                    radius = 14f.dp,
                                    color = Color.Black.copy(alpha = 0.34f)
                                )
                            },
                            onDrawSurface = {
                                val p = dampedDrag.pressProgress
                                drawRect(
                                    lerp(
                                        glassTint,
                                        Color(0xFF323236).copy(alpha = 0.86f),
                                        p
                                    )
                                )
                            }
                        )
                        .clip(pillShape)
                        .then(if (!isSearchOpen && !showCollapsed) interactiveHighlight.modifier else Modifier)
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                )

                // Unmount tabs, droplet, and collapsed icon whenever search is open so the
                // active-tab icon / drawBackdrop droplet can NEVER bleed into the search bar!
                if (!isSearchOpen) {
                    // Hidden zero-RenderEffect capsule captured into pillBackdrop:
                    // - Outer pillShape mask (ObsidianBg) hides the real navbar's outer 4.5.dp rim under the droplet
                    // - Inner 4.5.dp-inset matte capsule (#343438) sits LOWER at the top and HIGHER at the bottom
                    //   than the outer navbar, so through the lens the navbar visibly bends INWARD (lower than normal
                    //   at the top, higher at the bottom) and wraps 100% concentrically around left/right ends (1:1 iOS)!
                    Box(
                        modifier = Modifier
                            .clearAndSetSemantics {}
                            .graphicsLayer { alpha = 0f }
                            .layerBackdrop(pillBackdrop)
                            .matchParentSize()
                            .clip(pillShape)
                            .background(ObsidianBg)
                            .padding(innerPad)
                            .clip(pillShape)
                            .background(Color(0xFF343438).copy(alpha = 0.95f))
                            .border(
                                width = 0.6.dp,
                                color = Color.White.copy(alpha = 0.14f),
                                shape = pillShape
                            )
                    )
                    // Hidden ALL-BLUE copy of the tab icons + labels captured by tabsBackdrop with
                    // the EXACT same geometry as the visible white Row below, so every pixel inside
                    // the liquid glass droplet refracts in vibrant iOS Blue (#0A95FF) while pixels
                    // outside the droplet remain crisp white!
                    Row(
                        modifier = Modifier
                            .clearAndSetSemantics {}
                            .graphicsLayer { alpha = 0f }
                            .layerBackdrop(tabsBackdrop)
                            .matchParentSize()
                            .padding(innerPad),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        mainNavItems.forEach { item ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .graphicsLayer {
                                        val s = androidx.compose.ui.util.lerp(1f, 1.06f, dampedDrag.pressProgress)
                                        scaleX = s
                                        scaleY = s
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = item.selectedIcon,
                                    contentDescription = null,
                                    tint = navActiveBlue,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        lineHeight = 11.5.sp
                                    ),
                                    color = navActiveBlue,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    // Layer A: Stationary gesture container holding resting capsule + base tabs + UNCLIPPED droplet lens.
                    // Keeping pointerInput here (NOT on the translating/scaling thumb) eliminates the
                    // inverse-transform feedback loop for crisp 1:1 finger tracking!
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .padding(innerPad)
                            .then(if (!showCollapsed) interactiveHighlight.gestureModifier else Modifier)
                            .then(if (!showCollapsed) dampedDrag.modifier else Modifier)
                            .graphicsLayer {
                                val cf = collapseAnim.value
                                val sf = searchAnim.value
                                // Delay showing tab/card icon when closing search until the search field
                                // has finished fading out (sf < 0.35f) so icons never flash too early.
                                val searchReveal = ((0.35f - sf) / 0.35f).coerceIn(0f, 1f)
                                alpha = ((1f - cf * 2.2f) * searchReveal).coerceIn(0f, 1f)
                                val s = 1f - (0.06f * cf) - (0.04f * sf)
                                scaleX = s
                                scaleY = s
                            }
                    ) {
                        val currentInnerWidthPx = (computeMainWidthPx() - innerPadPx * 2f).coerceAtLeast(0f)
                        val slotWidthDp = with(density) { (currentInnerWidthPx / itemCount.toFloat()).toDp() }

                        // Resting soft frosted charcoal capsule behind the active tab (1:1 Image 1).
                        // Dissolves smoothly as the clear liquid glass lens emerges on press/drag.
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(slotWidthDp)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    val w = (computeMainWidthPx() - innerPadPx * 2f).coerceAtLeast(0f)
                                    val slotW = w / itemCount.toFloat()
                                    translationX = dampedDrag.value.coerceIn(0f, (itemCount - 1).toFloat()) * slotW
                                    val searchReveal = ((0.35f - searchAnim.value) / 0.35f).coerceIn(0f, 1f)
                                    alpha = ((1f - dampedDrag.pressProgress * 2.2f) * searchReveal).coerceIn(0f, 1f)
                                }
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                        )

                        // Base visible tabs row:
                        // - At rest: selected tab is vibrant iOS Blue (#0A95FF), inactive tabs are pure White.
                        // - While dragging/pressed: all base tabs become pure White so ONLY what lies
                        //   inside the moving liquid droplet appears Blue (1:1 Image 2)!
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val dragTintBlend = (dampedDrag.pressProgress * 3.5f).coerceIn(0f, 1f)
                            mainNavItems.forEachIndexed { idx, item ->
                                val isSelected = idx == selectedIndex
                                val itemColor = if (isSelected) {
                                    lerp(navActiveBlue, Color.White, dragTintBlend)
                                } else {
                                    Color.White
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .semantics {
                                            onClick(label = item.label) {
                                                if (!showCollapsed) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    latestOnSelect(idx)
                                                    true
                                                } else {
                                                    false
                                                }
                                            }
                                        }
                                        .testTag(item.testTag),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label,
                                        tint = itemColor,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            lineHeight = 11.5.sp
                                        ),
                                        color = itemColor,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        // Real iOS 26 Liquid Glass magnifying droplet (1:1 Image 2):
                        // - Combines screen backdrop + navbar pillBackdrop + all-blue tabsBackdrop
                        // - Uses depthEffect = true + chromaticAberration = true so the overhanging
                        //   droplet bends the navbar's top/bottom borders with chromatic rainbow refraction
                        //   and magnifies/turns blue every icon & label portion inside its perimeter!
                        // - Zero shader cost at rest (alpha = 0f when pressProgress == 0f).
                        // Real iOS 26 Liquid Glass magnifying droplet (1:1 iOS reference):
                        // - Sized directly in .layout with equal radial expansion (+9.dp on every side = +4.5.dp
                        //   overhang past top, bottom, left-end, and right-end of navbar!) so all 3 capsule arcs
                        //   (inner compressed bar 27.5.dp, outer bar 32.dp, droplet 36.5.dp) are 100% CONCENTRIC!
                        // - Refracts the 4.5.dp-inset pillBackdrop so the navbar visibly dips LOWER inside the droplet
                        //   at the top and rises HIGHER at the bottom, curving smoothly into the corners with chromatic dispersion.
                        val combinedThumbBackdrop = rememberCombinedBackdrop(backdrop, pillBackdrop, tabsBackdrop)
                        val maxExpandFraction = (73f / 55f) - 1f
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .layout { measurable, _ ->
                                    val innerW = (computeMainWidthPx() - innerPadPx * 2f).coerceAtLeast(1f)
                                    val innerH = (pillSizePx - innerPadPx * 2f).coerceAtLeast(1f)
                                    val baseSlotW = innerW / itemCount.toFloat()
                                    // Preserve bouncy spring overshoot from dampedDrag.scaleY while expanding
                                    // by the EXACT same pixel margin horizontally & vertically (100% concentric!)
                                    val springFactor = ((dampedDrag.scaleY - 1f) / maxExpandFraction).coerceAtLeast(0f)
                                    val radialExpandPx = innerPadPx * 2f * springFactor // 9.dp at rest-press (4.5.dp overhang everywhere!)
                                    val layoutW = baseSlotW.roundToInt().coerceAtLeast(1)
                                    val layoutH = innerH.roundToInt().coerceAtLeast(1)
                                    val targetW = (baseSlotW + radialExpandPx * 2f).roundToInt().coerceAtLeast(1)
                                    val targetH = (innerH + radialExpandPx * 2f).roundToInt().coerceAtLeast(1)
                                    val placeable = measurable.measure(Constraints.fixed(targetW, targetH))
                                    // Keep parent alignment slot at (0, 0) while centering the expanded droplet
                                    // evenly by -radialExpandPx on all 4 sides (left, right, top, bottom)!
                                    val offset = (-radialExpandPx).roundToInt()
                                    layout(layoutW, layoutH) {
                                        placeable.placeRelative(offset, offset)
                                    }
                                }
                                .drawBackdrop(
                                    backdrop = combinedThumbBackdrop,
                                    shape = { CircleShape },
                                    effects = {
                                        val p = dampedDrag.pressProgress
                                        if (p > 0.005f) {
                                            lens(
                                                refractionHeight = 12.5f.dp.toPx() * p,
                                                refractionAmount = 13.5f.dp.toPx() * p,
                                                depthEffect = false,
                                                chromaticAberration = true
                                            )
                                        }
                                    },
                                    highlight = {
                                        Highlight.Default.copy(alpha = (dampedDrag.pressProgress * 0.95f).coerceIn(0f, 1f))
                                    },
                                    shadow = {
                                        Shadow(
                                            radius = 10f.dp,
                                            color = Color.Black.copy(alpha = 0.36f * dampedDrag.pressProgress)
                                        )
                                    },
                                    innerShadow = {
                                        val p = dampedDrag.pressProgress
                                        InnerShadow(
                                            radius = 4f.dp * p,
                                            color = Color.Black.copy(alpha = 0.22f * p)
                                        )
                                    },
                                    layerBlock = {
                                        val p = dampedDrag.pressProgress
                                        val searchReveal = ((0.35f - searchAnim.value) / 0.35f).coerceIn(0f, 1f)
                                        alpha = ((p * 5f).coerceIn(0f, 1f) * searchReveal)
                                        val w = (computeMainWidthPx() - innerPadPx * 2f).coerceAtLeast(0f)
                                        val slotW = w / itemCount.toFloat()
                                        translationX = dampedDrag.value.coerceIn(0f, (itemCount - 1).toFloat()) * slotW
                                        // Gentle, refined liquid stretch while moving fast (never overly rubbery)
                                        val v = dampedDrag.velocity / 10f
                                        scaleX = 1f / (1f - (v * 0.22f).fastCoerceIn(-0.065f, 0.065f))
                                        scaleY = 1f - (v * 0.09f).fastCoerceIn(-0.04f, 0.04f)
                                    },
                                    onDrawSurface = {
                                        val p = dampedDrag.pressProgress
                                        drawRect(Color.White.copy(alpha = 0.02f * p))
                                    }
                                )
                        )
                    }

                    // Layer B: Collapsed single active-tab icon button on the LEFT (never shown while searching or closing search)
                    if (!showSearchContent) {
                        val activeItem = mainNavItems.getOrElse(selectedIndex) { mainNavItems.first() }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .graphicsLayer {
                                    val a = (((collapseAnim.value - 0.35f) / 0.65f) * (1f - searchAnim.value * 4f)).coerceIn(0f, 1f)
                                    alpha = a
                                    val s = 0.80f + (0.20f * a)
                                    scaleX = s
                                    scaleY = s
                                }
                                .then(
                                    if (showCollapsed) {
                                        Modifier.clickable(onClick = onExpandFromCollapse)
                                    } else {
                                        Modifier
                                    }
                                )
                                .testTag("nav_bar_expand_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = activeItem.selectedIcon,
                                contentDescription = "Rozwiń nawigację",
                                tint = TextPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                if (showSearchContent) {
                    // Layer C: Clean inline search input with adaptive contrast based on live backdrop luminance
                    var searchBoundsInWindow by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
                    val useDarkSearchInk = rememberAdaptiveDarkForeground(
                        active = isSearchOpen && showSearchContent,
                        boundsInWindow = searchBoundsInWindow
                    )
                    val targetSearchTextColor = if (useDarkSearchInk) Color(0xFF0F0F0F) else Color.White
                    val targetSearchIconColor = if (useDarkSearchInk) Color(0xFF0F0F0F).copy(alpha = 0.90f) else Color.White.copy(alpha = 0.92f)
                    val targetSearchPlaceholderColor = if (useDarkSearchInk) Color(0xFF0F0F0F).copy(alpha = 0.68f) else Color.White.copy(alpha = 0.74f)
                    val searchTextColor by animateColorAsState(targetSearchTextColor, tween(180), label = "searchTextInk")
                    val searchIconColor by animateColorAsState(targetSearchIconColor, tween(180), label = "searchIconInk")
                    val searchPlaceholderColor by animateColorAsState(targetSearchPlaceholderColor, tween(180), label = "searchPlaceholderInk")

                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { coords ->
                                searchBoundsInWindow = coords.boundsInWindow()
                            }
                            .padding(start = 16.dp, end = 8.dp)
                            .graphicsLayer {
                                // Fade search field out cleanly before tabs fade back in (sf <= 0.35f)
                                val a = ((searchAnim.value - 0.35f) / 0.65f).coerceIn(0f, 1f)
                                alpha = a
                                translationY = (1f - a) * 4.dp.toPx()
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = searchIconColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = searchPlaceholder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = searchPlaceholderColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            var searchFieldValue by remember {
                                mutableStateOf(
                                    androidx.compose.ui.text.input.TextFieldValue(
                                        text = searchQuery,
                                        selection = androidx.compose.ui.text.TextRange(searchQuery.length)
                                    )
                                )
                            }
                            LaunchedEffect(searchQuery) {
                                if (searchFieldValue.text != searchQuery) {
                                    searchFieldValue = androidx.compose.ui.text.input.TextFieldValue(
                                        text = searchQuery,
                                        selection = androidx.compose.ui.text.TextRange(searchQuery.length)
                                    )
                                }
                            }
                            LaunchedEffect(isSearchOpen) {
                                if (isSearchOpen) {
                                    val len = searchQuery.length
                                    if (searchFieldValue.text != searchQuery ||
                                        searchFieldValue.selection.start != len ||
                                        searchFieldValue.selection.end != len
                                    ) {
                                        searchFieldValue = searchFieldValue.copy(
                                            text = searchQuery,
                                            selection = androidx.compose.ui.text.TextRange(len)
                                        )
                                    }
                                }
                            }
                            BasicTextField(
                                value = searchFieldValue,
                                onValueChange = { next ->
                                    searchFieldValue = next
                                    if (next.text != searchQuery) {
                                        onSearchQueryChange(next.text)
                                    }
                                },
                                // Prevent re-focusing mid-flight while IME is sliding down (stops bounce jump)
                                enabled = !(keepSearchOpenWithoutIme && !sawImeCloseAfterKeepOpen),
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = searchTextColor),
                                cursorBrush = SolidColor(searchTextColor),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        onSearchSubmit()
                                        if (searchQuery.isNotBlank()) {
                                            dismissKeyboardKeepSearch()
                                        } else {
                                            keepSearchOpenWithoutIme = false
                                            sawImeCloseAfterKeepOpen = false
                                            latestOnSearchAutoClose()
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .testTag("floating_search_input")
                            )
                        }
                        if (searchQuery.isNotEmpty() && !keepSearchOpenWithoutIme) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("floating_search_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Clear,
                                    contentDescription = "Wyczyść tekst",
                                    tint = searchIconColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                    }
                }
            }

            // Right standalone circular Liquid Glass action button:
            // - Search closed: Search loupe (neutral glass)
            // - Search open + keyboard visible: Blue tinted Checkmark (hides keyboard, keeps search open)
            // - Search open + keyboard hidden: Red tinted Trash (clears query & animates back to navbar)
            val latestOnSearchToggle by rememberUpdatedState(onSearchToggle)
            val latestOnQueryChange by rememberUpdatedState(onSearchQueryChange)
            val isSearchModeVisual = isSearchOpen || (showSearchContent && searchAnim.value > 0.25f)
            val showRedTrash = isSearchOpen && hasQueryText && keepSearchOpenWithoutIme
            val showBlueCheck = isSearchOpen && hasQueryText && !keepSearchOpenWithoutIme
            val rightTintTarget = when {
                showRedTrash -> Color(0xFFFF453A).copy(alpha = 0.58f)
                showBlueCheck -> Color(0xFF0A84FF).copy(alpha = 0.58f)
                else -> glassTint
            }
            val rightCircleTint by animateColorAsState(
                targetValue = rightTintTarget,
                animationSpec = tween(durationMillis = 190, easing = crispDecelerate),
                label = "nav_right_circle_tint"
            )
            val rightIconState = when {
                showRedTrash -> 2
                showBlueCheck -> 1
                else -> 0
            }
            if (rightButtonAnim.value > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .zIndex(0f)
                        .offset {
                            IntOffset((computeMainWidthPx() + pillGapPx).roundToInt(), 0)
                        }
                        .size(pillSize)
                        .graphicsLayer {
                            val vis = rightButtonAnim.value.coerceIn(0f, 1f)
                            alpha = vis
                            val s = 0.68f + (0.32f * vis)
                            scaleX = s
                            scaleY = s
                        }
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { pillShape },
                            effects = {
                                vibrancy()
                                blur(14f.dp.toPx())
                                lens(
                                    refractionHeight = 16f.dp.toPx(),
                                    refractionAmount = 20f.dp.toPx(),
                                    chromaticAberration = false
                                )
                            },
                            highlight = { Highlight.Default.copy(alpha = 0.78f) },
                            shadow = {
                                Shadow(
                                    radius = 14f.dp,
                                    color = Color.Black.copy(alpha = 0.34f)
                                )
                            },
                            onDrawSurface = {
                                drawRect(rightCircleTint)
                            }
                        )
                        .clip(pillShape)
                        .clickable(enabled = showRightActionButton) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            when {
                                showRedTrash -> {
                                    keepSearchOpenWithoutIme = false
                                    sawImeCloseAfterKeepOpen = false
                                    latestOnQueryChange("")
                                    latestOnSearchAutoClose()
                                }
                                showBlueCheck -> {
                                    dismissKeyboardKeepSearch()
                                }
                                !showSearchContent -> {
                                    latestOnSearchToggle()
                                }
                            }
                        }
                        .testTag(
                            when {
                                showRedTrash -> "nav_search_trash_button"
                                showBlueCheck -> "nav_search_done_button"
                                else -> "nav_search_button"
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.animation.Crossfade(
                        targetState = rightIconState,
                        animationSpec = tween(durationMillis = 150),
                        label = "nav_right_icon_crossfade"
                    ) { mode ->
                        when (mode) {
                            2 -> Icon(
                                imageVector = VaultIcons.DeleteOutlined,
                                contentDescription = "Wyczyść i zamknij wyszukiwanie",
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                            1 -> Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Schowaj klawiaturę",
                                tint = Color.White,
                                modifier = Modifier.size(23.dp)
                            )
                            else -> Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "Szukaj",
                                tint = Color.White,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReportLazyGridScrollCollapse(
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    onCollapsedChanged: (Boolean) -> Unit
) {
    val latestCallback by rememberUpdatedState(onCollapsedChanged)
    LaunchedEffect(gridState) {
        var lastIndex = gridState.firstVisibleItemIndex
        var lastOffset = gridState.firstVisibleItemScrollOffset
        androidx.compose.runtime.snapshotFlow {
            gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        }.collect { (idx, off) ->
            if (idx == 0 && off < 24) {
                latestCallback(false)
            } else if (idx > lastIndex || (idx == lastIndex && off > lastOffset + 12)) {
                latestCallback(true)
            } else if (idx < lastIndex || (idx == lastIndex && off < lastOffset - 12)) {
                latestCallback(false)
            }
            lastIndex = idx
            lastOffset = off
        }
    }
}

@Composable
fun ReportScrollStateCollapse(
    scrollState: androidx.compose.foundation.ScrollState,
    onCollapsedChanged: (Boolean) -> Unit
) {
    val latestCallback by rememberUpdatedState(onCollapsedChanged)
    LaunchedEffect(scrollState) {
        var lastValue = scrollState.value
        androidx.compose.runtime.snapshotFlow { scrollState.value }.collect { value ->
            if (value < 24) {
                latestCallback(false)
            } else if (value > lastValue + 12) {
                latestCallback(true)
            } else if (value < lastValue - 12) {
                latestCallback(false)
            }
            lastValue = value
        }
    }
}

val AmoledBlack = Color(0xFF000000)
val AmoledNeutralFallback = Color(0xFF3F3F3F)

@Composable
fun CardArtwork(
    card: CardCatalogEntity,
    highRes: Boolean = false,
    modifier: Modifier = Modifier,
    onDominantColor: ((Color?) -> Unit)? = null
) {
    val url = if (highRes) card.highResImageUrl() else card.thumbnailImageUrl()
    val context = LocalContext.current
    val scope = if (onDominantColor != null) rememberCoroutineScope() else null
    var imageError by remember(url) { mutableStateOf(false) }

    if (onDominantColor != null) {
        LaunchedEffect(url) {
            if (url == null) {
                onDominantColor(null)
            } else {
                SetImageColorExtractor.getCachedColor(url)?.let { cached ->
                    onDominantColor(cached)
                }
            }
        }
    }

    Box(
        modifier = modifier
            .aspectRatio(2.5f / 3.5f)
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(
                    listOf(VaultSurfaceElevated, ObsidianBg)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        if (url != null) {
            val request = remember(url, context, highRes, onDominantColor != null) {
                ImageRequest.Builder(context)
                    .data(url)
                    .memoryCacheKey(if (highRes) "${url}_hi" else "${url}_thumb")
                    .diskCacheKey(url)
                    .allowRgb565(true)
                    .apply {
                        if (!highRes) {
                            // Downsample grid thumbnails to prevent decoding full 720x1000 bitmaps during fast scroll
                            size(280, 392)
                            precision(coil.size.Precision.INEXACT)
                            crossfade(false)
                        } else {
                            crossfade(true)
                        }
                    }
                    .allowHardware(onDominantColor == null)
                    .build()
            }
            if (imageError) {
                CardFallbackPlaceholder(card = card)
            }
            coil.compose.AsyncImage(
                model = request,
                contentDescription = "${card.name} ${card.displayNumber}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onSuccess = if (onDominantColor != null && scope != null) {
                    { success ->
                        imageError = false
                        scope.launch {
                            val accent = SetImageColorExtractor.extractDominantAccentColor(
                                cacheKey = url,
                                drawable = success.result.drawable
                            )
                            onDominantColor(accent)
                        }
                    }
                } else {
                    { if (imageError) imageError = false }
                },
                onError = {
                    imageError = true
                    onDominantColor?.invoke(null)
                }
            )
        } else {
            CardFallbackPlaceholder(card = card)
        }
    }
}

@Composable
fun SealedArtwork(
    sealed: SealedProductEntity,
    modifier: Modifier = Modifier
) {
    val url = sealed.imageUrl?.takeIf { it.isNotBlank() }
    val context = LocalContext.current
    val hasImage = url != null
    var imageError by remember(url) { mutableStateOf(false) }

    // Studio Showcase Plate: white-background sealed product photos blend seamlessly into a
    // clean rounded alabaster/white pedestal with subtle edge vignette instead of a harsh cutout box.
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (hasImage && !imageError) {
                    Brush.verticalGradient(
                        listOf(Color(0xFFFFFFFF), Color(0xFFF6F7FA))
                    )
                } else {
                    Brush.verticalGradient(
                        listOf(VaultSurfaceElevated, ObsidianBg)
                    )
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (url != null) {
            val request = remember(url, context) {
                ImageRequest.Builder(context)
                    .data(url)
                    .memoryCacheKey("${url}_sealed_thumb")
                    .diskCacheKey(url)
                    .size(320, 320)
                    .precision(coil.size.Precision.INEXACT)
                    .allowRgb565(true)
                    .crossfade(false)
                    .build()
            }
            if (imageError) {
                SealedFallbackPlaceholder(sealed = sealed)
            }
            coil.compose.AsyncImage(
                model = request,
                contentDescription = sealed.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(9.dp),
                onSuccess = { if (imageError) imageError = false },
                onError = { imageError = true }
            )
            // Subtle bottom edge vignette so the bright studio plate integrates smoothly with dark UI
            if (!imageError) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.03f),
                                0.18f to Color.Transparent,
                                0.82f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.07f)
                            )
                        )
                )
            }
        } else {
            SealedFallbackPlaceholder(sealed = sealed)
        }
    }
}

@Composable
private fun SealedFallbackPlaceholder(sealed: SealedProductEntity) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = sealed.setCode,
            style = MaterialTheme.typography.labelSmall,
            color = CyanAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = sealed.name,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun SetIconBadge(
    set: SetEntity,
    modifier: Modifier = Modifier,
    width: Dp = 64.dp,
    height: Dp = 38.dp,
    onDominantColor: ((Color?) -> Unit)? = null
) {
    val logoUrl = set.logoImageUrl()
    val symbolUrl = set.symbolImageUrl()
    val context = LocalContext.current
    val scope = if (onDominantColor != null) rememberCoroutineScope() else null

    var logoFailed by remember(logoUrl) { mutableStateOf(false) }
    var symbolFailed by remember(symbolUrl) { mutableStateOf(false) }

    val activeUrl = when {
        logoUrl != null && !logoFailed -> logoUrl
        symbolUrl != null && !symbolFailed -> symbolUrl
        else -> null
    }
    val isSymbol = activeUrl != null && activeUrl == symbolUrl && (logoUrl == null || logoFailed)

    if (onDominantColor != null) {
        LaunchedEffect(activeUrl, isSymbol) {
            if (activeUrl == null || isSymbol) {
                onDominantColor(null)
            } else {
                SetImageColorExtractor.getCachedColor(activeUrl)?.let { cached ->
                    onDominantColor(cached)
                }
            }
        }
    }

    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .testTag("set_icon_${set.setId}"),
        contentAlignment = Alignment.Center
    ) {
        if (activeUrl != null) {
            val request = remember(activeUrl, context, onDominantColor != null) {
                ImageRequest.Builder(context)
                    .data(activeUrl)
                    .memoryCacheKey("${activeUrl}_set_icon")
                    .diskCacheKey(activeUrl)
                    .size(160, 120)
                    .precision(coil.size.Precision.INEXACT)
                    .allowRgb565(false)
                    .allowHardware(onDominantColor == null)
                    .crossfade(false)
                    .build()
            }
            coil.compose.AsyncImage(
                model = request,
                contentDescription = "Logo setu ${set.name}",
                contentScale = ContentScale.Fit,
                colorFilter = if (isSymbol) ColorFilter.tint(TextPrimary.copy(alpha = 0.88f)) else null,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = if (isSymbol) 8.dp else 2.dp,
                        vertical = if (isSymbol) 5.dp else 2.dp
                    )
                    .clip(RoundedCornerShape(6.dp)),
                onSuccess = if (onDominantColor != null && scope != null) {
                    { success ->
                        if (!isSymbol) {
                            scope.launch {
                                val accent = SetImageColorExtractor.extractDominantAccentColor(
                                    cacheKey = activeUrl,
                                    drawable = success.result.drawable
                                )
                                onDominantColor(accent)
                            }
                        } else {
                            onDominantColor(null)
                        }
                    }
                } else {
                    null
                },
                onError = {
                    if (!isSymbol) {
                        logoFailed = true
                    } else {
                        symbolFailed = true
                        onDominantColor?.invoke(null)
                    }
                }
            )
        } else {
            SetDarkFallbackEmblem(modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun SetDarkFallbackEmblem(
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(id = R.drawable.pokemon_tcg_logo_fallback),
        contentDescription = "Pokémon TCG",
        contentScale = ContentScale.Fit,
        modifier = modifier.padding(horizontal = 2.dp, vertical = 2.dp)
    )
}

@Composable
private fun CardFallbackPlaceholder(card: CardCatalogEntity) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(5.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = card.displayNumber,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = CyanAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = card.name,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = card.setName,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 8.sp),
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddOrEditCardSheet(
    card: CardCatalogEntity,
    variantCards: List<CardCatalogEntity> = listOf(card),
    initialEntry: CollectionItemEntity? = null,
    title: String = if (initialEntry == null) "Dodaj do kolekcji" else "Edytuj egzemplarz",
    showLanguageBadge: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (variant: CardVariant, condition: CardCondition, quantity: Int) -> Unit = { _, _, _ -> },
    onConfirmWithCard: ((selectedCard: CardCatalogEntity, variant: CardVariant, condition: CardCondition, quantity: Int, purchasePricePln: Double) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val orderedPrintVariants = remember(card, variantCards) {
        val pool = if (variantCards.any { it.cardId == card.cardId }) variantCards else (listOf(card) + variantCards)
        pool.distinctBy { it.cardId }.sortedPrintVariants()
    }
    val basePrintName = orderedPrintVariants.firstOrNull()?.name ?: card.name
    var activeCard by remember(card.cardId, initialEntry?.id) {
        mutableStateOf(card)
    }

    val availableVariants = remember(activeCard, initialEntry) {
        val base = activeCard.availableVariants().toMutableList()
        initialEntry?.let { entry ->
            val currentVar = runCatching { CardVariant.valueOf(entry.variant) }.getOrNull()
            if (currentVar != null && !base.contains(currentVar)) {
                base.add(currentVar)
            }
        }
        base
    }

    var selectedVariant by remember(activeCard.cardId, initialEntry) {
        mutableStateOf(
            initialEntry?.let { runCatching { CardVariant.valueOf(it.variant) }.getOrNull() }
                ?: availableVariants.first()
        )
    }
    var selectedCondition by remember(initialEntry) {
        mutableStateOf(
            initialEntry?.let { runCatching { CardCondition.valueOf(it.condition) }.getOrNull() }
                ?: CardCondition.NM
        )
    }
    var quantity by remember(initialEntry) {
        mutableIntStateOf(initialEntry?.quantity?.coerceAtLeast(1) ?: 1)
    }
    var purchasePriceInput by remember(initialEntry) {
        mutableStateOf(
            initialEntry?.purchasePricePln?.takeIf { it > 0.0 }?.let {
                String.format(java.util.Locale.US, "%.2f", it)
            }.orEmpty()
        )
    }

    val normalizedRarity = activeCard.normalizedRarityBucket()
    val sheetLangLabel = activeCard.cardLanguage().shortBadge

    val predictiveBackProgress = remember { Animatable(0f) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = VaultSheetShape,
        dragHandle = { VaultDragHandle() },
        tonalElevation = 0.dp,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = VaultSurfaceElevated,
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
            } catch (_: kotlinx.coroutines.CancellationException) {
                predictiveBackProgress.animateTo(0f, tween(130))
            }
        }
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
            val scrollGuard = rememberBottomSheetScrollGuard()
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .nestedScroll(scrollGuard)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Zamknij",
                        tint = TextSecondary
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AmoledBlack,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CardArtwork(
                        card = activeCard,
                        highRes = false,
                        modifier = Modifier.width(78.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        val hasDisplaySetName = activeCard.setName.isNotBlank() &&
                            !activeCard.setName.equals("Custom", ignoreCase = true)
                        TitleWithLanguageTag(
                            title = activeCard.name,
                            languageBadge = sheetLangLabel,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2
                        )
                        Text(
                            text = if (hasDisplaySetName) "${activeCard.setName} · ${activeCard.displayNumber}" else activeCard.displayNumber,
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = normalizedRarity,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (initialEntry == null && orderedPrintVariants.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Rodzaj karty (${orderedPrintVariants.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        orderedPrintVariants.forEachIndexed { idx, printOption ->
                            val label = printOption.printVariantLabel(basePrintName)
                            SheetSelectableChip(
                                label = label,
                                selected = activeCard.cardId == printOption.cardId,
                                onClick = { activeCard = printOption },
                                modifier = Modifier.testTag("card_print_variant_chip_$idx")
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Wariant wykończenia",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    availableVariants.forEach { variant ->
                        val selected = selectedVariant == variant
                        SheetSelectableChip(
                            label = variant.labelPl,
                            selected = selected,
                            onClick = { selectedVariant = variant },
                            modifier = Modifier.testTag("variant_chip_${variant.name.lowercase()}")
                        )
                    }
                }
                if (!activeCard.hasReverse) {
                    Text(
                        text = "Wariant Reverse Holo nie występuje dla tej karty w katalogu kart.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Stan karty",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CardCondition.entries.forEach { condition ->
                        val selected = selectedCondition == condition
                        SheetSelectableChip(
                            label = condition.label,
                            selected = selected,
                            onClick = { selectedCondition = condition },
                            horizontalPadding = 4.dp,
                            fillMaxWidth = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("condition_chip_${condition.label.lowercase()}")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ilość egzemplarzy",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AmoledBlack,
                    modifier = Modifier.height(52.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        IconButton(
                            onClick = { if (quantity > 1) quantity-- },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("qty_minus_button")
                        ) {
                            Icon(
                                imageVector = VaultIcons.Remove,
                                contentDescription = "Zmniejsz ilość",
                                tint = if (quantity > 1) TextPrimary else TextMuted
                            )
                        }
                        Text(
                            text = com.example.ui.util.Formatters.formatInt(quantity),
                            style = TabularNumberStyle.copy(
                                fontSize = MaterialTheme.typography.titleMedium.fontSize,
                                fontWeight = FontWeight.Bold
                            ),
                            color = TextPrimary,
                            modifier = Modifier.width(32.dp),
                            textAlign = TextAlign.Center
                        )
                        IconButton(
                            onClick = { quantity++ },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("qty_plus_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Zwiększ ilość",
                                tint = TextPrimary
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Cena zakupu za 1 szt. (PLN, opcjonalnie)",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = purchasePriceInput,
                    onValueChange = { raw ->
                        if (raw.all { it.isDigit() || it == '.' || it == ',' }) {
                            purchasePriceInput = raw
                        }
                    },
                    placeholder = { Text("np. 25.00", color = TextMuted) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanAccent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = AmoledBlack,
                        unfocusedContainerColor = AmoledBlack,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_purchase_price_input")
                )
            }

            Button(
                onClick = {
                    val parsedPurchasePrice = purchasePriceInput
                        .trim()
                        .replace(',', '.')
                        .toDoubleOrNull()
                        ?.takeIf { it > 0.0 }
                        ?: 0.0
                    if (onConfirmWithCard != null) {
                        onConfirmWithCard(activeCard, selectedVariant, selectedCondition, quantity, parsedPurchasePrice)
                    } else {
                        onConfirm(selectedVariant, selectedCondition, quantity)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TextPrimary,
                    contentColor = ObsidianBg
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("confirm_card_action_button")
            ) {
                Text(
                    text = if (initialEntry == null) "Zapisz w kolekcji" else "Zaktualizuj egzemplarz",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddOrEditSealedSheet(
    sealed: SealedProductEntity,
    initialEntry: SealedCollectionItemEntity? = null,
    title: String = if (initialEntry == null) "Dodaj produkt do kolekcji" else "Edytuj produkt",
    showLanguageBadge: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (condition: CardCondition, quantity: Int, purchasePricePln: Double) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedCondition by remember(initialEntry) {
        mutableStateOf(
            initialEntry?.let { runCatching { CardCondition.valueOf(it.condition) }.getOrNull() }
                ?: CardCondition.NM
        )
    }
    var quantity by remember(initialEntry) {
        mutableIntStateOf(initialEntry?.quantity?.coerceAtLeast(1) ?: 1)
    }
    var purchasePriceInput by remember(initialEntry) {
        mutableStateOf(
            initialEntry?.purchasePricePln?.takeIf { it > 0.0 }?.let {
                String.format(java.util.Locale.US, "%.2f", it)
            }.orEmpty()
        )
    }
    val sheetLangLabel = sealed.cardLanguage().shortBadge

    val predictiveBackProgress = remember { Animatable(0f) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = VaultSheetShape,
        dragHandle = { VaultDragHandle() },
        tonalElevation = 0.dp,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = VaultSurfaceElevated,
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
            } catch (_: kotlinx.coroutines.CancellationException) {
                predictiveBackProgress.animateTo(0f, tween(130))
            }
        }
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
            val scrollGuard = rememberBottomSheetScrollGuard()
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .nestedScroll(scrollGuard)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Zamknij",
                        tint = TextSecondary
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AmoledBlack,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SealedArtwork(
                        sealed = sealed,
                        modifier = Modifier.width(78.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        val hasDisplaySetName = sealed.setName.isNotBlank() &&
                            !sealed.setName.equals("Custom", ignoreCase = true)
                        TitleWithLanguageTag(
                            title = sealed.name,
                            languageBadge = sheetLangLabel,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2
                        )
                        if (hasDisplaySetName) {
                            Text(
                                text = sealed.setName,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Ilość sztuk",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AmoledBlack,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { if (quantity > 1) quantity-- },
                            enabled = quantity > 1,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("sealed_qty_minus")
                        ) {
                            Text(
                                text = "−",
                                style = MaterialTheme.typography.titleLarge,
                                color = if (quantity > 1) TextPrimary else TextMuted
                            )
                        }
                        Text(
                            text = "$quantity",
                            style = TabularNumberStyle.copy(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = TextPrimary
                        )
                        IconButton(
                            onClick = { quantity++ },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("sealed_qty_plus")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Zwiększ ilość",
                                tint = TextPrimary
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Cena zakupu za 1 szt. (PLN, opcjonalnie)",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = purchasePriceInput,
                    onValueChange = { raw ->
                        if (raw.all { it.isDigit() || it == '.' || it == ',' }) {
                            purchasePriceInput = raw
                        }
                    },
                    placeholder = { Text("np. 249.99", color = TextMuted) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanAccent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = AmoledBlack,
                        unfocusedContainerColor = AmoledBlack,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sealed_purchase_price_input")
                )
            }

            Button(
                onClick = {
                    val parsedPurchasePrice = purchasePriceInput
                        .trim()
                        .replace(',', '.')
                        .toDoubleOrNull()
                        ?.takeIf { it > 0.0 }
                        ?: 0.0
                    onConfirm(selectedCondition, quantity, parsedPurchasePrice)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TextPrimary,
                    contentColor = ObsidianBg
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("confirm_sealed_action_button")
            ) {
                Text(
                    text = if (initialEntry == null) "Zapisz w kolekcji" else "Zaktualizuj produkt",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }
            }
        }
    }
}

/**
 * Prevents Material 3 1.4 ModalBottomSheet from bouncing/oscillating up and down when
 * swiping upward, while ensuring a single downward swipe closes the sheet reliably.
 *
 * Place `.nestedScroll(scrollGuard)` BEFORE `.verticalScroll(scrollState)` so unconsumed
 * upward drag/fling deltas are swallowed before reaching ModalBottomSheet's
 * ConsumeSwipeWithinBottomSheetBoundsNestedScrollConnection (which otherwise forwards
 * negative velocity into the spring-based SheetState.settle()).
 */
@Composable
fun rememberBottomSheetScrollGuard(
    scrollState: androidx.compose.foundation.ScrollState? = null,
    onQuickDismiss: (() -> Unit)? = null
): NestedScrollConnection {
    val density = LocalDensity.current
    val topDismissVelocityPx = with(density) { 150.dp.toPx() }
    val strongDismissVelocityPx = with(density) { 320.dp.toPx() }
    val topDismissDragPx = with(density) { 80.dp.toPx() }
    val strongDismissDragPx = with(density) { 110.dp.toPx() }
    val latestOnQuickDismiss by rememberUpdatedState(onQuickDismiss)
    val latestScrollState by rememberUpdatedState(scrollState)
    return remember(topDismissVelocityPx, strongDismissVelocityPx, topDismissDragPx, strongDismissDragPx) {
        object : NestedScrollConnection {
            private var lastInnerScrollTopMs = 0L
            private var unconsumedDownPx = 0f

            private fun hasRecentInnerScroll(nowMs: Long): Boolean {
                val last = lastInnerScrollTopMs
                return last > 0L && (nowMs - last) <= 180L
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val nowMs = android.os.SystemClock.uptimeMillis()
                if (source == NestedScrollSource.UserInput) {
                    if (consumed.y > 4f) {
                        lastInnerScrollTopMs = nowMs
                    }
                    if (available.y > 0f) {
                        val atTop = latestScrollState?.value == 0
                        // If a fresh pull-down starts already at the top after the previous scroll settled,
                        // clear stale inner-scroll state so a single swipe closes immediately.
                        if (atTop && consumed.y == 0f && !hasRecentInnerScroll(nowMs)) {
                            lastInnerScrollTopMs = 0L
                        }
                        unconsumedDownPx += available.y
                    } else if (available.y < 0f || consumed.y < -4f) {
                        unconsumedDownPx = 0f
                    }
                }
                // Always swallow unconsumed upward drag/fling so the sheet never shoots upward or bounces.
                if (available.y < 0f) {
                    return Offset(0f, available.y)
                }
                // Swallow weak residual downward fling frames only when a pure inner scroll just reached top
                // (never block an active downward pull-to-dismiss drag!).
                if (available.y > 0f &&
                    source == NestedScrollSource.SideEffect &&
                    unconsumedDownPx == 0f &&
                    hasRecentInnerScroll(nowMs)
                ) {
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val nowMs = android.os.SystemClock.uptimeMillis()
                val hadRecentInnerScroll = hasRecentInnerScroll(nowMs)
                val draggedDownPx = unconsumedDownPx
                lastInnerScrollTopMs = 0L
                unconsumedDownPx = 0f
                // Never forward upward velocity into M3 1.4's spring-based SheetState.settle().
                if (available.y < 0f) {
                    return Velocity(0f, available.y)
                }
                val dismissCallback = latestOnQuickDismiss
                if (dismissCallback != null) {
                    val shouldDismissFromTop = !hadRecentInnerScroll &&
                        (available.y >= topDismissVelocityPx || draggedDownPx >= topDismissDragPx)
                    val shouldDismissAfterScroll = hadRecentInnerScroll &&
                        (available.y >= strongDismissVelocityPx || draggedDownPx >= strongDismissDragPx)
                    if (shouldDismissFromTop || shouldDismissAfterScroll) {
                        dismissCallback()
                        return Velocity(0f, available.y)
                    }
                }
                // Block only gentle residual downward velocity right after inner content scrolled to top.
                if (available.y > 0f && hadRecentInnerScroll && available.y < strongDismissVelocityPx) {
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }
        }
    }
}

/**
 * Periodically samples a tiny 16x4 strip of the live rendered window behind the search pill
 * via PixelCopy (API 26+) on a background HandlerThread, returning true when the backdrop is
 * bright enough that dark ink gives better legibility than white ink.
 * Zero work is performed when `active` is false.
 */
@Composable
private fun rememberAdaptiveDarkForeground(
    active: Boolean,
    boundsInWindow: androidx.compose.ui.geometry.Rect?
): Boolean {
    var useDarkInk by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val view = LocalView.current
    val latestBounds by rememberUpdatedState(boundsInWindow)

    val activityWindow = remember(context) {
        var ctx = context
        var found: android.view.Window? = null
        while (ctx is android.content.ContextWrapper) {
            if (ctx is android.app.Activity) {
                found = ctx.window
                break
            }
            ctx = ctx.baseContext
        }
        found
    }

    LaunchedEffect(active, activityWindow, view) {
        if (!active || activityWindow == null || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) {
            useDarkInk = false
            return@LaunchedEffect
        }
        val thread = android.os.HandlerThread("SearchLuminanceSampler").apply { start() }
        val handler = android.os.Handler(thread.looper)
        val sampleBitmap = android.graphics.Bitmap.createBitmap(16, 4, android.graphics.Bitmap.Config.ARGB_8888)
        val pixels = IntArray(16 * 4)
        try {
            kotlinx.coroutines.delay(90L)
            while (true) {
                val b = latestBounds
                val decorView = activityWindow.decorView
                if (b != null && decorView.width > 0 && decorView.height > 0) {
                    val insetX = (b.width * 0.12f).roundToInt()
                    val insetY = (b.height * 0.22f).roundToInt()
                    val left = (b.left.roundToInt() + insetX).coerceIn(0, decorView.width - 1)
                    val top = (b.top.roundToInt() + insetY).coerceIn(0, decorView.height - 1)
                    val right = (b.right.roundToInt() - insetX).coerceIn(left + 1, decorView.width)
                    val bottom = (b.bottom.roundToInt() - insetY).coerceIn(top + 1, decorView.height)
                    val rect = android.graphics.Rect(left, top, right, bottom)
                    if (rect.width() > 4 && rect.height() > 4) {
                        val lum = kotlinx.coroutines.suspendCancellableCoroutine<Float?> { cont ->
                            try {
                                android.view.PixelCopy.request(
                                    activityWindow,
                                    rect,
                                    sampleBitmap,
                                    { copyResult ->
                                        if (!cont.isActive) return@request
                                        if (copyResult == android.view.PixelCopy.SUCCESS) {
                                            sampleBitmap.getPixels(pixels, 0, 16, 0, 0, 16, 4)
                                            var sum = 0.0
                                            for (px in pixels) {
                                                val r = ((px shr 16) and 0xFF) / 255.0
                                                val g = ((px shr 8) and 0xFF) / 255.0
                                                val bl = (px and 0xFF) / 255.0
                                                sum += 0.2126 * r + 0.7152 * g + 0.0722 * bl
                                            }
                                            cont.resumeWith(Result.success((sum / pixels.size).toFloat()))
                                        } else {
                                            cont.resumeWith(Result.success(null))
                                        }
                                    },
                                    handler
                                )
                            } catch (_: Throwable) {
                                if (cont.isActive) cont.resumeWith(Result.success(null))
                            }
                        }
                        if (lum != null) {
                            useDarkInk = when {
                                useDarkInk && lum < 0.42f -> false
                                !useDarkInk && lum > 0.54f -> true
                                else -> useDarkInk
                            }
                        }
                    }
                }
                kotlinx.coroutines.delay(220L)
            }
        } finally {
            // Recycle bitmap on the same handler thread after any in-flight PixelCopy completes.
            handler.post {
                sampleBitmap.recycle()
                thread.quitSafely()
            }
        }
    }
    return useDarkInk
}

@Composable
private fun SheetSelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 14.dp,
    fillMaxWidth: Boolean = false
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = shape,
            color = if (selected) TextPrimary else AmoledBlack,
            modifier = Modifier
                .then(if (fillMaxWidth) Modifier.fillMaxWidth() else Modifier)
                .height(40.dp)
        ) {
            Box(
                modifier = Modifier.padding(horizontal = horizontalPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (selected) ObsidianBg else TextSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

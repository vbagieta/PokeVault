package com.example.ui.components

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    indicatorPositionProvider: () -> Float,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    onDragPosition: (Float) -> Unit = {},
    isCollapsed: Boolean = false,
    onExpandFromCollapse: () -> Unit = {},
    isSetDetailOpen: Boolean = false,
    onAddCustomClick: () -> Unit = {},
    onScannerClick: () -> Unit = {},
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
    val latestSelected by rememberUpdatedState(selectedIndex)
    val latestShowCollapsed by rememberUpdatedState(isCollapsed && !isSearchOpen)
    val latestIsSearchOpen by rememberUpdatedState(isSearchOpen)
    val latestIsSetDetailOpen by rememberUpdatedState(isSetDetailOpen)
    val latestOnSearchAutoClose by rememberUpdatedState(onSearchAutoClose)
    val latestIndicatorProvider by rememberUpdatedState(indicatorPositionProvider)
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val showCollapsed = isCollapsed && !isSearchOpen

    val pillSize = 56.dp
    val doublePillWidth = 104.dp
    val pillGap = 8.dp
    val pillShape = RoundedCornerShape(32.dp)
    val pillSizePx = with(density) { pillSize.toPx() }
    val doublePillWidthPx = with(density) { doublePillWidth.toPx() }
    val pillGapPx = with(density) { pillGap.toPx() }
    val innerPadPx = with(density) { 4.dp.toPx() }
    val itemCount = mainNavItems.size

    val crispDecelerate = remember { androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f) }

    // Smoothly morph right pill between [Scanner | Search] (1f) and [Search] (0f) when entering/leaving a set
    val setDetailExtraAnim = remember { Animatable(if (isSetDetailOpen) 0f else 1f) }
    LaunchedEffect(isSetDetailOpen) {
        setDetailExtraAnim.animateTo(
            targetValue = if (isSetDetailOpen) 0f else 1f,
            animationSpec = tween(durationMillis = 190, easing = crispDecelerate)
        )
    }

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
    val searchAnim = remember { Animatable(if (isSearchOpen) 1f else 0f) }

    // Start morphing back into the navbar the VERY MOMENT the keyboard begins sliding down,
    // while ignoring dying tails of a previous hide animation so fresh opens never get auto-closed!
    val minRealImePx = with(density) { 120.dp.toPx() }.toInt()
    val imeHideDeltaPx = with(density) { 24.dp.toPx() }.toInt()
    LaunchedEffect(isSearchOpen) {
        if (!isSearchOpen) return@LaunchedEffect
        val openedAtMs = android.os.SystemClock.uptimeMillis()
        var imeSeenFullyOpen = false
        var maxImeBottom = 0
        androidx.compose.runtime.snapshotFlow {
            imeInsets.getBottom(density)
        }.collect { imeBottom ->
            val elapsedMs = android.os.SystemClock.uptimeMillis() - openedAtMs
            if (imeBottom >= minRealImePx && elapsedMs >= 80L) {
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

    LaunchedEffect(isSearchOpen) {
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
            // IMPORTANT: Use Flow.first() — throwing CancellationException would cancel the whole LaunchedEffect!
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
                val navBottom = navInsets.getBottom(this)
                val imeBottom = imeInsets.getBottom(this)
                val extraIme = (imeBottom - navBottom).coerceAtLeast(0)
                translationY = -extraIme.toFloat()
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .height(pillSize)
        ) {
            val totalWidthPx = with(density) { maxWidth.toPx() }

            // Helper computing right pill visibility:
            // - Collection (0f) & Sets (1f): 1f
            // - Chart (2f): 0f (NO magnifying glass on Chart!)
            // - While search input is open: 0f
            fun computeRightPillVis(): Float {
                val pos = latestIndicatorProvider().coerceIn(0f, (itemCount - 1).toFloat())
                val pageVis = (2f - pos).coerceIn(0f, 1f)
                return pageVis * (1f - searchAnim.value)
            }

            // Contextual extra action (+ on Collection, Scanner on Sets overview)
            // Morphs to 0 on Chart (2f) OR inside a Set detail screen
            fun computeExtraActionVis(): Float {
                val pos = latestIndicatorProvider().coerceIn(0f, (itemCount - 1).toFloat())
                val pageExtra = (2f - pos).coerceIn(0f, 1f)
                return pageExtra * setDetailExtraAnim.value
            }

            fun computeRightPillWidthPx(): Float {
                val extra = computeExtraActionVis()
                return pillSizePx + (doublePillWidthPx - pillSizePx) * extra
            }

            // Main pill expands smoothly to full width when on Chart OR when search input is open
            fun computeMainWidthPx(): Float {
                val pos = latestIndicatorProvider().coerceIn(0f, (itemCount - 1).toFloat())
                val pageVis = (2f - pos).coerceIn(0f, 1f)
                val sf = searchAnim.value
                val rightW = computeRightPillWidthPx()
                val rightOccupied = (rightW + pillGapPx) * pageVis
                val expandedMain = (totalWidthPx - rightOccupied).coerceAtLeast(pillSizePx)
                val normalWidth = expandedMain + (pillSizePx - expandedMain) * collapseAnim.value
                return normalWidth + (totalWidthPx - normalWidth) * sf
            }

            // Main Liquid Glass pill anchored to the LEFT edge
            // Width is updated in Modifier.layout (NO recomposition, NO shadow rebuild!)
            // Absorbs taps across its entire rounded area so cards behind it are never clicked
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .layout { measurable, _ ->
                        val w = computeMainWidthPx().roundToInt().coerceAtLeast(pillSizePx.roundToInt())
                        val h = pillSizePx.roundToInt()
                        val placeable = measurable.measure(Constraints.fixed(w, h))
                        layout(w, h) {
                            placeable.placeRelative(0, 0)
                        }
                    }
                    .clip(pillShape)
                    .background(LiquidGlassBase)
                    .background(LiquidGlassSpecularBrush)
                    .border(1.dp, LiquidGlassRimBrush, pillShape)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                // Keep tabs mounted during close crossfade (!isSearchOpen) so they glide right in
                // with zero empty-glass delay and zero pop when showSearchContent becomes false!
                if (!isSearchOpen) {
                    // Layer A: Expanded navigation tabs + GPU-translated white sliding capsule
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                            .graphicsLayer {
                                val cf = collapseAnim.value
                                val sf = searchAnim.value
                                alpha = ((1f - cf * 2.2f) * (1f - sf * 1.45f)).coerceIn(0f, 1f)
                                val s = 1f - (0.06f * cf) - (0.04f * sf)
                                scaleX = s
                                scaleY = s
                            }
                            .pointerInput(Unit) {
                                var draggingLastIdx = -1
                                var lastFrac = latestSelected.toFloat()
                                var dragAllowed = false
                                fun updateDrag(x: Float) {
                                    val w = size.width.coerceAtLeast(1)
                                    val slotW = w.toFloat() / itemCount.toFloat()
                                    val frac = ((x - slotW / 2f) / slotW).coerceIn(0f, (itemCount - 1).toFloat())
                                    lastFrac = frac
                                    latestOnDrag(frac)
                                    val idx = frac.roundToInt().coerceIn(0, mainNavItems.lastIndex)
                                    if (idx != draggingLastIdx) {
                                        draggingLastIdx = idx
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                                detectHorizontalDragGestures(
                                    onDragStart = { offset ->
                                        dragAllowed = !latestShowCollapsed && !latestIsSearchOpen
                                        if (!dragAllowed) return@detectHorizontalDragGestures
                                        draggingLastIdx = latestSelected
                                        updateDrag(offset.x)
                                    },
                                    onHorizontalDrag = { change, _ ->
                                        if (!dragAllowed) return@detectHorizontalDragGestures
                                        change.consume()
                                        updateDrag(change.position.x)
                                    },
                                    onDragEnd = {
                                        if (!dragAllowed) return@detectHorizontalDragGestures
                                        val idx = lastFrac.roundToInt().coerceIn(0, mainNavItems.lastIndex)
                                        latestOnSelect(idx)
                                        draggingLastIdx = -1
                                        dragAllowed = false
                                    },
                                    onDragCancel = {
                                        if (!dragAllowed) return@detectHorizontalDragGestures
                                        latestOnSelect(latestSelected)
                                        draggingLastIdx = -1
                                        dragAllowed = false
                                    }
                                )
                            }
                            .drawBehind {
                                val pos = latestIndicatorProvider().coerceIn(0f, (itemCount - 1).toFloat())
                                val slotW = size.width / itemCount.toFloat()
                                val inset = 1.dp.toPx()
                                val pillW = (slotW - inset * 2f).coerceAtLeast(0f)
                                val pillH = (size.height - inset * 2f).coerceAtLeast(0f)
                                val radius = 26.dp.toPx()
                                drawRoundRect(
                                    color = Color.White,
                                    topLeft = Offset(pos * slotW + inset, inset),
                                    size = Size(pillW, pillH),
                                    cornerRadius = CornerRadius(radius, radius)
                                )
                            }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            mainNavItems.forEachIndexed { idx, item ->
                                val isSelected = idx == selectedIndex
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(26.dp))
                                        .clickable(enabled = !showCollapsed) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            latestOnSelect(idx)
                                        }
                                        .testTag(item.testTag),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label,
                                        tint = if (isSelected) ObsidianBg else TextSecondary,
                                        modifier = Modifier.size(23.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Layer B: Collapsed single active-tab icon button on the LEFT (never shown while searching)
                    val activeItem = mainNavItems.getOrElse(selectedIndex) { mainNavItems.first() }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .graphicsLayer {
                                val a = (((collapseAnim.value - 0.35f) / 0.65f) * (1f - searchAnim.value * 2.5f)).coerceIn(0f, 1f)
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
                if (showSearchContent) {
                    // Layer C: Clean inline search input with text clear "X" (hidden on back gesture)
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 16.dp, end = 8.dp)
                            .graphicsLayer {
                                val a = ((searchAnim.value - 0.12f) / 0.88f).coerceIn(0f, 1f)
                                alpha = a
                                translationY = (1f - a) * 4.dp.toPx()
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = TextSecondary,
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
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                                cursorBrush = SolidColor(TextPrimary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .testTag("floating_search_input")
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("floating_search_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Clear,
                                    contentDescription = "Wyczyść tekst",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                    }
                }
            }

            // Right Liquid Glass action pill:
            // - Collection (page 0): [ + | 🔍 ]
            // - Sets overview (page 1, no set open): [ Scanner | 🔍 ]
            // - Set detail (page 1, set open): [ 🔍 ] circle
            // - Chart (page 2): HIDDEN (no magnifying glass on Chart!)
            // Kept composed while closing search so it fades/scales smoothly into its final target slot
            // simultaneously as the search pill contracts (ZERO pop after IME hides!).
            val isRightPillVisiblePage = selectedIndex != 2
            val canClickRightPill = isRightPillVisiblePage && !isSearchOpen && !showSearchContent
            val hasExtraActionHere = canClickRightPill && (selectedIndex == 0 || (selectedIndex == 1 && !isSetDetailOpen))
            val latestOnAddCustom by rememberUpdatedState(onAddCustomClick)
            val latestOnScanner by rememberUpdatedState(onScannerClick)
            val latestOnSearchToggle by rememberUpdatedState(onSearchToggle)
            if (isRightPillVisiblePage) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset {
                            IntOffset((computeMainWidthPx() + pillGapPx).roundToInt(), 0)
                        }
                        .layout { measurable, _ ->
                            val w = computeRightPillWidthPx().roundToInt().coerceAtLeast(pillSizePx.roundToInt())
                            val h = pillSizePx.roundToInt()
                            val placeable = measurable.measure(Constraints.fixed(w, h))
                            layout(w, h) {
                                placeable.placeRelative(0, 0)
                            }
                        }
                        .graphicsLayer {
                            val rightVis = computeRightPillVis()
                            alpha = rightVis
                            val s = 0.80f + (0.20f * rightVis)
                            scaleX = s
                            scaleY = s
                        }
                        .clip(pillShape)
                        .background(LiquidGlassBase)
                        .background(LiquidGlassSpecularBrush)
                        .border(1.dp, LiquidGlassRimBrush, pillShape)
                        .then(
                            if (canClickRightPill) {
                                Modifier.clickable(
                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                    indication = null,
                                    onClick = {}
                                )
                            } else {
                                Modifier
                            }
                        )
                ) {
                    // Contextual left slot: Add (+) on Collection, Scanner on Sets overview
                    if (selectedIndex == 0 || (selectedIndex == 1 && !isSetDetailOpen)) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 4.dp)
                                .size(width = 48.dp, height = 48.dp)
                                .clip(CircleShape)
                                .graphicsLayer {
                                    val extra = computeExtraActionVis()
                                    alpha = extra
                                    val s = 0.72f + (0.28f * extra)
                                    scaleX = s
                                    scaleY = s
                                }
                                .then(
                                    if (hasExtraActionHere) {
                                        Modifier.clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (latestSelected == 0) {
                                                latestOnAddCustom()
                                            } else if (latestSelected == 1 && !latestIsSetDetailOpen) {
                                                latestOnScanner()
                                            }
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                                .testTag(if (selectedIndex == 0) "nav_add_custom_button" else "nav_scanner_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Dodaj własną kartę",
                                tint = TextPrimary,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        val pos = latestIndicatorProvider().coerceIn(0f, 2f)
                                        val a = (1f - pos).coerceIn(0f, 1f)
                                        alpha = a
                                        val s = 0.75f + (0.25f * a)
                                        scaleX = s
                                        scaleY = s
                                    }
                            )
                            Icon(
                                imageVector = VaultIcons.Scanner,
                                contentDescription = "Skaner kart",
                                tint = TextPrimary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer {
                                        val pos = latestIndicatorProvider().coerceIn(0f, 2f)
                                        val a = (pos.coerceIn(0f, 1f) * (1f - (pos - 1f).coerceIn(0f, 1f))) * setDetailExtraAnim.value
                                        alpha = a
                                        val s = 0.75f + (0.25f * a)
                                        scaleX = s
                                        scaleY = s
                                    }
                            )
                        }
                    }

                    // Right slot (pinned to right edge): Search magnifying glass
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 4.dp)
                            .size(width = 48.dp, height = 48.dp)
                            .clip(CircleShape)
                            .then(
                                if (canClickRightPill) {
                                    Modifier.clickable {
                                        latestOnSearchToggle()
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .testTag("nav_search_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Szukaj",
                            tint = TextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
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

@Composable
fun VaultTopHeader(
    title: String,
    subtitle: String? = null,
    extraAction: (@Composable () -> Unit)? = null,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (extraAction != null) {
                extraAction()
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(48.dp)
                    .border(1.dp, VaultBorder, RoundedCornerShape(10.dp))
                    .background(VaultSurface, RoundedCornerShape(10.dp))
                    .testTag("settings_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Ustawienia",
                    tint = TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun CardLanguageTabRow(
    selectedLanguage: CardLanguage,
    onSelectLanguage: (CardLanguage) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
    languages: List<CardLanguage> = CardLanguage.entries
) {
    val visibleLanguages = languages.ifEmpty { CardLanguage.entries }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = AmoledBlack,
        border = BorderStroke(1.dp, VaultBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visibleLanguages.forEach { language ->
                val selected = language == selectedLanguage
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectLanguage(language) }
                        .testTag("${testTagPrefix}_${language.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) VaultSurfaceHighest else Color.Transparent,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) TextPrimary.copy(alpha = 0.42f) else Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .height(40.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = language.labelPl,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (selected) TextPrimary else TextSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

val AmoledBlack = Color(0xFF000000)
val AmoledNeutralFallback = Color(0xFF3F3F46)

fun Modifier.amoledTileGradient(
    glowColor: Color,
    hasAccent: Boolean
): Modifier = drawBehind {
    val primaryGlowAlpha = if (hasAccent) 0.16f else 0.07f
    val secondaryGlowAlpha = if (hasAccent) 0.05f else 0.02f
    drawRect(color = AmoledBlack)
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(
                glowColor.copy(alpha = primaryGlowAlpha),
                glowColor.copy(alpha = secondaryGlowAlpha),
                Color.Transparent
            ),
            center = Offset(size.width * 0.14f, size.height * 0.45f),
            radius = size.width * 0.72f
        )
    )
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(
                glowColor.copy(alpha = primaryGlowAlpha * 0.40f),
                Color.Transparent
            ),
            start = Offset(0f, 0f),
            end = Offset(size.width * 0.58f, size.height)
        )
    )
}

@Composable
fun CardArtwork(
    card: CardCatalogEntity,
    highRes: Boolean = false,
    modifier: Modifier = Modifier,
    onDominantColor: ((Color?) -> Unit)? = null
) {
    val url = if (highRes) card.highResImageUrl() else card.thumbnailImageUrl()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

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
            .clip(RoundedCornerShape(8.dp))
            .background(
                Brush.verticalGradient(
                    listOf(VaultSurfaceElevated, ObsidianBg)
                )
            )
            .border(1.dp, VaultBorder, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (url != null) {
            val request = remember(url, context, onDominantColor != null) {
                ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(onDominantColor == null)
                    .crossfade(true)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = "${card.name} ${card.displayNumber}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onSuccess = if (onDominantColor != null) {
                    { success ->
                        scope.launch {
                            val accent = SetImageColorExtractor.extractDominantAccentColor(
                                cacheKey = url,
                                drawable = success.result.drawable
                            )
                            onDominantColor(accent)
                        }
                    }
                } else {
                    null
                },
                onError = if (onDominantColor != null) {
                    { onDominantColor(null) }
                } else {
                    null
                },
                loading = {
                    CardFallbackPlaceholder(card = card)
                },
                error = {
                    CardFallbackPlaceholder(card = card)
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

    // Studio Showcase Plate: white-background sealed product photos blend seamlessly into a
    // clean rounded alabaster/white pedestal with subtle edge vignette instead of a harsh cutout box.
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (hasImage) {
                    Brush.verticalGradient(
                        listOf(Color(0xFFFFFFFF), Color(0xFFF6F7FA))
                    )
                } else {
                    Brush.verticalGradient(
                        listOf(VaultSurfaceElevated, ObsidianBg)
                    )
                }
            )
            .border(
                width = 1.dp,
                color = if (hasImage) Color.White.copy(alpha = 0.16f) else VaultBorder,
                shape = RoundedCornerShape(10.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        if (url != null) {
            val request = remember(url, context) {
                ImageRequest.Builder(context)
                    .data(url)
                    .crossfade(true)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = sealed.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(9.dp),
                loading = {
                    SealedFallbackPlaceholder(sealed = sealed)
                },
                error = {
                    SealedFallbackPlaceholder(sealed = sealed)
                }
            )
            // Subtle bottom edge vignette so the bright studio plate integrates smoothly with dark UI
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
    onDominantColor: (Color?) -> Unit = {}
) {
    val logoUrl = set.logoImageUrl()
    val symbolUrl = set.symbolImageUrl()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var logoFailed by remember(logoUrl) { mutableStateOf(false) }
    var symbolFailed by remember(symbolUrl) { mutableStateOf(false) }

    val activeUrl = when {
        logoUrl != null && !logoFailed -> logoUrl
        symbolUrl != null && !symbolFailed -> symbolUrl
        else -> null
    }
    val isSymbol = activeUrl != null && activeUrl == symbolUrl && (logoUrl == null || logoFailed)

    LaunchedEffect(activeUrl, isSymbol) {
        if (activeUrl == null || isSymbol) {
            onDominantColor(null)
        } else {
            SetImageColorExtractor.getCachedColor(activeUrl)?.let { cached ->
                onDominantColor(cached)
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
            val request = remember(activeUrl, context) {
                ImageRequest.Builder(context)
                    .data(activeUrl)
                    .allowHardware(false)
                    .crossfade(true)
                    .build()
            }
            SubcomposeAsyncImage(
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
                onSuccess = { success ->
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
                },
                onError = {
                    if (!isSymbol) {
                        logoFailed = true
                    } else {
                        symbolFailed = true
                        onDominantColor(null)
                    }
                },
                loading = {
                    SetDarkFallbackEmblem(modifier = Modifier.fillMaxSize())
                },
                error = {
                    SetDarkFallbackEmblem(modifier = Modifier.fillMaxSize())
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
    val sheetLangLabel = if (activeCard.language.equals("ja", ignoreCase = true)) "JP" else "EN"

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
            } catch (_: kotlinx.coroutines.CancellationException) {
                predictiveBackProgress.animateTo(0f, tween(130))
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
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
                border = BorderStroke(1.dp, VaultBorder),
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
                        Text(
                            text = activeCard.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${activeCard.setName} · ${activeCard.displayNumber}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (showLanguageBadge) {
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = VaultSurfaceElevated,
                                    border = BorderStroke(1.dp, VaultBorder)
                                ) {
                                    Text(
                                        text = sheetLangLabel,
                                        style = TabularNumberStyle.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = TextPrimary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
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
                    border = BorderStroke(1.dp, VaultBorder),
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
                            text = quantity.toString(),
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
                        unfocusedBorderColor = VaultBorder,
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
    val sheetLangLabel = if (sealed.language.equals("ja", ignoreCase = true)) "JP" else "EN"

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
            } catch (_: kotlinx.coroutines.CancellationException) {
                predictiveBackProgress.animateTo(0f, tween(130))
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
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
                border = BorderStroke(1.dp, VaultBorder),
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
                        Text(
                            text = sealed.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = CyanAccent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = sealed.setCode,
                                    style = TabularNumberStyle.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = CyanAccent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            if (showLanguageBadge) {
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = VaultSurfaceElevated,
                                    border = BorderStroke(1.dp, VaultBorder)
                                ) {
                                    Text(
                                        text = sheetLangLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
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

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Stan opakowania",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CardCondition.entries.forEach { condition ->
                        SheetSelectableChip(
                            label = condition.label,
                            selected = selectedCondition == condition,
                            onClick = { selectedCondition = condition },
                            horizontalPadding = 8.dp,
                            fillMaxWidth = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sealed_condition_chip_${condition.name}")
                        )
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
                    border = BorderStroke(1.dp, VaultBorder),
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
                        unfocusedBorderColor = VaultBorder,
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
            border = BorderStroke(1.dp, if (selected) TextPrimary else VaultBorder),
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

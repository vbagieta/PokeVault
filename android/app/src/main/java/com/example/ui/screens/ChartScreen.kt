package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.ChartPoint
import com.example.domain.model.ChartRange
import com.example.ui.components.FloatingLiquidHeader
import com.example.ui.components.LiquidSegmentedControl
import com.example.ui.components.ReportScrollStateCollapse
import com.example.ui.components.SettingsIconButton
import com.example.ui.components.horizontalTabSwipeGesture
import com.example.ui.components.VaultDialogCancelButton
import com.example.ui.components.VaultDialogDestructiveButton
import com.example.ui.components.VaultDialogShape
import com.example.ui.components.VaultSpringFloat
import com.example.ui.components.VaultSpringVisibility
import com.example.ui.theme.LossCoral
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VaultIcons
import com.example.ui.theme.VaultSeparator
import com.example.ui.theme.VaultSurface
import com.example.ui.util.Formatters
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

private val AppleMutedLabelColor = Color(0xFF8E8E93)
private val AppleSegmentedTrackColor: Color get() = com.example.ui.theme.VaultSurfaceElevated
private val AppleSegmentedThumbColor: Color get() = com.example.ui.theme.VaultSurfaceHighest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartScreen(
    viewModel: ChartViewModel,
    resetTrigger: Int = 0,
    onNavigateToSettings: () -> Unit,
    onOpenCard: (String) -> Unit = {},
    onOpenSealed: (String) -> Unit = {},
    onScrollCollapsedChanged: (Boolean) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()
    LaunchedEffect(resetTrigger) {
        if (resetTrigger > 0) {
            scrollState.scrollTo(0)
        }
    }
    ReportScrollStateCollapse(
        scrollState = scrollState,
        onCollapsedChanged = onScrollCollapsedChanged
    )

    var isScrubbing by remember { mutableStateOf(false) }

    val activePoint = state.selectedPointIndex?.let { idx ->
        state.points.getOrNull(idx)
    } ?: state.points.lastOrNull()
    val baselinePoint = state.points.firstOrNull()
    val isValueMode = state.selectedMetric == ChartMetric.VALUE_PLN

    val baselineValue = baselinePoint?.let {
        if (isValueMode) it.totalValuePln else it.totalCardsCount.toDouble()
    } ?: 0.0
    val activeValue = activePoint?.let {
        if (isValueMode) it.totalValuePln else it.totalCardsCount.toDouble()
    } ?: 0.0
    val hasMultiplePoints = state.points.size >= 2
    val rawPeriodDelta = if (hasMultiplePoints) activeValue - baselineValue else 0.0
    val displayedValueUnchanged = !hasMultiplePoints ||
        (isValueMode && (Formatters.formatPln(activeValue) == Formatters.formatPln(baselineValue) || kotlin.math.abs(rawPeriodDelta) < 0.005)) ||
        (!isValueMode && kotlin.math.abs(rawPeriodDelta) < 0.5)
    val periodDelta = if (displayedValueUnchanged) 0.0 else rawPeriodDelta
    val periodDeltaPct = if (!displayedValueUnchanged && baselineValue > 0.001) {
        (periodDelta / baselineValue) * 100.0
    } else {
        null
    }

    val rawTrendColor = when {
        !hasMultiplePoints -> Color.White
        periodDelta > 0.005 -> ProfitEmerald
        periodDelta < -0.005 -> LossCoral
        else -> Color.White
    }
    val trendColor by animateColorAsState(
        targetValue = rawTrendColor,
        animationSpec = tween(durationMillis = 220),
        label = "chart_period_trend_color"
    )

    val chartRanges = remember { ChartRange.entries }
    val currentRangeIdx = chartRanges.indexOf(state.selectedRange).coerceAtLeast(0)
    var isChartControlTouched by remember { mutableStateOf(false) }

    androidx.compose.runtime.CompositionLocalProvider(
        com.example.ui.components.LocalBlockParentTabSwipe provides { isChartControlTouched = it }
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .horizontalTabSwipeGesture(
                enabled = !isScrubbing && !isChartControlTouched,
                currentIndex = currentRangeIdx,
                itemCount = chartRanges.size,
                onSelectIndex = { idx ->
                    isScrubbing = false
                    viewModel.selectRange(chartRanges[idx])
                }
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp)
                .padding(top = 0.dp, bottom = 118.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            FloatingLiquidHeader(
                backdrop = null,
                horizontalPadding = 0.dp,
                showStatusBarScrim = false
            ) {
                Text(
                    text = "Wykres kolekcji",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                SettingsIconButton(
                    onClick = onNavigateToSettings,
                    modifier = Modifier.testTag("settings_button")
                )
            }

            if (state.points.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Brak snapshotów historycznych. Dodaj karty lub zsynchronizuj ceny w Ustawieniach, aby rozpocząć zapis dzienny.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppleMutedLabelColor,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                // Unified Apple Stocks / Health hero section directly on #000000 AMOLED background
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    ChartHeroHeader(
                        point = activePoint,
                        metric = state.selectedMetric,
                        selectedRange = state.selectedRange,
                        hasMultiplePoints = hasMultiplePoints,
                        periodDelta = periodDelta,
                        periodDeltaPct = periodDeltaPct,
                        trendColor = trendColor,
                        isScrubbing = isScrubbing
                    )

                    CollectionHistoryCanvas(
                        points = state.points,
                        metric = state.selectedMetric,
                        trendColor = trendColor,
                        selectedIndex = state.selectedPointIndex,
                        isScrubbing = isScrubbing,
                        onScrubbingChanged = { scrubbing -> isScrubbing = scrubbing },
                        onSelectIndex = viewModel::selectPoint,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(248.dp)
                    )

                    LiquidSegmentedControl(
                        options = ChartRange.entries.map { it.label },
                        selectedIndex = ChartRange.entries.indexOf(state.selectedRange).coerceAtLeast(0),
                        onSelect = { idx ->
                            isScrubbing = false
                            viewModel.selectRange(ChartRange.entries[idx])
                        },
                        optionTestTags = ChartRange.entries.map { "chart_range_${it.name.lowercase()}" },
                        height = 38.dp
                    )
                }
            }

            if (state.topExpensiveItems.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Najdroższe w kolekcji",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
                val rows = remember(state.topExpensiveItems) {
                    state.topExpensiveItems.chunked(2)
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rows.forEach { rowItems ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(androidx.compose.foundation.layout.IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { topItem ->
                                TopExpensiveCollectionTile(
                                    item = topItem,
                                    onClick = {
                                        when {
                                            topItem.card != null -> onOpenCard(topItem.card.cardId)
                                            topItem.sealed != null -> onOpenSealed(topItem.sealed.sealedId)
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun TopExpensiveCollectionTile(
    item: TopValuedCollectionItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = VaultSurface,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("chart_top_item_${item.key}")
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when {
                item.card != null -> {
                    com.example.ui.components.CardArtwork(
                        card = item.card,
                        highRes = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item.sealed != null -> {
                    com.example.ui.components.SealedArtwork(
                        sealed = item.sealed,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Text(
                text = item.name,
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Formatters.formatPln(item.pricePln),
                    style = TabularNumberStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                    color = ProfitEmerald,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                val trendDisplay = item.priceTrend?.let { com.example.ui.components.formatTrendSuffix(it) }
                if (trendDisplay != null) {
                    val (trendText, trendColor) = trendDisplay
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = trendText,
                        style = TabularNumberStyle.copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
                        color = trendColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun ChartHeroHeader(
    point: ChartPoint?,
    metric: ChartMetric,
    selectedRange: ChartRange,
    hasMultiplePoints: Boolean,
    periodDelta: Double,
    periodDeltaPct: Double?,
    trendColor: Color,
    isScrubbing: Boolean
) {
    if (point == null) return
    val isValueMode = metric == ChartMetric.VALUE_PLN
    val naturalDate = Formatters.formatDateKeyNatural(point.dateKey)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Natural date in Apple muted grey (#8E8E93)
        Text(
            text = if (isScrubbing) naturalDate else naturalDate,
            style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle).copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            ),
            color = AppleMutedLabelColor
        )

        // Hero value with smaller/lighter currency unit so numbers lead visually
        val heroAnnotated = if (isValueMode) {
            buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp,
                        color = TextPrimary
                    )
                ) {
                    append(Formatters.formatPlnNumberOnly(point.totalValuePln))
                }
                withStyle(
                    SpanStyle(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.sp,
                        color = AppleMutedLabelColor
                    )
                ) {
                    append(Formatters.currencySuffix())
                }
            }
        } else {
            buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp,
                        color = TextPrimary
                    )
                ) {
                    append(Formatters.formatInt(point.totalCardsCount))
                }
                withStyle(
                    SpanStyle(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.sp,
                        color = AppleMutedLabelColor
                    )
                ) {
                    append(" szt.")
                }
            }
        }

        Text(
            text = heroAnnotated,
            style = TabularNumberStyle.copy(lineHeight = 42.sp),
            maxLines = 1,
            modifier = Modifier.testTag("chart_selected_value")
        )

        // Period change indicator (dynamically colored green/coral/neutral for selected range)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (hasMultiplePoints) {
                val sign = if (periodDelta > 0.005) "+" else ""
                val deltaText = if (isValueMode) {
                    "$sign${Formatters.formatPln(periodDelta)}"
                } else {
                    "$sign${Formatters.formatInt(periodDelta.roundToInt())} szt."
                }
                val pctPart = if (periodDeltaPct != null) {
                    val pSign = if (periodDeltaPct > 0.005) "+" else ""
                    val formatted = String.format(Locale.US, "%.1f", periodDeltaPct).replace('.', ',')
                    " ($pSign$formatted%)"
                } else {
                    ""
                }
                Text(
                    text = "$deltaText$pctPart",
                    style = TabularNumberStyle.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = trendColor
                )
                Text(
                    text = selectedRange.label,
                    style = TabularNumberStyle.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = AppleMutedLabelColor
                )
            } else {
                Text(
                    text = "Brak porównania w tym okresie",
                    style = MaterialTheme.typography.labelMedium,
                    color = AppleMutedLabelColor
                )
            }
        }

        // Subtle secondary all-time P&L / cost line when cost basis is available
        if (isValueMode && (point.hasCostBasis || point.isProfit)) {
            val totalPnl = point.profitLossPln
            val sign = if (totalPnl > 0.005) "+" else ""
            val pnlLabel = if (point.isLoss) "Strata" else "Zysk"
            val costPart = if (point.hasCostBasis) " · Koszt: ${Formatters.formatPln(point.totalCostPln)}" else ""
            Text(
                text = "$pnlLabel całkowity: $sign${Formatters.formatPln(totalPnl)}$costPart",
                style = TabularNumberStyle.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = AppleMutedLabelColor
            )
        }
    }
}

@Composable
private fun CollectionHistoryCanvas(
    points: List<ChartPoint>,
    metric: ChartMetric,
    trendColor: Color,
    selectedIndex: Int?,
    isScrubbing: Boolean,
    onScrubbingChanged: (Boolean) -> Unit,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val isValueMode = metric == ChartMetric.VALUE_PLN
    val values = points.map { if (isValueMode) it.totalValuePln else it.totalCardsCount.toDouble() }
    val rawMin = values.minOrNull() ?: 0.0
    val rawMax = values.maxOrNull() ?: 0.0
    val rawSpan = rawMax - rawMin
    val meanVal = if (values.isNotEmpty()) values.average() else 0.0
    val hasRawRange = rawSpan > 0.001
    val baselineVal = values.firstOrNull() ?: 0.0

    // Realistic Y-axis domain with breathing margins so small fluctuations stay proportional
    val (minVal, maxVal) = when {
        values.isEmpty() -> 0.0 to 1.0
        meanVal > 0.0 && rawSpan < meanVal * 0.05 -> {
            val lo = (meanVal * 0.975).coerceAtLeast(0.0)
            val hi = meanVal * 1.025
            lo to hi
        }
        hasRawRange -> {
            val margin = rawSpan * 0.16
            (rawMin - margin).coerceAtLeast(0.0) to (rawMax + margin)
        }
        else -> {
            (rawMin - 1.0).coerceAtLeast(0.0) to (rawMax + 1.0)
        }
    }
    val hasRange = (maxVal - minVal) > 0.001
    val span = if (hasRange) (maxVal - minVal) else 1.0

    val normMax = if (hasRange) ((rawMax - minVal) / span).toFloat().coerceIn(0f, 1f) else 0.5f
    val normMin = if (hasRange) ((rawMin - minVal) / span).toFloat().coerceIn(0f, 1f) else 0.5f
    val formattedMax = if (isValueMode) Formatters.formatPlnNumberOnly(rawMax) else Formatters.formatInt(rawMax.roundToInt())
    val formattedMin = if (isValueMode) Formatters.formatPlnNumberOnly(rawMin) else Formatters.formatInt(rawMin.roundToInt())

    Column(modifier = modifier) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val density = LocalDensity.current
            val heightPx = with(density) { maxHeight.toPx() }
            val topPadPx = with(density) { 14.dp.toPx() }
            val bottomPadPx = with(density) { 14.dp.toPx() }
            val rightLabelReservePx = with(density) { 64.dp.toPx() }
            val usableHeightPx = (heightPx - topPadPx - bottomPadPx).coerceAtLeast(1f)

            val maxLabelYPx = topPadPx + usableHeightPx * (1f - normMax)
            val minLabelYPx = topPadPx + usableHeightPx * (1f - normMin)
            val minTextH = with(density) { 14.dp.toPx() }

            var lastHapticIdx by remember(points) { mutableIntStateOf(-1) }

            val latestPoints by androidx.compose.runtime.rememberUpdatedState(points)
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(rightLabelReservePx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val pts = latestPoints
                            if (pts.isEmpty()) return@awaitEachGesture

                            val drawWidth = (size.width - rightLabelReservePx).coerceAtLeast(1f)
                            fun xToIndex(x: Float): Int {
                                val ratio = (x / drawWidth).coerceIn(0f, 1f)
                                return if (pts.size <= 1) 0 else (ratio * (pts.size - 1)).roundToInt().coerceIn(0, pts.lastIndex)
                            }

                            onScrubbingChanged(true)
                            val startIdx = xToIndex(down.position.x)
                            lastHapticIdx = startIdx
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectIndex(startIdx)

                            val pointerId = down.id
                            while (true) {
                                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                if (!change.pressed) {
                                    break
                                }
                                change.consume()
                                val idx = xToIndex(change.position.x)
                                if (idx != lastHapticIdx) {
                                    lastHapticIdx = idx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectIndex(idx)
                                }
                            }

                            onScrubbingChanged(false)
                            lastHapticIdx = -1
                            onSelectIndex(latestPoints.lastIndex.coerceAtLeast(0))
                        }
                    }
            ) {
                val sidePad = 4.dp.toPx()
                val usableWidth = (size.width - rightLabelReservePx - sidePad).coerceAtLeast(1f)

                val coords = values.mapIndexed { idx, v ->
                    val x = if (values.size == 1) {
                        sidePad + usableWidth / 2f
                    } else {
                        sidePad + (idx.toFloat() / (values.size - 1).toFloat()) * usableWidth
                    }
                    val normY = if (hasRange) ((v - minVal) / span).toFloat() else 0.5f
                    val y = topPadPx + usableHeightPx * (1f - normY)
                    Offset(x, y)
                }

                // Subtle dashed baseline marking period starting value
                val baseNorm = if (hasRange) ((baselineVal - minVal) / span).toFloat().coerceIn(0f, 1f) else 0.5f
                val baselineY = topPadPx + usableHeightPx * (1f - baseNorm)
                drawLine(
                    color = AppleMutedLabelColor.copy(alpha = 0.42f),
                    start = Offset(sidePad, baselineY),
                    end = Offset(size.width - rightLabelReservePx, baselineY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )

                if (coords.size == 1) {
                    val onlyPt = coords.first()
                    drawCircle(
                        color = trendColor.copy(alpha = 0.22f),
                        radius = 12.dp.toPx(),
                        center = onlyPt
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 5.5.dp.toPx(),
                        center = onlyPt
                    )
                    drawCircle(
                        color = trendColor,
                        radius = 4.dp.toPx(),
                        center = onlyPt
                    )
                } else if (coords.size >= 2) {
                    val (strokePath, fillPath) = buildMonotoneCubicPaths(
                        coords = coords,
                        bottomY = size.height
                    )

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                trendColor.copy(alpha = 0.20f),
                                Color.Transparent
                            ),
                            startY = topPadPx,
                            endY = size.height
                        )
                    )

                    drawPath(
                        path = strokePath,
                        color = trendColor,
                        style = Stroke(
                            width = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    val activeIdx = (selectedIndex ?: coords.lastIndex).coerceIn(0, coords.lastIndex)
                    val activePt = coords[activeIdx]

                    // Vertical crosshair only while actively scrubbing/touching
                    if (isScrubbing || activeIdx != coords.lastIndex) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.25f),
                            start = Offset(activePt.x, topPadPx * 0.3f),
                            end = Offset(activePt.x, size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // Active endpoint / scrubbed point halo + white border dot
                    drawCircle(
                        color = trendColor.copy(alpha = if (isScrubbing) 0.28f else 0.20f),
                        radius = if (isScrubbing) 13.dp.toPx() else 10.dp.toPx(),
                        center = activePt
                    )
                    drawCircle(
                        color = Color.White,
                        radius = if (isScrubbing) 6.dp.toPx() else 5.dp.toPx(),
                        center = activePt
                    )
                    drawCircle(
                        color = trendColor,
                        radius = if (isScrubbing) 4.2.dp.toPx() else 3.5.dp.toPx(),
                        center = activePt
                    )
                }
            }

            // Symmetric right-aligned Y-axis min/max labels (no "min:" prefix)
            Text(
                text = formattedMax,
                style = TabularNumberStyle.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = AppleMutedLabelColor,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset {
                        IntOffset(
                            0,
                            (maxLabelYPx - minTextH / 2f).roundToInt().coerceAtLeast(0)
                        )
                    }
            )
            if (hasRawRange && abs(minLabelYPx - maxLabelYPx) > minTextH * 1.4f) {
                Text(
                    text = formattedMin,
                    style = TabularNumberStyle.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = AppleMutedLabelColor,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset {
                            IntOffset(
                                0,
                                (minLabelYPx - minTextH / 2f)
                                    .roundToInt()
                                    .coerceAtMost((heightPx - minTextH).roundToInt().coerceAtLeast(0))
                            )
                        }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Natural short X-axis dates aligned to the plot area
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 64.dp),
            horizontalArrangement = if (points.size == 1) Arrangement.Center else Arrangement.SpaceBetween
        ) {
            if (points.size == 1) {
                Text(
                    text = Formatters.formatDateKeyShort(points.first().dateKey),
                    style = TabularNumberStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    color = AppleMutedLabelColor
                )
            } else {
                Text(
                    text = Formatters.formatDateKeyShort(points.first().dateKey),
                    style = TabularNumberStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    color = AppleMutedLabelColor
                )
                if (points.size > 2) {
                    Text(
                        text = Formatters.formatDateKeyShort(points[points.size / 2].dateKey),
                        style = TabularNumberStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                        color = AppleMutedLabelColor
                    )
                }
                Text(
                    text = Formatters.formatDateKeyShort(points.last().dateKey),
                    style = TabularNumberStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    color = AppleMutedLabelColor
                )
            }
        }
    }
}

/**
 * Fritsch–Carlson monotone cubic Hermite spline converted to cubic Bezier segments.
 * Guarantees smooth curvature with ZERO artificial overshoot past local min/max values.
 */
internal fun buildMonotoneCubicPaths(
    coords: List<Offset>,
    bottomY: Float
): Pair<Path, Path> {
    val n = coords.size
    val stroke = Path()
    val fill = Path()
    if (n == 0) return stroke to fill

    stroke.moveTo(coords[0].x, coords[0].y)
    fill.moveTo(coords[0].x, bottomY)
    fill.lineTo(coords[0].x, coords[0].y)

    if (n == 2) {
        stroke.lineTo(coords[1].x, coords[1].y)
        fill.lineTo(coords[1].x, coords[1].y)
        fill.lineTo(coords[1].x, bottomY)
        fill.close()
        return stroke to fill
    }

    val dx = FloatArray(n - 1)
    val dy = FloatArray(n - 1)
    val secant = FloatArray(n - 1)
    for (i in 0 until n - 1) {
        dx[i] = (coords[i + 1].x - coords[i].x).coerceAtLeast(0.0001f)
        dy[i] = coords[i + 1].y - coords[i].y
        secant[i] = dy[i] / dx[i]
    }

    val tangent = FloatArray(n)
    tangent[0] = secant[0]
    tangent[n - 1] = secant[n - 2]
    for (i in 1 until n - 1) {
        tangent[i] = if (secant[i - 1] * secant[i] <= 0f) {
            0f
        } else {
            (secant[i - 1] + secant[i]) * 0.5f
        }
    }

    // Clamp tangents to preserve monotonicity (no overshoot above peaks / below troughs)
    for (i in 0 until n - 1) {
        if (abs(secant[i]) < 1e-6f) {
            tangent[i] = 0f
            tangent[i + 1] = 0f
        } else {
            val a = tangent[i] / secant[i]
            val b = tangent[i + 1] / secant[i]
            val magSq = a * a + b * b
            if (magSq > 9f) {
                val tau = 3f / sqrt(magSq)
                tangent[i] = tau * a * secant[i]
                tangent[i + 1] = tau * b * secant[i]
            }
        }
    }

    for (i in 0 until n - 1) {
        val p0 = coords[i]
        val p1 = coords[i + 1]
        val h = dx[i]
        val c1x = p0.x + h / 3f
        val c1y = p0.y + tangent[i] * h / 3f
        val c2x = p1.x - h / 3f
        val c2y = p1.y - tangent[i + 1] * h / 3f
        stroke.cubicTo(c1x, c1y, c2x, c2y, p1.x, p1.y)
        fill.cubicTo(c1x, c1y, c2x, c2y, p1.x, p1.y)
    }

    fill.lineTo(coords.last().x, bottomY)
    fill.close()
    return stroke to fill
}

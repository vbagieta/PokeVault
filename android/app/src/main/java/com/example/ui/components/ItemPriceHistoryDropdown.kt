package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.PokeVaultApp
import com.example.data.local.ItemPriceSnapshotEntity
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.ChartRange
import com.example.ui.screens.buildMonotoneCubicPaths
import com.example.ui.theme.LossCoral
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VaultIcons
import com.example.ui.theme.VaultSurface
import com.example.ui.util.Formatters
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val ItemChartMutedColor = Color(0xFF8E8E93)

private enum class PriceHistorySource(val label: String) {
    CARDMARKET("Cardmarket"),
    MANUAL("Własna")
}

private data class ItemChartPoint(
    val dateKey: String,
    val pricePln: Double
)

/**
 * Collapsible per-card / per-product price history dropdown matching the Apple Stocks/Health
 * design of ChartScreen (smooth Fritsch–Carlson monotone cubic Bezier curve, dynamic trend color,
 * dashed baseline, gradient fill, scrubbing crosshair with haptic ticks, and 7D/1M/3M/MAX switch).
 *
 * Supports switching between Cardmarket (AVG / LOW per app setting) and Manual ("Własna")
 * when both price sources exist for the item.
 */
@Composable
fun ItemPriceHistoryDropdown(
    itemType: String,
    itemId: String,
    currentPricePln: Double?,
    marketAvgPricePln: Double? = null,
    marketLowPricePln: Double? = null,
    marketAvgHoloPricePln: Double? = null,
    marketLowHoloPricePln: Double? = null,
    isHoloVariant: Boolean = false,
    manualPricePln: Double? = null,
    priceType: CardmarketPriceType = CardmarketPriceType.AVG,
    eurPlnRate: Double,
    priceSource: String = "CARDMARKET",
    rememberExpandedKey: Any = itemId,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val repository = remember(context) {
        (context.applicationContext as? PokeVaultApp)?.container?.repository
    } ?: return

    val cleanAvg = marketAvgPricePln?.takeIf { it > 0.0 }
    val cleanLow = marketLowPricePln?.takeIf { it > 0.0 }
    val cleanAvgHolo = marketAvgHoloPricePln?.takeIf { it > 0.0 }
    val cleanLowHolo = marketLowHoloPricePln?.takeIf { it > 0.0 }
    val cleanManual = manualPricePln?.takeIf { it > 0.0 }
    val hasOwnPriceSource = cleanAvg != null || cleanLow != null || cleanAvgHolo != null || cleanLowHolo != null || cleanManual != null

    // Hide the "Historia ceny" card completely when there is neither an assigned manual price
    // nor a Cardmarket/TCGplayer market price for this card/product.
    if (!hasOwnPriceSource) {
        return
    }

    val realSnapshots by remember(repository, itemType, itemId, priceSource) {
        repository.observeItemPriceHistory(itemType, itemId, priceSource)
    }.collectAsState(initial = emptyList())
    val demoModeEnabled by remember(repository) {
        repository.observeDemoModeEnabled()
    }.collectAsState(initial = false)
    val defaultTrendRange by remember(repository) {
        repository.observeCardTrendRange()
    }.collectAsState(initial = ChartRange.D7)
    val allSnapshots = remember(
        demoModeEnabled, realSnapshots, itemType, itemId, priceSource,
        cleanAvg, cleanLow, cleanAvgHolo, cleanLowHolo, cleanManual, eurPlnRate
    ) {
        if (demoModeEnabled) {
            com.example.domain.model.DemoDataGenerator.itemPriceHistory(
                itemType = itemType,
                itemId = itemId,
                avgPln = cleanAvg,
                lowPln = cleanLow,
                avgHoloPln = cleanAvgHolo,
                lowHoloPln = cleanLowHolo,
                manualPln = cleanManual,
                eurPlnRate = eurPlnRate
            )
        } else {
            realSnapshots
        }
    }

    val hasCardmarket = remember(cleanAvg, cleanLow, cleanAvgHolo, cleanLowHolo, allSnapshots) {
        cleanAvg != null || cleanLow != null || cleanAvgHolo != null || cleanLowHolo != null ||
            allSnapshots.any {
                (it.avgPricePln ?: 0.0) > 0.0 ||
                    (it.lowPricePln ?: 0.0) > 0.0 ||
                    (it.avgHoloPricePln ?: 0.0) > 0.0 ||
                    (it.lowHoloPricePln ?: 0.0) > 0.0
            }
    }
    val hasManual = remember(cleanManual, allSnapshots) {
        cleanManual != null || allSnapshots.any { (it.manualPricePln ?: 0.0) > 0.0 }
    }
    val showSourceSwitch = hasCardmarket && hasManual

    val uiPrefs = remember(context) {
        context.getSharedPreferences("pokevault_ui_prefs", android.content.Context.MODE_PRIVATE)
    }
    val historySourcePrefKey = "item_history_source_${itemType}_$itemId"
    var expanded by remember(itemType, rememberExpandedKey) { mutableStateOf(false) }
    var selectedSource by remember(itemType, itemId, hasManual, hasCardmarket) {
        val saved = uiPrefs.getString(historySourcePrefKey, null)
        val initial = when (saved) {
            PriceHistorySource.MANUAL.name -> PriceHistorySource.MANUAL
            PriceHistorySource.CARDMARKET.name -> PriceHistorySource.CARDMARKET
            else -> if (hasManual && !hasCardmarket) PriceHistorySource.MANUAL else PriceHistorySource.CARDMARKET
        }
        mutableStateOf(initial)
    }
    val effectiveSource = when {
        showSourceSwitch -> selectedSource
        hasCardmarket -> PriceHistorySource.CARDMARKET
        hasManual -> PriceHistorySource.MANUAL
        else -> PriceHistorySource.CARDMARKET
    }

    var selectedRange by remember(itemType, rememberExpandedKey, defaultTrendRange) { mutableStateOf(defaultTrendRange) }
    var selectedIdx by remember(itemType, itemId, priceSource) { mutableStateOf<Int?>(null) }
    var isScrubbing by remember(itemType, itemId, priceSource) { mutableStateOf(false) }

    LaunchedEffect(selectedRange, effectiveSource, priceSource, priceType, isHoloVariant, itemId) {
        isScrubbing = false
        selectedIdx = null
    }

    val sourcePoints = remember(
        allSnapshots, effectiveSource, priceType, isHoloVariant, hasManual, cleanAvg, cleanAvgHolo
    ) {
        extractSeriesPoints(
            snapshots = allSnapshots,
            source = effectiveSource,
            priceType = priceType,
            isHoloVariant = isHoloVariant,
            hasManual = hasManual,
            hasLiveNormal = cleanAvg != null,
            hasLiveDedicatedHolo = cleanAvgHolo != null
        )
    }
    val filteredPoints = remember(sourcePoints, selectedRange) {
        filterPointsByRange(sourcePoints, selectedRange)
    }

    val collapsedTrendDisplay = if (filteredPoints.size >= 2) {
        val base = filteredPoints.first().pricePln
        val latest = filteredPoints.last().pricePln
        val displayedSame = Formatters.formatPln(latest) == Formatters.formatPln(base)
        if (!displayedSame && base > 0.001) {
            val delta = latest - base
            val pct = (delta / base) * 100.0
            formatTrendSuffix(com.example.domain.model.ItemPriceTrend(deltaPln = delta, deltaPercent = pct))
        } else null
    } else null

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = VaultSurface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Historia ceny",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!expanded && collapsedTrendDisplay != null) {
                        val (trendText, trendColor) = collapsedTrendDisplay
                        Text(
                            text = trendText,
                            style = TabularNumberStyle.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = trendColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Icon(
                        imageVector = if (expanded) VaultIcons.ExpandLess else VaultIcons.ExpandMore,
                        contentDescription = if (expanded) "Zwiń historię ceny" else "Rozwiń historię ceny",
                        tint = if (expanded) TextPrimary else TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(VaultSpringVisibility) + fadeIn(tween(160)),
                exit = shrinkVertically(tween(220, easing = FastOutSlowInEasing)) + fadeOut(tween(140))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val marketSourceLabel = if (priceSource.equals("TCGPLAYER", ignoreCase = true)) "TCGplayer" else "Cardmarket"
                    if (showSourceSwitch) {
                        val sources = PriceHistorySource.entries
                        LiquidSegmentedControl(
                            options = sources.map {
                                if (it == PriceHistorySource.CARDMARKET) marketSourceLabel else it.label
                            },
                            selectedIndex = sources.indexOf(effectiveSource).coerceAtLeast(0),
                            onSelect = { idx ->
                                isScrubbing = false
                                selectedIdx = null
                                val chosen = sources[idx]
                                selectedSource = chosen
                                uiPrefs.edit().putString(historySourcePrefKey, chosen.name).apply()
                            },
                            height = 34.dp
                        )
                    }

                    if (filteredPoints.isEmpty()) {
                        Text(
                            text = if (effectiveSource == PriceHistorySource.CARDMARKET && showSourceSwitch) {
                                "Brak zapisanej historii ceny $marketSourceLabel dla tej pozycji."
                            } else {
                                "Brak zapisanej historii ceny. Pojawi się automatycznie po zapisie lub aktualizacji ceny."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = ItemChartMutedColor,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp)
                        )
                    } else {
                        val activePoint = selectedIdx?.let { filteredPoints.getOrNull(it) } ?: filteredPoints.last()
                        val baselineValue = filteredPoints.first().pricePln
                        val hasMultiple = filteredPoints.size >= 2
                        val rawPeriodDelta = if (hasMultiple) activePoint.pricePln - baselineValue else 0.0
                        val displayedPriceUnchanged = !hasMultiple ||
                            Formatters.formatPln(activePoint.pricePln) == Formatters.formatPln(baselineValue) ||
                            kotlin.math.abs(rawPeriodDelta) < 0.005
                        val periodDelta = if (displayedPriceUnchanged) 0.0 else rawPeriodDelta
                        val periodDeltaPct = if (!displayedPriceUnchanged && baselineValue > 0.001) {
                            (periodDelta / baselineValue) * 100.0
                        } else null

                        val rawTrendColor = when {
                            !hasMultiple -> Color.White
                            periodDelta > 0.005 -> ProfitEmerald
                            periodDelta < -0.005 -> LossCoral
                            else -> Color.White
                        }
                        val trendColor by animateColorAsState(
                            targetValue = rawTrendColor,
                            animationSpec = tween(220),
                            label = "item_chart_trend"
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = Formatters.formatDateKeyNatural(activePoint.dateKey),
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                color = ItemChartMutedColor
                            )
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(
                                        SpanStyle(
                                            fontSize = 26.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = (-0.6).sp,
                                            color = TextPrimary
                                        )
                                    ) {
                                        append(Formatters.formatPlnNumberOnly(activePoint.pricePln))
                                    }
                                    withStyle(
                                        SpanStyle(
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = ItemChartMutedColor
                                        )
                                    ) {
                                        append(Formatters.currencySuffix())
                                    }
                                },
                                style = TabularNumberStyle,
                                maxLines = 1
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (hasMultiple) {
                                    val sign = if (periodDelta > 0.005) "+" else ""
                                    val pctPart = if (periodDeltaPct != null) {
                                        val pSign = if (periodDeltaPct > 0.005) "+" else ""
                                        val pctFmt = String.format(Locale.US, "%.1f", periodDeltaPct).replace('.', ',')
                                        " ($pSign$pctFmt%)"
                                    } else ""
                                    Text(
                                        text = "$sign${Formatters.formatPln(periodDelta)}$pctPart",
                                        style = TabularNumberStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                                        color = trendColor
                                    )
                                    Text(
                                        text = selectedRange.label,
                                        style = TabularNumberStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                        color = ItemChartMutedColor
                                    )
                                } else {
                                    Text(
                                        text = "Zapisano pierwszy punkt ceny",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ItemChartMutedColor
                                    )
                                }
                            }
                        }

                        ItemHistoryCanvas(
                            points = filteredPoints,
                            trendColor = trendColor,
                            selectedIndex = selectedIdx,
                            isScrubbing = isScrubbing,
                            onScrubbingChanged = { isScrubbing = it },
                            onSelectIndex = { selectedIdx = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(168.dp)
                        )

                        LiquidSegmentedControl(
                            options = ChartRange.entries.map { it.label },
                            selectedIndex = ChartRange.entries.indexOf(selectedRange).coerceAtLeast(0),
                            onSelect = { idx ->
                                isScrubbing = false
                                selectedIdx = null
                                val nextRange = ChartRange.entries[idx]
                                selectedRange = nextRange
                                scope.launch {
                                    repository.setCardTrendRange(nextRange)
                                }
                            },
                            height = 34.dp
                        )
                    }
                }
            }
        }
    }
}

private fun extractSeriesPoints(
    snapshots: List<ItemPriceSnapshotEntity>,
    source: PriceHistorySource,
    priceType: CardmarketPriceType,
    isHoloVariant: Boolean,
    hasManual: Boolean,
    hasLiveNormal: Boolean = true,
    hasLiveDedicatedHolo: Boolean = false
): List<ItemChartPoint> {
    val hasAnyDedicatedHolo = isHoloVariant && snapshots.any {
        (it.avgHoloPricePln ?: 0.0) > 0.0 || (it.lowHoloPricePln ?: 0.0) > 0.0
    }
    val useDedicatedHoloSeries = isHoloVariant && when {
        hasLiveDedicatedHolo -> true
        hasLiveNormal -> false
        else -> hasAnyDedicatedHolo
    }
    return snapshots.mapNotNull { snap ->
        val isLegacyRow = snap.avgPricePln == null &&
            snap.lowPricePln == null &&
            snap.avgHoloPricePln == null &&
            snap.lowHoloPricePln == null &&
            snap.manualPricePln == null
        val value = when (source) {
            PriceHistorySource.CARDMARKET -> {
                val marketVal = if (isHoloVariant) {
                    if (useDedicatedHoloSeries) {
                        // Never mix non-holo historical rows with holo rows (prevents fake +/- spikes)
                        if (priceType == CardmarketPriceType.LOW) {
                            snap.lowHoloPricePln ?: snap.avgHoloPricePln
                        } else {
                            snap.avgHoloPricePln ?: snap.lowHoloPricePln
                        }
                    } else {
                        if (priceType == CardmarketPriceType.LOW) {
                            snap.lowPricePln ?: snap.avgPricePln
                        } else {
                            snap.avgPricePln ?: snap.lowPricePln
                        }
                    }
                } else {
                    if (hasLiveNormal) {
                        if (priceType == CardmarketPriceType.LOW) {
                            snap.lowPricePln ?: snap.avgPricePln
                        } else {
                            snap.avgPricePln ?: snap.lowPricePln
                        }
                    } else if (hasLiveDedicatedHolo) {
                        if (priceType == CardmarketPriceType.LOW) {
                            snap.lowHoloPricePln ?: snap.avgHoloPricePln
                        } else {
                            snap.avgHoloPricePln ?: snap.lowHoloPricePln
                        }
                    } else {
                        if (priceType == CardmarketPriceType.LOW) {
                            snap.lowPricePln ?: snap.avgPricePln ?: snap.lowHoloPricePln ?: snap.avgHoloPricePln
                        } else {
                            snap.avgPricePln ?: snap.lowPricePln ?: snap.avgHoloPricePln ?: snap.lowHoloPricePln
                        }
                    }
                }
                marketVal?.takeIf { it > 0.0 }
                    ?: if (isLegacyRow && !hasManual) snap.pricePln.takeIf { it > 0.0 } else null
            }
            PriceHistorySource.MANUAL -> {
                snap.manualPricePln?.takeIf { it > 0.0 }
                    ?: if (isLegacyRow && hasManual) snap.pricePln.takeIf { it > 0.0 } else null
            }
        }
        value?.let { ItemChartPoint(dateKey = snap.dateKey, pricePln = it) }
    }
}

private fun filterPointsByRange(
    all: List<ItemChartPoint>,
    range: ChartRange
): List<ItemChartPoint> {
    if (all.isEmpty() || range == ChartRange.ALL) return all
    val days = when (range) {
        ChartRange.D7 -> 7L
        ChartRange.D30 -> 30L
        ChartRange.D90 -> 90L
        ChartRange.ALL -> return all
    }
    val cutoff = LocalDate.now().minusDays(days).toString()
    val filtered = all.filter { it.dateKey >= cutoff }
    return filtered.ifEmpty { all.takeLast(1) }
}

@Composable
private fun ItemHistoryCanvas(
    points: List<ItemChartPoint>,
    trendColor: Color,
    selectedIndex: Int?,
    isScrubbing: Boolean,
    onScrubbingChanged: (Boolean) -> Unit,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val values = points.map { it.pricePln }
    val rawMin = values.minOrNull() ?: 0.0
    val rawMax = values.maxOrNull() ?: 0.0
    val rawSpan = rawMax - rawMin
    val meanVal = if (values.isNotEmpty()) values.average() else 0.0
    val hasRawRange = rawSpan > 0.001
    val baselineVal = values.firstOrNull() ?: 0.0

    val (minVal, maxVal) = when {
        values.isEmpty() -> 0.0 to 1.0
        meanVal > 0.0 && rawSpan < meanVal * 0.05 -> {
            (meanVal * 0.975).coerceAtLeast(0.0) to (meanVal * 1.025)
        }
        hasRawRange -> {
            val margin = rawSpan * 0.16
            (rawMin - margin).coerceAtLeast(0.0) to (rawMax + margin)
        }
        else -> (rawMin - 1.0).coerceAtLeast(0.0) to (rawMax + 1.0)
    }
    val span = (maxVal - minVal).takeIf { it > 0.001 } ?: 1.0
    val normMax = ((rawMax - minVal) / span).toFloat().coerceIn(0f, 1f)
    val normMin = ((rawMin - minVal) / span).toFloat().coerceIn(0f, 1f)
    val formattedMax = Formatters.formatPlnNumberOnly(rawMax)
    val formattedMin = Formatters.formatPlnNumberOnly(rawMin)

    Column(modifier = modifier) {
        val density = LocalDensity.current
        val rightLabelReservePx = with(density) { 56.dp.toPx() }
        val latestPoints by rememberUpdatedState(points)
        val latestOnScrubbingChanged by rememberUpdatedState(onScrubbingChanged)
        val latestOnSelectIndex by rememberUpdatedState(onSelectIndex)

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(rightLabelReservePx) {
                    val touchSlopPx = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial
                        )
                        val pts = latestPoints
                        if (pts.size < 2) return@awaitEachGesture
                        val startPos = down.position
                        val pointerId = down.id
                        val drawWidth = (size.width - rightLabelReservePx).coerceAtLeast(1f)
                        fun xToIndex(x: Float): Int {
                            val ratio = (x / drawWidth).coerceIn(0f, 1f)
                            return (ratio * (pts.size - 1)).roundToInt().coerceIn(0, pts.lastIndex)
                        }

                        var gestureDecided = false
                        var isHorizontalScrub = false
                        var lastHapticIdx = -1

                        try {
                            while (true) {
                                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                if (!change.pressed) {
                                    if (isHorizontalScrub) {
                                        change.consume()
                                    }
                                    break
                                }
                                val dx = change.position.x - startPos.x
                                val dy = change.position.y - startPos.y
                                if (!gestureDecided && (abs(dx) > touchSlopPx || abs(dy) > touchSlopPx)) {
                                    gestureDecided = true
                                    isHorizontalScrub = abs(dx) >= abs(dy) * 1.15f
                                    if (isHorizontalScrub) {
                                        latestOnScrubbingChanged(true)
                                        val startIdx = xToIndex(change.position.x)
                                        lastHapticIdx = startIdx
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnSelectIndex(startIdx)
                                    } else {
                                        // Vertical drag — pass straight through so the bottom sheet scrolls/closes naturally
                                        break
                                    }
                                }
                                if (isHorizontalScrub) {
                                    change.consume()
                                    val idx = xToIndex(change.position.x)
                                    if (idx != lastHapticIdx) {
                                        lastHapticIdx = idx
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnSelectIndex(idx)
                                    }
                                }
                            }
                        } finally {
                            if (isHorizontalScrub) {
                                latestOnScrubbingChanged(false)
                                latestOnSelectIndex(latestPoints.lastIndex.coerceAtLeast(0))
                            }
                        }
                    }
                }
        ) {
            val heightPx = with(density) { maxHeight.toPx() }
            val topPadPx = with(density) { 10.dp.toPx() }
            val bottomPadPx = with(density) { 10.dp.toPx() }
            val usableHeightPx = (heightPx - topPadPx - bottomPadPx).coerceAtLeast(1f)
            val maxLabelYPx = topPadPx + usableHeightPx * (1f - normMax)
            val minLabelYPx = topPadPx + usableHeightPx * (1f - normMin)
            val minTextH = with(density) { 13.dp.toPx() }

            Canvas(modifier = Modifier.fillMaxSize()) {
                val sidePad = 3.dp.toPx()
                val usableWidth = (size.width - rightLabelReservePx - sidePad).coerceAtLeast(1f)
                val coords = values.mapIndexed { idx, v ->
                    val x = if (values.size == 1) {
                        sidePad + usableWidth / 2f
                    } else {
                        sidePad + (idx.toFloat() / (values.size - 1).toFloat()) * usableWidth
                    }
                    val normY = ((v - minVal) / span).toFloat().coerceIn(0f, 1f)
                    val y = topPadPx + usableHeightPx * (1f - normY)
                    Offset(x, y)
                }

                val baseNorm = ((baselineVal - minVal) / span).toFloat().coerceIn(0f, 1f)
                val baselineY = topPadPx + usableHeightPx * (1f - baseNorm)
                drawLine(
                    color = ItemChartMutedColor.copy(alpha = 0.42f),
                    start = Offset(sidePad, baselineY),
                    end = Offset(size.width - rightLabelReservePx, baselineY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )

                if (coords.size == 1) {
                    val onlyPt = coords.first()
                    drawCircle(color = trendColor.copy(alpha = 0.22f), radius = 10.dp.toPx(), center = onlyPt)
                    drawCircle(color = Color.White, radius = 5.dp.toPx(), center = onlyPt)
                    drawCircle(color = trendColor, radius = 3.5.dp.toPx(), center = onlyPt)
                } else if (coords.size >= 2) {
                    val (strokePath, fillPath) = buildMonotoneCubicPaths(coords, size.height)
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(trendColor.copy(alpha = 0.20f), Color.Transparent),
                            startY = topPadPx,
                            endY = size.height
                        )
                    )
                    drawPath(
                        path = strokePath,
                        color = trendColor,
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    val activeIdx = (selectedIndex ?: coords.lastIndex).coerceIn(0, coords.lastIndex)
                    val activePt = coords[activeIdx]
                    if (isScrubbing || activeIdx != coords.lastIndex) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.25f),
                            start = Offset(activePt.x, topPadPx * 0.3f),
                            end = Offset(activePt.x, size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    drawCircle(
                        color = trendColor.copy(alpha = if (isScrubbing) 0.28f else 0.20f),
                        radius = if (isScrubbing) 11.dp.toPx() else 8.5.dp.toPx(),
                        center = activePt
                    )
                    drawCircle(
                        color = Color.White,
                        radius = if (isScrubbing) 5.5.dp.toPx() else 4.5.dp.toPx(),
                        center = activePt
                    )
                    drawCircle(
                        color = trendColor,
                        radius = if (isScrubbing) 3.8.dp.toPx() else 3.2.dp.toPx(),
                        center = activePt
                    )
                }
            }

            Text(
                text = formattedMax,
                style = TabularNumberStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium),
                color = ItemChartMutedColor,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(0, (maxLabelYPx - minTextH / 2f).roundToInt().coerceAtLeast(0)) }
            )
            if (hasRawRange && abs(minLabelYPx - maxLabelYPx) > minTextH * 1.4f) {
                Text(
                    text = formattedMin,
                    style = TabularNumberStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium),
                    color = ItemChartMutedColor,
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

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 56.dp),
            horizontalArrangement = if (points.size == 1) Arrangement.Center else Arrangement.SpaceBetween
        ) {
            Text(
                text = Formatters.formatDateKeyShort(points.first().dateKey),
                style = TabularNumberStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium),
                color = ItemChartMutedColor
            )
            if (points.size > 2) {
                Text(
                    text = Formatters.formatDateKeyShort(points[points.size / 2].dateKey),
                    style = TabularNumberStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium),
                    color = ItemChartMutedColor
                )
            }
            if (points.size >= 2) {
                Text(
                    text = Formatters.formatDateKeyShort(points.last().dateKey),
                    style = TabularNumberStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium),
                    color = ItemChartMutedColor
                )
            }
        }
    }
}

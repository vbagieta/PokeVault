package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.ChartPoint
import com.example.domain.model.ChartRange
import com.example.ui.components.AmoledBlack
import com.example.ui.components.AmoledNeutralFallback
import com.example.ui.components.VaultTopHeader
import com.example.ui.components.amoledTileGradient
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
import com.example.ui.theme.VaultSurface
import com.example.ui.util.Formatters
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartScreen(
    viewModel: ChartViewModel,
    onNavigateToSettings: () -> Unit,
    onScrollCollapsedChanged: (Boolean) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()
    com.example.ui.components.ReportScrollStateCollapse(
        scrollState = scrollState,
        onCollapsedChanged = onScrollCollapsedChanged
    )
    val selectedPoint = state.selectedPointIndex?.let { idx ->
        state.points.getOrNull(idx)
    }
    val activePoint = selectedPoint ?: state.points.lastOrNull()
    val valueAccentColor = when {
        activePoint != null && activePoint.isProfit -> ProfitEmerald
        activePoint != null && activePoint.isLoss -> LossCoral
        else -> Color.White
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultTopHeader(
            title = "Wykres kolekcji",
            subtitle = "Codzienne snapshoty wartości i ilości",
            onOpenSettings = onNavigateToSettings
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp)
                .padding(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Selected Day Inspection Card
            if (state.points.isNotEmpty()) {
                SelectedPointCard(
                    point = selectedPoint,
                    metric = state.selectedMetric
                )
            }

            // Interactive Line / Area Chart Canvas
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = VaultSurface,
                border = BorderStroke(1.dp, VaultBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
            ) {
                if (state.points.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Brak snapshotów historycznych. Dodaj karty lub zsynchronizuj ceny w Ustawieniach, aby rozpocząć zapis dzienny.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    CollectionHistoryCanvas(
                        points = state.points,
                        metric = state.selectedMetric,
                        valueAccentColor = valueAccentColor,
                        selectedIndex = state.selectedPointIndex,
                        onSelectIndex = viewModel::selectPoint,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    )
                }
            }

            // Time range selector: 7d, 1m, 3m, Od początku
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(ChartRange.entries) { range ->
                    val selected = state.selectedRange == range
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) TextPrimary else VaultSurface,
                        border = BorderStroke(1.dp, if (selected) TextPrimary else VaultBorder),
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { viewModel.selectRange(range) }
                            .testTag("chart_range_${range.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Text(
                                text = range.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (selected) ObsidianBg else TextPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Collapsible snapshot list breakdown (collapsed by default)
            if (state.points.isNotEmpty()) {
                var snapshotsExpanded by rememberSaveable { mutableStateOf(false) }
                var snapshotToDelete by remember { mutableStateOf<ChartPoint?>(null) }

                snapshotToDelete?.let { pt ->
                    AlertDialog(
                        onDismissRequest = { snapshotToDelete = null },
                        containerColor = VaultSurface,
                        title = {
                            Text(
                                text = "Usuń snapshot?",
                                color = TextPrimary
                            )
                        },
                        text = {
                            Text(
                                text = "Usunąć zapis z dnia ${pt.displayDate}?",
                                color = TextSecondary
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    viewModel.deleteSnapshot(pt.dateKey)
                                    snapshotToDelete = null
                                },
                                border = BorderStroke(1.dp, LossCoral.copy(alpha = 0.55f)),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.Transparent,
                                    contentColor = LossCoral
                                )
                            ) {
                                Text("Usuń")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { snapshotToDelete = null }) {
                                Text("Anuluj", color = TextSecondary)
                            }
                        }
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VaultSurface,
                    border = BorderStroke(1.dp, VaultBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { snapshotsExpanded = !snapshotsExpanded }
                        .testTag("chart_snapshots_toggle")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Zapisane snapshoty (${state.points.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Icon(
                            imageVector = if (snapshotsExpanded) VaultIcons.ExpandLess else VaultIcons.ExpandMore,
                            contentDescription = if (snapshotsExpanded) {
                                "Zwiń zapisane snapshoty"
                            } else {
                                "Rozwiń zapisane snapshoty"
                            },
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                AnimatedVisibility(
                    visible = snapshotsExpanded,
                    enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(200)) + fadeOut(tween(150))
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val todayKey = remember { java.time.LocalDate.now().toString() }
                        state.points.asReversed().take(10).forEach { pt ->
                            val isToday = pt.dateKey == todayKey
                            androidx.compose.runtime.key(pt.dateKey) {
                                val snapshotCard: @Composable () -> Unit = {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = VaultSurface,
                                        border = BorderStroke(1.dp, VaultBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = pt.displayDate,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = TextPrimary
                                            )
                                            Text(
                                                text = if (pt.totalValuePln > 0.0) {
                                                    Formatters.formatPln(pt.totalValuePln)
                                                } else {
                                                    "—"
                                                },
                                                style = TabularNumberStyle.copy(
                                                    fontSize = MaterialTheme.typography.labelLarge.fontSize,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = if (pt.totalValuePln > 0.0) TextPrimary else TextMuted
                                            )
                                        }
                                    }
                                }
                                if (isToday) {
                                    // Completely disable horizontal drag/swipe on today's snapshot
                                    snapshotCard()
                                } else {
                                    val dismissState = rememberSwipeToDismissBoxState(
                                        confirmValueChange = { value ->
                                            if (value == SwipeToDismissBoxValue.EndToStart) {
                                                snapshotToDelete = pt
                                            }
                                            false
                                        }
                                    )
                                    SwipeToDismissBox(
                                        state = dismissState,
                                        enableDismissFromStartToEnd = false,
                                        enableDismissFromEndToStart = true,
                                        backgroundContent = {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(
                                                        if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) {
                                                            LossCoral.copy(alpha = 0.22f)
                                                        } else {
                                                            LossCoral.copy(alpha = 0.08f)
                                                        }
                                                    )
                                                    .padding(horizontal = 18.dp),
                                                contentAlignment = Alignment.CenterEnd
                                            ) {
                                                Text(
                                                    text = "Usuń",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                    color = LossCoral
                                                )
                                            }
                                        },
                                        content = { snapshotCard() }
                                    )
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
private fun SelectedPointCard(
    point: ChartPoint?,
    metric: ChartMetric
) {
    val isValueMode = metric == ChartMetric.VALUE_PLN
    val hasCost = point?.hasCostBasis == true
    val isProfit = point?.isProfit == true
    val isLoss = point?.isLoss == true
    val pnl = point?.profitLossPln ?: 0.0
    val pnlPct = point?.profitLossPercent
    val pctTagColor = when {
        isProfit -> ProfitEmerald
        isLoss -> LossCoral
        else -> TextPrimary
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = VaultSurface,
        border = BorderStroke(1.dp, VaultBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (point == null) {
                Text(
                    text = "Dotknij punktu na wykresie, aby podejrzeć szczegóły dnia.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = point.displayDate,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (isValueMode) {
                                Formatters.formatPln(point.totalValuePln)
                            } else {
                                "${point.totalCardsCount} szt."
                            },
                            style = MaterialTheme.typography.headlineMedium.merge(TabularNumberStyle),
                            color = TextPrimary,
                            modifier = Modifier.testTag("chart_selected_value")
                        )
                        if (isValueMode && pnlPct != null) {
                            val pSign = if (pnlPct > 0.0) "+" else ""
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = pctTagColor.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, pctTagColor.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "$pSign${String.format(java.util.Locale.US, "%.1f", pnlPct).replace('.', ',')}%",
                                    style = TabularNumberStyle.copy(
                                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = pctTagColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    if (isValueMode && (hasCost || isProfit)) {
                        val sign = if (pnl > 0.005) "+" else ""
                        val costPart = if (hasCost) " · Koszt: ${Formatters.formatPln(point.totalCostPln)}" else ""
                        val pnlLabel = if (isLoss) "Strata" else "Zysk"
                        Text(
                            text = "$pnlLabel: $sign${Formatters.formatPln(pnl)}$costPart",
                            style = TabularNumberStyle.copy(
                                fontSize = MaterialTheme.typography.labelMedium.fontSize,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = pctTagColor
                        )
                    }
                    if (!isValueMode) {
                        Text(
                            text = "Wartość kolekcji: ${Formatters.formatPln(point.totalValuePln)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionHistoryCanvas(
    points: List<ChartPoint>,
    metric: ChartMetric,
    valueAccentColor: Color,
    selectedIndex: Int?,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val isValueMode = metric == ChartMetric.VALUE_PLN
    val values = points.map { if (isValueMode) it.totalValuePln else it.totalCardsCount.toDouble() }
    val rawMin = values.minOrNull() ?: 0.0
    val rawMax = values.maxOrNull() ?: 0.0
    val rawSpan = rawMax - rawMin
    val meanVal = if (values.isNotEmpty()) values.average() else 0.0
    val hasRawRange = rawSpan > 0.001

    // Realistic Y-axis domain:
    // - If variation is < 5% of mean (with mean > 0), expand to ±2.5% around the mean.
    // - Otherwise add 15% breathing margin above max and below min.
    val (minVal, maxVal) = when {
        values.isEmpty() -> 0.0 to 1.0
        meanVal > 0.0 && rawSpan < meanVal * 0.05 -> {
            val lo = (meanVal * 0.975).coerceAtLeast(0.0)
            val hi = meanVal * 1.025
            lo to hi
        }
        hasRawRange -> {
            val margin = rawSpan * 0.15
            (rawMin - margin).coerceAtLeast(0.0) to (rawMax + margin)
        }
        else -> {
            (rawMin - 1.0).coerceAtLeast(0.0) to (rawMax + 1.0)
        }
    }
    val hasRange = (maxVal - minVal) > 0.001

    val lineColor = if (isValueMode) valueAccentColor else CyanAccent

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isValueMode) Formatters.formatPln(rawMax) else "${rawMax.roundToInt()} szt.",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            if (hasRawRange) {
                Text(
                    text = if (isValueMode) "min: ${Formatters.formatPln(rawMin)}" else "min: ${rawMin.roundToInt()} szt.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            if (points.size == 1) {
                                onSelectIndex(0)
                            } else if (points.size > 1 && size.width > 0) {
                                val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                val idx = (ratio * (points.size - 1)).roundToInt()
                                onSelectIndex(idx.coerceIn(0, points.lastIndex))
                            }
                        }
                    }
                    .pointerInput(points) {
                        detectDragGestures { change, _ ->
                            if (points.size > 1 && size.width > 0) {
                                val ratio = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                val idx = (ratio * (points.size - 1)).roundToInt()
                                onSelectIndex(idx.coerceIn(0, points.lastIndex))
                            }
                        }
                    }
            ) {
                val span = if (hasRange) (maxVal - minVal) else 1.0
                val topPad = 14f
                val bottomPad = 14f
                val sidePad = 10f
                val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val usableWidth = (size.width - sidePad * 2f).coerceAtLeast(1f)

                // Horizontal reference grid lines
                val gridLines = 3
                for (i in 0..gridLines) {
                    val y = topPad + (usableHeight / gridLines) * i
                    drawLine(
                        color = VaultBorder,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    )
                }

                val coords = values.mapIndexed { idx, v ->
                    val x = if (values.size == 1) {
                        size.width / 2f
                    } else {
                        sidePad + (idx.toFloat() / (values.size - 1).toFloat()) * usableWidth
                    }
                    val normY = if (hasRange) ((v - minVal) / span).toFloat() else 0.5f
                    val y = topPad + usableHeight * (1f - normY)
                    Offset(x, y)
                }

                if (coords.size == 1) {
                    val onlyPt = coords.first()
                    drawLine(
                        color = lineColor.copy(alpha = 0.35f),
                        start = Offset(sidePad, onlyPt.y),
                        end = Offset(size.width - sidePad, onlyPt.y),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )
                    drawCircle(
                        color = lineColor.copy(alpha = 0.20f),
                        radius = 18f,
                        center = onlyPt
                    )
                } else if (coords.size >= 2) {
                    val strokePath = Path().apply {
                        moveTo(coords.first().x, coords.first().y)
                        for (i in 1 until coords.size) {
                            lineTo(coords[i].x, coords[i].y)
                        }
                    }

                    val fillPath = Path().apply {
                        moveTo(coords.first().x, size.height)
                        lineTo(coords.first().x, coords.first().y)
                        for (i in 1 until coords.size) {
                            lineTo(coords[i].x, coords[i].y)
                        }
                        lineTo(coords.last().x, size.height)
                        close()
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                lineColor.copy(alpha = 0.28f),
                                Color.Transparent
                            )
                        )
                    )

                    drawPath(
                        path = strokePath,
                        color = lineColor,
                        style = Stroke(
                            width = 4f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                coords.forEachIndexed { idx, pt ->
                    val isSelected = idx == selectedIndex || coords.size == 1
                    if (isSelected) {
                        drawLine(
                            color = lineColor.copy(alpha = 0.45f),
                            start = Offset(pt.x, 0f),
                            end = Offset(pt.x, size.height),
                            strokeWidth = 2f
                        )
                        drawCircle(
                            color = ObsidianBg,
                            radius = 10f,
                            center = pt
                        )
                        drawCircle(
                            color = lineColor,
                            radius = 7f,
                            center = pt
                        )
                    } else {
                        drawCircle(
                            color = lineColor.copy(alpha = 0.7f),
                            radius = 3.5f,
                            center = pt
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (points.size == 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = Formatters.formatDateKeyShort(points.first().dateKey),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = Formatters.formatDateKeyShort(points.first().dateKey),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                if (points.size > 2) {
                    Text(
                        text = Formatters.formatDateKeyShort(points[points.size / 2].dateKey),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
                Text(
                    text = Formatters.formatDateKeyShort(points.last().dateKey),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
    }
}

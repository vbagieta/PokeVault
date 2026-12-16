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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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

@Composable
fun ChartScreen(
    viewModel: ChartViewModel,
    onNavigateToSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Selected Day Inspection Card
            SelectedPointCard(
                point = selectedPoint,
                metric = state.selectedMetric
            )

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
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.selectRange(range) },
                        label = {
                            Text(
                                text = range.label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanAccent.copy(alpha = 0.18f),
                            selectedLabelColor = CyanAccent,
                            containerColor = VaultSurface,
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = VaultBorder,
                            selectedBorderColor = CyanAccent
                        ),
                        modifier = Modifier.testTag("chart_range_${range.name.lowercase()}")
                    )
                }
            }

            // Collapsible snapshot list breakdown (collapsed by default)
            if (state.points.isNotEmpty()) {
                var snapshotsExpanded by rememberSaveable { mutableStateOf(false) }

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
                        state.points.asReversed().take(10).forEach { pt ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = VaultSurface,
                                border = BorderStroke(1.dp, VaultBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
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
                                            "${Formatters.formatPln(pt.totalValuePln)} · ${pt.totalCardsCount} szt."
                                        } else {
                                            "${pt.totalCardsCount} szt."
                                        },
                                        style = TabularNumberStyle.copy(
                                            fontSize = MaterialTheme.typography.labelLarge.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = if (pt.totalValuePln > 0.0) ProfitEmerald else CyanAccent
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
    val glowColor = when {
        isValueMode && isProfit -> ProfitEmerald
        isValueMode && isLoss -> LossCoral
        isValueMode -> Color.White
        else -> CyanAccent
    }
    val hasAccent = point != null && (point.totalCardsCount > 0 || point.totalValuePln > 0.0)
    val animatedGlow by animateColorAsState(
        targetValue = glowColor,
        animationSpec = tween(durationMillis = 320),
        label = "chart_summary_tile_glow"
    )
    val borderColor = when {
        isValueMode && isProfit -> ProfitEmerald.copy(alpha = 0.42f)
        isValueMode && isLoss -> LossCoral.copy(alpha = 0.42f)
        isValueMode -> Color.White.copy(alpha = 0.24f)
        else -> CyanAccent.copy(alpha = 0.35f)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AmoledBlack,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .amoledTileGradient(
                    glowColor = animatedGlow,
                    hasAccent = hasAccent
                )
        ) {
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
                        text = "Snapshot: ${point.displayDate}",
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            isValueMode && isProfit -> ProfitEmerald
                            isValueMode && isLoss -> LossCoral
                            else -> TextSecondary
                        }
                    )
                    Text(
                        text = if (isValueMode) {
                            Formatters.formatPln(point.totalValuePln)
                        } else {
                            "${point.totalCardsCount} szt."
                        },
                        style = MaterialTheme.typography.headlineMedium.merge(TabularNumberStyle),
                        color = when {
                            isValueMode && isProfit -> ProfitEmerald
                            isValueMode && isLoss -> LossCoral
                            else -> TextPrimary
                        },
                        modifier = Modifier.testTag("chart_selected_value")
                    )
                    if (isValueMode && (hasCost || isProfit)) {
                        val sign = if (pnl > 0.005) "+" else ""
                        val pctText = pnlPct?.let {
                            val pSign = if (it > 0.0) "+" else ""
                            " ($pSign${String.format(java.util.Locale.US, "%.1f", it)}%)"
                        }.orEmpty()
                        val costPart = if (hasCost) " · Koszt: ${Formatters.formatPln(point.totalCostPln)}" else ""
                        val pnlLabel = if (isLoss) "Strata" else "Zysk"
                        Text(
                            text = "$pnlLabel: $sign${Formatters.formatPln(pnl)}$pctText$costPart",
                            style = TabularNumberStyle.copy(
                                fontSize = MaterialTheme.typography.labelMedium.fontSize,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = when {
                                isProfit -> ProfitEmerald
                                isLoss -> LossCoral
                                else -> TextPrimary
                            }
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
    val minVal = values.minOrNull() ?: 0.0
    val maxVal = values.maxOrNull() ?: 0.0
    val hasRange = (maxVal - minVal) > 0.001

    val lineColor = if (isValueMode) valueAccentColor else CyanAccent

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isValueMode) Formatters.formatPln(maxVal) else "${maxVal.roundToInt()} szt.",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            if (hasRange) {
                Text(
                    text = if (isValueMode) "min: ${Formatters.formatPln(minVal)}" else "min: ${minVal.roundToInt()} szt.",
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

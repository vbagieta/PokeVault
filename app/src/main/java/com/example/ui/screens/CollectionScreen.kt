package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.CardCatalogEntity
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardVariant
import com.example.domain.model.GroupedCollectionCard
import com.example.domain.model.PortfolioSummary
import com.example.domain.model.cardLanguage
import com.example.domain.model.isSpecialRarityBucket
import com.example.domain.model.languageBadgeLabel
import com.example.domain.model.normalizedRarityBucket
import com.example.ui.components.AddOrEditCardSheet
import com.example.ui.components.AmoledBlack
import com.example.ui.components.AmoledNeutralFallback
import com.example.ui.components.CardArtwork
import com.example.ui.components.SetCardDetailSheet
import com.example.ui.components.VaultTopHeader
import com.example.ui.components.amoledTileGradient
import com.example.ui.theme.AmberNotice
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ReverseHoloViolet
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

@Composable
fun CollectionScreen(
    viewModel: CollectionViewModel,
    onNavigateToSearch: () -> Unit,
    onNavigateToScanner: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultTopHeader(
            title = "PokéVault",
            subtitle = "Kolekcja kart Pokémon",
            onOpenSettings = onNavigateToSettings
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 720.dp)
                .fillMaxWidth()
        ) {
            if (!state.hasAnyCards) {
                EmptyCollectionState(
                    spotlightCard = state.emptySpotlightCard,
                    onOpenSearch = onNavigateToSearch,
                    onOpenScanner = onNavigateToScanner
                )
            } else {
                val gridState = rememberLazyGridState()
                var lastSort by remember { mutableStateOf(state.cardsSort) }
                var lastFilter by remember { mutableStateOf(state.cardsFilter) }
                var lastLanguage by remember { mutableStateOf(state.languageFilter) }

                LaunchedEffect(state.cardsSort, state.cardsFilter, state.languageFilter) {
                    val changed = state.cardsSort != lastSort ||
                        state.cardsFilter != lastFilter ||
                        state.languageFilter != lastLanguage
                    lastSort = state.cardsSort
                    lastFilter = state.cardsFilter
                    lastLanguage = state.languageFilter
                    if (changed &&
                        (gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0)
                    ) {
                        gridState.animateScrollToItem(0)
                    }
                }

                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 112.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(span = { GridItemSpan(3) }) {
                        PortfolioSummaryCard(summary = state.summary)
                    }

                    item(span = { GridItemSpan(3) }) {
                        CollectionFilterSortRow(
                            availableLanguages = state.availableLanguages,
                            selectedLanguage = state.languageFilter,
                            selectedFilter = state.cardsFilter,
                            selectedSort = state.cardsSort,
                            onSelectLanguage = viewModel::setLanguageFilter,
                            onSelectFilter = viewModel::setCardsFilter,
                            onSelectSort = viewModel::setCardsSort
                        )
                    }

                    if (state.cards.isEmpty()) {
                        item(span = { GridItemSpan(3) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp, horizontal = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Brak kart w kolekcji dla wybranego filtra.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        val showMultiLangUi = state.availableLanguages.size > 1
                        val singleActiveLang = state.availableLanguages.singleOrNull()
                        items(
                            items = state.cards,
                            key = { it.card.cardId }
                        ) { grouped ->
                            CollectionGridCardItem(
                                grouped = grouped,
                                showLanguageBadge = showMultiLangUi || grouped.card.cardLanguage() != singleActiveLang,
                                onClick = { viewModel.selectCard(grouped.card.cardId) }
                            )
                        }
                    }
                }
            }
        }
    }

    val showMultiLangUi = state.availableLanguages.size > 1
    val singleActiveLang = state.availableLanguages.singleOrNull()

    val selectedGroup = state.allCards.firstOrNull { it.card.cardId == state.selectedCardId }
    if (selectedGroup != null && state.cardToAdd == null && state.editingEntry == null) {
        SetCardDetailSheet(
            card = selectedGroup.card,
            ownedGroup = selectedGroup,
            showLanguageRow = showMultiLangUi || selectedGroup.card.cardLanguage() != singleActiveLang,
            onDismiss = { viewModel.selectCard(null) },
            onAddCopy = { viewModel.startAddCard(selectedGroup.card) },
            onEditEntry = { entry -> viewModel.startEditingEntry(entry) },
            onDeleteEntry = { entryId -> viewModel.deleteEntry(entryId) }
        )
    }

    val cardToAdd = state.cardToAdd
    if (cardToAdd != null) {
        AddOrEditCardSheet(
            card = cardToAdd,
            showLanguageBadge = showMultiLangUi || cardToAdd.cardLanguage() != singleActiveLang,
            onDismiss = viewModel::dismissAddCard,
            onConfirm = { variant, condition, qty ->
                viewModel.confirmAddCard(cardToAdd, variant, condition, qty)
            }
        )
    }

    val editingEntry = state.editingEntry
    val editingCard = editingEntry?.let { entry ->
        state.allCards.firstOrNull { it.card.cardId == entry.cardId }?.card
    }
    if (editingEntry != null && editingCard != null) {
        AddOrEditCardSheet(
            card = editingCard,
            initialEntry = editingEntry,
            showLanguageBadge = showMultiLangUi || editingCard.cardLanguage() != singleActiveLang,
            onDismiss = { viewModel.startEditingEntry(null) },
            onConfirm = { variant, condition, qty ->
                viewModel.updateEntry(
                    entryId = editingEntry.id,
                    variant = variant,
                    condition = condition,
                    quantity = qty
                )
            }
        )
    }
}

@Composable
private fun CollectionFilterSortRow(
    availableLanguages: List<CardLanguage>,
    selectedLanguage: CollectionLanguageFilter,
    selectedFilter: CollectionCardsFilter,
    selectedSort: CollectionCardsSort,
    onSelectLanguage: (CollectionLanguageFilter) -> Unit,
    onSelectFilter: (CollectionCardsFilter) -> Unit,
    onSelectSort: (CollectionCardsSort) -> Unit
) {
    val chipShape = RoundedCornerShape(10.dp)
    val visibleLangFilters = remember(availableLanguages) {
        buildList {
            add(CollectionLanguageFilter.ALL)
            if (CardLanguage.ENGLISH in availableLanguages) add(CollectionLanguageFilter.EN)
            if (CardLanguage.JAPANESE in availableLanguages) add(CollectionLanguageFilter.JA)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        if (availableLanguages.size > 1) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(visibleLangFilters) { langFilter ->
                    val selected = selectedLanguage == langFilter
                    val label = when (langFilter) {
                        CollectionLanguageFilter.ALL -> "Wszystkie"
                        CollectionLanguageFilter.EN -> "EN"
                        CollectionLanguageFilter.JA -> "JA"
                    }
                    CollectionBarChip(
                        label = label,
                        selected = selected,
                        shape = chipShape,
                        onClick = { onSelectLanguage(langFilter) },
                        modifier = Modifier.testTag("collection_language_filter_${langFilter.name.lowercase()}")
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(CollectionCardsFilter.entries) { filter ->
                    val selected = selectedFilter == filter
                    CollectionBarChip(
                        label = filter.label,
                        selected = selected,
                        shape = chipShape,
                        onClick = { onSelectFilter(filter) },
                        modifier = Modifier.testTag("collection_cards_filter_${filter.name.lowercase()}")
                    )
                }
            }

            var sortMenuExpanded by remember { mutableStateOf(false) }
            val isCustomSort = selectedSort != CollectionCardsSort.DEFAULT
            Box {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(chipShape)
                        .clickable { sortMenuExpanded = true }
                        .testTag("collection_cards_sort_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = chipShape,
                        color = if (isCustomSort) CyanAccent.copy(alpha = 0.16f) else VaultSurface,
                        border = BorderStroke(1.dp, if (isCustomSort) CyanAccent else VaultBorder),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (isCustomSort) selectedSort.shortLabel else "Sortuj",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (isCustomSort) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (isCustomSort) CyanAccent else TextSecondary,
                                maxLines = 1
                            )
                            Icon(
                                imageVector = Icons.Filled.ArrowDropDown,
                                contentDescription = "Wybierz sortowanie kart w kolekcji",
                                tint = if (isCustomSort) CyanAccent else TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false },
                    containerColor = VaultSurfaceElevated
                ) {
                    CollectionCardsSort.entries.forEach { sortOption ->
                        val isSelected = selectedSort == sortOption
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = sortOption.label,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (isSelected) CyanAccent else TextPrimary
                                )
                            },
                            onClick = {
                                onSelectSort(sortOption)
                                sortMenuExpanded = false
                            },
                            modifier = Modifier.testTag("collection_cards_sort_option_${sortOption.name.lowercase()}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionBarChip(
    label: String,
    selected: Boolean,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = shape,
            color = if (selected) TextPrimary else VaultSurface,
            border = BorderStroke(1.dp, if (selected) TextPrimary else VaultBorder),
            modifier = Modifier.height(38.dp)
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (selected) ObsidianBg else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PortfolioSummaryCard(
    summary: PortfolioSummary
) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    val hasCards = summary.totalCopies > 0
    val animatedGlow by animateColorAsState(
        targetValue = if (hasCards) CyanAccent else AmoledNeutralFallback,
        animationSpec = tween(durationMillis = 320),
        label = "portfolio_tile_glow"
    )
    val borderColor = if (hasCards) CyanAccent.copy(alpha = 0.28f) else VaultBorderSubtle

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AmoledBlack,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable { isExpanded = !isExpanded }
            .testTag("portfolio_summary_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .amoledTileGradient(
                    glowColor = animatedGlow,
                    hasAccent = hasCards
                )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.portfolio_collection_label),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Icon(
                                imageVector = if (isExpanded) VaultIcons.ExpandLess else VaultIcons.ExpandMore,
                                contentDescription = if (isExpanded) "Zwiń szczegóły kolekcji" else "Rozwiń szczegóły kolekcji",
                                tint = TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = "${summary.totalCopies} szt.",
                            style = MaterialTheme.typography.displaySmall,
                            color = TextPrimary,
                            modifier = Modifier.testTag("portfolio_total_cards")
                        )
                        Text(
                            text = "${summary.uniqueCards} unikalnych kart",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                AnimatedVisibility(
                    visible = isExpanded,
                    enter = expandVertically(),
                    exit = shrinkVertically()
                ) {
                    Column(
                        modifier = Modifier.padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatPill(
                                label = stringResource(R.string.portfolio_cards_total),
                                value = summary.totalCopies.toString(),
                                modifier = Modifier.weight(1f)
                            )
                            StatPill(
                                label = stringResource(R.string.portfolio_unique_cards),
                                value = summary.uniqueCards.toString(),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (summary.finishBreakdown.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(summary.finishBreakdown) { finish ->
                                    val tint = when (finish.variant) {
                                        CardVariant.REVERSE_HOLO -> ReverseHoloViolet
                                        CardVariant.HOLO -> CyanAccent
                                        CardVariant.FIRST_EDITION -> AmberNotice
                                        CardVariant.NORMAL -> TextSecondary
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = VaultSurfaceElevated,
                                        border = BorderStroke(1.dp, VaultBorder)
                                    ) {
                                        Text(
                                            text = "${finish.variant.labelPl}: ${finish.count}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tint,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (summary.rarityBreakdown.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(summary.rarityBreakdown) { item ->
                                    val isPromo = item.rarity.contains("promo", ignoreCase = true)
                                    val isSpecial = isSpecialRarityBucket(item.rarity)
                                    val labelColor = when {
                                        isPromo -> AmberNotice
                                        isSpecial -> CyanAccent
                                        else -> TextSecondary
                                    }
                                    val borderColorChip = when {
                                        isPromo -> AmberNotice.copy(alpha = 0.5f)
                                        isSpecial -> CyanAccent.copy(alpha = 0.45f)
                                        else -> VaultBorder
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = VaultSurfaceHighest,
                                        border = BorderStroke(1.dp, borderColorChip)
                                    ) {
                                        Text(
                                            text = "${item.rarity} · ${item.count}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = labelColor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
}

@Composable
private fun StatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = VaultSurfaceElevated,
        border = BorderStroke(1.dp, VaultBorder),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Text(
                text = value,
                style = TabularNumberStyle.copy(
                    fontSize = MaterialTheme.typography.labelLarge.fontSize,
                    fontWeight = FontWeight.Bold
                ),
                color = TextPrimary
            )
        }
    }
}

@Composable
private fun CollectionGridCardItem(
    grouped: GroupedCollectionCard,
    showLanguageBadge: Boolean,
    onClick: () -> Unit
) {
    val hasReverse = grouped.entries.any { it.item.variant == CardVariant.REVERSE_HOLO.name }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(2.dp)
            .testTag("collection_card_${grouped.card.cardId}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            CardArtwork(
                card = grouped.card,
                highRes = false,
                modifier = Modifier.fillMaxWidth()
            )

            val langBadge = grouped.card.languageBadgeLabel()
            if (showLanguageBadge && langBadge != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = ObsidianBg.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                ) {
                    Text(
                        text = langBadge,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = CyanAccent,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

            if (grouped.totalQuantity > 1) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = ObsidianBg.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                ) {
                    Text(
                        text = "x${grouped.totalQuantity}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = CyanAccent,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

            if (hasReverse) {
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = ObsidianBg.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, ReverseHoloViolet.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(5.dp)
                ) {
                    Text(
                        text = "REV",
                        style = MaterialTheme.typography.labelSmall,
                        color = ReverseHoloViolet,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }

        Text(
            text = grouped.card.name,
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = grouped.card.displayNumber,
            style = TabularNumberStyle.copy(fontSize = 10.sp),
            color = CyanAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun EmptyCollectionState(
    spotlightCard: CardCatalogEntity?,
    onOpenSearch: () -> Unit,
    onOpenScanner: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
            .padding(bottom = 104.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = VaultSurface,
            border = BorderStroke(1.dp, VaultBorder),
            modifier = Modifier
                .fillMaxWidth()
                .height(204.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                VaultSurfaceElevated,
                                VaultSurface
                            )
                        )
                    )
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                if (spotlightCard != null) {
                    Row(
                        modifier = Modifier
                            .wrapContentWidth()
                            .widthIn(max = 360.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CardArtwork(
                            card = spotlightCard,
                            highRes = true,
                            modifier = Modifier.fillMaxHeight()
                        )

                        Column(
                            modifier = Modifier.widthIn(min = 110.dp, max = 185.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                text = spotlightCard.name,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = spotlightCard.displayNumber,
                                style = TabularNumberStyle.copy(fontSize = 13.sp),
                                color = CyanAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = spotlightCard.normalizedRarityBucket(),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = TextMuted
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = stringResource(R.string.empty_vault_title),
            style = MaterialTheme.typography.headlineSmall,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.empty_vault_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onOpenSearch,
                colors = ButtonDefaults.buttonColors(
                    containerColor = TextPrimary,
                    contentColor = ObsidianBg
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("empty_open_search_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = ObsidianBg,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = "Szukaj",
                    style = MaterialTheme.typography.labelLarge
                )
            }
            OutlinedButton(
                onClick = onOpenScanner,
                border = BorderStroke(1.dp, VaultBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = VaultSurface,
                    contentColor = TextPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("empty_open_scanner_button")
            ) {
                Icon(
                    imageVector = VaultIcons.Scanner,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text("Skaner", color = TextPrimary)
            }
        }
    }
}

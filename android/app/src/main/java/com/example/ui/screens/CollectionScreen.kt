package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import com.example.data.local.SealedProductEntity
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardVariant
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.GroupedCollectionCard
import com.example.domain.model.GroupedCollectionSealed
import com.example.domain.model.PortfolioSummary
import com.example.domain.model.cardLanguage
import com.example.domain.model.effectiveUnitPricePln
import com.example.domain.model.isSpecialRarityBucket
import com.example.domain.model.languageBadgeLabel
import com.example.domain.model.normalizedRarityBucket
import com.example.ui.components.AddOrEditCardSheet
import com.example.ui.components.AddOrEditSealedSheet
import com.example.ui.components.AmoledBlack
import com.example.ui.components.AmoledNeutralFallback
import com.example.ui.components.AddCustomCardSheet
import com.example.ui.components.ArtworkPillBadge
import com.example.ui.components.CustomItemMode
import com.example.ui.components.CardArtwork
import com.example.ui.components.FloatingLiquidHeader
import com.example.ui.components.FloatingLiquidPanel
import com.example.ui.components.HeaderGlassActionButton
import com.example.ui.components.HeaderScrollFade
import com.example.ui.components.LiquidDropdownMenu
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.LiquidGlassTintedButton
import com.example.ui.components.LiquidSegmentedControl
import com.example.ui.components.SettingsIconButton
import com.example.ui.components.detectPinchGridColumns
import com.example.ui.components.horizontalTabSwipeGesture
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.example.ui.components.ReportLazyGridScrollCollapse
import com.example.ui.components.SealedArtwork
import com.example.ui.components.SetCardDetailSheet
import com.example.ui.components.SetSealedDetailSheet
import com.example.ui.components.SoftPillChip
import com.example.ui.components.VaultMenuBorder
import com.example.ui.components.VaultMenuDivider
import com.example.ui.components.VaultMenuShape
import com.example.ui.components.VaultSpringVisibility
import com.example.ui.components.VaultSurfaceStroke
import com.example.ui.theme.AmberNotice
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.LossCoral
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ProfitEmerald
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
import com.example.ui.util.Formatters

@Composable
fun CollectionScreen(
    viewModel: CollectionViewModel,
    resetTrigger: Int = 0,
    openAddCustomTrigger: Int = 0,
    externalSearchQuery: String = "",
    isScreenVisible: Boolean = true,
    onScrollCollapsedChanged: (Boolean) -> Unit = {},
    onNavigateToSearch: () -> Unit,
    onOpenSpotlightCard: (CardCatalogEntity) -> Unit = {},
    onNavigateToSettings: () -> Unit,
    onOpenRemoteEras: () -> Unit = onNavigateToSettings,
    onCustomItemEditorOpenChanged: (Boolean) -> Unit = {},
    onFilterTouchActiveChanged: (Boolean) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showAddCustomCardSheet by remember { mutableStateOf(false) }
    var editingCustomCard by remember { mutableStateOf<CardCatalogEntity?>(null) }
    var editingCustomSealed by remember { mutableStateOf<SealedProductEntity?>(null) }
    var editorBackProgress by remember { mutableFloatStateOf(0f) }
    val isCustomItemEditorOpen = showAddCustomCardSheet || editingCustomCard != null || editingCustomSealed != null

    LaunchedEffect(openAddCustomTrigger) {
        if (openAddCustomTrigger > 0) {
            showAddCustomCardSheet = true
        }
    }
    LaunchedEffect(externalSearchQuery) {
        viewModel.setSearchQuery(externalSearchQuery)
    }
    LaunchedEffect(isCustomItemEditorOpen) {
        onCustomItemEditorOpenChanged(isCustomItemEditorOpen)
    }
    DisposableEffect(Unit) {
        onDispose {
            onCustomItemEditorOpenChanged(false)
        }
    }

    val density = LocalDensity.current
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerHeightDp = with(density) { headerHeightPx.toDp() }.coerceAtLeast(100.dp)
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (isCustomItemEditorOpen) {
                    val p = editorBackProgress
                    translationX = -((1f - p) * 28.dp.toPx())
                    val scale = 0.96f + (0.04f * p)
                    scaleX = scale
                    scaleY = scale
                }
            }
            .background(ObsidianBg)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
            val showForcedNoModules = state.forceEmptyPreviewMode == "no_modules"
            val showForcedEmptyVault = state.forceEmptyPreviewMode == "empty_vault"
            if (!state.isLoaded) {
                Box(modifier = Modifier.fillMaxSize().background(ObsidianBg))
            } else if (showForcedNoModules || showForcedEmptyVault || !state.hasAnyCards) {
                EmptyCollectionState(
                    hasDatabaseData = when {
                        showForcedNoModules -> false
                        showForcedEmptyVault -> true
                        else -> state.hasDatabaseData
                    },
                    spotlightCard = state.emptySpotlightCard,
                    onOpenSearch = onNavigateToSearch,
                    onOpenSpotlightCard = onOpenSpotlightCard,
                    onOpenSettings = onNavigateToSettings,
                    onOpenRemoteEras = onOpenRemoteEras
                )
            } else {
                val gridState = rememberLazyGridState()
                ReportLazyGridScrollCollapse(
                    gridState = gridState,
                    onCollapsedChanged = onScrollCollapsedChanged
                )
                LaunchedEffect(resetTrigger) {
                    if (resetTrigger > 0) {
                        viewModel.resetFiltersAndSort()
                        gridState.scrollToItem(0)
                    }
                }
                LaunchedEffect(externalSearchQuery) {
                    if (gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0) {
                        gridState.scrollToItem(0)
                    }
                }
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

                val isSealedTab = state.selectedTab == CollectionContentTab.SEALED
                var cardsGridColumns by rememberSaveable { mutableIntStateOf(state.defaultGridColumns) }
                LaunchedEffect(state.defaultGridColumns) {
                    cardsGridColumns = state.defaultGridColumns
                }
                var isFilterPanelTouched by remember { mutableStateOf(false) }
                var isSegmentedTouched by remember { mutableStateOf(false) }
                val columnsCount = if (isSealedTab) 2 else cardsGridColumns
                LaunchedEffect(isSealedTab, state.availableLanguages.size) {
                    if (isSealedTab && state.availableLanguages.size <= 1 && filtersExpanded) {
                        filtersExpanded = false
                    }
                }

                androidx.compose.runtime.CompositionLocalProvider(
                    com.example.ui.components.LocalBlockParentTabSwipe provides { isSegmentedTouched = it }
                ) {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columnsCount),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 0.dp,
                        bottom = 118.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(if (isSealedTab) 12.dp else 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (!isSealedTab) {
                                Modifier.detectPinchGridColumns(cardsGridColumns) { cols ->
                                    cardsGridColumns = cols
                                    viewModel.setDefaultGridColumns(cols)
                                }
                            } else Modifier
                        )
                        .horizontalTabSwipeGesture(
                            enabled = !isFilterPanelTouched && !isSegmentedTouched,
                            currentIndex = if (isSealedTab) 1 else 0,
                            itemCount = 2,
                            onSelectIndex = { idx ->
                                viewModel.selectTab(
                                    if (idx == 0) CollectionContentTab.CARDS else CollectionContentTab.SEALED
                                )
                            }
                        )
                ) {
                    // Header sits at the top of the grid so when scrolling down it stays back
                    // at the top and lets cards occupy the full screen height unobstructed!
                    item(
                        key = "collection_header_tile",
                        span = { GridItemSpan(columnsCount) }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FloatingLiquidHeader(
                                backdrop = null,
                                horizontalPadding = 0.dp,
                                showStatusBarScrim = false,
                                bottomContent = {
                                    CollectionHeaderControls(
                                        hasBothCardsAndSealed = state.hasBothCardsAndSealed,
                                        selectedTab = state.selectedTab,
                                        cardsCount = state.summary.totalCopies,
                                        sealedCount = state.summary.sealedCopies,
                                        onSelectTab = viewModel::selectTab,
                                        availableLanguages = state.availableLanguages,
                                        selectedLanguage = state.languageFilter,
                                        selectedFilter = state.cardsFilter,
                                        selectedSort = state.cardsSort,
                                        selectedSealedSort = state.sealedSort,
                                        defaultCardsSort = state.defaultCardsSort,
                                        defaultSealedSort = state.defaultSealedSort,
                                        filtersExpanded = filtersExpanded,
                                        onToggleFilters = { filtersExpanded = !filtersExpanded },
                                        onSelectSort = viewModel::setCardsSort,
                                        onSelectSealedSort = viewModel::setSealedSort
                                    )
                                }
                            ) {
                                Text(
                                    text = "PokéVault",
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    com.example.ui.components.HeaderActionIconButton(
                                        icon = androidx.compose.material.icons.Icons.Filled.Add,
                                        contentDescription = "Dodaj własną kartę",
                                        onClick = { showAddCustomCardSheet = true },
                                        iconSize = 20.dp,
                                        modifier = Modifier.testTag("collection_add_custom_button")
                                    )
                                    SettingsIconButton(
                                        onClick = onNavigateToSettings,
                                        modifier = Modifier.testTag("settings_button")
                                    )
                                }
                            }

                            val hasSealedFilters = state.availableLanguages.size > 1
                            val effectiveExpanded = filtersExpanded && (!isSealedTab || hasSealedFilters)
                            val visibleLangFilters = remember(state.availableLanguages) {
                                buildList {
                                    add(CollectionLanguageFilter.ALL)
                                    if (CardLanguage.ENGLISH in state.availableLanguages) add(CollectionLanguageFilter.EN)
                                    if (CardLanguage.JAPANESE in state.availableLanguages) add(CollectionLanguageFilter.JA)
                                    if (CardLanguage.CHINESE in state.availableLanguages) add(CollectionLanguageFilter.ZH)
                                }
                            }
                            AnimatedVisibility(
                                visible = effectiveExpanded,
                                enter = expandVertically(VaultSpringVisibility) + androidx.compose.animation.fadeIn(tween(160)),
                                exit = shrinkVertically(tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + androidx.compose.animation.fadeOut(tween(140))
                            ) {
                                FloatingLiquidPanel(
                                    backdrop = null,
                                    onTouchActiveChanged = { active ->
                                        isFilterPanelTouched = active
                                        onFilterTouchActiveChanged(active)
                                    },
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        if (state.availableLanguages.size > 1) {
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = "Język",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary
                                                )
                                                LazyRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    items(visibleLangFilters) { langFilter ->
                                                        val label = when (langFilter) {
                                                            CollectionLanguageFilter.ALL -> "Wszystkie"
                                                            CollectionLanguageFilter.EN -> "EN"
                                                            CollectionLanguageFilter.JA -> "JP"
                                                            CollectionLanguageFilter.ZH -> "ZH"
                                                        }
                                                        SoftPillChip(
                                                            label = label,
                                                            selected = state.languageFilter == langFilter,
                                                            onClick = { viewModel.setLanguageFilter(langFilter) },
                                                            modifier = Modifier.testTag("collection_language_filter_${langFilter.name.lowercase()}")
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (!isSealedTab) {
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = "Rzadkość",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary
                                                )
                                                LazyRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    items(state.availableFilters, key = { it.label }) { filter ->
                                                        val tagSuffix = when (filter) {
                                                            is CollectionCardsFilter.All -> "all"
                                                            is CollectionCardsFilter.Duplicates -> "duplicates"
                                                            is CollectionCardsFilter.Rarity -> filter.rarityName.lowercase().replace(" ", "_")
                                                        }
                                                        SoftPillChip(
                                                            label = filter.label,
                                                            selected = state.cardsFilter == filter,
                                                            onClick = { viewModel.setCardsFilter(filter) },
                                                            modifier = Modifier.testTag("collection_cards_filter_$tagSuffix")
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

                    if (!isSealedTab) {

                        if (state.cards.isEmpty()) {
                            item(span = { GridItemSpan(columnsCount) }) {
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
                                key = { it.card.cardId },
                                contentType = { "collection_card" }
                            ) { grouped ->
                                val primaryVar = grouped.entries.firstOrNull()?.let {
                                    runCatching { CardVariant.valueOf(it.item.variant) }.getOrDefault(CardVariant.NORMAL)
                                } ?: CardVariant.NORMAL
                                val isPrimaryHolo = primaryVar == CardVariant.HOLO ||
                                    primaryVar == CardVariant.REVERSE_HOLO ||
                                    primaryVar == CardVariant.FIRST_EDITION
                                val resolvedTrend = if (isPrimaryHolo) {
                                    state.priceTrends[com.example.domain.model.ItemPriceTrend.holoCardKey(grouped.card.cardId)]
                                        ?: state.priceTrends[com.example.domain.model.ItemPriceTrend.key("card", grouped.card.cardId)]
                                } else {
                                    state.priceTrends[com.example.domain.model.ItemPriceTrend.key("card", grouped.card.cardId)]
                                }
                                CollectionGridCardItem(
                                    grouped = grouped,
                                    eurPlnRate = state.summary.eurPlnRate,
                                    usdPlnRate = state.usdPlnRate,
                                    priceSource = state.priceSource,
                                    priceType = state.priceType,
                                    priceTrend = resolvedTrend,
                                    showLanguageBadge = showMultiLangUi || grouped.card.cardLanguage() != singleActiveLang,
                                    alternativeLayout = state.alternativeCollectionView,
                                    hideCardNumber = state.hideCardNumberInCollection,
                                    onClick = { viewModel.selectCard(grouped.card.cardId) }
                                )
                            }
                        }
                    } else {
                        if (state.sealedItems.isEmpty()) {
                            item(span = { GridItemSpan(columnsCount) }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp, horizontal = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Brak produktów w kolekcji dla wybranego języka.",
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
                                items = state.sealedItems,
                                key = { it.sealed.sealedId },
                                contentType = { "collection_sealed" }
                            ) { groupedSealed ->
                                CollectionGridSealedItem(
                                    grouped = groupedSealed,
                                    eurPlnRate = state.summary.eurPlnRate,
                                    usdPlnRate = state.usdPlnRate,
                                    priceSource = state.priceSource,
                                    priceType = state.priceType,
                                    priceTrend = state.priceTrends[com.example.domain.model.ItemPriceTrend.key("sealed", groupedSealed.sealed.sealedId)],
                                    showLanguageBadge = showMultiLangUi || groupedSealed.sealed.cardLanguage() != singleActiveLang,
                                    alternativeLayout = state.alternativeCollectionView,
                                    onClick = { viewModel.selectSealed(groupedSealed.sealed.sealedId) }
                                )
                            }
                        }
                    }
                }
                }
                if (!isSealedTab && state.cards.isNotEmpty()) {
                    PinchGridHintOverlay(
                        currentColumns = cardsGridColumns,
                        isScreenVisible = isScreenVisible,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
            }
        }

        // When empty, show the clean borderless header at top (no mist scrim).
        if (!state.hasAnyCards) {
            FloatingLiquidHeader(
                backdrop = null,
                horizontalPadding = 16.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .onSizeChanged { headerHeightPx = it.height }
            ) {
                Text(
                    text = "PokéVault",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    com.example.ui.components.HeaderActionIconButton(
                        icon = androidx.compose.material.icons.Icons.Filled.Add,
                        contentDescription = "Dodaj własną kartę",
                        onClick = { showAddCustomCardSheet = true },
                        iconSize = 20.dp,
                        modifier = Modifier.testTag("collection_add_custom_button")
                    )
                    SettingsIconButton(
                        onClick = onNavigateToSettings,
                        modifier = Modifier.testTag("settings_button")
                    )
                }
            }
        }
    }

    val showMultiLangUi = state.availableLanguages.size > 1
    val singleActiveLang = state.availableLanguages.singleOrNull()

    val selectedGroup = state.allCards.firstOrNull { it.card.cardId == state.selectedCardId }
    if (selectedGroup != null) {
        SetCardDetailSheet(
            card = selectedGroup.card,
            ownedGroup = selectedGroup,
            eurPlnRate = state.summary.eurPlnRate,
            priceType = state.priceType,
            showLanguageRow = showMultiLangUi || selectedGroup.card.cardLanguage() != singleActiveLang,
            onDismiss = { viewModel.selectCard(null) },
            onConfirmAdd = { selectedCard, variant, condition, qty, purchasePrice ->
                viewModel.confirmAddCard(selectedCard, variant, condition, qty, purchasePrice)
            },
            onConfirmEdit = { entryId, variant, condition, qty, purchasePrice ->
                viewModel.updateEntry(entryId, variant, condition, qty, purchasePrice)
            },
            onRefreshPrice = viewModel::refreshCardPrice,
            onSetManualPrice = viewModel::setManualCardPrice,
            onEditCustom = if (selectedGroup.card.cardId.startsWith("custom_")) {
                {
                    editingCustomCard = selectedGroup.card
                }
            } else {
                null
            },
            onDeleteEntry = { entryId -> viewModel.deleteEntry(entryId) }
        )
    }

    val selectedSealedGroup = state.allSealedItems.firstOrNull { it.sealed.sealedId == state.selectedSealedId }
    if (selectedSealedGroup != null) {
        SetSealedDetailSheet(
            sealed = selectedSealedGroup.sealed,
            ownedGroup = selectedSealedGroup,
            eurPlnRate = state.summary.eurPlnRate,
            priceType = state.priceType,
            showLanguageRow = showMultiLangUi || selectedSealedGroup.sealed.cardLanguage() != singleActiveLang,
            onDismiss = { viewModel.selectSealed(null) },
            onConfirmAdd = { condition, qty, purchasePrice ->
                viewModel.confirmAddSealed(selectedSealedGroup.sealed, condition, qty, purchasePrice)
            },
            onConfirmEdit = { entryId, condition, qty, purchasePrice ->
                viewModel.updateSealedEntry(entryId, condition, qty, purchasePrice)
            },
            onRefreshPrice = viewModel::refreshSealedPrice,
            onSetManualPrice = viewModel::setManualSealedPrice,
            onEditCustom = if (selectedSealedGroup.sealed.sealedId.startsWith("custom_sealed_")) {
                {
                    editingCustomSealed = selectedSealedGroup.sealed
                }
            } else {
                null
            },
            onDeleteEntry = { entryId -> viewModel.deleteSealedEntry(entryId) }
        )
    }

    if (isCustomItemEditorOpen) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = {
                editorBackProgress = 0f
                showAddCustomCardSheet = false
                editingCustomCard = null
                editingCustomSealed = null
            },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            )
        ) {
            val editorWindow = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            androidx.compose.runtime.LaunchedEffect(editorWindow) {
                editorWindow?.setDimAmount(0f)
            }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = (1f - editorBackProgress) * 0.35f
                }
                .background(androidx.compose.ui.graphics.Color.Black)
        )
        val activeEditCard = editingCustomCard
        val activeEditSealed = editingCustomSealed
        AddCustomCardSheet(
            customSets = state.customSets,
            initialMode = if (state.selectedTab == CollectionContentTab.SEALED) {
                CustomItemMode.PRODUCT
            } else {
                CustomItemMode.CARD
            },
            editingCard = activeEditCard,
            editingSealed = activeEditSealed,
            onDismiss = {
                editorBackProgress = 0f
                showAddCustomCardSheet = false
                editingCustomCard = null
                editingCustomSealed = null
                if (activeEditCard != null) {
                    viewModel.selectCard(activeEditCard.cardId)
                } else if (activeEditSealed != null) {
                    viewModel.selectSealed(activeEditSealed.sealedId)
                }
            },
            onNavigateToSettings = onNavigateToSettings,
            onBackProgressChanged = { editorBackProgress = it },
            onConfirmCard = { name, setName, number, imageUri, cmId, manualPrice, purchasePrice, language, variant, rarity ->
                editorBackProgress = 0f
                showAddCustomCardSheet = false
                editingCustomCard = null
                if (activeEditCard != null) {
                    viewModel.updateCustomCard(
                        context = context,
                        existingCard = activeEditCard,
                        name = name,
                        setName = setName,
                        number = number,
                        imageUri = imageUri,
                        cardmarketId = cmId,
                        manualPricePln = manualPrice,
                        language = language,
                        rarity = rarity
                    )
                    viewModel.selectCard(activeEditCard.cardId)
                } else {
                    viewModel.addCustomCard(
                        context = context,
                        name = name,
                        setName = setName,
                        number = number,
                        imageUri = imageUri,
                        cardmarketId = cmId,
                        manualPricePln = manualPrice,
                        purchasePricePln = purchasePrice,
                        language = language,
                        variant = variant,
                        rarity = rarity
                    )
                }
            },
            onConfirmProduct = { name, setName, imageUri, cmId, manualPrice, purchasePrice, language ->
                editorBackProgress = 0f
                showAddCustomCardSheet = false
                editingCustomSealed = null
                if (activeEditSealed != null) {
                    viewModel.updateCustomProduct(
                        context = context,
                        existingSealed = activeEditSealed,
                        name = name,
                        setName = setName,
                        imageUri = imageUri,
                        cardmarketId = cmId,
                        manualPricePln = manualPrice,
                        language = language
                    )
                    viewModel.selectSealed(activeEditSealed.sealedId)
                } else {
                    viewModel.addCustomProduct(
                        context = context,
                        name = name,
                        setName = setName,
                        imageUri = imageUri,
                        cardmarketId = cmId,
                        manualPricePln = manualPrice,
                        purchasePricePln = purchasePrice,
                        language = language
                    )
                }
            }
        )
        }
    }
    }
}

@Composable
private fun CollectionHeaderControls(
    hasBothCardsAndSealed: Boolean,
    selectedTab: CollectionContentTab,
    cardsCount: Int,
    sealedCount: Int,
    onSelectTab: (CollectionContentTab) -> Unit,
    availableLanguages: List<CardLanguage>,
    selectedLanguage: CollectionLanguageFilter,
    selectedFilter: CollectionCardsFilter,
    selectedSort: CollectionCardsSort,
    selectedSealedSort: CollectionSealedSort,
    defaultCardsSort: CollectionCardsSort = CollectionCardsSort.DEFAULT,
    defaultSealedSort: CollectionSealedSort = CollectionSealedSort.DEFAULT,
    filtersExpanded: Boolean,
    onToggleFilters: () -> Unit,
    onSelectSort: (CollectionCardsSort) -> Unit,
    onSelectSealedSort: (CollectionSealedSort) -> Unit
) {
    val controlShape = CircleShape
    val isSealedTab = selectedTab == CollectionContentTab.SEALED
    val filtersEnabled = !isSealedTab || availableLanguages.size > 1
    val effectiveExpanded = filtersExpanded && filtersEnabled
    val summaryLabel = buildString {
        append("Filtry")
        if (availableLanguages.size > 1 && selectedLanguage != CollectionLanguageFilter.ALL) {
            append(" · ")
            append(selectedLanguage.label)
        }
        if (!isSealedTab && selectedFilter != CollectionCardsFilter.All) {
            append(" · ")
            append(selectedFilter.label)
        }
    }
    val hasActiveFilter = (availableLanguages.size > 1 && selectedLanguage != CollectionLanguageFilter.ALL) ||
        (!isSealedTab && selectedFilter != CollectionCardsFilter.All)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (hasBothCardsAndSealed) {
            CollectionContentTabSwitcher(
                selectedTab = selectedTab,
                cardsCount = cardsCount,
                sealedCount = sealedCount,
                onSelectTab = onSelectTab
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = controlShape,
                color = androidx.compose.ui.graphics.Color.White.copy(alpha = if (filtersEnabled && (hasActiveFilter || effectiveExpanded)) 0.16f else 0.08f),
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .graphicsLayer { alpha = if (filtersEnabled) 1f else 0.38f }
                    .clip(controlShape)
                    .then(
                        if (filtersEnabled) Modifier.clickable(onClick = onToggleFilters) else Modifier
                    )
                    .testTag("collection_filters_dropdown_toggle")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 13.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (filtersEnabled) summaryLabel else "Filtry",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.5.sp,
                            fontWeight = if (filtersEnabled && hasActiveFilter) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = if (filtersEnabled) TextPrimary else TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (effectiveExpanded) VaultIcons.ExpandLess else VaultIcons.ExpandMore,
                        contentDescription = if (effectiveExpanded) "Zwiń filtry" else "Rozwiń filtry",
                        tint = if (filtersEnabled && (hasActiveFilter || effectiveExpanded)) TextPrimary else TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            var sortMenuExpanded by remember { mutableStateOf(false) }
            val isCustomSort = if (isSealedTab) selectedSealedSort != defaultSealedSort else selectedSort != defaultCardsSort
            val sortButtonLabel = when {
                !isCustomSort -> "Sortuj"
                isSealedTab -> selectedSealedSort.shortLabel
                else -> selectedSort.shortLabel
            }
            Box {
                Surface(
                    shape = controlShape,
                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = if (isCustomSort) 0.16f else 0.08f),
                    modifier = Modifier
                        .height(36.dp)
                        .clip(controlShape)
                        .clickable { sortMenuExpanded = true }
                        .testTag(if (isSealedTab) "collection_sealed_sort_button" else "collection_cards_sort_button")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = sortButtonLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.5.sp,
                                fontWeight = if (isCustomSort) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = TextPrimary,
                            maxLines = 1
                        )
                    }
                }

                LiquidDropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false }
                ) {
                    if (isSealedTab) {
                        CollectionSealedSort.entries.forEachIndexed { idx, sortOption ->
                            val isSelected = selectedSealedSort == sortOption
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = sortOption.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                        ),
                                        color = if (isSelected) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.86f)
                                    )
                                },
                                onClick = {
                                    onSelectSealedSort(sortOption)
                                    sortMenuExpanded = false
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = TextPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else null,
                                modifier = Modifier.testTag("collection_sealed_sort_option_${sortOption.name.lowercase()}")
                            )
                            if (idx < CollectionSealedSort.entries.lastIndex) VaultMenuDivider()
                        }
                    } else {
                        CollectionCardsSort.entries.forEachIndexed { idx, sortOption ->
                            val isSelected = selectedSort == sortOption
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = sortOption.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                        ),
                                        color = if (isSelected) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.86f)
                                    )
                                },
                                onClick = {
                                    onSelectSort(sortOption)
                                    sortMenuExpanded = false
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = TextPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else null,
                                modifier = Modifier.testTag("collection_cards_sort_option_${sortOption.name.lowercase()}")
                            )
                            if (idx < CollectionCardsSort.entries.lastIndex) VaultMenuDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionContentTabSwitcher(
    selectedTab: CollectionContentTab,
    cardsCount: Int,
    sealedCount: Int,
    onSelectTab: (CollectionContentTab) -> Unit
) {
    val tabs = listOf(
        CollectionContentTab.CARDS to "Karty (${Formatters.formatInt(cardsCount)})",
        CollectionContentTab.SEALED to "Produkty (${Formatters.formatInt(sealedCount)})"
    )
    LiquidSegmentedControl(
        options = tabs.map { it.second },
        selectedIndex = tabs.indexOfFirst { it.first == selectedTab }.coerceAtLeast(0),
        onSelect = { idx -> onSelectTab(tabs[idx].first) },
        optionTestTags = tabs.map { "collection_tab_${it.first.name.lowercase()}" },
        height = 38.dp
    )
}

@Composable
private fun CollectionGridCardItem(
    grouped: GroupedCollectionCard,
    eurPlnRate: Double,
    usdPlnRate: Double = 4.10,
    priceSource: com.example.domain.model.MarketPriceSource = com.example.domain.model.MarketPriceSource.CARDMARKET,
    priceType: CardmarketPriceType,
    priceTrend: com.example.domain.model.ItemPriceTrend?,
    showLanguageBadge: Boolean,
    alternativeLayout: Boolean = false,
    hideCardNumber: Boolean = true,
    onClick: () -> Unit
) {
    val hasReverse = grouped.entries.any { it.item.variant == CardVariant.REVERSE_HOLO.name }
    val primaryVariant = grouped.entries.firstOrNull()?.let {
        runCatching { CardVariant.valueOf(it.item.variant) }.getOrDefault(CardVariant.NORMAL)
    } ?: CardVariant.NORMAL
    val pricePln = grouped.card.effectiveUnitPricePln(
        variant = primaryVariant,
        eurPlnRate = eurPlnRate,
        priceType = priceType,
        usdPlnRate = usdPlnRate,
        priceSource = priceSource
    )

    if (!alternativeLayout) {
        // Default Sets-style boxed card tile (no rarity line, symmetric 2-line title, price left / trend right)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF141414),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { onClick() }
                .testTag("collection_card_${grouped.card.cardId}")
        ) {
            Column(
                modifier = Modifier.padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    CardArtwork(
                        card = grouped.card,
                        highRes = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (hasReverse || grouped.totalQuantity > 1) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (hasReverse) {
                                ArtworkPillBadge(
                                    text = "REV",
                                    backgroundColor = ObsidianBg.copy(alpha = 0.68f),
                                    contentColor = Color.White
                                )
                            }
                            if (grouped.totalQuantity > 1) {
                                ArtworkPillBadge(
                                    text = "×${Formatters.formatInt(grouped.totalQuantity)}",
                                    backgroundColor = ObsidianBg.copy(alpha = 0.68f),
                                    contentColor = Color.White
                                )
                            }
                        }
                    }
                }

                Text(
                    text = grouped.card.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    minLines = 1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (!hideCardNumber) {
                    Text(
                        text = grouped.card.displayNumber,
                        style = TabularNumberStyle.copy(fontSize = 10.sp),
                        color = CyanAccent,
                        minLines = 1,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (pricePln != null && pricePln > 0.0) Formatters.formatPln(pricePln) else "—",
                        style = TabularNumberStyle.copy(
                            fontSize = 10.sp,
                            fontWeight = if (pricePln != null && pricePln > 0.0) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (pricePln != null && pricePln > 0.0) ProfitEmerald else TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    val cardTrendDisplay = priceTrend?.let { com.example.ui.components.formatTrendSuffix(it) }
                    if (cardTrendDisplay != null) {
                        val (trendText, trendColor) = cardTrendDisplay
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = trendText,
                            style = TabularNumberStyle.copy(fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold),
                            color = trendColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .testTag("collection_card_${grouped.card.cardId}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            CardArtwork(
                card = grouped.card,
                highRes = false,
                modifier = Modifier.fillMaxWidth()
            )

            if (hasReverse || grouped.totalQuantity > 1) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasReverse) {
                        ArtworkPillBadge(
                            text = "REV",
                            backgroundColor = ObsidianBg.copy(alpha = 0.68f),
                            contentColor = androidx.compose.ui.graphics.Color.White
                        )
                    }
                    if (grouped.totalQuantity > 1) {
                        ArtworkPillBadge(
                            text = "×${Formatters.formatInt(grouped.totalQuantity)}",
                            backgroundColor = ObsidianBg.copy(alpha = 0.68f),
                            contentColor = androidx.compose.ui.graphics.Color.White
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = grouped.card.name,
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                minLines = 1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            )
            val cardTrendDisplay = priceTrend?.let { com.example.ui.components.formatTrendSuffix(it) }
            if (pricePln != null && pricePln > 0.0 && cardTrendDisplay != null) {
                val (trendText, trendColor) = cardTrendDisplay
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Formatters.formatPln(pricePln),
                        style = TabularNumberStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        color = ProfitEmerald,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = trendText,
                        style = TabularNumberStyle.copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
                        color = trendColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            } else {
                Text(
                    text = if (pricePln != null && pricePln > 0.0) Formatters.formatPln(pricePln) else "—",
                    style = TabularNumberStyle.copy(
                        fontSize = 11.sp,
                        fontWeight = if (pricePln != null && pricePln > 0.0) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = if (pricePln != null && pricePln > 0.0) ProfitEmerald else TextMuted,
                    minLines = 1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun CollectionGridSealedItem(
    grouped: GroupedCollectionSealed,
    eurPlnRate: Double,
    usdPlnRate: Double = 4.10,
    priceSource: com.example.domain.model.MarketPriceSource = com.example.domain.model.MarketPriceSource.CARDMARKET,
    priceType: CardmarketPriceType,
    priceTrend: com.example.domain.model.ItemPriceTrend?,
    showLanguageBadge: Boolean,
    alternativeLayout: Boolean = false,
    onClick: () -> Unit
) {
    val sealed = grouped.sealed
    val pricePln = sealed.effectiveUnitPricePln(
        eurPlnRate = eurPlnRate,
        priceType = priceType,
        usdPlnRate = usdPlnRate,
        priceSource = priceSource
    )

    if (!alternativeLayout) {
        // Default Sets-style boxed sealed tile (symmetric 2-line title, price left / trend or setCode right)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF141414),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable { onClick() }
                .testTag("collection_sealed_${sealed.sealedId}")
        ) {
            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    SealedArtwork(
                        sealed = sealed,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (grouped.totalQuantity > 1) {
                        ArtworkPillBadge(
                            text = "×${Formatters.formatInt(grouped.totalQuantity)}",
                            backgroundColor = ObsidianBg.copy(alpha = 0.68f),
                            contentColor = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                        )
                    }
                }

                Text(
                    text = sealed.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    minLines = 1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (pricePln != null && pricePln > 0.0) Formatters.formatPln(pricePln) else sealed.setCode,
                        style = TabularNumberStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        color = if (pricePln != null && pricePln > 0.0) ProfitEmerald else CyanAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    val sealedTrendDisplay = priceTrend?.let { com.example.ui.components.formatTrendSuffix(it) }
                    if (sealedTrendDisplay != null) {
                        val (trendText, trendColor) = sealedTrendDisplay
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = trendText,
                            style = TabularNumberStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                            color = trendColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    } else {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (pricePln != null && pricePln > 0.0) sealed.setCode else "PRODUKT",
                            style = TabularNumberStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Normal),
                            color = TextMuted,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .testTag("collection_sealed_${sealed.sealedId}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            SealedArtwork(
                sealed = sealed,
                modifier = Modifier.fillMaxWidth()
            )

            if (grouped.totalQuantity > 1) {
                ArtworkPillBadge(
                    text = "×${Formatters.formatInt(grouped.totalQuantity)}",
                    backgroundColor = ObsidianBg.copy(alpha = 0.68f),
                    contentColor = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = sealed.name,
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                minLines = 1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            )
            val sealedTrendDisplay = priceTrend?.let { com.example.ui.components.formatTrendSuffix(it) }
            if (pricePln != null && pricePln > 0.0 && sealedTrendDisplay != null) {
                val (trendText, trendColor) = sealedTrendDisplay
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Formatters.formatPln(pricePln),
                        style = TabularNumberStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        color = ProfitEmerald,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = trendText,
                        style = TabularNumberStyle.copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
                        color = trendColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            } else {
                Text(
                    text = if (pricePln != null && pricePln > 0.0) Formatters.formatPln(pricePln) else "—",
                    style = TabularNumberStyle.copy(
                        fontSize = 11.sp,
                        fontWeight = if (pricePln != null && pricePln > 0.0) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = if (pricePln != null && pricePln > 0.0) ProfitEmerald else TextMuted,
                    minLines = 1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun PinchGridHintOverlay(
    currentColumns: Int,
    isScreenVisible: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val sp = remember(context) {
        context.getSharedPreferences(com.example.data.local.VaultHintKeys.PREFS_NAME, android.content.Context.MODE_PRIVATE)
    }
    var hintShownPref by remember {
        mutableStateOf(sp.getBoolean(com.example.data.local.VaultHintKeys.PINCH_GRID_HINT_SHOWN, false))
    }
    androidx.compose.runtime.DisposableEffect(sp) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == com.example.data.local.VaultHintKeys.PINCH_GRID_HINT_SHOWN || key == null) {
                hintShownPref = prefs.getBoolean(com.example.data.local.VaultHintKeys.PINCH_GRID_HINT_SHOWN, false)
            }
        }
        sp.registerOnSharedPreferenceChangeListener(listener)
        onDispose { sp.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    var isRunning by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    var activeRunCols by remember { mutableIntStateOf(currentColumns) }

    // Dismiss immediately if the user actually pinches to change grid columns
    LaunchedEffect(currentColumns, visible) {
        if (visible && currentColumns != activeRunCols) {
            visible = false
            isRunning = false
        }
    }

    // Only trigger when CollectionScreen is actually visible on screen (never while hidden behind Dev Settings)
    LaunchedEffect(hintShownPref, isScreenVisible) {
        if (!isScreenVisible) {
            visible = false
            isRunning = false
        } else if (!hintShownPref && !isRunning) {
            activeRunCols = currentColumns
            isRunning = true
        }
    }

    LaunchedEffect(isRunning, isScreenVisible) {
        if (isRunning && isScreenVisible) {
            kotlinx.coroutines.delay(550L)
            visible = true
            sp.edit().putBoolean(com.example.data.local.VaultHintKeys.PINCH_GRID_HINT_SHOWN, true).apply()
            kotlinx.coroutines.delay(3800L)
            visible = false
            isRunning = false
        }
    }

    val morphAnim = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(visible) {
        if (visible) {
            morphAnim.snapTo(0f)
            while (true) {
                // Pinch inward: 2x -> 3x
                morphAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = androidx.compose.animation.core.tween(
                        durationMillis = 900,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing
                    )
                )
                kotlinx.coroutines.delay(450L)
                // Spread outward: 3x -> 2x
                morphAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = androidx.compose.animation.core.tween(
                        durationMillis = 900,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing
                    )
                )
                kotlinx.coroutines.delay(450L)
            }
        }
    }

    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(260)) +
            androidx.compose.animation.scaleIn(
                initialScale = 0.88f,
                animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 360f)
            ),
        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(280)) +
            androidx.compose.animation.scaleOut(
                targetScale = 0.92f,
                animationSpec = androidx.compose.animation.core.tween(280)
            ),
        modifier = modifier
    ) {
        val progress = morphAnim.value
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF141416).copy(alpha = 0.90f),
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                androidx.compose.foundation.Canvas(
                    modifier = Modifier.size(width = 132.dp, height = 84.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val gap = 6.dp.toPx()
                    val cardR = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx(), 5.dp.toPx())

                    // Mini grid smoothly crossfading between 2x2 and 3x2 card layout
                    val twoColsW = (w - gap) / 2f
                    val threeColsW = (w - gap * 2f) / 3f
                    val rowH = (h - gap) / 2f

                    val alpha2 = (1f - progress).coerceIn(0f, 1f)
                    if (alpha2 > 0.02f) {
                        val color2 = Color.White.copy(alpha = 0.14f * alpha2)
                        for (r in 0..1) {
                            for (c in 0..1) {
                                drawRoundRect(
                                    color = color2,
                                    topLeft = androidx.compose.ui.geometry.Offset(c * (twoColsW + gap), r * (rowH + gap)),
                                    size = androidx.compose.ui.geometry.Size(twoColsW, rowH),
                                    cornerRadius = cardR
                                )
                            }
                        }
                    }

                    val alpha3 = progress.coerceIn(0f, 1f)
                    if (alpha3 > 0.02f) {
                        val color3 = CyanAccent.copy(alpha = 0.24f * alpha3)
                        for (r in 0..1) {
                            for (c in 0..2) {
                                drawRoundRect(
                                    color = color3,
                                    topLeft = androidx.compose.ui.geometry.Offset(c * (threeColsW + gap), r * (rowH + gap)),
                                    size = androidx.compose.ui.geometry.Size(threeColsW, rowH),
                                    cornerRadius = cardR
                                )
                            }
                        }
                    }

                    // Two translucent touch points pinching diagonally inward (0 -> 1) and outward (1 -> 0)
                    val cx = w / 2f
                    val cy = h / 2f
                    val maxDx = w * 0.34f
                    val minDx = w * 0.12f
                    val maxDy = h * 0.32f
                    val minDy = h * 0.11f
                    val curDx = maxDx + (minDx - maxDx) * progress
                    val curDy = maxDy + (minDy - maxDy) * progress

                    val finger1 = androidx.compose.ui.geometry.Offset(cx - curDx, cy - curDy)
                    val finger2 = androidx.compose.ui.geometry.Offset(cx + curDx, cy + curDy)

                    // Subtle connecting line between fingers
                    drawLine(
                        color = Color.White.copy(alpha = 0.28f),
                        start = finger1,
                        end = finger2,
                        strokeWidth = 1.5.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )

                    listOf(finger1, finger2).forEach { pt ->
                        drawCircle(
                            color = Color.White.copy(alpha = 0.22f),
                            radius = 12.dp.toPx(),
                            center = pt
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.92f),
                            radius = 5.5.dp.toPx(),
                            center = pt
                        )
                    }
                }

                Text(
                    text = "Zmień rozmiar siatki",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun EmptyCollectionState(
    hasDatabaseData: Boolean,
    spotlightCard: CardCatalogEntity?,
    onOpenSearch: () -> Unit,
    onOpenSpotlightCard: (CardCatalogEntity) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRemoteEras: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        FloatingLiquidHeader(
            backdrop = null,
            horizontalPadding = 16.dp,
            showStatusBarScrim = false
        ) {
            Text(
                text = "PokéVault",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            SettingsIconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("settings_button")
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 104.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (!hasDatabaseData) {
                com.example.ui.components.LiquidGlassTile(
                    cornerRadius = 26.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = VaultIcons.Collections,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Text(
                            text = "Brak zainstalowanych modułów",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = TextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Pobierz katalogi setów z repozytorium, aby przeglądać karty Pokémon, śledzić ceny i budować swoją kolekcję.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                Spacer(modifier = Modifier.height(22.dp))
                com.example.ui.components.LiquidGlassWhiteButton(
                    onClick = onOpenRemoteEras,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("empty_open_remote_modules_button")
                ) {
                    Text(
                        text = "Pobierz moduły kart",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = ObsidianBg
                    )
                }
                return@Column
            }

            com.example.ui.components.LiquidGlassTile(
                cornerRadius = 26.dp,
                onClick = spotlightCard?.let { card -> { onOpenSpotlightCard(card) } },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(204.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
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
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Odkrywaj dostępne katalogi i dodawaj swoje pierwsze karty lub produkty w zakładce Sety.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(22.dp))

            com.example.ui.components.LiquidGlassWhiteButton(
                onClick = onOpenSearch,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("empty_open_search_button")
            ) {
                Text(
                    text = "Przeglądaj sety",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = ObsidianBg
                )
            }
        }
    }
}

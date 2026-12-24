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
import com.example.ui.components.VaultTopHeader
import com.example.ui.components.amoledTileGradient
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
    onScrollCollapsedChanged: (Boolean) -> Unit = {},
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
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

    val collectionBackdrop = rememberLayerBackdrop()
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
                .fillMaxSize()
                .layerBackdrop(collectionBackdrop),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
            if (!state.isLoaded) {
                Box(modifier = Modifier.fillMaxSize().background(ObsidianBg))
            } else if (!state.hasAnyCards) {
                EmptyCollectionState(
                    hasDatabaseData = state.hasDatabaseData,
                    spotlightCard = state.emptySpotlightCard,
                    onOpenSearch = onNavigateToSearch,
                    onOpenSettings = onNavigateToSettings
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
                var cardsGridColumns by rememberSaveable { mutableIntStateOf(3) }
                val columnsCount = if (isSealedTab) 2 else cardsGridColumns
                LaunchedEffect(isSealedTab) {
                    if (isSealedTab && filtersExpanded) {
                        filtersExpanded = false
                    }
                }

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
                                Modifier.detectPinchGridColumns(cardsGridColumns) { cardsGridColumns = it }
                            } else Modifier
                        )
                ) {
                    // Header sits at the top of the grid so when scrolling down it stays back
                    // at the top and lets cards occupy the full screen height unobstructed!
                    item(
                        key = "collection_header_tile",
                        span = { GridItemSpan(columnsCount) }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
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
                                SettingsIconButton(
                                    onClick = onNavigateToSettings,
                                    modifier = Modifier.testTag("settings_button")
                                )
                            }

                            val effectiveExpanded = filtersExpanded && !isSealedTab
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
                                exit = shrinkVertically(VaultSpringVisibility) + androidx.compose.animation.fadeOut(tween(120))
                            ) {
                                FloatingLiquidPanel(
                                    backdrop = null,
                                    onTouchActiveChanged = onFilterTouchActiveChanged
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

                    val trimmedSearch = externalSearchQuery.trim()
                    if (trimmedSearch.isNotEmpty()) {
                        item(
                            key = "collection_search_label",
                            span = { GridItemSpan(columnsCount) }
                        ) {
                            Text(
                                text = "Wyniki wyszukiwania dla: „$trimmedSearch”",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                            )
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
                                key = { it.card.cardId }
                            ) { grouped ->
                                CollectionGridCardItem(
                                    grouped = grouped,
                                    eurPlnRate = state.summary.eurPlnRate,
                                    priceType = state.priceType,
                                    showLanguageBadge = showMultiLangUi || grouped.card.cardLanguage() != singleActiveLang,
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
                                key = { it.sealed.sealedId }
                            ) { groupedSealed ->
                                CollectionGridSealedItem(
                                    grouped = groupedSealed,
                                    eurPlnRate = state.summary.eurPlnRate,
                                    priceType = state.priceType,
                                    showLanguageBadge = showMultiLangUi || groupedSealed.sealed.cardLanguage() != singleActiveLang,
                                    onClick = { viewModel.selectSealed(groupedSealed.sealed.sealedId) }
                                )
                            }
                        }
                    }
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
                SettingsIconButton(
                    onClick = onNavigateToSettings,
                    modifier = Modifier.testTag("settings_button")
                )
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
                    viewModel.selectCard(null)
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
                    viewModel.selectSealed(null)
                }
            } else {
                null
            },
            onDeleteEntry = { entryId -> viewModel.deleteSealedEntry(entryId) }
        )
    }

    if (isCustomItemEditorOpen) {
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
    val filtersEnabled = !isSealedTab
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
                                        color = if (isSelected) androidx.compose.ui.graphics.Color.White else TextSecondary
                                    )
                                },
                                onClick = {
                                    onSelectSealedSort(sortOption)
                                    sortMenuExpanded = false
                                },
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
                                        color = if (isSelected) androidx.compose.ui.graphics.Color.White else TextSecondary
                                    )
                                },
                                onClick = {
                                    onSelectSort(sortOption)
                                    sortMenuExpanded = false
                                },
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
    val totalAllItems = summary.totalCopies + summary.sealedCopies
    val hasCost = summary.hasCostBasis
    val isProfit = summary.isProfit
    val isLoss = summary.isLoss
    val pnl = summary.profitLossPln
    val pnlPct = summary.profitLossPercent
    val targetGlowColor = when {
        isProfit -> ProfitEmerald
        isLoss -> LossCoral
        else -> androidx.compose.ui.graphics.Color.White
    }
    val hasProfitLossAccent = isProfit || isLoss
    val animatedGlow by animateColorAsState(
        targetValue = targetGlowColor,
        animationSpec = tween(durationMillis = 320),
        label = "portfolio_tile_glow"
    )
    val borderColor = when {
        isProfit -> ProfitEmerald.copy(alpha = 0.42f)
        isLoss -> LossCoral.copy(alpha = 0.42f)
        else -> androidx.compose.ui.graphics.Color.White.copy(alpha = 0.24f)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AmoledBlack,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null
            ) { isExpanded = !isExpanded }
            .testTag("portfolio_summary_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .amoledTileGradient(
                    glowColor = animatedGlow,
                    hasAccent = hasProfitLossAccent || totalAllItems > 0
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
                            text = Formatters.formatPln(summary.totalValuePln),
                            style = MaterialTheme.typography.displaySmall,
                            color = when {
                                isProfit -> ProfitEmerald
                                isLoss -> LossCoral
                                else -> TextPrimary
                            },
                            modifier = Modifier.testTag("portfolio_total_value")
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
                        if (hasCost || isProfit) {
                            val sign = if (pnl > 0.005) "+" else ""
                            val pctText = pnlPct?.let {
                                val pSign = if (it > 0.0) "+" else ""
                                " ($pSign${String.format(java.util.Locale.US, "%.1f", it)}%)"
                            }.orEmpty()
                            val pnlColor = when {
                                isProfit -> ProfitEmerald
                                isLoss -> LossCoral
                                else -> TextPrimary
                            }
                            val costPart = if (hasCost) " · Koszt: ${Formatters.formatPln(summary.totalCostPln)}" else ""
                            val pnlLabel = if (isLoss) "Strata" else "Zysk"
                            Text(
                                text = "$pnlLabel: $sign${Formatters.formatPln(pnl)}$pctText$costPart",
                                style = TabularNumberStyle.copy(
                                    fontSize = MaterialTheme.typography.labelMedium.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = pnlColor,
                                modifier = Modifier.testTag("portfolio_profit_loss")
                            )
                        }
                        val subtitleSummary = buildString {
                            append("$totalAllItems szt. (${summary.uniqueCards} unikalnych")
                            if (summary.sealedCopies > 0) {
                                append(" · ${summary.sealedCopies} prod.")
                            }
                            append(") · ≈ ${Formatters.formatEur(summary.totalValueEur)}")
                        }
                        Text(
                            text = subtitleSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.testTag("portfolio_total_cards")
                        )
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
                                        color = VaultSurfaceElevated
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
                                        color = VaultSurfaceHighest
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
private fun CollectionContentTabSwitcher(
    selectedTab: CollectionContentTab,
    cardsCount: Int,
    sealedCount: Int,
    onSelectTab: (CollectionContentTab) -> Unit
) {
    val tabs = listOf(
        CollectionContentTab.CARDS to "Karty ($cardsCount)",
        CollectionContentTab.SEALED to "Produkty ($sealedCount)"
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
    priceType: CardmarketPriceType,
    showLanguageBadge: Boolean,
    onClick: () -> Unit
) {
    val hasReverse = grouped.entries.any { it.item.variant == CardVariant.REVERSE_HOLO.name }
    val primaryVariant = grouped.entries.firstOrNull()?.let {
        runCatching { CardVariant.valueOf(it.item.variant) }.getOrDefault(CardVariant.NORMAL)
    } ?: CardVariant.NORMAL
    val pricePln = grouped.card.effectiveUnitPricePln(
        variant = primaryVariant,
        eurPlnRate = eurPlnRate,
        priceType = priceType
    )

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

            val langBadge = grouped.card.languageBadgeLabel()
            if (showLanguageBadge && langBadge != null) {
                ArtworkPillBadge(
                    text = langBadge,
                    backgroundColor = ObsidianBg.copy(alpha = 0.68f),
                    contentColor = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                )
            }

            if (grouped.totalQuantity > 1) {
                ArtworkPillBadge(
                    text = "×${grouped.totalQuantity}",
                    backgroundColor = ProfitEmerald.copy(alpha = 0.92f),
                    contentColor = ObsidianBg,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                )
            }

            if (hasReverse) {
                ArtworkPillBadge(
                    text = "REV",
                    backgroundColor = ObsidianBg.copy(alpha = 0.68f),
                    contentColor = ReverseHoloViolet,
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

@Composable
private fun CollectionGridSealedItem(
    grouped: GroupedCollectionSealed,
    eurPlnRate: Double,
    priceType: CardmarketPriceType,
    showLanguageBadge: Boolean,
    onClick: () -> Unit
) {
    val sealed = grouped.sealed
    val pricePln = sealed.effectiveUnitPricePln(eurPlnRate = eurPlnRate, priceType = priceType)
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

            val langBadge = sealed.languageBadgeLabel()
            if (showLanguageBadge && langBadge != null) {
                ArtworkPillBadge(
                    text = langBadge,
                    backgroundColor = ObsidianBg.copy(alpha = 0.68f),
                    contentColor = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                )
            }

            if (grouped.totalQuantity > 1) {
                ArtworkPillBadge(
                    text = "×${grouped.totalQuantity}",
                    backgroundColor = ProfitEmerald.copy(alpha = 0.92f),
                    contentColor = ObsidianBg,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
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

@Composable
private fun EmptyCollectionState(
    hasDatabaseData: Boolean,
    spotlightCard: CardCatalogEntity?,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
            .padding(bottom = 104.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (!hasDatabaseData) {
            Text(
                text = "Pobierz moduły kart",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onOpenSettings,
                colors = ButtonDefaults.buttonColors(
                    containerColor = TextPrimary,
                    contentColor = ObsidianBg
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("empty_open_settings_button")
            ) {
                Text(
                    text = "Przejdź do ustawień",
                    style = MaterialTheme.typography.labelLarge
                )
            }
            return
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = VaultSurface,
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
        }
    }
}

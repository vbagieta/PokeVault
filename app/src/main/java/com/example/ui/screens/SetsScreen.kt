package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import kotlin.coroutines.cancellation.CancellationException
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.CardCatalogEntity
import com.example.data.local.SealedProductEntity
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardVariant
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.cardLanguage
import com.example.domain.model.displaySetCode
import com.example.domain.model.effectiveUnitPricePln
import com.example.domain.model.effectiveUnitPricePlnWithFallback
import com.example.domain.model.languageBadgeLabel
import com.example.domain.model.logoImageUrl
import com.example.domain.model.normalizedRarityBucket
import com.example.domain.model.thumbnailImageUrl
import com.example.ui.components.AddOrEditCardSheet
import com.example.ui.components.AddOrEditSealedSheet
import com.example.ui.components.AmoledBlack
import com.example.ui.components.AmoledNeutralFallback
import com.example.ui.components.CardArtwork
import com.example.ui.components.CardLanguageTabRow
import com.example.ui.components.ReportLazyGridScrollCollapse
import com.example.ui.components.SealedArtwork
import com.example.ui.components.SetCardDetailSheet
import com.example.ui.components.SetIconBadge
import com.example.ui.components.SetSealedDetailSheet
import com.example.ui.components.VaultTopHeader
import com.example.ui.components.amoledTileGradient
import com.example.ui.theme.CyanAccent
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
import com.example.ui.util.SetImageColorExtractor

@Composable
fun SetsScreen(
    viewModel: SetsViewModel,
    resetTrigger: Int = 0,
    closeSetTrigger: Int = 0,
    externalSearchQuery: String = "",
    onScrollCollapsedChanged: (Boolean) -> Unit = {},
    onSetDetailOpenChanged: (Boolean) -> Unit = {},
    onNavigateToScanner: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedSet = state.selectedSet
    val setsListState = rememberLazyGridState()

    LaunchedEffect(selectedSet != null) {
        onSetDetailOpenChanged(selectedSet != null)
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { onSetDetailOpenChanged(false) }
    }
    LaunchedEffect(externalSearchQuery) {
        viewModel.updateSetsQuery(externalSearchQuery)
    }
    LaunchedEffect(closeSetTrigger) {
        if (closeSetTrigger > 0) {
            viewModel.closeSet()
        }
    }
    LaunchedEffect(resetTrigger) {
        if (resetTrigger > 0) {
            viewModel.closeSet()
            viewModel.updateSetsQuery("")
            viewModel.setLanguageFilter(CollectionLanguageFilter.ALL)
            viewModel.selectSetListFilter(SetListFilter.ALL)
            viewModel.setSetListSort(SetListSort.NEWEST)
            viewModel.setCardSearchSort(CardSearchSort.DEFAULT)
            setsListState.scrollToItem(0)
        }
    }

    val predictiveBackProgress = remember(selectedSet?.set?.setId) { Animatable(0f) }
    PredictiveBackHandler(enabled = selectedSet != null) { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                predictiveBackProgress.snapTo(backEvent.progress.coerceIn(0f, 1f))
            }
            predictiveBackProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            )
            viewModel.closeSet()
        } catch (_: CancellationException) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                predictiveBackProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = 180,
                        easing = FastOutSlowInEasing
                    )
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (selectedSet != null) {
                        val p = predictiveBackProgress.value
                        translationX = -((1f - p) * 28.dp.toPx())
                        val scale = 0.96f + (0.04f * p)
                        scaleX = scale
                        scaleY = scale
                    }
                }
                .background(ObsidianBg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            VaultTopHeader(
                title = "Sety",
                subtitle = "${state.startedSetsCount} rozpoczętych · ${state.completedSetsCount} kompletnych",
                onOpenSettings = onNavigateToSettings
            )

            SetsOverviewBody(
                state = state,
                listState = setsListState,
                onSelectLanguage = viewModel::setLanguageFilter,
                onSelectFilter = viewModel::selectSetListFilter,
                onSelectSort = viewModel::setSetListSort,
                onSelectCardSearchSort = viewModel::setCardSearchSort,
                onScrollCollapsedChanged = if (selectedSet == null) onScrollCollapsedChanged else { {} },
                onOpenSet = viewModel::openSet,
                onOpenSearchedCard = viewModel::openCardDetail,
                onAddSearchedCard = viewModel::startAddCard,
                onOpenSearchedSealed = viewModel::openSealedDetail,
                onAddSearchedSealed = viewModel::startAddSealed,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
            )
        }

        if (selectedSet != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = (1f - predictiveBackProgress.value) * 0.35f
                    }
                    .background(Color.Black)
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = predictiveBackProgress.value
                        translationX = p * size.width
                        shape = RoundedCornerShape((p * 24f).dp)
                        clip = p > 0f
                    }
                    .background(ObsidianBg),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
            val detailLogoUrl = selectedSet.set.logoImageUrl()
            var detailDominantColor by remember(selectedSet.set.setId, detailLogoUrl) {
                mutableStateOf(detailLogoUrl?.let { SetImageColorExtractor.getCachedColor(it) })
            }
            val isDetailWhiteGradient = remember(selectedSet.set.name, selectedSet.set.apiSetId) {
                val lowerName = selectedSet.set.name.lowercase()
                val lowerCode = selectedSet.set.apiSetId.lowercase()
                lowerName.contains("promo") ||
                    lowerCode.contains("promo") ||
                    lowerCode in setOf("svp", "swshp", "mep", "smp", "xyp", "bwp", "hgp", "dpp", "np", "wp", "sv-p", "s-p", "sm-p", "xy-p", "m-p")
            }
            val detailAccentColor = when {
                isDetailWhiteGradient || detailLogoUrl == null -> Color.White
                else -> detailDominantColor
            }
            val animatedDetailGlow by animateColorAsState(
                targetValue = detailAccentColor ?: AmoledNeutralFallback,
                animationSpec = tween(durationMillis = 360),
                label = "set_detail_bg_glow"
            )
            val detailHasAccent = detailAccentColor != null

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(ObsidianBg),
                contentAlignment = Alignment.TopCenter
            ) {
                SetDetailBody(
                    state = state,
                    selectedSet = selectedSet,
                    searchQuery = externalSearchQuery,
                    onBack = viewModel::closeSet,
                    onSelectCategory = viewModel::selectDetailCategory,
                    onSelectFilter = viewModel::setCardsFilter,
                    onSelectSort = viewModel::setCardsSort,
                    onSelectSealedSort = viewModel::setSealedSort,
                    onSelectSealedFilter = viewModel::setSealedFilter,
                    onCardClick = viewModel::openCardDetail,
                    onSealedClick = viewModel::openSealedDetail,
                    onScrollCollapsedChanged = onScrollCollapsedChanged,
                    onDominantColor = { extracted -> detailDominantColor = extracted },
                    modifier = Modifier
                        .fillMaxHeight()
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                )
            }
            }
        }
    }

    val showMultiLangUi = state.availableLanguages.size > 1
    val singleActiveLang = state.availableLanguages.singleOrNull()

    val inspectedCard = state.inspectedCard
    if (inspectedCard != null) {
        SetCardDetailSheet(
            card = inspectedCard,
            variantCards = state.inspectedVariantCards,
            ownedGroup = state.inspectedOwnedGroup,
            eurPlnRate = state.eurPlnRate,
            priceType = state.priceType,
            showLanguageRow = showMultiLangUi || inspectedCard.cardLanguage() != singleActiveLang,
            onDismiss = viewModel::dismissCardDetail,
            onConfirmAdd = { selectedCard, variant, condition, qty, purchasePrice ->
                viewModel.confirmAddCard(selectedCard, variant, condition, qty, purchasePrice)
            },
            onConfirmEdit = { entryId, variant, condition, qty, purchasePrice ->
                viewModel.updateEntry(entryId, variant, condition, qty, purchasePrice)
            },
            onRefreshPrice = viewModel::refreshCardPrice,
            onSetManualPrice = viewModel::setManualCardPrice,
            onDeleteEntry = viewModel::deleteEntry
        )
    }

    val inspectedSealed = state.inspectedSealed
    if (inspectedSealed != null) {
        SetSealedDetailSheet(
            sealed = inspectedSealed,
            ownedGroup = state.inspectedSealedOwnedGroup,
            eurPlnRate = state.eurPlnRate,
            priceType = state.priceType,
            showLanguageRow = showMultiLangUi || CardLanguage.fromApiLanguage(inspectedSealed.language) != singleActiveLang,
            onDismiss = viewModel::dismissSealedDetail,
            onConfirmAdd = { condition, qty, purchasePrice ->
                viewModel.confirmAddSealed(inspectedSealed, condition, qty, purchasePrice)
            },
            onConfirmEdit = { entryId, condition, qty, purchasePrice ->
                viewModel.updateSealedEntry(entryId, condition, qty, purchasePrice)
            },
            onRefreshPrice = viewModel::refreshSealedPrice,
            onSetManualPrice = viewModel::setManualSealedPrice,
            onDeleteEntry = viewModel::deleteSealedEntry
        )
    }

    val cardToAdd = state.cardToAdd
    if (cardToAdd != null) {
        AddOrEditCardSheet(
            card = cardToAdd,
            variantCards = state.cardToAddVariants,
            showLanguageBadge = showMultiLangUi,
            onDismiss = viewModel::dismissAddCard,
            onConfirmWithCard = { selectedCard, variant, condition, qty, purchasePrice ->
                viewModel.confirmAddCard(selectedCard, variant, condition, qty, purchasePrice)
            }
        )
    }

    val editing = state.editingEntry
    val inspectedForEdit = state.inspectedCard
    if (editing != null && inspectedForEdit != null) {
        val exactCardForEntry = state.inspectedVariantCards
            .firstOrNull { it.cardId == editing.cardId } ?: inspectedForEdit
        AddOrEditCardSheet(
            card = exactCardForEntry,
            initialEntry = editing,
            showLanguageBadge = showMultiLangUi,
            onDismiss = { viewModel.startEditingEntry(null) },
            onConfirmWithCard = { _, variant, condition, qty, purchasePrice ->
                viewModel.updateEntry(editing.id, variant, condition, qty, purchasePrice)
            }
        )
    }

    val sealedToAdd = state.sealedToAdd
    if (sealedToAdd != null) {
        AddOrEditSealedSheet(
            sealed = sealedToAdd,
            showLanguageBadge = showMultiLangUi,
            onDismiss = viewModel::dismissAddSealed,
            onConfirm = { condition, qty, purchasePrice ->
                viewModel.confirmAddSealed(sealedToAdd, condition, qty, purchasePrice)
            }
        )
    }

    val editingSealed = state.editingSealedEntry
    val inspectedSealedForEdit = state.inspectedSealed
    if (editingSealed != null && inspectedSealedForEdit != null) {
        AddOrEditSealedSheet(
            sealed = inspectedSealedForEdit,
            initialEntry = editingSealed,
            showLanguageBadge = showMultiLangUi,
            onDismiss = { viewModel.startEditingSealedEntry(null) },
            onConfirm = { condition, qty, purchasePrice ->
                viewModel.updateSealedEntry(editingSealed.id, condition, qty, purchasePrice)
            }
        )
    }
}

@Composable
private fun SetsOverviewBody(
    state: SetsUiState,
    listState: LazyGridState,
    onSelectLanguage: (CollectionLanguageFilter) -> Unit,
    onSelectFilter: (SetListFilter) -> Unit,
    onSelectSort: (SetListSort) -> Unit,
    onSelectCardSearchSort: (CardSearchSort) -> Unit,
    onScrollCollapsedChanged: (Boolean) -> Unit = {},
    onOpenSet: (String) -> Unit,
    onOpenSearchedCard: (CardCatalogEntity) -> Unit,
    onAddSearchedCard: (CardCatalogEntity) -> Unit,
    onOpenSearchedSealed: (SealedProductEntity) -> Unit,
    onAddSearchedSealed: (SealedProductEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val trimmedQuery = state.setsQuery.trim()
    val hasSearchQuery = trimmedQuery.isNotEmpty()

    var filtersExpanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val hasActiveFilter = state.setListFilter != SetListFilter.ALL ||
        (state.availableLanguages.size > 1 && state.languageFilter != CollectionLanguageFilter.ALL)
    val filterSummaryText = buildString {
        if (state.availableLanguages.size > 1 && state.languageFilter != CollectionLanguageFilter.ALL) {
            append(if (state.languageFilter == CollectionLanguageFilter.JA) "JP" else "EN")
            if (state.setListFilter != SetListFilter.ALL) append(" · ")
        }
        if (state.setListFilter != SetListFilter.ALL) {
            append(state.setListFilter.label)
        }
    }

    Column(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val searchGridState = rememberLazyGridState()
        LaunchedEffect(trimmedQuery) {
            if (searchGridState.firstVisibleItemIndex > 0 || searchGridState.firstVisibleItemScrollOffset > 0) {
                searchGridState.scrollToItem(0)
            }
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                listState.scrollToItem(0)
            }
        }
        if (hasSearchQuery) {
            ReportLazyGridScrollCollapse(
                gridState = searchGridState,
                onCollapsedChanged = onScrollCollapsedChanged
            )
        } else {
            ReportLazyGridScrollCollapse(
                gridState = listState,
                onCollapsedChanged = onScrollCollapsedChanged
            )
        }
        val hasScrolledPastSets by remember(state.sets.size, state.cardSearchResults.size, hasSearchQuery) {
            derivedStateOf {
                hasSearchQuery &&
                    state.sets.isNotEmpty() &&
                    state.cardSearchResults.isNotEmpty() &&
                    searchGridState.firstVisibleItemIndex >= (1 + state.sets.size)
            }
        }

        AnimatedVisibility(
            visible = !hasScrolledPastSets,
            enter = expandVertically(animationSpec = tween(180)) + fadeIn(animationSpec = tween(160)),
            exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(animationSpec = tween(140))
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = VaultSurface,
                border = BorderStroke(
                    1.dp,
                    if (hasActiveFilter || filtersExpanded) TextPrimary else VaultBorder
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { filtersExpanded = !filtersExpanded }
                    .testTag("sets_filters_toggle_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (hasActiveFilter) "Filtry · $filterSummaryText" else "Filtry",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (hasActiveFilter) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (filtersExpanded) VaultIcons.ExpandLess else VaultIcons.ExpandMore,
                        contentDescription = if (filtersExpanded) "Zwiń filtry" else "Rozwiń filtry",
                        tint = if (hasActiveFilter || filtersExpanded) TextPrimary else TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            var setSortMenuExpanded by remember { mutableStateOf(false) }
            val isCustomSetSort = state.setListSort != SetListSort.NEWEST
            Box {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = VaultSurface,
                    border = BorderStroke(1.dp, if (isCustomSetSort) TextPrimary else VaultBorder),
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { setSortMenuExpanded = true }
                        .testTag("sets_list_sort_button")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isCustomSetSort) state.setListSort.shortLabel else "Sortuj",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isCustomSetSort) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = TextPrimary,
                            maxLines = 1
                        )
                    }
                }

                DropdownMenu(
                    expanded = setSortMenuExpanded,
                    onDismissRequest = { setSortMenuExpanded = false },
                    offset = androidx.compose.ui.unit.DpOffset(0.dp, 4.dp),
                    containerColor = VaultSurfaceElevated
                ) {
                    SetListSort.entries.forEach { sortOption ->
                        val isSelected = state.setListSort == sortOption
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
                                setSortMenuExpanded = false
                            },
                            modifier = Modifier.testTag("sets_list_sort_option_${sortOption.name.lowercase()}")
                        )
                    }
                }
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = filtersExpanded,
            enter = androidx.compose.animation.expandVertically(
                animationSpec = androidx.compose.animation.core.tween(
                    durationMillis = 220,
                    easing = androidx.compose.animation.core.FastOutSlowInEasing
                )
            ) + androidx.compose.animation.fadeIn(
                animationSpec = androidx.compose.animation.core.tween(durationMillis = 180)
            ),
            exit = androidx.compose.animation.shrinkVertically(
                animationSpec = androidx.compose.animation.core.tween(
                    durationMillis = 180,
                    easing = androidx.compose.animation.core.FastOutSlowInEasing
                )
            ) + androidx.compose.animation.fadeOut(
                animationSpec = androidx.compose.animation.core.tween(durationMillis = 140)
            )
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = VaultSurface,
                border = BorderStroke(1.dp, VaultBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.availableLanguages.size > 1) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Język",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                items(CollectionLanguageFilter.entries.filter { it != CollectionLanguageFilter.ZH }) { langFilter ->
                                    val selected = state.languageFilter == langFilter
                                    val label = when (langFilter) {
                                        CollectionLanguageFilter.ALL -> "Wszystkie"
                                        CollectionLanguageFilter.EN -> "EN"
                                        CollectionLanguageFilter.JA -> "JP"
                                        CollectionLanguageFilter.ZH -> "ZH"
                                    }
                                    Box(
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onSelectLanguage(langFilter) }
                                            .testTag("sets_lang_${langFilter.name.lowercase()}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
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
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Status setu",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(SetListFilter.entries) { filter ->
                                val count = when (filter) {
                                    SetListFilter.ALL -> state.totalSetsCount
                                    SetListFilter.STARTED -> state.startedSetsCount
                                    SetListFilter.COMPLETED -> state.completedSetsCount
                                }
                                val selected = state.setListFilter == filter
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSelectFilter(filter) }
                                        .testTag("sets_filter_${filter.name.lowercase()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) TextPrimary else VaultSurface,
                                        border = BorderStroke(1.dp, if (selected) TextPrimary else VaultBorder),
                                        modifier = Modifier.height(38.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp)
                                        ) {
                                            Text(
                                                text = "${filter.label} ($count)",
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                                ),
                                                color = if (selected) ObsidianBg else TextSecondary,
                                                maxLines = 1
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
        }

        if (hasSearchQuery) {
            state.searchStatusBanner?.let { banner ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = VaultSurfaceElevated,
                    border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = banner,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            if (state.sets.isEmpty() && state.cardSearchResults.isEmpty() && state.sealedSearchResults.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = 104.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Brak wyników wyszukiwania",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Wpisz nazwę lub kod setu, nazwę/numer karty albo nazwę produktu.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                var lastSearchSort by remember { mutableStateOf(state.setListSort) }
                LaunchedEffect(state.setListSort) {
                    if (lastSearchSort != state.setListSort) {
                        lastSearchSort = state.setListSort
                        searchGridState.scrollToItem(0)
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    state = searchGridState,
                    contentPadding = PaddingValues(bottom = 112.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (state.sets.isNotEmpty()) {
                        item(
                            key = "sets_section_header",
                            span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }
                        ) {
                            Text(
                                text = "Sety (${state.sets.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextSecondary,
                                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                            )
                        }
                        items(state.sets, key = { "set_${it.set.setId}" }) { item ->
                            SetOverviewRow(
                                item = item,
                                onClick = { onOpenSet(item.set.setId) }
                            )
                        }
                    }

                    if (state.cardSearchResults.isNotEmpty()) {
                        item(
                            key = "cards_section_header",
                            span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        top = if (state.sets.isNotEmpty()) 10.dp else 2.dp,
                                        bottom = 2.dp
                                    ),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Karty (${state.cardSearchResults.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextSecondary
                                )

                                var cardSearchSortExpanded by remember { mutableStateOf(false) }
                                val isCustomSearchSort = state.cardSearchSort != CardSearchSort.DEFAULT
                                Box {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = VaultSurface,
                                        border = BorderStroke(1.dp, if (isCustomSearchSort) TextPrimary else VaultBorder),
                                        modifier = Modifier
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { cardSearchSortExpanded = true }
                                            .testTag("card_search_sort_button")
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (isCustomSearchSort) state.cardSearchSort.shortLabel else "Sortuj",
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = if (isCustomSearchSort) FontWeight.SemiBold else FontWeight.Medium
                                                ),
                                                color = TextPrimary,
                                                maxLines = 1
                                            )
                                        }
                                    }

                                    DropdownMenu(
                                        expanded = cardSearchSortExpanded,
                                        onDismissRequest = { cardSearchSortExpanded = false },
                                        offset = androidx.compose.ui.unit.DpOffset(0.dp, 4.dp),
                                        containerColor = VaultSurfaceElevated
                                    ) {
                                        CardSearchSort.entries.forEach { option ->
                                            val isSelected = state.cardSearchSort == option
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = option.label,
                                                        style = MaterialTheme.typography.bodyMedium.copy(
                                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                                        ),
                                                        color = if (isSelected) CyanAccent else TextPrimary
                                                    )
                                                },
                                                onClick = {
                                                    cardSearchSortExpanded = false
                                                    onSelectCardSearchSort(option)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        items(
                            items = state.cardSearchResults,
                            key = { "card_${it.cardId}" }
                        ) { card ->
                            SearchCardResultRow(
                                card = card,
                                eurPlnRate = state.eurPlnRate,
                                priceType = state.priceType,
                                showLanguageBadge = state.availableLanguages.size > 1,
                                onRowClick = { onOpenSearchedCard(card) },
                                onAddClick = { onAddSearchedCard(card) }
                            )
                        }
                    }

                    if (state.sealedSearchResults.isNotEmpty()) {
                        item(
                            key = "sealed_section_header",
                            span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        top = if (state.sets.isNotEmpty() || state.cardSearchResults.isNotEmpty()) 10.dp else 2.dp,
                                        bottom = 2.dp
                                    ),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Produkty (${state.sealedSearchResults.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextSecondary
                                )
                            }
                        }
                        items(
                            items = state.sealedSearchResults,
                            key = { "sealed_${it.sealedId}" }
                        ) { sealed ->
                            val ownedQty = state.ownedSealedById[sealed.sealedId]?.totalQuantity ?: 0
                            SearchSealedResultRow(
                                sealed = sealed,
                                ownedQuantity = ownedQty,
                                eurPlnRate = state.eurPlnRate,
                                priceType = state.priceType,
                                showLanguageBadge = state.availableLanguages.size > 1,
                                onRowClick = { onOpenSearchedSealed(sealed) },
                                onAddClick = { onAddSearchedSealed(sealed) }
                            )
                        }
                    }
                }
            }
        } else if (state.sets.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(bottom = 104.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Brak setów pasujących do filtra",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextSecondary
                )
            }
        } else {
            var lastSort by remember { mutableStateOf(state.setListSort) }
            var lastLang by remember { mutableStateOf(state.languageFilter) }
            var lastFilter by remember { mutableStateOf(state.setListFilter) }
            LaunchedEffect(state.setListSort, state.languageFilter, state.setListFilter) {
                if (lastSort != state.setListSort ||
                    lastLang != state.languageFilter ||
                    lastFilter != state.setListFilter
                ) {
                    lastSort = state.setListSort
                    lastLang = state.languageFilter
                    lastFilter = state.setListFilter
                    listState.scrollToItem(0)
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                state = listState,
                contentPadding = PaddingValues(bottom = 112.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(state.sets, key = { it.set.setId }) { item ->
                    SetOverviewRow(
                        item = item,
                        onClick = { onOpenSet(item.set.setId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchCardResultRow(
    card: CardCatalogEntity,
    eurPlnRate: Double,
    priceType: CardmarketPriceType,
    showLanguageBadge: Boolean,
    onRowClick: () -> Unit,
    onAddClick: () -> Unit
) {
    val pricePln = card.effectiveUnitPricePln(
        variant = CardVariant.NORMAL,
        eurPlnRate = eurPlnRate,
        priceType = priceType
    )
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = AmoledBlack,
        border = BorderStroke(1.dp, VaultBorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onRowClick() }
            .testTag("search_card_${card.cardId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                CardArtwork(
                    card = card,
                    highRes = false,
                    modifier = Modifier.fillMaxWidth()
                )
                val langBadge = card.languageBadgeLabel()
                if (showLanguageBadge && langBadge != null) {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = ObsidianBg.copy(alpha = 0.86f),
                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = langBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanAccent,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = card.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    minLines = 1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${card.setName} · ${card.displayNumber}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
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
                        fontSize = 12.sp,
                        fontWeight = if (pricePln != null && pricePln > 0.0) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = if (pricePln != null && pricePln > 0.0) ProfitEmerald else TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onAddClick,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddCircle,
                        contentDescription = "Dodaj kartę ${card.name}",
                        tint = CyanAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SetOverviewRow(
    item: SetProgressItem,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = VaultSurface,
        border = BorderStroke(1.dp, VaultBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .testTag("set_row_${item.set.setId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SetIconBadge(
                set = item.set,
                width = 96.dp,
                height = 48.dp
            )

            Text(
                text = item.set.name,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            if (item.targetCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SetProgressBar(
                        fraction = item.progressFraction,
                        isCompleted = item.isCompleted,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${item.progressPercent}%",
                        style = TabularNumberStyle.copy(fontSize = 11.sp),
                        color = if (item.isCompleted) ProfitEmerald else TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun SetDetailBody(
    state: SetsUiState,
    selectedSet: SetProgressItem,
    searchQuery: String = "",
    onBack: () -> Unit,
    onSelectCategory: (SetDetailCategory) -> Unit,
    onSelectFilter: (SetCardsFilter) -> Unit,
    onSelectSort: (SetCardsSort) -> Unit,
    onSelectSealedSort: (SetSealedSort) -> Unit,
    onSelectSealedFilter: (SetCardsFilter) -> Unit,
    onCardClick: (CardCatalogEntity) -> Unit,
    onSealedClick: (SealedProductEntity) -> Unit,
    onScrollCollapsedChanged: (Boolean) -> Unit = {},
    onDominantColor: (Color?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val trimmedQuery = searchQuery.trim()
    val filteredSetCards = remember(state.setCards, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            state.setCards
        } else {
            state.setCards.filter { item ->
                val c = item.card
                c.name.contains(trimmedQuery, ignoreCase = true) ||
                    c.localId.contains(trimmedQuery, ignoreCase = true) ||
                    c.displayNumber.contains(trimmedQuery, ignoreCase = true) ||
                    c.normalizedRarityBucket().contains(trimmedQuery, ignoreCase = true)
            }
        }
    }
    val filteredSetSealed = remember(state.setSealedProducts, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            state.setSealedProducts
        } else {
            state.setSealedProducts.filter { sealed ->
                sealed.name.contains(trimmedQuery, ignoreCase = true) ||
                    sealed.setCode.contains(trimmedQuery, ignoreCase = true)
            }
        }
    }
    Column(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SetIconBadge(
                set = selectedSet.set,
                width = 50.dp,
                height = 34.dp,
                onDominantColor = onDominantColor
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = selectedSet.set.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val detailCodeLabel = selectedSet.set.displaySetCode()
                val isSealedOnlySet = state.totalSetCardsLoaded == 0 && state.totalSetSealedLoaded > 0
                val headerSubtitle = if (isSealedOnlySet) {
                    "$detailCodeLabel · Produkty (${state.totalSetSealedLoaded})"
                } else {
                    "$detailCodeLabel · Zebrano ${selectedSet.ownedUniqueCount}/${selectedSet.targetCount} (${selectedSet.progressPercent}%)"
                }
                Text(
                    text = headerSubtitle,
                    style = TabularNumberStyle.copy(fontSize = 12.sp),
                    color = if (!isSealedOnlySet && selectedSet.isCompleted) ProfitEmerald else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        val isSealedOnlySet = state.totalSetCardsLoaded == 0 && state.totalSetSealedLoaded > 0
        val effectiveCategory = if (isSealedOnlySet) SetDetailCategory.SEALED else state.selectedCategory

        if (state.totalSetCardsLoaded > 0 && state.totalSetSealedLoaded > 0) {
            SetDetailCategorySwitcher(
                selectedCategory = effectiveCategory,
                cardsCount = state.totalSetCardsLoaded,
                sealedCount = state.totalSetSealedLoaded,
                onSelectCategory = onSelectCategory
            )
        }

        if (effectiveCategory == SetDetailCategory.CARDS) {
            var cardsFiltersExpanded by remember { mutableStateOf(false) }
            val hasActiveCardsFilter = state.cardsFilter != SetCardsFilter.ALL
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = VaultSurface,
                    border = BorderStroke(
                        1.dp,
                        if (hasActiveCardsFilter || cardsFiltersExpanded) TextPrimary else VaultBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { cardsFiltersExpanded = !cardsFiltersExpanded }
                        .testTag("set_cards_filters_toggle")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (hasActiveCardsFilter) "Filtry · ${state.cardsFilter.label}" else "Filtry",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (hasActiveCardsFilter) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (cardsFiltersExpanded) VaultIcons.ExpandLess else VaultIcons.ExpandMore,
                            contentDescription = if (cardsFiltersExpanded) "Zwiń filtry" else "Rozwiń filtry",
                            tint = if (hasActiveCardsFilter || cardsFiltersExpanded) TextPrimary else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                var sortMenuExpanded by remember { mutableStateOf(false) }
                val isCustomSort = state.cardsSort != state.defaultSetCardsSort
                Box {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = VaultSurface,
                        border = BorderStroke(1.dp, if (isCustomSort) TextPrimary else VaultBorder),
                        modifier = Modifier
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { sortMenuExpanded = true }
                            .testTag("set_cards_sort_button")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isCustomSort) state.cardsSort.shortLabel else "Sortuj",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                        offset = androidx.compose.ui.unit.DpOffset(0.dp, 4.dp),
                        containerColor = VaultSurfaceElevated
                    ) {
                        SetCardsSort.entries.forEach { sortOption ->
                            val isSelected = state.cardsSort == sortOption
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
                                modifier = Modifier.testTag("set_cards_sort_option_${sortOption.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = cardsFiltersExpanded,
                enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(180)),
                exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(animationSpec = tween(140))
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VaultSurface,
                    border = BorderStroke(1.dp, VaultBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SetCardsFilter.entries.forEach { filter ->
                            val selected = state.cardsFilter == filter
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) TextPrimary else ObsidianBg.copy(alpha = 0.35f),
                                border = BorderStroke(1.dp, if (selected) TextPrimary else VaultBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onSelectFilter(filter)
                                    }
                                    .testTag("set_cards_filter_${filter.name.lowercase()}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                ) {
                                    Text(
                                        text = filter.label,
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
                }
            }

            if (filteredSetCards.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = 104.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (trimmedQuery.isNotEmpty()) {
                            "Brak kart pasujących do wyszukiwania."
                        } else {
                            when (state.cardsFilter) {
                                SetCardsFilter.MISSING -> "Wszystkie karty z tego setu zostały zebrane!"
                                SetCardsFilter.COLLECTED -> "Nie masz jeszcze żadnych kart z tego setu."
                                SetCardsFilter.ALL -> "Brak kart w tym secie w lokalnej bazie."
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            } else {
                val cardsGridState = rememberLazyGridState()
                ReportLazyGridScrollCollapse(
                    gridState = cardsGridState,
                    onCollapsedChanged = onScrollCollapsedChanged
                )
                LaunchedEffect(state.cardsSort, state.cardsFilter, selectedSet.set.setId, trimmedQuery) {
                    cardsGridState.scrollToItem(0)
                }
                LazyVerticalGrid(
                    state = cardsGridState,
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 112.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filteredSetCards, key = { it.card.cardId }) { item ->
                        SetChecklistCardItem(
                            item = item,
                            eurPlnRate = state.eurPlnRate,
                            priceType = state.priceType,
                            onClick = { onCardClick(item.card) }
                        )
                    }
                }
            }
        } else {
            var sealedFiltersExpanded by remember { mutableStateOf(false) }
            val hasActiveSealedFilter = state.sealedFilter != SetCardsFilter.ALL
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = VaultSurface,
                    border = BorderStroke(
                        1.dp,
                        if (hasActiveSealedFilter || sealedFiltersExpanded) TextPrimary else VaultBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { sealedFiltersExpanded = !sealedFiltersExpanded }
                        .testTag("set_sealed_filters_toggle")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (hasActiveSealedFilter) "Filtry · ${state.sealedFilter.label}" else "Filtry",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (hasActiveSealedFilter) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (sealedFiltersExpanded) VaultIcons.ExpandLess else VaultIcons.ExpandMore,
                            contentDescription = if (sealedFiltersExpanded) "Zwiń filtry" else "Rozwiń filtry",
                            tint = if (hasActiveSealedFilter || sealedFiltersExpanded) TextPrimary else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                var sealedSortExpanded by remember { mutableStateOf(false) }
                val isCustomSealedSort = state.sealedSort != state.defaultSetSealedSort
                Box {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = VaultSurface,
                        border = BorderStroke(1.dp, if (isCustomSealedSort) TextPrimary else VaultBorder),
                        modifier = Modifier
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { sealedSortExpanded = true }
                            .testTag("set_sealed_sort_button")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isCustomSealedSort) state.sealedSort.shortLabel else "Sortuj",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = sealedSortExpanded,
                        onDismissRequest = { sealedSortExpanded = false },
                        offset = androidx.compose.ui.unit.DpOffset(0.dp, 4.dp),
                        containerColor = VaultSurfaceElevated
                    ) {
                        SetSealedSort.entries.forEach { sortOption ->
                            val isSelected = state.sealedSort == sortOption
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
                                    onSelectSealedSort(sortOption)
                                    sealedSortExpanded = false
                                },
                                modifier = Modifier.testTag("set_sealed_sort_option_${sortOption.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = sealedFiltersExpanded,
                enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(180)),
                exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(animationSpec = tween(140))
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VaultSurface,
                    border = BorderStroke(1.dp, VaultBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SetCardsFilter.entries.forEach { filter ->
                            val selected = state.sealedFilter == filter
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) TextPrimary else ObsidianBg.copy(alpha = 0.35f),
                                border = BorderStroke(1.dp, if (selected) TextPrimary else VaultBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onSelectSealedFilter(filter)
                                    }
                                    .testTag("set_sealed_filter_${filter.name.lowercase()}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                ) {
                                    Text(
                                        text = filter.label,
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
                }
            }

            if (filteredSetSealed.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = 104.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (trimmedQuery.isNotEmpty()) {
                            "Brak produktów pasujących do wyszukiwania."
                        } else {
                            "Brak produktów w tym secie w lokalnej bazie."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                val sealedGridState = rememberLazyGridState()
                ReportLazyGridScrollCollapse(
                    gridState = sealedGridState,
                    onCollapsedChanged = onScrollCollapsedChanged
                )
                LaunchedEffect(state.sealedSort, state.sealedFilter, selectedSet.set.setId, trimmedQuery) {
                    sealedGridState.scrollToItem(0)
                }
                LazyVerticalGrid(
                    state = sealedGridState,
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 112.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filteredSetSealed, key = { it.sealedId }) { sealed ->
                        val ownedQty = state.ownedSealedById[sealed.sealedId]?.totalQuantity ?: 0
                        SetSealedGridItem(
                            sealed = sealed,
                            ownedQuantity = ownedQty,
                            eurPlnRate = state.eurPlnRate,
                            priceType = state.priceType,
                            onClick = { onSealedClick(sealed) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SetDetailCategorySwitcher(
    selectedCategory: SetDetailCategory,
    cardsCount: Int,
    sealedCount: Int,
    onSelectCategory: (SetDetailCategory) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val tabs = listOf(
            SetDetailCategory.CARDS to "Karty ($cardsCount)",
            SetDetailCategory.SEALED to "Produkty ($sealedCount)"
        )
        tabs.forEach { (category, label) ->
            val selected = selectedCategory == category
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selected) TextPrimary else VaultSurface,
                border = BorderStroke(1.dp, if (selected) TextPrimary else VaultBorder),
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectCategory(category) }
                    .testTag("set_category_${category.name.lowercase()}")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = if (selected) ObsidianBg else TextPrimary,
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

@Composable
private fun SearchSealedResultRow(
    sealed: SealedProductEntity,
    ownedQuantity: Int,
    eurPlnRate: Double,
    priceType: CardmarketPriceType,
    showLanguageBadge: Boolean,
    onRowClick: () -> Unit,
    onAddClick: () -> Unit
) {
    val isOwned = ownedQuantity > 0
    val pricePln = sealed.effectiveUnitPricePln(eurPlnRate = eurPlnRate, priceType = priceType)
    val borderColor = if (isOwned) ProfitEmerald.copy(alpha = 0.45f) else VaultBorderSubtle
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = AmoledBlack,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onRowClick() }
            .testTag("search_sealed_${sealed.sealedId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                SealedArtwork(
                    sealed = sealed,
                    modifier = Modifier.fillMaxWidth()
                )
                if (showLanguageBadge && sealed.language.equals("ja", ignoreCase = true)) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = ObsidianBg.copy(alpha = 0.86f),
                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = "JP",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanAccent,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
                if (isOwned) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ProfitEmerald,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = "×$ownedQuantity",
                            style = TabularNumberStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                            color = ObsidianBg,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = sealed.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    minLines = 1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = sealed.setName,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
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
                        fontSize = 12.sp,
                        fontWeight = if (pricePln != null && pricePln > 0.0) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = if (pricePln != null && pricePln > 0.0) ProfitEmerald else TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onAddClick,
                    modifier = Modifier
                        .size(30.dp)
                        .testTag("search_sealed_add_${sealed.sealedId}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddCircle,
                        contentDescription = "Dodaj ${sealed.name}",
                        tint = CyanAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SetSealedGridItem(
    sealed: SealedProductEntity,
    ownedQuantity: Int = 0,
    eurPlnRate: Double = 4.30,
    priceType: CardmarketPriceType = CardmarketPriceType.AVG,
    onClick: () -> Unit
) {
    val isOwned = ownedQuantity > 0
    val borderColor = if (isOwned) ProfitEmerald.copy(alpha = 0.65f) else VaultBorder
    val pricePln = sealed.effectiveUnitPricePln(eurPlnRate, priceType)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = VaultSurface,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .testTag("set_sealed_${sealed.sealedId}")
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
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isOwned) ProfitEmerald else ObsidianBg.copy(alpha = 0.86f),
                    border = if (isOwned) null else BorderStroke(1.dp, VaultBorder),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                ) {
                    Text(
                        text = if (isOwned) "×$ownedQuantity" else "Brak",
                        style = TabularNumberStyle.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (isOwned) ObsidianBg else TextSecondary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            // Fixed 2-line title slot guarantees every Sealed tile has identical height across rows
            Text(
                text = sealed.name,
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = sealed.setCode,
                    style = TabularNumberStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    color = CyanAccent,
                    maxLines = 1
                )
                Text(
                    text = if (pricePln != null) Formatters.formatPln(pricePln) else "PRODUKT",
                    style = TabularNumberStyle.copy(
                        fontSize = if (pricePln != null) 11.sp else 9.sp,
                        fontWeight = if (pricePln != null) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = if (pricePln != null) ProfitEmerald else TextMuted,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SetChecklistCardItem(
    item: SetCardChecklistItem,
    eurPlnRate: Double = 4.30,
    priceType: CardmarketPriceType = CardmarketPriceType.AVG,
    onClick: () -> Unit
) {
    val card = item.card
    val borderColor = if (item.isOwned) ProfitEmerald.copy(alpha = 0.7f) else VaultBorder
    val rarityRaw = card.normalizedRarityBucket()
    val rarityDisplay = if (rarityRaw != "Other" && rarityRaw != "Unknown") rarityRaw else "—"
    val pricePln = card.effectiveUnitPricePlnWithFallback(
        variant = CardVariant.NORMAL,
        eurPlnRate = eurPlnRate,
        siblingVariants = item.variantCards,
        priceType = priceType
    ).first

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = VaultSurface,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .testTag("set_card_${card.cardId}")
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                CardArtwork(
                    card = card,
                    highRes = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (item.isOwned) 1f else 0.56f)
                )

                if (item.hasMultiplePrints) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ObsidianBg.copy(alpha = 0.86f),
                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                    ) {
                        Text(
                            text = "${item.variantCards.size} war.",
                            style = TabularNumberStyle.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = CyanAccent,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (item.isOwned) ProfitEmerald else ObsidianBg.copy(alpha = 0.85f),
                    border = if (item.isOwned) null else BorderStroke(1.dp, VaultBorder),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                ) {
                    Text(
                        text = if (item.isOwned) "×${item.ownedQuantity}" else "Brak",
                        style = TabularNumberStyle.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (item.isOwned) ObsidianBg else TextSecondary,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

            // Fixed 1+1+1 line metadata guarantees 100% uniform tile height across the entire grid
            Text(
                text = card.name,
                style = MaterialTheme.typography.labelMedium,
                color = if (item.isOwned) TextPrimary else TextSecondary,
                minLines = 1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = card.displayNumber,
                style = TabularNumberStyle.copy(fontSize = 10.sp),
                color = if (item.isOwned) CyanAccent else TextMuted,
                minLines = 1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = rarityDisplay,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                color = TextMuted,
                minLines = 1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = if (pricePln != null) Formatters.formatPln(pricePln) else "—",
                style = TabularNumberStyle.copy(
                    fontSize = 10.sp,
                    fontWeight = if (pricePln != null) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (pricePln != null) ProfitEmerald else TextMuted,
                minLines = 1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SetProgressBar(
    fraction: Float,
    isCompleted: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(VaultSurfaceHighest)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .clip(RoundedCornerShape(3.dp))
                .background(if (isCompleted) ProfitEmerald else TextPrimary)
        )
    }
}

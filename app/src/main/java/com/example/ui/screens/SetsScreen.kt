package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
    onNavigateToSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedSet = state.selectedSet
    val setsListState = rememberLazyGridState()

    LaunchedEffect(resetTrigger) {
        if (resetTrigger > 0) {
            viewModel.closeSet()
        }
    }

    BackHandler(enabled = selectedSet != null) {
        viewModel.closeSet()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (selectedSet == null) {
            VaultTopHeader(
                title = "Sety",
                subtitle = "${state.startedSetsCount} rozpoczętych · ${state.completedSetsCount} kompletnych",
                onOpenSettings = onNavigateToSettings
            )

            SetsOverviewBody(
                state = state,
                listState = setsListState,
                onSelectLanguage = viewModel::setLanguageFilter,
                onQueryChange = viewModel::updateSetsQuery,
                onSubmitSearch = viewModel::submitSearch,
                onSelectFilter = viewModel::selectSetListFilter,
                onSelectSort = viewModel::setSetListSort,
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
        } else {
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
                    onBack = viewModel::closeSet,
                    onSelectCategory = viewModel::selectDetailCategory,
                    onSelectFilter = viewModel::setCardsFilter,
                    onSelectSort = viewModel::setCardsSort,
                    onSelectSealedSort = viewModel::setSealedSort,
                    onSelectSealedFilter = viewModel::setSealedFilter,
                    onCardClick = viewModel::openCardDetail,
                    onSealedClick = viewModel::openSealedDetail,
                    onDominantColor = { extracted -> detailDominantColor = extracted },
                    modifier = Modifier
                        .fillMaxHeight()
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                )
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
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSelectFilter: (SetListFilter) -> Unit,
    onSelectSort: (SetListSort) -> Unit,
    onOpenSet: (String) -> Unit,
    onOpenSearchedCard: (CardCatalogEntity) -> Unit,
    onAddSearchedCard: (CardCatalogEntity) -> Unit,
    onOpenSearchedSealed: (SealedProductEntity) -> Unit,
    onAddSearchedSealed: (SealedProductEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val trimmedQuery = state.setsQuery.trim()
    val hasSearchQuery = trimmedQuery.isNotEmpty()
    val canSearchAction = hasSearchQuery
    val submitUnifiedSearch: () -> Unit = {
        onSubmitSearch()
        focusManager.clearFocus()
        keyboardController?.hide()
    }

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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = state.setsQuery,
                onValueChange = onQueryChange,
                placeholder = {
                    Text(
                        text = "Szukaj setu, karty, numeru lub sealed…",
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                trailingIcon = {
                    if (state.setsQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Clear,
                                contentDescription = "Wyczyść wyszukiwanie",
                                tint = TextSecondary
                            )
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (canSearchAction) {
                            submitUnifiedSearch()
                        }
                    }
                ),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanAccent,
                    unfocusedBorderColor = VaultBorder,
                    focusedContainerColor = VaultSurface,
                    unfocusedContainerColor = VaultSurface,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("sets_search_input")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (hasActiveFilter || filtersExpanded) CyanAccent.copy(alpha = 0.16f) else VaultSurface,
                border = BorderStroke(
                    1.dp,
                    if (hasActiveFilter || filtersExpanded) CyanAccent.copy(alpha = 0.55f) else VaultBorder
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
                        color = if (hasActiveFilter) CyanAccent else TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (filtersExpanded) VaultIcons.ExpandLess else VaultIcons.ExpandMore,
                        contentDescription = if (filtersExpanded) "Zwiń filtry" else "Rozwiń filtry",
                        tint = if (hasActiveFilter || filtersExpanded) CyanAccent else TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            var setSortMenuExpanded by remember { mutableStateOf(false) }
            val isCustomSetSort = state.setListSort != SetListSort.NEWEST
            Box {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isCustomSetSort) CyanAccent.copy(alpha = 0.16f) else VaultSurface,
                    border = BorderStroke(1.dp, if (isCustomSetSort) CyanAccent else VaultBorder),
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
                            color = if (isCustomSetSort) CyanAccent else TextPrimary,
                            maxLines = 1
                        )
                    }
                }

                DropdownMenu(
                    expanded = setSortMenuExpanded,
                    onDismissRequest = { setSortMenuExpanded = false },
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
                                items(CollectionLanguageFilter.entries) { langFilter ->
                                    val selected = state.languageFilter == langFilter
                                    val label = when (langFilter) {
                                        CollectionLanguageFilter.ALL -> "Wszystkie"
                                        CollectionLanguageFilter.EN -> "EN"
                                        CollectionLanguageFilter.JA -> "JP"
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
                            text = "Wpisz nazwę lub kod setu, nazwę/numer karty albo nazwę produktu Sealed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                val searchGridState = rememberLazyGridState()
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
                                    text = "Produkty Sealed (${state.sealedSearchResults.size})",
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
    val logoUrl = item.set.logoImageUrl()
    var dominantColor by remember(item.set.setId, logoUrl) {
        mutableStateOf(logoUrl?.let { SetImageColorExtractor.getCachedColor(it) })
    }

    val isWhiteGradientSet = remember(item.set.name, item.set.apiSetId) {
        val lowerName = item.set.name.lowercase()
        val lowerCode = item.set.apiSetId.lowercase()
        lowerName.contains("promo") ||
            lowerCode.contains("promo") ||
            lowerCode in setOf("svp", "swshp", "mep", "smp", "xyp", "bwp", "hgp", "dpp", "np", "wp", "sv-p", "s-p", "sm-p", "xy-p", "m-p")
    }

    val effectiveAccentColor = when {
        isWhiteGradientSet || logoUrl == null -> Color.White
        else -> dominantColor
    }
    val animatedGlow by animateColorAsState(
        targetValue = effectiveAccentColor ?: AmoledNeutralFallback,
        animationSpec = tween(durationMillis = 320),
        label = "set_tile_glow"
    )

    val borderColor = VaultBorderSubtle

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = AmoledBlack,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .testTag("set_row_${item.set.setId}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .amoledTileGradient(
                    glowColor = animatedGlow,
                    hasAccent = effectiveAccentColor != null
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SetIconBadge(
                    set = item.set,
                    width = 92.dp,
                    height = 46.dp,
                    onDominantColor = { extracted ->
                        dominantColor = extracted
                    }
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val codeLabel = item.set.displaySetCode()
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = Color(0xFF0D0D11),
                        border = BorderStroke(1.dp, VaultBorderSubtle)
                    ) {
                        Text(
                            text = codeLabel,
                            style = TabularNumberStyle.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp),
                            maxLines = 1
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (item.isCompleted) {
                            Icon(
                                imageVector = VaultIcons.CheckCircle,
                                contentDescription = "Set ukończony",
                                tint = ProfitEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        if (item.targetCount > 0) {
                            Text(
                                text = "${item.ownedUniqueCount}/${item.targetCount}",
                                style = TabularNumberStyle.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (item.isCompleted) ProfitEmerald else TextPrimary
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = CyanAccent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "Sealed",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = CyanAccent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                )
                            }
                        }
                    }
                }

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
}

@Composable
private fun SetDetailBody(
    state: SetsUiState,
    selectedSet: SetProgressItem,
    onBack: () -> Unit,
    onSelectCategory: (SetDetailCategory) -> Unit,
    onSelectFilter: (SetCardsFilter) -> Unit,
    onSelectSort: (SetCardsSort) -> Unit,
    onSelectSealedSort: (SetSealedSort) -> Unit,
    onSelectSealedFilter: (SetCardsFilter) -> Unit,
    onCardClick: (CardCatalogEntity) -> Unit,
    onSealedClick: (SealedProductEntity) -> Unit,
    onDominantColor: (Color?) -> Unit = {},
    modifier: Modifier = Modifier
) {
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
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .background(VaultSurface, CircleShape)
                    .testTag("sets_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Wróć do listy setów",
                    tint = TextPrimary
                )
            }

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
                    "$detailCodeLabel · Produkty Sealed (${state.totalSetSealedLoaded})"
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SetCardsFilter.entries.forEach { filter ->
                        val selected = state.cardsFilter == filter
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) TextPrimary else VaultSurface,
                            border = BorderStroke(1.dp, if (selected) TextPrimary else VaultBorder),
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectFilter(filter) }
                                .testTag("set_cards_filter_${filter.name.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = if (selected) ObsidianBg else TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                var sortMenuExpanded by remember { mutableStateOf(false) }
                val isCustomSort = state.cardsSort != SetCardsSort.NUMBER
                Box {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isCustomSort) CyanAccent.copy(alpha = 0.16f) else VaultSurface,
                        border = BorderStroke(1.dp, if (isCustomSort) CyanAccent else VaultBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(36.dp)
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
                                color = if (isCustomSort) CyanAccent else TextPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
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

            if (state.setCards.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = 104.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when (state.cardsFilter) {
                            SetCardsFilter.MISSING -> "Wszystkie karty z tego setu zostały zebrane!"
                            SetCardsFilter.COLLECTED -> "Nie masz jeszcze żadnych kart z tego setu."
                            SetCardsFilter.ALL -> "Brak kart w tym secie w lokalnej bazie."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            } else {
                val cardsGridState = rememberLazyGridState()
                LaunchedEffect(state.cardsSort, state.cardsFilter, selectedSet.set.setId) {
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
                    items(state.setCards, key = { it.card.cardId }) { item ->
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SetCardsFilter.entries.forEach { filter ->
                        val selected = state.sealedFilter == filter
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) TextPrimary else VaultSurface,
                            border = BorderStroke(1.dp, if (selected) TextPrimary else VaultBorder),
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectSealedFilter(filter) }
                                .testTag("set_sealed_filter_${filter.name.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = if (selected) ObsidianBg else TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                var sealedSortExpanded by remember { mutableStateOf(false) }
                val isCustomSealedSort = state.sealedSort != SetSealedSort.DEFAULT
                Box {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isCustomSealedSort) CyanAccent.copy(alpha = 0.16f) else VaultSurface,
                        border = BorderStroke(1.dp, if (isCustomSealedSort) CyanAccent else VaultBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(36.dp)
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
                                color = if (isCustomSealedSort) CyanAccent else TextPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = sealedSortExpanded,
                        onDismissRequest = { sealedSortExpanded = false },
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

            if (state.setSealedProducts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = 104.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Brak produktów Sealed w tym secie w lokalnej bazie.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                val sealedGridState = rememberLazyGridState()
                LaunchedEffect(state.sealedSort, state.sealedFilter, selectedSet.set.setId) {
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
                    items(state.setSealedProducts, key = { it.sealedId }) { sealed ->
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
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = AmoledBlack,
        border = BorderStroke(1.dp, VaultBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val tabs = listOf(
                SetDetailCategory.CARDS to "Karty ($cardsCount)",
                SetDetailCategory.SEALED to "Sealed ($sealedCount)"
            )
            tabs.forEach { (category, label) ->
                val selected = selectedCategory == category
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectCategory(category) }
                        .testTag("set_category_${category.name.lowercase()}"),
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
                                text = label,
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
    priceType: CardmarketPriceType = CardmarketPriceType.TREND,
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
                    text = if (pricePln != null) Formatters.formatPln(pricePln) else "SEALED",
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
    priceType: CardmarketPriceType = CardmarketPriceType.TREND,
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

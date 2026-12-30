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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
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
import com.example.ui.components.ArtworkPillBadge
import com.example.ui.components.CardArtwork
import com.example.ui.components.FloatingLiquidHeader
import com.example.ui.components.FloatingLiquidPanel
import com.example.ui.components.HeaderGlassActionButton
import com.example.ui.components.LiquidDropdownMenu
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.LiquidGlassTintedButton
import com.example.ui.components.LiquidGlassTile
import com.example.ui.components.LiquidSegmentedControl
import com.example.ui.components.SettingsIconButton
import com.example.ui.components.detectPinchGridColumns
import com.example.ui.components.horizontalTabSwipeGesture
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.example.ui.components.PolishPlurals
import com.example.ui.components.ReportLazyGridScrollCollapse
import com.example.ui.components.SealedArtwork
import com.example.ui.components.SetCardDetailSheet
import com.example.ui.components.SetIconBadge
import com.example.ui.components.SetSealedDetailSheet
import com.example.ui.components.SoftPillChip
import com.example.ui.components.VaultMenuBorder
import com.example.ui.components.VaultMenuDivider
import com.example.ui.components.VaultMenuShape
import com.example.ui.components.VaultSpringVisibility
import com.example.ui.components.VaultSurfaceStroke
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
    onFilterTouchActiveChanged: (Boolean) -> Unit = {},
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
            .clipToBounds()
            .background(ObsidianBg)
    ) {
        Box(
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
                .background(ObsidianBg)
        ) {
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
                onOpenSearchedSealed = viewModel::openSealedDetail,
                onFilterTouchActiveChanged = onFilterTouchActiveChanged,
                onNavigateToScanner = onNavigateToScanner,
                onNavigateToSettings = onNavigateToSettings,
                modifier = Modifier.fillMaxSize()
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
                    onFilterTouchActiveChanged = onFilterTouchActiveChanged,
                    onDominantColor = { extracted -> detailDominantColor = extracted },
                    onGridColumnsChanged = viewModel::setDefaultGridColumns,
                    onNavigateToSettings = onNavigateToSettings,
                    modifier = Modifier.fillMaxSize()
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
    onOpenSearchedSealed: (SealedProductEntity) -> Unit,
    onFilterTouchActiveChanged: (Boolean) -> Unit = {},
    onNavigateToScanner: () -> Unit,
    onNavigateToSettings: () -> Unit,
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

    val density = LocalDensity.current
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerHeightDp = with(density) { headerHeightPx.toDp() }.coerceAtLeast(100.dp)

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
    val setsContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(state.searchStatusBanner) {
        val banner = state.searchStatusBanner ?: return@LaunchedEffect
        android.widget.Toast.makeText(
            setsContext,
            banner,
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }
    val showSetFilterAndSort = !hasSearchQuery || state.sets.isNotEmpty()
    val renderSetsHeaderTile: @Composable () -> Unit = {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            FloatingLiquidHeader(
                backdrop = null,
                horizontalPadding = 0.dp,
                showStatusBarScrim = false,
                bottomContent = if (showSetFilterAndSort) {
                    {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = if (hasActiveFilter || filtersExpanded) 0.16f else 0.08f),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(CircleShape)
                                .clickable { filtersExpanded = !filtersExpanded }
                                .testTag("sets_filters_toggle_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (hasActiveFilter) "Filtry · $filterSummaryText" else "Filtry",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 12.5.sp,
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
                                shape = CircleShape,
                                color = Color.White.copy(alpha = if (isCustomSetSort) 0.16f else 0.08f),
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(CircleShape)
                                    .clickable { setSortMenuExpanded = true }
                                    .testTag("sets_list_sort_button")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isCustomSetSort) state.setListSort.shortLabel else "Sortuj",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 12.5.sp,
                                            fontWeight = if (isCustomSetSort) FontWeight.SemiBold else FontWeight.Medium
                                        ),
                                        color = TextPrimary,
                                        maxLines = 1
                                    )
                                }
                            }

                            LiquidDropdownMenu(
                                expanded = setSortMenuExpanded,
                                onDismissRequest = { setSortMenuExpanded = false }
                            ) {
                                SetListSort.entries.forEachIndexed { idx, sortOption ->
                                    val isSelected = state.setListSort == sortOption
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = sortOption.label,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                                ),
                                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.86f)
                                            )
                                        },
                                        onClick = {
                                            onSelectSort(sortOption)
                                            setSortMenuExpanded = false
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
                                        modifier = Modifier.testTag("sets_list_sort_option_${sortOption.name.lowercase()}")
                                    )
                                    if (idx < SetListSort.entries.lastIndex) VaultMenuDivider()
                                }
                            }
                        }
                    }
                    }
                } else {
                    null
                }
            ) {
                Text(
                    text = "Sety",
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
                        icon = VaultIcons.Scanner,
                        contentDescription = "Skaner kart",
                        onClick = onNavigateToScanner,
                        iconSize = 18.dp,
                        modifier = Modifier.testTag("sets_scanner_button")
                    )
                    SettingsIconButton(
                        onClick = onNavigateToSettings,
                        modifier = Modifier.testTag("settings_button")
                    )
                }
            }

            AnimatedVisibility(
                visible = filtersExpanded && showSetFilterAndSort,
                enter = expandVertically(animationSpec = VaultSpringVisibility) + fadeIn(tween(160)),
                exit = shrinkVertically(animationSpec = tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + fadeOut(tween(140))
            ) {
                FloatingLiquidPanel(
                    backdrop = null,
                    onTouchActiveChanged = onFilterTouchActiveChanged,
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
                                    items(CollectionLanguageFilter.entries.filter { it != CollectionLanguageFilter.ZH }) { langFilter ->
                                        val selected = state.languageFilter == langFilter
                                        val label = when (langFilter) {
                                            CollectionLanguageFilter.ALL -> "Wszystkie"
                                            CollectionLanguageFilter.EN -> "EN"
                                            CollectionLanguageFilter.JA -> "JP"
                                            CollectionLanguageFilter.ZH -> "ZH"
                                        }
                                        SoftPillChip(
                                            label = label,
                                            selected = selected,
                                            onClick = { onSelectLanguage(langFilter) },
                                            modifier = Modifier.testTag("sets_lang_${langFilter.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Status setu",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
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
                                    SoftPillChip(
                                        label = "${filter.label} (${Formatters.formatInt(count)})",
                                        selected = selected,
                                        onClick = { onSelectFilter(filter) },
                                        modifier = Modifier.testTag("sets_filter_${filter.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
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
                if (hasSearchQuery) {
                    if (state.sets.isEmpty() && state.cardSearchResults.isEmpty() && state.sealedSearchResults.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            renderSetsHeaderTile()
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
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 0.dp,
                                bottom = 118.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item(
                                key = "sets_search_header_tile",
                                span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }
                            ) {
                                renderSetsHeaderTile()
                            }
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
                                items(state.sets, key = { "set_${it.set.setId}" }, contentType = { "set_overview" }) { item ->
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
                                                shape = CircleShape,
                                                color = Color.White.copy(alpha = if (isCustomSearchSort) 0.16f else 0.08f),
                                                modifier = Modifier
                                                    .height(34.dp)
                                                    .clip(CircleShape)
                                                    .clickable { cardSearchSortExpanded = true }
                                                    .testTag("card_search_sort_button")
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(horizontal = 14.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = if (isCustomSearchSort) state.cardSearchSort.shortLabel else "Sortuj",
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontSize = 12.5.sp,
                                                            fontWeight = if (isCustomSearchSort) FontWeight.SemiBold else FontWeight.Medium
                                                        ),
                                                        color = TextPrimary,
                                                        maxLines = 1
                                                    )
                                                }
                                            }

                                            LiquidDropdownMenu(
                                                expanded = cardSearchSortExpanded,
                                                onDismissRequest = { cardSearchSortExpanded = false }
                                            ) {
                                                CardSearchSort.entries.forEachIndexed { idx, option ->
                                                    val isSelected = state.cardSearchSort == option
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                text = option.label,
                                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                                                ),
                                                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.86f)
                                                            )
                                                        },
                                                        onClick = {
                                                            cardSearchSortExpanded = false
                                                            onSelectCardSearchSort(option)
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
                                                        } else null
                                                    )
                                                    if (idx < CardSearchSort.entries.lastIndex) VaultMenuDivider()
                                                }
                                            }
                                        }
                                    }
                                }
                                items(
                            items = state.cardSearchResults,
                            key = { "card_${it.cardId}" },
                            contentType = { "search_card" }
                        ) { card ->
                            SearchCardResultRow(
                                card = card,
                                eurPlnRate = state.eurPlnRate,
                                usdPlnRate = state.usdPlnRate,
                                priceSource = state.priceSource,
                                priceType = state.priceType,
                                priceTrend = state.priceTrends[com.example.domain.model.ItemPriceTrend.key("card", card.cardId)],
                                showLanguageBadge = state.availableLanguages.size > 1,
                                onRowClick = { onOpenSearchedCard(card) }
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
                            key = { "sealed_${it.sealedId}" },
                            contentType = { "search_sealed" }
                        ) { sealed ->
                            val ownedQty = state.ownedSealedById[sealed.sealedId]?.totalQuantity ?: 0
                            SearchSealedResultRow(
                                sealed = sealed,
                                ownedQuantity = ownedQty,
                                eurPlnRate = state.eurPlnRate,
                                usdPlnRate = state.usdPlnRate,
                                priceSource = state.priceSource,
                                priceType = state.priceType,
                                priceTrend = state.priceTrends[com.example.domain.model.ItemPriceTrend.key("sealed", sealed.sealedId)],
                                showLanguageBadge = state.availableLanguages.size > 1,
                                onRowClick = { onOpenSearchedSealed(sealed) }
                            )
                        }
                    }
                }
            }
        } else if (state.sets.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                renderSetsHeaderTile()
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
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 0.dp,
                    bottom = 118.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(
                    key = "sets_overview_header_tile",
                    span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }
                ) {
                    renderSetsHeaderTile()
                }
                items(state.sets, key = { it.set.setId }, contentType = { "set_overview" }) { item ->
                    SetOverviewRow(
                        item = item,
                        onClick = { onOpenSet(item.set.setId) }
                    )
                }
            }
        }
            }
        }
    }
}

@Composable
private fun SearchCardResultRow(
    card: CardCatalogEntity,
    eurPlnRate: Double,
    usdPlnRate: Double = 4.10,
    priceSource: com.example.domain.model.MarketPriceSource = com.example.domain.model.MarketPriceSource.CARDMARKET,
    priceType: CardmarketPriceType,
    priceTrend: com.example.domain.model.ItemPriceTrend? = null,
    showLanguageBadge: Boolean,
    onRowClick: () -> Unit
) {
    val pricePln = card.effectiveUnitPricePln(
        variant = CardVariant.NORMAL,
        eurPlnRate = eurPlnRate,
        priceType = priceType,
        usdPlnRate = usdPlnRate,
        priceSource = priceSource
    )
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = VaultSurface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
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
                    ArtworkPillBadge(
                        text = langBadge,
                        backgroundColor = ObsidianBg.copy(alpha = 0.68f),
                        contentColor = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                    )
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
                    modifier = Modifier.weight(1f, fill = false)
                )
                val searchCardTrend = priceTrend?.let { com.example.ui.components.formatTrendSuffix(it) }
                if (searchCardTrend != null) {
                    val (trendText, trendColor) = searchCardTrend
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
private fun SetOverviewRow(
    item: SetProgressItem,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (item.isCompleted) ProfitEmerald.copy(alpha = 0.08f) else VaultSurface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("set_row_${item.set.setId}")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    SetIconBadge(
                        set = item.set,
                        width = 100.dp,
                        height = 50.dp
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 38.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.set.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (item.targetCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = 10.dp)
                        .clip(CircleShape)
                        .background(
                            if (item.isCompleted) ProfitEmerald.copy(alpha = 0.24f) else ObsidianBg.copy(alpha = 0.72f)
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${item.progressPercent}%",
                        style = TabularNumberStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (item.isCompleted) ProfitEmerald else Color.White,
                        maxLines = 1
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
    onFilterTouchActiveChanged: (Boolean) -> Unit = {},
    onDominantColor: (Color?) -> Unit = {},
    onGridColumnsChanged: (Int) -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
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
    val isSealedOnlySet = state.totalSetCardsLoaded == 0 && state.totalSetSealedLoaded > 0
    val effectiveCategory = if (isSealedOnlySet) SetDetailCategory.SEALED else state.selectedCategory
    var cardsFiltersExpanded by remember { mutableStateOf(false) }
    var sealedFiltersExpanded by remember { mutableStateOf(false) }
    var isDetailFilterTouched by remember { mutableStateOf(false) }
    var isDetailSegmentedTouched by remember { mutableStateOf(false) }
    val hasActiveCardsFilter = state.cardsFilter != SetCardsFilter.ALL
    val hasActiveSealedFilter = state.sealedFilter != SetCardsFilter.ALL

    val renderHeaderTile: @Composable () -> Unit = {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            FloatingLiquidHeader(
                backdrop = null,
                horizontalPadding = 0.dp,
                showStatusBarScrim = false,
                bottomContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = if (hasActiveCardsFilter || cardsFiltersExpanded) 0.16f else 0.08f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .clip(CircleShape)
                                        .clickable { cardsFiltersExpanded = !cardsFiltersExpanded }
                                        .testTag("set_cards_filters_toggle")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 13.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (hasActiveCardsFilter) "Filtry · ${state.cardsFilter.label}" else "Filtry",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontSize = 12.5.sp,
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
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = if (isCustomSort) 0.16f else 0.08f),
                                        modifier = Modifier
                                            .height(36.dp)
                                            .clip(CircleShape)
                                            .clickable { sortMenuExpanded = true }
                                            .testTag("set_cards_sort_button")
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 14.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (isCustomSort) state.cardsSort.shortLabel else "Sortuj",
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
                                        SetCardsSort.entries.forEachIndexed { idx, sortOption ->
                                            val isSelected = state.cardsSort == sortOption
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = sortOption.label,
                                                        style = MaterialTheme.typography.bodyMedium.copy(
                                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                                        ),
                                                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.86f)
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
                                                modifier = Modifier.testTag("set_cards_sort_option_${sortOption.name.lowercase()}")
                                            )
                                            if (idx < SetCardsSort.entries.lastIndex) VaultMenuDivider()
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = if (hasActiveSealedFilter || sealedFiltersExpanded) 0.16f else 0.08f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .clip(CircleShape)
                                        .clickable { sealedFiltersExpanded = !sealedFiltersExpanded }
                                        .testTag("set_sealed_filters_toggle")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 13.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (hasActiveSealedFilter) "Filtry · ${state.sealedFilter.label}" else "Filtry",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontSize = 12.5.sp,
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
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = if (isCustomSealedSort) 0.16f else 0.08f),
                                        modifier = Modifier
                                            .height(36.dp)
                                            .clip(CircleShape)
                                            .clickable { sealedSortExpanded = true }
                                            .testTag("set_sealed_sort_button")
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 14.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (isCustomSealedSort) state.sealedSort.shortLabel else "Sortuj",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontSize = 12.5.sp,
                                                    fontWeight = if (isCustomSealedSort) FontWeight.SemiBold else FontWeight.Medium
                                                ),
                                                color = TextPrimary,
                                                maxLines = 1
                                            )
                                        }
                                    }

                                    LiquidDropdownMenu(
                                        expanded = sealedSortExpanded,
                                        onDismissRequest = { sealedSortExpanded = false }
                                    ) {
                                        SetSealedSort.entries.forEachIndexed { idx, sortOption ->
                                            val isSelected = state.sealedSort == sortOption
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = sortOption.label,
                                                        style = MaterialTheme.typography.bodyMedium.copy(
                                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                                        ),
                                                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.86f)
                                                    )
                                                },
                                                onClick = {
                                                    onSelectSealedSort(sortOption)
                                                    sealedSortExpanded = false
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
                                                modifier = Modifier.testTag("set_sealed_sort_option_${sortOption.name.lowercase()}")
                                            )
                                            if (idx < SetSealedSort.entries.lastIndex) VaultMenuDivider()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SetIconBadge(
                        set = selectedSet.set,
                        width = 44.dp,
                        height = 28.dp,
                        onDominantColor = onDominantColor
                    )

                    Text(
                        text = selectedSet.set.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    SettingsIconButton(
                        onClick = onNavigateToSettings,
                        modifier = Modifier.testTag("settings_button")
                    )
                }
            }

            if (effectiveCategory == SetDetailCategory.CARDS) {
                AnimatedVisibility(
                    visible = cardsFiltersExpanded,
                    enter = expandVertically(animationSpec = VaultSpringVisibility) + fadeIn(tween(160)),
                    exit = shrinkVertically(animationSpec = tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + fadeOut(tween(140))
                ) {
                    FloatingLiquidPanel(
                        backdrop = null,
                        onTouchActiveChanged = { active ->
                            isDetailFilterTouched = active
                            onFilterTouchActiveChanged(active)
                        },
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SetCardsFilter.entries.forEach { filter ->
                                SoftPillChip(
                                    label = filter.label,
                                    selected = state.cardsFilter == filter,
                                    onClick = { onSelectFilter(filter) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("set_cards_filter_${filter.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            } else {
                AnimatedVisibility(
                    visible = sealedFiltersExpanded,
                    enter = expandVertically(animationSpec = VaultSpringVisibility) + fadeIn(tween(160)),
                    exit = shrinkVertically(animationSpec = tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + fadeOut(tween(140))
                ) {
                    FloatingLiquidPanel(
                        backdrop = null,
                        onTouchActiveChanged = { active ->
                            isDetailFilterTouched = active
                            onFilterTouchActiveChanged(active)
                        },
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SetCardsFilter.entries.forEach { filter ->
                                SoftPillChip(
                                    label = filter.label,
                                    selected = state.sealedFilter == filter,
                                    onClick = { onSelectSealedFilter(filter) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("set_sealed_filter_${filter.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val detailCategories = remember { SetDetailCategory.entries }
    val currentCatIdx = detailCategories.indexOf(effectiveCategory).coerceAtLeast(0)
    androidx.compose.runtime.CompositionLocalProvider(
        com.example.ui.components.LocalBlockParentTabSwipe provides { isDetailSegmentedTouched = it }
    ) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .horizontalTabSwipeGesture(
                enabled = !isSealedOnlySet && !isDetailFilterTouched && !isDetailSegmentedTouched,
                currentIndex = currentCatIdx,
                itemCount = detailCategories.size,
                onSelectIndex = { idx -> onSelectCategory(detailCategories[idx]) }
            )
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
                if (effectiveCategory == SetDetailCategory.CARDS) {
                    if (filteredSetCards.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp)
                        ) {
                            renderHeaderTile()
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
                        }
                    } else {
                        val cardsGridState = rememberLazyGridState()
                        var cardsGridColumns by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(state.defaultGridColumns) }
                        LaunchedEffect(state.defaultGridColumns) {
                            cardsGridColumns = state.defaultGridColumns
                        }
                        ReportLazyGridScrollCollapse(
                            gridState = cardsGridState,
                            onCollapsedChanged = onScrollCollapsedChanged
                        )
                        LaunchedEffect(state.cardsSort, state.cardsFilter, selectedSet.set.setId, trimmedQuery) {
                            cardsGridState.scrollToItem(0)
                        }
                        LazyVerticalGrid(
                            state = cardsGridState,
                            columns = GridCells.Fixed(cardsGridColumns),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 0.dp,
                                bottom = 118.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .detectPinchGridColumns(cardsGridColumns) { cols ->
                                    cardsGridColumns = cols
                                    onGridColumnsChanged(cols)
                                }
                        ) {
                            item(
                                key = "set_detail_header_cards",
                                span = { androidx.compose.foundation.lazy.grid.GridItemSpan(cardsGridColumns) }
                            ) {
                                renderHeaderTile()
                            }
                            items(filteredSetCards, key = { it.card.cardId }, contentType = { "set_card" }) { item ->
                                SetChecklistCardItem(
                                    item = item,
                                    eurPlnRate = state.eurPlnRate,
                                    usdPlnRate = state.usdPlnRate,
                                    priceSource = state.priceSource,
                                    priceType = state.priceType,
                                    priceTrend = state.priceTrends[com.example.domain.model.ItemPriceTrend.key("card", item.card.cardId)],
                                    onClick = { onCardClick(item.card) }
                                )
                            }
                        }
                    }
                } else {
                    if (filteredSetSealed.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp)
                        ) {
                            renderHeaderTile()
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
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 0.dp,
                                bottom = 118.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item(
                                key = "set_detail_header_sealed",
                                span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }
                            ) {
                                renderHeaderTile()
                            }
                            items(filteredSetSealed, key = { it.sealedId }, contentType = { "set_sealed" }) { sealed ->
                                val ownedQty = state.ownedSealedById[sealed.sealedId]?.totalQuantity ?: 0
                                SetSealedGridItem(
                                    sealed = sealed,
                                    ownedQuantity = ownedQty,
                                    eurPlnRate = state.eurPlnRate,
                                    usdPlnRate = state.usdPlnRate,
                                    priceSource = state.priceSource,
                                    priceType = state.priceType,
                                    priceTrend = state.priceTrends[com.example.domain.model.ItemPriceTrend.key("sealed", sealed.sealedId)],
                                    onClick = { onSealedClick(sealed) }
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
private fun SetDetailCategorySwitcher(
    selectedCategory: SetDetailCategory,
    cardsCount: Int,
    sealedCount: Int,
    onSelectCategory: (SetDetailCategory) -> Unit
) {
    val tabs = listOf(
        SetDetailCategory.CARDS to "Karty (${Formatters.formatInt(cardsCount)})",
        SetDetailCategory.SEALED to "Produkty (${Formatters.formatInt(sealedCount)})"
    )
    LiquidSegmentedControl(
        options = tabs.map { it.second },
        selectedIndex = tabs.indexOfFirst { it.first == selectedCategory }.coerceAtLeast(0),
        onSelect = { idx -> onSelectCategory(tabs[idx].first) },
        optionTestTags = tabs.map { "set_category_${it.first.name.lowercase()}" },
        height = 38.dp
    )
}

@Composable
private fun SearchSealedResultRow(
    sealed: SealedProductEntity,
    ownedQuantity: Int,
    eurPlnRate: Double,
    usdPlnRate: Double = 4.10,
    priceSource: com.example.domain.model.MarketPriceSource = com.example.domain.model.MarketPriceSource.CARDMARKET,
    priceType: CardmarketPriceType,
    priceTrend: com.example.domain.model.ItemPriceTrend? = null,
    showLanguageBadge: Boolean,
    onRowClick: () -> Unit
) {
    val isOwned = ownedQuantity > 0
    val pricePln = sealed.effectiveUnitPricePln(
        eurPlnRate = eurPlnRate,
        priceType = priceType,
        usdPlnRate = usdPlnRate,
        priceSource = priceSource
    )
    val borderColor = if (isOwned) ProfitEmerald.copy(alpha = 0.45f) else VaultBorderSubtle
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = VaultSurface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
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
                val langBadge = sealed.languageBadgeLabel()
                if ((showLanguageBadge && langBadge != null) || isOwned) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showLanguageBadge && langBadge != null) {
                            ArtworkPillBadge(
                                text = langBadge,
                                backgroundColor = ObsidianBg.copy(alpha = 0.68f),
                                contentColor = Color.White
                            )
                        }
                        if (isOwned) {
                            ArtworkPillBadge(
                                text = "×${Formatters.formatInt(ownedQuantity)}",
                                backgroundColor = ObsidianBg.copy(alpha = 0.68f),
                                contentColor = Color.White
                            )
                        }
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
                    modifier = Modifier.weight(1f, fill = false)
                )
                val searchCardTrend = priceTrend?.let { com.example.ui.components.formatTrendSuffix(it) }
                if (searchCardTrend != null) {
                    val (trendText, trendColor) = searchCardTrend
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
private fun SetSealedGridItem(
    sealed: SealedProductEntity,
    ownedQuantity: Int = 0,
    eurPlnRate: Double = 4.30,
    usdPlnRate: Double = 4.10,
    priceSource: com.example.domain.model.MarketPriceSource = com.example.domain.model.MarketPriceSource.CARDMARKET,
    priceType: CardmarketPriceType = CardmarketPriceType.AVG,
    priceTrend: com.example.domain.model.ItemPriceTrend? = null,
    onClick: () -> Unit
) {
    val isOwned = ownedQuantity > 0
    val borderColor = if (isOwned) ProfitEmerald.copy(alpha = 0.50f) else VaultBorderSubtle
    val pricePln = sealed.effectiveUnitPricePln(eurPlnRate, priceType, usdPlnRate, priceSource)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF141414),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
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
                ArtworkPillBadge(
                    text = if (isOwned) "×${Formatters.formatInt(ownedQuantity)}" else "Brak",
                    backgroundColor = ObsidianBg.copy(alpha = 0.68f),
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                )
            }

            // Fixed 2-line title slot guarantees every Sealed tile has identical height across rows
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
                    text = if (pricePln != null) Formatters.formatPln(pricePln) else sealed.setCode,
                    style = TabularNumberStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    color = if (pricePln != null) ProfitEmerald else CyanAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                val setSealedTrend = priceTrend?.let { com.example.ui.components.formatTrendSuffix(it) }
                if (setSealedTrend != null) {
                    val (trendText, trendColor) = setSealedTrend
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
                        text = if (pricePln != null) sealed.setCode else "PRODUKT",
                        style = TabularNumberStyle.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Normal
                        ),
                        color = TextMuted,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun SetChecklistCardItem(
    item: SetCardChecklistItem,
    eurPlnRate: Double = 4.30,
    usdPlnRate: Double = 4.10,
    priceSource: com.example.domain.model.MarketPriceSource = com.example.domain.model.MarketPriceSource.CARDMARKET,
    priceType: CardmarketPriceType = CardmarketPriceType.AVG,
    priceTrend: com.example.domain.model.ItemPriceTrend? = null,
    onClick: () -> Unit
) {
    val card = item.card
    val borderColor = if (item.isOwned) ProfitEmerald.copy(alpha = 0.50f) else VaultBorderSubtle
    val rarityRaw = card.normalizedRarityBucket()
    val rarityDisplay = if (rarityRaw != "Other" && rarityRaw != "Unknown") rarityRaw else "—"
    val pricePln = card.effectiveUnitPricePlnWithFallback(
        variant = CardVariant.NORMAL,
        eurPlnRate = eurPlnRate,
        siblingVariants = item.variantCards,
        priceType = priceType,
        usdPlnRate = usdPlnRate,
        priceSource = priceSource
    ).first

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF141414),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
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
                    modifier = Modifier.fillMaxWidth()
                )
                if (!item.isOwned) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.42f))
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.hasMultiplePrints) {
                        ArtworkPillBadge(
                            text = "${Formatters.formatInt(item.variantCards.size)} war.",
                            backgroundColor = ObsidianBg.copy(alpha = 0.68f),
                            contentColor = Color.White
                        )
                    }

                    ArtworkPillBadge(
                        text = if (item.isOwned) "×${Formatters.formatInt(item.ownedQuantity)}" else "Brak",
                        backgroundColor = ObsidianBg.copy(alpha = 0.68f),
                        contentColor = Color.White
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (pricePln != null) Formatters.formatPln(pricePln) else "—",
                    style = TabularNumberStyle.copy(
                        fontSize = 10.sp,
                        fontWeight = if (pricePln != null) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = if (pricePln != null) ProfitEmerald else TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                val setCardTrend = priceTrend?.let { com.example.ui.components.formatTrendSuffix(it) }
                if (setCardTrend != null) {
                    val (trendText, trendColor) = setCardTrend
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
}

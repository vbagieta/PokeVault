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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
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
import com.example.domain.model.cardLanguage
import com.example.domain.model.displaySetCode
import com.example.domain.model.languageBadgeLabel
import com.example.domain.model.logoImageUrl
import com.example.domain.model.normalizedRarityBucket
import com.example.domain.model.thumbnailImageUrl
import com.example.ui.components.AddOrEditCardSheet
import com.example.ui.components.AmoledBlack
import com.example.ui.components.AmoledNeutralFallback
import com.example.ui.components.CardArtwork
import com.example.ui.components.CardLanguageTabRow
import com.example.ui.components.SealedArtwork
import com.example.ui.components.SetCardDetailSheet
import com.example.ui.components.SetIconBadge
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
import com.example.ui.util.SetImageColorExtractor

@Composable
fun SetsScreen(
    viewModel: SetsViewModel,
    onNavigateToSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedSet = state.selectedSet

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
                onSelectLanguage = viewModel::selectLanguage,
                onQueryChange = viewModel::updateSetsQuery,
                onSubmitSearch = viewModel::submitSearch,
                onSelectFilter = viewModel::selectSetListFilter,
                onOpenSet = viewModel::openSet,
                onAddSearchedCard = viewModel::startAddCard,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
            )
        } else {
            SetDetailBody(
                state = state,
                selectedSet = selectedSet,
                onBack = viewModel::closeSet,
                onSelectCategory = viewModel::selectDetailCategory,
                onSelectFilter = viewModel::setCardsFilter,
                onSelectSort = viewModel::setCardsSort,
                onCardClick = viewModel::openCardDetail,
                onSealedClick = viewModel::openSealedDetail,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
            )
        }
    }

    val showMultiLangUi = state.availableLanguages.size > 1
    val singleActiveLang = state.availableLanguages.singleOrNull()

    val inspectedCard = state.inspectedCard
    if (inspectedCard != null && state.cardToAdd == null && state.editingEntry == null) {
        SetCardDetailSheet(
            card = inspectedCard,
            ownedGroup = state.inspectedOwnedGroup,
            showLanguageRow = showMultiLangUi || inspectedCard.cardLanguage() != singleActiveLang,
            onDismiss = viewModel::dismissCardDetail,
            onAddCopy = { viewModel.startAddCard(inspectedCard) },
            onEditEntry = viewModel::startEditingEntry,
            onDeleteEntry = viewModel::deleteEntry
        )
    }

    val inspectedSealed = state.inspectedSealed
    if (inspectedSealed != null) {
        SetSealedDetailSheet(
            sealed = inspectedSealed,
            showLanguageRow = showMultiLangUi || CardLanguage.fromApiLanguage(inspectedSealed.language) != singleActiveLang,
            onDismiss = viewModel::dismissSealedDetail
        )
    }

    val cardToAdd = state.cardToAdd
    if (cardToAdd != null) {
        AddOrEditCardSheet(
            card = cardToAdd,
            showLanguageBadge = showMultiLangUi,
            onDismiss = viewModel::dismissAddCard,
            onConfirm = { variant, condition, qty ->
                viewModel.confirmAddCard(cardToAdd, variant, condition, qty)
            }
        )
    }

    val editing = state.editingEntry
    val inspectedForEdit = state.inspectedCard
    if (editing != null && inspectedForEdit != null) {
        AddOrEditCardSheet(
            card = inspectedForEdit,
            initialEntry = editing,
            showLanguageBadge = showMultiLangUi,
            onDismiss = { viewModel.startEditingEntry(null) },
            onConfirm = { variant, condition, qty ->
                viewModel.updateEntry(editing.id, variant, condition, qty)
            }
        )
    }
}

@Composable
private fun SetsOverviewBody(
    state: SetsUiState,
    onSelectLanguage: (CardLanguage) -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSelectFilter: (SetListFilter) -> Unit,
    onOpenSet: (String) -> Unit,
    onAddSearchedCard: (CardCatalogEntity) -> Unit,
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

    Column(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (state.availableLanguages.size > 1) {
            CardLanguageTabRow(
                selectedLanguage = state.selectedLanguage,
                onSelectLanguage = onSelectLanguage,
                testTagPrefix = "sets_lang",
                languages = state.availableLanguages
            )
        }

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
                        text = "Szukaj setu, karty lub numeru…",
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

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (canSearchAction) TextPrimary else VaultSurface,
                border = BorderStroke(1.dp, if (canSearchAction) TextPrimary else VaultBorder),
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = canSearchAction) {
                        submitUnifiedSearch()
                    }
                    .testTag("sets_search_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Szukaj setu lub karty",
                        tint = if (canSearchAction) ObsidianBg else TextMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SetListFilter.entries) { filter ->
                val count = when (filter) {
                    SetListFilter.ALL -> state.totalSetsCount
                    SetListFilter.STARTED -> state.startedSetsCount
                    SetListFilter.COMPLETED -> state.completedSetsCount
                }
                val selected = state.setListFilter == filter
                FilterChip(
                    selected = selected,
                    onClick = { onSelectFilter(filter) },
                    label = { Text("${filter.label} ($count)") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TextPrimary,
                        selectedLabelColor = ObsidianBg,
                        containerColor = VaultSurface,
                        labelColor = TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = VaultBorder,
                        selectedBorderColor = TextPrimary
                    ),
                    modifier = Modifier.testTag("sets_filter_${filter.name.lowercase()}")
                )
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

            if (state.sets.isEmpty() && state.cardSearchResults.isEmpty()) {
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
                            text = "Wpisz nazwę lub kod setu, albo nazwę lub numer karty z lokalnego katalogu.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (state.sets.isNotEmpty()) {
                        item(key = "sets_section_header") {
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
                        item(key = "cards_section_header") {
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
                        items(state.cardSearchResults, key = { "card_${it.cardId}" }) { card ->
                            SearchCardResultRow(
                                card = card,
                                showLanguageBadge = state.availableLanguages.size > 1,
                                onAddClick = { onAddSearchedCard(card) }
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
            LazyColumn(
                contentPadding = PaddingValues(bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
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
    showLanguageBadge: Boolean,
    onAddClick: () -> Unit
) {
    val thumbUrl = card.thumbnailImageUrl()
    var dominantColor by remember(card.cardId, thumbUrl) {
        mutableStateOf(thumbUrl?.let { SetImageColorExtractor.getCachedColor(it) })
    }
    val animatedGlow by animateColorAsState(
        targetValue = dominantColor ?: AmoledNeutralFallback,
        animationSpec = tween(durationMillis = 320),
        label = "search_card_glow"
    )
    val borderColor = dominantColor?.copy(alpha = 0.26f) ?: VaultBorderSubtle

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = AmoledBlack,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onAddClick() }
            .testTag("search_card_${card.cardId}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .amoledTileGradient(
                    glowColor = animatedGlow,
                    hasAccent = dominantColor != null
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CardArtwork(
                    card = card,
                    highRes = false,
                    modifier = Modifier.width(54.dp),
                    onDominantColor = { extracted ->
                        dominantColor = extracted
                    }
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = card.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${card.setName} · ${card.displayNumber}",
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = card.rarity,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        val langBadge = card.languageBadgeLabel()
                        if (showLanguageBadge && langBadge != null) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = VaultSurfaceElevated,
                                border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = langBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanAccent,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (card.hasReverse) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = VaultSurfaceElevated,
                                border = BorderStroke(1.dp, ReverseHoloViolet.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = "Reverse Holo",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ReverseHoloViolet,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }

                Icon(
                    imageVector = Icons.Filled.AddCircle,
                    contentDescription = "Dodaj kartę ${card.name}",
                    tint = CyanAccent,
                    modifier = Modifier.size(24.dp)
                )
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

    val animatedGlow by animateColorAsState(
        targetValue = dominantColor ?: AmoledNeutralFallback,
        animationSpec = tween(durationMillis = 320),
        label = "set_tile_glow"
    )

    val borderColor = when {
        item.isCompleted -> ProfitEmerald.copy(alpha = 0.60f)
        dominantColor != null -> dominantColor!!.copy(alpha = if (item.ownedUniqueCount > 0) 0.40f else 0.24f)
        item.ownedUniqueCount > 0 -> TextSecondary.copy(alpha = 0.35f)
        else -> VaultBorderSubtle
    }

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
                    hasAccent = dominantColor != null
                )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SetIconBadge(
                            set = item.set,
                            width = 64.dp,
                            height = 38.dp,
                            onDominantColor = { extracted ->
                                dominantColor = extracted
                            }
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = item.set.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (item.isCompleted) {
                            Icon(
                                imageVector = VaultIcons.CheckCircle,
                                contentDescription = "Set ukończony",
                                tint = ProfitEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = "${item.ownedUniqueCount}/${item.targetCount}",
                            style = TabularNumberStyle.copy(
                                fontSize = MaterialTheme.typography.labelLarge.fontSize,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (item.isCompleted) ProfitEmerald else TextPrimary
                        )
                    }
                }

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
    onBack: () -> Unit,
    onSelectCategory: (SetDetailCategory) -> Unit,
    onSelectFilter: (SetCardsFilter) -> Unit,
    onSelectSort: (SetCardsSort) -> Unit,
    onCardClick: (CardCatalogEntity) -> Unit,
    onSealedClick: (SealedProductEntity) -> Unit,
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
                height = 34.dp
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
                Text(
                    text = "$detailCodeLabel · Zebrano ${selectedSet.ownedUniqueCount}/${selectedSet.targetCount} (${selectedSet.progressPercent}%)",
                    style = TabularNumberStyle.copy(fontSize = 12.sp),
                    color = if (selectedSet.isCompleted) ProfitEmerald else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = VaultSurface,
            border = BorderStroke(1.dp, if (selectedSet.isCompleted) ProfitEmerald.copy(alpha = 0.5f) else VaultBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedSet.isCompleted) "Set skompletowany" else "Postęp zbierania setu",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selectedSet.isCompleted) ProfitEmerald else TextPrimary
                    )
                    Text(
                        text = "Brakuje: ${state.missingInSelectedSet}",
                        style = TabularNumberStyle.copy(fontSize = 12.sp),
                        color = TextSecondary
                    )
                }

                SetProgressBar(
                    fraction = selectedSet.progressFraction,
                    isCompleted = selectedSet.isCompleted,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        SetDetailCategorySwitcher(
            selectedCategory = state.selectedCategory,
            cardsCount = state.totalSetCardsLoaded,
            sealedCount = state.setSealedProducts.size,
            onSelectCategory = onSelectCategory
        )

        if (state.selectedCategory == SetDetailCategory.CARDS) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(SetCardsFilter.entries) { filter ->
                        val selected = state.cardsFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectFilter(filter) },
                            label = { Text(filter.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TextPrimary,
                                selectedLabelColor = ObsidianBg,
                                containerColor = VaultSurface,
                                labelColor = TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = VaultBorder,
                                selectedBorderColor = TextPrimary
                            ),
                            modifier = Modifier.testTag("set_cards_filter_${filter.name.lowercase()}")
                        )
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
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (isCustomSort) state.cardsSort.shortLabel else "Sortuj",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isCustomSort) CyanAccent else TextPrimary,
                                maxLines = 1
                            )
                            Icon(
                                imageVector = Icons.Filled.ArrowDropDown,
                                contentDescription = "Wybierz sortowanie kart",
                                tint = if (isCustomSort) CyanAccent else TextSecondary,
                                modifier = Modifier.size(18.dp)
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
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 112.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(state.setCards, key = { it.card.cardId }) { item ->
                        SetChecklistCardItem(
                            item = item,
                            onClick = { onCardClick(item.card) }
                        )
                    }
                }
            }
        } else {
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
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 112.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(state.setSealedProducts, key = { it.sealedId }) { sealed ->
                        SetSealedGridItem(
                            sealed = sealed,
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
private fun SetSealedGridItem(
    sealed: SealedProductEntity,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = VaultSurface,
        border = BorderStroke(1.dp, VaultBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .testTag("set_sealed_${sealed.sealedId}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SealedArtwork(
                sealed = sealed,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = sealed.name,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sealed.setCode,
                style = TabularNumberStyle.copy(fontSize = 11.sp),
                color = CyanAccent,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetSealedDetailSheet(
    sealed: SealedProductEntity,
    showLanguageRow: Boolean,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianBg,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = sealed.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("sealed_detail_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Clear,
                        contentDescription = "Zamknij",
                        tint = TextSecondary
                    )
                }
            }

            SealedArtwork(
                sealed = sealed,
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .align(Alignment.CenterHorizontally)
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = VaultSurface,
                border = BorderStroke(1.dp, VaultBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Set", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text(
                            text = sealed.setName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider(color = VaultBorder.copy(alpha = 0.55f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Kod setu", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text(
                            text = sealed.setCode,
                            style = TabularNumberStyle,
                            color = CyanAccent
                        )
                    }
                    if (showLanguageRow) {
                        HorizontalDivider(color = VaultBorder.copy(alpha = 0.55f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Język", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Text(
                                text = CardLanguage.fromApiLanguage(sealed.language).labelPl,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetChecklistCardItem(
    item: SetCardChecklistItem,
    onClick: () -> Unit
) {
    val card = item.card
    val borderColor = if (item.isOwned) ProfitEmerald.copy(alpha = 0.7f) else VaultBorder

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
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                CardArtwork(
                    card = card,
                    highRes = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (item.isOwned) 1f else 0.56f)
                )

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

            Text(
                text = card.name,
                style = MaterialTheme.typography.labelMedium,
                color = if (item.isOwned) TextPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = card.displayNumber,
                style = TabularNumberStyle.copy(fontSize = 10.sp),
                color = if (item.isOwned) CyanAccent else TextMuted,
                maxLines = 1
            )

            val rarityText = card.normalizedRarityBucket()
            if (rarityText != "Other" && rarityText != "Unknown") {
                Text(
                    text = rarityText,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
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

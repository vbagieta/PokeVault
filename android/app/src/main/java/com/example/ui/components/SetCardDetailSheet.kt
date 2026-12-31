package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionItemEntity
import com.example.data.local.SealedCollectionItemEntity
import com.example.data.local.SealedProductEntity
import com.example.domain.model.CardCondition
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardVariant
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.GroupedCollectionCard
import com.example.domain.model.GroupedCollectionSealed
import com.example.domain.model.availableVariants
import com.example.domain.model.cardLanguage
import com.example.domain.model.effectiveApiCardId
import com.example.domain.model.effectiveApiSetId
import com.example.domain.model.effectiveMarketPriceEur
import com.example.domain.model.effectiveTcgplayerPriceUsd
import com.example.domain.model.effectiveUnitPricePln
import com.example.domain.model.effectiveUnitPricePlnWithFallback
import com.example.domain.model.hasManualPriceOverride
import com.example.domain.model.highResImageUrl
import com.example.domain.model.normalizedRarityBucket
import com.example.domain.model.printVariantLabel
import com.example.domain.model.resolveEffectivePriceSource
import com.example.domain.model.sortedPrintVariants
import com.example.domain.model.thumbnailImageUrl
import com.example.ui.theme.AmberNotice
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.LossCoral
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.ProfitEmeraldBg
import com.example.ui.theme.ReverseHoloViolet
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VaultBorder
import com.example.ui.theme.VaultBorderSubtle
import com.example.ui.theme.VaultIcons
import com.example.ui.theme.VaultSeparator
import com.example.ui.theme.VaultSurface
import com.example.ui.theme.VaultSurfaceElevated
import com.example.ui.theme.VaultSurfaceHighest
import com.example.ui.util.Formatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SetCardDetailSheet(
    card: CardCatalogEntity,
    variantCards: List<CardCatalogEntity> = listOf(card),
    ownedGroup: GroupedCollectionCard?,
    eurPlnRate: Double = 4.30,
    priceType: CardmarketPriceType = CardmarketPriceType.AVG,
    showLanguageRow: Boolean = true,
    onDismiss: () -> Unit,
    onConfirmAdd: (card: CardCatalogEntity, variant: CardVariant, condition: CardCondition, quantity: Int, purchasePricePln: Double) -> Unit,
    onConfirmEdit: (entryId: Long, variant: CardVariant, condition: CardCondition, quantity: Int, purchasePricePln: Double) -> Unit,
    onRefreshPrice: ((CardCatalogEntity) -> Unit)? = null,
    onSetManualPrice: ((cardId: String, pricePln: Double?) -> Unit)? = null,
    onEditCustom: (() -> Unit)? = null,
    onDeleteEntry: (Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val orderedPrintVariants = remember(card, variantCards) {
        val pool = if (variantCards.any { it.cardId == card.cardId }) variantCards else (listOf(card) + variantCards)
        pool.distinctBy { it.cardId }.sortedPrintVariants()
    }
    val basePrintName = orderedPrintVariants.firstOrNull()?.name ?: card.name
    val printByCardId = remember(orderedPrintVariants) {
        orderedPrintVariants.associateBy { it.cardId }
    }
    var activeCardId by remember(card.cardId) {
        mutableStateOf(card.cardId)
    }
    val activeCard = printByCardId[activeCardId] ?: card
    var showManualPriceDialog by remember { mutableStateOf(false) }

    val normalizedRarity = activeCard.normalizedRarityBucket()
    val variants = activeCard.availableVariants()

    val context = androidx.compose.ui.platform.LocalContext.current
    var editingEntry by remember(card.cardId) { mutableStateOf<CollectionItemEntity?>(null) }
    var entryToDelete by remember(card.cardId) { mutableStateOf<CollectionItemEntity?>(null) }
    var selectedVariant by remember(activeCard.cardId) {
        mutableStateOf(variants.firstOrNull() ?: CardVariant.NORMAL)
    }
    var selectedCondition by remember(card.cardId) {
        mutableStateOf(CardCondition.NM)
    }
    var quantity by remember(card.cardId) { mutableIntStateOf(1) }
    var purchasePriceInput by remember(card.cardId) { mutableStateOf("") }

    LaunchedEffect(activeCard.cardId) {
        if (editingEntry == null && selectedVariant !in variants) {
            selectedVariant = variants.firstOrNull() ?: CardVariant.NORMAL
        }
    }

    val predictiveBackProgress = remember { Animatable(0f) }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        val dialogWindow = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        LaunchedEffect(dialogWindow) {
            dialogWindow?.setDimAmount(0f)
        }
        PredictiveBackHandler { progressFlow ->
            try {
                progressFlow.collect { backEvent ->
                    predictiveBackProgress.snapTo(backEvent.progress.coerceIn(0f, 1f))
                }
                predictiveBackProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                )
                onDismiss()
            } catch (_: CancellationException) {
                predictiveBackProgress.animateTo(0f, tween(160))
            }
        }
        val sheetBackdrop = rememberLayerBackdrop()
        var sheetLayerCoords by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
        val sheetBackdropRef = remember(sheetBackdrop) {
            ScreenBackdropRef(
                layerBackdrop = sheetBackdrop,
                rootCoordsProvider = { sheetLayerCoords }
            )
        }
        CompositionLocalProvider(
            LocalOverscrollFactory provides null,
            LocalScreenBackdrop provides sheetBackdropRef
        ) {
            val scrollState = rememberScrollState()
            val hiResState by com.example.data.remote.HiResImageManager.state.collectAsState()
            val activeHiResUri = hiResState.cardFileUris[activeCard.cardId]
            val previewImageUri = activeHiResUri
                ?: activeCard.highResImageUrl()?.takeIf { it.isNotBlank() }
                ?: activeCard.thumbnailImageUrl()?.takeIf { it.isNotBlank() }
                ?: activeCard.imageUrl?.takeIf { it.isNotBlank() }
            val glowSourceUri = activeHiResUri ?: activeCard.imageUrl
            val extractedCardGlow = rememberArtworkGlowColor(
                cacheKey = "card_glow_${activeCard.cardId}",
                imageUri = glowSourceUri
            )
            var dominantCardGlow by remember(activeCard.cardId) { mutableStateOf<Color?>(null) }
            val glowColor by androidx.compose.animation.animateColorAsState(
                targetValue = dominantCardGlow ?: extractedCardGlow,
                animationSpec = tween(durationMillis = 320),
                label = "card_hero_glow"
            )
            val heroView = androidx.compose.ui.platform.LocalView.current
            val heroDensity = androidx.compose.ui.platform.LocalDensity.current
            val collapseRangePx = with(heroDensity) { 360.dp.toPx() }
            var showFullscreenHiRes by remember(activeCard.cardId) { mutableStateOf(false) }
            var showHiResTapTutorial by remember(card.cardId) { mutableStateOf(false) }
            var entryHintStep by remember(card.cardId) { mutableStateOf(InstanceHintStep.Hidden) }
            var lastCardHintStep by remember(card.cardId) { mutableStateOf(InstanceHintStep.TapToEdit) }
            if (entryHintStep != InstanceHintStep.Hidden) {
                lastCardHintStep = entryHintStep
            }
            var isFirstEntryFullyVisible by remember(card.cardId) { mutableStateOf(false) }
            LaunchedEffect(previewImageUri) {
                if (previewImageUri != null) {
                    val hintPrefs = context.getSharedPreferences(com.example.data.local.VaultHintKeys.PREFS_NAME, android.content.Context.MODE_PRIVATE)
                    if (!hintPrefs.getBoolean(com.example.data.local.VaultHintKeys.HIRES_TAP_HINT_SHOWN, false)) {
                        hintPrefs.edit().putBoolean(com.example.data.local.VaultHintKeys.HIRES_TAP_HINT_SHOWN, true).apply()
                        showHiResTapTutorial = true
                    }
                }
            }
            LaunchedEffect(showHiResTapTutorial) {
                if (showHiResTapTutorial) {
                    delay(2700L)
                    showHiResTapTutorial = false
                }
            }
            val hasOwnedEntries = ownedGroup != null && ownedGroup.entries.isNotEmpty()
            LaunchedEffect(hasOwnedEntries, isFirstEntryFullyVisible) {
                if (hasOwnedEntries && isFirstEntryFullyVisible) {
                    val hintPrefs = context.getSharedPreferences(com.example.data.local.VaultHintKeys.PREFS_NAME, android.content.Context.MODE_PRIVATE)
                    if (!hintPrefs.getBoolean(com.example.data.local.VaultHintKeys.EDIT_ENTRY_HINT_SHOWN, false)) {
                        hintPrefs.edit()
                            .putBoolean(com.example.data.local.VaultHintKeys.EDIT_ENTRY_HINT_SHOWN, true)
                            .putBoolean(com.example.data.local.VaultHintKeys.SWIPE_DELETE_HINT_SHOWN, true)
                            .apply()
                        entryHintStep = InstanceHintStep.TapToEdit
                    }
                }
            }
            LaunchedEffect(entryHintStep) {
                when (entryHintStep) {
                    InstanceHintStep.TapToEdit -> {
                        delay(2500L)
                        if (entryHintStep == InstanceHintStep.TapToEdit) entryHintStep = InstanceHintStep.SwipeToDelete
                    }
                    InstanceHintStep.SwipeToDelete -> {
                        delay(2400L)
                        if (entryHintStep == InstanceHintStep.SwipeToDelete) entryHintStep = InstanceHintStep.Hidden
                    }
                    InstanceHintStep.Hidden -> Unit
                }
            }
            // Cancel hints immediately when user starts scrolling
            LaunchedEffect(scrollState.isScrollInProgress) {
                if (scrollState.isScrollInProgress) {
                    if (showHiResTapTutorial) showHiResTapTutorial = false
                    if (entryHintStep != InstanceHintStep.Hidden) entryHintStep = InstanceHintStep.Hidden
                }
            }
            val cardHintPulse = rememberHintPulseAlpha(active = showHiResTapTutorial && previewImageUri != null)
            val cardHintBorderAlpha by animateFloatAsState(
                targetValue = if (showHiResTapTutorial && previewImageUri != null) cardHintPulse else 0f,
                animationSpec = tween(durationMillis = 250),
                label = "cardHintBorderAlpha"
            )
            val entryHintPulse = rememberHintPulseAlpha(active = entryHintStep != InstanceHintStep.Hidden)
            val entryHintBorderAlpha by animateFloatAsState(
                targetValue = if (entryHintStep != InstanceHintStep.Hidden) entryHintPulse else 0f,
                animationSpec = tween(durationMillis = 250),
                label = "entryHintBorderAlpha"
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = predictiveBackProgress.value
                        translationX = p * size.width
                        shape = RoundedCornerShape((p * 24f).dp)
                        clip = p > 0f
                    }
                    .onGloballyPositioned { sheetLayerCoords = it }
                    .background(ObsidianBg)
            ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(sheetBackdrop)
                    .background(ObsidianBg)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 18.dp)
                    .statusBarsPadding()
                    .padding(top = 6.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Hero: centered enlarged card with dynamic color glow behind it
                val cardTapInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val cardLangTag = activeCard.cardLanguage().shortBadge.ifBlank { "EN" }
                val hasDisplaySetName = activeCard.setName.isNotBlank() &&
                    !activeCard.setName.equals("Custom", ignoreCase = true)
                val setAndLangLine = if (hasDisplaySetName) {
                    "${activeCard.setName} · $cardLangTag"
                } else {
                    cardLangTag
                }
                val cleanRarity = normalizedRarity.trim().takeIf {
                    it.isNotEmpty() && !it.equals("Custom", ignoreCase = true) && !it.equals("Inne", ignoreCase = true) && !it.equals("Brak", ignoreCase = true)
                }
                val cleanNum = activeCard.displayNumber.trim().takeIf { it.isNotEmpty() && it != "—" }
                val rarityAndNumLine = listOfNotNull(cleanRarity, cleanNum).joinToString(" · ")

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 6.dp)
                            .graphicsLayer {
                                val scrollPx = scrollState.value.toFloat()
                                val collapse = (scrollPx / collapseRangePx).coerceIn(0f, 1f)
                                val scale = (1f - collapse).coerceAtLeast(0f)
                                scaleX = scale
                                scaleY = scale
                                translationY = scrollPx * 0.45f
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .border(
                                        width = 1.25.dp,
                                        color = Color.White.copy(alpha = cardHintBorderAlpha),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .padding(6.dp)
                                    .width(196.dp)
                                    .clickable(
                                        interactionSource = cardTapInteraction,
                                        indication = null
                                    ) {
                                        showHiResTapTutorial = false
                                        showFullscreenHiRes = true
                                    }
                            ) {
                                CardArtwork(
                                    card = activeCard,
                                    highRes = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    onDominantColor = { color ->
                                        if (color != null) {
                                            dominantCardGlow = color
                                        }
                                    }
                                )
                                val scope = rememberCoroutineScope()
                                val cardCustomImagePicker = androidx.activity.compose.rememberLauncherForActivityResult(
                                    contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()
                                ) { uri ->
                                    if (uri != null) {
                                        scope.launch {
                                            val saved = com.example.data.remote.HiResImageManager.saveCustomImage(
                                                context = context,
                                                itemId = activeCard.cardId,
                                                isSealed = false,
                                                sourceUri = uri
                                            )
                                            if (saved == null) {
                                                android.widget.Toast.makeText(
                                                    context,
                                                    "Nie udało się zapisać zdjęcia.",
                                                    android.widget.Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }
                                }
                                if (showFullscreenHiRes) {
                                    val rawRarity = activeCard.rarity.trim().lowercase()
                                    val showHoloShimmer = rawRarity !in setOf("common", "c", "uncommon", "u")
                                    FullscreenHiResImageDialog(
                                        imageUri = previewImageUri,
                                        contentDescription = activeCard.name,
                                        isSealed = false,
                                        isJapanese = activeCard.cardLanguage() == CardLanguage.JAPANESE,
                                        hasHoloEffect = showHoloShimmer,
                                        onDeleteHiRes = if (activeHiResUri != null) {
                                            {
                                                showFullscreenHiRes = false
                                                scope.launch {
                                                    com.example.data.remote.HiResImageManager.deleteItem(
                                                        context = context,
                                                        itemId = activeCard.cardId,
                                                        isSealed = false
                                                    )
                                                }
                                            }
                                        } else {
                                            null
                                        },
                                        onAddCustomImage = {
                                            cardCustomImagePicker.launch("image/*")
                                        },
                                        onDismiss = { showFullscreenHiRes = false }
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = showHiResTapTutorial && previewImageUri != null,
                                enter = fadeIn(tween(200)) + expandVertically(tween(240, easing = FastOutSlowInEasing)),
                                exit = fadeOut(tween(200)) + shrinkVertically(tween(260, easing = FastOutSlowInEasing))
                            ) {
                                Text(
                                    text = "Dotknij, aby powiększyć kartę",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .padding(top = HintTextBorderSpacing)
                                )
                            }
                        }
                    }

                    Text(
                        text = activeCard.name,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 21.sp,
                            lineHeight = 25.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = TextPrimary,
                        textAlign = TextAlign.Start,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 20.dp)
                    )
                    Text(
                        text = setAndLangLine,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = TextSecondary,
                        textAlign = TextAlign.Start,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (rarityAndNumLine.isNotEmpty()) {
                        Text(
                            text = rarityAndNumLine,
                            style = TabularNumberStyle.copy(
                                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                fontWeight = FontWeight.Medium
                            ),
                            color = TextMuted,
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

            if (orderedPrintVariants.size > 1 && editingEntry == null) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = "Rodzaj karty (${orderedPrintVariants.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        orderedPrintVariants.forEachIndexed { idx, printCard ->
                            val selected = activeCard.cardId == printCard.cardId
                            InlineOptionChip(
                                label = printCard.printVariantLabel(basePrintName),
                                selected = selected,
                                onClick = { activeCardId = printCard.cardId },
                                modifier = Modifier.testTag("detail_print_variant_$idx")
                            )
                        }
                    }
                }
            }

            // Pricing Card (Cardmarket / TCGplayer + per-item selector + Manual Price Override + sibling variant fallback)
            val detailCtx = LocalContext.current
            val detailRepo = remember(detailCtx) {
                (detailCtx.applicationContext as? com.example.PokeVaultApp)?.container?.repository
            }
            val detailPrefs by remember(detailRepo) {
                detailRepo?.prefsFlow ?: kotlinx.coroutines.flow.flowOf(com.example.data.local.VaultPrefsSnapshot())
            }.collectAsState(initial = com.example.data.local.VaultPrefsSnapshot())
            val detailScope = rememberCoroutineScope()
            val usdPlnRate = detailPrefs.usdPlnRate
            val globalPriceSource = com.example.domain.model.MarketPriceSource.fromRaw(detailPrefs.priceSourceMode)
            var optimisticCardPriceSource by remember(activeCard.cardId, activeCard.preferredPriceSource) {
                mutableStateOf(activeCard.preferredPriceSource)
            }
            val displayCard = remember(activeCard, optimisticCardPriceSource) {
                if (optimisticCardPriceSource == activeCard.preferredPriceSource) {
                    activeCard
                } else {
                    activeCard.copy(preferredPriceSource = optimisticCardPriceSource)
                }
            }
            LaunchedEffect(activeCard.cardId, activeCard.tcgplayerProductId) {
                if (detailRepo != null && (activeCard.tcgplayerProductId ?: 0L) > 0L) {
                    detailRepo.ensureCardTcgplayerPriceLoaded(activeCard.cardId)
                }
            }
            val activePriceSource = displayCard.resolveEffectivePriceSource(
                globalSource = globalPriceSource,
                variant = selectedVariant,
                priceType = priceType
            )
            val normalEur = displayCard.effectiveMarketPriceEur(CardVariant.NORMAL, priceType)
            val normalUsd = displayCard.effectiveTcgplayerPriceUsd(CardVariant.NORMAL, priceType)
            val (effectivePln, isFallbackPrice) = displayCard.effectiveUnitPricePlnWithFallback(
                variant = selectedVariant,
                eurPlnRate = eurPlnRate,
                siblingVariants = orderedPrintVariants,
                priceType = priceType,
                usdPlnRate = usdPlnRate,
                priceSource = globalPriceSource
            )
            val isManualOverride = displayCard.hasManualPriceOverride()
            val hasCmId = (displayCard.cardmarketProductId ?: 0L) > 0L
            val hasTcgId = (displayCard.tcgplayerProductId ?: 0L) > 0L
            var pricingExpanded by remember(card.cardId) { mutableStateOf(false) }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = VaultSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pricingExpanded = !pricingExpanded }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                isManualOverride -> "Wycena (ręczna)"
                                isFallbackPrice -> "Wycena (podstawowa)"
                                else -> "Wycena"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isManualOverride) AmberNotice else TextSecondary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!pricingExpanded && !isManualOverride && effectivePln != null) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = VaultSurfaceHighest
                                ) {
                                    Text(
                                        text = if (activePriceSource == com.example.domain.model.MarketPriceSource.TCGPLAYER) "TCG" else "CM",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = TextSecondary,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (effectivePln != null) Formatters.formatPln(effectivePln) else "Brak ceny",
                                style = TabularNumberStyle.copy(
                                    fontSize = MaterialTheme.typography.titleMedium.fontSize,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (effectivePln != null) ProfitEmerald else TextMuted,
                                maxLines = 1,
                                softWrap = false
                            )
                            Icon(
                                imageVector = if (pricingExpanded) VaultIcons.ExpandLess else VaultIcons.ExpandMore,
                                contentDescription = if (pricingExpanded) "Zwiń wycenę" else "Rozwiń wycenę",
                                tint = if (pricingExpanded) TextPrimary else TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = pricingExpanded,
                        enter = androidx.compose.animation.expandVertically(VaultSpringVisibility) + fadeIn(tween(160)),
                        exit = androidx.compose.animation.shrinkVertically(tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + fadeOut(tween(140))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (hasCmId && hasTcgId && detailRepo != null) {
                                val sourceOptions = com.example.domain.model.MarketPriceSource.entries
                                com.example.ui.components.LiquidSegmentedControl(
                                    options = sourceOptions.map { it.label },
                                    selectedIndex = sourceOptions.indexOf(activePriceSource).coerceAtLeast(0),
                                    onSelect = { idx ->
                                        val chosen = sourceOptions[idx]
                                        optimisticCardPriceSource = chosen.name
                                        detailScope.launch {
                                            detailRepo.setCardPreferredPriceSource(activeCard.cardId, chosen)
                                        }
                                    },
                                    height = 34.dp
                                )
                            }

                            if (isManualOverride) {
                                val refPln = if (activePriceSource == com.example.domain.model.MarketPriceSource.TCGPLAYER) {
                                    normalUsd?.times(usdPlnRate)
                                } else {
                                    normalEur?.times(eurPlnRate)
                                }
                                if (refPln != null && refPln > 0.0) {
                                    Text(
                                        text = "Rynkowa ${activePriceSource.label}: ${Formatters.formatPln(refPln)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted,
                                        modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val cmProductId = activeCard.cardmarketProductId?.takeIf { it > 0L }
                                val tcgProductId = activeCard.tcgplayerProductId?.takeIf { it > 0L }
                                val showTcgLink = (activePriceSource == com.example.domain.model.MarketPriceSource.TCGPLAYER && tcgProductId != null) ||
                                    (cmProductId == null && tcgProductId != null)
                                if (showTcgLink && tcgProductId != null) {
                                    val context = LocalContext.current
                                    OutlinedButton(
                                        onClick = {
                                            val url = "https://www.tcgplayer.com/product/$tcgProductId"
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                            }
                                        },
                                        border = null,
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = VaultSurfaceHighest,
                                            contentColor = Color.White
                                        ),
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .testTag("card_open_tcgplayer_button")
                                    ) {
                                        Text(
                                            text = "TCGplayer",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                } else if (cmProductId != null) {
                                    val context = LocalContext.current
                                    OutlinedButton(
                                        onClick = {
                                            val url = "https://www.cardmarket.com/en/Pokemon/Products?idProduct=$cmProductId"
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                            }
                                        },
                                        border = null,
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = VaultSurfaceHighest,
                                            contentColor = Color.White
                                        ),
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .testTag("card_open_cardmarket_button")
                                    ) {
                                        Text(
                                            text = "Cardmarket",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                if (onSetManualPrice != null) {
                                    OutlinedButton(
                                        onClick = { showManualPriceDialog = true },
                                        border = null,
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = VaultSurfaceHighest,
                                            contentColor = TextPrimary
                                        ),
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .testTag("card_override_price_button")
                                    ) {
                                        Text(
                                            text = if (isManualOverride) "Zmień cenę" else "Nadpisz cenę",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (onEditCustom != null) {
                                    OutlinedButton(
                                        onClick = onEditCustom,
                                        border = null,
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = VaultSurfaceHighest,
                                            contentColor = TextPrimary
                                        ),
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                    ) {
                                        Text(
                                            text = "Edytuj",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                            color = TextPrimary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val isHoloSelected = selectedVariant == CardVariant.HOLO ||
                selectedVariant == CardVariant.REVERSE_HOLO ||
                selectedVariant == CardVariant.FIRST_EDITION
            val cardMarketAvgPln = if (activePriceSource == com.example.domain.model.MarketPriceSource.TCGPLAYER) {
                activeCard.tcgMarketUsd
                    ?.takeIf { it > 0.0 }
                    ?.times(usdPlnRate)
            } else {
                activeCard.avg7Eur
                    ?.takeIf { it > 0.0 }
                    ?.times(eurPlnRate)
            }
            val cardMarketLowPln: Double? = null
            val cardMarketAvgHoloPln = if (activePriceSource == com.example.domain.model.MarketPriceSource.TCGPLAYER) {
                activeCard.tcgMarketHoloUsd
                    ?.takeIf { it > 0.0 }
                    ?.times(usdPlnRate)
            } else {
                activeCard.avgHoloEur
                    ?.takeIf { it > 0.0 }
                    ?.times(eurPlnRate)
            }
            val cardMarketLowHoloPln: Double? = null
            ItemPriceHistoryDropdown(
                itemType = "card",
                itemId = activeCard.cardId,
                currentPricePln = effectivePln,
                marketAvgPricePln = cardMarketAvgPln,
                marketLowPricePln = cardMarketLowPln,
                marketAvgHoloPricePln = cardMarketAvgHoloPln,
                marketLowHoloPricePln = cardMarketLowHoloPln,
                isHoloVariant = isHoloSelected,
                manualPricePln = activeCard.manualPricePln?.takeIf { it > 0.0 },
                priceType = priceType,
                eurPlnRate = eurPlnRate,
                priceSource = activePriceSource.name,
                rememberExpandedKey = card.cardId
            )

            // Inline Add / Edit Collection Form (unified inside the same sheet)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = VaultSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (editingEntry != null) "Edytuj egzemplarz" else "Dodaj do kolekcji",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (editingEntry != null) CyanAccent else TextPrimary
                        )
                        if (editingEntry != null) {
                            Text(
                                text = "Anuluj",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextMuted,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        editingEntry = null
                                        selectedVariant = variants.firstOrNull() ?: CardVariant.NORMAL
                                        selectedCondition = CardCondition.NM
                                        quantity = 1
                                        purchasePriceInput = ""
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    // Variant & Condition dropdown buttons in one compact row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        var variantMenuExpanded by remember { mutableStateOf(false) }
                        val hasMultipleVariants = variants.size > 1
                        Box(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = VaultSurfaceHighest,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .then(
                                        if (hasMultipleVariants) Modifier.clickable { variantMenuExpanded = true } else Modifier
                                    )
                                    .testTag("variant_dropdown_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = selectedVariant.labelPl,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (selectedVariant == CardVariant.REVERSE_HOLO) ReverseHoloViolet else TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (hasMultipleVariants) {
                                        Icon(
                                            imageVector = Icons.Filled.KeyboardArrowDown,
                                            contentDescription = "Wybierz wariant",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            if (hasMultipleVariants) {
                                LiquidDropdownMenu(
                                    expanded = variantMenuExpanded,
                                    onDismissRequest = { variantMenuExpanded = false }
                                ) {
                                    variants.forEachIndexed { idx, variant ->
                                        val isChosen = selectedVariant == variant
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = variant.labelPl,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontWeight = if (isChosen) FontWeight.SemiBold else FontWeight.Normal
                                                    ),
                                                    color = when {
                                                        isChosen && variant == CardVariant.REVERSE_HOLO -> ReverseHoloViolet
                                                        isChosen -> Color.White
                                                        else -> TextSecondary
                                                    }
                                                )
                                            },
                                            onClick = {
                                                selectedVariant = variant
                                                variantMenuExpanded = false
                                            },
                                            modifier = Modifier.testTag("variant_chip_${variant.name.lowercase()}")
                                        )
                                        if (idx < variants.lastIndex) VaultMenuDivider()
                                    }
                                }
                            }
                        }

                        var conditionMenuExpanded by remember { mutableStateOf(false) }
                        Box(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = VaultSurfaceHighest,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { conditionMenuExpanded = true }
                                    .testTag("condition_dropdown_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = selectedCondition.label,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = "Wybierz stan",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            LiquidDropdownMenu(
                                expanded = conditionMenuExpanded,
                                onDismissRequest = { conditionMenuExpanded = false }
                            ) {
                                CardCondition.entries.forEachIndexed { idx, condition ->
                                    val isChosen = selectedCondition == condition
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = condition.label,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = if (isChosen) FontWeight.SemiBold else FontWeight.Normal
                                                ),
                                                color = if (isChosen) Color.White else TextSecondary
                                            )
                                        },
                                        onClick = {
                                            selectedCondition = condition
                                            conditionMenuExpanded = false
                                        },
                                        modifier = Modifier.testTag("condition_chip_${condition.name.lowercase()}")
                                    )
                                    if (idx < CardCondition.entries.lastIndex) VaultMenuDivider()
                                }
                            }
                        }
                    }

                    // Quantity + Purchase Price in one compact row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = VaultSurfaceHighest,
                            modifier = Modifier.height(52.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(horizontal = 2.dp)
                            ) {
                                IconButton(
                                    onClick = { if (quantity > 1) quantity-- },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Text(
                                        text = "−",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (quantity > 1) TextPrimary else TextMuted
                                    )
                                }
                                Text(
                                    text = "$quantity",
                                    style = TabularNumberStyle.copy(
                                        fontSize = MaterialTheme.typography.titleMedium.fontSize,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = TextPrimary,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                                IconButton(
                                    onClick = { if (quantity < 99) quantity++ },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = "Zwiększ ilość",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = purchasePriceInput,
                            onValueChange = { raw ->
                                val sanitized = raw.replace(',', '.')
                                if (sanitized.isEmpty() || sanitized.matches(Regex("^\\d{0,7}(\\.\\d{0,2})?$"))) {
                                    purchasePriceInput = sanitized
                                }
                            },
                            placeholder = {
                                Text(
                                    text = "Zakup (zł)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                    maxLines = 1
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.White.copy(alpha = 0.28f),
                                unfocusedBorderColor = Color.Transparent,
                                focusedContainerColor = VaultSurfaceHighest,
                                unfocusedContainerColor = VaultSurfaceHighest,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                cursorColor = TextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                        )
                    }

                    Button(
                        onClick = {
                            val parsedPrice = purchasePriceInput.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                            val currentEdit = editingEntry
                            if (currentEdit != null) {
                                onConfirmEdit(
                                    currentEdit.id,
                                    selectedVariant,
                                    selectedCondition,
                                    quantity,
                                    parsedPrice
                                )
                                android.widget.Toast.makeText(
                                    context,
                                    "Zapisano zmiany (×${Formatters.formatInt(quantity)})",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                editingEntry = null
                                quantity = 1
                                purchasePriceInput = ""
                            } else {
                                onConfirmAdd(
                                    activeCard,
                                    selectedVariant,
                                    selectedCondition,
                                    quantity,
                                    parsedPrice
                                )
                                android.widget.Toast.makeText(
                                    context,
                                    "Dodano do kolekcji (×${Formatters.formatInt(quantity)})",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                quantity = 1
                                purchasePriceInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TextPrimary,
                            contentColor = ObsidianBg
                        ),
                        shape = CircleShape,
                        contentPadding = PaddingValues(vertical = 11.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("set_card_add_button")
                    ) {
                        Icon(
                            imageVector = if (editingEntry != null) Icons.Filled.Edit else Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (editingEntry != null) "Zapisz zmiany" else "Dodaj do kolekcji",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }

            if (ownedGroup != null && ownedGroup.entries.isNotEmpty()) {
                HorizontalDivider(color = VaultBorder)

                Text(
                    text = "Twoje egzemplarze (${Formatters.formatInt(ownedGroup.totalQuantity)})",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )

                val cardPeekOffsetPx = rememberSwipeDeleteHintOffset(trigger = entryHintStep == InstanceHintStep.SwipeToDelete)
                ownedGroup.entries.forEachIndexed { entryIdx, detail ->
                    val entry = detail.item
                    val variant = runCatching { CardVariant.valueOf(entry.variant) }.getOrDefault(CardVariant.NORMAL)
                    val entryPrintLabel = if (orderedPrintVariants.size > 1) {
                        printByCardId[entry.cardId]?.printVariantLabel(basePrintName)
                    } else {
                        null
                    }
                    val entryTitle = buildString {
                        if (!entryPrintLabel.isNullOrBlank()) {
                            append(entryPrintLabel)
                            append(" · ")
                        }
                        append("${variant.labelPl} · ${entry.condition} · ×${Formatters.formatInt(entry.quantity)}")
                    }
                    val isBeingEdited = editingEntry?.id == entry.id
                    val highlightEditEntry = entryIdx == 0 && entryHintStep != InstanceHintStep.Hidden
                    val enterEditMode: () -> Unit = {
                        entryHintStep = InstanceHintStep.Hidden
                        editingEntry = entry
                        activeCardId = entry.cardId
                        selectedVariant = variant
                        selectedCondition = runCatching { CardCondition.valueOf(entry.condition) }
                            .getOrDefault(CardCondition.NM)
                        quantity = entry.quantity.coerceIn(1, 99)
                        purchasePriceInput = if (entry.purchasePricePln > 0.0) {
                            String.format(java.util.Locale.US, "%.2f", entry.purchasePricePln)
                        } else {
                            ""
                        }
                    }
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { target ->
                            if (target == SwipeToDismissBoxValue.EndToStart) {
                                entryToDelete = entry
                                false
                            } else {
                                true
                            }
                        }
                    )
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (entryIdx == 0) {
                            AnimatedVisibility(
                                visible = entryHintStep != InstanceHintStep.Hidden,
                                enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                    expandVertically(tween(260, easing = FastOutSlowInEasing)),
                                exit = fadeOut(tween(220, easing = FastOutSlowInEasing)) +
                                    shrinkVertically(tween(280, easing = FastOutSlowInEasing))
                            ) {
                                AnimatedContent(
                                    targetState = lastCardHintStep,
                                    transitionSpec = {
                                        (fadeIn(tween(220, easing = FastOutSlowInEasing)) togetherWith
                                            fadeOut(tween(180, easing = FastOutSlowInEasing)))
                                            .using(SizeTransform(clip = false))
                                    },
                                    label = "card_entry_hint_text"
                                ) { step ->
                                    Text(
                                        text = if (step == InstanceHintStep.SwipeToDelete) {
                                            "Przesuń, aby usunąć"
                                        } else {
                                            "Dotknij, aby edytować"
                                        },
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = Color.White,
                                        textAlign = TextAlign.Start,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = HintTextBorderSpacing)
                                    )
                                }
                            }
                        }
                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = false,
                        enableDismissFromEndToStart = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (entryIdx == 0) {
                                    Modifier.onGloballyPositioned { coords ->
                                        val rect = coords.boundsInWindow()
                                        val fullyVisible = rect.height > 0f &&
                                            rect.top >= 0f &&
                                            rect.bottom <= heroView.height.toFloat()
                                        if (fullyVisible != isFirstEntryFullyVisible) {
                                            isFirstEntryFullyVisible = fullyVisible
                                        }
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .clip(RoundedCornerShape(16.dp)),
                        backgroundContent = {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) {
                                            Color(0xFF4A191C)
                                        } else {
                                            Color(0xFF331417)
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
                        content = {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isBeingEdited) VaultSurfaceHighest else VaultSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        if (entryIdx == 0 && cardPeekOffsetPx != 0f) {
                                            translationX = cardPeekOffsetPx
                                        }
                                    }
                                    .border(
                                        width = 1.25.dp,
                                        color = Color.White.copy(alpha = if (entryIdx == 0) entryHintBorderAlpha else 0f),
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(onClick = enterEditMode)
                                    .testTag("edit_entry_${entry.id}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = entryTitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (variant == CardVariant.REVERSE_HOLO) ReverseHoloViolet else CyanAccent
                                    )
                                    val metaSub = buildString {
                                        if (entry.purchasePricePln > 0.0) {
                                            append("Zakup: ${Formatters.formatPln(entry.purchasePricePln)} · ")
                                        }
                                        append("Dodano: ${Formatters.formatTimestamp(entry.addedAt)}")
                                    }
                                    Text(
                                        text = metaSub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    )
                    }
                }
                Spacer(modifier = Modifier.height(VaultBottomScrimFadeHeight + VaultBottomScrimExtraClearance))
            }
            }
            VaultEdgeOledScrims(
                showTop = scrollState.canScrollBackward,
                showBottom = scrollState.canScrollForward,
                backdrop = sheetBackdrop
            )
            }
        }
    }

    entryToDelete?.let { pending ->
        val pendingVariant = runCatching { CardVariant.valueOf(pending.variant) }.getOrDefault(CardVariant.NORMAL)
        AlertDialog(
            onDismissRequest = { entryToDelete = null },
            shape = VaultDialogShape,
            containerColor = VaultSurfaceElevated,
            tonalElevation = 0.dp,
            title = {
                Text(
                    text = "Usuń egzemplarz?",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            },
            text = {
                Text(
                    text = "Usunąć ${pendingVariant.labelPl} · ${pending.condition} · ×${Formatters.formatInt(pending.quantity)} z kolekcji?",
                    style = MaterialTheme.typography.bodyMedium.merge(TabularNumberStyle),
                    color = TextSecondary
                )
            },
            confirmButton = {
                VaultDialogDestructiveButton(
                    text = "Usuń",
                    onClick = {
                        if (editingEntry?.id == pending.id) {
                            editingEntry = null
                        }
                        onDeleteEntry(pending.id)
                        entryToDelete = null
                    }
                )
            },
            dismissButton = {
                VaultDialogCancelButton(onClick = { entryToDelete = null })
            }
        )
    }

    if (showManualPriceDialog && onSetManualPrice != null) {
        ManualPriceOverrideDialog(
            itemTitle = activeCard.name,
            currentManualPln = activeCard.manualPricePln,
            onDismiss = { showManualPriceDialog = false },
            onSave = { newPrice ->
                onSetManualPrice(activeCard.cardId, newPrice)
                showManualPriceDialog = false
            }
        )
    }
}

@Composable
private fun InlineOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: androidx.compose.ui.graphics.Color = TextPrimary,
    fillMaxWidth: Boolean = false
) {
    Surface(
        shape = CircleShape,
        color = if (selected) accentColor else VaultSurfaceHighest,
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) ObsidianBg else TextPrimary.copy(alpha = 0.85f),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (fillMaxWidth) {
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 8.dp)
            } else {
                Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            }
        )
    }
}

@Composable
internal fun TitleWithLanguageTag(
    title: String,
    languageBadge: String,
    style: androidx.compose.ui.text.TextStyle,
    maxLines: Int = 2,
    modifier: Modifier = Modifier
) {
    val inlineId = "lang_tag"
    val annotated = androidx.compose.ui.text.buildAnnotatedString {
        append(title)
        append(" ")
        appendInlineContent(inlineId, "[$languageBadge]")
    }
    val inlineContent = mapOf(
        inlineId to androidx.compose.foundation.text.InlineTextContent(
            placeholder = androidx.compose.ui.text.Placeholder(
                width = 30.sp,
                height = 17.sp,
                placeholderVerticalAlign = androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .padding(start = 2.dp)
                        .graphicsLayer { translationY = 1.dp.toPx() }
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = languageBadge,
                        style = TabularNumberStyle.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 11.sp
                        ),
                        color = TextPrimary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
        }
    )
    Text(
        text = annotated,
        inlineContent = inlineContent,
        style = style,
        color = TextPrimary,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@Composable
private fun CardMetaRow(label: String, value: String, maxLines: Int = 1) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = value,
            style = TabularNumberStyle.copy(
                fontSize = MaterialTheme.typography.labelMedium.fontSize,
                fontWeight = FontWeight.Medium
            ),
            color = TextPrimary,
            textAlign = TextAlign.End,
            maxLines = maxLines,
            overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetSealedDetailSheet(
    sealed: SealedProductEntity,
    ownedGroup: GroupedCollectionSealed?,
    eurPlnRate: Double = 4.30,
    priceType: CardmarketPriceType = CardmarketPriceType.AVG,
    showLanguageRow: Boolean = true,
    onDismiss: () -> Unit,
    onConfirmAdd: (condition: CardCondition, quantity: Int, purchasePricePln: Double) -> Unit,
    onConfirmEdit: (entryId: Long, condition: CardCondition, quantity: Int, purchasePricePln: Double) -> Unit,
    onRefreshPrice: ((SealedProductEntity) -> Unit)? = null,
    onSetManualPrice: ((sealedId: String, pricePln: Double?) -> Unit)? = null,
    onEditCustom: (() -> Unit)? = null,
    onDeleteEntry: (Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showManualPriceDialog by remember { mutableStateOf(false) }

    val context = androidx.compose.ui.platform.LocalContext.current
    var editingEntry by remember(sealed.sealedId) { mutableStateOf<SealedCollectionItemEntity?>(null) }
    var entryToDelete by remember(sealed.sealedId) { mutableStateOf<SealedCollectionItemEntity?>(null) }
    var selectedCondition by remember(sealed.sealedId) { mutableStateOf(CardCondition.NM) }
    var quantity by remember(sealed.sealedId) { mutableIntStateOf(1) }
    var purchasePriceInput by remember(sealed.sealedId) { mutableStateOf("") }

    val predictiveBackProgress = remember { Animatable(0f) }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        val dialogWindow = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        LaunchedEffect(dialogWindow) {
            dialogWindow?.setDimAmount(0f)
        }
        PredictiveBackHandler { progressFlow ->
            try {
                progressFlow.collect { backEvent ->
                    predictiveBackProgress.snapTo(backEvent.progress.coerceIn(0f, 1f))
                }
                predictiveBackProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                )
                onDismiss()
            } catch (_: CancellationException) {
                predictiveBackProgress.animateTo(0f, tween(160))
            }
        }
        val sheetBackdrop = rememberLayerBackdrop()
        var sheetLayerCoords by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
        val sheetBackdropRef = remember(sheetBackdrop) {
            ScreenBackdropRef(
                layerBackdrop = sheetBackdrop,
                rootCoordsProvider = { sheetLayerCoords }
            )
        }
        CompositionLocalProvider(
            LocalOverscrollFactory provides null,
            LocalScreenBackdrop provides sheetBackdropRef
        ) {
            val scrollState = rememberScrollState()
            val hiResState by com.example.data.remote.HiResImageManager.state.collectAsState()
            val activeHiResUri = hiResState.sealedFileUris[sealed.sealedId]
            val previewImageUri = activeHiResUri
                ?: sealed.imageUrl?.takeIf { it.isNotBlank() }
            val glowSourceUri = activeHiResUri ?: sealed.imageUrl
            val glowColor = rememberArtworkGlowColor(
                cacheKey = "sealed_glow_${sealed.sealedId}",
                imageUri = glowSourceUri
            )
            val sealedHeroView = androidx.compose.ui.platform.LocalView.current
            val sealedHeroDensity = androidx.compose.ui.platform.LocalDensity.current
            val sealedCollapseRangePx = with(sealedHeroDensity) { 360.dp.toPx() }
            var showFullscreenHiRes by remember(sealed.sealedId) { mutableStateOf(false) }
            var showSealedHiResTapTutorial by remember(sealed.sealedId) { mutableStateOf(false) }
            var sealedEntryHintStep by remember(sealed.sealedId) { mutableStateOf(InstanceHintStep.Hidden) }
            var lastSealedHintStep by remember(sealed.sealedId) { mutableStateOf(InstanceHintStep.TapToEdit) }
            if (sealedEntryHintStep != InstanceHintStep.Hidden) {
                lastSealedHintStep = sealedEntryHintStep
            }
            var isFirstSealedEntryFullyVisible by remember(sealed.sealedId) { mutableStateOf(false) }
            LaunchedEffect(previewImageUri) {
                if (previewImageUri != null) {
                    val hintPrefs = context.getSharedPreferences(com.example.data.local.VaultHintKeys.PREFS_NAME, android.content.Context.MODE_PRIVATE)
                    if (!hintPrefs.getBoolean(com.example.data.local.VaultHintKeys.HIRES_TAP_HINT_SHOWN, false)) {
                        hintPrefs.edit().putBoolean(com.example.data.local.VaultHintKeys.HIRES_TAP_HINT_SHOWN, true).apply()
                        showSealedHiResTapTutorial = true
                    }
                }
            }
            LaunchedEffect(showSealedHiResTapTutorial) {
                if (showSealedHiResTapTutorial) {
                    delay(2700L)
                    showSealedHiResTapTutorial = false
                }
            }
            val hasOwnedEntries = ownedGroup != null && ownedGroup.entries.isNotEmpty()
            LaunchedEffect(hasOwnedEntries, isFirstSealedEntryFullyVisible) {
                if (hasOwnedEntries && isFirstSealedEntryFullyVisible) {
                    val hintPrefs = context.getSharedPreferences(com.example.data.local.VaultHintKeys.PREFS_NAME, android.content.Context.MODE_PRIVATE)
                    if (!hintPrefs.getBoolean(com.example.data.local.VaultHintKeys.EDIT_ENTRY_HINT_SHOWN, false)) {
                        hintPrefs.edit()
                            .putBoolean(com.example.data.local.VaultHintKeys.EDIT_ENTRY_HINT_SHOWN, true)
                            .putBoolean(com.example.data.local.VaultHintKeys.SWIPE_DELETE_HINT_SHOWN, true)
                            .apply()
                        sealedEntryHintStep = InstanceHintStep.TapToEdit
                    }
                }
            }
            LaunchedEffect(sealedEntryHintStep) {
                when (sealedEntryHintStep) {
                    InstanceHintStep.TapToEdit -> {
                        delay(2500L)
                        if (sealedEntryHintStep == InstanceHintStep.TapToEdit) sealedEntryHintStep = InstanceHintStep.SwipeToDelete
                    }
                    InstanceHintStep.SwipeToDelete -> {
                        delay(2400L)
                        if (sealedEntryHintStep == InstanceHintStep.SwipeToDelete) sealedEntryHintStep = InstanceHintStep.Hidden
                    }
                    InstanceHintStep.Hidden -> Unit
                }
            }
            LaunchedEffect(scrollState.isScrollInProgress) {
                if (scrollState.isScrollInProgress) {
                    if (showSealedHiResTapTutorial) showSealedHiResTapTutorial = false
                    if (sealedEntryHintStep != InstanceHintStep.Hidden) sealedEntryHintStep = InstanceHintStep.Hidden
                }
            }
            val sealedCardHintPulse = rememberHintPulseAlpha(active = showSealedHiResTapTutorial && previewImageUri != null)
            val sealedCardHintBorderAlpha by animateFloatAsState(
                targetValue = if (showSealedHiResTapTutorial && previewImageUri != null) sealedCardHintPulse else 0f,
                animationSpec = tween(durationMillis = 250),
                label = "sealedCardHintBorderAlpha"
            )
            val sealedEntryHintPulse = rememberHintPulseAlpha(active = sealedEntryHintStep != InstanceHintStep.Hidden)
            val sealedEntryHintBorderAlpha by animateFloatAsState(
                targetValue = if (sealedEntryHintStep != InstanceHintStep.Hidden) sealedEntryHintPulse else 0f,
                animationSpec = tween(durationMillis = 250),
                label = "sealedEntryHintBorderAlpha"
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = predictiveBackProgress.value
                        translationX = p * size.width
                        shape = RoundedCornerShape((p * 24f).dp)
                        clip = p > 0f
                    }
                    .onGloballyPositioned { sheetLayerCoords = it }
                    .background(ObsidianBg)
            ) {
            androidx.compose.foundation.layout.BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(sheetBackdrop)
                    .background(ObsidianBg)
            ) {
            val minSheetHeight = maxHeight
            val minScrollThresholdPx = with(sealedHeroDensity) { 2.dp.toPx().toInt() }
            val isSealedScrollable = scrollState.maxValue > minScrollThresholdPx

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .heightIn(min = minSheetHeight)
                    .padding(horizontal = 18.dp)
                    .statusBarsPadding()
                    .padding(top = 6.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val sealedTapInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val sealedLangTag = sealed.cardLanguage().shortBadge.ifBlank { "EN" }
                val hasDisplaySetName = sealed.setName.isNotBlank() &&
                    !sealed.setName.equals("Custom", ignoreCase = true)
                val setAndLangLine = if (hasDisplaySetName) {
                    "${sealed.setName} · $sealedLangTag"
                } else {
                    sealedLangTag
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 6.dp)
                            .graphicsLayer {
                                val scrollPx = scrollState.value.toFloat()
                                val collapse = (scrollPx / sealedCollapseRangePx).coerceIn(0f, 1f)
                                val scale = (1f - collapse).coerceAtLeast(0f)
                                scaleX = scale
                                scaleY = scale
                                translationY = scrollPx * 0.45f
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .border(
                                        width = 1.25.dp,
                                        color = Color.White.copy(alpha = sealedCardHintBorderAlpha),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .padding(6.dp)
                                    .heightIn(max = 274.dp)
                                    .widthIn(max = 240.dp)
                                    .clickable(
                                        interactionSource = sealedTapInteraction,
                                        indication = null
                                    ) {
                                        showSealedHiResTapTutorial = false
                                        showFullscreenHiRes = true
                                    }
                            ) {
                                SealedArtwork(
                                    sealed = sealed,
                                    highRes = true,
                                    matchImageRatio = true,
                                    modifier = Modifier
                                )
                                val scope = rememberCoroutineScope()
                                val sealedCustomImagePicker = androidx.activity.compose.rememberLauncherForActivityResult(
                                    contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()
                                ) { uri ->
                                    if (uri != null) {
                                        scope.launch {
                                            val saved = com.example.data.remote.HiResImageManager.saveCustomImage(
                                                context = context,
                                                itemId = sealed.sealedId,
                                                isSealed = true,
                                                sourceUri = uri
                                            )
                                            if (saved == null) {
                                                android.widget.Toast.makeText(
                                                    context,
                                                    "Nie udało się zapisać zdjęcia.",
                                                    android.widget.Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }
                                }
                                if (showFullscreenHiRes) {
                                    LaunchedEffect(context) {
                                        SealedPlateColorStore.ensureLoaded(context)
                                    }
                                    val customPlateColors by SealedPlateColorStore.colors.collectAsState()
                                    val currentPlateArgb = customPlateColors[sealed.sealedId]
                                    FullscreenHiResImageDialog(
                                        imageUri = previewImageUri,
                                        contentDescription = sealed.name,
                                        isSealed = true,
                                        hasHoloEffect = false,
                                        whiteboxPlateColorArgb = currentPlateArgb,
                                        onChangeWhiteboxColor = { newArgb ->
                                            SealedPlateColorStore.setColor(context, sealed.sealedId, newArgb)
                                        },
                                        onDeleteHiRes = if (activeHiResUri != null) {
                                            {
                                                showFullscreenHiRes = false
                                                scope.launch {
                                                    com.example.data.remote.HiResImageManager.deleteItem(
                                                        context = context,
                                                        itemId = sealed.sealedId,
                                                        isSealed = true
                                                    )
                                                }
                                            }
                                        } else {
                                            null
                                        },
                                        onAddCustomImage = {
                                            sealedCustomImagePicker.launch("image/*")
                                        },
                                        onDismiss = { showFullscreenHiRes = false }
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = showSealedHiResTapTutorial && previewImageUri != null,
                                enter = fadeIn(tween(200)) + expandVertically(tween(240, easing = FastOutSlowInEasing)),
                                exit = fadeOut(tween(200)) + shrinkVertically(tween(260, easing = FastOutSlowInEasing))
                            ) {
                                Text(
                                    text = "Dotknij, aby powiększyć kartę",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .padding(top = HintTextBorderSpacing)
                                )
                            }
                        }
                    }

                    Text(
                        text = sealed.name,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = TextPrimary,
                        textAlign = TextAlign.Start,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 20.dp)
                    )
                    Text(
                        text = setAndLangLine,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = TextSecondary,
                        textAlign = TextAlign.Start,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

            // Pricing Card (Cardmarket / TCGplayer + per-item selector + Manual Price Override)
            val sealedCtx = LocalContext.current
            val sealedRepo = remember(sealedCtx) {
                (sealedCtx.applicationContext as? com.example.PokeVaultApp)?.container?.repository
            }
            val sealedPrefs by remember(sealedRepo) {
                sealedRepo?.prefsFlow ?: kotlinx.coroutines.flow.flowOf(com.example.data.local.VaultPrefsSnapshot())
            }.collectAsState(initial = com.example.data.local.VaultPrefsSnapshot())
            val sealedScope = rememberCoroutineScope()
            val sealedUsdRate = sealedPrefs.usdPlnRate
            val sealedGlobalSource = com.example.domain.model.MarketPriceSource.fromRaw(sealedPrefs.priceSourceMode)
            var optimisticSealedPriceSource by remember(sealed.sealedId, sealed.preferredPriceSource) {
                mutableStateOf(sealed.preferredPriceSource)
            }
            val displaySealed = remember(sealed, optimisticSealedPriceSource) {
                if (optimisticSealedPriceSource == sealed.preferredPriceSource) {
                    sealed
                } else {
                    sealed.copy(preferredPriceSource = optimisticSealedPriceSource)
                }
            }
            LaunchedEffect(sealed.sealedId, sealed.tcgplayerProductId) {
                if (sealedRepo != null && (sealed.tcgplayerProductId ?: 0L) > 0L) {
                    sealedRepo.ensureSealedTcgplayerPriceLoaded(sealed.sealedId)
                }
            }
            val sealedActiveSource = displaySealed.resolveEffectivePriceSource(
                globalSource = sealedGlobalSource,
                priceType = priceType
            )
            val marketEur = displaySealed.effectiveMarketPriceEur(priceType)
            val marketUsd = displaySealed.effectiveTcgplayerPriceUsd(priceType)
            val effectivePln = displaySealed.effectiveUnitPricePln(
                eurPlnRate = eurPlnRate,
                priceType = priceType,
                usdPlnRate = sealedUsdRate,
                priceSource = sealedGlobalSource
            )
            val isManualOverride = displaySealed.hasManualPriceOverride()
            val sealedHasCm = (displaySealed.cardmarketProductId ?: 0L) > 0L
            val sealedHasTcg = (displaySealed.tcgplayerProductId ?: 0L) > 0L
            var sealedPricingExpanded by remember(sealed.sealedId) { mutableStateOf(false) }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = VaultSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { sealedPricingExpanded = !sealedPricingExpanded }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isManualOverride) "Wycena (ręczna)" else "Wycena",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isManualOverride) AmberNotice else TextSecondary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!sealedPricingExpanded && !isManualOverride && effectivePln != null) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = VaultSurfaceHighest
                                ) {
                                    Text(
                                        text = if (sealedActiveSource == com.example.domain.model.MarketPriceSource.TCGPLAYER) "TCG" else "CM",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = TextSecondary,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (effectivePln != null) Formatters.formatPln(effectivePln) else "Brak ceny",
                                style = TabularNumberStyle.copy(
                                    fontSize = MaterialTheme.typography.titleMedium.fontSize,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (effectivePln != null) ProfitEmerald else TextMuted,
                                maxLines = 1,
                                softWrap = false
                            )
                            Icon(
                                imageVector = if (sealedPricingExpanded) VaultIcons.ExpandLess else VaultIcons.ExpandMore,
                                contentDescription = if (sealedPricingExpanded) "Zwiń wycenę" else "Rozwiń wycenę",
                                tint = if (sealedPricingExpanded) TextPrimary else TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = sealedPricingExpanded,
                        enter = androidx.compose.animation.expandVertically(VaultSpringVisibility) + fadeIn(tween(160)),
                        exit = androidx.compose.animation.shrinkVertically(tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing)) + fadeOut(tween(140))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (sealedHasCm && sealedHasTcg && sealedRepo != null) {
                                val sourceOptions = com.example.domain.model.MarketPriceSource.entries
                                com.example.ui.components.LiquidSegmentedControl(
                                    options = sourceOptions.map { it.label },
                                    selectedIndex = sourceOptions.indexOf(sealedActiveSource).coerceAtLeast(0),
                                    onSelect = { idx ->
                                        val chosen = sourceOptions[idx]
                                        optimisticSealedPriceSource = chosen.name
                                        sealedScope.launch {
                                            sealedRepo.setSealedPreferredPriceSource(sealed.sealedId, chosen)
                                        }
                                    },
                                    height = 34.dp
                                )
                            }

                            if (isManualOverride) {
                                val refPln = if (sealedActiveSource == com.example.domain.model.MarketPriceSource.TCGPLAYER) {
                                    marketUsd?.times(sealedUsdRate)
                                } else {
                                    marketEur?.times(eurPlnRate)
                                }
                                if (refPln != null && refPln > 0.0) {
                                    Text(
                                        text = "Rynkowa ${sealedActiveSource.label}: ${Formatters.formatPln(refPln)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted,
                                        modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val sealedCmId = sealed.cardmarketProductId?.takeIf { it > 0L }
                                val sealedTcgId = sealed.tcgplayerProductId?.takeIf { it > 0L }
                                val showSealedTcgLink = (sealedActiveSource == com.example.domain.model.MarketPriceSource.TCGPLAYER && sealedTcgId != null) ||
                                    (sealedCmId == null && sealedTcgId != null)
                                if (showSealedTcgLink && sealedTcgId != null) {
                                    val context = LocalContext.current
                                    OutlinedButton(
                                        onClick = {
                                            val url = "https://www.tcgplayer.com/product/$sealedTcgId"
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                            }
                                        },
                                        border = null,
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = VaultSurfaceHighest,
                                            contentColor = Color.White
                                        ),
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .testTag("sealed_open_tcgplayer_button")
                                    ) {
                                        Text(
                                            text = "TCGplayer",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                } else if (sealedCmId != null) {
                                    val context = LocalContext.current
                                    OutlinedButton(
                                        onClick = {
                                            val url = "https://www.cardmarket.com/en/Pokemon/Products?idProduct=$sealedCmId"
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                            }
                                        },
                                        border = null,
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = VaultSurfaceHighest,
                                            contentColor = Color.White
                                        ),
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .testTag("sealed_open_cardmarket_button")
                                    ) {
                                        Text(
                                            text = "Cardmarket",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                if (onSetManualPrice != null) {
                                    OutlinedButton(
                                        onClick = { showManualPriceDialog = true },
                                        border = null,
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = VaultSurfaceHighest,
                                            contentColor = TextPrimary
                                        ),
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .testTag("sealed_override_price_button")
                                    ) {
                                        Text(
                                            text = if (isManualOverride) "Zmień cenę" else "Nadpisz cenę",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (onEditCustom != null) {
                                    OutlinedButton(
                                        onClick = onEditCustom,
                                        border = null,
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = VaultSurfaceHighest,
                                            contentColor = TextPrimary
                                        ),
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                    ) {
                                        Text(
                                            text = "Edytuj",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                            color = TextPrimary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val sealedMarketAvgPln = if (sealedActiveSource == com.example.domain.model.MarketPriceSource.TCGPLAYER) {
                sealed.effectiveTcgplayerPriceUsd(CardmarketPriceType.AVG)
                    ?.times(sealedUsdRate)
                    ?.takeIf { it > 0.0 }
            } else {
                sealed.effectiveMarketPriceEur(CardmarketPriceType.AVG)
                    ?.times(eurPlnRate)
                    ?.takeIf { it > 0.0 }
            }
            val sealedMarketLowPln: Double? = null
            ItemPriceHistoryDropdown(
                itemType = "sealed",
                itemId = sealed.sealedId,
                currentPricePln = effectivePln,
                marketAvgPricePln = sealedMarketAvgPln,
                marketLowPricePln = sealedMarketLowPln,
                manualPricePln = sealed.manualPricePln?.takeIf { it > 0.0 },
                priceType = priceType,
                eurPlnRate = eurPlnRate,
                priceSource = sealedActiveSource.name
            )

            // Inline Add / Edit Sealed Form
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = VaultSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (editingEntry != null) "Edytuj produkt" else "Dodaj do kolekcji",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (editingEntry != null) CyanAccent else TextPrimary
                        )
                        if (editingEntry != null) {
                            Text(
                                text = "Anuluj",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextMuted,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        editingEntry = null
                                        selectedCondition = CardCondition.NM
                                        quantity = 1
                                        purchasePriceInput = ""
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = VaultSurfaceHighest,
                            modifier = Modifier.height(52.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(horizontal = 2.dp)
                            ) {
                                IconButton(
                                    onClick = { if (quantity > 1) quantity-- },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Text(
                                        text = "−",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (quantity > 1) TextPrimary else TextMuted
                                    )
                                }
                                Text(
                                    text = "$quantity",
                                    style = TabularNumberStyle.copy(
                                        fontSize = MaterialTheme.typography.titleMedium.fontSize,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = TextPrimary,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                                IconButton(
                                    onClick = { if (quantity < 99) quantity++ },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = "Zwiększ ilość",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = purchasePriceInput,
                            onValueChange = { raw ->
                                val sanitized = raw.replace(',', '.')
                                if (sanitized.isEmpty() || sanitized.matches(Regex("^\\d{0,7}(\\.\\d{0,2})?$"))) {
                                    purchasePriceInput = sanitized
                                }
                            },
                            placeholder = {
                                Text(
                                    text = "Zakup (zł)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                    maxLines = 1
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.White.copy(alpha = 0.28f),
                                unfocusedBorderColor = Color.Transparent,
                                focusedContainerColor = VaultSurfaceHighest,
                                unfocusedContainerColor = VaultSurfaceHighest,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                cursorColor = TextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                        )
                    }

                    Button(
                        onClick = {
                            val parsedPrice = purchasePriceInput.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                            val currentEdit = editingEntry
                            if (currentEdit != null) {
                                onConfirmEdit(currentEdit.id, selectedCondition, quantity, parsedPrice)
                                android.widget.Toast.makeText(
                                    context,
                                    "Zapisano zmiany (×${Formatters.formatInt(quantity)})",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                editingEntry = null
                                quantity = 1
                                purchasePriceInput = ""
                            } else {
                                onConfirmAdd(selectedCondition, quantity, parsedPrice)
                                android.widget.Toast.makeText(
                                    context,
                                    "Dodano do kolekcji (×${Formatters.formatInt(quantity)})",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                quantity = 1
                                purchasePriceInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TextPrimary,
                            contentColor = ObsidianBg
                        ),
                        shape = CircleShape,
                        contentPadding = PaddingValues(vertical = 11.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("set_sealed_add_button")
                    ) {
                        Icon(
                            imageVector = if (editingEntry != null) Icons.Filled.Edit else Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (editingEntry != null) "Zapisz zmiany" else "Dodaj do kolekcji",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }

            if (ownedGroup != null && ownedGroup.entries.isNotEmpty()) {
                HorizontalDivider(color = VaultBorder)

                Text(
                    text = "Twoje sztuki (${Formatters.formatInt(ownedGroup.totalQuantity)})",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )

                val sealedPeekOffsetPx = rememberSwipeDeleteHintOffset(trigger = sealedEntryHintStep == InstanceHintStep.SwipeToDelete)
                ownedGroup.entries.forEachIndexed { entryIdx, entry ->
                    val isBeingEdited = editingEntry?.id == entry.id
                    val enterEditMode: () -> Unit = {
                        sealedEntryHintStep = InstanceHintStep.Hidden
                        editingEntry = entry
                        selectedCondition = runCatching { CardCondition.valueOf(entry.condition) }
                            .getOrDefault(CardCondition.NM)
                        quantity = entry.quantity.coerceIn(1, 99)
                        purchasePriceInput = if (entry.purchasePricePln > 0.0) {
                            String.format(java.util.Locale.US, "%.2f", entry.purchasePricePln)
                        } else {
                            ""
                        }
                    }
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { target ->
                            if (target == SwipeToDismissBoxValue.EndToStart) {
                                entryToDelete = entry
                                false
                            } else {
                                true
                            }
                        }
                    )
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (entryIdx == 0) {
                            AnimatedVisibility(
                                visible = sealedEntryHintStep != InstanceHintStep.Hidden,
                                enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                    expandVertically(tween(260, easing = FastOutSlowInEasing)),
                                exit = fadeOut(tween(220, easing = FastOutSlowInEasing)) +
                                    shrinkVertically(tween(280, easing = FastOutSlowInEasing))
                            ) {
                                AnimatedContent(
                                    targetState = lastSealedHintStep,
                                    transitionSpec = {
                                        (fadeIn(tween(220, easing = FastOutSlowInEasing)) togetherWith
                                            fadeOut(tween(180, easing = FastOutSlowInEasing)))
                                            .using(SizeTransform(clip = false))
                                    },
                                    label = "sealed_entry_hint_text"
                                ) { step ->
                                    Text(
                                        text = if (step == InstanceHintStep.SwipeToDelete) {
                                            "Przesuń, aby usunąć"
                                        } else {
                                            "Dotknij, aby edytować"
                                        },
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = Color.White,
                                        textAlign = TextAlign.Start,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = HintTextBorderSpacing)
                                    )
                                }
                            }
                        }
                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = false,
                        enableDismissFromEndToStart = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (entryIdx == 0) {
                                    Modifier.onGloballyPositioned { coords ->
                                        val rect = coords.boundsInWindow()
                                        val fullyVisible = rect.height > 0f &&
                                            rect.top >= 0f &&
                                            rect.bottom <= sealedHeroView.height.toFloat()
                                        if (fullyVisible != isFirstSealedEntryFullyVisible) {
                                            isFirstSealedEntryFullyVisible = fullyVisible
                                        }
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .clip(RoundedCornerShape(16.dp)),
                        backgroundContent = {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) {
                                            Color(0xFF4A191C)
                                        } else {
                                            Color(0xFF331417)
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
                        content = {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isBeingEdited) VaultSurfaceHighest else VaultSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        if (entryIdx == 0 && sealedPeekOffsetPx != 0f) {
                                            translationX = sealedPeekOffsetPx
                                        }
                                    }
                                    .border(
                                        width = 1.25.dp,
                                        color = Color.White.copy(alpha = if (entryIdx == 0) sealedEntryHintBorderAlpha else 0f),
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(onClick = enterEditMode)
                                    .testTag("edit_sealed_entry_${entry.id}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Produkt · ${entry.condition} · ×${Formatters.formatInt(entry.quantity)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = CyanAccent
                                    )
                                    val metaSub = buildString {
                                        if (entry.purchasePricePln > 0.0) {
                                            append("Zakup: ${Formatters.formatPln(entry.purchasePricePln)} · ")
                                        }
                                        append("Dodano: ${Formatters.formatTimestamp(entry.addedAt)}")
                                    }
                                    Text(
                                        text = metaSub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    )
                    }
                }
                if (isSealedScrollable) {
                    Spacer(modifier = Modifier.height(VaultBottomScrimFadeHeight + VaultBottomScrimExtraClearance))
                }
            }
            }
            }
            VaultEdgeOledScrims(
                showTop = scrollState.canScrollBackward,
                showBottom = scrollState.canScrollForward,
                backdrop = sheetBackdrop
            )
            }
        }
    }

    entryToDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { entryToDelete = null },
            shape = VaultDialogShape,
            containerColor = VaultSurfaceElevated,
            tonalElevation = 0.dp,
            title = {
                Text(
                    text = "Usuń produkt?",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            },
            text = {
                Text(
                    text = "Usunąć Produkt · ${pending.condition} · ×${Formatters.formatInt(pending.quantity)} z kolekcji?",
                    style = MaterialTheme.typography.bodyMedium.merge(TabularNumberStyle),
                    color = TextSecondary
                )
            },
            confirmButton = {
                VaultDialogDestructiveButton(
                    text = "Usuń",
                    onClick = {
                        if (editingEntry?.id == pending.id) {
                            editingEntry = null
                        }
                        onDeleteEntry(pending.id)
                        entryToDelete = null
                    }
                )
            },
            dismissButton = {
                VaultDialogCancelButton(onClick = { entryToDelete = null })
            }
        )
    }

    if (showManualPriceDialog && onSetManualPrice != null) {
        ManualPriceOverrideDialog(
            itemTitle = sealed.name,
            currentManualPln = sealed.manualPricePln,
            onDismiss = { showManualPriceDialog = false },
            onSave = { newPrice ->
                onSetManualPrice(sealed.sealedId, newPrice)
                showManualPriceDialog = false
            }
        )
    }
}

@Composable
private fun rememberSwipeDeleteHintOffset(trigger: Boolean): Float {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val offsetAnim = remember { Animatable(0f) }

    LaunchedEffect(trigger) {
        if (!trigger) {
            if (offsetAnim.value != 0f) {
                offsetAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = androidx.compose.animation.core.spring(
                        dampingRatio = 0.8f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
            return@LaunchedEffect
        }
        val targetPx = -with(density) { 68.dp.toPx() }
        kotlinx.coroutines.delay(200L)
        offsetAnim.animateTo(
            targetValue = targetPx,
            animationSpec = tween(
                durationMillis = 350,
                easing = FastOutSlowInEasing
            )
        )
        kotlinx.coroutines.delay(600L)
        offsetAnim.animateTo(
            targetValue = 0f,
            animationSpec = androidx.compose.animation.core.spring(
                dampingRatio = 0.85f,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }
    return offsetAnim.value
}

@Composable
private fun ManualPriceOverrideDialog(
    itemTitle: String,
    currentManualPln: Double?,
    onDismiss: () -> Unit,
    onSave: (Double?) -> Unit
) {
    var inputText by remember(currentManualPln) {
        mutableStateOf(
            currentManualPln?.takeIf { it > 0.0 }?.let {
                String.format(java.util.Locale.US, "%.2f", it)
            }.orEmpty()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = VaultDialogShape,
        containerColor = VaultSurfaceElevated,
        tonalElevation = 0.dp,
        title = {
            Text(
                text = "Nadpisz cenę",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = itemTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Cena za 1 szt.",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { raw ->
                            if (raw.all { it.isDigit() || it == '.' || it == ',' }) {
                                inputText = raw
                            }
                        },
                        placeholder = { Text("np. 49.99", color = TextMuted) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.merge(TabularNumberStyle),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.White.copy(alpha = 0.30f),
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = VaultSurfaceHighest,
                            unfocusedContainerColor = VaultSurfaceHighest,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            cursorColor = TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_price_input")
                    )
                }
            }
        },
        confirmButton = {
            VaultDialogPrimaryButton(
                text = "Zapisz",
                onClick = {
                    val parsed = inputText.trim().replace(',', '.').toDoubleOrNull()
                    onSave(parsed?.takeIf { it > 0.0 })
                }
            )
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if ((currentManualPln ?: 0.0) > 0.0) {
                    VaultDialogDestructiveButton(
                        text = "Usuń",
                        onClick = { onSave(null) }
                    )
                }
                VaultDialogCancelButton(onClick = onDismiss)
            }
        }
    )
}

@Composable
private fun FullscreenHiResImageDialog(
    imageUri: String?,
    contentDescription: String,
    isSealed: Boolean,
    isJapanese: Boolean = false,
    hasHoloEffect: Boolean = false,
    whiteboxPlateColorArgb: Int? = null,
    onChangeWhiteboxColor: ((Int?) -> Unit)? = null,
    onDeleteHiRes: (() -> Unit)?,
    onAddCustomImage: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var showWhiteboxColorDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val gyroTiltSetting by com.example.data.remote.HiResImageManager.gyroCardTiltEnabled.collectAsState()
    val enableGyroTilt = gyroTiltSetting && !isSealed

    var tiltX by remember { androidx.compose.runtime.mutableFloatStateOf(0f) } // -1f..1f (pitch)
    var tiltY by remember { androidx.compose.runtime.mutableFloatStateOf(0f) } // -1f..1f (roll)
    var isTouchTilting by remember { mutableStateOf(false) }
    var recalibrateGyroOnResume by remember { mutableStateOf(false) }

    if (enableGyroTilt) {
        androidx.compose.runtime.DisposableEffect(context) {
            // Always start the preview from a neutral (0, 0) transform.
            tiltX = 0f
            tiltY = 0f
            val sensorManager = context.getSystemService(android.content.Context.SENSOR_SERVICE) as? android.hardware.SensorManager
            val sensor = sensorManager?.getDefaultSensor(android.hardware.Sensor.TYPE_GAME_ROTATION_VECTOR)
                ?: sensorManager?.getDefaultSensor(android.hardware.Sensor.TYPE_ROTATION_VECTOR)
                ?: sensorManager?.getDefaultSensor(android.hardware.Sensor.TYPE_GRAVITY)
            val curMatrix = FloatArray(9)
            val baseMatrix = FloatArray(9)
            val relMatrix = FloatArray(9)
            val orient = FloatArray(3)
            var hasBaseline = false
            var baseGravX = 0f
            var baseGravY = 0f
            var smoothX = 0f
            var smoothY = 0f
            val fullTiltRad = 0.28f

            val listener = object : android.hardware.SensorEventListener {
                override fun onSensorChanged(event: android.hardware.SensorEvent) {
                    if (isTouchTilting) return
                    val dPitchRad: Float
                    val dRollRad: Float
                    if (event.sensor.type == android.hardware.Sensor.TYPE_GRAVITY) {
                        val gx = (event.values[0] / 9.81f).coerceIn(-1f, 1f) * 0.55f
                        val gy = (event.values[1] / 9.81f).coerceIn(-1f, 1f) * 0.55f
                        if (!hasBaseline || recalibrateGyroOnResume) {
                            baseGravX = gx
                            baseGravY = gy
                            hasBaseline = true
                            recalibrateGyroOnResume = false
                            smoothX = 0f
                            smoothY = 0f
                        }
                        dRollRad = gx - baseGravX
                        dPitchRad = gy - baseGravY
                    } else {
                        android.hardware.SensorManager.getRotationMatrixFromVector(curMatrix, event.values)
                        if (!hasBaseline || recalibrateGyroOnResume) {
                            System.arraycopy(curMatrix, 0, baseMatrix, 0, 9)
                            hasBaseline = true
                            recalibrateGyroOnResume = false
                            smoothX = 0f
                            smoothY = 0f
                        }
                        for (i in 0..2) {
                            for (j in 0..2) {
                                var sum = 0f
                                for (k in 0..2) {
                                    sum += baseMatrix[k * 3 + i] * curMatrix[k * 3 + j]
                                }
                                relMatrix[i * 3 + j] = sum
                            }
                        }
                        android.hardware.SensorManager.getOrientation(relMatrix, orient)
                        dPitchRad = orient[1]
                        dRollRad = orient[2]
                    }
                    val targetX = (dPitchRad / fullTiltRad).coerceIn(-1f, 1f)
                    val targetY = (dRollRad / fullTiltRad).coerceIn(-1f, 1f)
                    smoothX += (targetX - smoothX) * 0.36f
                    smoothY += (targetY - smoothY) * 0.36f
                    tiltX = smoothX
                    tiltY = smoothY
                }
                override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) = Unit
            }
            if (sensor != null) {
                sensorManager?.registerListener(listener, sensor, android.hardware.SensorManager.SENSOR_DELAY_FASTEST)
            }
            onDispose {
                sensorManager?.unregisterListener(listener)
                hasBaseline = false
                tiltX = 0f
                tiltY = 0f
            }
        }
    }

    val appearAnim = remember { Animatable(0f) }
    val flipAnim = remember { Animatable(0f) }
    val flipScope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        appearAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 200, easing = androidx.compose.animation.core.FastOutSlowInEasing)
        )
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindow = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        val dialogLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        val applyDialogBlur: (android.view.Window) -> Unit = { w ->
            w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            w.setDimAmount(if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) 0.56f else 0.82f)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                w.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                val attrs = w.attributes
                attrs.blurBehindRadius = 96
                w.attributes = attrs
            }
        }
        LaunchedEffect(dialogWindow) {
            dialogWindow?.let(applyDialogBlur)
        }
        androidx.compose.runtime.DisposableEffect(dialogWindow, dialogLifecycleOwner) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                    dialogWindow?.let(applyDialogBlur)
                }
            }
            dialogLifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                dialogLifecycleOwner.lifecycle.removeObserver(observer)
            }
        }

        val tapInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        val request = remember(imageUri, context) {
            if (imageUri.isNullOrBlank()) {
                null
            } else {
                coil.request.ImageRequest.Builder(context)
                    .data(imageUri)
                    .memoryCacheKey("${imageUri}_fullscreen_hi")
                    .diskCacheKey(imageUri)
                    .crossfade(false)
                    .build()
            }
        }
        val trashBackdrop = rememberCanvasBackdrop {
            drawRect(Color.Transparent)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .background(
                    Color.Black.copy(
                        alpha = (if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) 0.28f else 0.72f) * appearAnim.value
                    )
                )
                .clickable(
                    interactionSource = tapInteraction,
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            val touchTiltModifier = if (enableGyroTilt) {
                Modifier.pointerInput(Unit) {
                    val flipThresholdPx = 42.dp.toPx()
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val down = event.changes.firstOrNull()
                            if (down != null && down.pressed) {
                                val startX = down.position.x
                                var totalDx = 0f
                                isTouchTilting = true
                                while (true) {
                                    val nextEvent = awaitPointerEvent()
                                    val cur = nextEvent.changes.firstOrNull { it.id == down.id }
                                    if (cur == null || !cur.pressed) {
                                        if (!isSealed && kotlin.math.abs(totalDx) >= flipThresholdPx) {
                                            // +180f rotates front face to the RIGHT (matching right swipe),
                                            // -180f rotates front face to the LEFT (matching left swipe)
                                            val direction = if (totalDx >= 0f) 180f else -180f
                                            val baseAngle = kotlin.math.round(flipAnim.value / 180f) * 180f
                                            val nextTarget = baseAngle + direction
                                            flipScope.launch {
                                                flipAnim.animateTo(
                                                    targetValue = nextTarget,
                                                    animationSpec = androidx.compose.animation.core.spring(
                                                        dampingRatio = 0.82f,
                                                        stiffness = 320f
                                                    )
                                                )
                                            }
                                        }
                                        isTouchTilting = false
                                        recalibrateGyroOnResume = true
                                        tiltX = 0f
                                        tiltY = 0f
                                        break
                                    }
                                    totalDx = cur.position.x - startX
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    if (cx > 1f && cy > 1f) {
                                        val nx = ((cur.position.x - cx) / cx).coerceIn(-1f, 1f)
                                        val ny = ((cur.position.y - cy) / cy).coerceIn(-1f, 1f)
                                        tiltY = nx
                                        tiltX = ny
                                    }
                                    cur.consume()
                                }
                            }
                        }
                    }
                }
            } else {
                Modifier
            }
            val rawFlipAngle = flipAnim.value
            val normFlipAngle = ((rawFlipAngle % 360f) + 360f) % 360f
            val showingBack = !isSealed && normFlipAngle in 90f..270f
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp, vertical = 48.dp)
                    .graphicsLayer {
                        val p = appearAnim.value
                        alpha = p
                        val s = 0.90f + 0.10f * p
                        scaleX = s
                        scaleY = s
                        if (enableGyroTilt) {
                            cameraDistance = 12f * density
                            rotationX = (-tiltX * 15f).coerceIn(-16f, 16f)
                            rotationY = rawFlipAngle + (tiltY * 17f).coerceIn(-18f, 18f)
                        }
                    }
                    .then(
                        if (isSealed) {
                            Modifier
                                .clip(RoundedCornerShape(22.dp))
                                .background(
                                    whiteboxPlateColorArgb?.let { Color(it) }
                                        ?: if (request == null) VaultSurfaceElevated else Color.White
                                )
                                .padding(14.dp)
                                .then(if (request == null) Modifier.size(260.dp) else Modifier)
                        } else {
                            Modifier
                                .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.76f).dp)
                                .aspectRatio(2.5f / 3.5f)
                                .clip(RoundedCornerShape(18.dp))
                                .then(if (request == null) Modifier.background(VaultSurfaceElevated) else Modifier)
                        }
                    )
                    .then(touchTiltModifier),
                contentAlignment = Alignment.Center
            ) {
                if (showingBack) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(
                            id = if (isJapanese) com.example.R.drawable.card_back_jp else com.example.R.drawable.card_back_en
                        ),
                        contentDescription = contentDescription,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { scaleX = -1f }
                    )
                } else if (request != null) {
                    coil.compose.AsyncImage(
                        model = request,
                        contentDescription = contentDescription,
                        contentScale = if (isSealed) androidx.compose.ui.layout.ContentScale.Fit else androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = if (isSealed) {
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.76f).dp)
                        } else {
                            Modifier.fillMaxSize()
                        }
                    )
                } else {
                    Text(
                        text = "Brak zdjęcia\nDotknij +, aby dodać własne",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(20.dp)
                    )
                }
                if (enableGyroTilt && !showingBack) {
                    androidx.compose.foundation.Canvas(
                        modifier = Modifier.matchParentSize()
                    ) {
                        val w = size.width
                        val h = size.height
                        val normShift = ((tiltY * 0.85f) + (-tiltX * 0.35f)).coerceIn(-1.15f, 1.15f)
                        val tiltMag = kotlin.math.hypot(tiltX.toDouble(), tiltY.toDouble()).toFloat().coerceIn(0f, 1f)
                        val strength = (0.38f + tiltMag * 0.62f).coerceIn(0.38f, 1f)

                        if (hasHoloEffect) {
                            // 1:1 Galarian Moltres prism rainbow ribbon (stronger, luminous, non-repeating TileMode.Clamp)
                            val c1 = (0.48f + normShift * 0.24f).coerceIn(0.22f, 0.78f)
                            val a1 = 0.38f * strength
                            drawRect(
                                brush = androidx.compose.ui.graphics.Brush.linearGradient(
                                    colorStops = arrayOf(
                                        0.00f to Color.Transparent,
                                        (c1 - 0.30f).coerceAtLeast(0.01f) to Color.Transparent,
                                        (c1 - 0.18f).coerceIn(0.02f, 0.95f) to Color(0xFF2FE6FF).copy(alpha = a1 * 0.88f),
                                        (c1 - 0.09f).coerceIn(0.03f, 0.96f) to Color(0xFF6B8BFF).copy(alpha = a1 * 0.80f),
                                        c1 to Color.White.copy(alpha = a1 * 1.08f),
                                        (c1 + 0.09f).coerceIn(0.04f, 0.97f) to Color(0xFFFFE46B).copy(alpha = a1 * 0.92f),
                                        (c1 + 0.18f).coerceIn(0.05f, 0.98f) to Color(0xFFFF7ED1).copy(alpha = a1 * 0.78f),
                                        (c1 + 0.25f).coerceIn(0.06f, 0.98f) to Color(0xFF4FFFC4).copy(alpha = a1 * 0.56f),
                                        (c1 + 0.32f).coerceAtMost(0.99f) to Color.Transparent,
                                        1.00f to Color.Transparent
                                    ),
                                    start = androidx.compose.ui.geometry.Offset(-w * 0.12f, h * 0.14f),
                                    end = androidx.compose.ui.geometry.Offset(w * 1.14f, h * 0.86f),
                                    tileMode = androidx.compose.ui.graphics.TileMode.Clamp
                                ),
                                blendMode = androidx.compose.ui.graphics.BlendMode.Screen
                            )

                            // Secondary counter-gliding prism beam (twin cyan/white/gold rays across foil)
                            val c2 = (0.52f - normShift * 0.22f).coerceIn(0.22f, 0.78f)
                            val a2 = 0.24f * strength
                            drawRect(
                                brush = androidx.compose.ui.graphics.Brush.linearGradient(
                                    colorStops = arrayOf(
                                        0.00f to Color.Transparent,
                                        (c2 - 0.22f).coerceAtLeast(0.01f) to Color.Transparent,
                                        (c2 - 0.09f).coerceIn(0.02f, 0.96f) to Color(0xFF4CEFFF).copy(alpha = a2 * 0.86f),
                                        c2 to Color.White.copy(alpha = a2 * 1.05f),
                                        (c2 + 0.10f).coerceIn(0.03f, 0.97f) to Color(0xFFFFDD6E).copy(alpha = a2 * 0.78f),
                                        (c2 + 0.24f).coerceAtMost(0.99f) to Color.Transparent,
                                        1.00f to Color.Transparent
                                    ),
                                    start = androidx.compose.ui.geometry.Offset(w * 0.04f, 0f),
                                    end = androidx.compose.ui.geometry.Offset(w * 0.96f, h),
                                    tileMode = androidx.compose.ui.graphics.TileMode.Clamp
                                ),
                                blendMode = androidx.compose.ui.graphics.BlendMode.Screen
                            )
                        } else {
                            // Excluded rarities (common/uncommon/rare/double rare/none): subtle clean glossy sheen only
                            val center = (0.5f + normShift * 0.18f).coerceIn(0.32f, 0.68f)
                            val a = 0.09f * strength
                            drawRect(
                                brush = androidx.compose.ui.graphics.Brush.linearGradient(
                                    colorStops = arrayOf(
                                        0f to Color.Transparent,
                                        (center - 0.26f) to Color.Transparent,
                                        center to Color.White.copy(alpha = a),
                                        (center + 0.26f) to Color.Transparent,
                                        1f to Color.Transparent
                                    ),
                                    start = androidx.compose.ui.geometry.Offset(0f, 0f),
                                    end = androidx.compose.ui.geometry.Offset(w, h),
                                    tileMode = androidx.compose.ui.graphics.TileMode.Clamp
                                ),
                                blendMode = androidx.compose.ui.graphics.BlendMode.Screen
                            )
                        }

                        // Soft directional edge catchlight hugging the tilted card perimeter
                        if (hasHoloEffect) {
                            val rimAlpha = (0.14f + tiltMag * 0.18f).coerceAtMost(0.30f)
                            val rimStartX = if (tiltY >= 0f) 0f else w
                            val rimEndX = if (tiltY >= 0f) w else 0f
                            drawRoundRect(
                                brush = androidx.compose.ui.graphics.Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFFFFF6D6).copy(alpha = rimAlpha),
                                        Color.Transparent,
                                        Color(0xFF7BE8FF).copy(alpha = rimAlpha * 0.45f)
                                    ),
                                    start = androidx.compose.ui.geometry.Offset(rimStartX, 0f),
                                    end = androidx.compose.ui.geometry.Offset(rimEndX, h)
                                ),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.4.dp.toPx())
                            )
                        }
                    }
                }
            }

            // Bottom-left Liquid Glass action buttons (trash + plus + whitebox color palette for sealed)
            if (onDeleteHiRes != null || onAddCustomImage != null || (isSealed && onChangeWhiteboxColor != null)) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .navigationBarsPadding()
                        .padding(start = 22.dp, bottom = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onDeleteHiRes != null) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .graphicsLayer {
                                    val vis = appearAnim.value.coerceIn(0f, 1f)
                                    alpha = vis
                                    val s = 0.68f + (0.32f * vis)
                                    scaleX = s
                                    scaleY = s
                                }
                                .drawBackdrop(
                                    backdrop = trashBackdrop,
                                    shape = { CircleShape },
                                    effects = {
                                        vibrancy()
                                        blur(10f.dp.toPx())
                                        lens(
                                            refractionHeight = 8f.dp.toPx(),
                                            refractionAmount = 10f.dp.toPx(),
                                            chromaticAberration = false
                                        )
                                    },
                                    highlight = { Highlight.Default.copy(alpha = 0.44f) },
                                    shadow = {
                                        Shadow(
                                            radius = 6f.dp,
                                            color = Color.Black.copy(alpha = 0.24f)
                                        )
                                    },
                                    onDrawSurface = {
                                        drawRect(Color.Black.copy(alpha = 0.45f))
                                    }
                                )
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                    onDeleteHiRes()
                                }
                                .testTag("hires_fullscreen_delete_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = com.example.ui.theme.VaultIcons.DeleteOutlined,
                                contentDescription = "Usuń grafikę w wysokiej rozdzielczości",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    if (onAddCustomImage != null) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .graphicsLayer {
                                    val vis = appearAnim.value.coerceIn(0f, 1f)
                                    alpha = vis
                                    val s = 0.68f + (0.32f * vis)
                                    scaleX = s
                                    scaleY = s
                                }
                                .drawBackdrop(
                                    backdrop = trashBackdrop,
                                    shape = { CircleShape },
                                    effects = {
                                        vibrancy()
                                        blur(10f.dp.toPx())
                                        lens(
                                            refractionHeight = 8f.dp.toPx(),
                                            refractionAmount = 10f.dp.toPx(),
                                            chromaticAberration = false
                                        )
                                    },
                                    highlight = { Highlight.Default.copy(alpha = 0.44f) },
                                    shadow = {
                                        Shadow(
                                            radius = 6f.dp,
                                            color = Color.Black.copy(alpha = 0.24f)
                                        )
                                    },
                                    onDrawSurface = {
                                        drawRect(Color.Black.copy(alpha = 0.45f))
                                    }
                                )
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                    onAddCustomImage()
                                }
                                .testTag("hires_fullscreen_add_custom_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Dodaj własne zdjęcie",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    if (isSealed && onChangeWhiteboxColor != null) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .graphicsLayer {
                                    val vis = appearAnim.value.coerceIn(0f, 1f)
                                    alpha = vis
                                    val s = 0.68f + (0.32f * vis)
                                    scaleX = s
                                    scaleY = s
                                }
                                .drawBackdrop(
                                    backdrop = trashBackdrop,
                                    shape = { CircleShape },
                                    effects = {
                                        vibrancy()
                                        blur(10f.dp.toPx())
                                        lens(
                                            refractionHeight = 8f.dp.toPx(),
                                            refractionAmount = 10f.dp.toPx(),
                                            chromaticAberration = false
                                        )
                                    },
                                    highlight = { Highlight.Default.copy(alpha = 0.44f) },
                                    shadow = {
                                        Shadow(
                                            radius = 6f.dp,
                                            color = Color.Black.copy(alpha = 0.24f)
                                        )
                                    },
                                    onDrawSurface = {
                                        drawRect(Color.Black.copy(alpha = 0.45f))
                                    }
                                )
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                    showWhiteboxColorDialog = true
                                }
                                .testTag("hires_fullscreen_whitebox_color_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = com.example.ui.theme.VaultIcons.Palette,
                                contentDescription = "Zmień kolor tła produktu",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
            if (showWhiteboxColorDialog && isSealed && onChangeWhiteboxColor != null) {
                WhiteboxColorPickerOverlay(
                    imageUri = imageUri,
                    initialArgb = whiteboxPlateColorArgb,
                    onSelectColor = { chosenArgb ->
                        onChangeWhiteboxColor(chosenArgb)
                        showWhiteboxColorDialog = false
                    },
                    onDismiss = { showWhiteboxColorDialog = false }
                )
            }
        }
    }
}

@Composable
private fun WhiteboxColorPickerOverlay(
    imageUri: String?,
    initialArgb: Int?,
    onSelectColor: (Int?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var suggestedColors by remember(imageUri) { mutableStateOf<List<Int>>(emptyList()) }
    LaunchedEffect(imageUri) {
        suggestedColors = if (!imageUri.isNullOrBlank()) {
            SealedPlateColorStore.suggestColorsFromImage(context, imageUri, maxColors = 3)
        } else {
            emptyList()
        }
    }
    var hexInput by remember(initialArgb) {
        mutableStateOf(
            initialArgb?.let { String.format(java.util.Locale.US, "#%06X", it and 0xFFFFFF) } ?: ""
        )
    }
    val parsedColorArgb: Int? = remember(hexInput) {
        val clean = hexInput.trim().removePrefix("#")
        if (clean.length == 6 && clean.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }) {
            runCatching { (0xFF000000.toInt()) or clean.toInt(16) }.getOrNull()
        } else {
            null
        }
    }
    val dismissInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val cardInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(
                interactionSource = dismissInteraction,
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = VaultDialogShape,
            color = VaultSurfaceElevated,
            tonalElevation = 0.dp,
            shadowElevation = 18.dp,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .clickable(
                    interactionSource = cardInteraction,
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Kolor tła produktu",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = "Wybierz kolor z propozycji ze zdjęcia lub wpisz kod HEX.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                if (suggestedColors.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        suggestedColors.take(3).forEach { argb ->
                            val isSelected = parsedColorArgb != null && (parsedColorArgb and 0xFFFFFF) == (argb and 0xFFFFFF)
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        hexInput = String.format(java.util.Locale.US, "#%06X", argb and 0xFFFFFF)
                                    }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(parsedColorArgb?.let { Color(it) } ?: VaultSurfaceHighest)
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    )
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { raw ->
                            val filtered = raw.uppercase().filter { it == '#' || it.isDigit() || it in 'A'..'F' }.take(7)
                            hexInput = filtered
                        },
                        placeholder = { Text("#FFFFFF", color = TextMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = VaultBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            cursorColor = CyanAccent
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VaultDialogCancelButton(onClick = onDismiss)
                    if (initialArgb != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        VaultDialogCancelButton(
                            text = "Auto",
                            onClick = { onSelectColor(null) }
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    VaultDialogPrimaryButton(
                        text = "Zapisz",
                        enabled = parsedColorArgb != null,
                        onClick = {
                            parsedColorArgb?.let { onSelectColor(it) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun HiResTapHintDialog(
    onDismiss: () -> Unit
) {
    val pulseAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        try {
            repeat(2) {
                pulseAnim.animateTo(1f, tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                delay(160L)
                pulseAnim.animateTo(0f, tween(360, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                delay(220L)
            }
            delay(320L)
        } finally {
            onDismiss()
        }
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        val p = pulseAnim.value
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF141416).copy(alpha = 0.94f),
            shadowElevation = 16.dp,
            modifier = Modifier.clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 26.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                androidx.compose.foundation.Canvas(
                    modifier = Modifier.size(width = 96.dp, height = 88.dp)
                ) {
                    val pressScale = 1f - 0.06f * p
                    val cardW = 48.dp.toPx() * pressScale
                    val cardH = 66.dp.toPx() * pressScale
                    val left = (size.width - cardW) / 2f
                    val top = (size.height - cardH) / 2f
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.14f + 0.12f * p),
                        topLeft = androidx.compose.ui.geometry.Offset(left, top),
                        size = androidx.compose.ui.geometry.Size(cardW, cardH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(7.dp.toPx(), 7.dp.toPx())
                    )
                    drawRoundRect(
                        color = CyanAccent.copy(alpha = 0.35f + 0.50f * p),
                        topLeft = androidx.compose.ui.geometry.Offset(left, top),
                        size = androidx.compose.ui.geometry.Size(cardW, cardH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(7.dp.toPx(), 7.dp.toPx()),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx())
                    )
                    val tapCenter = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                    drawCircle(
                        color = Color.White.copy(alpha = (1f - p) * 0.42f),
                        radius = (7f + 18f * p).dp.toPx(),
                        center = tapCenter,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.94f),
                        radius = (7f - 2f * p).dp.toPx(),
                        center = tapCenter
                    )
                }
                Text(
                    text = "Kliknij na kartę, aby powiększyć.",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private val HintTextBorderSpacing = 6.dp

private enum class InstanceHintStep { Hidden, TapToEdit, SwipeToDelete }

@Composable
private fun DetailTopOledScrim(modifier: Modifier = Modifier) {
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    if (statusBarHeight > 0.dp) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(statusBarHeight + 48.dp)
                .background(
                    brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                        0.00f to Color.Black,
                        0.30f to Color.Black.copy(alpha = 0.88f),
                        0.55f to Color.Black.copy(alpha = 0.52f),
                        0.78f to Color.Black.copy(alpha = 0.18f),
                        0.92f to Color.Black.copy(alpha = 0.04f),
                        1.00f to Color.Transparent
                    )
                )
        )
    }
}

@Composable
private fun DetailBottomOledScrim(modifier: Modifier = Modifier) {
    val navBarHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    if (navBarHeight > 0.dp) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(navBarHeight + 96.dp)
                .background(
                    brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                        0.00f to Color.Transparent,
                        0.18f to Color.Black.copy(alpha = 0.05f),
                        0.36f to Color.Black.copy(alpha = 0.16f),
                        0.54f to Color.Black.copy(alpha = 0.36f),
                        0.72f to Color.Black.copy(alpha = 0.64f),
                        0.86f to Color.Black.copy(alpha = 0.88f),
                        1.00f to Color.Black
                    )
                )
        )
    }
}

@Composable
private fun rememberHintPulseAlpha(active: Boolean): Float {
    val alpha = remember { Animatable(1.0f) }
    LaunchedEffect(active) {
        if (!active) {
            alpha.snapTo(1.0f)
        } else {
            alpha.snapTo(1.0f)
            while (true) {
                alpha.animateTo(0.42f, tween(340, easing = FastOutSlowInEasing))
                alpha.animateTo(1.0f, tween(340, easing = FastOutSlowInEasing))
            }
        }
    }
    return alpha.value
}

@Composable
private fun rememberArtworkGlowColor(
    cacheKey: String,
    imageUri: String?
): Color {
    val context = LocalContext.current
    var extracted by remember(cacheKey, imageUri) {
        mutableStateOf(
            com.example.ui.util.SetImageColorExtractor.getCachedColor(cacheKey) ?: Color(0xFF4A5568)
        )
    }
    LaunchedEffect(cacheKey, imageUri) {
        if (imageUri.isNullOrBlank()) return@LaunchedEffect
        val cached = com.example.ui.util.SetImageColorExtractor.getCachedColor(cacheKey)
        if (cached != null) {
            extracted = cached
            return@LaunchedEffect
        }
        val req = coil.request.ImageRequest.Builder(context)
            .data(imageUri)
            .size(96, 96)
            .allowHardware(false)
            .build()
        val result = runCatching { coil.Coil.imageLoader(context).execute(req) }.getOrNull()
        val drawable = (result as? coil.request.SuccessResult)?.drawable
        if (drawable != null) {
            com.example.ui.util.SetImageColorExtractor.extractDominantAccentColor(cacheKey, drawable)?.let {
                extracted = it
            }
        }
    }
    val animated by androidx.compose.animation.animateColorAsState(
        targetValue = extracted,
        animationSpec = tween(durationMillis = 360),
        label = "detail_artwork_glow"
    )
    return animated
}

@Composable
private fun EditEntryTapHintDialog(
    onDismiss: () -> Unit
) {
    val pulseAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        try {
            repeat(2) {
                pulseAnim.animateTo(1f, tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                delay(160L)
                pulseAnim.animateTo(0f, tween(360, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                delay(220L)
            }
            delay(320L)
        } finally {
            onDismiss()
        }
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        val p = pulseAnim.value
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF141416).copy(alpha = 0.94f),
            shadowElevation = 16.dp,
            modifier = Modifier.clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 26.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                androidx.compose.foundation.Canvas(
                    modifier = Modifier.size(width = 148.dp, height = 64.dp)
                ) {
                    val pressScale = 1f - 0.04f * p
                    val pillW = 128.dp.toPx() * pressScale
                    val pillH = 38.dp.toPx() * pressScale
                    val left = (size.width - pillW) / 2f
                    val top = (size.height - pillH) / 2f
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.12f + 0.12f * p),
                        topLeft = androidx.compose.ui.geometry.Offset(left, top),
                        size = androidx.compose.ui.geometry.Size(pillW, pillH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx(), 12.dp.toPx())
                    )
                    drawRoundRect(
                        color = CyanAccent.copy(alpha = 0.35f + 0.50f * p),
                        topLeft = androidx.compose.ui.geometry.Offset(left, top),
                        size = androidx.compose.ui.geometry.Size(pillW, pillH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx())
                    )
                    val tapCenter = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                    drawCircle(
                        color = Color.White.copy(alpha = (1f - p) * 0.42f),
                        radius = (7f + 16f * p).dp.toPx(),
                        center = tapCenter,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.94f),
                        radius = (6.5f - 1.8f * p).dp.toPx(),
                        center = tapCenter
                    )
                }
                Text(
                    text = "Kliknij na egzemplarz, aby edytować.",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

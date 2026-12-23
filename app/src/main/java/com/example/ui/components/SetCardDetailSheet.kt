package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.example.domain.model.effectiveUnitPricePln
import com.example.domain.model.effectiveUnitPricePlnWithFallback
import com.example.domain.model.hasManualPriceOverride
import com.example.domain.model.normalizedRarityBucket
import com.example.domain.model.printVariantLabel
import com.example.domain.model.sortedPrintVariants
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
import com.example.ui.theme.VaultSurface
import com.example.ui.util.Formatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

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

    var editingEntry by remember(card.cardId) { mutableStateOf<CollectionItemEntity?>(null) }
    var selectedVariant by remember(activeCard.cardId) {
        mutableStateOf(variants.firstOrNull() ?: CardVariant.NORMAL)
    }
    var selectedCondition by remember(card.cardId) {
        mutableStateOf(CardCondition.NM)
    }
    var quantity by remember(card.cardId) { mutableIntStateOf(1) }
    var purchasePriceInput by remember(card.cardId) { mutableStateOf("") }
    var confirmBannerText by remember(card.cardId) { mutableStateOf<String?>(null) }

    LaunchedEffect(confirmBannerText) {
        if (confirmBannerText != null) {
            delay(2200L)
            confirmBannerText = null
        }
    }

    LaunchedEffect(activeCard.cardId) {
        if (editingEntry == null && selectedVariant !in variants) {
            selectedVariant = variants.firstOrNull() ?: CardVariant.NORMAL
        }
    }

    val predictiveBackProgress = remember { Animatable(0f) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = ObsidianBg,
        contentColor = TextPrimary,
        modifier = Modifier.graphicsLayer {
            translationY = predictiveBackProgress.value * size.height
        }
    ) {
        PredictiveBackHandler { progressFlow ->
            try {
                progressFlow.collect { backEvent ->
                    predictiveBackProgress.snapTo(backEvent.progress * 0.55f)
                }
                predictiveBackProgress.animateTo(1f, tween(130))
                onDismiss()
            } catch (_: CancellationException) {
                predictiveBackProgress.animateTo(0f, tween(130))
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeCard.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = activeCard.setName,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Zamknij szczegóły",
                        tint = TextSecondary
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CardArtwork(
                    card = activeCard,
                    highRes = true,
                    modifier = Modifier.width(114.dp)
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VaultSurface,
                    border = BorderStroke(1.dp, VaultBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        CardMetaRow(label = "Numer", value = activeCard.displayNumber)
                        CardMetaRow(label = "Rzadkość", value = normalizedRarity)
                        CardMetaRow(label = "Kategoria", value = activeCard.category)
                        if (showLanguageRow) {
                            val langText = if (activeCard.language.equals("ja", ignoreCase = true)) "JP" else "EN"
                            CardMetaRow(label = "Język", value = langText)
                        }
                        CardMetaRow(label = "ID", value = activeCard.effectiveApiCardId())
                    }
                }
            }

            // Pricing Card (Cardmarket + Manual Price Override + sibling variant fallback)
            val normalEur = activeCard.effectiveMarketPriceEur(CardVariant.NORMAL, priceType)
            val holoEur = activeCard.effectiveMarketPriceEur(CardVariant.HOLO, priceType)
            val (effectivePln, isFallbackPrice) = activeCard.effectiveUnitPricePlnWithFallback(
                variant = selectedVariant,
                eurPlnRate = eurPlnRate,
                siblingVariants = orderedPrintVariants,
                priceType = priceType
            )
            val isManualOverride = activeCard.hasManualPriceOverride()
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = VaultSurface,
                border = BorderStroke(1.dp, VaultBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                isManualOverride -> "Wycena (ręczna)"
                                isFallbackPrice -> "Wycena (z wersji podstawowej)"
                                else -> "Wycena Cardmarket"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isManualOverride) AmberNotice else TextSecondary
                        )
                        Text(
                            text = if (effectivePln != null) Formatters.formatPln(effectivePln) else "Brak ceny",
                            style = TabularNumberStyle.copy(
                                fontSize = MaterialTheme.typography.titleMedium.fontSize,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (effectivePln != null) ProfitEmerald else TextMuted
                        )
                    }

                    if (isManualOverride && normalEur != null) {
                        Text(
                            text = "Rynkowa Cardmarket: ${Formatters.formatPln(normalEur * eurPlnRate)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val cmProductId = activeCard.cardmarketProductId
                        if (cmProductId != null && cmProductId > 0L) {
                            val context = LocalContext.current
                            OutlinedButton(
                                onClick = {
                                    val url = "https://www.cardmarket.com/en/Pokemon/Products?idProduct=$cmProductId"
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }
                                },
                                border = BorderStroke(1.dp, VaultBorder),
                                shape = RoundedCornerShape(9.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .testTag("card_open_cardmarket_button")
                            ) {
                                Text(
                                    text = "Cardmarket",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = CyanAccent,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        if (onSetManualPrice != null) {
                            OutlinedButton(
                                onClick = { showManualPriceDialog = true },
                                border = BorderStroke(1.dp, VaultBorder),
                                shape = RoundedCornerShape(9.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .testTag("card_override_price_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = null,
                                    tint = TextPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (isManualOverride) "Zmień cenę" else "Nadpisz cenę",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (onEditCustom != null) {
                            OutlinedButton(
                                onClick = onEditCustom,
                                border = BorderStroke(1.dp, VaultBorder),
                                shape = RoundedCornerShape(9.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = null,
                                    tint = TextPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Edytuj",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Inline Add / Edit Collection Form (unified inside the same sheet)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = VaultSurface,
                border = BorderStroke(
                    1.dp,
                    if (editingEntry != null) CyanAccent.copy(alpha = 0.55f) else VaultBorder
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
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

                    // Finish variant selector
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        variants.forEach { variant ->
                            InlineOptionChip(
                                label = variant.labelPl,
                                selected = selectedVariant == variant,
                                accentColor = if (variant == CardVariant.REVERSE_HOLO) ReverseHoloViolet else TextPrimary,
                                onClick = { selectedVariant = variant },
                                modifier = Modifier.testTag("variant_chip_${variant.name.lowercase()}")
                            )
                        }
                    }

                    // Condition selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CardCondition.entries.forEach { condition ->
                            InlineOptionChip(
                                label = condition.label,
                                selected = selectedCondition == condition,
                                onClick = { selectedCondition = condition },
                                fillMaxWidth = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("condition_chip_${condition.name.lowercase()}")
                            )
                        }
                    }

                    // Quantity + Purchase Price in one compact row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = androidx.compose.ui.graphics.Color.Transparent,
                            border = BorderStroke(1.dp, VaultBorder),
                            modifier = Modifier.height(56.dp)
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
                                    text = "Zakup",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                    maxLines = 1
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanAccent,
                                unfocusedBorderColor = VaultBorder,
                                focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                                unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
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
                                confirmBannerText = "✓ Zapisano zmiany (×$quantity)"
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
                                confirmBannerText = "✓ Dodano do kolekcji (×$quantity)"
                                quantity = 1
                                purchasePriceInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TextPrimary,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(vertical = 11.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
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

                    AnimatedVisibility(
                        visible = confirmBannerText != null,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(250))
                    ) {
                        confirmBannerText?.let { msg ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = ProfitEmeraldBg,
                                border = BorderStroke(1.dp, ProfitEmerald.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = ProfitEmerald,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (ownedGroup != null && ownedGroup.entries.isNotEmpty()) {
                HorizontalDivider(color = VaultBorder)

                Text(
                    text = "Twoje egzemplarze (${ownedGroup.totalQuantity})",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )

                ownedGroup.entries.forEach { detail ->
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
                        append("${variant.labelPl} · ${entry.condition} · ×${entry.quantity}")
                    }
                    val isBeingEdited = editingEntry?.id == entry.id
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = VaultSurface,
                        border = BorderStroke(1.dp, if (isBeingEdited) CyanAccent else VaultBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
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

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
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
                                    },
                                    modifier = Modifier
                                        .size(42.dp)
                                        .testTag("edit_entry_${entry.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = "Edytuj egzemplarz",
                                        tint = CyanAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (editingEntry?.id == entry.id) {
                                            editingEntry = null
                                        }
                                        onDeleteEntry(entry.id)
                                    },
                                    modifier = Modifier
                                        .size(42.dp)
                                        .testTag("delete_entry_${entry.id}")
                                ) {
                                    Icon(
                                        imageVector = com.example.ui.theme.VaultIcons.DeleteOutlined,
                                        contentDescription = "Usuń egzemplarz",
                                        tint = LossCoral,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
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
        shape = RoundedCornerShape(8.dp),
        color = if (selected) accentColor else androidx.compose.ui.graphics.Color.Transparent,
        border = BorderStroke(1.dp, if (selected) accentColor else VaultBorder),
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) ObsidianBg else TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (fillMaxWidth) {
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 7.dp)
            } else {
                Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
            }
        )
    }
}

@Composable
private fun CardMetaRow(label: String, value: String) {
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
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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

    var editingEntry by remember(sealed.sealedId) { mutableStateOf<SealedCollectionItemEntity?>(null) }
    var selectedCondition by remember(sealed.sealedId) { mutableStateOf(CardCondition.NM) }
    var quantity by remember(sealed.sealedId) { mutableIntStateOf(1) }
    var purchasePriceInput by remember(sealed.sealedId) { mutableStateOf("") }
    var confirmBannerText by remember(sealed.sealedId) { mutableStateOf<String?>(null) }

    LaunchedEffect(confirmBannerText) {
        if (confirmBannerText != null) {
            delay(2200L)
            confirmBannerText = null
        }
    }

    val predictiveBackProgress = remember { Animatable(0f) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = ObsidianBg,
        contentColor = TextPrimary,
        modifier = Modifier.graphicsLayer {
            translationY = predictiveBackProgress.value * size.height
        }
    ) {
        PredictiveBackHandler { progressFlow ->
            try {
                progressFlow.collect { backEvent ->
                    predictiveBackProgress.snapTo(backEvent.progress * 0.55f)
                }
                predictiveBackProgress.animateTo(1f, tween(130))
                onDismiss()
            } catch (_: CancellationException) {
                predictiveBackProgress.animateTo(0f, tween(130))
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sealed.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${sealed.setName} (${sealed.setCode})",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("sealed_detail_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Zamknij szczegóły",
                        tint = TextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SealedArtwork(
                    sealed = sealed,
                    modifier = Modifier.width(114.dp)
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VaultSurface,
                    border = BorderStroke(1.dp, VaultBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CardMetaRow(label = "Set", value = sealed.setName)
                        if (!sealed.sealedId.startsWith("custom_sealed_") && !sealed.setCode.equals("CUSTOM", ignoreCase = true)) {
                            CardMetaRow(label = "Kod setu", value = sealed.setCode)
                        }
                        if (showLanguageRow) {
                            CardMetaRow(
                                label = "Język",
                                value = if (sealed.language.equals("ja", ignoreCase = true)) "JP" else "EN"
                            )
                        }
                    }
                }
            }

            // Pricing Card (Cardmarket + Manual Price Override)
            val marketEur = sealed.effectiveMarketPriceEur(priceType)
            val effectivePln = sealed.effectiveUnitPricePln(eurPlnRate = eurPlnRate, priceType = priceType)
            val isManualOverride = sealed.hasManualPriceOverride()
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = VaultSurface,
                border = BorderStroke(1.dp, VaultBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isManualOverride) "Wycena (ręczna)" else "Wycena Cardmarket",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isManualOverride) AmberNotice else TextSecondary
                        )
                        Text(
                            text = if (effectivePln != null) Formatters.formatPln(effectivePln) else "Brak ceny",
                            style = TabularNumberStyle.copy(
                                fontSize = MaterialTheme.typography.titleMedium.fontSize,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (effectivePln != null) ProfitEmerald else TextMuted
                        )
                    }

                    if (isManualOverride && marketEur != null) {
                        Text(
                            text = "Rynkowa Cardmarket: ${Formatters.formatPln(marketEur * eurPlnRate)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val sealedCmId = sealed.cardmarketProductId
                        if (sealedCmId != null && sealedCmId > 0L) {
                            val context = LocalContext.current
                            OutlinedButton(
                                onClick = {
                                    val url = "https://www.cardmarket.com/en/Pokemon/Products?idProduct=$sealedCmId"
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }
                                },
                                border = BorderStroke(1.dp, VaultBorder),
                                shape = RoundedCornerShape(9.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .testTag("sealed_open_cardmarket_button")
                            ) {
                                Text(
                                    text = "Cardmarket",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = CyanAccent,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        if (onSetManualPrice != null) {
                            OutlinedButton(
                                onClick = { showManualPriceDialog = true },
                                border = BorderStroke(1.dp, VaultBorder),
                                shape = RoundedCornerShape(9.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .testTag("sealed_override_price_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = null,
                                    tint = TextPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (isManualOverride) "Zmień cenę" else "Nadpisz cenę",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (onEditCustom != null) {
                            OutlinedButton(
                                onClick = onEditCustom,
                                border = BorderStroke(1.dp, VaultBorder),
                                shape = RoundedCornerShape(9.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = null,
                                    tint = TextPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Edytuj",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Inline Add / Edit Sealed Form
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = VaultSurface,
                border = BorderStroke(
                    1.dp,
                    if (editingEntry != null) CyanAccent.copy(alpha = 0.55f) else VaultBorder
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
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
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CardCondition.entries.forEach { condition ->
                            InlineOptionChip(
                                label = condition.label,
                                selected = selectedCondition == condition,
                                onClick = { selectedCondition = condition },
                                fillMaxWidth = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sealed_condition_chip_${condition.name.lowercase()}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = androidx.compose.ui.graphics.Color.Transparent,
                            border = BorderStroke(1.dp, VaultBorder),
                            modifier = Modifier.height(56.dp)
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
                                    text = "Zakup",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                    maxLines = 1
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanAccent,
                                unfocusedBorderColor = VaultBorder,
                                focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                                unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                        )
                    }

                    Button(
                        onClick = {
                            val parsedPrice = purchasePriceInput.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                            val currentEdit = editingEntry
                            if (currentEdit != null) {
                                onConfirmEdit(currentEdit.id, selectedCondition, quantity, parsedPrice)
                                confirmBannerText = "✓ Zapisano zmiany (×$quantity)"
                                editingEntry = null
                                quantity = 1
                                purchasePriceInput = ""
                            } else {
                                onConfirmAdd(selectedCondition, quantity, parsedPrice)
                                confirmBannerText = "✓ Dodano do kolekcji (×$quantity)"
                                quantity = 1
                                purchasePriceInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TextPrimary,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(vertical = 11.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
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

                    AnimatedVisibility(
                        visible = confirmBannerText != null,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(250))
                    ) {
                        confirmBannerText?.let { msg ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = ProfitEmeraldBg,
                                border = BorderStroke(1.dp, ProfitEmerald.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = ProfitEmerald,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (ownedGroup != null && ownedGroup.entries.isNotEmpty()) {
                HorizontalDivider(color = VaultBorder)

                Text(
                    text = "Twoje sztuki (${ownedGroup.totalQuantity})",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )

                ownedGroup.entries.forEach { entry ->
                    val isBeingEdited = editingEntry?.id == entry.id
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = VaultSurface,
                        border = BorderStroke(1.dp, if (isBeingEdited) CyanAccent else VaultBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Produkt · ${entry.condition} · ×${entry.quantity}",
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

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        editingEntry = entry
                                        selectedCondition = runCatching { CardCondition.valueOf(entry.condition) }
                                            .getOrDefault(CardCondition.NM)
                                        quantity = entry.quantity.coerceIn(1, 99)
                                        purchasePriceInput = if (entry.purchasePricePln > 0.0) {
                                            String.format(java.util.Locale.US, "%.2f", entry.purchasePricePln)
                                        } else {
                                            ""
                                        }
                                    },
                                    modifier = Modifier
                                        .size(42.dp)
                                        .testTag("edit_sealed_entry_${entry.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = "Edytuj produkt",
                                        tint = CyanAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (editingEntry?.id == entry.id) {
                                            editingEntry = null
                                        }
                                        onDeleteEntry(entry.id)
                                    },
                                    modifier = Modifier
                                        .size(42.dp)
                                        .testTag("delete_sealed_entry_${entry.id}")
                                ) {
                                    Icon(
                                        imageVector = com.example.ui.theme.VaultIcons.DeleteOutlined,
                                        contentDescription = "Usuń produkt",
                                        tint = LossCoral,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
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
        containerColor = VaultSurface,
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
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { raw ->
                        if (raw.all { it.isDigit() || it == '.' || it == ',' }) {
                            inputText = raw
                        }
                    },
                    label = { Text("Cena za 1 szt.") },
                    placeholder = { Text("np. 49.99") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanAccent,
                        unfocusedBorderColor = VaultBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = CyanAccent,
                        unfocusedLabelColor = TextSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_price_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = inputText.trim().replace(',', '.').toDoubleOrNull()
                    onSave(parsed?.takeIf { it > 0.0 })
                },
                border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.55f)),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = CyanAccent
                )
            ) {
                Text("Zapisz", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if ((currentManualPln ?: 0.0) > 0.0) {
                    Button(
                        onClick = { onSave(null) },
                        border = BorderStroke(1.dp, LossCoral.copy(alpha = 0.55f)),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            contentColor = LossCoral
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Usuń nadpisanie")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Anuluj", color = TextSecondary)
                }
            }
        }
    )
}

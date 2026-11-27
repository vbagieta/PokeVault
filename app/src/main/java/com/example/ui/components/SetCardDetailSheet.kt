package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionItemEntity
import com.example.domain.model.CardVariant
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.DisplayCurrency
import com.example.domain.model.GroupedCollectionCard
import com.example.domain.model.availableVariants
import com.example.domain.model.cardLanguage
import com.example.domain.model.effectiveApiCardId
import com.example.domain.model.effectiveApiSetId
import com.example.domain.model.normalizedRarityBucket
import com.example.domain.model.priceEurForVariant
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
import com.example.ui.util.Formatters

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SetCardDetailSheet(
    card: CardCatalogEntity,
    ownedGroup: GroupedCollectionCard?,
    preferredCurrency: DisplayCurrency,
    eurPlnRate: Double,
    priceType: CardmarketPriceType = CardmarketPriceType.TREND,
    showLanguageRow: Boolean = true,
    onDismiss: () -> Unit,
    onAddCopy: () -> Unit,
    onEditEntry: (CollectionItemEntity) -> Unit,
    onDeleteEntry: (Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isOwned = (ownedGroup?.totalQuantity ?: 0) > 0
    val normalizedRarity = card.normalizedRarityBucket()
    val variants = card.availableVariants()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianBg,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = card.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${card.setName} (${card.effectiveApiSetId().uppercase()}) · ${card.displayNumber}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Zamknij szczegóły",
                        tint = TextSecondary
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isOwned) ProfitEmeraldBg else AmoledBlack,
                border = BorderStroke(1.dp, if (isOwned) ProfitEmerald.copy(alpha = 0.5f) else VaultBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isOwned) "Status: Zebrana w kolekcji" else "Status: Brak w kolekcji",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isOwned) ProfitEmerald else TextSecondary
                    )
                    if (ownedGroup != null) {
                        Text(
                            text = "×${ownedGroup.totalQuantity}",
                            style = TabularNumberStyle.copy(
                                fontSize = MaterialTheme.typography.labelLarge.fontSize,
                                fontWeight = FontWeight.Bold
                            ),
                            color = ProfitEmerald
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CardArtwork(
                    card = card,
                    highRes = true,
                    modifier = Modifier.width(124.dp)
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AmoledBlack,
                    border = BorderStroke(1.dp, VaultBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Dane karty",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        CardMetaRow(label = "Numer", value = card.displayNumber)
                        CardMetaRow(label = "Rzadkość", value = normalizedRarity)
                        CardMetaRow(label = "Kategoria", value = card.category)
                        if (showLanguageRow) {
                            val langText = when (card.language.lowercase()) {
                                "ja" -> "Japoński (JP)"
                                "zh-tw" -> "Chiński trad. (TW)"
                                "zh-cn" -> "Chiński uproszcz. (CN)"
                                else -> "${card.cardLanguage().labelPl} (EN)"
                            }
                            CardMetaRow(label = "Język", value = langText)
                        }
                        CardMetaRow(label = "ID", value = card.effectiveApiCardId())
                    }
                }
            }

            // Full-width Cardmarket pricing card for clean PLN & EUR alignment without cramped wrapping
            val primaryVariant = if (card.hasNormal) CardVariant.NORMAL else CardVariant.HOLO
            val activeEur = card.priceEurForVariant(primaryVariant, priceType)
            val secondaryCurrency = if (preferredCurrency == DisplayCurrency.PLN) {
                DisplayCurrency.EUR
            } else {
                DisplayCurrency.PLN
            }
            val shownPrimary = if (preferredCurrency == DisplayCurrency.PLN) {
                activeEur * eurPlnRate
            } else {
                activeEur
            }
            val shownSecondary = if (secondaryCurrency == DisplayCurrency.PLN) {
                activeEur * eurPlnRate
            } else {
                activeEur
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AmoledBlack,
                border = BorderStroke(
                    1.dp,
                    if (activeEur > 0.0) ProfitEmerald.copy(alpha = 0.28f) else VaultBorder
                ),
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
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Wycena Cardmarket (${priceType.shortLabel})",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                            Text(
                                text = "Aktualizacja: ${Formatters.formatTimestamp(card.priceUpdatedAt)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = if (activeEur > 0.0) {
                                    Formatters.formatMoney(shownPrimary, preferredCurrency)
                                } else {
                                    "—"
                                },
                                style = TabularNumberStyle.copy(
                                    fontSize = MaterialTheme.typography.titleLarge.fontSize,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (activeEur > 0.0) ProfitEmerald else TextMuted,
                                maxLines = 1
                            )
                            if (activeEur > 0.0) {
                                Text(
                                    text = "≈ ${Formatters.formatMoney(shownSecondary, secondaryCurrency)}",
                                    style = TabularNumberStyle.copy(fontSize = 11.sp),
                                    color = TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    val stdEur = card.trendEur?.takeIf { it > 0.0 }
                    val holoEur = card.trendHoloEur?.takeIf { it > 0.0 }
                    val lowStdEur = card.lowEur?.takeIf { it > 0.0 }
                    val lowHoloEur = card.lowHoloEur?.takeIf { it > 0.0 }
                    val avg7Eur = card.avg7Eur?.takeIf { it > 0.0 }

                    if (stdEur != null || holoEur != null || lowStdEur != null || lowHoloEur != null || avg7Eur != null) {
                        HorizontalDivider(color = VaultBorderSubtle)
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            if (stdEur != null) {
                                CardmarketPriceRow(
                                    label = "Trend Std",
                                    eurAmount = stdEur,
                                    eurPlnRate = eurPlnRate,
                                    highlight = priceType == CardmarketPriceType.TREND
                                )
                            }
                            if (holoEur != null) {
                                CardmarketPriceRow(
                                    label = "Trend Holo",
                                    eurAmount = holoEur,
                                    eurPlnRate = eurPlnRate,
                                    accentColor = TextPrimary
                                )
                            }
                            if (lowStdEur != null) {
                                CardmarketPriceRow(
                                    label = "Low Std",
                                    eurAmount = lowStdEur,
                                    eurPlnRate = eurPlnRate,
                                    highlight = priceType == CardmarketPriceType.LOW
                                )
                            }
                            if (lowHoloEur != null) {
                                CardmarketPriceRow(
                                    label = "Low Holo",
                                    eurAmount = lowHoloEur,
                                    eurPlnRate = eurPlnRate
                                )
                            }
                            if (avg7Eur != null) {
                                CardmarketPriceRow(
                                    label = "Śr. 7 dni",
                                    eurAmount = avg7Eur,
                                    eurPlnRate = eurPlnRate
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Dostępne warianty w secie",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    variants.forEach { variant ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = AmoledBlack,
                            border = BorderStroke(1.dp, VaultBorder)
                        ) {
                            Text(
                                text = variant.labelPl,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (variant == CardVariant.REVERSE_HOLO) ReverseHoloViolet else TextPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (ownedGroup != null && ownedGroup.entries.isNotEmpty()) {
                HorizontalDivider(color = VaultBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Twoje egzemplarze (${ownedGroup.entries.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    ProfitLossBadge(
                        profitLossPln = ownedGroup.profitLossPln,
                        profitLossPercent = ownedGroup.profitLossPercent,
                        currency = preferredCurrency,
                        eurPlnRate = eurPlnRate,
                        compact = true
                    )
                }

                ownedGroup.entries.forEach { detail ->
                    val entry = detail.item
                    val variant = runCatching { CardVariant.valueOf(entry.variant) }.getOrDefault(CardVariant.NORMAL)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AmoledBlack,
                        border = BorderStroke(1.dp, VaultBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "${variant.labelPl} · ${entry.condition} · ×${entry.quantity}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (variant == CardVariant.REVERSE_HOLO) ReverseHoloViolet else CyanAccent
                                )
                                val shownVal = if (preferredCurrency == DisplayCurrency.PLN) {
                                    detail.totalValuePln
                                } else {
                                    detail.totalValueEur
                                }
                                Text(
                                    text = "Wycena: ${Formatters.formatMoney(shownVal, preferredCurrency)} · Zakup: ${Formatters.formatMoney(entry.purchasePricePln, DisplayCurrency.PLN)}/szt.",
                                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                    color = TextSecondary
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onEditEntry(entry) },
                                    modifier = Modifier
                                        .size(48.dp)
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
                                    onClick = { onDeleteEntry(entry.id) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("delete_entry_${entry.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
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

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(
                    onClick = onAddCopy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TextPrimary,
                        contentColor = ObsidianBg
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("set_card_add_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isOwned) "Dodaj kolejny egzemplarz" else "Dodaj do kolekcji",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Text(
                        text = "Zamknij",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun CardmarketPriceRow(
    label: String,
    eurAmount: Double,
    eurPlnRate: Double,
    highlight: Boolean = false,
    accentColor: Color = TextSecondary
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (highlight) TextPrimary else TextMuted,
            modifier = Modifier.padding(end = 8.dp)
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Formatters.formatMoney(eurAmount * eurPlnRate, DisplayCurrency.PLN),
                style = TabularNumberStyle.copy(
                    fontSize = 12.sp,
                    fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (highlight) ProfitEmerald else accentColor,
                maxLines = 1
            )
            Text(
                text = "·",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
            Text(
                text = Formatters.formatMoney(eurAmount, DisplayCurrency.EUR),
                style = TabularNumberStyle.copy(fontSize = 12.sp),
                color = TextSecondary,
                maxLines = 1
            )
        }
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

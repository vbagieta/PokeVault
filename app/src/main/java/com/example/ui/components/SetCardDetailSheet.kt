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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionItemEntity
import com.example.domain.model.CardVariant
import com.example.domain.model.GroupedCollectionCard
import com.example.domain.model.availableVariants
import com.example.domain.model.cardLanguage
import com.example.domain.model.effectiveApiCardId
import com.example.domain.model.effectiveApiSetId
import com.example.domain.model.normalizedRarityBucket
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
import com.example.ui.util.Formatters

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SetCardDetailSheet(
    card: CardCatalogEntity,
    ownedGroup: GroupedCollectionCard?,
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
                            val langText = if (card.language.equals("ja", ignoreCase = true)) {
                                "Japoński (JP)"
                            } else {
                                "${card.cardLanguage().labelPl} (EN)"
                            }
                            CardMetaRow(label = "Język", value = langText)
                        }
                        CardMetaRow(label = "ID", value = card.effectiveApiCardId())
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

                Text(
                    text = "Twoje egzemplarze (${ownedGroup.entries.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )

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
                                Text(
                                    text = "Dodano: ${Formatters.formatTimestamp(entry.addedAt)}",
                                    style = MaterialTheme.typography.bodySmall,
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

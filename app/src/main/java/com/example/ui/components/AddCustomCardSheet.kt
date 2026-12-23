package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CustomSetEntry
import com.example.data.local.SealedProductEntity
import com.example.domain.model.CardVariant
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.LossCoral
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VaultBorder
import com.example.ui.theme.VaultSurface
import com.example.ui.theme.VaultSurfaceElevated
import kotlin.coroutines.cancellation.CancellationException

enum class CustomItemMode {
    CARD,
    PRODUCT
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddCustomCardSheet(
    customSets: List<CustomSetEntry> = emptyList(),
    initialMode: CustomItemMode = CustomItemMode.CARD,
    editingCard: CardCatalogEntity? = null,
    editingSealed: SealedProductEntity? = null,
    onDismiss: () -> Unit,
    onNavigateToSettings: () -> Unit = {},
    onBackProgressChanged: (Float) -> Unit = {},
    onConfirmCard: (
        name: String,
        setName: String,
        number: String,
        imageUri: Uri?,
        cardmarketId: Long?,
        manualPricePln: Double?,
        purchasePricePln: Double?,
        language: String,
        variant: CardVariant,
        rarity: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onConfirmProduct: (
        name: String,
        setName: String,
        imageUri: Uri?,
        cardmarketId: Long?,
        manualPricePln: Double?,
        purchasePricePln: Double?,
        language: String
    ) -> Unit = { _, _, _, _, _, _, _ -> }
) {
    val isEditingCard = editingCard != null
    val isEditingSealed = editingSealed != null
    val isEditing = isEditingCard || isEditingSealed

    var mode by remember(isEditingCard, isEditingSealed, initialMode) {
        mutableStateOf(
            when {
                isEditingCard -> CustomItemMode.CARD
                isEditingSealed -> CustomItemMode.PRODUCT
                else -> initialMode
            }
        )
    }

    var name by remember(editingCard, editingSealed) {
        mutableStateOf(editingCard?.name ?: editingSealed?.name ?: "")
    }
    var selectedSet by remember(customSets, editingCard, editingSealed) {
        val targetSetName = editingCard?.setName ?: editingSealed?.setName
        mutableStateOf(
            customSets.firstOrNull {
                targetSetName != null && it.name.equals(targetSetName, ignoreCase = true)
            } ?: customSets.firstOrNull()
        )
    }
    var number by remember(editingCard) {
        mutableStateOf(editingCard?.displayNumber ?: editingCard?.localId ?: "")
    }
    var rarityInput by remember(editingCard) {
        mutableStateOf(editingCard?.rarity?.takeUnless { it.equals("Custom", ignoreCase = true) } ?: "")
    }
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    val existingImageModel: Any? = imageUri ?: editingCard?.imageUrl ?: editingSealed?.imageUrl
    var selectedVariant by remember { mutableStateOf(CardVariant.NORMAL) }
    var cardmarketIdInput by remember(editingCard, editingSealed) {
        mutableStateOf((editingCard?.cardmarketProductId ?: editingSealed?.cardmarketProductId)?.toString() ?: "")
    }
    var priceInput by remember(editingCard, editingSealed) {
        val p = editingCard?.manualPricePln ?: editingSealed?.manualPricePln
        mutableStateOf(p?.takeIf { it > 0.0 }?.toString() ?: "")
    }
    var purchasePriceInput by remember { mutableStateOf("") }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            imageUri = uri
        }
    }

    val isProduct = mode == CustomItemMode.PRODUCT
    val canSubmit = selectedSet != null &&
        name.trim().isNotEmpty() &&
        (isProduct || number.trim().isNotEmpty())

    val predictiveBackProgress = remember { Animatable(0f) }
    LaunchedEffect(predictiveBackProgress.value) {
        onBackProgressChanged(predictiveBackProgress.value)
    }
    DisposableEffect(Unit) {
        onDispose { onBackProgressChanged(0f) }
    }
    PredictiveBackHandler { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                predictiveBackProgress.snapTo(backEvent.progress.coerceIn(0f, 1f))
            }
            predictiveBackProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 220,
                    easing = androidx.compose.animation.core.FastOutSlowInEasing
                )
            )
            onBackProgressChanged(0f)
            onDismiss()
        } catch (_: CancellationException) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                predictiveBackProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = 180,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing
                    )
                )
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Color.White.copy(alpha = 0.45f),
        unfocusedBorderColor = VaultBorder,
        focusedContainerColor = ObsidianBg.copy(alpha = 0.55f),
        unfocusedContainerColor = ObsidianBg.copy(alpha = 0.35f),
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = TextSecondary,
        unfocusedLabelColor = TextMuted,
        cursorColor = TextPrimary
    )

    Surface(
        color = ObsidianBg,
        contentColor = TextPrimary,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = predictiveBackProgress.value
                translationX = p * size.width
                shape = RoundedCornerShape((p * 24f).dp)
                clip = p > 0f
            }
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            VaultTopHeader(
                title = when {
                    isEditingCard -> "Edytuj własną kartę"
                    isEditingSealed -> "Edytuj własny produkt"
                    isProduct -> "Dodaj własny produkt"
                    else -> "Dodaj własną kartę"
                },
                subtitle = when {
                    isEditingCard -> "Zaktualizuj dane swojej karty w kolekcji"
                    isEditingSealed -> "Zaktualizuj dane swojego produktu w kolekcji"
                    isProduct -> "Uzupełnij dane i zapisz produkt lokalnie"
                    else -> "Uzupełnij dane i zapisz kartę lokalnie"
                },
                onOpenSettings = onNavigateToSettings
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Karta / Produkt switcher (hidden while editing existing item)
            if (!isEditing) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CustomOptionChip(
                        label = "Karta",
                        selected = !isProduct,
                        onClick = { mode = CustomItemMode.CARD },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_item_mode_card")
                    )
                    CustomOptionChip(
                        label = "Produkt",
                        selected = isProduct,
                        onClick = { mode = CustomItemMode.PRODUCT },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_item_mode_product")
                    )
                }
            }

            // Photo preview + picker card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = VaultSurface,
                border = BorderStroke(1.dp, VaultBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { photoPickerLauncher.launch("image/*") }
                        .padding(14.dp)
                        .testTag("custom_card_pick_photo"),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(if (isProduct) 84.dp else 76.dp)
                            .aspectRatio(if (isProduct) 1f else 63f / 88f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(VaultSurfaceElevated)
                            .border(
                                1.dp,
                                if (existingImageModel != null) Color.White.copy(alpha = 0.25f) else VaultBorder,
                                RoundedCornerShape(10.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (existingImageModel != null) {
                            AsyncImage(
                                model = existingImageModel,
                                contentDescription = if (isProduct) "Podgląd produktu" else "Podgląd karty",
                                contentScale = if (isProduct) ContentScale.Fit else ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = when {
                                existingImageModel != null -> "Zmień zdjęcie"
                                isProduct -> "Zdjęcie produktu"
                                else -> "Zdjęcie karty"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = if (existingImageModel == null) {
                                "Dotknij, aby wybrać grafikę z galerii."
                            } else {
                                "Zdjęcie zostało załadowane lokalnie."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            }

            // Core info card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = VaultSurface,
                border = BorderStroke(1.dp, VaultBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (isProduct) "Dane produktu" else "Dane karty",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(if (isProduct) "Nazwa produktu" else "Nazwa karty") },
                        placeholder = {
                            Text(
                                if (isProduct) "np. Elite Trainer Box" else "np. Pikachu ex",
                                color = TextMuted
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("custom_card_name_input")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Twoje sety",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        if (customSets.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                customSets.forEach { preset ->
                                    val selected = selectedSet?.name?.equals(preset.name, ignoreCase = true) == true
                                    CustomOptionChip(
                                        label = "${preset.name} (${preset.badge})",
                                        selected = selected,
                                        onClick = { selectedSet = preset }
                                    )
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = LossCoral.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, LossCoral.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Brak custom setów. Dodaj najpierw set w Ustawieniach.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LossCoral,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }

                    if (!isProduct) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = number,
                                onValueChange = { number = it },
                                label = { Text("Numer") },
                                placeholder = { Text("001/132", color = TextMuted) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("custom_card_number_input")
                            )

                            OutlinedTextField(
                                value = rarityInput,
                                onValueChange = { rarityInput = it },
                                label = { Text("Wariant / rzadkość") },
                                placeholder = { Text("np. Art Rare", color = TextMuted) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors,
                                modifier = Modifier
                                    .weight(1.3f)
                                    .heightIn(min = 52.dp)
                                    .testTag("custom_card_rarity_input")
                            )
                        }

                        if (!isEditing) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Wykończenie",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(CardVariant.NORMAL, CardVariant.HOLO, CardVariant.REVERSE_HOLO).forEach { variant ->
                                        CustomOptionChip(
                                            label = variant.labelPl,
                                            selected = selectedVariant == variant,
                                            onClick = { selectedVariant = variant },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Optional pricing & Cardmarket card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = VaultSurface,
                border = BorderStroke(1.dp, VaultBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Wycena i link (opcjonalne)",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )

                    OutlinedTextField(
                        value = cardmarketIdInput,
                        onValueChange = { raw -> cardmarketIdInput = raw.filter { it.isDigit() } },
                        label = { Text("Cardmarket ID") },
                        placeholder = { Text("np. 851072", color = TextMuted) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("custom_card_cm_id_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = priceInput,
                            onValueChange = { raw ->
                                priceInput = raw.filter { it.isDigit() || it == '.' || it == ',' }
                            },
                            label = { Text("Cena") },
                            placeholder = { Text("0.00", color = TextMuted) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .testTag("custom_card_price_input")
                        )
                        if (!isEditing) {
                            OutlinedTextField(
                                value = purchasePriceInput,
                                onValueChange = { raw ->
                                    purchasePriceInput = raw.filter { it.isDigit() || it == '.' || it == ',' }
                                },
                                label = { Text("Cena zakupu") },
                                placeholder = { Text("0.00", color = TextMuted) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("custom_card_purchase_price_input")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Button(
                onClick = {
                    val chosenSet = selectedSet ?: return@Button
                    val cmId = cardmarketIdInput.trim().toLongOrNull()
                    val price = priceInput.trim().replace(',', '.').toDoubleOrNull()
                    val purchase = purchasePriceInput.trim().replace(',', '.').toDoubleOrNull()
                    if (isProduct) {
                        onConfirmProduct(
                            name,
                            chosenSet.name,
                            imageUri,
                            cmId,
                            price,
                            purchase,
                            chosenSet.language
                        )
                    } else {
                        val finalRarity = rarityInput.trim().ifEmpty { "Custom" }
                        onConfirmCard(
                            name,
                            chosenSet.name,
                            number,
                            imageUri,
                            cmId,
                            price,
                            purchase,
                            chosenSet.language,
                            selectedVariant,
                            finalRarity
                        )
                    }
                },
                enabled = canSubmit,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color.White),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black,
                    disabledContainerColor = Color.White,
                    disabledContentColor = Color.Black
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("custom_card_save_button")
            ) {
                Text(
                    text = if (isEditing) "Zapisz zmiany" else "Dodaj do kolekcji",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.navigationBarsPadding())
            }
        }
    }
}

@Composable
private fun CustomOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) TextPrimary else ObsidianBg.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, if (selected) TextPrimary else VaultBorder),
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) ObsidianBg else TextPrimary,
                maxLines = 1
            )
        }
    }
}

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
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
import com.example.ui.theme.VaultBorderSubtle
import com.example.ui.theme.VaultSurface
import com.example.ui.theme.VaultSurfaceElevated
import com.example.ui.theme.VaultSurfaceHighest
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
    var setNameInput by remember(editingCard, editingSealed) {
        mutableStateOf(
            (editingCard?.setName ?: editingSealed?.setName)
                ?.takeUnless { it.equals("Custom", ignoreCase = true) }
                ?: ""
        )
    }
    var selectedLanguage by remember(editingCard, editingSealed) {
        val raw = (editingCard?.language ?: editingSealed?.language ?: "en").lowercase()
        mutableStateOf(
            when {
                raw.startsWith("j") -> "ja"
                raw.startsWith("z") -> "zh"
                else -> "en"
            }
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
    val canSubmit = name.trim().isNotEmpty() &&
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
        focusedBorderColor = Color.White.copy(alpha = 0.28f),
        unfocusedBorderColor = Color.Transparent,
        focusedContainerColor = VaultSurfaceHighest,
        unfocusedContainerColor = VaultSurfaceHighest,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = TextSecondary,
        unfocusedLabelColor = TextMuted,
        cursorColor = TextPrimary
    )

    val customBackdrop = rememberLayerBackdrop()
    var blockModeSwipe by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerHeightDp = with(density) { headerHeightPx.toDp() }.coerceAtLeast(if (isEditing) 84.dp else 132.dp)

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
        androidx.compose.runtime.CompositionLocalProvider(
            LocalBlockParentTabSwipe provides { blocked -> blockModeSwipe = blocked }
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (!isEditing) {
                        Modifier.horizontalTabSwipeGesture(
                            enabled = !blockModeSwipe,
                            currentIndex = if (isProduct) 1 else 0,
                            itemCount = 2,
                            onSelectIndex = { idx ->
                                mode = if (idx == 1) CustomItemMode.PRODUCT else CustomItemMode.CARD
                            }
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(customBackdrop)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = 0.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            FloatingLiquidHeader(
                backdrop = null,
                horizontalPadding = 0.dp,
                showStatusBarScrim = false,
                bottomContent = if (!isEditing) {
                    {
                        val modes = listOf(CustomItemMode.CARD to "Karta", CustomItemMode.PRODUCT to "Produkt")
                        LiquidSegmentedControl(
                            options = modes.map { it.second },
                            selectedIndex = if (isProduct) 1 else 0,
                            onSelect = { idx -> mode = modes[idx].first },
                            optionTestTags = listOf("custom_item_mode_card", "custom_item_mode_product"),
                            height = 38.dp
                        )
                    }
                } else null
            ) {
                Text(
                    text = when {
                        isEditingCard -> "Edytuj kartę"
                        isEditingSealed -> "Edytuj produkt"
                        isProduct -> "Dodaj produkt"
                        else -> "Dodaj kartę"
                    },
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

            // Photo preview + picker card (clean AMOLED surface, no Liquid Glass)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = VaultSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { photoPickerLauncher.launch("image/*") }
                    .testTag("custom_card_pick_photo")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (existingImageModel != null) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(VaultSurfaceHighest),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = existingImageModel,
                                contentDescription = if (isProduct) "Podgląd produktu" else "Podgląd karty",
                                contentScale = if (isProduct) ContentScale.Fit else ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(VaultSurfaceHighest),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                tint = TextPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (existingImageModel != null) "Zmień zdjęcie" else "Dodaj zdjęcie",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TextPrimary
                        )
                        Text(
                            text = if (existingImageModel == null) {
                                "Dotknij, aby wybrać grafikę z galerii."
                            } else {
                                "Zdjęcie zostało załadowane lokalnie."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            // Core info card (clean AMOLED surface, no Liquid Glass)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = VaultSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = if (isProduct) "Dane produktu" else "Dane karty",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isProduct) "Nazwa produktu" else "Nazwa karty",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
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
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Set",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = setNameInput,
                            onValueChange = { setNameInput = it },
                            placeholder = { Text("np. Prismatic Evolutions", color = TextMuted) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("custom_card_set_input")
                        )
                    }

                    if (!isProduct) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Numer",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                                OutlinedTextField(
                                    value = number,
                                    onValueChange = { number = it },
                                    placeholder = { Text("001/132", color = TextMuted) },
                                    textStyle = com.example.ui.theme.TabularNumberStyle.copy(
                                        fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                                        color = TextPrimary
                                    ),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("custom_card_number_input")
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1.25f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Rzadkość",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                                OutlinedTextField(
                                    value = rarityInput,
                                    onValueChange = { rarityInput = it },
                                    placeholder = { Text("np. Art Rare", color = TextMuted) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("custom_card_rarity_input")
                                )
                            }
                        }
                    }

                    androidx.compose.material3.HorizontalDivider(
                        color = com.example.ui.theme.VaultSeparator,
                        thickness = 0.5.dp
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Język",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        val langOptions = listOf("EN" to "en", "JP" to "ja", "ZH" to "zh")
                        LiquidSegmentedControl(
                            options = langOptions.map { it.first },
                            selectedIndex = langOptions.indexOfFirst { it.second == selectedLanguage }.coerceAtLeast(0),
                            onSelect = { idx -> selectedLanguage = langOptions[idx].second },
                            optionTestTags = langOptions.map { "custom_card_lang_${it.second}" },
                            height = 38.dp
                        )
                    }

                    if (!isProduct && !isEditing) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Wykończenie",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                            val variants = listOf(CardVariant.NORMAL, CardVariant.HOLO, CardVariant.REVERSE_HOLO)
                            LiquidSegmentedControl(
                                options = variants.map { it.labelPl },
                                selectedIndex = variants.indexOf(selectedVariant).coerceAtLeast(0),
                                onSelect = { idx -> selectedVariant = variants[idx] },
                                height = 38.dp
                            )
                        }
                    }
                }
            }

            // Pricing & Cardmarket ID card (clean AMOLED surface, no Liquid Glass)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = VaultSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Wycena i ID",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Cena",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                            OutlinedTextField(
                                value = priceInput,
                                onValueChange = { raw ->
                                    priceInput = raw.filter { it.isDigit() || it == '.' || it == ',' }
                                },
                                placeholder = { Text("0.00", color = TextMuted) },
                                textStyle = com.example.ui.theme.TabularNumberStyle.copy(
                                    fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                                    color = TextPrimary
                                ),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("custom_card_price_input")
                            )
                        }
                        if (!isEditing) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Cena zakupu",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                                OutlinedTextField(
                                    value = purchasePriceInput,
                                    onValueChange = { raw ->
                                        purchasePriceInput = raw.filter { it.isDigit() || it == '.' || it == ',' }
                                    },
                                    placeholder = { Text("0.00", color = TextMuted) },
                                    textStyle = com.example.ui.theme.TabularNumberStyle.copy(
                                        fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                                        color = TextPrimary
                                    ),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("custom_card_purchase_price_input")
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Cardmarket ID",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = cardmarketIdInput,
                            onValueChange = { raw -> cardmarketIdInput = raw.filter { it.isDigit() } },
                            placeholder = { Text("np. 851072", color = TextMuted) },
                            textStyle = com.example.ui.theme.TabularNumberStyle.copy(
                                fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                                color = TextPrimary
                            ),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("custom_card_cm_id_input")
                        )
                    }
                }
            }
            }

            // Pinned bottom CTA over a soft fade gradient with real white-tinted Liquid Glass
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                ObsidianBg.copy(alpha = 0.45f),
                                ObsidianBg.copy(alpha = 0.78f)
                            )
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .navigationBarsPadding()
            ) {
                LiquidGlassWhiteButton(
                    onClick = {
                        val targetSetName = setNameInput.trim().ifEmpty { "Custom" }
                        val cmId = cardmarketIdInput.trim().toLongOrNull()
                        val price = priceInput.trim().replace(',', '.').toDoubleOrNull()
                        val purchase = purchasePriceInput.trim().replace(',', '.').toDoubleOrNull()
                        if (isProduct) {
                            onConfirmProduct(
                                name,
                                targetSetName,
                                imageUri,
                                cmId,
                                price,
                                purchase,
                                selectedLanguage
                            )
                        } else {
                            val finalRarity = rarityInput.trim().ifEmpty { "Custom" }
                            onConfirmCard(
                                name,
                                targetSetName,
                                number,
                                imageUri,
                                cmId,
                                price,
                                purchase,
                                selectedLanguage,
                                selectedVariant,
                                finalRarity
                            )
                        }
                    },
                    enabled = canSubmit,
                    shape = CircleShape,
                    backdrop = customBackdrop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("custom_card_save_button")
                ) {
                    Text(
                        text = if (isEditing) "Zapisz zmiany" else "Dodaj do kolekcji",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.Black.copy(alpha = if (canSubmit) 0.92f else 0.45f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        }
    }
}

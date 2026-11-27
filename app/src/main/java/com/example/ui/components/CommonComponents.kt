package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import com.example.ui.theme.VaultIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionItemEntity
import com.example.data.local.SetEntity
import com.example.domain.model.CardCondition
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardVariant
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.DisplayCurrency
import com.example.domain.model.GroupedCollectionCard
import com.example.domain.model.availableVariants
import com.example.domain.model.highResImageUrl
import com.example.domain.model.languageBadgeLabel
import com.example.domain.model.logoImageUrl
import com.example.domain.model.normalizedRarityBucket
import com.example.domain.model.priceEurForVariant
import com.example.domain.model.symbolImageUrl
import com.example.domain.model.thumbnailImageUrl
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.LossCoral
import com.example.ui.theme.LossCoralBg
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
import com.example.ui.theme.VaultSurface
import com.example.ui.theme.VaultSurfaceElevated
import com.example.ui.theme.VaultSurfaceHighest
import com.example.ui.util.Formatters
import com.example.ui.util.SetImageColorExtractor
import kotlinx.coroutines.launch

object Routes {
    const val COLLECTION = "collection"
    const val SETS = "sets"
    const val SCANNER = "scanner"
    const val CHART = "chart"
    const val SETTINGS = "settings"
}

data class NavBarItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

val mainNavItems = listOf(
    NavBarItem(
        route = Routes.COLLECTION,
        label = "Kolekcja",
        selectedIcon = VaultIcons.Collections,
        unselectedIcon = VaultIcons.Collections,
        testTag = "nav_collection"
    ),
    NavBarItem(
        route = Routes.SETS,
        label = "Sety",
        selectedIcon = VaultIcons.GridView,
        unselectedIcon = VaultIcons.GridView,
        testTag = "nav_sets"
    ),
    NavBarItem(
        route = Routes.SCANNER,
        label = "Skaner",
        selectedIcon = VaultIcons.Scanner,
        unselectedIcon = VaultIcons.Scanner,
        testTag = "nav_scanner"
    ),
    NavBarItem(
        route = Routes.CHART,
        label = "Wykres",
        selectedIcon = VaultIcons.ShowChart,
        unselectedIcon = VaultIcons.ShowChart,
        testTag = "nav_chart"
    )
)

@Composable
fun FloatingVaultNavBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = VaultSurface.copy(alpha = 0.95f),
            border = BorderStroke(1.dp, VaultBorder),
            tonalElevation = 6.dp,
            shadowElevation = 14.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                mainNavItems.forEach { item ->
                    val selected = currentRoute == item.route
                    val contentColor = if (selected) ObsidianBg else TextSecondary
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (selected) TextPrimary else Color.Transparent
                            )
                            .clickable { onNavigate(item.route) }
                            .minimumInteractiveComponentSize()
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag(item.testTag),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = contentColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = contentColor,
                                maxLines = 1,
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
fun VaultTopHeader(
    title: String,
    subtitle: String? = null,
    currency: DisplayCurrency? = null,
    onToggleCurrency: (() -> Unit)? = null,
    extraAction: (@Composable () -> Unit)? = null,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (extraAction != null) {
                extraAction()
            }

            if (currency != null && onToggleCurrency != null) {
                Surface(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onToggleCurrency() }
                        .testTag("currency_toggle_button"),
                    shape = RoundedCornerShape(10.dp),
                    color = VaultSurface,
                    border = BorderStroke(1.dp, VaultBorder)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = currency.code,
                            style = TabularNumberStyle.copy(
                                fontSize = MaterialTheme.typography.labelMedium.fontSize,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = TextPrimary
                        )
                    }
                }
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(48.dp)
                    .border(1.dp, VaultBorder, RoundedCornerShape(10.dp))
                    .background(VaultSurface, RoundedCornerShape(10.dp))
                    .testTag("settings_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Ustawienia",
                    tint = TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun CardLanguageTabRow(
    selectedLanguage: CardLanguage,
    onSelectLanguage: (CardLanguage) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
    languages: List<CardLanguage> = CardLanguage.entries
) {
    val visibleLanguages = languages.ifEmpty { CardLanguage.entries }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = AmoledBlack,
        border = BorderStroke(1.dp, VaultBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visibleLanguages.forEach { language ->
                val selected = language == selectedLanguage
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectLanguage(language) }
                        .testTag("${testTagPrefix}_${language.name.lowercase()}"),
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
                                text = language.labelPl,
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

val AmoledBlack = Color(0xFF000000)
val AmoledNeutralFallback = Color(0xFF3F3F46)

fun Modifier.amoledTileGradient(
    glowColor: Color,
    hasAccent: Boolean
): Modifier = drawBehind {
    val primaryGlowAlpha = if (hasAccent) 0.16f else 0.07f
    val secondaryGlowAlpha = if (hasAccent) 0.05f else 0.02f
    drawRect(color = AmoledBlack)
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(
                glowColor.copy(alpha = primaryGlowAlpha),
                glowColor.copy(alpha = secondaryGlowAlpha),
                Color.Transparent
            ),
            center = Offset(size.width * 0.14f, size.height * 0.45f),
            radius = size.width * 0.72f
        )
    )
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(
                glowColor.copy(alpha = primaryGlowAlpha * 0.40f),
                Color.Transparent
            ),
            start = Offset(0f, 0f),
            end = Offset(size.width * 0.58f, size.height)
        )
    )
}

@Composable
fun CardArtwork(
    card: CardCatalogEntity,
    highRes: Boolean = false,
    modifier: Modifier = Modifier,
    onDominantColor: ((Color?) -> Unit)? = null
) {
    val url = if (highRes) card.highResImageUrl() else card.thumbnailImageUrl()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    if (onDominantColor != null) {
        LaunchedEffect(url) {
            if (url == null) {
                onDominantColor(null)
            } else {
                SetImageColorExtractor.getCachedColor(url)?.let { cached ->
                    onDominantColor(cached)
                }
            }
        }
    }

    Box(
        modifier = modifier
            .aspectRatio(2.5f / 3.5f)
            .clip(RoundedCornerShape(8.dp))
            .background(
                Brush.verticalGradient(
                    listOf(VaultSurfaceElevated, ObsidianBg)
                )
            )
            .border(1.dp, VaultBorder, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (url != null) {
            val request = remember(url, context, onDominantColor != null) {
                ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(onDominantColor == null)
                    .crossfade(true)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = "${card.name} ${card.displayNumber}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onSuccess = if (onDominantColor != null) {
                    { success ->
                        scope.launch {
                            val accent = SetImageColorExtractor.extractDominantAccentColor(
                                cacheKey = url,
                                drawable = success.result.drawable
                            )
                            onDominantColor(accent)
                        }
                    }
                } else {
                    null
                },
                onError = if (onDominantColor != null) {
                    { onDominantColor(null) }
                } else {
                    null
                },
                loading = {
                    CardFallbackPlaceholder(card = card)
                },
                error = {
                    CardFallbackPlaceholder(card = card)
                }
            )
        } else {
            CardFallbackPlaceholder(card = card)
        }
    }
}

@Composable
fun SetIconBadge(
    set: SetEntity,
    modifier: Modifier = Modifier,
    width: Dp = 64.dp,
    height: Dp = 38.dp,
    onDominantColor: (Color?) -> Unit = {}
) {
    val logoUrl = set.logoImageUrl()
    val symbolUrl = set.symbolImageUrl()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var logoFailed by remember(logoUrl) { mutableStateOf(false) }
    var symbolFailed by remember(symbolUrl) { mutableStateOf(false) }

    val activeUrl = when {
        logoUrl != null && !logoFailed -> logoUrl
        symbolUrl != null && !symbolFailed -> symbolUrl
        else -> null
    }
    val isSymbol = activeUrl != null && activeUrl == symbolUrl && (logoUrl == null || logoFailed)

    LaunchedEffect(activeUrl, isSymbol) {
        if (activeUrl == null || isSymbol) {
            onDominantColor(null)
        } else {
            SetImageColorExtractor.getCachedColor(activeUrl)?.let { cached ->
                onDominantColor(cached)
            }
        }
    }

    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .testTag("set_icon_${set.setId}"),
        contentAlignment = Alignment.Center
    ) {
        if (activeUrl != null) {
            val request = remember(activeUrl, context) {
                ImageRequest.Builder(context)
                    .data(activeUrl)
                    .allowHardware(false)
                    .crossfade(true)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = "Logo setu ${set.name}",
                contentScale = ContentScale.Fit,
                colorFilter = if (isSymbol) ColorFilter.tint(TextPrimary.copy(alpha = 0.88f)) else null,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = if (isSymbol) 8.dp else 2.dp,
                        vertical = if (isSymbol) 5.dp else 2.dp
                    ),
                onSuccess = { success ->
                    if (!isSymbol) {
                        scope.launch {
                            val accent = SetImageColorExtractor.extractDominantAccentColor(
                                cacheKey = activeUrl,
                                drawable = success.result.drawable
                            )
                            onDominantColor(accent)
                        }
                    } else {
                        onDominantColor(null)
                    }
                },
                onError = {
                    if (!isSymbol) {
                        logoFailed = true
                    } else {
                        symbolFailed = true
                        onDominantColor(null)
                    }
                },
                loading = {
                    SetDarkFallbackEmblem(modifier = Modifier.fillMaxSize())
                },
                error = {
                    SetDarkFallbackEmblem(modifier = Modifier.fillMaxSize())
                }
            )
        } else {
            SetDarkFallbackEmblem(modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun SetDarkFallbackEmblem(
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF0A0A0D),
        border = BorderStroke(1.dp, VaultBorderSubtle),
        modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = VaultIcons.Collections,
                contentDescription = null,
                tint = TextMuted.copy(alpha = 0.55f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun CardFallbackPlaceholder(card: CardCatalogEntity) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(5.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = card.displayNumber,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = CyanAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = card.name,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = card.setName,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 8.sp),
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ProfitLossBadge(
    profitLossPln: Double,
    profitLossPercent: Double,
    currency: DisplayCurrency,
    eurPlnRate: Double,
    compact: Boolean = false
) {
    val isProfit = profitLossPln >= 0.0
    val fg = if (isProfit) ProfitEmerald else LossCoral
    val bg = if (isProfit) ProfitEmeraldBg else LossCoralBg
    val displayAmount = if (currency == DisplayCurrency.PLN) {
        profitLossPln
    } else if (eurPlnRate > 0.0) {
        profitLossPln / eurPlnRate
    } else {
        0.0
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f))
    ) {
        Text(
            text = if (compact) {
                Formatters.formatSignedPercent(profitLossPercent)
            } else {
                "${Formatters.formatSignedMoney(displayAmount, currency)} (${Formatters.formatSignedPercent(profitLossPercent)})"
            },
            style = TabularNumberStyle.copy(
                fontSize = MaterialTheme.typography.labelMedium.fontSize,
                fontWeight = FontWeight.SemiBold
            ),
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddOrEditCardSheet(
    card: CardCatalogEntity,
    eurPlnRate: Double,
    priceType: CardmarketPriceType = CardmarketPriceType.TREND,
    initialEntry: CollectionItemEntity? = null,
    title: String = if (initialEntry == null) "Dodaj do kolekcji" else "Edytuj egzemplarz",
    showLanguageBadge: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (variant: CardVariant, condition: CardCondition, quantity: Int, purchasePricePln: Double) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val availableVariants = remember(card, initialEntry) {
        val base = card.availableVariants().toMutableList()
        initialEntry?.let { entry ->
            val currentVar = runCatching { CardVariant.valueOf(entry.variant) }.getOrNull()
            if (currentVar != null && !base.contains(currentVar)) {
                base.add(currentVar)
            }
        }
        base
    }

    var selectedVariant by remember(card, initialEntry) {
        mutableStateOf(
            initialEntry?.let { runCatching { CardVariant.valueOf(it.variant) }.getOrNull() }
                ?: availableVariants.first()
        )
    }
    var selectedCondition by remember(initialEntry) {
        mutableStateOf(
            initialEntry?.let { runCatching { CardCondition.valueOf(it.condition) }.getOrNull() }
                ?: CardCondition.NM
        )
    }
    var quantity by remember(initialEntry) {
        mutableIntStateOf(initialEntry?.quantity?.coerceAtLeast(1) ?: 1)
    }
    var purchasePriceInput by remember(initialEntry) {
        mutableStateOf(
            if (initialEntry != null && initialEntry.purchasePricePln > 0.0) {
                initialEntry.purchasePricePln.toString()
            } else {
                ""
            }
        )
    }

    val liveUnitEur = card.priceEurForVariant(selectedVariant, priceType)
    val liveUnitPln = liveUnitEur * eurPlnRate
    val normalizedRarity = card.normalizedRarityBucket()
    val sheetLangLabel = when (card.language.lowercase()) {
        "ja" -> "JP"
        "zh-tw" -> "ZH · TW"
        "zh-cn" -> "ZH · CN"
        else -> "EN"
    }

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
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Zamknij",
                        tint = TextSecondary
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AmoledBlack,
                border = BorderStroke(1.dp, VaultBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CardArtwork(
                        card = card,
                        highRes = false,
                        modifier = Modifier.width(74.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = card.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${card.setName} · ${card.displayNumber}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (showLanguageBadge) {
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = VaultSurfaceElevated,
                                    border = BorderStroke(1.dp, VaultBorder)
                                ) {
                                    Text(
                                        text = sheetLangLabel,
                                        style = TabularNumberStyle.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = TextPrimary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        Text(
                            text = normalizedRarity,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (liveUnitEur > 0.0) {
                                "Cardmarket ${priceType.shortLabel}: ${Formatters.formatMoney(liveUnitPln, DisplayCurrency.PLN)} · ${Formatters.formatMoney(liveUnitEur, DisplayCurrency.EUR)}"
                            } else {
                                "Cardmarket ${priceType.shortLabel}: Brak wyceny"
                            },
                            style = TabularNumberStyle.copy(
                                fontSize = MaterialTheme.typography.labelMedium.fontSize,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (liveUnitEur > 0.0) ProfitEmerald else TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Wariant wykończenia",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    availableVariants.forEach { variant ->
                        val selected = selectedVariant == variant
                        SheetSelectableChip(
                            label = variant.labelPl,
                            selected = selected,
                            onClick = { selectedVariant = variant },
                            modifier = Modifier.testTag("variant_chip_${variant.name.lowercase()}")
                        )
                    }
                }
                if (!card.hasReverse) {
                    Text(
                        text = "Wariant Reverse Holo nie występuje dla tej karty w katalogu TCGdex.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Stan karty",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CardCondition.entries.forEach { condition ->
                        val selected = selectedCondition == condition
                        SheetSelectableChip(
                            label = condition.label,
                            selected = selected,
                            onClick = { selectedCondition = condition },
                            horizontalPadding = 4.dp,
                            fillMaxWidth = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("condition_chip_${condition.label.lowercase()}")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Cena zakupu (PLN / szt.)",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    OutlinedTextField(
                        value = purchasePriceInput,
                        onValueChange = { raw ->
                            val filtered = raw.replace(',', '.').filter { it.isDigit() || it == '.' }
                            if (filtered.count { it == '.' } <= 1) {
                                purchasePriceInput = filtered
                            }
                        },
                        placeholder = { Text("0.00", style = TabularNumberStyle, color = TextMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        textStyle = TabularNumberStyle.copy(color = TextPrimary),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TextPrimary,
                            unfocusedBorderColor = VaultBorder,
                            focusedContainerColor = AmoledBlack,
                            unfocusedContainerColor = AmoledBlack,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("purchase_price_input")
                    )
                }

                Column(
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Ilość",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AmoledBlack,
                        border = BorderStroke(1.dp, VaultBorder),
                        modifier = Modifier.height(56.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            IconButton(
                                onClick = { if (quantity > 1) quantity-- },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("qty_minus_button")
                            ) {
                                Icon(
                                    imageVector = VaultIcons.Remove,
                                    contentDescription = "Zmniejsz ilość",
                                    tint = if (quantity > 1) TextPrimary else TextMuted
                                )
                            }
                            Text(
                                text = quantity.toString(),
                                style = TabularNumberStyle.copy(
                                    fontSize = MaterialTheme.typography.titleMedium.fontSize,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = TextPrimary,
                                modifier = Modifier.width(28.dp),
                                textAlign = TextAlign.Center
                            )
                            IconButton(
                                onClick = { quantity++ },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("qty_plus_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Zwiększ ilość",
                                    tint = TextPrimary
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val parsedPrice = purchasePriceInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    onConfirm(selectedVariant, selectedCondition, quantity, parsedPrice)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TextPrimary,
                    contentColor = ObsidianBg
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("confirm_card_action_button")
            ) {
                Text(
                    text = if (initialEntry == null) "Zapisz w kolekcji" else "Zaktualizuj egzemplarz",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}

@Composable
private fun SheetSelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 14.dp,
    fillMaxWidth: Boolean = false
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = shape,
            color = if (selected) TextPrimary else AmoledBlack,
            border = BorderStroke(1.dp, if (selected) TextPrimary else VaultBorder),
            modifier = Modifier
                .then(if (fillMaxWidth) Modifier.fillMaxWidth() else Modifier)
                .height(40.dp)
        ) {
            Box(
                modifier = Modifier.padding(horizontal = horizontalPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (selected) ObsidianBg else TextSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardDetailSheet(
    groupedCard: GroupedCollectionCard,
    preferredCurrency: DisplayCurrency,
    eurPlnRate: Double,
    priceType: CardmarketPriceType = CardmarketPriceType.TREND,
    onDismiss: () -> Unit,
    onEditEntry: (CollectionItemEntity) -> Unit,
    onDeleteEntry: (Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val card = groupedCard.card

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = VaultSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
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
                        color = TextPrimary
                    )
                    val langTag = card.languageBadgeLabel()?.let { " · $it" }.orEmpty()
                    Text(
                        text = "${card.setName} · ${card.displayNumber} · ${card.rarity}$langTag",
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanAccent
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top
            ) {
                CardArtwork(
                    card = card,
                    highRes = true,
                    modifier = Modifier.width(126.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = VaultSurfaceElevated,
                        border = BorderStroke(1.dp, VaultBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Łączna wycena (${groupedCard.totalQuantity} szt.)",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            val shownTotal = if (preferredCurrency == DisplayCurrency.PLN) {
                                groupedCard.totalValuePln
                            } else {
                                groupedCard.totalValueEur
                            }
                            Text(
                                text = Formatters.formatMoney(shownTotal, preferredCurrency),
                                style = TabularNumberStyle.copy(
                                    fontSize = MaterialTheme.typography.titleLarge.fontSize,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = TextPrimary
                            )
                            ProfitLossBadge(
                                profitLossPln = groupedCard.profitLossPln,
                                profitLossPercent = groupedCard.profitLossPercent,
                                currency = preferredCurrency,
                                eurPlnRate = eurPlnRate
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = VaultSurfaceElevated,
                        border = BorderStroke(1.dp, VaultBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val stdEur = if (priceType == CardmarketPriceType.LOW) {
                                card.lowEur ?: card.trendEur ?: 0.0
                            } else {
                                card.trendEur ?: card.lowEur ?: 0.0
                            }
                            val holoEur = if (priceType == CardmarketPriceType.LOW) {
                                card.lowHoloEur ?: card.lowEur ?: card.trendHoloEur
                            } else {
                                card.trendHoloEur ?: card.lowHoloEur
                            }
                            Text(
                                text = "Cardmarket ${priceType.shortLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                text = "Std: ${Formatters.formatMoney(stdEur * eurPlnRate, DisplayCurrency.PLN)} · €${String.format("%.2f", stdEur)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary
                            )
                            if (holoEur != null && holoEur > 0.0) {
                                Text(
                                    text = "Holo/Rev: ${Formatters.formatMoney(holoEur * eurPlnRate, DisplayCurrency.PLN)} · €${String.format("%.2f", holoEur)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ReverseHoloViolet
                                )
                            }
                            Text(
                                text = "Aktualizacja: ${Formatters.formatTimestamp(card.priceUpdatedAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = VaultBorder)

            Text(
                text = "Posiadane egzemplarze i warianty (${groupedCard.entries.size})",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )

            groupedCard.entries.forEach { detail ->
                val entry = detail.item
                val variant = runCatching { CardVariant.valueOf(entry.variant) }.getOrDefault(CardVariant.NORMAL)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VaultSurfaceElevated,
                    border = BorderStroke(1.dp, VaultBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = VaultSurfaceHighest,
                                    border = BorderStroke(1.dp, VaultBorder)
                                ) {
                                    Text(
                                        text = "${variant.labelPl} · ${entry.condition}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (variant == CardVariant.REVERSE_HOLO) ReverseHoloViolet else CyanAccent,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = "×${entry.quantity}",
                                    style = TabularNumberStyle.copy(
                                        fontSize = MaterialTheme.typography.labelMedium.fontSize,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = TextPrimary
                                )
                            }

                            val shownVal = if (preferredCurrency == DisplayCurrency.PLN) {
                                detail.totalValuePln
                            } else {
                                detail.totalValueEur
                            }
                            Text(
                                text = "Wycena: ${Formatters.formatMoney(shownVal, preferredCurrency)} · Zakup: ${Formatters.formatMoney(entry.purchasePricePln, DisplayCurrency.PLN)}/szt.",
                                style = TabularNumberStyle.copy(
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize
                                ),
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

            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, VaultBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Zamknij", color = TextPrimary)
            }
        }
    }
}

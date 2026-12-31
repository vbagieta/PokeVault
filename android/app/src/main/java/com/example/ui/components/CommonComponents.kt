package com.example.ui.components

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionItemEntity
import com.example.data.local.SealedCollectionItemEntity
import com.example.data.local.SealedProductEntity
import com.example.data.local.SetEntity
import com.example.domain.model.CardCondition
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardVariant
import com.example.domain.model.availableVariants
import com.example.domain.model.cardLanguage
import com.example.domain.model.highResImageUrl
import com.example.domain.model.logoImageUrl
import com.example.domain.model.normalizedRarityBucket
import com.example.domain.model.printVariantLabel
import com.example.domain.model.sortedPrintVariants
import com.example.domain.model.symbolImageUrl
import com.example.domain.model.thumbnailImageUrl
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.LiquidGlassBase
import com.example.ui.theme.LiquidGlassRimBrush
import com.example.ui.theme.LiquidGlassSpecularBrush
import com.example.ui.theme.ObsidianBg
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.util.fastCoerceIn
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.sign
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object Routes {
    const val COLLECTION = "collection"
    const val SETS = "sets"
    const val CHART = "chart"
    const val SETTINGS = "settings"
    const val SCANNER = "scanner"
}

@Composable
fun ReportLazyGridScrollCollapse(
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    onCollapsedChanged: (Boolean) -> Unit
) {
    val latestCallback by rememberUpdatedState(onCollapsedChanged)
    LaunchedEffect(gridState) {
        var lastIndex = gridState.firstVisibleItemIndex
        var lastOffset = gridState.firstVisibleItemScrollOffset
        androidx.compose.runtime.snapshotFlow {
            gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        }.collect { (idx, off) ->
            if (idx == 0 && off < 24) {
                latestCallback(false)
            } else if (idx > lastIndex || (idx == lastIndex && off > lastOffset + 12)) {
                latestCallback(true)
            } else if (idx < lastIndex || (idx == lastIndex && off < lastOffset - 12)) {
                latestCallback(false)
            }
            lastIndex = idx
            lastOffset = off
        }
    }
}

@Composable
fun ReportScrollStateCollapse(
    scrollState: androidx.compose.foundation.ScrollState,
    onCollapsedChanged: (Boolean) -> Unit
) {
    val latestCallback by rememberUpdatedState(onCollapsedChanged)
    LaunchedEffect(scrollState) {
        var lastValue = scrollState.value
        androidx.compose.runtime.snapshotFlow { scrollState.value }.collect { value ->
            if (value < 24) {
                latestCallback(false)
            } else if (value > lastValue + 12) {
                latestCallback(true)
            } else if (value < lastValue - 12) {
                latestCallback(false)
            }
            lastValue = value
        }
    }
}

val AmoledBlack = Color(0xFF000000)
val AmoledNeutralFallback = Color(0xFF3F3F3F)

@Composable
fun CardArtwork(
    card: CardCatalogEntity,
    highRes: Boolean = false,
    modifier: Modifier = Modifier,
    onDominantColor: ((Color?) -> Unit)? = null
) {
    val hiResState by com.example.data.remote.HiResImageManager.state.collectAsState()
    val url = hiResState.cardFileUris[card.cardId]
        ?: if (highRes) card.highResImageUrl() else card.thumbnailImageUrl()
    val context = LocalContext.current
    val scope = if (onDominantColor != null) rememberCoroutineScope() else null
    var imageError by remember(url) { mutableStateOf(false) }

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
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(
                    listOf(VaultSurfaceElevated, ObsidianBg)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        if (url != null) {
            val request = remember(url, context, highRes, onDominantColor != null) {
                ImageRequest.Builder(context)
                    .data(url)
                    .memoryCacheKey(if (highRes) "${url}_hi" else "${url}_thumb")
                    .diskCacheKey(url)
                    .allowRgb565(true)
                    .apply {
                        if (!highRes) {
                            // Downsample grid thumbnails to prevent decoding full 720x1000 bitmaps during fast scroll
                            size(280, 392)
                            precision(coil.size.Precision.INEXACT)
                            crossfade(false)
                        } else {
                            crossfade(true)
                        }
                    }
                    .allowHardware(onDominantColor == null)
                    .build()
            }
            if (imageError) {
                CardFallbackPlaceholder(card = card)
            }
            coil.compose.AsyncImage(
                model = request,
                contentDescription = "${card.name} ${card.displayNumber}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onSuccess = if (onDominantColor != null && scope != null) {
                    { success ->
                        imageError = false
                        scope.launch {
                            val accent = SetImageColorExtractor.extractDominantAccentColor(
                                cacheKey = url,
                                drawable = success.result.drawable
                            )
                            onDominantColor(accent)
                        }
                    }
                } else {
                    { if (imageError) imageError = false }
                },
                onError = {
                    imageError = true
                    onDominantColor?.invoke(null)
                }
            )
        } else {
            CardFallbackPlaceholder(card = card)
        }
    }
}

private val sealedPlateColorCache = android.util.LruCache<String, Int>(120)
private const val SEALED_PLATE_DEFAULT_WHITE = 0
private const val SEALED_PLATE_TRANSPARENT = 1

private fun detectSealedPlateColor(cacheKey: String, drawable: android.graphics.drawable.Drawable): Color? {
    val cached = sealedPlateColorCache.get(cacheKey)
    if (cached != null) {
        return when (cached) {
            SEALED_PLATE_DEFAULT_WHITE -> null
            SEALED_PLATE_TRANSPARENT -> Color.Transparent
            else -> Color(cached)
        }
    }
    val detected = runCatching {
        val sz = 16
        val bmp = android.graphics.Bitmap.createBitmap(sz, sz, android.graphics.Bitmap.Config.ARGB_8888)
        try {
            val canvas = android.graphics.Canvas(bmp)
            if (drawable is android.graphics.drawable.BitmapDrawable &&
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                drawable.bitmap?.config == android.graphics.Bitmap.Config.HARDWARE
            ) {
                val soft = drawable.bitmap.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                if (soft != null) {
                    canvas.drawBitmap(soft, null, android.graphics.Rect(0, 0, sz, sz), null)
                    soft.recycle()
                }
            } else {
                val prev = android.graphics.Rect(drawable.bounds)
                drawable.setBounds(0, 0, sz, sz)
                drawable.draw(canvas)
                drawable.bounds = prev
            }
            val pts = arrayOf(
                0 to 0,
                sz - 1 to 0,
                0 to sz - 1,
                sz - 1 to sz - 1
            )
            var opaque = 0
            var darkCount = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for ((x, y) in pts) {
                val px = bmp.getPixel(x, y)
                if (android.graphics.Color.alpha(px) >= 60) {
                    opaque++
                    val r = android.graphics.Color.red(px)
                    val g = android.graphics.Color.green(px)
                    val b = android.graphics.Color.blue(px)
                    val lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
                    if (lum < 0.35) darkCount++
                    rSum += r
                    gSum += g
                    bSum += b
                }
            }
            if (opaque < 2) {
                SEALED_PLATE_DEFAULT_WHITE
            } else {
                val r = rSum / opaque
                val g = gSum / opaque
                val b = bSum / opaque
                val lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
                if (lum < 0.35 || darkCount >= opaque - 1) {
                    // Snap dark/black backgrounds to pure #000000 instead of tinted muddy brown/gray
                    if (lum < 0.18) {
                        android.graphics.Color.BLACK
                    } else {
                        android.graphics.Color.rgb(r, g, b)
                    }
                } else {
                    SEALED_PLATE_DEFAULT_WHITE
                }
            }
        } finally {
            bmp.recycle()
        }
    }.getOrDefault(SEALED_PLATE_DEFAULT_WHITE)

    sealedPlateColorCache.put(cacheKey, detected)
    return when (detected) {
        SEALED_PLATE_DEFAULT_WHITE -> null
        SEALED_PLATE_TRANSPARENT -> Color.Transparent
        else -> Color(detected)
    }
}

object SealedPlateColorStore {
    private const val PREFS_NAME = "pokevault_ui_prefs"
    private const val KEY_PREFIX = "sealed_plate_color_"

    @Volatile
    private var loaded = false
    private val _colors = kotlinx.coroutines.flow.MutableStateFlow<Map<String, Int>>(emptyMap())
    val colors: kotlinx.coroutines.flow.StateFlow<Map<String, Int>> = _colors

    fun ensureLoaded(context: android.content.Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
            val map = LinkedHashMap<String, Int>()
            for ((k, v) in sp.all) {
                if (k.startsWith(KEY_PREFIX) && v is Int) {
                    map[k.removePrefix(KEY_PREFIX)] = v
                }
            }
            _colors.value = map
            loaded = true
        }
    }

    fun setColor(context: android.content.Context, sealedId: String, argb: Int?) {
        ensureLoaded(context)
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
        val key = "$KEY_PREFIX$sealedId"
        val next = LinkedHashMap(_colors.value)
        if (argb == null) {
            sp.edit().remove(key).apply()
            next.remove(sealedId)
        } else {
            val opaque = argb or (0xFF shl 24)
            sp.edit().putInt(key, opaque).apply()
            next[sealedId] = opaque
        }
        _colors.value = next
    }

    suspend fun suggestColorsFromImage(
        context: android.content.Context,
        imageUri: String,
        maxColors: Int = 5
    ): List<Int> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val defaults = listOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFF141414.toInt())
        runCatching {
            val loader = coil.Coil.imageLoader(context.applicationContext)
            val req = ImageRequest.Builder(context.applicationContext)
                .data(imageUri)
                .size(96, 96)
                .allowHardware(false)
                .build()
            val result = loader.execute(req)
            val drawable = (result as? coil.request.SuccessResult)?.drawable ?: return@runCatching defaults
            val bmp = (drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: return@runCatching defaults
            val w = bmp.width
            val h = bmp.height
            if (w <= 0 || h <= 0) return@runCatching defaults

            // Quantize pixels into 24-step RGB buckets; give border pixels 3x weight so background colors rank first
            val bucketWeight = HashMap<Int, Long>()
            val bucketR = HashMap<Int, Long>()
            val bucketG = HashMap<Int, Long>()
            val bucketB = HashMap<Int, Long>()
            val borderMarginX = (w / 10).coerceAtLeast(2)
            val borderMarginY = (h / 10).coerceAtLeast(2)

            for (y in 0 until h step 2) {
                for (x in 0 until w step 2) {
                    val px = bmp.getPixel(x, y)
                    val a = android.graphics.Color.alpha(px)
                    if (a < 180) continue
                    val r = android.graphics.Color.red(px)
                    val g = android.graphics.Color.green(px)
                    val b = android.graphics.Color.blue(px)
                    val key = ((r / 24) shl 10) or ((g / 24) shl 5) or (b / 24)
                    val isEdge = x < borderMarginX || x >= w - borderMarginX || y < borderMarginY || y >= h - borderMarginY
                    val weight = if (isEdge) 3L else 1L
                    bucketWeight[key] = (bucketWeight[key] ?: 0L) + weight
                    bucketR[key] = (bucketR[key] ?: 0L) + r * weight
                    bucketG[key] = (bucketG[key] ?: 0L) + g * weight
                    bucketB[key] = (bucketB[key] ?: 0L) + b * weight
                }
            }

            val sorted = bucketWeight.entries.sortedByDescending { it.value }
            val picked = ArrayList<Int>(maxColors)
            for ((key, weight) in sorted) {
                if (picked.size >= maxColors) break
                val r = (bucketR[key]!! / weight).toInt().coerceIn(0, 255)
                val g = (bucketG[key]!! / weight).toInt().coerceIn(0, 255)
                val b = (bucketB[key]!! / weight).toInt().coerceIn(0, 255)
                val tooClose = picked.any { existing ->
                    val dr = r - android.graphics.Color.red(existing)
                    val dg = g - android.graphics.Color.green(existing)
                    val db = b - android.graphics.Color.blue(existing)
                    (dr * dr + dg * dg + db * db) < 44 * 44
                }
                if (!tooClose) {
                    picked.add(android.graphics.Color.rgb(r, g, b))
                }
            }
            if (picked.isEmpty()) defaults else picked
        }.getOrDefault(defaults)
    }
}

@Composable
fun SealedArtwork(
    sealed: SealedProductEntity,
    highRes: Boolean = false,
    matchImageRatio: Boolean = false,
    modifier: Modifier = Modifier
) {
    val hiResState by com.example.data.remote.HiResImageManager.state.collectAsState()
    val url = hiResState.sealedFileUris[sealed.sealedId]
        ?: sealed.imageUrl?.takeIf { it.isNotBlank() }
    val context = LocalContext.current
    LaunchedEffect(context) {
        SealedPlateColorStore.ensureLoaded(context)
    }
    val customPlateColors by SealedPlateColorStore.colors.collectAsState()
    val customPlateColor = customPlateColors[sealed.sealedId]?.let { Color(it) }
    val hasImage = url != null
    var imageError by remember(url) { mutableStateOf(false) }
    var naturalRatio by remember(url) { mutableStateOf<Float?>(null) }
    var detectedPlateColor by remember(url) {
        mutableStateOf(
            url?.let { key ->
                val c = sealedPlateColorCache.get(key)
                when (c) {
                    null, SEALED_PLATE_DEFAULT_WHITE -> null
                    SEALED_PLATE_TRANSPARENT -> Color.Transparent
                    else -> Color(c)
                }
            }
        )
    }
    val effectiveRatio = if (matchImageRatio && hasImage && !imageError) {
        naturalRatio?.coerceIn(0.45f, 2.4f) ?: 1f
    } else {
        1f
    }
    val effectivePlateColor = customPlateColor ?: detectedPlateColor
    val isLightPlate = effectivePlateColor == null
    val isSystemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val whiteBoxColor = if (isSystemDark) Color(0xFFE8E8ED) else Color.White
    val whiteBoxImageFilter = if (isLightPlate && isSystemDark) {
        androidx.compose.ui.graphics.ColorFilter.tint(
            color = whiteBoxColor,
            blendMode = androidx.compose.ui.graphics.BlendMode.Modulate
        )
    } else {
        null
    }

    // Studio Showcase Plate: adapts plate background to user-chosen color, detected edge color, or white box.
    Box(
        modifier = modifier
            .aspectRatio(effectiveRatio)
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    !hasImage || imageError -> Brush.verticalGradient(
                        listOf(VaultSurfaceElevated, ObsidianBg)
                    )
                    effectivePlateColor != null -> Brush.verticalGradient(
                        listOf(effectivePlateColor, effectivePlateColor)
                    )
                    else -> Brush.verticalGradient(
                        listOf(whiteBoxColor, whiteBoxColor)
                    )
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (url != null) {
            val request = remember(url, context, highRes) {
                ImageRequest.Builder(context)
                    .data(url)
                    .memoryCacheKey(if (highRes) "${url}_sealed_hi" else "${url}_sealed_thumb")
                    .diskCacheKey(url)
                    .allowRgb565(true)
                    .apply {
                        if (!highRes) {
                            size(320, 320)
                            precision(coil.size.Precision.INEXACT)
                            crossfade(false)
                        } else {
                            crossfade(true)
                        }
                    }
                    .build()
            }
            if (imageError) {
                SealedFallbackPlaceholder(sealed = sealed)
            }
            coil.compose.AsyncImage(
                model = request,
                contentDescription = sealed.name,
                contentScale = ContentScale.Fit,
                colorFilter = whiteBoxImageFilter,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (detectedPlateColor == Color.Transparent) 0.dp else 9.dp),
                onSuccess = { state ->
                    if (imageError) imageError = false
                    val drawable = state.result.drawable
                    val w = drawable.intrinsicWidth
                    val h = drawable.intrinsicHeight
                    if (w > 0 && h > 0) {
                        naturalRatio = w.toFloat() / h.toFloat()
                    }
                    detectedPlateColor = detectSealedPlateColor(url, drawable)
                },
                onError = { imageError = true }
            )
            // Subtle bottom edge vignette only on white studio plates
            if (!imageError && isLightPlate) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.03f),
                                0.18f to Color.Transparent,
                                0.82f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.07f)
                            )
                        )
                )
            }
        } else {
            SealedFallbackPlaceholder(sealed = sealed)
        }
    }
}

val VaultTopScrimFadeHeight = 24.dp
val VaultBottomScrimFadeHeight = 40.dp
val VaultBottomScrimExtraClearance = 16.dp

@Composable
private fun ProgressiveBlurBand(
    backdrop: LayerBackdrop,
    blurRadiusDp: Dp,
    isTop: Boolean,
    alpha: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .graphicsLayer {
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                this.alpha = alpha
            }
            .drawWithContent {
                drawContent()
                val maskBrush = if (isTop) {
                    Brush.verticalGradient(
                        0.00f to Color.Black,
                        0.38f to Color.Black.copy(alpha = 0.92f),
                        0.64f to Color.Black.copy(alpha = 0.52f),
                        0.84f to Color.Black.copy(alpha = 0.16f),
                        0.95f to Color.Black.copy(alpha = 0.03f),
                        1.00f to Color.Transparent
                    )
                } else {
                    Brush.verticalGradient(
                        0.00f to Color.Transparent,
                        0.05f to Color.Black.copy(alpha = 0.03f),
                        0.16f to Color.Black.copy(alpha = 0.16f),
                        0.36f to Color.Black.copy(alpha = 0.52f),
                        0.62f to Color.Black.copy(alpha = 0.92f),
                        1.00f to Color.Black
                    )
                }
                drawRect(brush = maskBrush, blendMode = BlendMode.DstIn)
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { androidx.compose.ui.graphics.RectangleShape },
                    effects = {
                        blur(blurRadiusDp.toPx(), androidx.compose.ui.graphics.TileMode.Clamp)
                    },
                    highlight = { null },
                    shadow = { null },
                    onDrawSurface = {}
                )
        )
    }
}

@Composable
fun VaultEdgeOledScrims(
    showTop: Boolean = true,
    showBottom: Boolean = true,
    backdrop: LayerBackdrop? = null,
    modifier: Modifier = Modifier
) {
    val statusBarHeight = WindowInsets.statusBars
        .asPaddingValues()
        .calculateTopPadding()
    val navBarHeight = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()
    val topAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (showTop) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 220),
        label = "vault_top_scrim_alpha"
    )
    val bottomAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (showBottom) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 220),
        label = "vault_bottom_scrim_alpha"
    )
    Box(modifier = modifier.fillMaxSize()) {
        if (statusBarHeight > 0.dp && topAlpha > 0.005f) {
            val topHeight = statusBarHeight + VaultTopScrimFadeHeight
            if (backdrop != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(topHeight)
                ) {
                    ProgressiveBlurBand(
                        backdrop = backdrop,
                        blurRadiusDp = 4.dp,
                        isTop = true,
                        alpha = topAlpha,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(topHeight)
                    )
                    ProgressiveBlurBand(
                        backdrop = backdrop,
                        blurRadiusDp = 11.dp,
                        isTop = true,
                        alpha = topAlpha,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(topHeight * 0.78f)
                    )
                    ProgressiveBlurBand(
                        backdrop = backdrop,
                        blurRadiusDp = 22.dp,
                        isTop = true,
                        alpha = topAlpha,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(topHeight * 0.56f)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                brush = Brush.verticalGradient(
                                    0.00f to Color.Black.copy(alpha = 0.36f * topAlpha),
                                    0.46f to Color.Black.copy(alpha = 0.18f * topAlpha),
                                    0.78f to Color.Black.copy(alpha = 0.04f * topAlpha),
                                    1.00f to Color.Transparent
                                )
                            )
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(topHeight)
                        .background(
                            brush = Brush.verticalGradient(
                                0.00f to Color.Black.copy(alpha = 0.60f * topAlpha),
                                0.55f to Color.Black.copy(alpha = 0.32f * topAlpha),
                                0.82f to Color.Black.copy(alpha = 0.10f * topAlpha),
                                1.00f to Color.Transparent
                            )
                        )
                )
            }
        }
        if (navBarHeight > 0.dp && bottomAlpha > 0.005f) {
            val bottomHeight = navBarHeight + VaultBottomScrimFadeHeight
            if (backdrop != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(bottomHeight)
                ) {
                    ProgressiveBlurBand(
                        backdrop = backdrop,
                        blurRadiusDp = 4.dp,
                        isTop = false,
                        alpha = bottomAlpha,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(bottomHeight)
                    )
                    ProgressiveBlurBand(
                        backdrop = backdrop,
                        blurRadiusDp = 11.dp,
                        isTop = false,
                        alpha = bottomAlpha,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(bottomHeight * 0.78f)
                    )
                    ProgressiveBlurBand(
                        backdrop = backdrop,
                        blurRadiusDp = 22.dp,
                        isTop = false,
                        alpha = bottomAlpha,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(bottomHeight * 0.56f)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                brush = Brush.verticalGradient(
                                    0.00f to Color.Transparent,
                                    0.22f to Color.Black.copy(alpha = 0.04f * bottomAlpha),
                                    0.54f to Color.Black.copy(alpha = 0.18f * bottomAlpha),
                                    1.00f to Color.Black.copy(alpha = 0.38f * bottomAlpha)
                                )
                            )
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(bottomHeight)
                        .background(
                            brush = Brush.verticalGradient(
                                0.00f to Color.Transparent,
                                0.22f to Color.Black.copy(alpha = 0.10f * bottomAlpha),
                                0.55f to Color.Black.copy(alpha = 0.32f * bottomAlpha),
                                1.00f to Color.Black.copy(alpha = 0.60f * bottomAlpha)
                            )
                        )
                )
            }
        }
    }
}

@Composable
private fun SealedFallbackPlaceholder(sealed: SealedProductEntity) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = sealed.setCode,
            style = MaterialTheme.typography.labelSmall,
            color = CyanAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = sealed.name,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun SetIconBadge(
    set: SetEntity,
    modifier: Modifier = Modifier,
    width: Dp = 64.dp,
    height: Dp = 38.dp,
    onDominantColor: ((Color?) -> Unit)? = null
) {
    val logoUrl = set.logoImageUrl()
    val symbolUrl = set.symbolImageUrl()
    val context = LocalContext.current
    val scope = if (onDominantColor != null) rememberCoroutineScope() else null

    var logoFailed by remember(logoUrl) { mutableStateOf(false) }
    var symbolFailed by remember(symbolUrl) { mutableStateOf(false) }

    val activeUrl = when {
        logoUrl != null && !logoFailed -> logoUrl
        symbolUrl != null && !symbolFailed -> symbolUrl
        else -> null
    }
    val isSymbol = activeUrl != null && activeUrl == symbolUrl && (logoUrl == null || logoFailed)

    if (onDominantColor != null) {
        LaunchedEffect(activeUrl, isSymbol) {
            if (activeUrl == null || isSymbol) {
                onDominantColor(null)
            } else {
                SetImageColorExtractor.getCachedColor(activeUrl)?.let { cached ->
                    onDominantColor(cached)
                }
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
            val request = remember(activeUrl, context, onDominantColor != null) {
                ImageRequest.Builder(context)
                    .data(activeUrl)
                    .memoryCacheKey("${activeUrl}_set_icon")
                    .diskCacheKey(activeUrl)
                    .size(160, 120)
                    .precision(coil.size.Precision.INEXACT)
                    .allowRgb565(false)
                    .allowHardware(onDominantColor == null)
                    .crossfade(false)
                    .build()
            }
            coil.compose.AsyncImage(
                model = request,
                contentDescription = "Logo setu ${set.name}",
                contentScale = ContentScale.Fit,
                colorFilter = if (isSymbol) ColorFilter.tint(TextPrimary.copy(alpha = 0.88f)) else null,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = if (isSymbol) 8.dp else 2.dp,
                        vertical = if (isSymbol) 5.dp else 2.dp
                    )
                    .clip(RoundedCornerShape(6.dp)),
                onSuccess = if (onDominantColor != null && scope != null) {
                    { success ->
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
                    }
                } else {
                    null
                },
                onError = {
                    if (!isSymbol) {
                        logoFailed = true
                    } else {
                        symbolFailed = true
                        onDominantColor?.invoke(null)
                    }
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
    Image(
        painter = painterResource(id = R.drawable.pokemon_tcg_logo_fallback),
        contentDescription = "Pokémon TCG",
        contentScale = ContentScale.Fit,
        modifier = modifier.padding(horizontal = 2.dp, vertical = 2.dp)
    )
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddOrEditCardSheet(
    card: CardCatalogEntity,
    variantCards: List<CardCatalogEntity> = listOf(card),
    initialEntry: CollectionItemEntity? = null,
    title: String = if (initialEntry == null) "Dodaj do kolekcji" else "Edytuj egzemplarz",
    showLanguageBadge: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (variant: CardVariant, condition: CardCondition, quantity: Int) -> Unit = { _, _, _ -> },
    onConfirmWithCard: ((selectedCard: CardCatalogEntity, variant: CardVariant, condition: CardCondition, quantity: Int, purchasePricePln: Double) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val orderedPrintVariants = remember(card, variantCards) {
        val pool = if (variantCards.any { it.cardId == card.cardId }) variantCards else (listOf(card) + variantCards)
        pool.distinctBy { it.cardId }.sortedPrintVariants()
    }
    val basePrintName = orderedPrintVariants.firstOrNull()?.name ?: card.name
    var activeCard by remember(card.cardId, initialEntry?.id) {
        mutableStateOf(card)
    }

    val availableVariants = remember(activeCard, initialEntry) {
        val base = activeCard.availableVariants().toMutableList()
        initialEntry?.let { entry ->
            val currentVar = runCatching { CardVariant.valueOf(entry.variant) }.getOrNull()
            if (currentVar != null && !base.contains(currentVar)) {
                base.add(currentVar)
            }
        }
        base
    }

    var selectedVariant by remember(activeCard.cardId, initialEntry) {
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
            initialEntry?.purchasePricePln?.takeIf { it > 0.0 }?.let {
                String.format(java.util.Locale.US, "%.2f", it)
            }.orEmpty()
        )
    }

    val normalizedRarity = activeCard.normalizedRarityBucket()
    val sheetLangLabel = activeCard.cardLanguage().shortBadge

    val predictiveBackProgress = remember { Animatable(0f) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = VaultSheetShape,
        dragHandle = { VaultDragHandle() },
        tonalElevation = 0.dp,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = VaultSurfaceElevated,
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
            } catch (_: kotlinx.coroutines.CancellationException) {
                predictiveBackProgress.animateTo(0f, tween(130))
            }
        }
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
            val scrollGuard = rememberBottomSheetScrollGuard()
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .nestedScroll(scrollGuard)
                    .verticalScroll(scrollState)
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
                        card = activeCard,
                        highRes = false,
                        modifier = Modifier.width(78.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        val hasDisplaySetName = activeCard.setName.isNotBlank() &&
                            !activeCard.setName.equals("Custom", ignoreCase = true)
                        TitleWithLanguageTag(
                            title = activeCard.name,
                            languageBadge = sheetLangLabel,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2
                        )
                        Text(
                            text = if (hasDisplaySetName) "${activeCard.setName} · ${activeCard.displayNumber}" else activeCard.displayNumber,
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = normalizedRarity,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (initialEntry == null && orderedPrintVariants.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Rodzaj karty (${orderedPrintVariants.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        orderedPrintVariants.forEachIndexed { idx, printOption ->
                            val label = printOption.printVariantLabel(basePrintName)
                            SheetSelectableChip(
                                label = label,
                                selected = activeCard.cardId == printOption.cardId,
                                onClick = { activeCard = printOption },
                                modifier = Modifier.testTag("card_print_variant_chip_$idx")
                            )
                        }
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
                if (!activeCard.hasReverse) {
                    Text(
                        text = "Wariant Reverse Holo nie występuje dla tej karty w katalogu kart.",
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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ilość egzemplarzy",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AmoledBlack,
                    modifier = Modifier.height(52.dp)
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
                            text = com.example.ui.util.Formatters.formatInt(quantity),
                            style = TabularNumberStyle.copy(
                                fontSize = MaterialTheme.typography.titleMedium.fontSize,
                                fontWeight = FontWeight.Bold
                            ),
                            color = TextPrimary,
                            modifier = Modifier.width(32.dp),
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

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Cena zakupu za 1 szt. (PLN, opcjonalnie)",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = purchasePriceInput,
                    onValueChange = { raw ->
                        if (raw.all { it.isDigit() || it == '.' || it == ',' }) {
                            purchasePriceInput = raw
                        }
                    },
                    placeholder = { Text("np. 25.00", color = TextMuted) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanAccent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = AmoledBlack,
                        unfocusedContainerColor = AmoledBlack,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_purchase_price_input")
                )
            }

            Button(
                onClick = {
                    val parsedPurchasePrice = purchasePriceInput
                        .trim()
                        .replace(',', '.')
                        .toDoubleOrNull()
                        ?.takeIf { it > 0.0 }
                        ?: 0.0
                    if (onConfirmWithCard != null) {
                        onConfirmWithCard(activeCard, selectedVariant, selectedCondition, quantity, parsedPurchasePrice)
                    } else {
                        onConfirm(selectedVariant, selectedCondition, quantity)
                    }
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddOrEditSealedSheet(
    sealed: SealedProductEntity,
    initialEntry: SealedCollectionItemEntity? = null,
    title: String = if (initialEntry == null) "Dodaj produkt do kolekcji" else "Edytuj produkt",
    showLanguageBadge: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (condition: CardCondition, quantity: Int, purchasePricePln: Double) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
            initialEntry?.purchasePricePln?.takeIf { it > 0.0 }?.let {
                String.format(java.util.Locale.US, "%.2f", it)
            }.orEmpty()
        )
    }
    val sheetLangLabel = sealed.cardLanguage().shortBadge

    val predictiveBackProgress = remember { Animatable(0f) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = VaultSheetShape,
        dragHandle = { VaultDragHandle() },
        tonalElevation = 0.dp,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = VaultSurfaceElevated,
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
            } catch (_: kotlinx.coroutines.CancellationException) {
                predictiveBackProgress.animateTo(0f, tween(130))
            }
        }
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
            val scrollGuard = rememberBottomSheetScrollGuard()
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .nestedScroll(scrollGuard)
                    .verticalScroll(scrollState)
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
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SealedArtwork(
                        sealed = sealed,
                        modifier = Modifier.width(78.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        val hasDisplaySetName = sealed.setName.isNotBlank() &&
                            !sealed.setName.equals("Custom", ignoreCase = true)
                        TitleWithLanguageTag(
                            title = sealed.name,
                            languageBadge = sheetLangLabel,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2
                        )
                        if (hasDisplaySetName) {
                            Text(
                                text = sealed.setName,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Ilość sztuk",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AmoledBlack,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { if (quantity > 1) quantity-- },
                            enabled = quantity > 1,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("sealed_qty_minus")
                        ) {
                            Text(
                                text = "−",
                                style = MaterialTheme.typography.titleLarge,
                                color = if (quantity > 1) TextPrimary else TextMuted
                            )
                        }
                        Text(
                            text = "$quantity",
                            style = TabularNumberStyle.copy(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = TextPrimary
                        )
                        IconButton(
                            onClick = { quantity++ },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("sealed_qty_plus")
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

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Cena zakupu za 1 szt. (PLN, opcjonalnie)",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = purchasePriceInput,
                    onValueChange = { raw ->
                        if (raw.all { it.isDigit() || it == '.' || it == ',' }) {
                            purchasePriceInput = raw
                        }
                    },
                    placeholder = { Text("np. 249.99", color = TextMuted) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanAccent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = AmoledBlack,
                        unfocusedContainerColor = AmoledBlack,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sealed_purchase_price_input")
                )
            }

            Button(
                onClick = {
                    val parsedPurchasePrice = purchasePriceInput
                        .trim()
                        .replace(',', '.')
                        .toDoubleOrNull()
                        ?.takeIf { it > 0.0 }
                        ?: 0.0
                    onConfirm(selectedCondition, quantity, parsedPurchasePrice)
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
                    .testTag("confirm_sealed_action_button")
            ) {
                Text(
                    text = if (initialEntry == null) "Zapisz w kolekcji" else "Zaktualizuj produkt",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }
            }
        }
    }
}

/**
 * Prevents Material 3 1.4 ModalBottomSheet from bouncing/oscillating up and down when
 * swiping upward, while ensuring a single downward swipe closes the sheet reliably.
 *
 * Place `.nestedScroll(scrollGuard)` BEFORE `.verticalScroll(scrollState)` so unconsumed
 * upward drag/fling deltas are swallowed before reaching ModalBottomSheet's
 * ConsumeSwipeWithinBottomSheetBoundsNestedScrollConnection (which otherwise forwards
 * negative velocity into the spring-based SheetState.settle()).
 */
@Composable
fun rememberBottomSheetScrollGuard(
    scrollState: androidx.compose.foundation.ScrollState? = null,
    onQuickDismiss: (() -> Unit)? = null
): NestedScrollConnection {
    val density = LocalDensity.current
    val topDismissVelocityPx = with(density) { 150.dp.toPx() }
    val strongDismissVelocityPx = with(density) { 320.dp.toPx() }
    val topDismissDragPx = with(density) { 80.dp.toPx() }
    val strongDismissDragPx = with(density) { 110.dp.toPx() }
    val latestOnQuickDismiss by rememberUpdatedState(onQuickDismiss)
    val latestScrollState by rememberUpdatedState(scrollState)
    return remember(topDismissVelocityPx, strongDismissVelocityPx, topDismissDragPx, strongDismissDragPx) {
        object : NestedScrollConnection {
            private var lastInnerScrollTopMs = 0L
            private var unconsumedDownPx = 0f

            private fun hasRecentInnerScroll(nowMs: Long): Boolean {
                val last = lastInnerScrollTopMs
                return last > 0L && (nowMs - last) <= 180L
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val nowMs = android.os.SystemClock.uptimeMillis()
                if (source == NestedScrollSource.UserInput) {
                    if (consumed.y > 4f) {
                        lastInnerScrollTopMs = nowMs
                    }
                    if (available.y > 0f) {
                        val atTop = latestScrollState?.value == 0
                        // If a fresh pull-down starts already at the top after the previous scroll settled,
                        // clear stale inner-scroll state so a single swipe closes immediately.
                        if (atTop && consumed.y == 0f && !hasRecentInnerScroll(nowMs)) {
                            lastInnerScrollTopMs = 0L
                        }
                        unconsumedDownPx += available.y
                    } else if (available.y < 0f || consumed.y < -4f) {
                        unconsumedDownPx = 0f
                    }
                }
                // Always swallow unconsumed upward drag/fling so the sheet never shoots upward or bounces.
                if (available.y < 0f) {
                    return Offset(0f, available.y)
                }
                // Swallow weak residual downward fling frames only when a pure inner scroll just reached top
                // (never block an active downward pull-to-dismiss drag!).
                if (available.y > 0f &&
                    source == NestedScrollSource.SideEffect &&
                    unconsumedDownPx == 0f &&
                    hasRecentInnerScroll(nowMs)
                ) {
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val nowMs = android.os.SystemClock.uptimeMillis()
                val hadRecentInnerScroll = hasRecentInnerScroll(nowMs)
                val draggedDownPx = unconsumedDownPx
                lastInnerScrollTopMs = 0L
                unconsumedDownPx = 0f
                // Never forward upward velocity into M3 1.4's spring-based SheetState.settle().
                if (available.y < 0f) {
                    return Velocity(0f, available.y)
                }
                val dismissCallback = latestOnQuickDismiss
                if (dismissCallback != null) {
                    val shouldDismissFromTop = !hadRecentInnerScroll &&
                        (available.y >= topDismissVelocityPx || draggedDownPx >= topDismissDragPx)
                    val shouldDismissAfterScroll = hadRecentInnerScroll &&
                        (available.y >= strongDismissVelocityPx || draggedDownPx >= strongDismissDragPx)
                    if (shouldDismissFromTop || shouldDismissAfterScroll) {
                        dismissCallback()
                        return Velocity(0f, available.y)
                    }
                }
                // Block only gentle residual downward velocity right after inner content scrolled to top.
                if (available.y > 0f && hadRecentInnerScroll && available.y < strongDismissVelocityPx) {
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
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

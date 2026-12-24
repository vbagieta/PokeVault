package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LossCoral
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VaultControlFill
import com.example.ui.theme.VaultSeparator
import com.example.ui.theme.VaultSurface
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.roundToInt

/**
 * Shared spring specs matching modern iOS motion (snappy, minimal overshoot).
 */
val VaultSpringFloat = spring<Float>(
    dampingRatio = 0.88f,
    stiffness = 460f
)

val VaultSpringVisibility = spring<androidx.compose.ui.unit.IntSize>(
    dampingRatio = 0.90f,
    stiffness = 420f
)

val VaultSurfaceStroke = 0.5.dp
val VaultDialogShape = RoundedCornerShape(26.dp)
val VaultSheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
val VaultMenuShape = RoundedCornerShape(18.dp)
val VaultMenuBorder = androidx.compose.foundation.BorderStroke(VaultSurfaceStroke, Color.White.copy(alpha = 0.10f))

/**
 * Consistent non-glass circular Settings icon button used across all screens.
 */
@Composable
fun SettingsIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 19.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.09f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = androidx.compose.material.icons.Icons.Filled.Settings,
            contentDescription = "Ustawienia",
            tint = TextPrimary,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Circular red-tinted Liquid Glass icon button (used for delete "X" on RemoteErasScreen).
 */
@Composable
fun LiquidGlassDestructiveIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 19.dp,
    enabled: Boolean = true,
    backdropFallbackColor: Color = Color(0xFF28181A)
) {
    val activeBackdrop = rememberCanvasBackdrop {
        drawRect(backdropFallbackColor)
    }
    val enabledProgress by animateFloatAsState(
        targetValue = if (enabled) 1f else 0f,
        animationSpec = tween(durationMillis = 150),
        label = "liquid_destructive_icon_enabled"
    )
    Box(
        modifier = modifier
            .size(size)
            .drawBackdrop(
                backdrop = activeBackdrop,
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
                highlight = {
                    Highlight.Default.copy(alpha = 0.44f * androidx.compose.ui.util.lerp(0.45f, 1f, enabledProgress))
                },
                shadow = {
                    Shadow(
                        radius = 6f.dp,
                        color = Color.Black.copy(alpha = 0.24f * enabledProgress)
                    )
                },
                onDrawSurface = {
                    val alpha = 0.20f * androidx.compose.ui.util.lerp(0.50f, 1f, enabledProgress)
                    drawRect(LossCoral.copy(alpha = alpha))
                }
            )
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = LossCoral.copy(alpha = androidx.compose.ui.util.lerp(0.45f, 1f, enabledProgress)),
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Lightweight circular/capsule icon button powered by Kyant0/AndroidLiquidGlass.
 * Pass a parent `LayerBackdrop` when floating over scrolling content, or leave null
 * to use a safe canvas backdrop for static header bars.
 */
@Composable
fun LiquidGlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    backdropFallbackColor: Color = ObsidianBg,
    size: Dp = 42.dp,
    iconSize: Dp = 19.dp,
    tint: Color = TextPrimary,
    surfaceTint: Color = Color.White.copy(alpha = 0.08f),
    enabled: Boolean = true,
    isLoading: Boolean = false
) {
    val activeBackdrop = backdrop ?: rememberCanvasBackdrop {
        drawRect(backdropFallbackColor)
    }
    Box(
        modifier = modifier
            .size(size)
            .drawBackdrop(
                backdrop = activeBackdrop,
                shape = { CircleShape },
                effects = {
                    vibrancy()
                    blur(10f.dp.toPx())
                    lens(
                        refractionHeight = 10f.dp.toPx(),
                        refractionAmount = 12f.dp.toPx(),
                        chromaticAberration = false
                    )
                },
                highlight = { Highlight.Default.copy(alpha = 0.55f) },
                shadow = {
                    Shadow(
                        radius = 6f.dp,
                        color = Color.Black.copy(alpha = 0.25f)
                    )
                },
                onDrawSurface = {
                    drawRect(surfaceTint)
                }
            )
            .clip(CircleShape)
            .clickable(enabled = enabled && !isLoading, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = tint,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp)
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint.copy(alpha = if (enabled) 1f else 0.45f),
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * White-tinted Liquid Glass primary pill button powered by Kyant0/AndroidLiquidGlass.
 * When placed over scrolling content OUTSIDE its layerBackdrop, pass that backdrop for real refraction.
 * Inside a scrollable layerBackdrop container, leave backdrop = null to avoid recursive capture.
 */
@Composable
fun LiquidGlassWhiteButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    backdrop: Backdrop? = null,
    backdropFallbackColor: Color = Color(0xFF2C2C2C),
    content: @Composable RowScope.() -> Unit
) {
    val activeBackdrop = backdrop ?: rememberCanvasBackdrop {
        drawRect(backdropFallbackColor)
    }
    val enabledProgress by animateFloatAsState(
        targetValue = if (enabled) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "liquid_white_button_enabled"
    )
    Box(
        modifier = modifier
            .drawBackdrop(
                backdrop = activeBackdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    blur(10f.dp.toPx())
                    lens(
                        refractionHeight = 10f.dp.toPx(),
                        refractionAmount = 12f.dp.toPx(),
                        chromaticAberration = false
                    )
                },
                highlight = {
                    Highlight.Default.copy(alpha = androidx.compose.ui.util.lerp(0.24f, 0.92f, enabledProgress))
                },
                shadow = {
                    Shadow(
                        radius = 8f.dp,
                        color = Color.Black.copy(alpha = androidx.compose.ui.util.lerp(0.10f, 0.28f, enabledProgress))
                    )
                },
                onDrawSurface = {
                    val baseAlpha = androidx.compose.ui.util.lerp(0.16f, 0.82f, enabledProgress)
                    val topAlpha = androidx.compose.ui.util.lerp(0.24f, 0.95f, enabledProgress)
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = topAlpha),
                                Color.White.copy(alpha = baseAlpha)
                            )
                        )
                    )
                }
            )
            .clip(shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/**
 * Circular white-tinted Liquid Glass icon button powered by Kyant0/AndroidLiquidGlass.
 */
@Composable
fun LiquidGlassWhiteIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    enabled: Boolean = true,
    backdrop: Backdrop? = null,
    backdropFallbackColor: Color = Color(0xFF2C2C2C)
) {
    val activeBackdrop = backdrop ?: rememberCanvasBackdrop {
        drawRect(backdropFallbackColor)
    }
    val enabledProgress by animateFloatAsState(
        targetValue = if (enabled) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "liquid_white_icon_enabled"
    )
    Box(
        modifier = modifier
            .size(size)
            .drawBackdrop(
                backdrop = activeBackdrop,
                shape = { CircleShape },
                effects = {
                    vibrancy()
                    blur(10f.dp.toPx())
                    lens(
                        refractionHeight = 10f.dp.toPx(),
                        refractionAmount = 12f.dp.toPx(),
                        chromaticAberration = false
                    )
                },
                highlight = {
                    Highlight.Default.copy(alpha = androidx.compose.ui.util.lerp(0.24f, 0.92f, enabledProgress))
                },
                shadow = {
                    Shadow(
                        radius = 8f.dp,
                        color = Color.Black.copy(alpha = androidx.compose.ui.util.lerp(0.10f, 0.28f, enabledProgress))
                    )
                },
                onDrawSurface = {
                    val baseAlpha = androidx.compose.ui.util.lerp(0.16f, 0.82f, enabledProgress)
                    val topAlpha = androidx.compose.ui.util.lerp(0.24f, 0.95f, enabledProgress)
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = topAlpha),
                                Color.White.copy(alpha = baseAlpha)
                            )
                        )
                    )
                }
            )
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.Black.copy(alpha = androidx.compose.ui.util.lerp(0.42f, 0.94f, enabledProgress)),
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Universal tinted Liquid Glass text/action button powered by Kyant0/AndroidLiquidGlass.
 * Supports neutral dark glass, active bright highlight, and destructive red-tinted glass.
 */
@Composable
fun LiquidGlassTintedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    destructive: Boolean = false,
    shape: Shape = CircleShape,
    tintColor: Color = when {
        destructive -> LossCoral
        active -> Color(0xFF3A3A3A)
        else -> Color(0xFF222222)
    },
    surfaceAlpha: Float = when {
        destructive -> 0.20f
        active -> 0.84f
        else -> 0.72f
    },
    horizontalPadding: Dp = 13.dp,
    backdrop: Backdrop? = null,
    backdropFallbackColor: Color = Color(0xFF262626),
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable RowScope.() -> Unit
) {
    val activeBackdrop = backdrop ?: rememberCanvasBackdrop {
        drawRect(backdropFallbackColor)
    }
    val enabledProgress by animateFloatAsState(
        targetValue = if (enabled) 1f else 0f,
        animationSpec = tween(durationMillis = 150),
        label = "liquid_tinted_btn_enabled"
    )
    val activeProgress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "liquid_tinted_btn_active"
    )
    Box(
        modifier = modifier
            .drawBackdrop(
                backdrop = activeBackdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    blur(10f.dp.toPx())
                    lens(
                        refractionHeight = 8f.dp.toPx(),
                        refractionAmount = 10f.dp.toPx(),
                        chromaticAberration = false
                    )
                },
                highlight = {
                    val base = when {
                        destructive -> 0.42f
                        else -> androidx.compose.ui.util.lerp(0.38f, 0.76f, activeProgress)
                    }
                    Highlight.Default.copy(alpha = base * androidx.compose.ui.util.lerp(0.45f, 1f, enabledProgress))
                },
                shadow = {
                    Shadow(
                        radius = 6f.dp,
                        color = Color.Black.copy(alpha = 0.26f * enabledProgress)
                    )
                },
                onDrawSurface = {
                    val topTint = if (destructive) {
                        tintColor.copy(alpha = (surfaceAlpha + 0.08f) * androidx.compose.ui.util.lerp(0.55f, 1f, enabledProgress))
                    } else {
                        tintColor.copy(alpha = (surfaceAlpha + 0.08f) * androidx.compose.ui.util.lerp(0.55f, 1f, enabledProgress))
                    }
                    val bottomTint = tintColor.copy(
                        alpha = surfaceAlpha * androidx.compose.ui.util.lerp(0.50f, 1f, enabledProgress)
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(topTint, bottomTint)
                        )
                    )
                    if (!destructive && activeProgress > 0.01f) {
                        drawRect(Color.White.copy(alpha = 0.14f * activeProgress * enabledProgress))
                    }
                }
            )
            .clip(shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = horizontalPadding),
        contentAlignment = contentAlignment
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/**
 * Tinted Liquid Glass card/tile surface for Set tiles and grouped forms.
 * Uses a lightweight canvas backdrop for smooth 60fps scrolling with authentic lens bevel & sheen.
 */
@Composable
fun LiquidGlassTile(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    accentTint: Color? = null,
    tintAlpha: Float = 0.14f,
    baseColor: Color = Color(0xFF141414),
    highlightAlpha: Float = 0.44f,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val tileBackdrop = rememberCanvasBackdrop {
        drawRect(baseColor)
    }
    Column(
        modifier = modifier
            .drawBackdrop(
                backdrop = tileBackdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    blur(10f.dp.toPx())
                    lens(
                        refractionHeight = 8f.dp.toPx(),
                        refractionAmount = 10f.dp.toPx(),
                        chromaticAberration = false
                    )
                },
                highlight = { Highlight.Default.copy(alpha = highlightAlpha) },
                shadow = {
                    Shadow(
                        radius = 8f.dp,
                        color = Color.Black.copy(alpha = 0.34f)
                    )
                },
                onDrawSurface = {
                    val topColor = if (accentTint != null) {
                        Color.White.copy(alpha = 0.055f)
                    } else {
                        Color.White.copy(alpha = 0.045f)
                    }
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                baseColor.copy(alpha = 0.90f),
                                baseColor.copy(alpha = 0.82f)
                            )
                        )
                    )
                    if (accentTint != null) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    accentTint.copy(alpha = tintAlpha),
                                    accentTint.copy(alpha = tintAlpha * 0.25f)
                                )
                            )
                        )
                    }
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(topColor, Color.Transparent)
                        )
                    )
                }
            )
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        content = content
    )
}

/**
 * Apple-style Segmented Control using Kyant0/AndroidLiquidGlass for the floating active pill.
 */
@Composable
fun LiquidSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 38.dp,
    containerColor: Color = VaultControlFill,
    backdrop: Backdrop? = null,
    testTagPrefix: String? = null,
    optionTestTags: List<String>? = null
) {
    if (options.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val safeIndex = selectedIndex.coerceIn(0, options.lastIndex)
    val animatedIndex by animateFloatAsState(
        targetValue = safeIndex.toFloat(),
        animationSpec = VaultSpringFloat,
        label = "segmented_control_indicator"
    )
    val activeBackdrop = backdrop ?: rememberCanvasBackdrop {
        drawRect(VaultSurface)
    }
    val density = LocalDensity.current
    val innerPad = 3.dp

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(containerColor)
            .padding(innerPad)
    ) {
        val innerWidthPx = with(density) { maxWidth.toPx() }
        val slotWidthPx = innerWidthPx / options.size.toFloat()
        val slotWidthDp = with(density) { slotWidthPx.toDp() }

        // Floating active indicator pill powered by AndroidLiquidGlass
        Box(
            modifier = Modifier
                .width(slotWidthDp)
                .fillMaxHeight()
                .offset {
                    IntOffset((animatedIndex * slotWidthPx).roundToInt(), 0)
                }
                .drawBackdrop(
                    backdrop = activeBackdrop,
                    shape = { CircleShape },
                    effects = {
                        vibrancy()
                        lens(
                            refractionHeight = 6f.dp.toPx(),
                            refractionAmount = 8f.dp.toPx(),
                            chromaticAberration = false
                        )
                    },
                    highlight = { Highlight.Default.copy(alpha = 0.72f) },
                    shadow = {
                        Shadow(
                            radius = 6f.dp,
                            color = Color.Black.copy(alpha = 0.24f)
                        )
                    },
                    onDrawSurface = {
                        drawRect(Color.White.copy(alpha = 0.96f))
                    }
                )
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEachIndexed { idx, label ->
                val isSelected = idx == safeIndex
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) ObsidianBg else TextSecondary,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "segmented_text_color_$idx"
                )
                val tag = optionTestTags?.getOrNull(idx)
                    ?: testTagPrefix?.let { "${it}_$idx" }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (idx != safeIndex) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(idx)
                            }
                        }
                        .then(if (tag != null) Modifier.testTag(tag) else Modifier)
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = textColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/**
 * Soft top edge fade under headers so scrolling content glides gently underneath.
 */
@Composable
fun HeaderScrollFade(
    modifier: Modifier = Modifier,
    height: Dp = 14.dp,
    color: Color = ObsidianBg
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        color.copy(alpha = 0.88f),
                        color.copy(alpha = 0.35f),
                        Color.Transparent
                    )
                )
            )
    )
}

/**
 * Detects 2-finger pinch-to-zoom to switch card grids between 2 columns (larger) and 3 columns (smaller).
 * Leaves 1-finger scrolling, taps, and horizontal pager swipes completely untouched.
 */
@Composable
fun Modifier.detectPinchGridColumns(
    currentColumns: Int,
    onColumnsChange: (Int) -> Unit
): Modifier {
    val latestCols by rememberUpdatedState(currentColumns)
    val latestOnChange by rememberUpdatedState(onColumnsChange)
    val haptic = LocalHapticFeedback.current
    return this.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var cumulativeZoom = 1f
            var triggered = false
            var hadMultiTouch = false
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pressedCount = event.changes.count { it.pressed }
                if (pressedCount >= 2) {
                    hadMultiTouch = true
                    val zoomStep = event.calculateZoom()
                    cumulativeZoom *= zoomStep
                    if (!triggered) {
                        if (cumulativeZoom >= 1.16f && latestCols > 2) {
                            triggered = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnChange(2)
                        } else if (cumulativeZoom <= 0.84f && latestCols < 3) {
                            triggered = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnChange(3)
                        }
                    }
                    event.changes.forEach { it.consume() }
                } else if (hadMultiTouch) {
                    // Consume the trailing lone finger so the grid never jumps up/down after a pinch
                    event.changes.forEach { it.consume() }
                }
            } while (event.changes.any { it.pressed })
        }
    }
}

/**
 * Locks a parent HorizontalPager while the user touches/swipes a child filter bar or LazyRow.
 */
@Composable
fun Modifier.blockParentPagerWhilePressed(
    onActiveChanged: ((Boolean) -> Unit)?
): Modifier {
    if (onActiveChanged == null) return this
    val latestCallback by rememberUpdatedState(onActiveChanged)
    DisposableEffect(Unit) {
        onDispose { latestCallback(false) }
    }
    return this.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.any { it.pressed }) {
                    latestCallback(true)
                    try {
                        do {
                            val next = awaitPointerEvent(PointerEventPass.Initial)
                        } while (next.changes.any { it.pressed })
                    } finally {
                        latestCallback(false)
                    }
                }
            }
        }
    }
}

/**
 * Full-width blurred dark mist band at the top edge so content scrolling underneath
 * smoothly blurs and dissolves into dark AMOLED fog.
 */
@Composable
fun TopDarkMistScrim(
    backdrop: LayerBackdrop,
    modifier: Modifier = Modifier,
    height: Dp = 112.dp
) {
    Box(modifier = modifier.fillMaxWidth().height(height)) {
        // Feathered real backdrop blur dissolving smoothly toward bottom
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Black,
                            0.52f to Color.Black.copy(alpha = 0.78f),
                            0.82f to Color.Black.copy(alpha = 0.28f),
                            1.0f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { RectangleShape },
                    effects = {
                        blur(22f.dp.toPx())
                    },
                    onDrawSurface = {
                        drawRect(Color(0xFF050505).copy(alpha = 0.32f))
                    }
                )
        )
        // Rich dark Obsidian mist gradient over the blur
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to ObsidianBg.copy(alpha = 0.90f),
                        0.38f to ObsidianBg.copy(alpha = 0.70f),
                        0.72f to ObsidianBg.copy(alpha = 0.32f),
                        1.0f to Color.Transparent
                    )
                )
        )
    }
}

/**
 * Clean, transparent, borderless header container (invisible edge, no Liquid Glass, no mist scrim).
 * Keeps consistent vertical spacing and aligns title row height (42.dp) with the floating Settings button.
 */
@Composable
fun FloatingLiquidHeader(
    backdrop: LayerBackdrop? = null,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    horizontalPadding: Dp = 16.dp,
    showStatusBarScrim: Boolean = false,
    bottomContent: (@Composable ColumnScope.() -> Unit)? = null,
    headerContent: @Composable RowScope.() -> Unit
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = horizontalPadding)
                .padding(top = 10.dp, bottom = 2.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                content = headerContent
            )
            if (bottomContent != null) {
                bottomContent()
            }
        }
    }
}

/**
 * Liquid Glass DropdownMenu wrapper shared across all sort & selection lists.
 * Uses a transparent M3 DropdownMenu popup with a real Kyant0/AndroidLiquidGlass bezel & surface.
 */
@Composable
fun LiquidDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, (-2).dp),
    shape: Shape = VaultMenuShape,
    content: @Composable ColumnScope.() -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        offset = offset,
        shape = shape,
        border = null,
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier
    ) {
        val menuBackdrop = rememberCanvasBackdrop {
            drawRect(Color(0xFF1A1A1A).copy(alpha = 0.88f))
        }
        Column(
            modifier = Modifier
                .drawBackdrop(
                    backdrop = menuBackdrop,
                    shape = { shape },
                    effects = {
                        vibrancy()
                        blur(12f.dp.toPx())
                        lens(
                            refractionHeight = 20f.dp.toPx(),
                            refractionAmount = 22f.dp.toPx(),
                            chromaticAberration = false
                        )
                    },
                    highlight = { Highlight.Default },
                    shadow = {
                        Shadow(
                            radius = 12f.dp,
                            color = Color.Black.copy(alpha = 0.36f)
                        )
                    },
                    onDrawSurface = {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF242424).copy(alpha = 0.86f),
                                    Color(0xFF141414).copy(alpha = 0.82f)
                                )
                            )
                        )
                    }
                )
                .clip(shape),
            content = content
        )
    }
}

/**
 * Clean translucent circular icon button for use INSIDE FloatingLiquidHeader
 * (avoids nested drawBackdrop recursion while matching the dark-tinted glass header aesthetic).
 */
@Composable
fun HeaderGlassActionButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
    tint: Color = TextPrimary
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.11f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Dark-tinted Liquid Glass panel for dropdown filters right beneath FloatingLiquidHeader.
 * Optional `onTouchActiveChanged` locks parent HorizontalPager while swiping filter rows.
 */
@Composable
fun FloatingLiquidPanel(
    backdrop: LayerBackdrop? = null,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    onTouchActiveChanged: ((Boolean) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val activeBackdrop = backdrop ?: rememberCanvasBackdrop {
        drawRect(Color(0xFF161616))
    }
    val hasLiveBackdrop = backdrop != null
    Column(
        modifier = modifier
            .fillMaxWidth()
            .blockParentPagerWhilePressed(onTouchActiveChanged)
            .drawBackdrop(
                backdrop = activeBackdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    blur(20f.dp.toPx())
                    lens(
                        refractionHeight = 12f.dp.toPx(),
                        refractionAmount = 14f.dp.toPx(),
                        chromaticAberration = false
                    )
                },
                highlight = { Highlight.Default.copy(alpha = 0.36f) },
                shadow = {
                    Shadow(
                        radius = 12f.dp,
                        color = Color.Black.copy(alpha = 0.40f)
                    )
                },
                onDrawSurface = {
                    val alpha = if (hasLiveBackdrop) 0.74f else 0.82f
                    drawRect(Color(0xFF0A0A0A).copy(alpha = alpha))
                }
            )
            .clip(shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        content = content
    )
}

/**
 * Compact, borderless iOS-style filter pill chip.
 */
@Composable
fun SoftPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 34.dp
) {
    val contentColor by animateColorAsState(
        targetValue = if (selected) ObsidianBg else TextPrimary.copy(alpha = 0.88f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "soft_pill_fg"
    )
    if (selected) {
        LiquidGlassWhiteButton(
            onClick = onClick,
            shape = CircleShape,
            modifier = modifier.height(height)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else {
        LiquidGlassTintedButton(
            onClick = onClick,
            shape = CircleShape,
            horizontalPadding = 13.dp,
            modifier = modifier.height(height)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Subtle translucent pill badge for card/product artwork corners.
 */
@Composable
fun ArtworkPillBadge(
    text: String,
    modifier: Modifier = Modifier,
    backgroundColor: Color = Color.Black.copy(alpha = 0.68f),
    contentColor: Color = Color.White
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(backgroundColor)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = contentColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Helpers for correct Polish numeral declension across headers and settings.
 */
object PolishPlurals {
    fun pluralForm(count: Int, one: String, few: String, many: String): String {
        val abs = kotlin.math.abs(count)
        val mod10 = abs % 10
        val mod100 = abs % 100
        return when {
            abs == 1 -> one
            mod10 in 2..4 && mod100 !in 12..14 -> few
            else -> many
        }
    }

    fun sets(count: Int): String = "$count ${pluralForm(count, "set", "sety", "setów")}"
    fun cards(count: Int): String = "$count ${pluralForm(count, "karta", "karty", "kart")}"
    fun products(count: Int): String = "$count ${pluralForm(count, "produkt", "produkty", "produktów")}"
    fun startedSets(count: Int): String = "$count ${pluralForm(count, "rozpoczęty", "rozpoczęte", "rozpoczętych")}"
    fun completedSets(count: Int): String = "$count ${pluralForm(count, "kompletny", "kompletne", "kompletnych")}"
}

/**
 * Slim iOS-style drag handle shared by all ModalBottomSheets.
 */
@Composable
fun VaultDragHandle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.24f))
        )
    }
}

/**
 * Thin inset separator for dropdown menus and option lists.
 */
@Composable
fun VaultMenuDivider(startPadding: Dp = 16.dp) {
    HorizontalDivider(
        color = VaultSeparator,
        thickness = 0.5.dp,
        modifier = Modifier.padding(start = startPadding, end = 12.dp)
    )
}

/**
 * Dialog action hierarchy helpers: white primary, muted red destructive, subtle cancel.
 */
@Composable
fun VaultDialogPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.White.copy(alpha = 0.16f),
            contentColor = Color.White,
            disabledContainerColor = Color.White.copy(alpha = 0.08f),
            disabledContentColor = Color.White.copy(alpha = 0.45f)
        ),
        modifier = modifier.height(40.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1
        )
    }
}

@Composable
fun VaultDialogDestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = LossCoral.copy(alpha = 0.16f),
            contentColor = LossCoral,
            disabledContainerColor = LossCoral.copy(alpha = 0.08f),
            disabledContentColor = LossCoral.copy(alpha = 0.45f)
        ),
        modifier = modifier.height(40.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1
        )
    }
}

@Composable
fun VaultDialogCancelButton(
    text: String = "Anuluj",
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TextButton(
        onClick = onClick,
        shape = CircleShape,
        modifier = modifier.height(40.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            color = TextSecondary,
            maxLines = 1
        )
    }
}

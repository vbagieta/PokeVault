package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Pure OLED black background with dark technical catalog surfaces
val ObsidianBg = Color(0xFF000000)
val VaultSurface = Color(0xFF121214)
val VaultSurfaceElevated = Color(0xFF1A1A1D)
val VaultSurfaceHighest = Color(0xFF242428)
val VaultBorder = Color(0xFF27272A)
val VaultBorderSubtle = Color(0xFF1E1E22)

// Liquid Glass design tokens (used exclusively by FloatingVaultNavBar)
val LiquidGlassBase = Color(0xFF18181D).copy(alpha = 0.94f)
val LiquidGlassSpecularBrush = Brush.verticalGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.10f),
        Color.White.copy(alpha = 0.01f),
        Color.White.copy(alpha = 0.04f)
    )
)
val LiquidGlassRimBrush = Brush.verticalGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.26f),
        Color.White.copy(alpha = 0.10f)
    )
)

// High-contrast monochrome accent (white primary fill / crisp highlights)
val CyanAccent = Color(0xFFFAFAFA)
val CyanAccentDim = Color(0xFF27272A)

// Semantic indicators (P&L only)
val ProfitEmerald = Color(0xFF34D399)
val ProfitEmeraldBg = Color(0xFF0F241C)
val LossCoral = Color(0xFFF87171)
val LossCoralBg = Color(0xFF281517)
val AmberNotice = Color(0xFFD4D4D8)
val ReverseHoloViolet = Color(0xFFE4E4E7)

val TextPrimary = Color(0xFFFAFAFA)
val TextSecondary = Color(0xFFA1A1AA)
val TextMuted = Color(0xFF71717A)

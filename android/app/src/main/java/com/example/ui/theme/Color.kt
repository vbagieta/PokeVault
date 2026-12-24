package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Pure OLED black background with iOS-inspired neutral grey layered surfaces
val ObsidianBg = Color(0xFF000000)
val VaultSurface = Color(0xFF141414)
val VaultSurfaceElevated = Color(0xFF1C1C1C)
val VaultSurfaceHighest = Color(0xFF262626)
val VaultBorder = Color.White.copy(alpha = 0.08f)
val VaultBorderSubtle = Color.White.copy(alpha = 0.06f)
val VaultSeparator = Color.White.copy(alpha = 0.10f)
val VaultControlFill = Color.White.copy(alpha = 0.08f)

// Liquid Glass design tokens (used exclusively by FloatingVaultNavBar)
val LiquidGlassBase = Color(0xFF181818).copy(alpha = 0.94f)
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
val CyanAccentDim = Color(0xFF272727)

// Semantic indicators (P&L only)
val ProfitEmerald = Color(0xFF34D399)
val ProfitEmeraldBg = Color(0xFF0F241C)
val LossCoral = Color(0xFFF87171)
val LossCoralBg = Color(0xFF281517)
val AmberNotice = Color(0xFFD4D4D4)
val ReverseHoloViolet = Color(0xFFE4E4E4)

val TextPrimary = Color(0xFFFAFAFA)
val TextSecondary = Color(0xFFA1A1A1)
val TextMuted = Color(0xFF737373)

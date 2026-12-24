package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PokeVaultDarkColorScheme = darkColorScheme(
    primary = CyanAccent,
    onPrimary = ObsidianBg,
    primaryContainer = CyanAccentDim,
    onPrimaryContainer = TextPrimary,
    secondary = ProfitEmerald,
    onSecondary = ObsidianBg,
    secondaryContainer = ProfitEmeraldBg,
    onSecondaryContainer = ProfitEmerald,
    tertiary = ReverseHoloViolet,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = VaultSurface,
    onSurface = TextPrimary,
    surfaceVariant = VaultSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = VaultSurface,
    surfaceContainer = VaultSurfaceElevated,
    surfaceContainerHigh = VaultSurfaceHighest,
    outline = VaultBorder,
    outlineVariant = VaultBorderSubtle,
    error = LossCoral,
    onError = ObsidianBg,
    errorContainer = LossCoralBg,
    onErrorContainer = LossCoral
)

private val PokeVaultShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun PokeVaultTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PokeVaultDarkColorScheme,
        typography = PokeVaultTypography,
        shapes = PokeVaultShapes,
        content = content
    )
}

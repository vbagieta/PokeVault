package com.example.ui.screens

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import com.example.ui.components.LiquidGlassDestructiveIconButton
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.LiquidGlassTintedButton
import com.example.ui.components.LiquidGlassWhiteButton
import com.example.ui.components.LiquidSegmentedControl
import com.example.ui.components.VaultSurfaceStroke
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.example.data.remote.RemoteEraDto
import com.example.ui.components.horizontalTabSwipeGesture
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.LossCoral
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VaultBorder
import com.example.ui.theme.VaultIcons
import com.example.ui.theme.VaultSurface
import com.example.ui.theme.VaultSurfaceElevated
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

@Composable
fun RemoteErasScreen(
    state: SettingsUiState,
    onLoadCatalog: () -> Unit,
    onDownloadEra: (RemoteEraDto) -> Unit,
    onDeleteEra: (RemoteEraDto) -> Unit,
    onBack: () -> Unit,
    onBackProgressChanged: (Float) -> Unit = {}
) {
    val context = LocalContext.current
    var selectedLang by remember { mutableStateOf("all") }
    var refreshTriggered by remember { mutableStateOf(false) }
    var eraToDelete by remember { mutableStateOf<RemoteEraDto?>(null) }

    LaunchedEffect(state.isLoadingRemoteCatalog, refreshTriggered) {
        if (refreshTriggered && !state.isLoadingRemoteCatalog) {
            refreshTriggered = false
            if (state.remoteCatalogError == null) {
                android.widget.Toast.makeText(
                    context,
                    "Odświeżono katalog (${com.example.ui.util.Formatters.formatInt(state.remoteEras.size)} er).",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
    LaunchedEffect(state.remoteCatalogError, state.isLoadingRemoteCatalog) {
        val err = state.remoteCatalogError
        if (!state.isLoadingRemoteCatalog && err != null) {
            android.widget.Toast.makeText(
                context,
                err,
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }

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
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            )
            onBackProgressChanged(0f)
            onBack()
        } catch (_: CancellationException) {
            withContext(NonCancellable) {
                predictiveBackProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        if (state.remoteEras.isEmpty() && !state.isLoadingRemoteCatalog) {
            onLoadCatalog()
        }
    }

    val installedById = remember(state.installedModules) {
        state.installedModules.associateBy { it.moduleId.uppercase() }
    }
    val filteredEras = remember(state.remoteEras, selectedLang) {
        when (selectedLang) {
            "en" -> state.remoteEras.filter { it.language.equals("en", ignoreCase = true) }
            "jp" -> state.remoteEras.filter {
                it.language.equals("jp", ignoreCase = true) || it.language.equals("ja", ignoreCase = true)
            }
            else -> state.remoteEras
        }
    }

    val langKeys = remember { listOf("all", "en", "jp") }
    val currentLangIdx = langKeys.indexOf(selectedLang).coerceAtLeast(0)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = predictiveBackProgress.value
                translationX = p * size.width
                shape = RoundedCornerShape((p * 24f).dp)
                clip = p > 0f
            }
            .background(ObsidianBg)
            .horizontalTabSwipeGesture(
                currentIndex = currentLangIdx,
                itemCount = langKeys.size,
                onSelectIndex = { idx -> selectedLang = langKeys[idx] }
            )
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        val erasEdgeBackdrop = rememberLayerBackdrop()
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .layerBackdrop(erasEdgeBackdrop),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 0.dp,
                bottom = 84.dp
            )
        ) {
            // Scrollable iOS-style header with Liquid Glass refresh icon
            item(key = "remote_eras_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Katalogi kart",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary,
                                maxLines = 1
                            )
                        }
                        val refreshEnabled = !state.isLoadingRemoteCatalog && state.downloadingEraId == null
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.09f))
                                .clickable(enabled = refreshEnabled) {
                                    refreshTriggered = true
                                    onLoadCatalog()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (state.isLoadingRemoteCatalog) {
                                CircularProgressIndicator(
                                    color = TextPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Odśwież katalog",
                                    tint = if (refreshEnabled) TextPrimary else TextPrimary.copy(alpha = 0.45f),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }

                    val langOptions = listOf("all" to "Wszystkie", "en" to "EN", "jp" to "JP")
                    LiquidSegmentedControl(
                        options = langOptions.map { it.second },
                        selectedIndex = langOptions.indexOfFirst { it.first == selectedLang }.coerceAtLeast(0),
                        onSelect = { idx -> selectedLang = langOptions[idx].first },
                        height = 38.dp
                    )
                }
            }

            when {
                state.isLoadingRemoteCatalog && state.remoteEras.isEmpty() -> {
                    item(key = "remote_eras_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 72.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(color = TextPrimary, modifier = Modifier.size(30.dp))
                                Text(
                                    text = "Pobieranie katalogu er…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                filteredEras.isEmpty() -> {
                    item(key = "remote_eras_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 72.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Brak dostępnych er do wyświetlenia.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                        }
                    }
                }

                else -> {
                    items(filteredEras, key = { it.id }) { era ->
                        val totalParts = era.parts.size
                        val installedParts = era.parts.count { it.id.uppercase() in installedById }
                        val isFullyInstalled = totalParts > 0 && installedParts == totalParts
                        val isPartial = installedParts in 1 until totalParts
                        val needsUpdate = isFullyInstalled && era.parts.any { part ->
                            val local = installedById[part.id.uppercase()]
                            local != null &&
                                local.sha256.isNotEmpty() &&
                                part.sha256.isNotEmpty() &&
                                !local.sha256.equals(part.sha256, ignoreCase = true)
                        }
                        val isDownloading = state.downloadingEraId == era.id
                        val isQueued = era.id in state.queuedEraIds

                        RemoteEraCard(
                            era = era,
                            isFullyInstalled = isFullyInstalled,
                            isPartial = isPartial,
                            needsUpdate = needsUpdate,
                            isDownloading = isDownloading,
                            isQueued = isQueued,
                            progress = if (isDownloading) state.downloadProgress else 0f,
                            statusText = when {
                                isDownloading -> state.downloadStatusText
                                isQueued -> "W kolejce do instalacji…"
                                else -> null
                            },
                            actionsEnabled = !state.isBusy && !isQueued,
                            onDownload = { onDownloadEra(era) },
                            onDelete = { eraToDelete = era }
                        )
                    }
                }
            }

            item(key = "remote_eras_bottom_inset") {
                Spacer(modifier = Modifier.navigationBarsPadding())
            }
        }
        com.example.ui.components.VaultEdgeOledScrims(backdrop = erasEdgeBackdrop)
    }

    val pendingDeleteEra = eraToDelete
    if (pendingDeleteEra != null) {
        AlertDialog(
            onDismissRequest = { eraToDelete = null },
            shape = com.example.ui.components.VaultDialogShape,
            containerColor = VaultSurfaceElevated,
            tonalElevation = 0.dp,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = {
                Text(
                    text = "Usunąć ${pendingDeleteEra.name}?",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = "Usunie pobrane sety, karty, produkty oraz zdjęcia z ery ${pendingDeleteEra.name}. Karty zapisane w Twojej kolekcji zostaną zachowane.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                com.example.ui.components.VaultDialogDestructiveButton(
                    text = "Usuń",
                    onClick = {
                        eraToDelete = null
                        onDeleteEra(pendingDeleteEra)
                    }
                )
            },
            dismissButton = {
                com.example.ui.components.VaultDialogCancelButton(
                    onClick = { eraToDelete = null }
                )
            }
        )
    }
}

@Composable
private fun RemoteEraCard(
    era: RemoteEraDto,
    isFullyInstalled: Boolean,
    isPartial: Boolean,
    needsUpdate: Boolean,
    isDownloading: Boolean,
    isQueued: Boolean = false,
    progress: Float,
    statusText: String?,
    actionsEnabled: Boolean,
    onDownload: () -> Unit,
    onDelete: () -> Unit
) {
    val sizeText = formatBytesMb(era.totalSizeBytes).replace('.', ',')
    val partsHint = if (era.parts.size > 1) " · ${era.parts.size} części" else ""
    val sealedHint = if (era.sealedTotal > 0) " · ${com.example.ui.util.Formatters.formatInt(era.sealedTotal)} produktów" else ""

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = VaultSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = era.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "${com.example.ui.util.Formatters.formatInt(era.setsCount)} setów · ${com.example.ui.util.Formatters.formatInt(era.cardsTotal)} kart$sealedHint",
                    style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                    color = TextSecondary
                )
                Text(
                    text = "$sizeText$partsHint",
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                    color = TextMuted
                )
            }

            if (isDownloading || isQueued) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isDownloading) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        LinearProgressIndicator(
                            color = Color.White.copy(alpha = 0.5f),
                            trackColor = Color.White.copy(alpha = 0.10f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                    }
                    if (!statusText.isNullOrBlank()) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                            color = TextSecondary
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (needsUpdate) {
                        LiquidGlassWhiteButton(
                            onClick = onDownload,
                            enabled = actionsEnabled,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        ) {
                            Text(
                                text = "Aktualizuj",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = ObsidianBg.copy(alpha = if (actionsEnabled) 0.94f else 0.45f)
                            )
                        }
                        LiquidGlassDestructiveIconButton(
                            icon = VaultIcons.DeleteOutlined,
                            contentDescription = "Usuń erę",
                            onClick = onDelete,
                            enabled = actionsEnabled,
                            size = 42.dp,
                            iconSize = 18.dp
                        )
                    } else if (isFullyInstalled) {
                        LiquidGlassTintedButton(
                            onClick = {},
                            enabled = false,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        ) {
                            Text(
                                text = "Zainstalowano",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary.copy(alpha = 0.78f)
                            )
                        }
                        LiquidGlassDestructiveIconButton(
                            icon = VaultIcons.DeleteOutlined,
                            contentDescription = "Usuń erę",
                            onClick = onDelete,
                            enabled = actionsEnabled,
                            size = 42.dp,
                            iconSize = 18.dp
                        )
                    } else if (isPartial) {
                        LiquidGlassWhiteButton(
                            onClick = onDownload,
                            enabled = actionsEnabled,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        ) {
                            Text(
                                text = "Doinstaluj",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = ObsidianBg.copy(alpha = if (actionsEnabled) 0.94f else 0.45f)
                            )
                        }
                        LiquidGlassDestructiveIconButton(
                            icon = VaultIcons.DeleteOutlined,
                            contentDescription = "Usuń erę",
                            onClick = onDelete,
                            enabled = actionsEnabled,
                            size = 42.dp,
                            iconSize = 18.dp
                        )
                    } else {
                        LiquidGlassWhiteButton(
                            onClick = onDownload,
                            enabled = actionsEnabled,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                        ) {
                            Text(
                                text = "Zainstaluj",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = ObsidianBg.copy(alpha = if (actionsEnabled) 0.94f else 0.45f)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatBytesMb(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 100.0) {
        String.format(Locale.US, "%.0f MB", mb)
    } else {
        String.format(Locale.US, "%.1f MB", mb)
    }
}

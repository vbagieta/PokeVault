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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import com.example.data.remote.RemoteEraDto
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.LossCoral
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VaultBorder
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
    var refreshFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.isLoadingRemoteCatalog, refreshTriggered) {
        if (refreshTriggered && !state.isLoadingRemoteCatalog) {
            refreshTriggered = false
            refreshFeedback = if (state.remoteCatalogError == null) {
                "Odświeżono katalog (${state.remoteEras.size} er)."
            } else {
                null
            }
        }
    }
    LaunchedEffect(refreshFeedback) {
        if (refreshFeedback != null) {
            kotlinx.coroutines.delay(2500L)
            refreshFeedback = null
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = predictiveBackProgress.value
                translationX = p * size.width
                shape = RoundedCornerShape((p * 24f).dp)
                clip = p > 0f
            }
            .background(ObsidianBg)
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header matching SettingsScreen
        Row(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Katalogi kart",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                if (state.remoteEras.isNotEmpty()) {
                    Text(
                        text = "Dostępne ery: ${state.remoteEras.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
            IconButton(
                onClick = {
                    refreshFeedback = null
                    refreshTriggered = true
                    onLoadCatalog()
                },
                enabled = !state.isLoadingRemoteCatalog && state.downloadingEraId == null,
                modifier = Modifier
                    .size(44.dp)
                    .background(VaultSurface, CircleShape)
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
                        tint = TextPrimary
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Language filter chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("all" to "Wszystkie", "en" to "EN", "jp" to "JP").forEach { (code, label) ->
                    val selected = selectedLang == code
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) TextPrimary else VaultSurface,
                        border = BorderStroke(1.dp, if (selected) TextPrimary else VaultBorder),
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedLang = code }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (selected) ObsidianBg else TextPrimary
                            )
                        }
                    }
                }
            }

            refreshFeedback?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VaultSurfaceElevated,
                    border = BorderStroke(1.dp, ProfitEmerald.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = ProfitEmerald,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            state.remoteCatalogError?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VaultSurfaceElevated,
                    border = BorderStroke(1.dp, LossCoral.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = LossCoral,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            when {
                state.isLoadingRemoteCatalog && state.remoteEras.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(color = CyanAccent, modifier = Modifier.size(32.dp))
                            Text(
                                text = "Pobieranie katalogu er…",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                filteredEras.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Brak dostępnych er do wyświetlenia.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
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
                            val anyBusy = state.downloadingEraId != null || state.isBusy

                            RemoteEraCard(
                                era = era,
                                isFullyInstalled = isFullyInstalled,
                                isPartial = isPartial,
                                needsUpdate = needsUpdate,
                                isDownloading = isDownloading,
                                progress = if (isDownloading) state.downloadProgress else 0f,
                                statusText = if (isDownloading) state.downloadStatusText else null,
                                actionsEnabled = !anyBusy,
                                onDownload = { onDownloadEra(era) },
                                onDelete = { onDeleteEra(era) }
                            )
                        }
                        item {
                            Spacer(modifier = Modifier.navigationBarsPadding())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteEraCard(
    era: RemoteEraDto,
    isFullyInstalled: Boolean,
    isPartial: Boolean,
    needsUpdate: Boolean,
    isDownloading: Boolean,
    progress: Float,
    statusText: String?,
    actionsEnabled: Boolean,
    onDownload: () -> Unit,
    onDelete: () -> Unit
) {
    val langBadge = when (era.language.lowercase()) {
        "jp", "ja" -> "JP"
        "zh", "cn" -> "ZH"
        else -> "EN"
    }
    val sizeText = formatBytesMb(era.totalSizeBytes).replace('.', ',')
    val partsHint = if (era.parts.size > 1) " · ${era.parts.size} części" else ""
    val sealedHint = if (era.sealedTotal > 0) " · ${era.sealedTotal} produktów" else ""

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = VaultSurface,
        border = BorderStroke(1.dp, VaultBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = era.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.06f),
                        border = BorderStroke(1.dp, VaultBorder)
                    ) {
                        Text(
                            text = langBadge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = "${era.setsCount} setów · ${era.cardsTotal} kart$sealedHint",
                    style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                    color = TextSecondary
                )
                Text(
                    text = "$sizeText$partsHint",
                    style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                    color = TextMuted
                )
            }

            if (isDownloading) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        color = CyanAccent,
                        trackColor = ObsidianBg.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    if (!statusText.isNullOrBlank()) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                            color = CyanAccent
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
                        Button(
                            onClick = onDownload,
                            enabled = actionsEnabled,
                            border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent,
                                contentColor = CyanAccent
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        ) {
                            Text(
                                text = "Aktualizuj",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                        Button(
                            onClick = onDelete,
                            enabled = actionsEnabled,
                            border = BorderStroke(1.dp, LossCoral.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent,
                                contentColor = LossCoral
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                            modifier = Modifier.height(42.dp)
                        ) {
                            Text(
                                text = "Usuń",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    } else if (isFullyInstalled) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, VaultBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Zainstalowano",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextPrimary
                                )
                            }
                        }
                        Button(
                            onClick = onDelete,
                            enabled = actionsEnabled,
                            border = BorderStroke(1.dp, LossCoral.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent,
                                contentColor = LossCoral
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                            modifier = Modifier.height(42.dp)
                        ) {
                            Text(
                                text = "Usuń",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    } else if (isPartial) {
                        Button(
                            onClick = onDownload,
                            enabled = actionsEnabled,
                            border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent,
                                contentColor = CyanAccent
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        ) {
                            Text(
                                text = "Doinstaluj",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                        Button(
                            onClick = onDelete,
                            enabled = actionsEnabled,
                            border = BorderStroke(1.dp, LossCoral.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent,
                                contentColor = LossCoral
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                            modifier = Modifier.height(42.dp)
                        ) {
                            Text(
                                text = "Usuń",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    } else {
                        Button(
                            onClick = onDownload,
                            enabled = actionsEnabled,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black,
                                disabledContainerColor = Color.White,
                                disabledContentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                        ) {
                            Text(
                                text = "Pobierz",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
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

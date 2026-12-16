package com.carpio.radio.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SignalWifiOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.carpio.radio.data.Station
import com.carpio.radio.ui.Equalizer
import com.carpio.radio.ui.StationLogo
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FavoritesScreen(
    favorites: List<Station>,
    playingId: String?,
    isPlaying: Boolean,
    editMode: Boolean,
    onEditMode: (Boolean) -> Unit,
    onPlay: (Station) -> Unit,
    onRemove: (Station) -> Unit,
    onMove: (Int, Int) -> Unit,
    onExplore: () -> Unit,
    header: @Composable () -> Unit,
    contentPadding: PaddingValues,
) {
    val haptics = LocalHapticFeedback.current
    val gridState = rememberLazyGridState()
    val reorderState = rememberReorderableLazyGridState(gridState) { from, to ->
        // El índice 0 de la cuadrícula es la cabecera.
        onMove(from.index - 1, to.index - 1)
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(100.dp),
        state = gridState,
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = contentPadding.calculateTopPadding() + 4.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) { header() }
        if (favorites.isEmpty()) {
            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier.fillMaxWidth().padding(top = 64.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Aún no tienes favoritas", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Busca emisoras en Explorar y pulsa el corazón.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    FilledTonalButton(onClick = onExplore) { Text("Ir a Explorar") }
                }
            }
        }
        items(favorites, key = { it.id }) { station ->
            ReorderableItem(reorderState, key = station.id) { dragging ->
                val elevation by animateDpAsState(if (dragging) 12.dp else 0.dp, label = "elev")
                FavoriteTile(
                    station = station,
                    playing = station.id == playingId,
                    animate = isPlaying,
                    editMode = editMode,
                    onRemove = { onRemove(station) },
                    modifier = Modifier
                        .shadow(elevation, RoundedCornerShape(24.dp))
                        .longPressDraggableHandle(
                            onDragStarted = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onEditMode(true)
                            },
                        )
                        .combinedClickable(
                            onClick = { if (!editMode) onPlay(station) },
                        ),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteTile(
    station: Station,
    playing: Boolean,
    animate: Boolean,
    editMode: Boolean,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = scheme.surfaceContainerHigh,
                border = if (playing) BorderStroke(3.dp, scheme.primary) else null,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            ) {
                Box(Modifier.alpha(if (station.ok) 1f else 0.45f)) {
                    StationLogo(
                        station, size = 200.dp, shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            if (playing) {
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(8.dp)
                        .background(scheme.primary, CircleShape).padding(horizontal = 7.dp, vertical = 6.dp)
                ) { Equalizer(scheme.onPrimary, animate = animate) }
            }
            if (!station.ok) {
                Icon(
                    Icons.Rounded.SignalWifiOff, contentDescription = "Sin señal",
                    tint = scheme.error,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                        .background(scheme.surface, CircleShape).padding(4.dp).size(16.dp),
                )
            }
            if (editMode) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(4.dp).size(28.dp)
                        .background(scheme.errorContainer, CircleShape)
                        .border(2.dp, scheme.surface, CircleShape)
                        .combinedClickable(onClick = onRemove),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, "Quitar", tint = scheme.onErrorContainer, modifier = Modifier.size(16.dp))
                }
            }
        }
        Text(
            station.name,
            style = MaterialTheme.typography.labelLarge,
            color = if (playing) scheme.primary else Color.Unspecified,
            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp),
        )
    }
}

package com.carpio.radio.ui.screens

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SignalWifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.carpio.radio.data.Genre
import com.carpio.radio.data.Station
import com.carpio.radio.data.normalize
import com.carpio.radio.ui.Equalizer
import com.carpio.radio.ui.SectionTitle
import com.carpio.radio.ui.StationLogo

@Composable
fun ExploreScreen(
    catalog: List<Station>,
    zones: List<String>,
    recents: List<Station>,
    favoriteIds: Set<String>,
    loading: Boolean,
    error: String?,
    playingId: String?,
    onRetry: () -> Unit,
    onPlay: (Station) -> Unit,
    onToggleFavorite: (Station) -> Unit,
    contentPadding: PaddingValues,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var zone by rememberSaveable { mutableStateOf<String?>(null) }
    var genre by rememberSaveable { mutableStateOf<Genre?>(null) }
    var zoneMenu by remember { mutableStateOf(false) }

    val filtering = query.isNotBlank() || zone != null || genre != null
    // Nombres y etiquetas ya preparados: buscar no se atasca al escribir.
    val index = remember(catalog) {
        catalog.associate { it.id to (listOf(it.name) + it.tags).joinToString("|") { t -> normalize(t) } }
    }
    val results = remember(catalog, query, zone, genre) {
        val q = normalize(query)
        catalog.asSequence()
            .filter { zone == null || it.zone == zone }
            .filter { genre == null || genre!!.matches(it) }
            .filter { q.isEmpty() || index[it.id].orEmpty().contains(q) }
            .sortedWith(compareByDescending<Station> { it.ok }.thenByDescending { it.votes })
            .take(if (filtering) 400 else 100)
            .toList()
    }

    LazyColumn(
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + 88.dp,
        ),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Buscar") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Clear, "Borrar") }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        item(key = "filters") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 6.dp),
            ) {
                item {
                    Box {
                        FilterChip(
                            selected = zone != null,
                            onClick = { zoneMenu = true },
                            label = { Text(zone ?: "Zona") },
                            leadingIcon = { Icon(Icons.Rounded.Place, null, Modifier.size(FilterChipDefaults.IconSize)) },
                            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null) },
                        )
                        DropdownMenu(
                            expanded = zoneMenu, onDismissRequest = { zoneMenu = false },
                            modifier = Modifier.heightIn(max = 420.dp),
                        ) {
                            DropdownMenuItem(text = { Text("Toda España") }, onClick = { zone = null; zoneMenu = false })
                            HorizontalDivider()
                            zones.forEach { z ->
                                DropdownMenuItem(text = { Text(z) }, onClick = { zone = z; zoneMenu = false })
                            }
                        }
                    }
                }
                items(Genre.entries.toList()) { g ->
                    FilterChip(
                        selected = genre == g,
                        onClick = { genre = if (genre == g) null else g },
                        label = { Text(g.label) },
                    )
                }
            }
        }

        if (!filtering && recents.isNotEmpty()) {
            item(key = "recents-title") { SectionTitle("Recientes") }
            item(key = "recents") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(recents, key = { "r-" + it.id }) { st ->
                        Column(
                            Modifier.width(76.dp).clickable { onPlay(st) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            StationLogo(st, 72.dp)
                            Text(
                                st.name, style = MaterialTheme.typography.labelMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        when {
            catalog.isEmpty() && loading -> item(key = "loading") {
                Column(
                    Modifier.fillMaxWidth().padding(48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text("Descargando el catálogo de emisoras…")
                }
            }
            catalog.isEmpty() && error != null -> item(key = "error") {
                Column(
                    Modifier.fillMaxWidth().padding(48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(error)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onRetry) { Text("Reintentar") }
                }
            }
            else -> {
                item(key = "results-title") {
                    SectionTitle(if (filtering) "${results.size} emisoras" else "Más escuchadas")
                }
                if (filtering && results.isEmpty()) item(key = "none") {
                    Text(
                        "No hay emisoras con esos filtros.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
                items(results, key = { it.id }) { st ->
                    StationRow(
                        station = st,
                        favorite = st.id in favoriteIds,
                        playing = st.id == playingId,
                        onClick = { onPlay(st) },
                        onToggleFavorite = { onToggleFavorite(st) },
                    )
                }
            }
        }
    }
}

@Composable
fun StationRow(
    station: Station,
    favorite: Boolean,
    playing: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ListItem(
        modifier = Modifier.clickable(onClick = onClick).alpha(if (station.ok) 1f else 0.5f),
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        leadingContent = { StationLogo(station, 52.dp) },
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (playing) {
                    Equalizer(scheme.primary)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    station.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (playing) scheme.primary else scheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        },
        supportingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!station.ok) {
                    Icon(Icons.Rounded.SignalWifiOff, null, tint = scheme.error, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    if (!station.ok) "Sin señal en la última comprobación" else station.subtitle,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        },
        trailingContent = {
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (favorite) "Quitar de favoritas" else "Añadir a favoritas",
                    tint = if (favorite) scheme.primary else scheme.onSurfaceVariant,
                )
            }
        },
    )
}

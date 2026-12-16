package com.carpio.radio.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.carpio.radio.data.Repository
import com.carpio.radio.data.Song
import com.carpio.radio.ui.StationLogo
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Abre la búsqueda de la canción en Spotify o YouTube (la app si está instalada, si no la web). */
fun searchSong(context: Context, title: String, spotify: Boolean) {
    val q = Uri.encode(title.replace(" - ", " "))
    val url = if (spotify) "https://open.spotify.com/search/$q"
    else "https://www.youtube.com/results?search_query=$q"
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
    }
}

/** Botones «Spotify» y «YouTube» para buscar una canción. */
@Composable
fun SongSearchButtons(title: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AssistChip(
            onClick = { searchSong(context, title, spotify = true) },
            label = { Text("Spotify") },
            leadingIcon = { Icon(Icons.Rounded.Search, null, Modifier.size(AssistChipDefaults.IconSize)) },
        )
        AssistChip(
            onClick = { searchSong(context, title, spotify = false) },
            label = { Text("YouTube") },
            leadingIcon = { Icon(Icons.Rounded.Search, null, Modifier.size(AssistChipDefaults.IconSize)) },
        )
    }
}

private fun dayLabel(time: Long, now: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = time }
    val today = Calendar.getInstance().apply { timeInMillis = now }
    fun sameDay(a: Calendar, b: Calendar) =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    if (sameDay(c, today)) return "Hoy"
    today.add(Calendar.DAY_OF_YEAR, -1)
    if (sameDay(c, today)) return "Ayer"
    return SimpleDateFormat("EEEE d 'de' MMMM", Locale("es", "ES")).format(c.time)
        .replaceFirstChar { it.uppercase() }
}

@Composable
fun SongsScreen(
    songs: List<Song>,
    onRemove: (Song) -> Unit,
    contentPadding: PaddingValues,
    now: Long = System.currentTimeMillis(),
) {
    if (songs.isEmpty()) {
        Column(
            Modifier.fillMaxSize().padding(contentPadding).padding(40.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Rounded.MusicNote, null, Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(16.dp))
            Text("Aún no hay canciones", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                "Cuando una emisora diga qué canción está sonando, se guardará aquí para que puedas buscarla después.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    val hour = SimpleDateFormat("HH:mm", Locale("es", "ES"))
    val groups = songs.groupBy { dayLabel(it.time, now) }
    LazyColumn(
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 4.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
    ) {
        groups.forEach { (day, list) ->
            item(key = "day:$day") {
                Text(
                    day,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp),
                )
            }
            items(list, key = { "${it.time}:${it.stationId}" }) { song ->
                SongRow(song, hour.format(song.time), onRemove)
            }
        }
    }
}

@Composable
private fun SongRow(song: Song, time: String, onRemove: (Song) -> Unit) {
    val (artist, title) = song.parts ?: ("" to song.title)
    val station = Repository.find(song.stationId)
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (station != null) StationLogo(station, 44.dp)
        else Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(artist, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${song.stationName} · $time",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SongSearchButtons(song.title)
        }
        IconButton(onClick = { onRemove(song) }) {
            Icon(Icons.Rounded.Close, "Quitar", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

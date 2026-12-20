package com.carpio.radio.ui.screens

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Slider
import com.carpio.radio.playback.ShiftInfo
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Button
import com.carpio.radio.playback.formatLag
import com.carpio.radio.playback.TimeShift
import com.carpio.radio.playback.Lag
import com.carpio.radio.data.splitSong

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import com.carpio.radio.ui.rememberLogoColors
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.carpio.radio.ui.CastButton
import com.carpio.radio.ui.Equalizer
import com.carpio.radio.ui.PlayerUi
import com.carpio.radio.ui.StationLogo
import kotlinx.coroutines.delay

@Composable
fun MiniPlayer(
    ui: PlayerUi,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    shift: ShiftInfo? = null,
    onGoLive: () -> Unit = {},
) {
    val st = ui.station ?: return
    val scheme = MaterialTheme.colorScheme
    val logo = rememberLogoColors(st.favicon)
    val container by animateColorAsState(logo?.accent ?: scheme.secondaryContainer, label = "mini")
    val onContainer = logo?.onAccent ?: scheme.onSecondaryContainer
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = container,
        tonalElevation = 2.dp,
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clickable(onClick = onOpen),
    ) {
        Column {
            Row(
                Modifier.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StationLogo(st, 48.dp, RoundedCornerShape(14.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        st.name, style = MaterialTheme.typography.titleMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = onContainer,
                    )
                    Text(
                        // El retraso va en su propia fila (abajo); aquí la canción o «En pausa».
                        (if (rememberLag().first.pausedSince != null) "En pausa" else null)
                            ?: ui.nowPlaying ?: if (ui.isBuffering) "Conectando…" else "En directo",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = onContainer.copy(alpha = 0.8f),
                    )
                }
                if (ui.isPlaying) Equalizer(onContainer, Modifier.padding(end = 8.dp))
                FilledIconButton(
                    onClick = onToggle, modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (logo != null) onContainer else scheme.primary,
                        contentColor = if (logo != null) container else scheme.onPrimary,
                    ),
                ) {
                    Icon(if (ui.isPlaying || ui.isBuffering) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Reproducir o pausar")
                }
            }
            // Fila extra cuando no se va en directo: cuánto se va por detrás y botón para volver.
            val behind = shift?.behindMs ?: rememberLag().second
            if (behind >= 2_000) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.History, null, Modifier.size(18.dp), tint = onContainer)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${formatLag(behind)} por detrás del directo",
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                        color = onContainer, modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(
                        onClick = onGoLive,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(36.dp),
                    ) {
                        Text("Ir al directo")
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Rounded.SkipNext, null, Modifier.size(18.dp))
                    }
                }
            }
            if (ui.isBuffering) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PlayerSheet(
    ui: PlayerUi,
    isFavorite: Boolean,
    castDevice: String?,
    sleepEndAt: Long?,
    onDismiss: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSleep: (Int?) -> Unit,
    onGoLive: () -> Unit = {},
    shift: ShiftInfo? = null,
    onSeekBehind: (Long) -> Unit = {},
) {
    val st = ui.station ?: return
    val scheme = MaterialTheme.colorScheme
    var sleepDialog by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = scheme.surface,
    ) {
        PlayerContent(
            ui, isFavorite, castDevice, sleepEndAt, onToggle, onNext, onPrevious, onToggleFavorite,
            onSleepClick = { sleepDialog = true }, onGoLive = onGoLive,
            shift = shift, onSeekBehind = onSeekBehind,
        )
    }
    if (sleepDialog) SleepDialog(
        active = sleepEndAt != null,
        onDismiss = { sleepDialog = false },
        onPick = { onSleep(it); sleepDialog = false },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerContent(
    ui: PlayerUi,
    isFavorite: Boolean,
    castDevice: String?,
    sleepEndAt: Long?,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSleepClick: () -> Unit,
    onGoLive: () -> Unit = {},
    shift: ShiftInfo? = null,
    onSeekBehind: (Long) -> Unit = {},
) {
    val st = ui.station ?: return
    val scheme = MaterialTheme.colorScheme
    val logo = rememberLogoColors(st.favicon)
    val tint by animateColorAsState(logo?.accent ?: scheme.primaryContainer, label = "tint")
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.55f), scheme.surface)))
            .navigationBarsPadding()
            .padding(horizontal = 28.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedContent(targetState = st, label = "art") { s ->
            StationLogo(
                s, 264.dp, RoundedCornerShape(36.dp),
                modifier = Modifier.shadow(24.dp, RoundedCornerShape(36.dp)),
            )
        }
        Spacer(Modifier.height(28.dp))
        Text(
            st.name, style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center, maxLines = 2,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            ui.nowPlaying ?: if (ui.isBuffering) "Conectando…" else "En directo",
            style = MaterialTheme.typography.bodyLarge,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.widthIn(max = 320.dp).basicMarquee(),
        )
        if (splitSong(ui.nowPlaying) != null) {
            Spacer(Modifier.height(8.dp))
            SongSearchButtons(ui.nowPlaying!!)
        }
        if (shift != null) TimeShiftBar(shift, onSeekBehind, onGoLive) else LiveChip(rememberLag(), onGoLive)
        if (castDevice != null) {
            Spacer(Modifier.height(12.dp))
            AssistChip(
                onClick = {},
                label = { Text("Sonando en $castDevice") },
                leadingIcon = { Icon(Icons.Rounded.Cast, null, Modifier.size(AssistChipDefaults.IconSize)) },
            )
        }
        Spacer(Modifier.height(28.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            IconButton(onClick = onPrevious, enabled = ui.hasPrevious, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Rounded.SkipPrevious, "Emisora anterior", Modifier.size(36.dp))
            }
            Box(contentAlignment = Alignment.Center) {
                FilledIconButton(
                    onClick = onToggle, modifier = Modifier.size(88.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = logo?.accent ?: scheme.primary,
                    contentColor = logo?.onAccent ?: scheme.onPrimary,
                ),
                ) {
                    Icon(
                        if (ui.isPlaying || ui.isBuffering) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        "Reproducir o pausar", Modifier.size(44.dp),
                    )
                }
                if (ui.isBuffering) CircularProgressIndicator(Modifier.size(96.dp), strokeWidth = 3.dp)
            }
            IconButton(onClick = onNext, enabled = ui.hasNext, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Rounded.SkipNext, "Emisora siguiente", Modifier.size(36.dp))
            }
        }
        Spacer(Modifier.height(28.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    "Favorita", tint = if (isFavorite) scheme.primary else scheme.onSurfaceVariant,
                )
            }
            SleepButton(sleepEndAt, onSleepClick)
            CastButton()
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** Diferido actual; se refresca cada segundo mientras está en pausa (el retraso crece). */
@Composable
fun rememberLag(): Pair<Lag, Long> {
    val lag by TimeShift.lag.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lag) {
        now = System.currentTimeMillis()
        while (lag.pausedSince != null) { delay(1000); now = System.currentTimeMillis() }
    }
    return lag to lag.ms(now)
}

/**
 * Barra del diferido, como la de un podcast: de lo más antiguo guardado (izquierda) al
 * directo (derecha). Deslizándola se salta, por ejemplo, la publicidad al volver de una llamada.
 */
@Composable
private fun TimeShiftBar(info: ShiftInfo, onSeekBehind: (Long) -> Unit, onGoLive: () -> Unit) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val maxBehind = maxOf(info.maxBehindMs, info.behindMs).toFloat()
    val shown = dragging?.let { -it.toLong() } ?: info.behindMs
    val behind = shown >= 2_000
    if (!info.seekable && !behind) return
    val scheme = MaterialTheme.colorScheme
    Spacer(Modifier.height(12.dp))
    Column(Modifier.fillMaxWidth()) {
        if (info.seekable && maxBehind >= 5_000) {
            Slider(
                value = (dragging ?: -info.behindMs.toFloat()).coerceIn(-maxBehind, 0f),
                onValueChange = { dragging = it },
                onValueChangeFinished = {
                    dragging?.let { onSeekBehind(-it.toLong()) }
                    dragging = null
                },
                valueRange = -maxBehind..0f,
            )
            Row(Modifier.fillMaxWidth()) {
                Text("hace ${formatLag(maxBehind.toLong())}", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(
                    if (behind) "AHORA" else "● EN DIRECTO",
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                    color = scheme.primary,
                )
            }
        }
        if (behind) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${formatLag(shown)} por detrás del directo",
                    style = MaterialTheme.typography.bodyMedium, color = scheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = onGoLive, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                    Text("Ir al directo")
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.SkipNext, null, Modifier.size(18.dp))
                }
            }
        }
    }
}

/** «2:48 por detrás del directo · Ir al directo». Solo aparece si va con retraso. */
@Composable
private fun LiveChip(state: Pair<Lag, Long>, onGoLive: () -> Unit) {
    val (lag, ms) = state
    if (!lag.isBehind) return
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "${formatLag(ms)} por detrás del directo" + if (ms > TimeShift.MAX_MS) " (se guardan 10 min)" else "",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Button(onClick = onGoLive, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
            Text("Ir al directo")
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.SkipNext, null, Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SleepButton(endAt: Long?, onClick: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(endAt) {
        while (endAt != null) { now = System.currentTimeMillis(); delay(1000) }
    }
    val scheme = MaterialTheme.colorScheme
    if (endAt == null) {
        IconButton(onClick = onClick) { Icon(Icons.Rounded.Bedtime, "Temporizador", tint = scheme.onSurfaceVariant) }
    } else {
        val left = ((endAt - now) / 1000).coerceAtLeast(0)
        TextButton(onClick = onClick) {
            Icon(Icons.Rounded.Bedtime, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("%d:%02d".format(left / 60, left % 60))
        }
    }
}

@Composable
private fun SleepDialog(active: Boolean, onDismiss: () -> Unit, onPick: (Int?) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Bedtime, null) },
        title = { Text("Apagar la radio en…") },
        text = {
            Column {
                listOf(15, 30, 45, 60, 90, 120).forEach { m ->
                    Text(
                        if (m < 60) "$m minutos" else if (m == 60) "1 hora" else "${m / 60} h ${if (m % 60 > 0) "${m % 60} min" else ""}".trim(),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(m) }.padding(vertical = 12.dp),
                    )
                }
                Text(
                    "El volumen baja poco a poco en los últimos 30 segundos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            if (active) TextButton(onClick = { onPick(null) }) { Text("Desactivar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
    )
}

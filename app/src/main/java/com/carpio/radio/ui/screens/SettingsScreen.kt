package com.carpio.radio.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import com.carpio.radio.data.Repository
import com.carpio.radio.playback.BluetoothReceiver
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carpio.radio.alarm.AlarmScheduler
import com.carpio.radio.data.AlarmConfig
import com.carpio.radio.data.Station
import com.carpio.radio.ui.BrandMark
import com.carpio.radio.ui.StationLogo
import com.carpio.radio.update.Updater
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    alarm: AlarmConfig,
    favorites: List<Station>,
    catalogSize: Int,
    catalogLoading: Boolean,
    onAlarmChange: (AlarmConfig) -> Unit,
    onCheckUpdates: () -> Unit,
    onShowChangelog: () -> Unit,
    onRestorePresets: () -> Unit,
    onRefreshCatalog: () -> Unit,
    contentPadding: PaddingValues,
) {
    var timeDialog by remember { mutableStateOf(false) }
    var stationMenu by remember { mutableStateOf(false) }
    var restoreDone by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(contentPadding).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // ---- Versión y actualizaciones ----
        SettingsCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandMark(56.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("CarpioFM", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Versión ${Updater.currentVersion}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onCheckUpdates) {
                    Icon(Icons.Rounded.SystemUpdate, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Buscar actualizaciones")
                }
                TextButton(onClick = onShowChangelog) { Text("Novedades") }
            }
        }

        SoundCard()

        // ---- Despertador ----
        SettingsCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Alarm, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text("Despertador", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Switch(checked = alarm.enabled, onCheckedChange = { onAlarmChange(alarm.copy(enabled = it)) })
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { timeDialog = true }, contentPadding = PaddingValues(0.dp)) {
                Text(
                    "%02d:%02d".format(alarm.hour, alarm.minute),
                    fontSize = 48.sp, fontWeight = FontWeight.Light,
                    color = if (alarm.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val days = listOf(
                Calendar.MONDAY to "L", Calendar.TUESDAY to "M", Calendar.WEDNESDAY to "X",
                Calendar.THURSDAY to "J", Calendar.FRIDAY to "V", Calendar.SATURDAY to "S", Calendar.SUNDAY to "D",
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                days.forEach { (d, label) ->
                    val on = d in alarm.days
                    Surface(
                        onClick = {
                            onAlarmChange(alarm.copy(days = if (on) alarm.days - d else alarm.days + d))
                        },
                        shape = CircleShape,
                        color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                if (alarm.days.isEmpty()) "Sin días marcados: sonará solo una vez." else "Se repite los días marcados.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            val selected = favorites.firstOrNull { it.id == alarm.stationId } ?: favorites.firstOrNull()
            Box {
                OutlinedButton(onClick = { stationMenu = true }, shape = RoundedCornerShape(16.dp)) {
                    selected?.let { StationLogo(it, 24.dp); Spacer(Modifier.width(8.dp)) }
                    Text(selected?.name ?: "Elige una favorita")
                    Icon(Icons.Rounded.ArrowDropDown, null)
                }
                DropdownMenu(expanded = stationMenu, onDismissRequest = { stationMenu = false }) {
                    favorites.forEach { st ->
                        DropdownMenuItem(
                            leadingIcon = { StationLogo(st, 28.dp) },
                            text = { Text(st.name) },
                            onClick = { onAlarmChange(alarm.copy(stationId = st.id)); stationMenu = false },
                        )
                    }
                }
            }
            AlarmScheduler.nextTrigger(alarm)?.let { at ->
                Spacer(Modifier.height(8.dp))
                Text(
                    "Próxima: " + SimpleDateFormat("EEEE d 'a las' HH:mm", Locale("es", "ES")).format(Date(at)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                "Si no hay conexión, suena el tono de alarma del móvil.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // ---- Emisoras ----
        SettingsCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Radio, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text("Emisoras", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                if (catalogSize > 0) "$catalogSize emisoras en el catálogo (Radio-Browser). Se actualiza solo cada 3 días."
                else "Catálogo sin descargar.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRefreshCatalog, enabled = !catalogLoading) {
                    Icon(Icons.Rounded.Refresh, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (catalogLoading) "Actualizando…" else "Actualizar catálogo")
                }
                OutlinedButton(onClick = { onRestorePresets(); restoreDone = true }) {
                    Icon(Icons.Rounded.Restore, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (restoreDone) "Restauradas" else "Restaurar emisoras de serie")
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (timeDialog) TimeDialog(alarm.hour, alarm.minute, onDismiss = { timeDialog = false }) { h, m ->
        onAlarmChange(alarm.copy(hour = h, minute = m, enabled = true))
        timeDialog = false
    }
}

/** Volumen igualado y arranque con Bluetooth. */
@Composable
private fun SoundCard() {
    val context = LocalContext.current
    val sound by Repository.sound.collectAsState()
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) Repository.setSound(Repository.sound.value.copy(bluetoothAutoPlay = true))
    }
    SettingsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.GraphicEq, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Text("Sonido", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(8.dp))
        SwitchRow(
            title = "Volumen igualado",
            text = "Todas las emisoras suenan parecido de alto, sin tener que tocar el volumen al cambiar.",
            checked = sound.leveler,
        ) { Repository.setSound(sound.copy(leveler = it)) }
        SwitchRow(
            title = "Empezar a sonar con Bluetooth",
            text = "Al conectar los auriculares o el coche, suena la última emisora.",
            checked = sound.bluetoothAutoPlay && BluetoothReceiver.hasPermission(context),
        ) { on ->
            if (on && !BluetoothReceiver.hasPermission(context) && Build.VERSION.SDK_INT >= 31) {
                askPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                Repository.setSound(sound.copy(bluetoothAutoPlay = on))
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) { content() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(hour: Int, minute: Int, onDismiss: () -> Unit, onPick: (Int, Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onPick(state.hour, state.minute) }) { Text("Aceptar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

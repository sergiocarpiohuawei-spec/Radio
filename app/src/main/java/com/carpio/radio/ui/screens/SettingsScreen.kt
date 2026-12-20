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
    catalogSize: Int,
    catalogLoading: Boolean,
    onCheckUpdates: () -> Unit,
    onShowChangelog: () -> Unit,
    onRestorePresets: () -> Unit,
    onRefreshCatalog: () -> Unit,
    contentPadding: PaddingValues,
) {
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
            FilledTonalButton(onClick = onCheckUpdates, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.SystemUpdate, null)
                Spacer(Modifier.width(8.dp))
                Text("Buscar actualizaciones")
            }
            TextButton(onClick = onShowChangelog, modifier = Modifier.fillMaxWidth()) { Text("Ver novedades") }
        }

        SoundCard()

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

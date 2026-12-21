package com.carpio.radio.ui

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.carpio.radio.playback.AudioOutput
import com.carpio.radio.playback.PlaybackEvents
import com.carpio.radio.widget.NowPlaying
import com.google.android.gms.cast.framework.CastContext

/** Un sitio donde puede sonar la radio. */
data class OutputOption(
    val name: String,
    val detail: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onSelect: () -> Unit,
)

/** Auriculares o altavoz conectados al móvil (Bluetooth, cable o USB), si los hay. */
fun headphonesName(context: Context): String? {
    val am = context.getSystemService(AudioManager::class.java) ?: return null
    val devices: Array<AudioDeviceInfo>? = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull()
    return devices?.firstOrNull { AudioOutput.isHeadphones(it) }
        ?.let { it.productName?.toString()?.takeIf(String::isNotBlank) ?: "Auriculares" }
}

/** Botón «Dónde escuchar»: el icono indica dónde suena ahora y abre la lista para elegir. */
@Composable
fun OutputButton(modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val castDevice by PlaybackEvents.castDevice.collectAsState()
    val preferSpeaker by AudioOutput.preferSpeaker.collectAsState()
    val headphones = rememberHeadphones()
    var open by remember { mutableStateOf(false) }
    val icon = when {
        castDevice != null -> Icons.Rounded.CastConnected
        headphones != null && !preferSpeaker -> Icons.Rounded.Headphones
        else -> Icons.Rounded.PhoneAndroid
    }
    IconButton(onClick = { open = true }, modifier = modifier) {
        Icon(icon, "Dónde escuchar", tint = if (castDevice != null) MaterialTheme.colorScheme.primary else tint)
    }
    if (open) OutputSheet(onDismiss = { open = false })
}

/** Nombre de los auriculares conectados; se actualiza al conectarlos o quitarlos. */
@Composable
private fun rememberHeadphones(): String? {
    val context = LocalContext.current
    val preview = LocalInspectionMode.current
    var name by remember { mutableStateOf(if (preview) null else headphonesName(context)) }
    if (preview) return name
    DisposableEffect(Unit) {
        val am = context.getSystemService(AudioManager::class.java)
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) { name = headphonesName(context) }
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) { name = headphonesName(context) }
        }
        am?.registerAudioDeviceCallback(cb, null)
        onDispose { am?.unregisterAudioDeviceCallback(cb) }
    }
    return name
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OutputSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val castDevice by PlaybackEvents.castDevice.collectAsState()
    val preferSpeaker by AudioOutput.preferSpeaker.collectAsState()
    val headphones = rememberHeadphones()
    val cast = remember { runCatching { CastContext.getSharedInstance(context) }.getOrNull() }
    val router = remember { runCatching { MediaRouter.getInstance(context) }.getOrNull() }
    val selector: MediaRouteSelector? = remember { cast?.mergedSelector }
    var routes by remember { mutableStateOf<List<MediaRouter.RouteInfo>>(emptyList()) }

    // Mientras está abierta, busca Chromecast cercanos.
    DisposableEffect(router, selector) {
        if (router == null || selector == null) return@DisposableEffect onDispose { }
        fun update() {
            routes = router.routes.filter {
                !it.isDefault && !it.isBluetooth && it.isEnabled && it.matchesSelector(selector)
            }
        }
        val cb = object : MediaRouter.Callback() {
            override fun onRouteAdded(r: MediaRouter, route: MediaRouter.RouteInfo) = update()
            override fun onRouteRemoved(r: MediaRouter, route: MediaRouter.RouteInfo) = update()
            override fun onRouteChanged(r: MediaRouter, route: MediaRouter.RouteInfo) = update()
        }
        router.addCallback(selector, cb, MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN)
        update()
        onDispose { router.removeCallback(cb) }
    }

    fun toPhone(speaker: Boolean) {
        if (castDevice != null) {
            AudioOutput.continueOnPhone = NowPlaying.playing
            runCatching { cast?.sessionManager?.endCurrentSession(true) }
        }
        AudioOutput.preferSpeaker.value = speaker
        onDismiss()
    }

    val options = buildList {
        add(OutputOption(
            "Este teléfono", "Altavoz del móvil", Icons.Rounded.PhoneAndroid,
            selected = castDevice == null && (headphones == null || preferSpeaker),
        ) { toPhone(speaker = headphones != null) })
        if (headphones != null) add(OutputOption(
            headphones, "Auriculares conectados", Icons.Rounded.Headphones,
            selected = castDevice == null && !preferSpeaker,
        ) { toPhone(speaker = false) })
        routes.forEach { route ->
            val connected = route.isSelected || route.name == castDevice
            add(OutputOption(
                route.name, if (connected) "Conectado" else route.description ?: "Chromecast",
                if (connected) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                selected = connected,
            ) {
                if (!connected) router?.selectRoute(route)
                onDismiss()
            })
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        OutputList(options, searching = cast != null && routes.isEmpty())
    }
}

@Composable
fun OutputList(options: List<OutputOption>, searching: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
        Text(
            "Escuchar en", style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
        )
        options.forEach { o ->
            Row(
                Modifier.fillMaxWidth().clickable(onClick = o.onSelect).padding(horizontal = 24.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(o.icon, null, tint = if (o.selected) scheme.primary else scheme.onSurface, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        o.name, style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (o.selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (o.selected) scheme.primary else scheme.onSurface,
                    )
                    Text(o.detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                if (o.selected) Icon(Icons.Rounded.Check, "Elegido", tint = scheme.primary)
            }
        }
        if (searching) Row(
            Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(18.dp))
            Text("Buscando Chromecast cercanos…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
    }
}

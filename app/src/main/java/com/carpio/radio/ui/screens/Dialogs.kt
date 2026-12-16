package com.carpio.radio.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.carpio.radio.data.RadioBrowser
import com.carpio.radio.update.Changelog
import com.carpio.radio.update.UpdateInfo
import com.carpio.radio.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File

/** Lista de novedades con viñetas. */
@Composable
fun ChangeList(items: List<String>) {
    Column {
        items.forEach { line ->
            Text("•  $line", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp))
        }
    }
}

/** Se muestra al abrir la app tras instalar o actualizar: novedades de la versión actual. */
@Composable
fun WhatsNewDialog(entries: List<Changelog.Entry>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.NewReleases, null) },
        title = { Text(if (entries.size == 1) "Novedades de la ${entries[0].version}" else "Novedades") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                entries.forEachIndexed { i, e ->
                    if (entries.size > 1) {
                        if (i > 0) Spacer(Modifier.height(14.dp))
                        Text(
                            "Versión ${e.version}" + (e.date?.let { " · $it" } ?: ""),
                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    ChangeList(e.items)
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("¡Vamos!") } },
    )
}

private sealed interface UpdateStep {
    data object Checking : UpdateStep
    data object UpToDate : UpdateStep
    data class Available(val info: UpdateInfo) : UpdateStep
    data class Downloading(val info: UpdateInfo) : UpdateStep
    data class Ready(val info: UpdateInfo, val file: File) : UpdateStep
    data class Failed(val message: String) : UpdateStep
}

/** Buscar, descargar e instalar la última versión publicada en GitHub. */
@Composable
fun UpdateDialog(initial: UpdateInfo?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf<UpdateStep>(initial?.let { UpdateStep.Available(it) } ?: UpdateStep.Checking) }
    var progress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        if (initial == null) {
            step = try {
                Updater.check()?.let { UpdateStep.Available(it) } ?: UpdateStep.UpToDate
            } catch (e: Exception) {
                UpdateStep.Failed("No se pudo comprobar. Revisa la conexión.")
            }
        }
    }

    fun install(file: File) {
        if (Updater.canInstall(context)) Updater.install(context, file)
        else Updater.openInstallPermission(context)
    }

    AlertDialog(
        onDismissRequest = { if (step !is UpdateStep.Downloading) onDismiss() },
        icon = { Icon(Icons.Rounded.SystemUpdate, null) },
        title = {
            Text(
                when (val s = step) {
                    is UpdateStep.Available -> "Nueva versión ${s.info.version}"
                    is UpdateStep.Downloading -> "Descargando ${s.info.version}…"
                    is UpdateStep.Ready -> "Lista para instalar"
                    UpdateStep.UpToDate -> "Estás al día"
                    else -> "Actualizaciones"
                }
            )
        },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                when (val s = step) {
                    UpdateStep.Checking -> CircularProgressIndicator()
                    UpdateStep.UpToDate -> Text("Tienes la última versión (${Updater.currentVersion}).")
                    is UpdateStep.Failed -> Text(s.message)
                    is UpdateStep.Available -> {
                        Text("Tienes la ${Updater.currentVersion}. Novedades:", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(8.dp))
                        NotesText(s.info.notes)
                    }
                    is UpdateStep.Downloading -> {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Text("${(progress * 100).toInt()} %")
                    }
                    is UpdateStep.Ready -> {
                        Text("Pulsa Instalar y confirma en la pantalla de Android.")
                        if (!Updater.canInstall(context)) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "La primera vez Android te pedirá permitir instalar apps desde Radio Carpio. " +
                                    "Actívalo, vuelve atrás y pulsa Instalar otra vez.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (val s = step) {
                is UpdateStep.Available -> Button(onClick = {
                    step = UpdateStep.Downloading(s.info)
                    scope.launch {
                        step = try {
                            UpdateStep.Ready(s.info, Updater.download(context, s.info) { progress = it })
                        } catch (e: Exception) {
                            UpdateStep.Failed("La descarga ha fallado. Inténtalo de nuevo.")
                        }
                        (step as? UpdateStep.Ready)?.let { install(it.file) }
                    }
                }) { Text("Descargar e instalar") }
                is UpdateStep.Ready -> Button(onClick = { install(s.file) }) { Text("Instalar") }
                else -> {}
            }
        },
        dismissButton = {
            if (step !is UpdateStep.Downloading) TextButton(onClick = onDismiss) {
                Text(if (step is UpdateStep.Available) "Más tarde" else "Cerrar")
            }
        },
    )
}

/** Notas de la release de GitHub (markdown sencillo: viñetas y títulos). */
@Composable
private fun NotesText(notes: String) {
    val lines = notes.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) {
        Text("Mejoras y correcciones.")
        return
    }
    Column {
        lines.forEach { l ->
            when {
                l.startsWith("#") -> Text(
                    l.trimStart('#').trim(), style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 6.dp),
                )
                l.startsWith("- ") || l.startsWith("* ") ->
                    Text("•  " + l.drop(2), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp))
                else -> Text(l, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Añadir una emisora pegando su enlace. Comprueba que responde antes de guardarla. */
@Composable
fun AddStationDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var failedOnce by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.AddLink, null) },
        title = { Text("Añadir emisora") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    url, { url = it; failedOnce = false; error = null },
                    label = { Text("Enlace del stream") },
                    placeholder = { Text("https://…/stream.mp3") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Vale .mp3, .aac, .m3u8, .m3u o .pls.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (checking) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && url.startsWith("http") && !checking,
                onClick = {
                    if (failedOnce) { onSave(name, url); return@Button }
                    checking = true
                    scope.launch {
                        val resolved = StreamCheck.resolve(url.trim())
                        checking = false
                        if (resolved != null) onSave(name, resolved)
                        else {
                            failedOnce = true
                            error = "No consigo que suene ese enlace. Puedes guardarlo igualmente."
                        }
                    }
                },
            ) { Text(if (failedOnce) "Guardar igualmente" else "Probar y guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

object StreamCheck {
    /** Devuelve el enlace de audio final (resolviendo .pls/.m3u) si responde como audio, o null. */
    suspend fun resolve(url: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            var target = url
            val lower = url.lowercase()
            if (lower.endsWith(".pls") || lower.endsWith(".m3u") || lower.contains(".pls?") || lower.contains(".m3u?")) {
                val text = fetchText(url) ?: return@runCatching null
                target = text.lines().map { it.trim().substringAfter('=', it.trim()) }
                    .firstOrNull { it.startsWith("http") } ?: return@runCatching null
            }
            val req = Request.Builder().url(target).header("Icy-MetaData", "1").build()
            RadioBrowser.http.newCall(req).execute().use { resp ->
                val type = resp.header("Content-Type").orEmpty().lowercase()
                val ok = resp.isSuccessful && (
                    type.startsWith("audio/") || "mpegurl" in type || "ogg" in type ||
                        "octet-stream" in type || resp.header("icy-name") != null || resp.header("icy-br") != null
                    )
                if (ok) target else null
            }
        }.getOrNull()
    }

    private fun fetchText(url: String): String? =
        RadioBrowser.http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (r.isSuccessful) r.body?.string() else null
        }
}

/** Aviso cuando una emisora no se puede conectar tras probar todos sus enlaces. */
@Composable
fun RadioNotFoundDialog(
    station: com.carpio.radio.data.Station,
    onRetry: () -> Unit,
    onSearchOther: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { com.carpio.radio.ui.StationLogo(station, 56.dp) },
        title = { Text("Radio no encontrada") },
        text = {
            Text(
                "No consigo conectar con ${station.name}. He probado todos sus enlaces y buscado uno nuevo, " +
                    "pero ahora mismo no responde. Puede que no esté emitiendo o que haya cambiado de dirección."
            )
        },
        confirmButton = { Button(onClick = onRetry) { Text("Reintentar") } },
        dismissButton = {
            Row {
                TextButton(onClick = onSearchOther) { Text("Buscar otra") }
                TextButton(onClick = onDismiss) { Text("Cerrar") }
            }
        },
    )
}

fun Context.versionLabel(): String = "Versión ${Updater.currentVersion}"

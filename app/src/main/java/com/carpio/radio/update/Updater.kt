package com.carpio.radio.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.carpio.radio.BuildConfig
import com.carpio.radio.data.RadioBrowser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File

@Serializable
private data class GhAsset(
    val name: String,
    @SerialName("browser_download_url") val url: String,
    val size: Long = 0,
)

@Serializable
private data class GhRelease(
    @SerialName("tag_name") val tag: String,
    val body: String? = null,
    val assets: List<GhAsset> = emptyList(),
)

data class UpdateInfo(val version: String, val notes: String, val apkUrl: String, val size: Long)

/** Busca versiones nuevas en las Releases del repositorio de GitHub y las instala. */
object Updater {
    private val json = Json { ignoreUnknownKeys = true }
    val currentVersion: String get() = BuildConfig.VERSION_NAME

    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .build()
        val release = RadioBrowser.http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw RuntimeException("GitHub respondió ${resp.code}")
            json.decodeFromString<GhRelease>(resp.body!!.string())
        }
        val version = release.tag.removePrefix("v").removePrefix("V")
        val apk = release.assets.firstOrNull { it.name.endsWith(".apk") } ?: return@withContext null
        if (!isNewer(version, currentVersion)) return@withContext null
        UpdateInfo(version, release.body?.trim().orEmpty(), apk.url, apk.size)
    }

    /** "0.10" > "0.9", "1.0.1" > "1.0". */
    fun isNewer(candidate: String, current: String): Boolean {
        val a = candidate.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val b = current.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    suspend fun download(context: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val file = File(dir, "RadioCarpio-${info.version}.apk")
            val req = Request.Builder().url(info.apkUrl).build()
            RadioBrowser.http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw RuntimeException("Descarga fallida (${resp.code})")
                val body = resp.body!!
                val total = body.contentLength().takeIf { it > 0 } ?: info.size
                body.byteStream().use { input ->
                    file.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var read = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            read += n
                            if (total > 0) onProgress(read / total.toFloat())
                        }
                    }
                }
            }
            file
        }

    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun install(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/** Novedades de cada versión, leídas del CHANGELOG.md incluido en la app. */
object Changelog {
    data class Entry(val version: String, val date: String?, val items: List<String>)

    fun load(context: Context): List<Entry> = runCatching {
        context.assets.open("CHANGELOG.md").bufferedReader().use { parse(it.readText()) }
    }.getOrDefault(emptyList())

    fun parse(text: String): List<Entry> {
        val entries = mutableListOf<Entry>()
        var version: String? = null
        var date: String? = null
        val items = mutableListOf<String>()
        fun flush() {
            version?.let { entries += Entry(it, date, items.toList()) }
            items.clear()
        }
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.startsWith("## ")) {
                flush()
                val head = line.removePrefix("## ").trim()
                version = head.substringBefore(' ').removePrefix("v")
                date = head.substringAfter(" — ", "").ifBlank { null }
            } else if (version != null && (line.startsWith("- ") || line.startsWith("* "))) {
                items += line.drop(2).trim()
            }
        }
        flush()
        return entries
    }
}

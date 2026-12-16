package com.carpio.radio.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

@Serializable
data class RbStation(
    val stationuuid: String,
    val name: String,
    val url: String = "",
    @SerialName("url_resolved") val urlResolved: String = "",
    val favicon: String? = null,
    val tags: String = "",
    val state: String? = null,
    val codec: String? = null,
    val bitrate: Int = 0,
    val votes: Int = 0,
    val lastcheckok: Int = 1,
)

/** Cliente de la API pública de Radio-Browser (https://www.radio-browser.info). */
object RadioBrowser {
    private val servers = listOf(
        "https://de1.api.radio-browser.info",
        "https://de2.api.radio-browser.info",
        "https://fi1.api.radio-browser.info",
        "https://nl1.api.radio-browser.info",
    )
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private fun get(path: String): String {
        var last: Exception? = null
        for (server in servers.shuffled()) {
            try {
                val req = Request.Builder().url(server + path)
                    .header("User-Agent", "RadioCarpio/1.0")
                    .build()
                http.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) return resp.body!!.string()
                    last = RuntimeException("HTTP ${resp.code}")
                }
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: RuntimeException("Sin servidores")
    }

    /** Todas las emisoras de España, ordenadas por votos. */
    fun spain(): List<Station> =
        json.decodeFromString<List<RbStation>>(
            get("/json/stations/search?countrycode=ES&hidebroken=false&limit=100000&order=votes&reverse=true")
        ).mapNotNull { it.toStation() }

    fun byUuid(uuid: String): Station? =
        json.decodeFromString<List<RbStation>>(get("/json/stations/byuuid/$uuid"))
            .firstOrNull()?.toStation()

    fun byName(name: String): List<Station> =
        json.decodeFromString<List<RbStation>>(
            get("/json/stations/search?countrycode=ES&name=" +
                java.net.URLEncoder.encode(name, "UTF-8") + "&order=votes&reverse=true&limit=10&hidebroken=true")
        ).mapNotNull { it.toStation() }

    private fun RbStation.toStation(): Station? {
        val urls = listOf(urlResolved, url).filter { it.startsWith("http") }.distinct()
        if (urls.isEmpty()) return null
        return Station(
            id = "rb:$stationuuid",
            name = name.trim(),
            urls = urls,
            favicon = favicon?.takeIf { it.startsWith("http") },
            tags = tags.split(',').map { it.trim() }.filter { it.isNotEmpty() && it != "spain" && it != "españa" },
            zone = state?.let { cleanZone(it) },
            codec = codec,
            bitrate = bitrate,
            votes = votes,
            rbUuid = stationuuid,
            ok = lastcheckok == 1,
        )
    }

    /** "Galicia [Galicia]" -> "Galicia"; "Madrid, Comunidad de" -> "Madrid"; "Alacant*" -> "Alacant". */
    fun cleanZone(raw: String): String? {
        var z = raw.substringBefore('[').replace("*", "").trim()
        if (z.contains(",")) z = z.substringBefore(',').trim()
        return z.ifBlank { null }
    }
}

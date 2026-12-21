package com.carpio.radio.data

import kotlinx.serialization.Serializable

@Serializable
data class Station(
    /** Identificador estable: "rb:<uuid>", "preset:<clave>" o "manual:<n>". */
    val id: String,
    val name: String,
    /** Enlaces de emisión, el preferido primero. */
    val urls: List<String>,
    val favicon: String? = null,
    val tags: List<String> = emptyList(),
    val zone: String? = null,
    val codec: String? = null,
    val bitrate: Int = 0,
    val votes: Int = 0,
    /** Identificador de Radio-Browser para refrescar enlaces caídos. */
    val rbUuid: String? = null,
    /** Última comprobación correcta (Radio-Browser o reproducción local). */
    val ok: Boolean = true,
) {
    val primaryUrl: String get() = urls.firstOrNull().orEmpty()
    val httpsUrl: String? get() = urls.firstOrNull { it.startsWith("https://", ignoreCase = true) }
    val subtitle: String
        get() = listOfNotNull(
            zone?.takeIf { it.isNotBlank() },
            tags.take(2).joinToString(", ").takeIf { it.isNotBlank() },
        ).joinToString(" · ")
}

private val ACCENTS = Regex("\\p{Mn}+")
private val SYMBOLS = Regex("[^a-z0-9]")

fun normalize(s: String): String {
    val n = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
    return n.replace(ACCENTS, "").replace(SYMBOLS, "")
}

/** Tipo MIME aproximado a partir del enlace, necesario para Chromecast. */
fun mimeTypeFor(url: String, codec: String? = null): String {
    val u = url.lowercase()
    return when {
        ".m3u8" in u -> "application/x-mpegURL"
        u.endsWith(".aac") || codec?.uppercase()?.startsWith("AAC") == true -> "audio/aac"
        u.endsWith(".ogg") || codec?.uppercase() == "OGG" -> "audio/ogg"
        else -> "audio/mpeg"
    }
}

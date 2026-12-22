package com.carpio.radio.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.carpio.radio.data.Station
import com.carpio.radio.data.mimeTypeFor
import kotlinx.coroutines.flow.MutableStateFlow

/** Temporizador para dormir, compartido entre la interfaz y el servicio (mismo proceso). */
object SleepTimer {
    /** Momento (System.currentTimeMillis) en que se apagará, o null si no hay temporizador. */
    val endAt = MutableStateFlow<Long?>(null)
    fun start(minutes: Int) { endAt.value = System.currentTimeMillis() + minutes * 60_000L }
    fun cancel() { endAt.value = null }
}

/**
 * Diferido: cuánto va la radio por detrás del directo. Al pausar se sigue guardando la
 * emisión (hasta [TimeShift.MAX_MS]) y al reanudar continúa donde se dejó.
 */
data class Lag(val baseMs: Long = 0, val pausedSince: Long? = null) {
    fun ms(now: Long = System.currentTimeMillis()): Long = baseMs + (pausedSince?.let { now - it } ?: 0)
    /** Pausada o sonando con retraso: tiene sentido el botón «Ir al directo». */
    val isBehind: Boolean get() = pausedSince != null || baseMs >= 2_000
}

object TimeShift {
    const val MAX_MS = 10 * 60_000L
    val lag = MutableStateFlow(Lag())
    /** El reproductor del móvil, para que la app sepa por dónde va (al sistema no se le dice). */
    @Volatile var engine: androidx.media3.common.Player? = null
    /**
     * Posición más avanzada a la que llegó la reproducción desde que se conectó. Lo guardado
     * hacia atrás son los 10 minutos anteriores a ese punto: no se puede retroceder más.
     */
    @Volatile var peakPositionMs = 0L
}

/** Lo que muestra la barra del diferido: cuánto se va por detrás y hasta dónde se puede mover. */
data class ShiftInfo(
    val behindMs: Long,
    /** Lo más cerca del directo que se puede ir sin volver a conectar. */
    val minBehindMs: Long,
    /** Lo más atrás que se puede ir (lo guardado). */
    val maxBehindMs: Long,
    /** La emisora permite moverse por lo guardado (MP3, AAC o HLS). */
    val seekable: Boolean,
)

/** «2:48» */
fun formatLag(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

/** Mensajes del servicio para la interfaz (errores de reproducción, avisos de Chromecast). */
object PlaybackEvents {
    val message = MutableStateFlow<String?>(null)
    /** Emisora que no se ha podido conectar: la interfaz muestra el aviso "Radio no encontrada". */
    val notFound = MutableStateFlow<Station?>(null)
    /** true cuando se está enviando a un dispositivo Cast. */
    val casting = MutableStateFlow(false)
    /** Nombre del dispositivo Cast conectado. */
    val castDevice = MutableStateFlow<String?>(null)
}

const val EXTRA_URL = "url"

fun Station.toMediaItem(url: String, forCast: Boolean): MediaItem {
    val mime = mimeTypeFor(url, codec)
    return MediaItem.Builder()
        .setMediaId(id)
        .setUri(url)
        .apply { if (forCast || mime == "application/x-mpegURL") setMimeType(mime) }
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(name)
                .setStation(name)
                .setArtworkUri(favicon?.let(Uri::parse))
                .apply { Artwork.cached(id)?.let { setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER) } }
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                .setExtras(Bundle().apply { putString(EXTRA_URL, url) })
                .build()
        )
        .build()
}

fun Station.castUrl(): String = httpsUrl ?: primaryUrl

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

/** Mensajes del servicio para la interfaz (errores de reproducción, avisos de Chromecast). */
object PlaybackEvents {
    val message = MutableStateFlow<String?>(null)
    /** Emisora que no se ha podido conectar: la interfaz muestra el aviso "Radio no encontrada". */
    val notFound = MutableStateFlow<Station?>(null)
    /** true mientras está sonando el despertador. */
    val alarmRinging = MutableStateFlow(false)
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

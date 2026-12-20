package com.carpio.radio.ui

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.carpio.radio.data.Repository
import com.carpio.radio.data.Station
import com.carpio.radio.playback.PlaybackEvents
import com.carpio.radio.playback.PlaybackService
import com.carpio.radio.playback.castUrl
import com.carpio.radio.playback.toMediaItem
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PlayerUi(
    val station: Station? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val nowPlaying: String? = null,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
)

/** Puente entre la interfaz y el servicio de reproducción. */
class PlayerConnection(context: Context) {
    private val app = context.applicationContext
    private var controller: MediaController? = null
    private val _ui = MutableStateFlow(PlayerUi())
    val ui: StateFlow<PlayerUi> = _ui.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()
    }

    private var connecting = false
    private val pending = mutableListOf<(MediaController) -> Unit>()

    fun connect() {
        if (controller != null || connecting) return
        connecting = true
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token)
            .setListener(object : MediaController.Listener {
                // Tras pulsar Parar el servicio se cierra: la próxima vez se vuelve a conectar.
                override fun onDisconnected(controller: MediaController) {
                    if (this@PlayerConnection.controller === controller) {
                        this@PlayerConnection.controller = null
                        _ui.value = PlayerUi()
                    }
                }
            })
            .buildAsync()
        future.addListener({
            connecting = false
            runCatching { future.get() }.getOrNull()?.let { c ->
                controller = c
                c.addListener(listener)
                refresh()
                pending.toList().also { pending.clear() }.forEach { it(c) }
            }
        }, MoreExecutors.directExecutor())
    }

    /** Usa el reproductor; si el servicio estaba cerrado, lo abre y lo hace al conectar. */
    private fun use(action: (MediaController) -> Unit) {
        controller?.let { return action(it) }
        pending += action
        connect()
    }

    fun release() {
        controller?.removeListener(listener)
        controller?.release()
        controller = null
        pending.clear()
    }

    private fun refresh() {
        val c = controller ?: return
        val id = c.currentMediaItem?.mediaId
        val meta: MediaMetadata = c.mediaMetadata
        val live = meta.artist?.toString()?.takeIf { it.isNotBlank() && it != "En directo" }
        _ui.value = PlayerUi(
            station = id?.let { Repository.find(it) },
            isPlaying = c.isPlaying,
            isBuffering = c.playbackState == Player.STATE_BUFFERING ||
                (c.playWhenReady && c.playbackState == Player.STATE_IDLE && c.playerError == null && id != null),
            nowPlaying = live,
            hasNext = c.hasNextMediaItem(),
            hasPrevious = c.hasPreviousMediaItem(),
        )
    }

    /** Reproduce [station]. Si está en [playlist], se carga la lista para poder saltar entre emisoras. */
    fun play(station: Station, playlist: List<Station> = emptyList()) = use { c ->
        Repository.remember(station)
        val forCast = PlaybackEvents.casting.value
        fun item(s: Station) = s.toMediaItem(if (forCast) s.castUrl() else s.primaryUrl, forCast)
        val idx = playlist.indexOfFirst { it.id == station.id }
        if (idx >= 0) c.setMediaItems(playlist.map(::item), idx, C.TIME_UNSET)
        else c.setMediaItem(item(station))
        c.prepare()
        c.play()
        Repository.addRecent(station)
    }

    fun togglePlay() = use { c ->
        if (c.isPlaying || (c.playWhenReady && c.playbackState == Player.STATE_BUFFERING)) c.pause()
        else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            // Continúa donde se pausó (lo guardado mientras tanto); «Ir al directo» salta al ahora.
            c.play()
        }
    }

    fun next() = controller?.seekToNextMediaItem()
    fun previous() = controller?.seekToPreviousMediaItem()

    /** Descarta lo guardado y vuelve a lo que se emite ahora. */
    fun goLive() {
        controller?.sendCustomCommand(PlaybackService.CMD_LIVE, Bundle.EMPTY)
    }

    /** Igual que el botón ■ de la notificación: para y cierra todo. */
    fun stop() {
        controller?.sendCustomCommand(PlaybackService.CMD_STOP, Bundle.EMPTY)
    }
}

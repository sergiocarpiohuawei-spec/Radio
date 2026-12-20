package com.carpio.radio.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import android.media.RingtoneManager
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.DefaultMediaNotificationProvider
import com.carpio.radio.R
import com.carpio.radio.data.Repository
import com.carpio.radio.data.Station
import com.carpio.radio.ui.MainActivity
import com.carpio.radio.widget.NowPlaying
import com.carpio.radio.widget.RadioWidget
import com.google.android.gms.cast.framework.CastContext
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private lateinit var exo: ExoPlayer
    private var cast: CastPlayer? = null
    /** Reproductor activo: el del móvil o el de Chromecast. */
    private lateinit var active: Player
    private lateinit var session: MediaLibrarySession
    /** La sesión se libera al pulsar Parar; si se vuelve a usar la radio se crea otra. */
    private var sessionClosed = false
    private val scope = MainScope()

    /** Intentos por emisora: índice del enlace que se está probando. */
    private val attempts = mutableMapOf<String, Int>()
    private val refreshed = mutableSetOf<String>()
    private val retryRounds = mutableMapOf<String, Int>()
    private var sleepJob: Job? = null
    private val leveler = Leveler()

    override fun onCreate() {
        super.onCreate()
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent("RadioCarpio/1.0")
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
        exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(
                    DefaultDataSource.Factory(this, http),
                    // Permite moverse por lo guardado de una emisora MP3 o AAC (como un podcast).
                    DefaultExtractorsFactory()
                        .setConstantBitrateSeekingEnabled(true)
                        .setConstantBitrateSeekingAlwaysEnabled(true),
                ).setLoadErrorHandlingPolicy(NoResumePolicy)
            )
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setLoadControl(
                // Sigue descargando aunque esté en pausa, hasta 10 minutos: así al reanudar
                // continúa donde se dejó (por ejemplo, después de una llamada).
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(TimeShift.MAX_MS.toInt(), TimeShift.MAX_MS.toInt(), 2_500, 5_000)
                    .setTargetBufferBytes(64 * 1024 * 1024)
                    // Guarda también lo ya escuchado (10 min) para poder volver atrás.
                    .setBackBuffer(TimeShift.MAX_MS.toInt(), false)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
            )
            .build()
        exo.addListener(listener)
        active = exo

        session = buildSession()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ic_notification)
            }
        )
        setupCast()
        scope.launch { SleepTimer.endAt.collect { scheduleSleep(it) } }
        scope.launch { Repository.sound.collect { leveler.update(exo.audioSessionId, it.leveler) } }
        scope.launch {
            TimeShift.lag.collect { lag ->
                if (!sessionClosed) session.setCustomLayout(customLayout(lag))
                publishWidget()
            }
        }
    }

    private fun buildSession(): MediaLibrarySession {
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return MediaLibrarySession.Builder(this, RadioPlayer(active), callback)
            .setSessionActivity(openApp)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        if (sessionClosed) {
            // Tras Parar solo se vuelve a abrir para la propia app, el coche o el asistente;
            // si el sistema (p. ej. la pantalla de bloqueo) llama, sigue cerrada y no aparece.
            if (controllerInfo.packageName !in reopeners && controllerInfo.packageName != packageName) return null
            session = buildSession()
            sessionClosed = false
        }
        return session
    }

    private val reopeners = setOf(
        "com.google.android.projection.gearhead", // Android Auto
        "com.android.car.media",
        "com.google.android.carassistant",
        "com.google.android.googlequicksearchbox", // Asistente de Google
    )

    /**
     * Si la radio está parada y ya no queda nadie usándola (al salir de la app, por ejemplo),
     * se cierra del todo: nada en notificaciones ni en la pantalla de bloqueo.
     */
    private fun closeIfIdle() {
        if (sessionClosed || !isStopped()) return
        val users = session.connectedControllers.filterNot {
            session.isMediaNotificationController(it) || it.packageName == "com.android.systemui"
        }
        if (users.isNotEmpty()) return
        sessionClosed = true
        removeSession(session)
        session.release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        NotificationManagerCompat.from(this).cancel(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID)
        stopSelf()
    }

    /** Parada (no en pausa): sin emisora cargada, o detenida y sin intención de sonar. */
    private fun isStopped(): Boolean =
        active.mediaItemCount == 0 || (active.playbackState == Player.STATE_IDLE && !active.playWhenReady)

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        if (isStopped()) {
            // Radio parada: fuera de la barra de notificaciones y de la pantalla de bloqueo.
            stopForeground(STOP_FOREGROUND_REMOVE)
            NotificationManagerCompat.from(this).cancel(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID)
            return
        }
        super.onUpdateNotification(session, startInForegroundRequired)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // En pausa se mantiene la notificación para poder reanudar; parada, se cierra todo.
        if (isStopped()) stopSelf()
    }

    override fun onDestroy() {
        NowPlaying.playing = false
        RadioWidget.refresh(this)
        scope.cancel()
        leveler.release()
        session.release()
        cast?.setSessionAvailabilityListener(null)
        cast?.release()
        exo.release()
        super.onDestroy()
    }

    // ---------------- Lo que suena ----------------

    /**
     * Envuelve al reproductor para que la notificación, la pantalla de bloqueo y Android Auto
     * muestren siempre el nombre de la emisora como título y la canción o programa debajo.
     */
    private inner class RadioPlayer(player: Player) : ForwardingPlayer(player) {
        // Sin duración: la pantalla de bloqueo no pinta la barra de progreso (en la radio no sirve).
        override fun getDuration(): Long = C.TIME_UNSET
        override fun getContentDuration(): Long = C.TIME_UNSET

        override fun getMediaMetadata(): MediaMetadata {
            val stream = super.getMediaMetadata()
            val item = currentMediaItem?.mediaMetadata
            val stationName = item?.station?.toString() ?: item?.title?.toString()
                ?: return stream
            // El título de la emisora (ICY) se guarda como artista del elemento: ExoPlayer da
            // prioridad a los datos del elemento, así que stream.title sería el nombre de la emisora.
            val live = (item?.artist ?: stream.title)?.toString()?.trim()
                ?.takeIf { it.isNotEmpty() && it != stationName }
            return stream.buildUpon()
                .setTitle(stationName)
                .setArtist(live ?: "En directo")
                .setStation(stationName)
                .setArtworkUri(item?.artworkUri ?: stream.artworkUri)
                .apply {
                    item?.artworkData?.let { setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER) }
                }
                .build()
        }
    }

    // ---------------- Chromecast ----------------

    private fun setupCast() {
        val ctx = try {
            CastContext.getSharedInstance(this)
        } catch (t: Throwable) {
            null // Sin Google Play Services: la app funciona igual, pero sin Chromecast.
        } ?: return
        val player = CastPlayer(ctx)
        player.addListener(listener)
        player.setSessionAvailabilityListener(object : SessionAvailabilityListener {
            override fun onCastSessionAvailable() {
                PlaybackEvents.castDevice.value =
                    ctx.sessionManager.currentCastSession?.castDevice?.friendlyName
                switchTo(player)
            }
            override fun onCastSessionUnavailable() {
                PlaybackEvents.castDevice.value = null
                switchTo(exo)
            }
        })
        cast = player
        if (player.isCastSessionAvailable) {
            PlaybackEvents.castDevice.value = ctx.sessionManager.currentCastSession?.castDevice?.friendlyName
            switchTo(player)
        }
    }

    private fun switchTo(target: Player) {
        val previous = active
        if (previous === target) return
        val forCast = target !== exo
        val index = previous.currentMediaItemIndex.coerceAtLeast(0)
        val items = (0 until previous.mediaItemCount).mapNotNull { i ->
            Repository.find(previous.getMediaItemAt(i).mediaId)?.let { st ->
                st.toMediaItem(if (forCast) st.castUrl() else st.primaryUrl, forCast)
            }
        }
        // Al enviar a un altavoz sigue sonando allí; al desconectar, el móvil no arranca solo.
        val keepPlaying = forCast && previous.playWhenReady
        previous.stop()
        previous.clearMediaItems()
        active = target
        PlaybackEvents.casting.value = forCast
        resetShift() // Chromecast no guarda: siempre en directo.
        if (!sessionClosed) session.player = RadioPlayer(target)
        attempts.clear()
        if (items.isNotEmpty()) {
            target.setMediaItems(items, index.coerceAtMost(items.lastIndex), C.TIME_UNSET)
            target.playWhenReady = keepPlaying
            target.prepare()
            val current = Repository.find(items[index.coerceAtMost(items.lastIndex)].mediaId)
            if (forCast && current != null && current.httpsUrl == null) {
                PlaybackEvents.message.value =
                    "${current.name} usa un enlace antiguo (http) y puede que solo suene en el móvil."
            }
        }
    }

    // ---------------- Cambio automático de enlace ----------------

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            publishWidget()
            if (!isPlaying) return
            ensureArtwork()
            val item = active.currentMediaItem ?: return
            val url = item.mediaMetadata.extras?.getString(EXTRA_URL) ?: return
            val id = item.mediaId
            attempts.remove(id); refreshed.remove(id); retryRounds.remove(id)
            if (!id.startsWith("alarm:")) Repository.markWorking(id, url)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) resetShift()
            val st = mediaItem?.mediaId?.let { Repository.find(it) } ?: return
            Repository.addRecent(st)
            ensureArtwork()
            publishWidget()
        }

        override fun onMetadata(metadata: Metadata) {
            val icy = (0 until metadata.length()).map { metadata[it] }.filterIsInstance<IcyInfo>().firstOrNull()
                ?: return
            setLiveTitle(icy.title?.trim()?.takeIf { it.isNotEmpty() })
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                PlaybackEvents.message.value = null
                PlaybackEvents.notFound.value = null
            }
        }

        /** Al moverse por la barra, el retraso cambia lo mismo que se ha movido. */
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason != Player.DISCONTINUITY_REASON_SEEK || oldPosition.mediaItemIndex != newPosition.mediaItemIndex) return
            TimeShift.peakPositionMs = maxOf(TimeShift.peakPositionMs, oldPosition.positionMs)
            val lag = TimeShift.lag.value
            TimeShift.lag.value = lag.copy(baseMs = (lag.baseMs + oldPosition.positionMs - newPosition.positionMs).coerceAtLeast(0))
        }

        // Una llamada no cambia playWhenReady: Android «suspende» la reproducción. Se cuenta igual.
        override fun onPlaybackSuppressionReasonChanged(reason: Int) = trackLag()

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            trackLag()
            if (!playWhenReady && PlaybackEvents.alarmRinging.value) {
                PlaybackEvents.alarmRinging.value = false
                exo.repeatMode = Player.REPEAT_MODE_OFF
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            // Emisoras HLS: si la pausa fue más larga de lo que guardan, se vuelve al directo.
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) goLive() else handleError()
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) =
            leveler.update(audioSessionId, Repository.sound.value.leveler)
    }

    /**
     * Lo que está sonando según la emisora: se muestra bajo el nombre, se guarda en
     * «Canciones» si es una canción y se actualiza el widget.
     */
    private fun setLiveTitle(title: String?) {
        if (active !== exo) return
        val current = exo.currentMediaItem ?: return
        val st = Repository.find(current.mediaId)
        val shown = title?.takeIf { it != st?.name }
        if (current.mediaMetadata.artist?.toString() != shown) {
            val updated = current.buildUpon()
                .setMediaMetadata(current.mediaMetadata.buildUpon().setArtist(shown).build())
                .build()
            exo.replaceMediaItem(exo.currentMediaItemIndex, updated)
        }
        if (shown != null && st != null) Repository.addSong(shown, st)
        publishWidget()
    }

    /** Cuenta al widget de la pantalla de inicio qué suena. */
    private fun publishWidget() {
        val item = active.currentMediaItem
        val id = item?.mediaId?.takeUnless { it.startsWith("alarm:") }
        if (id != null) NowPlaying.stationId = id
        NowPlaying.playing = item != null && (active.isPlaying ||
            (active.playWhenReady && active.playbackState == Player.STATE_BUFFERING))
        NowPlaying.song = item?.mediaMetadata?.artist?.toString()
        RadioWidget.refresh(this)
    }

    /** Pone el logo con el color de la emisora en la notificación y la pantalla de bloqueo. */
    private fun ensureArtwork() {
        if (active !== exo) return // En Chromecast cambiar el elemento cortaría el sonido.
        val item = exo.currentMediaItem ?: return
        if (item.mediaMetadata.artworkData != null) return
        val st = Repository.find(item.mediaId) ?: return
        scope.launch {
            val bytes = Artwork.make(this@PlaybackService, st) ?: return@launch
            val current = exo.currentMediaItem ?: return@launch
            if (active !== exo || current.mediaId != st.id || current.mediaMetadata.artworkData != null) return@launch
            val updated = current.buildUpon()
                .setMediaMetadata(
                    current.mediaMetadata.buildUpon()
                        .setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                        .build()
                )
                .build()
            // Mismo enlace: ExoPlayer actualiza los datos sin cortar el sonido.
            exo.replaceMediaItem(exo.currentMediaItemIndex, updated)
        }
    }

    private fun handleError() {
        val player = active
        val item = player.currentMediaItem ?: return
        val id = item.mediaId
        if (id.startsWith("alarm:")) return
        val st = Repository.find(id) ?: return
        val forCast = player !== exo
        val urls = candidateUrls(st, forCast)
        val next = (attempts[id] ?: 0) + 1
        if (next < urls.size) {
            attempts[id] = next
            playUrl(player, st, urls[next], forCast)
            return
        }
        if (id !in refreshed) {
            refreshed += id
            PlaybackEvents.message.value = "Buscando otro enlace para ${st.name}…"
            scope.launch {
                val updated = Repository.refreshLinks(id)
                if (updated != null && active === player) {
                    attempts[id] = 0
                    playUrl(player, updated, candidateUrls(updated, forCast).first(), forCast)
                } else {
                    retryLater(player, st, forCast)
                }
            }
            return
        }
        retryLater(player, st, forCast)
    }

    /** Puede ser un corte de cobertura: se reintenta unas cuantas veces antes de rendirse. */
    private fun retryLater(player: Player, st: Station, forCast: Boolean) {
        val rounds = (retryRounds[st.id] ?: 0) + 1
        retryRounds[st.id] = rounds
        if (PlaybackEvents.alarmRinging.value) {
            playAlarmTone()
            return
        }
        if (rounds > 2) {
            Repository.markBroken(st.id)
            retryRounds.remove(st.id)
            attempts.remove(st.id)
            refreshed.remove(st.id)
            PlaybackEvents.message.value = null
            PlaybackEvents.notFound.value = Repository.find(st.id) ?: st
            stopAll(endCast = false) // Sin esto la notificación se quedaba atascada tras «Radio no encontrada».
            return
        }
        PlaybackEvents.message.value = "Reconectando ${st.name}…"
        scope.launch {
            delay(3_000L * rounds)
            if (active === player && player.currentMediaItem?.mediaId == st.id) {
                attempts[st.id] = 0
                val fresh = Repository.find(st.id) ?: st
                playUrl(player, fresh, candidateUrls(fresh, forCast).first(), forCast)
            }
        }
    }

    private fun candidateUrls(st: Station, forCast: Boolean): List<String> =
        if (forCast) st.urls.sortedByDescending { it.startsWith("https") } else st.urls

    private fun playUrl(player: Player, st: Station, url: String, forCast: Boolean) {
        resetShift() // Al reconectar se empieza en directo.
        val index = player.currentMediaItemIndex.coerceAtLeast(0)
        player.replaceMediaItem(index, st.toMediaItem(url, forCast))
        player.prepare()
        player.play()
    }

    private fun playAlarmTone() {
        val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) ?: return
        if (active !== exo) switchTo(exo)
        exo.setMediaItem(
            MediaItem.Builder().setMediaId("alarm:tone").setUri(uri)
                .setMediaMetadata(MediaMetadata.Builder().setTitle("Despertador").build())
                .build()
        )
        exo.repeatMode = Player.REPEAT_MODE_ONE
        exo.prepare()
        exo.play()
    }

    // ---------------- Temporizador ----------------

    private fun scheduleSleep(endAt: Long?) {
        sleepJob?.cancel()
        if (endAt == null) return
        sleepJob = scope.launch {
            val fadeMs = 30_000L
            delay((endAt - System.currentTimeMillis() - fadeMs).coerceAtLeast(0))
            val player = active
            val startVolume = player.volume
            val steps = 30
            for (i in 1..steps) {
                player.volume = startVolume * (1f - i / steps.toFloat())
                delay(fadeMs / steps)
            }
            player.pause()
            player.volume = startVolume
            SleepTimer.cancel()
        }
    }

    // ---------------- Android Auto y otros controladores ----------------

    private val callback = object : MediaLibrarySession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                .add(CMD_STOP)
                .add(CMD_LIVE)
                .build()
            val builder = MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            if (session.isMediaNotificationController(controller)) {
                // Notificación y pantalla de bloqueo: sin barra para mover la reproducción.
                builder.setAvailablePlayerCommands(
                    MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                        .remove(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                        .remove(Player.COMMAND_SEEK_BACK)
                        .remove(Player.COMMAND_SEEK_FORWARD)
                        .build()
                )
            }
            return builder
                .setAvailableSessionCommands(commands)
                .setCustomLayout(customLayout(TimeShift.lag.value))
                .build()
        }

        override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) {
            scope.launch { delay(1_500); closeIfIdle() }
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                CMD_STOP.customAction -> stopAll()
                CMD_LIVE.customAction -> goLive()
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            // Android pregunta por la raíz "recent" para dejar una tarjeta de reanudar tras parar.
            // La rechazamos: parada, la radio desaparece del todo.
            if (params?.isRecent == true) {
                return Futures.immediateFuture(LibraryResult.ofError(LibraryResult.RESULT_ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(LibraryResult.ofItem(folder(ROOT, "CarpioFM"), params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val children = when (parentId) {
                ROOT -> listOf(folder(FAVORITES, "Favoritas"), folder(RECENTS, "Recientes"))
                FAVORITES -> Repository.favorites.value.map { it.toMediaItem(it.primaryUrl, false) }
                RECENTS -> Repository.recents.value.map { it.toMediaItem(it.primaryUrl, false) }
                else -> emptyList()
            }
            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(children), params))
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val st = Repository.find(mediaId)
                ?: return Futures.immediateFuture(LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE))
            return Futures.immediateFuture(LibraryResult.ofItem(st.toMediaItem(st.primaryUrl, false), null))
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            Futures.immediateFuture(mediaItems.mapNotNull { resolve(it) }.toMutableList())

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            // Si se elige una favorita (p. ej. desde el coche) se carga toda la lista,
            // para que funcionen los botones de emisora anterior/siguiente.
            val single = mediaItems.singleOrNull()
            val favs = Repository.favorites.value
            if (single != null && favs.any { it.id == single.mediaId }) {
                val forCast = active !== exo
                val all = favs.map { it.toMediaItem(if (forCast) it.castUrl() else it.primaryUrl, forCast) }
                val idx = favs.indexOfFirst { it.id == single.mediaId }
                return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(all, idx, C.TIME_UNSET))
            }
            val resolved = mediaItems.mapNotNull { resolve(it) }
            return Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(
                    resolved, startIndex.coerceIn(0, (resolved.size - 1).coerceAtLeast(0)), C.TIME_UNSET,
                )
            )
        }
    }

    private fun resolve(item: MediaItem): MediaItem? {
        if (item.mediaId.startsWith("alarm:")) return item
        val st = Repository.find(item.mediaId) ?: return item.takeIf { it.localConfiguration != null }
        val forCast = active !== exo
        return st.toMediaItem(if (forCast) st.castUrl() else st.primaryUrl, forCast)
    }

    private fun folder(id: String, title: String) = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS)
                .build()
        )
        .build()

    private fun resetShift() {
        TimeShift.lag.value = Lag()
        TimeShift.peakPositionMs = 0
    }

    /** Lleva la cuenta de cuánto va por detrás: crece mientras está en pausa. */
    private fun trackLag() {
        val lag = TimeShift.lag.value
        if (active !== exo || exo.mediaItemCount == 0) {
            if (lag != Lag()) TimeShift.lag.value = Lag()
            return
        }
        val halted = !exo.playWhenReady || exo.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
        val now = System.currentTimeMillis()
        TimeShift.lag.value = when {
            halted && lag.pausedSince == null -> lag.copy(pausedSince = now)
            !halted && lag.pausedSince != null -> Lag(lag.ms(now))
            else -> lag
        }
    }

    /** Descarta lo guardado y vuelve a lo que se emite ahora mismo. */
    private fun goLive() {
        val player = active
        if (player.mediaItemCount == 0) return
        resetShift()
        attempts.clear()
        player.playWhenReady = true
        player.stop()
        player.prepare()
    }

    private val liveButton = CommandButton.Builder()
        .setDisplayName("Ir al directo")
        .setIconResId(R.drawable.ic_widget_live)
        .setSessionCommand(CMD_LIVE)
        .build()

    /** Botones extra: «Ir al directo» solo cuando va con retraso, y Parar siempre. */
    private fun customLayout(lag: Lag): ImmutableList<CommandButton> =
        if (lag.isBehind) ImmutableList.of(liveButton, stopButton) else ImmutableList.of(stopButton)

    /** Parar: para la radio, corta el Chromecast y lo cierra todo. */
    private val stopButton = CommandButton.Builder()
        .setDisplayName("Parar")
        .setIconResId(R.drawable.ic_stop)
        .setSessionCommand(CMD_STOP)
        .build()

    /**
     * Para la radio, corta el Chromecast y cierra la sesión: así desaparece de la barra de
     * notificaciones y de la pantalla de bloqueo en todos los móviles (también Huawei, que
     * mantiene el reproductor mientras la sesión siga abierta).
     */
    private fun stopAll(endCast: Boolean = true) {
        SleepTimer.cancel()
        resetShift()
        PlaybackEvents.alarmRinging.value = false
        exo.repeatMode = Player.REPEAT_MODE_OFF
        if (endCast && active !== exo) {
            runCatching { CastContext.getSharedInstance(this).sessionManager.endCurrentSession(true) }
        }
        for (p in listOfNotNull(exo, cast)) runCatching { p.pause(); p.stop(); p.clearMediaItems() }
        publishWidget()
        if (!sessionClosed) {
            sessionClosed = true
            removeSession(session) // Media3 quita la notificación y sale de primer plano.
            session.release()      // Desconecta la app, el widget y el sistema.
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        NotificationManagerCompat.from(this).cancel(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID)
        stopSelf()
    }

    /**
     * Si se corta la conexión no se reintenta por dentro: con las emisoras que se pueden mover
     * (MP3/AAC) se pediría seguir «desde el byte X», y la radio en directo no sabe hacerlo.
     * El error llega a [handleError], que vuelve a conectar desde el directo.
     */
    private object NoResumePolicy : DefaultLoadErrorHandlingPolicy() {
        override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
            if (info.mediaLoadData.dataType == C.DATA_TYPE_MEDIA) C.TIME_UNSET else super.getRetryDelayMsFor(info)
    }

    companion object {
        val CMD_STOP = SessionCommand("com.carpio.radio.STOP", Bundle.EMPTY)
        val CMD_LIVE = SessionCommand("com.carpio.radio.LIVE", Bundle.EMPTY)
        private const val ROOT = "root"
        private const val FAVORITES = "favorites"
        private const val RECENTS = "recents"
    }
}

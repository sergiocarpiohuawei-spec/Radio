package com.carpio.radio.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.carpio.radio.R
import com.carpio.radio.data.Repository
import com.carpio.radio.data.Station
import com.carpio.radio.playback.Artwork
import com.carpio.radio.playback.PlaybackService
import com.carpio.radio.playback.toMediaItem
import com.carpio.radio.ui.MainActivity
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** Lo que el servicio de reproducción cuenta al widget. */
object NowPlaying {
    @Volatile var stationId: String? = null
    @Volatile var playing: Boolean = false
    @Volatile var song: String? = null
}

/** Widget de la pantalla de inicio: lo que suena, play/pausa y 4 favoritas a un toque. */
class RadioWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TOGGLE -> control(context) { c -> toggle(c) }
            ACTION_PLAY -> {
                val id = intent.getStringExtra(EXTRA_ID) ?: return
                control(context) { c -> playStation(c, id) }
            }
        }
    }

    private fun control(context: Context, action: (MediaController) -> Unit) {
        val app = context.applicationContext
        val pending = goAsync()
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener({
            val c = runCatching { future.get() }.getOrNull()
            if (c == null) {
                pending.finish(); return@addListener
            }
            runCatching { action(c) }
            // Se deja unos segundos al servicio para pasar a primer plano antes de soltarlo.
            Handler(Looper.getMainLooper()).postDelayed({
                c.release()
                pending.finish()
            }, 3_000)
        }, MoreExecutors.directExecutor())
    }

    private fun toggle(c: MediaController) {
        if (c.mediaItemCount == 0) {
            val st = lastStation() ?: return
            playStation(c, st.id)
            return
        }
        if (c.isPlaying || c.playWhenReady) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.seekToDefaultPosition()
            c.play()
        }
    }

    private fun playStation(c: MediaController, id: String) {
        val favorites = Repository.favorites.value
        val st = Repository.find(id) ?: return
        val idx = favorites.indexOfFirst { it.id == id }
        if (idx >= 0) c.setMediaItems(favorites.map { it.toMediaItem(it.primaryUrl, false) }, idx, C.TIME_UNSET)
        else c.setMediaItem(st.toMediaItem(st.primaryUrl, false))
        c.prepare()
        c.play()
        Repository.addRecent(st)
    }

    companion object {
        const val ACTION_TOGGLE = "com.carpio.radio.widget.TOGGLE"
        const val ACTION_PLAY = "com.carpio.radio.widget.PLAY"
        const val EXTRA_ID = "station"
        private val FAV_IDS = intArrayOf(R.id.fav1, R.id.fav2, R.id.fav3, R.id.fav4)

        private val scope = MainScope()
        private var job: Job? = null
        private val tiles = ConcurrentHashMap<String, Bitmap>()

        /** La emisora que se muestra: la que suena o, si no, la última escuchada. */
        private fun lastStation(): Station? =
            NowPlaying.stationId?.let { Repository.find(it) }
                ?: Repository.recents.value.firstOrNull()
                ?: Repository.favorites.value.firstOrNull()

        /** Redibuja todos los widgets. Se puede llamar a menudo: agrupa las llamadas seguidas. */
        fun refresh(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            val ids = manager.getAppWidgetIds(ComponentName(app, RadioWidget::class.java))
            if (ids.isEmpty()) return
            job?.cancel()
            job = scope.launch {
                delay(150)
                val views = build(app)
                manager.updateAppWidget(ids, views)
            }
        }

        private suspend fun build(context: Context): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_radio)
            val current = lastStation()
            val playing = NowPlaying.playing

            v.setOnClickPendingIntent(
                R.id.now_info,
                PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            v.setTextViewText(R.id.now_name, current?.name ?: "CarpioFM")
            v.setTextViewText(
                R.id.now_song,
                when {
                    current == null -> "Elige una emisora"
                    playing -> NowPlaying.song ?: "En directo"
                    else -> "En pausa"
                },
            )
            if (current != null) v.setImageViewBitmap(R.id.now_logo, tile(context, current))
            else v.setImageViewResource(R.id.now_logo, R.mipmap.ic_launcher)

            v.setImageViewResource(R.id.btn_toggle, if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            v.setContentDescription(R.id.btn_toggle, if (playing) "Pausar" else "Reproducir")
            v.setOnClickPendingIntent(R.id.btn_toggle, broadcast(context, 1, ACTION_TOGGLE, null))

            val favorites = Repository.favorites.value.take(FAV_IDS.size)
            FAV_IDS.forEachIndexed { i, viewId ->
                val st = favorites.getOrNull(i)
                if (st == null) {
                    v.setViewVisibility(viewId, View.INVISIBLE)
                } else {
                    v.setViewVisibility(viewId, View.VISIBLE)
                    v.setImageViewBitmap(viewId, tile(context, st))
                    v.setContentDescription(viewId, st.name)
                    v.setOnClickPendingIntent(viewId, broadcast(context, 10 + i, ACTION_PLAY, st.id))
                }
            }
            return v
        }

        private fun broadcast(context: Context, code: Int, action: String, id: String?): PendingIntent =
            PendingIntent.getBroadcast(
                context, code,
                Intent(context, RadioWidget::class.java).setAction(action).apply { id?.let { putExtra(EXTRA_ID, it) } },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        /** Logo en un cuadrado redondeado con el fondo de la propia emisora. */
        private suspend fun tile(context: Context, st: Station): Bitmap {
            tiles[st.id]?.let { return it }
            val logo = st.favicon?.let { url ->
                val req = ImageRequest.Builder(context).data(url).allowHardware(false).size(128).build()
                (context.imageLoader.execute(req) as? SuccessResult)?.drawable?.toBitmap()
            }
            val size = 144
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val r = size * 0.24f
            val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
            if (logo != null) {
                paint.color = runCatching { Artwork.edgeColor(logo) }.getOrDefault(Color.WHITE)
                    .let { if (Color.alpha(it) < 128) Color.WHITE else it }
                canvas.drawRoundRect(rect, r, r, paint)
                val inset = size * 0.12f
                val box = RectF(inset, inset, size - inset, size - inset)
                val scale = minOf(box.width() / logo.width, box.height() / logo.height)
                val w = logo.width * scale
                val h = logo.height * scale
                val dst = RectF(box.centerX() - w / 2, box.centerY() - h / 2, box.centerX() + w / 2, box.centerY() + h / 2)
                canvas.drawBitmap(logo, null, dst, paint)
                tiles[st.id] = out
            } else {
                paint.color = Color.parseColor("#E53935")
                canvas.drawRoundRect(rect, r, r, paint)
                paint.color = Color.WHITE
                paint.textSize = size * 0.36f
                paint.textAlign = Paint.Align.CENTER
                paint.isFakeBoldText = true
                val initials = st.name.split(" ").filter { it.isNotBlank() }.take(2)
                    .joinToString("") { it.first().uppercase() }
                canvas.drawText(initials, size / 2f, size / 2f - (paint.descent() + paint.ascent()) / 2, paint)
            }
            return out
        }
    }
}

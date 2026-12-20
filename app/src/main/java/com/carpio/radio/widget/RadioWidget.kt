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
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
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
import com.carpio.radio.data.splitSong
import com.carpio.radio.playback.Artwork
import com.carpio.radio.playback.Lag
import com.carpio.radio.playback.TimeShift
import com.carpio.radio.playback.formatLag
import com.carpio.radio.playback.PlaybackService
import com.carpio.radio.playback.toMediaItem
import com.carpio.radio.ui.MainActivity
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.absoluteValue

/** Lo que el servicio de reproducción cuenta al widget. */
object NowPlaying {
    @Volatile var stationId: String? = null
    @Volatile var playing: Boolean = false
    @Volatile var song: String? = null
}

/** Los cuatro diseños del widget; se elige según el tamaño que le dé el usuario. */
enum class WidgetLayout(val res: Int, val favoriteRows: Int = 0) {
    /** 4×1: barra con lo que suena, siguiente y play. */
    BAR(R.layout.widget_bar),
    /** 2×2: tarjeta con el logo grande y play. */
    CARD(R.layout.widget_card),
    /** 4×2: reproductor con anterior, play, siguiente y parar. */
    PLAYER(R.layout.widget_player),
    /** 4×3: lo que suena y una fila de 4 favoritas con nombre. */
    FAVORITES(R.layout.widget_favs, 1),
    /** 4×4 o más: lo que suena y 8 favoritas en dos filas. */
    FAVORITES_TALL(R.layout.widget_favs, 2);

    companion object {
        /** Para Android 11 y anteriores, que no eligen el diseño solos. */
        fun forSize(widthDp: Int, heightDp: Int): WidgetLayout = when {
            heightDp < 100 -> BAR
            widthDp < 220 -> CARD
            heightDp < 190 -> PLAYER
            heightDp < 280 -> FAVORITES
            else -> FAVORITES_TALL
        }
    }
}

/** «DUA LIPA - HOUDINI» → «Dua Lipa · Houdini». Lo demás (programas) se deja igual. */
fun prettySong(raw: String?): String? {
    val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val (artist, song) = splitSong(text) ?: return text
    fun nice(s: String): String {
        val letters = s.filter { it.isLetter() }
        if (letters.isEmpty() || letters != letters.uppercase()) return s
        return s.lowercase().split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.titlecase() } }
    }
    return "${nice(artist)} · ${nice(song)}"
}

/** Widget de la pantalla de inicio. Se adapta al tamaño: barra, tarjeta, reproductor o favoritas. */
class RadioWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        refresh(context)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TOGGLE -> control(context) { c -> toggle(c) }
            ACTION_NEXT -> control(context) { c -> step(c, +1) }
            ACTION_PREV -> control(context) { c -> step(c, -1) }
            ACTION_STOP -> control(context) { c -> c.sendCustomCommand(PlaybackService.CMD_STOP, Bundle.EMPTY) }
            ACTION_LIVE -> control(context) { c -> c.sendCustomCommand(PlaybackService.CMD_LIVE, Bundle.EMPTY) }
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
            c.play() // Sigue donde se pausó; «Ir al directo» salta al ahora.
        }
    }

    /** Emisora anterior o siguiente de tus favoritas (da la vuelta al llegar al final). */
    private fun step(c: MediaController, delta: Int) {
        val favorites = Repository.favorites.value
        if (favorites.isEmpty()) return
        val current = c.currentMediaItem?.mediaId ?: lastStation()?.id
        val idx = favorites.indexOfFirst { it.id == current }
        val next = if (idx < 0) 0 else (idx + delta).mod(favorites.size)
        playStation(c, favorites[next].id)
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
        const val ACTION_NEXT = "com.carpio.radio.widget.NEXT"
        const val ACTION_PREV = "com.carpio.radio.widget.PREV"
        const val ACTION_STOP = "com.carpio.radio.widget.STOP"
        const val ACTION_LIVE = "com.carpio.radio.widget.LIVE"
        const val EXTRA_ID = "station"

        private val CELLS = intArrayOf(R.id.cell1, R.id.cell2, R.id.cell3, R.id.cell4, R.id.cell5, R.id.cell6, R.id.cell7, R.id.cell8)
        private val FAVS = intArrayOf(R.id.fav1, R.id.fav2, R.id.fav3, R.id.fav4, R.id.fav5, R.id.fav6, R.id.fav7, R.id.fav8)
        private val NAMES = intArrayOf(
            R.id.fav1_name, R.id.fav2_name, R.id.fav3_name, R.id.fav4_name,
            R.id.fav5_name, R.id.fav6_name, R.id.fav7_name, R.id.fav8_name,
        )
        private const val BG = 0xFF1C1F27.toInt()
        private const val ACCENT = 0xFFE53935.toInt()

        private val scope = MainScope()
        private var job: Job? = null
        private val logos = ConcurrentHashMap<String, Bitmap>()
        private val failed = ConcurrentHashMap.newKeySet<String>()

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
                val state = load(app)
                for (id in ids) {
                    val views = if (Build.VERSION.SDK_INT >= 31) {
                        // Android 12+: le damos los cuatro diseños y él elige según el tamaño.
                        RemoteViews(
                            mapOf(
                                SizeF(110f, 40f) to build(app, WidgetLayout.BAR, state),
                                SizeF(110f, 110f) to build(app, WidgetLayout.CARD, state),
                                SizeF(220f, 110f) to build(app, WidgetLayout.PLAYER, state),
                                SizeF(220f, 190f) to build(app, WidgetLayout.FAVORITES, state),
                                SizeF(220f, 280f) to build(app, WidgetLayout.FAVORITES_TALL, state),
                            )
                        )
                    } else {
                        val o = manager.getAppWidgetOptions(id)
                        val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
                        val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110)
                        build(app, WidgetLayout.forSize(w, h), state)
                    }
                    manager.updateAppWidget(id, views)
                }
            }
        }

        /** Lo que hace falta para dibujar: emisora, logos y color, todo cargado de una vez. */
        class State(
            val current: Station?,
            val playing: Boolean,
            val song: String?,
            val favorites: List<Station>,
            val logos: Map<String, Bitmap>,
            val accent: Int,
            val lag: Lag = Lag(),
        )

        private suspend fun load(context: Context): State {
            val current = lastStation()
            val favorites = Repository.favorites.value.take(FAVS.size)
            val all = (listOfNotNull(current) + favorites).distinctBy { it.id }
            val loaded = all.associate { it.id to logo(context, it) }
            val accent = current?.let { st ->
                loaded[st.id]?.let { runCatching { Artwork.accentColor(it) }.getOrNull() } ?: initialsColors(st.name).first
            } ?: ACCENT
            return State(
                current = current,
                playing = NowPlaying.playing,
                song = NowPlaying.song,
                favorites = favorites,
                logos = loaded.filterValues { it != null }.mapValues { it.value!! },
                accent = accent,
                lag = TimeShift.lag.value,
            )
        }

        fun build(context: Context, layout: WidgetLayout, s: State): RemoteViews {
            val v = RemoteViews(context.packageName, layout.res)
            val current = s.current
            val openApp = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            v.setOnClickPendingIntent(R.id.now_info, openApp)
            v.setTextViewText(R.id.now_name, current?.name ?: "CarpioFM")
            val subtitle = when {
                current == null -> "Elige una emisora"
                s.lag.pausedSince != null -> "En pausa"
                s.playing && s.lag.isBehind -> "En diferido −${formatLag(s.lag.ms())}"
                s.playing -> prettySong(s.song) ?: "En directo"
                else -> null // Parada: solo el nombre, sin textos de ayuda.
            }
            v.setTextViewText(R.id.now_song, subtitle ?: "")
            v.setViewVisibility(R.id.now_song, if (subtitle == null) View.GONE else View.VISIBLE)

            // Fondo: mientras suena (o está en pausa), el logo de la emisora muy difuminado.
            val active = current != null && (s.playing || s.lag.pausedSince != null)
            val (bw, bh) = if (layout == WidgetLayout.CARD) 300 to 300 else 400 to 200
            if (active) v.setImageViewBitmap(R.id.glow, blurred(current!!, s.logos[current.id], bw, bh))
            else v.setImageViewResource(R.id.glow, android.R.color.transparent)

            // «Ir al directo»: siempre a mano; atenuado cuando ya se está en directo.
            if (layout != WidgetLayout.PLAYER) {
                v.setOnClickPendingIntent(R.id.btn_live, broadcast(context, 5, ACTION_LIVE, null))
                v.setFloat(R.id.btn_live, "setAlpha", if (s.lag.isBehind) 1f else 0.35f)
            }
            v.setImageViewBitmap(R.id.now_logo, if (current != null) tile(current, s.logos[current.id], false, false) else brandTile(context))

            v.setImageViewResource(R.id.btn_toggle, if (s.playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            v.setContentDescription(R.id.btn_toggle, if (s.playing) "Pausar" else "Reproducir")
            v.setOnClickPendingIntent(R.id.btn_toggle, broadcast(context, 1, ACTION_TOGGLE, null))

            when (layout) {
                WidgetLayout.BAR -> v.setOnClickPendingIntent(R.id.btn_next, broadcast(context, 2, ACTION_NEXT, null))
                // En la tarjeta pequeña no cabe todo: «Ir al directo» solo cuando hace falta.
                WidgetLayout.CARD -> v.setViewVisibility(R.id.btn_live, if (s.lag.isBehind) View.VISIBLE else View.GONE)
                WidgetLayout.PLAYER -> {
                    when {
                        s.lag.isBehind -> {
                            v.setViewVisibility(R.id.live, View.VISIBLE)
                            v.setTextViewText(
                                R.id.live_text,
                                if (s.lag.pausedSince != null) "IR AL DIRECTO ⏭" else "−${formatLag(s.lag.ms())} · IR AL DIRECTO ⏭",
                            )
                            v.setOnClickPendingIntent(R.id.live, broadcast(context, 5, ACTION_LIVE, null))
                        }
                        s.playing -> {
                            v.setViewVisibility(R.id.live, View.VISIBLE)
                            v.setTextViewText(R.id.live_text, "EN DIRECTO")
                            v.setOnClickPendingIntent(R.id.live, openApp)
                        }
                        else -> v.setViewVisibility(R.id.live, View.GONE)
                    }
                    v.setOnClickPendingIntent(R.id.btn_prev, broadcast(context, 3, ACTION_PREV, null))
                    v.setOnClickPendingIntent(R.id.btn_next, broadcast(context, 2, ACTION_NEXT, null))
                    v.setOnClickPendingIntent(R.id.btn_stop, broadcast(context, 4, ACTION_STOP, null))
                }
                WidgetLayout.FAVORITES, WidgetLayout.FAVORITES_TALL -> {
                    v.setOnClickPendingIntent(R.id.btn_stop, broadcast(context, 4, ACTION_STOP, null))
                    // Si solo cabe una fila, la segunda ni se dibuja (antes se veía cortada).
                    val shown = layout.favoriteRows * 4
                    v.setViewVisibility(R.id.fav_row2, if (layout.favoriteRows >= 2) View.VISIBLE else View.GONE)
                    CELLS.forEachIndexed { i, cell ->
                        val st = s.favorites.getOrNull(i)?.takeIf { i < shown }
                        if (st == null) {
                            v.setViewVisibility(cell, View.INVISIBLE)
                            return@forEachIndexed
                        }
                        val isCurrent = st.id == current?.id && NowPlaying.stationId == st.id
                        v.setViewVisibility(cell, View.VISIBLE)
                        v.setImageViewBitmap(FAVS[i], tile(st, s.logos[st.id], isCurrent, isCurrent && s.playing))
                        v.setTextViewText(NAMES[i], st.name)
                        v.setTextColor(NAMES[i], if (isCurrent) Color.WHITE else 0xFFD6D9E0.toInt())
                        v.setContentDescription(cell, st.name)
                        v.setOnClickPendingIntent(cell, broadcast(context, 10 + i, ACTION_PLAY, st.id))
                    }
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

        private suspend fun logo(context: Context, st: Station): Bitmap? {
            logos[st.id]?.let { return it }
            val url = st.favicon?.takeIf { it.isNotBlank() && it !in failed } ?: return null
            val req = ImageRequest.Builder(context).data(url).allowHardware(false).size(160).build()
            val bmp = (context.imageLoader.execute(req) as? SuccessResult)?.drawable?.toBitmap()
            if (bmp == null) failed += url else logos[st.id] = bmp
            return bmp
        }

        /** Los mismos colores que la app usa para las emisoras sin logo. */
        private fun initialsColors(name: String): Pair<Int, Int> {
            val hue = (name.hashCode().absoluteValue % 360).toFloat()
            return Color.HSVToColor(floatArrayOf(hue, 0.55f, 0.95f)) to
                Color.HSVToColor(floatArrayOf((hue + 40f) % 360f, 0.7f, 0.7f))
        }

        /**
         * Miniatura de la emisora como en la app: su logo sobre su propio color, o sus iniciales
         * sobre un degradado. La que suena lleva un borde rojo y, si está sonando, unas barritas.
         */
        fun tile(st: Station, logo: Bitmap?, highlighted: Boolean, playing: Boolean): Bitmap {
            val size = 168
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val ring = if (highlighted) 14f else 0f
            val rect = RectF(ring, ring, size - ring, size - ring)
            val r = rect.width() * 0.26f
            if (logo != null) {
                paint.color = runCatching { Artwork.edgeColor(logo) }.getOrDefault(Color.WHITE)
                canvas.drawRoundRect(rect, r, r, paint)
                val inset = rect.width() * 0.1f
                val box = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
                val scale = minOf(box.width() / logo.width, box.height() / logo.height)
                val w = logo.width * scale
                val h = logo.height * scale
                canvas.drawBitmap(
                    logo, null,
                    RectF(box.centerX() - w / 2, box.centerY() - h / 2, box.centerX() + w / 2, box.centerY() + h / 2),
                    paint,
                )
            } else {
                val (c1, c2) = initialsColors(st.name)
                paint.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, c1, c2, Shader.TileMode.CLAMP)
                canvas.drawRoundRect(rect, r, r, paint)
                paint.shader = null
                paint.color = Color.WHITE
                paint.textSize = rect.width() * 0.34f
                paint.textAlign = Paint.Align.CENTER
                paint.isFakeBoldText = true
                val letters = st.name.split(' ', '-', '.').filter { it.isNotBlank() }.take(2)
                    .joinToString("") { it.first().uppercase() }.ifBlank { "R" }
                canvas.drawText(letters, rect.centerX(), rect.centerY() - (paint.descent() + paint.ascent()) / 2, paint)
            }
            if (highlighted) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 7f
                paint.color = ACCENT
                val o = RectF(3.5f, 3.5f, size - 3.5f, size - 3.5f)
                canvas.drawRoundRect(o, r + 10f, r + 10f, paint)
                paint.style = Paint.Style.FILL
            }
            if (playing) {
                // Barritas de música abajo a la derecha, sobre un círculo para que se vean en cualquier logo.
                val cx = rect.right - 26f
                val cy = rect.bottom - 26f
                paint.color = 0xCC000000.toInt()
                canvas.drawCircle(cx, cy, 20f, paint)
                paint.color = Color.WHITE
                val heights = floatArrayOf(12f, 22f, 16f)
                heights.forEachIndexed { i, h ->
                    val x = cx - 10f + i * 8f
                    canvas.drawRoundRect(RectF(x - 2.5f, cy + 11f - h, x + 2.5f, cy + 11f), 2f, 2f, paint)
                }
            }
            return out
        }

        /** Sin emisora: el logo de la app. */
        private fun brandTile(context: Context): Bitmap =
            context.getDrawable(R.mipmap.ic_launcher)!!.toBitmap(168, 168)

        /**
         * Fondo con el logo de la emisora muy difuminado: lo que importa es su color. Se reduce
         * a unos pocos píxeles y se vuelve a ampliar suavizando, y se oscurece para que el texto se lea.
         */
        fun blurred(st: Station, logo: Bitmap?, w: Int, h: Int): Bitmap {
            val src = tile(st, logo, false, false)
            var b = Bitmap.createScaledBitmap(src, 3, 3, true)
            b = Bitmap.createScaledBitmap(b, 12, 12, true)
            b = Bitmap.createScaledBitmap(b, 48, 48, true)
            val out = Bitmap.createScaledBitmap(b, w, h, true).copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(out)
            canvas.drawColor(0x8C0E0F13.toInt()) // velo oscuro del estilo de la app
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = LinearGradient(0f, 0f, w * 0.9f, 0f, 0x00000000, 0x55000000, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            return out
        }

        /** Fondo con un resplandor del color de la emisora, que se va apagando hacia la derecha. */
        fun glow(accent: Int, w: Int, h: Int, cx: Float, cy: Float): Bitmap {
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawColor(BG)
            val color = ColorUtils.setAlphaComponent(accent, 150)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = RadialGradient(
                w * cx, h * cy, maxOf(w, h) * 0.62f,
                intArrayOf(color, ColorUtils.setAlphaComponent(accent, 40), Color.TRANSPARENT),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            return out
        }
    }
}

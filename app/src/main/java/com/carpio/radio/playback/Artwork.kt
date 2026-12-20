package com.carpio.radio.playback

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.carpio.radio.data.Station
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.sqrt

/**
 * Imagen que se entrega a Android para la notificación y la pantalla de bloqueo:
 * el logo de la emisora sobre su propio color. Android saca de ella el tono del reproductor,
 * así que el recuadro queda ligeramente teñido con el color de la emisora.
 * Además funciona con logos en SVG o ICO, que el sistema no sabe mostrar.
 */
object Artwork {
    private val cache = ConcurrentHashMap<String, ByteArray>()

    fun cached(stationId: String): ByteArray? = cache[stationId]

    suspend fun make(context: Context, station: Station): ByteArray? {
        cache[station.id]?.let { return it }
        val url = station.favicon ?: return null
        val request = ImageRequest.Builder(context).data(url).allowHardware(false).size(384).build()
        val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
        val bytes = withContext(Dispatchers.Default) {
            runCatching { compose(result.drawable.toBitmap()) }.getOrNull()
        } ?: return null
        cache[station.id] = bytes
        return bytes
    }

    private fun compose(source: Bitmap): ByteArray {
        val logo = if (source.config == Bitmap.Config.HARDWARE) source.copy(Bitmap.Config.ARGB_8888, false) else source
        val edge = edgeColor(logo)
        val accent = accentColor(logo) ?: edge
        val size = 512
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val sameTone = distance(edge, accent) < 70
        val area: RectF
        if (sameTone) {
            // Logo a sangre (p. ej. fondo naranja): se rellena con su propio color.
            canvas.drawColor(edge)
            area = RectF(64f, 64f, size - 64f, size - 64f)
        } else {
            // Logo sobre fondo claro: tarjeta con su fondo encima del color de la emisora.
            canvas.drawColor(accent)
            paint.color = edge
            canvas.drawRoundRect(RectF(52f, 52f, size - 52f, size - 52f), 76f, 76f, paint)
            area = RectF(96f, 96f, size - 96f, size - 96f)
        }
        val scale = minOf(area.width() / logo.width, area.height() / logo.height)
        val w = logo.width * scale
        val h = logo.height * scale
        val dst = RectF(area.centerX() - w / 2, area.centerY() - h / 2, area.centerX() + w / 2, area.centerY() + h / 2)
        canvas.drawBitmap(logo, null, dst, paint)

        // Android 13 y posteriores usan la imagen como fondo de la pantalla de bloqueo:
        // ahí va el color del logo muy difuminado, sin el logo encima.
        val final = if (Build.VERSION.SDK_INT >= 33) blur(out, size) else out
        return ByteArrayOutputStream().use { stream ->
            final.compress(Bitmap.CompressFormat.PNG, 100, stream)
            stream.toByteArray()
        }
    }

    private fun blur(src: Bitmap, size: Int): Bitmap {
        var b = Bitmap.createScaledBitmap(src, 3, 3, true)
        b = Bitmap.createScaledBitmap(b, 12, 12, true)
        b = Bitmap.createScaledBitmap(b, 48, 48, true)
        return Bitmap.createScaledBitmap(b, size, size, true)
    }

    /** Media de los píxeles del borde del logo (los transparentes cuentan como blanco). */
    fun edgeColor(bmp: Bitmap): Int {
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        val w = bmp.width; val h = bmp.height
        fun add(x: Int, y: Int) {
            val p = bmp.getPixel(x, y)
            val f = Color.alpha(p) / 255f
            r += (Color.red(p) * f + 255 * (1 - f)).toLong()
            g += (Color.green(p) * f + 255 * (1 - f)).toLong()
            b += (Color.blue(p) * f + 255 * (1 - f)).toLong()
            n++
        }
        val step = maxOf(1, minOf(w, h) / 24)
        for (x in 0 until w step step) { add(x, 0); add(x, h - 1) }
        for (y in 0 until h step step) { add(0, y); add(w - 1, y) }
        return Color.rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
    }

    /** Color principal del logo (el más vivo), o null si es todo gris. */
    fun accentColor(bmp: Bitmap): Int? {
        val palette = Palette.from(bmp).maximumColorCount(16).generate()
        return (palette.vibrantSwatch ?: palette.darkVibrantSwatch ?: palette.dominantSwatch)?.rgb
    }

    private fun distance(a: Int, b: Int): Double {
        val dr = (Color.red(a) - Color.red(b)).toDouble()
        val dg = (Color.green(a) - Color.green(b)).toDouble()
        val db = (Color.blue(a) - Color.blue(b)).toDouble()
        return sqrt(dr * dr + dg * dg + db * db)
    }
}

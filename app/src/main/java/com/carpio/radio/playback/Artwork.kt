package com.carpio.radio.playback

import android.content.Context
import android.graphics.Bitmap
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

    internal fun compose(source: Bitmap): ByteArray = encode(composeBitmap(source))

    /**
     * Fondo: el color de la emisora muy difuminado. Encima, nítido y centrado, el logo
     * sobre una tarjeta redondeada de su propio color de fondo.
     */
    internal fun composeBitmap(source: Bitmap): Bitmap {
        val logo = if (source.config == Bitmap.Config.HARDWARE) source.copy(Bitmap.Config.ARGB_8888, false) else source
        val edge = edgeColor(logo)
        val accent = accentColor(logo) ?: edge
        val size = 512
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // 1) Color de fondo: los colores del logo fundidos en un degradado suave.
        // Si el logo es todo de un color, el fondo va algo más oscuro para que se vea la tarjeta.
        val main = if (distance(edge, accent) < 70) androidx.core.graphics.ColorUtils.blendARGB(edge, Color.BLACK, 0.3f) else accent
        val light = androidx.core.graphics.ColorUtils.blendARGB(main, edge, 0.35f)
        val dark = androidx.core.graphics.ColorUtils.blendARGB(main, Color.BLACK, 0.45f)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(main)
        paint.shader = android.graphics.RadialGradient(
            size * 0.5f, size * 0.42f, size * 0.85f,
            intArrayOf(light, main, dark), floatArrayOf(0f, 0.5f, 1f), android.graphics.Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
        paint.shader = null

        // 2) Tarjeta nítida con el logo.
        val inset = size * 0.17f
        val card = RectF(inset, inset, size - inset, size - inset)
        val radius = card.width() * 0.2f
        paint.color = 0x59000000
        canvas.drawRoundRect(RectF(card.left, card.top + 10f, card.right, card.bottom + 10f), radius, radius, paint)
        paint.color = edge
        canvas.drawRoundRect(card, radius, radius, paint)
        val pad = card.width() * 0.12f
        canvas.drawBitmap(logo, null, fit(logo, RectF(card.left + pad, card.top + pad, card.right - pad, card.bottom - pad)), paint)
        return out
    }

    private fun fit(bmp: Bitmap, area: RectF): RectF {
        val scale = minOf(area.width() / bmp.width, area.height() / bmp.height)
        val w = bmp.width * scale
        val h = bmp.height * scale
        return RectF(area.centerX() - w / 2, area.centerY() - h / 2, area.centerX() + w / 2, area.centerY() + h / 2)
    }

    private fun encode(bmp: Bitmap): ByteArray =
        ByteArrayOutputStream().use { stream ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, stream)
            stream.toByteArray()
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

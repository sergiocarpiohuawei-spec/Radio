package com.carpio.radio.ui

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import com.carpio.radio.playback.Artwork
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Colores sacados del logo de una emisora. */
data class LogoColors(
    /** Color de fondo del propio logo (el de sus bordes), para rellenar la miniatura. */
    val background: Color,
    /** Color principal del logo, para teñir el reproductor. */
    val accent: Color,
) {
    val onAccent: Color get() = if (accent.luminance() > 0.5f) Color(0xFF1B1B1F) else Color.White
}

private val cache = ConcurrentHashMap<String, LogoColors>()

@Composable
fun rememberLogoColors(url: String?): LogoColors? {
    if (url.isNullOrBlank()) return null
    val context = LocalContext.current
    var colors by remember(url) { mutableStateOf(cache[url]) }
    LaunchedEffect(url) {
        if (colors != null) return@LaunchedEffect
        val request = ImageRequest.Builder(context).data(url).allowHardware(false).size(160).build()
        val result = context.imageLoader.execute(request) as? SuccessResult ?: return@LaunchedEffect
        val computed = withContext(Dispatchers.Default) {
            runCatching { extract(result.drawable.toBitmap()) }.getOrNull()
        } ?: return@LaunchedEffect
        cache[url] = computed
        colors = computed
    }
    return colors
}

private fun extract(bitmap: Bitmap): LogoColors {
    val bmp = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
    val edge = Artwork.edgeColor(bmp)
    return LogoColors(Color(edge), Color(Artwork.accentColor(bmp) ?: edge))
}

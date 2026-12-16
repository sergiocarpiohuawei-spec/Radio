package com.carpio.radio.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.mediarouter.app.MediaRouteButton
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.fillMaxWidth
import com.carpio.radio.ui.theme.Accent
import com.carpio.radio.R
import com.carpio.radio.data.Station
import com.google.android.gms.cast.framework.CastButtonFactory
import kotlin.math.absoluteValue

/** Logo de la app (radio roja sobre negro, como el de CarpioTV). */
@Composable
fun BrandMark(size: Dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.ic_brand),
        contentDescription = "CarpioFM",
        modifier = modifier.size(size).clip(RoundedCornerShape(size * 0.22f)),
    )
}

/** Logo + "Carpio" en blanco y "FM" en rojo, igual que la marca de CarpioTV. */
@Composable
fun AppBrand(showName: Boolean = true, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        BrandMark(32.dp)
        if (showName) {
            Text(" Carpio", fontWeight = FontWeight.Bold, color = Color.White)
            Text("FM", fontWeight = FontWeight.Bold, color = Accent)
        }
    }
}

/** Línea roja de 3 dp que separa la barra superior del contenido (como en CarpioTV). */
@Composable
fun TopDivider() {
    Box(Modifier.fillMaxWidth().height(3.dp).background(Accent))
}

/** Logo de una emisora; si no tiene o no carga, recuadro de color con iniciales. */
@Composable
fun StationLogo(station: Station, size: Dp, shape: Shape = RoundedCornerShape(size * 0.24f), modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(shape)) {
        if (station.favicon.isNullOrBlank()) {
            Initials(station.name)
        } else {
            SubcomposeAsyncImage(
                model = station.favicon,
                contentDescription = station.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
                loading = { Initials(station.name) },
                error = { Initials(station.name) },
                success = {
                    val bg = rememberLogoColors(station.favicon)?.background ?: Color.White
                    this.SubcomposeAsyncImageContent(
                        Modifier.fillMaxSize().background(bg).padding(size * 0.08f)
                    )
                },
            )
        }
    }
}

@Composable
private fun Initials(name: String) {
    val hue = (name.hashCode().absoluteValue % 360).toFloat()
    val c1 = Color.hsv(hue, 0.55f, 0.95f)
    val c2 = Color.hsv((hue + 40f) % 360f, 0.7f, 0.7f)
    val letters = name.split(' ', '-', '.').filter { it.isNotBlank() }.take(2)
        .joinToString("") { it.first().uppercase() }.ifBlank { "R" }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(c1, c2))),
        contentAlignment = Alignment.Center,
    ) {
        val side = minOf(maxWidth, maxHeight)
        Text(
            letters, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1,
            fontSize = with(LocalDensity.current) { (side * 0.34f).toSp() },
        )
    }
}

/** Botón estándar de Chromecast; se oculta si el móvil no tiene Google Play Services. */
@Composable
fun CastButton(modifier: Modifier = Modifier) {
    if (LocalInspectionMode.current) {
        androidx.compose.material3.IconButton(onClick = {}, modifier = modifier) {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Cast, "Enviar")
        }
        return
    }
    AndroidView(
        modifier = modifier.size(48.dp),
        factory = { ctx ->
            val themed = android.view.ContextThemeWrapper(ctx, R.style.Theme_RadioCarpio_Cast)
            runCatching {
                MediaRouteButton(themed).also { btn ->
                    CastButtonFactory.setUpMediaRouteButton(ctx.applicationContext, btn)
                } as android.view.View
            }.getOrElse { android.view.View(ctx).apply { visibility = android.view.View.GONE } }
        },
    )
}

/** Barras animadas que indican la emisora que está sonando. */
@Composable
fun Equalizer(color: Color, modifier: Modifier = Modifier, animate: Boolean = true) {
    val t = rememberInfiniteTransition(label = "eq")
    val heights = listOf(0, 180, 360).map { delayMs ->
        val v by t.animateFloat(
            initialValue = 0.3f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(420, delayMillis = delayMs), RepeatMode.Reverse),
            label = "bar",
        )
        if (animate) v else 0.5f
    }
    Row(modifier.height(14.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        heights.forEach { h ->
            Box(
                Modifier.width(3.dp).fillMaxHeight(h)
                    .clip(RoundedCornerShape(2.dp)).background(color)
            )
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.titleMedium,
        modifier = modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    )
}

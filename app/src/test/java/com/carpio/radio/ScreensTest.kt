package com.carpio.radio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import com.carpio.radio.widget.RadioWidget
import com.carpio.radio.data.Presets
import com.carpio.radio.data.Station
import com.carpio.radio.ui.BrandMark
import com.carpio.radio.ui.CastButton
import com.carpio.radio.ui.PlayerUi
import com.carpio.radio.ui.screens.ExploreScreen
import com.carpio.radio.ui.screens.FavoritesScreen
import com.carpio.radio.ui.screens.MiniPlayer
import com.carpio.radio.ui.screens.PlayerContent
import com.carpio.radio.ui.screens.SettingsScreen
import com.carpio.radio.ui.theme.RadioTheme
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.carpio.radio.data.Song
import com.carpio.radio.ui.screens.SongsScreen
import org.junit.Rule
import org.junit.Test

class ScreensTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, maxPercentDifference = 1.0)

    private val favs = Presets.all
    private val playing = PlayerUi(station = favs[0], isPlaying = true, nowPlaying = "Hoy por hoy", hasNext = true, hasPrevious = true)
    private val catalog = listOf(
        Station("rb:1", "Cadena SER Radio Madrid", listOf("https://a"), tags = listOf("news", "talk"), zone = "Madrid", votes = 900),
        Station("rb:2", "Los 40 Dance", listOf("https://b"), tags = listOf("dance", "electronic"), zone = null, votes = 800),
        Station("rb:3", "Radio Marca Barcelona", listOf("http://c"), tags = listOf("deportes"), zone = "Cataluña", votes = 700),
        Station("rb:4", "Cope Sevilla", listOf("http://d"), tags = listOf("noticias"), zone = "Andalucía", votes = 600),
        Station("rb:5", "Onda Cero Gijón", listOf("https://e"), tags = listOf("news"), zone = "Asturias", votes = 500, ok = false),
        Station("rb:6", "Rock FM", listOf("https://f"), tags = listOf("rock"), zone = "Madrid", votes = 400),
        Station("rb:7", "Radio Clásica", listOf("https://g"), tags = listOf("classical"), zone = "Madrid", votes = 300),
    )

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Chrome(tab: Int, content: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit) {
        Scaffold(
            topBar = {
                Column {
                TopAppBar(
                    title = {
                        Column(Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Max).padding(start = 8.dp)) {
                            com.carpio.radio.ui.AppBrand()
                            Text("v0.8", Modifier.align(Alignment.End), style = MaterialTheme.typography.bodySmall,
                                color = androidx.compose.ui.graphics.Color.Gray, fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp))
                        }
                    },
                    actions = {
                        CastButton()
                        IconButton(onClick = {}) { Icon(Icons.Rounded.Settings, null) }
                    },
                )
                com.carpio.radio.ui.TopDivider()
                }
            },
            bottomBar = {
                Column {
                    MiniPlayer(playing, {}, {})
                    NavigationBar {
                        NavigationBarItem(tab == 0, {}, { Icon(Icons.Rounded.Favorite, null) }, label = { Text("Favoritas") })
                        NavigationBarItem(tab == 1, {}, { Icon(Icons.Rounded.Explore, null) }, label = { Text("Explorar") })
                    }
                }
            },
            content = content,
        )
    }

    private fun favorites(dark: Boolean) {
        if (dark) paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_6.copy(nightMode = NightMode.NIGHT))
        paparazzi.snapshot {
            RadioTheme {
                Chrome(0) { p ->
                    FavoritesScreen(favs, favs[0].id, true, false, {}, {}, {}, { _, _ -> }, {}, {}, p)
                }
            }
        }
    }

    @Test fun favoritesLight() = favorites(false)
    @Test fun favoritesDark() = favorites(true)

    @Test fun explore() = paparazzi.snapshot {
        RadioTheme {
            Chrome(1) { p ->
                ExploreScreen(catalog, listOf("Madrid", "Andalucía"), favs.take(5), setOf("rb:6"), false, null, "rb:1", {}, {}, {}, p)
            }
        }
    }

    @Test fun player() = paparazzi.snapshot {
        RadioTheme {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.padding(top = 48.dp)) {
                    PlayerContent(playing, true, "Salón", System.currentTimeMillis() + 25 * 60_000L, {}, {}, {}, {}, {})
                }
            }
        }
    }

    @Test fun playerBehind() {
        com.carpio.radio.playback.TimeShift.lag.value = com.carpio.radio.playback.Lag(168_000)
        try {
            paparazzi.snapshot {
                RadioTheme {
                    Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.padding(top = 48.dp)) {
                            PlayerContent(
                                playing, true, null, null, {}, {}, {}, {}, {},
                                shift = com.carpio.radio.playback.ShiftInfo(168_000, 20_000, 540_000, true),
                            )
                            Spacer(Modifier.height(24.dp))
                            MiniPlayer(playing, {}, {}, shift = com.carpio.radio.playback.ShiftInfo(168_000, 20_000, 540_000, true))
                        }
                    }
                }
            }
        } finally {
            com.carpio.radio.playback.TimeShift.lag.value = com.carpio.radio.playback.Lag()
        }
    }

    @Test fun notFound() = paparazzi.snapshot {
        RadioTheme {
            Surface(Modifier.fillMaxSize()) {
                com.carpio.radio.ui.screens.RadioNotFoundDialog(favs[4], {}, {}, {})
            }
        }
    }

    @Test fun settings() = paparazzi.snapshot {
        RadioTheme {
            // En las pruebas no hay actividad: un registro vacío para pedir permisos.
            val owner = object : androidx.activity.result.ActivityResultRegistryOwner {
                override val activityResultRegistry = object : androidx.activity.result.ActivityResultRegistry() {
                    override fun <I, O> onLaunch(
                        requestCode: Int,
                        contract: androidx.activity.result.contract.ActivityResultContract<I, O>,
                        input: I,
                        options: androidx.core.app.ActivityOptionsCompat?,
                    ) = Unit
                }
            }
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.activity.compose.LocalActivityResultRegistryOwner provides owner,
            ) {
                Surface(Modifier.fillMaxSize()) {
                    SettingsScreen(1767, false, {}, {}, {}, {},
                        androidx.compose.foundation.layout.PaddingValues(top = 32.dp))
                }
            }
        }
    }

    @Test fun songs() = paparazzi.snapshot {
        val now = 1_766_000_000_000L
        RadioTheme {
            Surface(Modifier.fillMaxSize()) {
                SongsScreen(
                    songs = listOf(
                        Song("DUA LIPA - HOUDINI", "preset:los40", "LOS40", now - 5 * 60_000),
                        Song("Aitana - Las Babys", "preset:los40", "LOS40", now - 9 * 60_000),
                        Song("ESTOPA - LA RAJA DE TU FALDA", "preset:cadena100", "Cadena 100", now - 40 * 60_000),
                        Song("Queen - Don't Stop Me Now", "preset:rockfm", "Rock FM", now - 26 * 3_600_000),
                    ),
                    onRemove = {},
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 24.dp),
                    now = now,
                )
            }
        }
    }

    @Test fun widget() {
        val ctx = paparazzi.context
        val d = ctx.resources.displayMetrics.density
        fun px(dp: Int) = (dp * d).toInt()
        val column = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(px(16), px(16), px(16), px(16))
            setBackgroundColor(0xFF34405A.toInt())
        }
        val los40 = favs.first { it.name == "LOS40" }
        fun add(layout: Int, w: Int, h: Int, fill: (android.view.View) -> Unit) {
            val v = LayoutInflater.from(ctx).inflate(layout, column, false)
            v.layoutParams = android.widget.LinearLayout.LayoutParams(px(w), px(h)).apply { bottomMargin = px(16) }
            v.findViewById<TextView>(R.id.now_name).text = los40.name
            v.findViewById<TextView>(R.id.now_song).text = com.carpio.radio.widget.prettySong("DUA LIPA - HOUDINI")
            v.findViewById<ImageView>(R.id.now_logo).setImageBitmap(RadioWidget.tile(los40, null, false, false))
            v.findViewById<ImageView>(R.id.btn_toggle).setImageResource(R.drawable.ic_widget_pause)
            val (bw, bh) = if (layout == R.layout.widget_card) 300 to 300 else 400 to 200
            v.findViewById<ImageView>(R.id.glow).setImageBitmap(RadioWidget.blurred(los40, null, bw, bh))
            v.findViewById<ImageView>(R.id.btn_live)?.alpha = 0.35f
            fill(v)
            column.addView(v)
        }
        add(R.layout.widget_bar, 360, 64) {}
        val row = android.widget.LinearLayout(ctx)
        add(R.layout.widget_player, 360, 170) {}
        add(R.layout.widget_favs, 360, 190) { v ->
            v.findViewById<android.view.View>(R.id.fav_row2).visibility = android.view.View.GONE
            val ids = listOf(R.id.fav1, R.id.fav2, R.id.fav3, R.id.fav4, R.id.fav5, R.id.fav6, R.id.fav7, R.id.fav8)
            val names = listOf(R.id.fav1_name, R.id.fav2_name, R.id.fav3_name, R.id.fav4_name,
                R.id.fav5_name, R.id.fav6_name, R.id.fav7_name, R.id.fav8_name)
            favs.take(8).forEachIndexed { i, st ->
                val cur = st.id == los40.id
                v.findViewById<ImageView>(ids[i]).setImageBitmap(RadioWidget.tile(st, null, cur, cur))
                v.findViewById<TextView>(names[i]).text = st.name
            }
        }
        add(R.layout.widget_card, 170, 170) {}
        paparazzi.snapshot(column)
    }

    @Test fun songIsPrettified() {
        org.junit.Assert.assertEquals("Dua Lipa · Houdini", com.carpio.radio.widget.prettySong("DUA LIPA - HOUDINI"))
        org.junit.Assert.assertEquals("Aitana · Las Babys", com.carpio.radio.widget.prettySong("Aitana - Las Babys"))
        org.junit.Assert.assertEquals("Hoy por hoy", com.carpio.radio.widget.prettySong("Hoy por hoy"))
        org.junit.Assert.assertEquals(com.carpio.radio.widget.WidgetLayout.BAR, com.carpio.radio.widget.WidgetLayout.forSize(300, 60))
        org.junit.Assert.assertEquals(com.carpio.radio.widget.WidgetLayout.CARD, com.carpio.radio.widget.WidgetLayout.forSize(150, 150))
        org.junit.Assert.assertEquals(com.carpio.radio.widget.WidgetLayout.PLAYER, com.carpio.radio.widget.WidgetLayout.forSize(300, 150))
        org.junit.Assert.assertEquals(com.carpio.radio.widget.WidgetLayout.FAVORITES, com.carpio.radio.widget.WidgetLayout.forSize(300, 250))
        org.junit.Assert.assertEquals(com.carpio.radio.widget.WidgetLayout.FAVORITES_TALL, com.carpio.radio.widget.WidgetLayout.forSize(300, 320))
    }

    @Test fun artworkPreview() = paparazzi.snapshot {
        fun logo(bg: Int, fg: Int, text: String): android.graphics.Bitmap {
            val b = android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(b)
            c.drawColor(bg)
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            p.color = fg
            c.drawCircle(150f, 120f, 70f, p)
            p.textSize = 64f; p.textAlign = android.graphics.Paint.Align.CENTER; p.isFakeBoldText = true
            c.drawText(text, 150f, 270f, p)
            return b
        }
        val arts = listOf(
            com.carpio.radio.playback.Artwork.composeBitmap(logo(android.graphics.Color.WHITE, 0xFF1565C0.toInt(), "SER")),
            com.carpio.radio.playback.Artwork.composeBitmap(logo(0xFFF57C00.toInt(), android.graphics.Color.WHITE, "40")),
        )
        RadioTheme {
            Surface(Modifier.fillMaxSize()) {
                androidx.compose.foundation.layout.Column(Modifier.padding(16.dp)) {
                    Text("Imagen para notificación y pantalla de bloqueo", style = MaterialTheme.typography.titleMedium)
                    androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))
                    androidx.compose.foundation.layout.Row {
                        arts.forEach {
                            androidx.compose.foundation.Image(
                                it.asImageBitmap(), null,
                                Modifier.size(170.dp).padding(6.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)),
                            )
                        }
                    }
                    androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
                    Text("Así queda de fondo en la pantalla de bloqueo (Android 13+)", style = MaterialTheme.typography.titleMedium)
                    arts.forEachIndexed { i, art ->
                        androidx.compose.foundation.layout.Box(
                            Modifier.padding(top = 12.dp).fillMaxWidth().height(150.dp)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)),
                        ) {
                            androidx.compose.foundation.Image(
                                art.asImageBitmap(), null, Modifier.fillMaxSize(),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            )
                            androidx.compose.foundation.layout.Box(
                                Modifier.fillMaxSize().background(
                                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                                        listOf(androidx.compose.ui.graphics.Color(0xDD000000), androidx.compose.ui.graphics.Color(0x33000000)),
                                    ),
                                ),
                            )
                            androidx.compose.foundation.layout.Column(Modifier.padding(16.dp)) {
                                Text(if (i == 0) "Cadena SER" else "LOS40", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.titleMedium)
                                Text(if (i == 0) "Hoy por hoy" else "En directo", color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f))
                            }
                        }
                    }
                }
            }
        }
    }

    @Test fun outputs() = paparazzi.snapshot {
        RadioTheme {
            Surface(Modifier.fillMaxSize()) {
                androidx.compose.foundation.layout.Column(Modifier.padding(top = 32.dp)) {
                    com.carpio.radio.ui.OutputList(
                        listOf(
                            com.carpio.radio.ui.OutputOption("Este teléfono", "Altavoz del móvil", androidx.compose.material.icons.Icons.Rounded.PhoneAndroid, false) {},
                            com.carpio.radio.ui.OutputOption("HUAWEI FreeBuds Pro 3", "Auriculares conectados", androidx.compose.material.icons.Icons.Rounded.Headphones, true) {},
                            com.carpio.radio.ui.OutputOption("Salón", "Chromecast", androidx.compose.material.icons.Icons.Rounded.Cast, false) {},
                            com.carpio.radio.ui.OutputOption("Altavoces de casa", "Grupo de altavoces", androidx.compose.material.icons.Icons.Rounded.Cast, false) {},
                        ),
                        searching = false,
                    )
                }
            }
        }
    }
}

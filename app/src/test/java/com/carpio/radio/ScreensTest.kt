package com.carpio.radio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import com.carpio.radio.data.AlarmConfig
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
                    SettingsScreen(AlarmConfig(enabled = true, stationId = "preset:ser"), favs, 1767, false, {}, {}, {}, {}, {},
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
        val density = ctx.resources.displayMetrics.density
        val frame = FrameLayout(ctx).apply { setPadding((16 * density).toInt(), (16 * density).toInt(), 0, 0) }
        val w = LayoutInflater.from(ctx).inflate(R.layout.widget_radio, frame, false)
        w.layoutParams = FrameLayout.LayoutParams((340 * density).toInt(), (150 * density).toInt())
        w.findViewById<TextView>(R.id.now_name).text = "LOS40"
        w.findViewById<TextView>(R.id.now_song).text = "DUA LIPA - HOUDINI"
        fun logo() = android.graphics.drawable.LayerDrawable(
            arrayOf(ctx.getDrawable(R.drawable.ic_launcher_background), ctx.getDrawable(R.drawable.ic_launcher_foreground)),
        )
        w.findViewById<ImageView>(R.id.now_logo).setImageDrawable(logo())
        w.findViewById<ImageView>(R.id.btn_toggle).setImageResource(R.drawable.ic_widget_pause)
        listOf(R.id.fav1, R.id.fav2, R.id.fav3, R.id.fav4).forEach {
            w.findViewById<ImageView>(it).setImageDrawable(logo())
        }
        frame.addView(w)
        paparazzi.snapshot(frame)
    }
}

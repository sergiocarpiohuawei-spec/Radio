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
                TopAppBar(
                    navigationIcon = { BrandMark(36.dp, Modifier.padding(start = 12.dp, end = 4.dp)) },
                    title = {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("Radio Carpio")
                            Spacer(Modifier.width(6.dp))
                            Text("v0.1", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 3.dp))
                        }
                    },
                    actions = {
                        CastButton()
                        IconButton(onClick = {}) { Icon(Icons.Rounded.Settings, null) }
                    },
                )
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
            Surface(Modifier.fillMaxSize()) {
                SettingsScreen(AlarmConfig(enabled = true, stationId = "preset:ser"), favs, 1767, false, {}, {}, {}, {}, {},
                    androidx.compose.foundation.layout.PaddingValues(top = 32.dp))
            }
        }
    }
}

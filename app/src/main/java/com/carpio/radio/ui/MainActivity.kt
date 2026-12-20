package com.carpio.radio.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.carpio.radio.ui.theme.Accent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.activity.SystemBarStyle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.carpio.radio.alarm.AlarmScheduler
import com.carpio.radio.data.Repository
import com.carpio.radio.playback.PlaybackEvents
import com.carpio.radio.playback.SleepTimer
import com.carpio.radio.ui.screens.AddStationDialog
import com.carpio.radio.ui.screens.ExploreScreen
import com.carpio.radio.ui.screens.FavoritesScreen
import com.carpio.radio.ui.screens.MiniPlayer
import com.carpio.radio.ui.screens.PlayerSheet
import com.carpio.radio.ui.screens.RadioNotFoundDialog
import com.carpio.radio.ui.screens.SettingsScreen
import com.carpio.radio.ui.screens.SongsScreen
import com.carpio.radio.ui.screens.UpdateDialog
import com.carpio.radio.ui.screens.WhatsNewDialog
import com.carpio.radio.ui.theme.RadioTheme
import com.carpio.radio.update.Changelog
import com.carpio.radio.update.UpdateInfo
import com.carpio.radio.update.Updater
import com.google.android.gms.cast.framework.CastContext

class MainActivity : FragmentActivity() {
    private lateinit var connection: PlayerConnection

    override fun onCreate(savedInstanceState: Bundle?) {
        // Siempre oscuro, como CarpioTV: iconos claros en las barras del sistema.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        connection = PlayerConnection(this)
        // Inicia Cast pronto para que el botón encuentre los dispositivos.
        runCatching { CastContext.getSharedInstance(this) }
        setContent {
            RadioTheme {
                // Arranque: logo animado ~1 s, como en CarpioTV.
                var splash by rememberSaveable { mutableStateOf(savedInstanceState == null) }
                if (splash) Splash { splash = false } else RadioApp(connection)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        connection.connect()
    }

    override fun onStop() {
        connection.release()
        super.onStop()
    }

    /** Con Chromecast conectado, los botones de volumen controlan el altavoz. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val up = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP
        val down = event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        if ((up || down) && PlaybackEvents.casting.value) {
            val session = runCatching { CastContext.getSharedInstance(this).sessionManager.currentCastSession }.getOrNull()
            if (session != null) {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    val v = (session.volume + if (up) 0.05 else -0.05).coerceIn(0.0, 1.0)
                    runCatching { session.volume = v }
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RadioApp(connection: PlayerConnection) {
    val context = LocalContext.current
    val ui by connection.ui.collectAsState()
    val shift by connection.shift.collectAsState()
    val favorites by Repository.favorites.collectAsState()
    val recents by Repository.recents.collectAsState()
    val catalog by Repository.catalog.collectAsState()
    val loading by Repository.catalogLoading.collectAsState()
    val catalogError by Repository.catalogError.collectAsState()
    val alarm by Repository.alarm.collectAsState()
    val message by PlaybackEvents.message.collectAsState()
    val notFound by PlaybackEvents.notFound.collectAsState()
    val castDevice by PlaybackEvents.castDevice.collectAsState()
    val sleepEndAt by SleepTimer.endAt.collectAsState()

    var tab by rememberSaveable { mutableStateOf(0) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var songsPage by rememberSaveable { mutableStateOf(false) }
    val songs by Repository.songs.collectAsState()
    var clearSongs by remember { mutableStateOf(false) }
    var editMode by rememberSaveable { mutableStateOf(false) }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    var addDialog by remember { mutableStateOf(false) }
    var updateDialog by remember { mutableStateOf(false) }
    var changelogDialog by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
    val snackbar = remember { SnackbarHostState() }

    val changelog = remember { Changelog.load(context) }
    var whatsNew by remember {
        mutableStateOf(Repository.lastSeenVersion != Updater.currentVersion)
    }

    // Notificaciones (Android 13+) para los controles y el despertador.
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        // Busca actualizaciones en segundo plano al abrir la app.
        availableUpdate = runCatching { Updater.check() }.getOrNull()
    }
    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); PlaybackEvents.message.value = null }
    }

    BackHandler(enabled = settings || songsPage || editMode) {
        if (editMode) editMode = false else { settings = false; songsPage = false }
    }

    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
            TopAppBar(
                scrollBehavior = scroll,
                navigationIcon = {
                    if (settings || songsPage) IconButton(onClick = { settings = false; songsPage = false }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Atrás")
                    }
                },
                title = {
                    if (settings || songsPage) Row(verticalAlignment = Alignment.CenterVertically) {
                        AppBrand(showName = false)
                        Text("  " + if (settings) "Ajustes" else "Canciones")
                    }
                    // Como en CarpioTV: versión debajo del logo, alineada a la derecha (termina donde acaba "FM")
                    else Column(Modifier.width(IntrinsicSize.Max).padding(start = 8.dp)) {
                        AppBrand()
                        Text(
                            "v${Updater.currentVersion}", Modifier.align(Alignment.End),
                            style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                            maxLines = 1, softWrap = false, fontSize = 11.sp, lineHeight = 12.sp,
                        )
                    }
                },
                actions = {
                    if (editMode && !settings) {
                        TextButton(onClick = { editMode = false }) { Text("Hecho") }
                    } else if (songsPage) {
                        if (songs.isNotEmpty()) TextButton(onClick = { clearSongs = true }) { Text("Borrar todo") }
                    } else if (!settings) {
                        CastButton()
                        IconButton(onClick = { songsPage = true }) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, "Canciones escuchadas") }
                        IconButton(onClick = { settings = true }) { Icon(Icons.Rounded.Settings, "Ajustes") }
                    }
                },
            )
            TopDivider()
            }
        },
        floatingActionButton = {
            if (!settings && !songsPage && tab == 1) ExtendedFloatingActionButton(
                onClick = { addDialog = true },
                icon = { Icon(Icons.Rounded.Add, null) },
                text = { Text("Añadir") },
            )
        },
        bottomBar = {
            if (!settings && !songsPage) Column {
                MiniPlayer(ui, onOpen = { playerOpen = true }, onToggle = connection::togglePlay, shift = shift, onGoLive = connection::goLive, onStop = connection::stop)
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0, onClick = { tab = 0 },
                        icon = { Icon(Icons.Rounded.Favorite, null) }, label = { Text("Favoritas") },
                    )
                    NavigationBarItem(
                        selected = tab == 1, onClick = { tab = 1; editMode = false },
                        icon = { Icon(Icons.Rounded.Explore, null) }, label = { Text("Explorar") },
                    )
                }
            }
        },
    ) { padding ->
        if (settings) {
            SettingsScreen(
                alarm = alarm,
                favorites = favorites,
                catalogSize = catalog.size,
                catalogLoading = loading,
                onAlarmChange = {
                    Repository.setAlarm(it)
                    AlarmScheduler.schedule(context, it)
                },
                onCheckUpdates = { updateDialog = true },
                onShowChangelog = { changelogDialog = true },
                onRestorePresets = Repository::restorePresets,
                onRefreshCatalog = { Repository.refreshCatalog(force = true) },
                contentPadding = padding,
            )
        } else if (songsPage) {
            SongsScreen(songs = songs, onRemove = Repository::removeSong, contentPadding = padding)
        } else Crossfade(targetState = tab, label = "tabs") { t ->
            when (t) {
                0 -> FavoritesScreen(
                    favorites = favorites,
                    playingId = ui.station?.id,
                    isPlaying = ui.isPlaying,
                    editMode = editMode,
                    onEditMode = { editMode = it },
                    onPlay = { connection.play(it, favorites) },
                    onRemove = { Repository.removeFavorite(it.id) },
                    onMove = Repository::moveFavorite,
                    onExplore = { tab = 1 },
                    header = {
                        AnimatedVisibility(availableUpdate != null) {
                            UpdateBanner(availableUpdate?.version.orEmpty()) { updateDialog = true }
                        }
                        if (editMode) Text(
                            "Arrastra para ordenar · toca ✕ para quitar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    },
                    contentPadding = padding,
                )
                else -> ExploreScreen(
                    catalog = catalog,
                    zones = remember(catalog) { Repository.zones },
                    recents = recents,
                    favoriteIds = favorites.map { it.id }.toSet(),
                    loading = loading,
                    error = catalogError,
                    playingId = ui.station?.id,
                    onRetry = { Repository.refreshCatalog(force = true) },
                    onPlay = { st ->
                        connection.play(st, if (Repository.isFavorite(st.id)) favorites else emptyList())
                    },
                    onToggleFavorite = Repository::toggleFavorite,
                    contentPadding = padding,
                )
            }
        }
    }

    if (clearSongs) AlertDialog(
        onDismissRequest = { clearSongs = false },
        title = { Text("¿Borrar todas las canciones?") },
        text = { Text("Se vaciará la lista de canciones escuchadas.") },
        confirmButton = { TextButton(onClick = { Repository.clearSongs(); clearSongs = false }) { Text("Borrar") } },
        dismissButton = { TextButton(onClick = { clearSongs = false }) { Text("Cancelar") } },
    )

    if (playerOpen && ui.station != null) PlayerSheet(
        ui = ui,
        isFavorite = favorites.any { it.id == ui.station?.id },
        castDevice = castDevice,
        sleepEndAt = sleepEndAt,
        onDismiss = { playerOpen = false },
        onToggle = connection::togglePlay,
        onNext = { connection.next() },
        onPrevious = { connection.previous() },
        onToggleFavorite = { ui.station?.let(Repository::toggleFavorite) },
        onSleep = { m -> if (m == null) SleepTimer.cancel() else SleepTimer.start(m) },
        onGoLive = connection::goLive,
        onStop = { connection.stop(); playerOpen = false },
        shift = shift,
        onSeekBehind = connection::seekBehind,
    )
    if (addDialog) AddStationDialog(
        onDismiss = { addDialog = false },
        onSave = { name, url ->
            val st = Repository.addManual(name, url)
            addDialog = false
            connection.play(st, Repository.favorites.value)
        },
    )
    notFound?.let { st ->
        RadioNotFoundDialog(
            station = st,
            onRetry = {
                PlaybackEvents.notFound.value = null
                connection.play(st, if (Repository.isFavorite(st.id)) Repository.favorites.value else emptyList())
            },
            onSearchOther = {
                PlaybackEvents.notFound.value = null
                settings = false
                playerOpen = false
                tab = 1
            },
            onDismiss = { PlaybackEvents.notFound.value = null },
        )
    }
    if (updateDialog) UpdateDialog(availableUpdate) { updateDialog = false }
    if (whatsNew) {
        val current = changelog.filter { it.version == Updater.currentVersion }
        if (current.isNotEmpty()) WhatsNewDialog(current) {
            whatsNew = false
            Repository.setLastSeenVersion(Updater.currentVersion)
        } else {
            whatsNew = false
            Repository.setLastSeenVersion(Updater.currentVersion)
        }
    }
    if (changelogDialog && changelog.isNotEmpty()) WhatsNewDialog(changelog) { changelogDialog = false }
}

@Composable
private fun UpdateBanner(version: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.SystemUpdate, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Versión $version disponible", style = MaterialTheme.typography.titleSmall)
                Text("Toca para ver las novedades e instalar", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Splash(done: () -> Unit) {
    val scale = remember { Animatable(0.6f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { alpha.animateTo(1f, tween(450)) }
        scale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 300f))
        delay(450)
        alpha.animateTo(0f, tween(220))
        done()
    }
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Column(
            Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value; this.alpha = alpha.value },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BrandMark(110.dp, Modifier.shadow(40.dp, RoundedCornerShape(26.dp), spotColor = Accent))
            Text(
                "CARPIOFM", Modifier.padding(top = 16.dp), color = Color.White,
                fontSize = 20.sp, letterSpacing = 4.sp, fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

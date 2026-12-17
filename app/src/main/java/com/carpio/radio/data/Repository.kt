package com.carpio.radio.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class AlarmConfig(
    val enabled: Boolean = false,
    val hour: Int = 7,
    val minute: Int = 30,
    /** Días de la semana con Calendar.MONDAY..Calendar.SUNDAY; vacío = solo una vez. */
    val days: Set<Int> = setOf(2, 3, 4, 5, 6),
    val stationId: String? = null,
)

/** Ajustes de sonido. */
@Serializable
data class SoundPrefs(
    /** Todas las emisoras al mismo volumen. */
    val leveler: Boolean = true,
    /** Empezar a sonar al conectar auriculares o el coche por Bluetooth. */
    val bluetoothAutoPlay: Boolean = false,
)

/** Canción que sonó en una emisora (según el título que envía la propia emisora). */
@Serializable
data class Song(
    val title: String,
    val stationId: String,
    val stationName: String,
    val time: Long,
) {
    /** "ARTISTA - TÍTULO" → par (artista, título); si no, null. */
    val parts: Pair<String, String>?
        get() = splitSong(title)
}

/** Las emisoras envían "Artista - Canción"; lo demás (programas, anuncios) no se guarda. */
fun splitSong(raw: String?): Pair<String, String>? {
    val t = raw?.trim() ?: return null
    val i = t.indexOf(" - ")
    if (i <= 0) return null
    val artist = t.substring(0, i).trim()
    val song = t.substring(i + 3).trim()
    if (artist.length < 2 || song.length < 2) return null
    if (!artist.any { it.isLetter() } || !song.any { it.isLetter() }) return null
    return artist to song
}

@Serializable
private data class Saved(
    val favorites: List<Station> = Presets.all,
    val recents: List<Station> = emptyList(),
    val alarm: AlarmConfig = AlarmConfig(),
    val lastSeenVersion: String? = null,
    val songs: List<Song> = emptyList(),
    val sound: SoundPrefs = SoundPrefs(),
)

@Serializable
private data class SavedCatalog(val updatedAt: Long = 0, val stations: List<Station> = emptyList())

/** Estado de la app en memoria + guardado en disco. Un único proceso, así que basta un singleton. */
object Repository {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var stateFile: File
    private lateinit var catalogFile: File

    private val _favorites = MutableStateFlow<List<Station>>(emptyList())
    val favorites: StateFlow<List<Station>> = _favorites.asStateFlow()

    private val _recents = MutableStateFlow<List<Station>>(emptyList())
    val recents: StateFlow<List<Station>> = _recents.asStateFlow()

    private val _catalog = MutableStateFlow<List<Station>>(emptyList())
    val catalog: StateFlow<List<Station>> = _catalog.asStateFlow()

    private val _catalogLoading = MutableStateFlow(false)
    val catalogLoading: StateFlow<Boolean> = _catalogLoading.asStateFlow()

    private val _catalogError = MutableStateFlow<String?>(null)
    val catalogError: StateFlow<String?> = _catalogError.asStateFlow()

    private val _alarm = MutableStateFlow(AlarmConfig())
    val alarm: StateFlow<AlarmConfig> = _alarm.asStateFlow()

    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    /** Canciones escuchadas, la más reciente primero. */
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    private val _sound = MutableStateFlow(SoundPrefs())
    val sound: StateFlow<SoundPrefs> = _sound.asStateFlow()

    var lastSeenVersion: String? = null
        private set

    private var catalogUpdatedAt = 0L
    /** Emisoras reproducidas desde Explorar que no están en favoritas ni recientes. */
    private val known = mutableMapOf<String, Station>()

    private const val MAX_RECENTS = 12
    private const val MAX_SONGS = 300
    private const val CATALOG_MAX_AGE = 3L * 24 * 60 * 60 * 1000

    fun init(context: Context) {
        stateFile = File(context.filesDir, "state.json")
        catalogFile = File(context.filesDir, "catalog.json")
        val saved = runCatching { json.decodeFromString<Saved>(stateFile.readText()) }.getOrElse { Saved() }
        _favorites.value = saved.favorites
        _recents.value = saved.recents
        _alarm.value = saved.alarm
        lastSeenVersion = saved.lastSeenVersion
        _songs.value = saved.songs
        _sound.value = saved.sound
        scope.launch {
            val cat = runCatching { json.decodeFromString<SavedCatalog>(catalogFile.readText()) }.getOrNull()
            if (cat != null) {
                _catalog.value = cat.stations
                catalogUpdatedAt = cat.updatedAt
            }
            refreshCatalog(force = false)
        }
    }

    private fun save() {
        val snapshot = Saved(_favorites.value, _recents.value, _alarm.value, lastSeenVersion, _songs.value, _sound.value)
        scope.launch {
            synchronized(this@Repository) {
                val tmp = File(stateFile.path + ".tmp")
                tmp.writeText(json.encodeToString(snapshot))
                tmp.renameTo(stateFile)
            }
        }
    }

    // ---------- Canciones escuchadas ----------

    /** Guarda la canción si es nueva (la emisora repite el título varias veces mientras suena). */
    fun addSong(title: String, station: Station, now: Long = System.currentTimeMillis()): Boolean {
        if (splitSong(title) == null) return false
        val clean = title.trim()
        val last = _songs.value.firstOrNull { it.stationId == station.id }
        if (last != null && last.title.equals(clean, ignoreCase = true)) return false
        _songs.update { (listOf(Song(clean, station.id, station.name, now)) + it).take(MAX_SONGS) }
        save()
        return true
    }

    fun removeSong(song: Song) {
        _songs.update { list -> list.filterNot { it == song } }
        save()
    }

    fun clearSongs() {
        _songs.value = emptyList()
        save()
    }

    // ---------- Búsqueda de emisoras ----------

    fun find(id: String): Station? =
        _favorites.value.firstOrNull { it.id == id }
            ?: _recents.value.firstOrNull { it.id == id }
            ?: known[id]
            ?: _catalog.value.firstOrNull { it.id == id }

    fun remember(station: Station) {
        known[station.id] = station
    }

    fun isFavorite(id: String) = _favorites.value.any { it.id == id }

    // ---------- Favoritas ----------

    fun toggleFavorite(station: Station) {
        _favorites.update { list ->
            if (list.any { it.id == station.id }) list.filterNot { it.id == station.id } else list + station
        }
        save()
    }

    fun removeFavorite(id: String) {
        _favorites.update { list -> list.filterNot { it.id == id } }
        save()
    }

    fun moveFavorite(from: Int, to: Int) {
        _favorites.update { list ->
            if (from !in list.indices || to !in list.indices) list
            else list.toMutableList().apply { add(to, removeAt(from)) }
        }
        save()
    }

    /** Vuelve a añadir las emisoras de serie que se hubieran quitado, sin tocar el resto. */
    fun restorePresets() {
        _favorites.update { list ->
            val ids = list.map { it.id }.toSet()
            list + Presets.all.filter { it.id !in ids }
        }
        save()
    }

    fun addManual(name: String, url: String): Station {
        val st = Station(
            id = "manual:" + System.currentTimeMillis(),
            name = name.trim(),
            urls = listOf(url.trim()),
            tags = listOf("añadida a mano"),
        )
        _favorites.update { it + st }
        save()
        return st
    }

    // ---------- Recientes ----------

    fun addRecent(station: Station) {
        _recents.update { list -> (listOf(station) + list.filterNot { it.id == station.id }).take(MAX_RECENTS) }
        save()
    }

    // ---------- Salud de las emisoras ----------

    /** Actualiza una emisora en todas las listas donde aparezca. */
    private fun replaceEverywhere(updated: Station) {
        _favorites.update { l -> l.map { if (it.id == updated.id) updated else it } }
        _recents.update { l -> l.map { if (it.id == updated.id) updated else it } }
        if (known.containsKey(updated.id)) known[updated.id] = updated
        save()
    }

    /** La emisora ha sonado con [url]: se marca como correcta y ese enlace pasa a ser el primero. */
    fun markWorking(id: String, url: String) {
        val st = find(id) ?: return
        val urls = listOf(url) + st.urls.filterNot { it == url }
        if (st.ok && st.urls.firstOrNull() == url) return
        replaceEverywhere(st.copy(urls = urls, ok = true))
    }

    fun markBroken(id: String) {
        val st = find(id) ?: return
        if (!st.ok) return
        replaceEverywhere(st.copy(ok = false))
    }

    /**
     * Busca enlaces nuevos para una emisora caída en Radio-Browser.
     * Devuelve la emisora con los enlaces nuevos añadidos, o null si no hay nada nuevo.
     */
    suspend fun refreshLinks(id: String): Station? = withContext(Dispatchers.IO) {
        val st = find(id) ?: return@withContext null
        val fresh = mutableListOf<String>()
        st.rbUuid?.let { uuid -> runCatching { RadioBrowser.byUuid(uuid) }.getOrNull()?.let { fresh += it.urls } }
        val target = normalize(st.name)
        runCatching { RadioBrowser.byName(st.name) }.getOrDefault(emptyList())
            .filter { normalize(it.name) == target || normalize(it.name).startsWith(target) }
            .filter { it.ok }
            .take(3)
            .forEach { fresh += it.urls }
        val newUrls = fresh.distinct().filterNot { it in st.urls }
        if (newUrls.isEmpty()) return@withContext null
        val updated = st.copy(urls = newUrls + st.urls)
        replaceEverywhere(updated)
        updated
    }

    // ---------- Catálogo ----------

    fun refreshCatalog(force: Boolean) {
        if (_catalogLoading.value) return
        if (!force && _catalog.value.isNotEmpty() &&
            System.currentTimeMillis() - catalogUpdatedAt < CATALOG_MAX_AGE
        ) return
        _catalogLoading.value = true
        _catalogError.value = null
        scope.launch {
            try {
                val stations = RadioBrowser.spain()
                _catalog.value = stations
                catalogUpdatedAt = System.currentTimeMillis()
                catalogFile.writeText(json.encodeToString(SavedCatalog(catalogUpdatedAt, stations)))
                syncHealthFromCatalog(stations)
            } catch (e: Exception) {
                _catalogError.value = "No se pudo descargar el catálogo. Revisa la conexión."
            } finally {
                _catalogLoading.value = false
            }
        }
    }

    /** Copia el estado "funciona / caída" de Radio-Browser a favoritas y recientes. */
    private fun syncHealthFromCatalog(stations: List<Station>) {
        val byUuid = stations.filter { it.rbUuid != null }.associateBy { it.rbUuid!! }
        fun sync(s: Station): Station {
            val rb = s.rbUuid?.let { byUuid[it] } ?: return s
            val urls = (s.urls + rb.urls).distinct()
            val favicon = s.favicon ?: rb.favicon
            return if (urls == s.urls && favicon == s.favicon && rb.ok == s.ok) s
            else s.copy(urls = urls, favicon = favicon, ok = rb.ok || s.ok && s.id.startsWith("preset:"))
        }
        _favorites.update { it.map(::sync) }
        _recents.update { it.map(::sync) }
        save()
    }

    val zones: List<String>
        get() = _catalog.value.mapNotNull { it.zone }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }

    // ---------- Despertador y versión ----------

    fun setAlarm(config: AlarmConfig) {
        _alarm.value = config
        save()
    }

    fun setSound(prefs: SoundPrefs) {
        _sound.value = prefs
        save()
    }

    fun setLastSeenVersion(v: String) {
        lastSeenVersion = v
        save()
    }
}

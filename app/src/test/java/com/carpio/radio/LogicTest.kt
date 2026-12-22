package com.carpio.radio

import com.carpio.radio.data.Genre
import com.carpio.radio.data.Presets
import com.carpio.radio.data.RadioBrowser
import com.carpio.radio.data.Station
import com.carpio.radio.data.mimeTypeFor
import com.carpio.radio.data.normalize
import com.carpio.radio.playback.parseIcyTitle
import com.carpio.radio.update.Changelog
import com.carpio.radio.update.Updater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar

class LogicTest {
    @Test fun icyTitles() {
        fun block(text: String, charset: java.nio.charset.Charset = Charsets.UTF_8) = text.toByteArray(charset).copyOf(96)
        assertEquals("Rosalía - Malamente", parseIcyTitle(block("StreamTitle='Rosalía - Malamente';StreamUrl='';")))
        assertEquals("Peña - Año", parseIcyTitle(block("StreamTitle='Peña - Año';", Charsets.ISO_8859_1)))
        assertEquals("Guns N' Roses - Don't Cry", parseIcyTitle(block("StreamTitle='Guns N' Roses - Don't Cry';")))
        assertEquals("", parseIcyTitle(block("StreamTitle='';")))
        assertNull(parseIcyTitle(ByteArray(16)))
    }

    @Test fun versionComparison() {
        assertTrue(Updater.isNewer("0.2", "0.1"))
        assertTrue(Updater.isNewer("0.10", "0.9"))
        assertTrue(Updater.isNewer("1.0.1", "1.0"))
        assertFalse(Updater.isNewer("0.1", "0.1"))
        assertFalse(Updater.isNewer("0.1", "0.2"))
    }

    @Test fun changelogParsesRepoFile() {
        val text = File("../CHANGELOG.md").readText()
        val entries = Changelog.parse(text)
        assertEquals("1.10", entries.first().version)
        assertTrue(entries.first().items.isNotEmpty())
        assertTrue(entries.last().items.size >= 5)
    }

    @Test fun zonesAreCleaned() {
        assertEquals("Galicia", RadioBrowser.cleanZone("Galicia [Galicia]"))
        assertEquals("Madrid", RadioBrowser.cleanZone("Madrid, Comunidad de"))
        assertEquals("Alacant", RadioBrowser.cleanZone("Alacant*"))
        assertNull(RadioBrowser.cleanZone(""))
    }

    @Test fun normalizeIgnoresAccentsAndSymbols() {
        assertEquals("cadenaser", normalize("Cadena SER"))
        assertEquals("radiomarcaasturias", normalize("Radio MARCA – Asturias"))
        assertEquals("malaga", normalize("Málaga"))
    }

    @Test fun mimeTypes() {
        assertEquals("application/x-mpegURL", mimeTypeFor("https://x/live/master.m3u8"))
        assertEquals("audio/aac", mimeTypeFor("https://x/stream.aac"))
        assertEquals("audio/mpeg", mimeTypeFor("https://x/stream.mp3"))
    }

    @Test fun presetsAreValid() {
        assertEquals(11, Presets.all.size)
        assertEquals(Presets.all.size, Presets.all.map { it.id }.toSet().size)
        Presets.all.forEach { st ->
            assertTrue(st.name, st.urls.isNotEmpty())
            assertTrue(st.name, st.urls.all { it.startsWith("http") })
            assertTrue("${st.name} necesita un enlace https para Chromecast", st.httpsUrl != null)
        }
    }

    @Test fun genres() {
        val st = Station("x", "X", listOf("https://x"), tags = listOf("news talk", "local"))
        assertTrue(Genre.NEWS.matches(st))
        assertFalse(Genre.ROCK.matches(st))
    }

    @Test fun songsAreDetected() {
        assertEquals("DUA LIPA" to "HOUDINI", com.carpio.radio.data.splitSong(" DUA LIPA - HOUDINI "))
        assertEquals("AC/DC" to "Thunderstruck", com.carpio.radio.data.splitSong("AC/DC - Thunderstruck"))
        assertNull(com.carpio.radio.data.splitSong("Hoy por hoy"))
        assertNull(com.carpio.radio.data.splitSong(" - "))
        assertNull(com.carpio.radio.data.splitSong("123 - 456"))
        assertNull(com.carpio.radio.data.splitSong(null))
    }
}

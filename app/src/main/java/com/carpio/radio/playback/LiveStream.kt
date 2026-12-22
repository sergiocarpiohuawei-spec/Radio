package com.carpio.radio.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException

/*
 * ExoPlayer no deja moverse por una radio en directo: si la emisora manda su nombre o la canción
 * (datos «ICY», casi todas), la da por fija, y si no, al moverse tira lo guardado y vuelve a
 * conectar. Aquí se leen esos datos por nuestra cuenta y se le dice que sí se puede mover: así
 * busca dentro de lo que ya tiene guardado, que es lo que hace falta para el diferido.
 */

/** Quita los datos ICY del sonido y avisa de cada título (desde el hilo de descarga). */
class IcyTitleSource(
    private val upstream: DataSource,
    private val onTitle: (uri: Uri, title: String?) -> Unit,
) : DataSource {
    private var uri: Uri = Uri.EMPTY
    private var interval = 0
    private var untilTitle = 0

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        val length = upstream.open(dataSpec)
        interval = upstream.responseHeaders.entries
            .firstOrNull { "icy-metaint".equals(it.key, ignoreCase = true) }
            ?.value?.firstOrNull()?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        untilTitle = interval
        return length
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (interval == 0 || length == 0) return upstream.read(buffer, offset, length)
        if (untilTitle == 0) {
            if (!readTitle()) return C.RESULT_END_OF_INPUT
            untilTitle = interval
        }
        val n = upstream.read(buffer, offset, minOf(length, untilTitle))
        if (n > 0) untilTitle -= n
        return n
    }

    /** false si se ha acabado la conexión. */
    private fun readTitle(): Boolean {
        val size = ByteArray(1)
        if (!readFully(size)) return false
        val block = ByteArray((size[0].toInt() and 0xFF) * 16)
        if (block.isEmpty()) return true
        if (!readFully(block)) return false
        parseIcyTitle(block)?.let { onTitle(uri, it.ifEmpty { null }) }
        return true
    }

    private fun readFully(into: ByteArray): Boolean {
        var done = 0
        while (done < into.size) {
            val n = upstream.read(into, done, into.size - done)
            if (n == C.RESULT_END_OF_INPUT) return false
            done += n
        }
        return true
    }

    override fun getResponseHeaders(): Map<String, List<String>> =
        upstream.responseHeaders.filterKeys { !it.startsWith("icy-", ignoreCase = true) }

    override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)
    override fun getUri(): Uri? = upstream.uri
    override fun close() = upstream.close()
}

private val STREAM_TITLE = Regex("StreamTitle='(.*?)';", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

/** «StreamTitle='Artista - Canción';» → «Artista - Canción»; vacío si no suena nada; null si no lo dice. */
fun parseIcyTitle(block: ByteArray): String? {
    val end = block.indexOfLast { it != 0.toByte() } + 1
    val text = try {
        Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(block, 0, end)).toString()
    } catch (_: CharacterCodingException) {
        String(block, 0, end, Charsets.ISO_8859_1)
    }
    return STREAM_TITLE.find(text)?.groupValues?.get(1)?.trim()
}

/** Extractores que, en una emisora sin final, permiten moverse por lo guardado. */
class LiveExtractorsFactory(private val base: ExtractorsFactory) : ExtractorsFactory {
    override fun createExtractors(): Array<Extractor> = base.createExtractors().wrap()
    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        base.createExtractors(uri, responseHeaders).wrap()

    private fun Array<Extractor>.wrap(): Array<Extractor> = Array(size) { LiveExtractor(this[it]) }
}

private class LiveExtractor(private val base: Extractor) : Extractor {
    /** Sin tamaño conocido es una emisión; con tamaño, un archivo normal y no se toca. */
    private var live = true

    override fun sniff(input: ExtractorInput): Boolean = base.sniff(input)

    override fun init(output: ExtractorOutput) = base.init(object : ExtractorOutput by output {
        override fun seekMap(seekMap: SeekMap) = output.seekMap(if (live) BufferSeekMap else seekMap)
    })

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        live = input.length == C.LENGTH_UNSET.toLong()
        val result = base.read(input, seekPosition)
        // Una radio no se acaba: si el servidor cierra, es un corte y hay que volver a conectar.
        if (live && result == Extractor.RESULT_END_OF_INPUT) throw IOException("La emisora ha cerrado la conexión")
        return result
    }

    override fun seek(position: Long, timeUs: Long) = base.seek(position, timeUs)
    override fun release() = base.release()
    override fun getSniffFailureDetails() = base.sniffFailureDetails
    override fun getUnderlyingImplementation(): Extractor = base.underlyingImplementation
}

private object BufferSeekMap : SeekMap {
    /** Una duración cualquiera, muy larga: sin ella ExoPlayer no busca en lo guardado. */
    private const val DURATION_US = 365L * 24 * 3600 * C.MICROS_PER_SECOND
    override fun isSeekable() = true
    override fun getDurationUs() = DURATION_US
    override fun getSeekPoints(timeUs: Long) = SeekMap.SeekPoints(SeekPoint(timeUs, 0))
}

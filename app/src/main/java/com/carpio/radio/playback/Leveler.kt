package com.carpio.radio.playback

import android.media.audiofx.DynamicsProcessing
import android.os.Build
import androidx.media3.common.C

/**
 * «Volumen igualado»: un compresor suave seguido de un limitador. Sube las emisoras que
 * emiten bajo y frena las que emiten muy alto, para no tener que tocar el volumen al cambiar.
 * Necesita Android 9 o superior; en los demás, o si el móvil no lo admite, no hace nada.
 */
class Leveler {
    private var effect: DynamicsProcessing? = null
    private var sessionId = C.AUDIO_SESSION_ID_UNSET
    private var enabled = false

    fun update(audioSessionId: Int, on: Boolean) {
        if (audioSessionId == sessionId && on == enabled) return
        release()
        sessionId = audioSessionId
        enabled = on
        if (!on || audioSessionId == C.AUDIO_SESSION_ID_UNSET || Build.VERSION.SDK_INT < 28) return
        effect = runCatching {
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,            // estéreo
                false, 0,     // sin ecualizador previo
                true, 1,      // compresor de una banda
                false, 0,     // sin ecualizador posterior
                true,         // limitador
            ).build()
            DynamicsProcessing(0, audioSessionId, config).apply {
                setMbcBandAllChannelsTo(
                    0,
                    DynamicsProcessing.MbcBand(
                        true, 20_000f, // toda la banda audible
                        20f, 400f,     // ataque y relajación (ms)
                        3f, -28f, 8f,  // relación 3:1 a partir de -28 dB, rodilla suave
                        -90f, 1f,      // sin puerta de ruido
                        0f, 9f,        // ganancia de compensación: +9 dB
                    ),
                )
                setLimiterAllChannelsTo(
                    DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -1f, 0f),
                )
                setEnabled(true)
            }
        }.getOrNull()
    }

    fun release() {
        runCatching { effect?.release() }
        effect = null
        sessionId = C.AUDIO_SESSION_ID_UNSET
        enabled = false
    }
}

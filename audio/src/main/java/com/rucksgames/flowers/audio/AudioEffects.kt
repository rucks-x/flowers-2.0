package com.rucksgames.flowers.audio

import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Effects
import com.rucksgames.flowers.core.model.SpeedPoint
import com.rucksgames.flowers.core.timeline.SpeedCurves

/** Processadores de áudio do editor (volume, velocidade, curva de velocidade, tom de voz). */
@UnstableApi
object AudioEffects {

    /** Ganho de volume (0 = mudo, 1 = original, até 2 = +6 dB) para 1 a 8 canais. */
    fun volume(gain: Float): AudioProcessor? {
        val g = gain.coerceIn(0f, 2f)
        if (g == 1f) return null
        val processor = ChannelMixingAudioProcessor()
        for (channels in 1..8) {
            val coefficients = FloatArray(channels * channels) { i -> if (i / channels == i % channels) g else 0f }
            processor.putChannelMixingMatrix(ChannelMixingMatrix(channels, channels, coefficients))
        }
        return processor
    }

    /** Par (processador de áudio, efeito de vídeo) que altera a velocidade mantendo A/V sincronizados. */
    fun speed(speed: Float): Pair<AudioProcessor, Effect>? {
        if (speed == 1f) return null
        return fromProvider(ConstantSpeedProvider(speed.coerceIn(0.1f, 100f)))
    }

    /** Velocidade variável a partir de uma curva. */
    fun curve(sourceDurationUs: Long, points: List<SpeedPoint>): Pair<AudioProcessor, Effect> =
        fromProvider(CurveSpeedProvider(sourceDurationUs, points))

    private fun fromProvider(provider: SpeedProvider): Pair<AudioProcessor, Effect> {
        val pair = Effects.createExperimentalSpeedChangingEffect(provider)
        return Pair(pair.first, pair.second)
    }

    /** Muda o tom (1 = normal, <1 grave, >1 fino) sem alterar a duração. */
    fun pitch(pitch: Float): AudioProcessor? {
        if (pitch == 1f) return null
        return SonicAudioProcessor().apply { setPitch(pitch.coerceIn(0.25f, 4f)) }
    }
}

@UnstableApi
class ConstantSpeedProvider(private val speed: Float) : SpeedProvider {
    override fun getSpeed(timeUs: Long): Float = speed
    override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
}

@UnstableApi
class CurveSpeedProvider(private val sourceDurationUs: Long, private val points: List<SpeedPoint>) : SpeedProvider {
    override fun getSpeed(timeUs: Long): Float =
        SpeedCurves.speedAtSource(sourceDurationUs, points, timeUs.coerceAtLeast(0))

    override fun getNextSpeedChangeTimeUs(timeUs: Long): Long {
        val next = SpeedCurves.nextChangeAtSource(sourceDurationUs, timeUs.coerceAtLeast(0))
        return if (next < 0) C.TIME_UNSET else next
    }
}

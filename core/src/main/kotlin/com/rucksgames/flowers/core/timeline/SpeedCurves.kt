package com.rucksgames.flowers.core.timeline

import com.rucksgames.flowers.core.model.SpeedPoint

/**
 * Curvas de velocidade: a curva é discretizada em [SEGMENTS] trechos de velocidade constante,
 * a mesma discretização usada na prévia, na exportação e na linha do tempo.
 */
object SpeedCurves {
    const val SEGMENTS = 40

    fun speedAt(points: List<SpeedPoint>, pos: Float): Float {
        val pts = points.sortedBy { it.pos }
        if (pts.isEmpty()) return 1f
        if (pos <= pts.first().pos) return pts.first().speed
        if (pos >= pts.last().pos) return pts.last().speed
        for (i in 0 until pts.lastIndex) {
            val a = pts[i]; val b = pts[i + 1]
            if (pos >= a.pos && pos <= b.pos) {
                val t = if (b.pos - a.pos <= 0f) 0f else (pos - a.pos) / (b.pos - a.pos)
                return a.speed + (b.speed - a.speed) * t
            }
        }
        return 1f
    }

    /** Velocidade constante de cada segmento (avaliada no meio do segmento). */
    fun segmentSpeeds(points: List<SpeedPoint>): FloatArray =
        FloatArray(SEGMENTS) { i -> speedAt(points, (i + 0.5f) / SEGMENTS).coerceIn(0.1f, 100f) }

    fun outputDuration(sourceUs: Long, points: List<SpeedPoint>): Long {
        val seg = sourceUs.toDouble() / SEGMENTS
        return segmentSpeeds(points).sumOf { seg / it }.toLong()
    }

    /** Deslocamento na origem correspondente ao tempo de saída [outputUs]. */
    fun sourceOffsetAt(sourceUs: Long, points: List<SpeedPoint>, outputUs: Long): Long {
        val seg = sourceUs.toDouble() / SEGMENTS
        var out = outputUs.toDouble()
        var src = 0.0
        for (s in segmentSpeeds(points)) {
            val segOut = seg / s
            if (out <= segOut) return (src + out * s).toLong().coerceIn(0L, sourceUs)
            out -= segOut
            src += seg
        }
        return sourceUs
    }

    /** Velocidade no tempo de origem relativo [sourceOffsetUs] (para o SpeedProvider). */
    fun speedAtSource(sourceUs: Long, points: List<SpeedPoint>, sourceOffsetUs: Long): Float {
        val speeds = segmentSpeeds(points)
        val idx = ((sourceOffsetUs.toDouble() / sourceUs.coerceAtLeast(1)) * SEGMENTS).toInt().coerceIn(0, SEGMENTS - 1)
        return speeds[idx]
    }

    /** Início (origem relativa) do próximo segmento após [sourceOffsetUs], ou -1 se não houver. */
    fun nextChangeAtSource(sourceUs: Long, sourceOffsetUs: Long): Long {
        val seg = sourceUs.toDouble() / SEGMENTS
        val idx = (sourceOffsetUs / seg).toInt() + 1
        return if (idx >= SEGMENTS) -1L else (idx * seg).toLong()
    }
}

/** Curvas prontas com nomes próprios. */
object SpeedPresets {
    data class Preset(val name: String, val points: List<SpeedPoint>)

    private fun p(vararg v: Pair<Float, Float>) = v.map { SpeedPoint(it.first, it.second) }

    val all = listOf(
        Preset("Disparada", p(0f to 0.4f, 0.5f to 0.5f, 0.75f to 3f, 1f to 5f)),
        Preset("Freio de Mão", p(0f to 4f, 0.5f to 2f, 0.8f to 0.4f, 1f to 0.2f)),
        Preset("Cena de Herói", p(0f to 3f, 0.35f to 3f, 0.45f to 0.3f, 0.55f to 0.3f, 0.65f to 3f, 1f to 3f)),
        Preset("Montanha-Russa", p(0f to 1f, 0.2f to 3f, 0.4f to 0.5f, 0.6f to 3f, 0.8f to 0.5f, 1f to 2f)),
        Preset("Respiro", p(0f to 1f, 0.4f to 0.4f, 0.6f to 0.4f, 1f to 1f)),
        Preset("Flash", p(0f to 1f, 0.45f to 1f, 0.5f to 6f, 0.55f to 1f, 1f to 1f)),
        Preset("Bala", p(0f to 2f, 0.4f to 2f, 0.5f to 0.15f, 0.6f to 2f, 1f to 2f)),
        Preset("Montagem", p(0f to 2f, 0.25f to 0.6f, 0.5f to 2.5f, 0.75f to 0.6f, 1f to 2f)),
    )
}

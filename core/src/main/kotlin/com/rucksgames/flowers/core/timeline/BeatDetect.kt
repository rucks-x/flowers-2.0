package com.rucksgames.flowers.core.timeline

/** Detecção de batidas fortes a partir do envelope de volume (picos de aumento de energia). */
object BeatDetect {
    fun detect(env: FloatArray, hopUs: Long, sensitivity: Float = 0.5f, minGapUs: Long = 280_000L): List<Long> {
        if (env.size < 3) return emptyList()
        val onset = FloatArray(env.size) { i -> if (i == 0) 0f else maxOf(0f, env[i] - env[i - 1]) }
        val win = maxOf(1, (1_000_000L / hopUs).toInt() / 2)
        val k = 2.6f - 1.6f * sensitivity.coerceIn(0f, 1f)
        val beats = mutableListOf<Long>()
        for (i in 1 until onset.size - 1) {
            val o = onset[i]
            if (o <= 0f || o < onset[i - 1] || o < onset[i + 1]) continue
            var sum = 0f
            var n = 0
            for (j in maxOf(0, i - win)..minOf(onset.size - 1, i + win)) { sum += onset[j]; n++ }
            val mean = sum / n
            val t = i * hopUs
            if (o > mean * k && o > 0.02f && (beats.isEmpty() || t - beats.last() >= minGapUs)) beats += t
        }
        return beats
    }
}

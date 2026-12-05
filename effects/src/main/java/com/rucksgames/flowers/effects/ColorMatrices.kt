package com.rucksgames.flowers.effects

import com.rucksgames.flowers.core.anim.FilterPreset
import com.rucksgames.flowers.core.model.FilterType

/** Matrizes de cor 4x4 em ordem de coluna (formato OpenGL), aplicadas a (r, g, b, 1). */
object ColorMatrices {

    /** Constrói a partir de uma matriz 3x3 em ordem de linha + deslocamentos. */
    fun of(
        r0: Float, r1: Float, r2: Float,
        g0: Float, g1: Float, g2: Float,
        b0: Float, b1: Float, b2: Float,
        or: Float = 0f, og: Float = 0f, ob: Float = 0f,
    ): FloatArray = floatArrayOf(
        r0, g0, b0, 0f,
        r1, g1, b1, 0f,
        r2, g2, b2, 0f,
        or, og, ob, 1f,
    )

    fun identity(): FloatArray = of(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

    fun scaleOffset(scale: Float, offset: Float): FloatArray =
        of(scale, 0f, 0f, 0f, scale, 0f, 0f, 0f, scale, offset, offset, offset)

    fun mix(a: FloatArray, b: FloatArray, t: Float): FloatArray =
        FloatArray(16) { a[it] * (1f - t) + b[it] * t }

    private const val LR = 0.2126f
    private const val LG = 0.7152f
    private const val LB = 0.0722f

    private val MONO = of(LR, LG, LB, LR, LG, LB, LR, LG, LB)

    fun forFilter(filter: FilterType): FloatArray? = when (filter) {
        FilterType.NONE -> null
        FilterType.MONO -> MONO
        FilterType.SEPIA -> of(
            0.393f, 0.769f, 0.189f,
            0.349f, 0.686f, 0.168f,
            0.272f, 0.534f, 0.131f,
        )
        FilterType.VINTAGE -> of(
            0.62f, 0.32f, 0.10f,
            0.22f, 0.68f, 0.10f,
            0.18f, 0.28f, 0.45f,
            0.05f, 0.03f, 0.0f,
        )
        FilterType.COOL -> of(0.9f, 0f, 0f, 0f, 1.0f, 0f, 0f, 0f, 1.15f)
        FilterType.WARM -> of(1.12f, 0f, 0f, 0f, 1.02f, 0f, 0f, 0f, 0.85f)
        FilterType.DRAMA -> {
            val s = 1.35f
            val o = 0.5f * (1f - s)
            mix(scaleOffset(s, o), MONO.let { m -> FloatArray(16) { m[it] * s + if (it in 12..14) o else 0f }.also { it[15] = 1f } }, 0.25f)
        }
        FilterType.FADED -> mix(scaleOffset(0.8f, 0.12f), MONO, 0.2f).also { it[15] = 1f }
        FilterType.INVERT -> of(-1f, 0f, 0f, 0f, -1f, 0f, 0f, 0f, -1f, 1f, 1f, 1f)
    }

    /** Filtro com intensidade 0..1 (interpolado com a identidade). */
    fun forFilter(filter: FilterType, intensity: Float): FloatArray? {
        val m = forFilter(filter) ?: return null
        val k = intensity.coerceIn(0f, 1f)
        if (k <= 0f) return null
        return mix(identity(), m, k)
    }

    /** Multiplica duas matrizes de cor (aplica [first] e depois [second]). */
    fun then(first: FloatArray, second: FloatArray): FloatArray {
        val r = FloatArray(16)
        android.opengl.Matrix.multiplyMM(r, 0, second, 0, first, 0)
        return r
    }

    fun saturation(s: Float): FloatArray {
        val k = 1f + s
        val ir = (1f - k) * LR; val ig = (1f - k) * LG; val ib = (1f - k) * LB
        return of(ir + k, ig, ib, ir, ig + k, ib, ir, ig, ib + k)
    }

    fun contrast(c: Float): FloatArray {
        val k = 1f + c
        return scaleOffset(k, 0.5f * (1f - k))
    }

    fun warmth(w: Float, tint: Float): FloatArray =
        of(1f + 0.12f * w, 0f, 0f, 0f, 1f + 0.1f * tint, 0f, 0f, 0f, 1f - 0.12f * w)

    /** Matriz de uma predefinição (vinheta, fade e granulado vão para o shader). */
    fun forPreset(p: FilterPreset, intensity: Float): FloatArray {
        var m = identity()
        if (p.mono) m = then(m, MONO)
        if (p.sepia) m = then(m, forFilter(FilterType.SEPIA)!!)
        if (p.saturation != 0f) m = then(m, saturation(p.saturation))
        if (p.warmth != 0f || p.tint != 0f) m = then(m, warmth(p.warmth, p.tint))
        if (p.contrast != 0f) m = then(m, contrast(p.contrast))
        if (p.brightness != 0f) m = then(m, scaleOffset(1f, p.brightness * 0.5f))
        p.shadowTint?.let { (r, g, b) ->
            // Puxa as sombras para a cor: soma a cor proporcional a (1 - valor).
            m = then(m, of(1f - 0.15f * r, 0f, 0f, 0f, 1f - 0.15f * g, 0f, 0f, 0f, 1f - 0.15f * b, 0.15f * r, 0.15f * g, 0.15f * b))
        }
        return mix(identity(), m, intensity.coerceIn(0f, 1f))
    }
}

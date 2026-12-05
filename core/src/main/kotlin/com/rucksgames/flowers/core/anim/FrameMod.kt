package com.rucksgames.flowers.core.anim

/**
 * Modificação de um quadro em um instante: geometria (escala, deslocamento, rotação) +
 * parâmetros de cor/estilo aplicados no shader da composição. Mutável para evitar alocações por quadro.
 */
class FrameMod {
    var scale = 1f
    var dx = 0f
    var dy = 0f
    var rot = 0f
    var dark = 0f
    var white = 0f
    var blur = 0f
    var rgbSplit = 0f
    var scan = 0f
    var noise = 0f
    var glitch = 0f
    var posterize = 0f
    var invert = 0f
    var mono = 0f
    var mirror = 0f
    var wave = 0f
    var redTint = 0f
    var wipe = 0f

    fun reset(): FrameMod {
        scale = 1f; dx = 0f; dy = 0f; rot = 0f; dark = 0f; white = 0f; blur = 0f
        rgbSplit = 0f; scan = 0f; noise = 0f; glitch = 0f; posterize = 0f; invert = 0f
        mono = 0f; mirror = 0f; wave = 0f; redTint = 0f; wipe = 0f
        return this
    }

    val hasStyle: Boolean
        get() = dark != 0f || white != 0f || blur != 0f || rgbSplit != 0f || scan != 0f || noise != 0f ||
            glitch != 0f || posterize != 0f || invert != 0f || mono != 0f || mirror != 0f || wave != 0f ||
            redTint != 0f || wipe != 0f
}

internal fun ease(t: Float): Float = t * t * (3f - 2f * t)
internal fun easeOutBack(t: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val x = t - 1f
    return 1f + c3 * x * x * x + c1 * x * x
}
internal fun clamp01(v: Float) = v.coerceIn(0f, 1f)
internal fun hash(n: Float): Float {
    val s = kotlin.math.sin(n * 12.9898f) * 43758.5453f
    return s - kotlin.math.floor(s)
}
/** Ruído suave em [-1, 1]. */
internal fun smoothNoise(t: Float): Float {
    val i = kotlin.math.floor(t)
    val f = t - i
    val a = hash(i) * 2f - 1f
    val b = hash(i + 1f) * 2f - 1f
    return a + (b - a) * ease(f)
}

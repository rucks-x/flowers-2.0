package com.rucksgames.flowers.core.anim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Efeito de vídeo contínuo: [apply] recebe o tempo local (s), intensidade e velocidade. */
class FxDef(val id: String, val name: String, val category: String, val apply: (t: Float, k: Float, m: FrameMod) -> Unit)

object FxPresets {
    private const val TAU = (2 * PI).toFloat()

    val all: List<FxDef> = listOf(
        // Tremor
        FxDef("fx_quake", "Terremoto Rucks", "Tremor") { t, k, m ->
            m.dx += smoothNoise(t * 25f) * 0.06f * k; m.dy += smoothNoise(t * 25f + 11f) * 0.06f * k; m.scale *= 1f + 0.12f * k
        },
        FxDef("fx_jitter", "Tremidinha", "Tremor") { t, k, m ->
            m.dx += smoothNoise(t * 40f) * 0.012f * k; m.dy += smoothNoise(t * 40f + 5f) * 0.012f * k; m.scale *= 1.03f
        },
        FxDef("fx_hand", "Câmera na Mão", "Tremor") { t, k, m ->
            m.dx += smoothNoise(t * 1.5f) * 0.02f * k; m.dy += smoothNoise(t * 1.5f + 4f) * 0.02f * k
            m.rot += smoothNoise(t * 1.2f + 8f) * 2f * k; m.scale *= 1f + 0.06f * k
        },
        FxDef("fx_punch", "Pancada", "Tremor") { t, k, m ->
            val b = t % 0.5f
            val d = if (b < 0.12f) 1f - b / 0.12f else 0f
            m.dx += smoothNoise(t * 50f) * 0.05f * k * d; m.scale *= 1f + 0.15f * k * d
        },
        FxDef("fx_vquake", "Sismo Vertical", "Tremor") { t, k, m -> m.dy += sin(t * 60f) * 0.025f * k; m.scale *= 1f + 0.05f * k },
        // Movimento
        FxDef("fx_sway", "Ressaca", "Movimento") { t, k, m -> m.dx += sin(t * TAU * 0.5f) * 0.06f * k; m.scale *= 1f + 0.12f * k },
        FxDef("fx_pendulum", "Pêndulo", "Movimento") { t, k, m -> m.rot += sin(t * TAU * 0.6f) * 12f * k; m.scale *= 1f + 0.2f * k },
        FxDef("fx_float", "Flutuar", "Movimento") { t, k, m -> m.dy += sin(t * TAU * 0.4f) * 0.04f * k; m.scale *= 1f + 0.08f * k },
        FxDef("fx_orbit", "Órbita", "Movimento") { t, k, m ->
            m.dx += sin(t * TAU * 0.5f) * 0.04f * k; m.dy += kotlin.math.cos(t * TAU * 0.5f) * 0.04f * k; m.scale *= 1f + 0.1f * k
        },
        FxDef("fx_drift", "Deriva", "Movimento") { t, k, m -> m.dx += smoothNoise(t * 0.5f) * 0.05f * k; m.rot += smoothNoise(t * 0.4f + 2f) * 3f * k; m.scale *= 1f + 0.1f * k },
        FxDef("fx_elastic", "Elástico", "Movimento") { t, k, m -> m.scale *= 1f + abs(sin(t * TAU * 1.2f)) * 0.12f * k },
        // Zoom
        FxDef("fx_redpulse", "Pulso Vermelho", "Zoom") { t, k, m ->
            val b = (t * 2f) % 1f
            val d = if (b < 0.2f) 1f - b / 0.2f else 0f
            m.scale *= 1f + 0.18f * k * d; m.redTint = maxOf(m.redTint, 0.5f * k * d)
        },
        FxDef("fx_double", "Batida Dupla", "Zoom") { t, k, m ->
            val b = t % 1f
            val d = if (b < 0.1f) 1f - b / 0.1f else if (b in 0.2f..0.3f) 1f - (b - 0.2f) / 0.1f else 0f
            m.scale *= 1f + 0.15f * k * d
        },
        FxDef("fx_dive", "Mergulho Contínuo", "Zoom") { t, k, m -> m.scale *= 1f + (t % 2f) / 2f * 0.5f * k },
        FxDef("fx_breathe", "Respirar", "Zoom") { t, k, m -> m.scale *= 1f + (0.5f + 0.5f * sin(t * TAU * 0.3f)) * 0.12f * k },
        FxDef("fx_zoomnoise", "Zoom Ruído", "Zoom") { t, k, m -> m.scale *= 1f + abs(smoothNoise(t * 6f)) * 0.2f * k },
        // Luz
        FxDef("fx_lightning", "Relâmpago", "Luz") { t, k, m ->
            val b = t % 1.3f
            m.white = maxOf(m.white, if (b < 0.06f || b in 0.12f..0.16f) 0.85f * k else 0f)
        },
        FxDef("fx_strobe", "Estroboscópio", "Luz") { t, k, m -> if ((t * 8f).toInt() % 2 == 0) m.dark = maxOf(m.dark, 0.9f * k) },
        FxDef("fx_candle", "Vela", "Luz") { t, k, m -> m.dark = maxOf(m.dark, (0.5f + 0.5f * smoothNoise(t * 10f)) * 0.35f * k) },
        FxDef("fx_blackout", "Apagão Intermitente", "Luz") { t, k, m -> if (hash((t * 4f).toInt().toFloat()) > 0.7f) m.dark = maxOf(m.dark, k) },
        FxDef("fx_glow", "Brilho Pulsante", "Luz") { t, k, m -> m.white = maxOf(m.white, (0.5f + 0.5f * sin(t * TAU)) * 0.3f * k) },
        FxDef("fx_neon", "Neon Vermelho", "Luz") { t, k, m -> m.redTint = maxOf(m.redTint, (0.6f + 0.4f * sin(t * TAU * 0.5f)) * k) },
        // Glitch
        FxDef("fx_short", "Curto-Circuito", "Glitch") { t, k, m ->
            val on = hash((t * 8f).toInt().toFloat()) > 0.5f
            if (on) { m.glitch = maxOf(m.glitch, k); m.rgbSplit = maxOf(m.rgbSplit, k) }
        },
        FxDef("fx_lost", "Sinal Perdido", "Glitch") { t, k, m ->
            m.noise = maxOf(m.noise, 0.6f * k); m.glitch = maxOf(m.glitch, 0.5f * k * (0.5f + 0.5f * smoothNoise(t * 3f)))
        },
        FxDef("fx_pixel", "Pixel Quebrado", "Glitch") { t, k, m -> m.posterize = maxOf(m.posterize, 0.7f * k); m.glitch = maxOf(m.glitch, 0.4f * k) },
        FxDef("fx_desync", "Dessincronia", "Glitch") { t, k, m -> m.rgbSplit = maxOf(m.rgbSplit, (0.4f + 0.6f * abs(smoothNoise(t * 4f))) * k) },
        FxDef("fx_ghost", "Fantasma", "Glitch") { _, k, m -> m.rgbSplit = maxOf(m.rgbSplit, 1.6f * k) },
        // Retrô
        FxDef("fx_vhs", "Fita Velha", "Retrô") { t, k, m ->
            m.scan = maxOf(m.scan, 0.7f * k); m.noise = maxOf(m.noise, 0.35f * k); m.rgbSplit = maxOf(m.rgbSplit, 0.4f * k)
            m.wave = maxOf(m.wave, 0.3f * k)
        },
        FxDef("fx_silent", "Cinema Mudo", "Retrô") { t, k, m ->
            m.mono = maxOf(m.mono, k); m.noise = maxOf(m.noise, 0.25f * k); m.dark = maxOf(m.dark, abs(smoothNoise(t * 12f)) * 0.2f * k)
        },
        FxDef("fx_super8", "Super 8", "Retrô") { t, k, m ->
            m.noise = maxOf(m.noise, 0.3f * k); m.dark = maxOf(m.dark, abs(smoothNoise(t * 9f)) * 0.15f * k)
            m.dx += smoothNoise(t * 20f) * 0.004f * k
        },
        FxDef("fx_tube", "TV de Tubo", "Retrô") { _, k, m -> m.scan = maxOf(m.scan, k); m.dark = maxOf(m.dark, 0.1f * k) },
        FxDef("fx_poster", "Pôster", "Retrô") { _, k, m -> m.posterize = maxOf(m.posterize, k) },
        // Distorção
        FxDef("fx_negpulse", "Negativo Pulsante", "Distorção") { t, k, m -> if ((t * 2f) % 1f < 0.15f) m.invert = maxOf(m.invert, k) },
        FxDef("fx_mirror", "Espelho", "Distorção") { _, _, m -> m.mirror = maxOf(m.mirror, 1f) },
        FxDef("fx_kaleido", "Caleidoscópio", "Distorção") { _, _, m -> m.mirror = maxOf(m.mirror, 2f) },
        FxDef("fx_wave", "Onda", "Distorção") { _, k, m -> m.wave = maxOf(m.wave, k) },
        FxDef("fx_dream", "Sonho", "Distorção") { t, k, m -> m.blur = maxOf(m.blur, 0.35f * k); m.white = maxOf(m.white, 0.15f * k); m.scale *= 1f + 0.05f * sin(t) * k },
    )

    val categories: List<String> = all.map { it.category }.distinct()

    private val byId = all.associateBy { it.id }

    fun get(id: String): FxDef? = byId[id]
}

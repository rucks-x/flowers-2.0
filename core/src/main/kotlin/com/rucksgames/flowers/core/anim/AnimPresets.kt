package com.rucksgames.flowers.core.anim

import kotlin.math.PI
import kotlin.math.sin

enum class AnimKind { IN, OUT, COMBO }

/**
 * Animação: [apply] recebe o progresso (0..1) e escreve em [FrameMod].
 * Para IN, o progresso 1 é o estado normal; para OUT, o progresso 0 é o estado normal.
 */
class AnimDef(val id: String, val name: String, val kind: AnimKind, val apply: (p: Float, m: FrameMod) -> Unit)

object AnimPresets {

    /** Descrição de uma pose "fora de cena" interpolada até o normal. */
    private class Pose(
        val scale: Float = 1f, val dx: Float = 0f, val dy: Float = 0f, val rot: Float = 0f,
        val dark: Float = 0f, val white: Float = 0f, val blur: Float = 0f, val shake: Float = 0f,
        val back: Boolean = false,
    )

    /** k = 1 -> pose cheia; k = 0 -> normal. */
    private fun blend(pose: Pose, k: Float, t: Float, m: FrameMod) {
        m.scale *= 1f + (pose.scale - 1f) * k
        m.dx += pose.dx * k
        m.dy += pose.dy * k
        m.rot += pose.rot * k
        m.dark = maxOf(m.dark, pose.dark * k)
        m.white = maxOf(m.white, pose.white * k)
        m.blur = maxOf(m.blur, pose.blur * k)
        if (pose.shake > 0f) {
            m.dx += smoothNoise(t * 30f) * 0.05f * pose.shake * k
            m.dy += smoothNoise(t * 30f + 7f) * 0.05f * pose.shake * k
        }
    }

    private fun inAnim(id: String, name: String, pose: Pose) = AnimDef(id, name, AnimKind.IN) { p, m ->
        val e = if (pose.back) easeOutBack(clamp01(p)) else ease(clamp01(p))
        blend(pose, 1f - e, p, m)
    }

    private fun outAnim(id: String, name: String, pose: Pose) = AnimDef(id, name, AnimKind.OUT) { p, m ->
        blend(pose, ease(clamp01(p)), p, m)
    }

    val inAnims: List<AnimDef> = listOf(
        inAnim("in_slingshot", "Estilingue", Pose(dx = -1.2f, back = true)),
        inAnim("in_emerge", "Surgir", Pose(dark = 1f)),
        inAnim("in_dive", "Mergulho", Pose(scale = 3f, dark = 0.6f)),
        inAnim("in_sprout", "Brotar", Pose(scale = 0.3f, dark = 1f, back = true)),
        inAnim("in_drop", "Queda", Pose(dy = -1.1f, back = true)),
        inAnim("in_lift", "Elevador", Pose(dy = 1.1f)),
        inAnim("in_side", "Entrada Lateral", Pose(dx = 1.1f)),
        inAnim("in_spin", "Giro", Pose(scale = 0.2f, rot = 360f)),
        inAnim("in_top", "Pião", Pose(rot = -180f, scale = 0.6f, dark = 0.5f)),
        inAnim("in_jump", "Pulo", Pose(dy = 0.5f, scale = 0.8f, back = true)),
        inAnim("in_flare", "Clarão", Pose(white = 1f)),
        inAnim("in_mist", "Névoa", Pose(blur = 1f, dark = 0.3f)),
        inAnim("in_focus", "Desembaçar", Pose(blur = 1f, scale = 1.15f)),
        inAnim("in_bolt", "Raio", Pose(white = 1f, scale = 1.4f, shake = 1f)),
        inAnim("in_swing", "Balanço", Pose(rot = 25f, back = true)),
        inAnim("in_softzoom", "Zoom Suave", Pose(scale = 1.25f)),
        inAnim("in_tumble", "Tombo", Pose(rot = 90f, dx = -0.6f, dy = -0.6f)),
        inAnim("in_expand", "Expansão", Pose(scale = 0.01f)),
        inAnim("in_reveal", "Revelar", Pose(scale = 1.6f, dark = 1f)),
        inAnim("in_whip", "Chicote", Pose(dx = -1.3f, blur = 1f)),
        inAnim("in_quake", "Tremor de Entrada", Pose(shake = 2f, scale = 1.1f)),
        inAnim("in_spring", "Mola", Pose(scale = 0.5f, back = true)),
        inAnim("in_wake", "Despertar", Pose(blur = 1f, dark = 0.8f, scale = 1.05f)),
        inAnim("in_teleport", "Teletransporte", Pose(scale = 0.05f, white = 1f)),
    )

    val outAnims: List<AnimDef> = listOf(
        outAnim("out_vanish", "Sumiço", Pose(dark = 1f)),
        outAnim("out_flee_l", "Fuga ←", Pose(dx = -1.2f)),
        outAnim("out_flee_r", "Fuga →", Pose(dx = 1.2f)),
        outAnim("out_rise", "Subida", Pose(dy = -1.1f)),
        outAnim("out_sink", "Afundar", Pose(dy = 1.1f, dark = 0.4f)),
        outAnim("out_blast", "Explosão", Pose(scale = 3f, white = 1f)),
        outAnim("out_shrink", "Encolher", Pose(scale = 0.05f)),
        outAnim("out_spin", "Giro de Saída", Pose(rot = -360f, scale = 0.2f)),
        outAnim("out_undo", "Desfazer", Pose(blur = 1f, dark = 1f)),
        outAnim("out_lights", "Apagar a Luz", Pose(dark = 1f, scale = 0.95f)),
        outAnim("out_flare", "Clarão Final", Pose(white = 1f)),
        outAnim("out_tumble", "Tombo", Pose(rot = -90f, dx = 0.6f, dy = 0.7f)),
        outAnim("out_whip", "Chicote", Pose(dx = 1.3f, blur = 1f)),
        outAnim("out_zoom", "Zoom Final", Pose(scale = 1.6f, dark = 0.7f)),
        outAnim("out_throw", "Arremesso", Pose(dx = -0.9f, dy = -0.9f, rot = -45f)),
        outAnim("out_faint", "Desmaio", Pose(rot = 30f, dy = 1f, dark = 0.6f)),
        outAnim("out_quake", "Tremor de Saída", Pose(shake = 2f, dark = 1f)),
        outAnim("out_implode", "Implosão", Pose(scale = 0.01f, rot = 180f)),
        outAnim("out_vertigo", "Vertigem", Pose(scale = 2.2f, rot = 120f, blur = 0.6f)),
        outAnim("out_mist", "Névoa Final", Pose(blur = 1f, white = 0.6f)),
    )

    val combos: List<AnimDef> = listOf(
        AnimDef("co_boomerang", "Bumerangue", AnimKind.COMBO) { p, m ->
            val k = if (p < 0.25f) 1f - ease(p / 0.25f) else if (p > 0.75f) ease((p - 0.75f) / 0.25f) else 0f
            m.dx += -1.2f * k
        },
        AnimDef("co_breath", "Respiração", AnimKind.COMBO) { p, m -> m.scale *= 1f + 0.12f * sin(p * PI.toFloat()) },
        AnimDef("co_pendulum", "Pêndulo", AnimKind.COMBO) { p, m -> m.rot += 10f * sin(p * 4f * PI.toFloat()) },
        AnimDef("co_yoyo", "Ioiô", AnimKind.COMBO) { p, m -> m.scale *= 1f + 0.15f * sin(p * 6f * PI.toFloat()) },
        AnimDef("co_carousel", "Carrossel", AnimKind.COMBO) { p, m -> m.rot += 360f * p; m.scale *= 1.3f },
        AnimDef("co_tremor", "Tremor Contínuo", AnimKind.COMBO) { p, m ->
            m.dx += smoothNoise(p * 60f) * 0.03f; m.dy += smoothNoise(p * 60f + 9f) * 0.03f; m.scale *= 1.08f
        },
        AnimDef("co_float", "Flutuar", AnimKind.COMBO) { p, m -> m.dy += 0.04f * sin(p * 4f * PI.toFloat()); m.scale *= 1.06f },
        AnimDef("co_heart", "Batimento", AnimKind.COMBO) { p, m ->
            val b = (p * 4f) % 1f
            m.scale *= 1f + 0.1f * (if (b < 0.15f) sin(b / 0.15f * PI.toFloat()) else 0f)
        },
        AnimDef("co_sway", "Ressaca", AnimKind.COMBO) { p, m -> m.dx += 0.05f * sin(p * 3f * PI.toFloat()); m.scale *= 1.1f },
        AnimDef("co_vertigo", "Vertigem", AnimKind.COMBO) { p, m -> m.rot += 15f * sin(p * 2f * PI.toFloat()); m.scale *= 1f + 0.25f * p },
        AnimDef("co_handheld", "Câmera na Mão", AnimKind.COMBO) { p, m ->
            m.dx += smoothNoise(p * 8f) * 0.02f; m.dy += smoothNoise(p * 8f + 3f) * 0.02f; m.rot += smoothNoise(p * 6f + 5f) * 1.5f; m.scale *= 1.06f
        },
        AnimDef("co_kenburns", "Zoom Lento", AnimKind.COMBO) { p, m -> m.scale *= 1f + 0.2f * ease(p) },
    )

    private val byId: Map<String, AnimDef> = (inAnims + outAnims + combos).associateBy { it.id }

    fun get(id: String?): AnimDef? = id?.let { byId[it] }
}

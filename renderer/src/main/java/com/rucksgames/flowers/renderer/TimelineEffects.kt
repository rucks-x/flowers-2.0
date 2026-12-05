package com.rucksgames.flowers.renderer

import android.graphics.Matrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.MatrixTransformation
import com.rucksgames.flowers.core.anim.FrameEval
import com.rucksgames.flowers.core.anim.FrameMod
import com.rucksgames.flowers.core.model.VideoClip
import com.rucksgames.flowers.effects.ClipEffects
import com.rucksgames.flowers.effects.LookEffect

/**
 * Transformação geométrica da composição, avaliada pelo tempo global: quadros-chave,
 * espelhamento, animações, efeitos de movimento e transições.
 */
@UnstableApi
class TimelineGeometryEffect(
    private val clips: List<VideoClip>,
    /** largura / altura da saída */
    private val aspect: Float,
) : MatrixTransformation {
    private val matrix = Matrix()
    private val mod = FrameMod()

    override fun getMatrix(presentationTimeUs: Long): Matrix {
        matrix.reset()
        val pos = FrameEval.evaluate(clips, presentationTimeUs, mod) ?: return matrix
        apply(matrix, mod, pos.clip.flipH, pos.clip.flipV, aspect)
        return matrix
    }

    companion object {
        /** Monta a matriz em coordenadas normalizadas (-1..1), corrigindo a proporção na rotação. */
        fun apply(m: Matrix, f: FrameMod, flipH: Boolean, flipV: Boolean, aspect: Float) {
            if (flipH || flipV) m.postScale(if (flipH) -1f else 1f, if (flipV) -1f else 1f)
            m.postScale(aspect, 1f)
            if (f.rot != 0f) m.postRotate(-f.rot)
            m.postScale(f.scale / aspect, f.scale)
            m.postTranslate(f.dx * 2f, -f.dy * 2f)
        }
    }
}

/** Shader de estilo da composição (escurecer/clarear, desfoque, glitch, VHS, cortina...). */
@UnstableApi
object TimelineStyle {
    fun effect(clips: List<VideoClip>): LookEffect {
        val mod = FrameMod()
        return LookEffect { timeUs, u ->
            FrameEval.evaluate(clips, timeUs, mod)
            ClipEffects.fillStyleUniforms(mod, u)
        }
    }
}

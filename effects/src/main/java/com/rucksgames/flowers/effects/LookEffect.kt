package com.rucksgames.flowers.effects

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/** Valores enviados ao shader em cada quadro. */
class LookUniforms {
    val a = FloatArray(4)
    val b = FloatArray(4)
    val c = FloatArray(4)
    val hsl = Array(11) { FloatArray(3) }
    val key = FloatArray(4)
    val keyP = FloatArray(4)
    val mask = FloatArray(4)
    val maskG = floatArrayOf(0.5f, 0.5f, 0.5f, 0.5f)
    val fx1 = FloatArray(4)
    val fx2 = FloatArray(4)
    val fx3 = FloatArray(4)
    val fx4 = FloatArray(4)
    val bg = FloatArray(3)
}

/**
 * Efeito de GPU próprio do Flowers. [provider] devolve os uniforms do quadro
 * (constantes para ajustes do clipe; variáveis no tempo para efeitos e transições).
 */
@UnstableApi
class LookEffect(private val provider: (presentationTimeUs: Long, out: LookUniforms) -> Unit) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = LookShaderProgram(provider, useHdr)
}

@UnstableApi
private class LookShaderProgram(
    private val provider: (Long, LookUniforms) -> Unit,
    useHdr: Boolean,
) : BaseGlShaderProgram(useHdr, 1) {

    private val program: GlProgram
    private val u = LookUniforms()
    private var width = 1
    private var height = 1

    init {
        try {
            program = GlProgram(LookShader.VERTEX, LookShader.FRAGMENT)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
        program.setBufferAttribute(
            "aFramePosition",
            GlUtil.getNormalizedCoordinateBounds(),
            GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
        )
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        width = inputWidth.coerceAtLeast(1)
        height = inputHeight.coerceAtLeast(1)
        return Size(inputWidth, inputHeight)
    }

    private fun set(name: String, v: FloatArray) = program.setFloatsUniformIfPresent(name, v)

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            provider(presentationTimeUs, u)
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            set("uTexel", floatArrayOf(1f / width, 1f / height))
            set("uTime", floatArrayOf((presentationTimeUs % 3_600_000_000L) / 1_000_000f))
            set("uAspect", floatArrayOf(width.toFloat() / height))
            set("uA", u.a); set("uB", u.b); set("uC", u.c)
            for (i in 0 until 11) set("uH$i", u.hsl[i])
            set("uKey", u.key); set("uKeyP", u.keyP)
            set("uMask", u.mask); set("uMaskG", u.maskG)
            set("uFx1", u.fx1); set("uFx2", u.fx2); set("uFx3", u.fx3); set("uFx4", u.fx4)
            set("uBg", u.bg)
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun release() {
        super.release()
        try {
            program.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }
}

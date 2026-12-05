package com.rucksgames.flowers.effects

import android.graphics.Color
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.RgbMatrix
import com.rucksgames.flowers.core.anim.FilterPresets
import com.rucksgames.flowers.core.anim.FrameMod
import com.rucksgames.flowers.core.model.HslBand
import com.rucksgames.flowers.core.model.MaskType
import com.rucksgames.flowers.core.model.VideoClip

/** Converte ajustes, predefinições, HSL, chroma key e máscara de um clipe em efeitos de GPU. */
@UnstableApi
object ClipEffects {

    fun colorEffects(clip: VideoClip): List<Effect> {
        val out = mutableListOf<Effect>()
        val c = clip.color
        if (c.brightness != 0f) out += Brightness(c.brightness.coerceIn(-1f, 1f))
        if (c.contrast != 0f) out += Contrast(c.contrast.coerceIn(-1f, 1f))
        if (c.saturation != 0f || c.hue != 0f || c.lightness != 0f) {
            out += HslAdjustment.Builder()
                .adjustHue(c.hue)
                .adjustSaturation(c.saturation.coerceIn(-100f, 100f))
                .adjustLightness(c.lightness.coerceIn(-100f, 100f))
                .build()
        }
        ColorMatrices.forFilter(clip.filter, clip.filterIntensity)?.let { out += StaticRgbMatrix(it) }
        val preset = FilterPresets.get(clip.presetId)
        if (preset != null) out += StaticRgbMatrix(ColorMatrices.forPreset(preset, clip.filterIntensity))
        if (needsLook(clip)) {
            val u = LookUniforms()
            fillClipUniforms(clip, u)
            out += LookEffect { _, dst -> copy(u, dst) }
        }
        return out
    }

    private fun needsLook(clip: VideoClip): Boolean {
        val p = FilterPresets.get(clip.presetId)
        return !clip.look.isIdentity || clip.chroma.enabled || clip.mask.type != MaskType.NONE ||
            (p != null && (p.vignette != 0f || p.fade != 0f || p.grain != 0f))
    }

    fun fillClipUniforms(clip: VideoClip, u: LookUniforms) {
        val l = clip.look
        val p = FilterPresets.get(clip.presetId)
        val k = clip.filterIntensity.coerceIn(0f, 1f)
        u.a[0] = l.temperature; u.a[1] = l.tint; u.a[2] = l.highlights; u.a[3] = l.shadows
        u.b[0] = l.whites; u.b[1] = l.blacks
        u.b[2] = (l.fade + (p?.fade ?: 0f) * k).coerceIn(0f, 1f)
        u.b[3] = (l.vignette + (p?.vignette ?: 0f) * k).coerceIn(-1f, 1f)
        u.c[0] = (l.grain + (p?.grain ?: 0f) * k).coerceIn(0f, 1f)
        u.c[1] = l.sharpen; u.c[2] = l.blur; u.c[3] = l.denoise
        for (i in 0 until HslBand.entries.size) {
            val h = l.hsl.getOrNull(i)
            u.hsl[i][0] = h?.hue ?: 0f; u.hsl[i][1] = h?.sat ?: 0f; u.hsl[i][2] = h?.light ?: 0f
        }
        val ch = clip.chroma
        u.key[0] = Color.red(ch.color) / 255f; u.key[1] = Color.green(ch.color) / 255f; u.key[2] = Color.blue(ch.color) / 255f
        u.key[3] = if (ch.enabled) 1f else 0f
        u.keyP[0] = ch.strength; u.keyP[1] = ch.softness; u.keyP[2] = ch.spill
        val m = clip.mask
        u.mask[0] = m.type.ordinal.toFloat(); u.mask[1] = if (m.invert) 1f else 0f
        u.mask[2] = m.feather; u.mask[3] = Math.toRadians(m.rotation.toDouble()).toFloat()
        u.maskG[0] = m.cx; u.maskG[1] = m.cy; u.maskG[2] = m.w; u.maskG[3] = m.h
    }

    /** Uniforms de estilo (efeitos/animações/transições) a partir de um [FrameMod]. */
    fun fillStyleUniforms(m: FrameMod, u: LookUniforms) {
        u.a.fill(0f); u.b.fill(0f); u.c.fill(0f); u.key.fill(0f); u.mask.fill(0f)
        for (h in u.hsl) h.fill(0f)
        u.c[2] = m.blur.coerceIn(0f, 1f)
        u.fx1[0] = m.dark.coerceIn(0f, 1f); u.fx1[1] = m.white.coerceIn(0f, 1f); u.fx1[2] = m.rgbSplit; u.fx1[3] = m.scan
        u.fx2[0] = m.noise; u.fx2[1] = m.glitch; u.fx2[2] = m.posterize.coerceIn(0f, 1f); u.fx2[3] = m.invert.coerceIn(0f, 1f)
        u.fx3[0] = m.mono.coerceIn(0f, 1f); u.fx3[1] = m.mirror; u.fx3[2] = m.wave; u.fx3[3] = m.redTint.coerceIn(0f, 1f)
        u.fx4[0] = m.wipe
    }

    private fun copy(src: LookUniforms, dst: LookUniforms) {
        src.a.copyInto(dst.a); src.b.copyInto(dst.b); src.c.copyInto(dst.c)
        for (i in src.hsl.indices) src.hsl[i].copyInto(dst.hsl[i])
        src.key.copyInto(dst.key); src.keyP.copyInto(dst.keyP); src.mask.copyInto(dst.mask); src.maskG.copyInto(dst.maskG)
        src.fx1.copyInto(dst.fx1); src.fx2.copyInto(dst.fx2); src.fx3.copyInto(dst.fx3); src.fx4.copyInto(dst.fx4)
        src.bg.copyInto(dst.bg)
    }
}

/** Matriz de cor constante. */
@UnstableApi
class StaticRgbMatrix(private val matrix: FloatArray) : RgbMatrix {
    override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray = matrix
}

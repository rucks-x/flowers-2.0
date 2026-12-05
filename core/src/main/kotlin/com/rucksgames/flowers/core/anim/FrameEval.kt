package com.rucksgames.flowers.core.anim

import com.rucksgames.flowers.core.model.TransitionType
import com.rucksgames.flowers.core.model.VideoClip
import com.rucksgames.flowers.core.timeline.ClipPosition
import com.rucksgames.flowers.core.timeline.Keyframes
import com.rucksgames.flowers.core.timeline.TimelineMath
import com.rucksgames.flowers.core.timeline.TransitionState

/**
 * Avalia, para um instante global, tudo o que muda quadro a quadro:
 * quadros-chave, animações de entrada/saída/combo, efeitos de vídeo e transições.
 * O mesmo cálculo é usado na prévia e na exportação.
 */
object FrameEval {

    fun evaluate(clips: List<VideoClip>, timeUs: Long, m: FrameMod): ClipPosition? {
        m.reset()
        val pos = TimelineMath.positionAt(clips, timeUs) ?: return null
        val clip = pos.clip
        val base = Keyframes.evaluate(clip, pos.localUs)
        m.scale = base.scale
        m.dx = base.offsetX
        m.dy = base.offsetY
        m.rot = base.rotation
        applyAnims(clip, pos.localUs, m)
        val tSec = pos.localUs / 1_000_000f
        for (fx in clip.effects) {
            FxPresets.get(fx.id)?.apply?.invoke(tSec * fx.speed, fx.intensity.coerceIn(0f, 1f), m)
        }
        applyTransition(TimelineMath.transitionAt(clips, timeUs), m)
        return pos
    }

    private fun applyAnims(clip: VideoClip, localUs: Long, m: FrameMod) {
        val dur = clip.outputDurationUs.coerceAtLeast(1)
        val combo = AnimPresets.get(clip.animCombo?.id)
        if (combo != null) {
            combo.apply(localUs.toFloat() / dur, m)
            return
        }
        clip.animIn?.let { a ->
            val def = AnimPresets.get(a.id)
            val d = a.durationUs.coerceIn(1, dur)
            if (def != null && localUs < d) def.apply(localUs.toFloat() / d, m)
        }
        clip.animOut?.let { a ->
            val def = AnimPresets.get(a.id)
            val d = a.durationUs.coerceIn(1, dur)
            val start = dur - d
            if (def != null && localUs >= start) def.apply((localUs - start).toFloat() / d, m)
        }
    }

    fun applyTransition(s: TransitionState?, m: FrameMod) {
        if (s == null) return
        val a = s.amount.coerceIn(0f, 1f)
        val sign = if (s.outgoing) -1f else 1f
        when (s.type) {
            TransitionType.NONE -> {}
            TransitionType.FADE_BLACK -> m.dark = maxOf(m.dark, a)
            TransitionType.FADE_WHITE -> m.white = maxOf(m.white, a)
            TransitionType.ZOOM -> m.scale *= 1f + 0.6f * a
            TransitionType.SLIDE -> m.dx += if (s.outgoing) -a else a
            TransitionType.SLIDE_RIGHT -> m.dx += if (s.outgoing) a else -a
            TransitionType.SLIDE_UP -> m.dy += if (s.outgoing) -a else a
            TransitionType.SLIDE_DOWN -> m.dy += if (s.outgoing) a else -a
            TransitionType.BLUR -> m.blur = maxOf(m.blur, a)
            TransitionType.GLITCH -> { m.glitch = maxOf(m.glitch, a); m.rgbSplit = maxOf(m.rgbSplit, a * 1.5f); m.noise = maxOf(m.noise, a * 0.4f) }
            TransitionType.SPIN -> { m.rot += sign * 180f * a; m.scale *= 1f + 0.5f * a; m.blur = maxOf(m.blur, a * 0.5f) }
            TransitionType.FLASH -> m.white = maxOf(m.white, if (a > 0.6f) 1f else a * 0.8f)
            TransitionType.SHAKE_ZOOM -> {
                m.scale *= 1f + 0.35f * a
                m.dx += smoothNoise(a * 40f) * 0.05f * a
                m.dy += smoothNoise(a * 40f + 3f) * 0.05f * a
            }
            TransitionType.WHIP -> { m.dx += (if (s.outgoing) -1f else 1f) * a * 0.8f; m.blur = maxOf(m.blur, a) }
            TransitionType.WIPE -> m.wipe = maxOf(m.wipe, if (s.outgoing) a else -a)
            TransitionType.PULSE -> { m.scale *= 1f + 0.25f * a; m.white = maxOf(m.white, 0.35f * a); m.redTint = maxOf(m.redTint, 0.4f * a) }
        }
    }

    /** Transições que precisam do efeito de geometria. */
    fun needsGeometry(clips: List<VideoClip>): Boolean = clips.any { c ->
        !c.transform.isIdentity || c.keyframes.isNotEmpty() || c.flipH || c.flipV ||
            c.animIn != null || c.animOut != null || c.animCombo != null || c.effects.isNotEmpty() ||
            c.transitionOut.type != TransitionType.NONE
    }

    fun needsStyle(clips: List<VideoClip>): Boolean = clips.any { c ->
        c.animIn != null || c.animOut != null || c.animCombo != null || c.effects.isNotEmpty() ||
            c.transitionOut.type != TransitionType.NONE
    }
}

package com.rucksgames.flowers.core

import com.rucksgames.flowers.core.model.AudioClip
import com.rucksgames.flowers.core.model.AspectRatio
import com.rucksgames.flowers.core.model.Keyframe
import com.rucksgames.flowers.core.model.MediaType
import com.rucksgames.flowers.core.model.Project
import com.rucksgames.flowers.core.model.TextItem
import com.rucksgames.flowers.core.model.Transform
import com.rucksgames.flowers.core.model.Transition
import com.rucksgames.flowers.core.model.TransitionType
import com.rucksgames.flowers.core.model.VideoClip
import com.rucksgames.flowers.core.ops.History
import com.rucksgames.flowers.core.ops.ProjectOps
import com.rucksgames.flowers.core.subtitle.Srt
import com.rucksgames.flowers.core.timeline.Keyframes
import com.rucksgames.flowers.core.timeline.TimelineMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectOpsTest {

    private fun clip(id: String, durS: Int) = VideoClip(
        id = id, uri = "content://$id", type = MediaType.VIDEO, sourceDurationUs = durS * 1_000_000L,
    )

    private fun project(vararg clips: VideoClip) = Project(id = "p", name = "teste", clips = clips.toList())

    @Test
    fun splitCreatesTwoClipsWithSameTotalDuration() {
        val p = project(clip("a", 10))
        val r = ProjectOps.splitAt(p, 4_000_000L)
        assertEquals(2, r.clips.size)
        assertEquals(4_000_000L, r.clips[0].outputDurationUs)
        assertEquals(6_000_000L, r.clips[1].outputDurationUs)
        assertEquals(p.durationUs, r.durationUs)
        assertEquals(4_000_000L, r.clips[1].trimStartUs)
    }

    @Test
    fun splitRespectsSpeed() {
        val p = ProjectOps.setSpeed(project(clip("a", 10)), 0, 2f) // 5 s na saída
        assertEquals(5_000_000L, p.durationUs)
        val r = ProjectOps.splitAt(p, 1_000_000L)
        assertEquals(2_000_000L, r.clips[1].trimStartUs)
        assertEquals(5_000_000L, r.durationUs)
    }

    @Test
    fun splitAtEdgeIsIgnored() {
        val p = project(clip("a", 10))
        assertEquals(1, ProjectOps.splitAt(p, 50_000L).clips.size)
    }

    @Test
    fun splitDividesKeyframes() {
        val c = clip("a", 10).copy(
            keyframes = listOf(Keyframe(1_000_000L, Transform(scale = 1f)), Keyframe(8_000_000L, Transform(scale = 2f))),
        )
        val r = ProjectOps.splitAt(project(c), 5_000_000L)
        assertEquals(1, r.clips[0].keyframes.size)
        assertEquals(3_000_000L, r.clips[1].keyframes[0].timeUs)
    }

    @Test
    fun positionAndTrim() {
        val p = project(clip("a", 3), clip("b", 4))
        val pos = TimelineMath.positionAt(p.clips, 3_500_000L)
        assertNotNull(pos)
        assertEquals(1, pos!!.index)
        assertEquals(500_000L, pos.localUs)
        val t = ProjectOps.trimStartToTime(p, 3_500_000L)
        assertEquals(500_000L, t.clips[1].trimStartUs)
        val e = ProjectOps.trimEndToTime(p, 1_000_000L)
        assertEquals(1_000_000L, e.clips[0].trimEndUs)
    }

    @Test
    fun trimIsClamped() {
        val c = clip("a", 5)
        assertEquals(5_000_000L, ProjectOps.setTrimEnd(c, 99_000_000L).trimEndUs)
        assertEquals(0L, ProjectOps.setTrimStart(c, -10L).trimStartUs)
        assertTrue(ProjectOps.setTrimStart(c, 5_000_000L).trimmedDurationUs >= ProjectOps.MIN_CLIP_US)
    }

    @Test
    fun moveDeleteDuplicate() {
        val p = project(clip("a", 1), clip("b", 1), clip("c", 1))
        assertEquals(listOf("b", "c", "a"), ProjectOps.moveClip(p, 0, 2).clips.map { it.id })
        assertEquals(listOf("a", "c"), ProjectOps.deleteClip(p, 1).clips.map { it.id })
        assertEquals(4, ProjectOps.duplicateClip(p, 0).clips.size)
    }

    @Test
    fun transitionsAreEvaluatedAroundBoundary() {
        val a = clip("a", 2).copy(transitionOut = Transition(TransitionType.FADE_BLACK, 1_000_000L))
        val clips = listOf(a, clip("b", 2))
        assertNull(TimelineMath.transitionAt(clips, 1_000_000L))
        val out = TimelineMath.transitionAt(clips, 1_750_000L)!!
        assertTrue(out.outgoing)
        assertEquals(0.5f, out.amount, 0.01f)
        val inc = TimelineMath.transitionAt(clips, 2_250_000L)!!
        assertFalse(inc.outgoing)
        assertEquals(0.5f, inc.amount, 0.01f)
    }

    @Test
    fun keyframeInterpolation() {
        val c = clip("a", 4).copy(
            keyframes = listOf(Keyframe(0, Transform(scale = 1f)), Keyframe(2_000_000L, Transform(scale = 3f))),
        )
        assertEquals(1f, Keyframes.evaluate(c, 0).scale, 0.001f)
        assertEquals(2f, Keyframes.evaluate(c, 1_000_000L).scale, 0.001f)
        assertEquals(3f, Keyframes.evaluate(c, 3_000_000L).scale, 0.001f)
    }

    @Test
    fun historyUndoRedo() {
        var h = History<Int>()
        h = h.record(1)
        h = h.record(2)
        val (h2, prev) = h.undo(3)!!
        assertEquals(2, prev)
        val (h3, next) = h2.redo(prev)!!
        assertEquals(3, next)
        assertTrue(h3.canUndo)
        assertFalse(h3.canRedo)
    }

    @Test
    fun musicIsFittedToVideo() {
        val p = project(clip("a", 10)).copy(
            music = listOf(AudioClip("m", "u", "m", 30_000_000L)),
        )
        val fitted = ProjectOps.musicFittedToVideo(p)
        assertEquals(10_000_000L, fitted.sumOf { it.durationUs })
    }

    @Test
    fun textsAreClamped() {
        val p = project(clip("a", 5))
        val r = ProjectOps.addText(p, TextItem("t", "Olá", 4_000_000L, 9_000_000L))
        assertEquals(5_000_000L, r.texts[0].endUs)
        val del = ProjectOps.deleteClip(r, 0)
        assertEquals(1, del.texts.size) // projeto vazio não descarta textos
    }

    @Test
    fun srtRoundTrip() {
        val srt = "1\n00:00:01,500 --> 00:00:03,000\nOlá <i>mundo</i>\n\n2\n00:01:00,000 --> 00:01:02,250\nLinha 1\nLinha 2\n"
        val cues = Srt.parse(srt)
        assertEquals(2, cues.size)
        assertEquals(1_500_000L, cues[0].startUs)
        assertEquals("Olá mundo", cues[0].text)
        assertEquals("Linha 1\nLinha 2", cues[1].text)
        assertEquals(cues, Srt.parse(Srt.write(cues)))
    }

    @Test
    fun aspectSizes() {
        assertEquals(Pair(1920, 1080), AspectRatio.R16_9.sizeForShortSide(1080))
        assertEquals(Pair(1080, 1920), AspectRatio.R9_16.sizeForShortSide(1080))
        assertEquals(Pair(640, 360), AspectRatio.R16_9.sizeForShortSide(360))
        val (w, h) = AspectRatio.R21_9.sizeForShortSide(1080)
        assertEquals(0, w % 2); assertEquals(0, h % 2)
    }

    @Test
    fun speedCurveRoundTrip() {
        val c = clip("a", 10).copy(speedCurve = listOf(com.rucksgames.flowers.core.model.SpeedPoint(0f, 0.5f), com.rucksgames.flowers.core.model.SpeedPoint(1f, 4f)))
        val out = c.outputDurationUs
        assertTrue(out < 10_000_000L)
        assertTrue(kotlin.math.abs(c.trimEndUs - c.sourceTimeAt(out)) < 1_000L)
        val mid = c.sourceTimeAt(out / 2)
        assertTrue(mid in 1L until 10_000_000L)
    }

    @Test
    fun extractAudioAndLanes() {
        val p = project(clip("a", 4), clip("b", 6))
        val (r, audio) = ProjectOps.extractAudio(p, 1)
        assertNotNull(audio)
        assertEquals(4_000_000L, audio!!.startUs)
        assertTrue(r.clips[1].muted)
        val seqs = ProjectOps.audioSequences(r)
        assertEquals(1, seqs.size)
        assertEquals(10_000_000L, seqs[0].sumOf { it.durationUs })
        val split = ProjectOps.splitAudio(r, audio.id, 6_000_000L)
        assertEquals(2, split.music.size)
        assertEquals(6_000_000L, split.music.sumOf { it.durationUs })
    }

    @Test
    fun loopMusicFillsVideo() {
        val p = project(clip("a", 10)).copy(music = listOf(AudioClip("m", "u", "m", 3_000_000L)), musicLoop = true)
        val seq = ProjectOps.audioSequences(p)[0]
        assertEquals(10_000_000L, seq.sumOf { it.durationUs })
        assertTrue(seq.count { it is ProjectOps.AudioSlot.Item } >= 4)
    }

    @Test
    fun frameEvalAppliesAnimAndTransition() {
        val a = clip("a", 2).copy(
            animIn = com.rucksgames.flowers.core.model.ClipAnim("in_emerge", 1_000_000L),
            transitionOut = Transition(TransitionType.FADE_BLACK, 1_000_000L),
        )
        val clips = listOf(a, clip("b", 2))
        val m = com.rucksgames.flowers.core.anim.FrameMod()
        com.rucksgames.flowers.core.anim.FrameEval.evaluate(clips, 0L, m)
        assertEquals(1f, m.dark, 0.01f)
        com.rucksgames.flowers.core.anim.FrameEval.evaluate(clips, 1_000_000L, m)
        assertEquals(0f, m.dark, 0.01f)
        com.rucksgames.flowers.core.anim.FrameEval.evaluate(clips, 1_999_000L, m)
        assertTrue(m.dark > 0.9f)
    }

    @Test
    fun presetsAreUnique() {
        val ids = com.rucksgames.flowers.core.anim.AnimPresets.inAnims.map { it.id } +
            com.rucksgames.flowers.core.anim.AnimPresets.outAnims.map { it.id } +
            com.rucksgames.flowers.core.anim.AnimPresets.combos.map { it.id } +
            com.rucksgames.flowers.core.anim.FxPresets.all.map { it.id } +
            com.rucksgames.flowers.core.anim.FilterPresets.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun beatsAreDetected() {
        val env = FloatArray(200) { i -> if (i % 25 == 0) 1f else 0.1f }
        val beats = com.rucksgames.flowers.core.timeline.BeatDetect.detect(env, 20_000L)
        assertTrue(beats.size >= 6)
        assertEquals(500_000L, beats[1] - beats[0])
    }

    @Test
    fun sceneSplit() {
        val p = project(clip("a", 10))
        val r = ProjectOps.splitAtSourceTimes(p, 0, listOf(2_000_000L, 7_000_000L, 9_990_000L))
        assertEquals(3, r.clips.size)
        assertEquals(p.durationUs, r.durationUs)
    }
}

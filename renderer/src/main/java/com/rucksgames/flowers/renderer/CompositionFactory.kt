package com.rucksgames.flowers.renderer

import android.net.Uri
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import com.google.common.collect.ImmutableList
import com.rucksgames.flowers.audio.AudioEffects
import com.rucksgames.flowers.core.model.AudioClip
import com.rucksgames.flowers.core.model.FitMode
import com.rucksgames.flowers.core.model.MediaType
import com.rucksgames.flowers.core.model.Project
import com.rucksgames.flowers.core.model.VideoClip
import com.rucksgames.flowers.core.ops.ProjectOps
import com.rucksgames.flowers.effects.ClipEffects
import com.rucksgames.flowers.audio.CurveSpeedProvider
import com.rucksgames.flowers.core.anim.FrameEval
import java.io.File

/** Destino da composição: a mesma descrição gera a prévia e o arquivo exportado. */
data class RenderTarget(
    val width: Int,
    val height: Int,
    val fps: Int? = null,
    val forPreview: Boolean,
    val useProxies: Boolean = false,
)

/**
 * Converte o modelo do projeto (não destrutivo) em uma [Composition] do Media3.
 * Prévia e exportação usam exatamente o mesmo pipeline de efeitos; muda apenas a resolução.
 */
@UnstableApi
object CompositionFactory {

    fun build(project: Project, target: RenderTarget, silence: File? = null): Composition? {
        if (project.clips.isEmpty()) return null
        val items = project.clips.map { editedItem(it, target) }
        val sequences = mutableListOf(EditedMediaItemSequence(items, false))
        for (lane in ProjectOps.audioSequences(project)) {
            val hasGap = lane.any { it is ProjectOps.AudioSlot.Gap }
            if (hasGap && silence == null) continue
            val laneItems = mutableListOf<EditedMediaItem>()
            for (slot in lane) {
                when (slot) {
                    is ProjectOps.AudioSlot.Item -> laneItems += musicItem(slot.clip)
                    is ProjectOps.AudioSlot.Gap -> laneItems += silenceItems(silence!!, slot.durationUs)
                }
            }
            if (laneItems.isNotEmpty()) sequences += EditedMediaItemSequence(laneItems, false)
        }

        val compositionEffects = mutableListOf<Effect>()
        val clips = project.clips
        if (FrameEval.needsGeometry(clips)) {
            compositionEffects += TimelineGeometryEffect(clips, target.width.toFloat() / target.height)
        }
        if (FrameEval.needsStyle(clips)) {
            compositionEffects += TimelineStyle.effect(clips)
        }
        if (project.texts.isNotEmpty()) {
            compositionEffects += OverlayEffect(ImmutableList.of<TextureOverlay>(TextLayerOverlay(project.texts)))
        }
        if (!target.forPreview && target.fps != null && target.fps > 0) {
            compositionEffects += FrameDropEffect.createDefaultFrameDropEffect(target.fps.toFloat())
        }

        return Composition.Builder(sequences)
            .setEffects(Effects(emptyList(), compositionEffects))
            .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            .experimentalSetForceAudioTrack(true)
            .build()
    }

    private fun editedItem(clip: VideoClip, target: RenderTarget): EditedMediaItem {
        val layout = if (clip.fit == FitMode.FILL) Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP else Presentation.LAYOUT_SCALE_TO_FIT
        val video = mutableListOf<Effect>()
        val audio = mutableListOf<AudioProcessor>()

        val gain = if (clip.muted) 0f else clip.volume
        AudioEffects.volume(gain)?.let { audio += it }

        if (clip.type == MediaType.IMAGE) {
            video += Presentation.createForWidthAndHeight(target.width, target.height, layout)
            video += ClipEffects.colorEffects(clip)
            val mediaItem = MediaItem.Builder()
                .setUri(Uri.parse(clip.uri))
                .setImageDurationMs((clip.trimmedDurationUs / 1000).coerceAtLeast(100))
                .build()
            return EditedMediaItem.Builder(mediaItem)
                .setFrameRate(30)
                .setEffects(Effects(audio, video))
                .build()
        }

        val curve = clip.speedCurve
        if (!curve.isNullOrEmpty()) {
            if (clip.hasAudio) {
                val (proc, effect) = AudioEffects.curve(clip.trimmedDurationUs, curve)
                audio += proc
                video += effect
            } else {
                video += SpeedChangeEffect(CurveSpeedProvider(clip.trimmedDurationUs, curve))
            }
        } else if (clip.speed != 1f) {
            if (clip.hasAudio) {
                AudioEffects.speed(clip.speed)?.let { (proc, effect) ->
                    audio += proc
                    video += effect
                }
                if (clip.pitchWithSpeed) AudioEffects.pitch(clip.speed)?.let { audio += it }
            } else {
                video += SpeedChangeEffect(clip.speed)
            }
        }
        video += Presentation.createForWidthAndHeight(target.width, target.height, layout)
        video += ClipEffects.colorEffects(clip)

        val proxy = clip.proxyPath?.let { File(it) }
        val uri = if (target.forPreview && target.useProxies && proxy != null && proxy.exists()) {
            Uri.fromFile(proxy)
        } else {
            Uri.parse(clip.uri)
        }
        val mediaItem = MediaItem.Builder()
            .setUri(uri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(clip.trimStartUs / 1000)
                    .setEndPositionMs(clip.trimEndUs / 1000)
                    .build(),
            )
            .build()
        return EditedMediaItem.Builder(mediaItem)
            .setDurationUs(clip.sourceDurationUs.coerceAtLeast(1))
            .setEffects(Effects(audio, video))
            .build()
    }

    private fun musicItem(m: AudioClip): EditedMediaItem {
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(m.uri))
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(m.trimStartUs / 1000)
                    .setEndPositionMs(m.trimEndUs / 1000)
                    .build(),
            )
            .build()
        val audio = mutableListOf<AudioProcessor>()
        AudioEffects.volume(m.volume)?.let { audio += it }
        if (m.speed != 1f) AudioEffects.speed(m.speed)?.let { audio += it.first }
        AudioEffects.pitch(m.voice.pitch)?.let { audio += it }
        return EditedMediaItem.Builder(mediaItem)
            .setRemoveVideo(true)
            .setDurationUs(m.sourceDurationUs.coerceAtLeast(1))
            .setEffects(Effects(audio, emptyList()))
            .build()
    }

    /** Silêncio de [durationUs], em pedaços de até 10 s do arquivo WAV. */
    private fun silenceItems(file: File, durationUs: Long): List<EditedMediaItem> {
        val out = mutableListOf<EditedMediaItem>()
        var left = durationUs
        while (left > 1_000L) {
            val chunk = minOf(left, SilenceFile.DURATION_US)
            val mediaItem = MediaItem.Builder()
                .setUri(Uri.fromFile(file))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder().setEndPositionMs((chunk / 1000).coerceAtLeast(1)).build(),
                )
                .build()
            out += EditedMediaItem.Builder(mediaItem)
                .setRemoveVideo(true)
                .setDurationUs(SilenceFile.DURATION_US)
                .build()
            left -= chunk
        }
        return out
    }
}

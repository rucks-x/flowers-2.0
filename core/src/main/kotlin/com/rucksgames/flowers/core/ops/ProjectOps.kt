package com.rucksgames.flowers.core.ops

import com.rucksgames.flowers.core.model.AudioClip
import com.rucksgames.flowers.core.model.AudioKind
import com.rucksgames.flowers.core.model.SpeedPoint
import com.rucksgames.flowers.core.model.Ids
import com.rucksgames.flowers.core.model.MediaType
import com.rucksgames.flowers.core.model.Project
import com.rucksgames.flowers.core.model.TextItem
import com.rucksgames.flowers.core.model.Transition
import com.rucksgames.flowers.core.model.VideoClip
import com.rucksgames.flowers.core.timeline.TimelineMath

/** Operações puras (não destrutivas) sobre o projeto. Cada uma devolve um novo Project. */
object ProjectOps {

    /** Duração mínima de um trecho (100 ms). */
    const val MIN_CLIP_US = 100_000L

    /** Duração padrão de imagens inseridas. */
    const val DEFAULT_IMAGE_US = 3_000_000L

    /** Limite para esticar imagens. */
    const val IMAGE_MAX_US = 3_600_000_000L

    fun addClips(project: Project, newClips: List<VideoClip>, atIndex: Int = project.clips.size): Project {
        val idx = atIndex.coerceIn(0, project.clips.size)
        val list = project.clips.toMutableList()
        list.addAll(idx, newClips)
        return project.copy(clips = list)
    }

    fun updateClip(project: Project, index: Int, f: (VideoClip) -> VideoClip): Project {
        if (index !in project.clips.indices) return project
        val list = project.clips.toMutableList()
        list[index] = f(list[index])
        return project.copy(clips = list)
    }

    fun deleteClip(project: Project, index: Int): Project {
        if (index !in project.clips.indices) return project
        return clampTexts(project.copy(clips = project.clips.filterIndexed { i, _ -> i != index }))
    }

    fun duplicateClip(project: Project, index: Int): Project {
        if (index !in project.clips.indices) return project
        val copy = project.clips[index].copy(id = Ids.new())
        return addClips(project, listOf(copy), index + 1)
    }

    fun moveClip(project: Project, from: Int, to: Int): Project {
        if (from !in project.clips.indices) return project
        val target = to.coerceIn(0, project.clips.lastIndex)
        if (from == target) return project
        val list = project.clips.toMutableList()
        val item = list.removeAt(from)
        list.add(target, item)
        return project.copy(clips = list)
    }

    /** Divide o clipe [index] no tempo local de saída [localUs]. */
    fun splitClip(project: Project, index: Int, localUs: Long): Project {
        if (index !in project.clips.indices) return project
        val clip = project.clips[index]
        if (localUs < MIN_CLIP_US || clip.outputDurationUs - localUs < MIN_CLIP_US) return project
        val cutSource = clip.sourceTimeAt(localUs)
        val first = clip.copy(
            trimEndUs = cutSource,
            keyframes = clip.keyframes.filter { it.timeUs <= localUs },
            transitionOut = Transition(),
        )
        val second = clip.copy(
            id = Ids.new(),
            trimStartUs = cutSource,
            keyframes = clip.keyframes.filter { it.timeUs >= localUs }
                .map { it.copy(timeUs = it.timeUs - localUs) },
        )
        val list = project.clips.toMutableList()
        list[index] = first
        list.add(index + 1, second)
        return project.copy(clips = list)
    }

    /** Divide o clipe que estiver sob o instante global [timeUs]. */
    fun splitAt(project: Project, timeUs: Long): Project {
        val pos = TimelineMath.positionAt(project.clips, timeUs) ?: return project
        return splitClip(project, pos.index, pos.localUs)
    }

    /** Divide o clipe em todos os tempos de origem informados. */
    fun splitAtSourceTimes(project: Project, index: Int, sourceTimesUs: List<Long>): Project {
        if (index !in project.clips.indices) return project
        val clip = project.clips[index]
        val cuts = sourceTimesUs
            .filter { it > clip.trimStartUs + MIN_CLIP_US && it < clip.trimEndUs - MIN_CLIP_US }
            .sorted()
        if (cuts.isEmpty()) return project
        val pieces = mutableListOf<VideoClip>()
        var start = clip.trimStartUs
        for ((i, c) in (cuts + clip.trimEndUs).withIndex()) {
            pieces += clip.copy(
                id = if (i == 0) clip.id else Ids.new(),
                trimStartUs = start,
                trimEndUs = c,
                keyframes = emptyList(),
                transitionOut = if (i == cuts.size) clip.transitionOut else Transition(),
            )
            start = c
        }
        val list = project.clips.toMutableList()
        list.removeAt(index)
        list.addAll(index, pieces)
        return project.copy(clips = list)
    }

    fun setTrimStart(clip: VideoClip, newStartUs: Long): VideoClip {
        val max = clip.trimEndUs - (MIN_CLIP_US * clip.speed).toLong()
        return clip.copy(trimStartUs = newStartUs.coerceIn(0L, max))
    }

    fun setTrimEnd(clip: VideoClip, newEndUs: Long): VideoClip {
        val min = clip.trimStartUs + (MIN_CLIP_US * clip.speed).toLong()
        return clip.copy(trimEndUs = newEndUs.coerceIn(min, clip.sourceDurationUs))
    }

    /** Remove do clipe tudo antes do instante global [timeUs]. */
    fun trimStartToTime(project: Project, timeUs: Long): Project {
        val pos = TimelineMath.positionAt(project.clips, timeUs) ?: return project
        return updateClip(project, pos.index) { setTrimStart(it, it.sourceTimeAt(pos.localUs)) }
    }

    /** Remove do clipe tudo depois do instante global [timeUs]. */
    fun trimEndToTime(project: Project, timeUs: Long): Project {
        val pos = TimelineMath.positionAt(project.clips, timeUs) ?: return project
        return updateClip(project, pos.index) { setTrimEnd(it, it.sourceTimeAt(pos.localUs)) }
    }

    fun setSpeed(project: Project, index: Int, speed: Float): Project =
        updateClip(project, index) { c ->
            if (c.type == MediaType.IMAGE) c else {
                val s = speed.coerceIn(0.1f, 100f)
                // Mantém quadros-chave proporcionais à nova duração.
                val ratio = c.speed / s
                c.copy(speed = s, keyframes = c.keyframes.map { it.copy(timeUs = (it.timeUs * ratio).toLong()) })
            }
        }

    // ---------- Textos ----------

    fun addText(project: Project, item: TextItem): Project = project.copy(texts = project.texts + clampText(item, project.durationUs))

    fun updateText(project: Project, id: String, f: (TextItem) -> TextItem): Project =
        project.copy(texts = project.texts.map { if (it.id == id) clampText(f(it), project.durationUs) else it })

    fun deleteText(project: Project, id: String): Project = project.copy(texts = project.texts.filter { it.id != id })

    fun moveText(item: TextItem, newStartUs: Long, projectDurationUs: Long): TextItem {
        val d = item.durationUs
        val start = newStartUs.coerceIn(0L, (projectDurationUs - d).coerceAtLeast(0L))
        return item.copy(startUs = start, endUs = start + d)
    }

    fun clampText(item: TextItem, projectDurationUs: Long): TextItem {
        if (projectDurationUs <= 0L) return item
        val start = item.startUs.coerceIn(0L, (projectDurationUs - MIN_CLIP_US).coerceAtLeast(0L))
        val end = item.endUs.coerceIn(start + MIN_CLIP_US, projectDurationUs.coerceAtLeast(start + MIN_CLIP_US))
        return item.copy(startUs = start, endUs = end)
    }

    fun clampTexts(project: Project): Project {
        val d = project.durationUs
        if (d <= 0) return project
        return project.copy(texts = project.texts.filter { it.startUs < d }.map { clampText(it, d) })
    }

    // ---------- Música ----------

    fun addMusic(project: Project, clip: AudioClip): Project = project.copy(music = project.music + clip)

    fun updateMusic(project: Project, id: String, f: (AudioClip) -> AudioClip): Project =
        project.copy(music = project.music.map { if (it.id == id) f(it) else it })

    fun deleteMusic(project: Project, id: String): Project = project.copy(music = project.music.filter { it.id != id })

    fun setSpeedCurve(project: Project, index: Int, points: List<SpeedPoint>?): Project =
        updateClip(project, index) { c -> if (c.type == MediaType.IMAGE) c else c.copy(speedCurve = points?.sortedBy { it.pos }, keyframes = emptyList()) }

    /** Substitui a mídia de um clipe mantendo a duração possível e os ajustes. */
    fun replaceClipMedia(project: Project, index: Int, replacement: VideoClip): Project =
        updateClip(project, index) { old ->
            val wanted = old.trimmedDurationUs
            val end = if (replacement.type == MediaType.IMAGE) wanted else minOf(replacement.sourceDurationUs, wanted)
            old.copy(
                uri = replacement.uri, type = replacement.type, name = replacement.name,
                sourceDurationUs = replacement.sourceDurationUs, width = replacement.width, height = replacement.height,
                hasAudio = replacement.hasAudio, trimStartUs = 0L, trimEndUs = end.coerceAtLeast(MIN_CLIP_US),
                proxyPath = null, speedCurve = if (replacement.type == MediaType.IMAGE) null else old.speedCurve,
            )
        }

    /** Congela o quadro em [timeUs]: divide o clipe e insere a imagem [frame] (duração [durationUs]). */
    fun insertFreezeFrame(project: Project, timeUs: Long, frame: VideoClip): Project {
        val pos = TimelineMath.positionAt(project.clips, timeUs) ?: return project
        val split = splitClip(project, pos.index, pos.localUs)
        val insertAt = if (split.clips.size > project.clips.size) pos.index + 1 else if (pos.localUs > pos.clip.outputDurationUs / 2) pos.index + 1 else pos.index
        return addClips(split, listOf(frame), insertAt)
    }

    // ---------- Áudio (faixas livres) ----------

    fun moveAudio(clip: AudioClip, newStartUs: Long): AudioClip = clip.copy(startUs = newStartUs.coerceAtLeast(0L))

    fun setAudioTrimStart(clip: AudioClip, newTrimStartUs: Long): AudioClip {
        val v = newTrimStartUs.coerceIn(0L, clip.trimEndUs - MIN_CLIP_US)
        // Mantém o fim no mesmo lugar da linha do tempo.
        val shift = ((v - clip.trimStartUs) / clip.speed.toDouble()).toLong()
        return clip.copy(trimStartUs = v, startUs = (clip.startUs + shift).coerceAtLeast(0L))
    }

    fun setAudioTrimEnd(clip: AudioClip, newTrimEndUs: Long): AudioClip =
        clip.copy(trimEndUs = newTrimEndUs.coerceIn(clip.trimStartUs + MIN_CLIP_US, clip.sourceDurationUs))

    fun splitAudio(project: Project, id: String, timeUs: Long): Project {
        val a = project.music.firstOrNull { it.id == id } ?: return project
        if (timeUs <= a.startUs + MIN_CLIP_US || timeUs >= a.endUs - MIN_CLIP_US) return project
        val cut = a.trimStartUs + ((timeUs - a.startUs) * a.speed.toDouble()).toLong()
        val first = a.copy(trimEndUs = cut, beats = a.beats)
        val second = a.copy(id = Ids.new(), trimStartUs = cut, startUs = timeUs)
        return project.copy(music = project.music.flatMap { if (it.id == id) listOf(first, second) else listOf(it) })
    }

    /** Extrai o áudio do clipe [index] para uma faixa própria e silencia o clipe. */
    fun extractAudio(project: Project, index: Int): Pair<Project, AudioClip?> {
        val clip = project.clips.getOrNull(index) ?: return Pair(project, null)
        if (clip.type != MediaType.VIDEO || !clip.hasAudio) return Pair(project, null)
        val start = TimelineMath.clipStarts(project.clips)[index]
        val audio = AudioClip(
            id = Ids.new(), uri = clip.uri, name = "Áudio de " + clip.name.ifBlank { "clipe ${index + 1}" },
            sourceDurationUs = clip.sourceDurationUs, trimStartUs = clip.trimStartUs, trimEndUs = clip.trimEndUs,
            volume = clip.volume, startUs = start, kind = AudioKind.EXTRACTED,
            speed = if (clip.speedCurve.isNullOrEmpty()) clip.speed else 1f, sourceClipId = clip.id,
        )
        val p = updateClip(project, index) { it.copy(muted = true) }
        return Pair(p.copy(music = p.music + audio), audio)
    }

    /** Distribui os áudios em faixas sem sobreposição (a mesma lógica da exibição e da renderização). */
    fun audioLanes(project: Project): List<List<AudioClip>> {
        val lanes = mutableListOf<MutableList<AudioClip>>()
        for (a in project.music.filter { it.durationUs > 0 }.sortedBy { it.startUs }) {
            val lane = lanes.firstOrNull { it.last().endUs <= a.startUs }
            if (lane != null) lane += a else lanes += mutableListOf(a)
        }
        return lanes
    }

    sealed interface AudioSlot {
        val durationUs: Long
        data class Item(val clip: AudioClip) : AudioSlot { override val durationUs get() = clip.durationUs }
        data class Gap(override val durationUs: Long) : AudioSlot
    }

    /**
     * Sequências de áudio prontas para renderizar: lacunas preenchidas com silêncio, tudo recortado
     * para terminar junto com o vídeo e, com repetição ligada, músicas repetidas até o fim.
     */
    fun audioSequences(project: Project): List<List<AudioSlot>> {
        val total = project.durationUs
        if (total <= 0) return emptyList()
        return audioLanes(project).mapNotNull { lane ->
            val slots = mutableListOf<AudioSlot>()
            var t = 0L
            val source = lane.toMutableList()
            var i = 0
            var guard = 0
            while (t < total && guard++ < 1000) {
                if (i >= source.size) {
                    val loopable = lane.filter { it.kind == AudioKind.MUSIC }
                    if (!project.musicLoop || loopable.isEmpty()) break
                    loopable.forEach { source += it.copy(startUs = t) }
                }
                val a = source[i++]
                val start = maxOf(a.startUs, t)
                if (start >= total) break
                if (start > t) { slots += AudioSlot.Gap(start - t); t = start }
                val remaining = total - t
                val fitted = if (a.durationUs > remaining) a.copy(trimEndUs = a.trimStartUs + (remaining * a.speed.toDouble()).toLong()) else a
                if (fitted.durationUs >= MIN_CLIP_US) { slots += AudioSlot.Item(fitted); t += fitted.durationUs }
            }
            if (t < total) slots += AudioSlot.Gap(total - t)
            if (slots.none { it is AudioSlot.Item }) null else slots
        }
    }

    /** Compatibilidade: músicas recortadas ao vídeo. */
    fun musicFittedToVideo(project: Project): List<AudioClip> =
        audioSequences(project).flatten().filterIsInstance<AudioSlot.Item>().map { it.clip }
}

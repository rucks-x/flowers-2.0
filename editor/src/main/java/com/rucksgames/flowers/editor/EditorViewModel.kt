package com.rucksgames.flowers.editor

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.rucksgames.flowers.ai.SceneDetector
import com.rucksgames.flowers.core.model.AspectRatio
import com.rucksgames.flowers.core.model.AudioClip
import com.rucksgames.flowers.core.model.Ids
import com.rucksgames.flowers.core.model.MediaType
import com.rucksgames.flowers.core.model.Project
import com.rucksgames.flowers.core.model.TextItem
import com.rucksgames.flowers.core.model.Transform
import com.rucksgames.flowers.core.model.Transition
import com.rucksgames.flowers.core.model.VideoClip
import com.rucksgames.flowers.core.ops.History
import com.rucksgames.flowers.core.ops.ProjectOps
import com.rucksgames.flowers.core.subtitle.Srt
import com.rucksgames.flowers.core.timeline.Keyframes
import com.rucksgames.flowers.core.timeline.TimelineMath
import com.rucksgames.flowers.renderer.CompositionFactory
import com.rucksgames.flowers.renderer.DeviceCapabilities
import com.rucksgames.flowers.renderer.MediaProbe
import com.rucksgames.flowers.renderer.PreviewController
import com.rucksgames.flowers.renderer.ProxyGenerator
import com.rucksgames.flowers.renderer.RenderTarget
import com.rucksgames.flowers.renderer.SilenceFile
import com.rucksgames.flowers.renderer.FrameGrabber
import com.rucksgames.flowers.audio.AudioAnalyzer
import com.rucksgames.flowers.core.model.ChromaKey
import com.rucksgames.flowers.core.model.ClipAnim
import com.rucksgames.flowers.core.model.ClipFx
import com.rucksgames.flowers.core.model.Look
import com.rucksgames.flowers.core.model.Mask
import com.rucksgames.flowers.core.model.SpeedPoint
import com.rucksgames.flowers.core.model.VoiceFx
import com.rucksgames.flowers.core.anim.AnimKind
import com.rucksgames.flowers.storage.ProjectRepository
import com.rucksgames.flowers.storage.SettingsStore
import com.rucksgames.flowers.timeline.Edge
import com.rucksgames.flowers.timeline.Selection
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

enum class Panel { NONE, AUDIO, TEXT, ADJUST, TRANSITION, RATIO, AI, SPEED, VOLUME, TRANSFORM, MUSIC, TEXT_STYLE, ANIM, FX, MASK, CHROMA, BEATS, COVER }

data class Busy(val message: String, val progress: Float? = null, val cancellable: Boolean = false)

data class EditorUiState(
    val project: Project? = null,
    val positionUs: Long = 0L,
    val isPlaying: Boolean = false,
    val selection: Selection = Selection.None,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val pxPerSecond: Float = 60f,
    val panel: Panel = Panel.NONE,
    val busy: Busy? = null,
    val message: String? = null,
    val previewShortSide: Int = 540,
    val editingTextId: String? = null,
    val loadFailed: Boolean = false,
    /** Linhas guia de alinhamento visíveis durante o arraste na prévia. */
    val snapX: Boolean = false,
    val snapY: Boolean = false,
    /** Conta-gotas do chroma key ativo. */
    val pickingChroma: Boolean = false,
)

@UnstableApi
class EditorViewModel(app: Application, private val projectId: String) : AndroidViewModel(app) {

    private val repo = ProjectRepository.get(app)
    private val settings = SettingsStore.get(app)
    val preview = PreviewController(app)

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    private var history = History<Project>()
    private var txBase: Project? = null
    private var saveJob: Job? = null
    private var rebuildJob: Job? = null
    private var pollJob: Job? = null
    private var lastSeekAt = 0L
    private var proxyGenerator: ProxyGenerator? = null
    private var aiJob: Job? = null

    init {
        settings.openProjectId = projectId
        viewModelScope.launch {
            val p = repo.load(projectId)
            if (p == null) {
                _state.update { it.copy(loadFailed = true) }
                return@launch
            }
            val quality = settings.settings.value.previewQuality
            _state.update {
                it.copy(
                    project = p,
                    previewShortSide = if (quality > 0) quality else DeviceCapabilities.autoPreviewShortSide(app),
                )
            }
            rebuildPreview(immediate = true)
        }
        viewModelScope.launch {
            preview.isPlaying.collect { playing ->
                _state.update { it.copy(isPlaying = playing) }
                if (playing) startPolling() else {
                    pollJob?.cancel()
                    if (preview.isEnded) _state.update { it.copy(positionUs = it.project?.durationUs ?: 0L) }
                }
            }
        }
        viewModelScope.launch {
            preview.error.collect { e -> if (e != null) toast(e) }
        }
    }

    private val project: Project? get() = _state.value.project

    // ------------------------------------------------------------------ edição

    /** Aplica uma alteração registrando no histórico (desfazer/refazer). */
    fun commit(f: (Project) -> Project) {
        val p = project ?: return
        txBase = null
        val n = f(p)
        if (n == p) return
        history = history.record(p)
        setProject(n)
    }

    /** Alteração contínua (sliders/arrastos): um único passo de histórico por gesto. */
    fun live(f: (base: Project, current: Project) -> Project) {
        val p = project ?: return
        if (txBase == null) {
            txBase = p
            history = history.record(p)
        }
        setProject(f(txBase!!, p))
    }

    fun endLive() {
        txBase = null
    }

    private fun setProject(p: Project) {
        val clamped = ProjectOps.clampTexts(p)
        if (_state.value.isPlaying) preview.pause()
        _state.update {
            it.copy(
                project = clamped,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
                positionUs = it.positionUs.coerceIn(0L, clamped.durationUs),
                selection = validSelection(it.selection, clamped),
            )
        }
        scheduleSave()
        rebuildPreview()
    }

    private fun validSelection(sel: Selection, p: Project): Selection = when (sel) {
        is Selection.Clip -> if (p.clips.any { it.id == sel.id }) sel else Selection.None
        is Selection.Text -> if (p.texts.any { it.id == sel.id }) sel else Selection.None
        is Selection.Music -> if (p.music.any { it.id == sel.id }) sel else Selection.None
        is Selection.TransitionAt -> if (sel.afterIndex < p.clips.lastIndex) sel else Selection.None
        Selection.None -> sel
    }

    fun undo() {
        val p = project ?: return
        val (h, prev) = history.undo(p) ?: return
        history = h
        txBase = null
        setProject(prev)
    }

    fun redo() {
        val p = project ?: return
        val (h, next) = history.redo(p) ?: return
        history = h
        txBase = null
        setProject(next)
    }

    // ------------------------------------------------------------------ prévia

    private fun previewSize(p: Project): Pair<Int, Int> = p.aspect.sizeForShortSide(_state.value.previewShortSide)

    private fun rebuildPreview(immediate: Boolean = false) {
        rebuildJob?.cancel()
        rebuildJob = viewModelScope.launch {
            if (!immediate) delay(250)
            val p = project ?: return@launch
            val (w, h) = previewSize(p)
            val composition = CompositionFactory.build(
                p, RenderTarget(w, h, forPreview = true, useProxies = settings.settings.value.useProxies),
                SilenceFile.ensure(getApplication()),
            )
            preview.setComposition(composition, _state.value.positionUs, playWhenReady = false)
        }
    }

    fun setPreviewQuality(shortSide: Int) {
        _state.update { it.copy(previewShortSide = shortSide) }
        rebuildPreview(immediate = true)
    }

    fun togglePlay() {
        if (_state.value.isPlaying) preview.pause() else {
            val p = project ?: return
            if (_state.value.positionUs >= p.durationUs - 50_000) seekTo(0)
            preview.play()
        }
    }

    fun pause() = preview.pause()

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (isActive) {
                _state.update { it.copy(positionUs = preview.positionUs) }
                delay(33)
            }
        }
    }

    fun scrubTo(us: Long) {
        if (_state.value.isPlaying) preview.pause()
        val d = project?.durationUs ?: 0L
        val pos = us.coerceIn(0L, d)
        _state.update { it.copy(positionUs = pos) }
        val now = SystemClock.uptimeMillis()
        if (now - lastSeekAt > 60) {
            lastSeekAt = now
            preview.seekTo(pos)
        }
    }

    fun scrubEnd() = preview.seekTo(_state.value.positionUs)

    fun seekTo(us: Long) {
        _state.update { it.copy(positionUs = us) }
        preview.seekTo(us)
    }

    fun zoom(factor: Float) = _state.update { it.copy(pxPerSecond = (it.pxPerSecond * factor).coerceIn(8f, 600f)) }

    // ------------------------------------------------------------------ seleção e painéis

    fun select(sel: Selection) {
        _state.update {
            it.copy(
                selection = sel,
                panel = when (sel) {
                    is Selection.TransitionAt -> Panel.TRANSITION
                    is Selection.Music -> if (it.panel == Panel.BEATS) Panel.BEATS else Panel.MUSIC
                    is Selection.Text -> if (it.panel == Panel.TEXT_STYLE) Panel.TEXT_STYLE else Panel.NONE
                    else -> Panel.NONE
                },
            )
        }
    }

    fun openPanel(panel: Panel) = _state.update { it.copy(panel = if (it.panel == panel) Panel.NONE else panel) }

    fun closePanel() = _state.update { it.copy(panel = Panel.NONE) }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    private fun toast(msg: String) = _state.update { it.copy(message = msg) }

    val selectedClipIndex: Int
        get() {
            val sel = _state.value.selection as? Selection.Clip ?: return -1
            return project?.clips?.indexOfFirst { it.id == sel.id } ?: -1
        }

    /** Clipe selecionado ou, se nada selecionado, o clipe sob a agulha. */
    fun targetClipIndex(): Int {
        val idx = selectedClipIndex
        if (idx >= 0) return idx
        val p = project ?: return -1
        return TimelineMath.positionAt(p.clips, _state.value.positionUs)?.index ?: -1
    }

    fun updateTargetClipLive(f: (VideoClip) -> VideoClip) {
        val idx = targetClipIndex()
        if (idx < 0) return
        live { _, cur -> ProjectOps.updateClip(cur, idx, f) }
    }

    fun updateTargetClip(f: (VideoClip) -> VideoClip) {
        val idx = targetClipIndex()
        if (idx < 0) return
        commit { ProjectOps.updateClip(it, idx, f) }
    }

    // ------------------------------------------------------------------ operações de clipe

    fun splitAtPlayhead() {
        val p = project ?: return
        val before = p.clips.size
        commit { ProjectOps.splitAt(it, _state.value.positionUs) }
        if (project?.clips?.size == before) toast("Posicione a agulha dentro de um clipe (longe das bordas) para dividir.")
    }

    fun deleteSelected() {
        when (val sel = _state.value.selection) {
            is Selection.Clip -> commit { p -> ProjectOps.deleteClip(p, p.clips.indexOfFirst { it.id == sel.id }) }
            is Selection.Text -> commit { ProjectOps.deleteText(it, sel.id) }
            is Selection.Music -> commit { ProjectOps.deleteMusic(it, sel.id) }
            else -> {}
        }
        _state.update { it.copy(selection = Selection.None, panel = Panel.NONE) }
    }

    fun duplicateSelected() {
        when (val sel = _state.value.selection) {
            is Selection.Clip -> commit { p -> ProjectOps.duplicateClip(p, p.clips.indexOfFirst { it.id == sel.id }) }
            is Selection.Text -> commit { p ->
                val t = p.texts.first { it.id == sel.id }
                ProjectOps.addText(p, t.copy(id = Ids.new(), startUs = t.endUs, endUs = t.endUs + t.durationUs))
            }
            else -> {}
        }
    }

    fun trimStartToPlayhead() = commit { ProjectOps.trimStartToTime(it, _state.value.positionUs) }
    fun trimEndToPlayhead() = commit { ProjectOps.trimEndToTime(it, _state.value.positionUs) }

    fun trimClip(index: Int, edge: Edge, deltaUs: Long) = live { base, cur ->
        val b = base.clips.getOrNull(index) ?: return@live cur
        val srcDelta = (deltaUs * b.speed).toLong()
        val updated = if (edge == Edge.START) ProjectOps.setTrimStart(b, b.trimStartUs + srcDelta)
        else ProjectOps.setTrimEnd(b, b.trimEndUs + srcDelta)
        ProjectOps.updateClip(cur, index) { updated }
    }

    fun moveClip(from: Int, to: Int) = commit { ProjectOps.moveClip(it, from, to) }

    fun setSpeed(speed: Float) {
        val idx = targetClipIndex()
        if (idx < 0) return
        live { _, cur -> ProjectOps.setSpeed(cur, idx, speed) }
    }

    fun setTransition(afterIndex: Int, t: Transition) =
        commit { ProjectOps.updateClip(it, afterIndex) { c -> c.copy(transitionOut = t) } }

    fun applyTransitionToAll(t: Transition) = commit { p ->
        p.copy(clips = p.clips.mapIndexed { i, c -> if (i < p.clips.lastIndex) c.copy(transitionOut = t) else c })
    }

    fun setAspect(aspect: AspectRatio) {
        commit { it.copy(aspect = aspect) }
    }

    fun rename(name: String) = commit { it.copy(name = name.ifBlank { it.name }) }

    // ------------------------------------------------------------------ quadros-chave

    fun clipLocalTime(index: Int): Long {
        val p = project ?: return 0L
        val starts = TimelineMath.clipStarts(p.clips)
        val c = p.clips.getOrNull(index) ?: return 0L
        return (_state.value.positionUs - starts[index]).coerceIn(0L, c.outputDurationUs)
    }

    fun setTransformLive(t: Transform) {
        val idx = targetClipIndex()
        if (idx < 0) return
        val local = clipLocalTime(idx)
        live { _, cur ->
            ProjectOps.updateClip(cur, idx) { c ->
                if (c.keyframes.isEmpty()) c.copy(transform = t) else Keyframes.upsert(c, local, t)
            }
        }
    }

    fun toggleKeyframe() {
        val idx = targetClipIndex()
        if (idx < 0) return
        val local = clipLocalTime(idx)
        commit { p ->
            ProjectOps.updateClip(p, idx) { c ->
                if (Keyframes.hasKeyframeNear(c, local)) Keyframes.removeNear(c, local)
                else Keyframes.upsert(c, local, Keyframes.evaluate(c, local))
            }
        }
    }

    fun clearKeyframes() = updateTargetClip { it.copy(keyframes = emptyList()) }

    // ------------------------------------------------------------------ textos

    fun addText(content: String) {
        val p = project ?: return
        if (p.clips.isEmpty()) { toast("Adicione um clipe antes de inserir textos."); return }
        val start = _state.value.positionUs.coerceAtMost((p.durationUs - ProjectOps.MIN_CLIP_US).coerceAtLeast(0))
        val item = TextItem(Ids.new(), content, start, start + 3_000_000L)
        commit { ProjectOps.addText(it, item) }
        _state.update { it.copy(selection = Selection.Text(item.id), panel = Panel.TEXT_STYLE) }
    }

    fun startEditText(id: String?) = _state.update { it.copy(editingTextId = id) }

    fun setTextContent(id: String, content: String) = commit { ProjectOps.updateText(it, id) { t -> t.copy(text = content) } }

    fun updateTextLive(id: String, f: (TextItem) -> TextItem) = live { _, cur -> ProjectOps.updateText(cur, id, f) }

    fun updateText(id: String, f: (TextItem) -> TextItem) = commit { ProjectOps.updateText(it, id, f) }

    fun moveText(id: String, deltaUs: Long) = live { base, cur ->
        val b = base.texts.firstOrNull { it.id == id } ?: return@live cur
        val moved = ProjectOps.moveText(b, b.startUs + deltaUs, cur.durationUs)
        cur.copy(texts = cur.texts.map { if (it.id == id) moved else it })
    }

    fun trimText(id: String, edge: Edge, deltaUs: Long) = live { base, cur ->
        val b = base.texts.firstOrNull { it.id == id } ?: return@live cur
        val n = if (edge == Edge.START) b.copy(startUs = (b.startUs + deltaUs).coerceIn(0L, b.endUs - ProjectOps.MIN_CLIP_US))
        else b.copy(endUs = (b.endUs + deltaUs).coerceAtLeast(b.startUs + ProjectOps.MIN_CLIP_US))
        ProjectOps.updateText(cur, id) { n }
    }

    fun importSrt(uri: Uri) {
        viewModelScope.launch {
            val text = runCatching {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            }.getOrNull()
            val cues = text?.let { Srt.parse(it) }.orEmpty()
            if (cues.isEmpty()) { toast("Nenhuma legenda encontrada no arquivo."); return@launch }
            commit { p ->
                p.copy(
                    texts = p.texts + cues.map {
                        TextItem(
                            Ids.new(), it.text, it.startUs, it.endUs, y = 0.88f, size = 0.045f,
                            background = true, bold = false, fade = false, isSubtitle = true,
                        )
                    },
                )
            }
            toast("${cues.size} legendas importadas.")
        }
    }

    fun subtitlesAsSrt(): String {
        val p = project ?: return ""
        return Srt.write(
            p.texts.filter { it.isSubtitle }.sortedBy { it.startUs }
                .map { com.rucksgames.flowers.core.subtitle.SubtitleCue(it.startUs, it.endUs, it.text) },
        )
    }

    // ------------------------------------------------------------------ importação

    private fun persist(uri: Uri) {
        runCatching {
            getApplication<Application>().contentResolver
                .takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun importMedia(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(busy = Busy("Importando mídias…")) }
            val ctx = getApplication<Application>()
            val clips = mutableListOf<VideoClip>()
            var failed = 0
            for (u in uris) {
                persist(u)
                val info = MediaProbe.probe(ctx, u)
                if (info == null || (info.type == MediaType.VIDEO && (info.durationUs <= 0 || !info.hasVideo))) {
                    failed++
                    continue
                }
                clips += if (info.type == MediaType.IMAGE) {
                    VideoClip(
                        id = Ids.new(), uri = u.toString(), type = MediaType.IMAGE, name = info.name,
                        sourceDurationUs = ProjectOps.IMAGE_MAX_US, width = info.width, height = info.height,
                        hasAudio = false, trimStartUs = 0L, trimEndUs = ProjectOps.DEFAULT_IMAGE_US,
                    )
                } else {
                    VideoClip(
                        id = Ids.new(), uri = u.toString(), type = MediaType.VIDEO, name = info.name,
                        sourceDurationUs = info.durationUs, width = info.width, height = info.height,
                        hasAudio = info.hasAudio,
                    )
                }
            }
            _state.update { it.copy(busy = null) }
            if (clips.isNotEmpty()) {
                val p = project ?: return@launch
                val pos = TimelineMath.positionAt(p.clips, _state.value.positionUs)
                val at = if (pos == null) 0 else if (pos.localUs > pos.clip.outputDurationUs / 2) pos.index + 1 else pos.index
                commit { ProjectOps.addClips(it, clips, if (p.clips.isEmpty()) 0 else at) }
                if (clips.any { it.type == MediaType.VIDEO && ProxyGenerator.isHeavy(it.width, it.height) }) {
                    toast("Vídeo pesado detectado: use Editar › Proxy para uma prévia mais fluida.")
                }
            }
            if (failed > 0) toast("$failed arquivo(s) não puderam ser lidos.")
        }
    }

    fun importMusic(uri: Uri) {
        viewModelScope.launch {
            persist(uri)
            val info = MediaProbe.probe(getApplication(), uri)
            if (info == null || info.durationUs <= 0 || !info.hasAudio) {
                toast("Não foi possível ler o áudio.")
                return@launch
            }
            val clip = AudioClip(Ids.new(), uri.toString(), info.name, info.durationUs, startUs = _state.value.positionUs)
            commit { ProjectOps.addMusic(it, clip) }
            _state.update { it.copy(selection = Selection.Music(clip.id), panel = Panel.MUSIC) }
        }
    }

    fun updateMusicLive(id: String, f: (AudioClip) -> AudioClip) = live { _, cur -> ProjectOps.updateMusic(cur, id, f) }

    fun setMusicLoop(loop: Boolean) = commit { it.copy(musicLoop = loop) }

    // ------------------------------------------------------------------ proxy e IA

    fun generateProxyForTarget() {
        val idx = targetClipIndex()
        val clip = project?.clips?.getOrNull(idx) ?: return
        if (clip.type != MediaType.VIDEO) { toast("Proxies só se aplicam a vídeos."); return }
        preview.pause()
        val gen = ProxyGenerator(getApplication()).also { proxyGenerator = it }
        _state.update { it.copy(busy = Busy("Gerando proxy (prévia leve)…", 0f, cancellable = true)) }
        gen.generate(clip.uri, clip.width, clip.height,
            onProgress = { pr -> _state.update { it.copy(busy = it.busy?.copy(progress = pr / 100f)) } },
            onDone = { file, error ->
                proxyGenerator = null
                _state.update { it.copy(busy = null) }
                if (file != null) {
                    // Não entra no histórico: proxy não altera o resultado final.
                    val p = project ?: return@generate
                    _state.update { s ->
                        s.copy(project = p.copy(clips = p.clips.map { if (it.uri == clip.uri) it.copy(proxyPath = file.absolutePath) else it }))
                    }
                    scheduleSave()
                    rebuildPreview(immediate = true)
                    toast("Proxy pronto. A prévia agora usa a versão leve.")
                } else if (error != null) toast(error)
            },
        )
    }

    fun detectScenes(sensitivity: Float) {
        val idx = targetClipIndex()
        val clip = project?.clips?.getOrNull(idx) ?: return
        if (clip.type != MediaType.VIDEO) { toast("Selecione um clipe de vídeo."); return }
        preview.pause()
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _state.update { it.copy(busy = Busy("Analisando cenas…", 0f, cancellable = true)) }
            val cuts = runCatching {
                SceneDetector.detect(getApplication(), clip.uri, clip.trimStartUs, clip.trimEndUs, sensitivity) { pr ->
                    _state.update { it.copy(busy = it.busy?.copy(progress = pr)) }
                }
            }.getOrDefault(emptyList())
            _state.update { it.copy(busy = null) }
            if (cuts.isEmpty()) {
                toast("Nenhuma mudança de cena encontrada.")
            } else {
                commit { p ->
                    val i = p.clips.indexOfFirst { it.id == clip.id }
                    ProjectOps.splitAtSourceTimes(p, i, cuts)
                }
                toast("Clipe dividido em ${cuts.size + 1} cenas.")
            }
        }
    }

    fun autoColor() {
        val idx = targetClipIndex()
        val clip = project?.clips?.getOrNull(idx) ?: return
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _state.update { it.copy(busy = Busy("Analisando cores…")) }
            val result: Triple<Float, Float, Float>? = runCatching {
                if (clip.type == MediaType.VIDEO) {
                    SceneDetector.autoColor(getApplication(), clip.uri, clip.trimStartUs, clip.trimEndUs)
                } else {
                    val bmp = com.rucksgames.flowers.renderer.ThumbnailCache.get(getApplication(), clip.uri, clip.type, 0, 256)
                    bmp?.let { SceneDetector.autoColorForBitmap(it) }
                }
            }.getOrNull()
            _state.update { it.copy(busy = null) }
            if (result == null) { toast("Não foi possível analisar o clipe."); return@launch }
            val (b, c, s) = result
            commit { p ->
                val i = p.clips.indexOfFirst { it.id == clip.id }
                ProjectOps.updateClip(p, i) { it.copy(color = it.color.copy(brightness = b, contrast = c, saturation = s)) }
            }
            toast("Cor ajustada automaticamente.")
        }
    }

    fun cancelBusy() {
        proxyGenerator?.cancel()
        proxyGenerator = null
        aiJob?.cancel()
        _state.update { it.copy(busy = null) }
    }


    // ------------------------------------------------------------------ velocidade

    fun setSpeedCurve(points: List<SpeedPoint>?) {
        val idx = targetClipIndex()
        if (idx < 0) return
        live { _, cur -> ProjectOps.setSpeedCurve(cur, idx, points) }
    }

    fun setPitchWithSpeed(on: Boolean) = updateTargetClip { it.copy(pitchWithSpeed = on) }

    // ------------------------------------------------------------------ aparência do clipe

    fun updateLookLive(f: (Look) -> Look) = updateTargetClipLive { it.copy(look = f(it.look)) }

    fun setPreset(id: String?) = updateTargetClip { it.copy(presetId = id, filterIntensity = if (id == null) it.filterIntensity else 1f) }

    fun applyLookToAll() {
        val c = project?.clips?.getOrNull(targetClipIndex()) ?: return
        commit { p -> p.copy(clips = p.clips.map { it.copy(look = c.look, presetId = c.presetId, filterIntensity = c.filterIntensity, color = c.color) }) }
        toast("Ajustes aplicados a todos os clipes.")
    }

    fun autoEnhance() {
        autoColor()
        updateTargetClip { it.copy(look = it.look.copy(sharpen = 0.35f, denoise = 0.25f)) }
    }

    fun updateChromaLive(f: (ChromaKey) -> ChromaKey) = updateTargetClipLive { it.copy(chroma = f(it.chroma)) }

    fun setChromaPicking(on: Boolean) = _state.update { it.copy(pickingChroma = on) }

    /** Conta-gotas: lê a cor do quadro atual na posição tocada (0..1). */
    fun pickChromaColor(fx: Float, fy: Float) {
        val idx = targetClipIndex()
        val p = project ?: return
        val clip = p.clips.getOrNull(idx) ?: return
        val local = clipLocalTime(idx)
        _state.update { it.copy(pickingChroma = false) }
        viewModelScope.launch {
            val bmp = FrameGrabber.grab(getApplication(), clip.uri, clip.type, clip.sourceTimeAt(local), 640) ?: run {
                toast("Não foi possível ler a cor.")
                return@launch
            }
            // Converte o toque (em relação ao quadro do projeto) para o quadro da mídia (modo Ajustar).
            val (pw, ph) = p.aspect.sizeForShortSide(1000)
            val scale = minOf(pw / bmp.width.toFloat(), ph / bmp.height.toFloat())
            val dw = bmp.width * scale
            val dh = bmp.height * scale
            val x = ((fx * pw - (pw - dw) / 2f) / scale).toInt().coerceIn(0, bmp.width - 1)
            val y = ((fy * ph - (ph - dh) / 2f) / scale).toInt().coerceIn(0, bmp.height - 1)
            val color = bmp.getPixel(x, y)
            bmp.recycle()
            commit { pr -> ProjectOps.updateClip(pr, idx) { it.copy(chroma = it.chroma.copy(enabled = true, color = color)) } }
        }
    }

    fun updateMaskLive(f: (Mask) -> Mask) = updateTargetClipLive { it.copy(mask = f(it.mask)) }

    fun setFlip(h: Boolean? = null, v: Boolean? = null) =
        updateTargetClip { it.copy(flipH = h ?: it.flipH, flipV = v ?: it.flipV) }

    /** Gesto na prévia: arrastar, pinçar e girar o clipe selecionado (cria quadro-chave se houver). */
    fun previewTransform(dx: Float, dy: Float, zoom: Float, rotation: Float) {
        val idx = targetClipIndex()
        val clip = project?.clips?.getOrNull(idx) ?: return
        val local = clipLocalTime(idx)
        val t = Keyframes.evaluate(clip, local)
        var nx = t.offsetX + dx
        var ny = t.offsetY + dy
        val sx = kotlin.math.abs(nx) < 0.012f
        val sy = kotlin.math.abs(ny) < 0.012f
        if (sx) nx = 0f
        if (sy) ny = 0f
        _state.update { it.copy(snapX = sx, snapY = sy) }
        setTransformLive(Transform((t.scale * zoom).coerceIn(0.05f, 10f), nx, ny, t.rotation + rotation))
    }

    /** Gesto na prévia com o painel de máscara aberto: move/redimensiona/gira a máscara. */
    fun previewMask(dx: Float, dy: Float, zoom: Float, rotation: Float) =
        updateMaskLive { m ->
            m.copy(
                cx = (m.cx + dx).coerceIn(-0.5f, 1.5f), cy = (m.cy + dy).coerceIn(-0.5f, 1.5f),
                w = (m.w * zoom).coerceIn(0.02f, 3f), h = (m.h * zoom).coerceIn(0.02f, 3f), rotation = m.rotation + rotation,
            )
        }

    fun endPreviewGesture() {
        _state.update { it.copy(snapX = false, snapY = false) }
        endLive()
    }

    // ------------------------------------------------------------------ animações e efeitos

    fun setAnim(kind: AnimKind, id: String?, durationUs: Long? = null) = updateTargetClip { c ->
        val d = durationUs ?: when (kind) {
            AnimKind.IN -> c.animIn?.durationUs
            AnimKind.OUT -> c.animOut?.durationUs
            AnimKind.COMBO -> c.animCombo?.durationUs
        } ?: 500_000L
        val a = id?.let { ClipAnim(it, d) }
        when (kind) {
            AnimKind.IN -> c.copy(animIn = a, animCombo = null)
            AnimKind.OUT -> c.copy(animOut = a, animCombo = null)
            AnimKind.COMBO -> c.copy(animCombo = a, animIn = null, animOut = null)
        }
    }

    fun toggleFx(id: String) = updateTargetClip { c ->
        if (c.effects.any { it.id == id }) c.copy(effects = c.effects.filter { it.id != id })
        else c.copy(effects = c.effects + ClipFx(id))
    }

    fun updateFxLive(id: String, f: (ClipFx) -> ClipFx) =
        updateTargetClipLive { c -> c.copy(effects = c.effects.map { if (it.id == id) f(it) else it }) }

    // ------------------------------------------------------------------ clipe: substituir, congelar, capa

    fun replaceTarget(uri: Uri) {
        val idx = targetClipIndex()
        if (idx < 0) return
        viewModelScope.launch {
            persist(uri)
            val info = MediaProbe.probe(getApplication(), uri)
            if (info == null) { toast("Não foi possível ler a mídia."); return@launch }
            val repl = VideoClip(
                id = Ids.new(), uri = uri.toString(), type = info.type, name = info.name,
                sourceDurationUs = if (info.type == MediaType.IMAGE) ProjectOps.IMAGE_MAX_US else info.durationUs,
                width = info.width, height = info.height, hasAudio = info.hasAudio,
            )
            commit { ProjectOps.replaceClipMedia(it, idx, repl) }
            toast("Mídia substituída.")
        }
    }

    fun freezeFrame() {
        val p = project ?: return
        val pos = TimelineMath.positionAt(p.clips, _state.value.positionUs) ?: return
        val clip = pos.clip
        viewModelScope.launch {
            _state.update { it.copy(busy = Busy("Congelando quadro…")) }
            val bmp = FrameGrabber.grab(getApplication(), clip.uri, clip.type, clip.sourceTimeAt(pos.localUs))
            if (bmp == null) {
                _state.update { it.copy(busy = null) }
                toast("Não foi possível capturar o quadro.")
                return@launch
            }
            val uri = FrameGrabber.saveFrame(getApplication(), bmp)
            val frame = VideoClip(
                id = Ids.new(), uri = uri.toString(), type = MediaType.IMAGE, name = "Quadro congelado",
                sourceDurationUs = ProjectOps.IMAGE_MAX_US, width = bmp.width, height = bmp.height, hasAudio = false,
                trimStartUs = 0L, trimEndUs = 3_000_000L, fit = clip.fit, look = clip.look, presetId = clip.presetId,
                filterIntensity = clip.filterIntensity, color = clip.color, flipH = clip.flipH, flipV = clip.flipV,
            )
            bmp.recycle()
            _state.update { it.copy(busy = null) }
            commit { ProjectOps.insertFreezeFrame(it, _state.value.positionUs, frame) }
            toast("Quadro congelado por 3 s.")
        }
    }

    fun setCoverHere() {
        commit { it.copy(coverTimeUs = _state.value.positionUs) }
        toast("Capa definida.")
    }

    // ------------------------------------------------------------------ áudio

    fun extractAudio() {
        val idx = targetClipIndex()
        val p = project ?: return
        val c = p.clips.getOrNull(idx) ?: return
        if (c.type != MediaType.VIDEO || !c.hasAudio) { toast("Este clipe não tem áudio."); return }
        val (np, audio) = ProjectOps.extractAudio(p, idx)
        if (audio == null) return
        commit { np }
        _state.update { it.copy(selection = Selection.Music(audio.id), panel = Panel.MUSIC) }
        toast("Áudio extraído para uma faixa própria.")
    }

    fun splitAudioAtPlayhead() {
        val sel = _state.value.selection as? Selection.Music ?: return
        val before = project?.music?.size ?: 0
        commit { ProjectOps.splitAudio(it, sel.id, _state.value.positionUs) }
        if ((project?.music?.size ?: 0) == before) toast("Posicione a agulha dentro do áudio para dividir.")
    }

    fun moveAudio(id: String, deltaUs: Long) = live { base, cur ->
        val b = base.music.firstOrNull { it.id == id } ?: return@live cur
        ProjectOps.updateMusic(cur, id) { ProjectOps.moveAudio(b, b.startUs + deltaUs) }
    }

    fun trimAudio(id: String, edge: Edge, deltaUs: Long) = live { base, cur ->
        val b = base.music.firstOrNull { it.id == id } ?: return@live cur
        val src = (deltaUs * b.speed).toLong()
        ProjectOps.updateMusic(cur, id) {
            if (edge == Edge.START) ProjectOps.setAudioTrimStart(b, b.trimStartUs + src) else ProjectOps.setAudioTrimEnd(b, b.trimEndUs + src)
        }
    }

    fun setVoice(id: String, v: VoiceFx) = commit { ProjectOps.updateMusic(it, id) { a -> a.copy(voice = v) } }

    fun addBeatHere() {
        val sel = _state.value.selection as? Selection.Music ?: return
        val a = project?.music?.firstOrNull { it.id == sel.id } ?: return
        val t = _state.value.positionUs
        if (t < a.startUs || t > a.endUs) { toast("Posicione a agulha sobre o áudio."); return }
        val src = a.trimStartUs + ((t - a.startUs) * a.speed).toLong()
        commit { ProjectOps.updateMusic(it, a.id) { x -> x.copy(beats = (x.beats + src).sorted()) } }
    }

    fun clearBeats() {
        val sel = _state.value.selection as? Selection.Music ?: return
        commit { ProjectOps.updateMusic(it, sel.id) { x -> x.copy(beats = emptyList()) } }
    }

    fun autoBeats(sensitivity: Float) {
        val sel = _state.value.selection as? Selection.Music ?: return
        val a = project?.music?.firstOrNull { it.id == sel.id } ?: return
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _state.update { it.copy(busy = Busy("Procurando as batidas…")) }
            val beats = AudioAnalyzer.detectBeats(getApplication(), a.uri, sensitivity)
            _state.update { it.copy(busy = null) }
            if (beats.isEmpty()) { toast("Nenhuma batida forte encontrada."); return@launch }
            commit { ProjectOps.updateMusic(it, a.id) { x -> x.copy(beats = beats.filter { b -> b in x.trimStartUs..x.trimEndUs }) } }
            toast("${beats.size} batidas marcadas.")
        }
    }

    // ------------------------------------------------------------------ salvamento

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(800)
            project?.let { repo.save(it) }
        }
    }

    fun saveNow() {
        saveJob?.cancel()
        val p = project ?: return
        viewModelScope.launch { repo.save(p) }
    }

    /** Chamado ao sair normalmente do editor: limpa a marca de recuperação. */
    fun closeEditor() {
        saveJob?.cancel()
        project?.let { p -> runBlocking { repo.save(p) } }
        settings.openProjectId = null
    }

    fun currentProject(): Project? = project

    /** Tela do editor visível: (re)cria a prévia e marca o projeto como aberto. */
    fun onScreenVisible() {
        settings.openProjectId = projectId
        if (project != null) rebuildPreview(immediate = true)
    }

    /** Tela oculta (exportação, início): libera decodificadores e memória da prévia. */
    fun onScreenHidden() {
        rebuildJob?.cancel()
        pollJob?.cancel()
        preview.setComposition(null, 0L, playWhenReady = false)
    }

    override fun onCleared() {
        preview.release()
        proxyGenerator?.cancel()
        super.onCleared()
    }
}

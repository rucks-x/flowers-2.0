package com.rucksgames.flowers.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import com.rucksgames.flowers.core.TimeFormat
import com.rucksgames.flowers.core.model.AspectRatio
import com.rucksgames.flowers.core.model.ColorAdjust
import com.rucksgames.flowers.core.model.FilterType
import com.rucksgames.flowers.core.model.FitMode
import com.rucksgames.flowers.core.model.MediaType
import com.rucksgames.flowers.core.model.Project
import com.rucksgames.flowers.core.model.Transform
import com.rucksgames.flowers.core.model.Transition
import com.rucksgames.flowers.core.model.TransitionType
import com.rucksgames.flowers.core.timeline.Keyframes
import com.rucksgames.flowers.timeline.Selection
import kotlin.math.roundToInt

@UnstableApi
@Composable
fun PanelContent(vm: EditorViewModel, state: EditorUiState, project: Project, pickers: Pickers) {
    val idx = vm.targetClipIndex()
    val clip = project.clips.getOrNull(idx)
    Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
        val title = when (state.panel) {
                    Panel.SPEED -> "Velocidade"
                    Panel.VOLUME -> "Volume do clipe"
                    Panel.ADJUST -> "Ajustar"
                    Panel.ANIM -> "Animações"
                    Panel.FX -> "Efeitos de vídeo"
                    Panel.MASK -> "Máscara"
                    Panel.CHROMA -> "Chroma key"
                    Panel.BEATS -> "Batidas"
                    Panel.COVER -> "Capa do vídeo"
                    Panel.TRANSFORM -> "Transformar e quadros-chave"
                    Panel.TRANSITION -> "Transição"
                    Panel.RATIO -> "Proporção"
                    Panel.AI -> "Inteligência (local, offline)"
                    Panel.AUDIO -> "Áudio"
                    Panel.MUSIC -> "Áudio selecionado"
                    Panel.TEXT -> "Textos e legendas"
                    Panel.TEXT_STYLE -> "Estilo do texto"
                    Panel.NONE -> ""
                }
        val suffix = if (clip != null && state.panel in CLIP_PANELS && state.selection !is Selection.Clip) " — clipe ${idx + 1}" else ""
        PanelHeader(title + suffix, onClose = vm::closePanel)
        when (state.panel) {
            Panel.SPEED -> if (clip != null) SpeedPanel(vm, clip)
            Panel.VOLUME -> if (clip != null) {
                LabeledSlider("Volume", clip.volume, 0f..2f, { "${(it * 100).roundToInt()}%" },
                    { v -> vm.updateTargetClipLive { it.copy(volume = v) } }, vm::endLive)
                SwitchRow("Sem som", clip.muted) { m -> vm.updateTargetClip { it.copy(muted = m) } }
                if (!clip.hasAudio) Text("Este clipe não possui faixa de áudio.", style = MaterialTheme.typography.bodySmall)
            }
            Panel.ADJUST -> if (clip != null) AdjustPanel(vm, clip)
            Panel.ANIM -> if (clip != null) AnimPanel(vm, clip)
            Panel.FX -> if (clip != null) FxPanel(vm, clip)
            Panel.MASK -> if (clip != null) MaskPanel(vm, clip)
            Panel.CHROMA -> if (clip != null) ChromaPanel(vm, clip, state)
            Panel.BEATS -> BeatsPanel(vm, state, project)
            Panel.COVER -> {
                Text("Posicione a agulha no quadro que deve aparecer como capa do projeto.", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = vm::setCoverHere) { Text("Usar o quadro atual como capa") }
            }
            Panel.TRANSFORM -> if (clip != null) {
                val local = vm.clipLocalTime(idx)
                val t = Keyframes.evaluate(clip, local)
                fun set(f: (Transform) -> Transform) = vm.setTransformLive(f(t))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Enquadramento:", modifier = Modifier.padding(end = 8.dp))
                    FilterChip(clip.fit == FitMode.FIT, { vm.updateTargetClip { it.copy(fit = FitMode.FIT) } }, { Text("Ajustar") })
                    Spacer(Modifier.width(6.dp))
                    FilterChip(clip.fit == FitMode.FILL, { vm.updateTargetClip { it.copy(fit = FitMode.FILL) } }, { Text("Preencher") })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Espelhar:", modifier = Modifier.padding(end = 8.dp))
                    FilterChip(clip.flipH, { vm.setFlip(h = !clip.flipH) }, { Text("Horizontal") })
                    Spacer(Modifier.width(6.dp))
                    FilterChip(clip.flipV, { vm.setFlip(v = !clip.flipV) }, { Text("Vertical") })
                }
                Row {
                    TextButton(onClick = { set { it.copy(rotation = it.rotation + 90f) }; vm.endLive() }) { Text("Girar 90°") }
                    TextButton(onClick = { vm.updateTargetClip { it.copy(fit = FitMode.FILL) } }) { Text("Quadrado/Preencher") }
                }
                Text("Dica: arraste, pinçe e gire com os dedos direto na prévia.", style = MaterialTheme.typography.bodySmall)
                LabeledSlider("Escala", t.scale, 0.2f..4f, { "%.2fx".format(it) }, { v -> set { it.copy(scale = v) } }, vm::endLive)
                LabeledSlider("Posição X", t.offsetX, -1f..1f, ::pct, { v -> set { it.copy(offsetX = v) } }, vm::endLive)
                LabeledSlider("Posição Y", t.offsetY, -1f..1f, ::pct, { v -> set { it.copy(offsetY = v) } }, vm::endLive)
                LabeledSlider("Rotação", t.rotation, -180f..180f, { "${it.roundToInt()}°" }, { v -> set { it.copy(rotation = v) } }, vm::endLive)
                val hasHere = Keyframes.hasKeyframeNear(clip, local)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = vm::toggleKeyframe) {
                        Text(if (hasHere) "◆ Remover quadro-chave" else "◇ Adicionar quadro-chave")
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("${clip.keyframes.size} no clipe", style = MaterialTheme.typography.bodySmall)
                }
                Row {
                    TextButton(onClick = vm::clearKeyframes, enabled = clip.keyframes.isNotEmpty()) { Text("Limpar quadros-chave") }
                    TextButton(onClick = { vm.updateTargetClip { it.copy(transform = Transform(), keyframes = emptyList()) } }) { Text("Redefinir") }
                }
                Text(
                    "Com quadros-chave, mova a agulha e altere os controles: um novo quadro-chave é criado e o movimento é animado.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Panel.TRANSITION -> TransitionPanel(vm, state, project)
            Panel.RATIO -> LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(AspectRatio.entries) { a ->
                    FilterChip(project.aspect == a, { vm.setAspect(a) }, { Text(a.label) })
                }
            }
            Panel.AI -> {
                var sensitivity by remember { mutableFloatStateOf(0.5f) }
                Text("Os recursos abaixo rodam no aparelho, sem internet.", style = MaterialTheme.typography.bodySmall)
                LabeledSlider("Sensibilidade de cenas", sensitivity, 0f..1f, ::pct0, { sensitivity = it }, {})
                Row {
                    OutlinedButton(onClick = { vm.detectScenes(sensitivity) }, enabled = clip?.type == MediaType.VIDEO) {
                        Text("Detectar cenas e dividir")
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = vm::autoColor, enabled = clip != null) { Text("Cor automática") }
                }
            }
            Panel.AUDIO -> {
                Row {
                    OutlinedButton(onClick = pickers.music) { Text("Adicionar música") }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = vm::extractAudio, enabled = project.clips.isNotEmpty()) { Text("Extrair áudio do clipe") }
                }
                SwitchRow("Repetir música até o fim do vídeo", project.musicLoop, vm::setMusicLoop)
                if (project.music.isEmpty()) Text("Nenhuma música. O som original dos clipes é ajustado em Volume (selecione um clipe).", style = MaterialTheme.typography.bodySmall)
                project.music.forEach { m ->
                    Text("♪ ${m.name} — ${TimeFormat.short(m.durationUs)}", modifier = Modifier.clickable { vm.select(Selection.Music(m.id)) }.padding(vertical = 4.dp))
                }
            }
            Panel.MUSIC -> {
                val sel = state.selection as? Selection.Music
                val m = project.music.firstOrNull { it.id == sel?.id }
                if (m == null) {
                    Text("Selecione uma música na linha do tempo.")
                } else {
                    Text(m.name, style = MaterialTheme.typography.bodyMedium)
                    LabeledSlider("Volume", m.volume, 0f..2f, { "${(it * 100).roundToInt()}%" },
                        { v -> vm.updateMusicLive(m.id) { it.copy(volume = v) } }, vm::endLive)
                    val srcS = m.sourceDurationUs / 1_000_000f
                    LabeledSlider("Início", m.trimStartUs / 1_000_000f, 0f..srcS, { TimeFormat.short((it * 1e6).toLong()) },
                        { v -> vm.updateMusicLive(m.id) { it.copy(trimStartUs = (v * 1e6).toLong().coerceAtMost(it.trimEndUs - 500_000L).coerceAtLeast(0)) } }, vm::endLive)
                    LabeledSlider("Fim", m.trimEndUs / 1_000_000f, 0f..srcS, { TimeFormat.short((it * 1e6).toLong()) },
                        { v -> vm.updateMusicLive(m.id) { it.copy(trimEndUs = (v * 1e6).toLong().coerceAtLeast(it.trimStartUs + 500_000L).coerceAtMost(it.sourceDurationUs)) } }, vm::endLive)
                    Text("Voz / tom", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(com.rucksgames.flowers.core.model.VoiceFx.entries) { v -> FilterChip(m.voice == v, { vm.setVoice(m.id, v) }, { Text(v.label) }) }
                    }
                    SwitchRow("Repetir músicas até o fim do vídeo", project.musicLoop, vm::setMusicLoop)
                    Text("Segure e arraste o áudio na faixa para mudá-lo de lugar.", style = MaterialTheme.typography.bodySmall)
                }
            }
            Panel.TEXT -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.startEditText(NEW_TEXT_ID) }) { Text("Adicionar texto") }
                    OutlinedButton(onClick = pickers.srtImport) { Text("Importar .srt") }
                }
                Row {
                    TextButton(onClick = pickers.srtExport, enabled = project.texts.any { it.isSubtitle }) { Text("Exportar legendas .srt") }
                }
                Text("Toque em um texto na faixa para editar; segure e arraste para mover no tempo.", style = MaterialTheme.typography.bodySmall)
            }
            Panel.TEXT_STYLE -> {
                val sel = state.selection as? Selection.Text
                val t = project.texts.firstOrNull { it.id == sel?.id }
                if (t == null) {
                    Text("Selecione um texto na linha do tempo.")
                } else {
                    LabeledSlider("Tamanho", t.size, 0.02f..0.2f, { "${(it * 100).roundToInt()}" },
                        { v -> vm.updateTextLive(t.id) { it.copy(size = v) } }, vm::endLive)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        items(TEXT_COLORS) { c ->
                            Box(
                                Modifier
                                    .size(30.dp)
                                    .background(c, CircleShape)
                                    .border(if (t.color == c.toArgb()) 3.dp else 1.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                    .clickable { vm.updateText(t.id) { it.copy(color = c.toArgb()) } },
                            )
                        }
                    }
                    SwitchRow("Fundo", t.background) { b -> vm.updateText(t.id) { it.copy(background = b) } }
                    SwitchRow("Negrito", t.bold) { b -> vm.updateText(t.id) { it.copy(bold = b) } }
                    SwitchRow("Aparecer/desaparecer suave", t.fade) { b -> vm.updateText(t.id) { it.copy(fade = b) } }
                    SwitchRow("É legenda (exportável em .srt)", t.isSubtitle) { b -> vm.updateText(t.id) { it.copy(isSubtitle = b) } }
                    LabeledSlider("Posição X", t.x, 0f..1f, ::pct0, { v -> vm.updateTextLive(t.id) { it.copy(x = v) } }, vm::endLive)
                    LabeledSlider("Posição Y", t.y, 0f..1f, ::pct0, { v -> vm.updateTextLive(t.id) { it.copy(y = v) } }, vm::endLive)
                }
            }
            Panel.NONE -> {}
        }
        if (clip == null && state.panel in CLIP_PANELS) {
            Text("Posicione a agulha sobre um clipe ou selecione-o.")
        }
    }
}

private val CLIP_PANELS = setOf(Panel.SPEED, Panel.VOLUME, Panel.ADJUST, Panel.TRANSFORM, Panel.ANIM, Panel.FX, Panel.MASK, Panel.CHROMA)

private val TEXT_COLORS = listOf(
    Color.White, Color.Black, Color(0xFFFFEB3B), Color(0xFFFF5252), Color(0xFF69F0AE),
    Color(0xFF40C4FF), Color(0xFFE040FB), Color(0xFFFF9100),
)

internal fun pct(v: Float) = "${(v * 100).roundToInt()}%"
internal fun pct0(v: Float) = "${(v * 100).roundToInt()}%"

@UnstableApi
@Composable
private fun TransitionPanel(vm: EditorViewModel, state: EditorUiState, project: Project) {
    val sel = state.selection as? Selection.TransitionAt
    val index = sel?.afterIndex ?: vm.targetClipIndex().coerceAtMost(project.clips.size - 2)
    if (index < 0 || index >= project.clips.lastIndex) {
        Text("Toque no botão entre dois clipes na linha do tempo.")
        return
    }
    val current = project.clips[index].transitionOut
    Text("Entre o clipe ${index + 1} e o ${index + 2}", style = MaterialTheme.typography.bodySmall)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(TransitionType.entries) { t ->
            FilterChip(current.type == t, { vm.setTransition(index, current.copy(type = t)) }, { Text(t.label) })
        }
    }
    if (current.type != TransitionType.NONE) {
        var dur by remember(index, current.durationUs) { mutableFloatStateOf(current.durationUs / 1_000_000f) }
        LabeledSlider("Duração", dur, 0.2f..2f, { "%.1fs".format(it) }, { dur = it }) {
            vm.setTransition(index, current.copy(durationUs = (dur * 1_000_000).toLong()))
        }
    }
    TextButton(onClick = { vm.applyTransitionToAll(current) }) { Text("Aplicar a todas") }
}

@Composable
private fun PanelHeader(title: String, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        TextButton(onClick = onClose) { Text("Concluir") }
    }
}

@Composable
fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    format: (Float) -> String,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(96.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            onValueChangeFinished = onDone,
            valueRange = range,
            modifier = Modifier.weight(1f),
        )
        Text(format(value), style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(52.dp).padding(start = 6.dp))
    }
}

@Composable
internal fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun <T> Chips(values: List<T>, label: (T) -> String, selected: T, onSelect: (T) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(values) { v -> FilterChip(v == selected, { onSelect(v) }, { Text(label(v)) }) }
    }
}


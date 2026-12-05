package com.rucksgames.flowers.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import com.rucksgames.flowers.core.TimeFormat
import com.rucksgames.flowers.core.anim.AnimKind
import com.rucksgames.flowers.core.anim.AnimPresets
import com.rucksgames.flowers.core.anim.FilterPresets
import com.rucksgames.flowers.core.anim.FxPresets
import com.rucksgames.flowers.core.model.HslBand
import com.rucksgames.flowers.core.model.MaskType
import com.rucksgames.flowers.core.model.MediaType
import com.rucksgames.flowers.core.model.Project
import com.rucksgames.flowers.core.model.SpeedPoint
import com.rucksgames.flowers.core.model.VideoClip
import com.rucksgames.flowers.core.timeline.SpeedPresets
import com.rucksgames.flowers.timeline.Selection
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

private val Accent = Color(0xFFC41E2E)

@Composable
private fun Tabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 4.dp)) {
        items(options.size) { i -> FilterChip(selected == i, { onSelect(i) }, { Text(options[i]) }) }
    }
}

// ------------------------------------------------------------------ Velocidade

/** 0..0,5 do controle = 0,1x..1x (passos de 0,1); 0,5..1 = 1x..100x (escala logarítmica). */
internal fun sliderToSpeed(s: Float): Float = if (s <= 0.5f) {
    ((0.1f + s / 0.5f * 0.9f) * 10f).roundToInt() / 10f
} else {
    val v = 10f.pow((s - 0.5f) / 0.5f * 2f)
    when {
        v < 2f -> (v * 10f).roundToInt() / 10f
        v < 10f -> (v * 2f).roundToInt() / 2f
        else -> v.roundToInt().toFloat()
    }
}

internal fun speedToSlider(v: Float): Float =
    if (v <= 1f) ((v - 0.1f) / 0.9f * 0.5f).coerceIn(0f, 0.5f) else (0.5f + log10(v) / 2f * 0.5f).coerceIn(0.5f, 1f)

@UnstableApi
@Composable
fun SpeedPanel(vm: EditorViewModel, clip: VideoClip) {
    if (clip.type == MediaType.IMAGE) {
        Text("Para imagens, ajuste a duração arrastando as alças na linha do tempo.")
        return
    }
    var tab by remember { mutableIntStateOf(if (clip.speedCurve.isNullOrEmpty()) 0 else 1) }
    Tabs(listOf("Normal", "Curva", "Efeitos de velocidade"), tab) { tab = it }
    when (tab) {
        0 -> {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf(0.5f, 1f, 1.5f, 2f, 3f, 5f, 10f, 50f, 100f)) { v ->
                    FilterChip(clip.speedCurve.isNullOrEmpty() && clip.speed == v, { vm.setSpeedCurve(null); vm.setSpeed(v); vm.endLive() }, { Text("${fmtSpeed(v)}x") })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    value = speedToSlider(clip.speed),
                    onValueChange = { s -> if (!clip.speedCurve.isNullOrEmpty()) vm.setSpeedCurve(null); vm.setSpeed(sliderToSpeed(s)) },
                    onValueChangeFinished = vm::endLive,
                    modifier = Modifier.weight(1f),
                )
                Text("${fmtSpeed(clip.speed)}x", modifier = Modifier.width(60.dp).padding(start = 8.dp))
            }
            Text("Duração: ${TimeFormat.short(clip.outputDurationUs)}", style = MaterialTheme.typography.bodySmall)
            SwitchRow("Alterar tom (lento = grave, rápido = fino)", clip.pitchWithSpeed, vm::setPitchWithSpeed)
        }
        1 -> SpeedCurveEditor(vm, clip)
        else -> {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(SpeedPresets.all) { p -> FilterChip(clip.speedCurve == p.points, { vm.setSpeedCurve(p.points); vm.endLive() }, { Text(p.name) }) }
            }
            Text("Depois de escolher, ajuste os pontos na aba Curva.", style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { vm.setSpeedCurve(null); vm.endLive() }, enabled = !clip.speedCurve.isNullOrEmpty()) { Text("Remover curva") }
        }
    }
}

private fun fmtSpeed(v: Float): String = if (v == v.toInt().toFloat()) v.toInt().toString() else "%.1f".format(v)

/** Gráfico de velocidade: toque adiciona ponto, arraste move, toque longo remove. Alto = rápido. */
@UnstableApi
@Composable
private fun SpeedCurveEditor(vm: EditorViewModel, clip: VideoClip) {
    val points = clip.speedCurve ?: listOf(SpeedPoint(0f, 1f), SpeedPoint(0.5f, 1f), SpeedPoint(1f, 1f))
    val current by rememberUpdatedState(points)
    var dragIndex by remember { mutableIntStateOf(-1) }
    fun yToSpeed(y: Float, h: Float) = 10f.pow((1f - y / h) * 2f - 1f).coerceIn(0.1f, 10f)
    fun speedToY(v: Float, h: Float) = (1f - (log10(v.coerceIn(0.1f, 10f)) + 1f) / 2f) * h
    Box(
        Modifier
            .fillMaxWidth()
            .height(130.dp)
            .background(Color(0xFF16161C), RoundedCornerShape(8.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { o ->
                        val pos = (o.x / size.width).coerceIn(0f, 1f)
                        vm.setSpeedCurve((current + SpeedPoint(pos, yToSpeed(o.y, size.height.toFloat()))).sortedBy { it.pos })
                        vm.endLive()
                    },
                    onLongPress = { o ->
                        val list = current
                        if (list.size > 2) {
                            val i = list.indices.minByOrNull { abs(list[it].pos * size.width - o.x) } ?: return@detectTapGestures
                            vm.setSpeedCurve(list.filterIndexed { j, _ -> j != i })
                            vm.endLive()
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { o ->
                        val list = current
                        dragIndex = list.indices.minByOrNull { abs(list[it].pos * size.width - o.x) } ?: -1
                    },
                    onDragEnd = { dragIndex = -1; vm.endLive() },
                    onDragCancel = { dragIndex = -1; vm.endLive() },
                    onDrag = { change, _ ->
                        change.consume()
                        val i = dragIndex
                        val list = current.toMutableList()
                        if (i in list.indices) {
                            val x = (change.position.x / size.width).coerceIn(0f, 1f)
                            val lo = if (i == 0) 0f else list[i - 1].pos + 0.02f
                            val hi = if (i == list.lastIndex) 1f else list[i + 1].pos - 0.02f
                            val pos = if (i == 0) 0f else if (i == list.lastIndex) 1f else x.coerceIn(lo, hi)
                            list[i] = SpeedPoint(pos, yToSpeed(change.position.y.coerceIn(0f, size.height.toFloat()), size.height.toFloat()))
                            vm.setSpeedCurve(list)
                        }
                    },
                )
            },
    ) {
        Canvas(Modifier.fillMaxWidth().height(130.dp)) {
            val h = size.height
            val w = size.width
            listOf(0.1f, 1f, 10f).forEach { v ->
                val y = speedToY(v, h)
                drawLine(Color(0x33FFFFFF), Offset(0f, y), Offset(w, y), strokeWidth = if (v == 1f) 2f else 1f)
            }
            val path = Path()
            val n = 60
            for (k in 0..n) {
                val pos = k / n.toFloat()
                val y = speedToY(com.rucksgames.flowers.core.timeline.SpeedCurves.speedAt(points, pos), h)
                if (k == 0) path.moveTo(0f, y) else path.lineTo(pos * w, y)
            }
            drawPath(path, Accent, style = Stroke(4f))
            points.forEach { p -> drawCircle(Color.White, 9f, Offset(p.pos * w, speedToY(p.speed, h))); drawCircle(Accent, 6f, Offset(p.pos * w, speedToY(p.speed, h))) }
        }
        Text("10x", color = Color(0x99FFFFFF), style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.TopStart).padding(4.dp))
        Text("0,1x", color = Color(0x99FFFFFF), style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.BottomStart).padding(4.dp))
    }
    Text(
        "Toque para adicionar ponto, arraste para mudar, segure para remover. Duração: ${TimeFormat.short(clip.outputDurationUs)}",
        style = MaterialTheme.typography.bodySmall,
    )
    TextButton(onClick = { vm.setSpeedCurve(null); vm.endLive() }, enabled = !clip.speedCurve.isNullOrEmpty()) { Text("Remover curva") }
}

// ------------------------------------------------------------------ Ajustar

@UnstableApi
@Composable
fun AdjustPanel(vm: EditorViewModel, clip: VideoClip) {
    var tab by remember { mutableIntStateOf(0) }
    Tabs(listOf("Predefinições", "Ajustar", "HSL", "Qualidade"), tab) { tab = it }
    when (tab) {
        0 -> {
            var cat by remember { mutableStateOf(FilterPresets.get(clip.presetId)?.category ?: FilterPresets.categories.first()) }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(FilterPresets.categories) { c -> FilterChip(cat == c, { cat = c }, { Text(c) }) }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { FilterChip(clip.presetId == null, { vm.setPreset(null) }, { Text("Nenhum") }) }
                items(FilterPresets.all.filter { it.category == cat }) { p -> FilterChip(clip.presetId == p.id, { vm.setPreset(p.id) }, { Text(p.name) }) }
            }
            if (clip.presetId != null) {
                LabeledSlider("Intensidade", clip.filterIntensity, 0f..1f, ::pct0, { v -> vm.updateTargetClipLive { it.copy(filterIntensity = v) } }, vm::endLive)
            }
        }
        1 -> {
            Row {
                OutlinedButton(onClick = vm::autoColor) { Text("Ajuste automático") }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { vm.updateTargetClip { it.copy(color = com.rucksgames.flowers.core.model.ColorAdjust(), look = com.rucksgames.flowers.core.model.Look(hsl = it.look.hsl)) } }) { Text("Redefinir") }
            }
            val c = clip.color
            val l = clip.look
            fun col(f: (com.rucksgames.flowers.core.model.ColorAdjust) -> com.rucksgames.flowers.core.model.ColorAdjust) = vm.updateTargetClipLive { it.copy(color = f(it.color)) }
            LabeledSlider("Brilho", c.brightness, -0.5f..0.5f, ::pct, { v -> col { it.copy(brightness = v) } }, vm::endLive)
            LabeledSlider("Contraste", c.contrast, -0.6f..0.6f, ::pct, { v -> col { it.copy(contrast = v) } }, vm::endLive)
            LabeledSlider("Saturação", c.saturation, -100f..100f, { "${it.roundToInt()}" }, { v -> col { it.copy(saturation = v) } }, vm::endLive)
            LabeledSlider("Iluminação", c.lightness, -50f..50f, { "${it.roundToInt()}" }, { v -> col { it.copy(lightness = v) } }, vm::endLive)
            LabeledSlider("Temperatura", l.temperature, -1f..1f, ::pct, { v -> vm.updateLookLive { it.copy(temperature = v) } }, vm::endLive)
            LabeledSlider("Matiz (tint)", l.tint, -1f..1f, ::pct, { v -> vm.updateLookLive { it.copy(tint = v) } }, vm::endLive)
            LabeledSlider("Realces", l.highlights, -1f..1f, ::pct, { v -> vm.updateLookLive { it.copy(highlights = v) } }, vm::endLive)
            LabeledSlider("Sombras", l.shadows, -1f..1f, ::pct, { v -> vm.updateLookLive { it.copy(shadows = v) } }, vm::endLive)
            LabeledSlider("Brancos", l.whites, -1f..1f, ::pct, { v -> vm.updateLookLive { it.copy(whites = v) } }, vm::endLive)
            LabeledSlider("Pretos", l.blacks, -1f..1f, ::pct, { v -> vm.updateLookLive { it.copy(blacks = v) } }, vm::endLive)
            LabeledSlider("Nitidez", l.sharpen, 0f..1f, ::pct0, { v -> vm.updateLookLive { it.copy(sharpen = v) } }, vm::endLive)
            LabeledSlider("Fade", l.fade, 0f..1f, ::pct0, { v -> vm.updateLookLive { it.copy(fade = v) } }, vm::endLive)
            LabeledSlider("Vinheta", l.vignette, -1f..1f, ::pct, { v -> vm.updateLookLive { it.copy(vignette = v) } }, vm::endLive)
            LabeledSlider("Granulado", l.grain, 0f..1f, ::pct0, { v -> vm.updateLookLive { it.copy(grain = v) } }, vm::endLive)
        }
        2 -> HslTab(vm, clip)
        else -> {
            Row {
                OutlinedButton(onClick = vm::autoEnhance) { Text("Aprimorar automaticamente") }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = { vm.updateLookLive { it.copy(sharpen = 0.5f, denoise = maxOf(it.denoise, 0.2f)) }; vm.endLive() }) { Text("Aprimorar qualidade") }
            }
            OutlinedButton(onClick = vm::autoColor) { Text("Ajuste automático de cor") }
            LabeledSlider("Reduzir ruído", clip.look.denoise, 0f..1f, ::pct0, { v -> vm.updateLookLive { it.copy(denoise = v) } }, vm::endLive)
            LabeledSlider("Nitidez", clip.look.sharpen, 0f..1f, ::pct0, { v -> vm.updateLookLive { it.copy(sharpen = v) } }, vm::endLive)
            LabeledSlider("Desfoque", clip.look.blur, 0f..1f, ::pct0, { v -> vm.updateLookLive { it.copy(blur = v) } }, vm::endLive)
        }
    }
    TextButton(onClick = vm::applyLookToAll) { Text("Aplicar a todos os clipes") }
}

@UnstableApi
@Composable
private fun HslTab(vm: EditorViewModel, clip: VideoClip) {
    var band by remember { mutableStateOf(HslBand.RED) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 4.dp)) {
        items(HslBand.entries) { b ->
            Box(
                Modifier
                    .size(30.dp)
                    .background(Color(b.rgb), CircleShape)
                    .border(if (b == band) 3.dp else 1.dp, if (b == band) Color.White else Color(0x55FFFFFF), CircleShape)
                    .clickable { band = b },
            )
        }
    }
    val adj = clip.look.hsl.getOrNull(band.ordinal) ?: com.rucksgames.flowers.core.model.HslAdjust()
    val neutral = band == HslBand.BLACK || band == HslBand.GRAY || band == HslBand.WHITE
    Text(band.label, style = MaterialTheme.typography.labelLarge)
    if (neutral) {
        LabeledSlider("Cor", adj.hue, -180f..180f, { "${it.roundToInt()}°" }, { v -> vm.updateLookLive { it.withHsl(band) { h -> h.copy(hue = v) } } }, vm::endLive)
        LabeledSlider("Tingir", adj.sat, 0f..100f, { "${it.roundToInt()}" }, { v -> vm.updateLookLive { it.withHsl(band) { h -> h.copy(sat = v) } } }, vm::endLive)
        LabeledSlider("Luminosidade", adj.light, -100f..100f, { "${it.roundToInt()}" }, { v -> vm.updateLookLive { it.withHsl(band) { h -> h.copy(light = v) } } }, vm::endLive)
        Text("Ex.: para deixar o preto cinza, suba a Luminosidade; para puxar para vermelho, escolha a Cor e suba Tingir.", style = MaterialTheme.typography.bodySmall)
    } else {
        LabeledSlider("Matiz", adj.hue, -180f..180f, { "${it.roundToInt()}°" }, { v -> vm.updateLookLive { it.withHsl(band) { h -> h.copy(hue = v) } } }, vm::endLive)
        LabeledSlider("Saturação", adj.sat, -100f..100f, { "${it.roundToInt()}" }, { v -> vm.updateLookLive { it.withHsl(band) { h -> h.copy(sat = v) } } }, vm::endLive)
        LabeledSlider("Luminosidade", adj.light, -100f..100f, { "${it.roundToInt()}" }, { v -> vm.updateLookLive { it.withHsl(band) { h -> h.copy(light = v) } } }, vm::endLive)
        Text("Ex.: para trocar vermelho por azul, escolha Vermelho e mova a Matiz.", style = MaterialTheme.typography.bodySmall)
    }
    TextButton(onClick = { vm.updateLookLive { it.copy(hsl = List(HslBand.entries.size) { com.rucksgames.flowers.core.model.HslAdjust() }) }; vm.endLive() }) { Text("Redefinir HSL") }
}

// ------------------------------------------------------------------ Animações e efeitos

@UnstableApi
@Composable
fun AnimPanel(vm: EditorViewModel, clip: VideoClip) {
    var tab by remember { mutableIntStateOf(if (clip.animCombo != null) 2 else 0) }
    Tabs(listOf("Entrada", "Saída", "Combo"), tab) { tab = it }
    val kind = when (tab) { 0 -> AnimKind.IN; 1 -> AnimKind.OUT; else -> AnimKind.COMBO }
    val list = when (kind) { AnimKind.IN -> AnimPresets.inAnims; AnimKind.OUT -> AnimPresets.outAnims; AnimKind.COMBO -> AnimPresets.combos }
    val current = when (kind) { AnimKind.IN -> clip.animIn; AnimKind.OUT -> clip.animOut; AnimKind.COMBO -> clip.animCombo }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item { FilterChip(current == null, { vm.setAnim(kind, null) }, { Text("Nenhuma") }) }
        items(list) { a -> FilterChip(current?.id == a.id, { vm.setAnim(kind, a.id) }, { Text(a.name) }) }
    }
    if (current != null && kind != AnimKind.COMBO) {
        val maxS = (clip.outputDurationUs / 1_000_000f).coerceAtLeast(0.2f)
        var d by remember(current) { mutableFloatStateOf(current.durationUs / 1_000_000f) }
        LabeledSlider("Duração", d.coerceAtMost(maxS), 0.1f..maxS, { "%.1fs".format(it) }, { d = it }) {
            vm.setAnim(kind, current.id, (d * 1_000_000).toLong())
        }
    }
    Text("Toque em ▶ para ver. As animações aparecem com uma linha vermelha no clipe.", style = MaterialTheme.typography.bodySmall)
}

@UnstableApi
@Composable
fun FxPanel(vm: EditorViewModel, clip: VideoClip) {
    var cat by remember { mutableStateOf(FxPresets.categories.first()) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(FxPresets.categories) { c -> FilterChip(cat == c, { cat = c }, { Text(c) }) }
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(FxPresets.all.filter { it.category == cat }) { fx ->
            FilterChip(clip.effects.any { it.id == fx.id }, { vm.toggleFx(fx.id) }, { Text(fx.name) })
        }
    }
    clip.effects.forEach { fx ->
        val def = FxPresets.get(fx.id) ?: return@forEach
        Text(def.name, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
        LabeledSlider("Intensidade", fx.intensity, 0f..1f, ::pct0, { v -> vm.updateFxLive(fx.id) { it.copy(intensity = v) } }, vm::endLive)
        LabeledSlider("Velocidade", fx.speed, 0.25f..3f, { "%.2fx".format(it) }, { v -> vm.updateFxLive(fx.id) { it.copy(speed = v) } }, vm::endLive)
    }
    if (clip.effects.isEmpty()) Text("Escolha um ou mais efeitos para o clipe.", style = MaterialTheme.typography.bodySmall)
}

// ------------------------------------------------------------------ Máscara e chroma key

@UnstableApi
@Composable
fun MaskPanel(vm: EditorViewModel, clip: VideoClip) {
    val m = clip.mask
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(MaskType.entries) { t -> FilterChip(m.type == t, { vm.updateMaskLive { it.copy(type = t) }; vm.endLive() }, { Text(t.label) }) }
    }
    if (m.type != MaskType.NONE) {
        SwitchRow("Inverter", m.invert) { v -> vm.updateMaskLive { it.copy(invert = v) }; vm.endLive() }
        LabeledSlider("Borda suave", m.feather, 0f..0.3f, ::pct0, { v -> vm.updateMaskLive { it.copy(feather = v) } }, vm::endLive)
        LabeledSlider("Largura", m.w, 0.02f..2f, ::pct0, { v -> vm.updateMaskLive { it.copy(w = v) } }, vm::endLive)
        LabeledSlider("Altura", m.h, 0.02f..2f, ::pct0, { v -> vm.updateMaskLive { it.copy(h = v) } }, vm::endLive)
        LabeledSlider("Rotação", m.rotation, -180f..180f, { "${it.roundToInt()}°" }, { v -> vm.updateMaskLive { it.copy(rotation = v) } }, vm::endLive)
        Text("Com este painel aberto, arraste, pinçe e gire a máscara direto na prévia.", style = MaterialTheme.typography.bodySmall)
    }
}

@UnstableApi
@Composable
fun ChromaPanel(vm: EditorViewModel, clip: VideoClip, state: EditorUiState) {
    val k = clip.chroma
    SwitchRow("Remover cor de fundo", k.enabled) { v -> vm.updateChromaLive { it.copy(enabled = v) }; vm.endLive() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).background(Color(k.color), CircleShape).border(1.dp, Color.White, CircleShape))
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = { vm.setChromaPicking(!state.pickingChroma) }) {
            Text(if (state.pickingChroma) "Cancelar conta-gotas" else "Conta-gotas")
        }
        Spacer(Modifier.width(6.dp))
        TextButton(onClick = { vm.updateChromaLive { it.copy(enabled = true, color = 0xFF00FF00.toInt()) }; vm.endLive() }) { Text("Verde") }
        TextButton(onClick = { vm.updateChromaLive { it.copy(enabled = true, color = 0xFF0047FF.toInt()) }; vm.endLive() }) { Text("Azul") }
    }
    LabeledSlider("Intensidade", k.strength, 0f..1f, ::pct0, { v -> vm.updateChromaLive { it.copy(strength = v) } }, vm::endLive)
    LabeledSlider("Suavidade", k.softness, 0f..1f, ::pct0, { v -> vm.updateChromaLive { it.copy(softness = v) } }, vm::endLive)
    LabeledSlider("Tirar reflexo", k.spill, 0f..1f, ::pct0, { v -> vm.updateChromaLive { it.copy(spill = v) } }, vm::endLive)
    Text("A área removida fica preta nesta versão; o fundo novo (camadas) chega na próxima etapa.", style = MaterialTheme.typography.bodySmall)
}

// ------------------------------------------------------------------ Batidas

@UnstableApi
@Composable
fun BeatsPanel(vm: EditorViewModel, state: EditorUiState, project: Project) {
    val sel = state.selection as? Selection.Music
    val a = project.music.firstOrNull { it.id == sel?.id }
    if (a == null) {
        Text("Selecione um áudio na linha do tempo.")
        return
    }
    var sens by remember { mutableFloatStateOf(0.5f) }
    Text("${a.beats.size} batidas marcadas em \"${a.name}\"", style = MaterialTheme.typography.bodyMedium)
    Row {
        OutlinedButton(onClick = vm::addBeatHere) { Text("Marcar aqui") }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = { vm.autoBeats(sens) }) { Text("Detectar automático") }
    }
    LabeledSlider("Sensibilidade", sens, 0f..1f, ::pct0, { sens = it }, {})
    TextButton(onClick = vm::clearBeats, enabled = a.beats.isNotEmpty()) { Text("Limpar batidas") }
    Text("As batidas aparecem como bandeirinhas amarelas na forma de onda.", style = MaterialTheme.typography.bodySmall)
}


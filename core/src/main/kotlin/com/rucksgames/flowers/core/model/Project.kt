package com.rucksgames.flowers.core.model

import com.rucksgames.flowers.core.timeline.SpeedCurves

/** Proporções de tela suportadas pelo projeto. */
enum class AspectRatio(val w: Int, val h: Int, val label: String) {
    R16_9(16, 9, "16:9"),
    R9_16(9, 16, "9:16"),
    R1_1(1, 1, "1:1"),
    R4_5(4, 5, "4:5"),
    R4_3(4, 3, "4:3"),
    R21_9(21, 9, "21:9");

    val ratio: Float get() = w.toFloat() / h.toFloat()

    /** Dimensões (pares) cujo lado menor é [shortSide]. Ex.: 1080 em 9:16 -> 1080x1920. */
    fun sizeForShortSide(shortSide: Int): Pair<Int, Int> {
        val (width, height) = if (w >= h) {
            Pair(shortSide * w / h.toFloat(), shortSide.toFloat())
        } else {
            Pair(shortSide.toFloat(), shortSide * h / w.toFloat())
        }
        return Pair(even(width), even(height))
    }

    companion object {
        fun even(v: Float): Int {
            val i = Math.round(v)
            return if (i % 2 == 0) i else i + 1
        }
    }
}

enum class MediaType { VIDEO, IMAGE }

enum class FitMode { FIT, FILL }

enum class FilterType(val label: String) {
    NONE("Nenhum"),
    MONO("P&B"),
    SEPIA("Sépia"),
    VINTAGE("Vintage"),
    COOL("Frio"),
    WARM("Quente"),
    DRAMA("Drama"),
    FADED("Desbotado"),
    INVERT("Negativo"),
}

enum class TransitionType(val label: String) {
    NONE("Nenhuma"),
    FADE_BLACK("Apagão"),
    FADE_WHITE("Clarão"),
    ZOOM("Mergulho"),
    SLIDE("Empurrão ←"),
    SLIDE_RIGHT("Empurrão →"),
    SLIDE_UP("Elevador ↑"),
    SLIDE_DOWN("Queda ↓"),
    BLUR("Névoa"),
    GLITCH("Curto-Circuito"),
    SPIN("Redemoinho"),
    FLASH("Relâmpago"),
    SHAKE_ZOOM("Impacto"),
    WHIP("Chicote"),
    WIPE("Cortina"),
    PULSE("Batida"),
}

data class ColorAdjust(
    /** -1..1 */
    val brightness: Float = 0f,
    /** -1..1 */
    val contrast: Float = 0f,
    /** -100..100 */
    val saturation: Float = 0f,
    /** -180..180 graus */
    val hue: Float = 0f,
    /** -100..100 */
    val lightness: Float = 0f,
) {
    val isIdentity: Boolean
        get() = brightness == 0f && contrast == 0f && saturation == 0f && hue == 0f && lightness == 0f
}

/** Transformação geométrica do quadro. offsets em fração da largura/altura do quadro. */
data class Transform(
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val rotation: Float = 0f,
) {
    val isIdentity: Boolean
        get() = scale == 1f && offsetX == 0f && offsetY == 0f && rotation == 0f
}

/** Quadro-chave; [timeUs] é relativo ao início do clipe na saída (já considerando velocidade). */
data class Keyframe(
    val timeUs: Long,
    val transform: Transform,
)

data class Transition(
    val type: TransitionType = TransitionType.NONE,
    val durationUs: Long = 600_000L,
)

data class VideoClip(
    val id: String,
    val uri: String,
    val type: MediaType,
    val name: String = "",
    /** Duração da mídia de origem. Para imagens é um limite alto que permite esticar o clipe. */
    val sourceDurationUs: Long,
    val width: Int = 0,
    val height: Int = 0,
    val hasAudio: Boolean = true,
    val trimStartUs: Long = 0L,
    val trimEndUs: Long = sourceDurationUs,
    val speed: Float = 1f,
    val volume: Float = 1f,
    val muted: Boolean = false,
    val color: ColorAdjust = ColorAdjust(),
    val filter: FilterType = FilterType.NONE,
    val filterIntensity: Float = 1f,
    val fit: FitMode = FitMode.FIT,
    val transform: Transform = Transform(),
    val keyframes: List<Keyframe> = emptyList(),
    /** Transição aplicada na passagem deste clipe para o próximo. */
    val transitionOut: Transition = Transition(),
    /** Arquivo proxy (baixa resolução) usado somente na prévia. */
    val proxyPath: String? = null,
    /** Curva de velocidade (null = velocidade constante [speed]). */
    val speedCurve: List<SpeedPoint>? = null,
    /** Altera o tom do áudio junto com a velocidade (lento = grave, rápido = fino). */
    val pitchWithSpeed: Boolean = false,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    /** Ajustes avançados (temperatura, sombras, HSL, vinheta, granulado, nitidez...). */
    val look: Look = Look(),
    /** Predefinição de filtro (id em FilterPresets), com intensidade em [filterIntensity]. */
    val presetId: String? = null,
    val chroma: ChromaKey = ChromaKey(),
    val mask: Mask = Mask(),
    val animIn: ClipAnim? = null,
    val animOut: ClipAnim? = null,
    /** Animação combo (ocupa o clipe inteiro; ignora entrada/saída). */
    val animCombo: ClipAnim? = null,
    val effects: List<ClipFx> = emptyList(),
) {
    val trimmedDurationUs: Long get() = trimEndUs - trimStartUs
    val outputDurationUs: Long
        get() = if (speedCurve.isNullOrEmpty() || type == MediaType.IMAGE) (trimmedDurationUs / speed.toDouble()).toLong()
        else SpeedCurves.outputDuration(trimmedDurationUs, speedCurve)

    /** Converte tempo local de saída (0..outputDuration) em tempo da mídia de origem. */
    fun sourceTimeAt(localOutputUs: Long): Long =
        if (speedCurve.isNullOrEmpty() || type == MediaType.IMAGE) trimStartUs + (localOutputUs * speed.toDouble()).toLong()
        else trimStartUs + SpeedCurves.sourceOffsetAt(trimmedDurationUs, speedCurve, localOutputUs)
}

data class SpeedPoint(
    /** Posição no trecho de origem, 0..1. */
    val pos: Float,
    /** Velocidade nesse ponto (0.1..10). */
    val speed: Float,
)

data class HslAdjust(val hue: Float = 0f, val sat: Float = 0f, val light: Float = 0f) {
    val isIdentity get() = hue == 0f && sat == 0f && light == 0f
}

/** Faixas de cor do HSL: 8 matizes + preto, cinza e branco. */
enum class HslBand(val label: String, val rgb: Int) {
    RED("Vermelho", 0xFFE53935.toInt()),
    ORANGE("Laranja", 0xFFFB8C00.toInt()),
    YELLOW("Amarelo", 0xFFFDD835.toInt()),
    GREEN("Verde", 0xFF43A047.toInt()),
    CYAN("Ciano", 0xFF00ACC1.toInt()),
    BLUE("Azul", 0xFF1E88E5.toInt()),
    PURPLE("Roxo", 0xFF8E24AA.toInt()),
    MAGENTA("Magenta", 0xFFD81B60.toInt()),
    BLACK("Preto", 0xFF111111.toInt()),
    GRAY("Cinza", 0xFF888888.toInt()),
    WHITE("Branco", 0xFFF5F2ED.toInt()),
}

data class Look(
    val temperature: Float = 0f, // -1..1
    val tint: Float = 0f,        // -1..1
    val highlights: Float = 0f,  // -1..1
    val shadows: Float = 0f,     // -1..1
    val whites: Float = 0f,      // -1..1
    val blacks: Float = 0f,      // -1..1
    val fade: Float = 0f,        // 0..1
    val vignette: Float = 0f,    // -1..1
    val grain: Float = 0f,       // 0..1
    val sharpen: Float = 0f,     // 0..1
    val blur: Float = 0f,        // 0..1
    val denoise: Float = 0f,     // 0..1
    val hsl: List<HslAdjust> = List(HslBand.entries.size) { HslAdjust() },
) {
    val isIdentity: Boolean
        get() = temperature == 0f && tint == 0f && highlights == 0f && shadows == 0f && whites == 0f &&
            blacks == 0f && fade == 0f && vignette == 0f && grain == 0f && sharpen == 0f && blur == 0f &&
            denoise == 0f && hsl.all { it.isIdentity }

    fun withHsl(band: HslBand, f: (HslAdjust) -> HslAdjust): Look {
        val list = hsl.toMutableList()
        while (list.size < HslBand.entries.size) list += HslAdjust()
        list[band.ordinal] = f(list[band.ordinal])
        return copy(hsl = list)
    }
}

data class ChromaKey(
    val enabled: Boolean = false,
    val color: Int = 0xFF00FF00.toInt(),
    val strength: Float = 0.35f,
    val softness: Float = 0.1f,
    val spill: Float = 0.5f,
)

enum class MaskType(val label: String) {
    NONE("Nenhuma"), LINEAR("Linear"), MIRROR("Espelho"), CIRCLE("Círculo"), RECT("Retângulo"), HEART("Coração"), STAR("Estrela")
}

data class Mask(
    val type: MaskType = MaskType.NONE,
    val cx: Float = 0.5f,
    val cy: Float = 0.5f,
    val w: Float = 0.5f,
    val h: Float = 0.5f,
    val rotation: Float = 0f,
    val feather: Float = 0.05f,
    val invert: Boolean = false,
)

/** Animação de clipe aplicada por id de [com.rucksgames.flowers.core.anim.AnimPresets]. */
data class ClipAnim(val id: String, val durationUs: Long = 500_000L)

/** Efeito de vídeo aplicado ao clipe (id de [com.rucksgames.flowers.core.anim.FxPresets]). */
data class ClipFx(val id: String, val intensity: Float = 0.6f, val speed: Float = 1f)

enum class AudioKind { MUSIC, EXTRACTED, EFFECT }

enum class VoiceFx(val label: String, val pitch: Float) {
    NONE("Normal", 1f), DEEP("Grave", 0.75f), MONSTER("Monstro", 0.55f), HIGH("Fina", 1.3f), CHIPMUNK("Esquilo", 1.7f)
}

data class AudioClip(
    val id: String,
    val uri: String,
    val name: String,
    val sourceDurationUs: Long,
    val trimStartUs: Long = 0L,
    val trimEndUs: Long = sourceDurationUs,
    val volume: Float = 1f,
    /** Início na linha do tempo (µs de saída). */
    val startUs: Long = 0L,
    val kind: AudioKind = AudioKind.MUSIC,
    val speed: Float = 1f,
    val voice: VoiceFx = VoiceFx.NONE,
    /** Marcas de batida (tempo relativo ao início da origem, µs). */
    val beats: List<Long> = emptyList(),
    /** Clipe de vídeo de onde o áudio foi extraído. */
    val sourceClipId: String? = null,
) {
    val durationUs: Long get() = ((trimEndUs - trimStartUs) / speed.toDouble()).toLong()
    val endUs: Long get() = startUs + durationUs
}

data class TextItem(
    val id: String,
    val text: String,
    val startUs: Long,
    val endUs: Long,
    /** Centro do texto, 0..1 da largura/altura. */
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    /** Altura da fonte como fração da altura do quadro. */
    val size: Float = 0.06f,
    val color: Int = 0xFFFFFFFF.toInt(),
    val background: Boolean = false,
    val bold: Boolean = true,
    val fade: Boolean = true,
    val isSubtitle: Boolean = false,
) {
    val durationUs: Long get() = endUs - startUs
}

data class Project(
    val id: String,
    val name: String,
    val aspect: AspectRatio = AspectRatio.R16_9,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val clips: List<VideoClip> = emptyList(),
    val music: List<AudioClip> = emptyList(),
    val musicLoop: Boolean = false,
    val texts: List<TextItem> = emptyList(),
    /** Tempo (µs) do quadro usado como capa do projeto. */
    val coverTimeUs: Long = 0L,
) {
    val durationUs: Long get() = clips.sumOf { it.outputDurationUs }
}

package com.rucksgames.flowers.storage

import com.rucksgames.flowers.core.model.AspectRatio
import com.rucksgames.flowers.core.model.AudioClip
import com.rucksgames.flowers.core.model.AudioKind
import com.rucksgames.flowers.core.model.ChromaKey
import com.rucksgames.flowers.core.model.ClipAnim
import com.rucksgames.flowers.core.model.ClipFx
import com.rucksgames.flowers.core.model.HslAdjust
import com.rucksgames.flowers.core.model.HslBand
import com.rucksgames.flowers.core.model.Look
import com.rucksgames.flowers.core.model.Mask
import com.rucksgames.flowers.core.model.MaskType
import com.rucksgames.flowers.core.model.SpeedPoint
import com.rucksgames.flowers.core.model.VoiceFx
import com.rucksgames.flowers.core.model.ColorAdjust
import com.rucksgames.flowers.core.model.FilterType
import com.rucksgames.flowers.core.model.FitMode
import com.rucksgames.flowers.core.model.Keyframe
import com.rucksgames.flowers.core.model.MediaType
import com.rucksgames.flowers.core.model.Project
import com.rucksgames.flowers.core.model.TextItem
import com.rucksgames.flowers.core.model.Transform
import com.rucksgames.flowers.core.model.Transition
import com.rucksgames.flowers.core.model.TransitionType
import com.rucksgames.flowers.core.model.VideoClip
import org.json.JSONArray
import org.json.JSONObject

/** Serialização do projeto em JSON versionado (tolerante a campos ausentes). */
object ProjectJson {
    private const val VERSION = 2

    fun encode(p: Project): String = JSONObject().apply {
        put("v", VERSION)
        put("id", p.id)
        put("name", p.name)
        put("aspect", p.aspect.name)
        put("createdAt", p.createdAt)
        put("updatedAt", p.updatedAt)
        put("musicLoop", p.musicLoop)
        put("cover", p.coverTimeUs)
        put("clips", JSONArray().apply { p.clips.forEach { put(clip(it)) } })
        put("music", JSONArray().apply { p.music.forEach { put(audio(it)) } })
        put("texts", JSONArray().apply { p.texts.forEach { put(text(it)) } })
    }.toString()

    fun decode(json: String): Project {
        val o = JSONObject(json)
        return Project(
            id = o.getString("id"),
            name = o.optString("name", "Projeto"),
            aspect = enumOr(o.optString("aspect"), AspectRatio.R16_9),
            createdAt = o.optLong("createdAt"),
            updatedAt = o.optLong("updatedAt"),
            musicLoop = o.optBoolean("musicLoop", false),
            coverTimeUs = o.optLong("cover", 0L),
            clips = o.optJSONArray("clips").objects().map(::readClip),
            music = legacyMusic(o.optInt("v", 1), o.optJSONArray("music").objects().map(::readAudio)),
            texts = o.optJSONArray("texts").objects().map(::readText),
        )
    }

    /** Projetos da versão 1 tocavam as músicas em sequência a partir do zero. */
    private fun legacyMusic(version: Int, list: List<AudioClip>): List<AudioClip> {
        if (version >= 2) return list
        var acc = 0L
        return list.map { a -> a.copy(startUs = acc).also { acc += a.durationUs } }
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, def: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: def

    private fun transform(t: Transform) = JSONObject().apply {
        put("s", t.scale.toDouble()); put("x", t.offsetX.toDouble()); put("y", t.offsetY.toDouble()); put("r", t.rotation.toDouble())
    }

    private fun readTransform(o: JSONObject?): Transform = if (o == null) Transform() else Transform(
        scale = o.optDouble("s", 1.0).toFloat(),
        offsetX = o.optDouble("x", 0.0).toFloat(),
        offsetY = o.optDouble("y", 0.0).toFloat(),
        rotation = o.optDouble("r", 0.0).toFloat(),
    )

    private fun clip(c: VideoClip) = JSONObject().apply {
        put("id", c.id); put("uri", c.uri); put("type", c.type.name); put("name", c.name)
        put("src", c.sourceDurationUs); put("w", c.width); put("h", c.height); put("audio", c.hasAudio)
        put("ts", c.trimStartUs); put("te", c.trimEndUs); put("speed", c.speed.toDouble())
        put("vol", c.volume.toDouble()); put("muted", c.muted)
        put("color", JSONObject().apply {
            put("b", c.color.brightness.toDouble()); put("c", c.color.contrast.toDouble())
            put("s", c.color.saturation.toDouble()); put("h", c.color.hue.toDouble()); put("l", c.color.lightness.toDouble())
        })
        put("filter", c.filter.name); put("fi", c.filterIntensity.toDouble()); put("fit", c.fit.name)
        put("tf", transform(c.transform))
        put("kf", JSONArray().apply {
            c.keyframes.forEach { k -> put(JSONObject().apply { put("t", k.timeUs); put("tf", transform(k.transform)) }) }
        })
        put("tr", JSONObject().apply { put("type", c.transitionOut.type.name); put("d", c.transitionOut.durationUs) })
        c.proxyPath?.let { put("proxy", it) }
        c.speedCurve?.let { pts -> put("curve", JSONArray().apply { pts.forEach { put(JSONObject().put("p", it.pos.toDouble()).put("s", it.speed.toDouble())) } }) }
        put("pitch", c.pitchWithSpeed); put("fh", c.flipH); put("fv", c.flipV)
        put("look", look(c.look))
        c.presetId?.let { put("preset", it) }
        put("chroma", JSONObject().put("on", c.chroma.enabled).put("c", c.chroma.color).put("st", c.chroma.strength.toDouble())
            .put("so", c.chroma.softness.toDouble()).put("sp", c.chroma.spill.toDouble()))
        put("mask", JSONObject().put("t", c.mask.type.name).put("x", c.mask.cx.toDouble()).put("y", c.mask.cy.toDouble())
            .put("w", c.mask.w.toDouble()).put("h", c.mask.h.toDouble()).put("r", c.mask.rotation.toDouble())
            .put("f", c.mask.feather.toDouble()).put("i", c.mask.invert))
        c.animIn?.let { put("ain", anim(it)) }
        c.animOut?.let { put("aout", anim(it)) }
        c.animCombo?.let { put("acombo", anim(it)) }
        put("fx", JSONArray().apply { c.effects.forEach { put(JSONObject().put("id", it.id).put("k", it.intensity.toDouble()).put("s", it.speed.toDouble())) } })
    }

    private fun anim(a: ClipAnim) = JSONObject().put("id", a.id).put("d", a.durationUs)
    private fun readAnim(o: JSONObject?): ClipAnim? = o?.let { ClipAnim(it.optString("id"), it.optLong("d", 500_000L)) }

    private fun look(l: Look) = JSONObject().apply {
        put("t", l.temperature.toDouble()); put("ti", l.tint.toDouble()); put("hi", l.highlights.toDouble())
        put("sh", l.shadows.toDouble()); put("wh", l.whites.toDouble()); put("bl", l.blacks.toDouble())
        put("fa", l.fade.toDouble()); put("vi", l.vignette.toDouble()); put("gr", l.grain.toDouble())
        put("sp", l.sharpen.toDouble()); put("bu", l.blur.toDouble()); put("dn", l.denoise.toDouble())
        put("hsl", JSONArray().apply { l.hsl.forEach { put(JSONArray().put(it.hue.toDouble()).put(it.sat.toDouble()).put(it.light.toDouble())) } })
    }

    private fun readLook(o: JSONObject?): Look {
        if (o == null) return Look()
        val arr = o.optJSONArray("hsl")
        val hsl = List(HslBand.entries.size) { i ->
            val a = arr?.optJSONArray(i)
            if (a == null) HslAdjust() else HslAdjust(a.optDouble(0, 0.0).toFloat(), a.optDouble(1, 0.0).toFloat(), a.optDouble(2, 0.0).toFloat())
        }
        fun f(k: String) = o.optDouble(k, 0.0).toFloat()
        return Look(
            temperature = f("t"), tint = f("ti"), highlights = f("hi"), shadows = f("sh"), whites = f("wh"), blacks = f("bl"),
            fade = f("fa"), vignette = f("vi"), grain = f("gr"), sharpen = f("sp"), blur = f("bu"), denoise = f("dn"), hsl = hsl,
        )
    }

    private fun readClip(o: JSONObject): VideoClip {
        val col = o.optJSONObject("color")
        val tr = o.optJSONObject("tr")
        val src = o.optLong("src", 1_000_000L)
        return VideoClip(
            id = o.getString("id"),
            uri = o.getString("uri"),
            type = enumOr(o.optString("type"), MediaType.VIDEO),
            name = o.optString("name", ""),
            sourceDurationUs = src,
            width = o.optInt("w"),
            height = o.optInt("h"),
            hasAudio = o.optBoolean("audio", true),
            trimStartUs = o.optLong("ts", 0L),
            trimEndUs = o.optLong("te", src),
            speed = o.optDouble("speed", 1.0).toFloat(),
            volume = o.optDouble("vol", 1.0).toFloat(),
            muted = o.optBoolean("muted", false),
            color = if (col == null) ColorAdjust() else ColorAdjust(
                brightness = col.optDouble("b", 0.0).toFloat(),
                contrast = col.optDouble("c", 0.0).toFloat(),
                saturation = col.optDouble("s", 0.0).toFloat(),
                hue = col.optDouble("h", 0.0).toFloat(),
                lightness = col.optDouble("l", 0.0).toFloat(),
            ),
            filter = enumOr(o.optString("filter"), FilterType.NONE),
            filterIntensity = o.optDouble("fi", 1.0).toFloat(),
            fit = enumOr(o.optString("fit"), FitMode.FIT),
            transform = readTransform(o.optJSONObject("tf")),
            keyframes = o.optJSONArray("kf").objects().map { Keyframe(it.optLong("t"), readTransform(it.optJSONObject("tf"))) },
            transitionOut = if (tr == null) Transition() else Transition(
                enumOr(tr.optString("type"), TransitionType.NONE), tr.optLong("d", 600_000L),
            ),
            proxyPath = if (o.has("proxy")) o.optString("proxy") else null,
            speedCurve = o.optJSONArray("curve")?.let { arr -> arr.objects().map { SpeedPoint(it.optDouble("p").toFloat(), it.optDouble("s", 1.0).toFloat()) } },
            pitchWithSpeed = o.optBoolean("pitch", false),
            flipH = o.optBoolean("fh", false),
            flipV = o.optBoolean("fv", false),
            look = readLook(o.optJSONObject("look")),
            presetId = if (o.has("preset")) o.optString("preset") else null,
            chroma = o.optJSONObject("chroma")?.let {
                ChromaKey(it.optBoolean("on"), it.optInt("c", 0xFF00FF00.toInt()), it.optDouble("st", 0.35).toFloat(),
                    it.optDouble("so", 0.1).toFloat(), it.optDouble("sp", 0.5).toFloat())
            } ?: ChromaKey(),
            mask = o.optJSONObject("mask")?.let {
                Mask(enumOr(it.optString("t"), MaskType.NONE), it.optDouble("x", 0.5).toFloat(), it.optDouble("y", 0.5).toFloat(),
                    it.optDouble("w", 0.5).toFloat(), it.optDouble("h", 0.5).toFloat(), it.optDouble("r", 0.0).toFloat(),
                    it.optDouble("f", 0.05).toFloat(), it.optBoolean("i"))
            } ?: Mask(),
            animIn = readAnim(o.optJSONObject("ain")),
            animOut = readAnim(o.optJSONObject("aout")),
            animCombo = readAnim(o.optJSONObject("acombo")),
            effects = o.optJSONArray("fx").objects().map { ClipFx(it.optString("id"), it.optDouble("k", 0.6).toFloat(), it.optDouble("s", 1.0).toFloat()) },
        )
    }

    private fun audio(a: AudioClip) = JSONObject().apply {
        put("id", a.id); put("uri", a.uri); put("name", a.name); put("src", a.sourceDurationUs)
        put("ts", a.trimStartUs); put("te", a.trimEndUs); put("vol", a.volume.toDouble())
        put("start", a.startUs); put("kind", a.kind.name); put("speed", a.speed.toDouble()); put("voice", a.voice.name)
        put("beats", JSONArray().apply { a.beats.forEach { put(it) } })
        a.sourceClipId?.let { put("srcClip", it) }
    }

    private fun readAudio(o: JSONObject): AudioClip {
        val src = o.optLong("src", 1_000_000L)
        return AudioClip(
            id = o.getString("id"), uri = o.getString("uri"), name = o.optString("name", "Áudio"),
            sourceDurationUs = src, trimStartUs = o.optLong("ts", 0L), trimEndUs = o.optLong("te", src),
            volume = o.optDouble("vol", 1.0).toFloat(),
            startUs = o.optLong("start", 0L),
            kind = enumOr(o.optString("kind"), AudioKind.MUSIC),
            speed = o.optDouble("speed", 1.0).toFloat(),
            voice = enumOr(o.optString("voice"), VoiceFx.NONE),
            beats = o.optJSONArray("beats")?.let { b -> (0 until b.length()).map { b.optLong(it) } } ?: emptyList(),
            sourceClipId = if (o.has("srcClip")) o.optString("srcClip") else null,
        )
    }

    private fun text(t: TextItem) = JSONObject().apply {
        put("id", t.id); put("text", t.text); put("s", t.startUs); put("e", t.endUs)
        put("x", t.x.toDouble()); put("y", t.y.toDouble()); put("size", t.size.toDouble())
        put("color", t.color); put("bg", t.background); put("bold", t.bold); put("fade", t.fade); put("sub", t.isSubtitle)
    }

    private fun readText(o: JSONObject) = TextItem(
        id = o.getString("id"), text = o.optString("text"), startUs = o.optLong("s"), endUs = o.optLong("e"),
        x = o.optDouble("x", 0.5).toFloat(), y = o.optDouble("y", 0.5).toFloat(),
        size = o.optDouble("size", 0.06).toFloat(), color = o.optInt("color", -1),
        background = o.optBoolean("bg"), bold = o.optBoolean("bold", true), fade = o.optBoolean("fade", true),
        isSubtitle = o.optBoolean("sub"),
    )
}

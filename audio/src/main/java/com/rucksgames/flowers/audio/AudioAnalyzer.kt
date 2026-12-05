package com.rucksgames.flowers.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.rucksgames.flowers.core.timeline.BeatDetect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.sqrt

/** Envelope de volume (RMS) de um áudio, um valor a cada [hopUs]. */
class Envelope(val hopUs: Long, val values: FloatArray) {
    fun at(timeUs: Long): Float {
        val i = (timeUs / hopUs).toInt()
        return if (i in values.indices) values[i] else 0f
    }
}

/**
 * Decodifica o áudio com MediaCodec (em fluxo, sem carregar o arquivo na memória) para desenhar
 * a forma de onda e detectar batidas fortes.
 */
object AudioAnalyzer {
    const val HOP_US = 20_000L
    private const val MAX_DURATION_US = 30L * 60 * 1_000_000
    private val cache = HashMap<String, Envelope>()
    private val mutex = Mutex()

    fun cached(uri: String): Envelope? = synchronized(cache) { cache[uri] }

    suspend fun envelope(context: Context, uri: String): Envelope? = withContext(Dispatchers.IO) {
        cached(uri)?.let { return@withContext it }
        mutex.withLock {
            cached(uri) ?: runCatching { decode(context, uri) }.getOrNull()?.also { synchronized(cache) { cache[uri] = it } }
        }
    }

    suspend fun detectBeats(context: Context, uri: String, sensitivity: Float): List<Long> {
        val env = envelope(context, uri) ?: return emptyList()
        return BeatDetect.detect(env.values, env.hopUs, sensitivity)
    }

    private fun decode(context: Context, uri: String): Envelope? {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ex.setDataSource(context, Uri.parse(uri), null)
            val track = (0 until ex.trackCount).firstOrNull {
                ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            ex.selectTrack(track)
            val format = ex.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            var isFloat = false
            val c = MediaCodec.createDecoderByType(mime)
            codec = c
            c.configure(format, null, null, 0)
            c.start()
            val info = MediaCodec.BufferInfo()
            val values = ArrayList<Float>()
            var hopFrames = (sampleRate * HOP_US / 1_000_000L).toInt().coerceAtLeast(1)
            var acc = 0.0
            var count = 0
            var inputDone = false
            var outputDone = false
            var guard = 0
            while (!outputDone && guard++ < 5_000_000) {
                if (!inputDone) {
                    val inIdx = c.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        val buf = c.getInputBuffer(inIdx)!!
                        val size = ex.readSampleData(buf, 0)
                        if (size < 0 || ex.sampleTime > MAX_DURATION_US) {
                            c.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            c.queueInputBuffer(inIdx, 0, size, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val outIdx = c.dequeueOutputBuffer(info, 5_000)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = c.outputFormat
                    sampleRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                    isFloat = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    hopFrames = (sampleRate * HOP_US / 1_000_000L).toInt().coerceAtLeast(1)
                } else if (outIdx >= 0) {
                    val out = c.getOutputBuffer(outIdx)
                    if (out != null && info.size > 0) {
                        out.position(info.offset)
                        out.limit(info.offset + info.size)
                        out.order(ByteOrder.LITTLE_ENDIAN)
                        if (isFloat) {
                            val fb = out.asFloatBuffer()
                            while (fb.remaining() >= channels) {
                                var s = 0f
                                for (ch in 0 until channels) s += fb.get()
                                val v = s / channels
                                acc += (v * v).toDouble(); count++
                                if (count >= hopFrames) { values += sqrt(acc / count).toFloat(); acc = 0.0; count = 0 }
                            }
                        } else {
                            val sb = out.asShortBuffer()
                            while (sb.remaining() >= channels) {
                                var s = 0f
                                for (ch in 0 until channels) s += sb.get() / 32768f
                                val v = s / channels
                                acc += (v * v).toDouble(); count++
                                if (count >= hopFrames) { values += sqrt(acc / count).toFloat(); acc = 0.0; count = 0 }
                            }
                        }
                    }
                    c.releaseOutputBuffer(outIdx, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                }
            }
            if (values.isEmpty()) return null
            val max = values.max().coerceAtLeast(1e-4f)
            return Envelope(HOP_US, FloatArray(values.size) { (values[it] / max).coerceIn(0f, 1f) })
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { ex.release() }
        }
    }
}

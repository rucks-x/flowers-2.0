package com.rucksgames.flowers.renderer

import android.content.Context
import java.io.File
import java.io.RandomAccessFile

/** Arquivo WAV de silêncio usado para preencher espaços vazios nas faixas de áudio. */
object SilenceFile {
    const val DURATION_US = 10_000_000L
    private const val SAMPLE_RATE = 44_100

    fun ensure(context: Context): File {
        val f = File(context.filesDir, "silence_10s.wav")
        if (f.exists() && f.length() > 44) return f
        val samples = (SAMPLE_RATE * (DURATION_US / 1_000_000L)).toInt()
        val dataBytes = samples * 2
        RandomAccessFile(f, "rw").use { out ->
            out.setLength(0)
            fun le32(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF); out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF) }
            fun le16(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }
            out.writeBytes("RIFF"); le32(36 + dataBytes); out.writeBytes("WAVE")
            out.writeBytes("fmt "); le32(16); le16(1); le16(1); le32(SAMPLE_RATE); le32(SAMPLE_RATE * 2); le16(2); le16(16)
            out.writeBytes("data"); le32(dataBytes)
            out.write(ByteArray(dataBytes))
        }
        return f
    }
}

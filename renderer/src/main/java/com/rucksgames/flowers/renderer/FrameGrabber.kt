package com.rucksgames.flowers.renderer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.rucksgames.flowers.core.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Captura quadros em resolução cheia (congelar quadro, conta-gotas do chroma key). */
object FrameGrabber {

    suspend fun grab(context: Context, uri: String, type: MediaType, sourceTimeUs: Long, maxSide: Int = 1920): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                if (type == MediaType.IMAGE) {
                    val opts = BitmapFactory.Options()
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    var s = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / (s * 2) >= maxSide) s *= 2
                    opts.inSampleSize = s
                    context.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it, null, opts) }
                } else {
                    val r = MediaMetadataRetriever()
                    try {
                        r.setDataSource(context, Uri.parse(uri))
                        val bmp = r.getFrameAtTime(sourceTimeUs, MediaMetadataRetriever.OPTION_CLOSEST) ?: return@runCatching null
                        val big = maxOf(bmp.width, bmp.height)
                        if (big > maxSide) {
                            val k = maxSide / big.toFloat()
                            Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt(), (bmp.height * k).toInt(), true).also { if (it !== bmp) bmp.recycle() }
                        } else bmp
                    } finally {
                        runCatching { r.release() }
                    }
                }
            }.getOrNull()
        }

    /** Salva o quadro como PNG nos arquivos do app e devolve o URI. */
    suspend fun saveFrame(context: Context, bitmap: Bitmap): Uri = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "frames").apply { mkdirs() }
        val f = File(dir, "quadro_${UUID.randomUUID()}.png")
        f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        Uri.fromFile(f)
    }
}

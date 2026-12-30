package com.nanote.android.data.blob

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.nanote.android.data.db.ImageDao
import com.nanote.android.data.db.ImageMetaEntity
import com.nanote.core.model.ImageMeta
import com.nanote.core.util.Uid
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * File-backed blob store for images / audio / PDF originals / thumbnails.
 * Mirrors the web app's IDB `images` and `audio` stores; bytes on disk,
 * index rows in Room.
 */
class BlobStore(
    private val context: Context,
    private val imageDao: ImageDao,
) {
    private val dir: File
        get() = File(context.filesDir, "blobs").apply { mkdirs() }

    /** Saves raw bytes under a fresh (or the given) id and records its metadata. */
    suspend fun saveImageBytes(bytes: ByteArray, w: Int, h: Int, name: String, id: String = Uid.uid()): ImageMeta =
        withContext(Dispatchers.IO) {
            File(dir, id).writeBytes(bytes)
            val meta = ImageMeta(id, w, h, name, System.currentTimeMillis())
            imageDao.upsert(ImageMetaEntity.from(meta))
            meta
        }

    suspend fun meta(id: String): ImageMeta? = imageDao.byId(id)?.toMeta()

    suspend fun bytes(id: String): ByteArray? = withContext(Dispatchers.IO) {
        val f = File(dir, id)
        if (f.exists()) f.readBytes() else null
    }

    /** Decodes an image bitmap (with optional sample size for thumbnails). */
    suspend fun bitmap(id: String, sampleSize: Int = 1): Bitmap? = withContext(Dispatchers.IO) {
        val opts = BitmapFactory.Options()
        if (sampleSize > 1) opts.inSampleSize = sampleSize
        val f = File(dir, id)
        if (!f.exists()) null else BitmapFactory.decodeFile(f.absolutePath, opts)
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        File(dir, id).delete()
        imageDao.delete(id)
    }

    suspend fun allImageMetas(): List<ImageMeta> = imageDao.all().map { it.toMeta() }
    suspend fun imageCount(): Int = imageDao.count()

    /** Audio blob save/load (not indexed beyond RecordingRow). */
    suspend fun saveAudioBytes(bytes: ByteArray, id: String): Unit = withContext(Dispatchers.IO) {
        File(dir, id).writeBytes(bytes)
    }

    fun audioFile(id: String): File = File(dir, id)

    suspend fun deleteAudio(id: String): Unit = withContext(Dispatchers.IO) {
        File(dir, id).delete()
    }

    suspend fun wipe() = withContext(Dispatchers.IO) {
        dir.listFiles()?.forEach { it.delete() }
    }

    companion object {
        /** JPEG-encode + downscale to a max long edge (web: images 1600px, stickers 1024px). */
        fun encodePng(bitmap: Bitmap, maxEdge: Int): ByteArray {
            val longEdge = maxOf(bitmap.width, bitmap.height)
            val scale = if (longEdge > maxEdge) maxEdge.toDouble() / longEdge else 1.0
            val w = (bitmap.width * scale).toInt().coerceAtLeast(1)
            val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
            val scaled = if (scale < 1.0) Bitmap.createScaledBitmap(bitmap, w, h, true) else bitmap
            val bos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.PNG, 100, bos)
            return bos.toByteArray()
        }
    }
}

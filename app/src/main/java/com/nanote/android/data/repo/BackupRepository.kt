package com.nanote.android.data.repo

import com.nanote.android.data.blob.BlobStore
import com.nanote.android.data.db.NanoteDatabase
import com.nanote.android.data.db.PageDocEntity
import com.nanote.core.backup.BackupCodec
import com.nanote.core.model.ImageMeta
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * `.nanote` backup build/restore — format-compatible with the web app
 * (single JSON file, base64 payloads, destructive restore).
 */
class BackupRepository(
    private val db: NanoteDatabase,
    private val library: LibraryRepository,
    private val blobs: BlobStore,
) {

    data class RestoreResult(val notebooks: Int, val pages: Int)

    /** Collects everything into a Backup payload. includeAudio gates the audio blobs. */
    suspend fun build(includeAudio: Boolean): BackupCodec.Backup {
        val tabs = db.tabDao().all().map { it.toRow() }
        val folders = db.folderDao().all().map { it.toRow() }
        val notebooks = db.notebookDao().all().map { it.toRow() }
        val pages = db.pageDao().all().map { it.toRow() }
        val tags = db.tagDao().all().map { it.toRow() }

        val docs = HashMap<String, ByteArray>()
        for (p in pages) {
            db.pageDao().docBytes(p.id)?.let { docs[p.id] = it }
        }

        val images = ArrayList<BackupCodec.BackupImage>()
        val referenced = collectReferencedImageIds(folders, notebooks, pages)
        for (meta in blobs.allImageMetas()) {
            if (meta.id !in referenced) continue
            blobs.bytes(meta.id)?.let { bytes ->
                images.add(BackupCodec.BackupImage(meta.id, meta.w, meta.h, meta.name, meta.createdAt, bytes))
            }
        }

        val recordings = ArrayList<com.nanote.core.model.RecordingRow>()
        val audio = HashMap<String, ByteArray>()
        if (includeAudio) {
            for (nb in notebooks) {
                for (p in db.pageDao().forNotebook(nb.id)) {
                    for (rec in db.recordingDao().forPage(p.id)) {
                        recordings.add(rec.toRow())
                        blobs.bytes(rec.id)?.let { audio[rec.id] = it }
                    }
                }
            }
        } else {
            // metadata still recorded (web keeps RecordingRow even without audio blobs)
            for (nb in notebooks) {
                for (p in db.pageDao().forNotebook(nb.id)) {
                    for (rec in db.recordingDao().forPage(p.id)) recordings.add(rec.toRow())
                }
            }
        }

        val exportedAt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).format(Date())

        return BackupCodec.Backup(
            exportedAt = exportedAt,
            folders = folders,
            tabs = tabs,
            notebooks = notebooks,
            pages = pages,
            tags = tags,
            docs = docs,
            images = images,
            recordings = recordings,
            audio = audio,
            settings = null, // set by caller with settings snippet
        )
    }

    /** All image ids referenced anywhere (covers, pdf originals, backgrounds, elements). */
    private suspend fun collectReferencedImageIds(
        folders: List<com.nanote.core.model.FolderRow>,
        notebooks: List<com.nanote.core.model.NotebookRow>,
        pages: List<com.nanote.core.model.PageRow>,
    ): Set<String> {
        val ids = HashSet<String>()
        for (nb in notebooks) {
            nb.coverCustomId?.let { ids.add(it) }
            nb.pdfOriginalId?.let { ids.add(it) }
        }
        for (p in pages) {
            p.backgroundImageId?.let { ids.add(it) }
            p.customTemplateImageId?.let { ids.add(it) }
        }
        return ids
    }

    /** Destructive restore: wipes everything, then re-inserts in web order. */
    suspend fun restore(b: BackupCodec.Backup): RestoreResult {
        library.wipeAll()
        blobs.wipe()

        b.folders.forEach { library.putRaw(it) }
        b.tabs.forEach { library.putRaw(it) }
        b.notebooks.forEach { library.putRaw(it) }
        b.tags.forEach { library.putRaw(it) }
        b.pages.forEach { library.putRaw(it) }
        for ((pageId, doc) in b.docs) {
            db.pageDao().putDoc(PageDocEntity(pageId, doc, 1))
        }
        for (img in b.images) {
            blobs.saveImageBytes(img.data, img.w, img.h, img.name, img.id)
        }
        b.recordings.forEach { library.putRawRecording(it) }
        for ((recId, bytes) in b.audio) {
            blobs.saveAudioBytes(bytes, recId)
        }
        // validate the first page doc decodes
        val firstPage = b.pages.firstOrNull()
        if (firstPage != null) {
            val raw = db.pageDao().docBytes(firstPage.id)
            if (raw != null) {
                try {
                    com.nanote.core.codec.NinkCodec.decode(raw)
                } catch (e: Exception) {
                    throw BackupCodec.RestoreError.Corrupt
                }
            }
        }
        return RestoreResult(b.notebooks.size, b.pages.size)
    }

    /** Suggested file name: nanote-backup-YYYY-MM-DD.nanote (web convention). */
    fun fileName(): String =
        "nanote-backup-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".nanote"
}

package com.nanote.android.data.repo

import com.nanote.android.data.db.PageDocEntity
import com.nanote.android.data.db.PageEntity
import com.nanote.android.data.db.NanoteDatabase
import com.nanote.core.codec.NinkCodec
import com.nanote.core.model.C
import com.nanote.core.model.InkPoint
import com.nanote.core.model.PageDoc
import com.nanote.core.model.PageRow
import com.nanote.core.model.StrokeEl
import com.nanote.core.model.TextEl
import com.nanote.core.model.TemplateId
import com.nanote.core.model.PageSizeId
import com.nanote.core.model.PageSizes
import com.nanote.core.util.Uid
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Notebook/page content repository — NINK doc load/save with quarantine
 * recovery, page operations, text index maintenance and infinite-paper growth.
 */
class NotebookRepository(
    private val db: NanoteDatabase,
    private val blobs: com.nanote.android.data.blob.BlobStore,
) {

    private val pages = db.pageDao()
    private val quarantine = db.quarantineDao()

    // ------------------------------------------------------------- pages
    suspend fun pagesOf(notebookId: String): List<PageRow> =
        pages.forNotebook(notebookId).map { it.toRow() }

    suspend fun page(pageId: String): PageRow? = pages.byId(pageId)?.toRow()

    suspend fun updatePage(row: PageRow) = pages.update(PageEntity.from(row))

    // ------------------------------------------------------------- docs
    data class DocLoad(val doc: PageDoc, val quarantined: Boolean)

    /** Loads and decodes a page doc; corrupt payloads are quarantined and recovered empty. */
    suspend fun loadDoc(pageId: String): DocLoad {
        val raw = pages.doc(pageId)
        if (raw == null) return DocLoad(PageDoc.empty(), quarantined = false)
        return try {
            DocLoad(NinkCodec.decode(raw.data), quarantined = false)
        } catch (e: Exception) {
            quarantine.put(
                com.nanote.android.data.db.QuarantineEntity(
                    id = Uid.uid(), pageId = pageId, size = raw.data.size,
                    at = System.currentTimeMillis(), reason = e.message ?: "decode",
                )
            )
            pages.deleteDocs(listOf(pageId))
            DocLoad(PageDoc.empty(), quarantined = true)
        }
    }

    /** Encodes + persists a doc, recomputes the searchable text index, bumps docRev. */
    suspend fun saveDoc(pageId: String, doc: PageDoc, extraText: String = "") {
        val prevRev = pages.doc(pageId)?.docRev ?: 0L
        val bytes = NinkCodec.encode(doc)
        pages.putDoc(PageDocEntity(pageId, bytes, prevRev + 1))
        val textIndex = buildTextIndex(doc) + if (extraText.isNotBlank()) " \n $extraText" else ""
        val e = pages.byId(pageId) ?: return
        pages.update(e.copy(textIndex = textIndex, updatedAt = System.currentTimeMillis(), docRev = prevRev + 1))
    }

    /** text boxes joined ' \n ' (+ outline label titles passed as extra by callers). */
    private fun buildTextIndex(doc: PageDoc): String =
        doc.elements.filterIsInstance<TextEl>().joinToString(" \n ") { it.text }

    // ------------------------------------------------------------- page ops
    suspend fun insertPage(
        notebookId: String,
        afterIndex: Int,
        template: TemplateId,
        backgroundHex: String? = null,
        backgroundImageId: String? = null,
        customTemplateImageId: String? = null,
        width: Int? = null,
    ): PageRow {
        val nb = db.notebookDao().byId(notebookId) ?: error("notebook missing")
        val existing = pages.forNotebook(notebookId).map { it.toRow() }
        val now = System.currentTimeMillis()
        val height = if (nb.pageSize == PageSizeId.INFINITE.name.lowercase()) 1123 else PageSizes.of(
            PageSizeId.valueOf(nb.pageSize.uppercase())
        ).h
        val page = PageRow(
            id = Uid.uid(), notebookId = notebookId, pageIndex = afterIndex + 1,
            template = template, backgroundHex = backgroundHex ?: nb.backgroundHex,
            backgroundImageId = backgroundImageId, customTemplateImageId = customTemplateImageId,
            createdAt = now, updatedAt = now, height = height, width = width,
        )
        // reindex following pages
        val following = existing.filter { it.pageIndex > afterIndex }.sortedByDescending { it.pageIndex }
        for (p in following) {
            pages.update(PageEntity.from(p.copy(pageIndex = p.pageIndex + 1)))
        }
        pages.upsert(PageEntity.from(page))
        pages.putDoc(PageDocEntity(page.id, NinkCodec.encode(PageDoc.empty()), 1))
        return page
    }

    /** Refuses to delete the last page. Returns false when refused. */
    suspend fun deletePage(pageId: String): Boolean {
        val p = pages.byId(pageId) ?: return false
        val siblings = pages.forNotebook(p.notebookId)
        if (siblings.size <= 1) return false
        val idx = p.pageIndex
        val recs = db.recordingDao().forPage(pageId)
        // web store.deletePage GCs the page's background/template images
        p.backgroundImageId?.let { blobs.delete(it) }
        p.customTemplateImageId?.let { blobs.delete(it) }
        pages.delete(pageId)
        pages.deleteDocs(listOf(pageId))
        pages.deleteThumbs(listOf(pageId))
        pages.deletePdfTextByPage(listOf(pageId))
        db.recordingDao().deleteForPages(listOf(pageId))
        recs.forEach { blobs.deleteAudio(it.id) }
        // reindex
        siblings.filter { it.pageIndex > idx }.sortedBy { it.pageIndex }.forEach {
            pages.update(it.copy(pageIndex = it.pageIndex - 1))
        }
        return true
    }

    suspend fun duplicatePage(pageId: String): PageRow? {
        val p = pages.byId(pageId) ?: return null
        val now = System.currentTimeMillis()
        val newId = Uid.uid()
        val copy = p.copy(id = newId, pageIndex = p.pageIndex + 1, createdAt = now, updatedAt = now)
        // shift following pages
        pages.forNotebook(p.notebookId).filter { it.pageIndex > p.pageIndex }
            .sortedByDescending { it.pageIndex }
            .forEach { pages.update(it.copy(pageIndex = it.pageIndex + 1)) }
        pages.upsert(copy)
        pages.doc(pageId)?.let { pages.putDoc(it.copy(pageId = newId)) }
        pages.thumb(pageId)?.let { pages.putThumb(it.copy(pageId = newId)) }
        return copy.toRow()
    }

    suspend fun reorderPages(notebookId: String, orderedIds: List<String>) {
        val rows = pages.forNotebook(notebookId).filter { it.id in orderedIds }
        val order = orderedIds.withIndex().associate { it.value to it.index }
        rows.forEach { r ->
            val newIdx = order[r.id] ?: return@forEach
            if (newIdx != r.pageIndex) pages.update(r.copy(pageIndex = newIdx))
        }
    }

    // ------------------------------------------------------------- infinite growth
    /** Grows an infinite page (padX/padY/width/height) to cover new elements. */
    suspend fun growInfinitePage(pageId: String, elements: List<com.nanote.core.model.PageElement>) {
        val p = pages.byId(pageId) ?: return
        val nb = db.notebookDao().byId(p.notebookId) ?: return
        if (nb.pageSize != "infinite") return
        val size = PageSizes.of(PageSizeId.INFINITE)

        fun Int?.orDefault(d: Int) = this ?: d
        val padX = p.padX ?: 0
        val padY = p.padY ?: 0
        val w = p.width ?: size.w
        val h = p.height
        var newPadX = padX
        var newPadY = padY
        var newW = w
        var newH = h
        val m = C.INFINITE_GROW_MARGIN
        val step = C.INFINITE_GROW_STEP

        fun bboxPts(pts: List<InkPoint>) {
            if (pts.isEmpty()) return
            var minX = Double.MAX_VALUE; var minY = Double.MAX_VALUE
            var maxX = -Double.MAX_VALUE; var maxY = -Double.MAX_VALUE
            for (q in pts) {
                if (q.x < minX) minX = q.x; if (q.x > maxX) maxX = q.x
                if (q.y < minY) minY = q.y; if (q.y > maxY) maxY = q.y
            }
            if (minX < -newPadX + m) newPadX = padX + step
            if (minY < -newPadY + m) newPadY = padY + step
            if (maxX > newW - m) newW = w + step
            if (maxY > newH - m) newH = h + step
        }

        for (e in elements) {
            when (e) {
                is StrokeEl -> bboxPts(e.points)
                is TextEl -> {
                    if (e.x < -newPadX + m) newPadX = padX + step
                    if (e.y < -newPadY + m) newPadY = padY + step
                    if (e.x + e.w > newW - m) newW = w + step
                    if (e.y + e.size * 4 > newH - m) newH = h + step
                }
                else -> {
                    val x = when (e) { is com.nanote.core.model.ShapeEl -> e.x; is com.nanote.core.model.ImageEl -> e.x; else -> 0.0 }
                    val y = when (e) { is com.nanote.core.model.ShapeEl -> e.y; is com.nanote.core.model.ImageEl -> e.y; else -> 0.0 }
                    val ww = when (e) { is com.nanote.core.model.ShapeEl -> e.w; is com.nanote.core.model.ImageEl -> e.w; else -> 0.0 }
                    val hh = when (e) { is com.nanote.core.model.ShapeEl -> e.h; is com.nanote.core.model.ImageEl -> e.h; else -> 0.0 }
                    if (x < -newPadX + m) newPadX = padX + step
                    if (y < -newPadY + m) newPadY = padY + step
                    if (x + ww > newW - m) newW = w + step
                    if (y + hh > newH - m) newH = h + step
                }
            }
        }
        if (newPadX != padX || newPadY != padY || newW != w || newH != h) {
            pages.update(p.copy(padX = newPadX, padY = newPadY, width = newW, height = newH, updatedAt = System.currentTimeMillis()))
        }
    }

    // ------------------------------------------------------------- thumbnails
    suspend fun thumb(pageId: String): ByteArray? = pages.thumb(pageId)?.png
    suspend fun putThumb(pageId: String, png: ByteArray) =
        pages.putThumb(com.nanote.android.data.db.ThumbEntity(pageId, png, System.currentTimeMillis()))
    suspend fun deleteThumb(pageId: String) = pages.deleteThumbs(listOf(pageId))
    suspend fun clearThumbs() = pages.wipeThumbs()
    suspend fun clearRasters() = pages.wipeNbPreviews()

    suspend fun nbPreview(notebookId: String): ByteArray? = pages.nbPreview(notebookId)?.png
    suspend fun nbPreviewRev(notebookId: String): String? = pages.nbPreview(notebookId)?.rev
    suspend fun putNbPreview(notebookId: String, png: ByteArray, rev: String) =
        pages.putNbPreview(com.nanote.android.data.db.NbPreviewEntity(notebookId, png, rev))
    suspend fun deleteNbPreview(notebookId: String) = pages.deleteNbPreview(notebookId)
}

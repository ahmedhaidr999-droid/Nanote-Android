package com.nanote.android.data.repo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.nanote.android.data.blob.BlobStore
import com.nanote.android.data.db.NanoteDatabase
import com.nanote.core.model.PageSizeId
import com.nanote.core.model.PageSizes
import com.nanote.core.model.PdfTextItem
import com.nanote.core.model.TemplateId
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * PDF import — port of the web pdfimport.ts flow:
 * untouched original stored for the text layer; each page rasterized (<=1600px,
 * white underlay) into a PNG background; one PageRow per page, aspect-true;
 * hard caps: 150 MB file, 200 pages.
 */
class PdfImporter(
    private val context: Context,
    private val db: NanoteDatabase,
    private val library: LibraryRepository,
    private val blobs: BlobStore,
) {
    companion object {
        const val MAX_FILE_BYTES = 150L * 1024 * 1024
        const val MAX_PAGES = 200
        const val MAX_RENDER_WIDTH = 1600
    }

    data class Result(
        val notebookId: String,
        val totalPages: Int,
        val imported: Int,
        val failed: Int,
        val capped: Boolean,
    )

    class PdfTooLarge : Exception("too-large")
    class InvalidPdf : Exception("invalid")

    /** Reads the picked PDF and imports it as a new notebook in folder/tab. */
    suspend fun importPdfAsNotebook(
        uri: Uri,
        folderId: String?,
        tabId: String?,
        onProgress: suspend (done: Int, total: Int) -> Unit,
    ): Result {
        val bytes = readBytes(uri) ?: throw InvalidPdf()
        if (bytes.size > MAX_FILE_BYTES) throw PdfTooLarge()

        val name = queryDisplayName(uri) ?: "imported.pdf"
        val title = name.removeSuffix(".pdf").ifBlank { "PDF" }

        // store the original for the text layer + re-render
        val originalMeta: com.nanote.core.model.ImageMeta

        var pageCount = 0
        var firstW = 0f
        var firstH = 0f

        val pfd2 = context.contentResolver.openFileDescriptor(uri, "r") ?: throw InvalidPdf()
        pfd2.use { fd ->
            PdfRenderer(fd).use { r ->
                pageCount = r.pageCount
                r.openPage(0).use { p ->
                    firstW = p.width.toFloat()
                    firstH = p.height.toFloat()
                }
            }
        }
        if (pageCount <= 0) throw InvalidPdf()

        originalMeta = blobs.saveImageBytes(bytes, firstW.toInt(), firstH.toInt(), name)

        val pageSize = if (firstW > firstH) PageSizeId.A4L else PageSizeId.A4P
        val capped = pageCount > MAX_PAGES
        val total = min(pageCount, MAX_PAGES)

        val nb = library.createNotebook(
            LibraryRepository.NewNotebookInput(
                title = title,
                folderId = folderId,
                tabId = tabId,
                coverId = "paper-white",
                template = TemplateId.BLANK,
                pageSize = pageSize,
                backgroundHex = "#FFFFFF",
            )
        )
        library.updateNotebook(nb.copy(pdfOriginalId = originalMeta.id))

        var imported = 0
        var failed = 0
        val pfd3 = context.contentResolver.openFileDescriptor(uri, "r") ?: throw InvalidPdf()
        pfd3.use { fd ->
            PdfRenderer(fd).use { r ->
                for (i in 0 until total) {
                    try {
                        r.openPage(i).use { page ->
                            val baseW = page.width
                            val baseH = page.height
                            val scale = min(MAX_RENDER_WIDTH.toDouble() / baseW, 2.0).coerceAtLeast(0.5)
                            val w = (baseW * scale).toInt().coerceAtLeast(32)
                            val h = (baseH * scale).toInt().coerceAtLeast(32)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val bos = ByteArrayOutputStream()
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, bos)
                            val pageWpx = (baseW * (96.0 / 72.0)).roundToInt()   // ink-space width
                            val pageHpx = max(120, (pageWpx * (baseH.toDouble() / baseW)).roundToInt())
                            val meta = blobs.saveImageBytes(bos.toByteArray(), w, h, "$title-p${i + 1}.png")
                            bmp.recycle()
                            val row = com.nanote.core.model.PageRow(
                                id = com.nanote.core.util.Uid.uid(),
                                notebookId = nb.id,
                                pageIndex = i,
                                template = TemplateId.BLANK,
                                backgroundHex = "#FFFFFF",
                                backgroundImageId = meta.id,
                                createdAt = System.currentTimeMillis(),
                                updatedAt = System.currentTimeMillis(),
                                height = pageHpx,
                                width = pageWpx,
                            )
                            db.pageDao().upsert(com.nanote.android.data.db.PageEntity.from(row))
                            db.pageDao().putDoc(
                                com.nanote.android.data.db.PageDocEntity(
                                    row.id, com.nanote.core.codec.NinkCodec.encode(com.nanote.core.model.PageDoc.empty()), 1
                                )
                            )
                            imported++
                        }
                    } catch (e: Exception) {
                        failed++
                        val row = com.nanote.core.model.PageRow(
                            id = com.nanote.core.util.Uid.uid(),
                            notebookId = nb.id,
                            pageIndex = i,
                            template = TemplateId.BLANK,
                            backgroundHex = "#FFFFFF",
                            createdAt = System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis(),
                            height = PageSizes.of(pageSize).h,
                            width = PageSizes.of(pageSize).w,
                        )
                        db.pageDao().upsert(com.nanote.android.data.db.PageEntity.from(row))
                    }
                    onProgress(i + 1, total)
                }
            }
        }
        return Result(nb.id, total, imported, failed, capped)
    }

    private suspend fun readBytes(uri: Uri): ByteArray? = try {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    } catch (e: Exception) { null }

    private fun queryDisplayName(uri: Uri): String? = try {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
    } catch (e: Exception) { null }

    // ---------------------------------------------------------------- text layer
    /** Extracts per-page words in ink-space (y-down) units — port of ensurePdfText. */
    suspend fun extractPageText(
        notebook: com.nanote.core.model.NotebookRow,
        pageIndex: Int,
    ): List<PdfTextItem>? {
        val originalId = notebook.pdfOriginalId ?: return null
        val bytes = blobs.bytes(originalId) ?: return null
        val base = PageSizes.of(notebook.pageSize)
        return try {
            PDDocument.load(ByteArrayInputStream(bytes)).use { doc ->
                val stripper = object : PDFTextStripper() {
                    val items = ArrayList<PdfTextItem>()
                    override fun writeString(text: String, positions: List<TextPosition>) {
                        for (t in positions) {
                            if (t.unicode.isNullOrBlank()) continue
                            val pdfPage = doc.documentCatalog.pages[pageIndex]
                            val k = base.w.toDouble() / pdfPage.mediaBox.width
                            val h = max(1.0, t.heightDir * k)
                            val b = max(0.0, t.yDirAdj * k)   // baseline, y-down from page top
                            val y = max(0.0, b - h)           // top of the glyph box
                            items.add(
                                PdfTextItem(
                                    str = t.unicode,
                                    x = max(0.0, t.xDirAdj * k),
                                    y = y,
                                    w = max(1.0, t.widthDirAdj * k),
                                    h = h,
                                    b = b,
                                )
                            )
                        }
                    }
                }
                stripper.startPage = pageIndex + 1
                stripper.endPage = pageIndex + 1
                stripper.getText(doc)
                stripper.items
            }
        } catch (e: Exception) {
            null
        }
    }
}

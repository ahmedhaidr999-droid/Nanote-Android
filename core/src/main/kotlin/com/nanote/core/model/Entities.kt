package com.nanote.core.model

import kotlinx.serialization.Serializable

/** Library / storage row entities — faithful ports of the web app's IndexedDB rows. */

@Serializable
data class PageLabel(
    val id: String,
    val title: String,
)

/** Top-level library grouping shown as edge chips. */
@Serializable
data class TabRow(
    val id: String,
    val name: String,
    val colorHex: String,
    val emoji: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
)

/** Nested folder. parentId null = tab root; tabId inherited from parent chain. */
@Serializable
data class FolderRow(
    val id: String,
    val name: String,
    val parentId: String? = null,
    val tabId: String? = null,
    val colorHex: String,
    val emoji: String,
    val createdAt: Long,
    val updatedAt: Long,
    val isFavorite: Boolean = false,
    val deletedAt: Long? = null,
)

@Serializable
data class LastVp(
    val scale: Double,
    val tx: Double,
    val ty: Double,
)

/** A notebook (or an imported PDF). */
@Serializable
data class NotebookRow(
    val id: String,
    val folderId: String? = null,
    val tabId: String? = null,
    val pdfOriginalId: String? = null,
    val title: String,
    val coverId: String = "nanote-blue",
    val coverCustomId: String? = null,
    val defaultTemplate: TemplateId = TemplateId.RULED,
    val pageSize: PageSizeId = PageSizeId.A4P,
    val backgroundHex: String = "#FFFFFF",
    val createdAt: Long,
    val updatedAt: Long,
    val lastOpenedAt: Long,
    val isFavorite: Boolean = false,
    val deletedAt: Long? = null,
    val sortOrder: Int = 0,
    val tagIds: List<String> = emptyList(),
    val lastVp: LastVp? = null,
)

/** A page row (content itself lives in the NINK page doc). */
@Serializable
data class PageRow(
    val id: String,
    val notebookId: String,
    val pageIndex: Int,
    val template: TemplateId = TemplateId.RULED,
    val backgroundHex: String = "#FFFFFF",
    val customTemplateImageId: String? = null,
    val backgroundImageId: String? = null,
    val isBookmarked: Boolean = false,
    val labels: List<PageLabel> = emptyList(),
    val createdAt: Long,
    val updatedAt: Long,
    val textIndex: String = "",
    val height: Int,
    val width: Int? = null,
    val padX: Int? = null,
    val padY: Int? = null,
    val docRev: Long? = null,
)

/** Voice recording metadata (audio bytes live in the blob store). */
@Serializable
data class RecordingRow(
    val id: String,
    val pageId: String,
    val notebookId: String,
    val title: String,
    val mimeType: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val createdAt: Long,
    val imported: Boolean = false,
)

@Serializable
data class TagRow(
    val id: String,
    val name: String,
    val colorHex: String,
)

/** Image-store record (bytes live in the blob store; this is the index row). */
@Serializable
data class ImageMeta(
    val id: String,
    val w: Int,
    val h: Int,
    val name: String,
    val createdAt: Long,
)

/** Cached, regenerable PDF text item in page-local ink units (y-down). */
@Serializable
data class PdfTextItem(
    val str: String,
    val x: Double,
    val y: Double,
    val w: Double,
    val h: Double,
    val b: Double? = null,
)

@Serializable
data class PdfTextRec(
    val pageId: String,
    val items: List<PdfTextItem>,
    val updatedAt: Long,
)

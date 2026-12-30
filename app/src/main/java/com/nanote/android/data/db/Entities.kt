package com.nanote.android.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.nanote.core.model.FolderRow
import com.nanote.core.model.LastVp
import com.nanote.core.model.NotebookRow
import com.nanote.core.model.PageLabel
import com.nanote.core.model.PageRow
import com.nanote.core.model.RecordingRow
import com.nanote.core.model.TabRow
import com.nanote.core.model.TagRow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Room type converters (JSON-encoding complex fields, exactly like the web rows). */
object Converters {
    private val json = Json { ignoreUnknownKeys = true }

    fun tagsToJson(list: List<String>): String = json.encodeToString(ListSerializer(String.serializer()), list)
    fun tagsFromJson(s: String?): List<String> =
        if (s.isNullOrBlank()) emptyList() else try {
            json.decodeFromString(ListSerializer(String.serializer()), s)
        } catch (e: Exception) { emptyList() }

    fun labelsToJson(list: List<PageLabel>): String =
        json.encodeToString(kotlinx.serialization.builtins.ListSerializer(PageLabel.serializer()), list)

    fun labelsFromJson(s: String?): List<PageLabel> =
        if (s.isNullOrBlank()) emptyList() else try {
            json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(PageLabel.serializer()), s)
        } catch (e: Exception) { emptyList() }

    fun lastVpToJson(v: LastVp?): String? = v?.let { json.encodeToString(LastVp.serializer(), it) }
    fun lastVpFromJson(s: String?): LastVp? =
        if (s.isNullOrBlank()) null else try {
            json.decodeFromString(LastVp.serializer(), s)
        } catch (e: Exception) { null }
}

// ---------------------------------------------------------------- entities

@Entity(tableName = "tabs")
data class TabEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorHex: String,
    val emoji: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
) {
    fun toRow() = TabRow(id, name, colorHex, emoji, createdAt, updatedAt, deletedAt)

    companion object {
        fun from(r: TabRow) = TabEntity(r.id, r.name, r.colorHex, r.emoji, r.createdAt, r.updatedAt, r.deletedAt)
    }
}

@Entity(tableName = "folders", indices = [Index("deletedAt"), Index("parentId"), Index("tabId")])
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val parentId: String? = null,
    val tabId: String? = null,
    val colorHex: String,
    val emoji: String,
    val createdAt: Long,
    val updatedAt: Long,
    val isFavorite: Boolean = false,
    val deletedAt: Long? = null,
) {
    fun toRow() = FolderRow(id, name, parentId, tabId, colorHex, emoji, createdAt, updatedAt, isFavorite, deletedAt)

    companion object {
        fun from(r: FolderRow) =
            FolderEntity(r.id, r.name, r.parentId, r.tabId, r.colorHex, r.emoji, r.createdAt, r.updatedAt, r.isFavorite, r.deletedAt)
    }
}

@Entity(tableName = "notebooks", indices = [Index("folderId"), Index("tabId"), Index("deletedAt")])
data class NotebookEntity(
    @PrimaryKey val id: String,
    val folderId: String? = null,
    val tabId: String? = null,
    val pdfOriginalId: String? = null,
    val title: String,
    val coverId: String = "nanote-blue",
    val coverCustomId: String? = null,
    val defaultTemplate: String = "ruled",
    val pageSize: String = "a4p",
    val backgroundHex: String = "#FFFFFF",
    val createdAt: Long,
    val updatedAt: Long,
    val lastOpenedAt: Long,
    val isFavorite: Boolean = false,
    val deletedAt: Long? = null,
    val sortOrder: Int = 0,
    val tagIds: String = "[]",
    val lastVp: String? = null,
) {
    fun toRow() = NotebookRow(
        id, folderId, tabId, pdfOriginalId, title, coverId, coverCustomId,
        com.nanote.core.model.TemplateId.valueOf(defaultTemplate.uppercase().replace("-", "")),
        com.nanote.core.model.PageSizeId.valueOf(pageSize.uppercase()),
        backgroundHex, createdAt, updatedAt, lastOpenedAt, isFavorite, deletedAt, sortOrder,
        Converters.tagsFromJson(tagIds),
        Converters.lastVpFromJson(lastVp),
    )

    companion object {
        fun from(r: NotebookRow) = NotebookEntity(
            r.id, r.folderId, r.tabId, r.pdfOriginalId, r.title, r.coverId, r.coverCustomId,
            r.defaultTemplate.name.lowercase(), r.pageSize.name.lowercase(), r.backgroundHex,
            r.createdAt, r.updatedAt, r.lastOpenedAt, r.isFavorite, r.deletedAt, r.sortOrder,
            Converters.tagsToJson(r.tagIds), Converters.lastVpToJson(r.lastVp),
        )
    }
}

@Entity(tableName = "pages", indices = [Index("notebookId")])
data class PageEntity(
    @PrimaryKey val id: String,
    val notebookId: String,
    val pageIndex: Int,
    val template: String = "ruled",
    val backgroundHex: String = "#FFFFFF",
    val customTemplateImageId: String? = null,
    val backgroundImageId: String? = null,
    val isBookmarked: Boolean = false,
    val labels: String = "[]",
    val createdAt: Long,
    val updatedAt: Long,
    val textIndex: String = "",
    val height: Int,
    val width: Int? = null,
    val padX: Int? = null,
    val padY: Int? = null,
    val docRev: Long? = null,
) {
    fun toRow() = PageRow(
        id, notebookId, pageIndex,
        com.nanote.core.model.TemplateId.valueOf(template.uppercase()),
        backgroundHex, customTemplateImageId, backgroundImageId, isBookmarked,
        Converters.labelsFromJson(labels), createdAt, updatedAt, textIndex,
        height, width, padX, padY, docRev,
    )

    companion object {
        fun from(r: PageRow) = PageEntity(
            r.id, r.notebookId, r.pageIndex, r.template.name.lowercase(), r.backgroundHex,
            r.customTemplateImageId, r.backgroundImageId, r.isBookmarked,
            Converters.labelsToJson(r.labels), r.createdAt, r.updatedAt, r.textIndex,
            r.height, r.width, r.padX, r.padY, r.docRev,
        )
    }
}

/** NINK-encoded page document blob. */
@Entity(tableName = "page_docs")
data class PageDocEntity(
    @PrimaryKey val pageId: String,
    val data: ByteArray,
    val docRev: Long = 0,
)

/** Cached, regenerable PDF text layer. */
@Entity(tableName = "pdf_text")
data class PdfTextEntity(
    @PrimaryKey val pageId: String,
    val itemsJson: String,
    val updatedAt: Long,
)

/** Page thumbnail PNG bytes. */
@Entity(tableName = "thumbs")
data class ThumbEntity(
    @PrimaryKey val pageId: String,
    val png: ByteArray,
    val updatedAt: Long,
)

/** Notebook first-page preview PNG (library content preview). */
@Entity(tableName = "nb_previews")
data class NbPreviewEntity(
    @PrimaryKey val notebookId: String,
    val png: ByteArray,
    val rev: String,
)

@Entity(tableName = "recordings", indices = [Index("pageId")])
data class RecordingEntity(
    @PrimaryKey val id: String,
    val pageId: String,
    val notebookId: String,
    val title: String,
    val mimeType: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val createdAt: Long,
    val imported: Boolean = false,
) {
    fun toRow() = RecordingRow(id, pageId, notebookId, title, mimeType, durationMs, sizeBytes, createdAt, imported)

    companion object {
        fun from(r: RecordingRow) =
            RecordingEntity(r.id, r.pageId, r.notebookId, r.title, r.mimeType, r.durationMs, r.sizeBytes, r.createdAt, r.imported)
    }
}

@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorHex: String,
) {
    fun toRow() = TagRow(id, name, colorHex)

    companion object {
        fun from(r: TagRow) = TagEntity(r.id, r.name, r.colorHex)
    }
}

/** Image/blob index row (bytes live in the file BlobStore). */
@Entity(tableName = "images")
data class ImageMetaEntity(
    @PrimaryKey val id: String,
    val w: Int,
    val h: Int,
    val name: String,
    val createdAt: Long,
) {
    fun toMeta() = com.nanote.core.model.ImageMeta(id, w, h, name, createdAt)

    companion object {
        fun from(m: com.nanote.core.model.ImageMeta) = ImageMetaEntity(m.id, m.w, m.h, m.name, m.createdAt)
    }
}

/** Generic keyed records (settings + misc flags), mirroring the web `meta` store. */
@Entity(tableName = "meta")
data class MetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)

/** Corrupt page docs moved here on decode failure (quarantine). */
@Entity(tableName = "quarantined")
data class QuarantineEntity(
    @PrimaryKey val id: String,
    val pageId: String,
    val size: Int,
    val at: Long,
    val reason: String,
)

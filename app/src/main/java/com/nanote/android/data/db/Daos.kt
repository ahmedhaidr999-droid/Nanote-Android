package com.nanote.android.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class TabDao {
    @Query("SELECT * FROM tabs WHERE deletedAt IS NULL ORDER BY createdAt")
    abstract fun live(): Flow<List<TabEntity>>

    @Query("SELECT * FROM tabs WHERE deletedAt IS NULL ORDER BY createdAt")
    abstract suspend fun all(): List<TabEntity>

    @Query("SELECT * FROM tabs WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    abstract suspend fun trashed(): List<TabEntity>

    @Query("SELECT * FROM tabs WHERE id = :id")
    abstract suspend fun byId(id: String): TabEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(row: TabEntity)

    @Update
    abstract suspend fun update(row: TabEntity)

    @Query("UPDATE tabs SET deletedAt = :at, updatedAt = :at WHERE id = :id")
    abstract suspend fun trashAt(id: String, at: Long)

    @Query("UPDATE tabs SET deletedAt = NULL, updatedAt = :at WHERE id = :id")
    abstract suspend fun restore(id: String, at: Long)

    @Query("DELETE FROM tabs WHERE id = :id")
    abstract suspend fun purge(id: String)

    @Query("DELETE FROM tabs")
    abstract suspend fun wipe()

    @Query("SELECT COUNT(*) FROM tabs WHERE deletedAt IS NULL")
    abstract suspend fun count(): Int
}

@Dao
abstract class FolderDao {
    @Query("SELECT * FROM folders WHERE deletedAt IS NULL ORDER BY name")
    abstract fun live(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE deletedAt IS NULL")
    abstract suspend fun all(): List<FolderEntity>

    @Query("SELECT * FROM folders WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    abstract suspend fun trashed(): List<FolderEntity>

    @Query("SELECT * FROM folders WHERE id = :id")
    abstract suspend fun byId(id: String): FolderEntity?

    @Query("SELECT * FROM folders WHERE tabId = :tabId AND deletedAt IS NULL")
    abstract suspend fun byTab(tabId: String): List<FolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(row: FolderEntity)

    @Query("UPDATE folders SET deletedAt = :at, updatedAt = :at WHERE id IN (:ids)")
    abstract suspend fun trashAll(ids: List<String>, at: Long)

    @Query("UPDATE folders SET deletedAt = NULL, updatedAt = :at WHERE id = :id")
    abstract suspend fun restore(id: String, at: Long)

    @Query("DELETE FROM folders WHERE id IN (:ids)")
    abstract suspend fun purgeAll(ids: List<String>)

    @Query("DELETE FROM folders")
    abstract suspend fun wipe()
}

@Dao
abstract class NotebookDao {
    @Query("SELECT * FROM notebooks WHERE deletedAt IS NULL")
    abstract fun live(): Flow<List<NotebookEntity>>

    @Query("SELECT * FROM notebooks WHERE deletedAt IS NULL")
    abstract suspend fun all(): List<NotebookEntity>

    @Query("SELECT * FROM notebooks WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    abstract suspend fun trashed(): List<NotebookEntity>

    @Query("SELECT * FROM notebooks WHERE id = :id")
    abstract suspend fun byId(id: String): NotebookEntity?

    @Query("SELECT * FROM notebooks WHERE deletedAt IS NULL AND (:tabId IS NULL OR tabId = :tabId)")
    abstract suspend fun byTab(tabId: String?): List<NotebookEntity>

    @Query("SELECT * FROM notebooks WHERE deletedAt IS NULL AND (:folderId IS NULL OR folderId = :folderId)")
    abstract suspend fun byFolder(folderId: String?): List<NotebookEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(row: NotebookEntity)

    @Query("UPDATE notebooks SET lastOpenedAt = :at WHERE id = :id")
    abstract suspend fun touch(id: String, at: Long)

    @Query("UPDATE notebooks SET deletedAt = :at, updatedAt = :at WHERE id IN (:ids)")
    abstract suspend fun trashAll(ids: List<String>, at: Long)

    @Query("UPDATE notebooks SET deletedAt = NULL, updatedAt = :at WHERE id IN (:ids)")
    abstract suspend fun restoreAll(ids: List<String>, at: Long)

    @Query("DELETE FROM notebooks WHERE id IN (:ids)")
    abstract suspend fun purgeAll(ids: List<String>)

    @Query("DELETE FROM notebooks")
    abstract suspend fun wipe()

    @Query("SELECT COUNT(*) FROM notebooks WHERE deletedAt IS NULL")
    abstract suspend fun count(): Int
}

@Dao
abstract class PageDao {
    @Query("SELECT * FROM pages WHERE notebookId = :notebookId ORDER BY pageIndex")
    abstract fun liveFor(notebookId: String): Flow<List<PageEntity>>

    @Query("SELECT * FROM pages WHERE notebookId = :notebookId ORDER BY pageIndex")
    abstract suspend fun forNotebook(notebookId: String): List<PageEntity>

    @Query("SELECT * FROM pages WHERE id = :id")
    abstract suspend fun byId(id: String): PageEntity?

    @Query("SELECT * FROM pages ORDER BY textIndex")
    abstract suspend fun all(): List<PageEntity>

    @Query("SELECT * FROM pages WHERE textIndex LIKE '%' || :q || '%' ORDER BY updatedAt DESC LIMIT :limit")
    abstract suspend fun search(q: String, limit: Int): List<PageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(row: PageEntity)

    @Update
    abstract suspend fun update(row: PageEntity)

    @Query("DELETE FROM pages WHERE id = :id")
    abstract suspend fun delete(id: String)

    @Query("DELETE FROM pages WHERE notebookId IN (:notebookIds)")
    abstract suspend fun deleteFor(notebookIds: List<String>)

    @Query("DELETE FROM pages")
    abstract suspend fun wipe()

    @Query("SELECT COUNT(*) FROM pages WHERE notebookId = :notebookId")
    abstract suspend fun countFor(notebookId: String): Int

    // page docs (NINK blobs)
    @Query("SELECT * FROM page_docs WHERE pageId = :pageId")
    abstract suspend fun doc(pageId: String): PageDocEntity?

    @Query("SELECT data FROM page_docs WHERE pageId = :pageId")
    abstract suspend fun docBytes(pageId: String): ByteArray?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putDoc(row: PageDocEntity)

    @Query("DELETE FROM page_docs WHERE pageId IN (:pageIds)")
    abstract suspend fun deleteDocs(pageIds: List<String>)

    @Query("DELETE FROM page_docs WHERE pageId IN (SELECT id FROM pages WHERE notebookId IN (:notebookIds))")
    abstract suspend fun deleteDocsFor(notebookIds: List<String>)

    @Query("DELETE FROM page_docs")
    abstract suspend fun wipeDocs()

    // thumbnails
    @Query("SELECT * FROM thumbs WHERE pageId = :pageId")
    abstract suspend fun thumb(pageId: String): ThumbEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putThumb(row: ThumbEntity)

    @Query("DELETE FROM thumbs WHERE pageId IN (:pageIds)")
    abstract suspend fun deleteThumbs(pageIds: List<String>)

    @Query("DELETE FROM thumbs")
    abstract suspend fun wipeThumbs()

    // pdf text cache
    @Query("SELECT * FROM pdf_text WHERE pageId = :pageId")
    abstract suspend fun pdfText(pageId: String): PdfTextEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putPdfText(row: PdfTextEntity)

    @Query("DELETE FROM pdf_text WHERE pageId IN (SELECT id FROM pages WHERE notebookId IN (:notebookIds))")
    abstract suspend fun deletePdfTextFor(notebookIds: List<String>)

    @Query("DELETE FROM pdf_text WHERE pageId IN (:pageIds)")
    abstract suspend fun deletePdfTextByPage(pageIds: List<String>)

    @Query("DELETE FROM pdf_text")
    abstract suspend fun wipePdfText()

    // nb previews
    @Query("SELECT * FROM nb_previews WHERE notebookId = :notebookId")
    abstract suspend fun nbPreview(notebookId: String): NbPreviewEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putNbPreview(row: NbPreviewEntity)

    @Query("DELETE FROM nb_previews WHERE notebookId = :notebookId")
    abstract suspend fun deleteNbPreview(notebookId: String)

    @Query("DELETE FROM nb_previews")
    abstract suspend fun wipeNbPreviews()
}

@Dao
abstract class RecordingDao {
    @Query("SELECT * FROM recordings WHERE pageId = :pageId ORDER BY createdAt DESC")
    abstract suspend fun forPage(pageId: String): List<RecordingEntity>

    @Query("SELECT * FROM recordings WHERE pageId = :pageId ORDER BY createdAt DESC")
    abstract fun liveForPage(pageId: String): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE id = :id")
    abstract suspend fun byId(id: String): RecordingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(row: RecordingEntity)

    @Query("DELETE FROM recordings WHERE id = :id")
    abstract suspend fun delete(id: String)

    @Query("DELETE FROM recordings WHERE pageId IN (:pageIds)")
    abstract suspend fun deleteForPages(pageIds: List<String>)

    @Query("DELETE FROM recordings")
    abstract suspend fun wipe()

    @Query("SELECT COUNT(*) FROM recordings")
    abstract suspend fun count(): Int
}

@Dao
abstract class TagDao {
    @Query("SELECT * FROM tags ORDER BY name")
    abstract fun live(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags ORDER BY name")
    abstract suspend fun all(): List<TagEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(row: TagEntity)

    @Query("DELETE FROM tags WHERE id = :id")
    abstract suspend fun delete(id: String)

    @Query("DELETE FROM tags")
    abstract suspend fun wipe()
}

@Dao
abstract class ImageDao {
    @Query("SELECT * FROM images WHERE id = :id")
    abstract suspend fun byId(id: String): ImageMetaEntity?

    @Query("SELECT * FROM images ORDER BY createdAt DESC")
    abstract suspend fun all(): List<ImageMetaEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(row: ImageMetaEntity)

    @Query("DELETE FROM images WHERE id = :id")
    abstract suspend fun delete(id: String)

    @Query("DELETE FROM images")
    abstract suspend fun wipe()

    @Query("SELECT COUNT(*) FROM images")
    abstract suspend fun count(): Int
}

@Dao
abstract class MetaDao {
    @Query("SELECT * FROM meta WHERE `key` = :key")
    abstract suspend fun get(key: String): MetaEntity?

    @Query("SELECT * FROM meta WHERE `key` = :key")
    abstract fun live(key: String): Flow<MetaEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun put(row: MetaEntity)

    @Query("DELETE FROM meta WHERE `key` = :key")
    abstract suspend fun delete(key: String)

    @Query("DELETE FROM meta")
    abstract suspend fun wipe()
}

@Dao
abstract class QuarantineDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun put(row: QuarantineEntity)

    @Query("DELETE FROM quarantined")
    abstract suspend fun wipe()
}

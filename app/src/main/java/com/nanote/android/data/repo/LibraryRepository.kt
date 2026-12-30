package com.nanote.android.data.repo

import com.nanote.android.data.db.FolderEntity
import com.nanote.android.data.db.NanoteDatabase
import com.nanote.android.data.db.NotebookEntity
import com.nanote.android.data.db.TabEntity
import com.nanote.core.model.C
import com.nanote.core.model.FolderRow
import com.nanote.core.model.NotebookRow
import com.nanote.core.model.PageRow
import com.nanote.core.model.TabRow
import com.nanote.core.model.TagRow
import com.nanote.core.util.Uid
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Library data operations — tabs, nested folders, notebooks, tags, trash.
 * Faithful port of the web store's library action groups, including the
 * 30-day trash retention purge and restore-chain logic.
 */
class LibraryRepository(private val db: NanoteDatabase, private val blobs: com.nanote.android.data.blob.BlobStore) {

    private val tabs = db.tabDao()
    private val folders = db.folderDao()
    private val notebooks = db.notebookDao()
    private val pages = db.pageDao()
    private val tags = db.tagDao()

    // ------------------------------------------------------------- flows
    fun liveTabs(): Flow<List<TabRow>> = tabs.live().map { l -> l.map { it.toRow() } }
    fun liveFolders(): Flow<List<FolderRow>> = folders.live().map { l -> l.map { it.toRow() } }
    fun liveNotebooks(): Flow<List<NotebookRow>> = notebooks.live().map { l -> l.map { it.toRow() } }
    fun liveTags(): Flow<List<TagRow>> = tags.live().map { l -> l.map { it.toRow() } }

    // ------------------------------------------------------------- tabs
    suspend fun createTab(name: String, emoji: String, colorHex: String): TabRow {
        val now = System.currentTimeMillis()
        val row = TabRow(Uid.uid(), name, colorHex, emoji, now, now)
        tabs.upsert(TabEntity.from(row))
        return row
    }

    suspend fun updateTab(id: String, name: String, emoji: String, colorHex: String) {
        val e = tabs.byId(id) ?: return
        tabs.update(e.copy(name = name, emoji = emoji, colorHex = colorHex, updatedAt = System.currentTimeMillis()))
    }

    /** Soft-deletes the tab and everything that resolves to it. */
    suspend fun trashTab(id: String) {
        val now = System.currentTimeMillis()
        tabs.trashAt(id, now)
        val tabFolders = folders.all().filter { it.tabId == id }
        folders.trashAll(tabFolders.map { it.id }, now)
        val tabNotebooks = notebooks.all().filter { it.tabId == id }
        notebooks.trashAll(tabNotebooks.map { it.id }, now)
    }

    suspend fun restoreTab(id: String) {
        val now = System.currentTimeMillis()
        tabs.restore(id, now)
        folders.all().filter { it.tabId == id && it.deletedAt != null }.forEach { folders.restore(it.id, now) }
        notebooks.all().filter { it.tabId == id && it.deletedAt != null }.forEach { notebooks.restoreAll(listOf(it.id), now) }
    }

    suspend fun purgeTab(id: String) {
        val nbIds = notebooks.all().filter { it.tabId == id }.map { it.id }
        purgeNotebooks(nbIds)
        val tabFolders = folders.all().filter { it.tabId == id }
        folders.purgeAll(tabFolders.map { it.id })
        tabs.purge(id)
    }

    // ------------------------------------------------------------- folders
    suspend fun createFolder(name: String, parentId: String?, tabId: String?, emoji: String, colorHex: String): FolderRow {
        val now = System.currentTimeMillis()
        // inherit the tab from the parent folder
        val effectiveTab = tabId ?: parentId?.let { folders.byId(it)?.tabId }
        val row = FolderRow(Uid.uid(), name, parentId, effectiveTab, colorHex, emoji, now, now)
        folders.upsert(FolderEntity.from(row))
        return row
    }

    suspend fun updateFolder(id: String, name: String, emoji: String, colorHex: String) {
        val e = folders.byId(id) ?: return
        folders.upsert(e.copy(name = name, emoji = emoji, colorHex = colorHex, updatedAt = System.currentTimeMillis()))
    }

    /** Cycle-checked move; crossing tabs carries the subtree. */
    suspend fun moveFolder(id: String, newParentId: String?, newTabId: String?) {
        val e = folders.byId(id) ?: return
        val now = System.currentTimeMillis()
        // cycle check: newParent must not be inside the folder's own subtree
        if (newParentId != null) {
            var cur: String? = newParentId
            var hops = 0
            while (cur != null && hops < 50) {
                if (cur == id) return
                cur = folders.byId(cur)?.parentId
                hops++
            }
        }
        val oldTab = e.tabId
        val targetTab = if (newParentId != null) folders.byId(newParentId)?.tabId ?: newTabId else newTabId
        folders.upsert(e.copy(parentId = newParentId, tabId = targetTab, updatedAt = now))
        if (oldTab != targetTab) cascadeTab(e.id, targetTab)
    }

    private suspend fun cascadeTab(folderId: String, tabId: String?) {
        val children = folders.all().filter { it.parentId == folderId }
        for (c in children) {
            folders.upsert(c.copy(tabId = tabId, updatedAt = System.currentTimeMillis()))
            cascadeTab(c.id, tabId)
        }
        notebooks.all().filter { it.folderId == folderId }.forEach {
            notebooks.upsert(it.copy(tabId = tabId, updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun folderChain(folderId: String): List<FolderRow> {
        val out = ArrayList<FolderRow>()
        var cur: String? = folderId
        var hops = 0
        while (cur != null && hops < 50) {
            val e = folders.byId(cur) ?: break
            out.add(e.toRow())
            cur = e.parentId
            hops++
        }
        return out.reversed()
    }

    /** Live folders under a parent (null = the tab root). */
    suspend fun foldersUnder(parentId: String?, tabId: String?): List<FolderRow> =
        folders.all().filter { it.parentId == parentId && (tabId == null || it.tabId == tabId) }.map { it.toRow() }

    suspend fun trashFolder(id: String) {
        val now = System.currentTimeMillis()
        // soft-delete the subtree
        val subtree = collectSubtree(id)
        folders.trashAll(subtree, now)
        val nbIds = notebooks.all().filter { it.folderId in subtree }.map { it.id }
        notebooks.trashAll(nbIds, now)
    }

    private suspend fun collectSubtree(rootId: String): List<String> {
        val out = ArrayList<String>()
        val queue = ArrayDeque<String>()
        queue.add(rootId)
        while (queue.isNotEmpty() && out.size < 500) {
            val f = queue.removeFirst()
            out.add(f)
            folders.all().filter { it.parentId == f }.forEach { queue.add(it.id) }
        }
        return out
    }

    suspend fun restoreFolder(id: String) {
        val now = System.currentTimeMillis()
        // restore descendant chain up AND the subtree down
        val chain = folderChain(id)
        folders.trashAll(chain.map { it.id }, now) // ensure rows exist
        chain.forEach { folders.restore(it.id, now) }
        val subtree = collectSubtree(id)
        folders.trashAll(subtree, now)
        subtree.forEach { f -> folders.restore(f, now) }
        val nbIds = notebooks.all().filter { it.folderId in subtree && it.deletedAt != null }.map { it.id }
        notebooks.restoreAll(nbIds, now)
    }

    suspend fun purgeFolder(id: String) {
        val subtree = collectSubtree(id)
        val nbIds = notebooks.all().filter { it.folderId in subtree }.map { it.id }
        purgeNotebooks(nbIds)
        folders.purgeAll(subtree)
    }

    // ------------------------------------------------------------- notebooks
    suspend fun createNotebook(input: NewNotebookInput): NotebookRow {
        val now = System.currentTimeMillis()
        val nb = NotebookRow(
            id = Uid.uid(),
            folderId = input.folderId,
            tabId = input.tabId ?: input.folderId?.let { folders.byId(it)?.tabId },
            title = input.title,
            coverId = input.coverId,
            coverCustomId = input.coverCustomId,
            defaultTemplate = input.template,
            pageSize = input.pageSize,
            backgroundHex = input.backgroundHex,
            createdAt = now,
            updatedAt = now,
            lastOpenedAt = now,
        )
        notebooks.upsert(NotebookEntity.from(nb))
        // first page + empty doc
        val page = PageRow(
            id = Uid.uid(), notebookId = nb.id, pageIndex = 0,
            template = input.template, backgroundHex = input.backgroundHex,
            createdAt = now, updatedAt = now,
            height = com.nanote.core.model.PageSizes.of(input.pageSize).h,
        )
        pages.upsert(com.nanote.android.data.db.PageEntity.from(page))
        pages.putDoc(com.nanote.android.data.db.PageDocEntity(page.id, com.nanote.core.codec.NinkCodec.encode(com.nanote.core.model.PageDoc.empty()), 1))
        return nb
    }

    data class NewNotebookInput(
        val title: String,
        val folderId: String? = null,
        val tabId: String? = null,
        val coverId: String = "nanote-blue",
        val coverCustomId: String? = null,
        val template: com.nanote.core.model.TemplateId = com.nanote.core.model.TemplateId.RULED,
        val pageSize: com.nanote.core.model.PageSizeId = com.nanote.core.model.PageSizeId.A4P,
        val backgroundHex: String = "#FFFFFF",
    )

    suspend fun updateNotebook(row: NotebookRow) = notebooks.upsert(NotebookEntity.from(row))
    suspend fun notebook(id: String): NotebookRow? = notebooks.byId(id)?.toRow()
    suspend fun renameNotebook(id: String, title: String) {
        val e = notebooks.byId(id) ?: return
        notebooks.upsert(e.copy(title = title, updatedAt = System.currentTimeMillis()))
    }

    suspend fun moveNotebook(id: String, folderId: String?) {
        val e = notebooks.byId(id) ?: return
        val tabId = folderId?.let { folders.byId(it)?.tabId }
        notebooks.upsert(e.copy(folderId = folderId, tabId = tabId, updatedAt = System.currentTimeMillis()))
    }

    suspend fun moveNotebookToTab(id: String, tabId: String?) {
        val e = notebooks.byId(id) ?: return
        notebooks.upsert(e.copy(folderId = null, tabId = tabId, updatedAt = System.currentTimeMillis()))
    }

    suspend fun setNotebookTags(id: String, tagIds: List<String>) {
        val e = notebooks.byId(id) ?: return
        notebooks.upsert(e.copy(tagIds = com.nanote.android.data.db.Converters.tagsToJson(tagIds), updatedAt = System.currentTimeMillis()))
    }

    suspend fun toggleFavorite(id: String): Boolean {
        val e = notebooks.byId(id) ?: return false
        val fav = !e.isFavorite
        notebooks.upsert(e.copy(isFavorite = fav, updatedAt = System.currentTimeMillis()))
        return fav
    }

    suspend fun setFavoriteBatch(ids: List<String>, favorite: Boolean) {
        for (id in ids) {
            val e = notebooks.byId(id) ?: continue
            if (e.isFavorite != favorite) {
                notebooks.upsert(e.copy(isFavorite = favorite, updatedAt = System.currentTimeMillis()))
            }
        }
    }

    suspend fun duplicateNotebook(id: String, copySuffix: String): NotebookRow? {
        val src = notebooks.byId(id) ?: return null
        val now = System.currentTimeMillis()
        val newId = Uid.uid()
        val copy = src.copy(
            id = newId, title = src.title + copySuffix, createdAt = now, updatedAt = now,
            lastOpenedAt = now, deletedAt = null,
        )
        notebooks.upsert(copy)
        val srcPages = pages.forNotebook(id)
        for (p in srcPages) {
            val newPageId = Uid.uid()
            pages.upsert(p.copy(id = newPageId, notebookId = newId, createdAt = now, updatedAt = now))
            pages.doc(p.id)?.let { pages.putDoc(it.copy(pageId = newPageId)) }
            pages.thumb(p.id)?.let { pages.putThumb(it.copy(pageId = newPageId)) }
        }
        return copy.toRow()
    }

    suspend fun touchNotebook(id: String) = notebooks.touch(id, System.currentTimeMillis())

    suspend fun trashNotebooks(ids: List<String>) = notebooks.trashAll(ids, System.currentTimeMillis())
    suspend fun trashFolders(ids: List<String>) = ids.forEach { trashFolder(it) }
    suspend fun restoreNotebooks(ids: List<String>) {
        val now = System.currentTimeMillis()
        for (id in ids) {
            val e = notebooks.byId(id) ?: continue
            notebooks.restoreAll(listOf(id), now)
            // restore the parent folder chain + tab
            var p = e.folderId
            var hops = 0
            while (p != null && hops < 50) {
                folders.restore(p, now)
                p = folders.byId(p)?.parentId
                hops++
            }
            e.tabId?.let { tabs.restore(it, now) }
        }
    }

    suspend fun trashNotebook(id: String) = trashNotebooks(listOf(id))

    /** Hard delete with cascade (images, docs, thumbs, recordings, audio, pdftext). */
    suspend fun purgeNotebooks(ids: List<String>) {
        if (ids.isEmpty()) return
        val rows = ids.mapNotNull { notebooks.byId(it) }
        val pageIds = rows.flatMap { pages.forNotebook(it.id).map { p -> p.id } }
        for (e in rows) {
            e.coverCustomId?.let { blobs.delete(it) }
            e.pdfOriginalId?.let { blobs.delete(it) }
        }
        // web purgeTrash also GCs page background/template images (idb.ts)
        for (pid in pageIds) {
            pages.byId(pid)?.let { p ->
                p.backgroundImageId?.let { blobs.delete(it) }
                p.customTemplateImageId?.let { blobs.delete(it) }
            }
        }
        val recs = pageIds.flatMap { pid -> db.recordingDao().forPage(pid) }
        pages.deleteFor(ids)
        pages.deleteDocsFor(ids)
        pages.deleteThumbs(pageIds)
        pages.deletePdfTextFor(ids)
        db.recordingDao().deleteForPages(pageIds)
        recs.forEach { blobs.deleteAudio(it.id) }
        notebooks.purgeAll(ids)
    }

    // ------------------------------------------------------------- tags
    suspend fun createTag(name: String, colorHex: String): TagRow {
        val row = TagRow(Uid.uid(), name, colorHex)
        tags.upsert(com.nanote.android.data.db.TagEntity.from(row))
        return row
    }

    /** Delete tag and strip it from all notebooks. */
    suspend fun deleteTag(id: String) {
        for (e in notebooks.all()) {
            val list = com.nanote.android.data.db.Converters.tagsFromJson(e.tagIds)
            if (id in list) {
                notebooks.upsert(e.copy(tagIds = com.nanote.android.data.db.Converters.tagsToJson(list - id)))
            }
        }
        tags.delete(id)
    }

    // ------------------------------------------------------------- search
    data class SearchResults(
        val notebooks: List<NotebookRow>,   // max 12
        val tabs: List<TabRow>,              // max 6
        val folders: List<FolderRow>,       // max 8
        val tags: List<TagRow>,              // max 8
        val pageHits: List<PageHit>,         // max 20
    )
    data class PageHit(val page: PageRow, val notebook: NotebookRow?, val snippet: String)

    suspend fun search(q: String): SearchResults {
        if (q.isBlank()) return SearchResults(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        val lq = q.lowercase()
        val nb = notebooks.all().filter { it.title.lowercase().contains(lq) }.take(12).map { it.toRow() }
        val tb = tabs.all().filter { it.name.lowercase().contains(lq) }.take(6).map { it.toRow() }
        val fd = folders.all().filter { it.name.lowercase().contains(lq) }.take(8).map { it.toRow() }
        val tg = tags.all().filter { it.name.lowercase().contains(lq) }.take(8).map { it.toRow() }
        val pageRows = pages.search(lq, 20)
        val hits = pageRows.map { p ->
            val idx = p.textIndex.lowercase().indexOf(lq)
            val from = (idx - 40).coerceAtLeast(0)
            val to = minOf(p.textIndex.length, idx + lq.length + 40)
            val snippet = (if (from > 0) "…" else "") + p.textIndex.substring(from, to) + (if (to < p.textIndex.length) "…" else "")
            PageHit(p.toRow(), notebooks.byId(p.notebookId)?.toRow(), snippet)
        }
        return SearchResults(nb, tb, fd, tg, hits)
    }

    suspend fun pageCounts(): Map<String, Int> =
        notebooks.all().associate { it.id to pages.countFor(it.id) }

    // ------------------------------------------------------------- trash purge
    /** Boot-time purge: notebooks trashed > 30 days die; folders GC'd when no live refs remain. */
    suspend fun purgeTrash(retentionMs: Long = C.TRASH_RETENTION_MS): Int {
        val cutoff = System.currentTimeMillis() - retentionMs
        val oldNbs = notebooks.trashed().filter { (it.deletedAt ?: 0) < cutoff }.map { it.id }
        if (oldNbs.isNotEmpty()) purgeNotebooks(oldNbs)

        // folders: fixpoint — remove trashed folders older than cutoff whose subtree has no live notebooks/folders
        var guard = 0
        while (guard++ < 10) {
            val trashed = folders.trashed().filter { (it.deletedAt ?: 0) < cutoff }
            val liveFolders = folders.all().map { it.id }.toSet()
            val liveNbs = notebooks.all().mapNotNull { it.folderId }.toSet()
            val doomed = trashed.filter { f ->
                val subtree = collectSubtree(f.id)
                subtree.none { s -> s in liveNbs || (s in liveFolders && s != f.id && s != f.parentId) }
            }
            if (doomed.isEmpty()) break
            folders.purgeAll(doomed.map { it.id })
        }
        return oldNbs.size
    }

    // ------------------------------------------------------------- trash listing
    suspend fun trashedNotebooks(): List<NotebookRow> = notebooks.trashed().map { it.toRow() }
    suspend fun trashedFolders(): List<FolderRow> = folders.trashed().map { it.toRow() }
    suspend fun trashedTabs(): List<TabRow> = tabs.trashed().map { it.toRow() }

    /** Wipe everything (backup restore). */
    suspend fun wipeAll() {
        tabs.wipe(); folders.wipe(); notebooks.wipe(); pages.wipe()
        pages.wipeDocs(); pages.wipeThumbs(); pages.wipePdfText(); pages.wipeNbPreviews()
        db.recordingDao().wipe(); tags.wipe(); db.imageDao().wipe(); db.metaDao().wipe(); db.quarantineDao().wipe()
        blobs.wipe() // web wipeAllData clears the images+audio stores; files are our counterpart
    }

    // raw batch restore helpers (backup)
    suspend fun putRaw(r: TabRow) = tabs.upsert(TabEntity.from(r))
    suspend fun putRaw(r: FolderRow) = folders.upsert(FolderEntity.from(r))
    suspend fun putRaw(r: NotebookRow) = notebooks.upsert(NotebookEntity.from(r))
    suspend fun putRaw(r: PageRow) = pages.upsert(com.nanote.android.data.db.PageEntity.from(r))
    suspend fun putRaw(r: TagRow) = tags.upsert(com.nanote.android.data.db.TagEntity.from(r))
    suspend fun putRawRecording(r: com.nanote.core.model.RecordingRow) =
        db.recordingDao().upsert(com.nanote.android.data.db.RecordingEntity.from(r))
}

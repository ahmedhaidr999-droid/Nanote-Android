package com.nanote.android.ui.editor

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nanote.android.NanoteApplication
import com.nanote.core.codec.NinkCodec
import com.nanote.core.engine.PalmRejectionGate
import com.nanote.core.engine.PenEngine
import com.nanote.core.geometry.Geom
import com.nanote.core.model.AudioSyncEntry
import com.nanote.core.model.EditorTool
import com.nanote.core.model.EraserMode
import com.nanote.core.model.InkPoint
import com.nanote.core.model.NotebookRow
import com.nanote.core.model.PageDoc
import com.nanote.core.model.PageElement
import com.nanote.core.model.PageRow
import com.nanote.core.model.ShapeToolState
import com.nanote.core.model.StrokeEl
import com.nanote.core.model.TemplateId
import com.nanote.core.model.TextAlign
import com.nanote.core.model.TextDefaults
import com.nanote.core.model.TextEl
import com.nanote.core.model.ToolDefaults
import com.nanote.core.model.ToolId
import com.nanote.core.model.ToolState
import com.nanote.core.util.Uid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Undoable command (web Cmd). */
class Cmd(val label: String, val run: () -> Unit, val revert: () -> Unit)

/**
 * One editor session — the web store's editor slice: loaded pages, docs,
 * tool state, undo/redo, autosave, viewport and audio-sync recording.
 */
class EditorViewModel(app: Application, val notebookId: String) : AndroidViewModel(app) {

    private val container = app as NanoteApplication
    val repo = container.notebooks
    val settingsRepo = container.settingsRepo
    val blobs = container.blobs
    val db = container.db

    val settings: StateFlow<com.nanote.core.model.Settings> =
        settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, com.nanote.core.model.Settings())

    // ------------------------------------------------------------- state
    data class Vp(val scale: Double, val tx: Double, val ty: Double)

    private val _vp = MutableStateFlow(Vp(1.0, 0.0, 0.0))
    val vp: StateFlow<Vp> = _vp.asStateFlow()

    private val _notebook = MutableStateFlow<NotebookRow?>(null)
    val notebook: StateFlow<NotebookRow?> = _notebook.asStateFlow()

    private val _pages = MutableStateFlow<List<PageRow>>(emptyList())
    val pages: StateFlow<List<PageRow>> = _pages.asStateFlow()

    private val _activePageId = MutableStateFlow<String?>(null)
    val activePageId: StateFlow<String?> = _activePageId.asStateFlow()

    /** Decoded page docs in memory. */
    val docs = HashMap<String, PageDoc>()
    private val docVersions = HashMap<String, Long>()
    val dirtyPages = HashSet<String>()

    private val _revision = MutableStateFlow(0) // bumps to invalidate canvas
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private val _hiddenIds = MutableStateFlow<Set<String>>(emptySet())
    val hiddenIds: StateFlow<Set<String>> = _hiddenIds.asStateFlow()

    // tool state
    private val _tool = MutableStateFlow<EditorTool>(EditorTool.FOUNTAIN)
    val tool: StateFlow<EditorTool> = _tool.asStateFlow()
    var lastPen: EditorTool = EditorTool.FOUNTAIN

    private val _toolStates = MutableStateFlow(ToolDefaults.DEFAULT_TOOL_STATES.toMutableMap())
    val toolStates: StateFlow<Map<ToolId, ToolState>> = _toolStates.asStateFlow()

    val eraser = MutableStateFlow(EraserMode.STROKE to 24.0)
    val shapeState = MutableStateFlow(ShapeToolState())
    val highlighterStraight = MutableStateFlow(false)
    val textDefaults = MutableStateFlow(TextDefaults())
    val rulerVisible = MutableStateFlow(false)

    // selection & clipboard
    data class Selection(val pageId: String, val ids: List<String>)
    private val _selection = MutableStateFlow<Selection?>(null)
    val selection: StateFlow<Selection?> = _selection.asStateFlow()
    var clipboard: List<PageElement> = emptyList()

    // undo/redo
    private val undoStack = ArrayDeque<Cmd>()
    private val redoStack = ArrayDeque<Cmd>()

    // live in-progress stroke (points in PAGE-local coordinates + pageId)
    data class LiveStroke(
        val pageId: String,
        val tool: EditorTool,
        val color: String,
        val width: Double,
        val points: ArrayList<InkPoint>,
    )

    val liveStroke = MutableStateFlow<LiveStroke?>(null)
    val liveLasso = MutableStateFlow<Pair<String, List<Pair<Double, Double>>>?>(null)

    // laser trail (overlay-only, never saved)
    data class LaserPoint(val x: Double, val y: Double, val t: Long)
    val laserTrail = MutableStateFlow<List<LaserPoint>>(emptyList())

    // pen engine + palm rejection gate
    val penEngine = PenEngine { android.os.SystemClock.elapsedRealtime() }
    val palmGate = PalmRejectionGate { android.os.SystemClock.elapsedRealtime() }

    // audio sync recording
    val activeRecording = MutableStateFlow<Pair<String, Long>?>(null) // recId to startedAt

    // ---------------------------------------------------------------- boot
    init {
        viewModelScope.launch {
            val nb = container.library.notebook(notebookId) ?: return@launch
            _notebook.value = nb
            container.library.touchNotebook(notebookId)
            val pages = repo.pagesOf(notebookId)
            _pages.value = pages
            // restore remembered page, or lastVp
            val remembered = settingsRepo.recallPage(notebookId)
            val active = pages.find { it.id == remembered } ?: pages.firstOrNull()
            _activePageId.value = active?.id
            for (p in pages) ensureDoc(p.id)
            nb.lastVp?.let { _vp.value = Vp(it.scale, it.tx, it.ty) }
            settingsRepo.rememberSession(notebookId)
            applySettingsToGates()
        }
        viewModelScope.launch {
            settings.collect { applySettingsToGates() }
        }
    }

    private fun applySettingsToGates() {
        val s = settings.value
        palmGate.fingerDrawing = s.fingerDrawing
        palmGate.stylusOnly = s.stylusOnly
        penEngine.setShortcuts(s.penShortcuts, s.penShortcutsOn)
    }

    /** Loads + decodes a page doc on demand (quarantine-safe). */
    suspend fun ensureDoc(pageId: String): PageDoc {
        docs[pageId]?.let { return it }
        val load = repo.loadDoc(pageId)
        docs[pageId] = load.doc
        docVersions[pageId] = repo.page(pageId)?.docRev ?: 0L
        return load.doc
    }

    fun docOf(pageId: String): PageDoc = docs[pageId] ?: PageDoc.empty()

    // ---------------------------------------------------------------- view helpers
    fun activePage(): PageRow? = _pages.value.find { it.id == _activePageId.value }

    /** Stacked world layout: page i origin at worldY = sum of previous heights + gaps. */
    data class Layout(val offsets: List<Double>, val totalHeight: Double)

    fun layout(): Layout {
        var y = 0.0
        val offsets = ArrayList<Double>(_pages.value.size)
        for (p in _pages.value) {
            offsets.add(y)
            y += p.height + com.nanote.core.model.C.PAGE_GAP
        }
        return Layout(offsets, y)
    }

    fun pageAtWorld(worldY: Double): Pair<PageRow, Double>? {
        val l = layout()
        _pages.value.forEachIndexed { i, p ->
            val top = l.offsets[i]
            if (worldY >= top - 14 && worldY < top + p.height + com.nanote.core.model.C.PAGE_GAP) {
                return p to (worldY - top)
            }
        }
        // fallback: nearest page (infinite paper drifts between bands)
        val best = _pages.value.withIndex().minByOrNull { (i, _) ->
            kotlin.math.abs(l.offsets[i] - worldY)
        } ?: return null
        return best.value to (worldY - l.offsets[best.index])
    }

    fun clampScale(s: Double): Double {
        val infinite = _notebook.value?.pageSize == com.nanote.core.model.PageSizeId.INFINITE
        val min = if (infinite) com.nanote.core.model.C.INFINITE_MIN_ZOOM else com.nanote.core.model.C.MIN_ZOOM
        val max = if (infinite) com.nanote.core.model.C.INFINITE_MAX_ZOOM else com.nanote.core.model.C.MAX_ZOOM
        return s.coerceIn(min, max)
    }

    fun setVp(scale: Double, tx: Double, ty: Double) {
        _vp.value = Vp(clampScale(scale), tx, ty)
        _revision.value++
    }

    fun saveVpNow() {
        val v = _vp.value
        viewModelScope.launch {
            val nb = _notebook.value ?: return@launch
            container.library.updateNotebook(nb.copy(lastVp = com.nanote.core.model.LastVp(v.scale, v.tx, v.ty)))
        }
    }

    // ---------------------------------------------------------------- tools
    fun setTool(t: EditorTool) {
        if (t in listOf(EditorTool.FOUNTAIN, EditorTool.BALLPOINT, EditorTool.BRUSH, EditorTool.FINELINER)) lastPen = t
        _tool.value = t
    }

    fun setToolState(tool: ToolId, patch: ToolState) {
        _toolStates.value = _toolStates.value.toMutableMap().also { it[tool] = patch }
    }

    fun toolState(tool: ToolId): ToolState = _toolStates.value[tool] ?: ToolDefaults.DEFAULT_TOOL_STATES.getValue(tool)

    // ---------------------------------------------------------------- doc mutation + undo
    fun bump() {
        _revision.value++
    }

    fun pushCmd(cmd: Cmd, pageIds: List<String> = emptyList()) {
        undoStack.addLast(cmd)
        if (undoStack.size > com.nanote.core.model.C.UNDO_LIMIT) undoStack.removeFirst()
        redoStack.clear()
        cmd.run()
        pageIds.forEach { markDirty(it) }
        bump()
    }

    fun undo() {
        val c = undoStack.removeLastOrNull() ?: return
        c.revert()
        markDirtyAfterUndo(c)
        redoStack.addLast(c)
        bump()
    }

    private fun markDirtyAfterUndo(c: Cmd) {
        // pragmatic: re-save every loaded doc touched by undo (cheap; docs map is authoritative)
        docs.keys.forEach { markDirty(it) }
    }

    fun redo() {
        val c = redoStack.removeLastOrNull() ?: return
        c.run()
        // Cmds don't record which pages they touched; a redo performed after
        // switching pages would otherwise restore elements into an in-memory
        // doc that is never scheduled for save (silent loss on exit).
        markDirtyAfterUndo(c)
        bump()
    }

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun markDirty(pageId: String) {
        dirtyPages.add(pageId)
        // autosave
        val ms = settings.value.autosaveMs
        if (ms == 0L) {
            viewModelScope.launch { saveDocNow(pageId) }
        } else {
            pendingSaves[pageId]?.cancel()
            pendingSaves[pageId] = viewModelScope.launch {
                kotlinx.coroutines.delay(ms)
                saveDocNow(pageId)
            }
        }
    }

    private val pendingSaves = HashMap<String, kotlinx.coroutines.Job>()

    suspend fun saveDocNow(pageId: String) {
        val doc = docs[pageId] ?: return
        dirtyPages.remove(pageId)
        repo.saveDoc(pageId, doc)
        docVersions[pageId] = (docVersions[pageId] ?: 0) + 1
        // infinite paper growth
        val nb = _notebook.value
        if (nb != null && nb.pageSize == com.nanote.core.model.PageSizeId.INFINITE) {
            repo.growInfinitePage(pageId, doc.elements)
        }
    }

    fun flushSaves() {
        val toSave = dirtyPages.toList()
        viewModelScope.launch {
            toSave.forEach { saveDocNow(it) }
            saveVpNow()
        }
    }

    override fun onCleared() {
        flushSaves()
        super.onCleared()
    }

    // ---------------------------------------------------------------- element ops
    fun addElements(pageId: String, els: List<PageElement>, label: String = "add") {
        val doc = docs[pageId] ?: return
        val nextZ = (doc.elements.maxOfOrNull { it.z } ?: 0.0) + 1.0
        val before = doc.elements.toList()
        val withZ = els.mapIndexed { i, e -> shiftZ(e, nextZ + i) }
        pushCmd(
            Cmd(label,
                run = { docs[pageId] = doc.copy(elements = before + withZ) },
                revert = { docs[pageId] = doc.copy(elements = before) }),
            listOf(pageId),
        )
        // audio sync: if recording, link strokes
        activeRecording.value?.let { (recId, startedAt) ->
            val nowAbs = System.currentTimeMillis()
            for (e in withZ.filterIsInstance<StrokeEl>()) {
                val t0 = kotlin.math.max(0, e.points.firstOrNull()?.let { nowAbs - startedAt } ?: 0)
                val t1 = kotlin.math.max(t0, e.points.lastOrNull()?.let { nowAbs - startedAt } ?: t0)
                docs[pageId] = docs[pageId]!!.let {
                    it.copy(sync = it.sync + (e.id to AudioSyncEntry(recId, t0, t1)))
                }
            }
        }
    }

    private fun shiftZ(e: PageElement, z: Double): PageElement = when (e) {
        is StrokeEl -> e.copy(z = z)
        is TextEl -> e.copy(z = z)
        is com.nanote.core.model.ShapeEl -> e.copy(z = z)
        is com.nanote.core.model.ImageEl -> e.copy(z = z)
    }

    fun removeElements(pageId: String, ids: List<String>, label: String = "remove") {
        val doc = docs[pageId] ?: return
        val before = doc.elements.toList()
        pushCmd(
            Cmd(label,
                run = { docs[pageId] = doc.copy(elements = before.filter { it.id !in ids }) },
                revert = { docs[pageId] = doc.copy(elements = before) }),
            listOf(pageId),
        )
    }

    data class Patch(val id: String, val before: PageElement, val after: PageElement)

    fun patchElements(pageId: String, patches: List<Patch>, label: String = "patch") {
        val doc = docs[pageId] ?: return
        val map = patches.associateBy { it.id }
        pushCmd(
            Cmd(label,
                run = {
                    docs[pageId] = doc.copy(elements = doc.elements.map {
                        map[it.id]?.after ?: it
                    })
                },
                revert = {
                    docs[pageId] = doc.copy(elements = doc.elements.map {
                        map[it.id]?.before ?: it
                    })
                }),
            listOf(pageId),
        )
    }

    fun element(pageId: String, id: String): PageElement? = docs[pageId]?.elements?.find { it.id == id }

    /** Launch a suspend block on the view model scope (safe from click handlers). */
    fun viewModelLaunch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    fun setHidden(ids: Set<String>) {
        _hiddenIds.value = ids
        bump()
    }

    // ---------------------------------------------------------------- selection ops
    fun setSelection(sel: Selection?) {
        _selection.value = sel
        bump()
    }

    fun selectedElements(): List<PageElement> {
        val s = _selection.value ?: return emptyList()
        return docs[s.pageId]?.elements?.filter { it.id in s.ids } ?: emptyList()
    }

    fun deleteSelection() {
        val s = _selection.value ?: return
        removeElements(s.pageId, s.ids, "delete")
        setSelection(null)
    }

    fun copySelection(): Boolean {
        val els = selectedElements()
        if (els.isEmpty()) return false
        clipboard = els
        return true
    }

    fun cutSelection() {
        if (copySelection()) deleteSelection()
    }

    fun pasteClipboard(at: Pair<Double, Double>? = null) {
        val s = _selection.value ?: return
        if (clipboard.isEmpty()) return
        val box = Geom.unionBox(clipboard) { measureTextW(it) to measureTextH(it) } ?: return
        val target = at ?: (box.x + 24 to box.y + 24)
        val dx = target.first - box.x - 24
        val dy = target.second - box.y - 24
        val nextZ = (docs[s.pageId]?.elements?.maxOfOrNull { it.z } ?: 0.0) + 1.0
        val copies = clipboard.mapIndexed { i, e -> shiftZ(moveElement(e, dx, dy), nextZ + i).withNewId() }
        addElements(s.pageId, copies, "paste")
    }

    private fun PageElement.withNewId(): PageElement = when (this) {
        is StrokeEl -> copy(id = Uid.uid())
        is TextEl -> copy(id = Uid.uid())
        is com.nanote.core.model.ShapeEl -> copy(id = Uid.uid())
        is com.nanote.core.model.ImageEl -> copy(id = Uid.uid())
    }

    private fun moveElement(e: PageElement, dx: Double, dy: Double): PageElement = when (e) {
        is StrokeEl -> e.copy(points = e.points.map { it.copy(x = it.x + dx, y = it.y + dy) })
        is TextEl -> e.copy(x = e.x + dx, y = e.y + dy)
        is com.nanote.core.model.ShapeEl -> e.copy(x = e.x + dx, y = e.y + dy)
        is com.nanote.core.model.ImageEl -> e.copy(x = e.x + dx, y = e.y + dy)
    }

    fun duplicateSelection() {
        val s = _selection.value ?: return
        val els = selectedElements()
        if (els.isEmpty()) return
        val nextZ = (docs[s.pageId]?.elements?.maxOfOrNull { it.z } ?: 0.0) + 1.0
        val copies = els.mapIndexed { i, e -> shiftZ(moveElement(e, 24.0, 24.0), nextZ + i).withNewId() }
        addElements(s.pageId, copies, "duplicate")
        setSelection(Selection(s.pageId, copies.map { it.id }))
    }

    fun recolorSelection(hex: String) {
        val s = _selection.value ?: return
        val patches = selectedElements().map { el ->
            val after: PageElement = when (el) {
                is StrokeEl -> el.copy(color = hex)
                is TextEl -> el.copy(color = hex)
                is com.nanote.core.model.ShapeEl -> el.copy(stroke = hex, fill = el.fill ?: hex)
                is com.nanote.core.model.ImageEl -> el
            }
            Patch(el.id, el, after)
        }
        patchElements(s.pageId, patches, "recolor")
    }

    // ---------------------------------------------------------------- text metrics (approximate; renderer uses real Paint)
    private val textMeasurePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

    /** Real glyph metrics (web geometry.ts measures with a canvas 2D context) —
     *  a char-count × 0.55 estimate is wrong for Arabic and bold text, and this
     *  width feeds eraser hit-tests, lasso selection and the selection box. */
    fun measureTextW(t: TextEl): Double {
        if (t.text.isBlank()) return maxOf(t.w, t.size * 0.4)
        textMeasurePaint.textSize = t.size.toFloat()
        textMeasurePaint.typeface = com.nanote.android.ui.editor.PageRenderer.fontFamily(t.fontId).let {
            android.graphics.Typeface.create(it, if (t.bold) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
        }
        var w = 0.0
        for (ln in t.text.split("\n")) {
            w = maxOf(w, textMeasurePaint.measureText(if (ln.isEmpty()) " " else ln).toDouble())
        }
        return maxOf(w, t.size * 0.4) // web: Math.max(w, el.size * 0.4) floor
    }

    fun measureTextH(t: TextEl): Double {
        val lines = t.text.count { it == '\n' } + 1
        return lines * t.size * 1.35
    }

    // ---------------------------------------------------------------- pages
    fun insertPageAfterActive(template: TemplateId? = null) {
        val active = activePage() ?: return
        viewModelScope.launch {
            val nb = _notebook.value ?: return@launch
            val page = repo.insertPage(
                notebookId, active.pageIndex,
                template ?: nb.defaultTemplate,
                backgroundHex = nb.backgroundHex,
            )
            ensureDoc(page.id)
            _pages.value = repo.pagesOf(notebookId)
            _activePageId.value = page.id
            settingsRepo.rememberPage(notebookId, page.id)
        }
    }

    fun deletePage(pageId: String) {
        viewModelScope.launch {
            val ok = repo.deletePage(pageId)
            if (ok) {
                docs.remove(pageId)
                _pages.value = repo.pagesOf(notebookId)
                if (_activePageId.value == pageId) {
                    _activePageId.value = _pages.value.firstOrNull()?.id
                }
                bump()
            }
        }
    }

    fun duplicatePage(pageId: String) {
        viewModelScope.launch {
            repo.duplicatePage(pageId)
            _pages.value = repo.pagesOf(notebookId)
            bump()
        }
    }

    fun setActivePage(pageId: String) {
        _activePageId.value = pageId
        viewModelScope.launch {
            ensureDoc(pageId)
            settingsRepo.rememberPage(notebookId, pageId)
        }
    }
}

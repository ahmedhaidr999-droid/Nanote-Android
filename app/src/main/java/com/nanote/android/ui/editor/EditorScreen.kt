package com.nanote.android.ui.editor

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Environment
import android.view.MotionEvent
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nanote.android.ui.AppViewModel
import com.nanote.android.ui.UiView
import com.nanote.android.ui.i18n.T
import com.nanote.android.ui.i18n.tr
import com.nanote.core.model.C
import com.nanote.core.model.EditorTool
import com.nanote.core.model.EraserMode
import com.nanote.core.model.PageRow
import com.nanote.core.model.PdfTextItem
import com.nanote.core.model.RecordingRow
import com.nanote.core.model.ShapeType
import com.nanote.core.model.ToolId
import com.nanote.core.translate.OfflineTranslate
import com.nanote.core.translate.TranslateEngines
import com.nanote.core.util.Uid
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.hypot
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

/** Thin input surface: raw MotionEvents feed the palm-rejection controller. */
class InkInputView(context: Context, val controller: InputController) : View(context) {
    override fun onTouchEvent(event: MotionEvent): Boolean {
        controller.viewW = width.toDouble()
        controller.viewH = height.toDouble()
        controller.pxToCss = 1.0 / resources.displayMetrics.density
        controller.onTouch(event)
        return true
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        controller.viewW = width.toDouble()
        controller.viewH = height.toDouble()
        controller.pxToCss = 1.0 / resources.displayMetrics.density
        controller.onHover(event)
        return true
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(vm: AppViewModel, notebookId: String) {
    // per-notebook editor view model
    val app = LocalContext.current.applicationContext as com.nanote.android.NanoteApplication
    val editor: EditorViewModel = remember(notebookId) {
        EditorViewModel(app, notebookId)
    }
    val live = tr

    val settings by editor.settings.collectAsState()
    val vp by editor.vp.collectAsState()
    val pages by editor.pages.collectAsState()
    val revision by editor.revision.collectAsState()
    val tool by editor.tool.collectAsState()
    val toolStates by editor.toolStates.collectAsState()
    val selection by editor.selection.collectAsState()
    val hidden by editor.hiddenIds.collectAsState()
    val laser by editor.laserTrail.collectAsState()
    val activePageId by editor.activePageId.collectAsState()
    val nb by editor.notebook.collectAsState()

    var toolbarHidden by remember { mutableStateOf(false) }
    var showInputSheet by remember { mutableStateOf(false) }
    var showPagesDialog by remember { mutableStateOf(false) }
    var showAudio by remember { mutableStateOf(false) }
    var showTranslate by remember { mutableStateOf<String?>(null) }
    var showTextEditor by remember { mutableStateOf<Pair<PageRow, Pair<Double, Double>>?>(null) }
    var showShapes by remember { mutableStateOf(false) }
    var textSel by remember { mutableStateOf<TextSelState?>(null) }
    var busyMessage by remember { mutableStateOf<String?>(null) }

    var showImagePicker by remember { mutableStateOf(false) }
    var canvasW by remember { mutableStateOf(0) }
    var canvasH by remember { mutableStateOf(0) }

    val controller = remember(notebookId) {
        InputController(
            vm = editor,
            onTextPick = { page, x, y -> onPdfTextPick(editor, page, x, y) { sel -> textSel = sel } },
            onQuickExport = { showImagePicker = true },
            onToggleToolbar = { toolbarHidden = !toolbarHidden },
        )
    }

    // image insertion (web imageInsert.ts): gallery pick → blob store → ImageEl at view center
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        editor.viewModelLaunch {
            try {
                val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.readBytes()
                } ?: return@viewModelLaunch
                if (bytes.size > 20 * 1024 * 1024) return@viewModelLaunch // web: 20 MB cap
                var bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val raw = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
                    // downscale to <=1600 px long edge (web images.ts cap)
                    val long = maxOf(raw.width, raw.height)
                    if (long > 1600) {
                        val sc = 1600.0 / long
                        android.graphics.Bitmap.createScaledBitmap(raw, (raw.width * sc).toInt(), (raw.height * sc).toInt(), true)
                    } else raw
                } ?: return@viewModelLaunch
                val meta = editor.blobs.saveImageBytes(
                    com.nanote.android.data.blob.BlobStore.encodePng(bmp, 1600), bmp.width, bmp.height, "image.png",
                )
                val page = editor.activePage() ?: run { bmp.recycle(); return@viewModelLaunch }
                val pw = com.nanote.core.model.PageSizes.of(
                    editor.notebook.value?.pageSize ?: com.nanote.core.model.PageSizeId.A4P
                ).w
                val w = (pw * 0.5).coerceAtLeast(24.0) // web: Math.max(24, pageW * 0.5)
                val h = w * bmp.height / maxOf(1, bmp.width)
                // viewport center -> world -> ACTIVE page-local y (web imageInsert.ts:
                // the element must land where the user is looking, not off-page)
                val v = editor.vp.value
                val wx = (canvasW / 2 - v.tx) / v.scale
                val wy = (canvasH / 2 - v.ty) / v.scale
                val l = editor.layout()
                val idx = editor.pages.value.indexOfFirst { it.id == page.id }
                val top = if (idx >= 0) l.offsets[idx] else 0.0
                val el = com.nanote.core.model.ImageEl(
                    id = com.nanote.core.util.Uid.uid(),
                    x = wx - w / 2, y = wy - top - h / 2,
                    w = w, h = h, imageId = meta.id, rotation = 0.0, z = 0.0,
                )
                editor.ensureDoc(page.id)
                editor.addElements(page.id, listOf(el), "image")
                // web selects the fresh element so its handles appear immediately;
                // Android shows the selection action bar for it
                editor.setSelection(EditorViewModel.Selection(page.id, listOf(el.id)))
                bmp.recycle()
            } catch (e: Exception) {
            }
        }
    }
    LaunchedEffect(showImagePicker) {
        if (showImagePicker) { showImagePicker = false; imagePicker.launch("image/*") }
    }

    // flush saves on exit
    DisposableEffect(notebookId) {
        onDispose { editor.flushSaves() }
    }

    // decoded thumbnails for pages dialog + bg images
    val imageCache = remember { HashMap<String, Bitmap>() }
    fun bitmapFor(id: String): Bitmap? {
        imageCache[id]?.let { return it }
        return null
    }

    // preload visible page images in background
    LaunchedEffect(pages) {
        for (p in pages) {
            p.backgroundImageId?.let { bid ->
                if (!imageCache.containsKey(bid)) {
                    editor.blobs.bitmap(bid)?.let { imageCache[bid] = it }
                }
            }
            p.customTemplateImageId?.let { bid ->
                if (!imageCache.containsKey(bid)) {
                    editor.blobs.bitmap(bid)?.let { imageCache[bid] = it }
                }
            }
        }
        editor.bump()
    }
    // reload images referenced by elements on doc changes
    LaunchedEffect(revision, pages) {
        for (p in pages) {
            val doc = editor.docs[p.id] ?: continue
            for (el in doc.elements) {
                val id = when (el) {
                    is com.nanote.core.model.ImageEl -> el.imageId
                    else -> null
                }
                if (id != null && !imageCache.containsKey(id)) {
                    editor.blobs.bitmap(id)?.let { imageCache[id] = it; editor.bump() }
                }
            }
        }
    }

    val density = LocalContext.current.resources.displayMetrics.density

    Column(Modifier.fillMaxSize().background(if (editor.paperDark) Color(0xFF0E1622) else Color(0xFFE8EEF7))) {
        if (!toolbarHidden) {
            // ------------------------------------------------------ top bar
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { editor.flushSaves(); editor.saveVpNow(); vm.exitEditor() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                    }
                    Text(nb?.title ?: "", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 4.dp))
                    IconButton(onClick = { editor.undo() }, enabled = editor.canUndo) { Icon(Icons.Filled.Undo, null) }
                    IconButton(onClick = { editor.redo() }, enabled = editor.canRedo) { Icon(Icons.Filled.Redo, null) }
                    IconButton(onClick = { showPagesDialog = true }) { Icon(Icons.Filled.Layers, null) }
                    IconButton(onClick = { showTranslate = "" }) { Icon(Icons.Filled.Translate, null) }
                    IconButton(onClick = { showAudio = !showAudio }) { Icon(Icons.Filled.Mic, null) }
                    IconButton(onClick = { showInputSheet = true }) { Icon(Icons.Filled.Tune, null) }
                    IconButton(onClick = { showImagePicker = true }) { Icon(Icons.Filled.AddPhotoAlternate, null) }
                    ExportMenu(editor = editor, vm = vm)
                }
            }
        }

        Box(
            Modifier.weight(1f).fillMaxWidth()
                .onSizeChanged { canvasW = it.width; canvasH = it.height }
        ) {
            // ------------------------------------------------------ canvas (renders pages)
            Canvas(modifier = Modifier.fillMaxSize()) {
                revision // observe for invalidation
                val canvas: Canvas = drawContext.canvas.nativeCanvas
                canvas.drawColor(android.graphics.Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
                val layout = editor.layout()
                val w = 0.0
                canvas.save()
                canvas.translate(vp.tx.toFloat(), vp.ty.toFloat())
                canvas.scale(vp.scale.toFloat(), vp.scale.toFloat())
                for ((i, page) in pages.withIndex()) {
                    val top = layout.offsets[i].toFloat()
                    // cull
                    if (top * vp.scale + vp.ty > size.height || (top + page.height) * vp.scale + vp.ty < 0) continue
                    val doc = editor.docs[page.id] ?: com.nanote.core.model.PageDoc.empty()
                    canvas.save()
                    canvas.translate(0f, top)
                    PageRenderer.drawPage(
                        canvas, page, doc,
                        nb?.pageSize ?: com.nanote.core.model.PageSizeId.A4P,
                        settings,
                        bitmapFor = { id -> bitmapFor(id) },
                        hideIds = hidden,
                    )
                    canvas.restore()
                }
                // live stroke
                editor.liveStroke.value?.let { ls ->
                    val idx = pages.indexOfFirst { it.id == ls.pageId }
                    if (idx >= 0) {
                        PageRenderer.drawLiveStroke(
                            canvas, ls.pageId, ls, settings.pressureCurve,
                            0f, layout.offsets[idx].toFloat(),
                        )
                    }
                }
                // laser trail (world space)
                if (laser.isNotEmpty()) {
                    PageRenderer.drawLaser(canvas, laser, settings, android.os.SystemClock.elapsedRealtime(), 0f, 0f)
                }
                canvas.restore()
            }

            // ------------------------------------------------------ input surface (raw MotionEvents)
            AndroidView(
                factory = { ctx -> InkInputView(ctx, controller).apply { isFocusable = false } },
                modifier = Modifier.fillMaxSize(),
            )

            // ------------------------------------------------------ tool rail (left side, left-handed flips to right)
            ToolRail(
                editor = editor,
                leftHanded = settings.leftHanded,
                onShapes = { showShapes = true },
                onTextInput = { },
            )

            // ------------------------------------------------------ selection action bar
            selection?.let { sel ->
                SelectionActionBar(
                    editor = editor,
                    onClose = { editor.setSelection(null) },
                    onTranslate = { showTranslate = null },
                )
            }

            // active page indicator (filmstrip-lite)
            Surface(
                color = Color(0x9916233A),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
            ) {
                Text(
                    live.fmt(live.t("pages.pageN", "Page {n}", "صفحة {n}"), "n" to ((pages.indexOfFirst { it.id == activePageId } + 1).coerceAtLeast(1))) +
                        " / ${pages.size}",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }

    // ------------------------------------------------------ sheets & dialogs
    if (showInputSheet) {
        InputSettingsSheet(editor = editor, onDismiss = { showInputSheet = false })
    }
    if (showPagesDialog) {
        PagesDialog(
            editor = editor,
            onDismiss = { showPagesDialog = false },
            onOpenPage = { editor.setActivePage(it); showPagesDialog = false },
        )
    }
    if (showAudio) {
        AudioPanel(editor = editor, onDismiss = { showAudio = false })
    }
    showTranslate?.let { initial ->
        TranslatePopup(
            vm = vm,
            initial = initial,
            onDismiss = { showTranslate = null },
        )
    }
    showTextEditor?.let { (page, at) ->
        TextEditorDialog(
            editor = editor,
            page = page,
            at = at,
            onDismiss = { showTextEditor = null },
        )
    }
    if (showShapes) {
        ShapePicker(editor = editor, onDismiss = { showShapes = false })
    }
    textSel?.let { sel ->
        PdfTextToolbar(
            editor = editor,
            state = sel,
            onTranslate = { showTranslate = sel.text },
            onDismiss = { textSel = null },
        )
    }
    busyMessage?.let { msg ->
        AlertDialog(onDismissRequest = {}, confirmButton = {}, title = { Text(msg) })
    }
}

/** Paper darkness by the notebook background color. */
private val EditorViewModel.paperDark: Boolean
    get() = notebook.value?.let {
        val hex = it.backgroundHex
        val c = android.graphics.Color.parseColor(hex)
        val lum = (0.299 * ((c shr 16) and 0xFF) + 0.587 * ((c shr 8) and 0xFF) + 0.114 * (c and 0xFF)) / 255.0
        lum < 0.45
    } ?: false

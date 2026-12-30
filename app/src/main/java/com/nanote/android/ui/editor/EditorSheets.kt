package com.nanote.android.ui.editor

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nanote.android.ui.AppViewModel
import com.nanote.android.ui.i18n.tr
import com.nanote.core.model.C
import com.nanote.core.model.EditorTool
import com.nanote.core.model.EraserMode
import com.nanote.core.model.RecordingRow
import com.nanote.core.model.ShapeType
import com.nanote.core.model.ToolId
import com.nanote.core.translate.OfflineTranslate
import com.nanote.core.translate.TranslateEngines
import com.nanote.core.util.Uid
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.hypot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ==================================================================== tool rail
/** The tool rail (web ToolRail, left side by default, right for left-handed). */
@Composable
internal fun ToolRail(
    editor: EditorViewModel,
    leftHanded: Boolean,
    onShapes: () -> Unit,
    onTextInput: () -> Unit,
) {
    val tool by editor.tool.collectAsState()
    val settings by editor.settings.collectAsState()

    val tools = listOf(
        EditorTool.FOUNTAIN to Icons.Filled.Draw,
        EditorTool.HIGHLIGHTER to Icons.Filled.Gesture,
        EditorTool.LASER to Icons.Filled.ZoomOut,
        EditorTool.ERASER to Icons.Filled.Close,
        EditorTool.LASSO to Icons.Filled.Layers,
        EditorTool.TEXT to Icons.Filled.TextFields,
        EditorTool.SHAPE to Icons.Filled.PictureAsPdf,
        EditorTool.PAN to Icons.Filled.PanTool,
    )

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalArrangement = if (leftHanded) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                tools.forEach { (t, icon) ->
                    val sel = tool == t
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .clickable { editor.setTool(t) }
                            .padding(6.dp),
                    ) {
                        Icon(
                            icon, null,
                            tint = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                // finger-drawing toggle
                Box(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (settings.fingerDrawing) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable {
                            val cur = settings.fingerDrawing
                            editor.viewModelLaunch {
                                editor.settingsRepo.setSettings { it.copy(fingerDrawing = !cur) }
                            }
                        }
                        .padding(6.dp),
                ) {
                    Icon(
                        Icons.Filled.Draw, null,
                        tint = if (settings.fingerDrawing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                // ruler toggle
                val ruler by editor.rulerVisible.collectAsState()
                Box(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (ruler) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable { editor.rulerVisible.value = !ruler }
                        .padding(6.dp),
                ) {
                    Icon(
                        Icons.Filled.Straighten, null,
                        tint = if (ruler) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}


// ==================================================================== pen state popovers

@Composable
internal fun PenWidthColors(
    editor: EditorViewModel,
    toolId: ToolId,
    palette: List<String>,
    minW: Double,
    maxW: Double,
) {
    val toolStates by editor.toolStates.collectAsState()
    val st = toolStates[toolId] ?: com.nanote.core.model.ToolDefaults.DEFAULT_TOOL_STATES.getValue(toolId)
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                palette.forEach { hex ->
                    Box(
                        Modifier
                            .padding(end = 8.dp)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(android.graphics.Color.parseColor(hex)))
                            .clickable { editor.setToolState(toolId, st.copy(color = hex)) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (st.color == hex) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("${tr.t("common.size")}: ${"%.1f".format(st.width)}", fontSize = 12.sp)
            Slider(
                value = st.width.toFloat(),
                onValueChange = { editor.setToolState(toolId, st.copy(width = it.toDouble())) },
                valueRange = minW.toFloat()..maxW.toFloat(),
            )
        }
    }
}

// ==================================================================== input settings + PALM REJECTION STATUS CARD
@Composable
internal fun InputSettingsSheet(editor: EditorViewModel, onDismiss: () -> Unit) {
    val settings by editor.settings.collectAsState()
    val penTick = editor.revision.value // refresh handle
    val info = remember(penTick) { editor.penEngine.info() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr.t("input.penSettings", "Pen & input", "القلم والإدخال")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                // ---- the live palm rejection status card (web InputSettingsSheet)
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            if (info.detected) tr.t("input.pen.detected", "Pen detected", "تم اكتشاف قلم")
                            else tr.t("input.pen.none", "No pen yet", "لا قلم بعد"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                        if (info.detected) {
                            if (info.rateHz >= 60) {
                                Text("${info.rateHz} Hz", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                            }
                            Row(Modifier.padding(top = 6.dp)) {
                                Chip("Pressure", info.pressure)
                                Spacer(Modifier.width(6.dp))
                                Chip("Tilt", info.tilt)
                                Spacer(Modifier.width(6.dp))
                                Chip("Hover", info.hover)
                            }
                            if (info.pressure && info.ceil - info.floor < 0.88) {
                                Text(
                                    tr.fmt(
                                        tr.t("input.pen.calib", "Calibrated {lo}–{hi} → 0–1", "تمت المعايرة {lo}–{hi} ← 0–1"),
                                        "lo" to "%.2f".format(info.floor), "hi" to "%.2f".format(info.ceil),
                                    ),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                            Row(Modifier.padding(top = 6.dp)) {
                                BtnChip("Barrel", editor.penEngine.seenButtons and com.nanote.core.engine.PenEngine.BTN_BARREL != 0)
                                Spacer(Modifier.width(6.dp))
                                BtnChip("Barrel 2", editor.penEngine.seenButtons and com.nanote.core.engine.PenEngine.BTN_BARREL2 != 0)
                                Spacer(Modifier.width(6.dp))
                                BtnChip(tr.t("pens.spec.eraser", "Eraser", "ممحاة"), editor.penEngine.seenButtons and com.nanote.core.engine.PenEngine.BTN_ERASER != 0)
                            }
                        }
                        Text(
                            tr.t("tool.palmReject"),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))

                SettingSwitch(
                    label = tr.t("settings.fingerDrawing"),
                    hint = tr.t("settings.fingerDrawing.hint"),
                    checked = settings.fingerDrawing,
                ) { v -> editor.viewModelLaunch { editor.settingsRepo.setSettings { it.copy(fingerDrawing = v) } } }
                SettingSwitch(
                    label = tr.t("settings.stylusOnly"),
                    hint = tr.t("settings.stylusOnly.hint"),
                    checked = settings.stylusOnly,
                ) { v -> editor.viewModelLaunch { editor.settingsRepo.setSettings { it.copy(stylusOnly = v) } } }
                SettingSwitch(
                    label = tr.t("settings.leftHanded"),
                    hint = tr.t("settings.leftHanded.hint", "Moves tools to the right side.", "ينقل الأدوات إلى الجهة اليمنى."),
                    checked = settings.leftHanded,
                ) { v -> editor.viewModelLaunch { editor.settingsRepo.setSettings { it.copy(leftHanded = v) } } }

                // pressure curve
                Text(tr.t("settings.pressure") + ": ${"%.2f".format(settings.pressureCurve)}", fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                var pcLocal by remember { mutableStateOf(settings.pressureCurve.toFloat()) }
                Slider(
                    value = pcLocal,
                    onValueChange = { pcLocal = it },
                    onValueChangeFinished = {
                        val v = pcLocal
                        editor.viewModelLaunch { editor.settingsRepo.setSettings { s -> s.copy(pressureCurve = v.toDouble()) } }
                    },
                    valueRange = 0.4f..2.5f,
                )
                Row {
                    Text(tr.t("settings.pressure.firm"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    Text(tr.t("settings.pressure.soft"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr.t("common.done")) } },
    )
}

@Composable
private fun Chip(label: String, on: Boolean) {
    Surface(
        color = if (on) MaterialTheme.colorScheme.primary else Color.Transparent,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (on) Color.Transparent else MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            label,
            fontSize = 10.sp,
            color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun BtnChip(label: String, seen: Boolean) {
    Surface(
        color = if (seen) Color(0xFF22A06B) else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            label, fontSize = 10.sp,
            color = if (seen) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun SettingSwitch(label: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 13.sp)
            Text(hint, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

// ==================================================================== selection bar
@Composable
internal fun SelectionActionBar(editor: EditorViewModel, onClose: () -> Unit, onTranslate: () -> Unit) {
    val selection by editor.selection.collectAsState()
    val colors = listOf("#16233A", "#E5484D", "#1E6FF2", "#22A06B", "#FF9F1C", "#9333EA")
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth().padding(6.dp),
    ) {
        Column(Modifier.padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${selection?.ids?.size ?: 0} ${tr.t("library.selected", "selected", "محدد")}",
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { editor.duplicateSelection() }) { Icon(Icons.Filled.ContentCopy, null, Modifier.size(18.dp)) }
                IconButton(onClick = { editor.copySelection() }) { Icon(Icons.Filled.ContentCopy, null, Modifier.size(18.dp)) }
                IconButton(onClick = { editor.cutSelection() }) { Icon(Icons.Filled.ContentCut, null, Modifier.size(18.dp)) }
                IconButton(onClick = { editor.pasteClipboard() }) { Icon(Icons.Filled.ContentPaste, null, Modifier.size(18.dp)) }
                IconButton(onClick = { editor.deleteSelection(); onClose() }) { Icon(Icons.Filled.Delete, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error) }
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, null, Modifier.size(18.dp)) }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                colors.forEach { hex ->
                    Box(
                        Modifier
                            .padding(end = 6.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(android.graphics.Color.parseColor(hex)))
                            .clickable { editor.recolorSelection(hex) },
                    )
                }
            }
        }
    }
}

// ==================================================================== pages dialog
@Composable
internal fun PagesDialog(editor: EditorViewModel, onDismiss: () -> Unit, onOpenPage: (String) -> Unit) {
    val pages by editor.pages.collectAsState()
    val activeId by editor.activePageId.collectAsState()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr.t("pages.title", "Pages", "الصفحات")) },
        text = {
            Column {
                LazyVerticalGrid(columns = GridCells.Adaptive(90.dp), modifier = Modifier.height(320.dp)) {
                    items(pages, key = { it.id }) { p ->
                        val thumb by produceState<Bitmap?>(null, p.id, p.updatedAt) {
                            val doc = editor.docs[p.id]
                            if (doc == null) {
                                editor.ensureDoc(p.id)
                                value = null
                            } else {
                                val imgs = preloadPageImages(editor, p, doc)
                                value = PageRenderer.renderPageBitmap(
                                    p, doc, editor.notebook.value?.pageSize ?: com.nanote.core.model.PageSizeId.A4P,
                                    editor.settings.value, { id -> imgs[id] }, 0.16f,
                                )
                            }
                        }
                        Column(
                            Modifier
                                .padding(4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (p.id == activeId) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { onOpenPage(p.id) }
                                .padding(4.dp),
                        ) {
                            if (thumb != null) {
                                Image(thumb!!.asImageBitmap(), null, Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)))
                            } else {
                                Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
                                    Text("…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text("p${p.pageIndex + 1}", fontSize = 10.sp, modifier = Modifier.padding(start = 4.dp))
                            Row {
                                IconButton(onClick = { editor.duplicatePage(p.id) }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Filled.ContentCopy, null, Modifier.size(14.dp))
                                }
                                IconButton(onClick = { editor.deletePage(p.id) }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Filled.Delete, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
                TextButton(onClick = { editor.insertPageAfterActive() }) {
                    Icon(Icons.Filled.Add, null, Modifier.size(16.dp))
                    Text(" " + tr.t("pages.insertAfter", "Insert page", "إدراج صفحة"))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr.t("common.close")) } },
    )
}

// ==================================================================== shape picker
@Composable
internal fun ShapePicker(editor: EditorViewModel, onDismiss: () -> Unit) {
    val shapeState by editor.shapeState.collectAsState()
    val shapes = listOf(
        ShapeType.RECT, ShapeType.RRECT, ShapeType.ELLIPSE, ShapeType.TRIANGLE, ShapeType.STAR,
        ShapeType.HEXAGON, ShapeType.POLYGON, ShapeType.LINE, ShapeType.ARROW, ShapeType.DARROW, ShapeType.ARC,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr.t("tool.shape", "Shapes", "الأشكال")) },
        text = {
            Column {
                LazyVerticalGrid(columns = GridCells.Fixed(4), modifier = Modifier.height(200.dp)) {
                    items(shapes, key = { it.name }) { s ->
                        Box(
                            Modifier
                                .padding(4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (shapeState.type == s) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { editor.shapeState.value = shapeState.copy(type = s) }
                                .padding(12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(s.name.take(3), fontSize = 12.sp, color = if (shapeState.type == s) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr.t("tool.shape.filled", "Filled", "مملوء"), fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(checked = shapeState.filled, onCheckedChange = { editor.shapeState.value = shapeState.copy(filled = it) })
                }
                if (shapeState.type == ShapeType.POLYGON) {
                    Text("${tr.t("tool.shape.sides", "Sides", "أضلاع")}: ${shapeState.sides}", fontSize = 12.sp)
                    Slider(
                        value = shapeState.sides.toFloat(),
                        onValueChange = { editor.shapeState.value = shapeState.copy(sides = it.toInt().coerceIn(3, 12)) },
                        valueRange = 3f..12f,
                        steps = 8,
                    )
                }
                val colors = C.INK_PALETTE
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    colors.forEach { hex ->
                        Box(
                            Modifier
                                .padding(end = 6.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(android.graphics.Color.parseColor(hex)))
                                .clickable { editor.shapeState.value = shapeState.copy(color = hex, fillColor = hex) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                editor.setTool(EditorTool.SHAPE)
                onDismiss()
            }) { Text(tr.t("common.done")) }
        },
    )
}

// ==================================================================== text editor
@Composable
internal fun TextEditorDialog(
    editor: EditorViewModel,
    page: com.nanote.core.model.PageRow,
    at: Pair<Double, Double>,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf("") }
    var size by remember { mutableStateOf(editor.textDefaults.value.size) }
    var color by remember { mutableStateOf(editor.textDefaults.value.color) }
    var bold by remember { mutableStateOf(false) }
    var italic by remember { mutableStateOf(false) }
    var underline by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr.t("tool.text", "Text", "نص")) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr.t("common.size") + ": ${size.toInt()}", fontSize = 12.sp)
                    Slider(
                        value = size.toFloat(),
                        onValueChange = { size = it.toDouble() },
                        valueRange = 10f..120f,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row {
                    TextButton(onClick = { bold = !bold }) { Text(if (bold) "B✓" else "B", fontWeight = FontWeight.Bold) }
                    TextButton(onClick = { italic = !italic }) { Text(if (italic) "I✓" else "I", fontStyle = androidx.compose.ui.text.font.FontStyle.Italic) }
                    TextButton(onClick = { underline = !underline }) { Text(if (underline) "U✓" else "U") }
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                        C.INK_PALETTE.take(8).forEach { hex ->
                            Box(
                                Modifier
                                    .padding(start = 4.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color(android.graphics.Color.parseColor(hex)))
                                    .clickable { color = hex },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (text.isNotBlank()) {
                    val el = com.nanote.core.model.TextEl(
                        id = Uid.uid(),
                        x = at.first, y = at.second,
                        w = 300.0,
                        text = text.trim(),
                        fontId = editor.textDefaults.value.fontId,
                        size = size,
                        color = color,
                        bold = bold, italic = italic, underline = underline,
                        align = com.nanote.core.model.TextAlign.START,
                        z = 0.0,
                    )
                    editor.viewModelLaunch {
                        editor.ensureDoc(page.id)
                        editor.addElements(page.id, listOf(el), "text")
                    }
                }
                onDismiss()
            }) { Text(tr.t("common.save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr.t("common.cancel")) } },
    )
}

// ==================================================================== PDF text selection toolbar
internal data class TextSelState(
    val pageId: String,
    val rect: com.nanote.core.geometry.Geom.Box,
    val text: String,
)

@Composable
internal fun PdfTextToolbar(
    editor: EditorViewModel,
    state: TextSelState,
    onTranslate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val live = tr
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(state.text, fontSize = 14.sp) },
        text = {
            Column {
                Row {
                    TextButton(onClick = {
                        // highlight: yellow rect shape under the text
                        val r = state.rect
                        val el = com.nanote.core.model.ShapeEl(
                            id = Uid.uid(), shape = ShapeType.RECT,
                            x = r.x, y = r.y - 1, w = r.w, h = r.h + 2,
                            stroke = "#FFD84D", strokeWidth = 0.001,
                            fill = "#FFD84D59", z = 0.0,
                        )
                        editor.viewModelLaunch {
                            editor.ensureDoc(state.pageId)
                            editor.addElements(state.pageId, listOf(el), "highlight")
                        }
                        onDismiss()
                    }) { Text(tr.t("pdftext.highlight", "Highlighter", "تظليل")) }
                    TextButton(onClick = {
                        val r = state.rect
                        val el = com.nanote.core.model.ShapeEl(
                            id = Uid.uid(), shape = ShapeType.LINE,
                            x = r.x, y = r.y + r.h + 2, w = r.w, h = 0.0,
                            stroke = "#E5484D", strokeWidth = 2.5, fill = null, z = 0.0,
                        )
                        editor.viewModelLaunch {
                            editor.ensureDoc(state.pageId)
                            editor.addElements(state.pageId, listOf(el), "underline")
                        }
                        onDismiss()
                    }) { Text(tr.t("pdftext.underline", "Underline", "تسطير")) }
                }
                Row {
                    TextButton(onClick = onTranslate) { Text(tr.t("translate.title", "Translate", "ترجمة")) }
                    TextButton(onClick = {
                        val clipboard = editor.getApplication<com.nanote.android.NanoteApplication>()
                            .getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Nanote", state.text))
                        onDismiss()
                    }) { Text(tr.t("pdftext.copy", "Copy", "نسخ")) }
                    val ctx = LocalContext.current
                    TextButton(onClick = {
                        val target = editor.settings.value.aiService
                        val url = when (target) {
                            "gemini" -> "https://gemini.google.com/app?q=" + java.net.URLEncoder.encode(state.text.take(1200), "UTF-8")
                            "claude" -> "https://claude.ai/new?q=" + java.net.URLEncoder.encode(state.text.take(1200), "UTF-8")
                            else -> "https://chatgpt.com/?q=" + java.net.URLEncoder.encode(state.text.take(1200), "UTF-8")
                        }
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        onDismiss()
                    }) { Text("Ask AI") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr.t("common.close")) } },
    )
}

/** Long-press word pick on a PDF page (web textsel flow). */
internal fun onPdfTextPick(
    editor: EditorViewModel,
    page: com.nanote.core.model.PageRow,
    x: Double,
    y: Double,
    setState: (TextSelState?) -> Unit,
) {
    editor.viewModelLaunch {
        val nb = editor.notebook.value ?: return@viewModelLaunch
        val existing = editor.db.pageDao().pdfText(page.id)?.itemsJson
        val items: List<com.nanote.core.model.PdfTextItem> = if (existing != null) {
            kotlinx.serialization.json.Json.decodeFromString(
                kotlinx.serialization.builtins.ListSerializer(com.nanote.core.model.PdfTextItem.serializer()), existing)
        } else {
            val extracted = (editor.getApplication() as com.nanote.android.NanoteApplication)
                .pdf.extractPageText(nb, page.pageIndex) ?: emptyList()
            editor.db.pageDao().putPdfText(
                com.nanote.android.data.db.PdfTextEntity(
                    page.id,
                    kotlinx.serialization.json.Json.encodeToString(
                        kotlinx.serialization.builtins.ListSerializer(com.nanote.core.model.PdfTextItem.serializer()), extracted),
                    System.currentTimeMillis(),
                )
            )
            extracted
        }
        // word at point: items whose box contains (x, y)
        val hit = items.filter {
            x >= it.x - 2 && x <= it.x + it.w + 2 && y >= it.y - 2 && y <= it.y + it.h + 2
        }
        if (hit.isNotEmpty()) {
            val word = hit.joinToString("") { it.str }.trim()
            var bx0 = hit[0].x; var by0 = hit[0].y
            var bx1 = hit[0].x + hit[0].w; var by1 = hit[0].y + hit[0].h
            for (i in hit) {
                bx0 = minOf(bx0, i.x); by0 = minOf(by0, i.y)
                bx1 = maxOf(bx1, i.x + i.w); by1 = maxOf(by1, i.y + i.h)
            }
            val box = com.nanote.core.geometry.Geom.Box(bx0, by0, bx1 - bx0, by1 - by0)
            setState(TextSelState(page.id, box, word))
        }
    }
}

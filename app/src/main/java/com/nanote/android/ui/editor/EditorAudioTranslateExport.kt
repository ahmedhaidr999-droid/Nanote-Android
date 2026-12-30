package com.nanote.android.ui.editor

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nanote.android.ui.AppViewModel
import com.nanote.android.ui.i18n.tr
import com.nanote.core.model.RecordingRow
import com.nanote.core.translate.OfflineTranslate
import com.nanote.core.translate.TranslateEngines
import com.nanote.core.util.Uid
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ==================================================================== export menu
/** PNG / PDF page + notebook export & share (web EditorShell share menu). */
@Composable
internal fun ExportMenu(editor: EditorViewModel, vm: AppViewModel) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    val live = tr

    fun shareBytes(bytes: ByteArray, name: String, mime: String) {
        try {
            val out = File(ctx.cacheDir, "exports").apply { mkdirs() }
            val f = File(out, name)
            f.writeBytes(bytes)
            val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
            ctx.startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = mime
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    },
                    live.t("common.share"),
                )
            )
        } catch (e: Exception) {
        }
    }

    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.Share, null) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(live.t("export.png", "Export page PNG", "تصدير الصفحة PNG")) },
                onClick = {
                    open = false
                    val page = editor.activePage() ?: return@DropdownMenuItem
                    busy = live.t("export.png.building", "Rendering PNG…", "جارٍ إنشاء PNG…")
                    editor.viewModelLaunch {
                        try {
                            val doc = editor.ensureDoc(page.id)
                            val imgs = preloadPageImages(editor, page, doc)
                            val bmp = PageRenderer.renderPageBitmap(
                                page, doc,
                                editor.notebook.value?.pageSize ?: com.nanote.core.model.PageSizeId.A4P,
                                editor.settings.value,
                                { id -> imgs[id] },
                                2.0f,
                            )
                            val bos = ByteArrayOutputStream()
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, bos)
                            shareBytes(bos.toByteArray(), "nanote-p${page.pageIndex + 1}.png", "image/png")
                        } finally { busy = null }
                    }
                },
            )
            DropdownMenuItem(
                text = { Text(live.t("export.pdf.page", "Export page PDF", "تصدير الصفحة PDF")) },
                onClick = {
                    open = false
                    val page = editor.activePage() ?: return@DropdownMenuItem
                    busy = live.t("export.pdf.building", "Building PDF…", "جارٍ إنشاء PDF…")
                    editor.viewModelLaunch {
                        try {
                            val bytes = renderPagesPdf(editor, listOf(page))
                            shareBytes(bytes, "nanote-p${page.pageIndex + 1}.pdf", "application/pdf")
                        } finally { busy = null }
                    }
                },
            )
            DropdownMenuItem(
                text = { Text(live.t("export.pdf.notebook", "Export notebook PDF", "تصدير الدفتر PDF")) },
                onClick = {
                    open = false
                    busy = live.t("export.pdf.building", "Building PDF…", "جارٍ إنشاء PDF…")
                    editor.viewModelLaunch {
                        try {
                            val bytes = renderPagesPdf(editor, editor.pages.value)
                            shareBytes(bytes, "nanote.pdf", "application/pdf")
                        } finally { busy = null }
                    }
                },
            )
        }
    }
    busy?.let { b ->
        LaunchedEffect(b) { }
        Surface(color = Color(0x9916233A), shape = RoundedCornerShape(10.dp)) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(14.dp), color = Color.White, strokeWidth = 2.dp)
                Text("  $b", color = Color.White, fontSize = 12.sp)
            }
        }
    }
}

/** Flattened page(s) to PDF via android.graphics.pdf. */
internal suspend fun renderPagesPdf(editor: EditorViewModel, pages: List<com.nanote.core.model.PageRow>): ByteArray {
    val pdf = PdfDocument()
    for (p in pages) {
        val doc = editor.ensureDoc(p.id)
        val imgs = preloadPageImages(editor, p, doc)
        val bmp = PageRenderer.renderPageBitmap(
            p, doc,
            editor.notebook.value?.pageSize ?: com.nanote.core.model.PageSizeId.A4P,
            editor.settings.value,
            { id -> imgs[id] },
            1.5f,
        )
        val pageInfo = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, p.pageIndex + 1).create()
        val page = pdf.startPage(pageInfo)
        page.canvas.drawBitmap(bmp, 0f, 0f, null)
        pdf.finishPage(page)
        bmp.recycle()
    }
    val bos = ByteArrayOutputStream()
    pdf.writeTo(bos)
    pdf.close()
    return bos.toByteArray()
}

/** Preload every image the page references so renderPageBitmap gets a sync lookup. */
internal suspend fun preloadPageImages(
    editor: EditorViewModel,
    page: com.nanote.core.model.PageRow,
    doc: com.nanote.core.model.PageDoc,
): Map<String, Bitmap> {
    val ids = HashSet<String>()
    page.backgroundImageId?.let { ids.add(it) }
    page.customTemplateImageId?.let { ids.add(it) }
    for (el in doc.elements) if (el is com.nanote.core.model.ImageEl) ids.add(el.imageId)
    val out = HashMap<String, Bitmap>()
    for (id in ids) editor.blobs.bitmap(id)?.let { out[id] = it }
    return out
}

// ==================================================================== audio panel
@Composable
internal fun AudioPanel(editor: EditorViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val active = editor.activePage() ?: return
    val live = tr

    var recording by remember { mutableStateOf(false) }
    var recT0 by remember { mutableStateOf(0L) }
    var elapsed by remember { mutableStateOf(0L) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playingId by remember { mutableStateOf<String?>(null) }
    val recorder = remember { arrayOf<MediaRecorder?>(null) }

    // stop the recorder and commit the take — shared by the stop button and by
    // panel disposal (leaving the editor mid-recording must finalize the file,
    // like the web finalize-on-unload; otherwise the MediaRecorder native
    // instance leaks and the take is lost)
    fun stopAndCommit() {
        val mr = recorder[0] ?: return
        recorder[0] = null
        recording = false
        val dur = System.currentTimeMillis() - recT0
        val ar = editor.activeRecording.value ?: run { try { mr.stop() } catch (e: Exception) {}; mr.release(); return }
        editor.activeRecording.value = null
        try { mr.stop() } catch (e: Exception) {}
        mr.release()
        if (dur < 400) { File(ctx.filesDir, "blobs/${ar.first}").delete(); return }
        editor.viewModelLaunch {
            val f = File(ctx.filesDir, "blobs/${ar.first}")
            val row = RecordingRow(
                id = ar.first, pageId = active.id, notebookId = editor.notebook.value?.id ?: "",
                title = live.t("audio.newTake", "Take", "تسجيل") + " " + java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date(ar.second)),
                mimeType = "audio/mp4", durationMs = dur, sizeBytes = f.length(),
                createdAt = ar.second,
            )
            editor.db.recordingDao().upsert(com.nanote.android.data.db.RecordingEntity.from(row))
            editor.flushSaves() // persist sync map with the doc
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            player?.release()
            stopAndCommit()
        }
    }

    val recordings by produceState(emptyList<RecordingRow>(), active.id, recording) {
        value = editor.db.recordingDao().forPage(active.id).map { it.toRow() }
    }

    if (recording) {
        LaunchedEffect(recT0) {
            while (recording) {
                elapsed = System.currentTimeMillis() - recT0
                delay(250)
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!recording) onDismiss() },
        title = { Text(live.t("audio.title", "Audio notes", "ملاحظات صوتية")) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        if (!recording) {
                            // start recording (m4a/aac)
                            val recId = Uid.uid()
                            val file = File(ctx.filesDir, "blobs").apply { mkdirs() }
                            val out = File(file, recId)
                            val mr = MediaRecorder()
                            try {
                                mr.setAudioSource(MediaRecorder.AudioSource.MIC)
                                mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                                mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                                mr.setAudioEncodingBitRate(96_000)
                                mr.setAudioSamplingRate(44_100)
                                mr.setOutputFile(out.absolutePath)
                                mr.prepare()
                                mr.start()
                                recorder[0] = mr
                                recT0 = System.currentTimeMillis()
                                recording = true
                                editor.activeRecording.value = recId to recT0
                            } catch (e: Exception) {
                                mr.release()
                            }
                        } else {
                            stopAndCommit()
                        }
                    }) {
                        Icon(
                            if (recording) Icons.Filled.Pause else Icons.Filled.Mic,
                            null,
                            tint = if (recording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (recording) {
                        Text("%d:%02d".format(elapsed / 60000, (elapsed % 60000) / 1000), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                        Text("  ●", color = MaterialTheme.colorScheme.error)
                    } else {
                        Text(live.t("audio.record", "Record synced audio", "سجّل صوتًا متزامنًا"), fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.height(200.dp)) {
                    items(recordings, key = { it.id }) { rec ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                if (playingId == rec.id) {
                                    player?.release(); player = null; playingId = null
                                } else {
                                    player?.release()
                                    val f = File(ctx.filesDir, "blobs/${rec.id}")
                                    if (f.exists()) {
                                        val mp = MediaPlayer()
                                        mp.setDataSource(f.absolutePath)
                                        mp.prepare()
                                        mp.start()
                                        mp.setOnCompletionListener { mp2 -> mp2.release(); playingId = null; player = null }
                                        player = mp
                                        playingId = rec.id
                                    }
                                }
                            }) {
                                Icon(
                                    if (playingId == rec.id) Icons.Filled.Pause else Icons.Filled.PlayArrow, null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(rec.title, fontSize = 12.sp)
                                Text("${rec.durationMs / 1000}s · ${rec.sizeBytes / 1024}KB", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = {
                                editor.viewModelLaunch {
                                    editor.db.recordingDao().delete(rec.id)
                                    val f = File(ctx.filesDir, "blobs/${rec.id}")
                                    if (f.exists()) f.delete()
                                }
                            }) { Icon(Icons.Filled.Delete, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
                Text(live.t("audio.syncHint", "Strokes written while recording stay linked to the audio.", "الشرطات المكتوبة أثناء التسجيل تبقى مرتبطة بالصوت."), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(live.t("common.close")) } },
    )
}

// ==================================================================== translate popup
@Composable
internal fun TranslatePopup(vm: AppViewModel, initial: String, onDismiss: () -> Unit) {
    val live = tr
    var text by remember { mutableStateOf(initial) }
    var target by remember { mutableStateOf(vm.settings.value.translateTarget.ifEmpty { "auto" }) }
    var result by remember { mutableStateOf<String?>(null) }
    var via by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun resolveTarget(): String {
        if (target == "auto") return if (vm.settings.value.lang == com.nanote.core.model.Lang.AR) "en" else "ar"
        return target
    }

    fun run() {
        val input = text.trim()
        if (input.isEmpty()) return
        busy = true
        result = null
        vm.viewModelLaunch {
            val tgt = resolveTarget()
            val online = try {
                TranslateEngines.translateOnline(input, tgt, vm.settings.value.translateEngine)
            } catch (e: Exception) { null }
            val r = online ?: run {
                // offline fallback chain
                val packs = emptyList<OfflineTranslate.LangPack>()
                OfflineTranslate.translateWithPacks(input, tgt, packs)?.let {
                    OfflineTranslate.OfflineResult(it.translation, it.coverage, "offline")
                }
            }
            result = when (r) {
                is TranslateEngines.Result -> r.translation
                is OfflineTranslate.OfflineResult -> r.translation
                else -> null
            }
            via = when (r) {
                is TranslateEngines.Result -> r.via
                is OfflineTranslate.OfflineResult -> r.via
                else -> null
            }
            busy = false
        }
    }

    LaunchedEffect(initial) { if (initial.isNotBlank()) run() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(live.t("translate.title", "Translate", "ترجمة")) },
        text = {
            Column {
                OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().let { m -> m }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val langs = com.nanote.core.model.TranslateLangs.ALL
                    langs.take(6).forEach { l ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (target == l.code) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).let { it }.then(Modifier).let { it },
                            onClick = { target = l.code; if (text.isNotBlank()) run() },
                        ) {
                            Text(
                                l.nativeName, fontSize = 11.sp,
                                color = if (target == l.code) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (busy) {
                    CircularProgressIndicator(Modifier.size(20.dp))
                } else if (result != null) {
                    Text(result!!, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    via?.let {
                        Text(
                            when (it) {
                                "google" -> live.t("translate.viaGoogle", "via Google", "عبر Google")
                                "mymemory" -> live.t("translate.viaWeb", "via web engine", "عبر محرك ويب")
                                "offline" -> live.t("translate.viaOffline", "offline dictionary", "قاموس دون اتصال")
                                else -> live.t("translate.viaNanote", "via Nanote AI", "عبر نانوت AI")
                            },
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    live.t("translate.privacy", "Translated inside Nanote — you never left the page.", "تُترجم داخل نانوت — لم تغادر الصفحة."),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { run() }) { Text(live.t("common.apply")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(live.t("common.close")) } },
    )
}

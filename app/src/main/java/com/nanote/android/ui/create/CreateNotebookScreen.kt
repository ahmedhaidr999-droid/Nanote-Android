package com.nanote.android.ui.create

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nanote.android.ui.AppViewModel
import com.nanote.android.ui.UiView
import com.nanote.android.ui.i18n.tr
import com.nanote.android.ui.library.NotebookCover
import com.nanote.core.model.C
import com.nanote.core.model.Covers
import com.nanote.core.model.PageSizeId
import com.nanote.core.model.PageSizes
import com.nanote.core.model.TemplateId
import kotlinx.coroutines.launch

/** New-notebook flow (web CreateNotebookView): name, cover, template, size, paper. */
@Composable
fun CreateNotebookScreen(vm: AppViewModel, folderId: String?, tabId: String?) {
    val scope = rememberCoroutineScope()
    val live = tr

    var title by remember { mutableStateOf("") }
    var coverId by remember { mutableStateOf(Covers.DEFAULT) }
    var coverCustomId by remember { mutableStateOf<String?>(null) }
    var template by remember { mutableStateOf(TemplateId.RULED) }
    var pageSize by remember { mutableStateOf(PageSizeId.A4P) }
    var paperColor by remember { mutableStateOf("#FFFFFF") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val app = vm.getApplication<com.nanote.android.NanoteApplication>()
                    val bytes = app.contentResolver.openInputStream(uri)?.readBytes() ?: return@launch
                    val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    val meta = vm.blobs.saveImageBytes(bytes, opts.outWidth, opts.outHeight, "cover.jpg")
                    coverCustomId = meta.id
                    coverId = "custom"
                } catch (e: Exception) {
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.backOrLibrary() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
            Text(tr.t("library.newNotebook"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            // live preview
            NotebookCover(
                coverId = coverId, title = null, custom = null,
                modifier = Modifier.fillMaxWidth(0.42f).aspectRatio(0.75f).align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(16.dp))

            Text(tr.t("common.name"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = title, onValueChange = { title = it },
                placeholder = { Text(live.t("create.notebookName.default", "Untitled notebook", "دفتر بدون عنوان")) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(18.dp))

            Text(tr.t("create.cover", "Cover", "الغلاف"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                Covers.ALL.forEach { c ->
                    Box(
                        Modifier
                            .padding(end = 8.dp)
                            .size(48.dp)
                            .aspectRatio(0.75f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                androidx.compose.ui.graphics.Brush.linearGradient(
                                    c.colors.map { Color(android.graphics.Color.parseColor(it)) }
                                )
                            )
                            .border(
                                2.dp,
                                if (coverId == c.id) MaterialTheme.colorScheme.primary else Color.Transparent,
                                RoundedCornerShape(8.dp),
                            )
                            .clickable { coverId = c.id; coverCustomId = null },
                    )
                }
                Box(
                    Modifier
                        .padding(end = 8.dp)
                        .size(48.dp)
                        .aspectRatio(0.75f)
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                        .clickable { picker.launch("image/*") },
                    contentAlignment = Alignment.Center,
                ) { Text("＋", fontSize = 18.sp) }
            }
            Spacer(Modifier.height(18.dp))

            Text(tr.t("create.template", "Template", "القالب"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            val templates = listOf(
                TemplateId.BLANK, TemplateId.RULED, TemplateId.WIDERULED, TemplateId.GRID,
                TemplateId.DOTGRID, TemplateId.HANDWRITING, TemplateId.MUSIC, TemplateId.ISOMETRIC,
                TemplateId.DAILY, TemplateId.WEEKLY, TemplateId.MONTHLY,
            )
            LazyTemplateRow(templates, selected = template, onSelect = { template = it })
            Spacer(Modifier.height(18.dp))

            Text(tr.t("create.pageSize", "Page size", "حجم الصفحة"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                listOf(PageSizeId.A4P, PageSizeId.A4L, PageSizeId.LETTER, PageSizeId.INFINITE).forEach { ps ->
                    val size = PageSizes.of(ps)
                    Box(
                        Modifier
                            .padding(end = 8.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (pageSize == ps) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { pageSize = ps }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            if (ps == PageSizeId.INFINITE) live.t("create.size.infinite", "794 × ∞", "794 × ∞")
                            else "${size.w} × ${size.h}",
                            fontSize = 12.sp,
                            color = if (pageSize == ps) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))

            Text(tr.t("create.paperColor", "Paper color", "لون الورق"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                C.PAPER_COLORS.forEach { hex ->
                    Box(
                        Modifier
                            .padding(end = 8.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(android.graphics.Color.parseColor(hex)))
                            .border(2.dp, if (paperColor == hex) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
                            .clickable { paperColor = hex },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))

            Button(
                onClick = {
                    scope.launch {
                        val nb = vm.library.createNotebook(
                            com.nanote.android.data.repo.LibraryRepository.NewNotebookInput(
                                title = title.ifBlank { live.t("create.notebookName.default", "Untitled notebook", "دفتر بدون عنوان") },
                                folderId = folderId, tabId = tabId,
                                coverId = coverId, coverCustomId = coverCustomId,
                                template = template, pageSize = pageSize, backgroundHex = paperColor,
                            )
                        )
                        vm.settingsRepo.rememberSession(nb.id)
                        vm.backOrLibrary()
                        vm.navigate(UiView.Editor(nb.id))
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text(tr.t("common.create"), fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun LazyTemplateRow(templates: List<TemplateId>, selected: TemplateId, onSelect: (TemplateId) -> Unit) {
    val labels = mapOf(
        TemplateId.BLANK to ("blank" to "فارغ"),
        TemplateId.RULED to ("Ruled" to "مسطّر"),
        TemplateId.WIDERULED to ("Wide ruled" to "مسطّر عريض"),
        TemplateId.GRID to ("Grid" to "شبكة"),
        TemplateId.DOTGRID to ("Dot grid" to "نقاط"),
        TemplateId.HANDWRITING to ("Handwriting" to "إرشاد كتابة"),
        TemplateId.MUSIC to ("Music" to "نوتة"),
        TemplateId.ISOMETRIC to ("Isometric" to "متساوي"),
        TemplateId.DAILY to ("Daily" to "يومي"),
        TemplateId.WEEKLY to ("Weekly" to "أسبوعي"),
        TemplateId.MONTHLY to ("Monthly" to "شهري"),
    )
    Column {
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(4),
            modifier = Modifier.fillMaxWidth().height(200.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(templates, key = { it.name }) { t ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected == t) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { onSelect(t) }
                        .padding(8.dp),
                ) {
                    TemplatePreview(t)
                    Text(
                        labels[t]?.first ?: t.name,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Small paper preview of the template. */
@Composable
private fun TemplatePreview(t: TemplateId) {
    val bg = Color(0xFFFFFFFF)
    val line = Color(0x4D5A6B85)
    androidx.compose.foundation.Canvas(Modifier.size(44.dp, 56.dp).clip(RoundedCornerShape(4.dp)).background(bg)) {
        val w = size.width
        val h = size.height
        when (t) {
            TemplateId.RULED -> for (i in 1..7) drawLine(line, androidx.compose.ui.geometry.Offset(0f, i * h / 8), androidx.compose.ui.geometry.Offset(w, i * h / 8), 1f)
            TemplateId.WIDERULED -> for (i in 1..5) drawLine(line, androidx.compose.ui.geometry.Offset(0f, i * h / 6), androidx.compose.ui.geometry.Offset(w, i * h / 6), 1f)
            TemplateId.GRID -> {
                for (i in 1..4) drawLine(line, androidx.compose.ui.geometry.Offset(i * w / 5, 0f), androidx.compose.ui.geometry.Offset(i * w / 5, h), 1f)
                for (i in 1..5) drawLine(line, androidx.compose.ui.geometry.Offset(0f, i * h / 6), androidx.compose.ui.geometry.Offset(w, i * h / 6), 1f)
            }
            TemplateId.DOTGRID -> drawPoints(
                (1..4).flatMap { x -> (1..5).map { y -> androidx.compose.ui.geometry.Offset(x * w / 5, y * h / 6) } },
                androidx.compose.ui.graphics.PointMode.Points, line, 3f,
            )
            TemplateId.HANDWRITING -> for (i in 1..4) {
                drawLine(line, androidx.compose.ui.geometry.Offset(0f, i * h / 5), androidx.compose.ui.geometry.Offset(w, i * h / 5), 1f)
                drawLine(Color(0x331E6FF2), androidx.compose.ui.geometry.Offset(0f, i * h / 5 - h / 12), androidx.compose.ui.geometry.Offset(w, i * h / 5 - h / 12), 1f)
            }
            TemplateId.MUSIC -> for (i in 0 until 10) drawLine(line, androidx.compose.ui.geometry.Offset(0f, h / 5 + i * h / 22), androidx.compose.ui.geometry.Offset(w, h / 5 + i * h / 22), 1f)
            TemplateId.ISOMETRIC -> for (i in 0 until 6) {
                drawLine(line, androidx.compose.ui.geometry.Offset(i * w / 6, 0f), androidx.compose.ui.geometry.Offset(i * w / 6 + h / 3, h), 1f)
                drawLine(line, androidx.compose.ui.geometry.Offset(i * w / 6, 0f), androidx.compose.ui.geometry.Offset(i * w / 6 - h / 3, h), 1f)
            }
            TemplateId.DAILY, TemplateId.WEEKLY -> {
                drawLine(Color(0x331E6FF2), androidx.compose.ui.geometry.Offset(0f, h / 8), androidx.compose.ui.geometry.Offset(w, h / 8), 2f)
                for (i in 1..4) drawLine(line, androidx.compose.ui.geometry.Offset(w / 5, i * h / 5), androidx.compose.ui.geometry.Offset(w, i * h / 5), 1f)
            }
            TemplateId.MONTHLY -> for (i in 1..4) {
                drawLine(line, androidx.compose.ui.geometry.Offset(0f, i * h / 5), androidx.compose.ui.geometry.Offset(w, i * h / 5), 1f)
            }
            else -> {}
        }
    }
}

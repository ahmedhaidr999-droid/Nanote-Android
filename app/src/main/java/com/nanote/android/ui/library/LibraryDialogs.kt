package com.nanote.android.ui.library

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nanote.android.ui.AppViewModel
import com.nanote.android.ui.i18n.tr
import com.nanote.core.model.C
import com.nanote.core.model.LibraryPrefs

// ---------------------------------------------------------------- dialog state models
data class TabDialogState(val id: String?, val initialName: String = "", val initialEmoji: String = "📚", val initialColor: String = "#1E6FF2")
data class FolderDialogState(val id: String?, val parentId: String?, val tabId: String?, val initialName: String = "", val initialEmoji: String = "📁", val initialColor: String = "#1E6FF2")
enum class RenameKind { NOTEBOOK, FOLDER }
data class RenameDialogState(val kind: RenameKind, val id: String, val title: String)
data class ConfirmDialogState(val message: String, val onConfirm: () -> Unit)
data class MoveDialogState(val ids: List<String>)

// ---------------------------------------------------------------- shared pickers
@Composable
private fun EmojiPicker(selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        C.FOLDER_EMOJIS.forEach { e ->
            Box(
                Modifier
                    .padding(end = 6.dp)
                    .size(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected == e) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onSelect(e) },
                contentAlignment = Alignment.Center,
            ) {
                Text(e, fontSize = 18.sp)
            }
        }
    }
}

@Composable
private fun ColorPicker(selected: String, onSelect: (String) -> Unit, colors: List<String> = C.FOLDER_COLORS) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        colors.forEach { hex ->
            Box(
                Modifier
                    .padding(end = 8.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(android.graphics.Color.parseColor(hex)))
                    .clickable { onSelect(hex) },
                contentAlignment = Alignment.Center,
            ) {
                if (selected == hex) {
                    Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- tab dialog
@Composable
internal fun TabDialog(initial: TabDialogState, onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    var name by remember { mutableStateOf(initial.initialName) }
    var emoji by remember { mutableStateOf(initial.initialEmoji) }
    var color by remember { mutableStateOf(initial.initialColor) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr.t(if (initial.id == null) "library.newTab" else "library.renameTab")) },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(tr.t("common.name")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(14.dp))
                Text(tr.t("library.newFolder.emoji"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                EmojiPicker(emoji) { emoji = it }
                Spacer(Modifier.height(14.dp))
                ColorPicker(selected = color, onSelect = { color = it })
            }
        },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onSave(name, emoji, color) }) { Text(tr.t("common.save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr.t("common.cancel")) } },
    )
}

// ---------------------------------------------------------------- folder dialog
@Composable
internal fun FolderDialog(initial: FolderDialogState, onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    var name by remember { mutableStateOf(initial.initialName) }
    var emoji by remember { mutableStateOf(initial.initialEmoji) }
    var color by remember { mutableStateOf(initial.initialColor) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr.t(if (initial.id == null) "library.newFolder" else "library.renameFolder")) },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(tr.t("library.newFolder.name")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(14.dp))
                Text(tr.t("library.newFolder.emoji"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                EmojiPicker(emoji) { emoji = it }
                Spacer(Modifier.height(14.dp))
                ColorPicker(selected = color, onSelect = { color = it })
            }
        },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onSave(name, emoji, color) }) { Text(tr.t("common.create")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr.t("common.cancel")) } },
    )
}

// ---------------------------------------------------------------- rename dialog
@Composable
internal fun RenameDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr.t("common.rename")) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onSave(name) }) { Text(tr.t("common.save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr.t("common.cancel")) } },
    )
}

// ---------------------------------------------------------------- confirm dialog
@Composable
internal fun ConfirmDialog(state: ConfirmDialogState, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr.t("common.confirm")) },
        text = { Text(state.message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(tr.t("common.yes"), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr.t("common.no")) } },
    )
}

// ---------------------------------------------------------------- move dialog
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MoveDialog(vm: AppViewModel, state: MoveDialogState, onDismiss: () -> Unit, onMove: (folderId: String?, tabId: String?) -> Unit) {
    val tabs by vm.tabs.collectAsState()
    val folders by vm.folders.collectAsState()
    var drillFolder by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr.t("common.move")) },
        text = {
            Column {
                if (drillFolder == null) {
                    // tab roots
                    TextButton(onClick = { onMove(null, null) }) { Text(tr.t("library.tab.all") + " (" + tr.t("library.moveTo.tab") + ")") }
                    tabs.filter { it.deletedAt == null }.forEach { t ->
                        TextButton(onClick = { onMove(null, t.id) }) { Text("${t.emoji} ${t.name}") }
                    }
                } else {
                    TextButton(onClick = { onMove(drillFolder, null) }) { Text(tr.t("library.moveTo.here")) }
                }
                // folders in the current level
                val children = folders.filter {
                    it.deletedAt == null && it.parentId == drillFolder &&
                        it.id !in state.ids && it.id !in folders.filter { f -> f.id in state.ids }.flatMap { listOf(it.id) }
                }
                children.forEach { f ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { onMove(f.id, null) }, modifier = Modifier.weight(1f)) { Text("${f.emoji} ${f.name}") }
                        TextButton(onClick = { drillFolder = f.id }) { Text("→") }
                    }
                }
                if (drillFolder != null) {
                    val parent = folders.find { it.id == drillFolder }?.parentId
                    if (parent != null) TextButton(onClick = { drillFolder = parent }) { Text("←") }
                    else TextButton(onClick = { drillFolder = null }) { Text("←") }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr.t("common.cancel")) } },
    )
}

// ---------------------------------------------------------------- tag dialog
@Composable
internal fun TagDialog(vm: AppViewModel, notebookId: String, tags: List<com.nanote.core.model.TagRow>, onDismiss: () -> Unit) {
    val nb by produceNotebook(vm, notebookId)
    val live = tr
    var newTag by remember { mutableStateOf("") }
    var newColor by remember { mutableStateOf(C.TAG_COLORS.first()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr.t("library.tags")) },
        text = {
            Column {
                val checked = nb?.tagIds ?: emptyList()
                tags.forEach { t ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = t.id in checked, onClick = {
                            vm.viewModelLaunch {
                                val cur = (vm.library.notebook(notebookId)?.tagIds ?: emptyList())
                                vm.library.setNotebookTags(notebookId, if (t.id in cur) cur - t.id else cur + t.id)
                            }
                        })
                        Box(Modifier.size(12.dp).clip(CircleShape).background(Color(android.graphics.Color.parseColor(t.colorHex))))
                        Spacer(Modifier.width(8.dp))
                        Text(t.name, Modifier.weight(1f))
                        IconButton(onClick = {
                            vm.viewModelLaunch {
                                vm.library.deleteTag(t.id)
                            }
                        }) { Icon(Icons.Filled.Delete, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = newTag, onValueChange = { newTag = it }, modifier = Modifier.weight(1f), singleLine = true, label = { Text(tr.t("library.newTag", "New tag", "وسم جديد")) })
                    IconButton(onClick = {
                        if (newTag.isNotBlank()) {
                            vm.viewModelLaunch {
                                val tag = vm.library.createTag(newTag.trim(), newColor)
                                val cur = (vm.library.notebook(notebookId)?.tagIds ?: emptyList())
                                vm.library.setNotebookTags(notebookId, cur + tag.id)
                            }
                            newTag = ""
                        }
                    }) { Icon(Icons.Filled.Add, null) }
                }
                Spacer(Modifier.height(6.dp))
                ColorPicker(newColor, { newColor = it }, C.TAG_COLORS)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr.t("common.done")) } },
        dismissButton = {},
    )
}

@Composable
private fun produceNotebook(vm: AppViewModel, id: String): androidx.compose.runtime.State<com.nanote.core.model.NotebookRow?> {
    return androidx.compose.runtime.produceState<com.nanote.core.model.NotebookRow?>(null, vm, id) {
        value = vm.library.notebook(id)
    }
}

// ---------------------------------------------------------------- view settings sheet
@Composable
internal fun ViewSettingsSheet(prefs: LibraryPrefs, onPrefs: ((LibraryPrefs) -> LibraryPrefs) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr.t("library.viewSettings", "View settings", "إعدادات العرض")) },
        text = {
            Column {
                Text(tr.t("library.cardSize", "Card size", "حجم البطاقة") + ": ${prefs.cardSize}", fontSize = 13.sp)
                Slider(
                    value = prefs.cardSize.toFloat(),
                    onValueChange = { onPrefs { p -> p.copy(cardSize = it.toInt().coerceIn(140, 360)) } },
                    valueRange = 140f..360f,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr.t("library.autoColumns", "Auto columns", "أعمدة تلقائية"), fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(checked = prefs.autoColumns, onCheckedChange = { onPrefs { p -> p.copy(autoColumns = it) } })
                }
                if (!prefs.autoColumns) {
                    Text(tr.t("library.columns", "Columns", "الأعمدة") + ": ${prefs.columns}", fontSize = 13.sp)
                    Slider(
                        value = prefs.columns.toFloat(),
                        onValueChange = { onPrefs { p -> p.copy(columns = it.toInt().coerceIn(2, 10)) } },
                        valueRange = 2f..10f,
                        steps = 7,
                    )
                }
                Text(tr.t("library.spacing", "Spacing", "التباعد"), fontSize = 13.sp)
                Row {
                    listOf("compact", "cozy", "roomy").forEach { d ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (prefs.density == d) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.padding(end = 8.dp).clickable { onPrefs { p -> p.copy(density = d) } },
                        ) {
                            Text(d, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr.t("library.showDates", "Show dates", "إظهار التواريخ"), fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(checked = prefs.showDates, onCheckedChange = { onPrefs { p -> p.copy(showDates = it) } })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr.t("library.showInfo", "Show file info", "إظهار معلومات الملف"), fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(checked = prefs.showInfo, onCheckedChange = { onPrefs { p -> p.copy(showInfo = it) } })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr.t("common.done")) }
            TextButton(onClick = {
                onPrefs { LibraryPrefs() }
                onDismiss()
            }) { Text(tr.t("settings.reset", "Reset", "إعادة تعيين")) }
        },
    )
}

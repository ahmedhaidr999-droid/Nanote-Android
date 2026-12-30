package com.nanote.android.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nanote.android.ui.AppViewModel
import com.nanote.android.ui.i18n.tr

/** Trash manager (web TrashList): tabs / notebooks / folders with restore + purge. */
@Composable
internal fun TrashList(vm: AppViewModel, onBackToAll: () -> Unit) {
    var refresh by remember { mutableStateOf(0) }
    val data by produceState(Triple(emptyList<com.nanote.core.model.TabRow>(), emptyList<com.nanote.core.model.NotebookRow>(), emptyList<com.nanote.core.model.FolderRow>()), vm, refresh) {
        value = Triple(vm.library.trashedTabs(), vm.library.trashedNotebooks(), vm.library.trashedFolders())
    }
    val (tabs, notebooks, folders) = data
    val live = tr

    Column(Modifier.fillMaxSize()) {
        Text(
            tr.t("library.trashHint"),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        if (tabs.isEmpty() && notebooks.isEmpty() && folders.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(text = tr.t("library.empty.trash"))
            }
        } else LazyColumn {
            if (tabs.isNotEmpty()) {
                item { Section(tr.t("library.tabs")) }
                items(tabs, key = { "t-" + it.id }) { t ->
                    TrashRow(t.name, t.deletedAt,
                        onRestore = { vm.viewModelLaunch { vm.library.restoreTab(t.id) }; refresh++ },
                        onDelete = { vm.viewModelLaunch { vm.library.purgeTab(t.id) }; refresh++ },
                    )
                }
            }
            if (notebooks.isNotEmpty()) {
                item { Section(tr.t("library.notebooks", "Notebooks", "الدفاتر")) }
                items(notebooks, key = { "n-" + it.id }) { n ->
                    TrashRow(n.title, n.deletedAt,
                        onRestore = { vm.viewModelLaunch { vm.library.restoreNotebooks(listOf(n.id)) }; refresh++ },
                        onDelete = { vm.viewModelLaunch { vm.library.purgeNotebooks(listOf(n.id)) }; refresh++ },
                    )
                }
            }
            if (folders.isNotEmpty()) {
                item { Section(tr.t("library.folders")) }
                items(folders, key = { "f-" + it.id }) { f ->
                    TrashRow(f.name, f.deletedAt,
                        onRestore = { vm.viewModelLaunch { vm.library.restoreFolder(f.id) }; refresh++ },
                        onDelete = { vm.viewModelLaunch { vm.library.purgeFolder(f.id) }; refresh++ },
                    )
                }
            }
        }
    }
}

@Composable
private fun Section(label: String) {
    Text(
        label,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

@Composable
private fun TrashRow(name: String, deletedAt: Long?, onRestore: () -> Unit, onDelete: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, fontSize = 14.sp)
                Text(
                    deletedAt?.let { tr.fmtDate(it) } ?: "",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onRestore) { Text(tr.t("common.restore"), fontSize = 12.sp) }
            TextButton(onClick = onDelete) { Text(tr.t("common.deletePermanent"), fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    }
}

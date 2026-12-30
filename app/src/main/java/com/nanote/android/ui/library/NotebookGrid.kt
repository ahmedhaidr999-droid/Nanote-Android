package com.nanote.android.ui.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nanote.android.ui.AppViewModel
import com.nanote.android.ui.i18n.tr
import com.nanote.core.model.FolderRow
import com.nanote.core.model.LibraryPrefs
import com.nanote.core.model.LibraryViewMode
import com.nanote.core.model.NotebookRow

/** The library content: folders + notebooks in the active view mode. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NotebookGrid(
    vm: AppViewModel,
    notebooks: List<NotebookRow>,
    folders: List<FolderRow>,
    pageCounts: Map<String, Int>,
    prefs: LibraryPrefs,
    showDates: Boolean,
    onOpen: (String) -> Unit,
    onAction: (NotebookRow, NotebookAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selected by vm.selectedIds.collectAsState()
    val selecting = selected.isNotEmpty()
    val live = tr

    fun nbClick(nb: NotebookRow) {
        if (selecting) vm.toggleSelect(nb.id) else onOpen(nb.id)
    }

    fun nbLong(nb: NotebookRow) {
        vm.toggleSelect(nb.id)
    }

    val customIds = remember(customIdsKey(notebooks)) { notebooks.mapNotNull { it.coverCustomId }.toSet() }
    val customCovers by produceState(emptyMap<String, androidx.compose.ui.graphics.ImageBitmap>(), customIds, vm) {
        val m = HashMap<String, androidx.compose.ui.graphics.ImageBitmap>()
        for (id in customIds) {
            vm.blobs.bitmap(id, sampleSize = 2)?.let { m[id] = it.asImageBitmap() }
        }
        value = m
    }

    if (prefs.view == LibraryViewMode.GRID || prefs.view == LibraryViewMode.PREVIEW) {
        val cols = if (prefs.autoColumns) 2 else prefs.columns.coerceIn(2, 10)
        val gap = when (prefs.density) { "compact" -> 8; "roomy" -> 20; else -> 14 }
        LazyVerticalGrid(
            columns = GridCells.Fixed(cols),
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(gap.dp),
            verticalArrangement = Arrangement.spacedBy(gap.dp),
        ) {
            folders.forEach { f ->
                item(key = "folder-${f.id}") {
                    FolderCard(
                        folder = f,
                        notebookCount = notebooks.count { it.folderId == f.id },
                        subfolderCount = 0,
                        variant = "grid",
                        selected = f.id in selected,
                        selecting = selecting,
                        onOpen = { if (selecting) vm.toggleSelect(f.id) else vm.openFolder(f.id) },
                        onMenu = { },
                        onLongPress = { vm.toggleSelect(f.id) },
                    )
                }
            }
            items(
                count = notebooks.size,
                key = { i -> "nb-row-${notebooks[i].id}" },
            ) { i ->
                val nb = notebooks[i]
                NotebookCard(
                    nb = nb,
                    pageCount = pageCounts[nb.id],
                    isPdf = nb.pdfOriginalId != null,
                    selected = nb.id in selected,
                    selecting = selecting,
                    customCover = nb.coverCustomId?.let { customCovers[it] },
                    onOpen = { nbClick(nb) },
                    onToggleFavorite = { vm.viewModelLaunch { vm.library.toggleFavorite(nb.id) } },
                    onAction = { a -> onAction(nb, a) },
                    onLongPress = { nbLong(nb) },
                    showDate = showDates,
                )
            }
        }
    } else {
        val compact = prefs.view == LibraryViewMode.COMPACT
        LazyColumn(modifier = modifier.fillMaxSize()) {
            folders.forEach { f ->
                item(key = "folder-${f.id}") {
                    FolderCard(
                        folder = f,
                        notebookCount = notebooks.count { it.folderId == f.id },
                        subfolderCount = 0,
                        variant = if (compact) "compact" else "list",
                        selected = f.id in selected,
                        selecting = selecting,
                        onOpen = { if (selecting) vm.toggleSelect(f.id) else vm.openFolder(f.id) },
                        onMenu = { },
                        onLongPress = { vm.toggleSelect(f.id) },
                    )
                }
            }
            items(
                count = notebooks.size,
                key = { i -> "nb-list-${notebooks[i].id}" },
            ) { i ->
                val nb = notebooks[i]
                ListRow(
                    nb = nb,
                    pageCount = pageCounts[nb.id],
                    compact = compact,
                    selected = nb.id in selected,
                    selecting = selecting,
                    customCover = nb.coverCustomId?.let { customCovers[it] },
                    onOpen = { nbClick(nb) },
                    onToggleFavorite = { vm.viewModelLaunch { vm.library.toggleFavorite(nb.id) } },
                    onAction = { a -> onAction(nb, a) },
                    onLongPress = { nbLong(nb) },
                    showDate = showDates,
                )
            }
        }
    }

    if (selecting) {
        Box(Modifier.fillMaxWidth()) {
            SelectionBar(
                count = selected.size,
                allSelected = selected.containsAll(notebooks.map { it.id }),
                onSelectAll = { vm.toggleSelectMany(notebooks.map { it.id }) },
                onFavorite = {
                    vm.viewModelLaunch {
                        val fav = !notebooks.filter { it.id in selected }.all { it.isFavorite }
                        vm.library.setFavoriteBatch(selected.toList(), fav)
                        vm.clearSelection()
                    }
                },
                onMove = { vm.clearSelection() },
                onDelete = {
                    vm.viewModelLaunch {
                        val nbIds = selected.filter { id -> notebooks.any { it.id == id } }
                        vm.library.trashNotebooks(nbIds)
                        vm.clearSelection()
                        vm.showToast(live.t("library.deleted"), live.t("library.undo")) {
                            vm.viewModelLaunch { vm.library.restoreNotebooks(nbIds) }
                        }
                    }
                },
                onDone = { vm.clearSelection() },
            )
        }
    }
}

private fun customIdsKey(notebooks: List<NotebookRow>): Int = notebooks.size

/** List / compact list row (web NotebookListRow). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ListRow(
    nb: NotebookRow,
    pageCount: Int?,
    compact: Boolean,
    selected: Boolean,
    selecting: Boolean,
    customCover: androidx.compose.ui.graphics.ImageBitmap?,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAction: (NotebookAction) -> Unit,
    onLongPress: () -> Unit,
    showDate: Boolean,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onOpen, onLongClick = onLongPress)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selecting) {
            Text(if (selected) "●" else "○", fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
        }
        Box(
            Modifier.size(if (compact) 28.dp else 48.dp).clip(RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (customCover != null) {
                Image(bitmap = customCover, contentDescription = null, modifier = Modifier.fillMaxSize())
            } else {
                NotebookCover(coverId = nb.coverId, title = null, custom = null, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(nb.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (nb.pdfOriginalId != null) {
                    Spacer(Modifier.width(6.dp))
                    Surface(color = MaterialTheme.colorScheme.error, shape = RoundedCornerShape(4.dp)) {
                        Text("PDF", color = MaterialTheme.colorScheme.onError, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                    }
                }
            }
            if (!compact && showDate) {
                Text(
                    "${pageCount ?: 0} ${tr.t("library.pages")} · ${tr.fmtDate(nb.lastOpenedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                if (nb.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                null,
                Modifier.size(18.dp),
                tint = if (nb.isFavorite) androidx.compose.ui.graphics.Color(0xFFFF9F1C) else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        var menuOpen by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Filled.MoreVert, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            NotebookCardMenu(nb, expanded = menuOpen, onAction = onAction, onDismiss = { menuOpen = false })
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
}

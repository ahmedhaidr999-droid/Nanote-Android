package com.nanote.android.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nanote.android.ui.i18n.tr
import com.nanote.core.model.C
import com.nanote.core.model.LibraryPrefs
import com.nanote.core.model.LibrarySortDir
import com.nanote.core.model.LibrarySortKey
import com.nanote.core.model.LibraryTypeFilter
import com.nanote.core.model.LibraryViewMode
import com.nanote.core.model.NotebookRow
import com.nanote.core.model.TabRow
import com.nanote.core.model.TagRow

@Composable
internal fun HeaderTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Edge tab chip strip: virtual "All Notes" + tabs + new-tab chip. */
@Composable
internal fun TabChipRow(
    tabs: List<TabRow>,
    curTab: String?,
    notebooks: List<NotebookRow>,
    onOpen: (String?) -> Unit,
    onNew: () -> Unit,
    onMenu: (String) -> Unit,
) {
    val folderCount = mapOf<String, Int>() // unused here; kept for signature parity
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 2.dp),
    ) {
        TabChip(label = tr.t("library.tab.all"), emoji = "🗂", selected = curTab == null, count = notebooks.size, onClick = { onOpen(null) })
        for (t in tabs.filter { it.deletedAt == null }) {
            val count = notebooks.count { it.tabId == t.id }
            TabChip(label = t.name, emoji = t.emoji, selected = curTab == t.id, count = count, onClick = { onOpen(t.id) }, onLongPress = { onMenu(t.id) })
        }
        TabChip(label = tr.t("library.newTab"), emoji = "＋", selected = false, count = null, dashed = true, onClick = onNew)
    }
}

@Composable
private fun TabChip(
    label: String,
    emoji: String,
    selected: Boolean,
    count: Int?,
    dashed: Boolean = false,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        border = if (dashed) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
        modifier = Modifier
            .padding(end = 8.dp)
            .let { m ->
                if (onLongPress != null) {
                    m.combinedClickableCompat(onClick = onClick, onLongClick = onLongPress)
                } else m.clickable(onClick = onClick)
            },
    ) {
        Row(
            Modifier.padding(start = 10.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(emoji, fontSize = 13.sp)
            Spacer(Modifier.width(4.dp))
            Text(label, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (count != null) {
                Spacer(Modifier.width(6.dp))
                Text(
                    "$count",
                    fontSize = 11.sp,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** long-press helper for chips. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit, onLongClick: () -> Unit): Modifier =
    this.combinedClickable(onClick = onClick, onLongClick = onLongClick)

/** Library toolbar: view modes + sort + filter chips + view settings. */
@Composable
internal fun LibraryToolbar(
    prefs: LibraryPrefs,
    onPrefs: ((LibraryPrefs) -> LibraryPrefs) -> Unit,
    onViewSettings: () -> Unit,
    tags: List<TagRow>,
) {
    var sortOpen by remember { mutableStateOf(false) }

    Column {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // view mode segmented (4 modes)
            val modes = listOf(
                LibraryViewMode.GRID to Icons.Filled.GridView,
                LibraryViewMode.LIST to Icons.Filled.ViewList,
                LibraryViewMode.COMPACT to Icons.Filled.ViewList,
                LibraryViewMode.PREVIEW to Icons.Filled.GridView,
            )
            modes.forEachIndexed { i, (mode, icon) ->
                val sel = prefs.view == mode
                Box(
                    Modifier
                        .padding(end = 6.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                        .clickable {
                            onPrefs {
                                it.copy(view = mode, cardSize = if (mode == LibraryViewMode.PREVIEW && it.cardSize < 220) 260 else it.cardSize)
                            }
                        }
                        .padding(6.dp),
                ) {
                    Icon(
                        icon, null, Modifier.size(16.dp),
                        tint = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            // sort
            Box {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.clip(RoundedCornerShape(9.dp)).clickable { sortOpen = true },
                ) {
                    Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (prefs.sortDir == LibrarySortDir.ASC) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                    val keys = listOf(
                        LibrarySortKey.OPENED to "library.sort.recent",
                        LibrarySortKey.MODIFIED to "library.sort.modified",
                        LibrarySortKey.CREATED to "library.sort.created",
                        LibrarySortKey.TITLE to "library.sort.title",
                        LibrarySortKey.TYPE to "library.sort.type",
                        LibrarySortKey.PAGES to "library.sort.pages",
                    )
                    keys.forEach { (k, key) ->
                        DropdownMenuItem(
                            text = { Text(tr.t(key, key.removePrefix("library.sort.").replaceFirstChar { it.uppercase() }, k.name.lowercase())) },
                            trailingIcon = { if (prefs.sortKey == k) Icon(Icons.Filled.Check, null, Modifier.size(16.dp)) },
                            onClick = { onPrefs { it.copy(sortKey = k) }; },
                        )
                    }
                    DropdownMenuItem(
                        text = {
                            Text(tr.t("library.sortDir", "Ascending", "تصاعدي") + " / " + tr.t("library.sortDir2", "Descending", "تنازلي"))
                        },
                        onClick = {
                            onPrefs { it.copy(sortDir = if (it.sortDir == LibrarySortDir.ASC) LibrarySortDir.DESC else LibrarySortDir.ASC) }
                        },
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onViewSettings) {
                Icon(Icons.Filled.Tune, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // content filter chips
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            val filters = listOf(
                LibraryTypeFilter.ALL to "library.filter.all",
                LibraryTypeFilter.NOTES to "library.filter.notes",
                LibraryTypeFilter.PDF to "library.filter.pdf",
                LibraryTypeFilter.FAVORITES to "library.filter.favorites",
                LibraryTypeFilter.RECENT to "library.filter.recent",
                LibraryTypeFilter.STALE to "library.filter.stale",
            )
            filters.forEach { (f, key) ->
                val sel = prefs.filter == f
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (sel) MaterialTheme.colorScheme.primary else Color.Transparent,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.padding(end = 6.dp).clickable {
                        onPrefs { it.copy(filter = f) }
                    },
                ) {
                    Text(
                        tr.t(key, key.removePrefix("library.filter."), f.name.lowercase()),
                        fontSize = 12.sp,
                        color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

/** Breadcrumb: home chip › folder chain. */
@Composable
internal fun BreadcrumbBar(
    folderChain: List<com.nanote.core.model.FolderRow>,
    curTab: TabRow?,
    onHome: () -> Unit,
    onOpen: (String) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.clickable(onClick = onHome)) {
            Text(
                "${curTab?.emoji ?: "🗂"} ${curTab?.name ?: tr.t("library.tab.all")}",
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        folderChain.forEach { f ->
            Text("  ›  ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val last = f.id == folderChain.lastOrNull()?.id
            Text(
                "${f.emoji} ${f.name}",
                fontSize = 12.sp,
                fontWeight = if (last) FontWeight.SemiBold else FontWeight.Normal,
                modifier = if (last) Modifier else Modifier.clickable { onOpen(f.id) },
            )
        }
    }
}

/** Empty state block. */
@Composable
internal fun EmptyState(text: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Filled.NoteAdd) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        Spacer(Modifier.height(12.dp))
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
    }
}

/** FAB + speed dial menu (4 actions, web FabMenu). */
@Composable
internal fun FabMenu(
    expanded: Boolean,
    onToggle: () -> Unit,
    onNewNotebook: () -> Unit,
    onNewFolder: () -> Unit,
    onInfinity: () -> Unit,
    onImportPdf: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.End) {
        if (expanded) {
            FabItem(Icons.Filled.NoteAdd, tr.t("library.newNotebook"), onNewNotebook)
            FabItem(Icons.Filled.CreateNewFolder, tr.t("library.newFolder"), onNewFolder)
            FabItem(Icons.Filled.AllInclusive, tr.t("library.infinityPaper"), onInfinity)
            FabItem(Icons.Filled.InsertDriveFile, tr.t("library.importPdf"), onImportPdf)
            Spacer(Modifier.height(10.dp))
        }
        androidx.compose.material3.FloatingActionButton(onClick = onToggle) {
            Icon(if (expanded) Icons.Filled.Delete else Icons.Filled.Add, null)
        }
    }
}

@Composable
private fun FabItem(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.padding(bottom = 10.dp).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
            Text(label, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
        }
        Spacer(Modifier.width(10.dp))
        androidx.compose.material3.SmallFloatingActionButton(onClick = onClick) { Icon(icon, null) }
    }
}

/** Sticky selection bar (multi-select batch actions). */
@Composable
internal fun SelectionBar(
    count: Int,
    allSelected: Boolean,
    onSelectAll: () -> Unit,
    onFavorite: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr.fmt(tr.t("library.selected", "{count} selected", "تم تحديد {count}"), "count" to count),
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            TextButtonCompat(tr.t("library.select.selectAll", "Select all", "تحديد الكل"), onSelectAll, enabled = !allSelected)
            TextButtonCompat(tr.t("library.favorite"), onFavorite)
            TextButtonCompat(tr.t("common.move"), onMove)
            TextButtonCompat(tr.t("library.context.delete"), onDelete)
            IconButton(onClick = onDone) { Icon(Icons.Filled.Done, null) }
        }
    }
}

@Composable
private fun TextButtonCompat(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    Text(
        label,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    )
}

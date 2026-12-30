package com.nanote.android.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nanote.android.ui.AppViewModel
import com.nanote.android.ui.UiView
import com.nanote.android.ui.i18n.tr
import com.nanote.core.model.C
import com.nanote.core.model.LibraryPrefs
import com.nanote.core.model.LibrarySortKey
import com.nanote.core.model.LibraryTypeFilter
import com.nanote.core.model.LibraryViewMode
import com.nanote.core.model.NotebookRow
import com.nanote.core.model.PageSizeId
import com.nanote.core.model.Settings
import com.nanote.core.model.TemplateId
import com.nanote.core.model.ThemeMode
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(vm: AppViewModel) {
    val tabs by vm.tabs.collectAsState()
    val folders by vm.folders.collectAsState()
    val notebooks by vm.notebooks.collectAsState()
    val tags by vm.tags.collectAsState()
    val prefs by vm.libraryPrefs.collectAsState()
    val settings by vm.settings.collectAsState()
    val curTab by vm.curTab.collectAsState()
    val curFolder by vm.curFolder.collectAsState()
    val selected by vm.selectedIds.collectAsState()

    var headerTab by rememberSaveable { mutableStateOf("all") }  // all | favorites | trash
    var searchOpen by remember { mutableStateOf(false) }
    var fabOpen by remember { mutableStateOf(false) }
    var viewSettingsOpen by remember { mutableStateOf(false) }

    // dialogs
    var tabDialog by remember { mutableStateOf<TabDialogState?>(null) }
    var folderDialog by remember { mutableStateOf<FolderDialogState?>(null) }
    var renameDialog by remember { mutableStateOf<RenameDialogState?>(null) }
    var confirmDialog by remember { mutableStateOf<ConfirmDialogState?>(null) }
    var moveDialog by remember { mutableStateOf<MoveDialogState?>(null) }
    var tagDialogFor by remember { mutableStateOf<String?>(null) }
    var folderMenuFor by remember { mutableStateOf<String?>(null) }
    var tabMenuFor by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    val scope = rememberCoroutineScope()
    val live = tr   // capture the i18n helper during composition; safe to call from click handlers


    // page counts
    val pageCounts by produceState(emptyMap<String, Int>(), notebooks) {
        value = vm.library.pageCounts()
    }

    // content resolution ------------------------------------------------
    val liveFolders = folders.filter { it.deletedAt == null }
    val liveNotebooks = notebooks.filter { it.deletedAt == null }

    val ctxFolders: List<com.nanote.core.model.FolderRow> = when {
        curFolder != null -> liveFolders.filter { it.parentId == curFolder }
        curTab != null -> liveFolders.filter { it.parentId == null && it.tabId == curTab }
        else -> liveFolders.filter { it.parentId == null }
    }

    val ctxNotebooks: List<NotebookRow> = when {
        curFolder != null -> liveNotebooks.filter { it.folderId == curFolder }
        curTab != null -> liveNotebooks.filter { it.tabId == curTab && it.folderId == null }
        else -> liveNotebooks
    }

    fun isPdf(nb: NotebookRow) = nb.pdfOriginalId != null

    // filters ------------------------------------------------------------
    val now = System.currentTimeMillis()
    val week = 7L * 24 * 3600 * 1000
    val filtered: List<NotebookRow> = when (prefs.filter) {
        LibraryTypeFilter.ALL -> ctxNotebooks
        LibraryTypeFilter.NOTES -> ctxNotebooks.filter { !isPdf(it) }
        LibraryTypeFilter.PDF -> ctxNotebooks.filter { isPdf(it) }
        LibraryTypeFilter.FAVORITES -> ctxNotebooks.filter { it.isFavorite }
        LibraryTypeFilter.RECENT -> ctxNotebooks.filter { now - it.updatedAt < week }
        LibraryTypeFilter.STALE -> ctxNotebooks.filter { now - it.updatedAt > C.TRASH_RETENTION_MS }
    }

    val collator by produceState(Locale.getDefault()) { value = Locale.getDefault() }
    val sorted = remember(filtered, prefs.sortKey, prefs.sortDir) {
        val sign = if (prefs.sortDir == com.nanote.core.model.LibrarySortDir.ASC) 1 else -1
        val list = filtered.toMutableList()
        when (prefs.sortKey) {
            LibrarySortKey.OPENED -> list.sortBy { sign * it.lastOpenedAt }
            LibrarySortKey.MODIFIED -> list.sortBy { sign * it.updatedAt }
            LibrarySortKey.CREATED -> list.sortBy { sign * it.createdAt }
            LibrarySortKey.TITLE -> list.sortWith(compareBy { it.title.lowercase() })
            LibrarySortKey.TYPE -> list.sortWith(compareBy({ isPdf(it) }, { sign * it.lastOpenedAt }))
            LibrarySortKey.PAGES -> list.sortWith(compareBy({ (pageCounts[it.id] ?: 0) * sign }, { it.lastOpenedAt * -1 }))
        }
        if (prefs.sortKey == LibrarySortKey.TITLE && prefs.sortDir == com.nanote.core.model.LibrarySortDir.DESC) {
            list.reverse()
        }
        list
    }

    val sortedFolders = remember(ctxFolders, prefs.sortKey) {
        when (prefs.sortKey) {
            LibrarySortKey.CREATED -> ctxFolders.sortedBy { it.createdAt }
            LibrarySortKey.MODIFIED -> ctxFolders.sortedBy { it.updatedAt }
            else -> ctxFolders.sortedBy { it.name.lowercase() }
        }
    }

    fun openNotebook(id: String) {
        scope.launch { vm.settingsRepo.rememberSession(id) }
        vm.navigate(UiView.Editor(id))
    }

    fun handleNotebookAction(nb: NotebookRow, action: NotebookAction) {
        when (action) {
            NotebookAction.OPEN -> openNotebook(nb.id)
            NotebookAction.RENAME -> renameDialog = RenameDialogState(RenameKind.NOTEBOOK, nb.id, nb.title)
            NotebookAction.DUPLICATE -> scope.launch {
                vm.library.duplicateNotebook(nb.id, " — " + live.t("common.copySuffix", "copy", "نسخة"))
                vm.showToast(live.t("library.duplicated"))
            }
            NotebookAction.MOVE -> moveDialog = MoveDialogState(listOf(nb.id))
            NotebookAction.FAVORITE -> scope.launch { vm.library.toggleFavorite(nb.id) }
            NotebookAction.TAGS -> tagDialogFor = nb.id
            NotebookAction.EXPORT_PDF -> scope.launch { vm.showToast(live.t("export.pdf.building")) }
            NotebookAction.TRASH -> scope.launch {
                vm.library.trashNotebook(nb.id)
                vm.clearSelection()
                vm.showToast(live.t("library.deleted"), live.t("library.undo")) {
                    scope.launch { vm.library.restoreNotebooks(listOf(nb.id)) }
                }
            }
        }
    }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    vm.pdfImporter.importPdfAsNotebook(uri, curFolder, curTab) { done, total ->
                        importing = done to total
                    }.let { res ->
                        vm.clearSelection()
                        if (res.capped) vm.showToast(live.t("library.pdfImport.capped"))
                        if (res.failed > 0) vm.showToast("${res.failed} ${live.t("library.pdfImport.partial")}")
                        openNotebook(res.notebookId)
                    }
                } catch (e: Exception) {
                    vm.showToast(live.t("library.pdfImport.invalid"))
                } finally {
                    importing = null
                }
            }
        }
    }

    Scaffold(
        topBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
                // main header
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    com.nanote.android.ui.library.AppIcon(Modifier.size(30.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr.t("app.name"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Spacer(Modifier.weight(1f))
                    // header tabs
                    HeaderTab(tr.t("library.tab.all"), headerTab == "all" && !searchOpen) { headerTab = "all" }
                    HeaderTab(tr.t("library.tab.favorites"), headerTab == "favorites") { headerTab = "favorites" }
                    HeaderTab(tr.t("library.tab.trash"), headerTab == "trash") { headerTab = "trash" }
                    Spacer(Modifier.weight(0.4f))
                    IconButton(onClick = { searchOpen = true }) { Icon(Icons.Filled.Search, null) }
                    IconButton(onClick = {
                        val order = listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM)
                        val next = order[(order.indexOf(settings.theme) + 1) % 3]
                        vm.setSettings { it.copy(theme = next) }
                    }) {
                        Icon(
                            when (settings.theme) {
                                ThemeMode.LIGHT -> Icons.Filled.LightMode
                                ThemeMode.DARK -> Icons.Filled.DarkMode
                                ThemeMode.SYSTEM -> Icons.Filled.Monitor
                            }, null,
                        )
                    }
                    IconButton(onClick = {
                        vm.setSettings { it.copy(lang = if (it.lang == com.nanote.core.model.Lang.EN) com.nanote.core.model.Lang.AR else com.nanote.core.model.Lang.EN) }
                    }) {
                        Text(if (settings.lang == com.nanote.core.model.Lang.EN) "ع" else "EN", fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { vm.navigate(UiView.Settings) }) { Icon(Icons.Filled.Settings, null) }
                }

                // edge tab chips (hidden in favorites/trash headers)
                if (headerTab == "all" && !searchOpen) {
                    TabChipRow(
                        tabs = tabs,
                        curTab = curTab,
                        notebooks = liveNotebooks,
                        onOpen = { vm.openTab(it) },
                        onNew = { tabDialog = TabDialogState(null) },
                        onMenu = { tabMenuFor = it },
                    )
                }
            }
        },
        floatingActionButton = {
            if (headerTab == "all") {
                FabMenu(
                    expanded = fabOpen,
                    onToggle = { fabOpen = !fabOpen },
                    onNewNotebook = { fabOpen = false; vm.navigate(UiView.CreateNotebook(curFolder, curTab)) },
                    onNewFolder = { fabOpen = false; folderDialog = FolderDialogState(null, curFolder, curTab) },
                    onInfinity = {
                        fabOpen = false
                        scope.launch {
                            val base = live.t("library.infinityPaper")
                            val title = if (liveNotebooks.any { it.title == base }) "$base ${liveNotebooks.count { it.title.startsWith(base) } + 1}" else base
                            val nb = vm.library.createNotebook(
                                com.nanote.android.data.repo.LibraryRepository.NewNotebookInput(
                                    title = title, folderId = curFolder, tabId = curTab,
                                    coverId = "paper-white", template = TemplateId.DOTGRID,
                                    pageSize = PageSizeId.INFINITE, backgroundHex = "#FFFFFF",
                                )
                            )
                            vm.showToast(live.t("library.infinityPaper.created"))
                            openNotebook(nb.id)
                        }
                    },
                    onImportPdf = { fabOpen = false; pdfPicker.launch(arrayOf("application/pdf")) },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when {
                searchOpen -> SearchOverlay(vm, onClose = { searchOpen = false })
                headerTab == "trash" -> TrashList(vm, onBackToAll = { headerTab = "all" })
                headerTab == "favorites" -> {
                    val favs = liveNotebooks.filter { it.isFavorite }
                    if (favs.isEmpty()) {
                        EmptyState(text = tr.t("library.empty.favorites"), modifier = Modifier.weight(1f))
                    } else {
                        NotebookGrid(
                            vm = vm, notebooks = favs, folders = emptyList(),
                            pageCounts = pageCounts, prefs = prefs,
                            showDates = prefs.showDates,
                            onOpen = ::openNotebook,
                            onAction = { nb, action -> handleNotebookAction(nb, action) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                else -> {
                    LibraryToolbar(
                        prefs = prefs,
                        onPrefs = { patch -> vm.setLibraryPrefs(patch) },
                        onViewSettings = { viewSettingsOpen = true },
                        tags = tags,
                    )
                    if (curFolder != null) {
                        BreadcrumbBar(
                            folderChain = folderChainOf(folders, curFolder),
                            curTab = tabs.find { it.id == curTab },
                            onHome = { vm.openTab(curTab) },
                            onOpen = { vm.openFolder(it) },
                        )
                    }
                    val showFolders = prefs.filter == LibraryTypeFilter.ALL
                    val showEmpty = !showFolders && sortedFolders.isEmpty() && sorted.isEmpty()
                    if (showEmpty && ctxNotebooks.isEmpty() && ctxFolders.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            EmptyState(text = tr.t("library.empty.all"))
                        }
                    } else {
                        NotebookGrid(
                            vm = vm,
                            notebooks = sorted,
                            folders = if (showFolders) sortedFolders else emptyList(),
                            pageCounts = pageCounts,
                            prefs = prefs,
                            showDates = prefs.showDates,
                            onOpen = ::openNotebook,
                            onAction = { nb, action -> handleNotebookAction(nb, action) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    // toolbar overlays & dialogs
    if (importing != null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(tr.t("library.importing")) },
            text = {
                Column {
                    val (done, total) = importing!!
                    Text("${done} / ${total}")
                    LinearProgressIndicator(
                        progress = { if (total > 0) done.toFloat() / total else 0f },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {},
        )
    }

    tabDialog?.let { st ->
        TabDialog(
            initial = st,
            onDismiss = { tabDialog = null },
            onSave = { name, emoji, color ->
                tabDialog = null
                scope.launch {
                    if (st.id == null) vm.library.createTab(name, emoji, color)
                    else vm.library.updateTab(st.id!!, name, emoji, color)
                }
            },
        )
    }

    folderDialog?.let { st ->
        FolderDialog(
            initial = st,
            onDismiss = { folderDialog = null },
            onSave = { name, emoji, color ->
                folderDialog = null
                scope.launch {
                    if (st.id == null) vm.library.createFolder(name, st.parentId, st.tabId, emoji, color)
                    else vm.library.updateFolder(st.id!!, name, emoji, color)
                }
            },
        )
    }

    renameDialog?.let { st ->
        RenameDialog(
            initial = st.title,
            onDismiss = { renameDialog = null },
            onSave = { title ->
                renameDialog = null
                scope.launch {
                    if (st.kind == RenameKind.NOTEBOOK) vm.library.renameNotebook(st.id, title)
                    else vm.library.updateFolder(st.id, title, folders.find { it.id == st.id }?.emoji ?: "📁", folders.find { it.id == st.id }?.colorHex ?: "#1E6FF2")
                }
            },
        )
    }

    confirmDialog?.let { st ->
        ConfirmDialog(
            state = st,
            onDismiss = { confirmDialog = null },
            onConfirm = {
                confirmDialog = null
                st.onConfirm()
            },
        )
    }

    moveDialog?.let { st ->
        MoveDialog(
            vm = vm,
            state = st,
            onDismiss = { moveDialog = null },
            onMove = { folderId, tabId ->
                moveDialog = null
                scope.launch {
                    if (st.ids.size == 1) {
                        if (folderId == null && tabId != null) vm.library.moveNotebookToTab(st.ids[0], tabId)
                        else vm.library.moveNotebook(st.ids[0], folderId)
                    } else {
                        for (id in st.ids) {
                            if (folderId == null && tabId != null) vm.library.moveNotebookToTab(id, tabId)
                            else vm.library.moveNotebook(id, folderId)
                        }
                    }
                }
            },
        )
    }

    tagDialogFor?.let { nbId ->
        TagDialog(
            vm = vm,
            notebookId = nbId,
            tags = tags,
            onDismiss = { tagDialogFor = null },
        )
    }

    if (viewSettingsOpen) {
        ViewSettingsSheet(
            prefs = prefs,
            onPrefs = { vm.setLibraryPrefs(it) },
            onDismiss = { viewSettingsOpen = false },
        )
    }

    // toast
    val toast by vm.toast.collectAsState()
    LaunchedEffect(toast) {
        if (toast != null) {
            kotlinx.coroutines.delay(2600)
            vm.clearToast()
        }
    }
    toast?.let { t ->
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xE616233A),
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t.text, color = Color.White, modifier = Modifier.weight(1f))
                t.actionLabel?.let { label ->
                    TextButton(onClick = { t.action?.invoke(); vm.clearToast() }) {
                        Text(label, color = Color(0xFF6BA6FF), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun folderChainOf(
    folders: List<com.nanote.core.model.FolderRow>,
    curFolder: String?,
): List<com.nanote.core.model.FolderRow> {
    val map = folders.associateBy { it.id }
    val out = ArrayList<com.nanote.core.model.FolderRow>()
    var cur = curFolder
    var guard = 0
    while (cur != null && guard++ < 50) {
        val f = map[cur] ?: break
        out.add(f)
        cur = f.parentId
    }
    return out.reversed()
}

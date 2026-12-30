package com.nanote.android.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nanote.android.ui.AppViewModel
import com.nanote.android.ui.UiView
import com.nanote.android.ui.i18n.tr
import kotlinx.coroutines.delay

/** Full-screen search overlay (web SearchOverlay): titles, tabs, folders, tags, page text. */
@Composable
internal fun SearchOverlay(vm: AppViewModel, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val recent by vm.settingsRepo.recentSearches.collectAsState(initial = emptyList())
    val live = tr

    val results by produceState(null as com.nanote.android.data.repo.LibraryRepository.SearchResults?, query) {
        if (query.length >= 1) {
            delay(120) // debounce
            value = vm.library.search(query.trim())
            if (query.trim().length >= 2) vm.settingsRepo.pushRecentSearch(query.trim())
        } else value = null
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(tr.t("library.search.placeholder"), fontSize = 14.sp) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, null) }
                },
            )
        }

        if (query.isBlank() && recent.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp)) {
                recent.forEach { q ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.padding(end = 6.dp).clickable { query = q },
                    ) {
                        Text(q, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                }
                IconButton(onClick = { vm.viewModelLaunch { vm.settingsRepo.clearRecentSearches() } }) {
                    Icon(Icons.Filled.Delete, null, Modifier.height(20.dp).width(20.dp))
                }
            }
        }

        val r = results
        LazyColumn(Modifier.fillMaxSize()) {
            if (r != null) {
                if (r.tabs.isNotEmpty()) {
                    item { SectionLabel(tr.t("library.tabs")) }
                    items(r.tabs, key = { "t-" + it.id }) { t ->
                        SearchRow("${t.emoji} ${t.name}", tr.t("library.tabs")) {
                            vm.openTab(t.id)
                            onClose()
                        }
                    }
                }
                if (r.folders.isNotEmpty()) {
                    item { SectionLabel(tr.t("library.folders")) }
                    items(r.folders, key = { "f-" + it.id }) { f ->
                        SearchRow("${f.emoji} ${f.name}", tr.t("library.folders")) {
                            vm.openTab(f.tabId)
                            vm.openFolder(f.id)
                            onClose()
                        }
                    }
                }
                if (r.tags.isNotEmpty()) {
                    item { SectionLabel(tr.t("library.tags")) }
                    items(r.tags, key = { "g-" + it.id }) { t ->
                        SearchRow(t.name, tr.t("library.tags")) { }
                    }
                }
                if (r.notebooks.isNotEmpty()) {
                    item { SectionLabel(tr.t("library.notebooks", "Notebooks", "الدفاتر")) }
                    items(r.notebooks, key = { "n-" + it.id }) { nb ->
                        SearchRow(nb.title, null) {
                            vm.viewModelLaunch {
                                vm.settingsRepo.rememberSession(nb.id)
                                vm.navigate(UiView.Editor(nb.id))
                                onClose()
                            }
                        }
                    }
                }
                if (r.pageHits.isNotEmpty()) {
                    item { SectionLabel(tr.t("library.pages")) }
                    items(r.pageHits, key = { "p-" + it.page.id }) { hit ->
                        val pn = (hit.page.pageIndex + 1)
                        SearchRow(
                            hit.snippet,
                            "${hit.notebook?.title ?: ""} · " + tr.fmt(tr.t("pages.pageN", "Page {n}", "صفحة {n}"), "n" to pn),
                        ) {
                            val targetNb = hit.page.notebookId
                            vm.viewModelLaunch {
                                vm.settingsRepo.rememberSession(targetNb)
                                vm.navigate(UiView.Editor(targetNb))
                                onClose()
                            }
                        }
                    }
                }
                if (query.isNotBlank() && r.notebooks.isEmpty() && r.tabs.isEmpty() &&
                    r.folders.isEmpty() && r.tags.isEmpty() && r.pageHits.isEmpty()
                ) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(tr.t("library.search.noResults"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

@Composable
private fun SearchRow(title: String, sub: String?, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(title, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (sub != null) Text(sub, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

package com.nanote.android.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nanote.android.NanoteApplication
import com.nanote.core.model.FolderRow
import com.nanote.core.model.LibraryPrefs
import com.nanote.core.model.NotebookRow
import com.nanote.core.model.Settings
import com.nanote.core.model.TabRow
import com.nanote.core.model.TagRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** App navigation — port of the web View union + 20-deep back stack. */
sealed interface UiView {
    data object Boot : UiView
    data object Onboarding : UiView
    data object Library : UiView
    data class CreateNotebook(val folderId: String?, val tabId: String?) : UiView
    data class Editor(val notebookId: String) : UiView
    data object Settings : UiView
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val container = app as NanoteApplication

    val settingsRepo = container.settingsRepo
    val library = container.library
    val notebooksRepo = container.notebooks
    val backupRepo = container.backup
    val pdfImporter = container.pdf
    val blobs = container.blobs
    val db = container.db

    // ------------------------------------------------------------- state
    private val history = ArrayDeque<UiView>()

    private val _view = MutableStateFlow<UiView>(UiView.Boot)
    val view: StateFlow<UiView> = _view.asStateFlow()

    val settings: StateFlow<Settings> = settingsRepo.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, Settings())

    val libraryPrefs: StateFlow<LibraryPrefs> = settingsRepo.libraryPrefs
        .stateIn(viewModelScope, SharingStarted.Eagerly, LibraryPrefs())

    val tabs: StateFlow<List<TabRow>> = library.liveTabs()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val folders: StateFlow<List<FolderRow>> = library.liveFolders()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val notebooks: StateFlow<List<NotebookRow>> = library.liveNotebooks()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val tags: StateFlow<List<TagRow>> = library.liveTags()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // library browsing context (persisted as "lastNav")
    private val _curTab = MutableStateFlow<String?>(null)
    val curTab: StateFlow<String?> = _curTab.asStateFlow()

    private val _curFolder = MutableStateFlow<String?>(null)
    val curFolder: StateFlow<String?> = _curFolder.asStateFlow()

    // multi-selection
    private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedIds: StateFlow<Set<String>> = _selectedIds.asStateFlow()

    // toast messages
    data class Toast(val text: String, val actionLabel: String? = null, val action: (() -> Unit)? = null)
    private val _toast = MutableStateFlow<Toast?>(null)
    val toast: StateFlow<Toast?> = _toast.asStateFlow()

    fun showToast(text: String, actionLabel: String? = null, action: (() -> Unit)? = null) {
        _toast.value = Toast(text, actionLabel, action)
    }

    fun clearToast() {
        _toast.value = null
    }

    /** Launch a suspend block on the view model scope (safe from click handlers). */
    fun viewModelLaunch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    // ------------------------------------------------------------- boot
    fun boot() {
        viewModelScope.launch {
            library.purgeTrash()                       // 30-day retention
            val s = settings.value
            _view.value = if (!s.onboarded) UiView.Onboarding else UiView.Library
            // restore last library place
            settingsRepo.recallNav()?.let { nav ->
                _curTab.value = nav.tabId
                _curFolder.value = nav.folderId
            }
            // session restore: reopen the notebook that was open
            val sessionNb = settingsRepo.recallSession()
            if (s.onboarded && sessionNb != null && library.notebook(sessionNb) != null) {
                navigate(UiView.Editor(sessionNb))
            }
        }
    }

    // ------------------------------------------------------------- navigation
    fun navigate(v: UiView) {
        history.addLast(_view.value)
        if (history.size > 20) history.removeFirst()
        _view.value = v
    }

    fun goBack() {
        val prev = if (history.isEmpty()) UiView.Library else history.removeLast()
        _view.value = prev
    }

    fun backOrLibrary() {
        _view.value = UiView.Library
        history.clear()
    }

    fun exitEditor() {
        viewModelScope.launch { settingsRepo.clearSession() }
        backOrLibrary()
    }

    // ------------------------------------------------------------- settings
    fun setSettings(patch: (Settings) -> Settings) {
        viewModelScope.launch { settingsRepo.setSettings(patch) }
    }

    fun setLibraryPrefs(patch: (LibraryPrefs) -> LibraryPrefs) {
        viewModelScope.launch { settingsRepo.setLibraryPrefs(patch) }
    }

    // ------------------------------------------------------------- library nav
    fun openTab(tabId: String?) {
        _curTab.value = tabId
        _curFolder.value = null
        persistNav()
    }

    fun openFolder(folderId: String?) {
        _curFolder.value = folderId
        persistNav()
    }

    private fun persistNav() {
        viewModelScope.launch {
            settingsRepo.rememberNav(_curTab.value, _curFolder.value)
        }
    }

    // ------------------------------------------------------------- selection
    fun toggleSelect(id: String) {
        _selectedIds.value = _selectedIds.value.let { if (id in it) it - id else it + id }
    }

    fun toggleSelectMany(ids: Collection<String>) {
        _selectedIds.value = _selectedIds.value.let { sel ->
            if (ids.all { it in sel }) sel - ids.toSet() else sel + ids
        }
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            settingsRepo.setSettings { it.copy(onboarded = true) }
            seedWelcomeNotebook()
            _view.value = UiView.Library
            history.clear()
        }
    }

    /** Welcome notebook with a real programmatic ink sample (web sample.ts). */
    private suspend fun seedWelcomeNotebook() {
        val live = com.nanote.android.ui.i18n.T.Live(settings.value.lang)
        val nb = library.createNotebook(
            com.nanote.android.data.repo.LibraryRepository.NewNotebookInput(
                title = live.t("onb.welcome", "Welcome to Nanote", "مرحبًا بك في نانوت"),
                coverId = "nanote-blue",
                template = com.nanote.core.model.TemplateId.RULED,
                pageSize = com.nanote.core.model.PageSizeId.A4P,
            )
        )
        library.toggleFavorite(nb.id)
        val page = notebooksRepo.pagesOf(nb.id).firstOrNull() ?: return
        // a wave stroke drawn with the fountain pen
        val pts = ArrayList<com.nanote.core.model.InkPoint>()
        for (i in 0..80) {
            val x = 120.0 + i * 7.0
            val y = 420.0 + kotlin.math.sin(i * 0.18) * 46
            val p = 0.35 + 0.6 * kotlin.math.abs(kotlin.math.sin(i * 0.09))
            pts.add(com.nanote.core.model.InkPoint(x, y, p, i * 12L))
        }
        val stroke = com.nanote.core.model.StrokeEl(
            id = com.nanote.core.util.Uid.uid(),
            tool = com.nanote.core.model.ToolId.FOUNTAIN,
            color = "#1E6FF2", width = 5.0, points = pts, z = 1.0,
        )
        val base = notebooksRepo.loadDoc(page.id).doc
        notebooksRepo.saveDoc(page.id, base.copy(elements = base.elements + stroke))
        val text = com.nanote.core.model.TextEl(
            id = com.nanote.core.util.Uid.uid(),
            x = 120.0, y = 120.0, w = 500.0,
            text = live.t("onb.welcome.body", "Write with your stylus — your palm never leaves a mark.", "اكتب بقلمك — كف يدك لن يترك أثرًا."),
            fontId = "sans", size = 22.0, color = "#16233A",
            bold = true, italic = false, underline = false,
            align = com.nanote.core.model.TextAlign.START, z = 2.0,
        )
        val cur = notebooksRepo.loadDoc(page.id).doc
        notebooksRepo.saveDoc(page.id, cur.copy(elements = cur.elements + text))
    }
}

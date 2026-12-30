package com.nanote.android.data.repo

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nanote.core.model.LibraryPrefs
import com.nanote.core.model.Settings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "nanote_settings")

/**
 * Settings + prefs + "reading memory" persistence — the web app's
 * IDB meta store + localStorage mirrors, ported to DataStore.
 */
class SettingsRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val settingsKey = stringPreferencesKey("settings")
    private val libraryPrefsKey = stringPreferencesKey("libraryPrefs")
    private val sessionKey = stringPreferencesKey("session")
    private val lastPagePrefix = "lastPage."
    private val lastNavKey = stringPreferencesKey("lastNav")
    private val recentSearchesKey = stringPreferencesKey("recentSearches")
    private val splitPrefsKey = stringPreferencesKey("splitPrefs")

    // ------------------------------------------------------------ settings
    val settings: Flow<Settings> = context.dataStore.data.map { p ->
        runCatching {
            p[settingsKey]?.let { json.decodeFromString(Settings.serializer(), it) } ?: Settings()
        }.getOrDefault(Settings())
    }

    suspend fun setSettings(patch: (Settings) -> Settings) {
        val cur = settings.first()
        val next = patch(cur)
        context.dataStore.edit { p ->
            p[settingsKey] = json.encodeToString(Settings.serializer(), next)
        }
    }

    // ------------------------------------------------------------ library prefs
    val libraryPrefs: Flow<LibraryPrefs> = context.dataStore.data.map { p ->
        runCatching {
            p[libraryPrefsKey]?.let { json.decodeFromString(LibraryPrefs.serializer(), it) } ?: LibraryPrefs()
        }.getOrDefault(LibraryPrefs())
    }

    suspend fun setLibraryPrefs(patch: (LibraryPrefs) -> LibraryPrefs) {
        val cur = libraryPrefs.first()
        context.dataStore.edit { p ->
            p[libraryPrefsKey] = json.encodeToString(LibraryPrefs.serializer(), patch(cur))
        }
    }

    // ------------------------------------------------------------ reading memory (pagemem.ts)
    @kotlinx.serialization.Serializable
    data class NavMemory(val tabId: String?, val folderId: String?)

    suspend fun rememberSession(notebookId: String) =
        context.dataStore.edit { it[sessionKey] = notebookId }

    suspend fun clearSession() = context.dataStore.edit { it.remove(sessionKey) }

    suspend fun recallSession(): String? =
        context.dataStore.data.first()[sessionKey]

    suspend fun rememberPage(notebookId: String, pageId: String) =
        context.dataStore.edit { it[stringPreferencesKey(lastPagePrefix + notebookId)] = pageId }

    suspend fun recallPage(notebookId: String): String? =
        context.dataStore.data.first()[stringPreferencesKey(lastPagePrefix + notebookId)]

    suspend fun rememberNav(tabId: String?, folderId: String?) =
        context.dataStore.edit { it[lastNavKey] = json.encodeToString(
            NavMemory.serializer(), NavMemory(tabId, folderId)) }

    suspend fun recallNav(): NavMemory? =
        context.dataStore.data.first()[lastNavKey]?.let {
            runCatching { json.decodeFromString(NavMemory.serializer(), it) }.getOrNull()
        }

    // ------------------------------------------------------------ recent searches
    val recentSearches: Flow<List<String>> = context.dataStore.data.map { p ->
        p[recentSearchesKey]?.split("\u0001")?.filter { it.isNotBlank() }?.take(6) ?: emptyList()
    }

    suspend fun pushRecentSearch(q: String) {
        if (q.length < 2) return
        context.dataStore.edit { p ->
            val cur = (p[recentSearchesKey]?.split("\u0001") ?: emptyList())
                .filter { it.isNotBlank() }
                .filterNot { it.equals(q, ignoreCase = true) }
            val next = (listOf(q) + cur).take(6)
            p[recentSearchesKey] = next.joinToString("\u0001")
        }
    }

    suspend fun clearRecentSearches() =
        context.dataStore.edit { it.remove(recentSearchesKey) }

    // ------------------------------------------------------------ split prefs
    @kotlinx.serialization.Serializable
    data class SplitPrefs(val orientation: String = "vertical", val ratio: Float = 0.5f)

    suspend fun saveSplitPrefs(orientation: String, ratio: Float) =
        context.dataStore.edit {
            it[splitPrefsKey] = json.encodeToString(SplitPrefs.serializer(), SplitPrefs(orientation, ratio.coerceIn(0.2f, 0.8f)))
        }

    suspend fun loadSplitPrefs(): SplitPrefs =
        context.dataStore.data.first()[splitPrefsKey]?.let {
            runCatching { json.decodeFromString(SplitPrefs.serializer(), it) }.getOrNull()
        } ?: SplitPrefs()
}

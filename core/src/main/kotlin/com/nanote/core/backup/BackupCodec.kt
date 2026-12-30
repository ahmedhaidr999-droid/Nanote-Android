package com.nanote.core.backup

import com.nanote.core.BuildInfo
import com.nanote.core.model.FolderRow
import com.nanote.core.model.ImageMeta
import com.nanote.core.model.NotebookRow
import com.nanote.core.model.PageRow
import com.nanote.core.model.RecordingRow
import com.nanote.core.model.Settings
import com.nanote.core.model.TabRow
import com.nanote.core.model.TagRow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.Base64

private fun JsonElement?.jsonObjectOrNull(): JsonObject? = this as? JsonObject
private fun JsonElement?.jsonPrimitiveOrNull(): JsonPrimitive? = this as? JsonPrimitive

/**
 * `.nanote` backup format — byte/schema-compatible with the web app's backup.ts.
 * Single JSON file (MIME application/x-nanote), all binary payloads base64-embedded.
 */
object BackupCodec {

    const val MAGIC = "NANOTE-BACKUP"
    const val BACKUP_VERSION = 1

    /** Domain-level backup payload (blobs as byte arrays; codec converts to/from base64). */
    data class Backup(
        val exportedAt: String,
        val folders: List<FolderRow>,
        val tabs: List<TabRow>,
        val notebooks: List<NotebookRow>,
        val pages: List<PageRow>,
        val tags: List<TagRow>,
        val docs: Map<String, ByteArray>,
        val images: List<BackupImage>,
        val recordings: List<RecordingRow>,
        val audio: Map<String, ByteArray>,
        val settings: BackupSettings?,
    )

    data class BackupImage(
        val id: String,
        val w: Int,
        val h: Int,
        val name: String,
        val createdAt: Long,
        val data: ByteArray,
    )

    @Serializable
    data class BackupSettings(
        val defaultView: String,
        val pressureCurve: Double,
    )

    @Serializable
    private data class ImageJson(
        val id: String,
        val w: Int,
        val h: Int,
        val name: String,
        val createdAt: Long,
        val data: String,
    )

    @Serializable
    private data class BackupFile(
        val magic: String,
        val version: Int,
        val exportedAt: String,
        val app: String,
        val folders: List<FolderRow> = emptyList(),
        val tabs: List<TabRow> = emptyList(),
        val notebooks: List<NotebookRow> = emptyList(),
        val pages: List<PageRow> = emptyList(),
        val tags: List<TagRow> = emptyList(),
        val docs: Map<String, String> = emptyMap(),
        val images: List<ImageJson> = emptyList(),
        val recordings: List<RecordingRow> = emptyList(),
        val audio: Map<String, String> = emptyMap(),
        val settings: BackupSettings? = null,
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        isLenient = true
    }

    fun encode(b: Backup): String {
        val file = BackupFile(
            magic = MAGIC,
            version = BACKUP_VERSION,
            exportedAt = b.exportedAt,
            app = "${BuildInfo.APP_NAME} ${BuildInfo.APP_VERSION}",
            folders = b.folders,
            tabs = b.tabs,
            notebooks = b.notebooks,
            pages = b.pages,
            tags = b.tags,
            docs = b.docs.mapValues { Base64.getEncoder().encodeToString(it.value) },
            images = b.images.map {
                ImageJson(it.id, it.w, it.h, it.name, it.createdAt, Base64.getEncoder().encodeToString(it.data))
            },
            recordings = b.recordings,
            audio = b.audio.mapValues { Base64.getEncoder().encodeToString(it.value) },
            settings = b.settings,
        )
        return json.encodeToString(BackupFile.serializer(), file)
    }

    sealed class RestoreError(message: String) : Exception(message) {
        object Invalid : RestoreError("invalid")
        object Version : RestoreError("version")
        object Corrupt : RestoreError("corrupt")
    }

    fun decode(text: String): Backup {
        // validate magic + version BEFORE strict deserialization (web order)
        val root = try {
            json.parseToJsonElement(text).jsonObjectOrNull()
        } catch (e: Exception) {
            throw RestoreError.Invalid
        } ?: throw RestoreError.Invalid
        val magicField = root["magic"]?.jsonPrimitiveOrNull()?.content ?: throw RestoreError.Invalid
        if (magicField != MAGIC) throw RestoreError.Invalid
        val versionField = root["version"]
        val version = (versionField?.jsonPrimitiveOrNull()?.content?.toIntOrNull()) ?: throw RestoreError.Invalid
        if (version > BACKUP_VERSION) throw RestoreError.Version

        val file = try {
            json.decodeFromJsonElement(BackupFile.serializer(), root)
        } catch (e: Exception) {
            throw RestoreError.Invalid
        }
        return Backup(
            exportedAt = file.exportedAt,
            folders = file.folders,
            tabs = file.tabs,
            notebooks = file.notebooks,
            pages = file.pages,
            tags = file.tags,
            docs = file.docs.mapValues {
                try { Base64.getDecoder().decode(it.value) } catch (e: IllegalArgumentException) { throw RestoreError.Corrupt }
            },
            images = file.images.map {
                try {
                    BackupImage(it.id, it.w, it.h, it.name, it.createdAt, Base64.getDecoder().decode(it.data))
                } catch (e: IllegalArgumentException) { throw RestoreError.Corrupt }
            },
            recordings = file.recordings,
            audio = file.audio.mapValues {
                try { Base64.getDecoder().decode(it.value) } catch (e: IllegalArgumentException) { throw RestoreError.Corrupt }
            },
            settings = file.settings,
        )
    }

    fun settingsSnippet(settings: Settings): BackupSettings =
        BackupSettings(settings.defaultView, settings.pressureCurve)
}

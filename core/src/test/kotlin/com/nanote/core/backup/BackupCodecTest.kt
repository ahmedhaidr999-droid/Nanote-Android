package com.nanote.core.backup

import com.nanote.core.model.FolderRow
import com.nanote.core.model.NotebookRow
import com.nanote.core.model.PageRow
import com.nanote.core.model.RecordingRow
import com.nanote.core.model.Settings
import com.nanote.core.model.TabRow
import com.nanote.core.model.TagRow
import com.nanote.core.model.TemplateId
import com.nanote.core.model.PageSizeId
import com.nanote.core.codec.NinkCodec
import com.nanote.core.model.InkPoint
import com.nanote.core.model.StrokeEl
import com.nanote.core.model.ToolId
import com.nanote.core.model.PageDoc
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    private fun sample(): BackupCodec.Backup {
        val now = 1700000000000L
        val docBytes = NinkCodec.encode(
            PageDoc(
                elements = listOf(
                    StrokeEl(
                        id = "s1", tool = ToolId.FOUNTAIN, color = "#1E6FF2", width = 4.0, z = 1.0,
                        points = listOf(InkPoint(1.0, 2.0, 0.5, 0), InkPoint(3.0, 4.0, 0.5, 10)),
                    )
                )
            )
        )
        return BackupCodec.Backup(
            exportedAt = "2026-12-30T00:00:00.000Z",
            tabs = listOf(TabRow("tab1", "College", "#1E6FF2", "📚", now, now)),
            folders = listOf(FolderRow("f1", "Lectures", null, "tab1", "#22A06B", "📘", now, now)),
            notebooks = listOf(
                NotebookRow(
                    id = "nb1", folderId = "f1", tabId = "tab1", title = "Math",
                    defaultTemplate = TemplateId.GRID, pageSize = PageSizeId.A4P,
                    createdAt = now, updatedAt = now, lastOpenedAt = now, sortOrder = 0,
                )
            ),
            pages = listOf(
                PageRow(id = "p1", notebookId = "nb1", pageIndex = 0, height = 1123, createdAt = now, updatedAt = now)
            ),
            tags = listOf(TagRow("tag1", "important", "#E5484D")),
            docs = mapOf("p1" to docBytes),
            images = listOf(BackupCodec.BackupImage("img1", 10, 20, "photo.png", now, byteArrayOf(1, 2, 3, 4))),
            recordings = listOf(
                RecordingRow("rec1", "p1", "nb1", "Take 1", "audio/mp4", 1000, 200, now)
            ),
            audio = mapOf("rec1" to byteArrayOf(9, 8, 7)),
            settings = BackupCodec.settingsSnippet(Settings.default()),
        )
    }

    @Test
    fun `roundtrip preserves everything`() {
        val b = sample()
        val json = BackupCodec.encode(b)
        assertTrue(json.contains("\"magic\":\"NANOTE-BACKUP\""))
        assertTrue(json.contains("\"version\":1"))
        val back = BackupCodec.decode(json)
        assertEquals(1, back.notebooks.size)
        assertEquals("Math", back.notebooks[0].title)
        assertEquals(TemplateId.GRID, back.notebooks[0].defaultTemplate)
        assertEquals(PageSizeId.A4P, back.notebooks[0].pageSize)
        assertEquals(1, back.tabs.size)
        assertEquals("College", back.tabs[0].name)
        assertEquals(1, back.folders.size)
        assertEquals(1, back.pages.size)
        assertEquals(1123, back.pages[0].height)
        assertEquals(1, back.tags.size)
        assertArrayEquals(b.docs["p1"], back.docs["p1"])
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), back.images[0].data)
        assertEquals("photo.png", back.images[0].name)
        assertArrayEquals(byteArrayOf(9, 8, 7), back.audio["rec1"])
        assertEquals(1, back.recordings.size)
        assertEquals(1000, back.recordings[0].durationMs)
        assertEquals("grid", back.settings?.defaultView)
        // doc blob is a valid NINK doc
        val doc = NinkCodec.decode(back.docs["p1"]!!)
        assertEquals(1, doc.elements.size)
    }

    @Test
    fun `decodes a web-style v1 backup without tabs`() {
        val webJson = """
        {
          "magic": "NANOTE-BACKUP",
          "version": 1,
          "exportedAt": "2026-01-01T00:00:00.000Z",
          "app": "Nanote 1.0.0",
          "folders": [],
          "notebooks": [{"id":"nb","folderId":null,"tabId":null,"pdfOriginalId":null,
            "title":"Web notebook","coverId":"nanote-blue","coverCustomId":null,
            "defaultTemplate":"ruled","pageSize":"a4p","backgroundHex":"#FFFFFF",
            "createdAt":1,"updatedAt":2,"lastOpenedAt":3,"isFavorite":false,
            "deletedAt":null,"sortOrder":0,"tagIds":[],"lastVp":null}],
          "pages": [{"id":"pg","notebookId":"nb","pageIndex":0,"template":"ruled",
            "backgroundHex":"#FFFFFF","customTemplateImageId":null,"backgroundImageId":null,
            "isBookmarked":false,"labels":[],"createdAt":1,"updatedAt":1,"textIndex":"",
            "height":1123}],
          "tags": [],
          "docs": {},
          "images": [],
          "recordings": [],
          "audio": {},
          "settings": {"defaultView":"list","pressureCurve":0.8}
        }
        """.trimIndent()
        val back = BackupCodec.decode(webJson)
        assertEquals(0, back.tabs.size)
        assertEquals("Web notebook", back.notebooks[0].title)
        assertEquals("ruled", back.notebooks[0].defaultTemplate.name.lowercase())
        assertEquals(0.8, back.settings?.pressureCurve ?: 0.0, 1e-9)
    }

    @Test(expected = BackupCodec.RestoreError.Invalid::class)
    fun `bad magic rejected`() {
        BackupCodec.decode("""{"magic":"NOPE","version":1}""")
    }

    @Test(expected = BackupCodec.RestoreError.Version::class)
    fun `future version rejected`() {
        BackupCodec.decode("""{"magic":"NANOTE-BACKUP","version":99}""")
    }
}
